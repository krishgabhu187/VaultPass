package com.vaultpass.app;

import android.content.Context;
import android.util.AtomicFile;
import android.util.Base64;

import org.json.JSONArray;
import org.json.JSONObject;

import java.io.ByteArrayOutputStream;
import java.io.File;
import java.io.FileInputStream;
import java.io.FileOutputStream;
import java.nio.charset.StandardCharsets;
import java.security.SecureRandom;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;

import javax.crypto.Cipher;
import javax.crypto.SecretKey;
import javax.crypto.SecretKeyFactory;
import javax.crypto.spec.GCMParameterSpec;
import javax.crypto.spec.PBEKeySpec;
import javax.crypto.spec.SecretKeySpec;

/**
 * Handles End-to-End Encryption (E2EE-v4):
 * - PBKDF2-HMAC-SHA256 (600,000 iterations OWASP 2023 baseline for new vaults & password changes)
 * - 32-byte (256-bit) CSPRNG salt + 12-byte GCM IV
 * - AES-256-GCM (128-bit auth tag) with Associated Authenticated Data (AAD) binding header metadata
 * - Backward compatible with legacy v1/v2/v3 vaults and backups (auto-upgrades envelope to v4 AAD on save)
 * - Zero-knowledge E2E single-login sharing packets ("VP-E2E:v1:<base64url>")
 */
public final class CryptoStore {
    private static final String VAULT_FILE = "vault.enc";
    public static final int FORMAT_VERSION = 4;
    public static final int DEFAULT_ITERATIONS = 600000;
    public static final String SHARE_PREFIX = "VP-E2E:v1:";
    private static final int MAX_SHARE_BYTES = 32 * 1024;
    private static final int SALT_BYTES = 32;
    private static final int IV_BYTES = 12;
    private static final int TAG_BITS = 128;
    private static final SecureRandom RNG = new SecureRandom();

    private CryptoStore() {}

    public static final class UnlockedVault {
        public final SecretKey key;
        public final byte[] salt;
        public final int iterations;
        public final int formatVersion;
        public final List<VaultEntry> entries;

        public UnlockedVault(SecretKey key, byte[] salt, int iterations, List<VaultEntry> entries) {
            this(key, salt, iterations, FORMAT_VERSION, entries);
        }

        public UnlockedVault(SecretKey key, byte[] salt, int iterations, int formatVersion, List<VaultEntry> entries) {
            this.key = key;
            this.salt = salt == null ? null : Arrays.copyOf(salt, salt.length);
            this.iterations = iterations;
            this.formatVersion = formatVersion;
            this.entries = entries;
        }
    }

    private static byte[] buildVaultAad(int version, int iterations, String saltB64) {
        if (version >= 4) {
            return ("VP-E2EE-v" + version + "|" + iterations + "|" + saltB64 + "|aes256gcm")
                    .getBytes(StandardCharsets.UTF_8);
        }
        return ("VP-E2EE-v" + version + "|" + iterations + "|" + saltB64).getBytes(StandardCharsets.UTF_8);
    }

    public static void destroyKeySafely(SecretKey key) {
        if (key == null) return;
        try {
            key.destroy();
        } catch (Throwable ignored) {}
    }

    private static byte[] buildShareAad(int iterations, String saltB64) {
        return ("VP-E2E-SHARE-v1|" + iterations + "|" + saltB64).getBytes(StandardCharsets.UTF_8);
    }

    public static File getVaultFile(Context ctx) {
        return new File(ctx.getFilesDir(), VAULT_FILE);
    }

    public static boolean vaultExists(Context ctx) {
        File f = getVaultFile(ctx);
        return f.exists() && f.length() > 0;
    }

    public static SecretKey deriveKey(char[] password, byte[] salt, int iterations) throws Exception {
        SecretKeyFactory factory = SecretKeyFactory.getInstance("PBKDF2WithHmacSHA256");
        PBEKeySpec spec = new PBEKeySpec(password, salt, iterations, 256);
        byte[] derived = null;
        try {
            derived = factory.generateSecret(spec).getEncoded();
            return new SecretKeySpec(derived, "AES");
        } finally {
            spec.clearPassword();
            if (derived != null) Arrays.fill(derived, (byte) 0);
        }
    }

    public static String encryptEntries(SecretKey key, byte[] salt, int iterations, List<VaultEntry> entries) throws Exception {
        JSONArray arr = new JSONArray();
        for (VaultEntry e : entries) {
            arr.put(e.toJson());
        }
        byte[] plaintext = arr.toString().getBytes(StandardCharsets.UTF_8);
        byte[] iv = new byte[IV_BYTES];
        RNG.nextBytes(iv);
        String saltB64 = Base64.encodeToString(salt, Base64.NO_WRAP);
        byte[] aad = buildVaultAad(FORMAT_VERSION, iterations, saltB64);

        Cipher cipher = Cipher.getInstance("AES/GCM/NoPadding");
        cipher.init(Cipher.ENCRYPT_MODE, key, new GCMParameterSpec(TAG_BITS, iv));
        cipher.updateAAD(aad);
        byte[] ct = cipher.doFinal(plaintext);
        Arrays.fill(plaintext, (byte) 0);

        JSONObject env = new JSONObject();
        env.put("v", FORMAT_VERSION);
        env.put("alg", "PBKDF2-HMAC-SHA256/AES-256-GCM");
        env.put("iters", iterations);
        env.put("s", saltB64);
        env.put("i", Base64.encodeToString(iv, Base64.NO_WRAP));
        env.put("c", Base64.encodeToString(ct, Base64.NO_WRAP));
        return env.toString();
    }

    public static UnlockedVault decryptBlob(String rawJson, char[] password) throws Exception {
        JSONObject env = new JSONObject(rawJson);
        int ver = env.optInt("v", 2);
        int iterations = env.optInt("iters", 600000);
        if (iterations < 10000 || iterations > 2000000) {
            throw new SecurityException("Invalid key iteration count");
        }
        String saltStr = env.getString("s");
        byte[] salt = Base64.decode(saltStr, Base64.DEFAULT);
        byte[] iv = Base64.decode(env.getString("i"), Base64.DEFAULT);
        byte[] ct = Base64.decode(env.getString("c"), Base64.DEFAULT);
        if (salt.length < 8 || iv.length != IV_BYTES || ct.length < 16) {
            throw new SecurityException("Corrupted vault envelope");
        }

        SecretKey key = deriveKey(password, salt, iterations);
        Cipher cipher = Cipher.getInstance("AES/GCM/NoPadding");
        cipher.init(Cipher.DECRYPT_MODE, key, new GCMParameterSpec(TAG_BITS, iv));
        if (ver >= 3) {
            cipher.updateAAD(buildVaultAad(ver, iterations, saltStr));
        }
        byte[] plain = cipher.doFinal(ct);
        String jsonStr;
        try {
            jsonStr = new String(plain, StandardCharsets.UTF_8);
        } finally {
            Arrays.fill(plain, (byte) 0);
        }
        JSONArray arr = new JSONArray(jsonStr);
        List<VaultEntry> list = new ArrayList<>(arr.length());
        for (int i = 0; i < arr.length(); i++) {
            JSONObject obj = arr.optJSONObject(i);
            if (obj != null) {
                list.add(VaultEntry.fromJson(obj));
            }
        }
        return new UnlockedVault(key, salt, iterations, ver, list);
    }

    public static UnlockedVault createNewVault(Context ctx, char[] password) throws Exception {
        byte[] salt = new byte[SALT_BYTES];
        RNG.nextBytes(salt);
        SecretKey key = deriveKey(password, salt, DEFAULT_ITERATIONS);
        List<VaultEntry> empty = new ArrayList<>();
        String blob = encryptEntries(key, salt, DEFAULT_ITERATIONS, empty);
        writeFileAtomic(getVaultFile(ctx), blob);
        return new UnlockedVault(key, salt, DEFAULT_ITERATIONS, empty);
    }

    public static UnlockedVault unlockVault(Context ctx, char[] password) throws Exception {
        String raw = readFile(getVaultFile(ctx));
        return decryptBlob(raw, password);
    }

    /** Decrypts vault.enc directly using a KeyStore-unwrapped vault AES key (Biometric / Quick-Lock Unlock). */
    public static UnlockedVault unlockVaultWithKey(Context ctx, SecretKey key) throws Exception {
        String raw = readFile(getVaultFile(ctx));
        JSONObject env = new JSONObject(raw);
        int ver = env.optInt("v", 2);
        int iterations = env.optInt("iters", DEFAULT_ITERATIONS);
        if (iterations < 10000 || iterations > 2000000) {
            throw new SecurityException("Invalid key iteration count");
        }
        String saltStr = env.getString("s");
        byte[] salt = Base64.decode(saltStr, Base64.DEFAULT);
        byte[] iv = Base64.decode(env.getString("i"), Base64.DEFAULT);
        byte[] ct = Base64.decode(env.getString("c"), Base64.DEFAULT);
        if (salt.length < 8 || iv.length != IV_BYTES || ct.length < 16) {
            throw new SecurityException("Corrupted vault envelope");
        }

        Cipher cipher = Cipher.getInstance("AES/GCM/NoPadding");
        cipher.init(Cipher.DECRYPT_MODE, key, new GCMParameterSpec(TAG_BITS, iv));
        if (ver >= 3) {
            cipher.updateAAD(buildVaultAad(ver, iterations, saltStr));
        }
        byte[] plain = cipher.doFinal(ct);
        String jsonStr;
        try {
            jsonStr = new String(plain, StandardCharsets.UTF_8);
        } finally {
            Arrays.fill(plain, (byte) 0);
        }
        JSONArray arr = new JSONArray(jsonStr);
        List<VaultEntry> list = new ArrayList<>(arr.length());
        for (int i = 0; i < arr.length(); i++) {
            JSONObject obj = arr.optJSONObject(i);
            if (obj != null) list.add(VaultEntry.fromJson(obj));
        }
        return new UnlockedVault(key, salt, iterations, ver, list);
    }

    /** Encrypts a single login into a portable zero-knowledge E2E packet (AAD + AES-256-GCM + 600K PBKDF2). */
    public static String encryptSharePacket(VaultEntry entry, char[] passphrase) throws Exception {
        if (entry == null) throw new IllegalArgumentException("Empty entry");
        if (passphrase == null || PasswordGen.isCommonOrWeak(new String(passphrase))) {
            throw new IllegalArgumentException("Use a stronger passphrase (avoid common words/sequences)");
        }
        VaultEntry stripped = entry.copy();
        // Minimize exposed data: never attach historical passwords to shared packets
        stripped.passwordHistory = new ArrayList<>();
        byte[] plain = stripped.toJson().toString().getBytes(StandardCharsets.UTF_8);
        byte[] salt = newSalt();
        byte[] iv = new byte[IV_BYTES];
        RNG.nextBytes(iv);
        String saltB64 = Base64.encodeToString(salt, Base64.NO_WRAP);
        SecretKey key = deriveKey(passphrase, salt, DEFAULT_ITERATIONS);
        Cipher cipher = Cipher.getInstance("AES/GCM/NoPadding");
        cipher.init(Cipher.ENCRYPT_MODE, key, new GCMParameterSpec(TAG_BITS, iv));
        cipher.updateAAD(buildShareAad(DEFAULT_ITERATIONS, saltB64));
        byte[] ct;
        try {
            ct = cipher.doFinal(plain);
        } finally {
            Arrays.fill(plain, (byte) 0);
        }
        JSONObject pkg = new JSONObject();
        pkg.put("v", 1);
        pkg.put("alg", "PBKDF2-HMAC-SHA256/AES-256-GCM");
        pkg.put("iters", DEFAULT_ITERATIONS);
        pkg.put("s", saltB64);
        pkg.put("i", Base64.encodeToString(iv, Base64.NO_WRAP));
        pkg.put("c", Base64.encodeToString(ct, Base64.NO_WRAP));
        String encoded = Base64.encodeToString(
                pkg.toString().getBytes(StandardCharsets.UTF_8),
                Base64.URL_SAFE | Base64.NO_WRAP | Base64.NO_PADDING);
        return SHARE_PREFIX + encoded;
    }

    /** Decrypts a "VP-E2E:v1:..." zero-knowledge login packet with AAD verification and returns a fresh-ID entry. */
    public static VaultEntry decryptSharePacket(String rawPacket, char[] passphrase) throws Exception {
        if (rawPacket == null) throw new IllegalArgumentException("Empty packet");
        String trimmed = rawPacket.trim();
        if (!trimmed.startsWith(SHARE_PREFIX)) {
            throw new IllegalArgumentException("Invalid E2E code (must start with " + SHARE_PREFIX + ")");
        }
        if (trimmed.length() > MAX_SHARE_BYTES) {
            throw new SecurityException("Share packet too large");
        }
        String b64 = trimmed.substring(SHARE_PREFIX.length()).replaceAll("\\s+", "");
        byte[] jsonBytes = Base64.decode(b64, Base64.URL_SAFE | Base64.NO_WRAP | Base64.NO_PADDING);
        JSONObject pkg = new JSONObject(new String(jsonBytes, StandardCharsets.UTF_8));
        int iters = pkg.getInt("iters");
        if (iters < 10000 || iters > 2000000) {
            throw new SecurityException("Invalid key iteration count");
        }
        String saltB64 = pkg.getString("s");
        byte[] salt = Base64.decode(saltB64, Base64.NO_WRAP);
        byte[] iv = Base64.decode(pkg.getString("i"), Base64.NO_WRAP);
        byte[] ct = Base64.decode(pkg.getString("c"), Base64.NO_WRAP);
        if (salt.length < 8 || iv.length != IV_BYTES || ct.length < 16) {
            throw new SecurityException("Corrupted share envelope");
        }
        SecretKey key = deriveKey(passphrase, salt, iters);
        Cipher cipher = Cipher.getInstance("AES/GCM/NoPadding");
        cipher.init(Cipher.DECRYPT_MODE, key, new GCMParameterSpec(TAG_BITS, iv));
        cipher.updateAAD(buildShareAad(iters, saltB64));
        byte[] plain = cipher.doFinal(ct);
        String jsonStr;
        try {
            jsonStr = new String(plain, StandardCharsets.UTF_8);
        } finally {
            Arrays.fill(plain, (byte) 0);
        }
        VaultEntry entry = VaultEntry.fromJson(new JSONObject(jsonStr));
        // Always assign a fresh UUID so importing never overwrites an unrelated local login
        entry.id = java.util.UUID.randomUUID().toString();
        entry.updatedAt = System.currentTimeMillis();
        return entry;
    }

    public static void saveVault(Context ctx, SecretKey key, byte[] salt, int iterations, List<VaultEntry> entries) throws Exception {
        String blob = encryptEntries(key, salt, iterations, entries);
        writeFileAtomic(getVaultFile(ctx), blob);
    }

    public static String readEncryptedBlob(Context ctx) throws Exception {
        return readFile(getVaultFile(ctx));
    }

    public static byte[] newSalt() {
        byte[] salt = new byte[SALT_BYTES];
        RNG.nextBytes(salt);
        return salt;
    }

    private static final int MAX_VAULT_BYTES = 16 * 1024 * 1024;

    private static String readFile(File file) throws Exception {
        try (FileInputStream fis = new FileInputStream(file);
             ByteArrayOutputStream bos = new ByteArrayOutputStream()) {
            byte[] buf = new byte[4096];
            int n, total = 0;
            while ((n = fis.read(buf)) >= 0) {
                total += n;
                if (total > MAX_VAULT_BYTES) {
                    throw new SecurityException("Vault file exceeds safety size limit");
                }
                bos.write(buf, 0, n);
            }
            return bos.toString("UTF-8");
        }
    }

    private static void writeFileAtomic(File target, String content) throws Exception {
        File parent = target.getParentFile();
        if (parent != null && !parent.exists()) parent.mkdirs();
        byte[] bytes = content.getBytes(StandardCharsets.UTF_8);

        // Preserve previous valid encrypted vault as .bak before atomic swap
        if (target.exists() && target.length() > 0) {
            File bak = new File(parent, target.getName() + ".bak");
            AtomicFile bakAf = new AtomicFile(bak);
            FileOutputStream bakOut = null;
            try {
                byte[] prev = readFile(target).getBytes(StandardCharsets.UTF_8);
                bakOut = bakAf.startWrite();
                bakOut.write(prev);
                bakAf.finishWrite(bakOut);
                Arrays.fill(prev, (byte) 0);
            } catch (Throwable ignored) {
                if (bakOut != null) bakAf.failWrite(bakOut);
            }
        }

        AtomicFile af = new AtomicFile(target);
        FileOutputStream fos = null;
        try {
            fos = af.startWrite();
            fos.write(bytes);
            af.finishWrite(fos);
        } catch (Exception e) {
            if (fos != null) af.failWrite(fos);
            throw e;
        } finally {
            Arrays.fill(bytes, (byte) 0);
        }
    }
}
