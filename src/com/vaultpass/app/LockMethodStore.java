package com.vaultpass.app;

import android.content.Context;
import android.content.SharedPreferences;
import android.util.Base64;

import java.security.SecureRandom;
import java.util.Arrays;

import javax.crypto.Cipher;
import javax.crypto.SecretKey;
import javax.crypto.spec.GCMParameterSpec;
import javax.crypto.spec.SecretKeySpec;

/**
 * Stores optional quick-unlock credentials (PIN, 3x3 Pattern, or Keyword) by wrapping the
 * 32-byte vault AES-256 key with PBKDF2-HMAC-SHA256 + AES-256-GCM.
 * - ZERO plaintext PIN, Pattern, or Keyword ever touches disk.
 * - Master Password remains the root recovery credential.
 * - Persistent 5-attempt lockout auto-clears quick unlock to block brute-forcing.
 */
public final class LockMethodStore {
    public static final String METHOD_NONE = "none";
    public static final String METHOD_PIN = "pin";
    public static final String METHOD_PATTERN = "pattern";
    public static final String METHOD_KEYWORD = "keyword";

    public static final int MAX_FAILURES = 5;
    private static final int ITERS = 120000;
    private static final int TAG_BITS = 128;
    private static final String PREFS = "vaultpass_lock_method";
    private static final String KEY_METHOD = "method";
    private static final String KEY_PIN_LEN = "pin_len";
    private static final String KEY_SALT = "salt";
    private static final String KEY_IV = "iv";
    private static final String KEY_CT = "ct";
    private static final String KEY_FAILS = "fails";
    private static final SecureRandom RNG = new SecureRandom();

    private LockMethodStore() {}

    private static SharedPreferences prefs(Context ctx) {
        return ctx.getSharedPreferences(PREFS, Context.MODE_PRIVATE);
    }

    public static String getMethod(Context ctx) {
        SharedPreferences p = prefs(ctx);
        String m = p.getString(KEY_METHOD, METHOD_NONE);
        if (METHOD_NONE.equals(m)) return METHOD_NONE;
        if (!p.contains(KEY_SALT) || !p.contains(KEY_IV) || !p.contains(KEY_CT)) {
            return METHOD_NONE;
        }
        return m;
    }

    public static String displayName(Context ctx) {
        String m = getMethod(ctx);
        if (METHOD_PIN.equals(m)) return getPinLength(ctx) + "-digit PIN";
        if (METHOD_PATTERN.equals(m)) return "Pattern";
        if (METHOD_KEYWORD.equals(m)) return "Keyword";
        return "Password only";
    }

    public static int getPinLength(Context ctx) {
        int len = prefs(ctx).getInt(KEY_PIN_LEN, 4);
        return (len == 6) ? 6 : 4;
    }

    public static int getFailures(Context ctx) {
        return prefs(ctx).getInt(KEY_FAILS, 0);
    }

    public static void clearAll(Context ctx) {
        prefs(ctx).edit().clear().commit();
    }

    /** Wraps the currently unlocked vault AES key with the given PIN/Pattern/Keyword secret. */
    public static void save(Context ctx, String method, String secret, byte[] rawVaultKey) throws Exception {
        if (rawVaultKey == null || rawVaultKey.length != 32) {
            throw new IllegalStateException("Vault must be unlocked");
        }
        if (secret == null || secret.isEmpty()) {
            throw new IllegalArgumentException("Empty secret");
        }
        if (METHOD_PIN.equals(method) && !secret.matches("^\\d{4}|\\d{6}$")) {
            throw new IllegalArgumentException("PIN must be 4 or 6 digits");
        }
        if (METHOD_PATTERN.equals(method) && !secret.matches("^[0-8]{4,9}$")) {
            throw new IllegalArgumentException("Pattern must connect at least 4 dots");
        }
        if (METHOD_KEYWORD.equals(method) && secret.length() < 4) {
            throw new IllegalArgumentException("Keyword must be at least 4 characters");
        }
        byte[] salt = new byte[16];
        RNG.nextBytes(salt);
        byte[] iv = new byte[12];
        RNG.nextBytes(iv);
        char[] chars = secret.toCharArray();
        SecretKey wrapKey;
        try {
            wrapKey = CryptoStore.deriveKey(chars, salt, ITERS);
        } finally {
            Arrays.fill(chars, '\0');
        }
        Cipher cipher = Cipher.getInstance("AES/GCM/NoPadding");
        cipher.init(Cipher.ENCRYPT_MODE, wrapKey, new GCMParameterSpec(TAG_BITS, iv));
        byte[] ct = cipher.doFinal(rawVaultKey);
        prefs(ctx).edit()
                .putString(KEY_METHOD, method)
                .putInt(KEY_PIN_LEN, METHOD_PIN.equals(method) ? secret.length() : 4)
                .putString(KEY_SALT, Base64.encodeToString(salt, Base64.NO_WRAP))
                .putString(KEY_IV, Base64.encodeToString(iv, Base64.NO_WRAP))
                .putString(KEY_CT, Base64.encodeToString(ct, Base64.NO_WRAP))
                .putInt(KEY_FAILS, 0)
                .commit();
    }

    /** Result object returned from verifyAndUnlock(). */
    public static final class UnlockResult {
        public final CryptoStore.UnlockedVault vault;
        public final boolean lockedOut;
        public final int remainingAttempts;

        public UnlockResult(CryptoStore.UnlockedVault vault, boolean lockedOut, int remainingAttempts) {
            this.vault = vault;
            this.lockedOut = lockedOut;
            this.remainingAttempts = remainingAttempts;
        }
    }

    /** Verifies PIN / Pattern / Keyword, unwraps vault key, decrypts vault.enc, and tracks persistent lockout. */
    public static UnlockResult verifyAndUnlock(Context ctx, String candidate) {
        SharedPreferences p = prefs(ctx);
        String saltB64 = p.getString(KEY_SALT, null);
        String ivB64 = p.getString(KEY_IV, null);
        String ctB64 = p.getString(KEY_CT, null);
        if (saltB64 == null || ivB64 == null || ctB64 == null || candidate == null || candidate.isEmpty()
                || !CryptoStore.vaultExists(ctx)) {
            return new UnlockResult(null, false, Math.max(0, MAX_FAILURES - getFailures(ctx)));
        }

        byte[] rawVaultKey = null;
        char[] chars = candidate.toCharArray();
        try {
            byte[] salt = Base64.decode(saltB64, Base64.NO_WRAP);
            byte[] iv = Base64.decode(ivB64, Base64.NO_WRAP);
            byte[] ct = Base64.decode(ctB64, Base64.NO_WRAP);
            SecretKey wrapKey = CryptoStore.deriveKey(chars, salt, ITERS);
            Cipher cipher = Cipher.getInstance("AES/GCM/NoPadding");
            cipher.init(Cipher.DECRYPT_MODE, wrapKey, new GCMParameterSpec(TAG_BITS, iv));
            rawVaultKey = cipher.doFinal(ct);
            SecretKey vaultKey = new SecretKeySpec(rawVaultKey, "AES");
            CryptoStore.UnlockedVault uv = CryptoStore.unlockVaultWithKey(ctx, vaultKey);
            p.edit().putInt(KEY_FAILS, 0).commit();
            return new UnlockResult(uv, false, MAX_FAILURES);
        } catch (Throwable t) {
            int fails = p.getInt(KEY_FAILS, 0) + 1;
            if (fails >= MAX_FAILURES) {
                clearAll(ctx);
                return new UnlockResult(null, true, 0);
            }
            p.edit().putInt(KEY_FAILS, fails).commit();
            return new UnlockResult(null, false, MAX_FAILURES - fails);
        } finally {
            Arrays.fill(chars, '\0');
            if (rawVaultKey != null) Arrays.fill(rawVaultKey, (byte) 0);
        }
    }
}
