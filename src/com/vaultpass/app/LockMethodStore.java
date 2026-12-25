package com.vaultpass.app;

import android.content.Context;
import android.content.SharedPreferences;
import android.security.keystore.KeyGenParameterSpec;
import android.security.keystore.KeyProperties;
import android.util.Base64;

import java.security.KeyStore;
import java.security.SecureRandom;
import java.util.Arrays;
import java.util.HashSet;
import java.util.Set;

import javax.crypto.Cipher;
import javax.crypto.KeyGenerator;
import javax.crypto.SecretKey;
import javax.crypto.spec.GCMParameterSpec;
import javax.crypto.spec.SecretKeySpec;

/**
 * Stores optional quick-unlock credentials (PIN, 3x3 Pattern, or Keyword) by wrapping the
 * 32-byte vault AES-256 key with PBKDF2-HMAC-SHA256 + AES-256-GCM, then sealing the blob
 * under a hardware-backed AndroidKeyStore AES-256-GCM key so stolen prefs cannot be cracked offline.
 * - ZERO plaintext PIN, Pattern, or Keyword ever touches disk.
 * - Master Password remains the root recovery credential.
 * - Rejects weak/common PINs and keywords < 6 chars on new setup.
 * - Persistent 5-attempt lockout auto-clears quick unlock to block brute-forcing.
 */
public final class LockMethodStore {
    public static final String METHOD_NONE = "none";
    public static final String METHOD_PIN = "pin";
    public static final String METHOD_PATTERN = "pattern";
    public static final String METHOD_KEYWORD = "keyword";

    public static final int MAX_FAILURES = 5;
    private static final int LEGACY_ITERS = 120000;
    private static final int ITERS = 600000;
    private static final int SALT_BYTES = 32;
    private static final int TAG_BITS = 128;
    private static final String KEYSTORE = "AndroidKeyStore";
    private static final String HW_KEY_ALIAS_V1 = "vaultpass_ql_hw_v1";
    private static final String HW_KEY_ALIAS_V2 = "vaultpass_ql_hw_v2";
    private static final String PREFS = "vaultpass_lock_method";
    private static final String KEY_METHOD = "method";
    private static final String KEY_PIN_LEN = "pin_len";
    private static final String KEY_SALT = "salt";
    private static final String KEY_IV = "iv";
    private static final String KEY_CT = "ct";
    private static final String KEY_HW_IV = "hw_iv";
    private static final String KEY_HW_ALIAS = "hw_alias";
    private static final String KEY_ITERS = "ql_iters";
    private static final String KEY_QL_VER = "ql_ver";
    private static final String KEY_FAILS = "fails";

    private static byte[] buildQlAad(String method, int iters, String saltB64) {
        return ("VP-QL-v2|" + method + "|" + iters + "|" + saltB64).getBytes(java.nio.charset.StandardCharsets.UTF_8);
    }
    private static final SecureRandom RNG = new SecureRandom();
    private static final Set<String> WEAK_PINS = new HashSet<>(Arrays.asList(
            "0000", "1111", "2222", "3333", "4444", "5555", "6666", "7777", "8888", "9999",
            "1234", "4321", "1212", "2121", "1122", "2211", "0001", "2580", "1379", "1990",
            "2000", "2024", "2025", "2026", "000000", "111111", "222222", "333333", "444444",
            "555555", "666666", "777777", "888888", "999999", "123456", "654321", "112233",
            "123123", "121212", "010101", "102030", "159753"
    ));

    private LockMethodStore() {}

    public static boolean isWeakPin(String pin) {
        if (pin == null || !pin.matches("^(?:\\d{4}|\\d{6})$")) return true;
        if (WEAK_PINS.contains(pin)) return true;
        boolean allSame = true, asc = true, desc = true;
        for (int i = 1; i < pin.length(); i++) {
            int d = pin.charAt(i) - pin.charAt(i - 1);
            if (d != 0) allSame = false;
            if (d != 1) asc = false;
            if (d != -1) desc = false;
        }
        return allSame || asc || desc;
    }

    private static SecretKey getOrCreateHwKey(String alias, boolean createHardened) throws Exception {
        KeyStore ks = KeyStore.getInstance(KEYSTORE);
        ks.load(null);
        if (ks.containsAlias(alias)) {
            return (SecretKey) ks.getKey(alias, null);
        }
        if (createHardened) {
            return SecurityShield.generateHardenedAesKey(alias, false, true);
        }
        KeyGenerator kg = KeyGenerator.getInstance(KeyProperties.KEY_ALGORITHM_AES, KEYSTORE);
        kg.init(new KeyGenParameterSpec.Builder(
                alias,
                KeyProperties.PURPOSE_ENCRYPT | KeyProperties.PURPOSE_DECRYPT)
                .setKeySize(256)
                .setBlockModes(KeyProperties.BLOCK_MODE_GCM)
                .setEncryptionPaddings(KeyProperties.ENCRYPTION_PADDING_NONE)
                .build());
        return kg.generateKey();
    }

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
        if (METHOD_PIN.equals(m)) {
            int n = getPinLength(ctx);
            return Lang.tr(ctx, n + "-digit PIN", n + "-अंक पिन", n + "-અંક પિન");
        }
        if (METHOD_PATTERN.equals(m)) return Lang.tr(ctx, "Pattern", "पैटर्न", "પેટર્ન");
        if (METHOD_KEYWORD.equals(m)) return Lang.tr(ctx, "Keyword", "कीवर्ड", "કીવર્ડ");
        return Lang.tr(ctx, "Password only", "केवल पासवर्ड", "ફક્ત પાસવર્ડ");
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
        try {
            KeyStore ks = KeyStore.getInstance(KEYSTORE);
            ks.load(null);
            if (ks.containsAlias(HW_KEY_ALIAS_V1)) ks.deleteEntry(HW_KEY_ALIAS_V1);
            if (ks.containsAlias(HW_KEY_ALIAS_V2)) ks.deleteEntry(HW_KEY_ALIAS_V2);
        } catch (Throwable ignored) {}
    }

    /** Wraps the currently unlocked vault AES key with the given PIN/Pattern/Keyword + AndroidKeyStore seal. */
    public static void save(Context ctx, String method, String secret, byte[] rawVaultKey) throws Exception {
        if (rawVaultKey == null || rawVaultKey.length != 32) {
            throw new IllegalStateException("Vault must be unlocked");
        }
        if (secret == null || secret.isEmpty()) {
            throw new IllegalArgumentException("Empty secret");
        }
        if (METHOD_PIN.equals(method) && isWeakPin(secret)) {
            throw new IllegalArgumentException("Choose a stronger non-sequential PIN");
        }
        if (METHOD_PATTERN.equals(method) && !secret.matches("^[0-8]{4,9}$")) {
            throw new IllegalArgumentException("Pattern must connect at least 4 dots");
        }
        if (METHOD_KEYWORD.equals(method) && secret.length() < 6) {
            throw new IllegalArgumentException("Keyword must be at least 6 characters");
        }
        byte[] salt = new byte[SALT_BYTES];
        RNG.nextBytes(salt);
        byte[] iv = new byte[12];
        RNG.nextBytes(iv);
        String saltB64 = Base64.encodeToString(salt, Base64.NO_WRAP);
        byte[] aad = buildQlAad(method, ITERS, saltB64);
        char[] chars = secret.toCharArray();
        SecretKey wrapKey;
        try {
            wrapKey = CryptoStore.deriveKey(chars, salt, ITERS);
        } finally {
            Arrays.fill(chars, '\0');
        }
        Cipher cipher = Cipher.getInstance("AES/GCM/NoPadding");
        cipher.init(Cipher.ENCRYPT_MODE, wrapKey, new GCMParameterSpec(TAG_BITS, iv));
        cipher.updateAAD(aad);
        byte[] innerCt = cipher.doFinal(rawVaultKey);
        CryptoStore.destroyKeySafely(wrapKey);

        // Seal inner ciphertext with StrongBox/TEE AndroidKeyStore key (requires unlocked device)
        SecretKey hwKey = getOrCreateHwKey(HW_KEY_ALIAS_V2, true);
        Cipher hwCipher = Cipher.getInstance("AES/GCM/NoPadding");
        hwCipher.init(Cipher.ENCRYPT_MODE, hwKey);
        hwCipher.updateAAD(aad);
        byte[] hwIv = hwCipher.getIV();
        byte[] sealedCt = hwCipher.doFinal(innerCt);
        Arrays.fill(innerCt, (byte) 0);

        prefs(ctx).edit()
                .putString(KEY_METHOD, method)
                .putInt(KEY_PIN_LEN, METHOD_PIN.equals(method) ? secret.length() : 4)
                .putString(KEY_SALT, saltB64)
                .putString(KEY_IV, Base64.encodeToString(iv, Base64.NO_WRAP))
                .putString(KEY_CT, Base64.encodeToString(sealedCt, Base64.NO_WRAP))
                .putString(KEY_HW_IV, Base64.encodeToString(hwIv, Base64.NO_WRAP))
                .putString(KEY_HW_ALIAS, HW_KEY_ALIAS_V2)
                .putInt(KEY_ITERS, ITERS)
                .putInt(KEY_QL_VER, 2)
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

    /** Verifies PIN / Pattern / Keyword, unseals via KeyStore, decrypts vault.enc, tracks 5-try lockout. */
    public static UnlockResult verifyAndUnlock(Context ctx, String candidate) {
        SharedPreferences p = prefs(ctx);
        String saltB64 = p.getString(KEY_SALT, null);
        String ivB64 = p.getString(KEY_IV, null);
        String ctB64 = p.getString(KEY_CT, null);
        String hwIvB64 = p.getString(KEY_HW_IV, null);
        if (saltB64 == null || ivB64 == null || ctB64 == null || candidate == null || candidate.isEmpty()
                || !CryptoStore.vaultExists(ctx)) {
            return new UnlockResult(null, false, Math.max(0, MAX_FAILURES - getFailures(ctx)));
        }

        byte[] rawVaultKey = null;
        byte[] innerCt = null;
        char[] chars = candidate.toCharArray();
        try {
            byte[] salt = Base64.decode(saltB64, Base64.NO_WRAP);
            byte[] iv = Base64.decode(ivB64, Base64.NO_WRAP);
            byte[] storedCt = Base64.decode(ctB64, Base64.NO_WRAP);
            String method = p.getString(KEY_METHOD, METHOD_NONE);
            int qlVer = p.getInt(KEY_QL_VER, 1);
            int iters = p.getInt(KEY_ITERS, LEGACY_ITERS);
            if (iters < 10000 || iters > 2000000) {
                throw new SecurityException("Invalid quick-lock iteration count");
            }
            byte[] aad = qlVer >= 2 ? buildQlAad(method, iters, saltB64) : null;
            if (hwIvB64 != null && !hwIvB64.isEmpty()) {
                byte[] hwIv = Base64.decode(hwIvB64, Base64.NO_WRAP);
                String alias = p.getString(KEY_HW_ALIAS, HW_KEY_ALIAS_V1);
                SecretKey hwKey = getOrCreateHwKey(alias, false);
                Cipher hwDec = Cipher.getInstance("AES/GCM/NoPadding");
                hwDec.init(Cipher.DECRYPT_MODE, hwKey, new GCMParameterSpec(TAG_BITS, hwIv));
                if (aad != null) hwDec.updateAAD(aad);
                innerCt = hwDec.doFinal(storedCt);
            } else {
                // Legacy v1 quick-lock compatibility
                innerCt = storedCt;
            }
            SecretKey wrapKey = CryptoStore.deriveKey(chars, salt, iters);
            Cipher cipher = Cipher.getInstance("AES/GCM/NoPadding");
            cipher.init(Cipher.DECRYPT_MODE, wrapKey, new GCMParameterSpec(TAG_BITS, iv));
            if (aad != null) cipher.updateAAD(aad);
            rawVaultKey = cipher.doFinal(innerCt);
            CryptoStore.destroyKeySafely(wrapKey);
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
            if (innerCt != null) Arrays.fill(innerCt, (byte) 0);
        }
    }
}
