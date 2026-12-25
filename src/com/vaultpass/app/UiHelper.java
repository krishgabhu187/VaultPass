package com.vaultpass.app;

import android.app.Activity;
import android.content.ClipData;
import android.content.ClipDescription;
import android.content.ClipboardManager;
import android.content.Context;
import android.content.Intent;
import android.content.res.ColorStateList;
import android.graphics.Color;
import android.graphics.Typeface;
import android.graphics.drawable.Drawable;
import android.graphics.drawable.GradientDrawable;
import android.graphics.drawable.LayerDrawable;
import android.graphics.drawable.RippleDrawable;
import android.net.Uri;
import android.os.Build;
import android.os.PersistableBundle;
import android.provider.Settings;
import android.text.InputType;
import android.text.TextUtils;
import android.util.TypedValue;
import android.view.Gravity;
import android.view.View;
import android.view.ViewGroup;
import android.view.WindowInsets;
import android.view.WindowManager;
import android.view.autofill.AutofillManager;
import android.widget.Button;
import android.widget.EditText;
import android.widget.ImageButton;
import android.widget.ImageView;
import android.widget.LinearLayout;
import android.widget.Switch;
import android.widget.TextView;
import android.widget.Toast;

import java.util.Locale;

/**
 * VaultPass 4.0 — iPhone 18 Pro Max Liquid Glass Design System.
 * Translucent multi-layer smoked glass panels, specular inner top-edge bevel sheen,
 * luminous Sapphire-Cyan refractive capsule controls, and generous Apple spatial rhythm.
 */
public final class UiHelper {
    public static int BG = 0xFF05070D;
    public static int SURFACE = 0xCC111827;
    public static int SURFACE_ELEVATED = 0xE2182236;
    public static int SURFACE2 = 0xCC1F293D;
    public static int STROKE = 0x26FFFFFF;
    public static int STROKE_BRIGHT = 0x42FFFFFF;
    public static int NAV_BG = 0xD80D1422;

    // Luminous Liquid Sapphire -> Ice Cyan Accent (synced by ThemeTokens)
    public static int ACCENT = 0xFF3B82F6;
    public static int ACCENT_DEEP = 0xFF1D4ED8;
    public static int ACCENT_LIGHT = 0xFF60A5FA;
    public static int ACCENT_SOFT = 0x2B3B82F6;
    public static int ON_ACCENT = 0xFFFFFFFF;
    public static int ACCENT2 = 0xFF38BDF8;
    public static int INDIGO = 0xFFA5B4FC;

    // Crisp Glass Semantic Accents
    public static int OK = 0xFF34D399;
    public static int OK_SOFT = 0x2634D399;
    public static int WARN = 0xFFFBBF24;
    public static int WARN_SOFT = 0x26FBBF24;
    public static int DANGER = 0xFFF87171;
    public static int DANGER_SOFT = 0x26F87171;

    // Optical High-Contrast Neutrals
    public static int TEXT = 0xFFFFFFFF;
    public static int TEXT_SEC = 0xFFAEB8CC;
    public static int TEXT_MUTED = 0xFF7E8AA4;

    // Centralized Liquid Glass design tokens (synced dynamically for Dark & Light)
    public static int GLASS_MODAL_TOP = 0xF0151F33;
    public static int GLASS_MODAL_BOT = 0xF60A101D;
    public static int GLASS_MODAL_SPEC = 0x36FFFFFF;
    public static int GLASS_MODAL_RIM = 0x4060A5FA;
    public static int GLASS_CARD_TOP = 0xDC111827;
    public static int GLASS_CARD_BOT = 0xD20C1220;
    public static int GLASS_CARD_SPEC = 0x22FFFFFF;
    public static int GLASS_CARD_RIM = 0x28FFFFFF;
    public static int GLASS_GROUP_TOP = 0xD6111827;
    public static int GLASS_GROUP_BOT = 0xCC0D1322;
    public static int GLASS_INPUT_TOP = 0xC40A101D;
    public static int GLASS_INPUT_BOT = 0xBC070B14;
    public static int GLASS_INPUT_FOCUS_TOP = 0xDC111E36;
    public static int GLASS_INPUT_FOCUS_BOT = 0xD40A1426;
    public static int GLASS_INPUT_FOCUS_RIM = 0xCC3B82F6;
    public static int GLASS_WELL_TOP = 0xC8090E1A;
    public static int GLASS_WELL_BOT = 0xC005080F;
    public static int GLASS_DOCK_TOP = 0xE6141F33;
    public static int GLASS_DOCK_BOT = 0xEE0B1220;
    public static int GLASS_DOCK_RIM = 0x3DFFFFFF;
    public static int GLASS_BTN_SEC_TOP = 0xD41E293D;
    public static int GLASS_BTN_SEC_BOT = 0xC8141D2E;
    public static int GLASS_DIVIDER = 0x16FFFFFF;
    public static int GLASS_RIPPLE = 0x24FFFFFF;

    public static boolean isDark() {
        return ThemeTokens.isDark;
    }

    /** Native 24dp glass blur on Android 12+ (API 31+); clean solid/translucent fallback on older OS. */
    public static void applyBlurIfSupported(View view, float radiusDp) {
        if (view == null || Build.VERSION.SDK_INT < 31) return;
        try {
            float r = dp(view.getContext(), Math.round(radiusDp));
            view.setRenderEffect(android.graphics.RenderEffect.createBlurEffect(
                    r, r, android.graphics.Shader.TileMode.CLAMP));
        } catch (Throwable ignored) {}
    }

    /** Minimal draggable bottom sheet handle pill. */
    public static View sheetHandle(Context ctx) {
        View handle = new View(ctx);
        handle.setBackground(roundRect(isDark() ? 0x55FFFFFF : 0x330B0F19, 0, 0, ctx, 3));
        LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(dp(ctx, 40), dp(ctx, 4));
        lp.gravity = Gravity.CENTER_HORIZONTAL;
        lp.bottomMargin = dp(ctx, 14);
        handle.setLayoutParams(lp);
        return handle;
    }

    /** Presents a Liquid Glass bottom sheet rising from the bottom with dim scrim & spring animation. */
    public static android.app.AlertDialog showGlassSheet(Activity a, View sheet, boolean cancelable) {
        android.app.AlertDialog dialog = new android.app.AlertDialog.Builder(a, android.R.style.Theme_Material_Dialog_Alert)
                .setView(sheet)
                .setCancelable(cancelable)
                .create();
        android.view.Window w = dialog.getWindow();
        if (w != null) {
            w.setBackgroundDrawableResource(android.R.color.transparent);
            w.setDimAmount(isDark() ? 0.68f : 0.36f);
            w.setGravity(Gravity.BOTTOM);
            w.setLayout(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT);
        }
        if (!a.isFinishing() && !a.isDestroyed()) {
            try {
                dialog.show();
                if (w != null) w.setLayout(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT);
                AnimHelper.sheetRise(sheet);
                AnimHelper.attachDragDismiss(sheet, cancelable ? dialog::dismiss : null);
            } catch (Throwable ignored) {}
        }
        return dialog;
    }

    // Refined muted-luxury monogram gradients
    private static final int[][] AVATAR_PALETTE = {
            {0xFF3B82F6, 0xFF1E40AF},
            {0xFF6366F1, 0xFF3730A3},
            {0xFF0EA5E9, 0xFF075985},
            {0xFF10B981, 0xFF065F46},
            {0xFF8B5CF6, 0xFF5B21B6},
            {0xFFD97706, 0xFF92400E},
            {0xFFE11D48, 0xFF9F1239}
    };

    private UiHelper() {}

    public static int dp(Context ctx, int value) {
        return Math.round(TypedValue.applyDimension(
                TypedValue.COMPLEX_UNIT_DIP, value, ctx.getResources().getDisplayMetrics()));
    }

    public static GradientDrawable roundRect(int fill, int strokeColor, int strokeDp, Context ctx, int radiusDp) {
        GradientDrawable d = new GradientDrawable();
        d.setColor(fill);
        d.setCornerRadius(dp(ctx, radiusDp));
        if (strokeDp > 0) d.setStroke(dp(ctx, strokeDp), strokeColor);
        return d;
    }

    public static GradientDrawable gradientRect(int startColor, int endColor, int strokeColor, int strokeDp, Context ctx, int radiusDp) {
        GradientDrawable d = new GradientDrawable(GradientDrawable.Orientation.TL_BR, new int[]{startColor, endColor});
        d.setCornerRadius(dp(ctx, radiusDp));
        if (strokeDp > 0) d.setStroke(dp(ctx, strokeDp), strokeColor);
        return d;
    }

    public static RippleDrawable rippleRect(int fill, int strokeColor, int strokeDp, Context ctx, int radiusDp) {
        GradientDrawable base = roundRect(fill, strokeColor, strokeDp, ctx, radiusDp);
        GradientDrawable mask = roundRect(Color.WHITE, 0, 0, ctx, radiusDp);
        return new RippleDrawable(ColorStateList.valueOf(GLASS_RIPPLE), base, mask);
    }

    public static RippleDrawable rippleGradient(int startColor, int endColor, Context ctx, int radiusDp) {
        Drawable base = liquidGlass(ctx, startColor, endColor, 0x4AFFFFFF, 0x55BAE6FD, radiusDp);
        GradientDrawable mask = roundRect(Color.WHITE, 0, 0, ctx, radiusDp);
        return new RippleDrawable(ColorStateList.valueOf(0x36FFFFFF), base, mask);
    }

    /** Multi-layer iPhone 18 Pro Max Liquid Glass surface (translucent smoked body + top specular rim + bottom bounce). */
    public static LayerDrawable liquidGlass(Context ctx, int topFill, int botFill,
                                            int topSpecular, int rimColor, int radiusDp) {
        int rPx = dp(ctx, radiusDp);
        GradientDrawable body = new GradientDrawable(
                GradientDrawable.Orientation.TL_BR, new int[]{topFill, botFill});
        body.setCornerRadius(rPx);
        body.setStroke(Math.max(1, dp(ctx, 1)), rimColor);

        // Delicate specular light catch along top glass bevel
        GradientDrawable sheen = new GradientDrawable(
                GradientDrawable.Orientation.TOP_BOTTOM,
                new int[]{topSpecular, 0x00FFFFFF, 0x00FFFFFF, 0x1093C5FD});
        sheen.setCornerRadius(Math.max(0, rPx - dp(ctx, 1)));

        int inset = Math.max(1, dp(ctx, 1));
        LayerDrawable ld = new LayerDrawable(new Drawable[]{body, sheen}) {
            @Override
            public boolean getPadding(android.graphics.Rect padding) {
                padding.set(0, 0, 0, 0);
                return false;
            }
        };
        ld.setLayerInset(1, inset, inset, inset, inset);
        return ld;
    }

    public static RippleDrawable rippleLiquidGlass(Context ctx, int topFill, int botFill,
                                                   int topSpecular, int rimColor, int radiusDp) {
        LayerDrawable base = liquidGlass(ctx, topFill, botFill, topSpecular, rimColor, radiusDp);
        GradientDrawable mask = roundRect(Color.WHITE, 0, 0, ctx, radiusDp);
        return new RippleDrawable(ColorStateList.valueOf(GLASS_RIPPLE), base, mask);
    }

    public static String str(Context ctx, int resId) {
        return ctx.getString(resId);
    }

    /** Expands small icon hitboxes to at least 48x48dp dynamically, skipping hidden/GONE views. */
    public static void ensureMinTouchTarget(View v) {
        if (v == null) return;
        View.OnLayoutChangeListener updater = (view, l, t, r, b, ol, ot, or, ob) -> updateTouchDelegate(view);
        v.addOnLayoutChangeListener(updater);
        v.post(() -> updateTouchDelegate(v));
    }

    private static void updateTouchDelegate(View v) {
        if (v == null || !(v.getParent() instanceof View)) return;
        View parent = (View) v.getParent();
        android.view.TouchDelegate existing = parent.getTouchDelegate();
        MultiTouchDelegate multi;
        if (existing instanceof MultiTouchDelegate) {
            multi = (MultiTouchDelegate) existing;
        } else {
            multi = new MultiTouchDelegate(parent);
            parent.setTouchDelegate(multi);
        }
        if (v.getVisibility() != View.VISIBLE || v.getWidth() <= 0 || v.getHeight() <= 0) {
            multi.remove(v);
            return;
        }
        int minPx = dp(v.getContext(), 48);
        android.graphics.Rect r = new android.graphics.Rect();
        v.getHitRect(r);
        int dw = minPx - r.width();
        int dh = minPx - r.height();
        if (dw <= 0 && dh <= 0) {
            multi.remove(v);
            return;
        }
        if (dw > 0) { r.left -= dw / 2; r.right += (dw + 1) / 2; }
        if (dh > 0) { r.top -= dh / 2; r.bottom += (dh + 1) / 2; }
        multi.add(new android.view.TouchDelegate(r, v), v);
    }

    private static final class MultiTouchDelegate extends android.view.TouchDelegate {
        private final java.util.Map<View, android.view.TouchDelegate> delegates = new java.util.WeakHashMap<>();
        private android.view.TouchDelegate active;

        MultiTouchDelegate(View parent) {
            super(new android.graphics.Rect(), parent);
        }

        void add(android.view.TouchDelegate d, View v) {
            delegates.put(v, d);
        }

        void remove(View v) {
            delegates.remove(v);
        }

        @Override
        public boolean onTouchEvent(android.view.MotionEvent event) {
            int action = event.getActionMasked();
            if (action == android.view.MotionEvent.ACTION_DOWN) {
                for (java.util.Map.Entry<View, android.view.TouchDelegate> entry : delegates.entrySet()) {
                    View target = entry.getKey();
                    if (target == null || !target.isShown()) continue;
                    android.view.TouchDelegate d = entry.getValue();
                    if (d.onTouchEvent(event)) {
                        active = d;
                        return true;
                    }
                }
                return false;
            }
            if (active != null) {
                boolean handled = active.onTouchEvent(event);
                if (action == android.view.MotionEvent.ACTION_UP || action == android.view.MotionEvent.ACTION_CANCEL) {
                    active = null;
                }
                return handled;
            }
            return false;
        }
    }

    /** Deep smoked iPhone 18 Pro Max Liquid Glass modal panel. */
    public static LinearLayout glassModalCard(Context ctx, int radiusDp, int padDp) {
        LinearLayout ll = new LinearLayout(ctx);
        ll.setOrientation(LinearLayout.VERTICAL);
        ll.setBackground(liquidGlass(ctx, GLASS_MODAL_TOP, GLASS_MODAL_BOT, GLASS_MODAL_SPEC, GLASS_MODAL_RIM, radiusDp));
        ll.setElevation(dp(ctx, 22));
        int p = dp(ctx, padDp);
        ll.setPadding(p, p, p, p);
        return ll;
    }

    public static android.app.AlertDialog showGlassDialog(Activity a, View card, boolean cancelable) {
        android.app.AlertDialog dialog = new android.app.AlertDialog.Builder(a, android.R.style.Theme_Material_Dialog_Alert)
                .setView(card)
                .setCancelable(cancelable)
                .create();
        if (dialog.getWindow() != null) {
            dialog.getWindow().setBackgroundDrawableResource(android.R.color.transparent);
            dialog.getWindow().setDimAmount(isDark() ? 0.70f : 0.36f);
        }
        if (!a.isFinishing() && !a.isDestroyed()) {
            try {
                dialog.show();
                AnimHelper.entranceRise(card, 0, 22, 0.93f);
            } catch (Throwable ignored) {}
        }
        return dialog;
    }

    public static void showGlassConfirm(Activity a, String eyebrow, String title, String message,
                                        String positiveLabel, boolean destructive, Runnable onConfirm) {
        if (a.isFinishing() || a.isDestroyed()) return;
        LinearLayout card = glassModalCard(a, 28, 22);
        if (eyebrow != null && !eyebrow.isEmpty()) {
            TextView ey = label(a, eyebrow.toUpperCase(Locale.ROOT), 10, destructive ? DANGER : ACCENT_LIGHT, true);
            ey.setLetterSpacing(0.12f);
            card.addView(ey);
        }
        card.addView(label(a, title, 19, TEXT, true), lpMatchWrap(a, 4, message == null || message.isEmpty() ? 16 : 6));
        if (message != null && !message.isEmpty()) {
            TextView msgTv = label(a, message, 13, TEXT_SEC, false);
            msgTv.setLineSpacing(dp(a, 2), 1f);
            card.addView(msgTv, lpMatchWrap(a, 0, 18));
        }
        final android.app.AlertDialog[] ref = new android.app.AlertDialog[1];
        LinearLayout btns = new LinearLayout(a);
        btns.setOrientation(LinearLayout.HORIZONTAL);
        Button cancel = secondaryButton(a, Lang.tr(a, "Cancel", "रद्द करें", "રદ કરો"));
        cancel.setOnClickListener(v -> { if (ref[0] != null) ref[0].dismiss(); });
        Button confirm = destructive ? dangerButton(a, positiveLabel) : primaryButton(a, positiveLabel);
        confirm.setOnClickListener(v -> {
            if (ref[0] != null) ref[0].dismiss();
            if (onConfirm != null) onConfirm.run();
        });
        LinearLayout.LayoutParams lp1 = new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f);
        lp1.setMarginEnd(dp(a, 8));
        btns.addView(cancel, lp1);
        btns.addView(confirm, new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f));
        card.addView(btns);
        ref[0] = showGlassDialog(a, card, true);
    }

    public static void showGlassInfo(Activity a, String eyebrow, String title, String message, String okLabel) {
        if (a.isFinishing() || a.isDestroyed()) return;
        LinearLayout card = glassModalCard(a, 28, 22);
        if (eyebrow != null && !eyebrow.isEmpty()) {
            TextView ey = label(a, eyebrow.toUpperCase(Locale.ROOT), 10, ACCENT_LIGHT, true);
            ey.setLetterSpacing(0.12f);
            card.addView(ey);
        }
        card.addView(label(a, title, 19, TEXT, true), lpMatchWrap(a, 4, 10));
        TextView msgTv = label(a, message, 13, TEXT_SEC, false);
        msgTv.setLineSpacing(dp(a, 3), 1f);
        card.addView(msgTv, lpMatchWrap(a, 0, 18));
        final android.app.AlertDialog[] ref = new android.app.AlertDialog[1];
        Button ok = primaryButton(a, okLabel);
        ok.setOnClickListener(v -> { if (ref[0] != null) ref[0].dismiss(); });
        card.addView(ok);
        ref[0] = showGlassDialog(a, card, true);
    }

    public interface MenuPickListener { void onPick(int index); }

    public static void showGlassMenu(Activity a, String eyebrow, String title,
                                     String[] items, int[] icons, int[] tints, MenuPickListener listener) {
        if (a.isFinishing() || a.isDestroyed()) return;
        LinearLayout card = glassModalCard(a, 28, 20);
        if (eyebrow != null && !eyebrow.isEmpty()) {
            TextView ey = label(a, eyebrow.toUpperCase(Locale.ROOT), 10, ACCENT_LIGHT, true);
            ey.setLetterSpacing(0.12f);
            card.addView(ey);
        }
        TextView tTv = label(a, title, 19, TEXT, true);
        tTv.setSingleLine(true);
        tTv.setEllipsize(TextUtils.TruncateAt.END);
        card.addView(tTv, lpMatchWrap(a, 4, 14));

        LinearLayout menu = groupedCard(a);
        final android.app.AlertDialog[] ref = new android.app.AlertDialog[1];
        for (int i = 0; i < items.length; i++) {
            final int idx = i;
            if (i > 0) menu.addView(insetDivider(a, 58));
            int tint = tints != null && i < tints.length ? tints[i] : TEXT;
            int iconRes = icons != null && i < icons.length ? icons[i] : R.drawable.ic_shield_mono;
            int bgTint = (tint & 0x00FFFFFF) | 0x26000000;
            LinearLayout row = actionRow(a, iconRes, tint, bgTint, items[i], null, null, true, v -> {
                if (ref[0] != null) ref[0].dismiss();
                if (listener != null) listener.onPick(idx);
            });
            row.setMinimumHeight(dp(a, 50));
            TextView rowTitle = (TextView) ((LinearLayout) row.getChildAt(1)).getChildAt(0);
            if (tint == DANGER) rowTitle.setTextColor(DANGER);
            menu.addView(row);
        }
        card.addView(menu, lpMatchWrap(a, 0, 14));
        Button cancel = secondaryButton(a, Lang.tr(a, "Cancel", "रद्द करें", "રદ કરો"));
        cancel.setOnClickListener(v -> { if (ref[0] != null) ref[0].dismiss(); });
        card.addView(cancel);
        ref[0] = showGlassDialog(a, card, true);
    }

    /** Horizontal Liquid Glass input container owning background/focus so icons never overlap text. */
    public static LinearLayout glassInputRow(Context ctx, EditText et, int leadingIconRes, View trailingView) {
        LinearLayout box = new LinearLayout(ctx);
        box.setOrientation(LinearLayout.HORIZONTAL);
        box.setGravity(Gravity.CENTER_VERTICAL);
        box.setMinimumHeight(dp(ctx, 52));
        box.setClipChildren(true);
        box.setClipToPadding(true);
        final int padStart = dp(ctx, leadingIconRes != 0 ? 16 : 6);
        final int padEnd = dp(ctx, trailingView != null ? 8 : 14);
        box.setBackground(liquidGlass(ctx, GLASS_INPUT_TOP, GLASS_INPUT_BOT,
                isDark() ? 0x20FFFFFF : 0xFFFFFFFF, isDark() ? 0x34FFFFFF : 0x200B0F19, 16));
        box.setPadding(padStart, 0, padEnd, 0);
        if (leadingIconRes != 0) {
            ImageView iv = new ImageView(ctx);
            iv.setImageResource(leadingIconRes);
            iv.setScaleType(ImageView.ScaleType.FIT_CENTER);
            iv.setColorFilter(ACCENT_LIGHT);
            LinearLayout.LayoutParams ilp = new LinearLayout.LayoutParams(dp(ctx, 18), dp(ctx, 18));
            ilp.setMarginEnd(dp(ctx, 10));
            box.addView(iv, ilp);
        }
        et.setBackgroundColor(Color.TRANSPARENT);
        et.setGravity(Gravity.CENTER_VERTICAL | Gravity.START);
        if ((et.getInputType() & InputType.TYPE_TEXT_FLAG_MULTI_LINE) == 0) {
            et.setIncludeFontPadding(false);
        }
        et.setOnFocusChangeListener((v, hasFocus) -> {
            box.setBackground(hasFocus
                    ? liquidGlass(ctx, GLASS_INPUT_FOCUS_TOP, GLASS_INPUT_FOCUS_BOT,
                            isDark() ? 0x2CFFFFFF : 0xFFFFFFFF, GLASS_INPUT_FOCUS_RIM, 16)
                    : liquidGlass(ctx, GLASS_INPUT_TOP, GLASS_INPUT_BOT,
                            isDark() ? 0x20FFFFFF : 0xFFFFFFFF, isDark() ? 0x34FFFFFF : 0x200B0F19, 16));
            box.setPadding(padStart, 0, padEnd, 0);
        });
        et.setPadding(dp(ctx, leadingIconRes != 0 ? 2 : 10), dp(ctx, 12), dp(ctx, 6), dp(ctx, 12));
        box.addView(et, new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f));
        if (trailingView != null) box.addView(trailingView);
        return box;
    }

    public static void applySecureFlag(Activity a) {
        if (VaultSession.isSecureFlagEnabled(a)) {
            a.getWindow().addFlags(WindowManager.LayoutParams.FLAG_SECURE);
        } else {
            a.getWindow().clearFlags(WindowManager.LayoutParams.FLAG_SECURE);
        }
        SecurityShield.hardenWindow(a);
    }

    public static void applySystemBarInsets(View root, boolean padBottom) {
        final int pL = root.getPaddingLeft();
        final int pT = root.getPaddingTop();
        final int pR = root.getPaddingRight();
        final int pB = root.getPaddingBottom();
        root.setOnApplyWindowInsetsListener((v, insets) -> {
            int top, bottom, left, right;
            if (Build.VERSION.SDK_INT >= 30) {
                android.graphics.Insets sb = insets.getInsets(
                        WindowInsets.Type.systemBars() | WindowInsets.Type.ime());
                top = sb.top;
                bottom = sb.bottom;
                left = sb.left;
                right = sb.right;
            } else {
                top = getLegacyTop(insets);
                bottom = getLegacyBottom(insets);
                left = getLegacyLeft(insets);
                right = getLegacyRight(insets);
            }
            v.setPadding(pL + left, pT + top, pR + right, pB + (padBottom ? bottom : 0));
            return insets;
        });
        if (root.isAttachedToWindow()) {
            root.requestApplyInsets();
        } else {
            root.addOnAttachStateChangeListener(new View.OnAttachStateChangeListener() {
                @Override public void onViewAttachedToWindow(View v) {
                    v.removeOnAttachStateChangeListener(this);
                    v.requestApplyInsets();
                }
                @Override public void onViewDetachedFromWindow(View v) {}
            });
        }
    }

    @SuppressWarnings("deprecation") private static int getLegacyTop(WindowInsets i) { return i.getSystemWindowInsetTop(); }
    @SuppressWarnings("deprecation") private static int getLegacyBottom(WindowInsets i) { return i.getSystemWindowInsetBottom(); }
    @SuppressWarnings("deprecation") private static int getLegacyLeft(WindowInsets i) { return i.getSystemWindowInsetLeft(); }
    @SuppressWarnings("deprecation") private static int getLegacyRight(WindowInsets i) { return i.getSystemWindowInsetRight(); }

    private static Typeface fontReg, fontMed, fontBold;

    /** Bundled Inter (SIL OFL) Typeface loader — 400 Regular, 500 Medium, 700 Bold. */
    public static Typeface getFont(Context ctx, int weight) {
        try {
            if (weight >= 650) {
                if (fontBold == null) fontBold = ctx.getResources().getFont(R.font.inter_bold);
                return fontBold;
            }
            if (weight >= 480) {
                if (fontMed == null) fontMed = ctx.getResources().getFont(R.font.inter_medium);
                return fontMed;
            }
            if (fontReg == null) fontReg = ctx.getResources().getFont(R.font.inter_regular);
            return fontReg;
        } catch (Throwable t) {
            return weight >= 650 ? Typeface.DEFAULT_BOLD : Typeface.DEFAULT;
        }
    }

    public static TextView label(Context ctx, String text, int sizeSp, int color, boolean bold) {
        TextView tv = new TextView(ctx);
        tv.setText(text);
        tv.setTextSize(TypedValue.COMPLEX_UNIT_SP, sizeSp);
        tv.setTextColor(color);
        tv.setTypeface(getFont(ctx, bold ? 700 : 400));
        return tv;
    }

    /** Sculpted translucent Liquid Glass card with luminous specular bevel border. */
    public static LinearLayout card(Context ctx, int fill, int strokeColor, int radiusDp, int padDp) {
        LinearLayout ll = new LinearLayout(ctx);
        ll.setOrientation(LinearLayout.VERTICAL);
        if (fill == SURFACE) {
            ll.setBackground(liquidGlass(ctx, GLASS_CARD_TOP, GLASS_CARD_BOT, GLASS_CARD_SPEC,
                    strokeColor == STROKE ? GLASS_CARD_RIM : strokeColor, radiusDp));
        } else {
            ll.setBackground(liquidGlass(ctx, fill, fill, isDark() ? 0x20FFFFFF : 0x38FFFFFF, strokeColor, radiusDp));
        }
        int p = dp(ctx, padDp);
        ll.setPadding(p, p, p, p);
        return ll;
    }

    /** Grouped frosted Liquid Glass inset card container (edge-to-edge ripples, bright optical rim). */
    public static LinearLayout groupedCard(Context ctx) {
        LinearLayout ll = new LinearLayout(ctx);
        ll.setOrientation(LinearLayout.VERTICAL);
        ll.setBackground(liquidGlass(ctx, GLASS_GROUP_TOP, GLASS_GROUP_BOT,
                isDark() ? 0x24FFFFFF : 0xD0FFFFFF, isDark() ? 0x34FFFFFF : STROKE, 24));
        ll.setClipToOutline(true);
        return ll;
    }

    public static TextView sectionHeader(Context ctx, String text) {
        TextView tv = label(ctx, text.toUpperCase(Locale.ROOT), 12, TEXT_MUTED, true);
        tv.setLetterSpacing(0.08f);
        tv.setIncludeFontPadding(false);
        tv.setPadding(dp(ctx, 4), 0, dp(ctx, 4), 0);
        return tv;
    }

    public static View divider(Context ctx, int topDp, int bottomDp) {
        View v = new View(ctx);
        v.setBackgroundColor(GLASS_DIVIDER);
        LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, Math.max(1, dp(ctx, 1)));
        lp.topMargin = dp(ctx, topDp);
        lp.bottomMargin = dp(ctx, bottomDp);
        v.setLayoutParams(lp);
        return v;
    }

    public static View insetDivider(Context ctx, int startDp) {
        View v = new View(ctx);
        v.setBackgroundColor(GLASS_DIVIDER);
        LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, Math.max(1, dp(ctx, 1)));
        lp.setMarginStart(dp(ctx, startDp));
        v.setLayoutParams(lp);
        return v;
    }

    /** Refined rounded-8dp icon square used in grouped Settings rows. */
    public static FrameIcon iconSquare(Context ctx, int iconRes, int iconTint, int bgFill) {
        return new FrameIcon(ctx, iconRes, iconTint, bgFill);
    }

    public static final class FrameIcon extends LinearLayout {
        public final ImageView icon;
        public FrameIcon(Context ctx, int iconRes, int iconTint, int bgFill) {
            super(ctx);
            setGravity(Gravity.CENTER);
            setBackground(liquidGlass(ctx, bgFill, bgFill,
                    isDark() ? 0x2AFFFFFF : 0x80FFFFFF, isDark() ? 0x28FFFFFF : STROKE, 11));
            int sz = dp(ctx, 34);
            setLayoutParams(new LinearLayout.LayoutParams(sz, sz));
            icon = new ImageView(ctx);
            icon.setImageResource(iconRes);
            icon.setColorFilter(iconTint);
            addView(icon, new LinearLayout.LayoutParams(dp(ctx, 18), dp(ctx, 18)));
        }
    }

    /** Clickable grouped action row: [Icon Square] [Title / Subtitle] [Value + Chevron]. */
    public static LinearLayout actionRow(Context ctx, int iconRes, int iconTint, int iconBg,
                                         String title, String subtitle, String rightValue, boolean showChevron,
                                         View.OnClickListener onClick) {
        LinearLayout row = new LinearLayout(ctx);
        row.setOrientation(LinearLayout.HORIZONTAL);
        row.setGravity(Gravity.CENTER_VERTICAL);
        row.setMinimumHeight(dp(ctx, 56));
        row.setPadding(dp(ctx, 14), dp(ctx, 11), dp(ctx, 12), dp(ctx, 11));
        row.setBackground(new RippleDrawable(ColorStateList.valueOf(GLASS_RIPPLE), null, roundRect(Color.WHITE, 0, 0, ctx, 0)));
        row.setClickable(true);
        row.setFocusable(true);

        row.addView(iconSquare(ctx, iconRes, iconTint, iconBg));

        LinearLayout textCol = new LinearLayout(ctx);
        textCol.setOrientation(LinearLayout.VERTICAL);
        TextView t = label(ctx, title, 15, TEXT, false);
        t.setTypeface(getFont(ctx, 500));
        t.setSingleLine(true);
        t.setEllipsize(TextUtils.TruncateAt.END);
        textCol.addView(t);
        if (subtitle != null && !subtitle.isEmpty()) {
            TextView s = label(ctx, subtitle, 12, TEXT_SEC, false);
            s.setMaxLines(2);
            s.setEllipsize(TextUtils.TruncateAt.END);
            LinearLayout.LayoutParams slp = new LinearLayout.LayoutParams(
                    ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT);
            slp.topMargin = dp(ctx, 1);
            textCol.addView(s, slp);
        }
        LinearLayout.LayoutParams tLp = new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f);
        tLp.setMarginStart(dp(ctx, 12));
        tLp.setMarginEnd(dp(ctx, 8));
        row.addView(textCol, tLp);

        if (rightValue != null && !rightValue.isEmpty()) {
            TextView rv = label(ctx, rightValue, 13, TEXT_MUTED, false);
            rv.setSingleLine(true);
            rv.setEllipsize(TextUtils.TruncateAt.END);
            row.addView(rv);
        }
        if (showChevron) {
            ImageView ch = new ImageView(ctx);
            ch.setImageResource(R.drawable.ic_chevron_right);
            ch.setColorFilter(TEXT_MUTED);
            LinearLayout.LayoutParams chLp = new LinearLayout.LayoutParams(dp(ctx, 18), dp(ctx, 18));
            chLp.setMarginStart(dp(ctx, 4));
            row.addView(ch, chLp);
        }
        if (onClick != null) row.setOnClickListener(onClick);
        AnimHelper.attachPressBounce(row, 0.985f);
        return row;
    }

    /** Clean grouped Switch row with optional leading icon square. */
    public static LinearLayout switchRow(Context ctx, int iconRes, int iconTint, int iconBg,
                                         String title, String subtitle, Switch sw) {
        LinearLayout row = new LinearLayout(ctx);
        row.setOrientation(LinearLayout.HORIZONTAL);
        row.setGravity(Gravity.CENTER_VERTICAL);
        row.setMinimumHeight(dp(ctx, 56));
        row.setPadding(dp(ctx, 14), dp(ctx, 10), dp(ctx, 14), dp(ctx, 10));

        if (iconRes != 0) {
            row.addView(iconSquare(ctx, iconRes, iconTint, iconBg));
        }

        LinearLayout textCol = new LinearLayout(ctx);
        textCol.setOrientation(LinearLayout.VERTICAL);
        TextView t = label(ctx, title, 15, TEXT, false);
        t.setTypeface(getFont(ctx, 500));
        textCol.addView(t);
        if (subtitle != null && !subtitle.isEmpty()) {
            TextView s = label(ctx, subtitle, 12, TEXT_SEC, false);
            s.setMaxLines(2);
            s.setEllipsize(TextUtils.TruncateAt.END);
            LinearLayout.LayoutParams slp = new LinearLayout.LayoutParams(
                    ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT);
            slp.topMargin = dp(ctx, 1);
            textCol.addView(s, slp);
        }
        LinearLayout.LayoutParams tLp = new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f);
        if (iconRes != 0) tLp.setMarginStart(dp(ctx, 12));
        tLp.setMarginEnd(dp(ctx, 10));
        row.addView(textCol, tLp);

        sw.setText("");
        sw.setThumbTintList(AnimHelper.accentToggleTint());
        sw.setTrackTintList(AnimHelper.switchTrackTint());
        row.addView(sw);
        row.setOnClickListener(v -> {
            if (sw.isEnabled()) sw.setChecked(!sw.isChecked());
        });
        return row;
    }

    public static TextView badge(Context ctx, String text, int textColor, int bgFill, int strokeColor) {
        TextView tv = label(ctx, text, 11, textColor, true);
        tv.setSingleLine(true);
        tv.setIncludeFontPadding(false);
        tv.setLetterSpacing(0.04f);
        tv.setBackground(liquidGlass(ctx, bgFill, bgFill, 0x24FFFFFF,
                strokeColor == 0 ? 0x28FFFFFF : strokeColor, 20));
        tv.setPadding(dp(ctx, 10), dp(ctx, 5), dp(ctx, 10), dp(ctx, 5));
        return tv;
    }

    public static EditText input(Context ctx, String hint, int inputType) {
        EditText et = new EditText(ctx);
        et.setHint(hint);
        et.setHintTextColor(TEXT_MUTED);
        et.setTextColor(TEXT);
        et.setTextSize(TypedValue.COMPLEX_UNIT_SP, 15);
        et.setInputType(inputType);
        boolean single = (inputType & InputType.TYPE_TEXT_FLAG_MULTI_LINE) == 0;
        et.setSingleLine(single);
        if (single) et.setEllipsize(TextUtils.TruncateAt.END);
        final int pL = dp(ctx, 16), pT = dp(ctx, 14), pR = dp(ctx, 16), pB = dp(ctx, 14);
        et.setBackground(liquidGlass(ctx, GLASS_INPUT_TOP, GLASS_INPUT_BOT,
                isDark() ? 0x1EFFFFFF : 0xFFFFFFFF, STROKE_BRIGHT, 14));
        et.setPadding(pL, pT, pR, pB);
        et.setOnFocusChangeListener((v, hasFocus) -> {
            int l = v.getPaddingLeft(), t = v.getPaddingTop(), r = v.getPaddingRight(), b = v.getPaddingBottom();
            v.setBackground(hasFocus
                    ? liquidGlass(ctx, GLASS_INPUT_FOCUS_TOP, GLASS_INPUT_FOCUS_BOT,
                            isDark() ? 0x2CFFFFFF : 0xFFFFFFFF, GLASS_INPUT_FOCUS_RIM, 14)
                    : liquidGlass(ctx, GLASS_INPUT_TOP, GLASS_INPUT_BOT,
                            isDark() ? 0x1EFFFFFF : 0xFFFFFFFF, STROKE_BRIGHT, 14));
            v.setPadding(l, t, r, b);
        });
        if (Build.VERSION.SDK_INT >= 26) {
            et.setImportantForAutofill(View.IMPORTANT_FOR_AUTOFILL_NO);
        }
        return et;
    }

    public static void setPasswordVisible(EditText et, boolean visible, boolean monospaceWhenShown) {
        int sel = et.getSelectionEnd();
        et.setInputType(visible
                ? (InputType.TYPE_CLASS_TEXT | InputType.TYPE_TEXT_VARIATION_VISIBLE_PASSWORD)
                : (InputType.TYPE_CLASS_TEXT | InputType.TYPE_TEXT_VARIATION_PASSWORD));
        et.setTypeface(visible && monospaceWhenShown ? Typeface.MONOSPACE : getFont(et.getContext(), 400));
        if (sel >= 0) et.setSelection(Math.min(sel, et.length()));
    }

    public static Button primaryButton(Context ctx, String text) {
        Button b = new Button(ctx);
        b.setText(text);
        b.setAllCaps(false);
        b.setTextColor(ON_ACCENT);
        b.setTextSize(TypedValue.COMPLEX_UNIT_SP, 15);
        b.setTypeface(getFont(ctx, 700));
        b.setGravity(Gravity.CENTER);
        b.setSingleLine(true);
        b.setEllipsize(TextUtils.TruncateAt.END);
        b.setIncludeFontPadding(false);
        b.setMinWidth(0);
        b.setMinimumWidth(0);
        b.setMinHeight(dp(ctx, 52));
        b.setMinimumHeight(dp(ctx, 52));
        b.setBackground(rippleGradient(ACCENT, ACCENT_DEEP, ctx, 16));
        b.setPadding(dp(ctx, 20), dp(ctx, 13), dp(ctx, 20), dp(ctx, 13));
        b.setElevation(dp(ctx, 8));
        b.setStateListAnimator(null);
        AnimHelper.attachPressBounce(b, 0.965f);
        return b;
    }

    public static Button secondaryButton(Context ctx, String text) {
        Button b = new Button(ctx);
        b.setText(text);
        b.setAllCaps(false);
        b.setTextColor(TEXT);
        b.setTextSize(TypedValue.COMPLEX_UNIT_SP, 14);
        b.setTypeface(getFont(ctx, 500));
        b.setGravity(Gravity.CENTER);
        b.setIncludeFontPadding(false);
        b.setMinWidth(0);
        b.setMinimumWidth(0);
        b.setMinHeight(dp(ctx, 48));
        b.setMinimumHeight(dp(ctx, 48));
        b.setBackground(rippleLiquidGlass(ctx, GLASS_BTN_SEC_TOP, GLASS_BTN_SEC_BOT,
                isDark() ? 0x30FFFFFF : 0xFFFFFFFF, STROKE_BRIGHT, 16));
        b.setPadding(dp(ctx, 16), dp(ctx, 11), dp(ctx, 16), dp(ctx, 11));
        b.setStateListAnimator(null);
        AnimHelper.attachPressBounce(b, 0.96f);
        return b;
    }

    public static Button dangerButton(Context ctx, String text) {
        Button b = new Button(ctx);
        b.setText(text);
        b.setAllCaps(false);
        b.setTextColor(DANGER);
        b.setTextSize(TypedValue.COMPLEX_UNIT_SP, 14);
        b.setTypeface(getFont(ctx, 700));
        b.setGravity(Gravity.CENTER);
        b.setSingleLine(true);
        b.setEllipsize(TextUtils.TruncateAt.END);
        b.setIncludeFontPadding(false);
        b.setMinWidth(0);
        b.setMinimumWidth(0);
        b.setMinHeight(dp(ctx, 48));
        b.setMinimumHeight(dp(ctx, 48));
        b.setBackground(rippleLiquidGlass(ctx, DANGER_SOFT, DANGER_SOFT,
                isDark() ? 0x24FFFFFF : 0x88FFFFFF, DANGER, 16));
        b.setPadding(dp(ctx, 16), dp(ctx, 11), dp(ctx, 16), dp(ctx, 11));
        b.setStateListAnimator(null);
        AnimHelper.attachPressBounce(b, 0.965f);
        return b;
    }

    public static Button pillButton(Context ctx, String text, int textColor, android.graphics.drawable.Drawable bg, int textSp, int padHDp) {
        Button b = new Button(ctx);
        b.setText(text);
        b.setAllCaps(false);
        b.setTextColor(textColor);
        b.setTextSize(TypedValue.COMPLEX_UNIT_SP, textSp);
        b.setTypeface(getFont(ctx, 500));
        b.setGravity(Gravity.CENTER);
        b.setSingleLine(true);
        b.setEllipsize(TextUtils.TruncateAt.END);
        b.setIncludeFontPadding(false);
        b.setMinWidth(0);
        b.setMinimumWidth(0);
        b.setMinHeight(0);
        b.setMinimumHeight(0);
        b.setPadding(dp(ctx, padHDp), 0, dp(ctx, padHDp), 0);
        b.setBackground(bg);
        b.setStateListAnimator(null);
        AnimHelper.attachPressBounce(b, 0.95f);
        return b;
    }

    public static LinearLayout iconLabelButton(Context ctx, int iconRes, String text, int accent, int bgFill, int strokeColor) {
        LinearLayout box = new LinearLayout(ctx);
        box.setOrientation(LinearLayout.HORIZONTAL);
        box.setGravity(Gravity.CENTER);
        box.setMinimumHeight(dp(ctx, 50));
        box.setPadding(dp(ctx, 18), dp(ctx, 12), dp(ctx, 18), dp(ctx, 12));
        box.setBackground(rippleLiquidGlass(ctx, bgFill, bgFill, 0x2EFFFFFF, strokeColor, 25));
        box.setClickable(true);
        box.setFocusable(true);
        ImageView iv = new ImageView(ctx);
        iv.setImageResource(iconRes);
        iv.setColorFilter(accent);
        box.addView(iv, new LinearLayout.LayoutParams(dp(ctx, 20), dp(ctx, 20)));
        TextView tv = label(ctx, text, 14, accent, false);
        tv.setTypeface(getFont(ctx, 700));
        tv.setSingleLine(true);
        tv.setEllipsize(TextUtils.TruncateAt.END);
        tv.setIncludeFontPadding(false);
        LinearLayout.LayoutParams tlp = new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.WRAP_CONTENT);
        tlp.setMarginStart(dp(ctx, 8));
        box.addView(tv, tlp);
        AnimHelper.attachPressBounce(box, 0.965f);
        return box;
    }

    public static ImageButton iconButton(Context ctx, int iconRes, int tint, int bgFill, int sizeDp) {
        ImageButton ib = new ImageButton(ctx);
        ib.setImageResource(iconRes);
        ib.setColorFilter(tint);
        ib.setScaleType(ImageView.ScaleType.CENTER_INSIDE);
        int rad = Math.max(12, sizeDp / 2);
        ib.setBackground(bgFill == Color.TRANSPARENT
                ? rippleRect(Color.TRANSPARENT, 0, 0, ctx, rad)
                : rippleLiquidGlass(ctx, bgFill, bgFill, isDark() ? 0x36FFFFFF : 0xDDFFFFFF, STROKE, rad));
        int p = dp(ctx, 10);
        ib.setPadding(p, p, p, p);
        ib.setLayoutParams(new LinearLayout.LayoutParams(dp(ctx, sizeDp), dp(ctx, sizeDp)));
        if (sizeDp < 48) ensureMinTouchTarget(ib);
        if (ib.getContentDescription() == null) ib.setContentDescription("Action button");
        AnimHelper.attachPressBounce(ib, 0.88f);
        return ib;
    }

    public static TextView avatar(Context ctx, String title, int sizeDp) {
        TextView tv = new TextView(ctx);
        String trimmed = (title == null) ? "" : title.trim();
        String letter = trimmed.isEmpty() ? "V"
                : trimmed.substring(0, trimmed.offsetByCodePoints(0, 1)).toUpperCase(Locale.ROOT);
        tv.setText(letter);
        tv.setTextColor(Color.WHITE);
        tv.setTextSize(TypedValue.COMPLEX_UNIT_SP, Math.max(13, sizeDp * 0.40f));
        tv.setTypeface(getFont(ctx, 700));
        tv.setGravity(Gravity.CENTER);
        tv.setIncludeFontPadding(false);
        int idx = Math.floorMod((title == null ? "" : title).hashCode(), AVATAR_PALETTE.length);
        int radDp = Math.round(sizeDp * 0.34f);
        tv.setBackground(liquidGlass(ctx, AVATAR_PALETTE[idx][0], AVATAR_PALETTE[idx][1], 0x48FFFFFF, 0x52FFFFFF, radDp));
        tv.setLayoutParams(new LinearLayout.LayoutParams(dp(ctx, sizeDp), dp(ctx, sizeDp)));
        return tv;
    }

    public static LinearLayout.LayoutParams lpMatchWrap(Context ctx, int topDp, int bottomDp) {
        LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT);
        lp.topMargin = dp(ctx, topDp);
        lp.bottomMargin = dp(ctx, bottomDp);
        return lp;
    }

    private static final android.os.Handler CLIP_HANDLER = new android.os.Handler(android.os.Looper.getMainLooper());
    private static Runnable pendingClipClear = null;
    private static java.lang.ref.WeakReference<View> activeClipPill = null;
    private static Runnable activeClipTick = null;

    public static void clearClipboardNow(Context ctx) {
        if (pendingClipClear != null) {
            CLIP_HANDLER.removeCallbacks(pendingClipClear);
            pendingClipClear = null;
        }
        try {
            ClipboardManager c = (ClipboardManager) ctx.getApplicationContext().getSystemService(Context.CLIPBOARD_SERVICE);
            if (c != null) {
                if (Build.VERSION.SDK_INT >= 28) c.clearPrimaryClip();
                else c.setPrimaryClip(ClipData.newPlainText("", ""));
            }
        } catch (Throwable ignored) {}
        dismissClipPill();
    }

    private static void dismissClipPill() {
        if (activeClipTick != null) {
            CLIP_HANDLER.removeCallbacks(activeClipTick);
            activeClipTick = null;
        }
        if (activeClipPill != null) {
            View old = activeClipPill.get();
            activeClipPill = null;
            if (old != null && old.getParent() instanceof ViewGroup) {
                ViewGroup p = (ViewGroup) old.getParent();
                old.animate().cancel();
                old.animate().alpha(0f).translationY(-dp(old.getContext(), 20)).setDuration(180)
                        .withEndAction(() -> p.removeView(old)).start();
            }
        }
    }

    public static void copyToClipboard(Context ctx, String label, String value, boolean sensitive) {
        if (value == null || value.isEmpty()) {
            toast(ctx, Lang.tr(ctx, "Nothing to copy", "कॉपी करने के लिए कुछ नहीं", "કોપી કરવા કંઈ નથી"));
            return;
        }
        ClipboardManager cm = (ClipboardManager) ctx.getSystemService(Context.CLIPBOARD_SERVICE);
        if (cm == null) return;
        ClipData clip = ClipData.newPlainText(label, value);
        if (sensitive && Build.VERSION.SDK_INT >= 33) {
            PersistableBundle extras = new PersistableBundle();
            extras.putBoolean(ClipDescription.EXTRA_IS_SENSITIVE, true);
            clip.getDescription().setExtras(extras);
        }
        cm.setPrimaryClip(clip);
        boolean autoClear = sensitive && VaultSession.isAutoClearClipboardEnabled(ctx);
        if (autoClear) {
            if (pendingClipClear != null) CLIP_HANDLER.removeCallbacks(pendingClipClear);
            final Context appCtx = ctx.getApplicationContext();
            final String copiedVal = value;
            pendingClipClear = () -> {
                try {
                    ClipboardManager c = (ClipboardManager) appCtx.getSystemService(Context.CLIPBOARD_SERVICE);
                    if (c != null && c.hasPrimaryClip()) {
                        ClipData cur = c.getPrimaryClip();
                        if (cur != null && cur.getItemCount() > 0) {
                            CharSequence t = cur.getItemAt(0).getText();
                            if (t != null && copiedVal.contentEquals(t)) {
                                if (Build.VERSION.SDK_INT >= 28) c.clearPrimaryClip();
                                else c.setPrimaryClip(ClipData.newPlainText("", ""));
                            }
                        }
                    }
                } catch (Throwable ignored) {}
                dismissClipPill();
            };
            CLIP_HANDLER.postDelayed(pendingClipClear, 30_000L);
        }

        // Sleek floating Liquid Glass countdown pill when copying sensitive secrets inside an Activity
        if (autoClear && ctx instanceof Activity) {
            Activity act = (Activity) ctx;
            if (!act.isFinishing() && !act.isDestroyed() && act.getWindow() != null) {
                ViewGroup decor = (ViewGroup) act.getWindow().getDecorView();
                dismissClipPill();
                LinearLayout pill = new LinearLayout(act);
                pill.setOrientation(LinearLayout.VERTICAL);
                pill.setBackground(liquidGlass(act, GLASS_MODAL_TOP, GLASS_MODAL_BOT, GLASS_MODAL_SPEC, GLASS_MODAL_RIM, 18));
                pill.setElevation(dp(act, 20));
                int ph = dp(act, 14), pv = dp(act, 10);
                pill.setPadding(ph, pv, dp(act, 10), pv);

                LinearLayout topRow = new LinearLayout(act);
                topRow.setOrientation(LinearLayout.HORIZONTAL);
                topRow.setGravity(Gravity.CENTER_VERTICAL);
                TextView msg = label(act, Lang.tr(act,
                        "Copied · clears in 30s",
                        "कॉपी · 30s में साफ़ होगा",
                        "કોપી · 30s માં સાફ થશે"), 12, TEXT, true);
                topRow.addView(msg, new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f));
                Button clrBtn = pillButton(act, Lang.tr(act, "Clear", "साफ़", "સાફ"), DANGER,
                        rippleRect(DANGER_SOFT, 0x44F87171, 1, act, 10), 11, 10);
                clrBtn.setMinimumHeight(dp(act, 28));
                ensureMinTouchTarget(clrBtn);
                clrBtn.setOnClickListener(v -> {
                    clearClipboardNow(act);
                    toast(act, Lang.tr(act, "Clipboard cleared", "क्लिपबोर्ड साफ़ हुआ", "ક્લિપબોર્ડ સાફ થયું"));
                });
                topRow.addView(clrBtn, new LinearLayout.LayoutParams(
                        ViewGroup.LayoutParams.WRAP_CONTENT, dp(act, 28)));
                pill.addView(topRow);

                View barTrack = new View(act);
                barTrack.setBackground(roundRect(isDark() ? 0x26FFFFFF : 0x180B0F19, 0, 0, act, 2));
                View barFill = new View(act);
                barFill.setBackground(roundRect(ACCENT_LIGHT, 0, 0, act, 2));
                android.widget.FrameLayout barHost = new android.widget.FrameLayout(act);
                barHost.addView(barTrack, new android.widget.FrameLayout.LayoutParams(
                        ViewGroup.LayoutParams.MATCH_PARENT, dp(act, 3)));
                barHost.addView(barFill, new android.widget.FrameLayout.LayoutParams(
                        ViewGroup.LayoutParams.MATCH_PARENT, dp(act, 3)));
                LinearLayout.LayoutParams blp = new LinearLayout.LayoutParams(
                        ViewGroup.LayoutParams.MATCH_PARENT, dp(act, 3));
                blp.topMargin = dp(act, 7);
                pill.addView(barHost, blp);

                android.widget.FrameLayout.LayoutParams flp = new android.widget.FrameLayout.LayoutParams(
                        ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT,
                        Gravity.TOP | Gravity.CENTER_HORIZONTAL);
                int statusTop = dp(act, 52);
                int sbId = act.getResources().getIdentifier("status_bar_height", "dimen", "android");
                if (sbId > 0) {
                    statusTop = act.getResources().getDimensionPixelSize(sbId) + dp(act, 10);
                }
                flp.setMargins(dp(act, 16), statusTop, dp(act, 16), 0);
                pill.setAlpha(0f);
                pill.setTranslationY(-dp(act, 24));
                decor.addView(pill, flp);
                activeClipPill = new java.lang.ref.WeakReference<>(pill);
                pill.animate().alpha(1f).translationY(0f).setDuration(240)
                        .setInterpolator(AnimHelper.EASE_SILKY).start();
                barFill.setPivotX(0f);
                if (AnimHelper.motionEnabled(act)) {
                    barFill.animate().scaleX(0f).setDuration(30_000L)
                            .setInterpolator(new android.view.animation.LinearInterpolator()).start();
                }

                final int[] rem = {30};
                final Runnable tick = new Runnable() {
                    @Override public void run() {
                        if (activeClipPill == null || activeClipPill.get() != pill) return;
                        rem[0]--;
                        if (rem[0] <= 0 || act.isFinishing() || act.isDestroyed()) {
                            dismissClipPill();
                            return;
                        }
                        msg.setText(Lang.tr(act,
                                "Copied · clears in " + rem[0] + "s",
                                "कॉपी · " + rem[0] + "s में साफ़ होगा",
                                "કોપી · " + rem[0] + "s માં સાફ થશે"));
                        CLIP_HANDLER.postDelayed(this, 1000L);
                    }
                };
                activeClipTick = tick;
                CLIP_HANDLER.postDelayed(tick, 1000L);
                return;
            }
        }
        toast(ctx, Lang.tr(ctx,
                label + " copied" + (autoClear ? " · clears in 30s (while app runs)" : (sensitive ? " (hidden preview)" : "")),
                "कॉपी हो गया" + (autoClear ? " · 30 सेकंड में साफ़" : ""),
                "કોપી થયું" + (autoClear ? " · 30 સેકન્ડમાં સાફ" : "")));
    }

    public static boolean isDefaultAutofillService(Context ctx) {
        try {
            AutofillManager afm = ctx.getSystemService(AutofillManager.class);
            return afm != null && afm.hasEnabledAutofillServices();
        } catch (Throwable t) {
            return false;
        }
    }

    public static void openSetDefaultAutofill(Activity a) {
        VaultApp.suppressNextBackgroundLock();
        try {
            Intent intent = new Intent(Settings.ACTION_REQUEST_SET_AUTOFILL_SERVICE);
            intent.setData(Uri.parse("package:" + a.getPackageName()));
            a.startActivity(intent);
        } catch (Throwable t) {
            VaultApp.clearSuppressedLock();
            try {
                VaultApp.suppressNextBackgroundLock();
                a.startActivity(new Intent(Settings.ACTION_SETTINGS));
                Toast.makeText(a, "Search 'Autofill' in Settings and select VaultPass", Toast.LENGTH_LONG).show();
            } catch (Throwable ignored) {
                VaultApp.clearSuppressedLock();
            }
        }
    }

    public static void openAppDetailsSettings(Activity a) {
        VaultApp.suppressNextBackgroundLock();
        try {
            Intent intent = new Intent(Settings.ACTION_APPLICATION_DETAILS_SETTINGS);
            intent.setData(Uri.parse("package:" + a.getPackageName()));
            a.startActivity(intent);
        } catch (Throwable ignored) {
            VaultApp.clearSuppressedLock();
        }
    }

    public static void toast(Context ctx, String msg) {
        Toast.makeText(ctx, msg, Toast.LENGTH_SHORT).show();
    }
}
