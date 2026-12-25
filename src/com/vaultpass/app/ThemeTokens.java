package com.vaultpass.app;

import android.app.Activity;
import android.content.Context;
import android.content.SharedPreferences;
import android.content.res.Configuration;
import android.graphics.Color;
import android.os.Build;
import android.view.View;
import android.view.Window;

/**
 * Dual-theme Design System Engine (Dark #05070D / Light #F2F2F7 / System),
 * Motion preference, Onboarding state, and local offline Profile metadata.
 * Never alters vault encryption, vault.enc format, or backups.
 */
public final class ThemeTokens {
    private static final String PREFS = "vaultpass_ui_prefs";
    private static final String KEY_THEME = "theme_mode"; // 0=system, 1=dark, 2=light
    private static final String KEY_LANG = "lang_mode";   // "system", "en", "hi", "gu"
    private static final String KEY_FONT_SIZE = "font_size_mode"; // 0=small, 1=medium, 2=large
    private static final String KEY_REDUCE_MOTION = "reduce_motion";
    private static final String KEY_ONBOARDED = "onboarding_done";
    private static final String KEY_PROFILE_NAME = "profile_name";
    private static final String KEY_PROFILE_EMAIL = "profile_email";
    private static final String KEY_PROFILE_NAME_ENC = "profile_name_enc";
    private static final String KEY_PROFILE_EMAIL_ENC = "profile_email_enc";
    private static final String KEY_PROFILE_COLOR = "profile_color";
    private static final String META_KEY_ALIAS = "vaultpass_meta_hw_v1";
    private static volatile javax.crypto.SecretKey cachedMetaKey;
    private static volatile boolean metaNameLoaded, metaEmailLoaded, metaPhotoLoaded;
    private static volatile String cachedProfileName = "", cachedProfileEmail = "";
    private static volatile android.graphics.Bitmap cachedProfilePhoto;

    private static javax.crypto.SecretKey getOrCreateMetaKey() throws Exception {
        javax.crypto.SecretKey cached = cachedMetaKey;
        if (cached != null) return cached;
        synchronized (ThemeTokens.class) {
            if (cachedMetaKey != null) return cachedMetaKey;
            java.security.KeyStore ks = java.security.KeyStore.getInstance("AndroidKeyStore");
            ks.load(null);
            if (ks.containsAlias(META_KEY_ALIAS)) {
                cachedMetaKey = (javax.crypto.SecretKey) ks.getKey(META_KEY_ALIAS, null);
                return cachedMetaKey;
            }
            cachedMetaKey = SecurityShield.generateHardenedAesKey(META_KEY_ALIAS, false, false);
            return cachedMetaKey;
        }
    }

    private static byte[] sealBytes(byte[] plain) throws Exception {
        javax.crypto.SecretKey key = getOrCreateMetaKey();
        javax.crypto.Cipher c = javax.crypto.Cipher.getInstance("AES/GCM/NoPadding");
        c.init(javax.crypto.Cipher.ENCRYPT_MODE, key);
        byte[] iv = c.getIV();
        byte[] ct = c.doFinal(plain);
        byte[] out = new byte[1 + iv.length + ct.length];
        out[0] = (byte) iv.length;
        System.arraycopy(iv, 0, out, 1, iv.length);
        System.arraycopy(ct, 0, out, 1 + iv.length, ct.length);
        return out;
    }

    private static byte[] unsealBytes(byte[] blob) throws Exception {
        if (blob == null || blob.length < 18) throw new SecurityException("Invalid sealed blob");
        int ivLen = blob[0] & 0xFF;
        if (ivLen < 12 || ivLen > 16 || blob.length < 1 + ivLen + 16) {
            throw new SecurityException("Invalid sealed IV");
        }
        byte[] iv = java.util.Arrays.copyOfRange(blob, 1, 1 + ivLen);
        byte[] ct = java.util.Arrays.copyOfRange(blob, 1 + ivLen, blob.length);
        javax.crypto.SecretKey key = getOrCreateMetaKey();
        javax.crypto.Cipher c = javax.crypto.Cipher.getInstance("AES/GCM/NoPadding");
        c.init(javax.crypto.Cipher.DECRYPT_MODE, key, new javax.crypto.spec.GCMParameterSpec(128, iv));
        return c.doFinal(ct);
    }

    private static String readSealedPref(Context ctx, String encKey, String legacyPlainKey) {
        boolean isName = KEY_PROFILE_NAME_ENC.equals(encKey);
        if (isName && metaNameLoaded) return cachedProfileName;
        if (!isName && metaEmailLoaded) return cachedProfileEmail;
        SharedPreferences p = prefs(ctx);
        String result = "";
        String encB64 = p.getString(encKey, null);
        if (encB64 != null && !encB64.isEmpty()) {
            byte[] pt = null;
            try {
                byte[] blob = android.util.Base64.decode(encB64, android.util.Base64.NO_WRAP);
                pt = unsealBytes(blob);
                result = new String(pt, java.nio.charset.StandardCharsets.UTF_8);
            } catch (Throwable t) {
                result = p.getString(legacyPlainKey, "");
            } finally {
                if (pt != null) java.util.Arrays.fill(pt, (byte) 0);
            }
        } else {
            // Seamless one-time migration from legacy plaintext preference (never wipes on KeyStore error!)
            String plain = p.getString(legacyPlainKey, "");
            if (plain != null && !plain.isEmpty()) {
                writeSealedPref(ctx, encKey, legacyPlainKey, plain);
                result = plain;
            }
        }
        if (isName) { cachedProfileName = result; metaNameLoaded = true; }
        else { cachedProfileEmail = result; metaEmailLoaded = true; }
        return result;
    }

    private static boolean writeSealedPref(Context ctx, String encKey, String legacyPlainKey, String val) {
        String clean = val == null ? "" : val.trim();
        boolean isName = KEY_PROFILE_NAME_ENC.equals(encKey);
        if (clean.isEmpty()) {
            prefs(ctx).edit().remove(legacyPlainKey).remove(encKey).apply();
            if (isName) { cachedProfileName = ""; metaNameLoaded = true; }
            else { cachedProfileEmail = ""; metaEmailLoaded = true; }
            return true;
        }
        byte[] pt = clean.getBytes(java.nio.charset.StandardCharsets.UTF_8);
        try {
            byte[] sealed = sealBytes(pt);
            prefs(ctx).edit()
                    .putString(encKey, android.util.Base64.encodeToString(sealed, android.util.Base64.NO_WRAP))
                    .remove(legacyPlainKey)
                    .apply();
            if (isName) { cachedProfileName = clean; metaNameLoaded = true; }
            else { cachedProfileEmail = clean; metaEmailLoaded = true; }
            return true;
        } catch (Throwable t) {
            return false;
        } finally {
            java.util.Arrays.fill(pt, (byte) 0);
        }
    }

    public static final int THEME_SYSTEM = 0;
    public static final int THEME_DARK = 1;
    public static final int THEME_LIGHT = 2;

    public static final int FONT_SMALL = 0;
    public static final int FONT_MEDIUM = 1;
    public static final int FONT_LARGE = 2;

    public static boolean isDark = true;

    private ThemeTokens() {}

    private static SharedPreferences prefs(Context ctx) {
        return ctx.getSharedPreferences(PREFS, Context.MODE_PRIVATE);
    }

    public static int getThemeMode(Context ctx) {
        return prefs(ctx).getInt(KEY_THEME, THEME_DARK);
    }

    public static void setThemeMode(Context ctx, int mode) {
        prefs(ctx).edit().putInt(KEY_THEME, mode).apply();
        sync(ctx);
    }

    public static boolean isDarkActive(Context ctx) {
        int mode = getThemeMode(ctx);
        if (mode == THEME_DARK) return true;
        if (mode == THEME_LIGHT) return false;
        int ui = ctx.getResources().getConfiguration().uiMode & Configuration.UI_MODE_NIGHT_MASK;
        return ui != Configuration.UI_MODE_NIGHT_NO;
    }

    public static String getLangMode(Context ctx) {
        return prefs(ctx).getString(KEY_LANG, "system");
    }

    public static void setLangMode(Context ctx, String lang) {
        prefs(ctx).edit().putString(KEY_LANG, lang == null ? "system" : lang).apply();
    }

    public static int getFontSizeMode(Context ctx) {
        return prefs(ctx).getInt(KEY_FONT_SIZE, FONT_MEDIUM);
    }

    public static void setFontSizeMode(Context ctx, int mode) {
        int clamped = Math.max(FONT_SMALL, Math.min(FONT_LARGE, mode));
        prefs(ctx).edit().putInt(KEY_FONT_SIZE, clamped).apply();
    }

    public static float getFontScale(Context ctx) {
        int m = getFontSizeMode(ctx);
        if (m == FONT_SMALL) return 0.90f;
        if (m == FONT_LARGE) return 1.15f;
        return 1.00f;
    }

    public static String fontSizeLabel(Context ctx) {
        int m = getFontSizeMode(ctx);
        if (m == FONT_SMALL) return Lang.tr(ctx, "Small", "छोटा", "નાનું");
        if (m == FONT_LARGE) return Lang.tr(ctx, "Large", "बड़ा", "મોટું");
        return Lang.tr(ctx, "Medium", "मध्यम", "મધ્યમ");
    }

    /** Wraps Activity base context so chosen Font Size applies smoothly across all screens. */
    public static Context wrapFontContext(Context base) {
        if (base == null) return null;
        try {
            float targetScale = getFontScale(base);
            Configuration cfg = new Configuration(base.getResources().getConfiguration());
            if (Math.abs(cfg.fontScale - targetScale) < 0.01f) return base;
            cfg.fontScale = targetScale;
            return base.createConfigurationContext(cfg);
        } catch (Throwable t) {
            return base;
        }
    }

    public static boolean isReduceMotion(Context ctx) {
        return prefs(ctx).getBoolean(KEY_REDUCE_MOTION, false);
    }

    public static void setReduceMotion(Context ctx, boolean reduce) {
        prefs(ctx).edit().putBoolean(KEY_REDUCE_MOTION, reduce).apply();
    }

    public static boolean isOnboarded(Context ctx) {
        return prefs(ctx).getBoolean(KEY_ONBOARDED, false);
    }

    public static void markOnboarded(Context ctx) {
        prefs(ctx).edit().putBoolean(KEY_ONBOARDED, true).apply();
    }

    public static String getProfileName(Context ctx) {
        return readSealedPref(ctx, KEY_PROFILE_NAME_ENC, KEY_PROFILE_NAME);
    }

    public static String getProfileEmail(Context ctx) {
        return readSealedPref(ctx, KEY_PROFILE_EMAIL_ENC, KEY_PROFILE_EMAIL);
    }

    public static int getProfileColorIndex(Context ctx) {
        return prefs(ctx).getInt(KEY_PROFILE_COLOR, 0);
    }

    public static boolean saveProfile(Context ctx, String name, String email, int colorIdx) {
        boolean okName = writeSealedPref(ctx, KEY_PROFILE_NAME_ENC, KEY_PROFILE_NAME, name);
        boolean okEmail = writeSealedPref(ctx, KEY_PROFILE_EMAIL_ENC, KEY_PROFILE_EMAIL, email);
        prefs(ctx).edit()
                .putInt(KEY_PROFILE_COLOR, Math.max(0, Math.min(6, colorIdx)))
                .apply();
        return okName && okEmail;
    }

    /** Clears ONLY local profile display info & photo — NEVER deletes vault data. */
    public static void clearProfile(Context ctx) {
        prefs(ctx).edit()
                .remove(KEY_PROFILE_NAME)
                .remove(KEY_PROFILE_EMAIL)
                .remove(KEY_PROFILE_NAME_ENC)
                .remove(KEY_PROFILE_EMAIL_ENC)
                .apply();
        cachedProfileName = "";
        cachedProfileEmail = "";
        metaNameLoaded = true;
        metaEmailLoaded = true;
        deleteProfilePhoto(ctx);
    }

    public static java.io.File profilePhotoFile(Context ctx) {
        return new java.io.File(ctx.getFilesDir(), "profile_avatar.enc");
    }

    private static java.io.File legacyProfilePhotoFile(Context ctx) {
        return new java.io.File(ctx.getFilesDir(), "profile_avatar.png");
    }

    public static boolean hasProfilePhoto(Context ctx) {
        java.io.File f = profilePhotoFile(ctx);
        java.io.File leg = legacyProfilePhotoFile(ctx);
        return (f.exists() && f.length() > 0) || (leg.exists() && leg.length() > 0);
    }

    public static void deleteProfilePhoto(Context ctx) {
        cachedProfilePhoto = null;
        metaPhotoLoaded = true;
        try {
            java.io.File f = profilePhotoFile(ctx);
            if (f.exists()) f.delete();
        } catch (Throwable ignored) {}
        try {
            java.io.File leg = legacyProfilePhotoFile(ctx);
            if (leg.exists()) leg.delete();
        } catch (Throwable ignored) {}
    }

    private static void writeFileAtomicBytes(java.io.File target, byte[] data) throws Exception {
        java.io.File tmp = new java.io.File(target.getParentFile(), target.getName() + ".tmp");
        try {
            try (java.io.FileOutputStream fos = new java.io.FileOutputStream(tmp)) {
                fos.write(data);
                fos.getFD().sync();
            }
            if (!tmp.renameTo(target)) {
                try (java.io.FileOutputStream fos = new java.io.FileOutputStream(target)) {
                    fos.write(data);
                    fos.getFD().sync();
                }
            }
        } finally {
            if (tmp.exists()) tmp.delete();
        }
    }

    /** Loads, center-crops & scales chosen photo into a 256px circular PNG saved encrypted on device. */
    public static boolean saveProfilePhoto(Context ctx, android.net.Uri uri) {
        android.graphics.Bitmap decoded = null;
        android.graphics.Bitmap sq = null;
        android.graphics.Bitmap scaled = null;
        android.graphics.Bitmap out = null;
        try {
            android.graphics.BitmapFactory.Options bounds = new android.graphics.BitmapFactory.Options();
            bounds.inJustDecodeBounds = true;
            try (java.io.InputStream is = ctx.getContentResolver().openInputStream(uri)) {
                if (is == null) return false;
                android.graphics.BitmapFactory.decodeStream(is, null, bounds);
            }
            if (bounds.outWidth <= 0 || bounds.outHeight <= 0) return false;
            int sample = 1;
            int minDim = Math.min(bounds.outWidth, bounds.outHeight);
            int maxDim = Math.max(bounds.outWidth, bounds.outHeight);
            while (minDim / sample > 512 || maxDim / sample > 2048) {
                if (minDim / (sample * 2) < 128 && maxDim / sample <= 4096) break;
                sample *= 2;
            }

            android.graphics.BitmapFactory.Options opts = new android.graphics.BitmapFactory.Options();
            opts.inSampleSize = sample;
            try (java.io.InputStream is = ctx.getContentResolver().openInputStream(uri)) {
                if (is == null) return false;
                decoded = android.graphics.BitmapFactory.decodeStream(is, null, opts);
            }
            if (decoded == null) return false;

            // Respect EXIF orientation so portrait camera selfies never appear sideways
            int rotDeg = 0;
            try (java.io.InputStream exifIn = ctx.getContentResolver().openInputStream(uri)) {
                if (exifIn != null) {
                    android.media.ExifInterface exif = new android.media.ExifInterface(exifIn);
                    int orient = exif.getAttributeInt(
                            android.media.ExifInterface.TAG_ORIENTATION,
                            android.media.ExifInterface.ORIENTATION_NORMAL);
                    if (orient == android.media.ExifInterface.ORIENTATION_ROTATE_90) rotDeg = 90;
                    else if (orient == android.media.ExifInterface.ORIENTATION_ROTATE_180) rotDeg = 180;
                    else if (orient == android.media.ExifInterface.ORIENTATION_ROTATE_270) rotDeg = 270;
                }
            } catch (Throwable ignored) {}
            if (rotDeg != 0) {
                android.graphics.Matrix mx = new android.graphics.Matrix();
                mx.postRotate(rotDeg);
                android.graphics.Bitmap rotated = android.graphics.Bitmap.createBitmap(
                        decoded, 0, 0, decoded.getWidth(), decoded.getHeight(), mx, true);
                if (rotated != decoded) {
                    decoded.recycle();
                    decoded = rotated;
                }
            }

            int side = Math.min(decoded.getWidth(), decoded.getHeight());
            int x = (decoded.getWidth() - side) / 2;
            int y = (decoded.getHeight() - side) / 2;
            sq = android.graphics.Bitmap.createBitmap(decoded, x, y, side, side);
            scaled = android.graphics.Bitmap.createScaledBitmap(sq, 256, 256, true);
            if (sq != decoded && sq != scaled) { sq.recycle(); sq = null; }

            out = android.graphics.Bitmap.createBitmap(256, 256, android.graphics.Bitmap.Config.ARGB_8888);
            android.graphics.Canvas c = new android.graphics.Canvas(out);
            android.graphics.Paint p = new android.graphics.Paint(android.graphics.Paint.ANTI_ALIAS_FLAG);
            c.drawCircle(128f, 128f, 128f, p);
            p.setXfermode(new android.graphics.PorterDuffXfermode(android.graphics.PorterDuff.Mode.SRC_IN));
            c.drawBitmap(scaled, 0f, 0f, p);

            java.io.ByteArrayOutputStream bos = new java.io.ByteArrayOutputStream();
            out.compress(android.graphics.Bitmap.CompressFormat.PNG, 92, bos);
            byte[] pngBytes = bos.toByteArray();
            byte[] sealed;
            try {
                sealed = sealBytes(pngBytes);
            } finally {
                java.util.Arrays.fill(pngBytes, (byte) 0);
            }
            writeFileAtomicBytes(profilePhotoFile(ctx), sealed);
            java.io.File leg = legacyProfilePhotoFile(ctx);
            if (leg.exists()) leg.delete();
            cachedProfilePhoto = out;
            metaPhotoLoaded = true;
            out = null; // owned by cache now
            return true;
        } catch (Throwable t) {
            return false;
        } finally {
            if (decoded != null && !decoded.isRecycled()) decoded.recycle();
            if (sq != null && !sq.isRecycled()) sq.recycle();
            if (scaled != null && !scaled.isRecycled()) scaled.recycle();
            if (out != null && !out.isRecycled()) out.recycle();
        }
    }

    private static byte[] readAllBytesLimited(java.io.File f, int maxBytes) throws Exception {
        try (java.io.FileInputStream fis = new java.io.FileInputStream(f);
             java.io.ByteArrayOutputStream bos = new java.io.ByteArrayOutputStream()) {
            byte[] buf = new byte[4096];
            int n, total = 0;
            while ((n = fis.read(buf)) >= 0) {
                total += n;
                if (total > maxBytes) throw new SecurityException("Avatar exceeds limit");
                bos.write(buf, 0, n);
            }
            return bos.toByteArray();
        }
    }

    public static android.graphics.Bitmap loadProfilePhoto(Context ctx) {
        if (metaPhotoLoaded) {
            android.graphics.Bitmap cached = cachedProfilePhoto;
            if (cached == null || !cached.isRecycled()) return cached;
        }
        byte[] plain = null;
        try {
            java.io.File enc = profilePhotoFile(ctx);
            if (enc.exists() && enc.length() > 0) {
                byte[] blob = readAllBytesLimited(enc, 2 * 1024 * 1024);
                plain = unsealBytes(blob);
                android.graphics.Bitmap bmp = android.graphics.BitmapFactory.decodeByteArray(plain, 0, plain.length);
                cachedProfilePhoto = bmp;
                metaPhotoLoaded = true;
                return bmp;
            }
            // One-time atomic migration of legacy plaintext profile_avatar.png -> encrypted .enc
            java.io.File leg = legacyProfilePhotoFile(ctx);
            if (leg.exists() && leg.length() > 0) {
                plain = readAllBytesLimited(leg, 2 * 1024 * 1024);
                byte[] sealed = sealBytes(plain);
                writeFileAtomicBytes(enc, sealed);
                leg.delete();
                android.graphics.Bitmap bmp = android.graphics.BitmapFactory.decodeByteArray(plain, 0, plain.length);
                cachedProfilePhoto = bmp;
                metaPhotoLoaded = true;
                return bmp;
            }
            cachedProfilePhoto = null;
            metaPhotoLoaded = true;
            return null;
        } catch (Throwable t) {
            return null;
        } finally {
            if (plain != null) java.util.Arrays.fill(plain, (byte) 0);
        }
    }

    /** Syncs UiHelper palette tokens dynamically to the active Dark or Light theme. */
    public static void sync(Context ctx) {
        boolean dark = isDarkActive(ctx);
        isDark = dark;
        AnimHelper.setReduceMotionOverride(isReduceMotion(ctx));
        if (dark) {
            UiHelper.BG = 0xFF05070D;
            UiHelper.SURFACE = 0xCC111827;
            UiHelper.SURFACE_ELEVATED = 0xE2182236;
            UiHelper.SURFACE2 = 0xCC1F293D;
            UiHelper.STROKE = 0x26FFFFFF;
            UiHelper.STROKE_BRIGHT = 0x42FFFFFF;
            UiHelper.NAV_BG = 0xD80D1422;

            UiHelper.ACCENT = 0xFF3B82F6;
            UiHelper.ACCENT_DEEP = 0xFF1D4ED8;
            UiHelper.ACCENT_LIGHT = 0xFF60A5FA;
            UiHelper.ACCENT_SOFT = 0x2B3B82F6;
            UiHelper.ON_ACCENT = 0xFFFFFFFF;
            UiHelper.ACCENT2 = 0xFF38BDF8;
            UiHelper.INDIGO = 0xFFA5B4FC;

            UiHelper.OK = 0xFF34D399;
            UiHelper.OK_SOFT = 0x2634D399;
            UiHelper.WARN = 0xFFFBBF24;
            UiHelper.WARN_SOFT = 0x26FBBF24;
            UiHelper.DANGER = 0xFFF87171;
            UiHelper.DANGER_SOFT = 0x26F87171;

            UiHelper.TEXT = 0xFFFFFFFF;
            UiHelper.TEXT_SEC = 0xFFAEB8CC;
            UiHelper.TEXT_MUTED = 0xFF7E8AA4;

            UiHelper.GLASS_MODAL_TOP = 0xF0151F33;
            UiHelper.GLASS_MODAL_BOT = 0xF60A101D;
            UiHelper.GLASS_MODAL_SPEC = 0x36FFFFFF;
            UiHelper.GLASS_MODAL_RIM = 0x4060A5FA;
            UiHelper.GLASS_CARD_TOP = 0xDC111827;
            UiHelper.GLASS_CARD_BOT = 0xD20C1220;
            UiHelper.GLASS_CARD_SPEC = 0x22FFFFFF;
            UiHelper.GLASS_CARD_RIM = 0x28FFFFFF;
            UiHelper.GLASS_GROUP_TOP = 0xD6111827;
            UiHelper.GLASS_GROUP_BOT = 0xCC0D1322;
            UiHelper.GLASS_INPUT_TOP = 0xC40A101D;
            UiHelper.GLASS_INPUT_BOT = 0xBC070B14;
            UiHelper.GLASS_INPUT_FOCUS_TOP = 0xDC111E36;
            UiHelper.GLASS_INPUT_FOCUS_BOT = 0xD40A1426;
            UiHelper.GLASS_INPUT_FOCUS_RIM = 0xCC3B82F6;
            UiHelper.GLASS_WELL_TOP = 0xC8090E1A;
            UiHelper.GLASS_WELL_BOT = 0xC005080F;
            UiHelper.GLASS_DOCK_TOP = 0xE6141F33;
            UiHelper.GLASS_DOCK_BOT = 0xEE0B1220;
            UiHelper.GLASS_DOCK_RIM = 0x3DFFFFFF;
            UiHelper.GLASS_BTN_SEC_TOP = 0xD41E293D;
            UiHelper.GLASS_BTN_SEC_BOT = 0xC8141D2E;
            UiHelper.GLASS_DIVIDER = 0x16FFFFFF;
            UiHelper.GLASS_RIPPLE = 0x24FFFFFF;
        } else {
            UiHelper.BG = 0xFFF2F2F7;
            UiHelper.SURFACE = 0xF5FFFFFF;
            UiHelper.SURFACE_ELEVATED = 0xFFFFFFFF;
            UiHelper.SURFACE2 = 0xFFE6EAF2;
            UiHelper.STROKE = 0x1C0B0F19;
            UiHelper.STROKE_BRIGHT = 0x2E0B0F19;
            UiHelper.NAV_BG = 0xEBF8FAFC;

            UiHelper.ACCENT = 0xFF1D4ED8;
            UiHelper.ACCENT_DEEP = 0xFF1E40AF;
            UiHelper.ACCENT_LIGHT = 0xFF1D4ED8;
            UiHelper.ACCENT_SOFT = 0x1A1D4ED8;
            UiHelper.ON_ACCENT = 0xFFFFFFFF;
            UiHelper.ACCENT2 = 0xFF0284C7;
            UiHelper.INDIGO = 0xFF4F46E5;

            UiHelper.OK = 0xFF047857;
            UiHelper.OK_SOFT = 0x18047857;
            UiHelper.WARN = 0xFFB45309;
            UiHelper.WARN_SOFT = 0x18B45309;
            UiHelper.DANGER = 0xFFB91C1C;
            UiHelper.DANGER_SOFT = 0x16B91C1C;

            UiHelper.TEXT = 0xFF0B0F19;
            UiHelper.TEXT_SEC = 0xFF4B5563;
            UiHelper.TEXT_MUTED = 0xFF526074;

            UiHelper.GLASS_MODAL_TOP = 0xFCFFFFFF;
            UiHelper.GLASS_MODAL_BOT = 0xF5F2F4F9;
            UiHelper.GLASS_MODAL_SPEC = 0x88FFFFFF;
            UiHelper.GLASS_MODAL_RIM = 0x280B0F19;
            UiHelper.GLASS_CARD_TOP = 0xFAFFFFFF;
            UiHelper.GLASS_CARD_BOT = 0xF0F7F9FC;
            UiHelper.GLASS_CARD_SPEC = 0x88FFFFFF;
            UiHelper.GLASS_CARD_RIM = 0x1E0B0F19;
            UiHelper.GLASS_GROUP_TOP = 0xFCFFFFFF;
            UiHelper.GLASS_GROUP_BOT = 0xF5FFFFFF;
            UiHelper.GLASS_INPUT_TOP = 0xFFF1F5F9;
            UiHelper.GLASS_INPUT_BOT = 0xFFEAEFF6;
            UiHelper.GLASS_INPUT_FOCUS_TOP = 0xFFFFFFFF;
            UiHelper.GLASS_INPUT_FOCUS_BOT = 0xFFF5F8FF;
            UiHelper.GLASS_INPUT_FOCUS_RIM = 0xFF1D4ED8;
            UiHelper.GLASS_WELL_TOP = 0xFFECEFF5;
            UiHelper.GLASS_WELL_BOT = 0xFFE4E9F2;
            UiHelper.GLASS_DOCK_TOP = 0xECFFFFFF;
            UiHelper.GLASS_DOCK_BOT = 0xE6F2F5FA;
            UiHelper.GLASS_DOCK_RIM = 0x260B0F19;
            UiHelper.GLASS_BTN_SEC_TOP = 0xFFEAEFF6;
            UiHelper.GLASS_BTN_SEC_BOT = 0xFFE1E7F0;
            UiHelper.GLASS_DIVIDER = 0x140B0F19;
            UiHelper.GLASS_RIPPLE = 0x1A0B0F19;
        }
    }

    /** Configures status bar & navigation bar colors and light/dark system bar icons. */
    @SuppressWarnings("deprecation")
    public static void applySystemBars(Activity a) {
        Window w = a.getWindow();
        if (w == null) return;
        w.setStatusBarColor(Color.TRANSPARENT);
        w.setNavigationBarColor(isDark ? 0xFF05070D : 0xFFF2F2F7);
        View decor = w.getDecorView();
        int flags = decor.getSystemUiVisibility();
        if (Build.VERSION.SDK_INT >= 26) {
            if (isDark) {
                flags &= ~View.SYSTEM_UI_FLAG_LIGHT_STATUS_BAR;
                flags &= ~View.SYSTEM_UI_FLAG_LIGHT_NAVIGATION_BAR;
            } else {
                flags |= View.SYSTEM_UI_FLAG_LIGHT_STATUS_BAR;
                flags |= View.SYSTEM_UI_FLAG_LIGHT_NAVIGATION_BAR;
            }
            decor.setSystemUiVisibility(flags);
        }
    }

    public static String themeLabel(Context ctx) {
        int m = getThemeMode(ctx);
        if (m == THEME_LIGHT) return Lang.tr(ctx, "Light", "लाइट", "લાઇટ");
        if (m == THEME_DARK) return Lang.tr(ctx, "Dark", "डार्क", "ડાર્ક");
        return Lang.tr(ctx, "System", "सिस्टम", "સિસ્ટમ");
    }
}
