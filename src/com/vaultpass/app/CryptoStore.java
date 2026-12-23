package com.vaultpass.app;

import android.content.Context;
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
 * Handles PBKDF2WithHmacSHA256 key derivation and AES-256-GCM authenticated encryption.
 * Only encrypted JSON blobs are ever written to disk.
 */
public final class CryptoStore {
    private static final String VAULT_FILE = "vault.enc";
    private static final int FORMAT_VERSION = 2;
    public static final int DEFAULT_ITERATIONS = 120000;
    private static final int SALT_BYTES = 16;
    private static final int IV_BYTES = 12;
    private static final int TAG_BITS = 128;
    private static final SecureRandom RNG = new SecureRandom();

    private CryptoStore() {}

    public static final class UnlockedVault {
        public final SecretKey key;
        public final byte[] salt;
        public final int iterations;
        public final List<VaultEntry> entries;

        public UnlockedVault(SecretKey key, byte[] salt, int iterations, List<VaultEntry> entries) {
            this.key = key;
            this.salt = salt;
            this.iterations = iterations;
            this.entries = entries;
        }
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

        Cipher cipher = Cipher.getInstance("AES/GCM/NoPadding");
        cipher.init(Cipher.ENCRYPT_MODE, key, new GCMParameterSpec(TAG_BITS, iv));
        byte[] ct = cipher.doFinal(plaintext);
        Arrays.fill(plaintext, (byte) 0);

        JSONObject env = new JSONObject();
        env.put("v", FORMAT_VERSION);
        env.put("iters", iterations);
        env.put("s", Base64.encodeToString(salt, Base64.NO_WRAP));
        env.put("i", Base64.encodeToString(iv, Base64.NO_WRAP));
        env.put("c", Base64.encodeToString(ct, Base64.NO_WRAP));
        return env.toString();
    }

    public static UnlockedVault decryptBlob(String rawJson, char[] password) throws Exception {
        JSONObject env = new JSONObject(rawJson);
        int iterations = env.optInt("iters", 600000);
        if (iterations < 10000 || iterations > 2000000) {
            throw new SecurityException("Invalid key iteration count");
        }
        byte[] salt = Base64.decode(env.getString("s"), Base64.DEFAULT);
        byte[] iv = Base64.decode(env.getString("i"), Base64.DEFAULT);
        byte[] ct = Base64.decode(env.getString("c"), Base64.DEFAULT);
        if (salt.length < 8 || iv.length != IV_BYTES || ct.length < 16) {
            throw new SecurityException("Corrupted vault envelope");
        }

        SecretKey key = deriveKey(password, salt, iterations);
        Cipher cipher = Cipher.getInstance("AES/GCM/NoPadding");
        cipher.init(Cipher.DECRYPT_MODE, key, new GCMParameterSpec(TAG_BITS, iv));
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
        return new UnlockedVault(key, salt, iterations, list);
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

    /** Decrypts vault.enc directly using a KeyStore-unwrapped vault AES key (Biometric Unlock). */
    public static UnlockedVault unlockVaultWithKey(Context ctx, SecretKey key) throws Exception {
        String raw = readFile(getVaultFile(ctx));
        JSONObject env = new JSONObject(raw);
        int iterations = env.optInt("iters", DEFAULT_ITERATIONS);
        if (iterations < 10000 || iterations > 2000000) {
            throw new SecurityException("Invalid key iteration count");
        }
        byte[] salt = Base64.decode(env.getString("s"), Base64.DEFAULT);
        byte[] iv = Base64.decode(env.getString("i"), Base64.DEFAULT);
        byte[] ct = Base64.decode(env.getString("c"), Base64.DEFAULT);
        if (salt.length < 8 || iv.length != IV_BYTES || ct.length < 16) {
            throw new SecurityException("Corrupted vault envelope");
        }

        Cipher cipher = Cipher.getInstance("AES/GCM/NoPadding");
        cipher.init(Cipher.DECRYPT_MODE, key, new GCMParameterSpec(TAG_BITS, iv));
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
        return new UnlockedVault(key, salt, iterations, list);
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

    private static String readFile(File file) throws Exception {
        try (FileInputStream fis = new FileInputStream(file);
             ByteArrayOutputStream bos = new ByteArrayOutputStream()) {
            byte[] buf = new byte[4096];
            int n;
            while ((n = fis.read(buf)) >= 0) {
                bos.write(buf, 0, n);
            }
            return bos.toString("UTF-8");
        }
    }

    private static void writeFileAtomic(File target, String content) throws Exception {
        File parent = target.getParentFile();
        if (parent != null && !parent.exists()) parent.mkdirs();
        File tmp = new File(parent, target.getName() + ".tmp");
        byte[] bytes = content.getBytes(StandardCharsets.UTF_8);
        try {
            try (FileOutputStream fos = new FileOutputStream(tmp)) {
                fos.write(bytes);
                fos.getFD().sync();
            }
            // POSIX rename atomically replaces existing target without a delete window
            if (!tmp.renameTo(target)) {
                // Fallback direct overwrite if rename across filesystems/quirk fails
                try (FileOutputStream fos = new FileOutputStream(target)) {
                    fos.write(bytes);
                    fos.getFD().sync();
                }
                tmp.delete();
            }
        } catch (Exception e) {
            if (tmp.exists()) tmp.delete();
            throw e;
        }
    }
}
