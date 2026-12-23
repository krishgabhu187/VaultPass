package com.vaultpass.app;

import java.security.SecureRandom;
import java.util.ArrayList;
import java.util.List;

public final class PasswordGen {
    private static final String UPPER = "ABCDEFGHIJKLMNOPQRSTUVWXYZ";
    private static final String LOWER = "abcdefghijklmnopqrstuvwxyz";
    private static final String DIGITS = "0123456789";
    private static final String SYMBOLS = "!@#$%^&*()-_=+[]{}:;,.?/";
    private static final String AMBIGUOUS = "0O1lI";
    private static final SecureRandom RNG = new SecureRandom();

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

    public static double estimateEntropyBits(String pw) {
        if (pw == null || pw.isEmpty()) return 0;
        boolean u = false, l = false, d = false, sym = false;
        for (int i = 0; i < pw.length(); i++) {
            char c = pw.charAt(i);
            if (c >= 'A' && c <= 'Z') u = true;
            else if (c >= 'a' && c <= 'z') l = true;
            else if (c >= '0' && c <= '9') d = true;
            else sym = true;
        }
        int pool = (u ? 26 : 0) + (l ? 26 : 0) + (d ? 10 : 0) + (sym ? 32 : 0);
        if (pool == 0) pool = 10;
        return pw.length() * (Math.log(pool) / Math.log(2));
    }

    public static String strengthLabel(double bits) {
        if (bits < 40) return "Weak";
        if (bits < 60) return "Fair";
        if (bits < 80) return "Strong";
        return "Very Strong";
    }

    public static int strengthColor(double bits) {
        if (bits < 40) return 0xFFF87171;
        if (bits < 60) return 0xFFFBBF24;
        if (bits < 80) return 0xFF38BDF8;
        return 0xFF34D399;
    }
}
