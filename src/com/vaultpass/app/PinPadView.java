package com.vaultpass.app;

import android.content.Context;
import android.graphics.Color;
import android.graphics.Typeface;
import android.graphics.drawable.GradientDrawable;
import android.graphics.drawable.RippleDrawable;
import android.content.res.ColorStateList;
import android.view.Gravity;
import android.view.HapticFeedbackConstants;
import android.view.View;
import android.view.ViewGroup;
import android.widget.ImageView;
import android.widget.LinearLayout;
import android.widget.TextView;

/**
 * Modern animated PIN keypad with tactile spring keys, scaling dot indicators,
 * optional fingerprint button, error shake & success emerald flash.
 */
public final class PinPadView extends LinearLayout {
    public interface Listener {
        void onPinComplete(String pin);
        void onFingerprintTap();
    }

    private final int maxLen;
    private final boolean autoSubmit;
    private final StringBuilder digits = new StringBuilder();
    private final View[] dots;
    private final LinearLayout dotsRow;
    private Listener listener;
    private boolean locked = false;
    private int stateToken = 0;
    private final android.os.Handler pinHandler = new android.os.Handler(android.os.Looper.getMainLooper());

    public PinPadView(Context ctx, int pinLength, boolean autoSubmitOnFull, boolean showFingerprintKey) {
        super(ctx);
        this.maxLen = Math.max(4, Math.min(8, pinLength));
        this.autoSubmit = autoSubmitOnFull;
        setOrientation(VERTICAL);
        setGravity(Gravity.CENTER_HORIZONTAL);

        dotsRow = new LinearLayout(ctx);
        dotsRow.setOrientation(HORIZONTAL);
        dotsRow.setGravity(Gravity.CENTER);
        dots = new View[maxLen];
        int dSize = UiHelper.dp(ctx, 14);
        int gap = UiHelper.dp(ctx, 12);
        for (int i = 0; i < maxLen; i++) {
            View dot = new View(ctx);
            dot.setBackground(UiHelper.roundRect(Color.TRANSPARENT, UiHelper.STROKE_BRIGHT, 2, ctx, 7));
            LayoutParams lp = new LayoutParams(dSize, dSize);
            if (i > 0) lp.setMarginStart(gap);
            dotsRow.addView(dot, lp);
            dots[i] = dot;
        }
        addView(dotsRow, UiHelper.lpMatchWrap(ctx, 6, 20));

        String[][] rows = {
                {"1", "2", "3"},
                {"4", "5", "6"},
                {"7", "8", "9"},
                {showFingerprintKey ? "BIO" : "CLR", "0", "DEL"}
        };
        for (int r = 0; r < rows.length; r++) {
            LinearLayout row = new LinearLayout(ctx);
            row.setOrientation(HORIZONTAL);
            row.setGravity(Gravity.CENTER);
            for (int c = 0; c < 3; c++) {
                String k = rows[r][c];
                View key = makeKey(ctx, k);
                LayoutParams klp = new LayoutParams(UiHelper.dp(ctx, 70), UiHelper.dp(ctx, 70));
                if (c > 0) klp.setMarginStart(UiHelper.dp(ctx, 18));
                row.addView(key, klp);
            }
            LayoutParams rlp = new LayoutParams(ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.WRAP_CONTENT);
            if (r > 0) rlp.topMargin = UiHelper.dp(ctx, 14);
            addView(row, rlp);
        }
    }

    @Override
    protected void onDetachedFromWindow() {
        stateToken++;
        for (View dot : dots) {
            if (dot != null) dot.animate().cancel();
        }
        pinHandler.removeCallbacksAndMessages(null);
        super.onDetachedFromWindow();
    }

    public void setListener(Listener l) {
        this.listener = l;
    }

    public String getPin() {
        return digits.toString();
    }

    public void clear() {
        stateToken++;
        digits.setLength(0);
        locked = false;
        refreshDots(UiHelper.ACCENT_LIGHT, true);
    }

    public void showError() {
        final int tok = ++stateToken;
        locked = true;
        refreshDots(UiHelper.DANGER, false);
        AnimHelper.shake(dotsRow);
        pinHandler.postDelayed(() -> {
            if (!isAttachedToWindow() || tok != stateToken) return;
            digits.setLength(0);
            locked = false;
            refreshDots(UiHelper.ACCENT_LIGHT, false);
        }, 560);
    }

    public void showSuccess() {
        final int tok = ++stateToken;
        locked = true;
        for (int i = 0; i < maxLen; i++) {
            final int idx = i;
            pinHandler.postDelayed(() -> {
                if (!isAttachedToWindow() || tok != stateToken) return;
                dots[idx].setBackground(UiHelper.roundRect(UiHelper.OK, 0, 0, getContext(), 7));
                AnimHelper.bump(dots[idx], 1.38f);
            }, i * 42L);
        }
    }

    private View makeKey(Context ctx, String token) {
        LinearLayout key = new LinearLayout(ctx);
        key.setGravity(Gravity.CENTER);
        boolean isNum = token.length() == 1;
        key.setBackground(isNum
                ? UiHelper.rippleLiquidGlass(ctx, UiHelper.SURFACE, UiHelper.SURFACE_ELEVATED,
                        UiHelper.isDark() ? 0x38FFFFFF : 0xFFFFFFFF, UiHelper.STROKE_BRIGHT, 35)
                : new RippleDrawable(ColorStateList.valueOf(UiHelper.GLASS_RIPPLE),
                        UiHelper.roundRect(Color.TRANSPARENT, 0, 0, ctx, 35),
                        UiHelper.roundRect(Color.WHITE, 0, 0, ctx, 35)));
        key.setClickable(true);
        key.setFocusable(true);
        AnimHelper.attachPressBounce(key, 0.90f);

        if ("BIO".equals(token)) {
            ImageView iv = new ImageView(ctx);
            iv.setImageResource(R.drawable.ic_fingerprint);
            iv.setColorFilter(UiHelper.ACCENT_LIGHT);
            key.setContentDescription(Lang.tr(ctx, "Unlock with fingerprint", "फ़िंगरप्रिंट से अनलॉक करें", "ફિંગરપ્રિન્ટથી અનલૉક કરો"));
            key.addView(iv, new LayoutParams(UiHelper.dp(ctx, 26), UiHelper.dp(ctx, 26)));
            key.setOnClickListener(v -> {
                v.performHapticFeedback(HapticFeedbackConstants.VIRTUAL_KEY);
                if (!locked && listener != null) listener.onFingerprintTap();
            });
        } else if ("DEL".equals(token)) {
            ImageView iv = new ImageView(ctx);
            iv.setImageResource(R.drawable.ic_back);
            iv.setColorFilter(UiHelper.TEXT_SEC);
            key.setContentDescription(Lang.tr(ctx, "Delete digit", "अंक हटाएँ", "અંક કાઢો"));
            key.addView(iv, new LayoutParams(UiHelper.dp(ctx, 22), UiHelper.dp(ctx, 22)));
            key.setOnClickListener(v -> {
                v.performHapticFeedback(HapticFeedbackConstants.VIRTUAL_KEY);
                if (locked || digits.length() == 0) return;
                stateToken++;
                digits.deleteCharAt(digits.length() - 1);
                refreshDots(UiHelper.ACCENT_LIGHT, true);
            });
            key.setOnLongClickListener(v -> {
                if (!locked) clear();
                return true;
            });
        } else if ("CLR".equals(token)) {
            TextView tv = UiHelper.label(ctx, Lang.tr(ctx, "Clear", "साफ़", "સાફ"), 12, UiHelper.TEXT_MUTED, true);
            key.addView(tv);
            key.setOnClickListener(v -> {
                v.performHapticFeedback(HapticFeedbackConstants.VIRTUAL_KEY);
                if (!locked) clear();
            });
        } else {
            TextView tv = UiHelper.label(ctx, token, 27, UiHelper.TEXT, false);
            tv.setTypeface(UiHelper.getFont(ctx, 400));
            tv.setIncludeFontPadding(false);
            key.addView(tv);
            key.setOnClickListener(v -> {
                v.performHapticFeedback(HapticFeedbackConstants.VIRTUAL_KEY);
                if (locked || digits.length() >= maxLen) return;
                digits.append(token);
                int idx = digits.length() - 1;
                refreshDots(UiHelper.ACCENT_LIGHT, true);
                dots[idx].animate().withEndAction(null).cancel();
                if (AnimHelper.motionEnabled(getContext())) {
                    dots[idx].setScaleX(0.55f);
                    dots[idx].setScaleY(0.55f);
                    dots[idx].animate().scaleX(1.22f).scaleY(1.22f).setDuration(110)
                            .withEndAction(() -> {
                                if (!isAttachedToWindow()) return;
                                dots[idx].animate().scaleX(1f).scaleY(1f)
                                        .setDuration(150).setInterpolator(AnimHelper.EASE_SPRING).start();
                            }).start();
                } else {
                    dots[idx].setScaleX(1f);
                    dots[idx].setScaleY(1f);
                }
                if (autoSubmit && digits.length() == maxLen && listener != null) {
                    final String pin = digits.toString();
                    final int tok = ++stateToken;
                    locked = true;
                    postDelayed(() -> {
                        if (isAttachedToWindow() && tok == stateToken && listener != null) {
                            listener.onPinComplete(pin);
                        }
                    }, 110);
                }
            });
        }
        return key;
    }

    private void refreshDots(int fillCol, boolean subtleScale) {
        for (int i = 0; i < maxLen; i++) {
            boolean filled = i < digits.length();
            dots[i].setBackground(filled
                    ? UiHelper.roundRect(fillCol, 0, 0, getContext(), 7)
                    : UiHelper.roundRect(Color.TRANSPARENT, UiHelper.STROKE_BRIGHT, 2, getContext(), 7));
            if (subtleScale && !filled) {
                dots[i].animate().scaleX(1f).scaleY(1f).setDuration(120).start();
            }
        }
    }
}
