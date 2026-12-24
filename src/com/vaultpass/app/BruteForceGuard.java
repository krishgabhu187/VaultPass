package com.vaultpass.app;

import android.content.Context;
import android.content.SharedPreferences;
import android.os.SystemClock;
import android.provider.Settings;

/**
 * Persistent escalating rate-limiter for Master Password unlock attempts.
 * Uses monotonic elapsedRealtime() + boot count so forward wall-clock jumps cannot bypass cooldown.
 * Never deletes user vault data — enforces increasing cooldowns to slow local brute-force attacks.
 */
public final class BruteForceGuard {
    private static final String PREFS = "vaultpass_bruteforce";
    private static final String KEY_FAILS = "master_fails";
    private static final String KEY_LOCK_UNTIL_ELAPSED = "lock_until_elapsed";
    private static final String KEY_BOOT_COUNT = "lock_boot_count";
    private static final String KEY_LOCK_UNTIL_WALL = "lock_until_ms";
    private static final long MAX_COOLDOWN_MS = 60_000L;

    private BruteForceGuard() {}

    private static SharedPreferences prefs(Context ctx) {
        return ctx.getSharedPreferences(PREFS, Context.MODE_PRIVATE);
    }

    private static int currentBootCount(Context ctx) {
        try {
            return Settings.Global.getInt(ctx.getContentResolver(), Settings.Global.BOOT_COUNT, -1);
        } catch (Throwable t) {
            return -1;
        }
    }

    public static long remainingCooldownMs(Context ctx) {
        SharedPreferences p = prefs(ctx);
        int curBoot = currentBootCount(ctx);
        int savedBoot = p.getInt(KEY_BOOT_COUNT, -2);
        long untilElapsed = p.getLong(KEY_LOCK_UNTIL_ELAPSED, 0L);

        if (untilElapsed > 0L && curBoot >= 0 && curBoot == savedBoot) {
            long rem = untilElapsed - SystemClock.elapsedRealtime();
            if (rem > MAX_COOLDOWN_MS) {
                p.edit().putLong(KEY_LOCK_UNTIL_ELAPSED, 0L).commit();
                return 0L;
            }
            return rem > 0L ? rem : 0L;
        }

        // After reboot or when BOOT_COUNT is unavailable, fall back safely to capped wall time
        long until = p.getLong(KEY_LOCK_UNTIL_WALL, 0L);
        long rem = until - System.currentTimeMillis();
        if (rem > MAX_COOLDOWN_MS) {
            p.edit().putLong(KEY_LOCK_UNTIL_WALL, 0L).commit();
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
        prefs(ctx).edit()
                .putInt(KEY_FAILS, 0)
                .putLong(KEY_LOCK_UNTIL_ELAPSED, 0L)
                .putLong(KEY_LOCK_UNTIL_WALL, 0L)
                .commit();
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
        else cooldownMs = MAX_COOLDOWN_MS;
        long untilElapsed = cooldownMs > 0L ? (SystemClock.elapsedRealtime() + cooldownMs) : 0L;
        long untilWall = cooldownMs > 0L ? (System.currentTimeMillis() + cooldownMs) : 0L;
        p.edit()
                .putInt(KEY_FAILS, fails)
                .putInt(KEY_BOOT_COUNT, currentBootCount(ctx))
                .putLong(KEY_LOCK_UNTIL_ELAPSED, untilElapsed)
                .putLong(KEY_LOCK_UNTIL_WALL, untilWall)
                .commit();
        return (int) (cooldownMs / 1000L);
    }
}
