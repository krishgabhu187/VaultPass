package com.vaultpass.app;

import android.content.Context;
import android.content.res.Configuration;

import java.util.Locale;

/** Instant trilingual localization helper (System / English / Hindi / Gujarati). */
public final class Lang {
    private Lang() {}

    public static String effectiveCode(Context ctx) {
        String mode = ThemeTokens.getLangMode(ctx);
        if ("hi".equals(mode) || "gu".equals(mode) || "en".equals(mode)) return mode;
        Locale loc;
        Configuration cfg = ctx.getResources().getConfiguration();
        if (android.os.Build.VERSION.SDK_INT >= 24 && !cfg.getLocales().isEmpty()) {
            loc = cfg.getLocales().get(0);
        } else {
            loc = getLegacyLocale(cfg);
        }
        String code = loc == null ? "" : loc.getLanguage();
        if ("gu".equalsIgnoreCase(code)) return "gu";
        if ("hi".equalsIgnoreCase(code)) return "hi";
        return "en";
    }

    public static boolean isHindi(Context ctx) {
        return "hi".equals(effectiveCode(ctx));
    }

    public static boolean isGujarati(Context ctx) {
        return "gu".equals(effectiveCode(ctx));
    }

    @SuppressWarnings("deprecation")
    private static Locale getLegacyLocale(Configuration cfg) {
        return cfg.locale;
    }

    public static String tr(Context ctx, String en, String hi) {
        return isHindi(ctx) ? hi : en;
    }

    public static String tr(Context ctx, String en, String hi, String gu) {
        String c = effectiveCode(ctx);
        if ("gu".equals(c)) return gu;
        if ("hi".equals(c)) return hi;
        return en;
    }

    public static String langLabel(Context ctx) {
        String m = ThemeTokens.getLangMode(ctx);
        if ("gu".equals(m)) return "ગુજરાતી";
        if ("hi".equals(m)) return "हिंदी";
        if ("en".equals(m)) return "English";
        return tr(ctx, "System", "सिस्टम", "સિસ્ટમ");
    }

    public static String categoryLabel(Context ctx, String cat) {
        if (cat == null || cat.isEmpty() || "All".equalsIgnoreCase(cat)) {
            return tr(ctx, "All", "सभी", "બધા");
        }
        if (VaultEntry.CAT_LOGIN.equalsIgnoreCase(cat)) return tr(ctx, "Login", "लॉगिन", "લૉગિન");
        if (VaultEntry.CAT_APP.equalsIgnoreCase(cat)) return tr(ctx, "App", "ऐप", "એપ");
        if (VaultEntry.CAT_WEB.equalsIgnoreCase(cat)) return tr(ctx, "Web", "वेब", "વેબ");
        if (VaultEntry.CAT_OTHER.equalsIgnoreCase(cat)) return tr(ctx, "Other", "अन्य", "અન્ય");
        return cat;
    }

    public static String categorySectionTitle(Context ctx, String cat) {
        if (cat == null || cat.isEmpty() || "All".equalsIgnoreCase(cat)) {
            return tr(ctx, "All Logins", "सभी लॉगिन", "બધા લૉગિન");
        }
        if (VaultEntry.CAT_LOGIN.equalsIgnoreCase(cat)) return tr(ctx, "Logins", "लॉगिन", "લૉગિન");
        if (VaultEntry.CAT_APP.equalsIgnoreCase(cat)) return tr(ctx, "App Logins", "ऐप लॉगिन", "એપ લૉગિન");
        if (VaultEntry.CAT_WEB.equalsIgnoreCase(cat)) return tr(ctx, "Web Logins", "वेब लॉगिन", "વેબ લૉગિન");
        if (VaultEntry.CAT_OTHER.equalsIgnoreCase(cat)) return tr(ctx, "Other Items", "अन्य आइटम", "અન્ય આઇટમ");
        return cat;
    }
}
