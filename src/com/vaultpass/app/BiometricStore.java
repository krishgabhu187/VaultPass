package com.vaultpass.app;

import android.app.Activity;
import android.content.Context;
import android.content.SharedPreferences;
import android.content.pm.PackageManager;
import android.hardware.biometrics.BiometricManager;
import android.hardware.biometrics.BiometricPrompt;
import android.os.Build;
import android.os.CancellationSignal;
import android.security.keystore.KeyGenParameterSpec;
import android.security.keystore.KeyPermanentlyInvalidatedException;
import android.security.keystore.KeyProperties;
import android.util.Base64;

import java.security.KeyStore;
import java.util.Arrays;

import javax.crypto.Cipher;
import javax.crypto.KeyGenerator;
import javax.crypto.SecretKey;
import javax.crypto.spec.GCMParameterSpec;
import javax.crypto.spec.SecretKeySpec;

/**
 * Hardware-backed Fingerprint / Biometric Unlock using AndroidKeyStore + BiometricPrompt.CryptoObject.
 * Wraps the in-memory vault AES-256 key (never stores the master password or raw vault key).
 */
public final class BiometricStore {
    private static final String KEYSTORE = "AndroidKeyStore";
    private static final String KEY_ALIAS = "vaultpass_bio_wrap_key_v1";
    private static final String PREFS = "vaultpass_bio";
    private static final String KEY_CT = "wrapped_ct";
    private static final String KEY_IV = "wrapped_iv";
    private static final String KEY_ENABLED = "bio_enabled";
    private static final String KEY_AUTO_PROMPT = "bio_auto_prompt";
    private static final String KEY_PROMPTED_ONCE = "bio_prompted_once";
    private static final int TAG_BITS = 128;

    private BiometricStore() {}

    public interface Callback {
        void onSuccess(CryptoStore.UnlockedVault vault);
        void onFallbackToPassword(String optionalMessage);
        void onError(String message);
    }

    public interface EnableCallback {
        void onEnabled();
        void onCanceled();
        void onError(String message);
    }

    private static SharedPreferences prefs(Context ctx) {
        return ctx.getSharedPreferences(PREFS, Context.MODE_PRIVATE);
    }

    public static boolean isHardwareReady(Context ctx) {
        if (Build.VERSION.SDK_INT < 28) return false;
        try {
            if (Build.VERSION.SDK_INT >= 30) {
                BiometricManager bm = ctx.getSystemService(BiometricManager.class);
                return bm != null && bm.canAuthenticate(BiometricManager.Authenticators.BIOMETRIC_STRONG)
                        == BiometricManager.BIOMETRIC_SUCCESS;
            } else if (Build.VERSION.SDK_INT == 29) {
                BiometricManager bm = ctx.getSystemService(BiometricManager.class);
                return bm != null && bm.canAuthenticate() == BiometricManager.BIOMETRIC_SUCCESS;
            } else {
                // API 28: check fingerprint hardware presence cleanly
                PackageManager pm = ctx.getPackageManager();
                return pm.hasSystemFeature(PackageManager.FEATURE_FINGERPRINT);
            }
        } catch (Throwable t) {
            return false;
        }
    }

    /** True when the device has biometric hardware, but user has not enrolled a fingerprint yet. */
    public static boolean hasUnenrolledSensor(Context ctx) {
        if (Build.VERSION.SDK_INT < 29) return false;
        try {
            BiometricManager bm = ctx.getSystemService(BiometricManager.class);
            if (bm == null) return false;
            int code = Build.VERSION.SDK_INT >= 30
                    ? bm.canAuthenticate(BiometricManager.Authenticators.BIOMETRIC_STRONG)
                    : bm.canAuthenticate();
            return code == BiometricManager.BIOMETRIC_ERROR_NONE_ENROLLED;
        } catch (Throwable t) {
            return false;
        }
    }

    public static String statusDescription(Context ctx) {
        if (Build.VERSION.SDK_INT < 28) return Lang.tr(ctx, "Requires Android 9.0 or newer", "Android 9.0 या नया ज़रूरी है", "Android 9.0 કે નવું જરૂરી છે");
        try {
            if (Build.VERSION.SDK_INT >= 30) {
                BiometricManager bm = ctx.getSystemService(BiometricManager.class);
                if (bm == null) return Lang.tr(ctx, "Unavailable on this device", "इस फ़ोन पर उपलब्ध नहीं", "આ ફોનમાં ઉપલબ્ધ નથી");
                int code = bm.canAuthenticate(BiometricManager.Authenticators.BIOMETRIC_STRONG);
                if (code == BiometricManager.BIOMETRIC_SUCCESS) {
                    return isEnabled(ctx)
                            ? Lang.tr(ctx, "Active · hardware-backed encryption", "चालू · हार्डवेयर सुरक्षा", "ચાલુ · હાર્ડવેર સુરક્ષા")
                            : Lang.tr(ctx, "Ready to enable", "चालू करने के लिए तैयार", "ચાલુ કરવા તૈયાર");
                }
                if (code == BiometricManager.BIOMETRIC_ERROR_NONE_ENROLLED) {
                    return Lang.tr(ctx, "No fingerprint enrolled in Android Settings", "फ़ोन सेटिंग्स में फ़िंगरप्रिंट नहीं जोड़ा गया", "ફોન સેટિંગ્સમાં ફિંગરપ્રિન્ટ ઉમેરાઈ નથી");
                }
                if (code == BiometricManager.BIOMETRIC_ERROR_NO_HARDWARE) {
                    return Lang.tr(ctx, "No biometric sensor detected", "फ़िंगरप्रिंट सेंसर नहीं मिला", "ફિંગરપ્રિન્ટ સેન્સર મળ્યું નથી");
                }
                return Lang.tr(ctx, "Biometric hardware unavailable right now", "फ़िंगरप्रिंट सेंसर अभी उपलब्ध नहीं", "ફિંગરપ્રિન્ટ સેન્સર અત્યારે ઉપલબ્ધ નથી");
            }
            if (Build.VERSION.SDK_INT == 29) {
                BiometricManager bm = ctx.getSystemService(BiometricManager.class);
                if (bm == null) return Lang.tr(ctx, "Unavailable on this device", "इस फ़ोन पर उपलब्ध नहीं", "આ ફોનમાં ઉપલબ્ધ નથી");
                int code = bm.canAuthenticate();
                if (code == BiometricManager.BIOMETRIC_SUCCESS) {
                    return isEnabled(ctx)
                            ? Lang.tr(ctx, "Active · hardware-backed encryption", "चालू · हार्डवेयर सुरक्षा", "ચાલુ · હાર્ડવેર સુરક્ષા")
                            : Lang.tr(ctx, "Ready to enable", "चालू करने के लिए तैयार", "ચાલુ કરવા તૈયાર");
                }
                if (code == BiometricManager.BIOMETRIC_ERROR_NONE_ENROLLED) {
                    return Lang.tr(ctx, "No fingerprint enrolled in Android Settings", "फ़ोन सेटिंग्स में फ़िंगरप्रिंट नहीं जोड़ा गया", "ફોન સેટિંગ્સમાં ફિંગરપ્રિન્ટ ઉમેરાઈ નથી");
                }
                if (code == BiometricManager.BIOMETRIC_ERROR_NO_HARDWARE) {
                    return Lang.tr(ctx, "No biometric sensor detected", "फ़िंगरप्रिंट सेंसर नहीं मिला", "ફિંગરપ્રિન્ટ સેન્સર મળ્યું નથી");
                }
                return Lang.tr(ctx, "Biometric hardware unavailable right now", "फ़िंगरप्रिंट सेंसर अभी उपलब्ध नहीं", "ફિંગરપ્રિન્ટ સેન્સર અત્યારે ઉપલબ્ધ નથી");
            }
            return isHardwareReady(ctx)
                    ? (isEnabled(ctx) ? Lang.tr(ctx, "Active", "चालू", "ચાલુ") : Lang.tr(ctx, "Ready to enable", "चालू करने के लिए तैयार", "ચાલુ કરવા તૈયાર"))
                    : Lang.tr(ctx, "Unavailable", "उपलब्ध नहीं", "ઉપલબ્ધ નથી");
        } catch (Throwable t) {
            return Lang.tr(ctx, "Unavailable", "उपलब्ध नहीं", "ઉપલબ્ધ નથી");
        }
    }

    public static boolean isEnabled(Context ctx) {
        if (Build.VERSION.SDK_INT < 28) return false;
        SharedPreferences p = prefs(ctx);
        return p.getBoolean(KEY_ENABLED, false)
                && p.contains(KEY_CT)
                && p.contains(KEY_IV)
                && hasKeystoreKey();
    }

    public static boolean isAutoPromptEnabled(Context ctx) {
        return prefs(ctx).getBoolean(KEY_AUTO_PROMPT, true);
    }

    public static void setAutoPromptEnabled(Context ctx, boolean enabled) {
        prefs(ctx).edit().putBoolean(KEY_AUTO_PROMPT, enabled).apply();
    }

    public static boolean hasOfferedSetup(Context ctx) {
        return prefs(ctx).getBoolean(KEY_PROMPTED_ONCE, false);
    }

    public static void markOfferedSetup(Context ctx) {
        prefs(ctx).edit().putBoolean(KEY_PROMPTED_ONCE, true).apply();
    }

    public static void disable(Context ctx) {
        prefs(ctx).edit().remove(KEY_CT).remove(KEY_IV).putBoolean(KEY_ENABLED, false).apply();
        try {
            KeyStore ks = KeyStore.getInstance(KEYSTORE);
            ks.load(null);
            if (ks.containsAlias(KEY_ALIAS)) {
                ks.deleteEntry(KEY_ALIAS);
            }
        } catch (Throwable ignored) {}
    }

    private static boolean hasKeystoreKey() {
        try {
            KeyStore ks = KeyStore.getInstance(KEYSTORE);
            ks.load(null);
            return ks.containsAlias(KEY_ALIAS);
        } catch (Throwable t) {
            return false;
        }
    }

    private static SecretKey generateWrapKey() throws Exception {
        if (Build.VERSION.SDK_INT < 28) throw new UnsupportedOperationException("API 28+ required");
        KeyStore ks = KeyStore.getInstance(KEYSTORE);
        ks.load(null);
        if (ks.containsAlias(KEY_ALIAS)) {
            ks.deleteEntry(KEY_ALIAS);
        }
        KeyGenerator kg = KeyGenerator.getInstance(KeyProperties.KEY_ALGORITHM_AES, KEYSTORE);
        KeyGenParameterSpec.Builder b = new KeyGenParameterSpec.Builder(
                KEY_ALIAS,
                KeyProperties.PURPOSE_ENCRYPT | KeyProperties.PURPOSE_DECRYPT)
                .setKeySize(256)
                .setBlockModes(KeyProperties.BLOCK_MODE_GCM)
                .setEncryptionPaddings(KeyProperties.ENCRYPTION_PADDING_NONE)
                .setUserAuthenticationRequired(true)
                .setInvalidatedByBiometricEnrollment(true);
        if (Build.VERSION.SDK_INT >= 30) {
            b.setUserAuthenticationParameters(0, KeyProperties.AUTH_BIOMETRIC_STRONG);
        }
        kg.init(b.build());
        return kg.generateKey();
    }

    private static SecretKey getWrapKey() throws Exception {
        KeyStore ks = KeyStore.getInstance(KEYSTORE);
        ks.load(null);
        return (SecretKey) ks.getKey(KEY_ALIAS, null);
    }

    /** Prompts user to verify fingerprint and wraps the currently unlocked vault AES key into KeyStore. */
    public static CancellationSignal enable(Activity activity, byte[] rawVaultKey, EnableCallback cb) {
        if (Build.VERSION.SDK_INT < 28) {
            cb.onError(Lang.tr(activity, "Fingerprint unlock requires Android 9.0+", "फ़िंगरप्रिंट अनलॉक के लिए Android 9.0+ ज़रूरी है", "ફિંગરપ્રિન્ટ અનલૉક માટે Android 9.0+ જરૂરી છે"));
            return null;
        }
        if (rawVaultKey == null || rawVaultKey.length != 32) {
            cb.onError(Lang.tr(activity, "Vault must be unlocked first", "पहले वॉल्ट अनलॉक करें", "પહેલાં વૉલ્ટ અનલૉક કરો"));
            return null;
        }
        final byte[] keyCopy = Arrays.copyOf(rawVaultKey, rawVaultKey.length);
        Cipher cipher;
        try {
            SecretKey wrapKey = generateWrapKey();
            cipher = Cipher.getInstance("AES/GCM/NoPadding");
            cipher.init(Cipher.ENCRYPT_MODE, wrapKey);
        } catch (Throwable t) {
            Arrays.fill(keyCopy, (byte) 0);
            disable(activity);
            cb.onError("Could not initialize secure biometrics: " + t.getMessage());
            return null;
        }

        CancellationSignal cancel = new CancellationSignal();
        BiometricPrompt.Builder builder = new BiometricPrompt.Builder(activity)
                .setTitle(Lang.tr(activity, "Enable Fingerprint Unlock", "फ़िंगरप्रिंट अनलॉक चालू करें", "ફિંગરપ્રિન્ટ અનલૉક ચાલુ કરો"))
                .setSubtitle(Lang.tr(activity, "Bind VaultPass key to your biometric sensor", "अपनी कुंजी को फ़िंगरप्रिंट सेंसर से जोड़ें", "તમારી કી ફિંગરપ્રિન્ટ સેન્સર સાથે જોડો"))
                .setNegativeButton(Lang.tr(activity, "Cancel", "रद्द करें", "રદ કરો"), activity.getMainExecutor(), (d, w) -> {
                    Arrays.fill(keyCopy, (byte) 0);
                    disable(activity);
                    cb.onCanceled();
                });
        if (Build.VERSION.SDK_INT >= 30) {
            builder.setAllowedAuthenticators(BiometricManager.Authenticators.BIOMETRIC_STRONG);
        }
        BiometricPrompt prompt = builder.build();
        prompt.authenticate(new BiometricPrompt.CryptoObject(cipher), cancel, activity.getMainExecutor(),
                new BiometricPrompt.AuthenticationCallback() {
                    @Override
                    public void onAuthenticationSucceeded(BiometricPrompt.AuthenticationResult result) {
                        try {
                            BiometricPrompt.CryptoObject co = result == null ? null : result.getCryptoObject();
                            Cipher encCipher = co == null ? null : co.getCipher();
                            if (encCipher == null) throw new IllegalStateException("No cipher");
                            byte[] iv = encCipher.getIV();
                            byte[] ct = encCipher.doFinal(keyCopy);
                            prefs(activity).edit()
                                    .putString(KEY_CT, Base64.encodeToString(ct, Base64.NO_WRAP))
                                    .putString(KEY_IV, Base64.encodeToString(iv, Base64.NO_WRAP))
                                    .putBoolean(KEY_ENABLED, true)
                                    .putBoolean(KEY_PROMPTED_ONCE, true)
                                    .apply();
                            if (!activity.isFinishing() && !activity.isDestroyed()) cb.onEnabled();
                        } catch (Throwable t) {
                            disable(activity);
                            if (!activity.isFinishing() && !activity.isDestroyed()) cb.onError("Failed to save biometric key");
                        } finally {
                            Arrays.fill(keyCopy, (byte) 0);
                        }
                    }

                    @Override
                    public void onAuthenticationError(int errorCode, CharSequence errString) {
                        Arrays.fill(keyCopy, (byte) 0);
                        disable(activity);
                        if (activity.isFinishing() || activity.isDestroyed()) return;
                        if (errorCode == BiometricPrompt.BIOMETRIC_ERROR_USER_CANCELED
                                || errorCode == BiometricPrompt.BIOMETRIC_ERROR_CANCELED) {
                            cb.onCanceled();
                        } else {
                            cb.onError(errString == null ? "Biometric cancelled" : errString.toString());
                        }
                    }
                });
        return cancel;
    }

    /** Prompts fingerprint to unwrap the vault key and decrypt vault.enc in memory. */
    public static CancellationSignal promptUnlock(Activity activity, String subtitle, Callback cb) {
        if (Build.VERSION.SDK_INT < 28 || !isEnabled(activity)) {
            cb.onFallbackToPassword(null);
            return null;
        }
        final String ctB64 = prefs(activity).getString(KEY_CT, null);
        final String ivB64 = prefs(activity).getString(KEY_IV, null);
        if (ctB64 == null || ivB64 == null) {
            disable(activity);
            cb.onFallbackToPassword(null);
            return null;
        }

        Cipher cipher;
        try {
            SecretKey wrapKey = getWrapKey();
            if (wrapKey == null) {
                disable(activity);
                cb.onFallbackToPassword(Lang.tr(activity,
                    "Biometric key reset. Unlock with master password.",
                    "फ़िंगरप्रिंट कुंजी रीसेट हुई। मास्टर पासवर्ड से खोलें।",
                    "ફિંગરપ્રિન્ટ કી રીસેટ થઈ. માસ્ટર પાસવર્ડથી ખોલો."));
                return null;
            }
            byte[] iv = Base64.decode(ivB64, Base64.NO_WRAP);
            cipher = Cipher.getInstance("AES/GCM/NoPadding");
            cipher.init(Cipher.DECRYPT_MODE, wrapKey, new GCMParameterSpec(TAG_BITS, iv));
        } catch (KeyPermanentlyInvalidatedException e) {
            disable(activity);
            cb.onFallbackToPassword(Lang.tr(activity,
                    "Biometrics changed on phone. Unlock with master password & re-enable.",
                    "फ़ोन में फ़िंगरप्रिंट बदले गए। पासवर्ड से खोलकर फिर चालू करें।",
                    "ફોનમાં ફિંગરપ્રિન્ટ બદલાઈ. પાસવર્ડથી ખોલીને ફરી ચાલુ કરો."));
            return null;
        } catch (Throwable t) {
            disable(activity);
            cb.onFallbackToPassword(Lang.tr(activity,
                    "Biometric unlock unavailable. Use master password.",
                    "फ़िंगरप्रिंट अभी उपलब्ध नहीं। पासवर्ड उपयोग करें।",
                    "ફિંગરપ્રિન્ટ અત્યારે ઉપલબ્ધ નથી. પાસવર્ડ વાપરો."));
            return null;
        }

        CancellationSignal cancel = new CancellationSignal();
        BiometricPrompt.Builder builder = new BiometricPrompt.Builder(activity)
                .setTitle(Lang.tr(activity, "Unlock VaultPass", "वॉल्टपास अनलॉक करें", "વૉલ્ટપાસ અનલૉક કરો"))
                .setSubtitle(subtitle == null ? Lang.tr(activity, "Touch fingerprint sensor to unlock", "अनलॉक के लिए फ़िंगरप्रिंट सेंसर छुएँ", "અનલૉક કરવા ફિંગરપ્રિન્ટ સેન્સર સ્પર્શો") : subtitle)
                .setNegativeButton(Lang.tr(activity, "Use Password", "पासवर्ड उपयोग करें", "પાસવર્ડ વાપરો"), activity.getMainExecutor(),
                        (d, w) -> cb.onFallbackToPassword(null));
        if (Build.VERSION.SDK_INT >= 30) {
            builder.setAllowedAuthenticators(BiometricManager.Authenticators.BIOMETRIC_STRONG);
        }
        BiometricPrompt prompt = builder.build();
        prompt.authenticate(new BiometricPrompt.CryptoObject(cipher), cancel, activity.getMainExecutor(),
                new BiometricPrompt.AuthenticationCallback() {
                    @Override
                    public void onAuthenticationSucceeded(BiometricPrompt.AuthenticationResult result) {
                        byte[] rawVaultKey = null;
                        try {
                            BiometricPrompt.CryptoObject co = result == null ? null : result.getCryptoObject();
                            Cipher decCipher = co == null ? null : co.getCipher();
                            if (decCipher == null) throw new IllegalStateException("No cipher");
                            byte[] ct = Base64.decode(ctB64, Base64.NO_WRAP);
                            rawVaultKey = decCipher.doFinal(ct);
                            SecretKey vaultKey = new SecretKeySpec(rawVaultKey, "AES");
                            AppExecutors.CPU.execute(() -> {
                                try {
                                    CryptoStore.UnlockedVault uv = CryptoStore.unlockVaultWithKey(activity, vaultKey);
                                    activity.runOnUiThread(() -> {
                                        if (!activity.isFinishing() && !activity.isDestroyed()) {
                                            cb.onSuccess(uv);
                                        }
                                    });
                                } catch (Exception ex) {
                                    activity.runOnUiThread(() -> {
                                        disable(activity);
                                        if (!activity.isFinishing() && !activity.isDestroyed()) {
                                            cb.onFallbackToPassword(Lang.tr(activity,
                                                    "Stored key outdated. Unlock with master password.",
                                                    "सेव कुंजी पुरानी है। पासवर्ड से अनलॉक करें।",
                                                    "સેવ કી જૂની છે. પાસવર્ડથી અનલૉક કરો."));
                                        }
                                    });
                                }
                            });
                        } catch (Throwable t) {
                            disable(activity);
                            if (!activity.isFinishing() && !activity.isDestroyed()) {
                                cb.onFallbackToPassword(Lang.tr(activity,
                                        "Biometric decrypt failed. Use master password.",
                                        "फ़िंगरप्रिंट डिक्रिप्ट विफल। पासवर्ड उपयोग करें।",
                                        "ફિંગરપ્રિન્ટ ડિક્રિપ્ટ નિષ્ફળ. પાસવર્ડ વાપરો."));
                            }
                        } finally {
                            if (rawVaultKey != null) Arrays.fill(rawVaultKey, (byte) 0);
                        }
                    }

                    @Override
                    public void onAuthenticationError(int errorCode, CharSequence errString) {
                        if (activity.isFinishing() || activity.isDestroyed()) return;
                        if (errorCode == BiometricPrompt.BIOMETRIC_ERROR_USER_CANCELED
                                || errorCode == BiometricPrompt.BIOMETRIC_ERROR_CANCELED) {
                            cb.onFallbackToPassword(null);
                        } else {
                            cb.onError(errString == null ? "Biometric error" : errString.toString());
                        }
                    }
                });
        return cancel;
    }
}
