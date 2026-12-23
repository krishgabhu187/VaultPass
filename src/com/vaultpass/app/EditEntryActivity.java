package com.vaultpass.app;

import android.app.Activity;
import android.app.AlertDialog;
import android.content.Intent;
import android.content.pm.PackageManager;
import android.content.pm.ResolveInfo;
import android.graphics.Typeface;
import android.net.Uri;
import android.os.Build;
import android.os.Bundle;
import android.os.Handler;
import android.os.Looper;
import android.text.Editable;
import android.text.InputType;
import android.text.TextUtils;
import android.text.TextWatcher;
import android.view.Gravity;
import android.view.View;
import android.view.ViewGroup;
import android.widget.Button;
import android.widget.EditText;
import android.widget.ImageButton;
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

/** Grouped, minimal, 1Password-grade Entry editor & viewer (VaultPass 2.0 Titanium & Sapphire). */
public class EditEntryActivity extends Activity {
    public static final String EXTRA_ENTRY_ID = "entry_id";

    private VaultEntry entry;
    private String initialSnapshot = "";
    private boolean isNew = true;
    private boolean passwordVisible = false;
    private boolean isFavorite = false;
    private String selectedCategory = VaultEntry.CAT_LOGIN;

    private EditText etTitle, etUser, etPass, etUrl, etPkg, etNotes, etTotp;
    private AnimHelper.StrengthBarView strengthBar;
    private TextView strengthText;
    private LinearLayout totpLiveRow;
    private TextView totpCodeTv;
    private AnimHelper.CountdownRingView totpRing;
    private final Handler totpHandler = new Handler(Looper.getMainLooper());
    private final Runnable totpTicker = new Runnable() {
        @Override public void run() {
            if (!VaultSession.isUnlocked(EditEntryActivity.this) || isFinishing() || isDestroyed()) return;
            updateLiveTotp();
            totpHandler.postDelayed(this, 1000L);
        }
    };
    private final List<Button> catButtons = new ArrayList<>();
    private View catPill;
    private OnBackInvokedCallback backCallback;

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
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
                selectedCategory = existing.category;
                isFavorite = existing.favorite;
            }
        }
        if (entry == null) {
            entry = new VaultEntry();
            isNew = true;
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
        totpHandler.removeCallbacks(totpTicker);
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
            totpHandler.removeCallbacks(totpTicker);
            totpHandler.post(totpTicker);
        }
    }

    @Override
    protected void onPause() {
        totpHandler.removeCallbacks(totpTicker);
        super.onPause();
    }

    @Override
    @SuppressWarnings("deprecation")
    public void onBackPressed() {
        handleBackRequest();
    }

    private void handleBackRequest() {
        if (!currentSnapshot().equals(initialSnapshot)) {
            new AlertDialog.Builder(this, android.R.style.Theme_Material_Dialog_Alert)
                    .setTitle("Discard changes?")
                    .setMessage("Your unsaved edits will be lost.")
                    .setPositiveButton("Discard", (d, w) -> closeScreen())
                    .setNegativeButton("Keep Editing", null)
                    .show();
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
        return selectedCategory + "\0" + isFavorite + "\0" + etTitle.getText() + "\0" + etUser.getText()
                + "\0" + etPass.getText() + "\0" + etUrl.getText() + "\0"
                + etPkg.getText() + "\0" + etTotp.getText() + "\0" + etNotes.getText();
    }

    private void buildUi() {
        LinearLayout root = new LinearLayout(this);
        root.setOrientation(LinearLayout.VERTICAL);
        root.setBackgroundResource(R.drawable.bg_screen_gradient);
        UiHelper.applySystemBarInsets(root, true);

        // Clean top bar
        LinearLayout top = new LinearLayout(this);
        top.setOrientation(LinearLayout.HORIZONTAL);
        top.setGravity(Gravity.CENTER_VERTICAL);
        top.setPadding(UiHelper.dp(this, 14), UiHelper.dp(this, 10), UiHelper.dp(this, 14), UiHelper.dp(this, 10));

        ImageButton back = UiHelper.iconButton(this, R.drawable.ic_back, UiHelper.TEXT, UiHelper.SURFACE, 40);
        back.setOnClickListener(v -> handleBackRequest());
        top.addView(back);

        TextView heading = UiHelper.label(this, isNew ? "New Login" : "Edit Login", 18, UiHelper.TEXT, true);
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
            LinearLayout.LayoutParams dlp = new LinearLayout.LayoutParams(UiHelper.dp(this, 40), UiHelper.dp(this, 40));
            dlp.setMarginStart(UiHelper.dp(this, 8));
            delBtn.setOnClickListener(v -> confirmDelete());
            top.addView(delBtn, dlp);
        }
        root.addView(top);

        ScrollView scroll = new ScrollView(this);
        LinearLayout content = new LinearLayout(this);
        content.setOrientation(LinearLayout.VERTICAL);
        content.setPadding(UiHelper.dp(this, 16), UiHelper.dp(this, 4), UiHelper.dp(this, 16), UiHelper.dp(this, 28));
        scroll.addView(content);
        root.addView(scroll, new LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, 0, 1f));

        // Segmented category control with sliding Sapphire indicator pill
        android.widget.FrameLayout catHost = new android.widget.FrameLayout(this);
        catHost.setBackground(UiHelper.roundRect(UiHelper.SURFACE, UiHelper.STROKE, 1, this, 12));
        catHost.setPadding(UiHelper.dp(this, 3), UiHelper.dp(this, 3), UiHelper.dp(this, 3), UiHelper.dp(this, 3));
        catPill = new View(this);
        catPill.setBackground(UiHelper.roundRect(UiHelper.ACCENT, 0, 0, this, 9));
        catHost.addView(catPill, new android.widget.FrameLayout.LayoutParams(
                UiHelper.dp(this, 60), UiHelper.dp(this, 34), Gravity.START | Gravity.CENTER_VERTICAL));

        LinearLayout catBar = new LinearLayout(this);
        catBar.setOrientation(LinearLayout.HORIZONTAL);
        String[] cats = {VaultEntry.CAT_LOGIN, VaultEntry.CAT_APP, VaultEntry.CAT_WEB, VaultEntry.CAT_OTHER};
        catButtons.clear();
        for (String cat : cats) {
            Button cb = UiHelper.pillButton(this, cat, UiHelper.TEXT_SEC,
                    UiHelper.roundRect(android.graphics.Color.TRANSPARENT, 0, 0, this, 9), 12, 8);
            cb.setOnClickListener(v -> {
                selectedCategory = cat;
                updateCategoryChips(true);
            });
            catBar.addView(cb, new LinearLayout.LayoutParams(0, UiHelper.dp(this, 34), 1f));
            catButtons.add(cb);
        }
        catHost.addView(catBar, new android.widget.FrameLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT));
        catHost.addOnLayoutChangeListener((v, l, t, r, b, ol, ot, or, ob) -> {
            if (r - l != or - ol) updateCategoryChips(false);
        });
        catHost.post(() -> updateCategoryChips(false));
        content.addView(catHost, UiHelper.lpMatchWrap(this, 2, 16));
        AnimHelper.staggerSection(catHost, 0);

        // 1. Credentials Section
        content.addView(UiHelper.sectionHeader(this, "Credentials"), UiHelper.lpMatchWrap(this, 0, 8));
        LinearLayout credCard = UiHelper.card(this, UiHelper.SURFACE, UiHelper.STROKE, 18, 16);

        credCard.addView(UiHelper.label(this, "Title *", 12, UiHelper.TEXT_SEC, true));
        etTitle = UiHelper.input(this, "Instagram, Bank, Wi-Fi, Office…",
                InputType.TYPE_CLASS_TEXT | InputType.TYPE_TEXT_FLAG_CAP_WORDS);
        etTitle.setText(entry.title);
        credCard.addView(etTitle, UiHelper.lpMatchWrap(this, 5, 12));

        credCard.addView(UiHelper.label(this, "Username / Email / Phone", 12, UiHelper.TEXT_SEC, true));
        LinearLayout userRow = new LinearLayout(this);
        userRow.setOrientation(LinearLayout.HORIZONTAL);
        userRow.setGravity(Gravity.CENTER_VERTICAL);
        etUser = UiHelper.input(this, "name@example.com",
                InputType.TYPE_CLASS_TEXT | InputType.TYPE_TEXT_VARIATION_EMAIL_ADDRESS);
        etUser.setText(entry.username);
        userRow.addView(etUser, new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f));
        ImageButton copyUser = UiHelper.iconButton(this, R.drawable.ic_copy, UiHelper.ACCENT_LIGHT, UiHelper.SURFACE2, 46);
        LinearLayout.LayoutParams cuLp = new LinearLayout.LayoutParams(UiHelper.dp(this, 46), UiHelper.dp(this, 46));
        cuLp.setMarginStart(UiHelper.dp(this, 6));
        copyUser.setOnClickListener(v -> {
            String u = etUser.getText().toString();
            UiHelper.copyToClipboard(this, "Username", u, false);
            if (!u.isEmpty()) AnimHelper.flashCopyCheckSurface(copyUser, R.drawable.ic_copy, UiHelper.ACCENT_LIGHT);
        });
        userRow.addView(copyUser, cuLp);
        credCard.addView(userRow, UiHelper.lpMatchWrap(this, 5, 12));

        credCard.addView(UiHelper.label(this, "Password / PIN *", 12, UiHelper.TEXT_SEC, true));
        LinearLayout passRow = new LinearLayout(this);
        passRow.setOrientation(LinearLayout.HORIZONTAL);
        passRow.setGravity(Gravity.CENTER_VERTICAL);
        etPass = UiHelper.input(this, "Enter or generate password",
                InputType.TYPE_CLASS_TEXT | InputType.TYPE_TEXT_VARIATION_PASSWORD);
        etPass.setText(entry.password);
        passRow.addView(etPass, new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f));
        ImageButton copyPwBtn = UiHelper.iconButton(this, R.drawable.ic_copy, UiHelper.ACCENT_LIGHT, UiHelper.SURFACE2, 46);
        LinearLayout.LayoutParams cpLp = new LinearLayout.LayoutParams(UiHelper.dp(this, 46), UiHelper.dp(this, 46));
        cpLp.setMarginStart(UiHelper.dp(this, 6));
        copyPwBtn.setOnClickListener(v -> {
            String p = etPass.getText().toString();
            UiHelper.copyToClipboard(this, "Password", p, true);
            if (!p.isEmpty()) AnimHelper.flashCopyCheckSurface(copyPwBtn, R.drawable.ic_copy, UiHelper.ACCENT_LIGHT);
        });
        passRow.addView(copyPwBtn, cpLp);
        credCard.addView(passRow, UiHelper.lpMatchWrap(this, 5, 6));

        strengthBar = new AnimHelper.StrengthBarView(this);
        credCard.addView(strengthBar, new LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, UiHelper.dp(this, 4)));
        strengthText = UiHelper.label(this, "", 11, UiHelper.TEXT_MUTED, true);
        credCard.addView(strengthText, UiHelper.lpMatchWrap(this, 4, 10));
        updateStrengthMeter(false);
        etPass.addTextChangedListener(new TextWatcher() {
            @Override public void beforeTextChanged(CharSequence s, int start, int count, int after) {}
            @Override public void onTextChanged(CharSequence s, int start, int before, int count) { updateStrengthMeter(true); }
            @Override public void afterTextChanged(Editable s) {}
        });

        LinearLayout pwTools = new LinearLayout(this);
        pwTools.setOrientation(LinearLayout.HORIZONTAL);
        Button btnShow = UiHelper.pillButton(this, "Show", UiHelper.TEXT,
                UiHelper.rippleRect(UiHelper.SURFACE2, UiHelper.STROKE_BRIGHT, 1, this, 10), 12, 10);
        Button btnGen = UiHelper.pillButton(this, "Generate", UiHelper.ACCENT_LIGHT,
                UiHelper.rippleRect(UiHelper.ACCENT_SOFT, 0x443B82F6, 1, this, 10), 12, 10);
        btnShow.setOnClickListener(v -> {
            passwordVisible = !passwordVisible;
            UiHelper.setPasswordVisible(etPass, passwordVisible, true);
            btnShow.setText(passwordVisible ? "Hide" : "Show");
        });
        btnGen.setOnClickListener(v -> {
            String generated = PasswordGen.generate(20, true, true, true, true, true);
            etPass.setText(generated);
            passwordVisible = true;
            UiHelper.setPasswordVisible(etPass, true, true);
            btnShow.setText("Hide");
            UiHelper.toast(this, "Generated 20-char password");
        });
        LinearLayout.LayoutParams l1 = new LinearLayout.LayoutParams(0, UiHelper.dp(this, 38), 1f);
        l1.setMarginEnd(UiHelper.dp(this, 6));
        pwTools.addView(btnShow, l1);
        pwTools.addView(btnGen, new LinearLayout.LayoutParams(0, UiHelper.dp(this, 38), 1f));
        if (entry.passwordHistory != null && !entry.passwordHistory.isEmpty()) {
            Button btnHist = UiHelper.pillButton(this, "History (" + entry.passwordHistory.size() + ")", UiHelper.TEXT,
                    UiHelper.rippleRect(UiHelper.SURFACE2, UiHelper.STROKE_BRIGHT, 1, this, 10), 12, 8);
            btnHist.setOnClickListener(v -> showPasswordHistoryDialog());
            LinearLayout.LayoutParams l3 = new LinearLayout.LayoutParams(0, UiHelper.dp(this, 38), 1f);
            l3.setMarginStart(UiHelper.dp(this, 6));
            pwTools.addView(btnHist, l3);
        }
        credCard.addView(pwTools);
        content.addView(credCard, UiHelper.lpMatchWrap(this, 0, 16));
        AnimHelper.staggerSection(credCard, 1);

        // 2. Two-Factor (2FA / TOTP) Section
        content.addView(UiHelper.sectionHeader(this, "Two-Factor Authentication"), UiHelper.lpMatchWrap(this, 0, 8));
        LinearLayout totpCard = UiHelper.card(this, UiHelper.SURFACE, UiHelper.STROKE, 18, 16);
        AnimHelper.enableSmoothLayout(totpCard);
        etTotp = UiHelper.input(this, "Base32 secret or otpauth:// URI",
                InputType.TYPE_CLASS_TEXT | InputType.TYPE_TEXT_FLAG_NO_SUGGESTIONS);
        etTotp.setText(entry.totpSecret == null ? "" : entry.totpSecret);
        totpCard.addView(etTotp);

        totpLiveRow = new LinearLayout(this);
        totpLiveRow.setOrientation(LinearLayout.HORIZONTAL);
        totpLiveRow.setGravity(Gravity.CENTER_VERTICAL);
        totpLiveRow.setBackground(UiHelper.roundRect(UiHelper.ACCENT_SOFT, 0x443B82F6, 1, this, 12));
        totpLiveRow.setPadding(UiHelper.dp(this, 12), UiHelper.dp(this, 10), UiHelper.dp(this, 10), UiHelper.dp(this, 10));
        totpRing = new AnimHelper.CountdownRingView(this);
        LinearLayout.LayoutParams ringLp = new LinearLayout.LayoutParams(UiHelper.dp(this, 34), UiHelper.dp(this, 34));
        ringLp.setMarginEnd(UiHelper.dp(this, 12));
        totpLiveRow.addView(totpRing, ringLp);
        totpCodeTv = UiHelper.label(this, "------", 20, UiHelper.ACCENT_LIGHT, true);
        totpCodeTv.setTypeface(Typeface.MONOSPACE, Typeface.BOLD);
        totpCodeTv.setSingleLine(true);
        totpLiveRow.addView(totpCodeTv, new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f));
        ImageButton copyTotp = UiHelper.iconButton(this, R.drawable.ic_copy, UiHelper.ACCENT_LIGHT, UiHelper.SURFACE2, 36);
        copyTotp.setOnClickListener(v -> {
            String code = TotpHelper.currentCode(etTotp.getText().toString());
            if (code != null) {
                UiHelper.copyToClipboard(this, "2FA Code", code, true);
                AnimHelper.flashCopyCheckSurface(copyTotp, R.drawable.ic_copy, UiHelper.ACCENT_LIGHT);
            }
        });
        totpLiveRow.addView(copyTotp);
        totpLiveRow.setVisibility(View.GONE);
        totpCard.addView(totpLiveRow, UiHelper.lpMatchWrap(this, 10, 0));
        etTotp.addTextChangedListener(new TextWatcher() {
            @Override public void beforeTextChanged(CharSequence s, int start, int count, int after) {}
            @Override public void onTextChanged(CharSequence s, int start, int before, int count) { updateLiveTotp(); }
            @Override public void afterTextChanged(Editable s) {}
        });
        updateLiveTotp();
        content.addView(totpCard, UiHelper.lpMatchWrap(this, 0, 16));
        AnimHelper.staggerSection(totpCard, 2);

        // 3. Autofill Matching Section
        content.addView(UiHelper.sectionHeader(this, "Autofill Linking"), UiHelper.lpMatchWrap(this, 0, 8));
        LinearLayout linkCard = UiHelper.card(this, UiHelper.SURFACE, UiHelper.STROKE, 18, 16);
        linkCard.addView(UiHelper.label(this, "Website domain", 12, UiHelper.TEXT_SEC, true));
        etUrl = UiHelper.input(this, "instagram.com or github.com",
                InputType.TYPE_CLASS_TEXT | InputType.TYPE_TEXT_VARIATION_URI);
        etUrl.setText(entry.url);
        linkCard.addView(etUrl, UiHelper.lpMatchWrap(this, 5, 12));

        linkCard.addView(UiHelper.label(this, "Android app package", 12, UiHelper.TEXT_SEC, true));
        LinearLayout pkgRow = new LinearLayout(this);
        pkgRow.setOrientation(LinearLayout.HORIZONTAL);
        pkgRow.setGravity(Gravity.CENTER_VERTICAL);
        etPkg = UiHelper.input(this, "com.instagram.android", InputType.TYPE_CLASS_TEXT);
        etPkg.setText(entry.packageName);
        pkgRow.addView(etPkg, new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f));
        Button pickApp = UiHelper.pillButton(this, "Pick App", UiHelper.TEXT,
                UiHelper.rippleRect(UiHelper.SURFACE2, UiHelper.STROKE_BRIGHT, 1, this, 12), 12, 14);
        LinearLayout.LayoutParams pkLp = new LinearLayout.LayoutParams(ViewGroup.LayoutParams.WRAP_CONTENT, UiHelper.dp(this, 46));
        pkLp.setMarginStart(UiHelper.dp(this, 6));
        pickApp.setOnClickListener(v -> showSearchableAppPicker());
        pkgRow.addView(pickApp, pkLp);
        linkCard.addView(pkgRow, UiHelper.lpMatchWrap(this, 5, 0));
        content.addView(linkCard, UiHelper.lpMatchWrap(this, 0, 16));
        AnimHelper.staggerSection(linkCard, 3);

        // 4. Notes Section
        content.addView(UiHelper.sectionHeader(this, "Notes"), UiHelper.lpMatchWrap(this, 0, 8));
        LinearLayout noteCard = UiHelper.card(this, UiHelper.SURFACE, UiHelper.STROKE, 18, 16);
        etNotes = UiHelper.input(this, "Recovery codes, security questions…",
                InputType.TYPE_CLASS_TEXT | InputType.TYPE_TEXT_FLAG_MULTI_LINE);
        etNotes.setMinLines(2);
        etNotes.setGravity(Gravity.TOP | Gravity.START);
        etNotes.setText(entry.notes);
        noteCard.addView(etNotes);
        content.addView(noteCard, UiHelper.lpMatchWrap(this, 0, 16));
        AnimHelper.staggerSection(noteCard, 4);

        if (!isNew && (!entry.url.isEmpty() || !entry.packageName.isEmpty())) {
            Button launch = UiHelper.secondaryButton(this, !entry.packageName.isEmpty() ? "Open Linked App" : "Open Website");
            launch.setOnClickListener(v -> launchTarget());
            content.addView(launch, UiHelper.lpMatchWrap(this, 0, 10));
            AnimHelper.staggerSection(launch, 5);
        }

        Button save = UiHelper.primaryButton(this, isNew ? "Save Login" : "Save Changes");
        save.setOnClickListener(v -> saveEntry());
        content.addView(save);
        AnimHelper.staggerSection(save, 6);

        android.widget.FrameLayout bgStack = new android.widget.FrameLayout(this);
        bgStack.setBackgroundResource(R.drawable.bg_screen_gradient);
        bgStack.addView(new AnimHelper.AmbientParticlesView(this), new android.widget.FrameLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.MATCH_PARENT));
        root.setBackgroundColor(android.graphics.Color.TRANSPARENT);
        bgStack.addView(root, new android.widget.FrameLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.MATCH_PARENT));
        setContentView(bgStack);
    }

    private void updateStrengthMeter(boolean animate) {
        String pw = etPass.getText().toString();
        double bits = PasswordGen.estimateEntropyBits(pw);
        strengthBar.setStrength(bits, animate);
        if (pw.isEmpty()) {
            strengthText.setText("Enter or generate a strong password");
            strengthText.setTextColor(UiHelper.TEXT_MUTED);
        } else {
            strengthText.setText(PasswordGen.strengthLabel(bits) + " · " + Math.round(bits) + " bits");
            strengthText.setTextColor(PasswordGen.strengthColor(bits));
        }
    }

    private void updateCategoryChips(boolean animate) {
        int activeIdx = 0;
        for (int i = 0; i < catButtons.size(); i++) {
            Button b = catButtons.get(i);
            boolean active = b.getText().toString().equals(selectedCategory);
            if (active) activeIdx = i;
            b.setTextColor(active ? UiHelper.ON_ACCENT : UiHelper.TEXT_SEC);
            b.setTypeface(Typeface.create("sans-serif-medium", active ? Typeface.BOLD : Typeface.NORMAL));
        }
        if (catPill != null && activeIdx < catButtons.size()) {
            Button target = catButtons.get(activeIdx);
            if (target.getWidth() > 0) {
                ViewGroup.LayoutParams lp = catPill.getLayoutParams();
                if (lp.width != target.getWidth()) {
                    lp.width = target.getWidth();
                    catPill.setLayoutParams(lp);
                }
                if (animate) {
                    catPill.animate().translationX(target.getX()).setDuration(260)
                            .setInterpolator(AnimHelper.EASE_SPRING).start();
                    AnimHelper.bump(target, 1.06f);
                } else {
                    catPill.setTranslationX(target.getX());
                }
            }
        }
    }

    private void saveEntry() {
        String title = etTitle.getText().toString().trim();
        String pw = etPass.getText().toString();
        if (title.isEmpty()) {
            AnimHelper.shake(etTitle);
            UiHelper.toast(this, "Enter a title");
            etTitle.requestFocus();
            return;
        }
        if (pw.isEmpty()) {
            AnimHelper.shake(etPass);
            UiHelper.toast(this, "Enter or generate a password");
            etPass.requestFocus();
            return;
        }
        String totpRaw = etTotp.getText().toString().trim();
        if (!totpRaw.isEmpty() && TotpHelper.parse(totpRaw) == null) {
            AnimHelper.shake(etTotp);
            UiHelper.toast(this, "Invalid 2FA Base32 secret or otpauth:// URI");
            etTotp.requestFocus();
            return;
        }
        entry.title = title;
        entry.category = selectedCategory;
        entry.favorite = isFavorite;
        entry.username = etUser.getText().toString().trim();
        entry.password = pw;
        entry.url = VaultEntry.normalizeHost(etUrl.getText().toString());
        entry.packageName = etPkg.getText().toString().trim();
        entry.totpSecret = totpRaw;
        entry.notes = etNotes.getText().toString().trim();
        try {
            VaultSession.upsertEntry(this, entry);
            UiHelper.toast(this, "Saved");
            closeScreen();
        } catch (Exception e) {
            UiHelper.toast(this, "Could not save: " + e.getMessage());
        }
    }

    private void updateLiveTotp() {
        if (totpLiveRow == null || etTotp == null) return;
        String raw = etTotp.getText().toString().trim();
        String code = TotpHelper.currentCode(raw);
        if (code == null) {
            totpLiveRow.setVisibility(View.GONE);
            return;
        }
        int rem = TotpHelper.secondsRemaining(raw);
        int per = TotpHelper.periodSeconds(raw);
        totpLiveRow.setVisibility(View.VISIBLE);
        totpCodeTv.setText(TotpHelper.formatSpaced(code));
        totpCodeTv.setTextColor(rem <= 6 ? UiHelper.DANGER : UiHelper.ACCENT_LIGHT);
        if (totpRing != null) totpRing.setRemaining(rem, per);
    }

    private void showPasswordHistoryDialog() {
        if (entry.passwordHistory == null || entry.passwordHistory.isEmpty()) return;
        SimpleDateFormat fmt = new SimpleDateFormat("dd MMM yyyy, HH:mm", Locale.getDefault());
        String[] items = new String[entry.passwordHistory.size()];
        for (int i = 0; i < entry.passwordHistory.size(); i++) {
            VaultEntry.HistoryItem hi = entry.passwordHistory.get(i);
            String when = hi.changedAt > 0 ? fmt.format(new Date(hi.changedAt)) : "Previous";
            String masked = hi.password.length() <= 4 ? "••••"
                    : hi.password.substring(0, 2) + "••••" + hi.password.substring(hi.password.length() - 2);
            items[i] = masked + "   (" + when + ")";
        }
        new AlertDialog.Builder(this, android.R.style.Theme_Material_Dialog_Alert)
                .setTitle("Password History")
                .setItems(items, (d, which) -> {
                    VaultEntry.HistoryItem chosen = entry.passwordHistory.get(which);
                    new AlertDialog.Builder(this, android.R.style.Theme_Material_Dialog_Alert)
                            .setTitle("Previous Password")
                            .setMessage(chosen.password)
                            .setPositiveButton("Restore", (d2, w2) -> {
                                etPass.setText(chosen.password);
                                UiHelper.toast(this, "Restored — tap Save Changes");
                            })
                            .setNeutralButton("Copy", (d2, w2) ->
                                    UiHelper.copyToClipboard(this, "Old password", chosen.password, true))
                            .setNegativeButton("Close", null)
                            .show();
                })
                .setNegativeButton("Close", null)
                .show();
    }

    private void confirmDelete() {
        new AlertDialog.Builder(this, android.R.style.Theme_Material_Dialog_Alert)
                .setTitle("Delete \"" + entry.title + "\"?")
                .setMessage("This removes the login permanently from your vault.")
                .setPositiveButton("Delete", (d, w) -> {
                    try {
                        VaultSession.deleteEntry(this, entry.id);
                        UiHelper.toast(this, "Deleted");
                        closeScreen();
                    } catch (Exception e) {
                        UiHelper.toast(this, "Delete failed");
                    }
                })
                .setNegativeButton("Cancel", null)
                .show();
    }

    private void showSearchableAppPicker() {
        PackageManager pm = getPackageManager();
        Intent mainIntent = new Intent(Intent.ACTION_MAIN);
        mainIntent.addCategory(Intent.CATEGORY_LAUNCHER);
        List<ResolveInfo> resolved = pm.queryIntentActivities(mainIntent, 0);
        List<String[]> apps = new ArrayList<>();
        String selfPkg = getPackageName();
        for (ResolveInfo ri : resolved) {
            if (ri.activityInfo == null) continue;
            String pkg = ri.activityInfo.packageName;
            if (selfPkg.equals(pkg)) continue;
            CharSequence label = ri.loadLabel(pm);
            apps.add(new String[]{label == null ? pkg : label.toString(), pkg});
        }
        Collections.sort(apps, Comparator.comparing(a -> a[0].toLowerCase(Locale.ROOT)));
        if (apps.isEmpty()) {
            UiHelper.toast(this, "No launchable apps found");
            return;
        }

        LinearLayout container = new LinearLayout(this);
        container.setOrientation(LinearLayout.VERTICAL);
        int p = UiHelper.dp(this, 14);
        container.setPadding(p, p, p, p);

        EditText search = UiHelper.input(this, "Search apps…", InputType.TYPE_CLASS_TEXT);
        container.addView(search, UiHelper.lpMatchWrap(this, 0, 10));

        int maxH = Math.min(UiHelper.dp(this, 360),
                Math.round(getResources().getDisplayMetrics().heightPixels * 0.48f));
        ScrollView sv = new ScrollView(this);
        LinearLayout list = UiHelper.groupedCard(this);
        sv.addView(list);
        container.addView(sv, new LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, maxH));

        AlertDialog dialog = new AlertDialog.Builder(this, android.R.style.Theme_Material_Dialog_Alert)
                .setTitle("Choose App")
                .setView(container)
                .setNegativeButton("Cancel", null)
                .create();

        Runnable render = () -> {
            list.removeAllViews();
            String q = search.getText().toString().trim().toLowerCase(Locale.ROOT);
            int count = 0;
            for (String[] app : apps) {
                if (!q.isEmpty() && !app[0].toLowerCase(Locale.ROOT).contains(q) && !app[1].toLowerCase(Locale.ROOT).contains(q)) {
                    continue;
                }
                if (count > 0) list.addView(UiHelper.insetDivider(this, 14));
                LinearLayout row = new LinearLayout(this);
                row.setOrientation(LinearLayout.VERTICAL);
                row.setPadding(UiHelper.dp(this, 14), UiHelper.dp(this, 11), UiHelper.dp(this, 14), UiHelper.dp(this, 11));
                row.setBackground(new android.graphics.drawable.RippleDrawable(
                        android.content.res.ColorStateList.valueOf(0x1AFFFFFF), null,
                        UiHelper.roundRect(android.graphics.Color.WHITE, 0, 0, this, 0)));
                TextView name = UiHelper.label(this, app[0], 14, UiHelper.TEXT, true);
                name.setSingleLine(true);
                name.setEllipsize(TextUtils.TruncateAt.END);
                TextView pkg = UiHelper.label(this, app[1], 11, UiHelper.TEXT_SEC, false);
                pkg.setSingleLine(true);
                pkg.setEllipsize(TextUtils.TruncateAt.END);
                row.addView(name);
                row.addView(pkg);
                row.setOnClickListener(v -> {
                    etPkg.setText(app[1]);
                    if (etTitle.getText().toString().trim().isEmpty()) {
                        etTitle.setText(app[0]);
                    }
                    selectedCategory = VaultEntry.CAT_APP;
                    updateCategoryChips(true);
                    dialog.dismiss();
                });
                list.addView(row);
                count++;
            }
            if (count == 0) {
                TextView empty = UiHelper.label(this, "No matching apps.", 13, UiHelper.TEXT_SEC, false);
                empty.setPadding(UiHelper.dp(this, 14), UiHelper.dp(this, 16), UiHelper.dp(this, 14), UiHelper.dp(this, 16));
                list.addView(empty);
            }
        };
        render.run();
        search.addTextChangedListener(new TextWatcher() {
            @Override public void beforeTextChanged(CharSequence s, int start, int count, int after) {}
            @Override public void onTextChanged(CharSequence s, int start, int before, int count) { render.run(); }
            @Override public void afterTextChanged(Editable s) {}
        });
        dialog.show();
    }

    private void launchTarget() {
        try {
            if (!entry.packageName.isEmpty()) {
                Intent li = getPackageManager().getLaunchIntentForPackage(entry.packageName);
                if (li != null) {
                    startActivity(li);
                    return;
                }
            }
            if (!entry.url.isEmpty()) {
                String u = entry.url.startsWith("http") ? entry.url : "https://" + entry.url;
                startActivity(new Intent(Intent.ACTION_VIEW, Uri.parse(u)));
            }
        } catch (Throwable t) {
            UiHelper.toast(this, "Could not launch");
        }
    }
}
