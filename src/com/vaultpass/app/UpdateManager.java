package com.vaultpass.app;

import android.app.Activity;
import android.app.AlertDialog;
import android.app.PendingIntent;
import android.content.Context;
import android.content.Intent;
import android.content.SharedPreferences;
import android.content.pm.PackageInfo;
import android.content.pm.PackageInstaller;
import android.net.Uri;
import android.os.Build;
import android.provider.Settings;
import android.view.Gravity;
import android.view.ViewGroup;
import android.widget.Button;
import android.widget.LinearLayout;
import android.widget.ProgressBar;
import android.widget.TextView;

import org.json.JSONObject;

import java.io.ByteArrayOutputStream;
import java.io.File;
import java.io.FileInputStream;
import java.io.FileOutputStream;
import java.io.InputStream;
import java.io.OutputStream;
import java.lang.ref.WeakReference;
import java.net.HttpURLConnection;
import java.net.URL;
import java.security.MessageDigest;
import java.util.Locale;
import java.util.concurrent.atomic.AtomicBoolean;

/**
 * Automatic App Update Pop-up & HTTPS JSON Update Checker.
 * - Shows an automatic "What's New" pop-up after any APK upgrade (offline!).
 * - Automatically checks the HTTPS update.json feed once every 24h (never sends vault data!).
 * - Pops up an animated Update Dialog + posts a Notification when remote versionCode > installed versionCode.
 * - Guards against duplicate stacked pop-ups across onResume() and periodic ticks.
 */
public final class UpdateManager {
    private static final String PREFS = "vaultpass_updates";
    private static final String KEY_FEED_URL = "feed_url";
    private static final String KEY_AUTO_CHECK = "auto_check";
    private static final String KEY_LAST_CHECK = "last_check_ms";
    private static final String KEY_LAST_SEEN_VC = "last_seen_version_code";
    private static final String KEY_DISMISSED_VC = "dismissed_version_code";
    private static final String KEY_CACHED_JSON = "cached_update_json";
    private static final String KEY_API_ETAG = "api_etag";
    private static WeakReference<AlertDialog> activeDialogRef = new WeakReference<>(null);
    private static final AtomicBoolean updateInFlight = new AtomicBoolean(false);

    public static final long AUTO_SCAN_INTERVAL_MS = 60L * 1000L; // Live 60s foreground poll using ETag/304 conditional cache
    public static final long INITIAL_CHECK_DELAY_MS = 3000L;      // Check 3s after opening VaultPass
    private static final long CHECK_INTERVAL_MS = 3000L;          // Trigger promptly on app open/resume
    private static final int MAX_JSON_BYTES = 64 * 1024;
    private static final long MAX_APK_BYTES = 25L * 1024L * 1024L;
    private static final int MAX_REDIRECTS = 5;
    private static final String ALLOWED_APK_PREFIX =
            "https://github.com/krishgabhu187/VaultPass/releases/download/";

    public static final String OFFICIAL_FEED_URL =
            "https://raw.githubusercontent.com/krishgabhu187/VaultPass/main/update.json";
    private static final String OFFICIAL_API_FEED_URL =
            "https://api.github.com/repos/krishgabhu187/VaultPass/contents/update.json?ref=main";
    public static final String REPO_URL =
            "https://github.com/krishgabhu187/VaultPass";

    public static final class UpdateInfo {
        public final int versionCode;
        public final String versionName;
        public final String changelog;
        public final String apkUrl;
        public final String sha256;
        public final boolean mandatory;

        public UpdateInfo(int vc, String vn, String cl, String url, boolean mand) {
            this(vc, vn, cl, url, "", mand);
        }

        public UpdateInfo(int vc, String vn, String cl, String url, String sha256, boolean mand) {
            this.versionCode = vc;
            this.versionName = vn;
            this.changelog = cl;
            this.apkUrl = url;
            this.sha256 = sha256 == null ? "" : sha256;
            this.mandatory = mand;
        }
    }

    public interface CheckCallback {
        void onUpdateAvailable(UpdateInfo info);
        void onUpToDate();
        void onError(String message);
    }

    private UpdateManager() {}

    private static SharedPreferences prefs(Context ctx) {
        return ctx.getSharedPreferences(PREFS, Context.MODE_PRIVATE);
    }

    public static int installedVersionCode(Context ctx) {
        try {
            PackageInfo pi = ctx.getPackageManager().getPackageInfo(ctx.getPackageName(), 0);
            if (android.os.Build.VERSION.SDK_INT >= 28) {
                return (int) pi.getLongVersionCode();
            }
            return getLegacyVersionCode(pi);
        } catch (Throwable t) {
            return 1;
        }
    }

    @SuppressWarnings("deprecation")
    private static int getLegacyVersionCode(PackageInfo pi) {
        return pi.versionCode;
    }

    public static String installedVersionName(Context ctx) {
        try {
            PackageInfo pi = ctx.getPackageManager().getPackageInfo(ctx.getPackageName(), 0);
            return pi.versionName == null ? "1.0.0" : pi.versionName;
        } catch (Throwable t) {
            return "1.0.0";
        }
    }

    public static String getFeedUrl(Context ctx) {
        String saved = prefs(ctx).getString(KEY_FEED_URL, "");
        return (saved == null || saved.trim().isEmpty()) ? OFFICIAL_FEED_URL : saved.trim();
    }

    public static boolean isAutoCheckEnabled(Context ctx) {
        return prefs(ctx).getBoolean(KEY_AUTO_CHECK, true);
    }

    /** Offline auto pop-up when user upgraded the APK to a newer versionCode. */
    public static void maybeShowWhatsNewPopup(Activity activity) {
        if (activity.isFinishing() || activity.isDestroyed()) return;
        int cur = installedVersionCode(activity);
        int seen = prefs(activity).getInt(KEY_LAST_SEEN_VC, 0);
        if (seen == cur) return;
        prefs(activity).edit().putInt(KEY_LAST_SEEN_VC, cur).apply();
        if (seen == 0) return; // Fresh install — don't nag immediately

        String vn = installedVersionName(activity);
        showStyledPopup(
                activity,
                Lang.tr(activity, "Updated to v" + vn, "v" + vn + " पर अपडेट हो गया", "v" + vn + " પર અપડેટ થઈ ગયું"),
                Lang.tr(activity,
                "• New Reference-Matched Settings Screen (v2.8.0): crisp top menu & live Settings search bar, Profile card with green status dot, and 6 clean grouped sections (Account, Security, Privacy, Appearance, Notifications, Others) with 12 new tinted vector icons\n• Working Font Size Scaling + Notification & Delete Controls: Small (90%) / Medium (100%) / Large (115%) app-wide font scale, dedicated Security Options / Privacy Settings / Notification Settings / Backup & Restore / About App sheets, Security Alerts toggle, and double-confirmed Delete All Data\n• Full-App Audit & Bug Fixes: fixed key zeroization guards, atomic encrypted profile migration, Light-mode contrast polish, Discover vs RuPay BIN & IPv6 detection, card caret & expired-card editing, Autofill 2-step username recovery, ScrollView wrap for AutofillAuth, and locked-screen audit guards",
                "• नई सेटिंग्स स्क्रीन (v2.8.0): मेनू और लाइव सेटिंग्स खोज बार, प्रोफ़ाइल कार्ड (हरे स्टेटस डॉट के साथ), और 6 साफ़ ग्रुप (खाता, सुरक्षा, गोपनीयता, दिखावट, सूचनाएँ, अन्य) नए रंगीन वेक्टर आइकन के साथ\n• फ़ॉन्ट आकार, सूचना व डेटा नियंत्रण: छोटा/मध्यम/बड़ा (90%/100%/115%) ऐप-भर फ़ॉन्ट स्केल, अलग सुरक्षा/गोपनीयता/सूचना/बैकअप/ऐप जानकारी शीट, सुरक्षा अलर्ट स्विच, और सुरक्षित सभी डेटा हटाएँ विकल्प\n• पूरा ऐप ऑडिट और बग फिक्स: कुंजी सुरक्षा, एटॉमिक प्रोफ़ाइल माइग्रेशन, लाइट मोड कंट्रास्ट, कार्ड व IPv6 सुधार, ऑटोफ़िल 2-स्टेप यूज़रनेम रिकवरी और लॉक-स्क्रीन ऑडिट सुरक्षा",
                "• નવી સેટિંગ્સ સ્ક્રીન (v2.8.0): મેનૂ અને લાઇવ સેટિંગ્સ શોધ બાર, લીલા સ્ટેટસ ડોટ સાથે પ્રોફાઇલ કાર્ડ અને 6 સ્વચ્છ ગ્રુપ (ખાતું, સુરક્ષા, ગોપનીયતા, દેખાવ, સૂચનાઓ, અન્ય) નવા રંગીન વેક્ટર આઇકન સાથે\n• ફોન્ટ સાઇઝ, સૂચના અને ડેટા નિયંત્રણ: નાનું/મધ્યમ/મોટું (90%/100%/115%) ફોન્ટ સ્કેલ, અલગ સુરક્ષા/ગોપનીયતા/સૂચના/બેકઅપ/એપ વિશે શીટ, સુરક્ષા અલર્ટ સ્વિચ અને સુરક્ષિત બધો ડેટા કાઢવાનો વિકલ્પ\n• સમગ્ર એપ ઓડિટ અને બગ ફિક્સ: કી સુરક્ષા, એટોમિક પ્રોફાઇલ માઇગ્રેશન, લાઇટ મોડ કોન્ટ્રાસ્ટ, કાર્ડ અને IPv6 સુધારા, ઓટોફિલ 2-સ્ટેપ યુઝરનેમ રિકવરી અને લૉક-સ્ક્રીન ઓડિટ સુરક્ષા"),
                null,
                false,
                true
        );
    }

    public static UpdateInfo getCachedUpdate(Context ctx) {
        String raw = prefs(ctx).getString(KEY_CACHED_JSON, null);
        if (raw == null || raw.isEmpty()) return null;
        try {
            UpdateInfo info = parseUpdateJson(raw);
            return info.versionCode > installedVersionCode(ctx) ? info : null;
        } catch (Throwable t) {
            return null;
        }
    }

    /** Automatic foreground check with ETag/304 conditional caching to stay well under GitHub API limits. */
    public static void maybeAutoCheck(Activity activity) {
        if (activity.isFinishing() || activity.isDestroyed()) return;
        if (!isAutoCheckEnabled(activity)) return;
        String url = getFeedUrl(activity);
        if (url.isEmpty()) return;

        long now = System.currentTimeMillis();
        long last = prefs(activity).getLong(KEY_LAST_CHECK, 0L);
        // Guard against backward wall-clock jump; skip duplicate resume bursts within 3s
        if (last <= now && now - last < CHECK_INTERVAL_MS) {
            UpdateInfo cached = getCachedUpdate(activity);
            if (cached != null && (cached.mandatory || cached.versionCode > prefs(activity).getInt(KEY_DISMISSED_VC, 0))) {
                showUpdateDialog(activity, cached);
            }
            return;
        }
        final Context appCtx = activity.getApplicationContext();
        final WeakReference<Activity> actRef = new WeakReference<>(activity);
        checkNow(activity, url, false, new CheckCallback() {
            @Override public void onUpdateAvailable(UpdateInfo info) {
                Activity a = actRef.get();
                if (a == null || a.isFinishing() || a.isDestroyed()) return;
                NotificationHelper.postUpdateNotification(appCtx, info.versionName, info.changelog);
                if (info.mandatory || info.versionCode > prefs(appCtx).getInt(KEY_DISMISSED_VC, 0)) {
                    showUpdateDialog(a, info);
                }
            }
            @Override public void onUpToDate() {}
            @Override public void onError(String message) {}
        });
    }

    private static boolean isAllowedDownloadHost(String host) {
        if (host == null) return false;
        String h = host.toLowerCase(Locale.ROOT);
        return h.equals("github.com")
                || h.equals("objects.githubusercontent.com")
                || h.equals("release-assets.githubusercontent.com")
                || h.endsWith(".githubusercontent.com");
    }

    private static String fetchHttpsText(Context appCtx, String urlStr, String acceptHeader,
                                         String userAgent, boolean useEtag) throws Exception {
        String curUrl = urlStr;
        for (int hop = 0; hop <= MAX_REDIRECTS; hop++) {
            HttpURLConnection conn = null;
            try {
                URL u = new URL(curUrl);
                if (!"https".equalsIgnoreCase(u.getProtocol())) {
                    throw new SecurityException("Blocked non-HTTPS URL");
                }
                conn = (HttpURLConnection) u.openConnection();
                conn.setRequestMethod("GET");
                conn.setConnectTimeout(6000);
                conn.setReadTimeout(6000);
                conn.setUseCaches(false);
                conn.setInstanceFollowRedirects(false);
                conn.setRequestProperty("Accept", acceptHeader);
                conn.setRequestProperty("Cache-Control", "no-cache, no-store, must-revalidate");
                conn.setRequestProperty("Pragma", "no-cache");
                conn.setRequestProperty("User-Agent", userAgent);
                if (useEtag) {
                    String etag = prefs(appCtx).getString(KEY_API_ETAG, "");
                    if (!etag.isEmpty()) conn.setRequestProperty("If-None-Match", etag);
                }
                int code = conn.getResponseCode();
                if (code == 304 && useEtag) {
                    return null; // Unchanged — caller keeps cached update state without burning quota!
                }
                if (code == 301 || code == 302 || code == 303 || code == 307 || code == 308) {
                    String loc = conn.getHeaderField("Location");
                    if (loc == null || loc.trim().isEmpty()) throw new Exception("Invalid redirect");
                    curUrl = new URL(u, loc.trim()).toString();
                    continue;
                }
                if (code != 200) throw new Exception("HTTP " + code);
                if (useEtag) {
                    String newEtag = conn.getHeaderField("ETag");
                    if (newEtag != null && !newEtag.trim().isEmpty()) {
                        prefs(appCtx).edit().putString(KEY_API_ETAG, newEtag.trim()).apply();
                    }
                }
                try (InputStream is = conn.getInputStream();
                     ByteArrayOutputStream bos = new ByteArrayOutputStream()) {
                    byte[] buf = new byte[2048];
                    int n, total = 0;
                    while ((n = is.read(buf)) >= 0) {
                        total += n;
                        if (total > MAX_JSON_BYTES) throw new Exception("Response too large");
                        bos.write(buf, 0, n);
                    }
                    return bos.toString("UTF-8");
                }
            } finally {
                if (conn != null) conn.disconnect();
            }
        }
        throw new Exception("Too many redirects");
    }

    public static void checkNow(Activity activity, String feedUrl, boolean manual, CheckCallback cb) {
        if (feedUrl == null || feedUrl.trim().isEmpty()) {
            cb.onError(Lang.tr(activity, "Update feed URL is not configured.", "अपडेट फ़ीड URL सेट नहीं है।", "અપડેટ ફીડ URL સેટ નથી."));
            return;
        }
        String cleanUrl = feedUrl.trim();
        if (!cleanUrl.toLowerCase(Locale.ROOT).startsWith("https://")) {
            cb.onError(Lang.tr(activity, "Only secure HTTPS:// URLs are allowed.", "केवल सुरक्षित HTTPS:// URL की अनुमति है।", "ફક્ત સુરક્ષિત HTTPS:// URL ની મંજૂરી છે."));
            return;
        }
        final Context appCtx = activity.getApplicationContext();
        final WeakReference<Activity> actRef = new WeakReference<>(activity);
        final String ua = "VaultPass/" + installedVersionName(appCtx);
        AppExecutors.NET.execute(() -> {
            try {
                String body = null;
                boolean unchanged304 = false;
                boolean isOfficial = OFFICIAL_FEED_URL.equals(cleanUrl);
                if (isOfficial) {
                    // Query GitHub Contents API first with ETag/304 conditional cache
                    try {
                        String prevEtag = manual ? "" : prefs(appCtx).getString(KEY_API_ETAG, "");
                        if (manual && !prevEtag.isEmpty()) {
                            prefs(appCtx).edit().remove(KEY_API_ETAG).apply();
                        }
                        body = fetchHttpsText(appCtx, OFFICIAL_API_FEED_URL, "application/vnd.github.raw", ua, !manual);
                        if (body == null && !manual && !prevEtag.isEmpty()) {
                            unchanged304 = true;
                        }
                    } catch (Throwable ignored) {
                        body = null;
                    }
                }
                if (unchanged304) {
                    prefs(appCtx).edit().putLong(KEY_LAST_CHECK, System.currentTimeMillis()).apply();
                    UpdateInfo cached = getCachedUpdate(appCtx);
                    Activity a = actRef.get();
                    if (a != null && !a.isFinishing() && !a.isDestroyed()) {
                        a.runOnUiThread(() -> {
                            Activity ui = actRef.get();
                            if (ui == null || ui.isFinishing() || ui.isDestroyed()) return;
                            if (cached != null) cb.onUpdateAvailable(cached);
                            else cb.onUpToDate();
                        });
                    }
                    return;
                }
                if (body == null || body.trim().isEmpty()) {
                    String sep = cleanUrl.contains("?") ? "&" : "?";
                    String bustUrl = cleanUrl + sep + "t=" + System.currentTimeMillis();
                    body = fetchHttpsText(appCtx, bustUrl, "application/json", ua, false);
                }
                if (body == null || body.trim().isEmpty()) throw new Exception("Empty update feed");
                UpdateInfo info = parseUpdateJson(body);
                int curVc = installedVersionCode(appCtx);
                prefs(appCtx).edit()
                        .putLong(KEY_LAST_CHECK, System.currentTimeMillis())
                        .putString(KEY_CACHED_JSON, info.versionCode > curVc ? body : "")
                        .apply();
                AppExecutors.MAIN.post(() -> {
                    Activity a = actRef.get();
                    if (info.versionCode > curVc) {
                        if (a != null && !a.isFinishing() && !a.isDestroyed()) {
                            cb.onUpdateAvailable(info);
                        } else {
                            NotificationHelper.postUpdateNotification(appCtx, info.versionName, info.changelog);
                        }
                    } else if (a != null && !a.isFinishing() && !a.isDestroyed()) {
                        cb.onUpToDate();
                    }
                });
            } catch (Throwable t) {
                final String detail = t.getMessage() == null ? "Network error" : t.getMessage();
                AppExecutors.MAIN.post(() -> {
                    Activity a = actRef.get();
                    if (a != null && !a.isFinishing() && !a.isDestroyed()) {
                        cb.onError(manual
                                ? Lang.tr(appCtx, "Update check failed: " + detail,
                                        "अपडेट जाँच विफल: " + detail,
                                        "અપડેટ તપાસ નિષ્ફળ: " + detail)
                                : "");
                    }
                });
            }
        });
    }

    private static UpdateInfo parseUpdateJson(String raw) throws Exception {
        JSONObject o = new JSONObject(raw);
        int vc = o.getInt("versionCode");
        if (vc <= 0) throw new IllegalArgumentException("Invalid versionCode");
        String vn = o.optString("versionName", String.valueOf(vc));
        String cl = o.optString("changelog", "Performance & security improvements.");
        String url = o.optString("apkUrl", "").trim();
        String sha = o.optString("sha256", o.optString("apkSha256", "")).trim().toLowerCase(Locale.ROOT);
        if (!sha.matches("^[0-9a-f]{64}$")) sha = "";
        boolean mand = o.optBoolean("mandatory", false);
        if (!url.isEmpty()) {
            try {
                java.net.URI uri = new java.net.URI(url).normalize();
                String norm = uri.toString();
                if (!norm.startsWith(ALLOWED_APK_PREFIX) || norm.contains("..")) {
                    url = "";
                } else {
                    url = norm;
                }
            } catch (Throwable t) {
                url = "";
            }
        }
        return new UpdateInfo(vc, vn, cl, url, sha, mand);
    }

    public static void showUpdateDialog(Activity activity, UpdateInfo info) {
        if (activity.isFinishing() || activity.isDestroyed()) return;
        showStyledPopup(
                activity,
                Lang.tr(activity, "Update Available · v" + info.versionName,
                        "नया अपडेट उपलब्ध · v" + info.versionName,
                        "નવું અપડેટ ઉપલબ્ધ · v" + info.versionName),
                info.changelog,
                info,
                info.mandatory,
                false
        );
    }

    private static void showStyledPopup(Activity activity, String heading, String notes,
                                        UpdateInfo info, boolean mandatory, boolean isWhatsNew) {
        if (activity.isFinishing() || activity.isDestroyed()) return;
        AlertDialog existing = activeDialogRef.get();
        if (existing != null && existing.isShowing()) return;
        // Update feed is not cryptographically signed; never trap user in an un-dismissible dialog
        boolean canDismiss = true;
        LinearLayout card = UiHelper.glassModalCard(activity, 28, 22);
        TextView badge = UiHelper.badge(
                activity,
                isWhatsNew ? Lang.tr(activity, "WHAT'S NEW", "नए बदलाव", "નવું શું છે")
                        : (mandatory ? Lang.tr(activity, "REQUIRED UPDATE", "जरूरी अपडेट", "જરૂરી અપડેટ")
                        : Lang.tr(activity, "UPDATE AVAILABLE", "अपडेट उपलब्ध", "અપડેટ ઉપલબ્ધ")),
                isWhatsNew ? UiHelper.OK : (mandatory ? UiHelper.WARN : UiHelper.ACCENT_LIGHT),
                isWhatsNew ? UiHelper.OK_SOFT : (mandatory ? UiHelper.WARN_SOFT : UiHelper.ACCENT_SOFT),
                0);
        LinearLayout.LayoutParams blp = new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.WRAP_CONTENT);
        blp.bottomMargin = UiHelper.dp(activity, 10);
        card.addView(badge, blp);
        card.addView(UiHelper.label(activity, heading, 18, UiHelper.TEXT, true), UiHelper.lpMatchWrap(activity, 0, 8));

        android.widget.ScrollView notesScroll = new android.widget.ScrollView(activity);
        TextView notesTv = UiHelper.label(activity, notes, 13, UiHelper.TEXT_SEC, false);
        notesTv.setLineSpacing(UiHelper.dp(activity, 3), 1f);
        notesScroll.addView(notesTv);
        int maxNotesH = Math.min(UiHelper.dp(activity, 240),
                Math.round(activity.getResources().getDisplayMetrics().heightPixels * 0.35f));
        LinearLayout.LayoutParams nsLp = new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT);
        nsLp.bottomMargin = UiHelper.dp(activity, 16);
        notesScroll.setLayoutParams(nsLp);
        notesScroll.getViewTreeObserver().addOnGlobalLayoutListener(new android.view.ViewTreeObserver.OnGlobalLayoutListener() {
            @Override public void onGlobalLayout() {
                notesScroll.getViewTreeObserver().removeOnGlobalLayoutListener(this);
                if (notesScroll.getHeight() > maxNotesH) {
                    ViewGroup.LayoutParams p = notesScroll.getLayoutParams();
                    p.height = maxNotesH;
                    notesScroll.setLayoutParams(p);
                }
            }
        });
        card.addView(notesScroll);

        if (!isWhatsNew && info != null && !info.sha256.isEmpty()) {
            String shortSha = info.sha256.substring(0, 12) + "…" + info.sha256.substring(56);
            TextView shaTv = UiHelper.label(activity,
                    Lang.tr(activity,
                            "SHA-256 auto-verified on download: " + shortSha,
                            "डाउनलोड पर SHA-256 जाँच होगी: " + shortSha,
                            "ડાઉનલોડ પર SHA-256 તપાસ થશે: " + shortSha),
                    12, UiHelper.OK, false);
            shaTv.setTypeface(android.graphics.Typeface.MONOSPACE);
            card.addView(shaTv, UiHelper.lpMatchWrap(activity, 0, 12));
        }

        card.addView(UiHelper.sheetHandle(activity), 0);
        AlertDialog dialog = UiHelper.showGlassSheet(activity, card, canDismiss);
        dialog.setOnDismissListener(d -> {
            AlertDialog cur = activeDialogRef.get();
            if (cur == dialog) activeDialogRef.clear();
        });

        LinearLayout btns = new LinearLayout(activity);
        btns.setOrientation(LinearLayout.HORIZONTAL);
        btns.setGravity(Gravity.CENTER_VERTICAL);

        if (isWhatsNew) {
            Button ok = UiHelper.primaryButton(activity, Lang.tr(activity, "Awesome!", "बढ़िया!", "સરસ!"));
            ok.setOnClickListener(v -> dialog.dismiss());
            btns.addView(ok, new LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT));
        } else {
            if (!mandatory) {
                Button later = UiHelper.secondaryButton(activity, Lang.tr(activity, "Later", "बाद में", "પછી"));
                later.setOnClickListener(v -> {
                    if (info != null) {
                        prefs(activity).edit().putInt(KEY_DISMISSED_VC, info.versionCode).apply();
                    }
                    dialog.dismiss();
                });
                LinearLayout.LayoutParams lp1 = new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f);
                lp1.setMarginEnd(UiHelper.dp(activity, 8));
                btns.addView(later, lp1);
            }
            Button update = UiHelper.primaryButton(activity,
                    (info != null && !info.apkUrl.isEmpty())
                            ? Lang.tr(activity, "Download & Install", "डाउनलोड और इंस्टॉल", "ડાઉનલોડ અને ઇન્સ્ટોલ")
                            : Lang.tr(activity, "OK, Got It", "ठीक है", "બરાબર"));
            update.setOnClickListener(v -> {
                if (canDismiss) dialog.dismiss();
                if (info != null && !info.apkUrl.isEmpty()) {
                    startInAppUpdate(activity, info);
                }
            });
            btns.addView(update, new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1.3f));
        }
        card.addView(btns);
        activeDialogRef = new WeakReference<>(dialog);
    }

    /** Deletes any cached update APK after install succeeds, fails, or cancels. */
    public static void cleanupCachedApk(Context ctx) {
        try {
            File f = new File(new File(ctx.getCacheDir(), "updates"), "VaultPass-update.apk");
            if (f.exists()) f.delete();
        } catch (Throwable ignored) {}
    }

    /**
     * Built-in In-App Updater: downloads APK directly inside VaultPass (no browser / Google Play),
     * verifies SHA-256 live, and installs via Android PackageInstaller session.
     */
    public static void startInAppUpdate(Activity activity, UpdateInfo info) {
        if (activity.isFinishing() || activity.isDestroyed() || info == null || info.apkUrl.isEmpty()) return;
        if (!info.apkUrl.startsWith(ALLOWED_APK_PREFIX)) {
            UiHelper.toast(activity, Lang.tr(activity, "Blocked untrusted update URL", "अविश्वसनीय अपडेट लिंक रोका गया", "અવિશ્વસનીય અપડેટ લિંક રોકી"));
            return;
        }
        if (Build.VERSION.SDK_INT >= 26 && !activity.getPackageManager().canRequestPackageInstalls()) {
            UiHelper.showGlassConfirm(
                    activity,
                    Lang.tr(activity, "In-App Update", "इन-ऐप अपडेट", "ઇન-એપ અપડેટ"),
                    Lang.tr(activity, "Allow Installing Updates", "अपडेट इंस्टॉल की अनुमति दें", "અપડેટ ઇન્સ્ટોલની મંજૂરી આપો"),
                    Lang.tr(activity,
                            "Grant VaultPass permission once to install updates directly inside the app (no Chrome or Play Store needed). After enabling, tap Update again.",
                            "ऐप के अंदर से सीधे अपडेट इंस्टॉल करने के लिए एक बार अनुमति दें। अनुमति देने के बाद दोबारा अपडेट दबाएँ।",
                            "એપની અંદરથી જ સીધું અપડેટ ઇન્સ્ટોલ કરવા એક વાર મંજૂરી આપો. ચાલુ કર્યા પછી ફરી અપડેટ દબાવો."),
                    Lang.tr(activity, "Open Permission", "अनुमति खोलें", "મંજૂરી ખોલો"),
                    false,
                    () -> {
                        VaultApp.suppressNextBackgroundLock();
                        try {
                            Intent perm = new Intent(Settings.ACTION_MANAGE_UNKNOWN_APP_SOURCES,
                                    Uri.parse("package:" + activity.getPackageName()));
                            activity.startActivity(perm);
                        } catch (Throwable t) {
                            VaultApp.clearSuppressedLock();
                            UiHelper.toast(activity, Lang.tr(activity,
                                    "Enable 'Install unknown apps' in Settings",
                                    "सेटिंग्स में 'Install unknown apps' चालू करें",
                                    "સેટિંગ્સમાં 'Install unknown apps' ચાલુ કરો"));
                        }
                    });
            return;
        }

        // In-App Liquid Glass Download & Verify Progress Sheet
        LinearLayout sheet = UiHelper.glassModalCard(activity, 28, 22);
        sheet.addView(UiHelper.sheetHandle(activity));
        sheet.addView(UiHelper.badge(activity, Lang.tr(activity, "IN-APP UPDATE", "इन-ऐप अपडेट", "ઇન-એપ અપડેટ"), UiHelper.ACCENT_LIGHT, UiHelper.ACCENT_SOFT, 0));
        sheet.addView(UiHelper.label(activity,
                Lang.tr(activity, "Updating to v" + info.versionName, "v" + info.versionName + " में अपडेट हो रहा है", "v" + info.versionName + " પર અપડેટ થઈ રહ્યું છે"),
                20, UiHelper.TEXT, true),
                UiHelper.lpMatchWrap(activity, 8, 6));

        TextView statusTv = UiHelper.label(activity,
                Lang.tr(activity, "Connecting securely…", "सुरक्षित रूप से जुड़ रहा है…", "સુરક્ષિત રીતે જોડાઈ રહ્યું છે…"), 13, UiHelper.TEXT_SEC, false);
        sheet.addView(statusTv, UiHelper.lpMatchWrap(activity, 0, 12));

        ProgressBar pb = new ProgressBar(activity, null, android.R.attr.progressBarStyleHorizontal);
        pb.setMax(100);
        pb.setProgress(0);
        pb.setIndeterminate(true);
        pb.setProgressTintList(android.content.res.ColorStateList.valueOf(UiHelper.ACCENT));
        pb.setProgressBackgroundTintList(android.content.res.ColorStateList.valueOf(UiHelper.SURFACE2));
        pb.setIndeterminateTintList(android.content.res.ColorStateList.valueOf(UiHelper.ACCENT));
        sheet.addView(pb, new LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, UiHelper.dp(activity, 8)));

        TextView sizeTv = UiHelper.label(activity,
                Lang.tr(activity, "Downloading inside VaultPass…", "वॉल्टपास के अंदर डाउनलोड हो रहा है…", "વૉલ્ટપાસમાં ડાઉનલોડ થઈ રહ્યું છે…"),
                12, UiHelper.TEXT_MUTED, false);
        sizeTv.setTypeface(android.graphics.Typeface.MONOSPACE);
        sheet.addView(sizeTv, UiHelper.lpMatchWrap(activity, 8, 16));

        if (!updateInFlight.compareAndSet(false, true)) {
            UiHelper.toast(activity, Lang.tr(activity, "Update already downloading…", "अपडेट पहले से डाउनलोड हो रहा है…", "અપડેટ પહેલેથી ડાઉનલોડ થઈ રહ્યું છે…"));
            return;
        }
        if (info.sha256 == null || info.sha256.isEmpty()) {
            updateInFlight.set(false);
            UiHelper.showGlassInfo(activity,
                    Lang.tr(activity, "Update Blocked", "अपडेट रोका गया", "અપડેટ રોકાયું"),
                    Lang.tr(activity, "Missing integrity hash", "सुरक्षा SHA-256 गायब है", "સુરક્ષા SHA-256 ગાયબ છે"),
                    Lang.tr(activity,
                            "Update manifest is missing a valid SHA-256 checksum. Download refused for your safety.",
                            "अपडेट फ़ाइल में वैध SHA-256 चेकसम नहीं मिला। सुरक्षा कारणों से डाउनलोड रोका गया।",
                            "અપડેટ ફાઇલમાં માન્ય SHA-256 ચેકસમ નથી. સુરક્ષા માટે ડાઉનલોડ રોકવામાં આવ્યું."),
                    Lang.tr(activity, "OK", "ठीक है", "બરાબર"));
            return;
        }

        final Context appCtx = activity.getApplicationContext();
        final WeakReference<Activity> actRef = new WeakReference<>(activity);
        final java.util.concurrent.atomic.AtomicReference<HttpURLConnection> activeConn = new java.util.concurrent.atomic.AtomicReference<>(null);
        final AtomicBoolean cancelled = new AtomicBoolean(false);
        final AtomicBoolean committing = new AtomicBoolean(false);
        AlertDialog[] ref = new AlertDialog[1];
        Button cancelBtn = UiHelper.secondaryButton(activity, Lang.tr(activity, "Cancel", "रद्द करें", "રદ કરો"));
        cancelBtn.setOnClickListener(v -> {
            if (committing.get()) return;
            cancelled.set(true);
            HttpURLConnection c = activeConn.getAndSet(null);
            if (c != null) AppExecutors.DISK.execute(() -> { try { c.disconnect(); } catch (Throwable ignored) {} });
            if (ref[0] != null && ref[0].isShowing() && !activity.isFinishing() && !activity.isDestroyed()) {
                try { ref[0].dismiss(); } catch (Throwable ignored) {}
            }
        });
        sheet.addView(cancelBtn);
        ref[0] = UiHelper.showGlassSheet(activity, sheet, false);
        activeDialogRef = new WeakReference<>(ref[0]);
        ref[0].setOnDismissListener(d -> {
            AlertDialog cur = activeDialogRef.get();
            if (cur == ref[0]) activeDialogRef.clear();
        });
        final WeakReference<AlertDialog> dlgRef = new WeakReference<>(ref[0]);
        final WeakReference<TextView> statusRef = new WeakReference<>(statusTv);
        final WeakReference<android.widget.ProgressBar> pbRef = new WeakReference<>(pb);
        final WeakReference<TextView> sizeRef = new WeakReference<>(sizeTv);
        final WeakReference<Button> cancelBtnRef = new WeakReference<>(cancelBtn);

        AppExecutors.NET.execute(() -> {
            HttpURLConnection conn = null;
            File outFile = null;
            try {
                File dir = new File(appCtx.getCacheDir(), "updates");
                if (!dir.exists() && !dir.mkdirs()) throw new Exception("Cache unavailable");
                outFile = new File(dir, "VaultPass-update.apk");
                if (outFile.exists()) outFile.delete();

                // Manually follow up to MAX_REDIRECTS strictly HTTPS-only + GitHub host allowlist
                String curUrl = info.apkUrl;
                for (int hop = 0; hop <= MAX_REDIRECTS; hop++) {
                    if (cancelled.get()) return;
                    URL u = new URL(curUrl);
                    if (!"https".equalsIgnoreCase(u.getProtocol()) || !isAllowedDownloadHost(u.getHost())) {
                        throw new SecurityException("Blocked untrusted download host");
                    }
                    conn = (HttpURLConnection) u.openConnection();
                    activeConn.set(conn);
                    conn.setInstanceFollowRedirects(false);
                    conn.setConnectTimeout(10000);
                    conn.setReadTimeout(20000);
                    conn.setRequestProperty("User-Agent", "VaultPass/" + installedVersionName(appCtx));
                    int code = conn.getResponseCode();
                    if (code == 301 || code == 302 || code == 303 || code == 307 || code == 308) {
                        String loc = conn.getHeaderField("Location");
                        conn.disconnect();
                        activeConn.set(null);
                        conn = null;
                        if (loc == null || loc.trim().isEmpty()) throw new Exception("Invalid redirect");
                        curUrl = new URL(u, loc.trim()).toString();
                        continue;
                    }
                    if (code != 200) throw new Exception("Download HTTP " + code);
                    break;
                }
                if (conn == null) throw new Exception("Too many redirects");

                long totalLen = conn.getContentLengthLong();
                if (totalLen > MAX_APK_BYTES) throw new Exception("APK exceeds 25 MB safety limit");

                MessageDigest md = MessageDigest.getInstance("SHA-256");
                long readTotal = 0L;
                int lastPct = -1;
                long lastUiMs = 0L;
                try (InputStream is = conn.getInputStream();
                     FileOutputStream fos = new FileOutputStream(outFile)) {
                    byte[] buf = new byte[16 * 1024];
                    int n;
                    while ((n = is.read(buf)) >= 0) {
                        if (cancelled.get()) return;
                        readTotal += n;
                        if (readTotal > MAX_APK_BYTES) {
                            throw new Exception("APK exceeded 25 MB safety limit");
                        }
                        md.update(buf, 0, n);
                        fos.write(buf, 0, n);

                        final long done = readTotal;
                        final long nowMs = System.currentTimeMillis();
                        final int pct = totalLen > 0 ? (int) Math.min(100L, (done * 100L) / totalLen) : -1;
                        if ((pct >= 0 && pct != lastPct) || (pct < 0 && nowMs - lastUiMs >= 150L)) {
                            lastPct = pct;
                            lastUiMs = nowMs;
                            AppExecutors.MAIN.post(() -> {
                                Activity a = actRef.get();
                                if (a == null || a.isFinishing() || a.isDestroyed() || cancelled.get()) return;
                                TextView stv = statusRef.get();
                                android.widget.ProgressBar p = pbRef.get();
                                TextView ztv = sizeRef.get();
                                if (stv != null) stv.setText(Lang.tr(appCtx, "Downloading update…", "अपडेट डाउनलोड हो रहा है…", "અપડેટ ડાઉનલોડ થઈ રહ્યું છે…"));
                                if (pct >= 0) {
                                    if (p != null) { p.setIndeterminate(false); p.setProgress(pct); }
                                    if (ztv != null) ztv.setText(String.format(Locale.US, "%d%%  ·  %.2f / %.2f MB",
                                            pct, done / (1024f * 1024f), totalLen / (1024f * 1024f)));
                                } else if (ztv != null) {
                                    ztv.setText(String.format(Locale.US, "%.2f MB", done / (1024f * 1024f)));
                                }
                            });
                        }
                    }
                    fos.getFD().sync();
                }

                if (outFile.length() == 0) {
                    throw new SecurityException("Downloaded APK is empty");
                }
                // Verify SHA-256 before handing to PackageInstaller!
                AppExecutors.MAIN.post(() -> {
                    Activity a = actRef.get();
                    if (a == null || a.isFinishing() || a.isDestroyed()) return;
                    TextView stv = statusRef.get();
                    android.widget.ProgressBar p = pbRef.get();
                    if (stv != null) stv.setText(Lang.tr(appCtx, "Verifying SHA-256 integrity…", "SHA-256 सुरक्षा जाँच जारी…", "SHA-256 સુરક્ષા તપાસ ચાલુ…"));
                    if (p != null) p.setIndeterminate(true);
                });
                String actualSha = bytesToHex(md.digest());
                if (!actualSha.equalsIgnoreCase(info.sha256)) {
                    outFile.delete();
                    throw new SecurityException("SHA-256 mismatch! Download rejected.");
                }
                if (cancelled.get() || !committing.compareAndSet(false, true) || cancelled.get()) {
                    outFile.delete();
                    return;
                }

                AppExecutors.MAIN.post(() -> {
                    Activity a = actRef.get();
                    if (a == null || a.isFinishing() || a.isDestroyed()) return;
                    TextView stv = statusRef.get();
                    Button cb = cancelBtnRef.get();
                    if (stv != null) stv.setText(Lang.tr(appCtx, "Launching installer…", "इंस्टॉलर खुल रहा है…", "ઇન્સ્ટોલર ખુલી રહ્યું છે…"));
                    if (cb != null) cb.setEnabled(false);
                });

                installApkViaSession(appCtx, outFile);
                AppExecutors.MAIN.post(() -> {
                    Activity a = actRef.get();
                    AlertDialog d = dlgRef.get();
                    if (a != null && !a.isFinishing() && !a.isDestroyed() && d != null && d.isShowing()) {
                        try { d.dismiss(); } catch (Throwable ignored) {}
                    }
                });
            } catch (Throwable t) {
                if (outFile != null && outFile.exists()) outFile.delete();
                final String errMsg = t.getMessage() == null ? "Download failed" : t.getMessage();
                AppExecutors.MAIN.post(() -> {
                    Activity a = actRef.get();
                    AlertDialog d = dlgRef.get();
                    if (a != null && !a.isFinishing() && !a.isDestroyed() && d != null && d.isShowing()) {
                        try { d.dismiss(); } catch (Throwable ignored) {}
                    }
                    if (a == null || a.isFinishing() || a.isDestroyed() || cancelled.get()) return;
                    UiHelper.showGlassInfo(a,
                            Lang.tr(appCtx, "Update Failed", "अपडेट विफल", "અપડેટ નિષ્ફળ"),
                            Lang.tr(appCtx, "Could not install update", "अपडेट इंस्टॉल नहीं हो सका", "અપડેટ ઇન્સ્ટોલ ન થઈ શક્યું"),
                            errMsg, Lang.tr(appCtx, "OK", "ठीक है", "બરાબર"));
                });
            } finally {
                activeConn.set(null);
                if (conn != null) conn.disconnect();
                if (cancelled.get() && outFile != null && outFile.exists()) outFile.delete();
                updateInFlight.set(false);
            }
        });
    }

    private static void installApkViaSession(Context ctx, File apkFile) throws Exception {
        PackageInstaller pi = ctx.getPackageManager().getPackageInstaller();
        PackageInstaller.SessionParams params = new PackageInstaller.SessionParams(
                PackageInstaller.SessionParams.MODE_FULL_INSTALL);
        params.setAppPackageName(ctx.getPackageName());
        params.setSize(apkFile.length());
        if (Build.VERSION.SDK_INT >= 31) {
            params.setRequireUserAction(PackageInstaller.SessionParams.USER_ACTION_NOT_REQUIRED);
        }
        int sessionId = pi.createSession(params);
        try (PackageInstaller.Session session = pi.openSession(sessionId)) {
            try (InputStream is = new FileInputStream(apkFile);
                 OutputStream os = session.openWrite("VaultPass.apk", 0, apkFile.length())) {
                byte[] buf = new byte[16 * 1024];
                int n;
                while ((n = is.read(buf)) >= 0) {
                    os.write(buf, 0, n);
                }
                session.fsync(os);
            }
            Intent cbIntent = new Intent(ctx, UpdateInstallReceiver.class);
            cbIntent.setAction(UpdateInstallReceiver.ACTION_INSTALL_STATUS);
            int flags = PendingIntent.FLAG_UPDATE_CURRENT;
            if (Build.VERSION.SDK_INT >= 31) flags |= PendingIntent.FLAG_MUTABLE;
            PendingIntent pending = PendingIntent.getBroadcast(ctx, sessionId, cbIntent, flags);
            session.commit(pending.getIntentSender());
        } catch (Throwable t) {
            try { pi.abandonSession(sessionId); } catch (Throwable ignored) {}
            throw t;
        }
    }

    private static String bytesToHex(byte[] bytes) {
        char[] hex = "0123456789abcdef".toCharArray();
        char[] out = new char[bytes.length * 2];
        for (int i = 0; i < bytes.length; i++) {
            int v = bytes[i] & 0xFF;
            out[i * 2] = hex[v >>> 4];
            out[i * 2 + 1] = hex[v & 0x0F];
        }
        return new String(out);
    }
}
