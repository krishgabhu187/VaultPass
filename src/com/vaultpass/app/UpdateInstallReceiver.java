package com.vaultpass.app;

import android.content.BroadcastReceiver;
import android.content.Context;
import android.content.Intent;
import android.content.pm.PackageInstaller;
import android.os.Build;
import android.widget.Toast;

/**
 * Receives Android PackageInstaller session callbacks for VaultPass's built-in
 * in-app updater (no Google Play, no browser redirects).
 */
public class UpdateInstallReceiver extends BroadcastReceiver {
    public static final String ACTION_INSTALL_STATUS = "com.vaultpass.app.ACTION_UPDATE_INSTALL_STATUS";

    @Override
    public void onReceive(Context context, Intent intent) {
        if (intent == null || !ACTION_INSTALL_STATUS.equals(intent.getAction())) return;
        int status = intent.getIntExtra(PackageInstaller.EXTRA_STATUS, PackageInstaller.STATUS_FAILURE);
        if (status == PackageInstaller.STATUS_PENDING_USER_ACTION) {
            Intent confirm = getParcelableExtraCompat(intent, Intent.EXTRA_INTENT);
            if (confirm != null) {
                VaultApp.suppressNextBackgroundLock();
                confirm.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK);
                try {
                    context.startActivity(confirm);
                } catch (Throwable t) {
                    VaultApp.clearSuppressedLock();
                    Toast.makeText(context, "Could not launch installer prompt", Toast.LENGTH_LONG).show();
                }
            }
            return;
        }

        // Clean cached update APK on terminal result
        UpdateManager.cleanupCachedApk(context);

        if (status == PackageInstaller.STATUS_SUCCESS) {
            Toast.makeText(context, "VaultPass updated successfully!", Toast.LENGTH_LONG).show();
        } else if (status == PackageInstaller.STATUS_FAILURE_ABORTED) {
            Toast.makeText(context, "Update cancelled", Toast.LENGTH_SHORT).show();
        } else {
            String msg = intent.getStringExtra(PackageInstaller.EXTRA_STATUS_MESSAGE);
            Toast.makeText(context,
                    "Update failed" + (msg != null && !msg.isEmpty() ? (": " + msg) : ""),
                    Toast.LENGTH_LONG).show();
        }
    }

    @SuppressWarnings("deprecation")
    private static Intent getParcelableExtraCompat(Intent intent, String key) {
        if (Build.VERSION.SDK_INT >= 33) {
            return intent.getParcelableExtra(key, Intent.class);
        }
        return intent.getParcelableExtra(key);
    }
}
