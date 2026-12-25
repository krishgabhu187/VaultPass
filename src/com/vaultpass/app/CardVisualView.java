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
import android.graphics.PathMeasure;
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
 * Photorealistic ISO/IEC 7810 ID-1 (1.586:1) physical metallic Credit / Debit Card view
 * featuring 9 bespoke luxury card themes (5 inspired directly by user's reference photos
 * + 4 original signature editions):
 *  0. Cosmic Blue-Violet Silk   (photo 1 — royal blue/violet silk waves, diagonal glass split, silver world-map foil)
 *  1. Black & Gold Glitter      (photos 2/3 — matte jet-black, liquid gold ribbons & sparkling 24K gold glitter wave)
 *  2. Noir Art-Deco Fan         (photo 4 — obsidian black, overlapping concentric teal/silver fan scales front & back)
 *  3. Amber Priority Metal      (photo 5 — geometric dark shards, gold numbers, vertical PRIORITY bar, amber mag-stripe + barcode)
 *  4. Obsidian Magenta Aurora   (photo 6 — pitch black, crimson/magenta/violet silk smoke waves, silver world-map foil)
 *  5. Cyber Hex Carbon          (original — machined CNC hexagonal honeycomb mesh + cyan/emerald edge glow)
 *  6. Rose Gold Marble          (original — deep rosewood alloy with delicate champagne rose-gold marble veining)
 *  7. Arctic Frosted Titanium   (original — brushed gunmetal-silver steel with icy prismatic refraction)
 *  8. Royal Emerald Guilloche   (original — private-bank emerald rosette guilloche + gold border pinstripe)
 *
 * All complex textures are rendered once into an offscreen cached Bitmap for silky 120Hz-ready motion.
 */
public final class CardVisualView extends View {

    public static final int[][] PALETTES = {
            // {startColor, midColor, endColor, glowColor, rimAccent, chipMode(0=gold,1=platinum)}
            {0xFF0A49D6, 0xFF28168E, 0xFF5B12B8, 0x5260A5FA, 0xFFA78BFA, 0}, // 0 Cosmic Blue-Violet Silk
            {0xFF19191B, 0xFF0D0E10, 0xFF050506, 0x4DF59E0B, 0xFFFDE68A, 0}, // 1 Black & Gold Glitter
            {0xFF121A1F, 0xFF0A0F13, 0xFF050709, 0x4238BDF8, 0xFF67E8F9, 0}, // 2 Noir Art-Deco Fan
            {0xFF18181A, 0xFF0E0E10, 0xFF060607, 0x48F59E0B, 0xFFF59E0B, 0}, // 3 Amber Priority Metal
            {0xFF180814, 0xFF0B050B, 0xFF040205, 0x55E879F9, 0xFFF472B6, 0}, // 4 Obsidian Magenta Aurora
            {0xFF14242E, 0xFF0C151D, 0xFF060A0F, 0x4D2DD4BF, 0xFF5EEAD4, 1}, // 5 Cyber Hex Carbon (NEW)
            {0xFF421A26, 0xFF240D15, 0xFF10060A, 0x4AFBCFE8, 0xFFFDA4AF, 0}, // 6 Rose Gold Marble (NEW)
            {0xFF334155, 0xFF1E293B, 0xFF0F172A, 0x3CE2E8F0, 0xFFE2E8F0, 1}, // 7 Arctic Frosted Titanium
            {0xFF0D5B44, 0xFF06382B, 0xFF031C16, 0x4834D399, 0xFFFDE68A, 0}, // 8 Royal Emerald Guilloche (NEW)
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
    private int colorIndex = 1;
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
        this.cornerRadiusPx = 14f * dp; // Authentic ISO 7810 ID-1 3.18mm bank-card curve
        this.touchSlop = ViewConfiguration.get(ctx).getScaledTouchSlop();
        setCameraDistance(16000f * dp);

        rimOuterPaint.setStyle(Paint.Style.STROKE);
        rimOuterPaint.setStrokeWidth(1.5f * dp);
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
        int idx = Math.floorMod(index, PALETTES.length);
        switch (idx) {
            case 0: return Lang.tr(ctx, "Cosmic Blue-Violet Silk", "कॉस्मिक ब्लू-वायलेट सिल्क", "કોસ્મિક બ્લૂ-વાયલેટ સિલ્ક");
            case 1: return Lang.tr(ctx, "Black & Gold Glitter", "ब्लैक एंड गोल्ड ग्लिटर", "બ્લેક એન્ડ ગોલ્ડ ગ્લિટર");
            case 2: return Lang.tr(ctx, "Noir Art-Deco Fan", "नॉयर आर्ट-डेको फ़ैन", "નોઇર આર્ટ-ડેકો ફેન");
            case 3: return Lang.tr(ctx, "Amber Priority Metal", "एम्बर प्रायोरिटी मेटल", "એમ્બર પ્રાયોરિટી મેટલ");
            case 4: return Lang.tr(ctx, "Obsidian Magenta Aurora", "मैजेंटा ऑरोरा सिल्क", "મેજેન્ટા ઓરોરા સિલ્ક");
            case 5: return Lang.tr(ctx, "Cyber Hex Carbon", "साइबर हेक्स कार्बन", "સાયબર હેક્સ કાર્બન");
            case 6: return Lang.tr(ctx, "Rose Gold Marble", "रोज़ गोल्ड मार्बल", "રોઝ ગોલ્ડ માર્બલ");
            case 7: return Lang.tr(ctx, "Arctic Frosted Titanium", "आर्कटिक टाइटेनियम", "આર્કટિક ટાઇટેનિયમ");
            default: return Lang.tr(ctx, "Royal Emerald Guilloche", "रॉयल एमरल्ड गियोश", "રોયલ એમરલ્ડ ગિયોશ");
        }
    }

    public void setOnFlipListener(OnFlipListener listener) { this.flipListener = listener; }
    public void setInteractiveFlip(boolean enabled) { this.interactiveFlip = enabled; setClickable(enabled); }
    public boolean isShowingBack() { return showingBack; }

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
        if (nextColor != this.colorIndex) { this.colorIndex = nextColor; this.cachedColor = -1; }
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
        if (nextColor != this.colorIndex) { this.colorIndex = nextColor; this.cachedColor = -1; }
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
        if (!flipping && this.showingBack == back) return;
        if (!animate || !AnimHelper.motionEnabled(getContext()) || getWidth() <= 0) {
            if (flipAnim != null) flipAnim.cancel();
            flipping = false;
            showingBack = back;
            setRotationY(0f); setRotationX(0f); setScaleX(1f); setScaleY(1f);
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
            setRotationY(0f); setScaleX(1f); setScaleY(1f);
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
            setScaleX(sc); setScaleY(sc);
            lightX = 0.78f - 0.45f * f;
        });
        first.addListener(new AnimatorListenerAdapter() {
            boolean cancelled = false;
            @Override public void onAnimationCancel(Animator a) { cancelled = true; flipping = false; setScaleX(1f); setScaleY(1f); }
            @Override public void onAnimationEnd(Animator a) {
                if (cancelled) return;
                showingBack = targetBack;
                setRotationY(-90f);
                invalidate();
                if (flipListener != null) flipListener.onFlipped(showingBack);
                ValueAnimator second = ValueAnimator.ofFloat(0f, 1f);
                second.setDuration(255);
                second.setInterpolator(new DecelerateInterpolator(1.85f));
                second.addUpdateListener(an -> {
                    float f = (Float) an.getAnimatedValue();
                    setRotationY(-90f + 90f * f);
                    float sc = 0.94f + 0.06f * f;
                    setScaleX(sc); setScaleY(sc);
                    lightX = 0.25f + 0.53f * f;
                });
                second.addListener(new AnimatorListenerAdapter() {
                    @Override public void onAnimationCancel(Animator an) { setRotationY(0f); setScaleX(1f); setScaleY(1f); flipping = false; }
                    @Override public void onAnimationEnd(Animator an) {
                        setRotationY(0f); setScaleX(1f); setScaleY(1f); lightX = 0.78f; flipping = false; playSheen();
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
        sheenAnim.addUpdateListener(a -> { sheenProgress = (Float) a.getAnimatedValue(); invalidate(); });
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
                downX = ev.getX(); downY = ev.getY(); downTime = ev.getEventTime(); draggingTilt = false;
                if (tiltResetAnim != null) tiltResetAnim.cancel();
                if (motion && !flipping && w > 0 && h > 0) applyTiltFromPoint(ev.getX(), ev.getY(), w, h);
                return true;
            case MotionEvent.ACTION_MOVE:
                if (Math.hypot(ev.getX() - downX, ev.getY() - downY) > touchSlop) {
                    draggingTilt = true;
                    if (getParent() != null) getParent().requestDisallowInterceptTouchEvent(true);
                }
                if (motion && !flipping && w > 0 && h > 0) applyTiltFromPoint(ev.getX(), ev.getY(), w, h);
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

    @Override public boolean performClick() { return super.performClick(); }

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
            lightX = 0.78f; lightY = 0.18f;
            if (!flipping) { setRotationX(0f); setRotationY(0f); }
            invalidate();
            return;
        }
        final float srX = getRotationX(), srY = getRotationY(), slX = lightX, slY = lightY;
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
        if (texBitmap != null) { texBitmap.recycle(); texBitmap = null; }
        cachedW = 0; cachedH = 0; cachedColor = -1;
    }

    @Override
    protected void onMeasure(int widthMeasureSpec, int heightMeasureSpec) {
        int w = MeasureSpec.getSize(widthMeasureSpec);
        if (w <= 0) w = Math.round(328f * dp);
        int h = Math.max(Math.round(176f * dp), Math.round(w / 1.586f));
        setMeasuredDimension(w, h);
    }

    private void ensureShadersAndTexture(int w, int h) {
        if (w == cachedW && h == cachedH && cachedColor == colorIndex && texBitmap != null) return;
        if (texBitmap != null) { texBitmap.recycle(); texBitmap = null; }
        cachedW = w; cachedH = h; cachedColor = colorIndex;
        int[] p = paletteFor(colorIndex);
        bgPaint.setShader(new LinearGradient(0, 0, w, h,
                new int[]{p[0], p[1], p[2]}, new float[]{0f, 0.5f, 1f}, Shader.TileMode.CLAMP));
        rimOuterPaint.setShader(new LinearGradient(0, 0, w, h,
                new int[]{0xC8FFFFFF, 0x3894A3B8, 0x80FFFFFF, 0x2A0F172A, 0xA6E2E8F0},
                new float[]{0f, 0.28f, 0.52f, 0.78f, 1f}, Shader.TileMode.CLAMP));
        rimInnerPaint.setShader(new LinearGradient(0, 0, w, h,
                new int[]{0x44FFFFFF, 0x10FFFFFF, 0x28FFFFFF},
                new float[]{0f, 0.5f, 1f}, Shader.TileMode.CLAMP));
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
            Random rng = new Random(3031L + index * 197L);

            switch (index) {
                case 0: // Photo 1: Cosmic Blue-Violet Silk Wave + crisp diagonal glass split
                    drawCosmicBlueVioletSilk(c, bw, bh, p);
                    drawDenseBrushedMetal(c, bw, bh, rng, 0.025f, false, p);
                    break;
                case 1: // Photos 2/3: Black & Gold Glitter Ribbon
                    drawBlackGoldGlitterWave(c, bw, bh, sd, rng, p);
                    drawDenseBrushedMetal(c, bw, bh, rng, 0.03f, false, p);
                    break;
                case 2: // Photo 4: Noir Art-Deco Fan Scales
                    drawArtDecoFanScales(c, bw, bh, sd, 0x4E5B8A9C, 0x227DD3FC, p);
                    drawDenseBrushedMetal(c, bw, bh, rng, 0.022f, false, p);
                    break;
                case 3: // Photo 5: Amber Priority Geometric Facets
                    drawPriorityGeoFacets(c, bw, bh, p);
                    drawDenseBrushedMetal(c, bw, bh, rng, 0.038f, false, p);
                    break;
                case 4: // Photo 6: Obsidian Magenta-Aurora Silk Smoke
                    drawMagentaAuroraSilk(c, bw, bh, p);
                    drawDenseBrushedMetal(c, bw, bh, rng, 0.024f, false, p);
                    break;
                case 5: // NEW Original: Cyber Hex Carbon Mesh
                    drawHexCarbonMesh(c, bw, bh, sd, 0x3638BDF8, 0x2210B981, p);
                    drawDenseBrushedMetal(c, bw, bh, rng, 0.035f, false, p);
                    break;
                case 6: // NEW Original: Rose Gold Marble Satin
                    drawRoseGoldMarble(c, bw, bh, sd, rng, p);
                    drawDenseBrushedMetal(c, bw, bh, rng, 0.028f, true, p);
                    break;
                case 7: // NEW Original: Arctic Frosted Titanium
                    drawDenseBrushedMetal(c, bw, bh, rng, 0.09f, false, p);
                    drawPrismEdgeWash(c, bw, bh, p);
                    break;
                default: // NEW Original: Royal Emerald Guilloche
                    drawDenseBrushedMetal(c, bw, bh, rng, 0.038f, false, p);
                    drawEmeraldRosetteGuilloche(c, bw, bh, sd, p);
                    break;
            }
            drawAnodizedGrain(c, bw, bh, rng, sd, p);
            return bmp;
        } catch (OutOfMemoryError ignored) {
            return null;
        }
    }

    /** Theme 0 (Photo 1): Deep electric blue/violet smooth silk folds + diagonal glossy split sheen. */
    private static void drawCosmicBlueVioletSilk(Canvas c, int w, int h, Paint p) {
        p.setShader(new RadialGradient(w * 0.25f, h * 0.12f, w * 0.65f,
                0xFF2563EB, Color.TRANSPARENT, Shader.TileMode.CLAMP));
        c.drawRect(0, 0, w, h, p);
        p.setShader(new RadialGradient(w * 0.85f, h * 0.85f, w * 0.72f,
                0xEE9333EA, Color.TRANSPARENT, Shader.TileMode.CLAMP));
        c.drawRect(0, 0, w, h, p);

        // Sweeping dark/violet silk wave folds across middle
        Path wave = new Path();
        wave.moveTo(0, h * 0.52f);
        wave.cubicTo(w * 0.28f, h * 0.20f, w * 0.58f, h * 0.78f, w, h * 0.34f);
        wave.lineTo(w, h);
        wave.lineTo(0, h);
        wave.close();
        p.setShader(new LinearGradient(0, h * 0.25f, w, h,
                new int[]{0x706D28D9, 0xCC1E1B4B, 0xAA7E22CE, 0xEE4C1D95},
                new float[]{0f, 0.38f, 0.72f, 1f}, Shader.TileMode.CLAMP));
        c.drawPath(wave, p);

        Path wave2 = new Path();
        wave2.moveTo(0, h * 0.74f);
        wave2.cubicTo(w * 0.35f, h * 0.36f, w * 0.65f, h * 0.96f, w, h * 0.58f);
        wave2.lineTo(w, h);
        wave2.lineTo(0, h);
        wave2.close();
        p.setShader(new LinearGradient(0, h * 0.45f, w, h,
                new int[]{0xAA3B82F6, 0xCC7C3AED, 0xEE1D4ED8}, null, Shader.TileMode.CLAMP));
        c.drawPath(wave2, p);

        // Crisp iconic diagonal glass split reflection right across center
        Path split = new Path();
        split.moveTo(w * 0.62f, 0);
        split.lineTo(w, 0);
        split.lineTo(w, h);
        split.lineTo(w * 0.14f, h);
        split.close();
        p.setShader(new LinearGradient(w * 0.2f, 0, w * 0.78f, h,
                new int[]{0x28FFFFFF, 0x0AFFFFFF, 0x16000000}, null, Shader.TileMode.CLAMP));
        c.drawPath(split, p);
        p.setShader(null);
        p.setStyle(Paint.Style.STROKE);
        p.setStrokeWidth(1.5f);
        p.setColor(0x38FFFFFF);
        c.drawLine(w * 0.62f, 0, w * 0.14f, h, p);
        p.setStyle(Paint.Style.FILL);
    }

    /** Theme 1 (Photos 2 & 3): Matte jet-black + sweeping liquid gold ribbons & dense sparkling glitter wave. */
    private static void drawBlackGoldGlitterWave(Canvas c, int w, int h, float sd, Random rng, Paint p) {
        // Subtle dark layered satin hills
        Path darkWave = new Path();
        darkWave.moveTo(0, h * 0.22f);
        darkWave.cubicTo(w * 0.28f, h * 0.04f, w * 0.48f, h * 0.42f, w, h * 0.18f);
        darkWave.lineTo(w, h); darkWave.lineTo(0, h); darkWave.close();
        p.setShader(new LinearGradient(0, 0, w, h, 0xFF1F2023, 0xFF070709, Shader.TileMode.CLAMP));
        c.drawPath(darkWave, p);

        // Crisp diagonal glossy split pane across black surface
        Path gloss = new Path();
        gloss.moveTo(w * 0.6f, 0); gloss.lineTo(w, 0); gloss.lineTo(w, h); gloss.lineTo(w * 0.18f, h); gloss.close();
        p.setShader(new LinearGradient(w * 0.2f, 0, w * 0.8f, h,
                new int[]{0x14FFFFFF, 0x04FFFFFF, Color.TRANSPARENT}, null, Shader.TileMode.CLAMP));
        c.drawPath(gloss, p);
        p.setShader(null);

        // Thin sweeping liquid gold hairline ribbons
        p.setStyle(Paint.Style.STROKE);
        Path r1 = new Path();
        r1.moveTo(0, h * 0.72f);
        r1.cubicTo(w * 0.36f, h * 0.88f, w * 0.56f, h * 0.28f, w * 1.04f, h * 0.46f);
        p.setStrokeWidth(2.6f * sd);
        p.setShader(new LinearGradient(0, h * 0.4f, w, h * 0.8f,
                new int[]{0xFF8C6218, 0xFFFDE68A, 0xFFD4AF37, 0xFFFFF7CC, 0xFF92600E}, null, Shader.TileMode.CLAMP));
        c.drawPath(r1, p);

        Path r2 = new Path();
        r2.moveTo(w * 0.08f, h * 0.96f);
        r2.cubicTo(w * 0.42f, h * 0.78f, w * 0.65f, h * 0.32f, w * 1.05f, h * 0.56f);
        p.setStrokeWidth(1.2f * sd);
        c.drawPath(r2, p);

        // Broad sweeping metallic champagne silk ribbon
        Path wideRib = new Path();
        wideRib.moveTo(w * 0.52f, h);
        wideRib.cubicTo(w * 0.66f, h * 0.72f, w * 0.82f, h * 0.48f, w, h * 0.64f);
        wideRib.lineTo(w, h * 0.84f);
        wideRib.cubicTo(w * 0.82f, h * 0.68f, w * 0.70f, h * 0.82f, w * 0.62f, h);
        wideRib.close();
        p.setStyle(Paint.Style.FILL);
        p.setShader(new LinearGradient(w * 0.5f, h * 0.5f, w, h,
                new int[]{0xFF6B4C11, 0xFFE9C46A, 0xFFFFF3C4, 0xFFAA7C1E}, null, Shader.TileMode.CLAMP));
        c.drawPath(wideRib, p);

        // Dense sparkling 24K gold GLITTER dust stream along sweeping arc!
        Path glitterCenter = new Path();
        glitterCenter.moveTo(w * 0.24f, h * 1.02f);
        glitterCenter.cubicTo(w * 0.50f, h * 0.84f, w * 0.68f, h * 0.52f, w * 1.02f, h * 0.60f);
        PathMeasure pm = new PathMeasure(glitterCenter, false);
        float len = pm.getLength();
        float[] pos = new float[2];
        p.setShader(null);
        int[] gCols = {0xFFFFF7CC, 0xFFFDE047, 0xFFF59E0B, 0xFFD97706, 0xFFB45309, 0xFFFFFFFF};
        for (int i = 0; i < 680; i++) {
            float t = rng.nextFloat();
            pm.getPosTan(t * len, pos, null);
            float spread = (14f + 16f * (float) Math.sin(t * Math.PI)) * sd;
            float gx = pos[0] + (float) (rng.nextGaussian() * spread * 0.45f);
            float gy = pos[1] + (float) (rng.nextGaussian() * spread * 0.45f);
            float rad = (0.55f + rng.nextFloat() * 1.5f) * sd;
            int col = gCols[rng.nextInt(gCols.length)];
            p.setColor(Color.argb(145 + rng.nextInt(110), Color.red(col), Color.green(col), Color.blue(col)));
            c.drawCircle(gx, gy, rad, p);
        }
        // Subtle glow beneath glitter ribbon
        p.setStyle(Paint.Style.STROKE);
        p.setStrokeWidth(10f * sd);
        p.setColor(0x28FBBF24);
        c.drawPath(glitterCenter, p);
        p.setStyle(Paint.Style.FILL);
    }

    /** Theme 2 (Photo 4): Obsidian card covered with overlapping Art-Deco concentric fan scales! */
    private static void drawArtDecoFanScales(Canvas c, int w, int h, float sd, int col1, int col2, Paint p) {
        p.setShader(null);
        p.setStyle(Paint.Style.STROKE);
        float rOuter = Math.max(28f * sd, w * 0.088f);
        float stepX = rOuter * 1.58f;
        float stepY = rOuter * 0.80f;
        int rows = (int) (h / stepY) + 3;
        int cols = (int) (w / stepX) + 3;
        RectF oval = new RectF();
        for (int row = rows; row >= -1; row--) {
            float cy = row * stepY;
            float offsetX = (row % 2 == 0) ? 0f : stepX * 0.5f;
            for (int col = -1; col <= cols; col++) {
                float cx = col * stepX + offsetX;
                // Dark fill to layer fans cleanly like real peacock/scallop scales
                p.setStyle(Paint.Style.FILL);
                p.setColor(0xDD0B1115);
                c.drawCircle(cx, cy, rOuter, p);
                // 6 concentric metallic scallop arcs
                p.setStyle(Paint.Style.STROKE);
                for (int k = 1; k <= 6; k++) {
                    float rad = rOuter * (k / 6f);
                    p.setStrokeWidth((k == 6 ? 1.15f : 0.72f) * sd);
                    p.setColor(k == 6 ? col2 : col1);
                    oval.set(cx - rad, cy - rad, cx + rad, cy + rad);
                    c.drawArc(oval, 195f, 150f, false, p);
                }
                // Delicate fan spoke rays inside each scale
                p.setStrokeWidth(0.45f * sd);
                p.setColor(0x285B8A9C);
                for (int a = 210; a <= 330; a += 20) {
                    double rd = Math.toRadians(a);
                    c.drawLine(cx, cy, cx + (float) Math.cos(rd) * rOuter,
                            cy + (float) Math.sin(rd) * rOuter, p);
                }
            }
        }
        p.setStyle(Paint.Style.FILL);
    }

    /** Theme 3 (Photo 5): Matte black with glossy angled dark geometric shards. */
    private static void drawPriorityGeoFacets(Canvas c, int w, int h, Paint p) {
        p.setStyle(Paint.Style.FILL);
        Path shard = new Path();
        float[][] polys = {
                {0.02f, 0f, 0.24f, 0f, 0.14f, 1f, -0.06f, 1f},
                {0.26f, 0.12f, 0.48f, 0f, 0.56f, 0.58f, 0.36f, 0.68f},
                {0.44f, 0.50f, 0.64f, 0.40f, 0.74f, 1f, 0.52f, 1f},
                {0.62f, 0f, 0.86f, 0f, 0.78f, 0.65f, 0.54f, 0.65f},
                {0.18f, 0.56f, 0.36f, 0.46f, 0.42f, 1f, 0.22f, 1f},
        };
        int[] shadesTop = {0x26FFFFFF, 0x1EFFFFFF, 0x16FFFFFF, 0x24FFFFFF, 0x14FFFFFF};
        for (int i = 0; i < polys.length; i++) {
            float[] q = polys[i];
            shard.reset();
            shard.moveTo(q[0] * w, q[1] * h);
            shard.lineTo(q[2] * w, q[3] * h);
            shard.lineTo(q[4] * w, q[5] * h);
            shard.lineTo(q[6] * w, q[7] * h);
            shard.close();
            p.setShader(new LinearGradient(q[0] * w, q[1] * h, q[4] * w, q[5] * h,
                    shadesTop[i], 0x05000000, Shader.TileMode.CLAMP));
            c.drawPath(shard, p);
        }
        p.setShader(null);
    }

    /** Theme 4 (Photo 6): Pitch black + flowing crimson/magenta/violet translucent silk smoke waves. */
    private static void drawMagentaAuroraSilk(Canvas c, int w, int h, Paint p) {
        p.setStyle(Paint.Style.STROKE);
        // Layered translucent glowing S-curves creating realistic silk aurora smoke
        int[] cols = {0x2A9D174D, 0x36BE123C, 0x3AA21CAF, 0x326D28D9, 0x26EC4899, 0x20F43F5E};
        for (int i = 0; i < 24; i++) {
            float frac = i / 23f;
            Path curve = new Path();
            float yStart = h * (0.34f + frac * 0.48f);
            float yEnd = h * (0.04f + frac * 0.34f);
            curve.moveTo(-w * 0.08f, yStart);
            curve.cubicTo(
                    w * (0.28f + frac * 0.08f), h * (0.08f + frac * 0.25f),
                    w * (0.62f - frac * 0.05f), h * (0.72f - frac * 0.28f),
                    w * 1.08f, yEnd);
            p.setStrokeWidth((12f + (i % 4) * 7f) * (h / 200f));
            p.setColor(cols[i % cols.length]);
            c.drawPath(curve, p);
        }
        p.setStyle(Paint.Style.FILL);
        p.setShader(new RadialGradient(w * 0.85f, h * 0.2f, w * 0.55f,
                0x44DB2777, Color.TRANSPARENT, Shader.TileMode.CLAMP));
        c.drawRect(0, 0, w, h, p);
        p.setShader(new RadialGradient(w * 0.14f, h * 0.78f, w * 0.52f,
                0x48E11D48, Color.TRANSPARENT, Shader.TileMode.CLAMP));
        c.drawRect(0, 0, w, h, p);
        p.setShader(null);
    }

    /** Theme 5 (NEW Original): Precision CNC hexagonal honeycomb carbon mesh with cyan-emerald tint. */
    private static void drawHexCarbonMesh(Canvas c, int w, int h, float sd, int col1, int col2, Paint p) {
        p.setStyle(Paint.Style.STROKE);
        float rad = Math.max(10f * sd, w * 0.032f);
        float dx = rad * 1.5f;
        float dy = rad * (float) Math.sqrt(3.0);
        Path hex = new Path();
        for (int col = -1; col <= (int) (w / dx) + 2; col++) {
            float cx = col * dx;
            float yOff = (col % 2 == 0) ? 0f : dy * 0.5f;
            for (int row = -1; row <= (int) (h / dy) + 2; row++) {
                float cy = row * dy + yOff;
                hex.reset();
                for (int k = 0; k < 6; k++) {
                    double a = Math.toRadians(60 * k);
                    float hx = cx + (float) Math.cos(a) * (rad * 0.92f);
                    float hy = cy + (float) Math.sin(a) * (rad * 0.92f);
                    if (k == 0) hex.moveTo(hx, hy); else hex.lineTo(hx, hy);
                }
                hex.close();
                p.setStrokeWidth(0.9f * sd);
                p.setColor((col + row) % 3 == 0 ? col1 : 0x24FFFFFF);
                c.drawPath(hex, p);
                if ((col * 7 + row * 13) % 11 == 0) {
                    p.setStyle(Paint.Style.FILL);
                    p.setColor(col2);
                    c.drawPath(hex, p);
                    p.setStyle(Paint.Style.STROKE);
                }
            }
        }
        p.setStyle(Paint.Style.FILL);
    }

    /** Theme 6 (NEW Original): Deep rosewood alloy with delicate liquid rose-gold marble veins. */
    private static void drawRoseGoldMarble(Canvas c, int w, int h, float sd, Random rng, Paint p) {
        p.setShader(new RadialGradient(w * 0.8f, h * 0.2f, w * 0.7f,
                0x55BE185D, Color.TRANSPARENT, Shader.TileMode.CLAMP));
        c.drawRect(0, 0, w, h, p);
        p.setShader(null);
        p.setStyle(Paint.Style.STROKE);
        Path vein = new Path();
        for (int v = 0; v < 9; v++) {
            vein.reset();
            float x = rng.nextFloat() * w * 0.3f - w * 0.1f;
            float y = h * (0.12f + v * 0.11f);
            vein.moveTo(x, y);
            for (int seg = 1; seg <= 6; seg++) {
                x += w * 0.20f;
                y += (rng.nextFloat() - 0.45f) * h * 0.28f;
                vein.lineTo(x, y);
            }
            p.setStrokeWidth((v % 3 == 0 ? 1.8f : 0.75f) * sd);
            p.setShader(new LinearGradient(0, 0, w, h,
                    new int[]{0x55FBCFE8, 0xCCFCE7F3, 0xAAFDA4AF, 0x44F472B6}, null, Shader.TileMode.CLAMP));
            c.drawPath(vein, p);
        }
        p.setShader(null);
        p.setStyle(Paint.Style.FILL);
    }

    /** Theme 7 (NEW Original): Raw frosted titanium with crisp prismatic silver refraction. */
    private static void drawPrismEdgeWash(Canvas c, int w, int h, Paint p) {
        p.setShader(new LinearGradient(0, 0, w, h,
                new int[]{0x1C38BDF8, 0x18FFFFFF, 0x1AC084FC, 0x16FBBF24, Color.TRANSPARENT},
                new float[]{0f, 0.3f, 0.56f, 0.8f, 1f}, Shader.TileMode.CLAMP));
        c.drawRect(0, 0, w, h, p);
        p.setShader(null);
    }

    /** Theme 8 (NEW Original): Private-bank emerald geometric rosette guilloche. */
    private static void drawEmeraldRosetteGuilloche(Canvas c, int w, int h, float sd, Paint p) {
        p.setStyle(Paint.Style.STROKE);
        float cx = w * 0.78f, cy = h * 0.50f;
        for (int i = 0; i < 16; i++) {
            c.save();
            c.rotate(i * (180f / 16f), cx, cy);
            p.setStrokeWidth(0.75f * sd);
            p.setColor(i % 2 == 0 ? 0x2DFDE68A : 0x266EE7B7);
            c.drawOval(cx - w * 0.34f, cy - h * 0.16f, cx + w * 0.34f, cy + h * 0.16f, p);
            c.restore();
        }
        p.setStyle(Paint.Style.FILL);
    }

    private static void drawDenseBrushedMetal(Canvas c, int w, int h, Random rng, float strength, boolean diag, Paint p) {
        p.setShader(null);
        p.setStyle(Paint.Style.STROKE);
        int lines = diag ? Math.min(280, w / 2) : Math.min(340, h);
        for (int i = 0; i < lines; i++) {
            boolean bright = rng.nextBoolean();
            int alpha = Math.round((0.15f + rng.nextFloat() * 0.85f) * strength * 255f);
            p.setColor(Color.argb(alpha, bright ? 255 : 0, bright ? 255 : 0, bright ? 255 : 0));
            p.setStrokeWidth(0.6f + rng.nextFloat() * 0.8f);
            if (diag) {
                float x = rng.nextFloat() * (w + h) - h * 0.5f;
                c.drawLine(x, 0, x + h * 0.5f, h, p);
            } else {
                float y = (i / (float) lines) * h + (rng.nextFloat() - 0.5f) * 2.0f;
                c.drawLine(0, y, w, y + (rng.nextFloat() - 0.5f) * 1.0f, p);
            }
        }
        p.setStyle(Paint.Style.FILL);
    }

    private static void drawAnodizedGrain(Canvas c, int w, int h, Random rng, float sd, Paint p) {
        p.setShader(null);
        p.setStyle(Paint.Style.FILL);
        int dots = Math.min(2600, (w * h) / 130);
        float pxSz = Math.max(1f, 0.8f * sd);
        for (int i = 0; i < dots; i++) {
            int a = 5 + rng.nextInt(15);
            p.setColor(rng.nextBoolean() ? Color.argb(a, 255, 255, 255) : Color.argb(a, 0, 0, 0));
            float x = rng.nextFloat() * w, y = rng.nextFloat() * h;
            c.drawRect(x, y, x + pxSz, y + pxSz, p);
        }
    }

    @Override
    protected void onDraw(Canvas c) {
        int w = getWidth(), h = getHeight();
        if (w <= 0 || h <= 0) return;

        ensureShadersAndTexture(w, h);
        int[] pal = paletteFor(colorIndex);
        float pad = 1.5f * dp;
        cardRect.set(pad, pad, w - pad, h - pad);

        clipPath.reset();
        clipPath.addRoundRect(cardRect, cornerRadiusPx, cornerRadiusPx, Path.Direction.CW);
        c.save();
        c.clipPath(clipPath);

        // 1. Alloy base gradient
        c.drawRect(cardRect, bgPaint);

        // 2. Bespoke offscreen-cached theme texture
        if (texBitmap != null && !texBitmap.isRecycled()) {
            c.drawBitmap(texBitmap, null, cardRect, texPaint);
        }

        // 3. Touch-tracked anisotropic metallic reflection band
        float bx = w * (0.12f + lightX * 0.76f);
        bandPaint.setShader(new LinearGradient(bx - w * 0.44f, 0, bx + w * 0.44f, h * 0.88f,
                new int[]{Color.TRANSPARENT, 0x0AFFFFFF, 0x22FFFFFF, 0x06FFFFFF, 0x14000000, Color.TRANSPARENT},
                new float[]{0f, 0.25f, 0.46f, 0.62f, 0.8f, 1f}, Shader.TileMode.CLAMP));
        c.drawRect(cardRect, bandPaint);

        // 4. Touch-tracked specular caustic glow
        glowPaint.setShader(new RadialGradient(w * lightX, h * lightY, w * 0.74f,
                pal[3], Color.TRANSPARENT, Shader.TileMode.CLAMP));
        c.drawRect(cardRect, glowPaint);

        // 5. Edge curvature vignette
        glowPaint.setShader(new RadialGradient(w * 0.5f, h * 0.45f, w * 0.86f,
                Color.TRANSPARENT, 0x36000000, Shader.TileMode.CLAMP));
        c.drawRect(cardRect, glowPaint);

        if (showingBack) {
            drawBack(c, w, h, pal);
        } else {
            drawFront(c, w, h, pal);
        }

        // 6. Animated crisp glare sweep on flip / reveal / swatch switch
        if (sheenProgress >= -0.35f && sheenProgress <= 1.35f) {
            float sx = sheenProgress * w;
            float sw = w * 0.30f;
            sheenPaint.setShader(new LinearGradient(sx - sw, 0, sx + sw, h * 0.75f,
                    new int[]{Color.TRANSPARENT, 0x1EFFFFFF, 0x52FFFFFF, 0x1AFFFFFF, Color.TRANSPARENT},
                    new float[]{0f, 0.32f, 0.5f, 0.68f, 1f}, Shader.TileMode.CLAMP));
            c.drawRect(cardRect, sheenPaint);
        }

        // 7. Inner recessed chamfer shadow + etched inner highlight
        c.drawRoundRect(pad + 1.5f * dp, pad + 1.5f * dp, w - pad - 1.5f * dp, h - pad - 1.5f * dp,
                cornerRadiusPx - 1.2f * dp, cornerRadiusPx - 1.2f * dp, rimGroovePaint);
        c.drawRoundRect(pad + 2.3f * dp, pad + 2.3f * dp, w - pad - 2.3f * dp, h - pad - 2.3f * dp,
                cornerRadiusPx - 2.0f * dp, cornerRadiusPx - 2.0f * dp, rimInnerPaint);
        c.restore();

        // 8. Outer CNC-chamfered metallic rim
        c.drawRoundRect(cardRect, cornerRadiusPx, cornerRadiusPx, rimOuterPaint);
    }

    private void drawFront(Canvas c, int w, int h, int[] pal) {
        boolean isPriority = colorIndex == 3;
        boolean hasWorldFoil = (colorIndex == 0 || colorIndex == 4);
        boolean isGoldText = isPriority || colorIndex == 1;
        boolean isPlatinumChip = pal[5] == 1;
        float rightEdge = isPriority ? (w * 0.878f) : w;
        float px = w * 0.068f;
        String brand = VaultEntry.detectCardBrand(number);

        // Theme 3 (Photo 5): Signature vertical Amber/Gold PRIORITY edge strip!
        if (isPriority) {
            fillPaint.setShader(new LinearGradient(rightEdge, 0, w, h,
                    new int[]{0xFFF59E0B, 0xFFD97706, 0xFFB45309}, null, Shader.TileMode.CLAMP));
            c.drawRect(rightEdge, 0, w, h, fillPaint);
            fillPaint.setShader(null);
            c.save();
            c.rotate(90f, rightEdge + (w - rightEdge) * 0.5f, h * 0.5f);
            textPaint.setTypeface(UiHelper.getFont(getContext(), 700));
            textPaint.setTextSize(Math.max(9.5f * dp, (w - rightEdge) * 0.34f));
            textPaint.setLetterSpacing(0.28f);
            textPaint.setColor(0xE0111113);
            String pri = "PRIORITY";
            c.drawText(pri, rightEdge + (w - rightEdge) * 0.5f - textPaint.measureText(pri) * 0.5f,
                    h * 0.5f + textPaint.getTextSize() * 0.36f, textPaint);
            c.restore();
        }

        // Theme 8 (Emerald Guilloche) & Theme 1 (Black & Gold) delicate perimeter pinstripe
        if (colorIndex == 8) {
            linePaint.setColor(0x42FDE68A);
            linePaint.setStrokeWidth(0.75f * dp);
            float inset = 8f * dp;
            c.drawRoundRect(inset, inset, w - inset, h - inset, 8f * dp, 8f * dp, linePaint);
        }

        // Top Left: Bank Name + Credit/Debit tier mark
        boolean hasCustomTitle = !title.trim().isEmpty();
        String bankStr = hasCustomTitle ? title.trim().toUpperCase(Locale.ROOT)
                : Lang.tr(getContext(), "BANK NAME", "बैंक नाम", "બેંક નામ");
        textPaint.setTypeface(colorIndex == 1
                ? Typeface.create(Typeface.SERIF, Typeface.BOLD)
                : UiHelper.getFont(getContext(), 700));
        textPaint.setTextSize(Math.min(16f * dp, w * 0.044f));
        textPaint.setLetterSpacing(hasCustomTitle ? 0.06f : 0.12f);
        float maxBankW = rightEdge - px * 2 - 96f * dp;
        String ellBank = ellipsize(bankStr, textPaint, maxBankW);
        textPaint.setColor(0x99000000);
        c.drawText(ellBank, px, h * 0.165f + 0.9f * dp, textPaint);
        textPaint.setColor(colorIndex == 1 ? 0xFFFDE68A : (hasCustomTitle ? 0xF8F8FAFC : 0xB8E2E8F0));
        c.drawText(ellBank, px, h * 0.165f, textPaint);

        textPaint.setTypeface(UiHelper.getFont(getContext(), 500));
        textPaint.setTextSize(Math.max(7.6f * dp, h * 0.04f));
        textPaint.setLetterSpacing(0.14f);
        textPaint.setColor(colorIndex == 1 ? 0xC8FDE68A : 0xBCE2E8F0);
        String tierStr = (VaultEntry.CARD_DEBIT.equalsIgnoreCase(cardKind)
                ? Lang.tr(getContext(), "DEBIT", "डेबिट", "ડેબિટ")
                : Lang.tr(getContext(), "CREDIT", "क्रेडिट", "ક્રેડિટ"))
                + "  •  " + (isPlatinumChip ? "PLATINUM" : "METAL");
        c.drawText(tierStr, px, h * 0.242f, textPaint);

        // Top Right: Network Logo / Placeholder (inside Priority edge!)
        drawNetworkMark(c, brand, rightEdge - px, h * 0.185f, true);

        // ISO-7816 Multi-Pad EMV Smart Chip
        float chipW = w * 0.140f;
        float chipH = chipW * 0.74f;
        float chipX = px + 2f * dp;
        float chipY = h * 0.34f;
        drawRealisticEmvChip(c, chipX, chipY, chipW, chipH, isPlatinumChip);

        // EMVCo Contactless NFC arcs beside chip
        float nfcX = chipX + chipW + w * 0.036f;
        float nfcY = chipY + chipH * 0.5f;
        linePaint.setStrokeWidth(Math.max(1.3f * dp, w * 0.0046f));
        for (int i = 1; i <= 4; i++) {
            float rad = (i * 0.011f + 0.003f) * w;
            tmpRect.set(nfcX - rad * 0.45f, nfcY - rad, nfcX + rad * 0.95f, nfcY + rad);
            linePaint.setColor(0x70000000);
            c.drawArc(tmpRect, -40, 80, false, linePaint);
            tmpRect.offset(0f, -0.5f * dp);
            linePaint.setColor(0xDCF1F5F9);
            c.drawArc(tmpRect, -40, 80, false, linePaint);
        }

        // Photos 1 & 6: Iconic silver World-Map Hologram foil plate right beside chip line!
        if (hasWorldFoil) {
            float wfW = w * 0.145f;
            float wfH = wfW * 0.64f;
            drawWorldMapFoil(c, rightEdge - px - wfW, chipY + (chipH - wfH) * 0.5f, wfW, wfH);
        }

        // Physically EMBOSSED Card Number
        String rawDigits = VaultEntry.digitsOnly(number);
        String dispNum;
        if (rawDigits.isEmpty()) dispNum = "••••  ••••  ••••  ••••";
        else if (revealed) dispNum = VaultEntry.formatCardNumber(rawDigits).replace(" ", "  ");
        else {
            String l4 = rawDigits.length() <= 4 ? rawDigits : rawDigits.substring(rawDigits.length() - 4);
            dispNum = "AMEX".equals(brand) ? ("••••  ••••••  •" + l4) : ("••••  ••••  ••••  " + l4);
        }
        monoPaint.setTypeface(Typeface.create(Typeface.MONOSPACE, Typeface.BOLD));
        float numSize = dispNum.length() > 24 ? w * 0.046f : (isPriority ? w * 0.052f : w * 0.057f);
        monoPaint.setTextSize(numSize);
        monoPaint.setLetterSpacing(0.05f);
        float availNumW = rightEdge - px * 2;
        float measured = monoPaint.measureText(dispNum);
        if (measured > availNumW && measured > 0) {
            monoPaint.setTextSize(numSize * (availNumW / measured) * 0.98f);
        }
        float numY = h * 0.655f;
        monoPaint.setShader(null);
        monoPaint.setColor(0xE0000000);
        c.drawText(dispNum, px + 0.9f * dp, numY + 1.45f * dp, monoPaint);
        monoPaint.setColor(0x5AFFFFFF);
        c.drawText(dispNum, px - 0.45f * dp, numY - 0.55f * dp, monoPaint);
        monoPaint.setShader(new LinearGradient(px, numY - numSize, px, numY + 4f * dp,
                isPriority
                        ? new int[]{0xFFFFF3C4, 0xFFF59E0B, 0xFFD97706, 0xFFFDE68A}
                        : (isGoldText
                                ? new int[]{0xFFFFFFFF, 0xFFFDE68A, 0xFFE2E8F0, 0xFFFFFFFF}
                                : new int[]{0xFFFFFFFF, 0xFFE2E8F0, 0xFF94A3B8, 0xFFF8FAFC}),
                new float[]{0f, 0.42f, 0.72f, 1f}, Shader.TileMode.CLAMP));
        c.drawText(dispNum, px, numY, monoPaint);
        monoPaint.setShader(null);

        if (revealed && rawDigits.length() >= 4) {
            monoPaint.setTextSize(Math.max(7.2f * dp, h * 0.038f));
            monoPaint.setLetterSpacing(0.08f);
            monoPaint.setColor(0x94CBD5E1);
            c.drawText(rawDigits.substring(0, 4), px, numY + h * 0.072f, monoPaint);
        }

        // Stacked "VALID THRU ▸ MM/YY"
        float expBlockX = isPriority ? (w * 0.45f) : (w * 0.54f);
        float expValY = h * 0.805f;
        textPaint.setTypeface(UiHelper.getFont(getContext(), 700));
        textPaint.setTextSize(Math.max(6.2f * dp, h * 0.031f));
        textPaint.setLetterSpacing(0.06f);
        textPaint.setColor(0xB8CBD5E1);
        c.drawText("VALID", expBlockX, expValY - 8.2f * dp, textPaint);
        c.drawText("THRU", expBlockX, expValY - 1.2f * dp, textPaint);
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
        monoPaint.setTextSize(Math.max(11.5f * dp, w * 0.04f));
        monoPaint.setLetterSpacing(0.06f);
        float exX = ax + 7f * dp;
        monoPaint.setColor(0xCC000000);
        c.drawText(expStr, exX + 0.6f * dp, expValY + 1.0f * dp, monoPaint);
        monoPaint.setColor(expired ? 0xFFFCA5A5 : 0xFFF8FAFC);
        c.drawText(expStr, exX, expValY, monoPaint);

        // Embossed Cardholder Name
        String holderStr = holder.trim().isEmpty()
                ? Lang.tr(getContext(), "CARDHOLDER NAME", "कार्ड धारक का नाम", "કાર્ડ ધારકનું નામ")
                : holder.trim().toUpperCase(Locale.ROOT);
        textPaint.setTypeface(UiHelper.getFont(getContext(), 700));
        textPaint.setTextSize(Math.max(10.5f * dp, w * 0.036f));
        textPaint.setLetterSpacing(0.1f);
        float holderY = h * 0.915f;
        String ellHolder = ellipsize(holderStr, textPaint, rightEdge - px * 2 - 66f * dp);
        textPaint.setColor(0xC8000000);
        c.drawText(ellHolder, px + 0.7f * dp, holderY + 1.1f * dp, textPaint);
        textPaint.setColor(0x48FFFFFF);
        c.drawText(ellHolder, px - 0.35f * dp, holderY - 0.4f * dp, textPaint);
        textPaint.setColor(holder.trim().isEmpty() ? 0x9AE2E8F0 : 0xF5F8FAFC);
        c.drawText(ellHolder, px, holderY, textPaint);

        textPaint.setTypeface(UiHelper.getFont(getContext(), 500));
        textPaint.setTextSize(Math.max(6.8f * dp, h * 0.033f));
        textPaint.setLetterSpacing(0.08f);
        textPaint.setColor(0x88E2E8F0);
        String hint = Lang.tr(getContext(), "FLIP ↻", "पलटें ↻", "ફેરવો ↻");
        c.drawText(hint, rightEdge - px - textPaint.measureText(hint), holderY, textPaint);
    }

    /** Crisp procedural silver world-map hologram plate matching Photos 1 & 6. */
    private void drawWorldMapFoil(Canvas c, float x, float y, float w, float h) {
        tmpRect.set(x, y, x + w, y + h);
        fillPaint.setShader(new LinearGradient(x, y, x + w, y + h,
                new int[]{0xFFE2E8F0, 0xFFF8FAFC, 0xFF94A3B8, 0xFFE2E8F0}, null, Shader.TileMode.CLAMP));
        c.drawRoundRect(tmpRect, 4.5f * dp, 4.5f * dp, fillPaint);
        fillPaint.setShader(null);
        // Subtle stylized silver continent silhouettes
        fillPaint.setColor(0x66475569);
        c.drawOval(x + w * 0.08f, y + h * 0.16f, x + w * 0.34f, y + h * 0.56f, fillPaint); // N. America
        c.drawOval(x + w * 0.22f, y + h * 0.52f, x + w * 0.36f, y + h * 0.88f, fillPaint); // S. America
        c.drawOval(x + w * 0.42f, y + h * 0.20f, x + w * 0.58f, y + h * 0.46f, fillPaint); // Europe
        c.drawOval(x + w * 0.44f, y + h * 0.42f, x + w * 0.62f, y + h * 0.82f, fillPaint); // Africa
        c.drawOval(x + w * 0.54f, y + h * 0.16f, x + w * 0.88f, y + h * 0.54f, fillPaint); // Asia
        c.drawOval(x + w * 0.72f, y + h * 0.62f, x + w * 0.90f, y + h * 0.84f, fillPaint); // Australia
        linePaint.setColor(0x88FFFFFF);
        linePaint.setStrokeWidth(0.75f * dp);
        c.drawRoundRect(tmpRect, 4.5f * dp, 4.5f * dp, linePaint);
    }

    private void drawRealisticEmvChip(Canvas c, float x, float y, float w, float h, boolean platinum) {
        float cr = Math.min(6f * dp, h * 0.19f);
        fillPaint.setShader(null);
        fillPaint.setColor(0x88000000);
        tmpRect.set(x - 1.1f * dp, y - 0.9f * dp, x + w + 1.1f * dp, y + h + 1.4f * dp);
        c.drawRoundRect(tmpRect, cr + 1f * dp, cr + 1f * dp, fillPaint);

        tmpRect.set(x, y, x + w, y + h);
        int[] gradCols = platinum
                ? new int[]{0xFFF8FAFC, 0xFFCBD5E1, 0xFF94A3B8, 0xFFE2E8F0, 0xFF64748B}
                : new int[]{0xFFFFF6CC, 0xFFE9C46A, 0xFFC89B3C, 0xFFF3D88C, 0xFF8C6218};
        fillPaint.setShader(new LinearGradient(x, y, x + w, y + h, gradCols,
                new float[]{0f, 0.28f, 0.54f, 0.78f, 1f}, Shader.TileMode.CLAMP));
        c.drawRoundRect(tmpRect, cr, cr, fillPaint);
        fillPaint.setShader(null);

        c.save();
        tmpPath.reset();
        tmpPath.addRoundRect(tmpRect, cr, cr, Path.Direction.CW);
        c.clipPath(tmpPath);
        chipLinePaint.setColor(platinum ? 0xAA334155 : 0xB8593E0E);
        chipLinePaint.setStrokeWidth(Math.max(0.85f * dp, w * 0.022f));
        float c1 = x + w * 0.31f, c2 = x + w * 0.69f;
        float r1 = y + h * 0.34f, r2 = y + h * 0.66f;
        c.drawLine(c1, y, c1, y + h, chipLinePaint);
        c.drawLine(c2, y, c2, y + h, chipLinePaint);
        c.drawLine(x, r1, c1, r1, chipLinePaint);
        c.drawLine(x, r2, c1, r2, chipLinePaint);
        c.drawLine(c2, r1, x + w, r1, chipLinePaint);
        c.drawLine(c2, r2, x + w, r2, chipLinePaint);
        c.drawLine(x + w * 0.5f, y, x + w * 0.5f, y + h * 0.25f, chipLinePaint);
        c.drawLine(x + w * 0.5f, y + h * 0.75f, x + w * 0.5f, y + h, chipLinePaint);
        c.drawRoundRect(x + w * 0.36f, y + h * 0.25f, x + w * 0.64f, y + h * 0.75f, h * 0.14f, h * 0.14f, chipLinePaint);
        fillPaint.setShader(new LinearGradient(x, y, x + w * 0.7f, y + h * 0.8f,
                new int[]{0x42FFFFFF, Color.TRANSPARENT, 0x22FFFFFF}, null, Shader.TileMode.CLAMP));
        c.drawRect(tmpRect, fillPaint);
        fillPaint.setShader(null);
        c.restore();

        linePaint.setColor(platinum ? 0x66FFFFFF : 0x78FFFBEB);
        linePaint.setStrokeWidth(0.7f * dp);
        c.drawRoundRect(tmpRect, cr, cr, linePaint);
    }

    private void drawBack(Canvas c, int w, int h, int[] pal) {
        boolean isPriority = colorIndex == 3;
        float px = w * 0.06f;

        // 1. Top micro-print above magnetic stripe
        textPaint.setTypeface(UiHelper.getFont(getContext(), 500));
        textPaint.setTextSize(Math.max(5.8f * dp, h * 0.028f));
        textPaint.setLetterSpacing(0.05f);
        textPaint.setColor(0xA6CBD5E1);
        c.drawText(Lang.tr(getContext(),
                "24×7 CARD SUPPORT  •  AUTHORIZED SIGNATURE  •  NOT VALID UNLESS SIGNED",
                "24×7 कार्ड सहायता  •  अधिकृत हस्ताक्षर  •  हस्ताक्षर बिना अमान्य",
                "24×7 કાર્ડ સહાય  •  અધિકૃત સહી  •  સહી વિના અમાન્ય"),
                px, h * 0.095f, textPaint);

        // 2. TRUE Edge-to-Edge Glossy Magnetic Stripe (Amber-Gold on Priority theme 3 per Photo 5; deep Hi-Co black on all others!)
        float magTop = h * 0.128f, magBot = h * 0.345f;
        fillPaint.setShader(new LinearGradient(0, magTop, 0, magBot,
                isPriority
                        ? new int[]{0xFFD97706, 0xFFF59E0B, 0xFFB45309, 0xFF92400E}
                        : new int[]{0xFF0A0C10, 0xFF020305, 0xFF141820, 0xFF05070B},
                new float[]{0f, 0.35f, 0.56f, 1f}, Shader.TileMode.CLAMP));
        c.drawRect(0, magTop, w, magBot, fillPaint);
        float sx = w * (0.15f + lightX * 0.7f);
        fillPaint.setShader(new LinearGradient(sx - w * 0.25f, magTop, sx + w * 0.25f, magBot,
                new int[]{Color.TRANSPARENT, 0x26FFFFFF, Color.TRANSPARENT}, null, Shader.TileMode.CLAMP));
        c.drawRect(0, magTop, w, magBot, fillPaint);
        fillPaint.setShader(null);
        linePaint.setStrokeWidth(0.7f * dp);
        linePaint.setColor(0x40FFFFFF);
        c.drawLine(0, magBot + 0.5f * dp, w, magBot + 0.5f * dp, linePaint);

        // 3. Anti-tamper Signature Strip + Crisp White CVV Box
        float sigTop = h * 0.425f, sigBot = h * 0.605f;
        float cvvW = w * 0.195f;
        float sigRight = w - px - cvvW - 3f * dp;
        tmpRect.set(px, sigTop, sigRight, sigBot);
        fillPaint.setColor(0xFFF1F5F9);
        c.drawRoundRect(tmpRect, 2.5f * dp, 2.5f * dp, fillPaint);

        c.save();
        c.clipRect(tmpRect);
        linePaint.setColor(0x3894A3B8);
        linePaint.setStrokeWidth(0.8f * dp);
        for (float x = px - 20f * dp; x < sigRight + 20f * dp; x += 9f * dp) {
            c.drawLine(x, sigTop, x + 12f * dp, sigBot, linePaint);
        }
        linePaint.setColor(0x243B82F6);
        for (float yy = sigTop + 5f * dp; yy < sigBot; yy += 6.5f * dp) {
            c.drawLine(px, yy, sigRight, yy, linePaint);
        }
        if (!holder.trim().isEmpty()) {
            textPaint.setTypeface(Typeface.create(Typeface.SERIF, Typeface.ITALIC));
            textPaint.setTextSize(Math.min(14.5f * dp, h * 0.072f));
            textPaint.setLetterSpacing(0.02f);
            textPaint.setColor(0xCC1E293B);
            c.drawText(ellipsize(holder.trim(), textPaint, tmpRect.width() - 16f * dp),
                    px + 10f * dp, sigBot - h * 0.055f, textPaint);
        }
        c.restore();

        textPaint.setTypeface(UiHelper.getFont(getContext(), 700));
        textPaint.setTextSize(Math.max(6f * dp, h * 0.028f));
        textPaint.setLetterSpacing(0.07f);
        textPaint.setColor(0xC0CBD5E1);
        c.drawText(Lang.tr(getContext(), "AUTHORIZED SIGNATURE", "अधिकृत हस्ताक्षर", "અધિકૃત સહી"),
                px, sigTop - 4f * dp, textPaint);

        tmpRect.set(sigRight + 3f * dp, sigTop, w - px, sigBot);
        fillPaint.setColor(0xFFFFFFFF);
        c.drawRoundRect(tmpRect, 2.5f * dp, 2.5f * dp, fillPaint);
        linePaint.setColor(0x44334155);
        linePaint.setStrokeWidth(0.8f * dp);
        c.drawRoundRect(tmpRect, 2.5f * dp, 2.5f * dp, linePaint);

        String brand = VaultEntry.detectCardBrand(number);
        int reqCvv = VaultEntry.expectedCvvLength(brand);
        String cleanCvv = VaultEntry.digitsOnly(cvv);
        String cvvDisp = cleanCvv.isEmpty() ? (reqCvv == 4 ? "••••" : "•••")
                : (revealed ? cleanCvv : (cleanCvv.length() == 4 ? "••••" : "•••"));
        monoPaint.setTypeface(Typeface.create(Typeface.MONOSPACE, Typeface.BOLD_ITALIC));
        monoPaint.setTextSize(Math.max(13f * dp, h * 0.08f));
        monoPaint.setLetterSpacing(0.1f);
        monoPaint.setColor(0xFF0F172A);
        c.drawText(cvvDisp, tmpRect.centerX() - monoPaint.measureText(cvvDisp) * 0.5f,
                tmpRect.centerY() + monoPaint.getTextSize() * 0.34f, monoPaint);

        textPaint.setColor(0xDCE2E8F0);
        String cvvLabel = "AMEX".equals(brand) ? "CID" : "CVV / CVC";
        c.drawText(cvvLabel, tmpRect.centerX() - textPaint.measureText(cvvLabel) * 0.5f, sigTop - 4f * dp, textPaint);

        String last4 = VaultEntry.digitsOnly(number);
        if (last4.length() >= 4) {
            monoPaint.setTypeface(Typeface.create(Typeface.MONOSPACE, Typeface.BOLD));
            monoPaint.setTextSize(Math.max(7.8f * dp, h * 0.036f));
            monoPaint.setColor(0x88334155);
            String l4s = last4.substring(last4.length() - 4);
            c.drawText(l4s, sigRight - monoPaint.measureText(l4s) - 6f * dp, sigTop + 10f * dp, monoPaint);
        }

        // 4. Priority Back Barcode (Photo 5!) OR Globe Hologram Foil Seal
        float holoW = w * 0.195f;
        float holoH = isPriority ? (h * 0.155f) : (w * 0.165f * 0.62f);
        float holoX = px, holoY = h * 0.665f;
        if (isPriority) {
            drawBackBarcode(c, holoX, holoY, holoW, holoH);
        } else {
            drawHologramSticker(c, holoX, holoY, w * 0.165f, holoH);
            holoW = w * 0.165f;
        }

        // 5. Realistic Back Fine Print Block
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
                "Zero cloud upload  •  Protected by PBKDF2-HMAC-SHA256 (600K rounds).",
                "कोई क्लाउड अपलोड नहीं  •  PBKDF2-HMAC-SHA256 (600K राउंड) द्वारा सुरक्षित।",
                "ક્લાઉડ અપલોડ નહીં  •  PBKDF2-HMAC-SHA256 (600K રાઉન્ડ) થી સુરક્ષિત."),
                textPaint, maxFineW), txtX, txtY + lineH * 2f, textPaint);

        // 6. Bottom Footer + Brand Mark
        linePaint.setColor(0x28FFFFFF);
        linePaint.setStrokeWidth(0.6f * dp);
        c.drawLine(px, h * 0.855f, w - px, h * 0.855f, linePaint);
        textPaint.setTypeface(UiHelper.getFont(getContext(), 700));
        textPaint.setTextSize(Math.max(7.2f * dp, h * 0.032f));
        textPaint.setLetterSpacing(0.08f);
        textPaint.setColor(0xC0E2E8F0);
        String footLeft = (title.trim().isEmpty() ? "VAULTPASS SECURE CARD" : title.trim().toUpperCase(Locale.ROOT))
                + "  •  " + Lang.tr(getContext(), "TAP TO FLIP ↻", "पलटने को टैप ↻", "ફેરવવા ટૅપ ↻");
        c.drawText(ellipsize(footLeft, textPaint, w - px * 2 - 74f * dp), px, h * 0.928f, textPaint);
        drawNetworkMark(c, brand, w - px, h * 0.935f, false);
    }

    /** Crisp white vertical barcode stamp matching Photo 5 back bottom-left. */
    private void drawBackBarcode(Canvas c, float x, float y, float w, float h) {
        tmpRect.set(x, y, x + w, y + h);
        fillPaint.setShader(null);
        fillPaint.setColor(0xF8F8FAFC);
        c.drawRoundRect(tmpRect, 2f * dp, 2f * dp, fillPaint);
        Random r = new Random(719L);
        fillPaint.setColor(0xFF0F172A);
        float bx = x + 3f * dp;
        float maxX = x + w - 3f * dp;
        while (bx < maxX) {
            float bw = (0.8f + r.nextFloat() * 1.9f) * dp;
            if (bx + bw > maxX) break;
            c.drawRect(bx, y + 3f * dp, bx + bw, y + h - 3f * dp, fillPaint);
            bx += bw + (0.9f + r.nextFloat() * 1.6f) * dp;
        }
    }

    private void drawHologramSticker(Canvas c, float x, float y, float w, float h) {
        tmpRect.set(x, y, x + w, y + h);
        float shift = (lightX - 0.5f) * w * 0.45f;
        fillPaint.setShader(new LinearGradient(x + shift, y, x + w + shift, y + h,
                new int[]{0xDCE0F2FE, 0xFFF8FAFC, 0xDCD1FAE5, 0xDCFCE7F3, 0xDCFDE68A, 0xDCBFDBFE},
                new float[]{0f, 0.22f, 0.44f, 0.65f, 0.84f, 1f}, Shader.TileMode.CLAMP));
        c.drawRoundRect(tmpRect, h * 0.48f, h * 0.48f, fillPaint);
        fillPaint.setShader(null);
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
            float cy = baselineY - 7f * dp, rad = 11.5f * dp;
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
            float ax = rightX - 9f * dp, ay = baselineY - 5f * dp;
            tmpPath.reset();
            tmpPath.moveTo(ax, ay - 6f * dp); tmpPath.lineTo(ax + 5f * dp, ay); tmpPath.lineTo(ax - 1f * dp, ay + 6f * dp); tmpPath.close();
            fillPaint.setShader(null); fillPaint.setColor(0xFFEA580C); c.drawPath(tmpPath, fillPaint);
            tmpPath.reset();
            tmpPath.moveTo(ax + 4f * dp, ay - 6f * dp); tmpPath.lineTo(ax + 9f * dp, ay); tmpPath.lineTo(ax + 3f * dp, ay + 6f * dp); tmpPath.close();
            fillPaint.setColor(0xFF16A34A); c.drawPath(tmpPath, fillPaint);
            textPaint.setTypeface(UiHelper.getFont(getContext(), 700));
            return;
        }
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
        while (end > 1 && p.measureText(s, 0, end) + p.measureText(dots) > maxW) end--;
        return s.substring(0, end) + dots;
    }

    /** Swipeable themed metallic card tile for Vault Home Carousel (last 4 digits only!). */
    public static View createWalletTile(Context ctx, VaultEntry entry) {
        final int idx = entry == null ? 1 : Math.floorMod(entry.cardColorIndex, PALETTES.length);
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
                drawMiniSignature(c, w, h, idx, d, p);
                if (idx == 3) {
                    p.setStyle(Paint.Style.FILL);
                    p.setColor(0xFFD97706);
                    c.drawRect(w * 0.87f, 0, w, h, p);
                }
                float px = 12f * d;
                float rEdge = idx == 3 ? w * 0.86f : w;
                tp.setTypeface(UiHelper.getFont(ctx, 700));
                tp.setTextSize(10.5f * d);
                tp.setLetterSpacing(0.05f);
                tp.setColor(idx == 1 ? 0xFFFDE68A : 0xF8F8FAFC);
                c.drawText(ellipsize(bank, tp, rEdge - px * 2 - 40f * d), px, 21f * d, tp);
                if (!"CARD".equals(brand)) {
                    tp.setTextSize(9f * d);
                    tp.setColor("RUPAY".equals(brand) ? 0xFFFDE68A : 0xE2FFFFFF);
                    String brShort = "MASTERCARD".equals(brand) ? "MC" : brand;
                    c.drawText(brShort, rEdge - px - tp.measureText(brShort), 21f * d, tp);
                }
                float cx = px, cy = 34f * d, cw = 26f * d, ch = 19f * d;
                p.setStyle(Paint.Style.FILL);
                p.setShader(new LinearGradient(cx, cy, cx + cw, cy + ch,
                        platinum ? new int[]{0xFFF8FAFC, 0xFF94A3B8} : new int[]{0xFFFFF3C4, 0xFFC89B3C},
                        null, Shader.TileMode.CLAMP));
                rf.set(cx, cy, cx + cw, cy + ch);
                c.drawRoundRect(rf, 3.5f * d, 3.5f * d, p);
                p.setShader(null);
                tp.setTextSize(8f * d);
                tp.setLetterSpacing(0.1f);
                String tag = exp ? Lang.tr(ctx, "EXPIRED", "समाप्त", "સમાપ્ત") : kind;
                tp.setColor(exp ? 0xFFFCA5A5 : 0xCCCBD5E1);
                c.drawText(tag, rEdge - px - tp.measureText(tag), 47f * d, tp);

                mp.setTypeface(Typeface.create(Typeface.MONOSPACE, Typeface.BOLD));
                mp.setTextSize(13f * d);
                mp.setColor(0xD8000000);
                c.drawText(last4, px + 0.6f * d, h - 14f * d, mp);
                mp.setColor(idx == 3 ? 0xFFFDE68A : 0xFFFFFFFF);
                c.drawText(last4, px, h - 15f * d, mp);
                c.restore();
            }
        };
        GradientDrawable gd = new GradientDrawable(
                GradientDrawable.Orientation.TL_BR, new int[]{pal[0], pal[1], pal[2]});
        gd.setCornerRadius(12f * d);
        gd.setStroke(Math.max(1, Math.round(1.2f * d)), 0x70E2E8F0);
        v.setBackground(gd);
        v.setElevation(7f * d);
        v.setClickable(true);
        v.setFocusable(true);
        AnimHelper.attachPressBounce(v, 0.95f);
        return v;
    }

    private static void drawMiniSignature(Canvas c, int w, int h, int idx, float d, Paint p) {
        p.setShader(null);
        p.setStyle(Paint.Style.STROKE);
        p.setStrokeWidth(1.1f * d);
        if (idx == 0) { // Blue-Violet diagonal split
            Path sp = new Path();
            sp.moveTo(w * 0.6f, 0); sp.lineTo(w, 0); sp.lineTo(w, h); sp.lineTo(w * 0.2f, h); sp.close();
            p.setStyle(Paint.Style.FILL); p.setColor(0x22FFFFFF); c.drawPath(sp, p);
        } else if (idx == 1) { // Gold glitter arc
            Path g = new Path();
            g.moveTo(w * 0.15f, h); g.quadTo(w * 0.62f, h * 0.55f, w, h * 0.68f);
            p.setColor(0xCCFBBF24); p.setStrokeWidth(2.6f * d); c.drawPath(g, p);
            p.setColor(0xFFFDE68A); p.setStrokeWidth(0.9f * d); c.drawPath(g, p);
        } else if (idx == 2) { // Art-Deco mini fan arcs
            p.setColor(0x445B8A9C); p.setStrokeWidth(0.75f * d);
            for (int r = 1; r <= 3; r++) c.drawCircle(w * 0.65f, h * 0.72f, r * 12f * d, p);
            for (int r = 1; r <= 3; r++) c.drawCircle(w * 0.25f, h * 0.85f, r * 12f * d, p);
        } else if (idx == 4) { // Magenta aurora wave
            Path mw = new Path();
            mw.moveTo(0, h * 0.7f); mw.cubicTo(w * 0.4f, h * 0.15f, w * 0.7f, h * 0.8f, w, h * 0.25f);
            p.setColor(0x88EC4899); p.setStrokeWidth(12f * d); c.drawPath(mw, p);
        } else if (idx == 5) { // Cyber hex line
            p.setColor(0x3638BDF8);
            for (float x = 0; x < w; x += 12f * d) c.drawLine(x, 0, x + h * 0.4f, h, p);
        } else if (idx == 6) { // Rose marble vein
            p.setColor(0x88FBCFE8); p.setStrokeWidth(1.0f * d);
            c.drawLine(0, h * 0.8f, w, h * 0.2f, p);
        } else if (idx == 7) { // Brushed titanium
            p.setColor(0x28FFFFFF);
            for (float y = 2f * d; y < h; y += 2.6f * d) c.drawLine(0, y, w, y, p);
        } else if (idx == 8) { // Emerald rosette
            p.setColor(0x44FDE68A);
            c.drawCircle(w * 0.78f, h * 0.5f, h * 0.35f, p);
        }
        p.setStyle(Paint.Style.FILL);
    }

    /** Compact rounded textured mini-card thumbnail for Vault Home rows & Pinned pills. */
    public static View createMiniCard(Context ctx, VaultEntry entry, int widthDp, int heightDp) {
        final int idx = entry == null ? 1 : Math.floorMod(entry.cardColorIndex, PALETTES.length);
        final int[] pal = paletteFor(idx);
        final boolean platinum = pal[5] == 1;
        final float d = ctx.getResources().getDisplayMetrics().density;
        View v = new View(ctx) {
            private final Paint p = new Paint(Paint.ANTI_ALIAS_FLAG);
            private final RectF rf = new RectF();
            private final Path clip = new Path();
            @Override protected void onDraw(Canvas c) {
                int w = getWidth(), h = getHeight();
                if (w <= 0 || h <= 0) return;
                clip.reset();
                clip.addRoundRect(0, 0, w, h, 6f * d, 6f * d, Path.Direction.CW);
                c.save();
                c.clipPath(clip);
                if (idx == 3) {
                    p.setColor(0xFFD97706);
                    c.drawRect(w * 0.84f, 0, w, h, p);
                } else {
                    drawMiniSignature(c, w, h, idx, d, p);
                }
                p.setStyle(Paint.Style.FILL);
                p.setColor(platinum ? 0xFFE2E8F0 : 0xFFE9C46A);
                rf.set(w * 0.14f, h * 0.34f, w * 0.39f, h * 0.62f);
                c.drawRoundRect(rf, 1.5f * d, 1.5f * d, p);
                p.setColor(0xF0FFFFFF);
                float cy = h * 0.78f;
                float r = Math.max(0.9f * d, h * 0.052f);
                for (int i = 0; i < 4; i++) c.drawCircle(w * (0.48f + i * 0.11f), cy, r, p);
                c.restore();
            }
        };
        GradientDrawable gd = new GradientDrawable(
                GradientDrawable.Orientation.TL_BR, new int[]{pal[0], pal[1], pal[2]});
        gd.setCornerRadius(6f * d);
        gd.setStroke(Math.max(1, Math.round(0.9f * d)), 0x66FFFFFF);
        v.setBackground(gd);
        v.setMinimumWidth(Math.round(widthDp * d));
        v.setMinimumHeight(Math.round(heightDp * d));
        return v;
    }

    /** Creates a textured circular swatch preview for the 9-theme finish picker. */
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
                if (idx == 3) {
                    p.setStyle(Paint.Style.FILL);
                    p.setColor(0xFFF59E0B);
                    c.drawRect(w * 0.72f, 0, w, h, p);
                } else {
                    drawMiniSignature(c, w, h, idx, d, p);
                }
                c.restore();
            }
        };
    }
}
