package com.vaultpass.app;

import android.content.Context;
import android.content.SharedPreferences;
import android.security.keystore.KeyGenParameterSpec;
import android.security.keystore.KeyProperties;
import android.util.Base64;

import org.json.JSONObject;

import java.nio.charset.StandardCharsets;
import java.security.KeyStore;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.Collections;
import java.util.Comparator;
import java.util.List;
import java.util.Locale;

import javax.crypto.Cipher;
import javax.crypto.KeyGenerator;
import javax.crypto.SecretKey;
import javax.crypto.spec.GCMParameterSpec;

/**
 * In-memory unlocked vault session with configurable auto-lock timeout.
 * Also stores non-sensitive UI preferences and short-lived pending autofill saves in memory only.
 */
public final class VaultSession {
    private static final String PREFS = "vaultpass_prefs";
    private static final String PENDING_PREFS = "vaultpass_pending";
    private static final String PENDING_KEY_ALIAS = "vaultpass_pending_v1";
    private static final String PENDING_CT = "ct";
    private static final String PENDING_IV = "iv";
    private static final long PENDING_TTL_MS = 5 * 60_000L;
    private static final String KEY_LOCK_MINUTES = "lock_minutes";
    private static final String KEY_SECURE_FLAG = "secure_flag";
    private static final String KEY_CLEAR_CLIP = "clear_clip";
    private static final String KEY_LOCK_SCREEN_OFF = "lock_screen_off";
    private static final String KEY_LAST_BACKUP = "last_backup_ms";

    public static final class PendingSave {
        public final String title;
        public final String username;
        public final String password;
        public final String url;
        public final String packageName;
        public final long createdAt;

        public PendingSave(String title, String username, String password, String url, String packageName) {
            this(title, username, password, url, packageName, System.currentTimeMillis());
        }

        public PendingSave(String title, String username, String password, String url, String packageName, long createdAt) {
            this.title = title;
            this.username = username;
            this.password = password;
            this.url = url;
            this.packageName = packageName;
            this.createdAt = createdAt;
        }
    }

    private static SecretKey activeKey;
    private static byte[] activeSalt;
    private static int activeIterations = CryptoStore.DEFAULT_ITERATIONS;
    private static int activeFormatVersion = CryptoStore.FORMAT_VERSION;
    private static List<VaultEntry> activeEntries = new ArrayList<>();
    private static long lastTouchMs = 0L;
    private static PendingSave pendingSave = null;

    private VaultSession() {}

    public static synchronized void setUnlocked(CryptoStore.UnlockedVault unlocked) {
        if (activeSalt != null) Arrays.fill(activeSalt, (byte) 0);
        activeKey = unlocked.key;
        activeSalt = unlocked.salt == null ? null : Arrays.copyOf(unlocked.salt, unlocked.salt.length);
        activeIterations = unlocked.iterations;
        activeFormatVersion = unlocked.formatVersion;
        activeEntries = new ArrayList<>(unlocked.entries);
        sortEntries();
        lastTouchMs = System.currentTimeMillis();
    }

    public static synchronized int getActiveIterations() {
        return activeIterations;
    }

    public static synchronized int getActiveFormatVersion() {
        return activeFormatVersion;
    }

    public static synchronized boolean isUnlocked(Context ctx) {
        if (activeKey == null) return false;
        int mins = getLockMinutes(ctx);
        if (mins > 0) {
            long elapsed = System.currentTimeMillis() - lastTouchMs;
            if (elapsed < 0 || elapsed > mins * 60_000L) {
                lock();
                return false;
            }
        }
        return true;
    }

    public static synchronized void touch() {
        if (activeKey != null) {
            lastTouchMs = System.currentTimeMillis();
        }
    }

    public static synchronized void lock() {
        activeKey = null;
        if (activeSalt != null) {
            Arrays.fill(activeSalt, (byte) 0);
            activeSalt = null;
        }
        // Best-effort clear of sensitive references (JVM Strings are immutable until GC)
        for (VaultEntry e : activeEntries) {
            if (e == null) continue;
            e.title = "";
            e.username = "";
            e.password = "";
            e.notes = "";
            e.totpSecret = "";
            e.url = "";
            e.packageName = "";
            e.cardHolder = "";
            e.cardNumber = "";
            e.cardExpiry = "";
            e.cardCvv = "";
            if (e.passwordHistory != null) e.passwordHistory.clear();
        }
        activeEntries.clear();
        lastTouchMs = 0L;
    }

    public static synchronized int getEntryCount(Context ctx) {
        if (!isUnlocked(ctx)) return 0;
        return activeEntries.size();
    }

    public static synchronized List<VaultEntry> getEntriesCopy(Context ctx) {
        if (!isUnlocked(ctx)) return new ArrayList<>();
        touch();
        List<VaultEntry> copy = new ArrayList<>(activeEntries.size());
        for (VaultEntry e : activeEntries) copy.add(e.copy());
        return copy;
    }

    public static synchronized VaultEntry findById(Context ctx, String id) {
        if (!isUnlocked(ctx) || id == null) return null;
        for (VaultEntry e : activeEntries) {
            if (id.equals(e.id)) return e.copy();
        }
        return null;
    }

    public static synchronized void upsertEntry(Context ctx, VaultEntry entry) throws Exception {
        if (!isUnlocked(ctx)) throw new IllegalStateException("Vault is locked");
        entry.updatedAt = System.currentTimeMillis();
        boolean replaced = false;
        for (int i = 0; i < activeEntries.size(); i++) {
            VaultEntry prev = activeEntries.get(i);
            if (prev.id.equals(entry.id)) {
                VaultEntry updated = entry.copy();
                // Automatically record previous password in history if changed (logins only)
                if (!updated.isCard() && prev.password != null && !prev.password.isEmpty() && !prev.password.equals(updated.password)) {
                    if (updated.passwordHistory == null) updated.passwordHistory = new ArrayList<>();
                    updated.passwordHistory.add(0, new VaultEntry.HistoryItem(prev.password, prev.updatedAt > 0 ? prev.updatedAt : System.currentTimeMillis()));
                    while (updated.passwordHistory.size() > VaultEntry.MAX_HISTORY) {
                        updated.passwordHistory.remove(updated.passwordHistory.size() - 1);
                    }
                }
                activeEntries.set(i, updated);
                replaced = true;
                break;
            }
        }
        if (!replaced) {
            activeEntries.add(entry.copy());
        }
        sortEntries();
        persist(ctx);
        touch();
    }

    /** Upserts from autofill save request, matching existing entry by domain/pkg + username if present. */
    public static synchronized VaultEntry upsertFromAutofill(Context ctx, PendingSave s) throws Exception {
        if (!isUnlocked(ctx)) throw new IllegalStateException("Vault is locked");
        VaultEntry target = null;
        String host = VaultEntry.normalizeHost(s.url);
        String safePkg = (s.packageName != null && !VaultEntry.isBrowserPackage(s.packageName))
                ? s.packageName : "";
        for (VaultEntry e : activeEntries) {
            if (e.isCard()) continue;
            boolean sameUser = s.username != null && !s.username.isEmpty()
                    && s.username.equalsIgnoreCase(e.username);
            boolean sameHost = !host.isEmpty() && host.equals(VaultEntry.normalizeHost(e.url));
            boolean samePkg = !safePkg.isEmpty() && safePkg.equalsIgnoreCase(e.packageName);
            if (sameUser && (sameHost || samePkg)) {
                // Copy first so upsertEntry compares against the unmodified entry and records password history!
                target = e.copy();
                break;
            }
        }
        if (target == null) {
            target = new VaultEntry();
            target.title = (s.title == null || s.title.trim().isEmpty()) ? "Saved Login" : s.title.trim();
            target.category = !host.isEmpty() ? VaultEntry.CAT_WEB : VaultEntry.CAT_APP;
            target.username = s.username == null ? "" : s.username;
            target.url = host;
            target.packageName = safePkg;
        }
        target.password = s.password == null ? "" : s.password;
        target.updatedAt = System.currentTimeMillis();
        upsertEntry(ctx, target);
        return target.copy();
    }

    public static synchronized void deleteEntry(Context ctx, String id) throws Exception {
        if (!isUnlocked(ctx)) throw new IllegalStateException("Vault is locked");
        activeEntries.removeIf(e -> e.id.equals(id));
        persist(ctx);
        touch();
    }

    public static synchronized int mergeEntries(Context ctx, List<VaultEntry> incoming, boolean replaceAll) throws Exception {
        if (!isUnlocked(ctx)) throw new IllegalStateException("Vault is locked");
        int count = 0;
        if (replaceAll) {
            activeEntries.clear();
            for (VaultEntry e : incoming) {
                if (e == null) continue;
                VaultEntry copy = e.copy();
                if (copy.id == null || copy.id.isEmpty()) copy.id = java.util.UUID.randomUUID().toString();
                activeEntries.add(copy);
                count++;
            }
        } else {
            for (VaultEntry inc : incoming) {
                if (inc == null) continue;
                boolean exists = false;
                for (int i = 0; i < activeEntries.size(); i++) {
                    VaultEntry cur = activeEntries.get(i);
                    if (cur.id.equals(inc.id)) {
                        exists = true;
                        if (inc.updatedAt > cur.updatedAt) {
                            activeEntries.set(i, inc.copy());
                            count++;
                        }
                        break;
                    }
                    if (cur.isCard() && inc.isCard()) {
                        String cn1 = VaultEntry.digitsOnly(cur.cardNumber);
                        String cn2 = VaultEntry.digitsOnly(inc.cardNumber);
                        if (!cn1.isEmpty() && cn1.equals(cn2)
                                && cur.cardHolder.equalsIgnoreCase(inc.cardHolder)) {
                            exists = true;
                            break;
                        }
                    } else if (!cur.isCard() && !inc.isCard()
                            && cur.title.equalsIgnoreCase(inc.title)
                            && cur.username.equalsIgnoreCase(inc.username)
                            && cur.password.equals(inc.password)) {
                        exists = true;
                        break;
                    }
                }
                if (!exists) {
                    VaultEntry copy = inc.copy();
                    if (copy.id == null || copy.id.isEmpty()) copy.id = java.util.UUID.randomUUID().toString();
                    activeEntries.add(copy);
                    count++;
                }
            }
        }
        sortEntries();
        persist(ctx);
        touch();
        return count;
    }

    public static synchronized byte[] getActiveKeyBytesCopy(Context ctx) {
        if (!isUnlocked(ctx) || activeKey == null) return null;
        byte[] raw = activeKey.getEncoded();
        return raw == null ? null : java.util.Arrays.copyOf(raw, raw.length);
    }

    public static synchronized void changeMasterPassword(Context ctx, char[] newPass) throws Exception {
        if (!isUnlocked(ctx)) throw new IllegalStateException("Vault is locked");
        byte[] newSalt = CryptoStore.newSalt();
        SecretKey newKey = CryptoStore.deriveKey(newPass, newSalt, CryptoStore.DEFAULT_ITERATIONS);
        CryptoStore.saveVault(ctx, newKey, newSalt, CryptoStore.DEFAULT_ITERATIONS, activeEntries);
        if (activeSalt != null) Arrays.fill(activeSalt, (byte) 0);
        activeKey = newKey;
        activeSalt = newSalt;
        activeIterations = CryptoStore.DEFAULT_ITERATIONS;
        activeFormatVersion = CryptoStore.FORMAT_VERSION;
        // Key rotated — invalidate old biometric and quick-lock wrapped keys
        BiometricStore.disable(ctx);
        LockMethodStore.clearAll(ctx);
        touch();
    }

    public static synchronized List<VaultEntry> findMatches(Context ctx, String pkg, String domain) {
        if (!isUnlocked(ctx)) return new ArrayList<>();
        List<Scored> scored = new ArrayList<>();
        for (VaultEntry e : activeEntries) {
            int s = e.matchAutofillScore(pkg, domain);
            if (s > 0) scored.add(new Scored(e.copy(), s));
        }
        Collections.sort(scored, (a, b) -> {
            int cmp = Integer.compare(b.score, a.score);
            if (cmp != 0) return cmp;
            return a.entry.title.compareToIgnoreCase(b.entry.title);
        });
        List<VaultEntry> out = new ArrayList<>(scored.size());
        for (Scored sc : scored) out.add(sc.entry);
        return out;
    }

    private static final class Scored {
        final VaultEntry entry;
        final int score;
        Scored(VaultEntry e, int s) { entry = e; score = s; }
    }

    private static void persist(Context ctx) throws Exception {
        CryptoStore.saveVault(ctx, activeKey, activeSalt, activeIterations, activeEntries);
        activeFormatVersion = CryptoStore.FORMAT_VERSION;
    }

    private static void sortEntries() {
        Collections.sort(activeEntries, (a, b) -> {
            if (a.favorite != b.favorite) return a.favorite ? -1 : 1;
            String ta = a.title == null ? "" : a.title.toLowerCase(Locale.ROOT);
            String tb = b.title == null ? "" : b.title.toLowerCase(Locale.ROOT);
            return ta.compareTo(tb);
        });
    }

    public static synchronized void setPendingSave(PendingSave s) {
        pendingSave = s;
    }

    /** Stores pending autofill save in memory + hardware-encrypted prefs (5-min TTL) to survive process death. */
    public static synchronized void setPendingSave(Context ctx, PendingSave s) {
        pendingSave = s;
        if (ctx == null) return;
        SharedPreferences pp = ctx.getSharedPreferences(PENDING_PREFS, Context.MODE_PRIVATE);
        if (s == null) {
            pp.edit().clear().apply();
            return;
        }
        byte[] pt = null;
        try {
            JSONObject jo = new JSONObject();
            jo.put("t", s.title == null ? "" : s.title);
            jo.put("u", s.username == null ? "" : s.username);
            jo.put("p", s.password == null ? "" : s.password);
            jo.put("url", s.url == null ? "" : s.url);
            jo.put("pkg", s.packageName == null ? "" : s.packageName);
            jo.put("ts", s.createdAt);
            pt = jo.toString().getBytes(StandardCharsets.UTF_8);
            SecretKey key = getOrCreatePendingKey();
            Cipher c = Cipher.getInstance("AES/GCM/NoPadding");
            c.init(Cipher.ENCRYPT_MODE, key);
            byte[] iv = c.getIV();
            byte[] ct = c.doFinal(pt);
            pp.edit()
                    .putString(PENDING_CT, Base64.encodeToString(ct, Base64.NO_WRAP))
                    .putString(PENDING_IV, Base64.encodeToString(iv, Base64.NO_WRAP))
                    .apply();
        } catch (Throwable ignored) {
            pp.edit().clear().apply();
        } finally {
            if (pt != null) Arrays.fill(pt, (byte) 0);
        }
    }

    public static synchronized PendingSave consumePendingSave() {
        PendingSave s = pendingSave;
        pendingSave = null;
        if (s != null && System.currentTimeMillis() - s.createdAt > PENDING_TTL_MS) {
            return null;
        }
        return s;
    }

    public static synchronized PendingSave consumePendingSave(Context ctx) {
        PendingSave s = pendingSave;
        pendingSave = null;
        if (ctx != null) {
            SharedPreferences pp = ctx.getSharedPreferences(PENDING_PREFS, Context.MODE_PRIVATE);
            String ctB64 = pp.getString(PENDING_CT, null);
            String ivB64 = pp.getString(PENDING_IV, null);
            pp.edit().clear().apply();
            if (s == null && ctB64 != null && ivB64 != null) {
                byte[] pt = null;
                try {
                    SecretKey key = getPendingKey();
                    if (key != null) {
                        Cipher c = Cipher.getInstance("AES/GCM/NoPadding");
                        c.init(Cipher.DECRYPT_MODE, key,
                                new GCMParameterSpec(128, Base64.decode(ivB64, Base64.NO_WRAP)));
                        pt = c.doFinal(Base64.decode(ctB64, Base64.NO_WRAP));
                        JSONObject jo = new JSONObject(new String(pt, StandardCharsets.UTF_8));
                        s = new PendingSave(
                                jo.optString("t", ""),
                                jo.optString("u", ""),
                                jo.optString("p", ""),
                                jo.optString("url", ""),
                                jo.optString("pkg", ""),
                                jo.optLong("ts", 0L));
                    }
                } catch (Throwable ignored) {
                    s = null;
                } finally {
                    if (pt != null) Arrays.fill(pt, (byte) 0);
                }
            }
        }
        if (s != null && System.currentTimeMillis() - s.createdAt > PENDING_TTL_MS) {
            return null;
        }
        return s;
    }

    public static synchronized PendingSave peekPendingSave() {
        if (pendingSave != null && System.currentTimeMillis() - pendingSave.createdAt > PENDING_TTL_MS) {
            pendingSave = null;
        }
        return pendingSave;
    }

    private static SecretKey getPendingKey() throws Exception {
        KeyStore ks = KeyStore.getInstance("AndroidKeyStore");
        ks.load(null);
        return (SecretKey) ks.getKey(PENDING_KEY_ALIAS, null);
    }

    private static SecretKey getOrCreatePendingKey() throws Exception {
        SecretKey existing = getPendingKey();
        if (existing != null) return existing;
        KeyGenerator kg = KeyGenerator.getInstance(KeyProperties.KEY_ALGORITHM_AES, "AndroidKeyStore");
        kg.init(new KeyGenParameterSpec.Builder(
                PENDING_KEY_ALIAS,
                KeyProperties.PURPOSE_ENCRYPT | KeyProperties.PURPOSE_DECRYPT)
                .setKeySize(256)
                .setBlockModes(KeyProperties.BLOCK_MODE_GCM)
                .setEncryptionPaddings(KeyProperties.ENCRYPTION_PADDING_NONE)
                .build());
        return kg.generateKey();
    }

    // --- Non-sensitive Preferences ---
    private static SharedPreferences prefs(Context ctx) {
        return ctx.getSharedPreferences(PREFS, Context.MODE_PRIVATE);
    }

    /** 0 means lock immediately when app goes to background. Default: 5 minutes. */
    public static int getLockMinutes(Context ctx) {
        return prefs(ctx).getInt(KEY_LOCK_MINUTES, 5);
    }

    public static void setLockMinutes(Context ctx, int mins) {
        prefs(ctx).edit().putInt(KEY_LOCK_MINUTES, mins).apply();
    }

    public static boolean isSecureFlagEnabled(Context ctx) {
        return prefs(ctx).getBoolean(KEY_SECURE_FLAG, true);
    }

    public static void setSecureFlagEnabled(Context ctx, boolean enabled) {
        prefs(ctx).edit().putBoolean(KEY_SECURE_FLAG, enabled).apply();
    }

    public static boolean isAutoClearClipboardEnabled(Context ctx) {
        return prefs(ctx).getBoolean(KEY_CLEAR_CLIP, true);
    }

    public static void setAutoClearClipboardEnabled(Context ctx, boolean enabled) {
        prefs(ctx).edit().putBoolean(KEY_CLEAR_CLIP, enabled).apply();
    }

    public static boolean isLockOnScreenOffEnabled(Context ctx) {
        return prefs(ctx).getBoolean(KEY_LOCK_SCREEN_OFF, true);
    }

    public static void setLockOnScreenOffEnabled(Context ctx, boolean enabled) {
        prefs(ctx).edit().putBoolean(KEY_LOCK_SCREEN_OFF, enabled).apply();
    }

    public static long getLastBackupAt(Context ctx) {
        return prefs(ctx).getLong(KEY_LAST_BACKUP, 0L);
    }

    public static void markBackupNow(Context ctx) {
        prefs(ctx).edit().putLong(KEY_LAST_BACKUP, System.currentTimeMillis()).apply();
    }
}
