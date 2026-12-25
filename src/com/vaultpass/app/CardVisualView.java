package com.vaultpass.app;

import android.animation.Animator;
import android.animation.AnimatorListenerAdapter;
import android.animation.ValueAnimator;
import android.content.Context;
import android.graphics.Bitmap;
import android.graphics.BitmapShader;
import android.graphics.Canvas;
import android.graphics.Color;
import android.graphics.DashPathEffect;
import android.graphics.LinearGradient;
import android.graphics.Outline;
import android.graphics.Paint;
import android.graphics.Path;
import android.graphics.PorterDuff;
import android.graphics.PorterDuffXfermode;
import android.graphics.RadialGradient;
import android.graphics.RectF;
import android.graphics.Shader;
import android.graphics.Typeface;
import android.graphics.drawable.GradientDrawable;
import android.view.HapticFeedbackConstants;
import android.view.MotionEvent;
import android.view.View;
import android.view.ViewConfiguration;
import android.view.ViewOutlineProvider;
import android.view.animation.AccelerateInterpolator;
import android.view.animation.DecelerateInterpolator;
import android.view.animation.OvershootInterpolator;

import java.util.Locale;
import java.util.Random;

/**
 * Photorealistic ISO/IEC 7810 ID-1 (1.586:1) physical metallic Credit / Debit Card view.
 * Built to mirror real machined bank cards A-to-Z:
 *  - Authentic 14dp corner radius (real 3.18mm bank-card curve) + matching hardware drop-shadow outline
 *  - CNC-machined double-chamfer metallic edge rim & anisotropic brushed-metal specular band
 *  - 6 bespoke offscreen-cached textures (Titanium Carbon, Sapphire Wave, Emerald Silk,
 *    Crimson Diamond, Amethyst Prism, Solar Brushed Gold) + real fine anodized metal grain
 *  - Front: Laser-etched perimeter pinstripe, Bank Name, Credit/Debit + METAL badge,
 *    recessed multi-pad ISO-7816 EMV smart chip (Gold or Platinum), EMVCo contactless wave,
 *    dual-bevel physically embossed metallic card number, VALID THRU + pointer arrow + MM/YY,
 *    embossed cardholder name, and authentic network logo (VISA / Mastercard / RuPay / AMEX / Discover)
 *  - Back: Micro-print header, edge-to-edge glossy black Hi-Co magnetic stripe, tamper-evident
 *    guilloche signature panel with cursive signature preview, crisp CVV security box,
 *    metallic rainbow globe/foil hologram seal, encrypted card fine print, and bottom logo
 *  - Interactive touch-tilt light tracking & perspective-depth 3D Y-axis flip (reduced-motion safe)
 */
public final class CardVisualView extends View {

    public static final int[][] PALETTES = {
            // {startColor, midColor, endColor, glowColor, rimAccent, chipMode(0=gold,1=platinum)}
            {0xFF2B323D, 0xFF151920, 0xFF0A0C10, 0x44CBD5E1, 0xFFCBD5E1, 0}, // 0 Brushed Titanium Black
            {0xFF1E3A8A, 0xFF0F2557, 0xFF07122D, 0x4A60A5FA, 0xFF93C5FD, 1}, // 1 Sapphire Reserve Metal
            {0xFF0D5C46, 0xFF063D2F, 0xFF031F18, 0x4434D399, 0xFF6EE7B7, 0}, // 2 Emerald Private Metal
            {0xFF7F1D2B, 0xFF4C0F19, 0xFF24060B, 0x48FDA4AF, 0xFFFDA4AF, 0}, // 3 Crimson Reserve Metal
            {0xFF43316B, 0xFF261A42, 0xFF110B21, 0x4AC4B5FD, 0xFFD8B4FE, 1}, // 4 Amethyst Platinum
            {0xFF9C7228, 0xFF654713, 0xFF2C1D06, 0x52FDE68A, 0xFFFDE68A, 0}, // 5 Brushed 24K Gold
    };

    public interface OnFlipListener {
        void onFlipped(boolean showingBack);
    }

    private final float dp;
    private final float cornerRadiusPx;
    private final int touchSlop;
    private final Paint bgPaint = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final Paint bandPaint = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final Paint glowPaint = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final Paint rimOuterPaint = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final Paint rimGroovePaint = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final Paint rimInnerPaint = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final Paint linePaint = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final Paint fillPaint = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final Paint chipLinePaint = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final Paint textPaint = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final Paint monoPaint = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final Paint sheenPaint = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final Paint texPaint = new Paint(Paint.ANTI_ALIAS_FLAG | Paint.FILTER_BITMAP_FLAG);
    private final RectF cardRect = new RectF();
    private final RectF tmpRect = new RectF();
    private final Path clipPath = new Path();
    private final Path tmpPath = new Path();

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
    private float lightX = 0.78f;
    private float lightY = 0.18f;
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
        this.cornerRadiusPx = 14f * dp; // Authentic ISO 7810 ID-1 3.18mm card corner radius
        this.touchSlop = ViewConfiguration.get(ctx).getScaledTouchSlop();
        setCameraDistance(16000f * dp);

        rimOuterPaint.setStyle(Paint.Style.STROKE);
        rimOuterPaint.setStrokeWidth(1.6f * dp);
        rimGroovePaint.setStyle(Paint.Style.STROKE);
        rimGroovePaint.setStrokeWidth(1.0f * dp);
        rimGroovePaint.setColor(0x66000000);
        rimInnerPaint.setStyle(Paint.Style.STROKE);
        rimInnerPaint.setStrokeWidth(0.7f * dp);

        chipLinePaint.setStyle(Paint.Style.STROKE);
        chipLinePaint.setStrokeWidth(0.85f * dp);
        linePaint.setStyle(Paint.Style.STROKE);
        linePaint.setStrokeCap(Paint.Cap.ROUND);
        textPaint.setTypeface(UiHelper.getFont(ctx, 700));
        monoPaint.setTypeface(Typeface.MONOSPACE);

        setOutlineProvider(new ViewOutlineProvider() {
            @Override public void getOutline(View view, Outline outline) {
                int w = view.getWidth(), h = view.getHeight();
                if (w > 0 && h > 0) {
                    int pad = Math.round(1f * dp);
                    outline.setRoundRect(pad, pad, w - pad, h - pad, cornerRadiusPx);
                }
            }
        });
        setClipToOutline(false);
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
            case 0: return Lang.tr(ctx, "Brushed Titanium Black", "ब्रश्ड टाइटेनियम ब्लैक", "બ્રશ્ડ ટાઇટેનિયમ બ્લેક");
            case 1: return Lang.tr(ctx, "Sapphire Reserve Metal", "सफ़ायर रिज़र्व मेटल", "સફાયર રિઝર્વ મેટલ");
            case 2: return Lang.tr(ctx, "Emerald Private Metal", "एमरल्ड प्राइवेट मेटल", "એમરલ્ડ પ્રાઇવેટ મેટલ");
            case 3: return Lang.tr(ctx, "Crimson Reserve Metal", "क्रिमसन रिज़र्व मेटल", "ક્રિમસન રિઝર્વ મેટલ");
            case 4: return Lang.tr(ctx, "Amethyst Platinum", "एमेथिस्ट प्लैटिनम", "એમેથિસ્ટ પ્લેટિનમ");
            default: return Lang.tr(ctx, "Brushed 24K Gold", "ब्रश्ड 24K गोल्ड", "બ્રશ્ડ 24K ગોલ્ડ");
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
            setScaleX(1f);
            setScaleY(1f);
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
            setScaleX(1f);
            setScaleY(1f);
            invalidate();
            if (flipListener != null) flipListener.onFlipped(showingBack);
            return;
        }
        flipping = true;
        if (flipAnim != null) flipAnim.cancel();
        final float startRot = getRotationY();
        final ValueAnimator first = ValueAnimator.ofFloat(0f, 1f);
        first.setDuration(165);
        first.setInterpolator(new AccelerateInterpolator(1.25f));
        first.addUpdateListener(a -> {
            float f = (Float) a.getAnimatedValue();
            setRotationY(startRot + (90f - startRot) * f);
            float sc = 1f - 0.06f * f;
            setScaleX(sc);
            setScaleY(sc);
            lightX = 0.78f - 0.45f * f;
        });
        first.addListener(new AnimatorListenerAdapter() {
            boolean cancelled = false;
            @Override public void onAnimationCancel(Animator animation) {
                cancelled = true;
                flipping = false;
                setScaleX(1f);
                setScaleY(1f);
            }
            @Override public void onAnimationEnd(Animator animation) {
                if (cancelled) return;
                showingBack = targetBack;
                setRotationY(-90f);
                invalidate();
                if (flipListener != null) flipListener.onFlipped(showingBack);
                ValueAnimator second = ValueAnimator.ofFloat(0f, 1f);
                second.setDuration(255);
                second.setInterpolator(new DecelerateInterpolator(1.85f));
                second.addUpdateListener(a -> {
                    float f = (Float) a.getAnimatedValue();
                    setRotationY(-90f + 90f * f);
                    float sc = 0.94f + 0.06f * f;
                    setScaleX(sc);
                    setScaleY(sc);
                    lightX = 0.25f + 0.53f * f;
                });
                second.addListener(new AnimatorListenerAdapter() {
                    @Override public void onAnimationCancel(Animator a) {
                        setRotationY(0f);
                        setScaleX(1f);
                        setScaleY(1f);
                        flipping = false;
                    }
                    @Override public void onAnimationEnd(Animator a) {
                        setRotationY(0f);
                        setScaleX(1f);
                        setScaleY(1f);
                        lightX = 0.78f;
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
        sheenAnim.setDuration(720);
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
                boolean isTap = !draggingTilt && (ev.getEventTime() - downTime) < 360L;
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
        setRotationY(nx * 6.5f);
        setRotationX(-ny * 5.2f);
        lightX = Math.max(0.04f, Math.min(0.96f, x / w));
        lightY = Math.max(0.04f, Math.min(0.96f, y / h));
        invalidate();
    }

    private void resetTiltSpring() {
        if (!AnimHelper.motionEnabled(getContext()) || flipping) {
            lightX = 0.78f;
            lightY = 0.18f;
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
        tiltResetAnim.setDuration(380);
        tiltResetAnim.setInterpolator(new OvershootInterpolator(1.15f));
        tiltResetAnim.addUpdateListener(a -> {
            if (flipping) return;
            float f = (Float) a.getAnimatedValue();
            setRotationX(srX * (1f - f));
            setRotationY(srY * (1f - f));
            lightX = slX + (0.78f - slX) * Math.min(1f, Math.max(0f, f));
            lightY = slY + (0.18f - slY) * Math.min(1f, Math.max(0f, f));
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
        if (w <= 0) w = Math.round(328f * dp);
        int h = Math.max(Math.round(176f * dp), Math.round(w / 1.586f)); // Exact ISO 7810 ID-1 ratio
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
                new float[]{0f, 0.48f, 1f},
                Shader.TileMode.CLAMP));
        rimOuterPaint.setShader(new LinearGradient(0, 0, w, h,
                new int[]{0xBBFFFFFF, 0x3894A3B8, 0x7AFFFFFF, 0x2A0F172A, 0x99E2E8F0},
                new float[]{0f, 0.28f, 0.52f, 0.78f, 1f},
                Shader.TileMode.CLAMP));
        rimInnerPaint.setShader(new LinearGradient(0, 0, w, h,
                new int[]{0x44FFFFFF, 0x10FFFFFF, 0x28FFFFFF},
                new float[]{0f, 0.5f, 1f},
                Shader.TileMode.CLAMP));
        texBitmap = buildTextureBitmap(w, h, colorIndex, dp);
    }

    private static Bitmap buildTextureBitmap(int w, int h, int index, float dp) {
        try {
            int bw = Math.max(1, Math.min(w, 1024));
            int bh = Math.max(1, Math.min(h, Math.round(bw * (h / (float) w))));
            Bitmap bmp = Bitmap.createBitmap(bw, bh, Bitmap.Config.ARGB_8888);
            Canvas c = new Canvas(bmp);
            float s = bw / (float) w;
            float sd = dp * s;
            Paint p = new Paint(Paint.ANTI_ALIAS_FLAG);
            Random rng = new Random(2027L + index * 131L);

            switch (index) {
                case 0: // Brushed Titanium Black: ultra-dense CNC horizontal metal grain + fine carbon edge
                    drawDenseBrushedMetal(c, bw, bh, rng, 0.068f, false, p);
                    drawCarbonWeave(c, bw, bh, Math.max(4, Math.round(7f * sd)), 0x11, p);
                    break;
                case 1: // Sapphire Reserve: dense brushed steel + banknote guilloche micro-waves
                    drawDenseBrushedMetal(c, bw, bh, rng, 0.045f, false, p);
                    drawGuillocheWaves(c, bw, bh, sd, 0x26BAE6FD, 0x14FFFFFF, p);
                    break;
                case 2: // Emerald Private: satin diagonal brushing + fine security contour ribbons
                    drawDenseBrushedMetal(c, bw, bh, rng, 0.052f, true, p);
                    drawTopographicContours(c, bw, bh, sd, 0x226EE7B7, 0x12FFFFFF, p);
                    break;
                case 3: // Crimson Reserve: brushed anodized aluminum + watch-bezel diamond lattice
                    drawDenseBrushedMetal(c, bw, bh, rng, 0.048f, false, p);
                    drawDiamondLattice(c, bw, bh, 14f * sd, 0x18FFE4E6, 0x14000000, sd, p);
                    break;
                case 4: // Amethyst Platinum: satin horizontal brushing + faceted geometric steel sheen
                    drawDenseBrushedMetal(c, bw, bh, rng, 0.05f, false, p);
                    drawCrystalFacets(c, bw, bh, rng, 0x16F5D0FE, 0x140A0618, p);
                    drawOrbitalArcs(c, bw, bh, sd, 0x1EFFFFFF, p);
                    break;
                default: // Brushed 24K Gold: true sunray radial brushing + fine horizontal gold grain
                    drawSunrayBrushed(c, bw, bh, rng, sd, p);
                    drawDenseBrushedMetal(c, bw, bh, rng, 0.048f, false, p);
                    drawMicroFlecks(c, bw, bh, rng, 110, 0x48FEF3C7, sd, p);
                    break;
            }
            // Fine physical micro-bead blasted anodized finish
            drawAnodizedGrain(c, bw, bh, rng, sd, p);
            return bmp;
        } catch (OutOfMemoryError ignored) {
            return null;
        }
    }

    private static void drawDenseBrushedMetal(Canvas c, int w, int h, Random rng, float strength, boolean diag, Paint p) {
        p.setShader(null);
        p.setStyle(Paint.Style.STROKE);
        int lines = diag ? Math.min(340, w / 2) : Math.min(380, Math.round(h * 1.15f));
        for (int i = 0; i < lines; i++) {
            boolean bright = rng.nextBoolean();
            int alpha = Math.round((0.15f + rng.nextFloat() * 0.85f) * strength * 255f);
            p.setColor(Color.argb(alpha, bright ? 255 : 0, bright ? 255 : 0, bright ? 255 : 0));
            p.setStrokeWidth(0.6f + rng.nextFloat() * 0.85f);
            if (diag) {
                float x = rng.nextFloat() * (w + h) - h * 0.5f;
                c.drawLine(x, 0, x + h * 0.5f, h, p);
            } else {
                float y = (i / (float) lines) * h + (rng.nextFloat() - 0.5f) * 2.2f;
                c.drawLine(0, y, w, y + (rng.nextFloat() - 0.5f) * 1.1f, p);
            }
        }
        p.setStyle(Paint.Style.FILL);
    }

    private static void drawCarbonWeave(Canvas c, int w, int h, int cell, int alpha, Paint p) {
        int tileSz = cell * 2;
        Bitmap tile = Bitmap.createBitmap(tileSz, tileSz, Bitmap.Config.ARGB_8888);
        Canvas tc = new Canvas(tile);
        Paint tp = new Paint(Paint.ANTI_ALIAS_FLAG);
        int hi = Color.argb(alpha, 255, 255, 255);
        int lo = Color.argb(alpha, 0, 0, 0);
        tp.setShader(new LinearGradient(0, 0, cell, cell, new int[]{hi, 0x04FFFFFF, lo}, null, Shader.TileMode.CLAMP));
        tc.drawRect(0, 0, cell, cell, tp);
        tc.drawRect(cell, cell, tileSz, tileSz, tp);
        tp.setShader(new LinearGradient(cell, 0, 0, cell, new int[]{lo, 0x04FFFFFF, hi}, null, Shader.TileMode.CLAMP));
        tc.drawRect(cell, 0, tileSz, cell, tp);
        tc.drawRect(0, cell, cell, tileSz, tp);
        p.setShader(new BitmapShader(tile, Shader.TileMode.REPEAT, Shader.TileMode.REPEAT));
        c.drawRect(0, 0, w, h, p);
        p.setShader(null);
        tile.recycle();
    }

    private static void drawGuillocheWaves(Canvas c, int w, int h, float sd, int col1, int col2, Paint p) {
        p.setShader(null);
        p.setStyle(Paint.Style.STROKE);
        Path path = new Path();
        for (int k = 0; k < 20; k++) {
            path.reset();
            float amp = (12f + k * 2.1f) * sd;
            float baseY = h * 0.1f + k * (h * 0.048f);
            float phase = k * 0.25f;
            float freq = (float) (Math.PI * 2.3 / w);
            for (int x = 0; x <= w; x += Math.max(6, w / 48)) {
                float y = baseY + (float) Math.sin(x * freq + phase) * amp * (0.35f + 0.65f * (x / (float) w));
                if (x == 0) path.moveTo(x, y);
                else path.lineTo(x, y);
            }
            p.setStrokeWidth((k % 3 == 0 ? 1.0f : 0.55f) * sd);
            p.setColor(k % 2 == 0 ? col1 : col2);
            c.drawPath(path, p);
        }
        p.setStyle(Paint.Style.FILL);
    }

    private static void drawTopographicContours(Canvas c, int w, int h, float sd, int col1, int col2, Paint p) {
        p.setShader(null);
        p.setStyle(Paint.Style.STROKE);
        float cx = w * 0.9f, cy = h * 0.2f;
        for (int i = 1; i <= 15; i++) {
            float rx = w * (0.08f + i * 0.072f);
            float ry = h * (0.12f + i * 0.09f);
            c.save();
            c.rotate(-14f + i * 1.2f, cx, cy);
            p.setStrokeWidth((i % 3 == 0 ? 1.1f : 0.6f) * sd);
            p.setColor(i % 2 == 0 ? col1 : col2);
            c.drawOval(cx - rx, cy - ry, cx + rx, cy + ry, p);
            c.restore();
        }
        p.setStyle(Paint.Style.FILL);
    }

    private static void drawDiamondLattice(Canvas c, int w, int h, float step, int hiCol, int loCol, float sd, Paint p) {
        p.setShader(null);
        p.setStyle(Paint.Style.STROKE);
        float st = Math.max(8f, step);
        float slant = h * 0.72f;
        p.setStrokeWidth(0.75f * sd);
        for (float x = -slant; x < w + slant; x += st) {
            p.setColor(hiCol);
            c.drawLine(x, 0, x + slant, h, p);
            c.drawLine(x + slant, 0, x, h, p);
            p.setColor(loCol);
            c.drawLine(x + 1.1f * sd, 0, x + slant + 1.1f * sd, h, p);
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
            float a2 = a1 + 0.7f + rng.nextFloat() * 1.1f;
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
        float cx = w * 0.86f, cy = h * 0.5f;
        for (int i = 1; i <= 7; i++) {
            p.setStrokeWidth((i % 2 == 0 ? 0.9f : 0.5f) * sd);
            c.drawCircle(cx, cy, (0.14f + i * 0.13f) * w, p);
        }
        p.setStyle(Paint.Style.FILL);
    }

    private static void drawSunrayBrushed(Canvas c, int w, int h, Random rng, float sd, Paint p) {
        p.setShader(null);
        p.setStyle(Paint.Style.FILL);
        float ox = w * 0.2f, oy = h * 0.45f;
        float r = (float) Math.hypot(w, h);
        Path ray = new Path();
        for (int i = 0; i < 48; i++) {
            float deg = (i / 48f) * 360f + rng.nextFloat() * 1.5f;
            float sweep = 1.8f + rng.nextFloat() * 3.2f;
            ray.reset();
            ray.moveTo(ox, oy);
            double a1 = Math.toRadians(deg);
            double a2 = Math.toRadians(deg + sweep);
            ray.lineTo(ox + (float) Math.cos(a1) * r, oy + (float) Math.sin(a1) * r);
            ray.lineTo(ox + (float) Math.cos(a2) * r, oy + (float) Math.sin(a2) * r);
            ray.close();
            int alpha = Math.round((0.02f + rng.nextFloat() * 0.05f) * 255f);
            p.setColor(i % 2 == 0 ? Color.argb(alpha, 255, 240, 190) : Color.argb(alpha / 2, 0, 0, 0));
            c.drawPath(ray, p);
        }
        p.setShader(new RadialGradient(ox, oy, 110f * sd,
                0x26FFFBEB, Color.TRANSPARENT, Shader.TileMode.CLAMP));
        c.drawCircle(ox, oy, 110f * sd, p);
        p.setShader(null);
    }

    private static void drawMicroFlecks(Canvas c, int w, int h, Random rng, int count, int col, float sd, Paint p) {
        p.setShader(null);
        p.setStyle(Paint.Style.FILL);
        p.setColor(col);
        for (int i = 0; i < count; i++) {
            c.drawCircle(rng.nextFloat() * w, rng.nextFloat() * h, (0.35f + rng.nextFloat() * 0.75f) * sd, p);
        }
    }

    private static void drawAnodizedGrain(Canvas c, int w, int h, Random rng, float sd, Paint p) {
        p.setShader(null);
        p.setStyle(Paint.Style.FILL);
        int dots = Math.min(3400, (w * h) / 100);
        float pxSz = Math.max(1f, 0.8f * sd);
        for (int i = 0; i < dots; i++) {
            float x = rng.nextFloat() * w;
            float y = rng.nextFloat() * h;
            int a = 6 + rng.nextInt(18);
            p.setColor(rng.nextBoolean() ? Color.argb(a, 255, 255, 255) : Color.argb(a, 0, 0, 0));
            c.drawRect(x, y, x + pxSz, y + pxSz, p);
        }
    }

    @Override
    protected void onDraw(Canvas c) {
        int w = getWidth();
        int h = getHeight();
        if (w <= 0 || h <= 0) return;

        ensureShadersAndTexture(w, h);
        int[] pal = paletteFor(colorIndex);
        float pad = 1.5f * dp;
        cardRect.set(pad, pad, w - pad, h - pad);

        clipPath.reset();
        clipPath.addRoundRect(cardRect, cornerRadiusPx, cornerRadiusPx, Path.Direction.CW);
        c.save();
        c.clipPath(clipPath);

        // 1. Deep machined metallic alloy base gradient
        c.drawRect(cardRect, bgPaint);

        // 2. Bespoke offscreen-cached brushed/woven/guilloche texture + micro-bead anodized grain
        if (texBitmap != null && !texBitmap.isRecycled()) {
            c.drawBitmap(texBitmap, null, cardRect, texPaint);
        }

        // 3. Realistic diagonal anisotropic metal reflection band (shifts smoothly with lightX!)
        float bx = w * (0.12f + lightX * 0.76f);
        bandPaint.setShader(new LinearGradient(bx - w * 0.44f, 0, bx + w * 0.44f, h * 0.88f,
                new int[]{Color.TRANSPARENT, 0x0CFFFFFF, 0x26FFFFFF, 0x08FFFFFF, 0x16000000, Color.TRANSPARENT},
                new float[]{0f, 0.25f, 0.46f, 0.62f, 0.8f, 1f}, Shader.TileMode.CLAMP));
        c.drawRect(cardRect, bandPaint);

        // 4. Touch-tracked soft ambient specular caustic glow
        glowPaint.setShader(new RadialGradient(w * lightX, h * lightY, w * 0.76f,
                pal[3], Color.TRANSPARENT, Shader.TileMode.CLAMP));
        c.drawRect(cardRect, glowPaint);

        // 5. Realistic edge vignette darkening (physical thick slab curvature)
        glowPaint.setShader(new RadialGradient(w * 0.5f, h * 0.45f, w * 0.82f,
                Color.TRANSPARENT, 0x42000000, Shader.TileMode.CLAMP));
        c.drawRect(cardRect, glowPaint);

        if (showingBack) {
            drawBack(c, w, h, pal);
        } else {
            drawFront(c, w, h, pal);
        }

        // 6. Animated crisp metallic glare sweep on flip / reveal / finish change
        if (sheenProgress >= -0.35f && sheenProgress <= 1.35f) {
            float sx = sheenProgress * w;
            float sw = w * 0.30f;
            sheenPaint.setShader(new LinearGradient(sx - sw, 0, sx + sw, h * 0.75f,
                    new int[]{Color.TRANSPARENT, 0x1EFFFFFF, 0x52FFFFFF, 0x1AFFFFFF, Color.TRANSPARENT},
                    new float[]{0f, 0.32f, 0.5f, 0.68f, 1f}, Shader.TileMode.CLAMP));
            c.drawRect(cardRect, sheenPaint);
        }

        // 7. Inner recessed chamfer shadow + razor-thin etched inner highlight
        c.drawRoundRect(pad + 1.5f * dp, pad + 1.5f * dp, w - pad - 1.5f * dp, h - pad - 1.5f * dp,
                cornerRadiusPx - 1.2f * dp, cornerRadiusPx - 1.2f * dp, rimGroovePaint);
        c.drawRoundRect(pad + 2.3f * dp, pad + 2.3f * dp, w - pad - 2.3f * dp, h - pad - 2.3f * dp,
                cornerRadiusPx - 2.0f * dp, cornerRadiusPx - 2.0f * dp, rimInnerPaint);
        c.restore();

        // 8. Outer CNC-chamfered metallic steel/titanium edge
        c.drawRoundRect(cardRect, cornerRadiusPx, cornerRadiusPx, rimOuterPaint);
    }

    private void drawFront(Canvas c, int w, int h, int[] pal) {
        float px = w * 0.068f; // Real card left margin (~5.8mm of 85.6mm)
        String brand = VaultEntry.detectCardBrand(number);
        boolean isPlatinumChip = pal[5] == 1;

        // Subtle laser-etched luxury border pinstripe on Titanium & Gold metal cards
        if (colorIndex == 0 || colorIndex == 5) {
            linePaint.setColor(colorIndex == 5 ? 0x30FDE68A : 0x26CBD5E1);
            linePaint.setStrokeWidth(0.7f * dp);
            float inset = 8.5f * dp;
            c.drawRoundRect(inset, inset, w - inset, h - inset, 9f * dp, 9f * dp, linePaint);
        }

        // Top Left: Bank Name (laser-etched metallic header) + small Debit/Credit + METAL tier mark
        boolean hasCustomTitle = !title.trim().isEmpty();
        String bankStr = hasCustomTitle ? title.trim().toUpperCase(Locale.ROOT)
                : Lang.tr(getContext(), "BANK NAME", "बैंक नाम", "બેંક નામ");
        textPaint.setTypeface(UiHelper.getFont(getContext(), 700));
        textPaint.setTextSize(Math.min(16f * dp, w * 0.044f));
        textPaint.setLetterSpacing(hasCustomTitle ? 0.06f : 0.12f);
        float maxBankW = w - px * 2 - 96f * dp;
        String ellBank = ellipsize(bankStr, textPaint, maxBankW);
        // Subtle engraved shadow
        textPaint.setColor(0x99000000);
        c.drawText(ellBank, px, h * 0.165f + 0.9f * dp, textPaint);
        textPaint.setColor(hasCustomTitle ? 0xF5F8FAFC : 0xA0E2E8F0);
        c.drawText(ellBank, px, h * 0.165f, textPaint);

        // Micro etched tier subtitle under bank name (e.g. "CREDIT  •  METAL")
        String tierStr = (VaultEntry.CARD_DEBIT.equalsIgnoreCase(cardKind)
                ? Lang.tr(getContext(), "DEBIT", "डेबिट", "ડેબિટ")
                : Lang.tr(getContext(), "CREDIT", "क्रेडिट", "ક્રેડિટ"))
                + "  •  " + (isPlatinumChip ? "PLATINUM" : "METAL");
        textPaint.setTypeface(UiHelper.getFont(getContext(), 500));
        textPaint.setTextSize(Math.max(7.8f * dp, h * 0.042f));
        textPaint.setLetterSpacing(0.14f);
        textPaint.setColor(0xB8E2E8F0);
        c.drawText(tierStr, px, h * 0.245f, textPaint);

        // Top Right: Network mark OR subtle etched placeholder slot
        drawNetworkMark(c, brand, w - px, h * 0.185f, true);

        // ISO-7816 Multi-Pad EMV Smart Chip (exact real proportions & vertical placement)
        float chipW = w * 0.142f;
        float chipH = chipW * 0.74f;
        float chipX = px + 2f * dp;
        float chipY = h * 0.34f;
        drawRealisticEmvChip(c, chipX, chipY, chipW, chipH, isPlatinumChip);

        // EMVCo Contactless NFC wave icon cleanly beside chip
        float nfcX = chipX + chipW + w * 0.036f;
        float nfcY = chipY + chipH * 0.5f;
        linePaint.setStrokeWidth(Math.max(1.3f * dp, w * 0.0046f));
        for (int i = 1; i <= 4; i++) {
            float rad = (i * 0.0115f + 0.003f) * w;
            tmpRect.set(nfcX - rad * 0.45f, nfcY - rad, nfcX + rad * 0.95f, nfcY + rad);
            linePaint.setColor(0x70000000);
            c.drawArc(tmpRect, -40, 80, false, linePaint);
            tmpRect.offset(0f, -0.5f * dp);
            linePaint.setColor(0xD8F1F5F9);
            c.drawArc(tmpRect, -40, 80, false, linePaint);
        }

        // Physically EMBOSSED Card Number (top-left bright ridge + bottom-right dark drop + metallic ink!)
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
        float numSize = dispNum.length() > 24 ? w * 0.05f : w * 0.058f;
        monoPaint.setTextSize(numSize);
        monoPaint.setLetterSpacing(0.055f);
        float availNumW = w - px * 2;
        float measured = monoPaint.measureText(dispNum);
        if (measured > availNumW && measured > 0) {
            monoPaint.setTextSize(numSize * (availNumW / measured) * 0.98f);
        }
        float numY = h * 0.655f;
        // 1) Embossed dark lower-right shadow
        monoPaint.setShader(null);
        monoPaint.setColor(0xE0000000);
        c.drawText(dispNum, px + 0.9f * dp, numY + 1.45f * dp, monoPaint);
        // 2) Embossed bright upper-left highlight edge
        monoPaint.setColor(0x5AFFFFFF);
        c.drawText(dispNum, px - 0.45f * dp, numY - 0.55f * dp, monoPaint);
        // 3) Brushed platinum/silver stamped foil ink
        monoPaint.setShader(new LinearGradient(px, numY - numSize, px, numY + 4f * dp,
                new int[]{0xFFFFFFFF, 0xFFE2E8F0, 0xFF94A3B8, 0xFFF8FAFC},
                new float[]{0f, 0.42f, 0.72f, 1f}, Shader.TileMode.CLAMP));
        c.drawText(dispNum, px, numY, monoPaint);
        monoPaint.setShader(null);

        // Micro "DEBIT/CARD" 4-digit BIN repeat underneath left (authentic embossed Visa/MC detail!)
        if (rawDigits.length() >= 4) {
            monoPaint.setTextSize(Math.max(7.2f * dp, h * 0.038f));
            monoPaint.setLetterSpacing(0.08f);
            monoPaint.setColor(0x94CBD5E1);
            c.drawText(rawDigits.substring(0, 4), px, numY + h * 0.07f, monoPaint);
        }

        // Authentic stacked "VALID THRU ▸ MM/YY" positioned right-center like real bank cards
        float expBlockX = w * 0.54f;
        float expValY = h * 0.805f;
        textPaint.setTypeface(UiHelper.getFont(getContext(), 700));
        textPaint.setTextSize(Math.max(6.2f * dp, h * 0.031f));
        textPaint.setLetterSpacing(0.06f);
        textPaint.setColor(0xB8CBD5E1);
        c.drawText("VALID", expBlockX, expValY - 8.2f * dp, textPaint);
        c.drawText("THRU", expBlockX, expValY - 1.2f * dp, textPaint);
        // Tiny solid right-pointing arrow triangle
        tmpPath.reset();
        float ax = expBlockX + 24f * dp, ay = expValY - 4.8f * dp;
        tmpPath.moveTo(ax, ay - 2.6f * dp);
        tmpPath.lineTo(ax + 3.8f * dp, ay);
        tmpPath.lineTo(ax, ay + 2.6f * dp);
        tmpPath.close();
        fillPaint.setShader(null);
        fillPaint.setColor(0xCCCBD5E1);
        c.drawPath(tmpPath, fillPaint);

        String expStr = expiry.trim().isEmpty() ? "MM/YY" : expiry.trim();
        monoPaint.setTypeface(Typeface.create(Typeface.MONOSPACE, Typeface.BOLD));
        monoPaint.setTextSize(Math.max(11.5f * dp, w * 0.041f));
        monoPaint.setLetterSpacing(0.06f);
        float exX = ax + 7f * dp;
        monoPaint.setColor(0xCC000000);
        c.drawText(expStr, exX + 0.6f * dp, expValY + 1.0f * dp, monoPaint);
        monoPaint.setColor(expired ? 0xFFFCA5A5 : 0xFFF8FAFC);
        c.drawText(expStr, exX, expValY, monoPaint);

        // Bottom Left: Embossed Cardholder Name
        String holderStr = holder.trim().isEmpty()
                ? Lang.tr(getContext(), "CARDHOLDER NAME", "कार्ड धारक का नाम", "કાર્ડ ધારકનું નામ")
                : holder.trim().toUpperCase(Locale.ROOT);
        textPaint.setTypeface(UiHelper.getFont(getContext(), 700));
        textPaint.setTextSize(Math.max(10.5f * dp, w * 0.036f));
        textPaint.setLetterSpacing(0.1f);
        float holderY = h * 0.915f;
        String ellHolder = ellipsize(holderStr, textPaint, w - px * 2 - 74f * dp);
        textPaint.setColor(0xC8000000);
        c.drawText(ellHolder, px + 0.7f * dp, holderY + 1.1f * dp, textPaint);
        textPaint.setColor(0x48FFFFFF);
        c.drawText(ellHolder, px - 0.35f * dp, holderY - 0.4f * dp, textPaint);
        textPaint.setColor(holder.trim().isEmpty() ? 0x9AE2E8F0 : 0xF5F8FAFC);
        c.drawText(ellHolder, px, holderY, textPaint);

        // Tiny subtle flip prompt emblem bottom-right
        textPaint.setTypeface(UiHelper.getFont(getContext(), 500));
        textPaint.setTextSize(Math.max(6.8f * dp, h * 0.033f));
        textPaint.setLetterSpacing(0.08f);
        textPaint.setColor(0x78E2E8F0);
        String hint = Lang.tr(getContext(), "FLIP ↻", "पलटें ↻", "ફેરવો ↻");
        c.drawText(hint, w - px - textPaint.measureText(hint), holderY, textPaint);
    }

    private void drawRealisticEmvChip(Canvas c, float x, float y, float w, float h, boolean platinum) {
        float cr = Math.min(6f * dp, h * 0.19f);
        // Outer dark recessed milled pocket
        fillPaint.setShader(null);
        fillPaint.setColor(0x88000000);
        tmpRect.set(x - 1.1f * dp, y - 0.9f * dp, x + w + 1.1f * dp, y + h + 1.4f * dp);
        c.drawRoundRect(tmpRect, cr + 1f * dp, cr + 1f * dp, fillPaint);

        // Multi-stop metallic foil body (24K Champagne Gold OR Brushed Platinum Silver)
        tmpRect.set(x, y, x + w, y + h);
        int[] gradCols = platinum
                ? new int[]{0xFFF8FAFC, 0xFFCBD5E1, 0xFF94A3B8, 0xFFE2E8F0, 0xFF64748B}
                : new int[]{0xFFFFF6CC, 0xFFE9C46A, 0xFFC89B3C, 0xFFF3D88C, 0xFF8C6218};
        fillPaint.setShader(new LinearGradient(x, y, x + w, y + h, gradCols,
                new float[]{0f, 0.28f, 0.54f, 0.78f, 1f}, Shader.TileMode.CLAMP));
        c.drawRoundRect(tmpRect, cr, cr, fillPaint);
        fillPaint.setShader(null);

        // Clip contact pad grooves cleanly inside chip
        c.save();
        tmpPath.reset();
        tmpPath.addRoundRect(tmpRect, cr, cr, Path.Direction.CW);
        c.clipPath(tmpPath);

        chipLinePaint.setColor(platinum ? 0xAA334155 : 0xB8593E0E);
        chipLinePaint.setStrokeWidth(Math.max(0.85f * dp, w * 0.022f));

        // Authentic curved 8-pad ISO-7816 geometry
        float c1 = x + w * 0.31f;
        float c2 = x + w * 0.69f;
        float r1 = y + h * 0.34f;
        float r2 = y + h * 0.66f;
        float padR = h * 0.14f;

        // Vertical outer columns
        c.drawLine(c1, y, c1, y + h, chipLinePaint);
        c.drawLine(c2, y, c2, y + h, chipLinePaint);
        // Horizontal row dividers on left & right pads
        c.drawLine(x, r1, c1, r1, chipLinePaint);
        c.drawLine(x, r2, c1, r2, chipLinePaint);
        c.drawLine(c2, r1, x + w, r1, chipLinePaint);
        c.drawLine(c2, r2, x + w, r2, chipLinePaint);
        // Inner vertical spine + central rounded ISO die pad
        c.drawLine(x + w * 0.5f, y, x + w * 0.5f, y + h * 0.25f, chipLinePaint);
        c.drawLine(x + w * 0.5f, y + h * 0.75f, x + w * 0.5f, y + h, chipLinePaint);
        c.drawRoundRect(x + w * 0.36f, y + h * 0.25f, x + w * 0.64f, y + h * 0.75f, padR, padR, chipLinePaint);

        // Specular highlight gloss diagonal across chip
        fillPaint.setShader(new LinearGradient(x, y, x + w * 0.7f, y + h * 0.8f,
                new int[]{0x42FFFFFF, Color.TRANSPARENT, 0x22FFFFFF}, null, Shader.TileMode.CLAMP));
        c.drawRect(tmpRect, fillPaint);
        fillPaint.setShader(null);
        c.restore();

        // Crisp metallic rim around chip
        linePaint.setColor(platinum ? 0x66FFFFFF : 0x78FFFBEB);
        linePaint.setStrokeWidth(0.7f * dp);
        c.drawRoundRect(tmpRect, cr, cr, linePaint);
    }

    private void drawBack(Canvas c, int w, int h, int[] pal) {
        float px = w * 0.06f;

        // 1. Top micro-print above the black magnetic stripe (like real Visa/Mastercard/RuPay backs!)
        textPaint.setTypeface(UiHelper.getFont(getContext(), 500));
        textPaint.setTextSize(Math.max(5.8f * dp, h * 0.028f));
        textPaint.setLetterSpacing(0.05f);
        textPaint.setColor(0x98CBD5E1);
        c.drawText(Lang.tr(getContext(),
                "24×7 CARD SUPPORT  •  AUTHORIZED SIGNATURE  •  NOT VALID UNLESS SIGNED",
                "24×7 कार्ड सहायता  •  अधिकृत हस्ताक्षर  •  हस्ताक्षर बिना अमान्य",
                "24×7 કાર્ડ સહાય  •  અધિકૃત સહી  •  સહી વિના અમાન્ય"),
                px, h * 0.095f, textPaint);

        // 2. TRUE Edge-to-Edge Glossy Black Hi-Co Magnetic Stripe ("क्रेडिट कार्ड के पीछे वो ब्लैक लाइन")
        float magTop = h * 0.128f;
        float magBot = h * 0.345f;
        fillPaint.setShader(new LinearGradient(0, magTop, 0, magBot,
                new int[]{0xFF0A0C10, 0xFF020305, 0xFF141820, 0xFF05070B},
                new float[]{0f, 0.35f, 0.56f, 1f}, Shader.TileMode.CLAMP));
        c.drawRect(0, magTop, w, magBot, fillPaint);
        // Subtle glossy metallic sheen reflection moving horizontally along black stripe
        float sx = w * (0.15f + lightX * 0.7f);
        fillPaint.setShader(new LinearGradient(sx - w * 0.25f, magTop, sx + w * 0.25f, magBot,
                new int[]{Color.TRANSPARENT, 0x26FFFFFF, Color.TRANSPARENT}, null, Shader.TileMode.CLAMP));
        c.drawRect(0, magTop, w, magBot, fillPaint);
        fillPaint.setShader(null);
        // Hairline bevel grooves above & below black stripe
        linePaint.setStrokeWidth(0.7f * dp);
        linePaint.setColor(0x40FFFFFF);
        c.drawLine(0, magBot + 0.5f * dp, w, magBot + 0.5f * dp, linePaint);

        // 3. Tamper-evident Paper Signature Strip + Crisp White CVV Security Box
        float sigTop = h * 0.425f;
        float sigBot = h * 0.605f;
        float cvvW = w * 0.195f;
        float sigRight = w - px - cvvW - 3f * dp;

        tmpRect.set(px, sigTop, sigRight, sigBot);
        fillPaint.setColor(0xFFF1F5F9);
        c.drawRoundRect(tmpRect, 2.5f * dp, 2.5f * dp, fillPaint);

        // Classic diagonal anti-tamper security micro-hatch on signature strip
        linePaint.setColor(0x3894A3B8);
        linePaint.setStrokeWidth(0.8f * dp);
        c.save();
        c.clipRect(tmpRect);
        for (float x = px - 20f * dp; x < sigRight + 20f * dp; x += 9f * dp) {
            c.drawLine(x, sigTop, x + 12f * dp, sigBot, linePaint);
        }
        // Soft pale horizontal security waves
        linePaint.setColor(0x283B82F6);
        linePaint.setStrokeWidth(0.7f * dp);
        for (float yy = sigTop + 5f * dp; yy < sigBot; yy += 6.5f * dp) {
            c.drawLine(px, yy, sigRight, yy, linePaint);
        }
        // Handwritten italic signature preview of cardholder
        if (!holder.trim().isEmpty()) {
            textPaint.setTypeface(Typeface.create(Typeface.SERIF, Typeface.ITALIC));
            textPaint.setTextSize(Math.min(14.5f * dp, h * 0.072f));
            textPaint.setLetterSpacing(0.02f);
            textPaint.setColor(0xCC1E293B);
            c.drawText(ellipsize(holder.trim(), textPaint, tmpRect.width() - 16f * dp),
                    px + 10f * dp, sigBot - h * 0.055f, textPaint);
        }
        c.restore();

        // Micro "AUTHORIZED SIGNATURE" directly above strip left
        textPaint.setTypeface(UiHelper.getFont(getContext(), 700));
        textPaint.setTextSize(Math.max(6f * dp, h * 0.028f));
        textPaint.setLetterSpacing(0.07f);
        textPaint.setColor(0xB8CBD5E1);
        c.drawText(Lang.tr(getContext(), "AUTHORIZED SIGNATURE", "अधिकृत हस्ताक्षर", "અધિકૃત સહી"),
                px, sigTop - 4f * dp, textPaint);

        // Crisp angled CVV Security Box (exact white box directly right of signature strip!)
        tmpRect.set(sigRight + 3f * dp, sigTop, w - px, sigBot);
        fillPaint.setColor(0xFFFFFFFF);
        c.drawRoundRect(tmpRect, 2.5f * dp, 2.5f * dp, fillPaint);
        linePaint.setColor(0x44334155);
        linePaint.setStrokeWidth(0.8f * dp);
        c.drawRoundRect(tmpRect, 2.5f * dp, 2.5f * dp, linePaint);

        String brand = VaultEntry.detectCardBrand(number);
        int reqCvv = VaultEntry.expectedCvvLength(brand);
        String cleanCvv = VaultEntry.digitsOnly(cvv);
        String cvvDisp;
        if (cleanCvv.isEmpty()) cvvDisp = reqCvv == 4 ? "••••" : "•••";
        else if (revealed) cvvDisp = cleanCvv;
        else cvvDisp = cleanCvv.length() == 4 ? "••••" : "•••";

        monoPaint.setTypeface(Typeface.create(Typeface.MONOSPACE, Typeface.BOLD_ITALIC));
        monoPaint.setTextSize(Math.max(13f * dp, h * 0.08f));
        monoPaint.setLetterSpacing(0.1f);
        monoPaint.setColor(0xFF0F172A);
        float cw = monoPaint.measureText(cvvDisp);
        c.drawText(cvvDisp, tmpRect.centerX() - cw * 0.5f, tmpRect.centerY() + monoPaint.getTextSize() * 0.34f, monoPaint);

        textPaint.setColor(0xDCE2E8F0);
        String cvvLabel = "AMEX".equals(brand) ? "CID" : "CVV / CVC";
        float cLabW = textPaint.measureText(cvvLabel);
        c.drawText(cvvLabel, tmpRect.centerX() - cLabW * 0.5f, sigTop - 4f * dp, textPaint);

        // Masked last-4 reference left of CVV (common real-card back print)
        String last4 = VaultEntry.digitsOnly(number);
        if (last4.length() >= 4) {
            monoPaint.setTypeface(Typeface.create(Typeface.MONOSPACE, Typeface.BOLD));
            monoPaint.setTextSize(Math.max(7.8f * dp, h * 0.036f));
            monoPaint.setColor(0x88334155);
            String l4s = last4.substring(last4.length() - 4);
            c.drawText(l4s, sigRight - monoPaint.measureText(l4s) - 6f * dp, sigTop + 10f * dp, monoPaint);
        }

        // 4. Holographic Silver Metallic Foil Globe Seal (bottom-left authentic card hologram!)
        float holoW = w * 0.165f;
        float holoH = holoW * 0.62f;
        float holoX = px;
        float holoY = h * 0.675f;
        drawHologramSticker(c, holoX, holoY, holoW, holoH);

        // 5. Realistic Back Fine Print Terms & Encryption Block beside Hologram
        float txtX = holoX + holoW + 10f * dp;
        float txtY = holoY + 5f * dp;
        float lineH = Math.max(7.6f * dp, h * 0.038f);
        textPaint.setTypeface(UiHelper.getFont(getContext(), 400));
        textPaint.setTextSize(Math.max(5.8f * dp, h * 0.027f));
        textPaint.setLetterSpacing(0.01f);
        textPaint.setColor(0xACCBD5E1);
        float maxFineW = w - txtX - px;
        c.drawText(ellipsize(Lang.tr(getContext(),
                "Encrypted on-device inside VaultPass (E2EE v" + VaultSession.getActiveFormatVersion() + " · AES-256-GCM).",
                "यह कार्ड VaultPass (E2EE v" + VaultSession.getActiveFormatVersion() + " · AES-256-GCM) में ऑफ़लाइन सुरक्षित है।",
                "આ કાર્ડ VaultPass (E2EE v" + VaultSession.getActiveFormatVersion() + " · AES-256-GCM) માં ઓફલાઇન સુરક્ષિત છે."),
                textPaint, maxFineW), txtX, txtY, textPaint);
        c.drawText(ellipsize(Lang.tr(getContext(),
                "Never share your Card Number, Expiry or CVV with unknown callers.",
                "अपना कार्ड नंबर, एक्सपायरी या CVV किसी अनजान व्यक्ति को न बताएँ।",
                "તમારો કાર્ડ નંબર, સમાપ્તિ કે CVV કોઈ અજાણી વ્યક્તિને ન આપો."),
                textPaint, maxFineW), txtX, txtY + lineH, textPaint);
        c.drawText(ellipsize(Lang.tr(getContext(),
                "Zero cloud upload  •  Protected by PBKDF2-HMAC-SHA256 (310K rounds).",
                "कोई क्लाउड अपलोड नहीं  •  PBKDF2-HMAC-SHA256 (310K राउंड) द्वारा सुरक्षित।",
                "ક્લાઉડ અપલોડ નહીં  •  PBKDF2-HMAC-SHA256 (310K રાઉન્ડ) થી સુરક્ષિત."),
                textPaint, maxFineW), txtX, txtY + lineH * 2f, textPaint);

        // 6. Bottom Hairline + Support/Brand Footer
        linePaint.setColor(0x28FFFFFF);
        linePaint.setStrokeWidth(0.6f * dp);
        c.drawLine(px, h * 0.855f, w - px, h * 0.855f, linePaint);

        textPaint.setTypeface(UiHelper.getFont(getContext(), 700));
        textPaint.setTextSize(Math.max(7.2f * dp, h * 0.032f));
        textPaint.setLetterSpacing(0.08f);
        textPaint.setColor(0xB8E2E8F0);
        String footLeft = (title.trim().isEmpty() ? "VAULTPASS SECURE CARD" : title.trim().toUpperCase(Locale.ROOT))
                + "  •  " + Lang.tr(getContext(), "TAP TO FLIP ↻", "पलटने को टैप ↻", "ફેરવવા ટૅપ ↻");
        c.drawText(ellipsize(footLeft, textPaint, w - px * 2 - 74f * dp), px, h * 0.928f, textPaint);
        drawNetworkMark(c, brand, w - px, h * 0.935f, false);
    }

    private void drawHologramSticker(Canvas c, float x, float y, float w, float h) {
        tmpRect.set(x, y, x + w, y + h);
        float shift = (lightX - 0.5f) * w * 0.45f;
        fillPaint.setShader(new LinearGradient(x + shift, y, x + w + shift, y + h,
                new int[]{0xDCE0F2FE, 0xFFF8FAFC, 0xDCD1FAE5, 0xDCFCE7F3, 0xDCFDE68A, 0xDCBFDBFE},
                new float[]{0f, 0.22f, 0.44f, 0.65f, 0.84f, 1f}, Shader.TileMode.CLAMP));
        c.drawRoundRect(tmpRect, h * 0.48f, h * 0.48f, fillPaint);
        fillPaint.setShader(null);

        // Etched hologram globe meridians inside oval seal
        c.save();
        tmpPath.reset();
        tmpPath.addRoundRect(tmpRect, h * 0.48f, h * 0.48f, Path.Direction.CW);
        c.clipPath(tmpPath);
        float cx = tmpRect.centerX(), cy = tmpRect.centerY(), r = h * 0.36f;
        linePaint.setColor(0x55334155);
        linePaint.setStrokeWidth(0.7f * dp);
        c.drawCircle(cx, cy, r, linePaint);
        c.drawOval(cx - r * 0.55f, cy - r, cx + r * 0.55f, cy + r, linePaint);
        c.drawLine(cx - r, cy, cx + r, cy, linePaint);
        c.drawLine(cx - r * 0.86f, cy - r * 0.45f, cx + r * 0.86f, cy - r * 0.45f, linePaint);
        c.drawLine(cx - r * 0.86f, cy + r * 0.45f, cx + r * 0.86f, cy + r * 0.45f, linePaint);
        c.restore();

        linePaint.setColor(0xAAFFFFFF);
        linePaint.setStrokeWidth(0.8f * dp);
        c.drawRoundRect(tmpRect, h * 0.48f, h * 0.48f, linePaint);
    }

    private void drawNetworkMark(Canvas c, String brand, float rightX, float baselineY, boolean allowPlaceholder) {
        if ("MASTERCARD".equals(brand)) {
            float cy = baselineY - 7f * dp;
            float rad = 11.5f * dp;
            // Authentic red + orange circles with blended center lens
            fillPaint.setShader(null);
            fillPaint.setColor(0xF0EB001B);
            c.drawCircle(rightX - rad - 13.5f * dp, cy, rad, fillPaint);
            fillPaint.setColor(0xE0F79E1B);
            c.drawCircle(rightX - rad, cy, rad, fillPaint);
            c.save();
            tmpPath.reset();
            tmpPath.addCircle(rightX - rad - 13.5f * dp, cy, rad, Path.Direction.CW);
            c.clipPath(tmpPath);
            fillPaint.setColor(0xF0FF5F00);
            c.drawCircle(rightX - rad, cy, rad, fillPaint);
            c.restore();
            return;
        }
        String label = "CARD".equals(brand) ? "" : brand;
        if (label.isEmpty()) {
            if (!allowPlaceholder) return;
            String ph = Lang.tr(getContext(), "NETWORK", "नेटवर्क", "નેટવર્ક");
            textPaint.setTypeface(UiHelper.getFont(getContext(), 700));
            textPaint.setTextSize(8.2f * dp);
            textPaint.setLetterSpacing(0.11f);
            float lw = textPaint.measureText(ph);
            tmpRect.set(rightX - lw - 14f * dp, baselineY - 16f * dp, rightX, baselineY + 3f * dp);
            fillPaint.setShader(null);
            fillPaint.setColor(0x18FFFFFF);
            c.drawRoundRect(tmpRect, 5f * dp, 5f * dp, fillPaint);
            linePaint.setColor(0x4DFFFFFF);
            linePaint.setStrokeWidth(0.85f * dp);
            linePaint.setPathEffect(new DashPathEffect(new float[]{3.5f * dp, 2.5f * dp}, 0));
            c.drawRoundRect(tmpRect, 5f * dp, 5f * dp, linePaint);
            linePaint.setPathEffect(null);
            textPaint.setColor(0xA6E2E8F0);
            c.drawText(ph, tmpRect.left + 7f * dp, baselineY - 3.5f * dp, textPaint);
            return;
        }
        if ("AMEX".equals(brand)) {
            textPaint.setTypeface(UiHelper.getFont(getContext(), 700));
            textPaint.setTextSize(10.5f * dp);
            textPaint.setLetterSpacing(0.08f);
            float lw = textPaint.measureText("AMEX");
            tmpRect.set(rightX - lw - 14f * dp, baselineY - 17f * dp, rightX, baselineY + 3f * dp);
            fillPaint.setShader(new LinearGradient(tmpRect.left, tmpRect.top, tmpRect.right, tmpRect.bottom,
                    new int[]{0xFF0EA5E9, 0xFF0369A1}, null, Shader.TileMode.CLAMP));
            c.drawRoundRect(tmpRect, 3.5f * dp, 3.5f * dp, fillPaint);
            fillPaint.setShader(null);
            linePaint.setColor(0xB8FFFFFF);
            linePaint.setStrokeWidth(0.9f * dp);
            c.drawRoundRect(tmpRect, 3.5f * dp, 3.5f * dp, linePaint);
            textPaint.setColor(0xFFFFFFFF);
            c.drawText("AMEX", tmpRect.left + 7f * dp, baselineY - 3.5f * dp, textPaint);
            return;
        }
        if ("RUPAY".equals(brand)) {
            textPaint.setTypeface(Typeface.create(Typeface.SANS_SERIF, Typeface.BOLD_ITALIC));
            textPaint.setTextSize(15f * dp);
            textPaint.setLetterSpacing(0.02f);
            float lw = textPaint.measureText("RuPay");
            textPaint.setColor(0xAA000000);
            c.drawText("RuPay", rightX - lw - 11f * dp, baselineY + 1f * dp, textPaint);
            textPaint.setColor(0xFFFFFFFF);
            c.drawText("RuPay", rightX - lw - 12f * dp, baselineY, textPaint);
            // Authentic dual orange/green RuPay velocity chevrons
            float ax = rightX - 9f * dp, ay = baselineY - 5f * dp;
            tmpPath.reset();
            tmpPath.moveTo(ax, ay - 6f * dp);
            tmpPath.lineTo(ax + 5f * dp, ay);
            tmpPath.lineTo(ax - 1f * dp, ay + 6f * dp);
            tmpPath.close();
            fillPaint.setShader(null);
            fillPaint.setColor(0xFFEA580C);
            c.drawPath(tmpPath, fillPaint);
            tmpPath.reset();
            tmpPath.moveTo(ax + 4f * dp, ay - 6f * dp);
            tmpPath.lineTo(ax + 9f * dp, ay);
            tmpPath.lineTo(ax + 3f * dp, ay + 6f * dp);
            tmpPath.close();
            fillPaint.setColor(0xFF16A34A);
            c.drawPath(tmpPath, fillPaint);
            textPaint.setTypeface(UiHelper.getFont(getContext(), 700));
            return;
        }
        // VISA / DISCOVER metallic wordmarks
        textPaint.setTypeface(Typeface.create(Typeface.SANS_SERIF,
                "VISA".equals(brand) ? Typeface.BOLD_ITALIC : Typeface.BOLD));
        textPaint.setTextSize("VISA".equals(brand) ? 21f * dp : 13f * dp);
        textPaint.setLetterSpacing("VISA".equals(brand) ? 0.03f : 0.08f);
        float lw = textPaint.measureText(label);
        textPaint.setColor(0xAA000000);
        c.drawText(label, rightX - lw + 0.8f * dp, baselineY + 1.1f * dp, textPaint);
        textPaint.setShader(new LinearGradient(rightX - lw, baselineY - 16f * dp, rightX, baselineY,
                "DISCOVER".equals(brand)
                        ? new int[]{0xFFFFFFFF, 0xFFFDBA74, 0xFFFFFFFF}
                        : new int[]{0xFFFFFFFF, 0xFFE2E8F0, 0xFFFFFFFF},
                null, Shader.TileMode.CLAMP));
        c.drawText(label, rightX - lw, baselineY, textPaint);
        textPaint.setShader(null);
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

    /** Swipeable machined-metal card tile for Vault Home Card Wallet Carousel (last 4 digits only!). */
    public static View createWalletTile(Context ctx, VaultEntry entry) {
        final int idx = entry == null ? 0 : Math.floorMod(entry.cardColorIndex, PALETTES.length);
        final int[] pal = paletteFor(idx);
        final boolean platinum = pal[5] == 1;
        final float d = ctx.getResources().getDisplayMetrics().density;
        final String bank = entry == null ? "BANK" : entry.displayTitle().toUpperCase(Locale.ROOT);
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
                clip.addRoundRect(0, 0, w, h, 12f * d, 12f * d, Path.Direction.CW);
                c.save();
                c.clipPath(clip);
                // Dense brushed metal grain
                p.setStyle(Paint.Style.STROKE);
                p.setStrokeWidth(0.75f * d);
                p.setColor(0x16FFFFFF);
                for (float y = 2f * d; y < h; y += 2.6f * d) {
                    c.drawLine(0, y, w, y, p);
                }
                // Anisotropic specular diagonal band
                p.setStyle(Paint.Style.FILL);
                p.setShader(new LinearGradient(0, 0, w * 0.9f, h,
                        new int[]{Color.TRANSPARENT, 0x22FFFFFF, Color.TRANSPARENT, 0x18000000},
                        new float[]{0f, 0.4f, 0.62f, 1f}, Shader.TileMode.CLAMP));
                c.drawRect(0, 0, w, h, p);
                p.setShader(null);

                // Subtle pinstripe
                if (idx == 0 || idx == 5) {
                    p.setStyle(Paint.Style.STROKE);
                    p.setColor(idx == 5 ? 0x36FDE68A : 0x24CBD5E1);
                    c.drawRoundRect(5f * d, 5f * d, w - 5f * d, h - 5f * d, 8f * d, 8f * d, p);
                    p.setStyle(Paint.Style.FILL);
                }

                float px = 12f * d;
                tp.setTypeface(UiHelper.getFont(ctx, 700));
                tp.setTextSize(10.5f * d);
                tp.setLetterSpacing(0.05f);
                tp.setColor(0xF8F8FAFC);
                c.drawText(ellipsize(bank, tp, w - px * 2 - 42f * d), px, 21f * d, tp);

                if (!"CARD".equals(brand)) {
                    tp.setTextSize(9f * d);
                    tp.setColor("RUPAY".equals(brand) ? 0xFFFDE68A : 0xE2FFFFFF);
                    String brShort = "MASTERCARD".equals(brand) ? "MC" : brand;
                    c.drawText(brShort, w - px - tp.measureText(brShort), 21f * d, tp);
                }

                // Multi-pad miniature metallic EMV chip
                float cx = px, cy = 34f * d, cw = 26f * d, ch = 19f * d;
                p.setShader(new LinearGradient(cx, cy, cx + cw, cy + ch,
                        platinum ? new int[]{0xFFF8FAFC, 0xFF94A3B8} : new int[]{0xFFFFF3C4, 0xFFC89B3C},
                        null, Shader.TileMode.CLAMP));
                rf.set(cx, cy, cx + cw, cy + ch);
                c.drawRoundRect(rf, 3.5f * d, 3.5f * d, p);
                p.setShader(null);
                p.setStyle(Paint.Style.STROKE);
                p.setColor(platinum ? 0x88334155 : 0x99593E0E);
                p.setStrokeWidth(0.7f * d);
                c.drawLine(cx + cw * 0.34f, cy, cx + cw * 0.34f, cy + ch, p);
                c.drawLine(cx + cw * 0.66f, cy, cx + cw * 0.66f, cy + ch, p);
                c.drawLine(cx, cy + ch * 0.5f, cx + cw, cy + ch * 0.5f, p);
                p.setStyle(Paint.Style.FILL);

                tp.setTextSize(8f * d);
                tp.setLetterSpacing(0.1f);
                String tag = exp ? Lang.tr(ctx, "EXPIRED", "समाप्त", "સમાપ્ત") : kind;
                tp.setColor(exp ? 0xFFFCA5A5 : 0xCCCBD5E1);
                c.drawText(tag, w - px - tp.measureText(tag), 47f * d, tp);

                // Embossed masked last-4 digits
                mp.setTypeface(Typeface.create(Typeface.MONOSPACE, Typeface.BOLD));
                mp.setTextSize(13f * d);
                mp.setColor(0xD8000000);
                c.drawText(last4, px + 0.6f * d, h - 15f * d + 1f * d, mp);
                mp.setColor(0xFFFFFFFF);
                c.drawText(last4, px, h - 15f * d, mp);
                c.restore();
            }
        };
        GradientDrawable gd = new GradientDrawable(
                GradientDrawable.Orientation.TL_BR,
                new int[]{pal[0], pal[1], pal[2]});
        gd.setCornerRadius(12f * d);
        gd.setStroke(Math.max(1, Math.round(1.2f * d)), 0x70E2E8F0);
        v.setBackground(gd);
        v.setElevation(7f * d);
        v.setClickable(true);
        v.setFocusable(true);
        AnimHelper.attachPressBounce(v, 0.95f);
        return v;
    }

    /** Compact rounded textured metallic mini-card thumbnail for Vault Home rows & Pinned pills. */
    public static View createMiniCard(Context ctx, VaultEntry entry, int widthDp, int heightDp) {
        final int idx = entry == null ? 0 : Math.floorMod(entry.cardColorIndex, PALETTES.length);
        final int[] pal = paletteFor(idx);
        final boolean platinum = pal[5] == 1;
        final float d = ctx.getResources().getDisplayMetrics().density;
        View v = new View(ctx) {
            private final Paint p = new Paint(Paint.ANTI_ALIAS_FLAG);
            private final RectF rf = new RectF();
            @Override protected void onDraw(Canvas c) {
                int w = getWidth(), h = getHeight();
                if (w <= 0 || h <= 0) return;
                p.setStyle(Paint.Style.STROKE);
                p.setStrokeWidth(0.7f * d);
                p.setColor(0x20FFFFFF);
                for (float y = 2f * d; y < h; y += 2.6f * d) {
                    c.drawLine(0, y, w, y, p);
                }
                p.setStyle(Paint.Style.FILL);
                p.setColor(platinum ? 0xFFE2E8F0 : 0xFFE9C46A);
                rf.set(w * 0.14f, h * 0.34f, w * 0.39f, h * 0.62f);
                c.drawRoundRect(rf, 1.5f * d, 1.5f * d, p);
                p.setColor(0x88FFFFFF);
                rf.set(w * 0.14f, h * 0.18f, w * 0.86f, h * 0.24f);
                c.drawRoundRect(rf, 1f * d, 1f * d, p);
                p.setColor(0xF0FFFFFF);
                float cy = h * 0.78f;
                float r = Math.max(0.9f * d, h * 0.052f);
                for (int i = 0; i < 4; i++) {
                    c.drawCircle(w * (0.50f + i * 0.11f), cy, r, p);
                }
            }
        };
        GradientDrawable gd = new GradientDrawable(
                GradientDrawable.Orientation.TL_BR,
                new int[]{pal[0], pal[1], pal[2]});
        gd.setCornerRadius(6f * d);
        gd.setStroke(Math.max(1, Math.round(0.9f * d)), 0x66FFFFFF);
        v.setBackground(gd);
        v.setMinimumWidth(Math.round(widthDp * d));
        v.setMinimumHeight(Math.round(heightDp * d));
        return v;
    }

    /** Creates a textured circular swatch preview for the metallic finish picker. */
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
                p.setStrokeWidth(0.85f * d);
                p.setColor(0x40FFFFFF);
                for (float y = 2f * d; y < h; y += 3.2f * d) {
                    c.drawLine(0, y, w, y, p);
                }
                if (idx == 0) {
                    p.setColor(0x38CBD5E1);
                    c.drawCircle(w * 0.5f, h * 0.5f, rad - 3.5f * d, p);
                } else if (idx == 1 || idx == 2) {
                    for (int k = 1; k <= 3; k++) c.drawCircle(w * 0.85f, h * 0.15f, k * 7f * d, p);
                } else if (idx == 3) {
                    for (float x = -h; x < w + h; x += 7f * d) {
                        c.drawLine(x, 0, x + h, h, p);
                        c.drawLine(x + h, 0, x, h, p);
                    }
                } else if (idx == 4) {
                    p.setStyle(Paint.Style.FILL);
                    p.setColor(0x34FFFFFF);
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
