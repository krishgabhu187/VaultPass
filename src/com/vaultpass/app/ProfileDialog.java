package com.vaultpass.app;

import android.app.Activity;
import android.app.AlertDialog;
import android.graphics.Color;
import android.graphics.Typeface;
import android.text.InputType;
import android.view.Gravity;
import android.view.View;
import android.view.ViewGroup;
import android.widget.Button;
import android.widget.EditText;
import android.widget.FrameLayout;
import android.widget.LinearLayout;
import android.widget.ScrollView;
import android.widget.TextView;

/**
 * 4.12 Local Profile Sheet — edit local avatar color, display name & email.
 * Offline by default ("बिना login"); Sign Out clears only local profile fields, never vault data.
 * Transparently documents optional Google Sign-In (Credential Manager) setup requirements.
 */
public final class ProfileDialog {
    private static final int[][] AVATAR_COLORS = {
            {0xFF3B82F6, 0xFF1D4ED8},
            {0xFF6366F1, 0xFF4338CA},
            {0xFF0EA5E9, 0xFF0369A1},
            {0xFF10B981, 0xFF047857},
            {0xFF8B5CF6, 0xFF6D28D9},
            {0xFFD97706, 0xFFB45309},
            {0xFFE11D48, 0xFFBE123C}
    };

    private ProfileDialog() {}

    public static void show(Activity a, Runnable onUpdated) {
        if (a.isFinishing() || a.isDestroyed()) return;
        ThemeTokens.sync(a);
        boolean hi = Lang.isHindi(a);

        String savedName = ThemeTokens.getProfileName(a);
        String savedEmail = ThemeTokens.getProfileEmail(a);
        final int[] colorIdx = {Math.floorMod(ThemeTokens.getProfileColorIndex(a), AVATAR_COLORS.length)};

        LinearLayout sheet = UiHelper.glassModalCard(a, 28, 22);
        sheet.addView(UiHelper.sheetHandle(a));

        ScrollView sv = new ScrollView(a);
        sv.setVerticalScrollBarEnabled(false);
        LinearLayout body = new LinearLayout(a);
        body.setOrientation(LinearLayout.VERTICAL);
        sv.addView(body);

        TextView ey = UiHelper.label(a, Lang.tr(a, "LOCAL PROFILE", "लोकल प्रोफ़ाइल", "લોકલ પ્રોફાઇલ"), 11, UiHelper.ACCENT_LIGHT, true);
        ey.setLetterSpacing(0.12f);
        body.addView(ey);
        body.addView(UiHelper.label(a, Lang.tr(a, "Vault Profile", "आपकी प्रोफ़ाइल", "તમારી પ્રોફાઇલ"), 22, UiHelper.TEXT, true),
                UiHelper.lpMatchWrap(a, 4, 14));

        // Live preview avatar
        LinearLayout avCenter = new LinearLayout(a);
        avCenter.setOrientation(LinearLayout.VERTICAL);
        avCenter.setGravity(Gravity.CENTER_HORIZONTAL);
        TextView bigAv = new TextView(a);
        bigAv.setTextColor(Color.WHITE);
        bigAv.setTextSize(28);
        bigAv.setTypeface(UiHelper.getFont(a, 700));
        bigAv.setGravity(Gravity.CENTER);
        bigAv.setText(initialOf(savedName));
        bigAv.setBackground(UiHelper.gradientRect(
                AVATAR_COLORS[colorIdx[0]][0], AVATAR_COLORS[colorIdx[0]][1], UiHelper.STROKE_BRIGHT, 1, a, 38));
        avCenter.addView(bigAv, new LinearLayout.LayoutParams(UiHelper.dp(a, 76), UiHelper.dp(a, 76)));
        AnimHelper.popIn(bigAv, 40);

        // Color swatches
        LinearLayout swatches = new LinearLayout(a);
        swatches.setOrientation(LinearLayout.HORIZONTAL);
        swatches.setGravity(Gravity.CENTER);
        final View[] swViews = new View[AVATAR_COLORS.length];
        for (int i = 0; i < AVATAR_COLORS.length; i++) {
            final int idx = i;
            FrameLayout wrap = new FrameLayout(a);
            View dot = new View(a);
            dot.setBackground(UiHelper.gradientRect(
                    AVATAR_COLORS[i][0], AVATAR_COLORS[i][1],
                    i == colorIdx[0] ? UiHelper.TEXT : Color.TRANSPARENT,
                    i == colorIdx[0] ? 2 : 0, a, 16));
            wrap.addView(dot, new FrameLayout.LayoutParams(UiHelper.dp(a, 30), UiHelper.dp(a, 30), Gravity.CENTER));
            wrap.setOnClickListener(v -> {
                colorIdx[0] = idx;
                bigAv.setBackground(UiHelper.gradientRect(
                        AVATAR_COLORS[idx][0], AVATAR_COLORS[idx][1], UiHelper.STROKE_BRIGHT, 1, a, 38));
                AnimHelper.bump(bigAv, 1.12f);
                for (int j = 0; j < swViews.length; j++) {
                    swViews[j].setBackground(UiHelper.gradientRect(
                            AVATAR_COLORS[j][0], AVATAR_COLORS[j][1],
                            j == idx ? UiHelper.TEXT : Color.TRANSPARENT,
                            j == idx ? 2 : 0, a, 16));
                }
            });
            swViews[i] = dot;
            LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(UiHelper.dp(a, 36), UiHelper.dp(a, 36));
            if (i > 0) lp.setMarginStart(UiHelper.dp(a, 6));
            swatches.addView(wrap, lp);
        }
        android.widget.HorizontalScrollView swScroll = new android.widget.HorizontalScrollView(a);
        swScroll.setHorizontalScrollBarEnabled(false);
        swScroll.addView(swatches);
        avCenter.addView(swScroll, UiHelper.lpMatchWrap(a, 12, 14));
        body.addView(avCenter);

        EditText etName = UiHelper.input(a, Lang.tr(a, "Display name", "आपका नाम", "તમારું નામ"),
                InputType.TYPE_CLASS_TEXT | InputType.TYPE_TEXT_FLAG_CAP_WORDS);
        etName.setText(savedName);
        body.addView(UiHelper.glassInputRow(a, etName, R.drawable.ic_user, null), UiHelper.lpMatchWrap(a, 0, 10));

        EditText etEmail = UiHelper.input(a, Lang.tr(a, "Email (optional)", "ईमेल (वैकल्पिक)", "ઇમેઇલ (વૈકલ્પિક)"),
                InputType.TYPE_CLASS_TEXT | InputType.TYPE_TEXT_VARIATION_EMAIL_ADDRESS);
        etEmail.setText(savedEmail);
        body.addView(UiHelper.glassInputRow(a, etEmail, 0, null), UiHelper.lpMatchWrap(a, 0, 14));

        LinearLayout gCard = UiHelper.card(a, UiHelper.ACCENT_SOFT, 0x443B82F6, 16, 14);
        gCard.addView(UiHelper.label(a,
                Lang.tr(a, "Optional: Sign in with Google", "वैकल्पिक: Google से साइन इन", "વૈકલ્પિક: Google થી સાઇન ઇન"),
                13, UiHelper.ACCENT_LIGHT, true));
        TextView gSub = UiHelper.label(a,
                Lang.tr(a,
                        "Currently using Offline Local Profile (no sign-in). Verified Google Sign-In (Credential Manager) requires your OAuth 2.0 Web Client ID plus Gradle/AndroidX build.\n\nIt never unlocks or syncs your vault.\nSHA-1: 5B:3D:19:6B:89:F0:ED:CE:87:BB:73:22:17:97:6C:54:72:45:66:2D",
                        "अभी ऑफ़लाइन प्रोफ़ाइल सक्रिय है। असली Google Sign-In के लिए OAuth Web Client ID और Gradle/AndroidX बिल्ड चाहिए।\n\nयह वॉल्ट को कभी अनलॉक या सिंक नहीं करेगा।\nSHA-1: 5B:3D:19:6B:89:F0:ED:CE:87:BB:73:22:17:97:6C:54:72:45:66:2D",
                        "અત્યારે ઑફલાઇન પ્રોફાઇલ ચાલુ છે. સાચા Google Sign-In માટે OAuth Web Client ID અને Gradle/AndroidX બિલ્ડ જરૂરી છે.\n\nઆ વૉલ્ટને ક્યારેય અનલૉક કે સિંક નહીં કરે.\nSHA-1: 5B:3D:19:6B:89:F0:ED:CE:87:BB:73:22:17:97:6C:54:72:45:66:2D"),
                12, UiHelper.TEXT_SEC, false);
        gSub.setLineSpacing(UiHelper.dp(a, 2), 1f);
        gCard.addView(gSub, UiHelper.lpMatchWrap(a, 5, 0));
        body.addView(gCard, UiHelper.lpMatchWrap(a, 0, 16));

        sheet.addView(sv, new LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, 0, 1f));

        final AlertDialog[] ref = new AlertDialog[1];
        LinearLayout btns = new LinearLayout(a);
        btns.setOrientation(LinearLayout.HORIZONTAL);
        if (!savedName.isEmpty() || !savedEmail.isEmpty() || ThemeTokens.hasProfilePhoto(a)) {
            Button out = UiHelper.dangerButton(a, Lang.tr(a, "Sign Out", "साइन आउट", "સાઇન આઉટ"));
            out.setOnClickListener(v -> {
                ThemeTokens.clearProfile(a);
                UiHelper.toast(a, Lang.tr(a, "Signed out — vault data untouched", "प्रोफ़ाइल हटी — वॉल्ट सुरक्षित है", "પ્રોફાઇલ હટી — વૉલ્ટ સુરક્ષિત છે"));
                if (ref[0] != null) ref[0].dismiss();
                if (onUpdated != null) onUpdated.run();
            });
            LinearLayout.LayoutParams olp = new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f);
            olp.setMarginEnd(UiHelper.dp(a, 8));
            btns.addView(out, olp);
        } else {
            Button cancel = UiHelper.secondaryButton(a, Lang.tr(a, "Cancel", "रद्द करें", "રદ કરો"));
            cancel.setOnClickListener(v -> { if (ref[0] != null) ref[0].dismiss(); });
            LinearLayout.LayoutParams clp = new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f);
            clp.setMarginEnd(UiHelper.dp(a, 8));
            btns.addView(cancel, clp);
        }
        Button save = UiHelper.primaryButton(a, Lang.tr(a, "Save Profile", "सेव करें", "સેવ કરો"));
        save.setOnClickListener(v -> {
            String em = etEmail.getText().toString().trim();
            if (!em.isEmpty() && !android.util.Patterns.EMAIL_ADDRESS.matcher(em).matches()) {
                AnimHelper.shake(etEmail);
                UiHelper.toast(a, Lang.tr(a, "Enter a valid email address", "सही ईमेल पता लिखें", "સાચું ઇમેઇલ સરનામું લખો"));
                return;
            }
            ThemeTokens.saveProfile(a, etName.getText().toString(), em, colorIdx[0]);
            UiHelper.toast(a, Lang.tr(a, "Profile saved", "प्रोफ़ाइल सेव हो गई", "પ્રોફાઇલ સેવ થઈ ગઈ"));
            if (ref[0] != null) ref[0].dismiss();
            if (onUpdated != null) onUpdated.run();
        });
        btns.addView(save, new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1.2f));
        sheet.addView(btns, UiHelper.lpMatchWrap(a, 8, 0));

        ref[0] = UiHelper.showGlassSheet(a, sheet, true);
    }

    public static String initialOf(String name) {
        if (name == null || name.trim().isEmpty()) return "V";
        String t = name.trim();
        return t.substring(0, t.offsetByCodePoints(0, 1)).toUpperCase(java.util.Locale.ROOT);
    }

    public static int[] colorsFor(int idx) {
        return AVATAR_COLORS[Math.floorMod(idx, AVATAR_COLORS.length)];
    }
}
