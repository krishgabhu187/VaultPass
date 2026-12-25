package com.vaultpass.app;

import android.app.Activity;
import android.content.Context;
import android.content.pm.ApplicationInfo;
import android.content.pm.PackageInfo;
import android.content.pm.PackageManager;
import android.content.pm.Signature;
import android.content.pm.SigningInfo;
import android.os.Build;
import android.os.Debug;
import android.security.keystore.KeyGenParameterSpec;
import android.security.keystore.KeyProperties;
import android.view.View;

import java.io.BufferedReader;
import java.io.File;
import java.io.FileReader;
import java.security.KeyStore;
import java.security.MessageDigest;
import java.util.Locale;

import javax.crypto.KeyGenerator;
import javax.crypto.SecretKey;

/**
 * Defense-in-depth runtime integrity & device compromise detector for VaultPass.
 * Never deletes user data or bricks unlock on false positives — surfaces transparent
 * live risk signals inside Security Audit and Home alerts, and hardens Android windows
 * against overlay/tapjacking attacks plus hardware StrongBox/TEE key binding.
 */
public final class SecurityShield {
    private static final String OFFICIAL_CERT_SHA256 =
            "e4c404fc0e04761610196921779e5dea507791e96739d7aa27f375b5afeacfc8";
    private static final String[] ROOT_PATHS = {
            "/system/app/Superuser.apk",
            "/sbin/su",
            "/system/bin/su",
            "/system/xbin/su",
            "/data/local/xbin/su",
            "/data/local/bin/su",
            "/system/sd/xbin/su",
            "/system/bin/failsafe/su",
            "/data/local/su",
            "/su/bin/su",
            "/system/xbin/daemonsu",
            "/data/adb/magisk",
            "/data/adb/ksu"
    };
    private static final String[] HOOK_MARKERS = {
            "frida", "xposed", "lsposed", "edxposed", "substrate", "cycript", "gadget.so"
    };

    private SecurityShield() {}

    public static final class DeviceReport {
        public final boolean rooted;
        public final boolean debuggerAttached;
        public final boolean hookingDetected;
        public final boolean signatureValid;
        public final boolean debuggableBuild;
        public final boolean strongBoxSupported;
        public final int riskCount;

        DeviceReport(boolean rooted, boolean debuggerAttached, boolean hookingDetected,
                     boolean signatureValid, boolean debuggableBuild, boolean strongBoxSupported) {
            this.rooted = rooted;
            this.debuggerAttached = debuggerAttached;
            this.hookingDetected = hookingDetected;
            this.signatureValid = signatureValid;
            this.debuggableBuild = debuggableBuild;
            this.strongBoxSupported = strongBoxSupported;
            int r = 0;
            if (rooted) r++;
            if (debuggerAttached) r++;
            if (hookingDetected) r++;
            if (!signatureValid) r++;
            if (debuggableBuild) r++;
            this.riskCount = r;
        }

        public boolean hasRisk() {
            return riskCount > 0;
        }
    }

    public static DeviceReport inspectDevice(Context ctx) {
        return new DeviceReport(
                isLikelyRooted(),
                isDebuggerOrTracerActive(),
                isHookingFrameworkPresent(),
                isOfficialSignature(ctx),
                isDebuggable(ctx),
                hasStrongBox(ctx)
        );
    }

    public static boolean hasStrongBox(Context ctx) {
        if (Build.VERSION.SDK_INT < 28 || ctx == null) return false;
        try {
            return ctx.getPackageManager().hasSystemFeature(PackageManager.FEATURE_STRONGBOX_KEYSTORE);
        } catch (Throwable t) {
            return false;
        }
    }

    public static boolean isLikelyRooted() {
        try {
            String tags = Build.TAGS;
            if (tags != null && tags.contains("test-keys")) return true;
        } catch (Throwable ignored) {}
        for (String path : ROOT_PATHS) {
            try {
                if (new File(path).exists()) return true;
            } catch (Throwable ignored) {}
        }
        return false;
    }

    public static boolean isDebuggerOrTracerActive() {
        try {
            if (Debug.isDebuggerConnected() || Debug.waitingForDebugger()) return true;
        } catch (Throwable ignored) {}
        try (BufferedReader br = new BufferedReader(new FileReader("/proc/self/status"))) {
            String line;
            while ((line = br.readLine()) != null) {
                if (line.startsWith("TracerPid:")) {
                    String val = line.substring("TracerPid:".length()).trim();
                    int pid = Integer.parseInt(val);
                    if (pid > 0) return true;
                    break;
                }
            }
        } catch (Throwable ignored) {}
        return false;
    }

    public static boolean isHookingFrameworkPresent() {
        try (BufferedReader br = new BufferedReader(new FileReader("/proc/self/maps"))) {
            String line;
            int lines = 0;
            while ((line = br.readLine()) != null && lines < 4000) {
                lines++;
                String low = line.toLowerCase(Locale.ROOT);
                for (String marker : HOOK_MARKERS) {
                    if (low.contains(marker)) return true;
                }
            }
        } catch (Throwable ignored) {}
        return false;
    }

    public static boolean isDebuggable(Context ctx) {
        try {
            return (ctx.getApplicationInfo().flags & ApplicationInfo.FLAG_DEBUGGABLE) != 0;
        } catch (Throwable t) {
            return false;
        }
    }

    @SuppressWarnings("deprecation")
    public static boolean isOfficialSignature(Context ctx) {
        try {
            PackageManager pm = ctx.getPackageManager();
            String pkg = ctx.getPackageName();
            Signature[] sigs;
            if (Build.VERSION.SDK_INT >= 28) {
                PackageInfo pi = pm.getPackageInfo(pkg, PackageManager.GET_SIGNING_CERTIFICATES);
                SigningInfo si = pi.signingInfo;
                if (si == null) return false;
                sigs = si.hasMultipleSigners() ? si.getApkContentsSigners() : si.getSigningCertificateHistory();
            } else {
                PackageInfo pi = pm.getPackageInfo(pkg, PackageManager.GET_SIGNATURES);
                sigs = pi.signatures;
            }
            if (sigs == null || sigs.length == 0) return false;
            MessageDigest md = MessageDigest.getInstance("SHA-256");
            for (Signature s : sigs) {
                byte[] digest = md.digest(s.toByteArray());
                StringBuilder sb = new StringBuilder(digest.length * 2);
                for (byte b : digest) sb.append(String.format(Locale.US, "%02x", b));
                if (OFFICIAL_CERT_SHA256.equalsIgnoreCase(sb.toString())) return true;
            }
            return false;
        } catch (Throwable t) {
            return false;
        }
    }

    /** Blocks malicious overlay windows (API 31+) and tapjacking touches across Activity windows. */
    public static void hardenWindow(Activity a) {
        if (a == null || a.getWindow() == null) return;
        try {
            if (Build.VERSION.SDK_INT >= 31) {
                a.getWindow().setHideOverlayWindows(true);
            }
        } catch (Throwable ignored) {}
        try {
            View decor = a.getWindow().getDecorView();
            if (decor != null) decor.setFilterTouchesWhenObscured(true);
        } catch (Throwable ignored) {}
    }

    /**
     * Generates an AndroidKeyStore AES-256-GCM key preferring dedicated StrongBox hardware
     * (when available on API 28+) with automatic fallback to standard TEE KeyStore.
     */
    public static SecretKey generateHardenedAesKey(String alias,
                                                   boolean requireBiometricAuth,
                                                   boolean requireUnlockedDevice) throws Exception {
        KeyStore ks = KeyStore.getInstance("AndroidKeyStore");
        ks.load(null);
        if (ks.containsAlias(alias)) {
            ks.deleteEntry(alias);
        }
        try {
            if (Build.VERSION.SDK_INT >= 28) {
                return createKeyWithSpec(alias, requireBiometricAuth, requireUnlockedDevice, true);
            }
        } catch (Throwable ignored) {
            // StrongBox chip missing or busy — fall back smoothly to TEE AndroidKeyStore
        }
        return createKeyWithSpec(alias, requireBiometricAuth, requireUnlockedDevice, false);
    }

    private static SecretKey createKeyWithSpec(String alias,
                                               boolean requireBiometricAuth,
                                               boolean requireUnlockedDevice,
                                               boolean strongBox) throws Exception {
        KeyGenerator kg = KeyGenerator.getInstance(KeyProperties.KEY_ALGORITHM_AES, "AndroidKeyStore");
        KeyGenParameterSpec.Builder b = new KeyGenParameterSpec.Builder(
                alias,
                KeyProperties.PURPOSE_ENCRYPT | KeyProperties.PURPOSE_DECRYPT)
                .setKeySize(256)
                .setBlockModes(KeyProperties.BLOCK_MODE_GCM)
                .setEncryptionPaddings(KeyProperties.ENCRYPTION_PADDING_NONE);
        if (requireBiometricAuth) {
            b.setUserAuthenticationRequired(true)
                    .setInvalidatedByBiometricEnrollment(true);
            if (Build.VERSION.SDK_INT >= 30) {
                b.setUserAuthenticationParameters(0, KeyProperties.AUTH_BIOMETRIC_STRONG);
            }
        }
        if (requireUnlockedDevice && Build.VERSION.SDK_INT >= 28) {
            b.setUnlockedDeviceRequired(true);
        }
        if (strongBox && Build.VERSION.SDK_INT >= 28) {
            b.setIsStrongBoxBacked(true);
        }
        kg.init(b.build());
        return kg.generateKey();
    }

    /** Quick human-readable threat summary for Home/Unlock banner (empty if clean). */
    public static String shortThreatMessage(Context ctx, DeviceReport r) {
        if (r == null || !r.hasRisk()) return "";
        if (!r.signatureValid) {
            return Lang.tr(ctx,
                    "App signature mismatch — possible tampered build",
                    "ऐप सिग्नेचर मेल नहीं खा रहा — संशोधित APK का जोखिम",
                    "એપ સિગ્નેચર મેચ નથી થતી — છેડછાડ થયેલ APK નું જોખમ");
        }
        if (r.hookingDetected || r.debuggerAttached) {
            return Lang.tr(ctx,
                    "Active debugger or hooking tool detected",
                    "डीबगर या हुकिंग टूल का पता चला",
                    "ડિબગર અથવા હૂકિંગ ટૂલ મળ્યું છે");
        }
        if (r.rooted) {
            return Lang.tr(ctx,
                    "Rooted device detected — OS-level attacks possible",
                    "रूटेड फ़ोन मिला — OS स्तर पर जोखिम संभव",
                    "રૂટેડ ફોન મળ્યો — OS સ્તરે જોખમ શક્ય");
        }
        return Lang.tr(ctx,
                "Debuggable build detected",
                "डीबग बिल्ड सक्रिय है",
                "ડિબગ બિલ્ડ ચાલુ છે");
    }
}
