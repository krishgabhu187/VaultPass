package com.vaultpass.app;

import android.content.Context;
import android.content.res.Configuration;

import java.util.Locale;

/** Instant bilingual localization helper (System / English / Hindi). */
public final class Lang {
    private Lang() {}

    public static boolean isHindi(Context ctx) {
        String mode = ThemeTokens.getLangMode(ctx);
        if ("hi".equals(mode)) return true;
        if ("en".equals(mode)) return false;
        Locale loc;
        Configuration cfg = ctx.getResources().getConfiguration();
        if (android.os.Build.VERSION.SDK_INT >= 24 && !cfg.getLocales().isEmpty()) {
            loc = cfg.getLocales().get(0);
        } else {
            loc = getLegacyLocale(cfg);
        }
        return loc != null && "hi".equalsIgnoreCase(loc.getLanguage());
    }

    @SuppressWarnings("deprecation")
    private static Locale getLegacyLocale(Configuration cfg) {
        return cfg.locale;
    }

    public static String tr(Context ctx, String en, String hi) {
        return isHindi(ctx) ? hi : en;
    }

    public static String langLabel(Context ctx) {
        String m = ThemeTokens.getLangMode(ctx);
        if ("hi".equals(m)) return "हिंदी";
        if ("en".equals(m)) return "English";
        return tr(ctx, "System", "सिस्टम");
    }

    public static String categoryLabel(Context ctx, String cat) {
        if (cat == null || cat.isEmpty() || "All".equalsIgnoreCase(cat)) {
            return tr(ctx, "All", "सभी");
        }
        if (VaultEntry.CAT_LOGIN.equalsIgnoreCase(cat)) return tr(ctx, "Login", "लॉगिन");
        if (VaultEntry.CAT_APP.equalsIgnoreCase(cat)) return tr(ctx, "App", "ऐप");
        if (VaultEntry.CAT_WEB.equalsIgnoreCase(cat)) return tr(ctx, "Web", "वेब");
        if (VaultEntry.CAT_OTHER.equalsIgnoreCase(cat)) return tr(ctx, "Other", "अन्य");
        return cat;
    }

    public static String categorySectionTitle(Context ctx, String cat) {
        if (cat == null || cat.isEmpty() || "All".equalsIgnoreCase(cat)) {
            return tr(ctx, "All Logins", "सभी लॉगिन");
        }
        if (VaultEntry.CAT_LOGIN.equalsIgnoreCase(cat)) return tr(ctx, "Logins", "लॉगिन");
        if (VaultEntry.CAT_APP.equalsIgnoreCase(cat)) return tr(ctx, "App Logins", "ऐप लॉगिन");
        if (VaultEntry.CAT_WEB.equalsIgnoreCase(cat)) return tr(ctx, "Web Logins", "वेब लॉगिन");
        if (VaultEntry.CAT_OTHER.equalsIgnoreCase(cat)) return tr(ctx, "Other Items", "अन्य आइटम");
        return cat;
    }
}
