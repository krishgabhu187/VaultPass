package com.vaultpass.app;

import org.json.JSONArray;
import org.json.JSONException;
import org.json.JSONObject;

import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import java.util.UUID;

public final class VaultEntry {
    public static final String CAT_LOGIN = "Login";
    public static final String CAT_APP = "App";
    public static final String CAT_WEB = "Web";
    public static final String CAT_OTHER = "Other";
    public static final int MAX_HISTORY = 5;

    public static final class HistoryItem {
        public final String password;
        public final long changedAt;
        public HistoryItem(String password, long changedAt) {
            this.password = password;
            this.changedAt = changedAt;
        }
    }

    public String id;
    public String title;
    public String category;
    public String username;
    public String password;
    public String url;
    public String packageName;
    public String notes;
    public String totpSecret;
    public List<HistoryItem> passwordHistory;
    public boolean favorite;
    public long updatedAt;

    public VaultEntry() {
        this.id = UUID.randomUUID().toString();
        this.title = "";
        this.category = CAT_LOGIN;
        this.username = "";
        this.password = "";
        this.url = "";
        this.packageName = "";
        this.notes = "";
        this.totpSecret = "";
        this.passwordHistory = new ArrayList<>();
        this.favorite = false;
        this.updatedAt = System.currentTimeMillis();
    }

    public VaultEntry copy() {
        VaultEntry c = new VaultEntry();
        c.id = id;
        c.title = title;
        c.category = category;
        c.username = username;
        c.password = password;
        c.url = url;
        c.packageName = packageName;
        c.notes = notes;
        c.totpSecret = totpSecret;
        c.passwordHistory = new ArrayList<>();
        if (passwordHistory != null) {
            for (HistoryItem hi : passwordHistory) {
                c.passwordHistory.add(new HistoryItem(hi.password, hi.changedAt));
            }
        }
        c.favorite = favorite;
        c.updatedAt = updatedAt;
        return c;
    }

    public JSONObject toJson() throws JSONException {
        JSONObject o = new JSONObject();
        o.put("id", safe(id));
        o.put("title", safe(title));
        o.put("category", safe(category).isEmpty() ? CAT_LOGIN : category);
        o.put("username", safe(username));
        o.put("password", safe(password));
        o.put("url", safe(url));
        o.put("packageName", safe(packageName));
        o.put("notes", safe(notes));
        o.put("totpSecret", safe(totpSecret));
        o.put("favorite", favorite);
        o.put("updatedAt", updatedAt);
        if (passwordHistory != null && !passwordHistory.isEmpty()) {
            JSONArray hist = new JSONArray();
            int limit = Math.min(passwordHistory.size(), MAX_HISTORY);
            for (int i = 0; i < limit; i++) {
                HistoryItem hi = passwordHistory.get(i);
                JSONObject ho = new JSONObject();
                ho.put("pw", safe(hi.password));
                ho.put("ts", hi.changedAt);
                hist.put(ho);
            }
            o.put("history", hist);
        }
        return o;
    }

    public static VaultEntry fromJson(JSONObject o) {
        VaultEntry e = new VaultEntry();
        e.id = o.optString("id", e.id);
        if (e.id.isEmpty()) e.id = UUID.randomUUID().toString();
        // Also gracefully accept Pocket Vault backup keys ("site", "user", "pw")
        e.title = o.has("title") ? o.optString("title", "") : o.optString("site", "");
        e.category = o.optString("category", CAT_LOGIN);
        if (e.category.isEmpty()) e.category = CAT_LOGIN;
        e.username = o.has("username") ? o.optString("username", "") : o.optString("user", "");
        e.password = o.has("password") ? o.optString("password", "") : o.optString("pw", "");
        e.url = o.optString("url", "");
        e.packageName = o.optString("packageName", "");
        e.notes = o.optString("notes", "");
        e.totpSecret = o.optString("totpSecret", "");
        e.favorite = o.optBoolean("favorite", false);
        e.updatedAt = o.optLong("updatedAt", System.currentTimeMillis());
        JSONArray hist = o.optJSONArray("history");
        if (hist != null) {
            for (int i = 0; i < Math.min(hist.length(), MAX_HISTORY); i++) {
                JSONObject ho = hist.optJSONObject(i);
                if (ho != null) {
                    String hp = ho.optString("pw", "");
                    long ht = ho.optLong("ts", 0L);
                    if (!hp.isEmpty()) e.passwordHistory.add(new HistoryItem(hp, ht));
                }
            }
        }
        return e;
    }

    public boolean hasValidTotp() {
        return totpSecret != null && !totpSecret.trim().isEmpty() && TotpHelper.parse(totpSecret) != null;
    }

    public boolean matchesQuery(String q) {
        if (q == null || q.trim().isEmpty()) return true;
        String needle = q.trim().toLowerCase(Locale.ROOT);
        return contains(title, needle)
                || contains(username, needle)
                || contains(url, needle)
                || contains(packageName, needle)
                || contains(category, needle)
                || contains(notes, needle);
    }

    /** Returns match score (higher = stronger match, 0 = no match) for Autofill requests. */
    public int matchAutofillScore(String reqPackage, String reqDomain) {
        int score = 0;
        String cleanDomain = normalizeHost(reqDomain);
        String entryHost = normalizeHost(url);
        String cleanPkg = reqPackage == null ? "" : reqPackage.trim().toLowerCase(Locale.ROOT);
        String entryPkg = packageName == null ? "" : packageName.trim().toLowerCase(Locale.ROOT);
        String titleLower = title == null ? "" : title.trim().toLowerCase(Locale.ROOT);

        if (!cleanDomain.isEmpty() && !entryHost.isEmpty()) {
            if (cleanDomain.equals(entryHost)) {
                score = Math.max(score, 100);
            } else if (baseDomain(cleanDomain).equals(baseDomain(entryHost)) && !baseDomain(cleanDomain).isEmpty()) {
                score = Math.max(score, 85);
            }
        }
        if (!cleanPkg.isEmpty() && !entryPkg.isEmpty() && cleanPkg.equals(entryPkg)) {
            score = Math.max(score, 95);
        }
        // Fuzzy fallback when user didn't fill URL/package (e.g., title "Instagram")
        if (score == 0 && titleLower.length() >= 3) {
            String compact = titleLower.replaceAll("[^a-z0-9]", "");
            if (compact.length() >= 3) {
                if (!cleanDomain.isEmpty() && cleanDomain.contains(compact)) {
                    score = 50;
                } else if (!cleanPkg.isEmpty() && !isBrowserPackage(cleanPkg) && cleanPkg.contains(compact)) {
                    score = 45;
                }
            }
        }
        return score;
    }

    public static String normalizeHost(String input) {
        if (input == null) return "";
        String s = input.trim().toLowerCase(Locale.ROOT);
        if (s.isEmpty()) return "";
        int scheme = s.indexOf("://");
        if (scheme >= 0) s = s.substring(scheme + 3);
        int slash = s.indexOf('/');
        if (slash >= 0) s = s.substring(0, slash);
        int q = s.indexOf('?');
        if (q >= 0) s = s.substring(0, q);
        int hash = s.indexOf('#');
        if (hash >= 0) s = s.substring(0, hash);
        int colon = s.indexOf(':');
        if (colon >= 0) s = s.substring(0, colon);
        if (s.startsWith("www.")) s = s.substring(4);
        if (s.startsWith("m.")) s = s.substring(2);
        return s;
    }

    public static String baseDomain(String host) {
        String h = normalizeHost(host);
        if (h.isEmpty()) return "";
        // Do not collapse IPv4 addresses or localhost into last two segments
        if (h.equals("localhost") || h.matches("^\\d{1,3}(\\.\\d{1,3}){3}$") || h.contains(":")) {
            return h;
        }
        String[] parts = h.split("\\.");
        if (parts.length <= 2) return h;
        // Handle common 2-part public suffixes like .co.in, .co.uk, .com.au
        String last2 = parts[parts.length - 2] + "." + parts[parts.length - 1];
        if (last2.equals("co.in") || last2.equals("co.uk") || last2.equals("com.au")
                || last2.equals("co.jp") || last2.equals("org.in") || last2.equals("net.in")) {
            if (parts.length >= 3) {
                return parts[parts.length - 3] + "." + last2;
            }
        }
        return last2;
    }

    public boolean isWeakPassword() {
        return PasswordGen.estimateEntropyBits(password) < 50.0;
    }

    public static boolean isBrowserPackage(String pkg) {
        if (pkg == null) return false;
        String p = pkg.toLowerCase(Locale.ROOT);
        return p.contains("chrome") || p.contains("firefox") || p.contains("brave")
                || p.contains("edge") || p.contains("opera") || p.contains("duckduckgo")
                || p.contains("samsung.android.app.sbrowser") || p.contains("vivaldi")
                || p.contains("browser");
    }

    public String displaySubtitle() {
        if (!safe(username).isEmpty()) return username;
        if (!safe(url).isEmpty()) return normalizeHost(url);
        if (!safe(packageName).isEmpty()) return packageName;
        return category;
    }

    public String avatarLetter() {
        String t = safe(title).trim();
        if (t.isEmpty()) return "V";
        return t.substring(0, 1).toUpperCase(Locale.ROOT);
    }

    private static boolean contains(String haystack, String needle) {
        return haystack != null && haystack.toLowerCase(Locale.ROOT).contains(needle);
    }

    private static String safe(String s) {
        return s == null ? "" : s;
    }
}
