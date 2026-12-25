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
    private static final String KEY_LAST_FAIL_MS = "last_fail_ms";
    private static final String KEY_RECORDED_FAILS = "recorded_fails_since_unlock";
    private static final long MAX_COOLDOWN_MS = 15L * 60_000L; // 15-min exponential cap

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

    public static int getLastRecordedFailures(Context ctx) {
        return prefs(ctx).getInt(KEY_RECORDED_FAILS, 0);
    }

    public static long getLastFailTimestamp(Context ctx) {
        return prefs(ctx).getLong(KEY_LAST_FAIL_MS, 0L);
    }

    public static void clearIntrusionAlert(Context ctx) {
        prefs(ctx).edit().putInt(KEY_RECORDED_FAILS, 0).putLong(KEY_LAST_FAIL_MS, 0L).commit();
    }

    public static void recordSuccess(Context ctx) {
        prefs(ctx).edit()
                .putInt(KEY_FAILS, 0)
                .putLong(KEY_LOCK_UNTIL_ELAPSED, 0L)
                .putLong(KEY_LOCK_UNTIL_WALL, 0L)
                .commit();
    }

    /** Records a failed Master Password attempt with 15-min exponential backoff + intrusion log. */
    public static int recordFailure(Context ctx) {
        SharedPreferences p = prefs(ctx);
        int fails = p.getInt(KEY_FAILS, 0) + 1;
        long cooldownMs;
        if (fails <= 3) cooldownMs = 0L;
        else if (fails == 4) cooldownMs = 10_000L;
        else if (fails == 5) cooldownMs = 30_000L;
        else if (fails == 6) cooldownMs = 60_000L;
        else if (fails == 7) cooldownMs = 5L * 60_000L;
        else cooldownMs = MAX_COOLDOWN_MS;
        long nowWall = System.currentTimeMillis();
        long untilElapsed = cooldownMs > 0L ? (SystemClock.elapsedRealtime() + cooldownMs) : 0L;
        long untilWall = cooldownMs > 0L ? (nowWall + cooldownMs) : 0L;
        p.edit()
                .putInt(KEY_FAILS, fails)
                .putInt(KEY_RECORDED_FAILS, p.getInt(KEY_RECORDED_FAILS, 0) + 1)
                .putLong(KEY_LAST_FAIL_MS, nowWall)
                .putInt(KEY_BOOT_COUNT, currentBootCount(ctx))
                .putLong(KEY_LOCK_UNTIL_ELAPSED, untilElapsed)
                .putLong(KEY_LOCK_UNTIL_WALL, untilWall)
                .commit();
        return (int) (cooldownMs / 1000L);
    }
}
