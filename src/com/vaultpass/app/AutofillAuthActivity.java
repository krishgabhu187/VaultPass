package com.vaultpass.app;

import android.animation.ObjectAnimator;
import android.app.Activity;
import android.content.Intent;
import android.os.Build;
import android.os.Bundle;
import android.os.CancellationSignal;
import android.service.autofill.Dataset;
import android.text.Editable;
import android.text.InputType;
import android.text.TextUtils;
import android.text.TextWatcher;
import android.view.Gravity;
import android.view.View;
import android.view.ViewGroup;
import android.view.Window;
import android.view.autofill.AutofillId;
import android.view.autofill.AutofillManager;
import android.view.inputmethod.EditorInfo;
import android.widget.Button;
import android.widget.EditText;
import android.widget.FrameLayout;
import android.widget.ImageButton;
import android.widget.ImageView;
import android.widget.LinearLayout;
import android.widget.ScrollView;
import android.widget.TextView;

import java.util.Arrays;
import java.util.List;

/** Dialog-style Autofill authentication, picker, quick-add & save confirmation screen (VaultPass 4.0 Liquid Glass). */
public class AutofillAuthActivity extends Activity {
    public static final String EXTRA_MODE = "mode";
    public static final String EXTRA_PACKAGE = "pkg";
    public static final String EXTRA_DOMAIN = "domain";
    public static final String EXTRA_USER_ID = "user_id";
    public static final String EXTRA_PASS_ID = "pass_id";

    public static final int MODE_UNLOCK = 1;
    public static final int MODE_PICK = 2;
    public static final int MODE_SAVE = 3;

    private int mode;
    private String reqPackage = "";
    private String reqDomain = "";
    private AutofillId userId;
    private AutofillId passId;
    private LinearLayout cardRoot;
    private CancellationSignal bioCancel;
    private boolean authInFlight = false;

    @Override
    protected void onDestroy() {
        if (bioCancel != null) {
            bioCancel.cancel();
            bioCancel = null;
        }
        super.onDestroy();
    }

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        ThemeTokens.sync(this);
        requestWindowFeature(Window.FEATURE_NO_TITLE);
        UiHelper.applySecureFlag(this);

        Intent intent = getIntent();
        mode = intent.getIntExtra(EXTRA_MODE, MODE_UNLOCK);
        reqPackage = intent.getStringExtra(EXTRA_PACKAGE);
        if (reqPackage == null) reqPackage = "";
        reqDomain = intent.getStringExtra(EXTRA_DOMAIN);
        if (reqDomain == null) reqDomain = "";
        userId = getParcelableExtraCompat(intent, EXTRA_USER_ID);
        passId = getParcelableExtraCompat(intent, EXTRA_PASS_ID);

        LinearLayout outer = new LinearLayout(this);
        outer.setOrientation(LinearLayout.VERTICAL);
        outer.setGravity(Gravity.CENTER);
        outer.setPadding(UiHelper.dp(this, 16), UiHelper.dp(this, 20), UiHelper.dp(this, 16), UiHelper.dp(this, 20));

        cardRoot = UiHelper.glassModalCard(this, 28, 22);
        ScrollView scroll = new ScrollView(this);
        scroll.setFillViewport(false);
        scroll.setVerticalScrollBarEnabled(false);
        scroll.addView(cardRoot, new FrameLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT));
        outer.addView(scroll, new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT));
        setContentView(outer);
        if (getWindow() != null) {
            getWindow().setLayout(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT);
        }

        AnimHelper.entranceRise(cardRoot, 0, 16, 0.95f);

        if (VaultSession.isUnlocked(this)) {
            onVaultReady();
        } else if (mode != MODE_SAVE && !CryptoStore.vaultExists(this)) {
            UiHelper.toast(this, Lang.tr(this,
                    "Open VaultPass to create your vault first",
                    "पहले वॉल्टपास खोलकर वॉल्ट बनाएँ",
                    "પહેલાં વૉલ્ટપાસ ખોલીને વૉલ્ટ બનાવો"));
            finishCanceled();
        } else {
            showUnlockUi();
        }
    }

    private void showUnlockUi() {
        cardRoot.removeAllViews();

        LinearLayout hdr = new LinearLayout(this);
        hdr.setOrientation(LinearLayout.HORIZONTAL);
        hdr.setGravity(Gravity.CENTER_VERTICAL);
        android.widget.FrameLayout logoWrap = new android.widget.FrameLayout(this);
        AnimHelper.OrbitRingView miniOrbit = new AnimHelper.OrbitRingView(this);
        logoWrap.addView(miniOrbit, new android.widget.FrameLayout.LayoutParams(
                UiHelper.dp(this, 42), UiHelper.dp(this, 42), Gravity.CENTER));
        ImageView icon = new ImageView(this);
        icon.setImageResource(R.drawable.ic_shield);
        logoWrap.addView(icon, new android.widget.FrameLayout.LayoutParams(
                UiHelper.dp(this, 24), UiHelper.dp(this, 24), Gravity.CENTER));
        hdr.addView(logoWrap, new LinearLayout.LayoutParams(UiHelper.dp(this, 42), UiHelper.dp(this, 42)));
        TextView title = UiHelper.label(this,
                mode == MODE_SAVE
                        ? Lang.tr(this, "Unlock to Save", "सेव करने के लिए अनलॉक करें", "સેવ કરવા અનલૉક કરો")
                        : Lang.tr(this, "Unlock VaultPass", "वॉल्टपास अनलॉक करें", "વૉલ્ટપાસ અનલૉક કરો"),
                18, UiHelper.TEXT, true);
        LinearLayout.LayoutParams tlp = new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f);
        tlp.setMarginStart(UiHelper.dp(this, 10));
        hdr.addView(title, tlp);
        cardRoot.addView(hdr);

        String target = !reqDomain.isEmpty() ? reqDomain : (!reqPackage.isEmpty() ? reqPackage : Lang.tr(this, "autofill request", "ऑटोफ़िल अनुरोध", "ઓટોફિલ વિનંતી"));
        TextView sub = UiHelper.label(this, Lang.tr(this,
                "Enter master password for " + target,
                target + " के लिए मास्टर पासवर्ड डालें",
                target + " માટે માસ્ટર પાસવર્ડ લખો"), 13, UiHelper.TEXT_SEC, false);
        cardRoot.addView(sub, UiHelper.lpMatchWrap(this, 6, 14));

        LinearLayout pwRow = new LinearLayout(this);
        pwRow.setOrientation(LinearLayout.HORIZONTAL);
        pwRow.setGravity(Gravity.CENTER_VERTICAL);
        EditText passInput = UiHelper.input(this, Lang.tr(this, "Master password", "मास्टर पासवर्ड", "માસ્ટર પાસવર્ડ"),
                InputType.TYPE_CLASS_TEXT | InputType.TYPE_TEXT_VARIATION_PASSWORD);
        passInput.setImeOptions(EditorInfo.IME_ACTION_DONE);
        pwRow.addView(passInput, new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f));
        final boolean[] shown = {false};
        ImageButton eye = UiHelper.iconButton(this, R.drawable.ic_eye, UiHelper.TEXT_SEC, UiHelper.SURFACE2, 48);
        eye.setContentDescription(Lang.tr(this, "Show or hide password", "पासवर्ड दिखाएँ या छिपाएँ", "પાસવર્ડ બતાવો કે છુપાવો"));
        LinearLayout.LayoutParams eLp = new LinearLayout.LayoutParams(UiHelper.dp(this, 48), UiHelper.dp(this, 48));
        eLp.setMarginStart(UiHelper.dp(this, 6));
        eye.setOnClickListener(v -> {
            shown[0] = !shown[0];
            UiHelper.setPasswordVisible(passInput, shown[0], true);
            eye.setImageResource(shown[0] ? R.drawable.ic_eye_off : R.drawable.ic_eye);
            eye.setColorFilter(shown[0] ? UiHelper.ACCENT_LIGHT : UiHelper.TEXT_SEC);
        });
        pwRow.addView(eye, eLp);
        cardRoot.addView(pwRow, UiHelper.lpMatchWrap(this, 0, 8));

        TextView err = UiHelper.label(this, "", 12, UiHelper.DANGER, false);
        err.setVisibility(View.GONE);
        cardRoot.addView(err, UiHelper.lpMatchWrap(this, 0, 8));

        LinearLayout btns = new LinearLayout(this);
        btns.setOrientation(LinearLayout.HORIZONTAL);
        Button cancel = UiHelper.secondaryButton(this, Lang.tr(this, "Cancel", "रद्द करें", "રદ કરો"));
        cancel.setOnClickListener(v -> finishCanceled());
        Button unlock = UiHelper.primaryButton(this, Lang.tr(this, "Unlock", "अनलॉक करें", "અનલૉક કરો"));
        LinearLayout.LayoutParams blp = new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f);
        blp.setMarginEnd(UiHelper.dp(this, 8));
        btns.addView(cancel, blp);
        btns.addView(unlock, new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f));
        cardRoot.addView(btns, UiHelper.lpMatchWrap(this, 6, 0));

        Runnable doUnlock = () -> {
            if (authInFlight) return;
            int waitSec = BruteForceGuard.remainingCooldownSeconds(this);
            if (waitSec > 0) {
                err.setText(Lang.tr(this,
                        "Too many tries — wait " + waitSec + "s.",
                        "बहुत बार गलत — " + waitSec + " सेकंड प्रतीक्षा करें।",
                        "ઘણી વખત ખોટું — " + waitSec + " સેકન્ડ રાહ જુઓ."));
                err.setVisibility(View.VISIBLE);
                AnimHelper.shake(pwRow);
                return;
            }
            String raw = passInput.getText().toString();
            if (raw.isEmpty()) {
                err.setText(Lang.tr(this,
                        "Enter your master password.",
                        "अपना मास्टर पासवर्ड दर्ज करें।",
                        "તમારો માસ્ટર પાસવર્ડ લખો."));
                err.setVisibility(View.VISIBLE);
                AnimHelper.shake(pwRow);
                return;
            }
            authInFlight = true;
            if (bioCancel != null) { bioCancel.cancel(); bioCancel = null; }
            unlock.setEnabled(false);
            unlock.setText(Lang.tr(this, "Unlocking…", "खुल रहा है…", "ખુલી રહ્યું છે…"));
            ObjectAnimator pulse = AnimHelper.startBusyPulse(unlock);
            err.setVisibility(View.GONE);
            char[] chars = raw.toCharArray();
            final android.content.Context appCtx = getApplicationContext();
            AppExecutors.CPU.execute(() -> {
                try {
                    CryptoStore.UnlockedVault uv = CryptoStore.unlockVault(appCtx, chars);
                    BruteForceGuard.recordSuccess(appCtx);
                    runOnUiThread(() -> {
                        authInFlight = false;
                        AnimHelper.stopBusyPulse(pulse, unlock);
                        if (isFinishing() || isDestroyed()) return;
                        passInput.setText("");
                        VaultSession.setUnlocked(uv);
                        onVaultReady();
                    });
                } catch (Exception e) {
                    int cd = BruteForceGuard.recordFailure(appCtx);
                    runOnUiThread(() -> {
                        authInFlight = false;
                        AnimHelper.stopBusyPulse(pulse, unlock);
                        if (isFinishing() || isDestroyed()) return;
                        unlock.setEnabled(true);
                        unlock.setText(Lang.tr(this, "Unlock", "अनलॉक करें", "અનલૉક કરો"));
                        err.setText(cd > 0
                                ? Lang.tr(this,
                                        "Wrong password · locked for " + cd + "s",
                                        "गलत पासवर्ड · " + cd + " सेकंड लॉक",
                                        "ખોટો પાસવર્ડ · " + cd + " સેકન્ડ લૉક")
                                : Lang.tr(this,
                                        "Wrong master password.",
                                        "गलत मास्टर पासवर्ड।",
                                        "ખોટો માસ્ટર પાસવર્ડ."));
                        err.setVisibility(View.VISIBLE);
                        AnimHelper.shake(cardRoot);
                    });
                } finally {
                    Arrays.fill(chars, '\0');
                }
            });
        };

        unlock.setOnClickListener(v -> doUnlock.run());
        passInput.setOnEditorActionListener((tv, actionId, ev) -> {
            if (actionId == EditorInfo.IME_ACTION_DONE) {
                doUnlock.run();
                return true;
            }
            return false;
        });

        SecurityShield.DeviceReport afDev = SecurityShield.inspectDevice(this);
        boolean blockBio = SecurityShield.shouldBlockQuickBypass(this, afDev);
        if (afDev.hasRisk()) {
            TextView warnTv = UiHelper.label(this,
                    SecurityShield.shortThreatMessage(this, afDev)
                            + (blockBio ? Lang.tr(this, " · Master Password required", " · मास्टर पासवर्ड ज़रूरी", " · માસ્ટર પાસવર્ડ જરૂરી") : ""),
                    11, UiHelper.DANGER, true);
            warnTv.setPadding(UiHelper.dp(this, 10), UiHelper.dp(this, 8), UiHelper.dp(this, 10), UiHelper.dp(this, 8));
            warnTv.setBackground(UiHelper.roundRect(UiHelper.DANGER_SOFT, 0x55F87171, 1, this, 10));
            cardRoot.addView(warnTv, UiHelper.lpMatchWrap(this, 10, 0));
        }

        if (!blockBio && BiometricStore.isEnabled(this)) {
            LinearLayout bioBtn = UiHelper.iconLabelButton(
                    this, R.drawable.ic_fingerprint, Lang.tr(this, "Use Fingerprint", "फ़िंगरप्रिंट उपयोग करें", "ફિંગરપ્રિન્ટ વાપરો"),
                    UiHelper.ACCENT_LIGHT, UiHelper.ACCENT_SOFT, 0x443B82F6);
            Runnable triggerBio = () -> {
                if (authInFlight || isFinishing() || isDestroyed() || VaultSession.isUnlocked(this)) return;
                if (bioCancel != null) bioCancel.cancel();
                bioCancel = BiometricStore.promptUnlock(this,
                        mode == MODE_SAVE
                                ? Lang.tr(this, "Verify to save login", "लॉगिन सेव करने को सत्यापित करें", "લૉગિન સેવ કરવા ચકાસો")
                                : Lang.tr(this, "Verify to autofill " + target, target + " ऑटोफ़िल करने को सत्यापित करें", target + " ઓટોફિલ કરવા ચકાસો"),
                        new BiometricStore.Callback() {
                            @Override public void onSuccess(CryptoStore.UnlockedVault uv) {
                                bioCancel = null;
                                if (authInFlight || isFinishing() || isDestroyed()) return;
                                BruteForceGuard.recordSuccess(AutofillAuthActivity.this);
                                VaultSession.setUnlocked(uv);
                                onVaultReady();
                            }
                            @Override public void onFallbackToPassword(String optionalMessage) {
                                bioCancel = null;
                                if (isFinishing() || isDestroyed()) return;
                                if (optionalMessage != null && !optionalMessage.isEmpty()) {
                                    err.setText(optionalMessage);
                                    err.setVisibility(View.VISIBLE);
                                    bioBtn.setVisibility(View.GONE);
                                }
                            }
                            @Override public void onError(String message) {
                                bioCancel = null;
                                if (isFinishing() || isDestroyed()) return;
                                err.setText(message);
                                err.setVisibility(View.VISIBLE);
                            }
                        });
            };
            bioBtn.setOnClickListener(v -> triggerBio.run());
            cardRoot.addView(bioBtn, UiHelper.lpMatchWrap(this, 10, 0));
            if (BiometricStore.isAutoPromptEnabled(this)) {
                cardRoot.post(triggerBio);
            }
        }
    }

    private void onVaultReady() {
        AnimHelper.pulseSuccess(cardRoot);
        if (mode == MODE_SAVE) {
            showConfirmSaveUi();
            return;
        }
        if (mode == MODE_UNLOCK) {
            List<VaultEntry> matches = VaultSession.findMatches(this, reqPackage, reqDomain);
            // Auto-fill strictly on exact high-confidence package/domain match (score >= 95)
            if (matches.size() == 1 && matches.get(0).matchAutofillScore(reqPackage, reqDomain) >= 95) {
                Dataset ds = VaultAutofillService.buildEntryDataset(this, matches.get(0), userId, passId);
                if (ds != null) {
                    Intent reply = new Intent();
                    reply.putExtra(AutofillManager.EXTRA_AUTHENTICATION_RESULT, ds);
                    setResult(Activity.RESULT_OK, reply);
                    finish();
                    return;
                }
            }
        }
        showPickerUi();
    }

    private void showConfirmSaveUi() {
        NotificationHelper.cancelPendingSave(this);
        VaultSession.PendingSave draft = VaultSession.consumePendingSave(this);
        if (draft == null) {
            UiHelper.toast(this, Lang.tr(this, "Save request expired", "सेव अनुरोध समाप्त हो गया", "સેવ વિનંતી સમાપ્ત થઈ ગઈ"));
            finishCanceled();
            return;
        }
        cardRoot.removeAllViews();
        cardRoot.addView(UiHelper.label(this, Lang.tr(this, "Save New Login?", "नया लॉगिन सेव करें?", "નવું લૉગિન સેવ કરવું છે?"), 18, UiHelper.TEXT, true));
        cardRoot.addView(UiHelper.label(this,
                Lang.tr(this,
                        "Site / App: " + draft.title + "\nUsername: " + (draft.username.isEmpty() ? "(none)" : draft.username),
                        "साइट / ऐप: " + draft.title + "\nयूज़रनेम: " + (draft.username.isEmpty() ? "(कोई नहीं)" : draft.username),
                        "સાઇટ / એપ: " + draft.title + "\nયુઝરનેમ: " + (draft.username.isEmpty() ? "(કંઈ નહીં)" : draft.username)),
                13, UiHelper.TEXT_SEC, false), UiHelper.lpMatchWrap(this, 8, 16));

        LinearLayout btns = new LinearLayout(this);
        btns.setOrientation(LinearLayout.HORIZONTAL);
        Button skip = UiHelper.secondaryButton(this, Lang.tr(this, "Skip", "छोड़ें", "છોડો"));
        skip.setOnClickListener(v -> finishCanceled());
        Button save = UiHelper.primaryButton(this, Lang.tr(this, "Save", "सेव करें", "સેવ કરો"));
        save.setOnClickListener(v -> {
            save.setEnabled(false);
            skip.setEnabled(false);
            AppExecutors.DISK.execute(() -> {
                try {
                    VaultSession.upsertFromAutofill(this, draft);
                    runOnUiThread(() -> {
                        if (isFinishing() || isDestroyed()) return;
                        UiHelper.toast(this, Lang.tr(this, "Saved to VaultPass", "वॉल्टपास में सेव हो गया", "વૉલ્ટપાસમાં સેવ થયું"));
                        setResult(RESULT_OK);
                        finish();
                    });
                } catch (Exception e) {
                    runOnUiThread(() -> {
                        if (isFinishing() || isDestroyed()) return;
                        UiHelper.toast(this, Lang.tr(this, "Could not save login", "लॉगिन सेव नहीं हुआ", "લૉગિન સેવ ન થયું"));
                        setResult(RESULT_CANCELED);
                        finish();
                    });
                }
            });
        });
        LinearLayout.LayoutParams lp1 = new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f);
        lp1.setMarginEnd(UiHelper.dp(this, 8));
        btns.addView(skip, lp1);
        btns.addView(save, new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f));
        cardRoot.addView(btns);
    }

    private void showPickerUi() {
        resetCardTransforms();
        cardRoot.removeAllViews();
        cardRoot.addView(UiHelper.label(this, Lang.tr(this, "Select Login", "लॉगिन चुनें", "લૉગિન પસંદ કરો"), 18, UiHelper.TEXT, true));
        String target = !reqDomain.isEmpty() ? reqDomain : reqPackage;
        if (!target.isEmpty()) {
            cardRoot.addView(UiHelper.label(this, Lang.tr(this, "For " + target, target + " के लिए", target + " માટે"), 12, UiHelper.ACCENT_LIGHT, false),
                    UiHelper.lpMatchWrap(this, 2, 10));
        }

        EditText search = UiHelper.input(this, Lang.tr(this, "Search logins…", "लॉगिन खोजें…", "લૉગિન શોધો…"), InputType.TYPE_CLASS_TEXT);
        cardRoot.addView(search, UiHelper.lpMatchWrap(this, 4, 10));

        int maxListH = Math.min(UiHelper.dp(this, 320),
                Math.round(getResources().getDisplayMetrics().heightPixels * 0.42f));
        ScrollView scroll = new ScrollView(this);
        LinearLayout list = UiHelper.groupedCard(this);
        scroll.addView(list);
        cardRoot.addView(scroll, new LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, maxListH));

        List<VaultEntry> all = VaultSession.getEntriesCopy(this);
        final boolean[] animateRows = {true};
        Runnable render = () -> {
            list.removeAllViews();
            String q = search.getText().toString();
            int shown = 0;
            for (VaultEntry e : all) {
                if (e.isCard()) continue;
                if (!e.matchesQuery(q)) continue;
                if (shown > 0) list.addView(UiHelper.insetDivider(this, 58));
                LinearLayout row = new LinearLayout(this);
                row.setOrientation(LinearLayout.HORIZONTAL);
                row.setGravity(Gravity.CENTER_VERTICAL);
                row.setPadding(UiHelper.dp(this, 12), UiHelper.dp(this, 10), UiHelper.dp(this, 12), UiHelper.dp(this, 10));
                row.setBackground(new android.graphics.drawable.RippleDrawable(
                        android.content.res.ColorStateList.valueOf(UiHelper.GLASS_RIPPLE), null,
                        UiHelper.roundRect(android.graphics.Color.WHITE, 0, 0, this, 0)));
                row.addView(UiHelper.avatar(this, e.title, 34));
                LinearLayout meta = new LinearLayout(this);
                meta.setOrientation(LinearLayout.VERTICAL);
                TextView rowTitle = UiHelper.label(this, e.title, 14, UiHelper.TEXT, true);
                rowTitle.setSingleLine(true);
                rowTitle.setEllipsize(TextUtils.TruncateAt.END);
                TextView rowSub = UiHelper.label(this, e.displaySubtitle(), 12, UiHelper.TEXT_SEC, false);
                rowSub.setSingleLine(true);
                rowSub.setEllipsize(TextUtils.TruncateAt.END);
                meta.addView(rowTitle);
                meta.addView(rowSub);
                LinearLayout.LayoutParams mlp = new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f);
                mlp.setMarginStart(UiHelper.dp(this, 12));
                row.addView(meta, mlp);
                row.setOnClickListener(v -> {
                    if (!VaultSession.isUnlocked(this)) {
                        showUnlockUi();
                        return;
                    }
                    returnEntryDataset(e);
                });
                list.addView(row);
                if (animateRows[0]) AnimHelper.staggerItem(row, shown);
                shown++;
            }
            if (shown == 0) {
                TextView empty = UiHelper.label(this, all.isEmpty()
                        ? Lang.tr(this, "No saved logins yet. Tap + Add New.", "अभी कोई लॉगिन नहीं। + नया जोड़ें दबाएँ।", "હજુ કોઈ લૉગિન નથી. + નવું ઉમેરો દબાવો.")
                        : Lang.tr(this, "No matches found.", "कोई परिणाम नहीं मिला।", "કોઈ પરિણામ મળ્યું નથી."), 13, UiHelper.TEXT_SEC, false);
                empty.setPadding(UiHelper.dp(this, 14), UiHelper.dp(this, 20), UiHelper.dp(this, 14), UiHelper.dp(this, 20));
                list.addView(empty);
            }
        };
        render.run();
        animateRows[0] = false;
        search.addTextChangedListener(new TextWatcher() {
            @Override public void beforeTextChanged(CharSequence s, int start, int count, int after) {}
            @Override public void onTextChanged(CharSequence s, int start, int before, int count) { render.run(); }
            @Override public void afterTextChanged(Editable s) {}
        });

        LinearLayout footer = new LinearLayout(this);
        footer.setOrientation(LinearLayout.HORIZONTAL);
        Button cancel = UiHelper.secondaryButton(this, Lang.tr(this, "Cancel", "रद्द करें", "રદ કરો"));
        cancel.setOnClickListener(v -> finishCanceled());
        Button addNew = UiHelper.primaryButton(this, Lang.tr(this, "+ Add New", "+ नया जोड़ें", "+ નવું ઉમેરો"));
        addNew.setOnClickListener(v -> showQuickAddUi());
        LinearLayout.LayoutParams lp1 = new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f);
        lp1.setMarginEnd(UiHelper.dp(this, 8));
        footer.addView(cancel, lp1);
        footer.addView(addNew, new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f));
        cardRoot.addView(footer, UiHelper.lpMatchWrap(this, 12, 0));
    }

    private void showQuickAddUi() {
        cardRoot.removeAllViews();
        cardRoot.addView(UiHelper.label(this, Lang.tr(this, "Quick Add Login", "त्वरित नया लॉगिन", "ઝડપી નવું લૉગિન"), 18, UiHelper.TEXT, true), UiHelper.lpMatchWrap(this, 0, 10));

        String defaultTitle = !reqDomain.isEmpty() ? reqDomain : (!reqPackage.isEmpty() ? reqPackage : "");
        EditText etTitle = UiHelper.input(this, Lang.tr(this, "Title / Site / App", "नाम / साइट / ऐप", "નામ / સાઇટ / એપ"), InputType.TYPE_CLASS_TEXT | InputType.TYPE_TEXT_FLAG_CAP_WORDS);
        etTitle.setText(defaultTitle);
        cardRoot.addView(etTitle, UiHelper.lpMatchWrap(this, 0, 8));

        EditText etUser = UiHelper.input(this, Lang.tr(this, "Username or email", "यूज़रनेम या ईमेल", "યુઝરનેમ કે ઇમેઇલ"), InputType.TYPE_CLASS_TEXT | InputType.TYPE_TEXT_VARIATION_EMAIL_ADDRESS);
        cardRoot.addView(etUser, UiHelper.lpMatchWrap(this, 0, 8));

        LinearLayout pwRow = new LinearLayout(this);
        pwRow.setOrientation(LinearLayout.HORIZONTAL);
        pwRow.setGravity(Gravity.CENTER_VERTICAL);
        EditText etPass = UiHelper.input(this, Lang.tr(this, "Password", "पासवर्ड", "પાસવર્ડ"), InputType.TYPE_CLASS_TEXT | InputType.TYPE_TEXT_VARIATION_PASSWORD);
        pwRow.addView(etPass, new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f));
        final boolean[] qaShown = {false};
        ImageButton eye = UiHelper.iconButton(this, R.drawable.ic_eye, UiHelper.TEXT_SEC, UiHelper.SURFACE2, 48);
        eye.setContentDescription(Lang.tr(this, "Show or hide password", "पासवर्ड दिखाएँ या छिपाएँ", "પાસવર્ડ બતાવો કે છુપાવો"));
        LinearLayout.LayoutParams elp = new LinearLayout.LayoutParams(UiHelper.dp(this, 48), UiHelper.dp(this, 48));
        elp.setMarginStart(UiHelper.dp(this, 6));
        eye.setOnClickListener(v -> {
            qaShown[0] = !qaShown[0];
            UiHelper.setPasswordVisible(etPass, qaShown[0], true);
            eye.setImageResource(qaShown[0] ? R.drawable.ic_eye_off : R.drawable.ic_eye);
            eye.setColorFilter(qaShown[0] ? UiHelper.ACCENT_LIGHT : UiHelper.TEXT_SEC);
        });
        pwRow.addView(eye, elp);
        Button gen = UiHelper.pillButton(this, Lang.tr(this, "Gen", "बनाएँ", "બનાવો"), UiHelper.ACCENT_LIGHT,
                UiHelper.rippleRect(UiHelper.ACCENT_SOFT, 0x443B82F6, 1, this, 12), 12, 12);
        LinearLayout.LayoutParams glp = new LinearLayout.LayoutParams(ViewGroup.LayoutParams.WRAP_CONTENT, UiHelper.dp(this, 48));
        glp.setMarginStart(UiHelper.dp(this, 6));
        gen.setOnClickListener(v -> {
            etPass.setText(PasswordGen.generate(20, true, true, true, true, true));
            qaShown[0] = true;
            UiHelper.setPasswordVisible(etPass, true, true);
            eye.setImageResource(R.drawable.ic_eye_off);
            eye.setColorFilter(UiHelper.ACCENT_LIGHT);
        });
        pwRow.addView(gen, glp);
        cardRoot.addView(pwRow, UiHelper.lpMatchWrap(this, 0, 14));

        LinearLayout btns = new LinearLayout(this);
        btns.setOrientation(LinearLayout.HORIZONTAL);
        Button back = UiHelper.secondaryButton(this, Lang.tr(this, "Back", "वापस", "પાછા"));
        back.setOnClickListener(v -> showPickerUi());
        Button saveFill = UiHelper.primaryButton(this, Lang.tr(this, "Save & Fill", "सेव और भरें", "સેવ અને ભરો"));
        saveFill.setOnClickListener(v -> {
            String t = etTitle.getText().toString().trim();
            String p = etPass.getText().toString();
            if (t.isEmpty() || p.isEmpty()) {
                AnimHelper.shake(cardRoot);
                UiHelper.toast(this, Lang.tr(this, "Title and password required", "नाम और पासवर्ड ज़रूरी हैं", "નામ અને પાસવર્ડ જરૂરી છે"));
                return;
            }
            VaultEntry e = new VaultEntry();
            e.title = t;
            e.username = etUser.getText().toString().trim();
            e.password = p;
            e.url = VaultEntry.normalizeHost(reqDomain);
            e.packageName = VaultEntry.isBrowserPackage(reqPackage) ? "" : reqPackage;
            e.category = !e.url.isEmpty() ? VaultEntry.CAT_WEB : (!e.packageName.isEmpty() ? VaultEntry.CAT_APP : VaultEntry.CAT_LOGIN);
            saveFill.setEnabled(false);
            back.setEnabled(false);
            AppExecutors.DISK.execute(() -> {
                try {
                    VaultSession.upsertEntry(this, e);
                    runOnUiThread(() -> {
                        if (isFinishing() || isDestroyed()) return;
                        returnEntryDataset(e);
                    });
                } catch (Exception ex) {
                    runOnUiThread(() -> {
                        if (isFinishing() || isDestroyed()) return;
                        saveFill.setEnabled(true);
                        back.setEnabled(true);
                        UiHelper.toast(this, "Could not save login");
                    });
                }
            });
        });
        LinearLayout.LayoutParams lp1 = new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f);
        lp1.setMarginEnd(UiHelper.dp(this, 8));
        btns.addView(back, lp1);
        btns.addView(saveFill, new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f));
        cardRoot.addView(btns);
        resetCardTransforms();
        AnimHelper.entranceRise(cardRoot, 0, 10, 0.97f);
    }

    private void resetCardTransforms() {
        cardRoot.animate().cancel();
        cardRoot.setAlpha(1f);
        cardRoot.setTranslationX(0f);
        cardRoot.setTranslationY(0f);
        cardRoot.setScaleX(1f);
        cardRoot.setScaleY(1f);
    }

    private void returnEntryDataset(VaultEntry entry) {
        Dataset ds = VaultAutofillService.buildEntryDataset(this, entry, userId, passId);
        if (ds == null) {
            UiHelper.toast(this, Lang.tr(this, "Selected entry has no fields to fill", "चयनित लॉगिन में भरने लायक फ़ील्ड नहीं हैं", "પસંદ કરેલ લૉગિનમાં ભરવા લાયક ફીલ્ડ નથી"));
            finishCanceled();
            return;
        }
        Intent reply = new Intent();
        reply.putExtra(AutofillManager.EXTRA_AUTHENTICATION_RESULT, ds);
        setResult(Activity.RESULT_OK, reply);
        finish();
    }

    private void finishCanceled() {
        setResult(Activity.RESULT_CANCELED);
        finish();
    }

    @SuppressWarnings("deprecation")
    private static AutofillId getParcelableExtraCompat(Intent intent, String key) {
        if (Build.VERSION.SDK_INT >= 33) {
            return intent.getParcelableExtra(key, AutofillId.class);
        }
        return intent.getParcelableExtra(key);
    }
}
