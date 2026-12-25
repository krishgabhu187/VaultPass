package com.vaultpass.app;

import android.app.Activity;
import android.content.Context;
import android.content.SharedPreferences;
import android.content.pm.ApplicationInfo;
import android.content.pm.PackageInfo;
import android.content.pm.PackageManager;
import android.content.pm.Signature;
import android.content.pm.SigningInfo;
import android.os.Build;
import android.os.Debug;
import android.provider.Settings;
import android.security.keystore.KeyGenParameterSpec;
import android.security.keystore.KeyInfo;
import android.security.keystore.KeyProperties;
import android.view.View;

import java.io.BufferedReader;
import java.io.File;
import java.io.FileReader;
import java.lang.reflect.Method;
import java.security.KeyStore;
import java.security.MessageDigest;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;

import javax.crypto.KeyGenerator;
import javax.crypto.SecretKey;
import javax.crypto.SecretKeyFactory;

/**
 * Multi-vector mobile anti-root, anti-hook, anti-tamper & hardware attestation guard.
 * - Detects Root / Magisk / KernelSU / APatch / writable /system / dangerous system props.
 * - Detects debuggers, TracerPid, Frida/Xposed/LSPosed/Zygisk/Riru maps, threads & stack frames.
 * - Verifies official RSA-256 APK signing certificate against repackaged/injected builds.
 * - Audits live AndroidKeyStore hardware backing (StrongBox / TEE / Software).
 * - Checks ADB / Developer Options status (advisory warning only; never locks out normal devs).
 * - Never deletes vault data silently. Offers opt-in Strict Root Lock (forces Master Password
 *   + immediate background lock when root is detected).
 */
public final class SecurityShield {
    private static final String PREFS = "vaultpass_security_shield";
    private static final String KEY_STRICT_ROOT = "strict_root_lock";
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
            "/system/bin/.ext/.su",
            "/system/xbin/busybox",
            "/sbin/busybox",
            "/data/adb/magisk",
            "/data/adb/ksu",
            "/data/adb/ap",
            "/data/adb/modules"
    };
    private static final String[] ROOT_PACKAGES = {
            "com.topjohnwu.magisk",
            "me.weishu.kernelsu",
            "me.bmax.apatch",
            "eu.chainfire.supersu",
            "com.koushikdutta.superuser",
            "com.noshufou.android.su",
            "com.kingroot.kinguser"
    };
    private static final String[] MOUNT_MARKERS = {
            "magisk", "core/mirror", "core/img", "/ksu", "apatch", "zygisk"
    };
    private static final String[] HOOK_MARKERS = {
            "frida", "xposed", "lsposed", "edxposed", "substrate", "cycript",
            "gadget.so", "zygisk", "riru", "sandhook", "libinject", "whale", "dobby", "pine"
    };
    private static final String[] FRIDA_THREADS = {
            "gum-js-loop", "gmain", "pool-frida", "linjector", "frida"
    };
    private static final String[] HOOK_STACK_PREFIXES = {
            "de.robv.android.xposed", "org.lsposed", "com.saurik.substrate"
    };

    private SecurityShield() {}

    public static final class DeviceReport {
        public final boolean rooted;
        public final String rootSignal;
        public final boolean debuggerAttached;
        public final boolean hookingDetected;
        public final String hookSignal;
        public final boolean signatureValid;
        public final boolean debuggableBuild;
        public final boolean adbEnabled;
        public final boolean strongBoxSupported;
        public final String keystoreLevel; // "STRONGBOX", "TEE", "SOFTWARE", "UNKNOWN"
        public final int riskCount;
        public final int score; // 0..100

        DeviceReport(boolean rooted, String rootSignal,
                     boolean debuggerAttached,
                     boolean hookingDetected, String hookSignal,
                     boolean signatureValid,
                     boolean debuggableBuild,
                     boolean adbEnabled,
                     boolean strongBoxSupported,
                     String keystoreLevel) {
            this.rooted = rooted;
            this.rootSignal = rootSignal == null ? "" : rootSignal;
            this.debuggerAttached = debuggerAttached;
            this.hookingDetected = hookingDetected;
            this.hookSignal = hookSignal == null ? "" : hookSignal;
            this.signatureValid = signatureValid;
            this.debuggableBuild = debuggableBuild;
            this.adbEnabled = adbEnabled;
            this.strongBoxSupported = strongBoxSupported;
            this.keystoreLevel = keystoreLevel == null ? "UNKNOWN" : keystoreLevel;

            int r = 0;
            int s = 100;
            if (!signatureValid) { r++; s -= 45; }
            if (hookingDetected) { r++; s -= 35; }
            if (debuggerAttached) { r++; s -= 30; }
            if (rooted) { r++; s -= 30; }
            if (debuggableBuild) { r++; s -= 20; }
            if (adbEnabled) { s -= 5; } // advisory only
            if ("SOFTWARE".equals(this.keystoreLevel)) { s -= 15; }
            this.riskCount = r;
            this.score = Math.max(0, Math.min(100, s));
        }

        public boolean hasRisk() {
            return riskCount > 0;
        }

        public boolean hasCriticalTamper() {
            return !signatureValid || hookingDetected || debuggerAttached;
        }
    }

    public static boolean isStrictRootLockEnabled(Context ctx) {
        if (ctx == null) return false;
        return ctx.getSharedPreferences(PREFS, Context.MODE_PRIVATE).getBoolean(KEY_STRICT_ROOT, false);
    }

    public static void setStrictRootLockEnabled(Context ctx, boolean enabled) {
        if (ctx == null) return;
        ctx.getSharedPreferences(PREFS, Context.MODE_PRIVATE).edit().putBoolean(KEY_STRICT_ROOT, enabled).apply();
    }

    /** True when Biometric / Quick-Lock bypass must be disabled and Master Password enforced. */
    public static boolean shouldBlockQuickBypass(Context ctx, DeviceReport report) {
        if (report == null) return false;
        if (report.hasCriticalTamper()) return true;
        return report.rooted && isStrictRootLockEnabled(ctx);
    }

    /** True when background lock must fire immediately under Strict Root Lock. */
    public static boolean shouldForceImmediateLock(Context ctx) {
        return isStrictRootLockEnabled(ctx) && !detectRootSignal(ctx).isEmpty();
    }

    public static DeviceReport inspectDevice(Context ctx) {
        String rootSig = detectRootSignal(ctx);
        String hookSig = detectHookSignal();
        boolean dbg = isDebuggerOrTracerActive();
        boolean sigOk = isOfficialSignature(ctx);
        boolean debuggable = isDebuggable(ctx);
        boolean adb = isAdbEnabled(ctx);
        boolean sb = hasStrongBox(ctx);
        String ksLevel = inspectKeystoreHardwareLevel();
        return new DeviceReport(
                !rootSig.isEmpty(), rootSig,
                dbg,
                !hookSig.isEmpty(), hookSig,
                sigOk,
                debuggable,
                adb,
                sb,
                ksLevel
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
        return !detectRootSignal(null).isEmpty();
    }

    public static String detectRootSignal(Context ctx) {
        try {
            String tags = Build.TAGS;
            if (tags != null && tags.contains("test-keys")) return "test-keys";
        } catch (Throwable ignored) {}
        String roDebug = getSystemProp("ro.debuggable");
        if ("1".equals(roDebug)) return "ro.debuggable=1";
        String roSecure = getSystemProp("ro.secure");
        if ("0".equals(roSecure)) return "ro.secure=0";

        for (String path : ROOT_PATHS) {
            try {
                if (new File(path).exists()) return new File(path).getName();
            } catch (Throwable ignored) {}
        }
        try {
            String pathEnv = System.getenv("PATH");
            if (pathEnv != null && !pathEnv.isEmpty()) {
                for (String dir : pathEnv.split(":")) {
                    if (dir == null || dir.isEmpty()) continue;
                    if (new File(dir, "su").exists()) return "su in PATH";
                    if (new File(dir, "magisk").exists()) return "magisk in PATH";
                }
            }
        } catch (Throwable ignored) {}

        String mountSig = scanMountsForRoot();
        if (!mountSig.isEmpty()) return mountSig;

        if (ctx != null) {
            PackageManager pm = ctx.getPackageManager();
            for (String pkg : ROOT_PACKAGES) {
                try {
                    pm.getPackageInfo(pkg, 0);
                    return pkg;
                } catch (Throwable ignored) {}
            }
        }
        return "";
    }

    private static String scanMountsForRoot() {
        String[] files = {"/proc/self/mounts", "/proc/mounts"};
        for (String f : files) {
            try (BufferedReader br = new BufferedReader(new FileReader(f))) {
                String line;
                int lines = 0;
                while ((line = br.readLine()) != null && lines < 600) {
                    lines++;
                    String low = line.toLowerCase(Locale.ROOT);
                    for (String m : MOUNT_MARKERS) {
                        if (low.contains(m)) return m;
                    }
                    // Flag rw /system mount (stock Android mounts /system read-only)
                    if (low.contains(" /system ") && (low.contains(" rw,") || low.contains(" rw "))) {
                        return "rw /system";
                    }
                }
            } catch (Throwable ignored) {}
        }
        return "";
    }

    private static String getSystemProp(String key) {
        try {
            Class<?> sp = Class.forName("android.os.SystemProperties");
            Method get = sp.getMethod("get", String.class);
            Object val = get.invoke(null, key);
            return val instanceof String ? ((String) val).trim() : "";
        } catch (Throwable ignored) {
            return "";
        }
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
        return !detectHookSignal().isEmpty();
    }

    public static String detectHookSignal() {
        // 1. Loaded library maps
        try (BufferedReader br = new BufferedReader(new FileReader("/proc/self/maps"))) {
            String line;
            int lines = 0;
            while ((line = br.readLine()) != null && lines < 4500) {
                lines++;
                String low = line.toLowerCase(Locale.ROOT);
                for (String marker : HOOK_MARKERS) {
                    if (low.contains(marker)) return marker;
                }
            }
        } catch (Throwable ignored) {}

        // 2. Active instrumentation threads
        try {
            File taskDir = new File("/proc/self/task");
            File[] tasks = taskDir.listFiles();
            if (tasks != null) {
                int cap = Math.min(tasks.length, 160);
                for (int i = 0; i < cap; i++) {
                    File comm = new File(tasks[i], "comm");
                    try (BufferedReader br = new BufferedReader(new FileReader(comm))) {
                        String name = br.readLine();
                        if (name == null) continue;
                        String low = name.trim().toLowerCase(Locale.ROOT);
                        for (String ft : FRIDA_THREADS) {
                            if (low.contains(ft)) return ft;
                        }
                    } catch (Throwable ignored) {}
                }
            }
        } catch (Throwable ignored) {}

        // 3. Stack trace frames (Xposed / LSPosed / Substrate)
        try {
            StackTraceElement[] trace = new Throwable().getStackTrace();
            for (StackTraceElement el : trace) {
                String cls = el.getClassName();
                for (String pfx : HOOK_STACK_PREFIXES) {
                    if (cls.startsWith(pfx)) return pfx;
                }
            }
        } catch (Throwable ignored) {}

        return "";
    }

    public static boolean isAdbEnabled(Context ctx) {
        if (ctx == null) return false;
        try {
            return Settings.Global.getInt(ctx.getContentResolver(), Settings.Global.ADB_ENABLED, 0) != 0;
        } catch (Throwable t) {
            return false;
        }
    }

    public static boolean isDebuggable(Context ctx) {
        try {
            return (ctx.getApplicationInfo().flags & ApplicationInfo.FLAG_DEBUGGABLE) != 0;
        } catch (Throwable t) {
            return false;
        }
    }

    /** Queries existing AndroidKeyStore keys to report actual backing level: STRONGBOX / TEE / SOFTWARE. */
    @SuppressWarnings("deprecation")
    public static String inspectKeystoreHardwareLevel() {
        String[] aliases = {"vaultpass_ql_hw_v2", "vaultpass_meta_hw_v1", "vaultpass_bio_wrap_key_v1", "vaultpass_pending_v1", "vaultpass_ql_hw_v1"};
        try {
            KeyStore ks = KeyStore.getInstance("AndroidKeyStore");
            ks.load(null);
            String best = "UNKNOWN";
            for (String alias : aliases) {
                if (!ks.containsAlias(alias)) continue;
                try {
                    SecretKey k = (SecretKey) ks.getKey(alias, null);
                    if (k == null) continue;
                    SecretKeyFactory factory = SecretKeyFactory.getInstance(k.getAlgorithm(), "AndroidKeyStore");
                    KeyInfo info = (KeyInfo) factory.getKeySpec(k, KeyInfo.class);
                    if (Build.VERSION.SDK_INT >= 31) {
                        int lvl = info.getSecurityLevel();
                        if (lvl == KeyProperties.SECURITY_LEVEL_STRONGBOX) return "STRONGBOX";
                        if (lvl == KeyProperties.SECURITY_LEVEL_TRUSTED_ENVIRONMENT) best = "TEE";
                        else if ("UNKNOWN".equals(best)) best = "SOFTWARE";
                    } else {
                        if (info.isInsideSecureHardware()) best = "TEE";
                        else if ("UNKNOWN".equals(best)) best = "SOFTWARE";
                    }
                } catch (Throwable ignored) {}
            }
            return best;
        } catch (Throwable t) {
            return "UNKNOWN";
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
                    "Rooted device detected (" + r.rootSignal + ")",
                    "रूटेड फ़ोन मिला (" + r.rootSignal + ")",
                    "રૂટેડ ફોન મળ્યો (" + r.rootSignal + ")");
        }
        return Lang.tr(ctx,
                "Debuggable build detected",
                "डीबग बिल्ड सक्रिय है",
                "ડિબગ બિલ્ડ ચાલુ છે");
    }

    /** Detailed list of active findings for the Mobile Security Shield sheet. */
    public static List<String> buildDetailSignals(Context ctx, DeviceReport r) {
        List<String> out = new ArrayList<>();
        if (r == null) return out;
        if (!r.signatureValid) {
            out.add(Lang.tr(ctx, "Signature mismatch", "सिग्नेचर असंगत", "સિગ્નેચર અલગ"));
        }
        if (r.rooted) {
            out.add(Lang.tr(ctx, "Root: " + r.rootSignal, "रूट: " + r.rootSignal, "રૂટ: " + r.rootSignal));
        }
        if (r.hookingDetected) {
            out.add(Lang.tr(ctx, "Hook: " + r.hookSignal, "हुक: " + r.hookSignal, "હૂક: " + r.hookSignal));
        }
        if (r.debuggerAttached) {
            out.add(Lang.tr(ctx, "Debugger / TracerPid active", "डीबगर सक्रिय", "ડિબગર ચાલુ"));
        }
        if (r.debuggableBuild) {
            out.add(Lang.tr(ctx, "Debuggable APK", "डीबग APK", "ડિબગ APK"));
        }
        if (r.adbEnabled) {
            out.add(Lang.tr(ctx, "USB Debugging (ADB) on", "USB डीबगिंग चालू", "USB ડિબગિંગ ચાલુ"));
        }
        return out;
    }
}
