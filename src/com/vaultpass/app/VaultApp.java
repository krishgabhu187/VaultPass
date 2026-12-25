package com.vaultpass.app;

import android.app.Activity;
import android.app.Application;
import android.content.BroadcastReceiver;
import android.content.Context;
import android.content.Intent;
import android.content.IntentFilter;
import android.os.Build;
import android.os.Bundle;

/**
 * Tracks foreground Activity count so "Lock immediately on background" only locks when
 * the user actually leaves VaultPass (not when opening EditEntryActivity or a file picker).
 * Also listens for ACTION_SCREEN_OFF to immediately zero/lock in-memory vault keys.
 */
public class VaultApp extends Application {
    private static int startedCount = 0;
    private static volatile boolean suppressNextBackgroundLock = false;
    private BroadcastReceiver screenOffReceiver;

    public static boolean isInForeground() {
        return startedCount > 0;
    }

    public static void suppressNextBackgroundLock() {
        suppressNextBackgroundLock = true;
    }

    public static void clearSuppressedLock() {
        suppressNextBackgroundLock = false;
    }

    @Override
    public void onCreate() {
        super.onCreate();
        screenOffReceiver = new BroadcastReceiver() {
            @Override public void onReceive(Context context, Intent intent) {
                if (intent != null && Intent.ACTION_SCREEN_OFF.equals(intent.getAction())) {
                    if (VaultSession.isLockOnScreenOffEnabled(context)) {
                        VaultSession.lock();
                    }
                    if (VaultSession.isAutoClearClipboardEnabled(context)) {
                        UiHelper.clearClipboardNow(context);
                    }
                }
            }
        };
        IntentFilter screenFilter = new IntentFilter(Intent.ACTION_SCREEN_OFF);
        if (Build.VERSION.SDK_INT >= 33) {
            registerReceiver(screenOffReceiver, screenFilter, Context.RECEIVER_NOT_EXPORTED);
        } else {
            registerReceiver(screenOffReceiver, screenFilter);
        }
        registerActivityLifecycleCallbacks(new ActivityLifecycleCallbacks() {
            @Override
            public void onActivityStarted(Activity activity) {
                if (activity instanceof AutofillAuthActivity) return;
                startedCount++;
                // Returning from an external picker clears suppression cleanly
                if (startedCount == 1) {
                    suppressNextBackgroundLock = false;
                }
            }

            @Override
            public void onActivityStopped(Activity activity) {
                if (activity instanceof AutofillAuthActivity) return;
                startedCount = Math.max(0, startedCount - 1);
                if (startedCount == 0 && !activity.isChangingConfigurations()) {
                    if (suppressNextBackgroundLock) {
                        suppressNextBackgroundLock = false;
                        return;
                    }
                    if (VaultSession.getLockMinutes(activity) == 0
                            || SecurityShield.shouldForceImmediateLock(activity)) {
                        VaultSession.lock();
                        if (VaultSession.isAutoClearClipboardEnabled(activity)) {
                            UiHelper.clearClipboardNow(activity);
                        }
                    }
                }
            }

            @Override public void onActivityCreated(Activity activity, Bundle savedInstanceState) {}
            @Override public void onActivityResumed(Activity activity) {}
            @Override public void onActivityPaused(Activity activity) {}
            @Override public void onActivitySaveInstanceState(Activity activity, Bundle outState) {}
            @Override public void onActivityDestroyed(Activity activity) {}
        });
    }
}
