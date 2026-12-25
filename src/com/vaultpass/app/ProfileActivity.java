package com.vaultpass.app;

import android.app.Activity;
import android.content.Intent;
import android.graphics.Bitmap;
import android.graphics.Color;
import android.graphics.Typeface;
import android.net.Uri;
import android.os.Bundle;
import android.text.InputType;
import android.view.Gravity;
import android.view.View;
import android.view.ViewGroup;
import android.widget.Button;
import android.widget.EditText;
import android.widget.FrameLayout;
import android.widget.ImageButton;
import android.widget.ImageView;
import android.widget.LinearLayout;
import android.widget.ScrollView;
import android.widget.TextView;

import java.text.SimpleDateFormat;
import java.util.Date;
import java.util.List;
import java.util.Locale;

/**
 * 4.12 Standalone Local Profile Screen (T3/T5 Template).
 * - Local circular photo picker (ACTION_OPEN_DOCUMENT, zero storage permission) + Remove Photo
 * - 7 gradient avatar color swatches with live preview & spring sparkle feedback
 * - Display name & email stored strictly offline on device
 * - Sign Out removes ONLY profile display metadata/photo, NEVER wipes vault entries
 * - Transparent optional Google Sign-In setup info with 1-tap SHA-1 copy
 */
public class ProfileActivity extends Activity {
    private static final int REQ_PICK_PHOTO = 310;
    private static final int REQ_PICK_GOOGLE_ACCT = 311;
    private static final String RELEASE_SHA1 = "5B:3D:19:6B:89:F0:ED:CE:87:BB:73:22:17:97:6C:54:72:45:66:2D";

    private int colorIdx = 0;
    private ImageView photoIv;
    private TextView monogramTv;
    private Button removePhotoBtn;
    private EditText etName;
    private EditText etEmail;
    private TextView errEmail;
    private Bitmap cachedPhoto;
    private boolean photoCacheLoaded = false;

    @Override
    protected void attachBaseContext(android.content.Context newBase) {
        super.attachBaseContext(ThemeTokens.wrapFontContext(newBase));
    }

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        ThemeTokens.sync(this);
        ThemeTokens.applySystemBars(this);
        AnimHelper.applyPushTransition(this);
        UiHelper.applySecureFlag(this);
        colorIdx = ThemeTokens.getProfileColorIndex(this);
        buildUi();
    }

    @Override
    protected void onResume() {
        super.onResume();
        ThemeTokens.sync(this);
        ThemeTokens.applySystemBars(this);
        photoCacheLoaded = false;
        refreshAvatarPreview();
    }

    private void buildUi() {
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
        top.setPadding(UiHelper.dp(this, 14), UiHelper.dp(this, 10), UiHelper.dp(this, 14), UiHelper.dp(this, 8));
        ImageButton back = UiHelper.iconButton(this, R.drawable.ic_back, UiHelper.TEXT, UiHelper.SURFACE, 44);
        back.setContentDescription(Lang.tr(this, "Back", "वापस", "પાછા"));
        back.setOnClickListener(v -> { finish(); AnimHelper.applyPopTransition(this); });
        top.addView(back);
        TextView heading = UiHelper.label(this, Lang.tr(this, "Profile", "प्रोफ़ाइल", "પ્રોફાઇલ"), 22, UiHelper.TEXT, true);
        LinearLayout.LayoutParams hlp = new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f);
        hlp.setMarginStart(UiHelper.dp(this, 12));
        top.addView(heading, hlp);
        top.addView(UiHelper.badge(this, Lang.tr(this, "OFFLINE", "ऑफ़लाइन", "ઑફલાઇન"), UiHelper.OK, UiHelper.OK_SOFT, 0));
        root.addView(top);

        ScrollView scroll = new ScrollView(this);
        scroll.setVerticalScrollBarEnabled(false);
        LinearLayout content = new LinearLayout(this);
        content.setOrientation(LinearLayout.VERTICAL);
        content.setPadding(UiHelper.dp(this, 16), UiHelper.dp(this, 8), UiHelper.dp(this, 16), UiHelper.dp(this, 24));
        scroll.addView(content);
        root.addView(scroll, new LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, 0, 1f));

        // Hero Photo / Monogram Card
        LinearLayout hero = UiHelper.card(this, UiHelper.SURFACE, UiHelper.STROKE, 24, 20);
        hero.setGravity(Gravity.CENTER_HORIZONTAL);

        FrameLayout avWrap = new FrameLayout(this);
        avWrap.addView(new AnimHelper.RadarPulseView(this, UiHelper.ACCENT),
                new FrameLayout.LayoutParams(UiHelper.dp(this, 124), UiHelper.dp(this, 124), Gravity.CENTER));
        monogramTv = new TextView(this);
        monogramTv.setTextColor(Color.WHITE);
        monogramTv.setTextSize(34);
        monogramTv.setTypeface(UiHelper.getFont(this, 700));
        monogramTv.setGravity(Gravity.CENTER);
        avWrap.addView(monogramTv, new FrameLayout.LayoutParams(UiHelper.dp(this, 92), UiHelper.dp(this, 92), Gravity.CENTER));

        photoIv = new ImageView(this);
        photoIv.setScaleType(ImageView.ScaleType.CENTER_CROP);
        avWrap.addView(photoIv, new FrameLayout.LayoutParams(UiHelper.dp(this, 92), UiHelper.dp(this, 92), Gravity.CENTER));

        avWrap.setOnClickListener(v -> launchPhotoPicker());
        AnimHelper.attachPressBounce(avWrap, 0.94f);
        hero.addView(avWrap, new LinearLayout.LayoutParams(UiHelper.dp(this, 124), UiHelper.dp(this, 124)));

        LinearLayout photoBtns = new LinearLayout(this);
        photoBtns.setOrientation(LinearLayout.HORIZONTAL);
        photoBtns.setGravity(Gravity.CENTER);
        Button pickBtn = UiHelper.pillButton(this, Lang.tr(this, "Choose Photo", "फ़ोटो चुनें", "ફોટો પસંદ કરો"), UiHelper.ACCENT_LIGHT,
                UiHelper.rippleRect(UiHelper.ACCENT_SOFT, UiHelper.ACCENT, 1, this, 16), 13, 14);
        pickBtn.setOnClickListener(v -> launchPhotoPicker());
        photoBtns.addView(pickBtn, new LinearLayout.LayoutParams(ViewGroup.LayoutParams.WRAP_CONTENT, UiHelper.dp(this, 38)));

        removePhotoBtn = UiHelper.pillButton(this, Lang.tr(this, "Remove", "हटाएँ", "હટાવો"), UiHelper.DANGER,
                UiHelper.rippleRect(UiHelper.DANGER_SOFT, UiHelper.DANGER, 1, this, 16), 13, 14);
        removePhotoBtn.setOnClickListener(v -> {
            ThemeTokens.deleteProfilePhoto(this);
            cachedPhoto = null;
            photoCacheLoaded = true;
            refreshAvatarPreview();
            AnimHelper.bump(monogramTv, 1.12f);
            UiHelper.toast(this, Lang.tr(this, "Photo removed", "फ़ोटो हटाई गई", "ફોટો હટાવ્યો"));
        });
        LinearLayout.LayoutParams rlp = new LinearLayout.LayoutParams(ViewGroup.LayoutParams.WRAP_CONTENT, UiHelper.dp(this, 38));
        rlp.setMarginStart(UiHelper.dp(this, 8));
        photoBtns.addView(removePhotoBtn, rlp);
        hero.addView(photoBtns, UiHelper.lpMatchWrap(this, 10, 12));

        // 7 Avatar Color Swatches
        LinearLayout swatches = new LinearLayout(this);
        swatches.setOrientation(LinearLayout.HORIZONTAL);
        swatches.setGravity(Gravity.CENTER);
        final View[] swDots = new View[7];
        for (int i = 0; i < 7; i++) {
            final int idx = i;
            int[] cols = ProfileDialog.colorsFor(i);
            FrameLayout cell = new FrameLayout(this);
            View dot = new View(this);
            dot.setBackground(UiHelper.gradientRect(cols[0], cols[1],
                    i == colorIdx ? UiHelper.TEXT : Color.TRANSPARENT, i == colorIdx ? 2 : 0, this, 16));
            cell.addView(dot, new FrameLayout.LayoutParams(UiHelper.dp(this, 30), UiHelper.dp(this, 30), Gravity.CENTER));
            cell.setOnClickListener(v -> {
                colorIdx = idx;
                for (int j = 0; j < 7; j++) {
                    int[] jc = ProfileDialog.colorsFor(j);
                    swDots[j].setBackground(UiHelper.gradientRect(jc[0], jc[1],
                            j == idx ? UiHelper.TEXT : Color.TRANSPARENT, j == idx ? 2 : 0, this, 16));
                }
                refreshAvatarPreview();
                AnimHelper.bump(monogramTv, 1.14f);
                AnimHelper.fireSparkles(dot, cols[0]);
            });
            swDots[i] = dot;
            LinearLayout.LayoutParams slp = new LinearLayout.LayoutParams(UiHelper.dp(this, 36), UiHelper.dp(this, 36));
            if (i > 0) slp.setMarginStart(UiHelper.dp(this, 6));
            swatches.addView(cell, slp);
        }
        android.widget.HorizontalScrollView swScroll = new android.widget.HorizontalScrollView(this);
        swScroll.setHorizontalScrollBarEnabled(false);
        swScroll.addView(swatches);
        hero.addView(swScroll);
        content.addView(hero, UiHelper.lpMatchWrap(this, 0, 14));
        AnimHelper.staggerSection(hero, 0);

        // Live Vault Stats Strip
        if (VaultSession.isUnlocked(this)) {
            int savedCount = VaultSession.getEntryCount(this);
            long lastBk = VaultSession.getLastBackupAt(this);
            String bk = lastBk <= 0 ? Lang.tr(this, "Never", "कभी नहीं", "ક્યારેય નહીં")
                    : new SimpleDateFormat("dd MMM", Locale.getDefault()).format(new Date(lastBk));
            LinearLayout stats = UiHelper.card(this, UiHelper.SURFACE, UiHelper.STROKE, 20, 14);
            LinearLayout row = new LinearLayout(this);
            row.setOrientation(LinearLayout.HORIZONTAL);
            row.addView(statBox(Lang.tr(this, "SAVED", "सेव", "સેવ"), String.valueOf(savedCount), UiHelper.ACCENT_LIGHT),
                    new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f));
            row.addView(statBox(Lang.tr(this, "BACKUP", "बैकअप", "બેકઅપ"), bk, lastBk > 0 ? UiHelper.OK : UiHelper.WARN),
                    new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f));
            row.addView(statBox(Lang.tr(this, "CIPHER", "सुरक्षा", "સુરક્ષા"), "E2EE v" + VaultSession.getActiveFormatVersion(), UiHelper.OK),
                    new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f));
            stats.addView(row);
            content.addView(stats, UiHelper.lpMatchWrap(this, 0, 14));
            AnimHelper.staggerSection(stats, 1);
        }

        // Identity Form Card
        LinearLayout form = UiHelper.card(this, UiHelper.SURFACE, UiHelper.STROKE, 20, 18);
        form.addView(UiHelper.label(this, Lang.tr(this, "Display Name", "डिस्प्ले नाम", "નામ"), 12, UiHelper.TEXT_SEC, true));
        etName = UiHelper.input(this, Lang.tr(this, "Your name", "आपका नाम", "તમારું નામ"),
                InputType.TYPE_CLASS_TEXT | InputType.TYPE_TEXT_FLAG_CAP_WORDS);
        etName.setText(ThemeTokens.getProfileName(this));
        form.addView(UiHelper.glassInputRow(this, etName, R.drawable.ic_user, null), UiHelper.lpMatchWrap(this, 6, 12));

        LinearLayout emHdr = new LinearLayout(this);
        emHdr.setOrientation(LinearLayout.HORIZONTAL);
        emHdr.setGravity(Gravity.CENTER_VERTICAL);
        emHdr.addView(UiHelper.label(this, Lang.tr(this, "Google Email", "Google ईमेल", "Google ઇમેઇલ"), 12, UiHelper.TEXT_SEC, true),
                new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f));
        Button changeEmChip = UiHelper.pillButton(this,
                Lang.tr(this, "Change Gmail", "Gmail बदलें", "Gmail બદલો"),
                UiHelper.ACCENT_LIGHT,
                UiHelper.rippleRect(UiHelper.ACCENT_SOFT, UiHelper.ACCENT, 1, this, 12),
                11, 10);
        changeEmChip.setOnClickListener(v -> launchGoogleAccountPicker());
        emHdr.addView(changeEmChip, new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.WRAP_CONTENT, UiHelper.dp(this, 34)));
        UiHelper.ensureMinTouchTarget(changeEmChip);
        form.addView(emHdr);
        etEmail = UiHelper.input(this, "you@gmail.com",
                InputType.TYPE_CLASS_TEXT | InputType.TYPE_TEXT_VARIATION_EMAIL_ADDRESS);
        etEmail.setText(ThemeTokens.getProfileEmail(this));
        form.addView(UiHelper.glassInputRow(this, etEmail, 0, null), UiHelper.lpMatchWrap(this, 6, 4));
        errEmail = UiHelper.label(this, "", 12, UiHelper.DANGER, false);
        errEmail.setVisibility(View.GONE);
        form.addView(errEmail);
        content.addView(form, UiHelper.lpMatchWrap(this, 0, 14));
        AnimHelper.staggerSection(form, 2);

        // Device Google Account Picker (built-in Android AccountManager — zero Play Services / zero permissions!)
        LinearLayout gCard = UiHelper.card(this, UiHelper.ACCENT_SOFT, 0x443B82F6, 20, 16);
        gCard.addView(UiHelper.label(this,
                Lang.tr(this, "Pick Google Account (Gmail)", "फ़ोन का Google खाता चुनें", "ફોનનું Google ખાતું પસંદ કરો"),
                14, UiHelper.ACCENT_LIGHT, true));
        TextView gInfo = UiHelper.label(this,
                Lang.tr(this,
                        "Select a real Google / Gmail account signed into this phone to fill your profile locally. It never unlocks or syncs your vault. Verified OAuth 2.0 Sign-In requires your Google Cloud Web Client ID + Gradle/AndroidX build.",
                        "फ़ोन में लॉगिन असली Google / Gmail खाते को चुनकर प्रोफ़ाइल में जोड़ें। यह सिर्फ़ लोकल जानकारी है — वॉल्ट को कभी अनलॉक या सिंक नहीं करेगा। असली OAuth 2.0 Google Sign-In के लिए Web Client ID और Gradle/AndroidX बिल्ड चाहिए।",
                        "ફોનમાં લૉગિન સાચું Google / Gmail ખાતું પસંદ કરીને પ્રોફાઇલમાં ઉમેરો. આ ફક્ત લોકલ માહિતી છે — વૉલ્ટને ક્યારેય અનલૉક કે સિંક નહીં કરે. સાચા OAuth 2.0 Google Sign-In માટે Web Client ID અને Gradle/AndroidX બિલ્ડ જરૂરી છે."),
                12, UiHelper.TEXT_SEC, false);
        gInfo.setLineSpacing(UiHelper.dp(this, 3), 1f);
        gCard.addView(gInfo, UiHelper.lpMatchWrap(this, 5, 10));
        boolean hasEmail = !ThemeTokens.getProfileEmail(this).isEmpty();
        Button pickAcct = UiHelper.primaryButton(this,
                hasEmail
                        ? Lang.tr(this, "Change Google Account", "Google खाता बदलें", "Google ખાતું બદલો")
                        : Lang.tr(this, "Detect & Pick Gmail Account", "Google खाता चुनें", "Google ખાતું પસંદ કરો"));
        pickAcct.setOnClickListener(v -> launchGoogleAccountPicker());
        gCard.addView(pickAcct, UiHelper.lpMatchWrap(this, 0, 8));
        Button cpSha = UiHelper.secondaryButton(this,
                Lang.tr(this, "Copy Release SHA-1", "Release SHA-1 कॉपी करें", "Release SHA-1 કોપી કરો"));
        cpSha.setOnClickListener(v -> UiHelper.copyToClipboard(this, "SHA-1", RELEASE_SHA1, false));
        gCard.addView(cpSha);
        content.addView(gCard, UiHelper.lpMatchWrap(this, 0, 16));
        AnimHelper.staggerSection(gCard, 3);

        // Sign Out (if profile has name, email, or photo)
        String savedName = ThemeTokens.getProfileName(this);
        String savedEmail = ThemeTokens.getProfileEmail(this);
        if (!savedName.isEmpty() || !savedEmail.isEmpty() || ThemeTokens.hasProfilePhoto(this)) {
            Button signOut = UiHelper.dangerButton(this,
                    Lang.tr(this, "Sign Out (keeps vault safe)", "साइन आउट (डेटा सुरक्षित रहेगा)", "સાઇન આઉટ (ડેટા સુરક્ષિત રહેશે)"));
            signOut.setOnClickListener(v -> UiHelper.showGlassConfirm(
                    this,
                    Lang.tr(this, "Profile", "प्रोफ़ाइल", "પ્રોફાઇલ"),
                    Lang.tr(this, "Sign out of profile?", "साइन आउट करें?", "સાઇન આઉટ કરવું છે?"),
                    Lang.tr(this,
                            "Removes only your local name, email, and photo. Your vault entries remain untouched.",
                            "सिर्फ़ नाम, ईमेल और फ़ोटो हटेगी। आपका वॉल्ट और पासवर्ड सुरक्षित रहेंगे।",
                            "ફક્ત નામ, ઇમેઇલ અને ફોટો હટશે. તમારું વૉલ્ટ અને પાસવર્ડ સુરક્ષિત રહેશે."),
                    Lang.tr(this, "Sign Out", "साइन आउट", "સાઇન આઉટ"), true, () -> {
                        ThemeTokens.clearProfile(this);
                        etName.setText("");
                        etEmail.setText("");
                        refreshAvatarPreview();
                        UiHelper.toast(this, Lang.tr(this, "Signed out — vault safe", "साइन आउट हो गया — वॉल्ट सुरक्षित है", "સાઇન આઉટ થઈ ગયું — વૉલ્ટ સુરક્ષિત છે"));
                        finish();
                        AnimHelper.applyPopTransition(this);
                    }));
            content.addView(signOut, UiHelper.lpMatchWrap(this, 0, 8));
        }

        // Sticky Save Bar
        LinearLayout sticky = new LinearLayout(this);
        sticky.setPadding(UiHelper.dp(this, 16), UiHelper.dp(this, 10), UiHelper.dp(this, 16), UiHelper.dp(this, 16));
        sticky.setBackgroundColor(UiHelper.isDark() ? 0xD805070D : 0xE8F2F2F7);
        Button save = UiHelper.primaryButton(this, Lang.tr(this, "Save Profile", "प्रोफ़ाइल सेव करें", "પ્રોફાઇલ સેવ કરો"));
        save.setOnClickListener(v -> {
            errEmail.setVisibility(View.GONE);
            String em = etEmail.getText().toString().trim();
            if (!em.isEmpty() && !android.util.Patterns.EMAIL_ADDRESS.matcher(em).matches()) {
                errEmail.setText(Lang.tr(this, "Enter a valid email address", "सही ईमेल पता लिखें", "સાચું ઇમેઇલ સરનામું લખો"));
                errEmail.setVisibility(View.VISIBLE);
                AnimHelper.shake(etEmail);
                return;
            }
            save.setEnabled(false);
            boolean ok = ThemeTokens.saveProfile(this, etName.getText().toString(), em, colorIdx);
            if (!ok) {
                save.setEnabled(true);
                UiHelper.toast(this, Lang.tr(this, "Could not encrypt profile", "प्रोफ़ाइल एन्क्रिप्ट नहीं हो सकी", "પ્રોફાઇલ એન્ક્રિપ્ટ ન થઈ શકી"));
                return;
            }
            save.setText(Lang.tr(this, "Saved ✓", "सेव हो गया ✓", "સેવ થયું ✓"));
            save.setBackground(UiHelper.rippleGradient(UiHelper.OK, UiHelper.OK, this, 16));
            AnimHelper.bump(save, 1.05f);
            save.postDelayed(() -> {
                if (!isFinishing() && !isDestroyed()) {
                    finish();
                    AnimHelper.applyPopTransition(this);
                }
            }, 260L);
        });
        sticky.addView(save, new LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT));
        root.addView(sticky);

        bgStack.addView(root, new FrameLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.MATCH_PARENT));
        setContentView(bgStack);
        refreshAvatarPreview();
    }

    private LinearLayout statBox(String cap, String val, int valCol) {
        LinearLayout box = new LinearLayout(this);
        box.setOrientation(LinearLayout.VERTICAL);
        box.setGravity(Gravity.CENTER);
        TextView v = UiHelper.label(this, val, 18, valCol, true);
        v.setGravity(Gravity.CENTER);
        TextView c = UiHelper.label(this, cap, 11, UiHelper.TEXT_MUTED, true);
        c.setGravity(Gravity.CENTER);
        box.addView(v);
        box.addView(c);
        return box;
    }

    private void refreshAvatarPreview() {
        if (monogramTv == null || photoIv == null) return;
        int[] cols = ProfileDialog.colorsFor(colorIdx);
        monogramTv.setText(ProfileDialog.initialOf(etName != null ? etName.getText().toString() : ThemeTokens.getProfileName(this)));
        monogramTv.setBackground(UiHelper.gradientRect(cols[0], cols[1], UiHelper.STROKE_BRIGHT, 2, this, 46));
        if (!photoCacheLoaded) {
            cachedPhoto = ThemeTokens.loadProfilePhoto(this);
            photoCacheLoaded = true;
        }
        Bitmap bmp = cachedPhoto;
        if (bmp != null) {
            photoIv.setImageBitmap(bmp);
            photoIv.setVisibility(View.VISIBLE);
            monogramTv.setVisibility(View.INVISIBLE);
            if (removePhotoBtn != null) removePhotoBtn.setVisibility(View.VISIBLE);
        } else {
            photoIv.setImageDrawable(null);
            photoIv.setVisibility(View.GONE);
            monogramTv.setVisibility(View.VISIBLE);
            if (removePhotoBtn != null) removePhotoBtn.setVisibility(View.GONE);
        }
    }

    private void launchPhotoPicker() {
        VaultApp.suppressNextBackgroundLock();
        try {
            Intent i = new Intent(Intent.ACTION_OPEN_DOCUMENT);
            i.addCategory(Intent.CATEGORY_OPENABLE);
            i.setType("image/*");
            startActivityForResult(i, REQ_PICK_PHOTO);
        } catch (Throwable t) {
            VaultApp.clearSuppressedLock();
            UiHelper.toast(this, Lang.tr(this, "No gallery app available", "गैलरी ऐप उपलब्ध नहीं है", "ગેલેરી એપ ઉપલબ્ધ નથી"));
        }
    }

    private void launchGoogleAccountPicker() {
        VaultApp.suppressNextBackgroundLock();
        try {
            Intent pick = android.accounts.AccountManager.newChooseAccountIntent(
                    null, null, new String[]{"com.google"}, null, null, null, null);
            startActivityForResult(pick, REQ_PICK_GOOGLE_ACCT);
        } catch (Throwable t) {
            VaultApp.clearSuppressedLock();
            UiHelper.toast(this, Lang.tr(this,
                    "No Google account picker available on this phone",
                    "इस फ़ोन पर Google खाता चुनने की सुविधा उपलब्ध नहीं है",
                    "આ ફોનમાં Google ખાતું પસંદ કરવાની સુવિધા નથી"));
        }
    }

    @Override
    protected void onActivityResult(int requestCode, int resultCode, Intent data) {
        super.onActivityResult(requestCode, resultCode, data);
        if (requestCode == REQ_PICK_GOOGLE_ACCT && resultCode == RESULT_OK && data != null) {
            String acct = data.getStringExtra(android.accounts.AccountManager.KEY_ACCOUNT_NAME);
            if (acct != null && !acct.trim().isEmpty()) {
                etEmail.setText(acct.trim());
                if (etName.getText().toString().trim().isEmpty() && acct.contains("@")) {
                    String prefix = acct.substring(0, acct.indexOf('@')).replace('.', ' ').replace('_', ' ');
                    etName.setText(prefix);
                }
                refreshAvatarPreview();
                AnimHelper.pulseSuccess(etEmail);
                UiHelper.toast(this, Lang.tr(this,
                        "Selected " + acct.trim() + " — tap Save Profile",
                        acct.trim() + " चुना गया — अब प्रोफ़ाइल सेव करें",
                        acct.trim() + " પસંદ થયું — હવે પ્રોફાઇલ સેવ કરો"));
            }
            return;
        }
        if (requestCode == REQ_PICK_PHOTO && resultCode == RESULT_OK && data != null && data.getData() != null) {
            final Uri uri = data.getData();
            AppExecutors.DISK.execute(() -> {
                boolean ok = ThemeTokens.saveProfilePhoto(this, uri);
                runOnUiThread(() -> {
                    if (isFinishing() || isDestroyed()) return;
                    if (ok) {
                        photoCacheLoaded = false;
                        refreshAvatarPreview();
                        AnimHelper.pulseSuccess(photoIv);
                        UiHelper.toast(this, Lang.tr(this, "Photo updated", "फ़ोटो अपडेट हो गई", "ફોટો અપડેટ થઈ ગયો"));
                    } else {
                        UiHelper.toast(this, Lang.tr(this, "Could not load photo", "फ़ोटो लोड नहीं हुई", "ફોટો લોડ ન થયો"));
                    }
                });
            });
        }
    }
}
