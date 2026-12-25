package com.vaultpass.app;

import android.animation.Animator;
import android.animation.AnimatorListenerAdapter;
import android.animation.ValueAnimator;
import android.content.Context;
import android.graphics.Bitmap;
import android.graphics.BitmapShader;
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
import android.view.MotionEvent;
import android.view.View;
import android.view.ViewConfiguration;
import android.view.animation.AccelerateInterpolator;
import android.view.animation.DecelerateInterpolator;
import android.view.animation.OvershootInterpolator;

import java.util.Locale;
import java.util.Random;

/**
 * Interactive photorealistic metallic & holographic Credit / Debit Card view featuring:
 *  - 6 bespoke offscreen-cached procedural textures (Titanium Carbon, Sapphire Wave,
 *    Emerald Silk, Crimson Diamond, Amethyst Prism, Solar Brushed Gold)
 *  - Micro-anodized grain noise, brushed streaks, chamfered metallic bevel rims
 *  - Holographic iridescent sheen sweep & touch-tilt light tracking
 *  - Smooth 3D Y-axis flip, EMV chip, NFC arcs, live network mark & CVV reveal
 * Respects reduced-motion settings automatically.
 */
public final class CardVisualView extends View {

    public static final int[][] PALETTES = {
            // {startColor, midColor, endColor, glowColor, rimAccent}
            {0xFF233044, 0xFF101826, 0xFF060911, 0x483B82F6, 0xFF60A5FA}, // 0 Titanium Carbon
            {0xFF2563EB, 0xFF1E3A8A, 0xFF0A163A, 0x5238BDF8, 0xFF93C5FD}, // 1 Sapphire Wave
            {0xFF059669, 0xFF065F46, 0xFF042624, 0x4C34D399, 0xFF6EE7B7}, // 2 Emerald Silk
            {0xFFBE123C, 0xFF831335, 0xFF2F0615, 0x4CFB7185, 0xFFFDA4AF}, // 3 Crimson Diamond
            {0xFF7C3AED, 0xFF4C1D95, 0xFF1B0C35, 0x52C084FC, 0xFFD8B4FE}, // 4 Amethyst Prism
            {0xFFD97706, 0xFF92400E, 0xFF2C1304, 0x54FCD34D, 0xFFFDE68A}, // 5 Solar Brushed Gold
    };

    public interface OnFlipListener {
        void onFlipped(boolean showingBack);
    }

    private final float dp;
    private final int touchSlop;
    private final Paint bgPaint = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final Paint glowPaint = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final Paint rimPaint = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final Paint innerShadowPaint = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final Paint linePaint = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final Paint chipPaint = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final Paint chipLinePaint = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final Paint textPaint = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final Paint monoPaint = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final Paint sheenPaint = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final Paint holoPaint = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final Paint texPaint = new Paint(Paint.ANTI_ALIAS_FLAG | Paint.FILTER_BITMAP_FLAG);
    private final RectF cardRect = new RectF();
    private final RectF tmpRect = new RectF();
    private final Path clipPath = new Path();

    private Bitmap texBitmap;
    private int cachedW = 0, cachedH = 0, cachedColor = -1;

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
    private float lightX = 0.84f;
    private float lightY = 0.16f;
    private float downX = 0f, downY = 0f;
    private long downTime = 0L;
    private boolean draggingTilt = false;
    private ValueAnimator flipAnim;
    private ValueAnimator sheenAnim;
    private ValueAnimator tiltResetAnim;
    private OnFlipListener flipListener;

    public CardVisualView(Context ctx) {
        super(ctx);
        this.dp = ctx.getResources().getDisplayMetrics().density;
        this.touchSlop = ViewConfiguration.get(ctx).getScaledTouchSlop();
        setCameraDistance(14000f * dp);
        rimPaint.setStyle(Paint.Style.STROKE);
        rimPaint.setStrokeWidth(1.3f * dp);
        innerShadowPaint.setStyle(Paint.Style.STROKE);
        innerShadowPaint.setStrokeWidth(2.2f * dp);
        innerShadowPaint.setColor(0x36000000);
        chipLinePaint.setStyle(Paint.Style.STROKE);
        chipLinePaint.setStrokeWidth(0.95f * dp);
        chipLinePaint.setColor(0xAA5B4616);
        linePaint.setStyle(Paint.Style.STROKE);
        linePaint.setStrokeCap(Paint.Cap.ROUND);
        textPaint.setTypeface(UiHelper.getFont(ctx, 700));
        monoPaint.setTypeface(Typeface.MONOSPACE);
        setClickable(true);
        setFocusable(true);
        setContentDescription(Lang.tr(ctx,
                "Credit card preview. Tap to flip.",
                "क्रेडिट कार्ड झलक। पलटने के लिए टैप करें।",
                "ક્રેડિટ કાર્ડ ઝલક. ફેરવવા માટે ટૅપ કરો."));
    }

    public static int[] paletteFor(int index) {
        return PALETTES[Math.floorMod(index, PALETTES.length)];
    }

    public static String textureName(Context ctx, int index) {
        switch (Math.floorMod(index, PALETTES.length)) {
            case 0: return Lang.tr(ctx, "Titanium Carbon", "टाइटेनियम कार्बन", "ટાઇટેનિયમ કાર્બન");
            case 1: return Lang.tr(ctx, "Sapphire Wave", "सफ़ायर वेव", "સફાયર વેવ");
            case 2: return Lang.tr(ctx, "Emerald Silk", "एमरल्ड सिल्क", "એમરલ્ડ સિલ્ક");
            case 3: return Lang.tr(ctx, "Crimson Diamond", "क्रिमसन डायमंड", "ક્રિમસન ડાયમંડ");
            case 4: return Lang.tr(ctx, "Amethyst Prism", "एमेथिस्ट प्रिज़्म", "એમેથિસ્ટ પ્રિઝમ");
            default: return Lang.tr(ctx, "Solar Brushed Gold", "सोलर ब्रश्ड गोल्ड", "સોલર બ્રશ્ડ ગોલ્ડ");
        }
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
        int nextColor = Math.floorMod(entry.cardColorIndex, PALETTES.length);
        if (nextColor != this.colorIndex) {
            this.colorIndex = nextColor;
            this.cachedColor = -1;
        }
        this.expired = entry.isCardExpired();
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
        int nextColor = Math.floorMod(colorIndex, PALETTES.length);
        if (nextColor != this.colorIndex) {
            this.colorIndex = nextColor;
            this.cachedColor = -1;
        }
        VaultEntry tmp = new VaultEntry();
        tmp.itemType = VaultEntry.TYPE_CARD;
        tmp.cardExpiry = this.expiry;
        this.expired = tmp.isCardExpired();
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
            setRotationX(0f);
            invalidate();
            if (flipListener != null) flipListener.onFlipped(showingBack);
            return;
        }
        flip();
    }

    public void flip() {
        if (flipping) return;
        final boolean targetBack = !showingBack;
        if (tiltResetAnim != null) tiltResetAnim.cancel();
        setRotationX(0f);
        if (!AnimHelper.motionEnabled(getContext()) || getWidth() <= 0) {
            showingBack = targetBack;
            setRotationY(0f);
            invalidate();
            if (flipListener != null) flipListener.onFlipped(showingBack);
            return;
        }
        flipping = true;
        if (flipAnim != null) flipAnim.cancel();
        final ValueAnimator first = ValueAnimator.ofFloat(getRotationY(), 90f);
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
                second.setDuration(240);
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
        sheenAnim.setDuration(680);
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
    public boolean onTouchEvent(MotionEvent ev) {
        if (!isEnabled()) return false;
        int w = getWidth(), h = getHeight();
        boolean motion = AnimHelper.motionEnabled(getContext());
        switch (ev.getActionMasked()) {
            case MotionEvent.ACTION_DOWN:
                downX = ev.getX();
                downY = ev.getY();
                downTime = ev.getEventTime();
                draggingTilt = false;
                if (tiltResetAnim != null) tiltResetAnim.cancel();
                if (motion && !flipping && w > 0 && h > 0) {
                    applyTiltFromPoint(ev.getX(), ev.getY(), w, h);
                }
                return true;
            case MotionEvent.ACTION_MOVE:
                float dx = ev.getX() - downX;
                float dy = ev.getY() - downY;
                if (Math.hypot(dx, dy) > touchSlop) {
                    draggingTilt = true;
                    if (getParent() != null) getParent().requestDisallowInterceptTouchEvent(true);
                }
                if (motion && !flipping && w > 0 && h > 0) {
                    applyTiltFromPoint(ev.getX(), ev.getY(), w, h);
                }
                return true;
            case MotionEvent.ACTION_UP:
                if (getParent() != null) getParent().requestDisallowInterceptTouchEvent(false);
                boolean isTap = !draggingTilt && (ev.getEventTime() - downTime) < 350L;
                resetTiltSpring();
                if (isTap && interactiveFlip) {
                    performHapticFeedback(HapticFeedbackConstants.CLOCK_TICK);
                    performClick();
                    flip();
                }
                return true;
            case MotionEvent.ACTION_CANCEL:
                if (getParent() != null) getParent().requestDisallowInterceptTouchEvent(false);
                resetTiltSpring();
                return true;
            default:
                return super.onTouchEvent(ev);
        }
    }

    @Override
    public boolean performClick() {
        return super.performClick();
    }

    private void applyTiltFromPoint(float x, float y, int w, int h) {
        float nx = Math.max(-1f, Math.min(1f, (x / w) * 2f - 1f));
        float ny = Math.max(-1f, Math.min(1f, (y / h) * 2f - 1f));
        setRotationY(nx * 5.8f);
        setRotationX(-ny * 5.0f);
        lightX = Math.max(0.05f, Math.min(0.95f, x / w));
        lightY = Math.max(0.05f, Math.min(0.95f, y / h));
        invalidate();
    }

    private void resetTiltSpring() {
        if (!AnimHelper.motionEnabled(getContext()) || flipping) {
            lightX = 0.84f;
            lightY = 0.16f;
            if (!flipping) { setRotationX(0f); setRotationY(0f); }
            invalidate();
            return;
        }
        final float srX = getRotationX();
        final float srY = getRotationY();
        final float slX = lightX;
        final float slY = lightY;
        if (tiltResetAnim != null) tiltResetAnim.cancel();
        tiltResetAnim = ValueAnimator.ofFloat(0f, 1f);
        tiltResetAnim.setDuration(360);
        tiltResetAnim.setInterpolator(new OvershootInterpolator(1.2f));
        tiltResetAnim.addUpdateListener(a -> {
            if (flipping) return;
            float f = (Float) a.getAnimatedValue();
            setRotationX(srX * (1f - f));
            setRotationY(srY * (1f - f));
            lightX = slX + (0.84f - slX) * Math.min(1f, Math.max(0f, f));
            lightY = slY + (0.16f - slY) * Math.min(1f, Math.max(0f, f));
            invalidate();
        });
        tiltResetAnim.start();
    }

    @Override
    protected void onDetachedFromWindow() {
        if (flipAnim != null) { flipAnim.cancel(); flipAnim = null; }
        if (sheenAnim != null) { sheenAnim.cancel(); sheenAnim = null; }
        if (tiltResetAnim != null) { tiltResetAnim.cancel(); tiltResetAnim = null; }
        flipping = false;
        recycleTexture();
        super.onDetachedFromWindow();
    }

    private void recycleTexture() {
        if (texBitmap != null) {
            texBitmap.recycle();
            texBitmap = null;
        }
        cachedW = 0;
        cachedH = 0;
        cachedColor = -1;
    }

    @Override
    protected void onMeasure(int widthMeasureSpec, int heightMeasureSpec) {
        int w = MeasureSpec.getSize(widthMeasureSpec);
        if (w <= 0) w = Math.round(320f * dp);
        int maxH = Math.round(w / 1.586f);
        int h = Math.max(Math.round(172f * dp), maxH);
        setMeasuredDimension(w, h);
    }

    private void ensureShadersAndTexture(int w, int h) {
        if (w == cachedW && h == cachedH && cachedColor == colorIndex && texBitmap != null) return;
        if (texBitmap != null) { texBitmap.recycle(); texBitmap = null; }
        cachedW = w;
        cachedH = h;
        cachedColor = colorIndex;
        int[] p = paletteFor(colorIndex);
        bgPaint.setShader(new LinearGradient(0, 0, w, h,
                new int[]{p[0], p[1], p[2]},
                new float[]{0f, 0.52f, 1f},
                Shader.TileMode.CLAMP));
        rimPaint.setShader(new LinearGradient(0, 0, w, h,
                new int[]{0x99FFFFFF, 0x22FFFFFF, 0x55FFFFFF},
                new float[]{0f, 0.48f, 1f},
                Shader.TileMode.CLAMP));
        texBitmap = buildTextureBitmap(w, h, colorIndex, dp);
    }

    /** Generates a crisp deterministic offscreen metallic texture bitmap for each finish. */
    private static Bitmap buildTextureBitmap(int w, int h, int index, float dp) {
        try {
            // Render at crisp resolution (capped gently on ultra-high-density displays)
            int bw = Math.max(1, Math.min(w, 960));
            int bh = Math.max(1, Math.min(h, Math.round(bw * (h / (float) w))));
            Bitmap bmp = Bitmap.createBitmap(bw, bh, Bitmap.Config.ARGB_8888);
            Canvas c = new Canvas(bmp);
            float s = bw / (float) w;
            float sd = dp * s;
            Paint p = new Paint(Paint.ANTI_ALIAS_FLAG);
            Random rng = new Random(1009L + index * 97L);

            switch (index) {
                case 0: // Titanium Carbon: 2x2 twill carbon weave + CNC horizontal brushed grain
                    drawCarbonWeave(c, bw, bh, Math.max(4, Math.round(8f * sd)), p);
                    drawBrushedMetal(c, bw, bh, rng, 0.045f, false, p);
                    break;
                case 1: // Sapphire Wave: luxury banknote guilloche sine waves + micro starlight
                    drawGuillocheWaves(c, bw, bh, sd, 0x24BAE6FD, 0x16FFFFFF, p);
                    drawBrushedMetal(c, bw, bh, rng, 0.03f, false, p);
                    drawMicroFlecks(c, bw, bh, rng, 70, 0x44E0F2FE, sd, p);
                    break;
                case 2: // Emerald Silk: flowing topographic contour silk ribbons + diagonal satin
                    drawTopographicContours(c, bw, bh, sd, 0x246EE7B7, 0x12FFFFFF, p);
                    drawBrushedMetal(c, bw, bh, rng, 0.035f, true, p);
                    break;
                case 3: // Crimson Diamond: watch-bezel diamond-cut guilloche cross-lattice + brushed metal
                    drawDiamondLattice(c, bw, bh, 15f * sd, 0x1CFFE4E6, 0x14000000, sd, p);
                    drawBrushedMetal(c, bw, bh, rng, 0.035f, false, p);
                    break;
                case 4: // Amethyst Prism: frosted crystal shards + concentric orbital hairline arcs
                    drawCrystalFacets(c, bw, bh, rng, 0x16F5D0FE, 0x120F0722, p);
                    drawOrbitalArcs(c, bw, bh, sd, 0x1EFFFFFF, p);
                    break;
                default: // Solar Brushed Gold: sunray radial brushed metal + champagne flakes
                    drawSunrayBrushed(c, bw, bh, rng, sd, p);
                    drawBrushedMetal(c, bw, bh, rng, 0.035f, false, p);
                    drawMicroFlecks(c, bw, bh, rng, 95, 0x4CFEF3C7, sd, p);
                    break;
            }

            // Universal tactile anodized micro-noise grain (subtle frosted luxury finish)
            drawAnodizedGrain(c, bw, bh, rng, sd, p);
            return bmp;
        } catch (OutOfMemoryError ignored) {
            return null;
        }
    }

    private static void drawCarbonWeave(Canvas c, int w, int h, int cell, Paint p) {
        int tileSz = cell * 2;
        Bitmap tile = Bitmap.createBitmap(tileSz, tileSz, Bitmap.Config.ARGB_8888);
        Canvas tc = new Canvas(tile);
        Paint tp = new Paint(Paint.ANTI_ALIAS_FLAG);
        // Subtle 2x2 diagonal twill weave cells
        tp.setShader(new LinearGradient(0, 0, cell, cell,
                new int[]{0x1DFFFFFF, 0x05FFFFFF, 0x16000000}, null, Shader.TileMode.CLAMP));
        tc.drawRect(0, 0, cell, cell, tp);
        tc.drawRect(cell, cell, tileSz, tileSz, tp);
        tp.setShader(new LinearGradient(cell, 0, 0, cell,
                new int[]{0x18000000, 0x06FFFFFF, 0x18FFFFFF}, null, Shader.TileMode.CLAMP));
        tc.drawRect(cell, 0, tileSz, cell, tp);
        tc.drawRect(0, cell, cell, tileSz, tp);
        tp.setShader(null);
        tp.setColor(0x14000000);
        tc.drawLine(0, cell - 0.5f, tileSz, cell - 0.5f, tp);
        tc.drawLine(cell - 0.5f, 0, cell - 0.5f, tileSz, tp);
        p.setShader(new BitmapShader(tile, Shader.TileMode.REPEAT, Shader.TileMode.REPEAT));
        c.drawRect(0, 0, w, h, p);
        p.setShader(null);
        tile.recycle();
    }

    private static void drawBrushedMetal(Canvas c, int w, int h, Random rng, float strength, boolean diag, Paint p) {
        p.setShader(null);
        p.setStyle(Paint.Style.STROKE);
        int lines = diag ? Math.min(220, w / 3) : Math.min(180, h);
        for (int i = 0; i < lines; i++) {
            boolean bright = rng.nextBoolean();
            int alpha = Math.round((rng.nextFloat() * strength) * 255f);
            p.setColor(Color.argb(alpha, bright ? 255 : 0, bright ? 255 : 0, bright ? 255 : 0));
            p.setStrokeWidth(0.7f + rng.nextFloat() * 0.9f);
            if (diag) {
                float x = rng.nextFloat() * (w + h) - h * 0.5f;
                c.drawLine(x, 0, x + h * 0.55f, h, p);
            } else {
                float y = rng.nextFloat() * h;
                c.drawLine(0, y, w, y + (rng.nextFloat() - 0.5f) * 2f, p);
            }
        }
        p.setStyle(Paint.Style.FILL);
    }

    private static void drawGuillocheWaves(Canvas c, int w, int h, float sd, int col1, int col2, Paint p) {
        p.setShader(null);
        p.setStyle(Paint.Style.STROKE);
        Path path = new Path();
        for (int k = 0; k < 18; k++) {
            path.reset();
            float amp = (14f + k * 2.2f) * sd;
            float baseY = h * 0.12f + k * (h * 0.052f);
            float phase = k * 0.28f;
            float freq = (float) (Math.PI * 2.2 / w);
            for (int x = 0; x <= w; x += Math.max(6, w / 48)) {
                float y = baseY + (float) Math.sin(x * freq + phase) * amp * (0.4f + 0.6f * (x / (float) w));
                if (x == 0) path.moveTo(x, y);
                else path.lineTo(x, y);
            }
            p.setStrokeWidth((k % 3 == 0 ? 1.15f : 0.65f) * sd);
            p.setColor(k % 2 == 0 ? col1 : col2);
            c.drawPath(path, p);
        }
        p.setStyle(Paint.Style.FILL);
    }

    private static void drawTopographicContours(Canvas c, int w, int h, float sd, int col1, int col2, Paint p) {
        p.setShader(null);
        p.setStyle(Paint.Style.STROKE);
        float cx = w * 0.88f, cy = h * 0.22f;
        for (int i = 1; i <= 14; i++) {
            float rx = w * (0.09f + i * 0.075f);
            float ry = h * (0.14f + i * 0.095f);
            c.save();
            c.rotate(-14f + i * 1.4f, cx, cy);
            p.setStrokeWidth((i % 3 == 0 ? 1.25f : 0.7f) * sd);
            p.setColor(i % 2 == 0 ? col1 : col2);
            c.drawOval(cx - rx, cy - ry, cx + rx, cy + ry, p);
            c.restore();
        }
        float cx2 = w * 0.12f, cy2 = h * 0.92f;
        for (int i = 1; i <= 8; i++) {
            float rx = w * (0.08f + i * 0.06f);
            float ry = h * (0.11f + i * 0.085f);
            p.setStrokeWidth(0.75f * sd);
            p.setColor(i % 2 == 0 ? col2 : col1);
            c.drawOval(cx2 - rx, cy2 - ry, cx2 + rx, cy2 + ry, p);
        }
        p.setStyle(Paint.Style.FILL);
    }

    private static void drawDiamondLattice(Canvas c, int w, int h, float step, int hiCol, int loCol, float sd, Paint p) {
        p.setShader(null);
        p.setStyle(Paint.Style.STROKE);
        float st = Math.max(8f, step);
        float slant = h * 0.72f;
        p.setStrokeWidth(0.8f * sd);
        for (float x = -slant; x < w + slant; x += st) {
            p.setColor(hiCol);
            c.drawLine(x, 0, x + slant, h, p);
            c.drawLine(x + slant, 0, x, h, p);
            p.setColor(loCol);
            c.drawLine(x + 1.2f * sd, 0, x + slant + 1.2f * sd, h, p);
            c.drawLine(x + slant + 1.2f * sd, 0, x + 1.2f * sd, h, p);
        }
        p.setStyle(Paint.Style.FILL);
    }

    private static void drawCrystalFacets(Canvas c, int w, int h, Random rng, int lightCol, int darkCol, Paint p) {
        p.setShader(null);
        p.setStyle(Paint.Style.FILL);
        Path tri = new Path();
        for (int i = 0; i < 16; i++) {
            tri.reset();
            float x1 = rng.nextFloat() * w * 1.1f - w * 0.05f;
            float y1 = rng.nextFloat() * h * 1.1f - h * 0.05f;
            float r = (0.18f + rng.nextFloat() * 0.34f) * w;
            float a1 = rng.nextFloat() * 6.28f;
            float a2 = a1 + 0.7f + rng.nextFloat() * 1.2f;
            tri.moveTo(x1, y1);
            tri.lineTo(x1 + (float) Math.cos(a1) * r, y1 + (float) Math.sin(a1) * r);
            tri.lineTo(x1 + (float) Math.cos(a2) * r, y1 + (float) Math.sin(a2) * r);
            tri.close();
            p.setColor(i % 2 == 0 ? lightCol : darkCol);
            c.drawPath(tri, p);
        }
    }

    private static void drawOrbitalArcs(Canvas c, int w, int h, float sd, int col, Paint p) {
        p.setShader(null);
        p.setStyle(Paint.Style.STROKE);
        p.setColor(col);
        float cx = w * 0.85f, cy = h * 0.5f;
        for (int i = 1; i <= 7; i++) {
            float rad = (0.14f + i * 0.13f) * w;
            p.setStrokeWidth((i % 2 == 0 ? 1.0f : 0.55f) * sd);
            c.drawCircle(cx, cy, rad, p);
        }
        p.setStyle(Paint.Style.FILL);
    }

    private static void drawSunrayBrushed(Canvas c, int w, int h, Random rng, float sd, Paint p) {
        p.setShader(null);
        p.setStyle(Paint.Style.FILL);
        float ox = w * 0.24f, oy = h * 0.48f;
        float r = (float) Math.hypot(w, h);
        Path ray = new Path();
        for (int i = 0; i < 42; i++) {
            float deg = (i / 42f) * 360f + rng.nextFloat() * 2f;
            float sweep = 2.0f + rng.nextFloat() * 3.8f;
            ray.reset();
            ray.moveTo(ox, oy);
            double a1 = Math.toRadians(deg);
            double a2 = Math.toRadians(deg + sweep);
            ray.lineTo(ox + (float) Math.cos(a1) * r, oy + (float) Math.sin(a1) * r);
            ray.lineTo(ox + (float) Math.cos(a2) * r, oy + (float) Math.sin(a2) * r);
            ray.close();
            int alpha = Math.round((0.025f + rng.nextFloat() * 0.055f) * 255f);
            p.setColor(i % 2 == 0 ? Color.argb(alpha, 255, 240, 190) : Color.argb(alpha / 2, 0, 0, 0));
            c.drawPath(ray, p);
        }
        // Subtle metallic halo around chip origin
        p.setShader(new RadialGradient(ox, oy, 110f * sd,
                0x28FFFBEB, Color.TRANSPARENT, Shader.TileMode.CLAMP));
        c.drawCircle(ox, oy, 110f * sd, p);
        p.setShader(null);
    }

    private static void drawMicroFlecks(Canvas c, int w, int h, Random rng, int count, int col, float sd, Paint p) {
        p.setShader(null);
        p.setStyle(Paint.Style.FILL);
        p.setColor(col);
        for (int i = 0; i < count; i++) {
            float x = rng.nextFloat() * w;
            float y = rng.nextFloat() * h;
            float rad = (0.4f + rng.nextFloat() * 0.9f) * sd;
            c.drawCircle(x, y, rad, p);
        }
    }

    private static void drawAnodizedGrain(Canvas c, int w, int h, Random rng, float sd, Paint p) {
        p.setShader(null);
        p.setStyle(Paint.Style.FILL);
        int dots = Math.min(2400, (w * h) / 140);
        for (int i = 0; i < dots; i++) {
            float x = rng.nextFloat() * w;
            float y = rng.nextFloat() * h;
            int a = 5 + rng.nextInt(15);
            p.setColor(rng.nextBoolean() ? Color.argb(a, 255, 255, 255) : Color.argb(a, 0, 0, 0));
            c.drawRect(x, y, x + Math.max(1f, 0.85f * sd), y + Math.max(1f, 0.85f * sd), p);
        }
    }

    @Override
    protected void onDraw(Canvas c) {
        int w = getWidth();
        int h = getHeight();
        if (w <= 0 || h <= 0) return;

        ensureShadersAndTexture(w, h);
        int[] pal = paletteFor(colorIndex);
        float pad = 2f * dp;
        float r = 20f * dp;
        cardRect.set(pad, pad, w - pad, h - pad);

        clipPath.reset();
        clipPath.addRoundRect(cardRect, r, r, Path.Direction.CW);
        c.save();
        c.clipPath(clipPath);

        // 1. Metallic base gradient
        c.drawRect(cardRect, bgPaint);

        // 2. Bespoke offscreen-cached luxury texture (Carbon / Wave / Silk / Diamond / Prism / Gold)
        if (texBitmap != null && !texBitmap.isRecycled()) {
            c.drawBitmap(texBitmap, null, cardRect, texPaint);
        }

        // 3. Dynamic touch-tracked specular caustic glow
        glowPaint.setShader(new RadialGradient(w * lightX, h * lightY, w * 0.78f,
                pal[3], Color.TRANSPARENT, Shader.TileMode.CLAMP));
        c.drawRect(cardRect, glowPaint);

        // 4. Subtle top glossy specular reflection wash
        sheenPaint.setShader(new LinearGradient(0, 0, 0, h * 0.42f,
                0x24FFFFFF, Color.TRANSPARENT, Shader.TileMode.CLAMP));
        c.drawRect(cardRect, sheenPaint);

        // 5. Soft permanent holographic prism ribbon angled smoothly with lightX
        float hx = w * (0.25f + lightX * 0.55f);
        holoPaint.setShader(new LinearGradient(hx - w * 0.36f, 0, hx + w * 0.36f, h,
                new int[]{Color.TRANSPARENT, 0x1638BDF8, 0x18F472B6, 0x16FBBF24, Color.TRANSPARENT},
                new float[]{0f, 0.3f, 0.52f, 0.72f, 1f}, Shader.TileMode.CLAMP));
        c.drawRect(cardRect, holoPaint);

        if (showingBack) {
            drawBack(c, w, h);
        } else {
            drawFront(c, w, h);
        }

        // 6. Animated holographic sheen sweep on flip / reveal / finish change
        if (sheenProgress >= -0.3f && sheenProgress <= 1.3f) {
            float sx = sheenProgress * w;
            float sw = w * 0.36f;
            sheenPaint.setShader(new LinearGradient(sx - sw, 0, sx + sw, h * 0.72f,
                    new int[]{Color.TRANSPARENT, 0x2638BDF8, 0x48FFFFFF, 0x24F472B6, Color.TRANSPARENT},
                    new float[]{0f, 0.32f, 0.5f, 0.68f, 1f}, Shader.TileMode.CLAMP));
            c.drawRect(cardRect, sheenPaint);
        }

        // 7. Inner recessed chamfer edge shadow
        c.drawRoundRect(cardRect, r, r, innerShadowPaint);
        c.restore();

        // 8. Crisp specular bevel rim
        c.drawRoundRect(cardRect, r, r, rimPaint);
    }

    private void drawFront(Canvas c, int w, int h) {
        float px = 20f * dp;
        String brand = VaultEntry.detectCardBrand(number);
        String kindLabel = VaultEntry.CARD_DEBIT.equalsIgnoreCase(cardKind)
                ? Lang.tr(getContext(), "DEBIT", "डेबिट", "ડેબિટ")
                : Lang.tr(getContext(), "CREDIT", "क्रेडिट", "ક્રેડિટ");

        // Bank Name (placeholder when empty) + Credit/Debit badge on top left
        String topTitle = title.trim().isEmpty()
                ? Lang.tr(getContext(), "BANK NAME", "बैंक नाम", "બેંક નામ")
                : title.trim();
        textPaint.setColor(title.trim().isEmpty() ? 0xA8FFFFFF : 0xF8FFFFFF);
        textPaint.setTextSize(15.5f * dp);
        textPaint.setTypeface(UiHelper.getFont(getContext(), 700));
        textPaint.setLetterSpacing(title.trim().isEmpty() ? 0.08f : -0.01f);
        float maxTitleW = w - px * 2 - 118f * dp;
        c.drawText(ellipsize(topTitle, textPaint, maxTitleW), px, 32f * dp, textPaint);

        // Kind micro pill
        textPaint.setTextSize(9.5f * dp);
        textPaint.setLetterSpacing(0.1f);
        float tw = textPaint.measureText(kindLabel);
        tmpRect.set(px, 39f * dp, px + tw + 12f * dp, 55f * dp);
        chipPaint.setShader(null);
        chipPaint.setColor(0x32FFFFFF);
        c.drawRoundRect(tmpRect, 7f * dp, 7f * dp, chipPaint);
        textPaint.setColor(0xEEFFFFFF);
        c.drawText(kindLabel, px + 6f * dp, 50.5f * dp, textPaint);

        // Top right: Network mark
        drawNetworkMark(c, brand, w - px, 34f * dp);

        // EMV Metallic Gold/Champagne Chip + NFC contactless arcs
        float chipW = 42f * dp;
        float chipH = 31f * dp;
        float chipX = px;
        float chipY = h * 0.36f;
        // Subtle chip drop shadow for embossed realism
        chipPaint.setShader(null);
        chipPaint.setColor(0x55000000);
        tmpRect.set(chipX, chipY + 1.4f * dp, chipX + chipW, chipY + chipH + 1.4f * dp);
        c.drawRoundRect(tmpRect, 6f * dp, 6f * dp, chipPaint);

        tmpRect.set(chipX, chipY, chipX + chipW, chipY + chipH);
        chipPaint.setShader(new LinearGradient(chipX, chipY, chipX + chipW, chipY + chipH,
                new int[]{0xFFFFF3C4, 0xFFE2B854, 0xFF9F711A},
                new float[]{0f, 0.52f, 1f}, Shader.TileMode.CLAMP));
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
        linePaint.setColor(0xA8FFFFFF);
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
        float numSize = dispNum.length() > 24 ? 15f * dp : 18.5f * dp;
        monoPaint.setTextSize(numSize);
        monoPaint.setLetterSpacing(0.06f);
        float numY = h * 0.68f;
        float measured = monoPaint.measureText(dispNum);
        float availNumW = w - px * 2;
        if (measured > availNumW && measured > 0) {
            monoPaint.setTextSize(numSize * (availNumW / measured) * 0.96f);
        }
        monoPaint.setColor(0xD8000000);
        c.drawText(dispNum, px, numY + 1.4f * dp, monoPaint);
        monoPaint.setColor(0xFFFFFFFF);
        c.drawText(dispNum, px, numY, monoPaint);

        // Bottom row: Cardholder Name + Expiry
        float capY = h - 35f * dp;
        float valY = h - 18f * dp;
        textPaint.setTypeface(UiHelper.getFont(getContext(), 500));
        textPaint.setTextSize(9f * dp);
        textPaint.setLetterSpacing(0.11f);
        textPaint.setColor(0xA6FFFFFF);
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
        textPaint.setColor(0x88000000);
        String ellHolder = ellipsize(holderStr, textPaint, w - px * 2 - 84f * dp);
        c.drawText(ellHolder, px, valY + 1f * dp, textPaint);
        textPaint.setColor(0xF8FFFFFF);
        c.drawText(ellHolder, px, valY, textPaint);

        String expStr = expiry.trim().isEmpty() ? "MM/YY" : expiry.trim();
        monoPaint.setTextSize(13.5f * dp);
        monoPaint.setLetterSpacing(0.06f);
        float ew = monoPaint.measureText(expStr);
        monoPaint.setColor(0x88000000);
        c.drawText(expStr, w - px - ew, valY + 1f * dp, monoPaint);
        monoPaint.setColor(expired ? 0xFFFCA5A5 : 0xF8FFFFFF);
        c.drawText(expStr, w - px - ew, valY, monoPaint);
    }

    private void drawBack(Canvas c, int w, int h) {
        float px = 20f * dp;
        // Glossy metallic magnetic stripe
        chipPaint.setShader(new LinearGradient(0, 22f * dp, 0, 62f * dp,
                new int[]{0xF2151B28, 0xFA05070C, 0xEB0E1420},
                new float[]{0f, 0.5f, 1f}, Shader.TileMode.CLAMP));
        c.drawRect(0, 22f * dp, w, 62f * dp, chipPaint);
        chipPaint.setShader(null);

        // Signature strip + CVV box
        float stripTop = 78f * dp;
        float stripBot = 114f * dp;
        float stripRight = w - px;
        float cvvBoxW = 68f * dp;
        tmpRect.set(px, stripTop, stripRight - cvvBoxW - 6f * dp, stripBot);
        chipPaint.setColor(0xE8E5E7EB);
        c.drawRoundRect(tmpRect, 5f * dp, 5f * dp, chipPaint);

        // Signature security hatch lines
        linePaint.setColor(0x2C64748B);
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
        String cleanCvv = VaultEntry.digitsOnly(cvv);
        String cvvDisp;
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
        textPaint.setColor(0xB8FFFFFF);
        float capW = textPaint.measureText("CVV / CVC");
        c.drawText("CVV / CVC", tmpRect.centerX() - capW * 0.5f, stripTop - 5f * dp, textPaint);

        // Holographic silver security foil seal on back bottom-left
        float foilX = px + 18f * dp;
        float foilY = h - 30f * dp;
        chipPaint.setShader(new LinearGradient(foilX - 18f * dp, foilY - 11f * dp,
                foilX + 18f * dp, foilY + 11f * dp,
                new int[]{0xAACBEAFE, 0xBBF8FAFC, 0xAABCE3C5, 0xAAFCE7F3},
                new float[]{0f, 0.35f, 0.7f, 1f}, Shader.TileMode.CLAMP));
        tmpRect.set(foilX - 18f * dp, foilY - 10f * dp, foilX + 18f * dp, foilY + 10f * dp);
        c.drawRoundRect(tmpRect, 10f * dp, 10f * dp, chipPaint);
        chipPaint.setShader(null);

        // Footer E2EE watermark & brand
        textPaint.setTextSize(9.5f * dp);
        textPaint.setLetterSpacing(0.08f);
        textPaint.setColor(0xA6FFFFFF);
        c.drawText("E2EE v" + VaultSession.getActiveFormatVersion() + " · " +
                Lang.tr(getContext(), "OFFLINE VAULT", "ऑफ़लाइन वॉल्ट", "ઓફલાઇન વૉલ્ટ"),
                foilX + 26f * dp, h - 26f * dp, textPaint);
        drawNetworkMark(c, VaultEntry.detectCardBrand(number), w - px, h - 22f * dp);
    }

    private void drawNetworkMark(Canvas c, String brand, float rightX, float baselineY) {
        if ("MASTERCARD".equals(brand)) {
            float cy = baselineY - 7f * dp;
            float rad = 11f * dp;
            chipPaint.setShader(null);
            chipPaint.setColor(0xE8EB001B);
            c.drawCircle(rightX - rad - 13f * dp, cy, rad, chipPaint);
            chipPaint.setColor(0xDCFB923C);
            c.drawCircle(rightX - rad, cy, rad, chipPaint);
            return;
        }
        String label = "CARD".equals(brand) ? "" : brand;
        if (label.isEmpty()) {
            // Subtle dedicated network logo placeholder slot until brand is detected
            String ph = Lang.tr(getContext(), "NETWORK", "नेटवर्क", "નેટવર્ક");
            textPaint.setTypeface(UiHelper.getFont(getContext(), 700));
            textPaint.setTextSize(8.5f * dp);
            textPaint.setLetterSpacing(0.1f);
            float lw = textPaint.measureText(ph);
            tmpRect.set(rightX - lw - 14f * dp, baselineY - 17f * dp, rightX, baselineY + 3f * dp);
            chipPaint.setShader(null);
            chipPaint.setColor(0x1FFFFFFF);
            c.drawRoundRect(tmpRect, 6f * dp, 6f * dp, chipPaint);
            linePaint.setColor(0x4DFFFFFF);
            linePaint.setStrokeWidth(0.9f * dp);
            c.drawRoundRect(tmpRect, 6f * dp, 6f * dp, linePaint);
            textPaint.setColor(0xA8FFFFFF);
            c.drawText(ph, tmpRect.left + 7f * dp, baselineY - 4f * dp, textPaint);
            return;
        }
        if ("AMEX".equals(brand)) {
            textPaint.setTypeface(UiHelper.getFont(getContext(), 700));
            textPaint.setTextSize(11f * dp);
            textPaint.setLetterSpacing(0.06f);
            float lw = textPaint.measureText(label);
            tmpRect.set(rightX - lw - 14f * dp, baselineY - 17f * dp, rightX, baselineY + 3f * dp);
            chipPaint.setShader(null);
            chipPaint.setColor(0x4AFFFFFF);
            c.drawRoundRect(tmpRect, 4f * dp, 4f * dp, chipPaint);
            textPaint.setColor(0xFFFFFFFF);
            c.drawText(label, tmpRect.left + 7f * dp, baselineY - 3f * dp, textPaint);
            return;
        }
        textPaint.setTypeface(Typeface.create(Typeface.SANS_SERIF,
                "VISA".equals(brand) ? Typeface.BOLD_ITALIC : Typeface.BOLD));
        textPaint.setTextSize("VISA".equals(brand) ? 19f * dp : 13.5f * dp);
        textPaint.setLetterSpacing("VISA".equals(brand) ? 0.04f : 0.08f);
        textPaint.setColor("RUPAY".equals(brand) ? 0xFFFDE68A : 0xF8FFFFFF);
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

    /** Compact rounded textured metallic mini-card thumbnail for Vault Home & Pinned rows. */
    public static View createWalletTile(Context ctx, VaultEntry entry) {
        final int idx = entry == null ? 0 : Math.floorMod(entry.cardColorIndex, PALETTES.length);
        final int[] pal = paletteFor(idx);
        final float d = ctx.getResources().getDisplayMetrics().density;
        final String bank = entry == null ? "CARD" : entry.displayTitle();
        final String kind = (entry != null && entry.isDebitCard())
                ? Lang.tr(ctx, "DEBIT", "डेबिट", "ડેબિટ")
                : Lang.tr(ctx, "CREDIT", "क्रेडिट", "ક્રેડિટ");
        final String brand = entry == null ? "CARD" : entry.cardBrand();
        final String last4 = entry == null ? "••••" : ("•••• " + entry.cardLast4());
        final boolean exp = entry != null && entry.isCardExpired();

        View v = new View(ctx) {
            private final Paint p = new Paint(Paint.ANTI_ALIAS_FLAG);
            private final Paint tp = new Paint(Paint.ANTI_ALIAS_FLAG);
            private final Paint mp = new Paint(Paint.ANTI_ALIAS_FLAG);
            private final RectF rf = new RectF();
            private final Path clip = new Path();
            @Override protected void onDraw(Canvas c) {
                int w = getWidth(), h = getHeight();
                if (w <= 0 || h <= 0) return;
                clip.reset();
                clip.addRoundRect(0, 0, w, h, 16f * d, 16f * d, Path.Direction.CW);
                c.save();
                c.clipPath(clip);
                // Signature metallic texture pattern
                p.setStyle(Paint.Style.STROKE);
                p.setStrokeWidth(0.9f * d);
                if (idx == 0 || idx == 3) {
                    p.setColor(0x22FFFFFF);
                    for (float x = -h; x < w + h; x += 10f * d) {
                        c.drawLine(x, 0, x + h * 0.65f, h, p);
                        if (idx == 3) c.drawLine(x + h * 0.65f, 0, x, h, p);
                    }
                } else if (idx == 1 || idx == 2) {
                    p.setColor(0x28FFFFFF);
                    for (int k = 1; k <= 5; k++) {
                        c.drawCircle(w * 0.92f, h * 0.16f, w * (0.16f + k * 0.14f), p);
                    }
                } else if (idx == 4) {
                    p.setStyle(Paint.Style.FILL);
                    p.setColor(0x22FFFFFF);
                    Path tri = new Path();
                    tri.moveTo(w * 0.44f, 0);
                    tri.lineTo(w, 0);
                    tri.lineTo(w * 0.68f, h);
                    tri.close();
                    c.drawPath(tri, p);
                } else {
                    p.setColor(0x24FFFBEB);
                    for (float x = 0; x < w; x += 14f * d) {
                        c.drawLine(w * 0.2f, h * 0.52f, x, 0, p);
                        c.drawLine(w * 0.2f, h * 0.52f, x, h, p);
                    }
                }
                // Soft top specular sheen
                p.setStyle(Paint.Style.FILL);
                p.setShader(new LinearGradient(0, 0, 0, h * 0.45f,
                        0x26FFFFFF, Color.TRANSPARENT, Shader.TileMode.CLAMP));
                c.drawRect(0, 0, w, h, p);
                p.setShader(null);

                float px = 12f * d;
                // Bank/Card Title + Brand
                tp.setTypeface(UiHelper.getFont(ctx, 700));
                tp.setTextSize(11.5f * d);
                tp.setColor(0xF8FFFFFF);
                c.drawText(ellipsize(bank, tp, w - px * 2 - 48f * d), px, 22f * d, tp);

                if (!"CARD".equals(brand)) {
                    tp.setTextSize(9f * d);
                    tp.setColor("RUPAY".equals(brand) ? 0xFFFDE68A : 0xDDFFFFFF);
                    String brShort = "MASTERCARD".equals(brand) ? "MC" : brand;
                    float bw = tp.measureText(brShort);
                    c.drawText(brShort, w - px - bw, 21f * d, tp);
                }

                // Gold chip
                p.setShader(new LinearGradient(px, 34f * d, px + 26f * d, 53f * d,
                        new int[]{0xFFFFF3C4, 0xFFE2B854, 0xFF9F711A}, null, Shader.TileMode.CLAMP));
                rf.set(px, 34f * d, px + 26f * d, 53f * d);
                c.drawRoundRect(rf, 4f * d, 4f * d, p);
                p.setShader(null);

                // Kind pill / expired warning
                tp.setTextSize(8.5f * d);
                tp.setLetterSpacing(0.08f);
                String tag = exp ? Lang.tr(ctx, "EXPIRED", "समाप्त", "સમાપ્ત") : kind;
                tp.setColor(exp ? 0xFFFCA5A5 : 0xC8FFFFFF);
                float tw = tp.measureText(tag);
                c.drawText(tag, w - px - tw, 47f * d, tp);
                tp.setLetterSpacing(0f);

                // Last 4 digits only (masked!)
                mp.setTypeface(Typeface.create(Typeface.MONOSPACE, Typeface.BOLD));
                mp.setTextSize(13f * d);
                mp.setColor(0xFFFFFFFF);
                c.drawText(last4, px, h - 16f * d, mp);
                c.restore();
            }
        };
        GradientDrawable gd = new GradientDrawable(
                GradientDrawable.Orientation.TL_BR,
                new int[]{pal[0], pal[1], pal[2]});
        gd.setCornerRadius(16f * d);
        gd.setStroke(Math.max(1, Math.round(1.1f * d)), 0x58FFFFFF);
        v.setBackground(gd);
        v.setElevation(6f * d);
        v.setClickable(true);
        v.setFocusable(true);
        AnimHelper.attachPressBounce(v, 0.95f);
        return v;
    }

    public static View createMiniCard(Context ctx, VaultEntry entry, int widthDp, int heightDp) {
        final int idx = entry == null ? 0 : Math.floorMod(entry.cardColorIndex, PALETTES.length);
        final int[] pal = paletteFor(idx);
        final float d = ctx.getResources().getDisplayMetrics().density;
        View v = new View(ctx) {
            private final Paint p = new Paint(Paint.ANTI_ALIAS_FLAG);
            private final RectF rf = new RectF();
            @Override protected void onDraw(Canvas c) {
                int w = getWidth(), h = getHeight();
                if (w <= 0 || h <= 0) return;
                // Signature mini texture overlay matching full card finish
                p.setStyle(Paint.Style.STROKE);
                p.setStrokeWidth(0.75f * d);
                if (idx == 0 || idx == 3) {
                    p.setColor(0x28FFFFFF);
                    for (float x = -h; x < w + h; x += 5.5f * d) {
                        c.drawLine(x, 0, x + h * 0.65f, h, p);
                        if (idx == 3) c.drawLine(x + h * 0.65f, 0, x, h, p);
                    }
                } else if (idx == 1 || idx == 2) {
                    p.setColor(0x32FFFFFF);
                    for (int k = 1; k <= 3; k++) {
                        c.drawCircle(w * 0.92f, h * 0.16f, w * (0.28f + k * 0.22f), p);
                    }
                } else if (idx == 4) {
                    p.setStyle(Paint.Style.FILL);
                    p.setColor(0x26FFFFFF);
                    Path tri = new Path();
                    tri.moveTo(w * 0.48f, 0);
                    tri.lineTo(w, 0);
                    tri.lineTo(w * 0.72f, h);
                    tri.close();
                    c.drawPath(tri, p);
                } else {
                    p.setColor(0x2AFFFBEB);
                    for (float x = 0; x < w; x += 6f * d) {
                        c.drawLine(w * 0.24f, h * 0.5f, x, 0, p);
                        c.drawLine(w * 0.24f, h * 0.5f, x, h, p);
                    }
                }
                p.setStyle(Paint.Style.FILL);
                // Gold chip
                p.setColor(0xFFF6CF72);
                rf.set(w * 0.14f, h * 0.34f, w * 0.38f, h * 0.62f);
                c.drawRoundRect(rf, 1.5f * d, 1.5f * d, p);
                // Top glossy stripe bar
                p.setColor(0x55FFFFFF);
                rf.set(w * 0.14f, h * 0.18f, w * 0.86f, h * 0.25f);
                c.drawRoundRect(rf, 1f * d, 1f * d, p);
                // Mini dots on bottom
                p.setColor(0xE8FFFFFF);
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
        gd.setStroke(Math.max(1, Math.round(0.9f * d)), 0x55FFFFFF);
        v.setBackground(gd);
        v.setMinimumWidth(Math.round(widthDp * d));
        v.setMinimumHeight(Math.round(heightDp * d));
        return v;
    }

    /** Creates a textured circular swatch preview for the finish picker. */
    public static View createTextureSwatch(Context ctx, int index) {
        final int idx = Math.floorMod(index, PALETTES.length);
        final float d = ctx.getResources().getDisplayMetrics().density;
        return new View(ctx) {
            private final Paint p = new Paint(Paint.ANTI_ALIAS_FLAG);
            private final Path clip = new Path();
            @Override protected void onDraw(Canvas c) {
                int w = getWidth(), h = getHeight();
                if (w <= 0 || h <= 0) return;
                float rad = Math.min(w, h) * 0.5f - d;
                clip.reset();
                clip.addCircle(w * 0.5f, h * 0.5f, rad, Path.Direction.CW);
                c.save();
                c.clipPath(clip);
                p.setStyle(Paint.Style.STROKE);
                p.setStrokeWidth(0.9f * d);
                p.setColor(0x48FFFFFF);
                if (idx == 0) {
                    for (float x = -h; x < w + h; x += 6f * d) c.drawLine(x, 0, x + h, h, p);
                } else if (idx == 1 || idx == 2) {
                    for (int k = 1; k <= 3; k++) c.drawCircle(w * 0.85f, h * 0.15f, k * 7f * d, p);
                } else if (idx == 3) {
                    for (float x = -h; x < w + h; x += 7f * d) {
                        c.drawLine(x, 0, x + h, h, p);
                        c.drawLine(x + h, 0, x, h, p);
                    }
                } else if (idx == 4) {
                    p.setStyle(Paint.Style.FILL);
                    p.setColor(0x38FFFFFF);
                    Path tri = new Path();
                    tri.moveTo(w * 0.15f, h * 0.85f);
                    tri.lineTo(w * 0.65f, 0);
                    tri.lineTo(w, h * 0.65f);
                    tri.close();
                    c.drawPath(tri, p);
                } else {
                    for (float a = 0; a < 360; a += 30) {
                        double rd = Math.toRadians(a);
                        c.drawLine(w * 0.35f, h * 0.5f,
                                w * 0.35f + (float) Math.cos(rd) * w,
                                h * 0.5f + (float) Math.sin(rd) * w, p);
                    }
                }
                c.restore();
            }
        };
    }
}
