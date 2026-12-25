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
    public static final String TYPE_LOGIN = "login";
    public static final String TYPE_CARD = "card";
    public static final String CARD_CREDIT = "credit";
    public static final String CARD_DEBIT = "debit";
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
    public String itemType;
    public String title;
    public String category;
    public String username;
    public String password;
    public String url;
    public String packageName;
    public String notes;
    public String totpSecret;
    public String cardKind;
    public String cardHolder;
    public String cardNumber;
    public String cardExpiry;
    public String cardCvv;
    public int cardColorIndex;
    public List<HistoryItem> passwordHistory;
    public boolean favorite;
    public long updatedAt;

    public VaultEntry() {
        this.id = UUID.randomUUID().toString();
        this.itemType = TYPE_LOGIN;
        this.title = "";
        this.category = CAT_LOGIN;
        this.username = "";
        this.password = "";
        this.url = "";
        this.packageName = "";
        this.notes = "";
        this.totpSecret = "";
        this.cardKind = CARD_CREDIT;
        this.cardHolder = "";
        this.cardNumber = "";
        this.cardExpiry = "";
        this.cardCvv = "";
        this.cardColorIndex = 0;
        this.passwordHistory = new ArrayList<>();
        this.favorite = false;
        this.updatedAt = System.currentTimeMillis();
    }

    public VaultEntry copy() {
        VaultEntry c = new VaultEntry();
        c.id = id;
        c.itemType = itemType;
        c.title = title;
        c.category = category;
        c.username = username;
        c.password = password;
        c.url = url;
        c.packageName = packageName;
        c.notes = notes;
        c.totpSecret = totpSecret;
        c.cardKind = cardKind;
        c.cardHolder = cardHolder;
        c.cardNumber = cardNumber;
        c.cardExpiry = cardExpiry;
        c.cardCvv = cardCvv;
        c.cardColorIndex = cardColorIndex;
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
        o.put("itemType", isCard() ? TYPE_CARD : TYPE_LOGIN);
        o.put("title", safe(title));
        o.put("category", safe(category).isEmpty() ? CAT_LOGIN : category);
        o.put("username", safe(username));
        o.put("password", safe(password));
        o.put("url", safe(url));
        o.put("packageName", safe(packageName));
        o.put("notes", safe(notes));
        o.put("totpSecret", safe(totpSecret));
        if (isCard()) {
            o.put("cardKind", CARD_DEBIT.equalsIgnoreCase(cardKind) ? CARD_DEBIT : CARD_CREDIT);
            o.put("cardHolder", safe(cardHolder));
            o.put("cardNumber", digitsOnly(cardNumber));
            o.put("cardExpiry", safe(cardExpiry));
            o.put("cardCvv", digitsOnly(cardCvv));
            o.put("cardColorIndex", cardColorIndex);
        }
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
        String it = o.optString("itemType", TYPE_LOGIN);
        e.itemType = TYPE_CARD.equalsIgnoreCase(it) ? TYPE_CARD : TYPE_LOGIN;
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
        e.cardKind = CARD_DEBIT.equalsIgnoreCase(o.optString("cardKind", CARD_CREDIT)) ? CARD_DEBIT : CARD_CREDIT;
        e.cardHolder = o.optString("cardHolder", "");
        e.cardNumber = digitsOnly(o.optString("cardNumber", ""));
        e.cardExpiry = o.optString("cardExpiry", "");
        e.cardCvv = digitsOnly(o.optString("cardCvv", ""));
        e.cardColorIndex = Math.max(0, Math.min(CardVisualView.PALETTES.length - 1, o.optInt("cardColorIndex", 1)));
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

    public boolean isCard() {
        return TYPE_CARD.equalsIgnoreCase(itemType);
    }

    public boolean isDebitCard() {
        return isCard() && CARD_DEBIT.equalsIgnoreCase(cardKind);
    }

    public static String digitsOnly(String raw) {
        if (raw == null || raw.isEmpty()) return "";
        StringBuilder sb = new StringBuilder(raw.length());
        for (int i = 0; i < raw.length(); i++) {
            char c = raw.charAt(i);
            if (c >= '0' && c <= '9') sb.append(c);
        }
        return sb.toString();
    }

    public static String detectCardBrand(String number) {
        String d = digitsOnly(number);
        if (d.isEmpty()) return "CARD";
        if (d.startsWith("4")) return "VISA";
        if (d.startsWith("34") || d.startsWith("37")) return "AMEX";
        if (d.length() >= 2) {
            int p2 = 0;
            try { p2 = Integer.parseInt(d.substring(0, 2)); } catch (NumberFormatException ignored) {}
            if (p2 >= 51 && p2 <= 55) return "MASTERCARD";
        }
        if (d.length() >= 4) {
            int p4 = 0;
            try { p4 = Integer.parseInt(d.substring(0, 4)); } catch (NumberFormatException ignored) {}
            if (p4 >= 2221 && p4 <= 2720) return "MASTERCARD";
        }
        // Discover: 6011, 644-649, and 65xxxx (excluding RuPay 6521/6522)
        if (d.startsWith("6011")) return "DISCOVER";
        if (d.length() >= 3) {
            int p3 = 0;
            try { p3 = Integer.parseInt(d.substring(0, 3)); } catch (NumberFormatException ignored) {}
            if (p3 >= 644 && p3 <= 649) return "DISCOVER";
        }
        if (d.startsWith("65") && !d.startsWith("6521") && !d.startsWith("6522")) return "DISCOVER";
        if (d.startsWith("60") || d.startsWith("6521") || d.startsWith("6522")
                || d.startsWith("81") || d.startsWith("82") || d.startsWith("508")) {
            return "RUPAY";
        }
        if (d.startsWith("64") || d.startsWith("65")) return "DISCOVER";
        return "CARD";
    }

    public String cardBrand() {
        return detectCardBrand(cardNumber);
    }

    public String cardLast4() {
        String d = digitsOnly(cardNumber);
        if (d.length() <= 4) return d;
        return d.substring(d.length() - 4);
    }

    public static String formatCardNumber(String raw) {
        String d = digitsOnly(raw);
        if (d.length() > 19) d = d.substring(0, 19);
        if (d.isEmpty()) return "";
        String brand = detectCardBrand(d);
        StringBuilder sb = new StringBuilder(d.length() + 5);
        if ("AMEX".equals(brand)) {
            for (int i = 0; i < d.length(); i++) {
                if (i == 4 || i == 10) sb.append(' ');
                sb.append(d.charAt(i));
            }
        } else {
            for (int i = 0; i < d.length(); i++) {
                if (i > 0 && i % 4 == 0) sb.append(' ');
                sb.append(d.charAt(i));
            }
        }
        return sb.toString();
    }

    public String maskedCardNumber() {
        String d = digitsOnly(cardNumber);
        String last4 = cardLast4();
        if (d.isEmpty()) return "•••• •••• •••• ••••";
        if ("AMEX".equals(cardBrand())) {
            return "•••• •••••• •" + (last4.length() == 4 ? last4 : "••••");
        }
        return "•••• •••• •••• " + last4;
    }

    public static boolean isValidExpiry(String mmYY) {
        if (mmYY == null) return false;
        return mmYY.trim().matches("^(0[1-9]|1[0-2])/\\d{2}$");
    }

    public static String formatExpiryInput(String raw) {
        String d = digitsOnly(raw);
        if (d.length() > 4) d = d.substring(0, 4);
        if (d.length() <= 2) return d;
        return d.substring(0, 2) + "/" + d.substring(2);
    }

    public static boolean isValidCardLength(String raw) {
        String d = digitsOnly(raw);
        if (d.length() < 12 || d.length() > 19) return false;
        String brand = detectCardBrand(d);
        if ("AMEX".equals(brand)) return d.length() == 15;
        if ("VISA".equals(brand)) return d.length() == 13 || d.length() == 16 || d.length() == 19;
        if ("MASTERCARD".equals(brand)) return d.length() == 16;
        if ("DISCOVER".equals(brand)) return d.length() == 16 || d.length() == 19;
        return d.length() >= 12 && d.length() <= 19;
    }

    public static int expectedCvvLength(String brand) {
        return "AMEX".equals(brand) ? 4 : 3;
    }

    public static boolean isExpiryInPast(String mmYY) {
        if (!isValidExpiry(mmYY)) return false;
        String[] parts = mmYY.trim().split("/");
        int mm = Integer.parseInt(parts[0]);
        int yy = 2000 + Integer.parseInt(parts[1]);
        java.util.Calendar cal = java.util.Calendar.getInstance();
        int curY = cal.get(java.util.Calendar.YEAR);
        int curM = cal.get(java.util.Calendar.MONTH) + 1;
        return yy < curY || (yy == curY && mm < curM);
    }

    public boolean isCardExpired() {
        return isCard() && isExpiryInPast(cardExpiry);
    }

    /** Returns true when card is NOT yet expired but expires within the next 60 days. */
    public boolean isCardExpiringSoon() {
        if (!isCard() || !isValidExpiry(cardExpiry) || isExpiryInPast(cardExpiry)) return false;
        String[] parts = cardExpiry.trim().split("/");
        int mm = Integer.parseInt(parts[0]);
        int yy = 2000 + Integer.parseInt(parts[1]);
        java.util.Calendar exp = java.util.Calendar.getInstance();
        exp.clear();
        exp.set(yy, mm - 1, 1);
        exp.set(java.util.Calendar.DAY_OF_MONTH, exp.getActualMaximum(java.util.Calendar.DAY_OF_MONTH));
        exp.set(java.util.Calendar.HOUR_OF_DAY, 23);
        exp.set(java.util.Calendar.MINUTE, 59);
        long diffMs = exp.getTimeInMillis() - System.currentTimeMillis();
        return diffMs >= 0 && diffMs <= 60L * 24L * 60L * 60L * 1000L;
    }

    public static boolean luhnCheck(String raw) {
        String d = digitsOnly(raw);
        if (d.length() < 12) return false;
        int sum = 0;
        boolean alt = false;
        for (int i = d.length() - 1; i >= 0; i--) {
            int n = d.charAt(i) - '0';
            if (alt) {
                n *= 2;
                if (n > 9) n -= 9;
            }
            sum += n;
            alt = !alt;
        }
        return sum % 10 == 0;
    }

    public boolean hasValidTotp() {
        return !isCard() && totpSecret != null && !totpSecret.trim().isEmpty() && TotpHelper.parse(totpSecret) != null;
    }

    public boolean matchesQuery(String q) {
        if (q == null || q.trim().isEmpty()) return true;
        String needle = q.trim().toLowerCase(Locale.ROOT);
        if (isCard()) {
            String digits = digitsOnly(needle);
            return contains(title, needle)
                    || contains(cardHolder, needle)
                    || contains(cardBrand(), needle)
                    || contains(cardKind, needle)
                    || contains(cardExpiry, needle)
                    || (!digits.isEmpty() && contains(digitsOnly(cardNumber), digits));
        }
        return contains(title, needle)
                || contains(username, needle)
                || contains(url, needle)
                || contains(packageName, needle);
    }

    /** Returns match score (higher = stronger match, 0 = no match) for Autofill requests. */
    public int matchAutofillScore(String reqPackage, String reqDomain) {
        if (isCard()) return 0;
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
            // Never let a login linked to a browser package leak across unrelated websites
            if (!isBrowserPackage(cleanPkg) || cleanDomain.isEmpty()) {
                score = Math.max(score, 95);
            }
        }
        // Smart Google ecosystem matching (Google / Gmail / YouTube / Drive / Play Services / Chrome)
        if (score == 0) {
            boolean reqIsGoogle = isGoogleTarget(cleanDomain, cleanPkg);
            boolean entryIsGoogle = isGoogleTitle(titleLower) || isGoogleTarget(entryHost, entryPkg);
            if (reqIsGoogle && entryIsGoogle) {
                score = 80;
            }
        }
        // Exact registrable domain label fallback only (no prefix match, no package substring match!)
        if (score == 0 && !titleLower.isEmpty() && !cleanDomain.isEmpty()) {
            String compact = titleLower.replaceAll("[^a-z0-9]", "");
            String regLabel = registrableLabel(cleanDomain);
            if (compact.length() >= 3 && !isGenericToken(compact) && !isGoogleKeyword(compact)
                    && compact.equals(regLabel)) {
                score = 55;
            } else {
                String[] tokens = titleLower.split("[^a-z0-9]+");
                for (String tok : tokens) {
                    if (tok.length() < 3 || isGenericToken(tok) || isGoogleKeyword(tok)) continue;
                    if (tok.equals(regLabel)) {
                        score = 48;
                        break;
                    }
                }
            }
        }
        return score;
    }

    private static String registrableLabel(String host) {
        String bd = baseDomain(host);
        if (bd.isEmpty() || bd.equals("localhost") || bd.matches("^\\d{1,3}(\\.\\d{1,3}){3}$")) {
            return "";
        }
        int dot = bd.indexOf('.');
        return dot > 0 ? bd.substring(0, dot) : bd;
    }

    private static boolean isGoogleKeyword(String tok) {
        return tok.equals("google") || tok.equals("gmail") || tok.equals("youtube")
                || tok.equals("gdrive") || tok.equals("gpay") || tok.equals("playstore");
    }

    private static boolean isGenericToken(String tok) {
        switch (tok) {
            case "com": case "org": case "net": case "edu": case "gov": case "www":
            case "app": case "apps": case "web": case "site": case "page": case "info":
            case "mail": case "email": case "pay": case "bank": case "login": case "signin":
            case "sign": case "auth": case "account": case "accounts": case "user": case "admin":
            case "work": case "personal": case "main": case "home": case "official":
            case "password": case "pass": case "pin": case "code": case "vault":
            case "http": case "https": case "test": case "demo": case "dev": case "pro":
            case "the": case "new": case "old": case "free": case "plus": case "live":
                return true;
            default:
                return false;
        }
    }

    private static final java.util.Set<String> GOOGLE_BASE_DOMAINS = new java.util.HashSet<>(
            java.util.Arrays.asList(
                    "google.com", "gmail.com", "youtube.com", "googleapis.com", "gstatic.com",
                    "google.co.in", "google.co.uk", "google.co.jp", "google.co.id", "google.co.kr",
                    "google.co.za", "google.co.nz", "google.co.th", "google.co.il", "google.co.ve",
                    "google.com.au", "google.com.br", "google.com.mx", "google.com.tr", "google.com.ar",
                    "google.com.sg", "google.com.ph", "google.com.my", "google.com.pk", "google.com.bd",
                    "google.com.ng", "google.com.eg", "google.com.sa", "google.com.ua", "google.com.vn",
                    "google.com.tw", "google.com.hk", "google.com.co", "google.com.pe",
                    "google.de", "google.fr", "google.ca", "google.it", "google.es", "google.nl",
                    "google.pl", "google.se", "google.no", "google.dk", "google.fi", "google.be",
                    "google.ch", "google.at", "google.pt", "google.ie", "google.ru", "google.ro",
                    "google.cz", "google.hu", "google.gr", "google.ae", "google.cl", "google.lk",
                    "google.np"
            ));

    private static boolean isGoogleTarget(String host, String pkg) {
        if (host != null && !host.isEmpty()) {
            if (GOOGLE_BASE_DOMAINS.contains(baseDomain(host))) {
                return true;
            }
        }
        if (pkg != null && !pkg.isEmpty()) {
            if (pkg.startsWith("com.google.android.gms")
                    || pkg.equals("com.google.android.gm")
                    || pkg.equals("com.google.android.youtube")
                    || pkg.equals("com.google.android.googlequicksearchbox")
                    || pkg.startsWith("com.google.android.apps.")
                    || pkg.equals("com.android.vending")) {
                return true;
            }
        }
        return false;
    }

    private static boolean isGoogleTitle(String titleLower) {
        if (titleLower == null || titleLower.isEmpty()) return false;
        return titleLower.contains("google")
                || titleLower.contains("gmail")
                || titleLower.contains("youtube")
                || titleLower.contains("gdrive")
                || titleLower.contains("gpay")
                || titleLower.contains("playstore")
                || titleLower.contains("play store");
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
        int at = s.lastIndexOf('@');
        if (at >= 0 && at + 1 < s.length()) s = s.substring(at + 1);
        if (s.startsWith("[")) {
            int close = s.indexOf(']');
            if (close > 1) s = s.substring(1, close);
        } else {
            int colon = s.indexOf(':');
            if (colon >= 0) s = s.substring(0, colon);
        }
        if (s.startsWith("www.")) {
            String rest = s.substring(4);
            if (rest.indexOf('.') > 0) s = rest;
        }
        if (s.startsWith("m.")) {
            String rest = s.substring(2);
            if (rest.indexOf('.') > 0) s = rest;
        }
        return s;
    }

    // Compact Public Suffix List (ccTLDs + private multi-tenant hosting suffixes)
    private static final java.util.Set<String> MULTI_PART_SUFFIXES = new java.util.HashSet<>(
            java.util.Arrays.asList(
                    "co.in", "org.in", "net.in", "gov.in", "ac.in", "edu.in", "nic.in", "gen.in", "firm.in",
                    "co.uk", "org.uk", "ac.uk", "gov.uk", "me.uk", "net.uk",
                    "com.au", "net.au", "org.au", "edu.au", "gov.au",
                    "co.jp", "ne.jp", "or.jp", "ac.jp", "go.jp",
                    "com.br", "net.br", "org.br", "com.mx", "co.nz", "co.za", "co.kr", "co.id",
                    "co.th", "co.il", "co.ve", "com.sg", "com.my", "com.ph", "com.pk", "com.bd",
                    "com.tr", "com.ar", "com.sa", "com.ua", "com.vn", "com.tw", "com.hk", "com.co",
                    "com.pe", "com.ng", "com.eg", "com.cn", "net.cn", "org.cn",
                    // Private multi-tenant public suffixes (keep a.github.io != b.github.io!)
                    "github.io", "gitlab.io", "netlify.app", "vercel.app", "pages.dev",
                    "web.app", "firebaseapp.com", "appspot.com", "herokuapp.com",
                    "blogspot.com", "wordpress.com", "tumblr.com", "cloudfront.net",
                    "azurewebsites.net", "s3.amazonaws.com", "workers.dev", "fly.dev", "onrender.com",
                    "notion.site", "glitch.me", "repl.co", "replit.app", "myshopify.com"
            ));

    private static final java.util.Set<String> BROWSER_PACKAGES = new java.util.HashSet<>(
            java.util.Arrays.asList(
                    "com.android.chrome", "com.chrome.beta", "com.chrome.dev", "com.chrome.canary",
                    "org.chromium.chrome", "com.brave.browser", "com.microsoft.emmx",
                    "org.mozilla.firefox", "org.mozilla.firefox_beta", "org.mozilla.fenix",
                    "com.sec.android.app.sbrowser", "com.opera.browser", "com.opera.mini.native",
                    "com.duckduckgo.mobile.android", "com.vivaldi.browser", "com.kiwibrowser.browser"
            ));

    public static String baseDomain(String host) {
        String h = normalizeHost(host);
        if (h.isEmpty()) return "";
        if (h.equals("localhost") || h.matches("^\\d{1,3}(\\.\\d{1,3}){3}$") || h.contains(":")) {
            return h;
        }
        String[] parts = h.split("\\.");
        if (parts.length <= 2) return h;
        if (parts.length >= 4) {
            String last3 = parts[parts.length - 3] + "." + parts[parts.length - 2] + "." + parts[parts.length - 1];
            if (MULTI_PART_SUFFIXES.contains(last3)) {
                return parts[parts.length - 4] + "." + last3;
            }
        }
        String last2 = parts[parts.length - 2] + "." + parts[parts.length - 1];
        if (MULTI_PART_SUFFIXES.contains(last2) && parts.length >= 3) {
            return parts[parts.length - 3] + "." + last2;
        }
        return last2;
    }

    public boolean isWeakPassword() {
        if (isCard()) return false;
        return PasswordGen.estimateEntropyBits(password) < 50.0;
    }

    public static boolean isBrowserPackage(String pkg) {
        if (pkg == null) return false;
        return BROWSER_PACKAGES.contains(pkg.trim().toLowerCase(Locale.ROOT));
    }

    public String displayTitle() {
        String t = safe(title).trim();
        if (!t.isEmpty()) return t;
        if (isCard()) {
            String brand = cardBrand();
            String l4 = cardLast4();
            return l4.isEmpty() ? brand : (brand + " ••" + l4);
        }
        return "Login";
    }

    public String displaySubtitle() {
        if (isCard()) {
            String brand = cardBrand();
            String l4 = cardLast4();
            if (!l4.isEmpty()) return brand + " · •••• " + l4;
            if (!safe(cardHolder).isEmpty()) return cardHolder;
            return CARD_DEBIT.equalsIgnoreCase(cardKind) ? "Debit Card" : "Credit Card";
        }
        if (!safe(username).isEmpty()) return username;
        if (!safe(url).isEmpty()) return normalizeHost(url);
        if (!safe(packageName).isEmpty()) return packageName;
        return "";
    }

    public String avatarLetter() {
        String t = safe(title).trim();
        if (t.isEmpty()) return "V";
        return t.substring(0, t.offsetByCodePoints(0, 1)).toUpperCase(Locale.ROOT);
    }

    private static boolean contains(String haystack, String needle) {
        return haystack != null && haystack.toLowerCase(Locale.ROOT).contains(needle);
    }

    private static String safe(String s) {
        return s == null ? "" : s;
    }
}
