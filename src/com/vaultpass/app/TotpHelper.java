package com.vaultpass.app;

import android.net.Uri;

import java.nio.ByteBuffer;
import java.util.Locale;

import javax.crypto.Mac;
import javax.crypto.spec.SecretKeySpec;

/** Offline RFC 6238 TOTP (2FA Authenticator) generator supporting Base32 secrets and otpauth:// URIs. */
public final class TotpHelper {
    private static final String BASE32 = "ABCDEFGHIJKLMNOPQRSTUVWXYZ234567";

    private TotpHelper() {}

    public static final class Spec {
        public final byte[] secret;
        public final String algo;
        public final int digits;
        public final int period;

        public Spec(byte[] secret, String algo, int digits, int period) {
            this.secret = secret;
            this.algo = algo;
            this.digits = digits;
            this.period = period;
        }
    }

    public static String extractRawSecret(String input) {
        if (input == null) return "";
        String s = input.trim();
        if (s.toLowerCase(Locale.ROOT).startsWith("otpauth://")) {
            try {
                Uri uri = Uri.parse(s);
                String sec = uri.getQueryParameter("secret");
                return sec == null ? "" : sec.trim();
            } catch (Throwable t) {
                return "";
            }
        }
        return s;
    }

    public static Spec parse(String input) {
        if (input == null || input.trim().isEmpty()) return null;
        String raw = input.trim();
        String secretStr = raw;
        String algo = "HmacSHA1";
        int digits = 6;
        int period = 30;

        if (raw.toLowerCase(Locale.ROOT).startsWith("otpauth://")) {
            try {
                Uri uri = Uri.parse(raw);
                String s = uri.getQueryParameter("secret");
                if (s == null || s.trim().isEmpty()) return null;
                secretStr = s.trim();
                String a = uri.getQueryParameter("algorithm");
                if (a != null) {
                    String au = a.toUpperCase(Locale.ROOT);
                    if (au.equals("SHA256")) algo = "HmacSHA256";
                    else if (au.equals("SHA512")) algo = "HmacSHA512";
                }
                String d = uri.getQueryParameter("digits");
                if (d != null) {
                    int parsedD = Integer.parseInt(d);
                    if (parsedD == 6 || parsedD == 8) digits = parsedD;
                }
                String p = uri.getQueryParameter("period");
                if (p != null) {
                    int parsedP = Integer.parseInt(p);
                    if (parsedP >= 10 && parsedP <= 120) period = parsedP;
                }
            } catch (Throwable t) {
                return null;
            }
        }

        byte[] key = decodeBase32(secretStr);
        if (key == null || key.length == 0) return null;
        return new Spec(key, algo, digits, period);
    }

    public static String currentCode(String secretOrUri) {
        Spec spec = parse(secretOrUri);
        if (spec == null) return null;
        return generate(spec, System.currentTimeMillis() / 1000L);
    }

    public static int secondsRemaining(String secretOrUri) {
        Spec spec = parse(secretOrUri);
        int period = spec == null ? 30 : spec.period;
        long nowSec = System.currentTimeMillis() / 1000L;
        return (int) (period - (nowSec % period));
    }

    public static int periodSeconds(String secretOrUri) {
        Spec spec = parse(secretOrUri);
        return spec == null ? 30 : spec.period;
    }

    public static String generate(Spec spec, long epochSeconds) {
        try {
            long counter = epochSeconds / spec.period;
            byte[] data = ByteBuffer.allocate(8).putLong(counter).array();
            Mac mac = Mac.getInstance(spec.algo);
            mac.init(new SecretKeySpec(spec.secret, spec.algo));
            byte[] hash = mac.doFinal(data);
            int offset = hash[hash.length - 1] & 0x0F;
            int binary = ((hash[offset] & 0x7F) << 24)
                    | ((hash[offset + 1] & 0xFF) << 16)
                    | ((hash[offset + 2] & 0xFF) << 8)
                    | (hash[offset + 3] & 0xFF);
            int mod = spec.digits == 8 ? 100_000_000 : 1_000_000;
            int otp = binary % mod;
            String fmt = String.format(Locale.US, spec.digits == 8 ? "%08d" : "%06d", otp);
            return fmt;
        } catch (Throwable t) {
            return null;
        }
    }

    public static String formatSpaced(String code) {
        if (code == null) return "";
        if (code.length() == 6) return code.substring(0, 3) + " " + code.substring(3);
        if (code.length() == 8) return code.substring(0, 4) + " " + code.substring(4);
        return code;
    }

    public static byte[] decodeBase32(String input) {
        if (input == null) return null;
        String clean = input.replaceAll("[\\s\\-=]", "").toUpperCase(Locale.ROOT);
        if (clean.isEmpty()) return null;
        int outLen = (clean.length() * 5) / 8;
        byte[] out = new byte[outLen];
        int buffer = 0, bitsLeft = 0, idx = 0;
        for (int i = 0; i < clean.length(); i++) {
            int val = BASE32.indexOf(clean.charAt(i));
            if (val < 0) return null;
            buffer = (buffer << 5) | val;
            bitsLeft += 5;
            if (bitsLeft >= 8 && idx < outLen) {
                bitsLeft -= 8;
                out[idx++] = (byte) ((buffer >> bitsLeft) & 0xFF);
            }
        }
        return out;
    }
}
