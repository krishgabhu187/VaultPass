package com.vaultpass.app;

import android.animation.Animator;
import android.animation.AnimatorListenerAdapter;
import android.animation.ValueAnimator;
import android.content.Context;
import android.graphics.Canvas;
import android.graphics.Color;
import android.graphics.LinearGradient;
import android.graphics.Paint;
import android.graphics.Path;
import android.graphics.RadialGradient;
import android.graphics.RectF;
import android.graphics.Shader;
import android.graphics.Typeface;
import android.graphics.drawable.GradientDrawable;
import android.view.HapticFeedbackConstants;
import android.view.View;
import android.view.animation.AccelerateInterpolator;
import android.view.animation.DecelerateInterpolator;

import java.util.Locale;

/**
 * Interactive photorealistic metallic Credit / Debit Card view with 3D Y-axis flip,
 * EMV chip, contactless NFC arcs, live network mark detection, animated glass sheen,
 * and front/back CVV reveal. Respects reduced-motion settings automatically.
 */
public final class CardVisualView extends View {

    public static final int[][] PALETTES = {
            // {startColor, midColor, endColor, glowColor, rimAccent}
            {0xFF1E293B, 0xFF0F172A, 0xFF060911, 0x443B82F6, 0xFF60A5FA}, // 0 Obsidian Titanium
            {0xFF2563EB, 0xFF1E3A8A, 0xFF0B173D, 0x4838BDF8, 0xFF93C5FD}, // 1 Sapphire Midnight
            {0xFF059669, 0xFF065F46, 0xFF042625, 0x4434D399, 0xFF6EE7B7}, // 2 Emerald Private
            {0xFFBE123C, 0xFF881337, 0xFF330716, 0x44FB7185, 0xFFFDA4AF}, // 3 Crimson Reserve
            {0xFF7C3AED, 0xFF4C1D95, 0xFF1B0D36, 0x48A78BFA, 0xFFC4B5FD}, // 4 Royal Amethyst
            {0xFFD97706, 0xFF92400E, 0xFF2E1405, 0x48FBBF24, 0xFFFCD34D}, // 5 Solar Amber
    };

    public interface OnFlipListener {
        void onFlipped(boolean showingBack);
    }

    private final float dp;
    private final Paint bgPaint = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final Paint glowPaint = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final Paint rimPaint = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final Paint linePaint = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final Paint chipPaint = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final Paint chipLinePaint = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final Paint textPaint = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final Paint monoPaint = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final Paint sheenPaint = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final RectF cardRect = new RectF();
    private final RectF tmpRect = new RectF();
    private final Path clipPath = new Path();

    private String title = "";
    private String cardKind = VaultEntry.CARD_CREDIT;
    private String holder = "";
    private String number = "";
    private String expiry = "";
    private String cvv = "";
    private int colorIndex = 0;
    private boolean revealed = false;
    private boolean showingBack = false;
    private boolean expired = false;
    private boolean interactiveFlip = true;
    private boolean flipping = false;
    private float sheenProgress = -1f;
    private ValueAnimator flipAnim;
    private ValueAnimator sheenAnim;
    private OnFlipListener flipListener;

    private int cachedW = 0, cachedH = 0, cachedColor = -1;

    public CardVisualView(Context ctx) {
        super(ctx);
        this.dp = ctx.getResources().getDisplayMetrics().density;
        setCameraDistance(14000f * dp);
        rimPaint.setStyle(Paint.Style.STROKE);
        rimPaint.setStrokeWidth(1.2f * dp);
        chipLinePaint.setStyle(Paint.Style.STROKE);
        chipLinePaint.setStrokeWidth(0.9f * dp);
        chipLinePaint.setColor(0x995B4616);
        linePaint.setStyle(Paint.Style.STROKE);
        linePaint.setStrokeCap(Paint.Cap.ROUND);
        textPaint.setTypeface(UiHelper.getFont(ctx, 700));
        monoPaint.setTypeface(Typeface.MONOSPACE);
        setClickable(true);
        setFocusable(true);
        setOnClickListener(v -> {
            if (interactiveFlip) {
                v.performHapticFeedback(HapticFeedbackConstants.CLOCK_TICK);
                flip();
            }
        });
        setContentDescription(Lang.tr(ctx,
                "Credit card preview. Tap to flip.",
                "क्रेडिट कार्ड झलक। पलटने के लिए टैप करें।",
                "ક્રેડિટ કાર્ડ ઝલક. ફેરવવા માટે ટૅપ કરો."));
    }

    public static int[] paletteFor(int index) {
        return PALETTES[Math.floorMod(index, PALETTES.length)];
    }

    public void setOnFlipListener(OnFlipListener listener) {
        this.flipListener = listener;
    }

    public void setInteractiveFlip(boolean enabled) {
        this.interactiveFlip = enabled;
        setClickable(enabled);
    }

    public boolean isShowingBack() {
        return showingBack;
    }

    public void bind(VaultEntry entry) {
        if (entry == null) return;
        this.title = entry.title == null ? "" : entry.title;
        this.cardKind = VaultEntry.CARD_DEBIT.equalsIgnoreCase(entry.cardKind)
                ? VaultEntry.CARD_DEBIT : VaultEntry.CARD_CREDIT;
        this.holder = entry.cardHolder == null ? "" : entry.cardHolder;
        this.number = entry.cardNumber == null ? "" : entry.cardNumber;
        this.expiry = entry.cardExpiry == null ? "" : entry.cardExpiry;
        this.cvv = entry.cardCvv == null ? "" : entry.cardCvv;
        this.colorIndex = Math.floorMod(entry.cardColorIndex, PALETTES.length);
        this.expired = entry.isCardExpired();
        this.cachedColor = -1;
        invalidate();
    }

    public void setFields(String title, String kind, String holder, String number,
                          String expiry, String cvv, int colorIndex) {
        this.title = title == null ? "" : title;
        this.cardKind = VaultEntry.CARD_DEBIT.equalsIgnoreCase(kind)
                ? VaultEntry.CARD_DEBIT : VaultEntry.CARD_CREDIT;
        this.holder = holder == null ? "" : holder;
        this.number = number == null ? "" : number;
        this.expiry = expiry == null ? "" : expiry;
        this.cvv = cvv == null ? "" : cvv;
        this.colorIndex = Math.floorMod(colorIndex, PALETTES.length);
        VaultEntry tmp = new VaultEntry();
        tmp.itemType = VaultEntry.TYPE_CARD;
        tmp.cardExpiry = this.expiry;
        this.expired = tmp.isCardExpired();
        this.cachedColor = -1;
        invalidate();
    }

    public void setRevealed(boolean revealed, boolean animateSheen) {
        if (this.revealed == revealed && !animateSheen) return;
        this.revealed = revealed;
        invalidate();
        if (animateSheen) playSheen();
    }

    public void setShowingBack(boolean back, boolean animate) {
        if (this.showingBack == back) return;
        if (!animate || !AnimHelper.motionEnabled(getContext()) || getWidth() <= 0) {
            if (flipAnim != null) flipAnim.cancel();
            flipping = false;
            showingBack = back;
            setRotationY(0f);
            invalidate();
            if (flipListener != null) flipListener.onFlipped(showingBack);
            return;
        }
        flip();
    }

    public void flip() {
        if (flipping) return;
        final boolean targetBack = !showingBack;
        if (!AnimHelper.motionEnabled(getContext()) || getWidth() <= 0) {
            showingBack = targetBack;
            setRotationY(0f);
            invalidate();
            if (flipListener != null) flipListener.onFlipped(showingBack);
            return;
        }
        flipping = true;
        if (flipAnim != null) flipAnim.cancel();
        final ValueAnimator first = ValueAnimator.ofFloat(0f, 90f);
        first.setDuration(155);
        first.setInterpolator(new AccelerateInterpolator(1.3f));
        first.addUpdateListener(a -> setRotationY((Float) a.getAnimatedValue()));
        first.addListener(new AnimatorListenerAdapter() {
            boolean cancelled = false;
            @Override public void onAnimationCancel(Animator animation) { cancelled = true; flipping = false; }
            @Override public void onAnimationEnd(Animator animation) {
                if (cancelled) return;
                showingBack = targetBack;
                setRotationY(-90f);
                invalidate();
                if (flipListener != null) flipListener.onFlipped(showingBack);
                ValueAnimator second = ValueAnimator.ofFloat(-90f, 0f);
                second.setDuration(230);
                second.setInterpolator(new DecelerateInterpolator(1.8f));
                second.addUpdateListener(a -> setRotationY((Float) a.getAnimatedValue()));
                second.addListener(new AnimatorListenerAdapter() {
                    @Override public void onAnimationCancel(Animator a) { setRotationY(0f); flipping = false; }
                    @Override public void onAnimationEnd(Animator a) {
                        setRotationY(0f);
                        flipping = false;
                        playSheen();
                    }
                });
                flipAnim = second;
                second.start();
            }
        });
        flipAnim = first;
        first.start();
    }

    public void playSheen() {
        if (!AnimHelper.motionEnabled(getContext()) || getWidth() <= 0) return;
        if (sheenAnim != null) sheenAnim.cancel();
        sheenAnim = ValueAnimator.ofFloat(-0.35f, 1.35f);
        sheenAnim.setDuration(580);
        sheenAnim.setInterpolator(AnimHelper.EASE_SILKY);
        sheenAnim.addUpdateListener(a -> {
            sheenProgress = (Float) a.getAnimatedValue();
            invalidate();
        });
        sheenAnim.addListener(new AnimatorListenerAdapter() {
            @Override public void onAnimationEnd(Animator a) { sheenProgress = -1f; invalidate(); }
            @Override public void onAnimationCancel(Animator a) { sheenProgress = -1f; }
        });
        sheenAnim.start();
    }

    @Override
    protected void onDetachedFromWindow() {
        if (flipAnim != null) { flipAnim.cancel(); flipAnim = null; }
        if (sheenAnim != null) { sheenAnim.cancel(); sheenAnim = null; }
        flipping = false;
        super.onDetachedFromWindow();
    }

    @Override
    protected void onMeasure(int widthMeasureSpec, int heightMeasureSpec) {
        int w = MeasureSpec.getSize(widthMeasureSpec);
        if (w <= 0) w = Math.round(320f * dp);
        int maxH = Math.round(w / 1.586f); // ISO/IEC 7810 ID-1 ratio
        int h = Math.max(Math.round(172f * dp), maxH);
        setMeasuredDimension(w, h);
    }

    private void ensureShaders(int w, int h) {
        if (w == cachedW && h == cachedH && cachedColor == colorIndex) return;
        cachedW = w;
        cachedH = h;
        cachedColor = colorIndex;
        int[] p = paletteFor(colorIndex);
        bgPaint.setShader(new LinearGradient(0, 0, w, h,
                new int[]{p[0], p[1], p[2]},
                new float[]{0f, 0.52f, 1f},
                Shader.TileMode.CLAMP));
        glowPaint.setShader(new RadialGradient(w * 0.86f, h * 0.14f, w * 0.72f,
                p[3], Color.TRANSPARENT, Shader.TileMode.CLAMP));
        rimPaint.setShader(new LinearGradient(0, 0, w, h,
                new int[]{0x70FFFFFF, 0x18FFFFFF, 0x44FFFFFF},
                new float[]{0f, 0.5f, 1f},
                Shader.TileMode.CLAMP));
    }

    @Override
    protected void onDraw(Canvas c) {
        int w = getWidth();
        int h = getHeight();
        if (w <= 0 || h <= 0) return;

        ensureShaders(w, h);
        float pad = 2f * dp;
        float r = 20f * dp;
        cardRect.set(pad, pad, w - pad, h - pad);

        clipPath.reset();
        clipPath.addRoundRect(cardRect, r, r, Path.Direction.CW);
        c.save();
        c.clipPath(clipPath);

        // 1. Metallic base gradient + caustic radial glow
        c.drawRect(cardRect, bgPaint);
        c.drawRect(cardRect, glowPaint);

        // 2. Subtle brushed diagonal sheen stripes
        linePaint.setColor(0x0BFFFFFF);
        linePaint.setStrokeWidth(1.2f * dp);
        for (float x = -h; x < w + h; x += 22f * dp) {
            c.drawLine(x, 0, x + h * 0.55f, h, linePaint);
        }

        if (showingBack) {
            drawBack(c, w, h);
        } else {
            drawFront(c, w, h);
        }

        // 3. Animated glass sheen sweep
        if (sheenProgress >= -0.3f && sheenProgress <= 1.3f) {
            float sx = sheenProgress * w;
            float sw = w * 0.34f;
            sheenPaint.setShader(new LinearGradient(sx - sw, 0, sx + sw, h * 0.65f,
                    new int[]{Color.TRANSPARENT, 0x36FFFFFF, Color.TRANSPARENT},
                    new float[]{0f, 0.5f, 1f}, Shader.TileMode.CLAMP));
            c.drawRect(cardRect, sheenPaint);
        }
        c.restore();

        // 4. Crisp specular bevel rim
        c.drawRoundRect(cardRect, r, r, rimPaint);
    }

    private void drawFront(Canvas c, int w, int h) {
        float px = 20f * dp;
        String brand = VaultEntry.detectCardBrand(number);
        String kindLabel = VaultEntry.CARD_DEBIT.equalsIgnoreCase(cardKind)
                ? Lang.tr(getContext(), "DEBIT", "डेबिट", "ડેબિટ")
                : Lang.tr(getContext(), "CREDIT", "क्रेडिट", "ક્રેડિટ");

        // Title + Credit/Debit badge on top left
        String topTitle = title.trim().isEmpty()
                ? (VaultEntry.CARD_DEBIT.equalsIgnoreCase(cardKind)
                        ? Lang.tr(getContext(), "Debit Card", "डेबिट कार्ड", "ડેબિટ કાર્ડ")
                        : Lang.tr(getContext(), "Credit Card", "क्रेडिट कार्ड", "ક્રેડિટ કાર્ડ"))
                : title.trim();
        textPaint.setColor(0xF5FFFFFF);
        textPaint.setTextSize(15.5f * dp);
        textPaint.setTypeface(UiHelper.getFont(getContext(), 700));
        textPaint.setLetterSpacing(-0.01f);
        float maxTitleW = w - px * 2 - 118f * dp;
        String ellTitle = ellipsize(topTitle, textPaint, maxTitleW);
        c.drawText(ellTitle, px, 32f * dp, textPaint);

        // Kind micro pill
        textPaint.setTextSize(9.5f * dp);
        textPaint.setLetterSpacing(0.1f);
        float tw = textPaint.measureText(kindLabel);
        tmpRect.set(px, 39f * dp, px + tw + 12f * dp, 55f * dp);
        chipPaint.setShader(null);
        chipPaint.setColor(0x28FFFFFF);
        c.drawRoundRect(tmpRect, 7f * dp, 7f * dp, chipPaint);
        textPaint.setColor(0xDDFFFFFF);
        c.drawText(kindLabel, px + 6f * dp, 50.5f * dp, textPaint);

        // Top right: Network mark
        drawNetworkMark(c, brand, w - px, 34f * dp);

        // EMV Metallic Gold/Champagne Chip + NFC contactless arcs
        float chipW = 42f * dp;
        float chipH = 31f * dp;
        float chipX = px;
        float chipY = h * 0.36f;
        tmpRect.set(chipX, chipY, chipX + chipW, chipY + chipH);
        chipPaint.setShader(new LinearGradient(chipX, chipY, chipX + chipW, chipY + chipH,
                new int[]{0xFFFCE7A2, 0xFFD9AE4E, 0xFF9C7220},
                new float[]{0f, 0.55f, 1f}, Shader.TileMode.CLAMP));
        c.drawRoundRect(tmpRect, 6f * dp, 6f * dp, chipPaint);
        chipPaint.setShader(null);
        c.drawLine(chipX + chipW * 0.34f, chipY, chipX + chipW * 0.34f, chipY + chipH, chipLinePaint);
        c.drawLine(chipX + chipW * 0.66f, chipY, chipX + chipW * 0.66f, chipY + chipH, chipLinePaint);
        c.drawLine(chipX, chipY + chipH * 0.5f, chipX + chipW * 0.34f, chipY + chipH * 0.5f, chipLinePaint);
        c.drawLine(chipX + chipW * 0.66f, chipY + chipH * 0.5f, chipX + chipW, chipY + chipH * 0.5f, chipLinePaint);
        c.drawRoundRect(chipX + chipW * 0.34f, chipY + chipH * 0.24f,
                chipX + chipW * 0.66f, chipY + chipH * 0.76f, 2f * dp, 2f * dp, chipLinePaint);

        // Contactless NFC wave arcs beside chip
        float nfcX = chipX + chipW + 10f * dp;
        float nfcY = chipY + chipH * 0.5f;
        linePaint.setColor(0x99FFFFFF);
        linePaint.setStrokeWidth(1.5f * dp);
        for (int i = 1; i <= 3; i++) {
            float rad = 4.2f * i * dp;
            tmpRect.set(nfcX - rad * 0.5f, nfcY - rad, nfcX + rad, nfcY + rad);
            c.drawArc(tmpRect, -42, 84, false, linePaint);
        }

        // Embossed Card Number
        String rawDigits = VaultEntry.digitsOnly(number);
        String dispNum;
        if (rawDigits.isEmpty()) {
            dispNum = "••••  ••••  ••••  ••••";
        } else if (revealed) {
            dispNum = VaultEntry.formatCardNumber(rawDigits).replace(" ", "  ");
        } else {
            String l4 = rawDigits.length() <= 4 ? rawDigits : rawDigits.substring(rawDigits.length() - 4);
            dispNum = "AMEX".equals(brand)
                    ? ("••••  ••••••  •" + l4)
                    : ("••••  ••••  ••••  " + l4);
        }
        monoPaint.setTypeface(Typeface.create(Typeface.MONOSPACE, Typeface.BOLD));
        monoPaint.setColor(0xCC000000);
        float numSize = dispNum.length() > 24 ? 15f * dp : 18.5f * dp;
        monoPaint.setTextSize(numSize);
        monoPaint.setLetterSpacing(0.06f);
        float numY = h * 0.68f;
        float measured = monoPaint.measureText(dispNum);
        float availNumW = w - px * 2;
        if (measured > availNumW && measured > 0) {
            monoPaint.setTextSize(numSize * (availNumW / measured) * 0.96f);
        }
        c.drawText(dispNum, px, numY + 1.2f * dp, monoPaint);
        monoPaint.setColor(0xFFFFFFFF);
        c.drawText(dispNum, px, numY, monoPaint);

        // Bottom row: Cardholder Name + Expiry
        float capY = h - 35f * dp;
        float valY = h - 18f * dp;
        textPaint.setTypeface(UiHelper.getFont(getContext(), 500));
        textPaint.setTextSize(9f * dp);
        textPaint.setLetterSpacing(0.11f);
        textPaint.setColor(0x99FFFFFF);
        c.drawText(Lang.tr(getContext(), "CARD HOLDER", "कार्ड धारक", "કાર્ડ ધારક"), px, capY, textPaint);

        String expCap = Lang.tr(getContext(), "EXPIRES", "समाप्ति", "સમાપ્તિ");
        float expCapW = textPaint.measureText(expCap);
        c.drawText(expCap, w - px - expCapW, capY, textPaint);

        String holderStr = holder.trim().isEmpty()
                ? Lang.tr(getContext(), "YOUR NAME", "आपका नाम", "તમારું નામ")
                : holder.trim().toUpperCase(Locale.ROOT);
        textPaint.setTypeface(UiHelper.getFont(getContext(), 700));
        textPaint.setTextSize(13f * dp);
        textPaint.setLetterSpacing(0.05f);
        textPaint.setColor(0xF2FFFFFF);
        c.drawText(ellipsize(holderStr, textPaint, w - px * 2 - 84f * dp), px, valY, textPaint);

        String expStr = expiry.trim().isEmpty() ? "MM/YY" : expiry.trim();
        monoPaint.setTextSize(13.5f * dp);
        monoPaint.setLetterSpacing(0.06f);
        monoPaint.setColor(expired ? 0xFFFCA5A5 : 0xF5FFFFFF);
        float ew = monoPaint.measureText(expStr);
        c.drawText(expStr, w - px - ew, valY, monoPaint);
    }

    private void drawBack(Canvas c, int w, int h) {
        float px = 20f * dp;
        // Glossy magnetic stripe
        chipPaint.setShader(null);
        chipPaint.setColor(0xE806080E);
        c.drawRect(0, 22f * dp, w, 62f * dp, chipPaint);

        // Signature strip + CVV box
        float stripTop = 78f * dp;
        float stripBot = 114f * dp;
        float stripRight = w - px;
        float cvvBoxW = 68f * dp;
        tmpRect.set(px, stripTop, stripRight - cvvBoxW - 6f * dp, stripBot);
        chipPaint.setColor(0xDCE5E7EB);
        c.drawRoundRect(tmpRect, 5f * dp, 5f * dp, chipPaint);

        // Signature diagonal lines
        linePaint.setColor(0x2864748B);
        linePaint.setStrokeWidth(1f * dp);
        for (float x = px + 6f * dp; x < tmpRect.right - 8f * dp; x += 10f * dp) {
            c.drawLine(x, stripTop + 6f * dp, x + 6f * dp, stripBot - 6f * dp, linePaint);
        }
        if (!holder.trim().isEmpty()) {
            textPaint.setTypeface(Typeface.create(Typeface.SERIF, Typeface.ITALIC));
            textPaint.setTextSize(13f * dp);
            textPaint.setLetterSpacing(0.02f);
            textPaint.setColor(0xCC334155);
            c.drawText(ellipsize(holder.trim(), textPaint, tmpRect.width() - 16f * dp),
                    px + 10f * dp, stripBot - 12f * dp, textPaint);
            textPaint.setTypeface(UiHelper.getFont(getContext(), 700));
        }

        // CVV box
        tmpRect.set(stripRight - cvvBoxW, stripTop, stripRight, stripBot);
        chipPaint.setColor(0xFFF8FAFC);
        c.drawRoundRect(tmpRect, 5f * dp, 5f * dp, chipPaint);
        String cvvDisp;
        String cleanCvv = VaultEntry.digitsOnly(cvv);
        if (cleanCvv.isEmpty()) cvvDisp = "•••";
        else if (revealed) cvvDisp = cleanCvv;
        else cvvDisp = cleanCvv.length() == 4 ? "••••" : "•••";
        monoPaint.setTypeface(Typeface.create(Typeface.MONOSPACE, Typeface.BOLD));
        monoPaint.setTextSize(16f * dp);
        monoPaint.setLetterSpacing(0.12f);
        monoPaint.setColor(0xFF0F172A);
        float cw = monoPaint.measureText(cvvDisp);
        c.drawText(cvvDisp, tmpRect.centerX() - cw * 0.5f, tmpRect.centerY() + 5.5f * dp, monoPaint);

        textPaint.setTypeface(UiHelper.getFont(getContext(), 700));
        textPaint.setTextSize(9f * dp);
        textPaint.setLetterSpacing(0.12f);
        textPaint.setColor(0xAAFFFFFF);
        float capW = textPaint.measureText("CVV / CVC");
        c.drawText("CVV / CVC", tmpRect.centerX() - capW * 0.5f, stripTop - 5f * dp, textPaint);

        // Footer E2EE watermark & brand
        textPaint.setTextSize(10f * dp);
        textPaint.setLetterSpacing(0.08f);
        textPaint.setColor(0x99FFFFFF);
        c.drawText("E2EE v" + VaultSession.getActiveFormatVersion() + " · " +
                Lang.tr(getContext(), "OFFLINE VAULT", "ऑफ़लाइन वॉल्ट", "ઓફલાઇન વૉલ્ટ"),
                px, h - 22f * dp, textPaint);
        drawNetworkMark(c, VaultEntry.detectCardBrand(number), w - px, h - 18f * dp);
    }

    private void drawNetworkMark(Canvas c, String brand, float rightX, float baselineY) {
        if ("MASTERCARD".equals(brand)) {
            float cy = baselineY - 7f * dp;
            float rad = 11f * dp;
            chipPaint.setShader(null);
            chipPaint.setColor(0xE8EB001B);
            c.drawCircle(rightX - rad - 13f * dp, cy, rad, chipPaint);
            chipPaint.setColor(0xD8F79E1B);
            c.drawCircle(rightX - rad, cy, rad, chipPaint);
            return;
        }
        String label = "CARD".equals(brand) ? "" : brand;
        if (label.isEmpty()) return;
        if ("AMEX".equals(brand)) {
            textPaint.setTypeface(UiHelper.getFont(getContext(), 700));
            textPaint.setTextSize(11f * dp);
            textPaint.setLetterSpacing(0.06f);
            float lw = textPaint.measureText(label);
            tmpRect.set(rightX - lw - 14f * dp, baselineY - 17f * dp, rightX, baselineY + 3f * dp);
            chipPaint.setShader(null);
            chipPaint.setColor(0x44FFFFFF);
            c.drawRoundRect(tmpRect, 4f * dp, 4f * dp, chipPaint);
            textPaint.setColor(0xFFFFFFFF);
            c.drawText(label, tmpRect.left + 7f * dp, baselineY - 3f * dp, textPaint);
            return;
        }
        textPaint.setTypeface(Typeface.create(Typeface.SANS_SERIF,
                "VISA".equals(brand) ? Typeface.BOLD_ITALIC : Typeface.BOLD));
        textPaint.setTextSize("VISA".equals(brand) ? 19f * dp : 13.5f * dp);
        textPaint.setLetterSpacing("VISA".equals(brand) ? 0.04f : 0.08f);
        textPaint.setColor("RUPAY".equals(brand) ? 0xFFFDE68A : 0xF5FFFFFF);
        float lw = textPaint.measureText(label);
        c.drawText(label, rightX - lw, baselineY, textPaint);
        textPaint.setTypeface(UiHelper.getFont(getContext(), 700));
    }

    private static String ellipsize(String s, Paint p, float maxW) {
        if (s == null || s.isEmpty() || maxW <= 0) return "";
        if (p.measureText(s) <= maxW) return s;
        String dots = "…";
        int end = s.length();
        while (end > 1 && p.measureText(s, 0, end) + p.measureText(dots) > maxW) {
            end--;
        }
        return s.substring(0, end) + dots;
    }

    /** Compact rounded metallic mini-card thumbnail for Vault Home & Pinned rows. */
    public static View createMiniCard(Context ctx, VaultEntry entry, int widthDp, int heightDp) {
        final int[] pal = paletteFor(entry == null ? 0 : entry.cardColorIndex);
        final float d = ctx.getResources().getDisplayMetrics().density;
        View v = new View(ctx) {
            private final Paint p = new Paint(Paint.ANTI_ALIAS_FLAG);
            private final RectF rf = new RectF();
            @Override protected void onDraw(Canvas c) {
                int w = getWidth(), h = getHeight();
                if (w <= 0 || h <= 0) return;
                // Gold chip
                p.setColor(0xFFF3C969);
                rf.set(w * 0.14f, h * 0.34f, w * 0.38f, h * 0.62f);
                c.drawRoundRect(rf, 1.5f * d, 1.5f * d, p);
                // Top glossy stripe bar
                p.setColor(0x55FFFFFF);
                rf.set(w * 0.14f, h * 0.18f, w * 0.86f, h * 0.25f);
                c.drawRoundRect(rf, 1f * d, 1f * d, p);
                // Mini dots on bottom
                p.setColor(0xDDFFFFFF);
                float cy = h * 0.78f;
                float r = Math.max(1f * d, h * 0.055f);
                for (int i = 0; i < 4; i++) {
                    c.drawCircle(w * (0.50f + i * 0.11f), cy, r, p);
                }
            }
        };
        GradientDrawable gd = new GradientDrawable(
                GradientDrawable.Orientation.TL_BR,
                new int[]{pal[0], pal[1], pal[2]});
        gd.setCornerRadius(8f * d);
        gd.setStroke(Math.max(1, Math.round(0.9f * d)), 0x48FFFFFF);
        v.setBackground(gd);
        v.setMinimumWidth(Math.round(widthDp * d));
        v.setMinimumHeight(Math.round(heightDp * d));
        return v;
    }
}
