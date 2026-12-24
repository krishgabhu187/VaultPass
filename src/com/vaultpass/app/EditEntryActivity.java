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
    private boolean isNew = true;
    private boolean passwordVisible = false;
    private boolean isFavorite = false;

    private EditText etTitle, etUser, etPass;
    private LinearLayout linkedPkgRow;
    private TextView linkedPkgLabel;
    private AnimHelper.StrengthBarView strengthBar;
    private TextView strengthText;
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
                isFavorite = existing.favorite;
                linkedPackageName = existing.packageName == null ? "" : existing.packageName;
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
            UiHelper.showGlassConfirm(this, "Unsaved Edits", "Discard changes?",
                    "Your unsaved edits will be lost.", "Discard", true, this::closeScreen);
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
        return isFavorite + "\0" + linkedPackageName + "\0" + etTitle.getText()
                + "\0" + etUser.getText() + "\0" + etPass.getText();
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
        back.setContentDescription("Back");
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
        TextView previewTitle = UiHelper.label(this, entry.title.isEmpty() ? (isNew ? "New Login" : "Login") : entry.title, 18, UiHelper.TEXT, true);
        previewTitle.setGravity(Gravity.CENTER);
        previewTitle.setSingleLine(true);
        previewTitle.setEllipsize(TextUtils.TruncateAt.END);
        idPreview.addView(previewTitle, UiHelper.lpMatchWrap(this, 10, 2));
        String defaultEncSub = "Encrypted with E2EE v" + VaultSession.getActiveFormatVersion();
        TextView previewSub = UiHelper.label(this, entry.username.isEmpty() ? defaultEncSub : entry.username, 12, UiHelper.TEXT_SEC, false);
        previewSub.setGravity(Gravity.CENTER);
        previewSub.setSingleLine(true);
        previewSub.setEllipsize(TextUtils.TruncateAt.END);
        idPreview.addView(previewSub);
        content.addView(idPreview, UiHelper.lpMatchWrap(this, 4, 18));
        AnimHelper.entranceRise(idPreview, 0, 12, 0.94f);

        // Single streamlined Credentials card: App/Name, Username, Password
        LinearLayout credCard = UiHelper.card(this, UiHelper.SURFACE, UiHelper.STROKE, 22, 18);

        credCard.addView(UiHelper.label(this, "App / Name *", 12, UiHelper.TEXT_SEC, true));
        LinearLayout nameRow = new LinearLayout(this);
        nameRow.setOrientation(LinearLayout.HORIZONTAL);
        nameRow.setGravity(Gravity.CENTER_VERTICAL);
        etTitle = UiHelper.input(this, "Instagram, Bank, Wi-Fi…",
                InputType.TYPE_CLASS_TEXT | InputType.TYPE_TEXT_FLAG_CAP_WORDS);
        etTitle.setText(entry.title);
        etTitle.addTextChangedListener(new TextWatcher() {
            @Override public void beforeTextChanged(CharSequence s, int start, int count, int after) {}
            @Override public void onTextChanged(CharSequence s, int start, int before, int count) {
                String t = s.toString().trim();
                previewTitle.setText(t.isEmpty() ? (isNew ? "New Login" : "Login") : t);
                String nextKey = t.isEmpty() ? "V" : t;
                String prevLetter = lastAvKey[0].substring(0, 1).toUpperCase(Locale.ROOT);
                String nextLetter = nextKey.substring(0, 1).toUpperCase(Locale.ROOT);
                if (!prevLetter.equals(nextLetter) || Math.abs(lastAvKey[0].hashCode()) % 7 != Math.abs(nextKey.hashCode()) % 7) {
                    lastAvKey[0] = nextKey;
                    avWrap.removeAllViews();
                    avWrap.addView(UiHelper.avatar(EditEntryActivity.this, nextKey, 60),
                            new FrameLayout.LayoutParams(UiHelper.dp(EditEntryActivity.this, 60), UiHelper.dp(EditEntryActivity.this, 60), Gravity.CENTER));
                }
            }
            @Override public void afterTextChanged(Editable s) {}
        });
        nameRow.addView(etTitle, new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f));
        Button pickApp = UiHelper.pillButton(this, "Pick App", UiHelper.ACCENT_LIGHT,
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
                linkedPackageName.isEmpty() ? "" : ("Linked app: " + linkedPackageName),
                12, UiHelper.ACCENT_LIGHT, false);
        linkedPkgLabel.setSingleLine(true);
        linkedPkgLabel.setEllipsize(TextUtils.TruncateAt.END);
        linkedPkgRow.addView(linkedPkgLabel, new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f));
        Button unlinkApp = UiHelper.pillButton(this, "Unlink", UiHelper.DANGER,
                UiHelper.rippleRect(UiHelper.DANGER_SOFT, 0x44F43F5E, 1, this, 8), 12, 10);
        unlinkApp.setOnClickListener(v -> {
            linkedPackageName = "";
            linkedPkgLabel.setText("");
            linkedPkgRow.setVisibility(View.GONE);
            UiHelper.toast(this, "App unlinked — tap Save");
        });
        LinearLayout.LayoutParams ulLp = new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.WRAP_CONTENT, UiHelper.dp(this, 26));
        ulLp.setMarginStart(UiHelper.dp(this, 8));
        linkedPkgRow.addView(unlinkApp, ulLp);
        linkedPkgRow.setVisibility(linkedPackageName.isEmpty() ? View.GONE : View.VISIBLE);
        credCard.addView(linkedPkgRow, UiHelper.lpMatchWrap(this, 0, 12));

        credCard.addView(UiHelper.label(this, "Username / Email / Phone", 12, UiHelper.TEXT_SEC, true));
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

        credCard.addView(UiHelper.label(this, "Password / PIN *", 12, UiHelper.TEXT_SEC, true));
        LinearLayout passRow = new LinearLayout(this);
        passRow.setOrientation(LinearLayout.HORIZONTAL);
        passRow.setGravity(Gravity.CENTER_VERTICAL);
        etPass = UiHelper.input(this, "Enter or generate password",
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
        Button btnGen = UiHelper.pillButton(this, "Generate Strong Password", UiHelper.ACCENT_LIGHT,
                UiHelper.rippleRect(UiHelper.ACCENT_SOFT, 0x443B82F6, 1, this, 10), 12, 12);
        btnGen.setOnClickListener(v -> {
            String generated = PasswordGen.generate(20, true, true, true, true, true);
            etPass.setText(generated);
            passwordVisible = true;
            UiHelper.setPasswordVisible(etPass, true, true);
            eyePwBtn.setImageResource(R.drawable.ic_eye_off);
            eyePwBtn.setColorFilter(UiHelper.ACCENT_LIGHT);
            UiHelper.toast(this, "Generated 20-char password");
        });
        pwTools.addView(btnGen, new LinearLayout.LayoutParams(0, UiHelper.dp(this, 40), 1f));
        if (entry.passwordHistory != null && !entry.passwordHistory.isEmpty()) {
            Button btnHist = UiHelper.pillButton(this, "History (" + entry.passwordHistory.size() + ")", UiHelper.TEXT,
                    UiHelper.rippleRect(UiHelper.SURFACE2, UiHelper.STROKE_BRIGHT, 1, this, 10), 12, 10);
            btnHist.setOnClickListener(v -> showPasswordHistoryDialog());
            LinearLayout.LayoutParams l3 = new LinearLayout.LayoutParams(
                    ViewGroup.LayoutParams.WRAP_CONTENT, UiHelper.dp(this, 40));
            l3.setMarginStart(UiHelper.dp(this, 8));
            pwTools.addView(btnHist, l3);
        }
        credCard.addView(pwTools);
        content.addView(credCard, UiHelper.lpMatchWrap(this, 0, 18));
        AnimHelper.staggerSection(credCard, 0);

        if (!isNew) {
            if (!linkedPackageName.isEmpty()) {
                Button launch = UiHelper.secondaryButton(this, "Open Linked App");
                launch.setOnClickListener(v -> launchLinkedApp());
                content.addView(launch, UiHelper.lpMatchWrap(this, 0, 10));
                AnimHelper.staggerSection(launch, 1);
            }
            Button shareE2e = UiHelper.secondaryButton(this, "Share Encrypted (E2E)");
            shareE2e.setTextColor(UiHelper.ACCENT_LIGHT);
            shareE2e.setOnClickListener(v -> {
                String name = etTitle.getText().toString().trim();
                String pw = etPass.getText().toString();
                if (name.isEmpty() || pw.isEmpty()) {
                    UiHelper.toast(this, "Enter name and password before sharing");
                    return;
                }
                VaultEntry live = entry.copy();
                live.title = name;
                live.username = etUser.getText().toString().trim();
                live.password = pw;
                live.packageName = linkedPackageName;
                MainActivity.showShareE2eDialog(this, live);
            });
            content.addView(shareE2e, UiHelper.lpMatchWrap(this, 0, 12));
            AnimHelper.staggerSection(shareE2e, 2);
        }

        Button save = UiHelper.primaryButton(this, isNew ? "Save Login" : "Save Changes");
        save.setOnClickListener(v -> saveEntry());
        content.addView(save);
        AnimHelper.staggerSection(save, 3);

        FrameLayout bgStack = new FrameLayout(this);
        bgStack.setBackgroundResource(R.drawable.bg_screen_gradient);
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
            strengthText.setText("Enter or generate a strong password");
            strengthText.setTextColor(UiHelper.TEXT_MUTED);
        } else {
            strengthText.setText(PasswordGen.strengthLabel(bits) + " · " + Math.round(bits) + " bits");
            strengthText.setTextColor(PasswordGen.strengthColor(bits));
        }
    }

    private void saveEntry() {
        String name = etTitle.getText().toString().trim();
        String pw = etPass.getText().toString();
        if (name.isEmpty()) {
            AnimHelper.shake(etTitle);
            UiHelper.toast(this, "Enter an app or login name");
            etTitle.requestFocus();
            return;
        }
        if (pw.isEmpty()) {
            AnimHelper.shake(etPass);
            UiHelper.toast(this, "Enter or generate a password");
            etPass.requestFocus();
            return;
        }
        entry.title = name;
        entry.favorite = isFavorite;
        entry.username = etUser.getText().toString().trim();
        entry.password = pw;
        entry.packageName = linkedPackageName;
        if (isNew) {
            entry.category = linkedPackageName.isEmpty() ? VaultEntry.CAT_LOGIN : VaultEntry.CAT_APP;
        }
        AppExecutors.DISK.execute(() -> {
            try {
                VaultSession.upsertEntry(this, entry);
                runOnUiThread(() -> {
                    if (isFinishing() || isDestroyed()) return;
                    UiHelper.toast(this, "Saved");
                    closeScreen();
                });
            } catch (Exception e) {
                runOnUiThread(() -> {
                    if (isFinishing() || isDestroyed()) return;
                    UiHelper.toast(this, "Could not save: " + e.getMessage());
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
            String when = hi.changedAt > 0 ? fmt.format(new Date(hi.changedAt)) : "Previous";
            String masked = hi.password.length() <= 4 ? "••••"
                    : hi.password.substring(0, 2) + "••••" + hi.password.substring(hi.password.length() - 2);
            items[i] = masked + "  ·  " + when;
            icons[i] = R.drawable.ic_history;
            tints[i] = UiHelper.ACCENT_LIGHT;
        }
        UiHelper.showGlassMenu(this, "History", "Previous Passwords", items, icons, tints, which -> {
            VaultEntry.HistoryItem chosen = entry.passwordHistory.get(which);
            LinearLayout card = UiHelper.glassModalCard(this, 28, 22);
            TextView ey = UiHelper.label(this, "PREVIOUS PASSWORD", 10, UiHelper.ACCENT_LIGHT, true);
            ey.setLetterSpacing(0.12f);
            card.addView(ey);
            TextView pwTv = UiHelper.label(this, chosen.password, 16, UiHelper.TEXT, true);
            pwTv.setTypeface(android.graphics.Typeface.MONOSPACE, android.graphics.Typeface.BOLD);
            pwTv.setTextIsSelectable(true);
            pwTv.setBackground(UiHelper.liquidGlass(this, 0x8C081124, 0x80040A16, 0x1EFFFFFF, 0x32FFFFFF, 16));
            pwTv.setPadding(UiHelper.dp(this, 14), UiHelper.dp(this, 14), UiHelper.dp(this, 14), UiHelper.dp(this, 14));
            card.addView(pwTv, UiHelper.lpMatchWrap(this, 12, 16));
            final AlertDialog[] ref = new AlertDialog[1];
            LinearLayout btns = new LinearLayout(this);
            btns.setOrientation(LinearLayout.HORIZONTAL);
            Button cp = UiHelper.secondaryButton(this, "Copy");
            cp.setOnClickListener(v -> {
                UiHelper.copyToClipboard(this, "Old password", chosen.password, true);
                if (ref[0] != null) ref[0].dismiss();
            });
            Button rest = UiHelper.primaryButton(this, "Restore");
            rest.setOnClickListener(v -> {
                etPass.setText(chosen.password);
                UiHelper.toast(this, "Restored — tap Save Changes");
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
        UiHelper.showGlassConfirm(this, "Danger Zone", "Delete \"" + entry.title + "\"?",
                "This removes the login permanently from your vault.", "Delete", true, () -> {
                    AppExecutors.DISK.execute(() -> {
                        try {
                            VaultSession.deleteEntry(this, entry.id);
                            runOnUiThread(() -> {
                                if (isFinishing() || isDestroyed()) return;
                                UiHelper.toast(this, "Deleted");
                                closeScreen();
                            });
                        } catch (Exception e) {
                            runOnUiThread(() -> {
                                if (isFinishing() || isDestroyed()) return;
                                UiHelper.toast(this, "Delete failed");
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
        TextView ey = UiHelper.label(this, "LINK APP", 10, UiHelper.ACCENT_LIGHT, true);
        ey.setLetterSpacing(0.12f);
        card.addView(ey);
        card.addView(UiHelper.label(this, "Choose App", 20, UiHelper.TEXT, true), UiHelper.lpMatchWrap(this, 4, 12));

        EditText search = UiHelper.input(this, "Search apps…", InputType.TYPE_CLASS_TEXT);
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
        TextView loadingTv = UiHelper.label(this, "Loading apps & icons…", 13, UiHelper.TEXT_SEC, false);
        loadingTv.setGravity(Gravity.CENTER);
        loadingTv.setPadding(UiHelper.dp(this, 14), UiHelper.dp(this, 24), UiHelper.dp(this, 14), UiHelper.dp(this, 24));
        list.addView(loadingTv);
        sv.addView(list);
        card.addView(sv, new LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, maxH));

        final AlertDialog[] dialogRef = new AlertDialog[1];
        Button cancel = UiHelper.secondaryButton(this, "Cancel");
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
                        android.content.res.ColorStateList.valueOf(0x22FFFFFF), null,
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
                        linkedPkgLabel.setText("Linked app: " + app.pkg);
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
                TextView empty = UiHelper.label(this, apps.isEmpty() ? "No launchable apps found." : "No matching apps.",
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
            List<ResolveInfo> resolved = pm.queryIntentActivities(mainIntent, 0);
            List<AppItem> found = new ArrayList<>();
            for (ResolveInfo ri : resolved) {
                if (ri.activityInfo == null) continue;
                String pkg = ri.activityInfo.packageName;
                if (selfPkg.equals(pkg)) continue;
                CharSequence lblCs = ri.loadLabel(pm);
                String lbl = lblCs == null ? pkg : lblCs.toString();
                Drawable icon = null;
                try { icon = ri.loadIcon(pm); } catch (Throwable ignored) {}
                found.add(new AppItem(lbl, pkg, icon));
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
                    startActivity(li);
                    return;
                }
            }
            UiHelper.toast(this, "Could not launch app");
        } catch (Throwable t) {
            UiHelper.toast(this, "Could not launch");
        }
    }
}
