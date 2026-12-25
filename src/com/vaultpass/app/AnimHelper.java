package com.vaultpass.app;

import android.animation.Animator;
import android.animation.AnimatorListenerAdapter;
import android.animation.AnimatorSet;
import android.animation.ArgbEvaluator;
import android.animation.LayoutTransition;
import android.animation.ObjectAnimator;
import android.animation.ValueAnimator;
import android.app.Activity;
import android.content.Context;
import android.content.res.ColorStateList;
import android.graphics.Canvas;
import android.graphics.Color;
import android.graphics.LinearGradient;
import android.graphics.Matrix;
import android.graphics.Paint;
import android.graphics.RadialGradient;
import android.graphics.RectF;
import android.graphics.Shader;
import android.os.Build;
import android.os.Handler;
import android.os.Looper;
import android.os.SystemClock;
import android.text.SpannableString;
import android.text.Spanned;
import android.text.style.ForegroundColorSpan;
import android.view.HapticFeedbackConstants;
import android.view.MotionEvent;
import android.view.View;
import android.view.ViewGroup;
import android.view.animation.DecelerateInterpolator;
import android.view.animation.LinearInterpolator;
import android.view.animation.OvershootInterpolator;
import android.view.animation.PathInterpolator;
import android.widget.FrameLayout;
import android.widget.ImageButton;
import android.widget.TextView;

import java.security.SecureRandom;

/**
 * VaultPass v2.2 Ultra-Motion Engine.
 * Centralized 60/120fps native Android hardware-friendly animations, ambient particle canvas,
 * orbital shield rings, shimmer sweeps, liquid nav pill, shockwave bursts, sparkle pops,
 * continuous countdown rings, and smooth staggered reveals.
 */
public final class AnimHelper {
    public static final PathInterpolator EASE_EMPHASIZED = new PathInterpolator(0.2f, 0.0f, 0.0f, 1.0f);
    public static final PathInterpolator EASE_SILKY = new PathInterpolator(0.16f, 1.0f, 0.3f, 1.0f);
    public static final DecelerateInterpolator EASE_OUT = new DecelerateInterpolator(2.2f);
    public static final OvershootInterpolator EASE_SPRING = new OvershootInterpolator(1.45f);
    public static final OvershootInterpolator EASE_BOUNCY = new OvershootInterpolator(2.1f);
    private static final Handler MAIN = new Handler(Looper.getMainLooper());
    private static final SecureRandom RNG = new SecureRandom();
    private static final String SCRAMBLE_CHARS = "ABCDEFGHJKLMNPQRSTUVWXYZabcdefghijkmnpqrstuvwxyz23456789!@#$%&*";
    private static boolean reduceMotionOverride = false;

    public static void setReduceMotionOverride(boolean reduce) {
        reduceMotionOverride = reduce;
    }

    public static boolean motionEnabled(Context ctx) {
        if (ctx != null && ThemeTokens.isReduceMotion(ctx)) return false;
        return animatorsEnabled();
    }

    private AnimHelper() {}

    /** Springy tactile press feedback without consuming click events. */
    public static void attachPressBounce(View v) {
        attachPressBounce(v, 0.955f);
    }

    public static void attachPressBounce(View v, float scaleDown) {
        v.setOnTouchListener((view, event) -> {
            if (!animatorsEnabled()) return false;
            int action = event.getActionMasked();
            if (action == MotionEvent.ACTION_DOWN) {
                view.animate().cancel();
                view.animate().scaleX(scaleDown).scaleY(scaleDown)
                        .alpha(0.92f)
                        .setDuration(90).setInterpolator(EASE_OUT).start();
            } else if (action == MotionEvent.ACTION_UP || action == MotionEvent.ACTION_CANCEL) {
                view.animate().cancel();
                view.animate().scaleX(1f).scaleY(1f)
                        .alpha(1f)
                        .setDuration(260).setInterpolator(EASE_SPRING).start();
            }
            return false;
        });
    }

    /** Crisp vertical fade + scale entrance for hero logos / cards / modals. */
    public static void entranceRise(View v, long delayMs, int offsetDp, float startScale) {
        v.animate().cancel();
        if (!animatorsEnabled()) {
            v.setAlpha(1f);
            v.setTranslationY(0f);
            v.setScaleX(1f);
            v.setScaleY(1f);
            return;
        }
        float dy = UiHelper.dp(v.getContext(), offsetDp);
        v.setAlpha(0f);
        v.setTranslationY(dy);
        v.setScaleX(startScale);
        v.setScaleY(startScale);
        v.animate()
                .alpha(1f)
                .translationY(0f)
                .scaleX(1f)
                .scaleY(1f)
                .setStartDelay(delayMs)
                .setDuration(440)
                .setInterpolator(EASE_SILKY)
                .start();
    }

    /** Smooth staggered list row entrance with gentle lateral drift + scale settle. */
    public static void staggerItem(View v, int index) {
        v.animate().cancel();
        if (!animatorsEnabled()) {
            v.setAlpha(1f);
            v.setTranslationY(0f);
            v.setTranslationX(0f);
            v.setScaleX(1f);
            v.setScaleY(1f);
            return;
        }
        long delay = Math.min(index, 12) * 34L;
        float dy = UiHelper.dp(v.getContext(), 18);
        float dx = UiHelper.dp(v.getContext(), 6);
        v.setAlpha(0f);
        v.setTranslationY(dy);
        v.setTranslationX(dx);
        v.setScaleX(0.97f);
        v.setScaleY(0.97f);
        v.animate()
                .alpha(1f)
                .translationY(0f)
                .translationX(0f)
                .scaleX(1f)
                .scaleY(1f)
                .setStartDelay(delay)
                .setDuration(360)
                .setInterpolator(EASE_SILKY)
                .start();
    }

    /** Staggered entrance for major page cards/sections (Generator, Settings, EditEntry). */
    public static void staggerSection(View v, int index) {
        long delay = 40L + Math.min(index, 8) * 52L;
        entranceRise(v, delay, 16, 0.965f);
    }

    /** Pop-in entrance for floating badges / chips / counters. */
    public static void popIn(View v, long delayMs) {
        v.animate().cancel();
        if (!animatorsEnabled()) {
            v.setScaleX(1f);
            v.setScaleY(1f);
            v.setAlpha(1f);
            return;
        }
        v.setScaleX(0.55f);
        v.setScaleY(0.55f);
        v.setAlpha(0f);
        v.animate()
                .scaleX(1f)
                .scaleY(1f)
                .alpha(1f)
                .setStartDelay(delayMs)
                .setDuration(320)
                .setInterpolator(EASE_BOUNCY)
                .start();
    }

    /** Quick spring bump when a numeric value or chip selection changes. */
    public static void bump(View v, float peakScale) {
        v.animate().cancel();
        if (!animatorsEnabled()) {
            v.setScaleX(1f);
            v.setScaleY(1f);
            return;
        }
        v.animate().scaleX(peakScale).scaleY(peakScale)
                .setDuration(95).setInterpolator(EASE_OUT)
                .withEndAction(() -> v.animate().scaleX(1f).scaleY(1f)
                        .setDuration(220).setInterpolator(EASE_SPRING).start())
                .start();
    }

    /** Full 360-degree spring spin for refresh / lock icons. */
    public static void spinOnce(View v, float degrees, long durationMs) {
        v.animate().cancel();
        if (!animatorsEnabled()) return;
        v.animate().rotationBy(degrees).setDuration(durationMs).setInterpolator(EASE_SILKY).start();
    }

    /** Crisp star toggle rotation + elastic bounce. */
    public static void starPop(View v, boolean active) {
        v.animate().cancel();
        if (!animatorsEnabled()) {
            v.setScaleX(1f);
            v.setScaleY(1f);
            v.setRotation(0f);
            return;
        }
        v.animate().scaleX(0.75f).scaleY(0.75f).rotation(active ? -24f : 12f)
                .setDuration(80).setInterpolator(EASE_OUT)
                .withEndAction(() -> v.animate().scaleX(1.22f).scaleY(1.22f).rotation(0f)
                        .setDuration(150).setInterpolator(EASE_BOUNCY)
                        .withEndAction(() -> v.animate().scaleX(1f).scaleY(1f)
                                .setDuration(160).setInterpolator(EASE_SPRING).start())
                        .start())
                .start();
    }

    /** Damped horizontal shake for wrong password or validation errors. */
    public static void shake(View v) {
        v.performHapticFeedback(HapticFeedbackConstants.LONG_PRESS);
        if (!animatorsEnabled()) return;
        float d = UiHelper.dp(v.getContext(), 11);
        ObjectAnimator anim = ObjectAnimator.ofFloat(v, "translationX",
                0f, -d, d, -d * 0.72f, d * 0.72f, -d * 0.36f, d * 0.36f, 0f);
        anim.setDuration(440);
        anim.setInterpolator(EASE_OUT);
        anim.start();
    }

    /** Subtle smooth expand/collapse LayoutTransition for cards & grouped rows. */
    public static void enableSmoothLayout(ViewGroup group) {
        LayoutTransition lt = new LayoutTransition();
        lt.enableTransitionType(LayoutTransition.CHANGING);
        lt.setDuration(LayoutTransition.APPEARING, 240);
        lt.setDuration(LayoutTransition.DISAPPEARING, 180);
        lt.setDuration(LayoutTransition.CHANGE_APPEARING, 220);
        lt.setDuration(LayoutTransition.CHANGE_DISAPPEARING, 220);
        lt.setInterpolator(LayoutTransition.APPEARING, EASE_SILKY);
        lt.setInterpolator(LayoutTransition.CHANGE_APPEARING, EASE_EMPHASIZED);
        group.setLayoutTransition(lt);
    }

    /** Animates an integer count smoothly inside a TextView (safe against rapid updates). */
    public static void animateCount(TextView tv, int from, int to, String prefix, String suffix, long durMs) {
        Object tag = tv.getTag(R.id.tv_anim_tag);
        if (tag instanceof ValueAnimator) ((ValueAnimator) tag).cancel();
        if (from == to || !animatorsEnabled()) {
            tv.setText(prefix + to + suffix);
            return;
        }
        ValueAnimator va = ValueAnimator.ofInt(from, to);
        va.setDuration(durMs);
        va.setInterpolator(EASE_SILKY);
        va.addUpdateListener(a -> {
            if (!tv.isAttachedToWindow()) {
                a.cancel();
                return;
            }
            tv.setText(prefix + a.getAnimatedValue() + suffix);
        });
        tv.setTag(R.id.tv_anim_tag, va);
        va.start();
    }

    /** Respects system "Remove animations" AND in-app Reduce Motion preference. */
    public static boolean animatorsEnabled() {
        if (reduceMotionOverride) return false;
        return Build.VERSION.SDK_INT < 26 || ValueAnimator.areAnimatorsEnabled();
    }

    /** Subtle breathing glow halo behind hero shield icons (returns AnimatorSet to cancel cleanly). */
    public static AnimatorSet startBreathing(View v, float minScale, float maxScale, long durationMs) {
        if (!animatorsEnabled()) {
            v.setScaleX(1f);
            v.setScaleY(1f);
            v.setAlpha(0.75f);
            return null;
        }
        v.setScaleX(minScale);
        v.setScaleY(minScale);
        ObjectAnimator sx = ObjectAnimator.ofFloat(v, "scaleX", minScale, maxScale);
        ObjectAnimator sy = ObjectAnimator.ofFloat(v, "scaleY", minScale, maxScale);
        ObjectAnimator al = ObjectAnimator.ofFloat(v, "alpha", 0.48f, 0.96f);
        for (ObjectAnimator a : new ObjectAnimator[]{sx, sy, al}) {
            a.setRepeatCount(ValueAnimator.INFINITE);
            a.setRepeatMode(ValueAnimator.REVERSE);
            a.setDuration(durationMs);
            a.setInterpolator(EASE_EMPHASIZED);
        }
        AnimatorSet set = new AnimatorSet();
        set.playTogether(sx, sy, al);
        set.start();
        return set;
    }

    /** Gentle alpha pulse while PBKDF2 derives the vault key. */
    public static ObjectAnimator startBusyPulse(View v) {
        if (!animatorsEnabled()) {
            v.setAlpha(0.8f);
            return null;
        }
        ObjectAnimator a = ObjectAnimator.ofFloat(v, "alpha", 1f, 0.58f);
        a.setDuration(480);
        a.setRepeatCount(ValueAnimator.INFINITE);
        a.setRepeatMode(ValueAnimator.REVERSE);
        a.start();
        return a;
    }

    public static void stopBusyPulse(ObjectAnimator anim, View v) {
        if (anim != null) anim.cancel();
        v.setAlpha(1f);
    }

    /** Brief emerald checkmark pop on copy icon buttons, safely preserving original background. */
    public static void flashCopyCheck(ImageButton btn, int origIconRes, int origTint) {
        final int token = (btn.getTag(R.id.copy_anim_tag) instanceof Integer ? (Integer) btn.getTag(R.id.copy_anim_tag) : 0) + 1;
        btn.setTag(R.id.copy_anim_tag, token);
        if (btn.getTag(R.id.copy_orig_bg_tag) == null && btn.getBackground() != null) {
            btn.setTag(R.id.copy_orig_bg_tag, btn.getBackground());
        }
        final android.graphics.drawable.Drawable origBg =
                btn.getTag(R.id.copy_orig_bg_tag) instanceof android.graphics.drawable.Drawable
                        ? (android.graphics.drawable.Drawable) btn.getTag(R.id.copy_orig_bg_tag) : null;
        btn.animate().cancel();
        btn.animate().scaleX(0.76f).scaleY(0.76f).rotation(-14f).setDuration(80).withEndAction(() -> {
            if (!btn.isAttachedToWindow() || !Integer.valueOf(token).equals(btn.getTag(R.id.copy_anim_tag))) return;
            btn.setImageResource(R.drawable.ic_check);
            btn.setColorFilter(UiHelper.OK);
            btn.setBackground(UiHelper.rippleRect(UiHelper.OK_SOFT, UiHelper.OK, 1, btn.getContext(), 12));
            btn.animate().scaleX(1.16f).scaleY(1.16f).rotation(0f).setDuration(150).setInterpolator(EASE_BOUNCY)
                    .withEndAction(() -> btn.animate().scaleX(1f).scaleY(1f).setDuration(120).start()).start();
        }).start();
        MAIN.postDelayed(() -> {
            if (!btn.isAttachedToWindow()) return;
            if (!Integer.valueOf(token).equals(btn.getTag(R.id.copy_anim_tag))) return;
            btn.animate().scaleX(0.84f).scaleY(0.84f).setDuration(90).withEndAction(() -> {
                if (!btn.isAttachedToWindow() || !Integer.valueOf(token).equals(btn.getTag(R.id.copy_anim_tag))) return;
                btn.setImageResource(origIconRes);
                btn.setColorFilter(origTint);
                btn.setBackground(origBg != null ? origBg : UiHelper.rippleRect(Color.TRANSPARENT, 0, 0, btn.getContext(), 12));
                btn.animate().scaleX(1f).scaleY(1f).setDuration(160).setInterpolator(EASE_SPRING).start();
            }).start();
        }, 1250);
    }

    /** Same emerald flash, keeping a tinted surface box behind buttons inside EditEntry. */
    public static void flashCopyCheckSurface(ImageButton btn, int origIconRes, int origTint) {
        final int token = (btn.getTag() instanceof Integer ? (Integer) btn.getTag() : 0) + 1;
        btn.setTag(token);
        btn.animate().cancel();
        btn.animate().scaleX(0.76f).scaleY(0.76f).rotation(-14f).setDuration(80).withEndAction(() -> {
            if (!btn.isAttachedToWindow() || !Integer.valueOf(token).equals(btn.getTag())) return;
            btn.setImageResource(R.drawable.ic_check);
            btn.setColorFilter(UiHelper.OK);
            btn.setBackground(UiHelper.rippleRect(UiHelper.OK_SOFT, UiHelper.OK, 1, btn.getContext(), 12));
            btn.animate().scaleX(1.16f).scaleY(1.16f).rotation(0f).setDuration(150).setInterpolator(EASE_BOUNCY)
                    .withEndAction(() -> btn.animate().scaleX(1f).scaleY(1f).setDuration(120).start()).start();
        }).start();
        MAIN.postDelayed(() -> {
            if (!btn.isAttachedToWindow()) return;
            if (!Integer.valueOf(token).equals(btn.getTag())) return;
            btn.animate().scaleX(0.84f).scaleY(0.84f).setDuration(90).withEndAction(() -> {
                if (!btn.isAttachedToWindow() || !Integer.valueOf(token).equals(btn.getTag())) return;
                btn.setImageResource(origIconRes);
                btn.setColorFilter(origTint);
                btn.setBackground(UiHelper.rippleRect(UiHelper.SURFACE2, UiHelper.STROKE, 1, btn.getContext(), 12));
                btn.animate().scaleX(1f).scaleY(1f).setDuration(160).setInterpolator(EASE_SPRING).start();
            }).start();
        }, 1250);
    }

    /** Colorizes generated/displayed passwords: digits sky-blue, symbols bright cyan, letters crisp white. */
    public static CharSequence colorizePassword(String pw) {
        if (pw == null || pw.isEmpty()) return "";
        SpannableString ss = new SpannableString(pw);
        for (int i = 0; i < pw.length(); i++) {
            char c = pw.charAt(i);
            int color;
            if (c >= '0' && c <= '9') {
                color = UiHelper.ACCENT_LIGHT;
            } else if ((c >= 'A' && c <= 'Z') || (c >= 'a' && c <= 'z')) {
                color = UiHelper.TEXT;
            } else {
                color = UiHelper.ACCENT2;
            }
            ss.setSpan(new ForegroundColorSpan(color), i, i + 1, Spanned.SPAN_EXCLUSIVE_EXCLUSIVE);
        }
        return ss;
    }

    /** Cancels any pending cipher scramble reveal callbacks for this TextView. */
    public static void cancelScramble(TextView tv) {
        if (tv == null) return;
        int next = (tv.getTag(R.id.scramble_anim_tag) instanceof Integer ? (Integer) tv.getTag(R.id.scramble_anim_tag) : 0) + 1;
        tv.setTag(R.id.scramble_anim_tag, next);
        tv.animate().cancel();
        tv.setScaleX(1f);
        tv.setScaleY(1f);
        tv.setAlpha(1f);
    }

    /** Lush 400ms cipher drum scramble reveal when regenerating passwords (staggered slot locks). */
    public static void scrambleReveal(TextView tv, String finalPw) {
        if (!animatorsEnabled()) {
            cancelScramble(tv);
            tv.setText(colorizePassword(finalPw));
            return;
        }
        final int token = (tv.getTag(R.id.scramble_anim_tag) instanceof Integer ? (Integer) tv.getTag(R.id.scramble_anim_tag) : 0) + 1;
        tv.setTag(R.id.scramble_anim_tag, token);
        final int frames = 10;
        final int len = finalPw.length();
        tv.animate().cancel();
        tv.animate().scaleX(0.96f).scaleY(0.96f).setDuration(80).setInterpolator(EASE_OUT).start();
        for (int f = 0; f < frames; f++) {
            final int step = f;
            MAIN.postDelayed(() -> {
                if (!tv.isAttachedToWindow()) return;
                if (!Integer.valueOf(token).equals(tv.getTag(R.id.scramble_anim_tag))) return;
                if (step == frames - 1) {
                    tv.setText(colorizePassword(finalPw));
                    tv.animate().alpha(1f).scaleX(1f).scaleY(1f).setDuration(210).setInterpolator(EASE_BOUNCY).start();
                } else {
                    int locked = (len * step) / frames;
                    StringBuilder sb = new StringBuilder(len);
                    for (int i = 0; i < len; i++) {
                        if (i < locked) sb.append(finalPw.charAt(i));
                        else sb.append(SCRAMBLE_CHARS.charAt(RNG.nextInt(SCRAMBLE_CHARS.length())));
                    }
                    tv.setText(colorizePassword(sb.toString()));
                }
            }, f * 40L);
        }
    }

    /** Silky tab slide + subtle depth scale transition inside a persistent FrameLayout host. */
    public static void transitionTab(View newView, int direction) {
        newView.animate().cancel();
        if (!animatorsEnabled()) {
            newView.setAlpha(1f);
            newView.setTranslationX(0f);
            newView.setScaleX(1f);
            newView.setScaleY(1f);
            return;
        }
        float width = Math.max(UiHelper.dp(newView.getContext(), 48),
                newView.getContext().getResources().getDisplayMetrics().widthPixels * 0.11f);
        newView.animate().cancel();
        newView.setAlpha(0f);
        newView.setTranslationX(direction >= 0 ? width : -width);
        newView.setScaleX(0.97f);
        newView.setScaleY(0.97f);
        newView.animate()
                .alpha(1f)
                .translationX(0f)
                .scaleX(1f)
                .scaleY(1f)
                .setDuration(290)
                .setInterpolator(EASE_SILKY)
                .setListener(new AnimatorListenerAdapter() {})
                .start();
    }

    /** Crisp success scale pulse + soft bounce for unlock confirmations. */
    public static void pulseSuccess(View v) {
        v.animate().cancel();
        v.animate().scaleX(1.08f).scaleY(1.08f).setDuration(140).setInterpolator(EASE_OUT)
                .withEndAction(() -> v.animate().scaleX(1f).scaleY(1f).setDuration(210).setInterpolator(EASE_SPRING).start()).start();
    }

    /** Smooth native Activity slide + depth zoom transitions. */
    @SuppressWarnings("deprecation")
    public static void applyPushTransition(Activity a) {
        if (Build.VERSION.SDK_INT >= 34) {
            a.overrideActivityTransition(Activity.OVERRIDE_TRANSITION_OPEN, R.anim.slide_in_right, R.anim.slide_out_left);
            a.overrideActivityTransition(Activity.OVERRIDE_TRANSITION_CLOSE, R.anim.slide_in_left, R.anim.slide_out_right);
        } else {
            a.overridePendingTransition(R.anim.slide_in_right, R.anim.slide_out_left);
        }
    }

    @SuppressWarnings("deprecation")
    public static void applyPopTransition(Activity a) {
        if (Build.VERSION.SDK_INT < 34) {
            a.overridePendingTransition(R.anim.slide_in_left, R.anim.slide_out_right);
        }
    }

    /** Fires a smooth expanding radial shockwave ring on top of a FrameLayout (e.g., unlock success). */
    public static void fireShockwave(FrameLayout host, int color, float centerX, float centerY, int maxRadiusDp) {
        if (host == null) return;
        ShockwaveView wave = new ShockwaveView(host.getContext(), color, centerX, centerY, UiHelper.dp(host.getContext(), maxRadiusDp));
        host.addView(wave, new FrameLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.MATCH_PARENT));
        wave.start(() -> host.removeView(wave));
    }

    /** Fires a celebratory radial sparkle burst centered over a View (e.g., favorite star tap). */
    public static void fireSparkles(View target, int color) {
        View root = target.getRootView();
        if (!(root instanceof FrameLayout)) {
            if (target.getParent() instanceof FrameLayout) {
                spawnSparkles((FrameLayout) target.getParent(), target, color);
            }
            return;
        }
        spawnSparkles((FrameLayout) root, target, color);
    }

    private static void spawnSparkles(FrameLayout host, View target, int color) {
        int[] hostLoc = new int[2];
        int[] tgtLoc = new int[2];
        host.getLocationInWindow(hostLoc);
        target.getLocationInWindow(tgtLoc);
        float cx = (tgtLoc[0] - hostLoc[0]) + target.getWidth() / 2f;
        float cy = (tgtLoc[1] - hostLoc[1]) + target.getHeight() / 2f;
        SparkleBurstView burst = new SparkleBurstView(host.getContext(), color, cx, cy, UiHelper.dp(host.getContext(), 28));
        host.addView(burst, new FrameLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.MATCH_PARENT));
        burst.start(() -> host.removeView(burst));
    }

    /** Animated horizontal strength progress bar with color interpolation + leading glow dot. */
    public static final class StrengthBarView extends View {
        private final Paint bgPaint = new Paint(Paint.ANTI_ALIAS_FLAG);
        private final Paint fgPaint = new Paint(Paint.ANTI_ALIAS_FLAG);
        private final Paint glowPaint = new Paint(Paint.ANTI_ALIAS_FLAG);
        private final RectF rect = new RectF();
        private float progress = 0f;
        private int barColor = UiHelper.STROKE;
        private float cachedEndX = -1f;
        private int cachedGradColor = 0;
        private ValueAnimator widthAnim;
        private ValueAnimator colorAnim;
        private final ArgbEvaluator argb = new ArgbEvaluator();

        public StrengthBarView(Context ctx) {
            super(ctx);
            bgPaint.setColor(ThemeTokens.isDark ? 0xFF1A2233 : 0xFFE2E8F0);
            fgPaint.setColor(barColor);
        }

        public void setStrength(double entropyBits, boolean animate) {
            float target = entropyBits <= 0 ? 0f : (float) Math.min(1.0, Math.max(0.08, entropyBits / 100.0));
            int targetColor = entropyBits <= 0 ? UiHelper.STROKE : PasswordGen.strengthColor(entropyBits);
            apply(target, targetColor, animate);
        }

        public void setScorePercent(int score, boolean animate) {
            if (score <= 0) {
                apply(0f, UiHelper.STROKE, animate);
                return;
            }
            float target = Math.min(1f, Math.max(0.08f, score / 100f));
            int targetColor = score >= 85 ? UiHelper.OK : (score >= 60 ? UiHelper.WARN : UiHelper.DANGER);
            apply(target, targetColor, animate);
        }

        private void apply(float target, int targetColor, boolean animate) {
            if (!animate || !animatorsEnabled()) {
                progress = target;
                barColor = targetColor;
                invalidate();
                return;
            }
            if (widthAnim != null) widthAnim.cancel();
            widthAnim = ValueAnimator.ofFloat(progress, target);
            widthAnim.setDuration(360);
            widthAnim.setInterpolator(EASE_SILKY);
            widthAnim.addUpdateListener(a -> {
                progress = (float) a.getAnimatedValue();
                invalidate();
            });
            widthAnim.start();

            if (colorAnim != null) colorAnim.cancel();
            colorAnim = ValueAnimator.ofObject(argb, barColor, targetColor);
            colorAnim.setDuration(320);
            colorAnim.addUpdateListener(a -> {
                barColor = (int) a.getAnimatedValue();
                invalidate();
            });
            colorAnim.start();
        }

        @Override
        protected void onDetachedFromWindow() {
            if (widthAnim != null) widthAnim.cancel();
            if (colorAnim != null) colorAnim.cancel();
            super.onDetachedFromWindow();
        }

        @Override
        protected void onDraw(Canvas canvas) {
            float w = getWidth();
            float h = getHeight();
            float r = h / 2f;
            rect.set(0, 0, w, h);
            canvas.drawRoundRect(rect, r, r, bgPaint);
            if (progress > 0f) {
                float endX = Math.max(h, w * progress);
                if (Math.abs(endX - cachedEndX) > 0.5f || barColor != cachedGradColor) {
                    cachedEndX = endX;
                    cachedGradColor = barColor;
                    fgPaint.setShader(new LinearGradient(0f, 0f, endX, 0f,
                            new int[]{barColor, blendBright(barColor)},
                            null, Shader.TileMode.CLAMP));
                }
                rect.set(0, 0, endX, h);
                canvas.drawRoundRect(rect, r, r, fgPaint);
                // Specular glowing leading orb
                glowPaint.setColor(0x99FFFFFF);
                canvas.drawCircle(endX - r, r, r * 0.72f, glowPaint);
            }
        }

        private static int blendBright(int col) {
            int r = Math.min(255, Color.red(col) + 52);
            int g = Math.min(255, Color.green(col) + 64);
            int b = Math.min(255, Color.blue(col) + 76);
            return Color.rgb(r, g, b);
        }
    }

    /** Crisp circular animated Security Score donut gauge with glowing tip orb & spring settle. */
    public static final class ScoreRingView extends View {
        private final Paint trackPaint = new Paint(Paint.ANTI_ALIAS_FLAG);
        private final Paint arcPaint = new Paint(Paint.ANTI_ALIAS_FLAG);
        private final Paint tipGlowPaint = new Paint(Paint.ANTI_ALIAS_FLAG);
        private final Paint tipPaint = new Paint(Paint.ANTI_ALIAS_FLAG);
        private final Paint textPaint = new Paint(Paint.ANTI_ALIAS_FLAG);
        private final Paint subPaint = new Paint(Paint.ANTI_ALIAS_FLAG);
        private final RectF oval = new RectF();
        private float currentScore = 0f;
        private int arcColor = UiHelper.STROKE_BRIGHT;
        private boolean hasEntries = false;
        private int cachedLabelScore = -1;
        private boolean cachedLabelHasEntries = false;
        private String cachedBigLabel = "--";
        private String cachedSubLabel = "READY";
        private ValueAnimator anim;
        private final ArgbEvaluator argb = new ArgbEvaluator();

        public ScoreRingView(Context ctx) {
            super(ctx);
            trackPaint.setStyle(Paint.Style.STROKE);
            trackPaint.setColor(ThemeTokens.isDark ? 0xFF1A2233 : 0xFFE2E8F0);
            trackPaint.setStrokeCap(Paint.Cap.ROUND);
            arcPaint.setStyle(Paint.Style.STROKE);
            arcPaint.setStrokeCap(Paint.Cap.ROUND);
            tipPaint.setColor(Color.WHITE);
            textPaint.setColor(UiHelper.TEXT);
            textPaint.setTextAlign(Paint.Align.CENTER);
            textPaint.setTypeface(UiHelper.getFont(ctx, 700));
            subPaint.setColor(UiHelper.TEXT_MUTED);
            subPaint.setTextAlign(Paint.Align.CENTER);
        }

        public void setScore(int score, boolean hasData, boolean animate) {
            this.hasEntries = hasData;
            float target = hasData ? Math.max(0f, Math.min(100f, score)) : 0f;
            int targetColor = !hasData ? UiHelper.STROKE_BRIGHT
                    : (score >= 85 ? UiHelper.OK : (score >= 60 ? UiHelper.WARN : UiHelper.DANGER));
            if (!animate) {
                currentScore = target;
                arcColor = targetColor;
                invalidate();
                return;
            }
            if (anim != null) anim.cancel();
            final float startS = currentScore;
            final int startC = arcColor;
            anim = ValueAnimator.ofFloat(0f, 1f);
            anim.setDuration(820);
            anim.setInterpolator(EASE_SILKY);
            anim.addUpdateListener(a -> {
                float f = (float) a.getAnimatedValue();
                currentScore = startS + (target - startS) * f;
                arcColor = (int) argb.evaluate(f, startC, targetColor);
                invalidate();
            });
            anim.start();
        }

        @Override
        protected void onDetachedFromWindow() {
            if (anim != null) anim.cancel();
            super.onDetachedFromWindow();
        }

        @Override
        protected void onDraw(Canvas canvas) {
            float w = getWidth();
            float h = getHeight();
            float stroke = Math.max(6f, Math.min(w, h) * 0.105f);
            trackPaint.setStrokeWidth(stroke);
            arcPaint.setStrokeWidth(stroke);
            float pad = stroke / 2f + 6f;
            oval.set(pad, pad, w - pad, h - pad);
            canvas.drawArc(oval, 0, 360, false, trackPaint);
            if (hasEntries && currentScore > 0f) {
                float sweep = (currentScore / 100f) * 360f;
                arcPaint.setColor(arcColor);
                canvas.drawArc(oval, -90, sweep, false, arcPaint);
                // Glowing tip orb
                double rad = Math.toRadians(-90.0 + sweep);
                float radius = (Math.min(w, h) - pad * 2f) / 2f;
                float tx = w / 2f + (float) (Math.cos(rad) * radius);
                float ty = h / 2f + (float) (Math.sin(rad) * radius);
                tipGlowPaint.setColor((arcColor & 0x00FFFFFF) | 0x55000000);
                canvas.drawCircle(tx, ty, stroke * 0.85f, tipGlowPaint);
                canvas.drawCircle(tx, ty, stroke * 0.30f, tipPaint);
            }
            float cx = w / 2f;
            float cy = h / 2f;
            textPaint.setTextSize(Math.min(w, h) * 0.245f);
            subPaint.setTextSize(Math.min(w, h) * 0.115f);
            int rounded = Math.round(currentScore);
            if (rounded != cachedLabelScore || cachedLabelHasEntries != hasEntries) {
                cachedLabelScore = rounded;
                cachedLabelHasEntries = hasEntries;
                cachedBigLabel = hasEntries ? (rounded + "%") : "--";
                cachedSubLabel = hasEntries
                        ? Lang.tr(getContext(), "SCORE", "स्कोर", "સ્કોર")
                        : Lang.tr(getContext(), "READY", "तैयार", "તૈયાર");
            }
            canvas.drawText(cachedBigLabel, cx, cy + textPaint.getTextSize() * 0.18f, textPaint);
            canvas.drawText(cachedSubLabel, cx, cy + textPaint.getTextSize() * 0.68f, subPaint);
        }
    }

    /** Reusable miniature circular countdown arc with smooth continuous sweep interpolation. */
    public static final class CountdownRingView extends View {
        private final Paint trackPaint = new Paint(Paint.ANTI_ALIAS_FLAG);
        private final Paint arcPaint = new Paint(Paint.ANTI_ALIAS_FLAG);
        private final Paint numPaint = new Paint(Paint.ANTI_ALIAS_FLAG);
        private final RectF oval = new RectF();
        private int remaining = 30;
        private int period = 30;
        private float smoothFrac = 1f;
        private ValueAnimator sweepAnim;

        public CountdownRingView(Context ctx) {
            super(ctx);
            trackPaint.setStyle(Paint.Style.STROKE);
            trackPaint.setColor(ThemeTokens.isDark ? 0xFF1F2E44 : 0xFFE2E8F0);
            arcPaint.setStyle(Paint.Style.STROKE);
            arcPaint.setStrokeCap(Paint.Cap.ROUND);
            numPaint.setTextAlign(Paint.Align.CENTER);
            numPaint.setTypeface(UiHelper.getFont(ctx, 700));
        }

        public void setRemaining(int rem, int total) {
            int clampedRem = Math.max(0, rem);
            int clampedTot = Math.max(1, total);
            boolean wrapUp = clampedRem > this.remaining;
            this.remaining = clampedRem;
            this.period = clampedTot;
            float target = Math.max(0f, (clampedRem - 0.92f) / (float) clampedTot);
            if (sweepAnim != null) sweepAnim.cancel();
            if (wrapUp || !isAttachedToWindow()) {
                smoothFrac = clampedRem / (float) clampedTot;
                invalidate();
                return;
            }
            float start = clampedRem / (float) clampedTot;
            sweepAnim = ValueAnimator.ofFloat(start, target);
            sweepAnim.setDuration(920);
            sweepAnim.setInterpolator(new LinearInterpolator());
            sweepAnim.addUpdateListener(a -> {
                smoothFrac = (float) a.getAnimatedValue();
                invalidate();
            });
            sweepAnim.start();
            if (clampedRem <= 6 && clampedRem > 0) {
                bump(this, 1.09f);
            }
        }

        @Override
        protected void onDetachedFromWindow() {
            if (sweepAnim != null) sweepAnim.cancel();
            super.onDetachedFromWindow();
        }

        @Override
        protected void onDraw(Canvas canvas) {
            float w = getWidth();
            float h = getHeight();
            float stroke = Math.max(4f, Math.min(w, h) * 0.10f);
            trackPaint.setStrokeWidth(stroke);
            arcPaint.setStrokeWidth(stroke);
            float pad = stroke / 2f + 1f;
            oval.set(pad, pad, w - pad, h - pad);
            canvas.drawArc(oval, 0, 360, false, trackPaint);
            int col = remaining <= 6 ? UiHelper.DANGER : UiHelper.ACCENT_LIGHT;
            arcPaint.setColor(col);
            float sweep = Math.max(0f, Math.min(360f, smoothFrac * 360f));
            canvas.drawArc(oval, -90, sweep, false, arcPaint);
            numPaint.setColor(col);
            numPaint.setTextSize(Math.min(w, h) * 0.34f);
            canvas.drawText(String.valueOf(remaining), w / 2f, h / 2f + numPaint.getTextSize() * 0.35f, numPaint);
        }
    }

    /** Soft luminous radial aura drawn smoothly behind the VaultPass shield hero. */
    public static final class AuroraHaloView extends View {
        private final Paint paint = new Paint(Paint.ANTI_ALIAS_FLAG);

        public AuroraHaloView(Context ctx) {
            super(ctx);
        }

        @Override
        protected void onSizeChanged(int w, int h, int oldw, int oldh) {
            super.onSizeChanged(w, h, oldw, oldh);
            if (w > 0 && h > 0) {
                float cx = w / 2f;
                float cy = h / 2f;
                float r = Math.min(w, h) / 2f;
                paint.setShader(new RadialGradient(
                        cx, cy, r,
                        new int[]{0x423B82F6, 0x206366F1, 0x0006070B},
                        new float[]{0f, 0.52f, 1f},
                        Shader.TileMode.CLAMP));
            }
        }

        @Override
        protected void onDraw(Canvas canvas) {
            float cx = getWidth() / 2f;
            float cy = getHeight() / 2f;
            float r = Math.min(getWidth(), getHeight()) / 2f;
            canvas.drawCircle(cx, cy, r, paint);
        }
    }

    /** Delicate counter-rotating dual orbital rings around the hero shield. Zero onDraw allocations. */
    public static final class OrbitRingView extends View {
        private final Paint outerPaint = new Paint(Paint.ANTI_ALIAS_FLAG);
        private final Paint innerPaint = new Paint(Paint.ANTI_ALIAS_FLAG);
        private final Paint dotPaint = new Paint(Paint.ANTI_ALIAS_FLAG);
        private final RectF outerOval = new RectF();
        private final RectF innerOval = new RectF();
        private final float dotRadius;
        private float angle = 0f;
        private ValueAnimator rotator;

        public OrbitRingView(Context ctx) {
            super(ctx);
            this.dotRadius = Math.max(3f, ctx.getResources().getDisplayMetrics().density * 2.5f);
            outerPaint.setStyle(Paint.Style.STROKE);
            outerPaint.setStrokeCap(Paint.Cap.ROUND);
            outerPaint.setStrokeWidth(UiHelper.dp(ctx, 2));
            outerPaint.setColor(0x5560A5FA);

            innerPaint.setStyle(Paint.Style.STROKE);
            innerPaint.setStrokeCap(Paint.Cap.ROUND);
            innerPaint.setStrokeWidth(Math.max(2f, UiHelper.dp(ctx, 1)));
            innerPaint.setColor(0x4038BDF8);

            dotPaint.setColor(0xFF60A5FA);
        }

        public void start() {
            if (!animatorsEnabled()) return;
            if (rotator != null && rotator.isRunning()) return;
            rotator = ValueAnimator.ofFloat(0f, 360f);
            rotator.setDuration(7600);
            rotator.setRepeatCount(ValueAnimator.INFINITE);
            rotator.setInterpolator(new LinearInterpolator());
            rotator.addUpdateListener(a -> {
                angle = (float) a.getAnimatedValue();
                invalidate();
            });
            rotator.start();
        }

        public void stop() {
            if (rotator != null) {
                rotator.cancel();
                rotator = null;
            }
        }

        @Override
        protected void onAttachedToWindow() {
            super.onAttachedToWindow();
            if (getVisibility() == VISIBLE) start();
        }

        @Override
        protected void onDetachedFromWindow() {
            stop();
            super.onDetachedFromWindow();
        }

        @Override
        protected void onVisibilityChanged(View changedView, int visibility) {
            super.onVisibilityChanged(changedView, visibility);
            if (visibility == VISIBLE && isAttachedToWindow()) start();
            else stop();
        }

        @Override
        protected void onSizeChanged(int w, int h, int oldw, int oldh) {
            float p1 = Math.max(6f, w * 0.08f);
            float p2 = Math.max(14f, w * 0.17f);
            outerOval.set(p1, p1, w - p1, h - p1);
            innerOval.set(p2, p2, w - p2, h - p2);
        }

        @Override
        protected void onDraw(Canvas canvas) {
            float cx = getWidth() / 2f;
            float cy = getHeight() / 2f;
            canvas.drawArc(outerOval, angle, 78f, false, outerPaint);
            canvas.drawArc(outerOval, angle + 180f, 52f, false, outerPaint);
            // Tiny glowing orbital satellite dot
            double rad = Math.toRadians(angle + 78f);
            float rOuter = outerOval.width() / 2f;
            canvas.drawCircle(cx + (float) (Math.cos(rad) * rOuter), cy + (float) (Math.sin(rad) * rOuter), dotRadius, dotPaint);

            float rev = -angle * 1.4f;
            canvas.drawArc(innerOval, rev, 110f, false, innerPaint);
            canvas.drawArc(innerOval, rev + 200f, 45f, false, innerPaint);
        }
    }

    /** Ultra-fluid iPhone 18 Pro Max Liquid Glass caustic aurora backdrop. Zero allocations in onDraw. */
    public static final class LiquidAuroraView extends View {
        private final Paint p1 = new Paint(Paint.ANTI_ALIAS_FLAG);
        private final Paint p2 = new Paint(Paint.ANTI_ALIAS_FLAG);
        private final Paint p3 = new Paint(Paint.ANTI_ALIAS_FLAG);
        private final Matrix m1 = new Matrix();
        private final Matrix m2 = new Matrix();
        private final Matrix m3 = new Matrix();
        private RadialGradient g1, g2, g3;
        private boolean active = false;
        private long lastMs = 0L;
        private float t = 0f;

        public LiquidAuroraView(Context ctx) {
            super(ctx);
        }

        @Override
        protected void onSizeChanged(int w, int h, int oldw, int oldh) {
            if (w <= 0 || h <= 0) return;
            float base = Math.max(w, h);
            if (ThemeTokens.isDark) {
                g1 = new RadialGradient(0, 0, base * 0.60f,
                        new int[]{0x483B82F6, 0x222563EB, 0x0005070D},
                        new float[]{0f, 0.48f, 1f}, Shader.TileMode.CLAMP);
                g2 = new RadialGradient(0, 0, base * 0.56f,
                        new int[]{0x3C6366F1, 0x1A4F46E5, 0x0005070D},
                        new float[]{0f, 0.50f, 1f}, Shader.TileMode.CLAMP);
                g3 = new RadialGradient(0, 0, base * 0.50f,
                        new int[]{0x3638BDF8, 0x140EA5E9, 0x0005070D},
                        new float[]{0f, 0.46f, 1f}, Shader.TileMode.CLAMP);
            } else {
                g1 = new RadialGradient(0, 0, base * 0.62f,
                        new int[]{0x4293C5FD, 0x1CDBEAFE, 0x00F2F2F7},
                        new float[]{0f, 0.50f, 1f}, Shader.TileMode.CLAMP);
                g2 = new RadialGradient(0, 0, base * 0.58f,
                        new int[]{0x38C4B5FD, 0x16EDE9FE, 0x00F2F2F7},
                        new float[]{0f, 0.50f, 1f}, Shader.TileMode.CLAMP);
                g3 = new RadialGradient(0, 0, base * 0.52f,
                        new int[]{0x30A5F3FC, 0x12CFFAFE, 0x00F2F2F7},
                        new float[]{0f, 0.48f, 1f}, Shader.TileMode.CLAMP);
            }
            p1.setShader(g1);
            p2.setShader(g2);
            p3.setShader(g3);
        }

        @Override
        protected void onAttachedToWindow() {
            super.onAttachedToWindow();
            active = getVisibility() == VISIBLE && animatorsEnabled();
            lastMs = SystemClock.uptimeMillis();
            if (active) postInvalidateOnAnimation();
            else invalidate();
        }

        @Override
        protected void onDetachedFromWindow() {
            active = false;
            super.onDetachedFromWindow();
        }

        @Override
        protected void onVisibilityChanged(View changedView, int visibility) {
            super.onVisibilityChanged(changedView, visibility);
            active = (visibility == VISIBLE && isAttachedToWindow() && animatorsEnabled());
            if (active) {
                lastMs = SystemClock.uptimeMillis();
                postInvalidateOnAnimation();
            }
        }

        @Override
        protected void onDraw(Canvas canvas) {
            int w = getWidth(), h = getHeight();
            if (g1 == null || w <= 0 || h <= 0) return;
            long now = SystemClock.uptimeMillis();
            float dt = Math.min(0.05f, Math.max(0.001f, (now - lastMs) / 1000f));
            lastMs = now;
            if (active) t += dt;

            float x1 = w * (0.24f + 0.16f * (float) Math.sin(t * 0.23f));
            float y1 = h * (0.14f + 0.10f * (float) Math.cos(t * 0.19f));
            m1.setTranslate(x1, y1);
            g1.setLocalMatrix(m1);
            canvas.drawRect(0, 0, w, h, p1);

            float x2 = w * (0.82f + 0.14f * (float) Math.cos(t * 0.17f));
            float y2 = h * (0.42f + 0.18f * (float) Math.sin(t * 0.21f));
            m2.setTranslate(x2, y2);
            g2.setLocalMatrix(m2);
            canvas.drawRect(0, 0, w, h, p2);

            float x3 = w * (0.45f + 0.22f * (float) Math.sin(t * 0.15f + 1.8f));
            float y3 = h * (0.86f + 0.08f * (float) Math.cos(t * 0.27f));
            m3.setTranslate(x3, y3);
            g3.setLocalMatrix(m3);
            canvas.drawRect(0, 0, w, h, p3);

            if (active) postInvalidateOnAnimation();
        }
    }

    /** Ultra-smooth subtle drifting Sapphire & Ice bokeh particles for living glass depth. Zero allocations in onDraw. */
    public static final class AmbientParticlesView extends View {
        private static final int COUNT = 18;
        private final float[] px = new float[COUNT];
        private final float[] py = new float[COUNT];
        private final float[] rad = new float[COUNT];
        private final float[] speed = new float[COUNT];
        private final float[] drift = new float[COUNT];
        private final float[] baseAlpha = new float[COUNT];
        private final float[] phase = new float[COUNT];
        private final int[] col = new int[COUNT];
        private final Paint paint = new Paint(Paint.ANTI_ALIAS_FLAG);
        private boolean initialized = false;
        private boolean active = false;
        private long lastMs = 0L;
        private float elapsedSec = 0f;

        public AmbientParticlesView(Context ctx) {
            super(ctx);
            int[] palette = {0xFF60A5FA, 0xFF3B82F6, 0xFF818CF8, 0xFF94A3B8};
            float density = ctx.getResources().getDisplayMetrics().density;
            for (int i = 0; i < COUNT; i++) {
                rad[i] = (1.6f + RNG.nextFloat() * 4.2f) * density;
                speed[i] = (0.014f + RNG.nextFloat() * 0.026f);
                drift[i] = (RNG.nextFloat() - 0.5f) * 0.012f;
                baseAlpha[i] = 0.06f + RNG.nextFloat() * 0.14f;
                phase[i] = RNG.nextFloat() * 6.283f;
                col[i] = palette[i % palette.length];
            }
        }

        @Override
        protected void onSizeChanged(int w, int h, int oldw, int oldh) {
            if (!initialized && w > 0 && h > 0) {
                for (int i = 0; i < COUNT; i++) {
                    px[i] = RNG.nextFloat();
                    py[i] = RNG.nextFloat();
                }
                initialized = true;
            }
        }

        @Override
        protected void onAttachedToWindow() {
            super.onAttachedToWindow();
            active = getVisibility() == VISIBLE && animatorsEnabled();
            lastMs = SystemClock.uptimeMillis();
            if (active) postInvalidateOnAnimation();
            else invalidate();
        }

        @Override
        protected void onDetachedFromWindow() {
            active = false;
            super.onDetachedFromWindow();
        }

        @Override
        protected void onVisibilityChanged(View changedView, int visibility) {
            super.onVisibilityChanged(changedView, visibility);
            active = (visibility == VISIBLE && isAttachedToWindow() && animatorsEnabled());
            if (active) {
                lastMs = SystemClock.uptimeMillis();
                postInvalidateOnAnimation();
            }
        }

        @Override
        protected void onDraw(Canvas canvas) {
            int w = getWidth();
            int h = getHeight();
            if (!initialized || w <= 0 || h <= 0) return;

            long now = SystemClock.uptimeMillis();
            float dt = Math.min(0.05f, Math.max(0.001f, (now - lastMs) / 1000f));
            lastMs = now;
            if (active) elapsedSec += dt;

            for (int i = 0; i < COUNT; i++) {
                if (active) {
                    py[i] -= speed[i] * dt;
                    px[i] += (drift[i] + (float) Math.sin(elapsedSec * 0.7f + phase[i]) * 0.006f) * dt;
                }
                if (py[i] < -0.05f) {
                    py[i] = 1.05f;
                    px[i] = RNG.nextFloat();
                }
                if (px[i] < -0.05f) px[i] = 1.05f;
                if (px[i] > 1.05f) px[i] = -0.05f;

                float pulse = 0.65f + 0.35f * (float) Math.sin(elapsedSec * 1.4f + phase[i]);
                int a = Math.max(8, Math.min(85, Math.round(baseAlpha[i] * pulse * 255f)));
                paint.setColor((col[i] & 0x00FFFFFF) | (a << 24));
                canvas.drawCircle(px[i] * w, py[i] * h, rad[i], paint);
            }
            if (active) postInvalidateOnAnimation();
        }
    }

    /** Sleek diagonal light shimmer overlay that sweeps smoothly across cards & password wells. */
    public static final class ShimmerSweepView extends View {
        private final Paint paint = new Paint(Paint.ANTI_ALIAS_FLAG);
        private final Matrix matrix = new Matrix();
        private final RectF rect = new RectF();
        private LinearGradient grad;
        private float cornerPx = 0f;
        private float progress = -1f;
        private ValueAnimator anim;
        private boolean autoRepeat = false;

        public ShimmerSweepView(Context ctx, int cornerDp, boolean repeat) {
            super(ctx);
            this.cornerPx = UiHelper.dp(ctx, cornerDp);
            this.autoRepeat = repeat;
            setClickable(false);
            setFocusable(false);
        }

        public void sweepOnce() {
            if (!animatorsEnabled() || !isAttachedToWindow()) return;
            if (getWidth() <= 0) {
                addOnLayoutChangeListener(new OnLayoutChangeListener() {
                    @Override public void onLayoutChange(View v, int l, int t, int r, int b, int ol, int ot, int or, int ob) {
                        if (r - l > 0) {
                            removeOnLayoutChangeListener(this);
                            sweepOnce();
                        }
                    }
                });
                return;
            }
            if (anim != null) anim.cancel();
            anim = ValueAnimator.ofFloat(-0.6f, 1.6f);
            anim.setDuration(720);
            anim.setInterpolator(EASE_EMPHASIZED);
            anim.addUpdateListener(a -> {
                progress = (float) a.getAnimatedValue();
                invalidate();
            });
            anim.addListener(new AnimatorListenerAdapter() {
                @Override public void onAnimationEnd(Animator animation) {
                    progress = -1f;
                    invalidate();
                }
            });
            anim.start();
        }

        private void startLoop() {
            if (!animatorsEnabled()) return;
            if (anim != null && anim.isRunning()) return;
            anim = ValueAnimator.ofFloat(-0.6f, 2.8f);
            anim.setDuration(3600);
            anim.setRepeatCount(ValueAnimator.INFINITE);
            anim.setInterpolator(new LinearInterpolator());
            anim.addUpdateListener(a -> {
                progress = (float) a.getAnimatedValue();
                invalidate();
            });
            anim.start();
        }

        @Override
        protected void onAttachedToWindow() {
            super.onAttachedToWindow();
            if (autoRepeat && getVisibility() == VISIBLE) startLoop();
        }

        @Override
        protected void onDetachedFromWindow() {
            if (anim != null) { anim.cancel(); anim = null; }
            super.onDetachedFromWindow();
        }

        @Override
        protected void onVisibilityChanged(View changedView, int visibility) {
            super.onVisibilityChanged(changedView, visibility);
            if (autoRepeat) {
                if (visibility == VISIBLE && isAttachedToWindow()) startLoop();
                else if (anim != null) { anim.cancel(); anim = null; }
            }
        }

        @Override
        protected void onSizeChanged(int w, int h, int oldw, int oldh) {
            if (w > 0 && h > 0) {
                rect.set(0, 0, w, h);
                float band = Math.max(80f, w * 0.45f);
                grad = new LinearGradient(
                        0, 0, band, band * 0.35f,
                        new int[]{0x00FFFFFF, 0x2260A5FA, 0x38FFFFFF, 0x2260A5FA, 0x00FFFFFF},
                        new float[]{0f, 0.32f, 0.5f, 0.68f, 1f},
                        Shader.TileMode.CLAMP);
                paint.setShader(grad);
            }
        }

        @Override
        protected void onDraw(Canvas canvas) {
            if (grad == null || progress < -0.55f || progress > 1.55f) return;
            matrix.setTranslate((progress - 0.3f) * getWidth(), 0f);
            grad.setLocalMatrix(matrix);
            canvas.drawRoundRect(rect, cornerPx, cornerPx, paint);
        }
    }

    /** Transient expanding radial shockwave circle (unlock success confirmation). */
    private static final class ShockwaveView extends View {
        private final Paint ringPaint = new Paint(Paint.ANTI_ALIAS_FLAG);
        private final Paint fillPaint = new Paint(Paint.ANTI_ALIAS_FLAG);
        private final float cx, cy, maxR, maxStroke;
        private final int baseColor;
        private float frac = 0f;
        private ValueAnimator va;

        ShockwaveView(Context ctx, int color, float cx, float cy, float maxR) {
            super(ctx);
            this.baseColor = color & 0x00FFFFFF;
            this.cx = cx;
            this.cy = cy;
            this.maxR = maxR;
            this.maxStroke = Math.max(4f, ctx.getResources().getDisplayMetrics().density * 5.2f);
            ringPaint.setStyle(Paint.Style.STROKE);
            ringPaint.setStrokeWidth(maxStroke);
        }

        void start(Runnable onEnd) {
            va = ValueAnimator.ofFloat(0f, 1f);
            va.setDuration(460);
            va.setInterpolator(EASE_SILKY);
            va.addUpdateListener(a -> {
                frac = (float) a.getAnimatedValue();
                invalidate();
            });
            va.addListener(new AnimatorListenerAdapter() {
                @Override public void onAnimationEnd(Animator animation) {
                    if (onEnd != null) onEnd.run();
                }
            });
            va.start();
        }

        @Override
        protected void onDetachedFromWindow() {
            if (va != null) { va.cancel(); va = null; }
            super.onDetachedFromWindow();
        }

        @Override
        protected void onDraw(Canvas canvas) {
            float r = maxR * frac;
            int alphaRing = Math.round((1f - frac) * 210f);
            int alphaFill = Math.round((1f - frac) * 48f);
            fillPaint.setColor(baseColor | (alphaFill << 24));
            canvas.drawCircle(cx, cy, r, fillPaint);
            ringPaint.setColor(baseColor | (alphaRing << 24));
            ringPaint.setStrokeWidth(Math.max(2f, (1f - frac) * maxStroke));
            canvas.drawCircle(cx, cy, r, ringPaint);
        }
    }

    /** Transient crisp 8-ray sparkle burst overlay (favorite pin toggle pop). */
    private static final class SparkleBurstView extends View {
        private final Paint paint = new Paint(Paint.ANTI_ALIAS_FLAG);
        private final float cx, cy, maxR, maxStroke;
        private final int baseColor;
        private float frac = 0f;
        private ValueAnimator va;

        SparkleBurstView(Context ctx, int color, float cx, float cy, float maxR) {
            super(ctx);
            this.baseColor = color & 0x00FFFFFF;
            this.cx = cx;
            this.cy = cy;
            this.maxR = maxR;
            this.maxStroke = Math.max(3f, ctx.getResources().getDisplayMetrics().density * 2.8f);
            paint.setStrokeCap(Paint.Cap.ROUND);
        }

        void start(Runnable onEnd) {
            va = ValueAnimator.ofFloat(0f, 1f);
            va.setDuration(420);
            va.setInterpolator(EASE_OUT);
            va.addUpdateListener(a -> {
                frac = (float) a.getAnimatedValue();
                invalidate();
            });
            va.addListener(new AnimatorListenerAdapter() {
                @Override public void onAnimationEnd(Animator animation) {
                    if (onEnd != null) onEnd.run();
                }
            });
            va.start();
        }

        @Override
        protected void onDetachedFromWindow() {
            if (va != null) { va.cancel(); va = null; }
            super.onDetachedFromWindow();
        }

        @Override
        protected void onDraw(Canvas canvas) {
            int alpha = Math.round((1f - frac) * 245f);
            paint.setColor(baseColor | (alpha << 24));
            paint.setStrokeWidth(Math.max(1.5f, (1f - frac) * maxStroke));
            float rIn = maxR * (0.28f + frac * 0.56f);
            float rOut = maxR * (0.48f + frac * 0.52f);
            for (int i = 0; i < 8; i++) {
                double ang = Math.toRadians(i * 45.0 + 15.0);
                float cos = (float) Math.cos(ang);
                float sin = (float) Math.sin(ang);
                canvas.drawLine(cx + cos * rIn, cy + sin * rIn, cx + cos * rOut, cy + sin * rOut, paint);
            }
        }
    }

    /** Bottom sheet elastic spring entrance from screen bottom. */
    public static void sheetRise(View sheet) {
        if (!animatorsEnabled()) {
            sheet.setTranslationY(0f);
            sheet.setAlpha(1f);
            return;
        }
        float h = Math.max(UiHelper.dp(sheet.getContext(), 220),
                sheet.getContext().getResources().getDisplayMetrics().heightPixels * 0.36f);
        sheet.animate().cancel();
        sheet.setTranslationY(h);
        sheet.setAlpha(0.75f);
        sheet.animate().translationY(0f).alpha(1f)
                .setDuration(360).setInterpolator(EASE_SILKY).start();
    }

    /** Swipe-down drag dismiss on bottom sheets with spring snap-back. */
    public static void attachDragDismiss(View sheet, Runnable onDismiss) {
        if (onDismiss == null) return;
        final float[] startY = {0f};
        final boolean[] dragging = {false};
        final float threshold = UiHelper.dp(sheet.getContext(), 96);
        final float touchSlop = android.view.ViewConfiguration.get(sheet.getContext()).getScaledTouchSlop();
        sheet.setClickable(true);
        sheet.setOnTouchListener((v, ev) -> {
            int action = ev.getActionMasked();
            if (action == MotionEvent.ACTION_DOWN) {
                startY[0] = ev.getRawY();
                dragging[0] = ev.getY() < UiHelper.dp(sheet.getContext(), 96);
                return dragging[0];
            } else if (action == MotionEvent.ACTION_MOVE && dragging[0]) {
                float dy = Math.max(0f, ev.getRawY() - startY[0]);
                if (animatorsEnabled()) {
                    v.setTranslationY(dy);
                    v.setAlpha(Math.max(0.55f, 1f - dy / (threshold * 3.5f)));
                }
                return dy > touchSlop;
            } else if ((action == MotionEvent.ACTION_UP || action == MotionEvent.ACTION_CANCEL) && dragging[0]) {
                float dy = Math.max(0f, ev.getRawY() - startY[0]);
                dragging[0] = false;
                if (dy >= threshold) {
                    if (animatorsEnabled()) {
                        v.animate().translationY(v.getHeight() + UiHelper.dp(sheet.getContext(), 60))
                                .alpha(0f).setDuration(200).withEndAction(onDismiss).start();
                    } else {
                        onDismiss.run();
                    }
                } else {
                    v.animate().translationY(0f).alpha(1f)
                            .setDuration(animatorsEnabled() ? 240 : 0)
                            .setInterpolator(EASE_SPRING).start();
                }
                return dy > touchSlop;
            }
            return false;
        });
    }

    /** Smooth crossfade for password reveal / TOTP refresh. */
    public static void revealCrossfade(TextView tv, CharSequence nextText) {
        revealCrossfade(tv, nextText, tv.getCurrentTextColor());
    }

    public static void revealCrossfade(TextView tv, CharSequence nextText, int targetColor) {
        if (!animatorsEnabled()) {
            tv.setText(nextText);
            tv.setTextColor(targetColor);
            return;
        }
        tv.animate().cancel();
        tv.animate().alpha(0f).scaleY(0.86f).setDuration(105).setInterpolator(EASE_OUT)
                .withEndAction(() -> {
                    tv.setText(nextText);
                    tv.setTextColor(targetColor);
                    tv.animate().alpha(1f).scaleY(1f).setDuration(165).setInterpolator(EASE_SILKY).start();
                }).start();
    }

    /** Smooth height + slide collapse when deleting a vault row. */
    public static void animateRowCollapse(View row, Runnable onEnd) {
        if (!animatorsEnabled() || row == null || row.getHeight() <= 0) {
            if (onEnd != null) onEnd.run();
            return;
        }
        final int initH = row.getHeight();
        ValueAnimator va = ValueAnimator.ofFloat(1f, 0f);
        va.setDuration(280);
        va.setInterpolator(EASE_EMPHASIZED);
        va.addUpdateListener(a -> {
            float f = (float) a.getAnimatedValue();
            row.setAlpha(f);
            row.setTranslationX((1f - f) * UiHelper.dp(row.getContext(), 48));
            ViewGroup.LayoutParams lp = row.getLayoutParams();
            if (lp != null) {
                lp.height = Math.max(0, Math.round(initH * f));
                row.setLayoutParams(lp);
            }
        });
        va.addListener(new AnimatorListenerAdapter() {
            @Override public void onAnimationEnd(Animator animation) {
                if (onEnd != null) onEnd.run();
            }
        });
        va.start();
    }

    /** Celebratory multi-color confetti burst for 100% Vault Score / vault creation. */
    public static void fireConfetti(FrameLayout host) {
        if (host == null || !animatorsEnabled()) return;
        ConfettiBurstView cb = new ConfettiBurstView(host.getContext());
        host.addView(cb, new FrameLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.MATCH_PARENT));
        cb.start(() -> host.removeView(cb));
    }

    /** Concentric sonar radar pulses behind Fingerprint unlock & Splash hero. */
    public static final class RadarPulseView extends View {
        private final Paint paint = new Paint(Paint.ANTI_ALIAS_FLAG);
        private final int baseColor;
        private ValueAnimator anim;
        private float phase = 0f;

        public RadarPulseView(Context ctx, int color) {
            super(ctx);
            this.baseColor = color & 0x00FFFFFF;
            paint.setStyle(Paint.Style.STROKE);
            paint.setStrokeWidth(Math.max(2f, UiHelper.dp(ctx, 2)));
        }

        private void start() {
            if (!animatorsEnabled() || (anim != null && anim.isRunning())) return;
            anim = ValueAnimator.ofFloat(0f, 1f);
            anim.setDuration(2400);
            anim.setRepeatCount(ValueAnimator.INFINITE);
            anim.setInterpolator(new LinearInterpolator());
            anim.addUpdateListener(a -> {
                phase = (float) a.getAnimatedValue();
                invalidate();
            });
            anim.start();
        }

        private void stop() {
            if (anim != null) { anim.cancel(); anim = null; }
        }

        @Override protected void onAttachedToWindow() { super.onAttachedToWindow(); if (getVisibility() == VISIBLE) start(); }
        @Override protected void onDetachedFromWindow() { stop(); super.onDetachedFromWindow(); }
        @Override protected void onVisibilityChanged(View changedView, int visibility) {
            super.onVisibilityChanged(changedView, visibility);
            if (visibility == VISIBLE && isAttachedToWindow()) start();
            else stop();
        }
        @Override protected void onWindowVisibilityChanged(int visibility) {
            super.onWindowVisibilityChanged(visibility);
            if (visibility == VISIBLE && isAttachedToWindow() && getVisibility() == VISIBLE) start();
            else stop();
        }

        @Override protected void onDraw(Canvas canvas) {
            float cx = getWidth() / 2f, cy = getHeight() / 2f;
            float maxR = Math.min(cx, cy) * 0.96f;
            for (int i = 0; i < 3; i++) {
                float p = (phase + i / 3f) % 1f;
                float r = maxR * (0.28f + 0.72f * p);
                int alpha = Math.round((1f - p) * 115f);
                paint.setColor(baseColor | (alpha << 24));
                canvas.drawCircle(cx, cy, r, paint);
            }
        }
    }

    /** Sweeping metallic skeleton shimmer placeholder (App Picker / loading > 300ms). */
    public static final class SkeletonShimmerView extends View {
        private final Paint bg = new Paint(Paint.ANTI_ALIAS_FLAG);
        private final Paint shimmer = new Paint(Paint.ANTI_ALIAS_FLAG);
        private final Matrix m = new Matrix();
        private final RectF rect = new RectF();
        private LinearGradient grad;
        private float rPx;
        private float prog = -0.5f;
        private ValueAnimator anim;

        public SkeletonShimmerView(Context ctx, int radiusDp) {
            super(ctx);
            this.rPx = UiHelper.dp(ctx, radiusDp);
            bg.setColor(ThemeTokens.isDark ? 0xFF1A2235 : 0xFFE2E8F0);
        }

        private void start() {
            if (!animatorsEnabled() || (anim != null && anim.isRunning())) return;
            anim = ValueAnimator.ofFloat(-0.6f, 1.8f);
            anim.setDuration(1250);
            anim.setRepeatCount(ValueAnimator.INFINITE);
            anim.setInterpolator(new LinearInterpolator());
            anim.addUpdateListener(a -> { prog = (float) a.getAnimatedValue(); invalidate(); });
            anim.start();
        }

        private void stop() {
            if (anim != null) { anim.cancel(); anim = null; }
        }

        @Override protected void onAttachedToWindow() { super.onAttachedToWindow(); if (getVisibility() == VISIBLE) start(); }
        @Override protected void onDetachedFromWindow() { stop(); super.onDetachedFromWindow(); }
        @Override protected void onVisibilityChanged(View changedView, int visibility) {
            super.onVisibilityChanged(changedView, visibility);
            if (visibility == VISIBLE && isAttachedToWindow()) start();
            else stop();
        }
        @Override protected void onWindowVisibilityChanged(int visibility) {
            super.onWindowVisibilityChanged(visibility);
            if (visibility == VISIBLE && isAttachedToWindow() && getVisibility() == VISIBLE) start();
            else stop();
        }
        @Override protected void onSizeChanged(int w, int h, int oldw, int oldh) {
            if (w <= 0 || h <= 0) return;
            rect.set(0, 0, w, h);
            int hi = ThemeTokens.isDark ? 0x36FFFFFF : 0xAAFFFFFF;
            grad = new LinearGradient(0, 0, Math.max(80f, w * 0.45f), 0,
                    new int[]{0x00FFFFFF, hi, 0x00FFFFFF}, new float[]{0f, 0.5f, 1f}, Shader.TileMode.CLAMP);
            shimmer.setShader(grad);
        }

        @Override protected void onDraw(Canvas canvas) {
            canvas.drawRoundRect(rect, rPx, rPx, bg);
            if (grad != null && animatorsEnabled()) {
                m.setTranslate((prog - 0.2f) * getWidth(), 0f);
                grad.setLocalMatrix(m);
                canvas.drawRoundRect(rect, rPx, rPx, shimmer);
            }
        }
    }

    /** Celebratory 26-particle radial confetti burst overlay. */
    private static final class ConfettiBurstView extends View {
        private static final int N = 26;
        private final Paint paint = new Paint(Paint.ANTI_ALIAS_FLAG);
        private final float[] vx = new float[N];
        private final float[] vy = new float[N];
        private final float[] sz = new float[N];
        private final int[] col = new int[N];
        private final float grav;
        private float frac = 0f;
        private ValueAnimator va;

        ConfettiBurstView(Context ctx) {
            super(ctx);
            int[] pal = {0xFF3B82F6, 0xFF34D399, 0xFFFBBF24, 0xFFA78BFA, 0xFF38BDF8, 0xFFFB7185};
            float d = ctx.getResources().getDisplayMetrics().density;
            this.grav = 380f * d;
            for (int i = 0; i < N; i++) {
                double ang = (Math.PI * 2.0 * i) / N + (RNG.nextFloat() - 0.5f) * 0.25;
                float spd = (110f + RNG.nextFloat() * 140f) * d;
                vx[i] = (float) Math.cos(ang) * spd;
                vy[i] = (float) Math.sin(ang) * spd - 90f * d;
                sz[i] = (3.5f + RNG.nextFloat() * 4.5f) * d;
                col[i] = pal[i % pal.length];
            }
        }

        void start(Runnable onEnd) {
            va = ValueAnimator.ofFloat(0f, 1f);
            va.setDuration(920);
            va.setInterpolator(EASE_OUT);
            va.addUpdateListener(a -> { frac = (float) a.getAnimatedValue(); invalidate(); });
            va.addListener(new AnimatorListenerAdapter() {
                @Override public void onAnimationEnd(Animator animation) { if (onEnd != null) onEnd.run(); }
            });
            va.start();
        }

        @Override
        protected void onDetachedFromWindow() {
            if (va != null) { va.cancel(); va = null; }
            super.onDetachedFromWindow();
        }

        @Override protected void onDraw(Canvas canvas) {
            float sx = getWidth() / 2f;
            float sy = getHeight() * 0.26f;
            int alpha = Math.round((1f - frac) * 255f);
            for (int i = 0; i < N; i++) {
                float x = sx + vx[i] * frac;
                float y = sy + vy[i] * frac + 0.5f * grav * frac * frac;
                paint.setColor((col[i] & 0x00FFFFFF) | (alpha << 24));
                canvas.drawCircle(x, y, sz[i] * (1f - frac * 0.35f), paint);
            }
        }
    }

    public static ColorStateList accentToggleTint() {
        return new ColorStateList(
                new int[][]{new int[]{android.R.attr.state_checked}, new int[]{}},
                new int[]{0xFFFFFFFF, ThemeTokens.isDark ? 0xFFE2E8F0 : 0xFFFFFFFF}
        );
    }

    public static ColorStateList switchTrackTint() {
        return new ColorStateList(
                new int[][]{new int[]{android.R.attr.state_checked}, new int[]{}},
                new int[]{ThemeTokens.isDark ? 0xFF34D399 : 0xFF047857,
                        ThemeTokens.isDark ? 0xFF334155 : 0xFFCBD5E1}
        );
    }
}
