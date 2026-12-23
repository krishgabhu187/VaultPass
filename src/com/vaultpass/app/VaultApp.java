package com.vaultpass.app;

import android.app.Activity;
import android.app.Application;
import android.os.Bundle;

/**
 * Tracks foreground Activity count so "Lock immediately on background" only locks when
 * the user actually leaves VaultPass (not when opening EditEntryActivity or a file picker).
 */
public class VaultApp extends Application {
    private static int startedCount = 0;
    private static boolean suppressNextBackgroundLock = false;

    public static void suppressNextBackgroundLock() {
        suppressNextBackgroundLock = true;
    }

    public static void clearSuppressedLock() {
        suppressNextBackgroundLock = false;
    }

    @Override
    public void onCreate() {
        super.onCreate();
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
                    if (VaultSession.getLockMinutes(activity) == 0) {
                        VaultSession.lock();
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
