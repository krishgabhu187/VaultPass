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

/**
 * VaultPass item editor supporting:
 *  - Login mode: App / Name, Pick App, Username, Password (+ Generator & History), Website / Domain.
 *  - Card mode: Live 3D CardVisualView preview, Credit / Debit toggle, 6 metallic finishes,
 *    Card Title, Cardholder Name, Card Number (auto-spaced + brand detection), Expiry (MM/YY), CVV.
 * Category, 2FA/TOTP, and Notes UI removed per user specification.
 */
public class EditEntryActivity extends Activity {
    public static final String EXTRA_ENTRY_ID = "entry_id";
    public static final String EXTRA_ITEM_TYPE = "item_type";

    private VaultEntry entry;
    private String initialSnapshot = "";
    private String linkedPackageName = "";
    private boolean isCard = false;
    private String selectedCardKind = VaultEntry.CARD_CREDIT;
    private int selectedCardColor = 0;
    private boolean isNew = true;
    private boolean passwordVisible = false;
    private boolean cvvVisible = false;
    private boolean isFavorite = false;

    private EditText etTitle, etUser, etPass, etUrl;
    private EditText etCardTitle, etCardHolder, etCardNumber, etCardExpiry, etCardCvv;
    private TextView errTitle, errPass;
    private TextView errHolder, errNumber, errExpiry, errCvv, brandBadgeTv, luhnHintTv;
    private LinearLayout cardStatusBanner;
    private android.widget.ProgressBar cardStatusSpinner;
    private TextView cardStatusIcon, cardStatusText;
    private CardVisualView cardPreview;
    private LinearLayout linkedPkgRow;
    private TextView linkedPkgLabel;
    private AnimHelper.StrengthBarView strengthBar;
    private TextView strengthText;
    private OnBackInvokedCallback backCallback;
    private android.animation.ObjectAnimator activeSavePulse;
    private android.animation.ValueAnimator cardKindAnim;
    private Button activeSaveBtn;
    private final Runnable closeDelayTask = this::closeScreen;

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

        if (!VaultSession.isUnlocked(this)) {
            finish();
            return;
        }

        String id = getIntent().getStringExtra(EXTRA_ENTRY_ID);
        String reqType = getIntent().getStringExtra(EXTRA_ITEM_TYPE);
        if (id != null && !id.isEmpty()) {
            VaultEntry existing = VaultSession.findById(this, id);
            if (existing != null) {
                entry = existing;
                isNew = false;
                isCard = existing.isCard();
                isFavorite = existing.favorite;
                linkedPackageName = existing.packageName == null ? "" : existing.packageName;
                selectedCardKind = existing.isDebitCard() ? VaultEntry.CARD_DEBIT : VaultEntry.CARD_CREDIT;
                selectedCardColor = Math.floorMod(existing.cardColorIndex, CardVisualView.PALETTES.length);
            }
        }
        if (entry == null) {
            entry = new VaultEntry();
            isNew = true;
            isCard = VaultEntry.TYPE_CARD.equalsIgnoreCase(reqType);
            entry.itemType = isCard ? VaultEntry.TYPE_CARD : VaultEntry.TYPE_LOGIN;
            selectedCardKind = VaultEntry.CARD_CREDIT;
            // Default new cards to dark metallic Black & Gold Glitter theme (1)
            selectedCardColor = 1;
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
        if (cardKindAnim != null) { cardKindAnim.cancel(); cardKindAnim = null; }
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
        if (isCard) {
            if (etCardHolder == null) return "";
            return isFavorite + "\0" + selectedCardKind + "\0" + selectedCardColor
                    + "\0" + (etCardTitle == null ? "" : etCardTitle.getText())
                    + "\0" + etCardHolder.getText()
                    + "\0" + (etCardNumber == null ? "" : etCardNumber.getText())
                    + "\0" + (etCardExpiry == null ? "" : etCardExpiry.getText())
                    + "\0" + (etCardCvv == null ? "" : etCardCvv.getText());
        }
        if (etTitle == null) return "";
        return isFavorite + "\0" + linkedPackageName + "\0"
                + etTitle.getText() + "\0" + etUser.getText() + "\0" + etPass.getText()
                + "\0" + (etUrl == null ? "" : etUrl.getText());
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

        String headingTxt = isCard
                ? (isNew ? Lang.tr(this, "New Card", "नया कार्ड", "નવું કાર્ડ")
                        : Lang.tr(this, "Edit Card", "कार्ड बदलें", "કાર્ડ ફેરફાર"))
                : (isNew ? Lang.tr(this, "New Login", "नया लॉगिन", "નવું લૉગિન")
                        : Lang.tr(this, "Edit Login", "लॉगिन बदलें", "લૉગિન ફેરફાર"));
        TextView heading = UiHelper.label(this, headingTxt, 18, UiHelper.TEXT, true);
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
            delBtn.setContentDescription(isCard
                    ? Lang.tr(this, "Delete card", "कार्ड हटाएँ", "કાર્ડ કાઢી નાખો")
                    : Lang.tr(this, "Delete login", "लॉगिन हटाएँ", "લૉગિન કાઢી નાખો"));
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

        if (isCard) {
            buildCardEditorContent(content);
        } else {
            buildLoginEditorContent(content);
        }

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

    private void syncCardPreview() {
        if (cardPreview == null) return;
        cardPreview.setFields(
                etCardTitle == null ? "" : etCardTitle.getText().toString().trim(),
                selectedCardKind,
                etCardHolder == null ? "" : etCardHolder.getText().toString().trim(),
                etCardNumber == null ? "" : etCardNumber.getText().toString(),
                etCardExpiry == null ? "" : etCardExpiry.getText().toString(),
                etCardCvv == null ? "" : etCardCvv.getText().toString(),
                selectedCardColor);
    }

    private void buildCardEditorContent(LinearLayout content) {
        // Live interactive 3D card preview
        cardPreview = new CardVisualView(this);
        cardPreview.setElevation(UiHelper.dp(this, 12));
        cardPreview.setRevealed(true, false);
        cardPreview.setFields(entry.title, selectedCardKind, entry.cardHolder,
                entry.cardNumber, entry.cardExpiry, entry.cardCvv, selectedCardColor);
        content.addView(cardPreview, UiHelper.lpMatchWrap(this, 2, 10));
        AnimHelper.entranceRise(cardPreview, 0, 14, 0.94f);

        // 6 bespoke textured metallic card finish swatches + live texture label
        android.widget.HorizontalScrollView swatchScroll = new android.widget.HorizontalScrollView(this);
        swatchScroll.setHorizontalScrollBarEnabled(false);
        LinearLayout swatchRow = new LinearLayout(this);
        swatchRow.setOrientation(LinearLayout.HORIZONTAL);
        swatchRow.setGravity(Gravity.CENTER_VERTICAL);
        swatchRow.setPadding(UiHelper.dp(this, 4), UiHelper.dp(this, 4), UiHelper.dp(this, 4), UiHelper.dp(this, 4));
        final View[] swatchViews = new View[CardVisualView.PALETTES.length];
        final TextView texNameTv = UiHelper.label(this,
                CardVisualView.textureName(this, selectedCardColor), 12, UiHelper.TEXT_SEC, true);
        texNameTv.setGravity(Gravity.CENTER);
        final Runnable paintSwatches = () -> {
            for (int i = 0; i < swatchViews.length; i++) {
                int[] pal = CardVisualView.paletteFor(i);
                boolean sel = i == selectedCardColor;
                swatchViews[i].setBackground(UiHelper.gradientRect(
                        pal[0], pal[2],
                        sel ? (UiHelper.isDark() ? 0xFFFFFFFF : UiHelper.ACCENT)
                                : (UiHelper.isDark() ? 0x3AFFFFFF : 0x260B0F19),
                        sel ? 2 : 1, this, 19));
                swatchViews[i].setScaleX(sel ? 1.14f : 1f);
                swatchViews[i].setScaleY(sel ? 1.14f : 1f);
            }
            texNameTv.setText(CardVisualView.textureName(this, selectedCardColor));
        };
        for (int i = 0; i < CardVisualView.PALETTES.length; i++) {
            final int idx = i;
            View sw = CardVisualView.createTextureSwatch(this, i);
            sw.setClickable(true);
            sw.setFocusable(true);
            sw.setContentDescription(CardVisualView.textureName(this, i));
            sw.setOnClickListener(v -> {
                selectedCardColor = idx;
                paintSwatches.run();
                syncCardPreview();
                if (cardPreview != null) cardPreview.playSheen();
                AnimHelper.bump(sw, 1.18f);
                AnimHelper.fireSparkles(sw, CardVisualView.paletteFor(idx)[4]);
            });
            LinearLayout.LayoutParams swLp = new LinearLayout.LayoutParams(UiHelper.dp(this, 38), UiHelper.dp(this, 38));
            if (i > 0) swLp.setMarginStart(UiHelper.dp(this, 10));
            swatchViews[i] = sw;
            swatchRow.addView(sw, swLp);
        }
        paintSwatches.run();
        swatchScroll.addView(swatchRow);
        LinearLayout swCenter = new LinearLayout(this);
        swCenter.setGravity(Gravity.CENTER_HORIZONTAL);
        swCenter.addView(swatchScroll);
        content.addView(swCenter, UiHelper.lpMatchWrap(this, 0, 4));
        content.addView(texNameTv, UiHelper.lpMatchWrap(this, 0, 12));

        // Credit / Debit sliding 2-segment toggle
        FrameLayout kindRail = new FrameLayout(this);
        kindRail.setBackground(UiHelper.roundRect(
                UiHelper.isDark() ? 0xB80B1220 : 0xFFE5EAF3,
                UiHelper.isDark() ? 0x24FFFFFF : 0x160B0F19, 1, this, 15));
        int kp = UiHelper.dp(this, 3);
        kindRail.setPadding(kp, kp, kp, kp);
        View kindPill = new View(this);
        kindPill.setBackground(UiHelper.gradientRect(
                UiHelper.ACCENT, UiHelper.ACCENT_DEEP, 0x3893C5FD, 1, this, 12));
        kindRail.addView(kindPill, new FrameLayout.LayoutParams(
                UiHelper.dp(this, 120), UiHelper.dp(this, 38), Gravity.START | Gravity.CENTER_VERTICAL));
        LinearLayout kindRow = new LinearLayout(this);
        kindRow.setOrientation(LinearLayout.HORIZONTAL);
        String[] kinds = {VaultEntry.CARD_CREDIT, VaultEntry.CARD_DEBIT};
        String[] kindLabels = {
                Lang.tr(this, "Credit Card", "क्रेडिट कार्ड", "ક્રેડિટ કાર્ડ"),
                Lang.tr(this, "Debit Card", "डेबिट कार्ड", "ડેબિટ કાર્ડ")
        };
        final TextView[] kindBtns = new TextView[2];
        final boolean[] kindFirst = {true};
        final java.util.function.Consumer<Boolean> styleKinds = animate -> {
            int sel = VaultEntry.CARD_DEBIT.equalsIgnoreCase(selectedCardKind) ? 1 : 0;
            for (int i = 0; i < 2; i++) {
                boolean on = i == sel;
                kindBtns[i].setTextColor(on ? UiHelper.ON_ACCENT : UiHelper.TEXT_SEC);
                kindBtns[i].setTypeface(UiHelper.getFont(this, on ? 700 : 500));
            }
            kindRow.post(() -> {
                if (isFinishing() || isDestroyed()) return;
                TextView target = kindBtns[sel];
                if (target.getWidth() <= 0) return;
                boolean rtl = kindRail.getLayoutDirection() == View.LAYOUT_DIRECTION_RTL;
                float tx = rtl ? (target.getX() - (kindRow.getWidth() - target.getWidth())) : target.getX();
                int tw = target.getWidth();
                if (cardKindAnim != null) cardKindAnim.cancel();
                boolean doAnim = animate && !kindFirst[0] && AnimHelper.motionEnabled(this);
                kindFirst[0] = false;
                ViewGroup.LayoutParams lp = kindPill.getLayoutParams();
                if (!doAnim) {
                    lp.width = tw;
                    kindPill.setLayoutParams(lp);
                    kindPill.setTranslationX(tx);
                    return;
                }
                final float sx = kindPill.getTranslationX();
                final int sw = lp.width > 0 ? lp.width : tw;
                cardKindAnim = android.animation.ValueAnimator.ofFloat(0f, 1f);
                cardKindAnim.setDuration(240);
                cardKindAnim.setInterpolator(AnimHelper.EASE_SILKY);
                cardKindAnim.addUpdateListener(a -> {
                    float f = (Float) a.getAnimatedValue();
                    kindPill.setTranslationX(sx + (tx - sx) * f);
                    ViewGroup.LayoutParams plp = kindPill.getLayoutParams();
                    int nw = Math.round(sw + (tw - sw) * f);
                    if (plp.width != nw) {
                        plp.width = nw;
                        kindPill.setLayoutParams(plp);
                    }
                });
                cardKindAnim.start();
            });
        };
        for (int i = 0; i < 2; i++) {
            final String kVal = kinds[i];
            TextView kb = UiHelper.label(this, kindLabels[i], 13, UiHelper.TEXT_SEC, false);
            kb.setGravity(Gravity.CENTER);
            kb.setMinimumHeight(UiHelper.dp(this, 38));
            kb.setClickable(true);
            kb.setFocusable(true);
            kb.setOnClickListener(v -> {
                if (kVal.equalsIgnoreCase(selectedCardKind)) return;
                selectedCardKind = kVal;
                v.performHapticFeedback(android.view.HapticFeedbackConstants.CLOCK_TICK);
                styleKinds.accept(true);
                syncCardPreview();
                if (cardPreview != null) cardPreview.setShowingBack(false, true);
            });
            kindBtns[i] = kb;
            kindRow.addView(kb, new LinearLayout.LayoutParams(0, UiHelper.dp(this, 38), 1f));
        }
        kindRow.addOnLayoutChangeListener((v, l, t, r, b, ol, ot, or, ob) -> {
            if (cardKindAnim != null && cardKindAnim.isRunning()) return;
            int sel = VaultEntry.CARD_DEBIT.equalsIgnoreCase(selectedCardKind) ? 1 : 0;
            TextView tv = kindBtns[sel];
            if (tv.getWidth() <= 0) return;
            ViewGroup.LayoutParams lp = kindPill.getLayoutParams();
            if (lp.width != tv.getWidth()) { lp.width = tv.getWidth(); kindPill.setLayoutParams(lp); }
            boolean rtl = kindRail.getLayoutDirection() == View.LAYOUT_DIRECTION_RTL;
            float tx = rtl ? (tv.getX() - (kindRow.getWidth() - tv.getWidth())) : tv.getX();
            if (Math.abs(kindPill.getTranslationX() - tx) > 0.5f) kindPill.setTranslationX(tx);
        });
        kindRail.addView(kindRow, new FrameLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, UiHelper.dp(this, 38)));
        styleKinds.accept(false);
        content.addView(kindRail, UiHelper.lpMatchWrap(this, 0, 14));

        // Card Form Fields
        LinearLayout form = UiHelper.card(this, UiHelper.SURFACE, UiHelper.STROKE, 22, 18);

        form.addView(UiHelper.label(this,
                Lang.tr(this, "Bank / Card Name (Optional)", "बैंक / कार्ड का नाम (वैकल्पिक)", "બેંક / કાર્ડનું નામ (વૈકલ્પિક)"),
                12, UiHelper.TEXT_SEC, true));
        etCardTitle = UiHelper.input(this,
                Lang.tr(this, "HDFC Regalia, SBI Cashback…", "HDFC, SBI, ICICI…", "HDFC, SBI, ICICI…"),
                InputType.TYPE_CLASS_TEXT | InputType.TYPE_TEXT_FLAG_CAP_WORDS);
        etCardTitle.setText(entry.title);
        etCardTitle.setOnFocusChangeListener((v, has) -> {
            if (has && cardPreview != null) cardPreview.setShowingBack(false, true);
        });
        form.addView(etCardTitle, UiHelper.lpMatchWrap(this, 6, 14));

        form.addView(UiHelper.label(this,
                Lang.tr(this, "Cardholder Name *", "कार्ड धारक का नाम *", "કાર્ડ ધારકનું નામ *"),
                12, UiHelper.TEXT_SEC, true));
        etCardHolder = UiHelper.input(this,
                Lang.tr(this, "Name printed on card", "कार्ड पर छपा नाम", "કાર્ડ પર લખેલું નામ"),
                InputType.TYPE_CLASS_TEXT | InputType.TYPE_TEXT_FLAG_CAP_CHARACTERS);
        etCardHolder.setText(entry.cardHolder);
        etCardHolder.setOnFocusChangeListener((v, has) -> {
            if (has && cardPreview != null) cardPreview.setShowingBack(false, true);
        });
        form.addView(etCardHolder, UiHelper.lpMatchWrap(this, 6, 2));
        errHolder = UiHelper.label(this, "", 12, UiHelper.DANGER, false);
        errHolder.setVisibility(View.GONE);
        form.addView(errHolder, UiHelper.lpMatchWrap(this, 2, 12));

        LinearLayout numHdr = new LinearLayout(this);
        numHdr.setOrientation(LinearLayout.HORIZONTAL);
        numHdr.setGravity(Gravity.CENTER_VERTICAL);
        numHdr.addView(UiHelper.label(this,
                Lang.tr(this, "Card Number *", "कार्ड नंबर *", "કાર્ડ નંબર *"),
                12, UiHelper.TEXT_SEC, true),
                new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f));
        brandBadgeTv = UiHelper.badge(this, entry.cardBrand(), UiHelper.ACCENT_LIGHT, UiHelper.ACCENT_SOFT, 0);
        numHdr.addView(brandBadgeTv);
        form.addView(numHdr, UiHelper.lpMatchWrap(this, 2, 6));

        etCardNumber = UiHelper.input(this, "4532 1234 5678 9010", InputType.TYPE_CLASS_NUMBER);
        etCardNumber.setTypeface(android.graphics.Typeface.MONOSPACE);
        etCardNumber.setFilters(new android.text.InputFilter[]{new android.text.InputFilter.LengthFilter(23)});
        etCardNumber.setText(VaultEntry.formatCardNumber(entry.cardNumber));
        etCardNumber.setOnFocusChangeListener((v, has) -> {
            if (has && cardPreview != null) cardPreview.setShowingBack(false, true);
        });
        form.addView(etCardNumber, UiHelper.lpMatchWrap(this, 0, 2));
        luhnHintTv = UiHelper.label(this, "", 11, UiHelper.WARN, false);
        luhnHintTv.setVisibility(View.GONE);
        form.addView(luhnHintTv, UiHelper.lpMatchWrap(this, 2, 0));
        errNumber = UiHelper.label(this, "", 12, UiHelper.DANGER, false);
        errNumber.setVisibility(View.GONE);
        form.addView(errNumber, UiHelper.lpMatchWrap(this, 2, 12));

        // Side-by-side Expiry (MM/YY) + CVV
        LinearLayout expCvvRow = new LinearLayout(this);
        expCvvRow.setOrientation(LinearLayout.HORIZONTAL);

        LinearLayout expCol = new LinearLayout(this);
        expCol.setOrientation(LinearLayout.VERTICAL);
        expCol.addView(UiHelper.label(this,
                Lang.tr(this, "Expiry (MM/YY) *", "समाप्ति (MM/YY) *", "સમાપ્તિ (MM/YY) *"),
                12, UiHelper.TEXT_SEC, true));
        etCardExpiry = UiHelper.input(this, "08/29", InputType.TYPE_CLASS_NUMBER);
        etCardExpiry.setTypeface(android.graphics.Typeface.MONOSPACE);
        etCardExpiry.setFilters(new android.text.InputFilter[]{new android.text.InputFilter.LengthFilter(5)});
        etCardExpiry.setText(entry.cardExpiry);
        etCardExpiry.setOnFocusChangeListener((v, has) -> {
            if (has && cardPreview != null) cardPreview.setShowingBack(false, true);
        });
        expCol.addView(etCardExpiry, UiHelper.lpMatchWrap(this, 6, 2));
        errExpiry = UiHelper.label(this, "", 11, UiHelper.DANGER, false);
        errExpiry.setVisibility(View.GONE);
        expCol.addView(errExpiry);

        LinearLayout cvvCol = new LinearLayout(this);
        cvvCol.setOrientation(LinearLayout.VERTICAL);
        cvvCol.addView(UiHelper.label(this, "CVV / CVC *", 12, UiHelper.TEXT_SEC, true));
        LinearLayout cvvInRow = new LinearLayout(this);
        cvvInRow.setOrientation(LinearLayout.HORIZONTAL);
        cvvInRow.setGravity(Gravity.CENTER_VERTICAL);
        etCardCvv = UiHelper.input(this, "123", InputType.TYPE_CLASS_NUMBER | InputType.TYPE_NUMBER_VARIATION_PASSWORD);
        etCardCvv.setTypeface(android.graphics.Typeface.MONOSPACE);
        etCardCvv.setFilters(new android.text.InputFilter[]{new android.text.InputFilter.LengthFilter(4)});
        etCardCvv.setText(entry.cardCvv);
        etCardCvv.setOnFocusChangeListener((v, has) -> {
            if (has && cardPreview != null) cardPreview.setShowingBack(true, true);
        });
        cvvInRow.addView(etCardCvv, new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f));
        ImageButton eyeCvv = UiHelper.iconButton(this, R.drawable.ic_eye, UiHelper.TEXT_SEC, UiHelper.SURFACE2, 46);
        eyeCvv.setContentDescription(Lang.tr(this, "Show or hide CVV", "CVV दिखाएँ/छिपाएँ", "CVV બતાવો/છુપાવો"));
        LinearLayout.LayoutParams ecvLp = new LinearLayout.LayoutParams(UiHelper.dp(this, 46), UiHelper.dp(this, 46));
        ecvLp.setMarginStart(UiHelper.dp(this, 6));
        eyeCvv.setOnClickListener(v -> {
            cvvVisible = !cvvVisible;
            etCardCvv.setInputType(InputType.TYPE_CLASS_NUMBER |
                    (cvvVisible ? InputType.TYPE_NUMBER_VARIATION_NORMAL : InputType.TYPE_NUMBER_VARIATION_PASSWORD));
            etCardCvv.setTypeface(android.graphics.Typeface.MONOSPACE);
            etCardCvv.setSelection(etCardCvv.getText().length());
            eyeCvv.setImageResource(cvvVisible ? R.drawable.ic_eye_off : R.drawable.ic_eye);
            eyeCvv.setColorFilter(cvvVisible ? UiHelper.ACCENT_LIGHT : UiHelper.TEXT_SEC);
            if (cardPreview != null) cardPreview.setShowingBack(true, true);
        });
        cvvInRow.addView(eyeCvv, ecvLp);
        cvvCol.addView(cvvInRow, UiHelper.lpMatchWrap(this, 6, 2));
        errCvv = UiHelper.label(this, "", 11, UiHelper.DANGER, false);
        errCvv.setVisibility(View.GONE);
        cvvCol.addView(errCvv);

        LinearLayout.LayoutParams ec1 = new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f);
        ec1.setMarginEnd(UiHelper.dp(this, 10));
        expCvvRow.addView(expCol, ec1);
        expCvvRow.addView(cvvCol, new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f));
        form.addView(expCvvRow);

        content.addView(form, UiHelper.lpMatchWrap(this, 0, 16));
        AnimHelper.staggerSection(form, 0);

        // Live formatters & preview watchers
        TextWatcher plainSync = new TextWatcher() {
            @Override public void beforeTextChanged(CharSequence s, int start, int count, int after) {}
            @Override public void onTextChanged(CharSequence s, int start, int before, int count) { syncCardPreview(); }
            @Override public void afterTextChanged(Editable s) {}
        };
        etCardTitle.addTextChangedListener(plainSync);
        etCardHolder.addTextChangedListener(plainSync);
        etCardCvv.addTextChangedListener(plainSync);

        final boolean[] formattingNum = {false};
        etCardNumber.addTextChangedListener(new TextWatcher() {
            @Override public void beforeTextChanged(CharSequence s, int start, int count, int after) {}
            @Override public void onTextChanged(CharSequence s, int start, int before, int count) {}
            @Override public void afterTextChanged(Editable s) {
                if (formattingNum[0]) return;
                String raw = s.toString();
                String formatted = VaultEntry.formatCardNumber(raw);
                if (!formatted.equals(raw)) {
                    int selStart = Math.max(0, Math.min(etCardNumber.getSelectionStart(), raw.length()));
                    int digitsBefore = VaultEntry.digitsOnly(raw.substring(0, selStart)).length();
                    int newPos = 0, seenDigits = 0;
                    while (newPos < formatted.length() && seenDigits < digitsBefore) {
                        if (Character.isDigit(formatted.charAt(newPos))) seenDigits++;
                        newPos++;
                    }
                    formattingNum[0] = true;
                    etCardNumber.setText(formatted);
                    etCardNumber.setSelection(newPos);
                    formattingNum[0] = false;
                }
                String digits = VaultEntry.digitsOnly(formatted);
                if (brandBadgeTv != null) brandBadgeTv.setText(VaultEntry.detectCardBrand(digits));
                if (luhnHintTv != null) {
                    if (digits.length() >= 12) {
                        boolean lenOk = VaultEntry.isValidCardLength(digits);
                        boolean luhnOk = VaultEntry.luhnCheck(digits);
                        if (lenOk && luhnOk) {
                            luhnHintTv.setText(Lang.tr(EditEntryActivity.this,
                                    "✓ Valid " + VaultEntry.detectCardBrand(digits) + " number (Luhn verified)",
                                    "✓ मान्य " + VaultEntry.detectCardBrand(digits) + " नंबर (Luhn सही)",
                                    "✓ માન્ય " + VaultEntry.detectCardBrand(digits) + " નંબર (Luhn સાચો)"));
                            luhnHintTv.setTextColor(UiHelper.OK);
                        } else if (!lenOk) {
                            String br = VaultEntry.detectCardBrand(digits);
                            luhnHintTv.setText(Lang.tr(EditEntryActivity.this,
                                    "Check length for " + br + " number",
                                    br + " नंबर की लंबाई जाँचें",
                                    br + " નંબરની લંબાઈ તપાસો"));
                            luhnHintTv.setTextColor(UiHelper.WARN);
                        } else {
                            luhnHintTv.setText(Lang.tr(EditEntryActivity.this,
                                    "Invalid card number — Luhn check failed",
                                    "अमान्य कार्ड नंबर — Luhn जाँच विफल",
                                    "અમાન્ય કાર્ડ નંબર — Luhn ચકાસણી નિષ્ફળ"));
                            luhnHintTv.setTextColor(UiHelper.DANGER);
                        }
                        luhnHintTv.setVisibility(View.VISIBLE);
                    } else {
                        luhnHintTv.setVisibility(View.GONE);
                    }
                }
                syncCardPreview();
            }
        });

        final boolean[] formattingExp = {false};
        etCardExpiry.addTextChangedListener(new TextWatcher() {
            @Override public void beforeTextChanged(CharSequence s, int start, int count, int after) {}
            @Override public void onTextChanged(CharSequence s, int start, int before, int count) {}
            @Override public void afterTextChanged(Editable s) {
                if (formattingExp[0]) return;
                String raw = s.toString();
                String formatted = VaultEntry.formatExpiryInput(raw);
                if (!formatted.equals(raw)) {
                    int selStart = Math.max(0, Math.min(etCardExpiry.getSelectionStart(), raw.length()));
                    int digitsBefore = VaultEntry.digitsOnly(raw.substring(0, selStart)).length();
                    int newPos = 0, seenDigits = 0;
                    while (newPos < formatted.length() && seenDigits < digitsBefore) {
                        if (Character.isDigit(formatted.charAt(newPos))) seenDigits++;
                        newPos++;
                    }
                    formattingExp[0] = true;
                    etCardExpiry.setText(formatted);
                    etCardExpiry.setSelection(newPos);
                    formattingExp[0] = false;
                }
                syncCardPreview();
            }
        });

        if (!isNew) {
            Button shareE2e = UiHelper.secondaryButton(this, Lang.tr(this, "Share Encrypted (E2E)", "एन्क्रिप्टेड शेयर (E2E)", "એન્ક્રિપ્ટેડ શેર (E2E)"));
            shareE2e.setTextColor(UiHelper.ACCENT_LIGHT);
            shareE2e.setOnClickListener(v -> {
                VaultEntry live = buildCardFromForm();
                if (live == null) return;
                MainActivity.showShareE2eDialog(this, live);
            });
            content.addView(shareE2e, UiHelper.lpMatchWrap(this, 0, 12));
            AnimHelper.staggerSection(shareE2e, 1);
        }

        // Inline Loading / Success / Failure status card
        cardStatusBanner = new LinearLayout(this);
        cardStatusBanner.setOrientation(LinearLayout.HORIZONTAL);
        cardStatusBanner.setGravity(Gravity.CENTER_VERTICAL);
        cardStatusBanner.setPadding(UiHelper.dp(this, 14), UiHelper.dp(this, 11), UiHelper.dp(this, 14), UiHelper.dp(this, 11));
        cardStatusBanner.setVisibility(View.GONE);

        cardStatusSpinner = new android.widget.ProgressBar(this);
        cardStatusSpinner.setIndeterminateTintList(android.content.res.ColorStateList.valueOf(UiHelper.ACCENT_LIGHT));
        LinearLayout.LayoutParams spLp = new LinearLayout.LayoutParams(UiHelper.dp(this, 18), UiHelper.dp(this, 18));
        spLp.setMarginEnd(UiHelper.dp(this, 10));
        cardStatusBanner.addView(cardStatusSpinner, spLp);

        cardStatusIcon = UiHelper.label(this, "", 15, UiHelper.OK, true);
        cardStatusIcon.setVisibility(View.GONE);
        LinearLayout.LayoutParams icLp = new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.WRAP_CONTENT);
        icLp.setMarginEnd(UiHelper.dp(this, 8));
        cardStatusBanner.addView(cardStatusIcon, icLp);

        cardStatusText = UiHelper.label(this, "", 13, UiHelper.TEXT, true);
        cardStatusBanner.addView(cardStatusText, new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f));
        content.addView(cardStatusBanner, UiHelper.lpMatchWrap(this, 0, 12));

        Button save = UiHelper.primaryButton(this,
                isNew ? Lang.tr(this, "Save Card", "कार्ड सेव करें", "કાર્ડ સેવ કરો")
                        : Lang.tr(this, "Save Changes", "बदलाव सेव करें", "ફેરફાર સેવ કરો"));
        save.setOnClickListener(v -> saveCard(save));
        content.addView(save);
        AnimHelper.staggerSection(save, 2);
    }

    private void showCardStatus(int state, String msg) {
        // state: 0=loading, 1=success, 2=error
        if (cardStatusBanner == null) return;
        cardStatusBanner.setVisibility(View.VISIBLE);
        cardStatusText.setText(msg);
        if (state == 0) {
            cardStatusSpinner.setVisibility(View.VISIBLE);
            cardStatusIcon.setVisibility(View.GONE);
            cardStatusText.setTextColor(UiHelper.ACCENT_LIGHT);
            cardStatusBanner.setBackground(UiHelper.roundRect(UiHelper.ACCENT_SOFT, 0x443B82F6, 1, this, 14));
        } else if (state == 1) {
            cardStatusSpinner.setVisibility(View.GONE);
            cardStatusIcon.setVisibility(View.VISIBLE);
            cardStatusIcon.setText("✓");
            cardStatusIcon.setTextColor(UiHelper.OK);
            cardStatusText.setTextColor(UiHelper.OK);
            cardStatusBanner.setBackground(UiHelper.roundRect(UiHelper.OK_SOFT, 0x4434D399, 1, this, 14));
        } else {
            cardStatusSpinner.setVisibility(View.GONE);
            cardStatusIcon.setVisibility(View.VISIBLE);
            cardStatusIcon.setText("!");
            cardStatusIcon.setTextColor(UiHelper.DANGER);
            cardStatusText.setTextColor(UiHelper.DANGER);
            cardStatusBanner.setBackground(UiHelper.roundRect(UiHelper.DANGER_SOFT, 0x55F87171, 1, this, 14));
            AnimHelper.shake(cardStatusBanner);
        }
    }

    private VaultEntry buildCardFromForm() {
        if (errHolder != null) errHolder.setVisibility(View.GONE);
        if (errNumber != null) errNumber.setVisibility(View.GONE);
        if (errExpiry != null) errExpiry.setVisibility(View.GONE);
        if (errCvv != null) errCvv.setVisibility(View.GONE);

        String holder = etCardHolder.getText().toString().trim();
        String digits = VaultEntry.digitsOnly(etCardNumber.getText().toString());
        String expiry = etCardExpiry.getText().toString().trim();
        String cvv = VaultEntry.digitsOnly(etCardCvv.getText().toString());
        String customTitle = etCardTitle.getText().toString().trim();

        if (holder.isEmpty()) {
            errHolder.setText(Lang.tr(this, "Enter cardholder name", "कार्ड धारक का नाम दर्ज करें", "કાર્ડ ધારકનું નામ લખો"));
            errHolder.setVisibility(View.VISIBLE);
            AnimHelper.shake(etCardHolder);
            etCardHolder.requestFocus();
            return null;
        }
        String brand = VaultEntry.detectCardBrand(digits);
        if (!VaultEntry.isValidCardLength(digits)) {
            errNumber.setText(Lang.tr(this,
                    "Invalid number length for " + brand,
                    brand + " के लिए अमान्य कार्ड नंबर लंबाई",
                    brand + " માટે અમાન્ય કાર્ડ નંબર લંબાઈ"));
            errNumber.setVisibility(View.VISIBLE);
            AnimHelper.shake(etCardNumber);
            etCardNumber.requestFocus();
            return null;
        }
        if (!VaultEntry.luhnCheck(digits)) {
            errNumber.setText(Lang.tr(this,
                    "Invalid card number (Luhn check failed)",
                    "अमान्य कार्ड नंबर (Luhn जाँच विफल)",
                    "અમાન્ય કાર્ડ નંબર (Luhn ચકાસણી નિષ્ફળ)"));
            errNumber.setVisibility(View.VISIBLE);
            AnimHelper.shake(etCardNumber);
            etCardNumber.requestFocus();
            return null;
        }
        if (!VaultEntry.isValidExpiry(expiry)) {
            errExpiry.setText(Lang.tr(this, "Use MM/YY (e.g. 08/29)", "MM/YY लिखें (जैसे 08/29)", "MM/YY લખો (દા.ત. 08/29)"));
            errExpiry.setVisibility(View.VISIBLE);
            AnimHelper.shake(etCardExpiry);
            etCardExpiry.requestFocus();
            return null;
        }
        if (VaultEntry.isExpiryInPast(expiry)) {
            if (isNew) {
                errExpiry.setText(Lang.tr(this, "Card has expired", "कार्ड एक्सपायर हो चुका है", "કાર્ડ સમાપ્ત થઈ ગયું છે"));
                errExpiry.setVisibility(View.VISIBLE);
                AnimHelper.shake(etCardExpiry);
                etCardExpiry.requestFocus();
                return null;
            }
            errExpiry.setText(Lang.tr(this, "Warning: card has expired", "चेतावनी: कार्ड एक्सपायर हो चुका है", "ચેતવણી: કાર્ડ સમાપ્ત થઈ ગયું છે"));
            errExpiry.setTextColor(UiHelper.WARN);
            errExpiry.setVisibility(View.VISIBLE);
        }
        int needCvv = VaultEntry.expectedCvvLength(brand);
        if (cvv.length() != needCvv) {
            errCvv.setText(Lang.tr(this,
                    "Enter " + needCvv + "-digit CVV for " + brand,
                    brand + " के लिए " + needCvv + "-अंकों का CVV लिखें",
                    brand + " માટે " + needCvv + "-અંકનો CVV લખો"));
            errCvv.setVisibility(View.VISIBLE);
            AnimHelper.shake(etCardCvv);
            etCardCvv.requestFocus();
            return null;
        }
        VaultEntry toSave = entry.copy();
        toSave.itemType = VaultEntry.TYPE_CARD;
        toSave.cardKind = selectedCardKind;
        toSave.cardColorIndex = selectedCardColor;
        toSave.cardHolder = holder;
        toSave.cardNumber = digits;
        toSave.cardExpiry = expiry;
        toSave.cardCvv = cvv;
        toSave.favorite = isFavorite;
        String last4 = digits.substring(digits.length() - 4);
        toSave.title = customTitle.isEmpty() ? (brand + " ••" + last4) : customTitle;
        return toSave;
    }

    private void saveCard(Button saveBtn) {
        final VaultEntry toSave = buildCardFromForm();
        if (toSave == null) {
            showCardStatus(2, Lang.tr(this,
                    "Fix the highlighted card fields and try again",
                    "लाल निशान वाली जानकारी ठीक करके दोबारा प्रयास करें",
                    "લાલ નિશાનવાળી વિગત સુધારીને ફરી પ્રયાસ કરો"));
            return;
        }
        saveBtn.setEnabled(false);
        saveBtn.setText(Lang.tr(this, "Encrypting & Saving…", "एन्क्रिप्ट और सेव हो रहा…", "એન્ક્રિપ્ટ અને સેવ થઈ રહ્યું છે…"));
        showCardStatus(0, Lang.tr(this,
                "Encrypting card locally with E2EE v" + VaultSession.getActiveFormatVersion() + "…",
                "कार्ड को E2EE v" + VaultSession.getActiveFormatVersion() + " से एन्क्रिप्ट किया जा रहा है…",
                "કાર્ડને E2EE v" + VaultSession.getActiveFormatVersion() + " થી એન્ક્રિપ્ટ થઈ રહ્યું છે…"));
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
                    showCardStatus(1, Lang.tr(this,
                            "Card encrypted & saved (•••• " + toSave.cardLast4() + ")",
                            "कार्ड एन्क्रिप्ट होकर सेव हो गया (•••• " + toSave.cardLast4() + ")",
                            "કાર્ડ એન્ક્રિપ્ટ થઈને સેવ થઈ ગયું (•••• " + toSave.cardLast4() + ")"));
                    AnimHelper.bump(saveBtn, 1.05f);
                    saveBtn.postDelayed(closeDelayTask, 340L);
                });
            } catch (Exception e) {
                runOnUiThread(() -> {
                    if (isFinishing() || isDestroyed()) return;
                    AnimHelper.stopBusyPulse(pulse, saveBtn);
                    activeSavePulse = null;
                    saveBtn.setEnabled(true);
                    saveBtn.setText(isNew
                            ? Lang.tr(this, "Save Card", "कार्ड सेव करें", "કાર્ડ સેવ કરો")
                            : Lang.tr(this, "Save Changes", "बदलाव सेव करें", "ફેરફાર સેવ કરો"));
                    showCardStatus(2, Lang.tr(this,
                            "Save failed — tap button to retry",
                            "सेव विफल — दोबारा प्रयास करने के लिए टैप करें",
                            "સેવ નિષ્ફળ — ફરી પ્રયાસ કરવા ટૅપ કરો"));
                });
            }
        });
    }

    private void buildLoginEditorContent(LinearLayout content) {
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

        // Website / Domain Card ONLY (Category, 2FA/TOTP & Notes removed per user request)
        LinearLayout extraCard = UiHelper.card(this, UiHelper.SURFACE, UiHelper.STROKE, 20, 18);
        extraCard.addView(UiHelper.label(this, Lang.tr(this, "Website / Domain", "वेबसाइट / डोमेन", "વેબસાઇટ / ડોમેન"), 12, UiHelper.TEXT_SEC, true));
        etUrl = UiHelper.input(this, "example.com", InputType.TYPE_CLASS_TEXT | InputType.TYPE_TEXT_VARIATION_URI);
        etUrl.setText(entry.url);
        extraCard.addView(etUrl, UiHelper.lpMatchWrap(this, 6, 0));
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
                live.itemType = VaultEntry.TYPE_LOGIN;
                live.title = name;
                live.username = etUser.getText().toString().trim();
                live.password = pw;
                live.url = etUrl.getText().toString().trim();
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
        if (errTitle != null) errTitle.setVisibility(View.GONE);
        if (errPass != null) errPass.setVisibility(View.GONE);
        String name = etTitle.getText().toString().trim();
        String pw = etPass.getText().toString();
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
        final VaultEntry toSave = entry.copy();
        toSave.itemType = VaultEntry.TYPE_LOGIN;
        toSave.title = name;
        toSave.favorite = isFavorite;
        toSave.username = etUser.getText().toString().trim();
        toSave.password = pw;
        toSave.url = etUrl == null ? "" : etUrl.getText().toString().trim();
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
        String name = entry.displayTitle();
        String msg = isCard
                ? Lang.tr(this, "This removes the card permanently from your vault.",
                        "यह कार्ड वॉल्ट से हमेशा के लिए हट जाएगा।",
                        "આ કાર્ડ વૉલ્ટમાંથી કાયમ માટે દૂર થઈ જશે.")
                : Lang.tr(this, "This removes the login permanently from your vault.",
                        "यह लॉगिन वॉल्ट से हमेशा के लिए हट जाएगा।",
                        "આ લૉગિન વૉલ્ટમાંથી કાયમ માટે દૂર થઈ જશે.");
        UiHelper.showGlassConfirm(this,
                Lang.tr(this, "Danger Zone", "सावधान", "સાવધાન"),
                Lang.tr(this, "Delete \"" + name + "\"?", "हटाएँ \"" + name + "\"?", "\"" + name + "\" કાઢી નાખવું છે?"),
                msg,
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
