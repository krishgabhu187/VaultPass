package com.vaultpass.app;

import android.app.Activity;
import android.app.AlertDialog;
import android.content.Intent;
import android.content.pm.PackageManager;
import android.content.pm.ResolveInfo;
import android.graphics.Color;
import android.graphics.drawable.Drawable;
import android.os.Build;
import android.os.Bundle;
import android.text.Editable;
import android.text.InputType;
import android.text.TextUtils;
import android.text.TextWatcher;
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
import android.window.OnBackInvokedCallback;
import android.window.OnBackInvokedDispatcher;

import java.text.SimpleDateFormat;
import java.util.ArrayList;
import java.util.Collections;
import java.util.Comparator;
import java.util.Date;
import java.util.List;
import java.util.Locale;

/** Ultra-minimal VaultPass login editor (App/Name, Username, Password only). */
public class EditEntryActivity extends Activity {
    public static final String EXTRA_ENTRY_ID = "entry_id";

    private VaultEntry entry;
    private String initialSnapshot = "";
    private String linkedPackageName = "";
    private String selectedCategory = VaultEntry.CAT_LOGIN;
    private boolean isNew = true;
    private boolean passwordVisible = false;
    private boolean isFavorite = false;

    private EditText etTitle, etUser, etPass, etUrl, etTotp, etNotes;
    private TextView errTitle, errPass, errTotp, totpPreview;
    private LinearLayout linkedPkgRow;
    private TextView linkedPkgLabel;
    private AnimHelper.StrengthBarView strengthBar;
    private TextView strengthText;
    private OnBackInvokedCallback backCallback;
    private android.animation.ObjectAnimator activeSavePulse;
    private Button activeSaveBtn;
    private final Runnable closeDelayTask = this::closeScreen;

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

        String id = getIntent().getStringExtra(EXTRA_ENTRY_ID);
        if (id != null && !id.isEmpty()) {
            VaultEntry existing = VaultSession.findById(this, id);
            if (existing != null) {
                entry = existing;
                isNew = false;
                isFavorite = existing.favorite;
                linkedPackageName = existing.packageName == null ? "" : existing.packageName;
                selectedCategory = (existing.category == null || existing.category.isEmpty())
                        ? VaultEntry.CAT_LOGIN : existing.category;
            }
        }
        if (entry == null) {
            entry = new VaultEntry();
            isNew = true;
            selectedCategory = VaultEntry.CAT_LOGIN;
        }

        buildUi();
        initialSnapshot = currentSnapshot();

        if (Build.VERSION.SDK_INT >= 33) {
            backCallback = this::handleBackRequest;
            getOnBackInvokedDispatcher().registerOnBackInvokedCallback(
                    OnBackInvokedDispatcher.PRIORITY_DEFAULT, backCallback);
        }
    }

    @Override
    protected void onDestroy() {
        if (activeSaveBtn != null) {
            activeSaveBtn.removeCallbacks(closeDelayTask);
            if (activeSavePulse != null) AnimHelper.stopBusyPulse(activeSavePulse, activeSaveBtn);
        }
        if (Build.VERSION.SDK_INT >= 33 && backCallback != null) {
            getOnBackInvokedDispatcher().unregisterOnBackInvokedCallback(backCallback);
        }
        super.onDestroy();
    }

    @Override
    protected void onResume() {
        super.onResume();
        if (!VaultSession.isUnlocked(this)) {
            finish();
        } else {
            VaultSession.touch();
        }
    }

    @Override
    @SuppressWarnings("deprecation")
    public void onBackPressed() {
        handleBackRequest();
    }

    private void handleBackRequest() {
        if (!currentSnapshot().equals(initialSnapshot)) {
            UiHelper.showGlassConfirm(this,
                    Lang.tr(this, "Unsaved Edits", "बिना सेव बदलाव", "સેવ કર્યા વગરના ફેરફાર"),
                    Lang.tr(this, "Discard changes?", "बदलाव छोड़ दें?", "ફેરફાર છોડી દેવા છે?"),
                    Lang.tr(this, "Your unsaved edits will be lost.", "बिना सेव किए गए बदलाव मिट जाएँगे।", "તમારા સેવ વગરના ફેરફાર ભૂંસાઈ જશે."),
                    Lang.tr(this, "Discard", "छोड़ें", "છોડો"), true, this::closeScreen);
        } else {
            closeScreen();
        }
    }

    private void closeScreen() {
        finish();
        AnimHelper.applyPopTransition(this);
    }

    private String currentSnapshot() {
        if (etTitle == null) return "";
        return isFavorite + "\0" + selectedCategory + "\0" + linkedPackageName + "\0"
                + etTitle.getText() + "\0" + etUser.getText() + "\0" + etPass.getText()
                + "\0" + (etUrl == null ? "" : etUrl.getText())
                + "\0" + (etTotp == null ? "" : etTotp.getText())
                + "\0" + (etNotes == null ? "" : etNotes.getText());
    }

    private void buildUi() {
        LinearLayout root = new LinearLayout(this);
        root.setOrientation(LinearLayout.VERTICAL);
        UiHelper.applySystemBarInsets(root, true);

        // Clean top bar
        LinearLayout top = new LinearLayout(this);
        top.setOrientation(LinearLayout.HORIZONTAL);
        top.setGravity(Gravity.CENTER_VERTICAL);
        top.setPadding(UiHelper.dp(this, 14), UiHelper.dp(this, 10), UiHelper.dp(this, 14), UiHelper.dp(this, 10));

        ImageButton back = UiHelper.iconButton(this, R.drawable.ic_back, UiHelper.TEXT, UiHelper.SURFACE, 40);
        back.setContentDescription(Lang.tr(this, "Back", "वापस", "પાછા"));
        back.setOnClickListener(v -> handleBackRequest());
        top.addView(back);

        TextView heading = UiHelper.label(this,
                isNew ? Lang.tr(this, "New Login", "नया लॉगिन", "નવું લૉગિન")
                        : Lang.tr(this, "Edit Login", "लॉगिन बदलें", "લૉગિન ફેરફાર"),
                18, UiHelper.TEXT, true);
        heading.setSingleLine(true);
        heading.setEllipsize(TextUtils.TruncateAt.END);
        LinearLayout.LayoutParams hlp = new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f);
        hlp.setMarginStart(UiHelper.dp(this, 12));
        top.addView(heading, hlp);

        ImageButton starBtn = UiHelper.iconButton(
                this,
                isFavorite ? R.drawable.ic_star_filled : R.drawable.ic_star,
                isFavorite ? UiHelper.WARN : UiHelper.TEXT_SEC,
                isFavorite ? UiHelper.WARN_SOFT : UiHelper.SURFACE,
                40);
        starBtn.setContentDescription("Toggle favorite");
        starBtn.setOnClickListener(v -> {
            isFavorite = !isFavorite;
            starBtn.setImageResource(isFavorite ? R.drawable.ic_star_filled : R.drawable.ic_star);
            starBtn.setColorFilter(isFavorite ? UiHelper.WARN : UiHelper.TEXT_SEC);
            starBtn.setBackground(UiHelper.rippleRect(
                    isFavorite ? UiHelper.WARN_SOFT : UiHelper.SURFACE,
                    isFavorite ? 0x66F59E0B : UiHelper.STROKE, 1, this, 12));
            AnimHelper.starPop(starBtn, isFavorite);
            if (isFavorite) AnimHelper.fireSparkles(starBtn, UiHelper.WARN);
        });
        top.addView(starBtn);

        if (!isNew) {
            ImageButton delBtn = UiHelper.iconButton(this, R.drawable.ic_trash, UiHelper.DANGER, UiHelper.DANGER_SOFT, 40);
            delBtn.setContentDescription("Delete login");
            LinearLayout.LayoutParams dlp = new LinearLayout.LayoutParams(UiHelper.dp(this, 40), UiHelper.dp(this, 40));
            dlp.setMarginStart(UiHelper.dp(this, 8));
            delBtn.setOnClickListener(v -> confirmDelete());
            top.addView(delBtn, dlp);
        }
        root.addView(top);

        ScrollView scroll = new ScrollView(this);
        LinearLayout content = new LinearLayout(this);
        content.setOrientation(LinearLayout.VERTICAL);
        content.setPadding(UiHelper.dp(this, 16), UiHelper.dp(this, 8), UiHelper.dp(this, 16), UiHelper.dp(this, 28));
        scroll.addView(content);
        root.addView(scroll, new LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, 0, 1f));

        // Live identity preview header (1Password / Apple Passwords polish)
        LinearLayout idPreview = new LinearLayout(this);
        idPreview.setOrientation(LinearLayout.VERTICAL);
        idPreview.setGravity(Gravity.CENTER_HORIZONTAL);
        FrameLayout avWrap = new FrameLayout(this);
        final String[] lastAvKey = {entry.title.isEmpty() ? "V" : entry.title};
        avWrap.addView(UiHelper.avatar(this, lastAvKey[0], 60),
                new FrameLayout.LayoutParams(UiHelper.dp(this, 60), UiHelper.dp(this, 60), Gravity.CENTER));
        idPreview.addView(avWrap, new LinearLayout.LayoutParams(UiHelper.dp(this, 64), UiHelper.dp(this, 64)));
        TextView previewTitle = UiHelper.label(this,
                entry.title.isEmpty()
                        ? (isNew ? Lang.tr(this, "New Login", "नया लॉगिन", "નવું લૉગિન") : Lang.tr(this, "Login", "लॉगिन", "લૉગિન"))
                        : entry.title,
                18, UiHelper.TEXT, true);
        previewTitle.setGravity(Gravity.CENTER);
        previewTitle.setSingleLine(true);
        previewTitle.setEllipsize(TextUtils.TruncateAt.END);
        idPreview.addView(previewTitle, UiHelper.lpMatchWrap(this, 10, 2));
        String defaultEncSub = Lang.tr(this,
                "Encrypted with E2EE v" + VaultSession.getActiveFormatVersion(),
                "E2EE v" + VaultSession.getActiveFormatVersion() + " से सुरक्षित",
                "E2EE v" + VaultSession.getActiveFormatVersion() + " થી સુરક્ષિત");
        TextView previewSub = UiHelper.label(this, entry.username.isEmpty() ? defaultEncSub : entry.username, 12, UiHelper.TEXT_SEC, false);
        previewSub.setGravity(Gravity.CENTER);
        previewSub.setSingleLine(true);
        previewSub.setEllipsize(TextUtils.TruncateAt.END);
        idPreview.addView(previewSub);
        content.addView(idPreview, UiHelper.lpMatchWrap(this, 4, 18));
        AnimHelper.entranceRise(idPreview, 0, 12, 0.94f);

        // Single streamlined Credentials card: App/Name, Username, Password
        LinearLayout credCard = UiHelper.card(this, UiHelper.SURFACE, UiHelper.STROKE, 22, 18);

        credCard.addView(UiHelper.label(this, Lang.tr(this, "App / Name *", "ऐप / नाम *", "એપ / નામ *"), 12, UiHelper.TEXT_SEC, true));
        LinearLayout nameRow = new LinearLayout(this);
        nameRow.setOrientation(LinearLayout.HORIZONTAL);
        nameRow.setGravity(Gravity.CENTER_VERTICAL);
        etTitle = UiHelper.input(this, Lang.tr(this, "Instagram, Bank, Wi-Fi…", "Instagram, बैंक, Wi-Fi…", "Instagram, બેંક, Wi-Fi…"),
                InputType.TYPE_CLASS_TEXT | InputType.TYPE_TEXT_FLAG_CAP_WORDS);
        etTitle.setText(entry.title);
        etTitle.addTextChangedListener(new TextWatcher() {
            @Override public void beforeTextChanged(CharSequence s, int start, int count, int after) {}
            @Override public void onTextChanged(CharSequence s, int start, int before, int count) {
                String t = s.toString().trim();
                previewTitle.setText(t.isEmpty()
                        ? (isNew ? Lang.tr(EditEntryActivity.this, "New Login", "नया लॉगिन", "નવું લૉગિન")
                                : Lang.tr(EditEntryActivity.this, "Login", "लॉगिन", "લૉગિન")) : t);
                String nextKey = t.isEmpty() ? "V" : t;
                String prevLetter = lastAvKey[0].substring(0, lastAvKey[0].offsetByCodePoints(0, 1)).toUpperCase(Locale.ROOT);
                String nextLetter = nextKey.substring(0, nextKey.offsetByCodePoints(0, 1)).toUpperCase(Locale.ROOT);
                if (!prevLetter.equals(nextLetter) || Math.floorMod(lastAvKey[0].hashCode(), 7) != Math.floorMod(nextKey.hashCode(), 7)) {
                    lastAvKey[0] = nextKey;
                    avWrap.removeAllViews();
                    avWrap.addView(UiHelper.avatar(EditEntryActivity.this, nextKey, 60),
                            new FrameLayout.LayoutParams(UiHelper.dp(EditEntryActivity.this, 60), UiHelper.dp(EditEntryActivity.this, 60), Gravity.CENTER));
                }
            }
            @Override public void afterTextChanged(Editable s) {}
        });
        nameRow.addView(etTitle, new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f));
        Button pickApp = UiHelper.pillButton(this, Lang.tr(this, "Pick App", "ऐप चुनें", "એપ પસંદ કરો"), UiHelper.ACCENT_LIGHT,
                UiHelper.rippleRect(UiHelper.ACCENT_SOFT, 0x443B82F6, 1, this, 12), 12, 12);
        LinearLayout.LayoutParams pkLp = new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.WRAP_CONTENT, UiHelper.dp(this, 46));
        pkLp.setMarginStart(UiHelper.dp(this, 6));
        pickApp.setOnClickListener(v -> showSearchableAppPicker());
        nameRow.addView(pickApp, pkLp);
        credCard.addView(nameRow, UiHelper.lpMatchWrap(this, 6, 4));

        linkedPkgRow = new LinearLayout(this);
        linkedPkgRow.setOrientation(LinearLayout.HORIZONTAL);
        linkedPkgRow.setGravity(Gravity.CENTER_VERTICAL);
        linkedPkgLabel = UiHelper.label(this,
                linkedPackageName.isEmpty() ? "" : (Lang.tr(this, "Linked app: ", "लिंक्ड ऐप: ", "લિંક્ડ એપ: ") + linkedPackageName),
                12, UiHelper.ACCENT_LIGHT, false);
        linkedPkgLabel.setSingleLine(true);
        linkedPkgLabel.setEllipsize(TextUtils.TruncateAt.END);
        linkedPkgRow.addView(linkedPkgLabel, new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f));
        Button unlinkApp = UiHelper.pillButton(this, Lang.tr(this, "Unlink", "हटाएँ", "હટાવો"), UiHelper.DANGER,
                UiHelper.rippleRect(UiHelper.DANGER_SOFT, 0x44F43F5E, 1, this, 8), 12, 10);
        unlinkApp.setOnClickListener(v -> {
            linkedPackageName = "";
            linkedPkgLabel.setText("");
            linkedPkgRow.setVisibility(View.GONE);
            UiHelper.toast(this, Lang.tr(this, "App unlinked — tap Save", "ऐप हट गया — सेव करें", "એપ દૂર થઈ — સેવ કરો"));
        });
        LinearLayout.LayoutParams ulLp = new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.WRAP_CONTENT, UiHelper.dp(this, 34));
        ulLp.setMarginStart(UiHelper.dp(this, 8));
        linkedPkgRow.addView(unlinkApp, ulLp);
        UiHelper.ensureMinTouchTarget(unlinkApp);
        linkedPkgRow.setVisibility(linkedPackageName.isEmpty() ? View.GONE : View.VISIBLE);
        credCard.addView(linkedPkgRow, UiHelper.lpMatchWrap(this, 0, 12));

        credCard.addView(UiHelper.label(this, Lang.tr(this, "Username / Email / Phone", "यूज़रनेम / ईमेल / फ़ोन", "યુઝરનેમ / ઇમેઇલ / ફોન"), 12, UiHelper.TEXT_SEC, true));
        LinearLayout userRow = new LinearLayout(this);
        userRow.setOrientation(LinearLayout.HORIZONTAL);
        userRow.setGravity(Gravity.CENTER_VERTICAL);
        etUser = UiHelper.input(this, "name@example.com",
                InputType.TYPE_CLASS_TEXT | InputType.TYPE_TEXT_VARIATION_EMAIL_ADDRESS);
        etUser.setText(entry.username);
        etUser.addTextChangedListener(new TextWatcher() {
            @Override public void beforeTextChanged(CharSequence s, int start, int count, int after) {}
            @Override public void onTextChanged(CharSequence s, int start, int before, int count) {
                String u = s.toString().trim();
                previewSub.setText(u.isEmpty() ? defaultEncSub : u);
            }
            @Override public void afterTextChanged(Editable s) {}
        });
        userRow.addView(etUser, new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f));
        ImageButton copyUser = UiHelper.iconButton(this, R.drawable.ic_copy, UiHelper.ACCENT_LIGHT, UiHelper.SURFACE2, 46);
        copyUser.setContentDescription("Copy username");
        LinearLayout.LayoutParams cuLp = new LinearLayout.LayoutParams(UiHelper.dp(this, 46), UiHelper.dp(this, 46));
        cuLp.setMarginStart(UiHelper.dp(this, 6));
        copyUser.setOnClickListener(v -> {
            String u = etUser.getText().toString();
            UiHelper.copyToClipboard(this, "Username", u, false);
            if (!u.isEmpty()) AnimHelper.flashCopyCheckSurface(copyUser, R.drawable.ic_copy, UiHelper.ACCENT_LIGHT);
        });
        userRow.addView(copyUser, cuLp);
        credCard.addView(userRow, UiHelper.lpMatchWrap(this, 6, 14));

        credCard.addView(UiHelper.label(this, Lang.tr(this, "Password / PIN *", "पासवर्ड / पिन *", "પાસવર્ડ / પિન *"), 12, UiHelper.TEXT_SEC, true));
        LinearLayout passRow = new LinearLayout(this);
        passRow.setOrientation(LinearLayout.HORIZONTAL);
        passRow.setGravity(Gravity.CENTER_VERTICAL);
        etPass = UiHelper.input(this, Lang.tr(this, "Enter or generate password", "पासवर्ड डालें या बनाएँ", "પાસવર્ડ લખો કે બનાવો"),
                InputType.TYPE_CLASS_TEXT | InputType.TYPE_TEXT_VARIATION_PASSWORD);
        etPass.setText(entry.password);
        passRow.addView(etPass, new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f));
        ImageButton eyePwBtn = UiHelper.iconButton(this, R.drawable.ic_eye, UiHelper.TEXT_SEC, UiHelper.SURFACE2, 46);
        eyePwBtn.setContentDescription("Show or hide password");
        LinearLayout.LayoutParams epLp = new LinearLayout.LayoutParams(UiHelper.dp(this, 46), UiHelper.dp(this, 46));
        epLp.setMarginStart(UiHelper.dp(this, 6));
        eyePwBtn.setOnClickListener(v -> {
            passwordVisible = !passwordVisible;
            UiHelper.setPasswordVisible(etPass, passwordVisible, true);
            eyePwBtn.setImageResource(passwordVisible ? R.drawable.ic_eye_off : R.drawable.ic_eye);
            eyePwBtn.setColorFilter(passwordVisible ? UiHelper.ACCENT_LIGHT : UiHelper.TEXT_SEC);
        });
        passRow.addView(eyePwBtn, epLp);
        ImageButton copyPwBtn = UiHelper.iconButton(this, R.drawable.ic_copy, UiHelper.ACCENT_LIGHT, UiHelper.SURFACE2, 46);
        copyPwBtn.setContentDescription("Copy password");
        LinearLayout.LayoutParams cpLp = new LinearLayout.LayoutParams(UiHelper.dp(this, 46), UiHelper.dp(this, 46));
        cpLp.setMarginStart(UiHelper.dp(this, 6));
        copyPwBtn.setOnClickListener(v -> {
            String p = etPass.getText().toString();
            UiHelper.copyToClipboard(this, "Password", p, true);
            if (!p.isEmpty()) AnimHelper.flashCopyCheckSurface(copyPwBtn, R.drawable.ic_copy, UiHelper.ACCENT_LIGHT);
        });
        passRow.addView(copyPwBtn, cpLp);
        credCard.addView(passRow, UiHelper.lpMatchWrap(this, 6, 8));

        strengthBar = new AnimHelper.StrengthBarView(this);
        credCard.addView(strengthBar, new LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, UiHelper.dp(this, 4)));
        strengthText = UiHelper.label(this, "", 12, UiHelper.TEXT_MUTED, true);
        credCard.addView(strengthText, UiHelper.lpMatchWrap(this, 5, 12));
        updateStrengthMeter(false);
        etPass.addTextChangedListener(new TextWatcher() {
            @Override public void beforeTextChanged(CharSequence s, int start, int count, int after) {}
            @Override public void onTextChanged(CharSequence s, int start, int before, int count) { updateStrengthMeter(true); }
            @Override public void afterTextChanged(Editable s) {}
        });

        LinearLayout pwTools = new LinearLayout(this);
        pwTools.setOrientation(LinearLayout.HORIZONTAL);
        Button btnGen = UiHelper.pillButton(this, Lang.tr(this, "Generate Strong Password", "मज़बूत पासवर्ड बनाएँ", "મજબૂત પાસવર્ડ બનાવો"), UiHelper.ACCENT_LIGHT,
                UiHelper.rippleRect(UiHelper.ACCENT_SOFT, 0x443B82F6, 1, this, 10), 12, 12);
        btnGen.setOnClickListener(v -> {
            String generated = PasswordGen.generate(20, true, true, true, true, true);
            etPass.setText(generated);
            passwordVisible = true;
            UiHelper.setPasswordVisible(etPass, true, true);
            eyePwBtn.setImageResource(R.drawable.ic_eye_off);
            eyePwBtn.setColorFilter(UiHelper.ACCENT_LIGHT);
            UiHelper.toast(this, Lang.tr(this, "Generated 20-char password", "20-अक्षर का पासवर्ड बना", "20-અક્ષરનો પાસવર્ડ બન્યો"));
        });
        pwTools.addView(btnGen, new LinearLayout.LayoutParams(0, UiHelper.dp(this, 40), 1f));
        if (entry.passwordHistory != null && !entry.passwordHistory.isEmpty()) {
            Button btnHist = UiHelper.pillButton(this,
                    Lang.tr(this, "History (" + entry.passwordHistory.size() + ")",
                            "इतिहास (" + entry.passwordHistory.size() + ")",
                            "જૂના (" + entry.passwordHistory.size() + ")"), UiHelper.TEXT,
                    UiHelper.rippleRect(UiHelper.SURFACE2, UiHelper.STROKE_BRIGHT, 1, this, 10), 12, 10);
            btnHist.setOnClickListener(v -> showPasswordHistoryDialog());
            LinearLayout.LayoutParams l3 = new LinearLayout.LayoutParams(
                    ViewGroup.LayoutParams.WRAP_CONTENT, UiHelper.dp(this, 40));
            l3.setMarginStart(UiHelper.dp(this, 8));
            pwTools.addView(btnHist, l3);
        }
        credCard.addView(pwTools);

        errTitle = UiHelper.label(this, "", 12, UiHelper.DANGER, false);
        errTitle.setVisibility(View.GONE);
        credCard.addView(errTitle, 2, UiHelper.lpMatchWrap(this, 0, 6));
        errPass = UiHelper.label(this, "", 12, UiHelper.DANGER, false);
        errPass.setVisibility(View.GONE);
        credCard.addView(errPass, UiHelper.lpMatchWrap(this, 6, 0));

        content.addView(credCard, UiHelper.lpMatchWrap(this, 0, 14));
        AnimHelper.staggerSection(credCard, 0);

        // Category + Website + TOTP + Notes Card (preserves exact VaultEntry v3 schema!)
        boolean hi = Lang.isHindi(this);
        LinearLayout extraCard = UiHelper.card(this, UiHelper.SURFACE, UiHelper.STROKE, 20, 18);
        extraCard.addView(UiHelper.label(this, Lang.tr(this, "Category", "श्रेणी (Category)", "શ્રેણી (Category)"), 12, UiHelper.TEXT_SEC, true));
        FrameLayout catRail = new FrameLayout(this);
        catRail.setBackground(UiHelper.roundRect(
                UiHelper.isDark() ? 0xB80B1220 : 0xFFE5EAF3,
                UiHelper.isDark() ? 0x24FFFFFF : 0x160B0F19, 1, this, 15));
        int catPad = UiHelper.dp(this, 3);
        catRail.setPadding(catPad, catPad, catPad, catPad);

        View catSlidePill = new View(this);
        catSlidePill.setBackground(UiHelper.gradientRect(
                UiHelper.ACCENT, UiHelper.ACCENT_DEEP, 0x3893C5FD, 1, this, 12));
        catRail.addView(catSlidePill, new FrameLayout.LayoutParams(
                UiHelper.dp(this, 64), UiHelper.dp(this, 36), Gravity.START | Gravity.CENTER_VERTICAL));

        LinearLayout catRow = new LinearLayout(this);
        catRow.setOrientation(LinearLayout.HORIZONTAL);
        catRow.setGravity(Gravity.CENTER_VERTICAL);
        String[] cats = {VaultEntry.CAT_LOGIN, VaultEntry.CAT_APP, VaultEntry.CAT_WEB, VaultEntry.CAT_OTHER};
        final TextView[] catBtns = new TextView[cats.length];
        final android.animation.ValueAnimator[] catAnim = new android.animation.ValueAnimator[1];
        final boolean[] catFirstLayout = {true};
        final java.util.function.Consumer<Boolean> styleCats = animate -> {
            int selIdx = 0;
            for (int i = 0; i < cats.length; i++) {
                boolean on = cats[i].equalsIgnoreCase(selectedCategory);
                if (on) selIdx = i;
                catBtns[i].setTextColor(on ? UiHelper.ON_ACCENT : UiHelper.TEXT_SEC);
                catBtns[i].setTypeface(UiHelper.getFont(this, on ? 700 : 500));
            }
            final int targetIdx = selIdx;
            catRow.post(() -> {
                if (isFinishing() || isDestroyed()) return;
                TextView target = catBtns[targetIdx];
                if (target.getWidth() <= 0) return;
                float targetX = target.getX();
                int targetW = target.getWidth();
                if (catAnim[0] != null) catAnim[0].cancel();
                boolean doAnim = animate && !catFirstLayout[0] && AnimHelper.motionEnabled(this);
                catFirstLayout[0] = false;
                ViewGroup.LayoutParams plp = catSlidePill.getLayoutParams();
                if (!doAnim) {
                    plp.width = targetW;
                    catSlidePill.setLayoutParams(plp);
                    catSlidePill.setTranslationX(targetX);
                    return;
                }
                final float startX = catSlidePill.getTranslationX();
                final int startW = plp.width > 0 ? plp.width : targetW;
                android.animation.ValueAnimator va = android.animation.ValueAnimator.ofFloat(0f, 1f);
                va.setDuration(260);
                va.setInterpolator(AnimHelper.EASE_SILKY);
                va.addUpdateListener(a -> {
                    float f = (Float) a.getAnimatedValue();
                    catSlidePill.setTranslationX(startX + (targetX - startX) * f);
                    ViewGroup.LayoutParams lp = catSlidePill.getLayoutParams();
                    int nw = Math.round(startW + (targetW - startW) * f);
                    if (lp.width != nw) {
                        lp.width = nw;
                        catSlidePill.setLayoutParams(lp);
                    }
                });
                catAnim[0] = va;
                va.start();
            });
        };
        for (int i = 0; i < cats.length; i++) {
            final String cVal = cats[i];
            TextView cb = UiHelper.label(this, Lang.categoryLabel(this, cVal), 13, UiHelper.TEXT_SEC, false);
            cb.setGravity(Gravity.CENTER);
            cb.setSingleLine(true);
            cb.setEllipsize(TextUtils.TruncateAt.END);
            cb.setIncludeFontPadding(false);
            cb.setPadding(UiHelper.dp(this, 6), 0, UiHelper.dp(this, 6), 0);
            cb.setMinimumHeight(UiHelper.dp(this, 36));
            cb.setClickable(true);
            cb.setFocusable(true);
            cb.setBackground(UiHelper.roundRect(Color.TRANSPARENT, 0, 0, this, 12));
            cb.setOnClickListener(v -> {
                if (cVal.equalsIgnoreCase(selectedCategory)) return;
                selectedCategory = cVal;
                v.performHapticFeedback(android.view.HapticFeedbackConstants.CLOCK_TICK);
                styleCats.accept(true);
                AnimHelper.bump(cb, 1.05f);
            });
            AnimHelper.attachPressBounce(cb, 0.94f);
            catBtns[i] = cb;
            LinearLayout.LayoutParams clp = new LinearLayout.LayoutParams(0, UiHelper.dp(this, 36), 1f);
            catRow.addView(cb, clp);
        }
        catRow.addOnLayoutChangeListener((v, l, t, r, b, ol, ot, or, ob) -> {
            if (catAnim[0] != null && catAnim[0].isRunning()) return;
            int idx = 0;
            for (int k = 0; k < cats.length; k++) {
                if (cats[k].equalsIgnoreCase(selectedCategory)) { idx = k; break; }
            }
            TextView tv = catBtns[idx];
            if (tv == null || tv.getWidth() <= 0) return;
            ViewGroup.LayoutParams lp = catSlidePill.getLayoutParams();
            int tw = tv.getWidth();
            float tx = tv.getX();
            if (lp.width != tw) {
                lp.width = tw;
                catSlidePill.setLayoutParams(lp);
            }
            if (Math.abs(catSlidePill.getTranslationX() - tx) > 0.5f) {
                catSlidePill.setTranslationX(tx);
            }
        });
        catRail.addView(catRow, new FrameLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, UiHelper.dp(this, 36)));
        styleCats.accept(false);
        extraCard.addView(catRail, UiHelper.lpMatchWrap(this, 8, 14));

        extraCard.addView(UiHelper.label(this, Lang.tr(this, "Website / Domain", "वेबसाइट / डोमेन", "વેબસાઇટ / ડોમેન"), 12, UiHelper.TEXT_SEC, true));
        etUrl = UiHelper.input(this, "example.com", InputType.TYPE_CLASS_TEXT | InputType.TYPE_TEXT_VARIATION_URI);
        etUrl.setText(entry.url);
        extraCard.addView(etUrl, UiHelper.lpMatchWrap(this, 6, 14));

        extraCard.addView(UiHelper.label(this,
                Lang.tr(this, "2FA / TOTP Secret (Base32 / otpauth://)", "2FA / TOTP सीक्रेट (Base32 / otpauth://)", "2FA / TOTP સિક્રેટ (Base32 / otpauth://)"),
                12, UiHelper.TEXT_SEC, true));
        etTotp = UiHelper.input(this, "JBSWY3DPEHPK3PXP", InputType.TYPE_CLASS_TEXT | InputType.TYPE_TEXT_FLAG_NO_SUGGESTIONS);
        etTotp.setTypeface(android.graphics.Typeface.MONOSPACE);
        etTotp.setText(entry.totpSecret);
        extraCard.addView(etTotp, UiHelper.lpMatchWrap(this, 6, 4));
        totpPreview = UiHelper.label(this, "", 12, UiHelper.OK, true);
        totpPreview.setTypeface(android.graphics.Typeface.MONOSPACE, android.graphics.Typeface.BOLD);
        errTotp = UiHelper.label(this, "", 12, UiHelper.DANGER, false);
        errTotp.setVisibility(View.GONE);
        extraCard.addView(totpPreview, UiHelper.lpMatchWrap(this, 2, 0));
        extraCard.addView(errTotp, UiHelper.lpMatchWrap(this, 2, 10));
        Runnable refreshTotpPreview = () -> {
            String raw = etTotp.getText().toString().trim();
            if (raw.isEmpty()) {
                totpPreview.setVisibility(View.GONE);
                errTotp.setVisibility(View.GONE);
            } else if (TotpHelper.parse(raw) != null) {
                String code = TotpHelper.currentCode(raw);
                if (code != null) {
                    totpPreview.setText(Lang.tr(this, "Preview: ", "झलक: ", "ઝલક: ") + TotpHelper.formatSpaced(code));
                    totpPreview.setVisibility(View.VISIBLE);
                } else {
                    totpPreview.setVisibility(View.GONE);
                }
                errTotp.setVisibility(View.GONE);
            } else {
                totpPreview.setVisibility(View.GONE);
                errTotp.setText(Lang.tr(this, "Invalid Base32 secret or otpauth:// URI", "अमान्य TOTP Base32 या otpauth:// लिंक", "અમાન્ય TOTP Base32 અથવા otpauth:// લિંક"));
                errTotp.setVisibility(View.VISIBLE);
            }
        };
        refreshTotpPreview.run();
        etTotp.addTextChangedListener(new TextWatcher() {
            @Override public void beforeTextChanged(CharSequence s, int start, int count, int after) {}
            @Override public void onTextChanged(CharSequence s, int start, int before, int count) { refreshTotpPreview.run(); }
            @Override public void afterTextChanged(Editable s) {}
        });

        extraCard.addView(UiHelper.label(this, Lang.tr(this, "Notes", "नोट्स", "નોંધ"), 12, UiHelper.TEXT_SEC, true),
                UiHelper.lpMatchWrap(this, 6, 0));
        etNotes = UiHelper.input(this, Lang.tr(this, "Recovery codes or extra info…", "रिकवरी कोड या अतिरिक्त जानकारी…", "રિકવરી કોડ અથવા વધારાની માહિતી…"),
                InputType.TYPE_CLASS_TEXT | InputType.TYPE_TEXT_FLAG_MULTI_LINE);
        etNotes.setMinLines(2);
        etNotes.setMaxLines(5);
        etNotes.setGravity(Gravity.TOP | Gravity.START);
        etNotes.setText(entry.notes);
        extraCard.addView(etNotes, UiHelper.lpMatchWrap(this, 6, 0));
        content.addView(extraCard, UiHelper.lpMatchWrap(this, 0, 18));
        AnimHelper.staggerSection(extraCard, 1);

        if (!isNew) {
            if (!linkedPackageName.isEmpty()) {
                Button launch = UiHelper.secondaryButton(this, Lang.tr(this, "Open Linked App", "लिंक्ड ऐप खोलें", "લિંક્ડ એપ ખોલો"));
                launch.setOnClickListener(v -> launchLinkedApp());
                content.addView(launch, UiHelper.lpMatchWrap(this, 0, 10));
                AnimHelper.staggerSection(launch, 2);
            }
            Button shareE2e = UiHelper.secondaryButton(this, Lang.tr(this, "Share Encrypted (E2E)", "एन्क्रिप्टेड शेयर (E2E)", "એન્ક્રિપ્ટેડ શેર (E2E)"));
            shareE2e.setTextColor(UiHelper.ACCENT_LIGHT);
            shareE2e.setOnClickListener(v -> {
                String name = etTitle.getText().toString().trim();
                String pw = etPass.getText().toString();
                if (name.isEmpty() || pw.isEmpty()) {
                    UiHelper.toast(this, Lang.tr(this, "Enter name and password before sharing", "शेयर से पहले नाम और पासवर्ड भरें", "શેર પહેલાં નામ અને પાસવર્ડ લખો"));
                    return;
                }
                VaultEntry live = entry.copy();
                live.title = name;
                live.category = selectedCategory;
                live.username = etUser.getText().toString().trim();
                live.password = pw;
                live.url = etUrl.getText().toString().trim();
                live.totpSecret = etTotp.getText().toString().trim();
                live.notes = etNotes.getText().toString();
                live.packageName = linkedPackageName;
                MainActivity.showShareE2eDialog(this, live);
            });
            content.addView(shareE2e, UiHelper.lpMatchWrap(this, 0, 12));
            AnimHelper.staggerSection(shareE2e, 2);
        }

        Button save = UiHelper.primaryButton(this,
                isNew ? Lang.tr(this, "Save Login", "लॉगिन सेव करें", "લૉગિન સેવ કરો")
                        : Lang.tr(this, "Save Changes", "बदलाव सेव करें", "ફેરફાર સેવ કરો"));
        save.setOnClickListener(v -> saveEntry(save));
        content.addView(save);
        AnimHelper.staggerSection(save, 3);

        FrameLayout bgStack = new FrameLayout(this);
        bgStack.setBackgroundColor(UiHelper.BG);
        bgStack.addView(new AnimHelper.LiquidAuroraView(this), new FrameLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.MATCH_PARENT));
        bgStack.addView(new AnimHelper.AmbientParticlesView(this), new FrameLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.MATCH_PARENT));
        root.setBackgroundColor(Color.TRANSPARENT);
        bgStack.addView(root, new FrameLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.MATCH_PARENT));
        setContentView(bgStack);
    }

    private void updateStrengthMeter(boolean animate) {
        String pw = etPass.getText().toString();
        double bits = PasswordGen.estimateEntropyBits(pw);
        strengthBar.setStrength(bits, animate);
        if (pw.isEmpty()) {
            strengthText.setText(Lang.tr(this, "Enter or generate a strong password", "मज़बूत पासवर्ड लिखें या बनाएँ", "મજબૂત પાસવર્ડ લખો કે બનાવો"));
            strengthText.setTextColor(UiHelper.TEXT_MUTED);
        } else {
            strengthText.setText(PasswordGen.strengthLabel(this, bits) + " · " + Math.round(bits) + " " + Lang.tr(this, "bits", "बिट्स", "બિટ્સ"));
            strengthText.setTextColor(PasswordGen.strengthColor(bits));
        }
    }

    private void saveEntry(Button saveBtn) {
        boolean hi = Lang.isHindi(this);
        if (errTitle != null) errTitle.setVisibility(View.GONE);
        if (errPass != null) errPass.setVisibility(View.GONE);
        String name = etTitle.getText().toString().trim();
        String pw = etPass.getText().toString();
        String rawTotp = etTotp == null ? "" : etTotp.getText().toString().trim();
        if (name.isEmpty()) {
            if (errTitle != null) {
                errTitle.setText(Lang.tr(this, "Enter an app or login name", "ऐप या लॉगिन का नाम दर्ज करें", "એપ અથવા લૉગિનનું નામ લખો"));
                errTitle.setVisibility(View.VISIBLE);
            }
            AnimHelper.shake(etTitle);
            etTitle.requestFocus();
            return;
        }
        if (pw.isEmpty()) {
            if (errPass != null) {
                errPass.setText(Lang.tr(this, "Enter or generate a password", "पासवर्ड दर्ज करें या जनरेट करें", "પાસવર્ડ લખો અથવા બનાવો"));
                errPass.setVisibility(View.VISIBLE);
            }
            AnimHelper.shake(etPass);
            etPass.requestFocus();
            return;
        }
        if (!rawTotp.isEmpty() && TotpHelper.parse(rawTotp) == null) {
            if (errTotp != null) {
                errTotp.setText(Lang.tr(this, "Invalid Base32 secret or otpauth:// URI", "अमान्य TOTP Base32 या otpauth:// लिंक", "અમાન્ય TOTP Base32 અથવા otpauth:// લિંક"));
                errTotp.setVisibility(View.VISIBLE);
            }
            AnimHelper.shake(etTotp);
            etTotp.requestFocus();
            return;
        }
        final VaultEntry toSave = entry.copy();
        toSave.title = name;
        toSave.category = selectedCategory;
        toSave.favorite = isFavorite;
        toSave.username = etUser.getText().toString().trim();
        toSave.password = pw;
        toSave.url = etUrl == null ? "" : etUrl.getText().toString().trim();
        toSave.totpSecret = rawTotp;
        toSave.notes = etNotes == null ? "" : etNotes.getText().toString();
        toSave.packageName = linkedPackageName;

        saveBtn.setEnabled(false);
        saveBtn.setText(Lang.tr(this, "Saving…", "सेव हो रहा…", "સેવ થઈ રહ્યું છે…"));
        activeSaveBtn = saveBtn;
        activeSavePulse = AnimHelper.startBusyPulse(saveBtn);
        final android.animation.ObjectAnimator pulse = activeSavePulse;
        AppExecutors.DISK.execute(() -> {
            try {
                VaultSession.upsertEntry(this, toSave);
                runOnUiThread(() -> {
                    if (isFinishing() || isDestroyed()) return;
                    entry = toSave;
                    AnimHelper.stopBusyPulse(pulse, saveBtn);
                    activeSavePulse = null;
                    saveBtn.setText(Lang.tr(this, "Saved ✓", "सेव हो गया ✓", "સેવ થયું ✓"));
                    saveBtn.setBackground(UiHelper.rippleGradient(UiHelper.OK, UiHelper.OK, this, 16));
                    AnimHelper.bump(saveBtn, 1.05f);
                    saveBtn.postDelayed(closeDelayTask, 260L);
                });
            } catch (Exception e) {
                runOnUiThread(() -> {
                    if (isFinishing() || isDestroyed()) return;
                    AnimHelper.stopBusyPulse(pulse, saveBtn);
                    activeSavePulse = null;
                    saveBtn.setEnabled(true);
                    saveBtn.setText(isNew
                            ? Lang.tr(this, "Save Login", "लॉगिन सेव करें", "લૉગિન સેવ કરો")
                            : Lang.tr(this, "Save Changes", "बदलाव सेव करें", "ફેરફાર સેવ કરો"));
                    UiHelper.toast(this, Lang.tr(this, "Could not save: ", "सेव नहीं हुआ: ", "સેવ ન થયું: ") + e.getMessage());
                });
            }
        });
    }

    private void showPasswordHistoryDialog() {
        if (entry.passwordHistory == null || entry.passwordHistory.isEmpty()) return;
        SimpleDateFormat fmt = new SimpleDateFormat("dd MMM yyyy, HH:mm", Locale.getDefault());
        String[] items = new String[entry.passwordHistory.size()];
        int[] icons = new int[items.length];
        int[] tints = new int[items.length];
        for (int i = 0; i < entry.passwordHistory.size(); i++) {
            VaultEntry.HistoryItem hi = entry.passwordHistory.get(i);
            String when = hi.changedAt > 0 ? fmt.format(new Date(hi.changedAt)) : Lang.tr(this, "Previous", "पुराना", "જૂનો");
            String masked = hi.password.length() <= 4 ? "••••"
                    : hi.password.substring(0, 2) + "••••" + hi.password.substring(hi.password.length() - 2);
            items[i] = masked + "  ·  " + when;
            icons[i] = R.drawable.ic_history;
            tints[i] = UiHelper.ACCENT_LIGHT;
        }
        UiHelper.showGlassMenu(this,
                Lang.tr(this, "History", "इतिहास", "ઇતિહાસ"),
                Lang.tr(this, "Previous Passwords", "पुराने पासवर्ड", "જૂના પાસવર્ડ"),
                items, icons, tints, which -> {
            VaultEntry.HistoryItem chosen = entry.passwordHistory.get(which);
            LinearLayout card = UiHelper.glassModalCard(this, 28, 22);
            TextView ey = UiHelper.label(this, Lang.tr(this, "PREVIOUS PASSWORD", "पुराना पासवर्ड", "જૂનો પાસવર્ડ"), 10, UiHelper.ACCENT_LIGHT, true);
            ey.setLetterSpacing(0.12f);
            card.addView(ey);
            TextView pwTv = UiHelper.label(this, chosen.password, 16, UiHelper.TEXT, true);
            pwTv.setTypeface(android.graphics.Typeface.MONOSPACE, android.graphics.Typeface.BOLD);
            pwTv.setTextIsSelectable(true);
            pwTv.setBackground(UiHelper.liquidGlass(this,
                    UiHelper.GLASS_WELL_TOP, UiHelper.GLASS_WELL_BOT,
                    UiHelper.isDark() ? 0x1EFFFFFF : 0xFFFFFFFF, UiHelper.STROKE, 16));
            pwTv.setPadding(UiHelper.dp(this, 14), UiHelper.dp(this, 14), UiHelper.dp(this, 14), UiHelper.dp(this, 14));
            card.addView(pwTv, UiHelper.lpMatchWrap(this, 12, 16));
            final AlertDialog[] ref = new AlertDialog[1];
            LinearLayout btns = new LinearLayout(this);
            btns.setOrientation(LinearLayout.HORIZONTAL);
            Button cp = UiHelper.secondaryButton(this, Lang.tr(this, "Copy", "कॉपी", "કોપી"));
            cp.setOnClickListener(v -> {
                UiHelper.copyToClipboard(this, Lang.tr(this, "Old password", "पुराना पासवर्ड", "જૂનો પાસવર્ડ"), chosen.password, true);
                if (ref[0] != null) ref[0].dismiss();
            });
            Button rest = UiHelper.primaryButton(this, Lang.tr(this, "Restore", "वापस लाएँ", "પાછો લાવો"));
            rest.setOnClickListener(v -> {
                etPass.setText(chosen.password);
                UiHelper.toast(this, Lang.tr(this, "Restored — tap Save Changes", "वापस आया — सेव करें", "પાછો આવ્યો — સેવ કરો"));
                if (ref[0] != null) ref[0].dismiss();
            });
            LinearLayout.LayoutParams l1 = new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f);
            l1.setMarginEnd(UiHelper.dp(this, 8));
            btns.addView(cp, l1);
            btns.addView(rest, new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f));
            card.addView(btns);
            ref[0] = UiHelper.showGlassDialog(this, card, true);
        });
    }

    private void confirmDelete() {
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
                                closeScreen();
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

    private static final class AppItem {
        final String label;
        final String pkg;
        final Drawable icon;
        AppItem(String label, String pkg, Drawable icon) {
            this.label = label;
            this.pkg = pkg;
            this.icon = icon;
        }
    }

    private void showSearchableAppPicker() {
        LinearLayout card = UiHelper.glassModalCard(this, 28, 20);
        TextView ey = UiHelper.label(this, Lang.tr(this, "LINK APP", "ऐप जोड़ें", "એપ જોડો"), 10, UiHelper.ACCENT_LIGHT, true);
        ey.setLetterSpacing(0.12f);
        card.addView(ey);
        card.addView(UiHelper.label(this, Lang.tr(this, "Choose App", "ऐप चुनें", "એપ પસંદ કરો"), 20, UiHelper.TEXT, true), UiHelper.lpMatchWrap(this, 4, 12));

        EditText search = UiHelper.input(this, Lang.tr(this, "Search apps…", "ऐप खोजें…", "એપ શોધો…"), InputType.TYPE_CLASS_TEXT);
        ImageButton clearBtn = UiHelper.iconButton(this, R.drawable.ic_close, UiHelper.TEXT_SEC, Color.TRANSPARENT, 34);
        clearBtn.setContentDescription("Clear search");
        clearBtn.setVisibility(View.GONE);
        clearBtn.setOnClickListener(v -> search.setText(""));
        card.addView(UiHelper.glassInputRow(this, search, R.drawable.ic_search, clearBtn), UiHelper.lpMatchWrap(this, 0, 12));

        int maxH = Math.min(UiHelper.dp(this, 360),
                Math.round(getResources().getDisplayMetrics().heightPixels * 0.46f));
        ScrollView sv = new ScrollView(this);
        sv.setVerticalScrollBarEnabled(false);
        LinearLayout list = UiHelper.groupedCard(this);
        // Shimmer skeleton rows while installed app icons load asynchronously
        for (int sk = 0; sk < 5; sk++) {
            if (sk > 0) list.addView(UiHelper.insetDivider(this, 66));
            LinearLayout sRow = new LinearLayout(this);
            sRow.setOrientation(LinearLayout.HORIZONTAL);
            sRow.setGravity(Gravity.CENTER_VERTICAL);
            sRow.setPadding(UiHelper.dp(this, 13), UiHelper.dp(this, 10), UiHelper.dp(this, 13), UiHelper.dp(this, 10));
            sRow.addView(new AnimHelper.SkeletonShimmerView(this, 12),
                    new LinearLayout.LayoutParams(UiHelper.dp(this, 40), UiHelper.dp(this, 40)));
            LinearLayout sCol = new LinearLayout(this);
            sCol.setOrientation(LinearLayout.VERTICAL);
            sCol.addView(new AnimHelper.SkeletonShimmerView(this, 6),
                    new LinearLayout.LayoutParams(UiHelper.dp(this, 130), UiHelper.dp(this, 14)));
            LinearLayout.LayoutParams slp2 = new LinearLayout.LayoutParams(UiHelper.dp(this, 190), UiHelper.dp(this, 10));
            slp2.topMargin = UiHelper.dp(this, 6);
            sCol.addView(new AnimHelper.SkeletonShimmerView(this, 5), slp2);
            LinearLayout.LayoutParams sClp = new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f);
            sClp.setMarginStart(UiHelper.dp(this, 12));
            sRow.addView(sCol, sClp);
            list.addView(sRow);
        }
        sv.addView(list);
        card.addView(sv, new LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, maxH));

        final AlertDialog[] dialogRef = new AlertDialog[1];
        Button cancel = UiHelper.secondaryButton(this, Lang.tr(this, "Cancel", "रद्द करें", "રદ કરો"));
        cancel.setOnClickListener(v -> { if (dialogRef[0] != null) dialogRef[0].dismiss(); });
        card.addView(cancel, UiHelper.lpMatchWrap(this, 12, 0));

        AlertDialog dialog = UiHelper.showGlassDialog(this, card, true);
        dialogRef[0] = dialog;

        final List<AppItem> apps = new ArrayList<>();
        final boolean[] loaded = {false};
        Runnable render = () -> {
            if (!loaded[0]) return;
            list.removeAllViews();
            String q = search.getText().toString().trim().toLowerCase(Locale.ROOT);
            int count = 0;
            for (AppItem app : apps) {
                if (!q.isEmpty() && !app.label.toLowerCase(Locale.ROOT).contains(q)
                        && !app.pkg.toLowerCase(Locale.ROOT).contains(q)) {
                    continue;
                }
                if (count > 0) list.addView(UiHelper.insetDivider(this, 66));
                LinearLayout row = new LinearLayout(this);
                row.setOrientation(LinearLayout.HORIZONTAL);
                row.setGravity(Gravity.CENTER_VERTICAL);
                row.setPadding(UiHelper.dp(this, 13), UiHelper.dp(this, 10), UiHelper.dp(this, 13), UiHelper.dp(this, 10));
                row.setBackground(new android.graphics.drawable.RippleDrawable(
                        android.content.res.ColorStateList.valueOf(UiHelper.GLASS_RIPPLE), null,
                        UiHelper.roundRect(Color.WHITE, 0, 0, this, 0)));

                // Real installed app logo next to name & package!
                ImageView iconIv = new ImageView(this);
                iconIv.setScaleType(ImageView.ScaleType.FIT_CENTER);
                if (app.icon != null) iconIv.setImageDrawable(app.icon);
                else iconIv.setImageResource(R.drawable.ic_apps);
                LinearLayout.LayoutParams iconLp = new LinearLayout.LayoutParams(UiHelper.dp(this, 40), UiHelper.dp(this, 40));
                iconLp.setMarginEnd(UiHelper.dp(this, 12));
                row.addView(iconIv, iconLp);

                LinearLayout col = new LinearLayout(this);
                col.setOrientation(LinearLayout.VERTICAL);
                TextView name = UiHelper.label(this, app.label, 14, UiHelper.TEXT, true);
                name.setSingleLine(true);
                name.setEllipsize(TextUtils.TruncateAt.END);
                TextView pkg = UiHelper.label(this, app.pkg, 12, UiHelper.TEXT_SEC, false);
                pkg.setSingleLine(true);
                pkg.setEllipsize(TextUtils.TruncateAt.END);
                col.addView(name);
                col.addView(pkg);
                row.addView(col, new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f));

                row.setOnClickListener(v -> {
                    linkedPackageName = app.pkg;
                    if (linkedPkgLabel != null && linkedPkgRow != null) {
                        linkedPkgLabel.setText(Lang.tr(this, "Linked app: ", "लिंक्ड ऐप: ", "લિંક્ડ એપ: ") + app.pkg);
                        linkedPkgRow.setVisibility(View.VISIBLE);
                    }
                    if (etTitle.getText().toString().trim().isEmpty()) {
                        etTitle.setText(app.label);
                    }
                    dialog.dismiss();
                });
                list.addView(row);
                count++;
            }
            if (count == 0) {
                TextView empty = UiHelper.label(this, apps.isEmpty()
                        ? Lang.tr(this, "No launchable apps found.", "कोई ऐप नहीं मिला।", "કોઈ એપ મળી નથી.")
                        : Lang.tr(this, "No matching apps.", "मिलता-जुलता ऐप नहीं मिला।", "મેળ ખાતી એપ મળી નથી."),
                        13, UiHelper.TEXT_SEC, false);
                empty.setGravity(Gravity.CENTER);
                empty.setPadding(UiHelper.dp(this, 14), UiHelper.dp(this, 22), UiHelper.dp(this, 14), UiHelper.dp(this, 22));
                list.addView(empty);
            }
        };
        search.addTextChangedListener(new TextWatcher() {
            @Override public void beforeTextChanged(CharSequence s, int start, int count, int after) {}
            @Override public void onTextChanged(CharSequence s, int start, int before, int count) {
                clearBtn.setVisibility(s.length() == 0 ? View.GONE : View.VISIBLE);
                render.run();
            }
            @Override public void afterTextChanged(Editable s) {}
        });

        final String selfPkg = getPackageName();
        AppExecutors.CPU.execute(() -> {
            PackageManager pm = getPackageManager();
            Intent mainIntent = new Intent(Intent.ACTION_MAIN);
            mainIntent.addCategory(Intent.CATEGORY_LAUNCHER);
            List<ResolveInfo> resolved = null;
            try {
                resolved = pm.queryIntentActivities(mainIntent, 0);
            } catch (Throwable ignored) {}
            List<AppItem> found = new ArrayList<>();
            java.util.Set<String> seenPkgs = new java.util.HashSet<>();
            if (resolved != null) {
                for (ResolveInfo ri : resolved) {
                    if (ri == null || ri.activityInfo == null) continue;
                    String pkg = ri.activityInfo.packageName;
                    if (pkg == null || selfPkg.equals(pkg) || !seenPkgs.add(pkg)) continue;
                    String lbl = pkg;
                    try {
                        CharSequence lblCs = ri.loadLabel(pm);
                        if (lblCs != null && lblCs.length() > 0) lbl = lblCs.toString();
                    } catch (Throwable ignored) {}
                    Drawable icon = null;
                    try { icon = ri.loadIcon(pm); } catch (Throwable ignored) {}
                    found.add(new AppItem(lbl, pkg, icon));
                }
            }
            Collections.sort(found, Comparator.comparing(a -> a.label.toLowerCase(Locale.ROOT)));
            runOnUiThread(() -> {
                if (isFinishing() || isDestroyed() || !dialog.isShowing()) return;
                apps.clear();
                apps.addAll(found);
                loaded[0] = true;
                render.run();
            });
        });
    }

    private void launchLinkedApp() {
        try {
            if (!linkedPackageName.isEmpty()) {
                Intent li = getPackageManager().getLaunchIntentForPackage(linkedPackageName);
                if (li != null) {
                    VaultApp.suppressNextBackgroundLock();
                    startActivity(li);
                    return;
                }
            }
            UiHelper.toast(this, Lang.tr(this, "Could not launch app", "ऐप नहीं खुला", "એપ ન ખુલી"));
        } catch (Throwable t) {
            VaultApp.clearSuppressedLock();
            UiHelper.toast(this, Lang.tr(this, "Could not launch app", "ऐप नहीं खुला", "એપ ન ખુલી"));
        }
    }
}
