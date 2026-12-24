package com.vaultpass.app;

import java.security.SecureRandom;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.HashSet;
import java.util.List;
import java.util.Locale;
import java.util.Set;

public final class PasswordGen {
    private static final String UPPER = "ABCDEFGHIJKLMNOPQRSTUVWXYZ";
    private static final String LOWER = "abcdefghijklmnopqrstuvwxyz";
    private static final String DIGITS = "0123456789";
    private static final String SYMBOLS = "!@#$%^&*()-_=+[]{}:;,.?/";
    private static final String AMBIGUOUS = "0O1lI";
    private static final SecureRandom RNG = new SecureRandom();
    private static final Set<String> COMMON_WORDS = new HashSet<>(Arrays.asList(
            "password", "passw0rd", "qwerty", "qwerty123", "123456", "1234567", "12345678",
            "123456789", "1234567890", "admin", "admin123", "letmein", "welcome", "iloveyou",
            "monkey", "dragon", "master", "sunshine", "princess", "football", "baseball",
            "shadow", "trustno1", "abc123", "secret", "vaultpass", "india123", "google123",
            "password1", "password123", "pass1234", "changeme", "login123", "test1234"
    ));

    private PasswordGen() {}

    public static String generate(int length, boolean upper, boolean lower, boolean digits, boolean symbols, boolean noAmbiguous) {
        int len = Math.max(8, Math.min(64, length));
        List<String> pools = new ArrayList<>();
        if (upper) pools.add(filter(UPPER, noAmbiguous));
        if (lower) pools.add(filter(LOWER, noAmbiguous));
        if (digits) pools.add(filter(DIGITS, noAmbiguous));
        if (symbols) pools.add(SYMBOLS);
        if (pools.isEmpty()) pools.add(filter(LOWER + DIGITS, noAmbiguous));

        StringBuilder all = new StringBuilder();
        char[] out = new char[len];
        int idx = 0;

        // Guarantee at least one char from each selected pool
        for (String pool : pools) {
            if (!pool.isEmpty() && idx < len) {
                out[idx++] = pool.charAt(RNG.nextInt(pool.length()));
                all.append(pool);
            }
        }
        String combined = all.toString();
        while (idx < len) {
            out[idx++] = combined.charAt(RNG.nextInt(combined.length()));
        }
        // Fisher-Yates shuffle
        for (int i = len - 1; i > 0; i--) {
            int j = RNG.nextInt(i + 1);
            char tmp = out[i];
            out[i] = out[j];
            out[j] = tmp;
        }
        return new String(out);
    }

    private static String filter(String s, boolean noAmbiguous) {
        if (!noAmbiguous) return s;
        StringBuilder sb = new StringBuilder();
        for (int i = 0; i < s.length(); i++) {
            char c = s.charAt(i);
            if (AMBIGUOUS.indexOf(c) < 0) sb.append(c);
        }
        return sb.toString();
    }

    public static boolean isCommonOrWeak(String pw) {
        if (pw == null || pw.length() < 8) return true;
        String lower = pw.toLowerCase(Locale.ROOT);
        String stripped = lower.replaceAll("[^a-z0-9]", "");
        if (COMMON_WORDS.contains(lower) || COMMON_WORDS.contains(stripped)) return true;
        for (String w : new String[]{"password", "qwerty", "letmein", "welcome", "admin", "123456", "654321", "abcdef"}) {
            if (lower.contains(w) && pw.length() <= 14) return true;
        }
        if (hasOnlyRepeatedChars(lower) || isSequentialRun(lower)) return true;
        return estimateEntropyBits(pw) < 42.0;
    }

    private static boolean hasOnlyRepeatedChars(String s) {
        if (s.isEmpty()) return true;
        char first = s.charAt(0);
        for (int i = 1; i < s.length(); i++) {
            if (s.charAt(i) != first) return false;
        }
        return true;
    }

    private static boolean isSequentialRun(String s) {
        if (s.length() < 4) return false;
        int runs = 0;
        for (int i = 1; i < s.length(); i++) {
            int diff = s.charAt(i) - s.charAt(i - 1);
            if (diff == 1 || diff == -1) runs++;
        }
        return runs >= s.length() - 2;
    }

    private static int countSequentialChars(String s) {
        int penalty = 0;
        int streak = 1;
        for (int i = 1; i < s.length(); i++) {
            int diff = s.charAt(i) - s.charAt(i - 1);
            if (diff == 0 || diff == 1 || diff == -1) {
                streak++;
                if (streak >= 3) penalty++;
            } else {
                streak = 1;
            }
        }
        return penalty;
    }

    public static double estimateEntropyBits(String pw) {
        if (pw == null || pw.isEmpty()) return 0;
        boolean u = false, l = false, d = false, sym = false;
        Set<Character> unique = new HashSet<>();
        for (int i = 0; i < pw.length(); i++) {
            char c = pw.charAt(i);
            unique.add(c);
            if (c >= 'A' && c <= 'Z') u = true;
            else if (c >= 'a' && c <= 'z') l = true;
            else if (c >= '0' && c <= '9') d = true;
            else sym = true;
        }
        int pool = (u ? 26 : 0) + (l ? 26 : 0) + (d ? 10 : 0) + (sym ? 32 : 0);
        if (pool == 0) pool = 10;
        double bits = pw.length() * (Math.log(pool) / Math.log(2));
        // Penalize low character variety, sequential/repeated runs, and common dictionary substrings
        double uniqueRatio = (double) unique.size() / pw.length();
        if (uniqueRatio < 0.7) bits *= Math.max(0.35, uniqueRatio);
        String lower = pw.toLowerCase(Locale.ROOT);
        int seqPenalty = countSequentialChars(lower);
        bits -= seqPenalty * 7.0;
        String alphaOnly = lower.replaceAll("[^a-z]", "");
        if (COMMON_WORDS.contains(lower) || COMMON_WORDS.contains(lower.replaceAll("[^a-z0-9]", ""))) {
            bits = Math.min(bits, 16.0);
        } else {
            for (String w : new String[]{"password", "qwerty", "letmein", "welcome", "admin", "iloveyou", "secret", "monkey", "dragon"}) {
                if (lower.contains(w) || alphaOnly.equals(w)) {
                    bits = Math.min(bits, 30.0);
                    break;
                }
            }
        }
        return Math.max(0.0, bits);
    }

    public static String strengthLabel(double bits) {
        if (bits < 40) return "Weak";
        if (bits < 60) return "Fair";
        if (bits < 80) return "Strong";
        return "Very Strong";
    }

    public static String strengthLabel(android.content.Context ctx, double bits) {
        if (bits < 40) return Lang.tr(ctx, "Weak", "कमज़ोर", "નબળો");
        if (bits < 60) return Lang.tr(ctx, "Fair", "सामान्य", "સામાન્ય");
        if (bits < 80) return Lang.tr(ctx, "Strong", "मज़बूत", "મજબૂત");
        return Lang.tr(ctx, "Very Strong", "अति मज़बूत", "ખૂબ મજબૂત");
    }

    public static int strengthColor(double bits) {
        if (bits < 40) return 0xFFF87171;
        if (bits < 60) return 0xFFFBBF24;
        if (bits < 80) return 0xFF38BDF8;
        return 0xFF34D399;
    }
}
