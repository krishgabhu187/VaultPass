package com.vaultpass.app;

import android.app.Activity;
import android.app.AlertDialog;
import android.content.Context;
import android.content.Intent;
import android.content.SharedPreferences;
import android.content.pm.PackageInfo;
import android.net.Uri;
import android.view.Gravity;
import android.view.ViewGroup;
import android.widget.Button;
import android.widget.LinearLayout;
import android.widget.TextView;

import org.json.JSONObject;

import java.io.ByteArrayOutputStream;
import java.io.InputStream;
import java.lang.ref.WeakReference;
import java.net.HttpURLConnection;
import java.net.URL;
import java.util.Locale;

/**
 * Automatic App Update Pop-up & HTTPS JSON Update Checker.
 * - Shows an automatic "What's New" pop-up after any APK upgrade (offline!).
 * - Automatically checks the HTTPS update.json feed every 3 minutes (never sends vault data!).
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
    private static WeakReference<AlertDialog> activeDialogRef = new WeakReference<>(null);

    public static final long AUTO_SCAN_INTERVAL_MS = 3L * 60L * 1000L; // 3 minutes
    private static final long CHECK_INTERVAL_MS = AUTO_SCAN_INTERVAL_MS;
    private static final int MAX_JSON_BYTES = 64 * 1024;

    public static final String OFFICIAL_FEED_URL =
            "https://raw.githubusercontent.com/krishgabhu187/VaultPass/main/update.json";
    public static final String REPO_URL =
            "https://github.com/krishgabhu187/VaultPass";
    public static final String JSON_TEMPLATE =
            "{\n  \"versionCode\": 19,\n  \"versionName\": \"3.3.0\",\n  \"changelog\": \"• Bug fixes & speed improvements\\n• New security enhancements\",\n  \"apkUrl\": \"https://your-host.example/VaultPass.apk\",\n  \"sha256\": \"<64-char-hex-checksum>\",\n  \"mandatory\": false\n}";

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

    public static void setFeedUrl(Context ctx, String url) {
        prefs(ctx).edit()
                .putString(KEY_FEED_URL, url == null ? "" : url.trim())
                .remove(KEY_CACHED_JSON)
                .putLong(KEY_LAST_CHECK, 0L)
                .apply();
    }

    public static boolean isAutoCheckEnabled(Context ctx) {
        return prefs(ctx).getBoolean(KEY_AUTO_CHECK, true);
    }

    public static void setAutoCheckEnabled(Context ctx, boolean enabled) {
        prefs(ctx).edit().putBoolean(KEY_AUTO_CHECK, enabled).apply();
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
                "Updated to v" + vn,
                "• Fixed Google domain spoofing & generic 3-char token autofill leaks\n• Fixed Autofill security edge case (never fills password into username field)\n• Prevented duplicate stacked update pop-ups & missing SAF picker crashes\n• Fixed PIN/Pattern double-submit races, clock-jump lockouts & UI smoothness",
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

    /** Automatic background check (throttled to 3 min via OFFICIAL_FEED_URL). */
    public static void maybeAutoCheck(Activity activity) {
        if (activity.isFinishing() || activity.isDestroyed()) return;
        if (!isAutoCheckEnabled(activity)) return;
        String url = getFeedUrl(activity);
        if (url.isEmpty()) return;

        long now = System.currentTimeMillis();
        long last = prefs(activity).getLong(KEY_LAST_CHECK, 0L);
        if (now - last < CHECK_INTERVAL_MS) {
            // Still re-surface cached newer update if user hasn't dismissed it
            UpdateInfo cached = getCachedUpdate(activity);
            if (cached != null && (cached.mandatory || cached.versionCode > prefs(activity).getInt(KEY_DISMISSED_VC, 0))) {
                showUpdateDialog(activity, cached);
            }
            return;
        }
        checkNow(activity, url, false, new CheckCallback() {
            @Override public void onUpdateAvailable(UpdateInfo info) {
                NotificationHelper.postUpdateNotification(activity, info.versionName, info.changelog);
                if (info.mandatory || info.versionCode > prefs(activity).getInt(KEY_DISMISSED_VC, 0)) {
                    showUpdateDialog(activity, info);
                }
            }
            @Override public void onUpToDate() {}
            @Override public void onError(String message) {}
        });
    }

    public static void checkNow(Activity activity, String feedUrl, boolean manual, CheckCallback cb) {
        if (feedUrl == null || feedUrl.trim().isEmpty()) {
            cb.onError("Update feed URL is not configured.");
            return;
        }
        String cleanUrl = feedUrl.trim();
        if (!cleanUrl.toLowerCase(Locale.ROOT).startsWith("https://")) {
            cb.onError("Only secure HTTPS:// URLs are allowed.");
            return;
        }
        new Thread(() -> {
            HttpURLConnection conn = null;
            try {
                URL u = new URL(cleanUrl);
                conn = (HttpURLConnection) u.openConnection();
                conn.setRequestMethod("GET");
                conn.setConnectTimeout(6000);
                conn.setReadTimeout(6000);
                conn.setInstanceFollowRedirects(true);
                conn.setRequestProperty("Accept", "application/json");
                conn.setRequestProperty("User-Agent", "VaultPass/" + installedVersionName(activity));
                int code = conn.getResponseCode();
                if (code != 200) throw new Exception("HTTP " + code);
                // Guard against non-HTTPS redirect
                if (!"https".equalsIgnoreCase(conn.getURL().getProtocol())) {
                    throw new SecurityException("Blocked non-HTTPS redirect");
                }
                String body;
                try (InputStream is = conn.getInputStream();
                     ByteArrayOutputStream bos = new ByteArrayOutputStream()) {
                    byte[] buf = new byte[2048];
                    int n, total = 0;
                    while ((n = is.read(buf)) >= 0) {
                        total += n;
                        if (total > MAX_JSON_BYTES) throw new Exception("Response too large");
                        bos.write(buf, 0, n);
                    }
                    body = bos.toString("UTF-8");
                }
                UpdateInfo info = parseUpdateJson(body);
                int curVc = installedVersionCode(activity);
                prefs(activity).edit()
                        .putLong(KEY_LAST_CHECK, System.currentTimeMillis())
                        .putString(KEY_CACHED_JSON, info.versionCode > curVc ? body : "")
                        .apply();
                activity.runOnUiThread(() -> {
                    if (info.versionCode > curVc) {
                        if (!activity.isFinishing() && !activity.isDestroyed()) {
                            cb.onUpdateAvailable(info);
                        } else {
                            NotificationHelper.postUpdateNotification(activity, info.versionName, info.changelog);
                        }
                    } else if (!activity.isFinishing() && !activity.isDestroyed()) {
                        cb.onUpToDate();
                    }
                });
            } catch (Throwable t) {
                activity.runOnUiThread(() -> {
                    if (!activity.isFinishing() && !activity.isDestroyed()) {
                        cb.onError(manual ? ("Update check failed: " + t.getMessage()) : "");
                    }
                });
            } finally {
                if (conn != null) conn.disconnect();
            }
        }).start();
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
        if (!url.isEmpty() && !url.toLowerCase(Locale.ROOT).startsWith("https://")) {
            url = "";
        }
        return new UpdateInfo(vc, vn, cl, url, sha, mand);
    }

    public static void showUpdateDialog(Activity activity, UpdateInfo info) {
        if (activity.isFinishing() || activity.isDestroyed()) return;
        showStyledPopup(
                activity,
                "Update Available · v" + info.versionName,
                info.changelog,
                info,
                info.mandatory,
                false
        );
    }

    public static void showPreviewPopup(Activity activity) {
        UpdateInfo sample = new UpdateInfo(
                installedVersionCode(activity) + 1,
                "3.3.0 (Demo)",
                "• New automatic update pop-up preview!\n• Real updates scan automatically every 3 minutes via GitHub.",
                "",
                false
        );
        showStyledPopup(activity, "Update Available · v" + sample.versionName, sample.changelog, sample, false, false);
    }

    private static void showStyledPopup(Activity activity, String heading, String notes,
                                        UpdateInfo info, boolean mandatory, boolean isWhatsNew) {
        if (activity.isFinishing() || activity.isDestroyed()) return;
        AlertDialog existing = activeDialogRef.get();
        if (existing != null && existing.isShowing()) return;
        boolean canDismiss = !mandatory || info == null || info.apkUrl.isEmpty();
        LinearLayout card = UiHelper.card(activity, UiHelper.SURFACE, UiHelper.STROKE_BRIGHT, 20, 22);
        TextView badge = UiHelper.badge(
                activity,
                isWhatsNew ? "WHAT'S NEW" : (mandatory ? "REQUIRED UPDATE" : "UPDATE AVAILABLE"),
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
            TextView shaTv = UiHelper.label(activity, "SHA-256: " + shortSha, 11, UiHelper.OK, true);
            shaTv.setTypeface(android.graphics.Typeface.MONOSPACE, android.graphics.Typeface.BOLD);
            card.addView(shaTv, UiHelper.lpMatchWrap(activity, 0, 12));
        }

        AlertDialog dialog = new AlertDialog.Builder(activity, android.R.style.Theme_Material_Dialog_Alert)
                .setView(card)
                .setCancelable(canDismiss)
                .create();
        dialog.setOnDismissListener(d -> {
            AlertDialog cur = activeDialogRef.get();
            if (cur == dialog) activeDialogRef.clear();
        });
        if (dialog.getWindow() != null) {
            dialog.getWindow().setBackgroundDrawableResource(android.R.color.transparent);
        }

        LinearLayout btns = new LinearLayout(activity);
        btns.setOrientation(LinearLayout.HORIZONTAL);
        btns.setGravity(Gravity.CENTER_VERTICAL);

        if (isWhatsNew) {
            Button ok = UiHelper.primaryButton(activity, "Awesome!");
            ok.setOnClickListener(v -> dialog.dismiss());
            btns.addView(ok, new LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT));
        } else {
            if (!mandatory) {
                Button later = UiHelper.secondaryButton(activity, "Later");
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
            Button update = UiHelper.primaryButton(activity, (info != null && !info.apkUrl.isEmpty()) ? "Update" : "OK, Got It");
            update.setOnClickListener(v -> {
                if (info != null && !info.apkUrl.isEmpty()) {
                    try {
                        VaultApp.suppressNextBackgroundLock();
                        activity.startActivity(new Intent(Intent.ACTION_VIEW, Uri.parse(info.apkUrl)));
                    } catch (Throwable t) {
                        VaultApp.clearSuppressedLock();
                        UiHelper.toast(activity, "Could not open download link");
                    }
                }
                if (canDismiss) dialog.dismiss();
            });
            btns.addView(update, new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f));
        }
        card.addView(btns);
        activeDialogRef = new WeakReference<>(dialog);
        dialog.show();
        AnimHelper.entranceRise(card, 0, 20, 0.93f);
    }
}
