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
import android.graphics.drawable.GradientDrawable;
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
 * VaultPass 3.0 — Aurora Obsidian & Electric Ice Design System.
 * Deep space canvas, layered translucent glass cards, specular hairline borders,
 * luminous Sapphire -> Cyan electric accents, and floating pill navigation.
 */
public final class UiHelper {
    public static final int BG = 0xFF05070E;
    public static final int SURFACE = 0xDC111728;
    public static final int SURFACE_ELEVATED = 0xE6172036;
    public static final int SURFACE2 = 0xFF1A233A;
    public static final int STROKE = 0xFF283554;
    public static final int STROKE_BRIGHT = 0xFF394B75;
    public static final int NAV_BG = 0xEC0E1424;

    // Electric Sapphire -> Cyan Brand Gradient
    public static final int ACCENT = 0xFF3B82F6;
    public static final int ACCENT_DEEP = 0xFF2563EB;
    public static final int ACCENT_LIGHT = 0xFF7DD3FC;
    public static final int ACCENT_SOFT = 0x332563EB;
    public static final int ON_ACCENT = 0xFFFFFFFF;
    public static final int ACCENT2 = 0xFF22D3EE;
    public static final int INDIGO = 0xFF818CF8;

    // Luminous Semantic Colors
    public static final int OK = 0xFF10B981;
    public static final int OK_SOFT = 0x2B10B981;
    public static final int WARN = 0xFFF59E0B;
    public static final int WARN_SOFT = 0x2BF59E0B;
    public static final int DANGER = 0xFFF43F5E;
    public static final int DANGER_SOFT = 0x2BF43F5E;

    // Crisp Neutrals
    public static final int TEXT = 0xFFF8FAFC;
    public static final int TEXT_SEC = 0xFFA3B1C6;
    public static final int TEXT_MUTED = 0xFF6E7F9B;

    // Modern jewel-toned dual-stop monogram gradients
    private static final int[][] AVATAR_PALETTE = {
            {0xFF38BDF8, 0xFF2563EB},
            {0xFF818CF8, 0xFF4F46E5},
            {0xFF22D3EE, 0xFF0284C7},
            {0xFF34D399, 0xFF059669},
            {0xFFA78BFA, 0xFF6D28D9},
            {0xFFFBBF24, 0xFFD97706},
            {0xFFFB7185, 0xFFE11D48}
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
        return new RippleDrawable(ColorStateList.valueOf(0x1EFFFFFF), base, mask);
    }

    public static RippleDrawable rippleGradient(int startColor, int endColor, Context ctx, int radiusDp) {
        GradientDrawable base = gradientRect(startColor, endColor, 0, 0, ctx, radiusDp);
        GradientDrawable mask = roundRect(Color.WHITE, 0, 0, ctx, radiusDp);
        return new RippleDrawable(ColorStateList.valueOf(0x2EFFFFFF), base, mask);
    }

    public static void applySecureFlag(Activity a) {
        if (VaultSession.isSecureFlagEnabled(a)) {
            a.getWindow().addFlags(WindowManager.LayoutParams.FLAG_SECURE);
        } else {
            a.getWindow().clearFlags(WindowManager.LayoutParams.FLAG_SECURE);
        }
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

    public static TextView label(Context ctx, String text, int sizeSp, int color, boolean bold) {
        TextView tv = new TextView(ctx);
        tv.setText(text);
        tv.setTextSize(TypedValue.COMPLEX_UNIT_SP, sizeSp);
        tv.setTextColor(color);
        if (bold) tv.setTypeface(Typeface.DEFAULT, Typeface.BOLD);
        return tv;
    }

    /** Translucent Aurora glass card with subtle vertical sheen & crisp specular hairline border. */
    public static LinearLayout card(Context ctx, int fill, int strokeColor, int radiusDp, int padDp) {
        LinearLayout ll = new LinearLayout(ctx);
        ll.setOrientation(LinearLayout.VERTICAL);
        if (fill == SURFACE) {
            ll.setBackground(gradientRect(0xE0161E33, 0xD80D1221, strokeColor, 1, ctx, radiusDp));
        } else {
            ll.setBackground(roundRect(fill, strokeColor, 1, ctx, radiusDp));
        }
        int p = dp(ctx, padDp);
        ll.setPadding(p, p, p, p);
        return ll;
    }

    /** Grouped frosted inset list card container (edge-to-edge row ripples). */
    public static LinearLayout groupedCard(Context ctx) {
        LinearLayout ll = new LinearLayout(ctx);
        ll.setOrientation(LinearLayout.VERTICAL);
        ll.setBackground(gradientRect(0xDE151D31, 0xD60C111E, STROKE, 1, ctx, 20));
        ll.setClipToOutline(true);
        return ll;
    }

    public static TextView sectionHeader(Context ctx, String text) {
        TextView tv = label(ctx, text.toUpperCase(Locale.ROOT), 11, TEXT_MUTED, true);
        tv.setLetterSpacing(0.08f);
        tv.setIncludeFontPadding(false);
        tv.setPadding(dp(ctx, 4), 0, dp(ctx, 4), 0);
        return tv;
    }

    public static View divider(Context ctx, int topDp, int bottomDp) {
        View v = new View(ctx);
        v.setBackgroundColor(0x14FFFFFF);
        LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, Math.max(1, dp(ctx, 1)));
        lp.topMargin = dp(ctx, topDp);
        lp.bottomMargin = dp(ctx, bottomDp);
        v.setLayoutParams(lp);
        return v;
    }

    public static View insetDivider(Context ctx, int startDp) {
        View v = new View(ctx);
        v.setBackgroundColor(0x14FFFFFF);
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
            setBackground(roundRect(bgFill, 0, 0, ctx, 9));
            int sz = dp(ctx, 32);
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
        row.setBackground(new RippleDrawable(ColorStateList.valueOf(0x1AFFFFFF), null, roundRect(Color.WHITE, 0, 0, ctx, 0)));
        row.setClickable(true);
        row.setFocusable(true);

        row.addView(iconSquare(ctx, iconRes, iconTint, iconBg));

        LinearLayout textCol = new LinearLayout(ctx);
        textCol.setOrientation(LinearLayout.VERTICAL);
        TextView t = label(ctx, title, 15, TEXT, false);
        t.setTypeface(Typeface.create("sans-serif-medium", Typeface.NORMAL));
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
        t.setTypeface(Typeface.create("sans-serif-medium", Typeface.NORMAL));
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
        TextView tv = label(ctx, text, 10, textColor, true);
        tv.setSingleLine(true);
        tv.setIncludeFontPadding(false);
        tv.setLetterSpacing(0.04f);
        tv.setBackground(roundRect(bgFill, strokeColor, strokeColor == 0 ? 0 : 1, ctx, 20));
        tv.setPadding(dp(ctx, 9), dp(ctx, 4), dp(ctx, 9), dp(ctx, 4));
        return tv;
    }

    public static EditText input(Context ctx, String hint, int inputType) {
        EditText et = new EditText(ctx);
        et.setHint(hint);
        et.setHintTextColor(TEXT_MUTED);
        et.setTextColor(TEXT);
        et.setTextSize(TypedValue.COMPLEX_UNIT_SP, 15);
        et.setInputType(inputType);
        et.setSingleLine((inputType & InputType.TYPE_TEXT_FLAG_MULTI_LINE) == 0);
        et.setBackground(roundRect(0xFF0A0F1B, STROKE, 1, ctx, 14));
        et.setPadding(dp(ctx, 14), dp(ctx, 13), dp(ctx, 14), dp(ctx, 13));
        et.setOnFocusChangeListener((v, hasFocus) ->
                v.setBackground(roundRect(hasFocus ? 0xFF0E1629 : 0xFF0A0F1B, hasFocus ? ACCENT2 : STROKE, 1, ctx, 14)));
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
        et.setTypeface(visible && monospaceWhenShown ? Typeface.MONOSPACE : Typeface.DEFAULT);
        if (sel >= 0) et.setSelection(Math.min(sel, et.length()));
    }

    public static Button primaryButton(Context ctx, String text) {
        Button b = new Button(ctx);
        b.setText(text);
        b.setAllCaps(false);
        b.setTextColor(ON_ACCENT);
        b.setTextSize(TypedValue.COMPLEX_UNIT_SP, 14);
        b.setTypeface(Typeface.create("sans-serif-medium", Typeface.BOLD));
        b.setGravity(Gravity.CENTER);
        b.setSingleLine(true);
        b.setEllipsize(TextUtils.TruncateAt.END);
        b.setIncludeFontPadding(false);
        b.setMinWidth(0);
        b.setMinimumWidth(0);
        b.setMinHeight(dp(ctx, 50));
        b.setMinimumHeight(dp(ctx, 50));
        b.setBackground(rippleGradient(0xFF4F8BFF, 0xFF06B6D4, ctx, 15));
        b.setPadding(dp(ctx, 18), dp(ctx, 12), dp(ctx, 18), dp(ctx, 12));
        b.setElevation(dp(ctx, 4));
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
        b.setTypeface(Typeface.create("sans-serif-medium", Typeface.NORMAL));
        b.setGravity(Gravity.CENTER);
        b.setIncludeFontPadding(false);
        b.setMinWidth(0);
        b.setMinimumWidth(0);
        b.setMinHeight(dp(ctx, 48));
        b.setMinimumHeight(dp(ctx, 48));
        b.setBackground(rippleRect(0xC8182138, STROKE_BRIGHT, 1, ctx, 15));
        b.setPadding(dp(ctx, 15), dp(ctx, 11), dp(ctx, 15), dp(ctx, 11));
        b.setStateListAnimator(null);
        AnimHelper.attachPressBounce(b, 0.965f);
        return b;
    }

    public static Button dangerButton(Context ctx, String text) {
        Button b = new Button(ctx);
        b.setText(text);
        b.setAllCaps(false);
        b.setTextColor(DANGER);
        b.setTextSize(TypedValue.COMPLEX_UNIT_SP, 14);
        b.setTypeface(Typeface.create("sans-serif-medium", Typeface.BOLD));
        b.setGravity(Gravity.CENTER);
        b.setSingleLine(true);
        b.setEllipsize(TextUtils.TruncateAt.END);
        b.setIncludeFontPadding(false);
        b.setMinWidth(0);
        b.setMinimumWidth(0);
        b.setMinHeight(dp(ctx, 46));
        b.setMinimumHeight(dp(ctx, 46));
        b.setBackground(rippleRect(DANGER_SOFT, 0x55EF4444, 1, ctx, 12));
        b.setPadding(dp(ctx, 14), dp(ctx, 11), dp(ctx, 14), dp(ctx, 11));
        b.setStateListAnimator(null);
        AnimHelper.attachPressBounce(b, 0.97f);
        return b;
    }

    public static Button pillButton(Context ctx, String text, int textColor, android.graphics.drawable.Drawable bg, int textSp, int padHDp) {
        Button b = new Button(ctx);
        b.setText(text);
        b.setAllCaps(false);
        b.setTextColor(textColor);
        b.setTextSize(TypedValue.COMPLEX_UNIT_SP, textSp);
        b.setTypeface(Typeface.create("sans-serif-medium", Typeface.NORMAL));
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
        box.setMinimumHeight(dp(ctx, 48));
        box.setPadding(dp(ctx, 16), dp(ctx, 12), dp(ctx, 16), dp(ctx, 12));
        box.setBackground(rippleRect(bgFill, strokeColor, 1, ctx, 12));
        box.setClickable(true);
        box.setFocusable(true);
        ImageView iv = new ImageView(ctx);
        iv.setImageResource(iconRes);
        iv.setColorFilter(accent);
        box.addView(iv, new LinearLayout.LayoutParams(dp(ctx, 20), dp(ctx, 20)));
        TextView tv = label(ctx, text, 14, accent, false);
        tv.setTypeface(Typeface.create("sans-serif-medium", Typeface.BOLD));
        tv.setSingleLine(true);
        tv.setEllipsize(TextUtils.TruncateAt.END);
        tv.setIncludeFontPadding(false);
        LinearLayout.LayoutParams tlp = new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.WRAP_CONTENT);
        tlp.setMarginStart(dp(ctx, 8));
        box.addView(tv, tlp);
        AnimHelper.attachPressBounce(box, 0.97f);
        return box;
    }

    public static ImageButton iconButton(Context ctx, int iconRes, int tint, int bgFill, int sizeDp) {
        ImageButton ib = new ImageButton(ctx);
        ib.setImageResource(iconRes);
        ib.setColorFilter(tint);
        ib.setScaleType(ImageView.ScaleType.CENTER_INSIDE);
        ib.setBackground(rippleRect(bgFill, bgFill == Color.TRANSPARENT ? 0 : STROKE, bgFill == Color.TRANSPARENT ? 0 : 1, ctx, 12));
        int p = dp(ctx, 10);
        ib.setPadding(p, p, p, p);
        ib.setLayoutParams(new LinearLayout.LayoutParams(dp(ctx, sizeDp), dp(ctx, sizeDp)));
        AnimHelper.attachPressBounce(ib, 0.90f);
        return ib;
    }

    public static TextView avatar(Context ctx, String title, int sizeDp) {
        TextView tv = new TextView(ctx);
        String letter = (title == null || title.trim().isEmpty()) ? "V" : title.trim().substring(0, 1).toUpperCase(Locale.ROOT);
        tv.setText(letter);
        tv.setTextColor(Color.WHITE);
        tv.setTextSize(TypedValue.COMPLEX_UNIT_SP, Math.max(13, sizeDp * 0.40f));
        tv.setTypeface(Typeface.create("sans-serif-medium", Typeface.BOLD));
        tv.setGravity(Gravity.CENTER);
        tv.setIncludeFontPadding(false);
        int idx = Math.abs((title == null ? "" : title).hashCode()) % AVATAR_PALETTE.length;
        GradientDrawable bg = new GradientDrawable(GradientDrawable.Orientation.TL_BR, AVATAR_PALETTE[idx]);
        bg.setShape(GradientDrawable.RECTANGLE);
        bg.setCornerRadius(dp(ctx, Math.round(sizeDp * 0.32f)));
        bg.setStroke(Math.max(1, dp(ctx, 1)), 0x33FFFFFF);
        tv.setBackground(bg);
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

    public static void copyToClipboard(Context ctx, String label, String value, boolean sensitive) {
        if (value == null || value.isEmpty()) {
            toast(ctx, "Nothing to copy");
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
        boolean autoClear = sensitive && Build.VERSION.SDK_INT >= 28 && VaultSession.isAutoClearClipboardEnabled(ctx);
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
                                c.clearPrimaryClip();
                            }
                        }
                    }
                } catch (Throwable ignored) {}
            };
            CLIP_HANDLER.postDelayed(pendingClipClear, 30_000L);
        }
        toast(ctx, label + " copied" + (autoClear ? " · clears in 30s" : (sensitive ? " (hidden preview)" : "")));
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
