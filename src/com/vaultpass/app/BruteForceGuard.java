package com.vaultpass.app;

import android.content.Context;
import android.content.SharedPreferences;

/**
 * Persistent escalating rate-limiter for Master Password unlock attempts.
 * Never deletes user vault data — enforces increasing cooldowns to slow local brute-force attacks.
 */
public final class BruteForceGuard {
    private static final String PREFS = "vaultpass_bruteforce";
    private static final String KEY_FAILS = "master_fails";
    private static final String KEY_LOCK_UNTIL = "lock_until_ms";

    private BruteForceGuard() {}

    private static SharedPreferences prefs(Context ctx) {
        return ctx.getSharedPreferences(PREFS, Context.MODE_PRIVATE);
    }

    public static long remainingCooldownMs(Context ctx) {
        long until = prefs(ctx).getLong(KEY_LOCK_UNTIL, 0L);
        long rem = until - System.currentTimeMillis();
        // Guard against backward system clock jumps causing permanent lockout
        if (rem > 60_000L) {
            prefs(ctx).edit().putLong(KEY_LOCK_UNTIL, 0L).commit();
            return 0L;
        }
        return rem > 0L ? rem : 0L;
    }

    public static int remainingCooldownSeconds(Context ctx) {
        long rem = remainingCooldownMs(ctx);
        return rem <= 0L ? 0 : (int) Math.ceil(rem / 1000.0);
    }

    public static int getFailures(Context ctx) {
        return prefs(ctx).getInt(KEY_FAILS, 0);
    }

    public static void recordSuccess(Context ctx) {
        prefs(ctx).edit().putInt(KEY_FAILS, 0).putLong(KEY_LOCK_UNTIL, 0L).commit();
    }

    /** Records a failed Master Password attempt and returns the new cooldown duration in seconds. */
    public static int recordFailure(Context ctx) {
        SharedPreferences p = prefs(ctx);
        int fails = p.getInt(KEY_FAILS, 0) + 1;
        long cooldownMs;
        if (fails <= 3) cooldownMs = 0L;
        else if (fails == 4) cooldownMs = 5_000L;
        else if (fails == 5) cooldownMs = 15_000L;
        else if (fails == 6) cooldownMs = 30_000L;
        else cooldownMs = 60_000L;
        long until = cooldownMs > 0L ? (System.currentTimeMillis() + cooldownMs) : 0L;
        p.edit().putInt(KEY_FAILS, fails).putLong(KEY_LOCK_UNTIL, until).commit();
        return (int) (cooldownMs / 1000L);
    }
}
