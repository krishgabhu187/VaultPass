package com.vaultpass.app;

import android.Manifest;
import android.app.Activity;
import android.app.Notification;
import android.app.NotificationChannel;
import android.app.NotificationManager;
import android.app.PendingIntent;
import android.content.Context;
import android.content.Intent;
import android.content.SharedPreferences;
import android.content.pm.PackageManager;
import android.os.Build;

/** Manages VaultPass NotificationChannels, Android 13+ permission, update & security alerts. */
public final class NotificationHelper {
    public static final String CH_UPDATES = "vaultpass_updates";
    public static final String CH_SECURITY = "vaultpass_security";
    public static final String CH_REMINDERS = "vaultpass_reminders";

    public static final int ID_UPDATE = 4001;
    public static final int ID_SECURITY = 4002;
    public static final int ID_BACKUP = 4003;
    public static final int ID_PENDING_SAVE = 4004;
    public static final int ID_TEST = 4005;
    public static final int ID_BIO_SETUP = 4006;
    public static final int ID_INSTALL_CONFIRM = 4007;

    public static final String EXTRA_OPEN_UPDATE = "open_update_popup";
    public static final String EXTRA_OPEN_BIO_SETUP = "open_bio_setup";

    private static final String PREFS = "vaultpass_notif";
    private static final String KEY_ENABLED = "notif_enabled";
    private static final String KEY_UPDATE_ALERTS = "notif_updates";
    private static final String KEY_REMINDERS = "notif_reminders";
    private static final String KEY_SECURITY_ALERTS = "notif_security";
    private static final String KEY_LAST_BACKUP_REMIND = "last_backup_remind_ms";

    private NotificationHelper() {}

    private static SharedPreferences prefs(Context ctx) {
        return ctx.getSharedPreferences(PREFS, Context.MODE_PRIVATE);
    }

    public static void ensureChannels(Context ctx) {
        NotificationManager nm = (NotificationManager) ctx.getSystemService(Context.NOTIFICATION_SERVICE);
        if (nm == null) return;

        NotificationChannel updates = new NotificationChannel(
                CH_UPDATES, Lang.tr(ctx, "App Updates", "ऐप अपडेट", "એપ અપડેટ"), NotificationManager.IMPORTANCE_HIGH);
        updates.setDescription(Lang.tr(ctx,
                "Notifies when a new VaultPass update is available",
                "नया वॉल्टपास अपडेट आने पर सूचना देता है",
                "નવું વૉલ્ટપાસ અપડેટ આવે ત્યારે સૂચના આપે છે"));
        updates.enableVibration(true);

        NotificationChannel security = new NotificationChannel(
                CH_SECURITY, Lang.tr(ctx, "Security Alerts", "सुरक्षा अलर्ट", "સુરક્ષા અલર્ટ"), NotificationManager.IMPORTANCE_DEFAULT);
        security.setDescription(Lang.tr(ctx,
                "Autofill saves and security setup alerts",
                "ऑटोफ़िल सेव और सुरक्षा सेटअप सूचनाएँ",
                "ઓટોફિલ સેવ અને સુરક્ષા સેટઅપ સૂચનાઓ"));

        NotificationChannel reminders = new NotificationChannel(
                CH_REMINDERS, Lang.tr(ctx, "Backup Reminders", "बैकअप रिमाइंडर", "બેકઅપ યાદગીરી"), NotificationManager.IMPORTANCE_LOW);
        reminders.setDescription(Lang.tr(ctx,
                "Gentle reminders to export an encrypted vault backup",
                "एन्क्रिप्टेड बैकअप लेने की याद दिलाता है",
                "એન્ક્રિપ્ટેડ બેકઅપ લેવાની યાદ અપાવે છે"));

        nm.createNotificationChannel(updates);
        nm.createNotificationChannel(security);
        nm.createNotificationChannel(reminders);
    }

    public static boolean hasSystemPermission(Context ctx) {
        NotificationManager nm = (NotificationManager) ctx.getSystemService(Context.NOTIFICATION_SERVICE);
        if (nm != null && !nm.areNotificationsEnabled()) return false;
        if (Build.VERSION.SDK_INT < 33) return true;
        return ctx.checkSelfPermission(Manifest.permission.POST_NOTIFICATIONS) == PackageManager.PERMISSION_GRANTED;
    }

    public static void requestPermissionIfNeeded(Activity activity, int reqCode) {
        if (Build.VERSION.SDK_INT >= 33 && !hasSystemPermission(activity)) {
            activity.requestPermissions(new String[]{Manifest.permission.POST_NOTIFICATIONS}, reqCode);
        }
    }

    public static boolean isEnabled(Context ctx) {
        return prefs(ctx).getBoolean(KEY_ENABLED, true);
    }

    public static void setEnabled(Context ctx, boolean enabled) {
        prefs(ctx).edit().putBoolean(KEY_ENABLED, enabled).apply();
    }

    public static boolean isUpdateAlertsEnabled(Context ctx) {
        return prefs(ctx).getBoolean(KEY_UPDATE_ALERTS, true);
    }

    public static void setUpdateAlertsEnabled(Context ctx, boolean enabled) {
        prefs(ctx).edit().putBoolean(KEY_UPDATE_ALERTS, enabled).apply();
    }

    public static boolean isRemindersEnabled(Context ctx) {
        return prefs(ctx).getBoolean(KEY_REMINDERS, true);
    }

    public static void setRemindersEnabled(Context ctx, boolean enabled) {
        prefs(ctx).edit().putBoolean(KEY_REMINDERS, enabled).apply();
    }

    public static boolean isSecurityAlertsEnabled(Context ctx) {
        return prefs(ctx).getBoolean(KEY_SECURITY_ALERTS, true);
    }

    public static void setSecurityAlertsEnabled(Context ctx, boolean enabled) {
        prefs(ctx).edit().putBoolean(KEY_SECURITY_ALERTS, enabled).apply();
    }

    public static boolean postUpdateNotification(Context ctx, String versionName, String notes) {
        if (!isEnabled(ctx) || !isUpdateAlertsEnabled(ctx) || !hasSystemPermission(ctx)) return false;
        Intent intent = new Intent(ctx, MainActivity.class);
        intent.putExtra(EXTRA_OPEN_UPDATE, true);
        intent.addFlags(Intent.FLAG_ACTIVITY_SINGLE_TOP | Intent.FLAG_ACTIVITY_CLEAR_TOP);
        return post(ctx, CH_UPDATES, ID_UPDATE,
                Lang.tr(ctx, "VaultPass Update v" + versionName, "वॉल्टपास अपडेट v" + versionName, "વૉલ્ટપાસ અપડેટ v" + versionName),
                (notes == null || notes.trim().isEmpty())
                        ? Lang.tr(ctx, "Tap to view details and update VaultPass.", "विवरण देखने और अपडेट के लिए टैप करें।", "વિગત જોવા અને અપડેટ કરવા ટૅપ કરો.")
                        : notes.trim(),
                intent);
    }

    public static boolean postPendingSaveNotification(Context ctx, String title) {
        if (!isEnabled(ctx) || !isSecurityAlertsEnabled(ctx) || !hasSystemPermission(ctx)) return false;
        Intent intent = new Intent(ctx, AutofillAuthActivity.class);
        intent.putExtra(AutofillAuthActivity.EXTRA_MODE, AutofillAuthActivity.MODE_SAVE);
        intent.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK);
        return post(ctx, CH_SECURITY, ID_PENDING_SAVE,
                Lang.tr(ctx, "Save login to VaultPass?", "वॉल्टपास में लॉगिन सेव करें?", "વૉલ્ટપાસમાં લૉગિન સેવ કરવું છે?"),
                Lang.tr(ctx, "Tap to unlock VaultPass and save login", "अनलॉक करके लॉगिन सेव करने के लिए टैप करें", "અનલૉક કરીને લૉગિન સેવ કરવા ટૅપ કરો"),
                intent);
    }

    public static void cancelPendingSave(Context ctx) {
        try {
            NotificationManager nm = (NotificationManager) ctx.getSystemService(Context.NOTIFICATION_SERVICE);
            if (nm != null) nm.cancel(ID_PENDING_SAVE);
        } catch (Throwable ignored) {}
    }

    public static boolean postInstallConfirmNotification(Context ctx, Intent confirmIntent) {
        if (!hasSystemPermission(ctx) || confirmIntent == null) return false;
        return post(ctx, CH_UPDATES, ID_INSTALL_CONFIRM,
                Lang.tr(ctx, "Tap to Finish Update", "अपडेट पूरा करने को टैप करें", "અપડેટ પૂરું કરવા ટૅપ કરો"),
                Lang.tr(ctx,
                        "VaultPass update is verified and ready to install.",
                        "वॉल्टपास अपडेट जाँचा गया है और इंस्टॉल के लिए तैयार है।",
                        "વૉલ્ટપાસ અપડેટ ચકાસાઈ ગયું છે અને ઇન્સ્ટોલ માટે તૈયાર છે."),
                confirmIntent);
    }

    public static void maybePostBackupReminder(Context ctx, int entryCount) {
        if (!isEnabled(ctx) || !isRemindersEnabled(ctx) || !hasSystemPermission(ctx)) return;
        if (entryCount < 3) return;
        long now = System.currentTimeMillis();
        long lastBackup = VaultSession.getLastBackupAt(ctx);
        long lastRemind = prefs(ctx).getLong(KEY_LAST_BACKUP_REMIND, 0L);
        long weekMs = 7L * 24L * 60L * 60L * 1000L;
        if (lastRemind <= now && now - lastRemind < weekMs) return;
        if (lastBackup > 0 && lastBackup <= now && now - lastBackup < weekMs) return;

        String msg = lastBackup == 0
                ? Lang.tr(ctx,
                        "You have " + entryCount + " saved logins with no encrypted backup yet.",
                        "आपके " + entryCount + " लॉगिन का अभी कोई बैकअप नहीं है।",
                        "તમારા " + entryCount + " લૉગિનનો હજી બેકઅપ નથી.")
                : Lang.tr(ctx,
                        "Over 7 days since your last encrypted vault backup.",
                        "पिछले बैकअप को 7 दिन से अधिक हो गए हैं।",
                        "છેલ્લા બેકઅપને 7 દિવસથી વધુ થયા છે.");
        Intent intent = new Intent(ctx, MainActivity.class);
        intent.addFlags(Intent.FLAG_ACTIVITY_SINGLE_TOP);
        if (post(ctx, CH_REMINDERS, ID_BACKUP,
                Lang.tr(ctx, "Backup Reminder", "बैकअप रिमाइंडर", "બેકઅપ યાદગીરી"), msg, intent)) {
            prefs(ctx).edit().putLong(KEY_LAST_BACKUP_REMIND, now).apply();
        }
    }

    public static boolean postBiometricSetupNotification(Context ctx) {
        if (!isEnabled(ctx) || !isSecurityAlertsEnabled(ctx) || !hasSystemPermission(ctx)) return false;
        Intent intent = new Intent(ctx, MainActivity.class);
        intent.putExtra(EXTRA_OPEN_BIO_SETUP, true);
        intent.addFlags(Intent.FLAG_ACTIVITY_SINGLE_TOP | Intent.FLAG_ACTIVITY_CLEAR_TOP);
        return post(ctx, CH_SECURITY, ID_BIO_SETUP,
                Lang.tr(ctx, "Enable Fingerprint Unlock", "फ़िंगरप्रिंट अनलॉक चालू करें", "ફિંગરપ્રિન્ટ અનલૉક ચાલુ કરો"),
                Lang.tr(ctx,
                        "Tap to unlock VaultPass instantly with your fingerprint sensor.",
                        "अपनी फ़िंगरप्रिंट से वॉल्टपास तुरंत खोलने के लिए टैप करें।",
                        "તમારી ફિંગરપ્રિન્ટથી વૉલ્ટપાસ તરત ખોલવા ટૅપ કરો."),
                intent);
    }

    public static boolean postTestNotification(Context ctx) {
        if (!hasSystemPermission(ctx)) return false;
        Intent intent = new Intent(ctx, MainActivity.class);
        intent.addFlags(Intent.FLAG_ACTIVITY_SINGLE_TOP);
        return post(ctx, CH_UPDATES, ID_TEST,
                "VaultPass Notifications Active",
                "Update pop-ups, security alerts & backup reminders are working.",
                intent);
    }

    private static boolean post(Context ctx, String channelId, int notifId, String title, String body, Intent tapIntent) {
        try {
            ensureChannels(ctx);
            NotificationManager nm = (NotificationManager) ctx.getSystemService(Context.NOTIFICATION_SERVICE);
            if (nm == null) return false;
            PendingIntent pi = PendingIntent.getActivity(
                    ctx, notifId, tapIntent,
                    PendingIntent.FLAG_UPDATE_CURRENT | PendingIntent.FLAG_IMMUTABLE);
            Notification n = new Notification.Builder(ctx, channelId)
                    .setSmallIcon(R.drawable.ic_shield_mono)
                    .setColor(UiHelper.ACCENT)
                    .setContentTitle(title)
                    .setContentText(body)
                    .setStyle(new Notification.BigTextStyle().bigText(body))
                    .setVisibility(Notification.VISIBILITY_PRIVATE)
                    .setContentIntent(pi)
                    .setAutoCancel(true)
                    .build();
            nm.notify(notifId, n);
            return true;
        } catch (Throwable t) {
            return false;
        }
    }
}
