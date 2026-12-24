package com.vaultpass.app;

import android.app.Activity;
import android.app.AlertDialog;
import android.content.Intent;
import android.graphics.Color;
import android.graphics.Typeface;
import android.net.Uri;
import android.os.Bundle;
import android.os.Handler;
import android.os.Looper;
import android.text.TextUtils;
import android.view.Gravity;
import android.view.View;
import android.view.ViewGroup;
import android.widget.Button;
import android.widget.FrameLayout;
import android.widget.ImageButton;
import android.widget.ImageView;
import android.widget.LinearLayout;
import android.widget.ScrollView;
import android.widget.TextView;

import java.text.SimpleDateFormat;
import java.util.Date;
import java.util.Locale;

/**
 * 4.7 Entry Detail Screen (T3 Template).
 * Large header, grouped credential cards, Password reveal crossfade,
 * live TOTP countdown ring (amber/coral warning pulse in last 5s),
 * Website/Linked App launchers, Notes, 5-password History, sticky Share/Edit/Delete bar.
 */
public class EntryDetailActivity extends Activity {
    public static final String EXTRA_ENTRY_ID = "entry_id";

    private String entryId = "";
    private VaultEntry entry;
    private boolean pwShown = false;
    private TextView pwValueTv;
    private TextView totpCodeTv;
    private AnimHelper.CountdownRingView totpRing;
    private final Handler totpHandler = new Handler(Looper.getMainLooper());
    private long lastTotpCounter = -1L;

    private final Runnable totpTicker = new Runnable() {
        @Override public void run() {
            if (isFinishing() || isDestroyed() || entry == null || !entry.hasValidTotp()) return;
            TotpHelper.Spec spec = TotpHelper.parse(entry.totpSecret);
            if (spec == null) return;
            long nowSec = System.currentTimeMillis() / 1000L;
            long counter = nowSec / spec.period;
            int rem = (int) (spec.period - (nowSec % spec.period));
            if (totpRing != null) {
                totpRing.setRemaining(rem, spec.period);
            }
            if (totpCodeTv != null && counter != lastTotpCounter) {
                String code = TotpHelper.generate(spec, nowSec);
                if (code != null) {
                    String spaced = TotpHelper.formatSpaced(code);
                    if (!spaced.equals(totpCodeTv.getText().toString())) {
                        AnimHelper.revealCrossfade(totpCodeTv, spaced, rem <= 5 ? UiHelper.DANGER : UiHelper.TEXT);
                    }
                }
            }
            if (totpCodeTv != null) {
                totpCodeTv.setTextColor(rem <= 5 ? UiHelper.DANGER : UiHelper.TEXT);
            }
            lastTotpCounter = counter;
            totpHandler.postDelayed(this, 1000L);
        }
    };

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        ThemeTokens.sync(this);
        ThemeTokens.applySystemBars(this);
        AnimHelper.applyPushTransition(this);
        UiHelper.applySecureFlag(this);

        if (!VaultSession.isUnlocked(this)) {
            finish();
            return;
        }
        entryId = getIntent().getStringExtra(EXTRA_ENTRY_ID);
        entry = VaultSession.findById(this, entryId);
        if (entry == null) {
            finish();
        }
    }

    @Override
    protected void onResume() {
        super.onResume();
        ThemeTokens.sync(this);
        ThemeTokens.applySystemBars(this);
        if (!VaultSession.isUnlocked(this)) {
            finish();
            return;
        }
        VaultSession.touch();
        VaultEntry refreshed = VaultSession.findById(this, entryId);
        if (refreshed == null) {
            finish();
            return;
        }
        entry = refreshed;
        pwShown = false;
        buildUi();
        if (entry.hasValidTotp()) {
            totpHandler.removeCallbacks(totpTicker);
            lastTotpCounter = -1L;
            totpHandler.post(totpTicker);
        }
    }

    @Override
    protected void onPause() {
        totpHandler.removeCallbacks(totpTicker);
        super.onPause();
    }

    @Override
    protected void onDestroy() {
        totpHandler.removeCallbacks(totpTicker);
        super.onDestroy();
    }

    private void buildUi() {
        boolean hi = Lang.isHindi(this);
        FrameLayout bgStack = new FrameLayout(this);
        bgStack.setBackgroundColor(UiHelper.BG);
        bgStack.addView(new AnimHelper.LiquidAuroraView(this), new FrameLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.MATCH_PARENT));
        bgStack.addView(new AnimHelper.AmbientParticlesView(this), new FrameLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.MATCH_PARENT));

        LinearLayout root = new LinearLayout(this);
        root.setOrientation(LinearLayout.VERTICAL);
        UiHelper.applySystemBarInsets(root, true);

        // Top Bar
        LinearLayout top = new LinearLayout(this);
        top.setOrientation(LinearLayout.HORIZONTAL);
        top.setGravity(Gravity.CENTER_VERTICAL);
        top.setPadding(UiHelper.dp(this, 14), UiHelper.dp(this, 10), UiHelper.dp(this, 14), UiHelper.dp(this, 6));

        ImageButton back = UiHelper.iconButton(this, R.drawable.ic_back, UiHelper.TEXT, UiHelper.SURFACE, 44);
        back.setContentDescription(Lang.tr(this, "Back", "वापस", "પાછા"));
        back.setOnClickListener(v -> {
            finish();
            AnimHelper.applyPopTransition(this);
        });
        top.addView(back);
        top.addView(new View(this), new LinearLayout.LayoutParams(0, 1, 1f));

        ImageButton starBtn = UiHelper.iconButton(this,
                entry.favorite ? R.drawable.ic_star_filled : R.drawable.ic_star,
                entry.favorite ? UiHelper.WARN : UiHelper.TEXT_SEC,
                entry.favorite ? UiHelper.WARN_SOFT : UiHelper.SURFACE, 44);
        starBtn.setContentDescription(Lang.tr(this, "Toggle pin", "पिन बदलें", "પિન બદલો"));
        starBtn.setOnClickListener(v -> {
            final boolean prevFav = entry.favorite;
            final boolean nextFav = !prevFav;
            entry.favorite = nextFav;
            starBtn.setImageResource(nextFav ? R.drawable.ic_star_filled : R.drawable.ic_star);
            starBtn.setColorFilter(nextFav ? UiHelper.WARN : UiHelper.TEXT_SEC);
            starBtn.setBackground(UiHelper.rippleRect(
                    nextFav ? UiHelper.WARN_SOFT : UiHelper.SURFACE,
                    nextFav ? 0x55FBBF24 : UiHelper.STROKE, 1, this, 22));
            AnimHelper.starPop(starBtn, nextFav);
            if (nextFav) AnimHelper.fireSparkles(starBtn, UiHelper.WARN);
            final VaultEntry snapshot = entry.copy();
            AppExecutors.DISK.execute(() -> {
                try {
                    VaultSession.upsertEntry(this, snapshot);
                } catch (Exception ex) {
                    runOnUiThread(() -> {
                        if (isFinishing() || isDestroyed()) return;
                        entry.favorite = prevFav;
                        starBtn.setImageResource(prevFav ? R.drawable.ic_star_filled : R.drawable.ic_star);
                        starBtn.setColorFilter(prevFav ? UiHelper.WARN : UiHelper.TEXT_SEC);
                        starBtn.setBackground(UiHelper.rippleRect(
                                prevFav ? UiHelper.WARN_SOFT : UiHelper.SURFACE,
                                prevFav ? 0x55FBBF24 : UiHelper.STROKE, 1, this, 22));
                        UiHelper.toast(this, Lang.tr(this, "Could not update pin", "पिन अपडेट नहीं हुआ", "પિન અપડેટ ન થયું"));
                    });
                }
            });
        });
        top.addView(starBtn);

        ImageButton delBtn = UiHelper.iconButton(this, R.drawable.ic_trash, UiHelper.DANGER, UiHelper.DANGER_SOFT, 44);
        delBtn.setContentDescription(Lang.tr(this, "Delete", "हटाएँ", "કાઢી નાખો"));
        LinearLayout.LayoutParams dlp = new LinearLayout.LayoutParams(UiHelper.dp(this, 44), UiHelper.dp(this, 44));
        dlp.setMarginStart(UiHelper.dp(this, 8));
        delBtn.setOnClickListener(v -> confirmDelete());
        top.addView(delBtn, dlp);
        root.addView(top);

        ScrollView scroll = new ScrollView(this);
        scroll.setVerticalScrollBarEnabled(false);
        LinearLayout content = new LinearLayout(this);
        content.setOrientation(LinearLayout.VERTICAL);
        content.setPadding(UiHelper.dp(this, 16), UiHelper.dp(this, 8), UiHelper.dp(this, 16), UiHelper.dp(this, 100));
        scroll.addView(content);
        root.addView(scroll, new LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, 0, 1f));

        // Large T3 Header with Avatar + Category badge
        LinearLayout hdr = new LinearLayout(this);
        hdr.setOrientation(LinearLayout.VERTICAL);
        hdr.setGravity(Gravity.CENTER_HORIZONTAL);
        TextView av = UiHelper.avatar(this, entry.title, 68);
        av.setTransitionName("vp_avatar_" + entry.id);
        hdr.addView(av);

        TextView titleTv = UiHelper.label(this, entry.title, 26, UiHelper.TEXT, true);
        titleTv.setLetterSpacing(-0.025f);
        titleTv.setGravity(Gravity.CENTER);
        titleTv.setTransitionName("vp_title_" + entry.id);
        hdr.addView(titleTv, UiHelper.lpMatchWrap(this, 12, 4));

        LinearLayout chipRow = new LinearLayout(this);
        chipRow.setOrientation(LinearLayout.HORIZONTAL);
        chipRow.setGravity(Gravity.CENTER);
        String cat = (entry.category == null || entry.category.isEmpty()) ? VaultEntry.CAT_LOGIN : entry.category;
        chipRow.addView(UiHelper.badge(this, Lang.categoryLabel(this, cat), UiHelper.ACCENT_LIGHT, UiHelper.ACCENT_SOFT, 0));
        if (entry.isWeakPassword()) {
            TextView wb = UiHelper.badge(this, Lang.tr(this, "WEAK", "कमज़ोर", "નબળો"), UiHelper.WARN, UiHelper.WARN_SOFT, 0);
            LinearLayout.LayoutParams wlp = new LinearLayout.LayoutParams(
                    ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.WRAP_CONTENT);
            wlp.setMarginStart(UiHelper.dp(this, 6));
            chipRow.addView(wb, wlp);
        }
        hdr.addView(chipRow);
        content.addView(hdr, UiHelper.lpMatchWrap(this, 0, 20));
        AnimHelper.entranceRise(hdr, 0, 16, 0.94f);

        // Credentials Group Card
        LinearLayout credGroup = UiHelper.groupedCard(this);
        boolean addedCred = false;
        if (entry.username != null && !entry.username.isEmpty()) {
            credGroup.addView(detailCopyRow(
                    Lang.tr(this, "USERNAME / EMAIL", "यूज़रनेम / ईमेल", "યુઝરનેમ / ઇમેઇલ"),
                    entry.username, false, false));
            addedCred = true;
        }
        if (entry.password != null && !entry.password.isEmpty()) {
            if (addedCred) credGroup.addView(UiHelper.insetDivider(this, 16));
            credGroup.addView(buildPasswordRow(hi));
            addedCred = true;
        }
        if (addedCred) {
            content.addView(credGroup, UiHelper.lpMatchWrap(this, 0, 12));
            AnimHelper.staggerSection(credGroup, 0);
        }

        // Live TOTP / 2FA Card (when present)
        if (entry.hasValidTotp()) {
            LinearLayout totpCard = UiHelper.card(this, UiHelper.SURFACE, UiHelper.STROKE, 20, 16);
            LinearLayout row = new LinearLayout(this);
            row.setOrientation(LinearLayout.HORIZONTAL);
            row.setGravity(Gravity.CENTER_VERTICAL);

            LinearLayout col = new LinearLayout(this);
            col.setOrientation(LinearLayout.VERTICAL);
            col.addView(UiHelper.label(this, "2FA / TOTP", 11, UiHelper.TEXT_MUTED, true));
            String code = TotpHelper.currentCode(entry.totpSecret);
            totpCodeTv = UiHelper.label(this, TotpHelper.formatSpaced(code), 28, UiHelper.TEXT, true);
            totpCodeTv.setTypeface(Typeface.MONOSPACE, Typeface.BOLD);
            totpCodeTv.setLetterSpacing(0.08f);
            col.addView(totpCodeTv, UiHelper.lpMatchWrap(this, 3, 0));
            row.addView(col, new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f));

            totpRing = new AnimHelper.CountdownRingView(this);
            totpRing.setRemaining(TotpHelper.secondsRemaining(entry.totpSecret),
                    TotpHelper.periodSeconds(entry.totpSecret));
            LinearLayout.LayoutParams rlp = new LinearLayout.LayoutParams(UiHelper.dp(this, 44), UiHelper.dp(this, 44));
            rlp.setMarginEnd(UiHelper.dp(this, 10));
            row.addView(totpRing, rlp);

            ImageButton cpTotp = UiHelper.iconButton(this, R.drawable.ic_copy, UiHelper.ACCENT_LIGHT, UiHelper.ACCENT_SOFT, 44);
            cpTotp.setContentDescription(Lang.tr(this, "Copy 2FA code", "OTP कॉपी करें", "OTP કોપી કરો"));
            cpTotp.setOnClickListener(v -> {
                String c = TotpHelper.currentCode(entry.totpSecret);
                if (c != null && !c.isEmpty()) {
                    UiHelper.copyToClipboard(this, Lang.tr(this, "2FA code", "OTP कोड", "OTP કોડ"), c, true);
                    AnimHelper.flashCopyCheck(cpTotp, R.drawable.ic_copy, UiHelper.ACCENT_LIGHT);
                }
            });
            row.addView(cpTotp);
            totpCard.addView(row);
            content.addView(totpCard, UiHelper.lpMatchWrap(this, 0, 12));
            AnimHelper.staggerSection(totpCard, 1);
        }

        // Website / Linked App / Notes Group
        boolean hasMeta = (entry.url != null && !entry.url.isEmpty())
                || (entry.packageName != null && !entry.packageName.isEmpty())
                || (entry.notes != null && !entry.notes.isEmpty());
        if (hasMeta) {
            LinearLayout metaGroup = UiHelper.groupedCard(this);
            int added = 0;
            if (entry.url != null && !entry.url.isEmpty()) {
                LinearLayout row = UiHelper.actionRow(this, R.drawable.ic_shield_mono, UiHelper.ACCENT_LIGHT, UiHelper.ACCENT_SOFT,
                        Lang.tr(this, "Website", "वेबसाइट", "વેબસાઇટ"), entry.url, Lang.tr(this, "Open", "खोलें", "ખોલો"), true, v -> {
                            try {
                                String rawUrl = entry.url.trim();
                                String lower = rawUrl.toLowerCase(Locale.ROOT);
                                String u = (lower.startsWith("http://") || lower.startsWith("https://"))
                                        ? rawUrl : ("https://" + rawUrl);
                                VaultApp.suppressNextBackgroundLock();
                                startActivity(new Intent(Intent.ACTION_VIEW, Uri.parse(u)));
                            } catch (Throwable t) {
                                VaultApp.clearSuppressedLock();
                                UiHelper.toast(this, Lang.tr(this, "Could not open website", "वेबसाइट नहीं खुली", "વેબસાઇટ ન ખુલી"));
                            }
                        });
                metaGroup.addView(row);
                added++;
            }
            if (entry.packageName != null && !entry.packageName.isEmpty()) {
                if (added > 0) metaGroup.addView(UiHelper.insetDivider(this, 58));
                LinearLayout row = UiHelper.actionRow(this, R.drawable.ic_apps, UiHelper.INDIGO, UiHelper.ACCENT_SOFT,
                        Lang.tr(this, "Linked App", "लिंक्ड ऐप", "લિંક્ડ એપ"), entry.packageName, Lang.tr(this, "Launch", "खोलें", "ખોલો"), true, v -> {
                            try {
                                Intent li = getPackageManager().getLaunchIntentForPackage(entry.packageName);
                                if (li != null) { VaultApp.suppressNextBackgroundLock(); startActivity(li); }
                                else UiHelper.toast(this, Lang.tr(this, "App not found", "ऐप नहीं मिला", "એપ મળી નથી"));
                            } catch (Throwable t) {
                                VaultApp.clearSuppressedLock();
                                UiHelper.toast(this, Lang.tr(this, "Could not launch app", "ऐप नहीं खुला", "એપ ન ખુલી"));
                            }
                        });
                metaGroup.addView(row);
                added++;
            }
            if (entry.notes != null && !entry.notes.isEmpty()) {
                if (added > 0) metaGroup.addView(UiHelper.insetDivider(this, 16));
                LinearLayout noteBox = new LinearLayout(this);
                noteBox.setOrientation(LinearLayout.VERTICAL);
                noteBox.setPadding(UiHelper.dp(this, 16), UiHelper.dp(this, 12), UiHelper.dp(this, 16), UiHelper.dp(this, 14));
                noteBox.addView(UiHelper.label(this, Lang.tr(this, "NOTES", "नोट्स", "નોંધ"), 11, UiHelper.TEXT_MUTED, true));
                TextView nt = UiHelper.label(this, entry.notes, 14, UiHelper.TEXT, false);
                nt.setTextIsSelectable(true);
                nt.setLineSpacing(UiHelper.dp(this, 3), 1f);
                noteBox.addView(nt, UiHelper.lpMatchWrap(this, 4, 0));
                metaGroup.addView(noteBox);
            }
            content.addView(metaGroup, UiHelper.lpMatchWrap(this, 0, 12));
            AnimHelper.staggerSection(metaGroup, 2);
        }

        // Password History (last 5)
        if (entry.passwordHistory != null && !entry.passwordHistory.isEmpty()) {
            LinearLayout histGroup = UiHelper.groupedCard(this);
            histGroup.addView(UiHelper.actionRow(this, R.drawable.ic_history, UiHelper.ACCENT_LIGHT, UiHelper.ACCENT_SOFT,
                    Lang.tr(this,
                            "Password History (" + entry.passwordHistory.size() + ")",
                            "पुराने पासवर्ड (" + entry.passwordHistory.size() + ")",
                            "જૂના પાસવર્ડ (" + entry.passwordHistory.size() + ")"),
                    Lang.tr(this, "View or copy previous passwords", "पिछले 5 पासवर्ड देखें या कॉपी करें", "છેલ્લા 5 પાસવર્ડ જુઓ કે કોપી કરો"),
                    null, true, v -> showHistorySheet(hi)));
            content.addView(histGroup, UiHelper.lpMatchWrap(this, 0, 12));
            AnimHelper.staggerSection(histGroup, 3);
        }

        // Metadata timestamp
        if (entry.updatedAt > 0) {
            String ts = new SimpleDateFormat("dd MMM yyyy, HH:mm", Locale.getDefault()).format(new Date(entry.updatedAt));
            TextView upTv = UiHelper.label(this,
                    Lang.tr(this, "Updated: ", "आख़िरी बदलाव: ", "છેલ્લો ફેરફાર: ") + ts, 12, UiHelper.TEXT_MUTED, false);
            upTv.setGravity(Gravity.CENTER);
            content.addView(upTv, UiHelper.lpMatchWrap(this, 6, 0));
        }

        // Sticky Bottom Action Bar (translucent backdrop — never apply blur directly to foreground buttons!)
        LinearLayout sticky = new LinearLayout(this);
        sticky.setOrientation(LinearLayout.HORIZONTAL);
        sticky.setPadding(UiHelper.dp(this, 16), UiHelper.dp(this, 10), UiHelper.dp(this, 16), UiHelper.dp(this, 16));
        sticky.setBackgroundColor(UiHelper.isDark() ? 0xEC05070D : 0xF2F2F2F7);

        Button shareBtn = UiHelper.secondaryButton(this, Lang.tr(this, "Share E2E", "E2E शेयर", "E2E શેર"));
        shareBtn.setOnClickListener(v -> MainActivity.showShareE2eDialog(this, entry));
        Button editBtn = UiHelper.primaryButton(this, Lang.tr(this, "Edit", "बदलें", "ફેરફાર"));
        editBtn.setOnClickListener(v -> {
            Intent i = new Intent(this, EditEntryActivity.class);
            i.putExtra(EditEntryActivity.EXTRA_ENTRY_ID, entry.id);
            startActivity(i);
        });
        LinearLayout.LayoutParams slp = new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f);
        slp.setMarginEnd(UiHelper.dp(this, 10));
        sticky.addView(shareBtn, slp);
        sticky.addView(editBtn, new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1.3f));
        root.addView(sticky);

        bgStack.addView(root, new FrameLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.MATCH_PARENT));
        setContentView(bgStack);
    }

    private LinearLayout detailCopyRow(String cap, String val, boolean mono, boolean sensitive) {
        LinearLayout row = new LinearLayout(this);
        row.setOrientation(LinearLayout.HORIZONTAL);
        row.setGravity(Gravity.CENTER_VERTICAL);
        row.setPadding(UiHelper.dp(this, 16), UiHelper.dp(this, 13), UiHelper.dp(this, 12), UiHelper.dp(this, 13));
        LinearLayout col = new LinearLayout(this);
        col.setOrientation(LinearLayout.VERTICAL);
        col.addView(UiHelper.label(this, cap, 11, UiHelper.TEXT_MUTED, true));
        TextView vTv = UiHelper.label(this, val, 15, UiHelper.TEXT, false);
        if (mono) vTv.setTypeface(Typeface.MONOSPACE);
        vTv.setTextIsSelectable(true);
        col.addView(vTv, UiHelper.lpMatchWrap(this, 2, 0));
        row.addView(col, new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f));
        ImageButton cp = UiHelper.iconButton(this, R.drawable.ic_copy, UiHelper.ACCENT_LIGHT, UiHelper.ACCENT_SOFT, 42);
        cp.setContentDescription(Lang.tr(this, "Copy " + cap, cap + " कॉपी करें", cap + " કોપી કરો"));
        cp.setOnClickListener(v -> {
            UiHelper.copyToClipboard(this, cap, val, sensitive);
            AnimHelper.flashCopyCheck(cp, R.drawable.ic_copy, UiHelper.ACCENT_LIGHT);
            AnimHelper.fireSparkles(cp, UiHelper.OK);
        });
        row.addView(cp);
        return row;
    }

    private LinearLayout buildPasswordRow(boolean hi) {
        LinearLayout row = new LinearLayout(this);
        row.setOrientation(LinearLayout.HORIZONTAL);
        row.setGravity(Gravity.CENTER_VERTICAL);
        row.setPadding(UiHelper.dp(this, 16), UiHelper.dp(this, 13), UiHelper.dp(this, 12), UiHelper.dp(this, 13));
        LinearLayout col = new LinearLayout(this);
        col.setOrientation(LinearLayout.VERTICAL);
        col.addView(UiHelper.label(this, Lang.tr(this, "PASSWORD", "पासवर्ड", "પાસવર્ડ"), 11, UiHelper.TEXT_MUTED, true));
        pwValueTv = UiHelper.label(this, maskedDots(entry.password.length()), 16, UiHelper.TEXT, true);
        pwValueTv.setTypeface(Typeface.MONOSPACE, Typeface.BOLD);
        pwValueTv.setEllipsize(TextUtils.TruncateAt.END);
        col.addView(pwValueTv, UiHelper.lpMatchWrap(this, 2, 0));
        row.addView(col, new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f));

        ImageButton eye = UiHelper.iconButton(this, R.drawable.ic_eye, UiHelper.TEXT_SEC, UiHelper.SURFACE2, 42);
        eye.setContentDescription(Lang.tr(this, "Reveal password", "पासवर्ड दिखाएँ/छिपाएँ", "પાસવર્ડ બતાવો/છુપાવો"));
        eye.setOnClickListener(v -> {
            pwShown = !pwShown;
            eye.setImageResource(pwShown ? R.drawable.ic_eye_off : R.drawable.ic_eye);
            eye.setColorFilter(pwShown ? UiHelper.ACCENT_LIGHT : UiHelper.TEXT_SEC);
            AnimHelper.revealCrossfade(pwValueTv,
                    pwShown ? AnimHelper.colorizePassword(entry.password) : maskedDots(entry.password.length()));
        });
        LinearLayout.LayoutParams elp = new LinearLayout.LayoutParams(UiHelper.dp(this, 42), UiHelper.dp(this, 42));
        elp.setMarginEnd(UiHelper.dp(this, 6));
        row.addView(eye, elp);

        ImageButton cp = UiHelper.iconButton(this, R.drawable.ic_copy, UiHelper.ACCENT_LIGHT, UiHelper.ACCENT_SOFT, 42);
        cp.setContentDescription(Lang.tr(this, "Copy password", "पासवर्ड कॉपी करें", "પાસવર્ડ કોપી કરો"));
        cp.setOnClickListener(v -> {
            UiHelper.copyToClipboard(this, Lang.tr(this, entry.title + " password", entry.title + " पासवर्ड", entry.title + " પાસવર્ડ"), entry.password, true);
            AnimHelper.flashCopyCheck(cp, R.drawable.ic_copy, UiHelper.ACCENT_LIGHT);
            AnimHelper.fireSparkles(cp, UiHelper.OK);
        });
        row.addView(cp);
        return row;
    }

    private void showHistorySheet(boolean hi) {
        SimpleDateFormat fmt = new SimpleDateFormat("dd MMM yyyy, HH:mm", Locale.getDefault());
        LinearLayout sheet = UiHelper.glassModalCard(this, 28, 20);
        sheet.addView(UiHelper.sheetHandle(this));
        sheet.addView(UiHelper.label(this, Lang.tr(this, "Password History", "पुराने पासवर्ड", "જૂના પાસવર્ડ"), 20, UiHelper.TEXT, true),
                UiHelper.lpMatchWrap(this, 4, 12));
        LinearLayout list = UiHelper.groupedCard(this);
        final AlertDialog[] ref = new AlertDialog[1];
        for (int i = 0; i < entry.passwordHistory.size(); i++) {
            VaultEntry.HistoryItem hiItem = entry.passwordHistory.get(i);
            if (i > 0) list.addView(UiHelper.insetDivider(this, 16));
            String when = hiItem.changedAt > 0 ? fmt.format(new Date(hiItem.changedAt)) : Lang.tr(this, "Previous", "पुराना", "જૂનો");
            list.addView(detailCopyRow(when, hiItem.password, true, true));
        }
        int maxH = Math.round(getResources().getDisplayMetrics().heightPixels * 0.56f);
        ScrollView histScroll = new ScrollView(this);
        histScroll.setVerticalScrollBarEnabled(false);
        histScroll.addView(list);
        sheet.addView(histScroll, new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, Math.min(maxH, UiHelper.dp(this, 380))));
        Button done = UiHelper.primaryButton(this, Lang.tr(this, "Done", "हो गया", "થઈ ગયું"));
        LinearLayout.LayoutParams dLp = UiHelper.lpMatchWrap(this, 14, 0);
        done.setOnClickListener(v -> { if (ref[0] != null) ref[0].dismiss(); });
        sheet.addView(done, dLp);
        ref[0] = UiHelper.showGlassSheet(this, sheet, true);
    }

    private void confirmDelete() {
        boolean hi = Lang.isHindi(this);
        UiHelper.showGlassConfirm(this,
                Lang.tr(this, "Danger Zone", "सावधान", "સાવધાન"),
                Lang.tr(this, "Delete \"" + entry.title + "\"?", "हटाएँ \"" + entry.title + "\"?", "\"" + entry.title + "\" કાઢી નાખવું છે?"),
                Lang.tr(this, "This removes the login permanently from your vault.", "यह लॉगिन वॉल्ट से हमेशा के लिए हट जाएगा।", "આ લૉગિન વૉલ્ટમાંથી કાયમ માટે દૂર થઈ જશે."),
                Lang.tr(this, "Delete", "हटाएँ", "કાઢી નાખો"), true, () -> {
                    AppExecutors.DISK.execute(() -> {
                        try {
                            VaultSession.deleteEntry(this, entry.id);
                            runOnUiThread(() -> {
                                if (isFinishing() || isDestroyed()) return;
                                UiHelper.toast(this, Lang.tr(this, "Deleted", "हटा दिया गया", "કાઢી નાખ્યું"));
                                finish();
                                AnimHelper.applyPopTransition(this);
                            });
                        } catch (Exception e) {
                            runOnUiThread(() -> {
                                if (isFinishing() || isDestroyed()) return;
                                UiHelper.toast(this, Lang.tr(this, "Delete failed", "हटाना विफल", "કાઢવામાં નિષ્ફળ"));
                            });
                        }
                    });
                });
    }

    private static String maskedDots(int len) {
        int n = Math.max(6, Math.min(18, len));
        StringBuilder sb = new StringBuilder(n);
        for (int i = 0; i < n; i++) sb.append('•');
        return sb.toString();
    }
}
