package com.vaultpass.app;

import android.animation.AnimatorSet;
import android.animation.ObjectAnimator;
import android.animation.ValueAnimator;
import android.app.Activity;
import android.app.AlertDialog;
import android.content.Intent;
import android.content.res.ColorStateList;
import android.graphics.Color;
import android.graphics.Typeface;
import android.graphics.drawable.RippleDrawable;
import android.net.Uri;
import android.os.Bundle;
import android.os.CancellationSignal;
import android.os.Handler;
import android.os.Looper;
import android.text.Editable;
import android.text.InputType;
import android.text.SpannableString;
import android.text.Spanned;
import android.text.TextUtils;
import android.text.TextWatcher;
import android.text.style.ForegroundColorSpan;
import android.text.style.RelativeSizeSpan;
import android.util.TypedValue;
import android.view.Gravity;
import android.view.HapticFeedbackConstants;
import android.view.View;
import android.view.ViewGroup;
import android.view.inputmethod.EditorInfo;
import android.widget.Button;
import android.widget.EditText;
import android.widget.FrameLayout;
import android.widget.HorizontalScrollView;
import android.widget.ImageButton;
import android.widget.ImageView;
import android.widget.LinearLayout;
import android.widget.ScrollView;
import android.widget.SeekBar;
import android.widget.Switch;
import android.widget.TextView;

import java.io.ByteArrayOutputStream;
import java.io.InputStream;
import java.io.OutputStream;
import java.nio.charset.StandardCharsets;
import java.text.SimpleDateFormat;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.Date;
import java.util.HashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;

/**
 * VaultPass 4.0 — iPhone 18 Pro Max Liquid Glass Redesign.
 * Translucent smoked Liquid Glass panels over a living caustic aurora backdrop,
 * floating capsule glass dock, circular frosted glass PIN pad, streamlined zero-bloat Settings,
 * Google & Chrome Autofill, and E2EE v3 local encryption.
 */
public class MainActivity extends Activity {
    private static final int REQ_EXPORT_BACKUP = 201;
    private static final int REQ_IMPORT_BACKUP = 202;
    private static final int REQ_POST_NOTIF = 203;
    private static final int REQ_PICK_GOOGLE_FIRST_RUN = 204;
    private static final int REQ_IMPORT_CSV = 205;
    private static final int MAX_BACKUP_BYTES = 10 * 1024 * 1024;
    private static final int SORT_AZ = 0;
    private static final int SORT_RECENT = 1;
    private static final int SORT_CARDS = 2;

    private static final int TAB_VAULT = 0;
    private static final int TAB_GEN = 1;
    private static final int TAB_SETTINGS = 2;

    private static final int SCREEN_NONE = 0;
    private static final int SCREEN_CREATE = 1;
    private static final int SCREEN_UNLOCK = 2;
    private static final int SCREEN_WORKSPACE = 3;
    private static final int SCREEN_SPLASH = 4;
    private static final int SCREEN_ONBOARD = 5;
    private static final int SCREEN_GOOGLE_GATE = 6;
    private boolean skippedGoogleGate = false;
    private int selectedMasterLen = 8;

    private static final int HEALTH_ALL = 0;
    private static final int HEALTH_WEAK = 1;
    private static final int HEALTH_REUSED = 2;
    private static final int HEALTH_PINNED = 3;

    private int shownScreen = SCREEN_NONE;
    private int activeTab = TAB_VAULT;
    private int healthFilter = HEALTH_ALL;
    private String searchQuery = "";
    private boolean splashShownOnce = false;
    private boolean confettiShown100 = false;
    private FrameLayout workspaceAmbientHost;
    private TextView homeListHeaderTitle;
    private TextView homeProfileOrb;
    private ImageView homeProfilePhoto;

    // Persistent workspace shell
    private FrameLayout tabHost;
    private View navPill;
    private LinearLayout[] navItems;
    private ImageView[] navIcons;
    private TextView[] navLabels;
    private ImageButton dockAddOrb;

    // Live Home (Vault) Command Deck refs (v1.4.0 — balanced spacing & zero circular score ring on Home)
    private TextView homeGreetingSub;
    private TextView homeMetricTotal;
    private TextView homeMetricPinned;
    private TextView homeMetricRisk;
    private TextView homeHealthPctTv;
    private AnimHelper.StrengthBarView homeHealthLinearBar;
    private LinearLayout homeAlertBanner;
    private LinearLayout homeCardsSection;
    private LinearLayout homeCardsStrip;
    private LinearLayout homePinnedSection;
    private LinearLayout homePinnedStrip;
    private LinearLayout healthFilterBanner;
    private TextView homeSortPill;
    private int sortMode = SORT_AZ;
    private TextView homeListCountPill;
    private LinearLayout listCard;
    private LinearLayout listContainer;
    private VaultEntry undoDeletedEntry = null;
    private View activeUndoBar = null;
    private final Runnable clearUndoTask = () -> {
        undoDeletedEntry = null;
        dismissUndoBar();
    };
    private boolean lastListAnimated = false;
    private boolean bioPromptQueuedThisRun = false;
    private boolean forceBioSheetFromNotif = false;

    // Live Settings refs (100% Reference-Matched Grouped Settings)
    private TextView settingsProfileOrb;
    private ImageView settingsProfilePhoto;
    private TextView settingsProfileTitle;
    private TextView settingsProfileSub;
    private TextView settingsAutoLockVal;
    private TextView settingsThemeVal;
    private TextView settingsFontVal;
    private TextView settingsLangVal;
    private TextView settingsAboutSub;
    private Switch settingsClipSw;
    private Switch settingsSecAlertSw;
    private LinearLayout settingsSearchBar;
    private EditText settingsSearchEt;
    private String settingsSearchQuery = "";
    private final List<SettingsSectionRef> settingsSections = new ArrayList<>();
    private TextView settingsEmptySearchTv;
    private boolean settingsSuppressSwitch = false;
    private boolean unlockForcePassword = false;
    private SecurityShield.DeviceReport cachedDeviceReport;

    private static final class SettingsRowRef {
        final View rowView;
        final View dividerBefore;
        final String searchBlob;
        SettingsRowRef(View rowView, View dividerBefore, String searchBlob) {
            this.rowView = rowView;
            this.dividerBefore = dividerBefore;
            this.searchBlob = searchBlob == null ? "" : searchBlob.toLowerCase(Locale.ROOT);
        }
    }

    private static final class SettingsSectionRef {
        final View headerView;
        final View cardView;
        final List<SettingsRowRef> rows = new ArrayList<>();
        SettingsSectionRef(View headerView, View cardView) {
            this.headerView = headerView;
            this.cardView = cardView;
        }
    }

    // Generator state (defaults to 16 so the active preset pill glows on first open)
    private int genLength = 16;
    private boolean genUpper = true, genLower = true, genDigits = true, genSymbols = true, genNoAmb = true;
    private String currentGenPw = "";

    // Animations & tickers
    private AnimatorSet haloAnim;
    private FrameLayout unlockFxHost;
    private View unlockShieldRef;
    private boolean unlockTransitioning = false;
    private int lastHealthScore = -1;
    private CancellationSignal bioCancel;
    private boolean autoBioAttemptedThisLock = false;
    private boolean backupRemindChecked = false;
    private final Handler searchHandler = new Handler(Looper.getMainLooper());
    private final Runnable debouncedSearchTask = () -> {
        if (!isFinishing() && !isDestroyed() && shownScreen == SCREEN_WORKSPACE
                && VaultSession.isUnlocked(this) && activeTab == TAB_VAULT) {
            refreshVaultList(false);
        }
    };
    private final Handler updateScanHandler = new Handler(Looper.getMainLooper());
    private final Runnable updateScanTicker = new Runnable() {
        @Override public void run() {
            if (isFinishing() || isDestroyed()) return;
            UpdateManager.maybeAutoCheck(MainActivity.this);
            updateScanHandler.postDelayed(this, UpdateManager.AUTO_SCAN_INTERVAL_MS);
        }
    };

    @Override
    protected void attachBaseContext(android.content.Context newBase) {
        super.attachBaseContext(ThemeTokens.wrapFontContext(newBase));
    }

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        if (savedInstanceState != null) {
            splashShownOnce = savedInstanceState.getBoolean("vp_splash_done", false);
            activeTab = savedInstanceState.getInt("vp_active_tab", TAB_VAULT);
        }
        ThemeTokens.sync(this);
        ThemeTokens.applySystemBars(this);
        UiHelper.applySecureFlag(this);
        NotificationHelper.ensureChannels(this);
        UpdateManager.cleanupCachedApk(this);
        syncScreen(true);
        handleUpdateIntent(getIntent());
        UpdateManager.maybeShowWhatsNewPopup(this);
    }

    @Override
    protected void onSaveInstanceState(Bundle outState) {
        super.onSaveInstanceState(outState);
        outState.putBoolean("vp_splash_done", splashShownOnce);
        outState.putInt("vp_active_tab", activeTab);
    }

    @Override
    protected void onNewIntent(Intent intent) {
        super.onNewIntent(intent);
        setIntent(intent);
        handleUpdateIntent(intent);
    }

    private void handleUpdateIntent(Intent intent) {
        if (intent == null) return;
        if (intent.getBooleanExtra(NotificationHelper.EXTRA_OPEN_UPDATE, false)) {
            intent.removeExtra(NotificationHelper.EXTRA_OPEN_UPDATE);
            UpdateManager.UpdateInfo cached = UpdateManager.getCachedUpdate(this);
            if (cached != null) UpdateManager.showUpdateDialog(this, cached);
        }
        if (intent.getBooleanExtra(NotificationHelper.EXTRA_OPEN_BIO_SETUP, false)) {
            intent.removeExtra(NotificationHelper.EXTRA_OPEN_BIO_SETUP);
            forceBioSheetFromNotif = true;
            if (VaultSession.isUnlocked(this) && shownScreen == SCREEN_WORKSPACE) {
                forceBioSheetFromNotif = false;
                tabHost.postDelayed(this::showBiometricSetupSheet, 240L);
            }
        }
    }

    @Override
    protected void onResume() {
        super.onResume();
        ThemeTokens.sync(this);
        ThemeTokens.applySystemBars(this);
        UiHelper.applySecureFlag(this);
        cachedDeviceReport = SecurityShield.inspectDevice(this);
        syncScreen(false);
        updateScanHandler.removeCallbacks(updateScanTicker);
        updateScanHandler.postDelayed(updateScanTicker, UpdateManager.INITIAL_CHECK_DELAY_MS);
    }

    @Override
    protected void onPause() {
        updateScanHandler.removeCallbacks(updateScanTicker);
        cancelBio();
        super.onPause();
    }

    @Override
    protected void onDestroy() {
        searchHandler.removeCallbacks(debouncedSearchTask);
        searchHandler.removeCallbacks(clearUndoTask);
        undoDeletedEntry = null;
        dismissUndoBar();
        updateScanHandler.removeCallbacks(updateScanTicker);
        cancelHalo();
        cancelBio();
        super.onDestroy();
    }

    private void cancelBio() {
        if (bioCancel != null) { bioCancel.cancel(); bioCancel = null; }
    }

    private void cancelHalo() {
        if (haloAnim != null) { haloAnim.cancel(); haloAnim = null; }
    }

    private void syncScreen(boolean forceBuild) {
        if (!splashShownOnce && AnimHelper.motionEnabled(this)) {
            splashShownOnce = true;
            shownScreen = SCREEN_SPLASH;
            showSplashScreen();
            return;
        }
        splashShownOnce = true;
        int needed;
        if (!CryptoStore.vaultExists(this)) {
            if (!ThemeTokens.isOnboarded(this)) {
                needed = SCREEN_ONBOARD;
            } else if (ThemeTokens.getProfileEmail(this).isEmpty() && !skippedGoogleGate) {
                needed = SCREEN_GOOGLE_GATE;
            } else {
                needed = SCREEN_CREATE;
            }
        } else {
            needed = !VaultSession.isUnlocked(this) ? SCREEN_UNLOCK : SCREEN_WORKSPACE;
        }

        if (!forceBuild && needed == shownScreen) {
            if (needed == SCREEN_WORKSPACE) refreshLiveStatus();
            return;
        }
        cancelHalo();
        cancelBio();
        shownScreen = needed;
        if (needed == SCREEN_ONBOARD) {
            showOnboardingScreen();
        } else if (needed == SCREEN_GOOGLE_GATE) {
            showGoogleGateScreen();
        } else if (needed == SCREEN_CREATE) {
            showCreateVaultScreen();
        } else if (needed == SCREEN_UNLOCK) {
            autoBioAttemptedThisLock = false;
            unlockForcePassword = false;
            showUnlockScreen();
        } else {
            autoBioAttemptedThisLock = false;
            buildWorkspaceShell();
            switchTab(activeTab, 0, true);
        }
    }

    // ==================== 4.1 SPLASH (<580ms Animated Boot) ====================
    private void showSplashScreen() {
        FrameLayout center = new FrameLayout(this);
        int sz = UiHelper.dp(this, 160);
        FrameLayout hero = new FrameLayout(this);
        hero.addView(new AnimHelper.RadarPulseView(this, UiHelper.ACCENT),
                new FrameLayout.LayoutParams(sz, sz, Gravity.CENTER));
        AnimHelper.OrbitRingView ring = new AnimHelper.OrbitRingView(this);
        hero.addView(ring, new FrameLayout.LayoutParams(UiHelper.dp(this, 112), UiHelper.dp(this, 112), Gravity.CENTER));
        FrameLayout med = new FrameLayout(this);
        med.setBackground(UiHelper.liquidGlass(this, UiHelper.SURFACE, UiHelper.SURFACE_ELEVATED,
                UiHelper.isDark() ? 0x44FFFFFF : 0xFFFFFFFF, UiHelper.ACCENT, 26));
        ImageView logo = new ImageView(this);
        logo.setImageResource(R.drawable.ic_shield);
        med.addView(logo, new FrameLayout.LayoutParams(UiHelper.dp(this, 48), UiHelper.dp(this, 48), Gravity.CENTER));
        hero.addView(med, new FrameLayout.LayoutParams(UiHelper.dp(this, 82), UiHelper.dp(this, 82), Gravity.CENTER));
        center.addView(hero, new FrameLayout.LayoutParams(sz, sz, Gravity.CENTER));

        med.setScaleX(0.85f);
        med.setScaleY(0.85f);
        med.setAlpha(0f);
        med.animate().scaleX(1f).scaleY(1f).alpha(1f).setDuration(380)
                .setInterpolator(AnimHelper.EASE_SPRING).start();
        AnimHelper.spinOnce(ring, 360f, 520);

        FrameLayout host = wrapWithAmbient(center);
        setContentView(host);
        host.postDelayed(() -> {
            if (isFinishing() || isDestroyed()) return;
            syncScreen(true);
        }, 540L);
    }

    // ==================== 4.2 ONBOARDING (3 Parallax Slides + Expanding Dots) ====================
    private void showOnboardingScreen() {
        boolean hi = Lang.isHindi(this);
        boolean gu = Lang.isGujarati(this);
        LinearLayout root = new LinearLayout(this);
        root.setOrientation(LinearLayout.VERTICAL);
        UiHelper.applySystemBarInsets(root, true);

        LinearLayout topBar = new LinearLayout(this);
        topBar.setGravity(Gravity.END);
        topBar.setPadding(UiHelper.dp(this, 16), UiHelper.dp(this, 10), UiHelper.dp(this, 16), 0);
        Button skip = UiHelper.pillButton(this, gu ? "છોડો" : (hi ? "छोड़ें" : "Skip"), UiHelper.TEXT_SEC,
                UiHelper.rippleRect(Color.TRANSPARENT, 0, 0, this, 12), 14, 12);
        skip.setOnClickListener(v -> {
            ThemeTokens.markOnboarded(this);
            syncScreen(true);
        });
        topBar.addView(skip, new LinearLayout.LayoutParams(ViewGroup.LayoutParams.WRAP_CONTENT, UiHelper.dp(this, 44)));
        root.addView(topBar);

        String[] titles = gu
                ? new String[]{"ઝીરો-નૉલેજ વૉલ્ટ", "દરેક એપ અને Chrome માં Autofill", "ઑફલાઇન બેકઅપ અને E2E શેર"}
                : (hi
                    ? new String[]{"ज़िरो-नॉलेज वॉल्ट", "हर ऐप और Chrome में Autofill", "ऑफ़लाइन बैकअप और E2E शेयर"}
                    : new String[]{"Zero-Knowledge Vault", "Autofill Everywhere", "Offline Backups & E2E Share"});
        String[] descs = gu
                ? new String[]{
                        "તમારા પાસવર્ડ ફક્ત ફોનમાં જ AES-256-GCM થી સુરક્ષિત રહે છે. કોઈ ક્લાઉડ નહીં, કોઈ ટ્રેકિંગ નહીં.",
                        "Gmail, YouTube, Chrome અને બધી એપ્સમાં ફિંગરપ્રિન્ટથી ઝડપી સુરક્ષિત ઓટોફિલ.",
                        "એન્ક્રિપ્ટેડ .json બેકઅપ લો અથવા એક લૉગિનને VP-E2E:v1 કોડથી શેર કરો."}
                : (hi
                    ? new String[]{
                            "आपके पासवर्ड सिर्फ़ फ़ोन पर AES-256-GCM से सुरक्षित रहते हैं। कोई क्लाउड नहीं, कोई ट्रैकिंग नहीं।",
                            "Gmail, YouTube, Chrome और सभी ऐप्स में फ़िंगरप्रिंट से तुरंत सुरक्षित ऑटोफ़िल।",
                            "एन्क्रिप्टेड .json बैकअप एक्सपोर्ट करें या एक लॉगिन को VP-E2E:v1 कोड से शेयर करें।"}
                    : new String[]{
                            "Encrypted strictly on device with AES-256-GCM + 600K PBKDF2 + StrongBox/TEE. Zero cloud, zero tracking.",
                            "Auto-fill Chrome, Gmail, YouTube and native apps smoothly with Fingerprint security.",
                            "Export encrypted .json backups or share individual logins safely as VP-E2E:v1 packets."});
        int[] icons = {R.drawable.ic_shield, R.drawable.ic_fingerprint, R.drawable.ic_key};
        int[] colors = {UiHelper.ACCENT, UiHelper.OK, UiHelper.INDIGO};

        final int screenW = getResources().getDisplayMetrics().widthPixels;
        HorizontalScrollView pager = new HorizontalScrollView(this);
        pager.setHorizontalScrollBarEnabled(false);
        LinearLayout track = new LinearLayout(this);
        track.setOrientation(LinearLayout.HORIZONTAL);
        final View[] heroArt = new View[3];
        for (int i = 0; i < 3; i++) {
            LinearLayout page = new LinearLayout(this);
            page.setOrientation(LinearLayout.VERTICAL);
            page.setGravity(Gravity.CENTER);
            page.setPadding(UiHelper.dp(this, 28), UiHelper.dp(this, 16), UiHelper.dp(this, 28), UiHelper.dp(this, 16));

            FrameLayout artHost = new FrameLayout(this);
            artHost.addView(new AnimHelper.RadarPulseView(this, colors[i]),
                    new FrameLayout.LayoutParams(UiHelper.dp(this, 168), UiHelper.dp(this, 168), Gravity.CENTER));
            FrameLayout orb = new FrameLayout(this);
            orb.setBackground(UiHelper.liquidGlass(this, UiHelper.SURFACE, UiHelper.SURFACE_ELEVATED,
                    UiHelper.isDark() ? 0x42FFFFFF : 0xFFFFFFFF, colors[i], 44));
            ImageView iv = new ImageView(this);
            iv.setImageResource(icons[i]);
            if (i != 0) iv.setColorFilter(colors[i]);
            orb.addView(iv, new FrameLayout.LayoutParams(UiHelper.dp(this, 48), UiHelper.dp(this, 48), Gravity.CENTER));
            artHost.addView(orb, new FrameLayout.LayoutParams(UiHelper.dp(this, 92), UiHelper.dp(this, 92), Gravity.CENTER));
            heroArt[i] = artHost;
            page.addView(artHost, new LinearLayout.LayoutParams(UiHelper.dp(this, 168), UiHelper.dp(this, 168)));

            TextView tTv = UiHelper.label(this, titles[i], 26, UiHelper.TEXT, true);
            tTv.setGravity(Gravity.CENTER);
            tTv.setLetterSpacing(-0.025f);
            page.addView(tTv, UiHelper.lpMatchWrap(this, 22, 10));

            TextView dTv = UiHelper.label(this, descs[i], 15, UiHelper.TEXT_SEC, false);
            dTv.setGravity(Gravity.CENTER);
            dTv.setLineSpacing(UiHelper.dp(this, 4), 1f);
            page.addView(dTv);
            track.addView(page, new LinearLayout.LayoutParams(screenW, ViewGroup.LayoutParams.MATCH_PARENT));
        }
        pager.addView(track);
        root.addView(pager, new LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, 0, 1f));

        // Expanding dots indicator
        LinearLayout dotsRow = new LinearLayout(this);
        dotsRow.setGravity(Gravity.CENTER);
        final View[] obDots = new View[3];
        for (int i = 0; i < 3; i++) {
            View d = new View(this);
            d.setBackground(UiHelper.roundRect(i == 0 ? UiHelper.ACCENT : UiHelper.STROKE_BRIGHT, 0, 0, this, 4));
            LinearLayout.LayoutParams dlp = new LinearLayout.LayoutParams(UiHelper.dp(this, i == 0 ? 26 : 8), UiHelper.dp(this, 8));
            if (i > 0) dlp.setMarginStart(UiHelper.dp(this, 8));
            dotsRow.addView(d, dlp);
            obDots[i] = d;
        }
        root.addView(dotsRow, UiHelper.lpMatchWrap(this, 6, 18));

        final int[] curPage = {0};
        Button primary = UiHelper.primaryButton(this, Lang.tr(this, "Get Started", "शुरू करें", "શરૂ કરો"));
        Runnable updateDots = () -> {
            for (int i = 0; i < 3; i++) {
                boolean on = i == curPage[0];
                obDots[i].setBackground(UiHelper.roundRect(on ? UiHelper.ACCENT : UiHelper.STROKE_BRIGHT, 0, 0, this, 4));
                ViewGroup.LayoutParams lp = obDots[i].getLayoutParams();
                lp.width = UiHelper.dp(this, on ? 26 : 8);
                obDots[i].setLayoutParams(lp);
            }
            primary.setText(curPage[0] < 2
                    ? Lang.tr(this, "Next →", "आगे →", "આગળ →")
                    : Lang.tr(this, "Get Started", "शुरू करें", "શરૂ કરો"));
        };
        updateDots.run();

        pager.setOnScrollChangeListener((v, sx, sy, osx, osy) -> {
            if (screenW <= 0) return;
            float frac = sx / (float) screenW;
            int idx = Math.max(0, Math.min(2, Math.round(frac)));
            if (idx != curPage[0]) { curPage[0] = idx; updateDots.run(); }
            if (AnimHelper.motionEnabled(this)) {
                for (int i = 0; i < 3; i++) {
                    float dist = i - frac;
                    heroArt[i].setTranslationX(dist * UiHelper.dp(this, 36));
                    heroArt[i].setScaleX(Math.max(0.84f, 1f - Math.abs(dist) * 0.14f));
                    heroArt[i].setScaleY(Math.max(0.84f, 1f - Math.abs(dist) * 0.14f));
                }
            }
        });
        // Snap smoothly to nearest slide when user releases finger
        pager.setOnTouchListener((v, ev) -> {
            int action = ev.getActionMasked();
            if (action == android.view.MotionEvent.ACTION_UP || action == android.view.MotionEvent.ACTION_CANCEL) {
                pager.post(() -> {
                    int nearest = Math.max(0, Math.min(2, Math.round(pager.getScrollX() / (float) Math.max(1, screenW))));
                    pager.smoothScrollTo(nearest * screenW, 0);
                });
            }
            return false;
        });

        LinearLayout footer = new LinearLayout(this);
        footer.setOrientation(LinearLayout.VERTICAL);
        footer.setPadding(UiHelper.dp(this, 22), 0, UiHelper.dp(this, 22), UiHelper.dp(this, 26));
        primary.setOnClickListener(v -> {
            if (curPage[0] < 2) {
                pager.smoothScrollTo((curPage[0] + 1) * screenW, 0);
            } else {
                ThemeTokens.markOnboarded(this);
                syncScreen(true);
            }
        });
        footer.addView(primary, UiHelper.lpMatchWrap(this, 0, 10));

        Button restore = UiHelper.secondaryButton(this, hi ? "बैकअप रिस्टोर करें" : "Restore Backup");
        restore.setOnClickListener(v -> {
            ThemeTokens.markOnboarded(this);
            startImportBackup();
        });
        footer.addView(restore);
        root.addView(footer);

        setContentView(wrapWithAmbient(root));
    }

    private void refreshLiveStatus() {
        if (activeTab == TAB_VAULT) {
            refreshVaultList(false);
        } else if (activeTab == TAB_SETTINGS) {
            syncSettingsProfileCard();
            if (settingsAutoLockVal != null) {
                settingsAutoLockVal.setText(shortLockLabel(VaultSession.getLockMinutes(this)));
            }
            if (settingsThemeVal != null) settingsThemeVal.setText(ThemeTokens.themeLabel(this));
            if (settingsFontVal != null) settingsFontVal.setText(ThemeTokens.fontSizeLabel(this));
            if (settingsLangVal != null) settingsLangVal.setText(Lang.langLabel(this));
            if (settingsAboutSub != null) {
                settingsAboutSub.setText(Lang.tr(this, "Version ", "संस्करण ", "વર્ઝન ")
                        + UpdateManager.installedVersionName(this));
            }
            settingsSuppressSwitch = true;
            if (settingsClipSw != null) settingsClipSw.setChecked(VaultSession.isAutoClearClipboardEnabled(this));
            if (settingsSecAlertSw != null) settingsSecAlertSw.setChecked(NotificationHelper.isSecurityAlertsEnabled(this));
            settingsSuppressSwitch = false;
            refreshBackupRowState();
        }
    }

    // ==================== AMBIENT BACKDROP & HERO SHIELD ====================
    private FrameLayout wrapWithAmbient(View foreground) {
        FrameLayout host = new FrameLayout(this);
        host.setBackgroundColor(UiHelper.BG);
        host.addView(new AnimHelper.LiquidAuroraView(this),
                new FrameLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.MATCH_PARENT));
        host.addView(new AnimHelper.AmbientParticlesView(this),
                new FrameLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.MATCH_PARENT));
        foreground.setBackgroundColor(Color.TRANSPARENT);
        host.addView(foreground,
                new FrameLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.MATCH_PARENT));
        return host;
    }

    private void triggerUnlockSuccess(CryptoStore.UnlockedVault uv) {
        if (unlockTransitioning || isFinishing() || isDestroyed()) return;
        unlockTransitioning = true;
        cancelBio();
        if (unlockFxHost != null) {
            float cx = unlockFxHost.getWidth() / 2f;
            float cy = unlockFxHost.getHeight() * 0.30f;
            if (unlockShieldRef != null && unlockShieldRef.isAttachedToWindow()) {
                int[] hLoc = new int[2];
                int[] sLoc = new int[2];
                unlockFxHost.getLocationInWindow(hLoc);
                unlockShieldRef.getLocationInWindow(sLoc);
                cx = (sLoc[0] - hLoc[0]) + unlockShieldRef.getWidth() / 2f;
                cy = (sLoc[1] - hLoc[1]) + unlockShieldRef.getHeight() / 2f;
                AnimHelper.pulseSuccess(unlockShieldRef);
            }
            AnimHelper.fireShockwave(unlockFxHost, UiHelper.OK, cx, cy, 260);
            unlockFxHost.postDelayed(() -> {
                unlockTransitioning = false;
                if (isFinishing() || isDestroyed()) return;
                VaultSession.setUnlocked(uv);
                lastListAnimated = false;
                syncScreen(false);
            }, 220);
        } else {
            unlockTransitioning = false;
            VaultSession.setUnlocked(uv);
            lastListAnimated = false;
            syncScreen(false);
        }
    }

    private FrameLayout buildHeroShield(int containerDp, int shieldDp) {
        FrameLayout hero = new FrameLayout(this);
        int size = UiHelper.dp(this, containerDp);
        AnimHelper.AuroraHaloView halo = new AnimHelper.AuroraHaloView(this);
        hero.addView(halo, new FrameLayout.LayoutParams(size, size, Gravity.CENTER));
        if (BiometricStore.isEnabled(this)) {
            hero.addView(new AnimHelper.RadarPulseView(this, UiHelper.ACCENT),
                    new FrameLayout.LayoutParams(size, size, Gravity.CENTER));
        }
        AnimHelper.OrbitRingView orbit = new AnimHelper.OrbitRingView(this);
        hero.addView(orbit, new FrameLayout.LayoutParams(size, size, Gravity.CENTER));
        int medDp = shieldDp + 28;
        FrameLayout medallion = new FrameLayout(this);
        medallion.setBackground(UiHelper.liquidGlass(this, UiHelper.SURFACE, UiHelper.SURFACE_ELEVATED,
                UiHelper.isDark() ? 0x4AFFFFFF : 0xFFFFFFFF, UiHelper.STROKE_BRIGHT, medDp / 2));
        ImageView logo = new ImageView(this);
        logo.setImageResource(R.drawable.ic_shield);
        medallion.addView(logo, new FrameLayout.LayoutParams(
                UiHelper.dp(this, shieldDp), UiHelper.dp(this, shieldDp), Gravity.CENTER));
        hero.addView(medallion, new FrameLayout.LayoutParams(
                UiHelper.dp(this, medDp), UiHelper.dp(this, medDp), Gravity.CENTER));
        unlockShieldRef = medallion;
        haloAnim = AnimHelper.startBreathing(halo, 0.86f, 1.18f, 2600);
        AnimHelper.entranceRise(medallion, 0, 14, 0.78f);
        AnimHelper.entranceRise(orbit, 60, 0, 0.72f);
        LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(size, size);
        lp.gravity = Gravity.CENTER_HORIZONTAL;
        hero.setLayoutParams(lp);
        return hero;
    }

    // ==================== FIRST-RUN STEP 1: GOOGLE (GMAIL) ACCOUNT SELECTION ====================
    private void showGoogleGateScreen() {
        LinearLayout root = new LinearLayout(this);
        root.setOrientation(LinearLayout.VERTICAL);
        UiHelper.applySystemBarInsets(root, true);

        ScrollView scroll = new ScrollView(this);
        scroll.setFillViewport(true);
        LinearLayout box = new LinearLayout(this);
        box.setOrientation(LinearLayout.VERTICAL);
        box.setGravity(Gravity.CENTER_VERTICAL);
        box.setPadding(UiHelper.dp(this, 22), UiHelper.dp(this, 36), UiHelper.dp(this, 22), UiHelper.dp(this, 32));
        scroll.addView(box);
        root.addView(scroll, new LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.MATCH_PARENT));

        box.addView(buildHeroShield(108, 54));

        TextView title = UiHelper.label(this,
                Lang.tr(this, "Sign in with Google", "Google से लॉगिन करें", "Google થી લૉગિન કરો"),
                26, UiHelper.TEXT, true);
        title.setGravity(Gravity.CENTER);
        title.setLetterSpacing(-0.025f);
        box.addView(title, UiHelper.lpMatchWrap(this, 10, 6));

        TextView sub = UiHelper.label(this,
                Lang.tr(this,
                        "Step 1 of 2 · Select your real Gmail account signed into this phone before creating your Master Password.",
                        "चरण 1/2 · मास्टर पासवर्ड बनाने से पहले अपने फ़ोन का असली Gmail खाता चुनें।",
                        "પગલું 1/2 · માસ્ટર પાસવર્ડ બનાવતા પહેલાં તમારા ફોનનું સાચું Gmail ખાતું પસંદ કરો."),
                14, UiHelper.TEXT_SEC, false);
        sub.setGravity(Gravity.CENTER);
        sub.setLineSpacing(UiHelper.dp(this, 3), 1f);
        box.addView(sub, UiHelper.lpMatchWrap(this, 0, 24));

        LinearLayout card = UiHelper.card(this, UiHelper.SURFACE, UiHelper.STROKE, 22, 20);
        Button pickBtn = UiHelper.primaryButton(this,
                Lang.tr(this, "Continue with Google (Gmail)", "Google खाते से आगे बढ़ें", "Google ખાતાથી આગળ વધો"));
        pickBtn.setOnClickListener(v -> {
            VaultApp.suppressNextBackgroundLock();
            try {
                Intent pick = android.accounts.AccountManager.newChooseAccountIntent(
                        null, null, new String[]{"com.google"}, null, null, null, null);
                startActivityForResult(pick, REQ_PICK_GOOGLE_FIRST_RUN);
            } catch (Throwable t) {
                VaultApp.clearSuppressedLock();
                UiHelper.toast(this, Lang.tr(this,
                        "No Google account picker found on this phone",
                        "इस फ़ोन पर Google खाता चुनने की सुविधा नहीं है",
                        "આ ફોનમાં Google ખાતું પસંદ કરવાની સુવિધા નથી"));
            }
        });
        card.addView(pickBtn, UiHelper.lpMatchWrap(this, 0, 12));

        TextView note = UiHelper.label(this,
                Lang.tr(this,
                        "Detects Gmail accounts locally via Android AccountManager. Never uploads passwords or unlocks your vault.",
                        "Android द्वारा फ़ोन का Gmail खाता लोकल रूप से चुना जाता है। पासवर्ड कभी ऑनलाइन नहीं जाते।",
                        "Android દ્વારા ફોનનું Gmail ખાતું લોકલ રીતે પસંદ થાય છે. પાસવર્ડ ક્યારેય ઓનલાઇન જતા નથી."),
                12, UiHelper.TEXT_MUTED, false);
        note.setGravity(Gravity.CENTER);
        note.setLineSpacing(UiHelper.dp(this, 2), 1f);
        card.addView(note);
        box.addView(card, UiHelper.lpMatchWrap(this, 0, 14));
        AnimHelper.entranceRise(card, 90, 14, 0.97f);

        Button skipBtn = UiHelper.secondaryButton(this,
                Lang.tr(this, "No Google account? Continue offline", "Google खाता नहीं? ऑफ़लाइन जारी रखें", "Google ખાતું નથી? ઑફલાઇન ચાલુ રાખો"));
        skipBtn.setOnClickListener(v -> {
            skippedGoogleGate = true;
            syncScreen(true);
        });
        box.addView(skipBtn, UiHelper.lpMatchWrap(this, 0, 8));

        Button restore = UiHelper.pillButton(this,
                Lang.tr(this, "Restore Encrypted Backup", "एन्क्रिप्टेड बैकअप रिस्टोर करें", "એન્ક્રિપ્ટેડ બેકઅપ પાછું લાવો"),
                UiHelper.ACCENT_LIGHT, UiHelper.rippleRect(Color.TRANSPARENT, 0, 0, this, 12), 13, 14);
        restore.setOnClickListener(v -> startImportBackup());
        LinearLayout.LayoutParams rlp = new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.WRAP_CONTENT, UiHelper.dp(this, 42));
        rlp.gravity = Gravity.CENTER_HORIZONTAL;
        box.addView(restore, rlp);

        unlockFxHost = wrapWithAmbient(root);
        setContentView(unlockFxHost);
    }

    // ==================== CREATE VAULT ====================
    private void showCreateVaultScreen() {
        unlockTransitioning = false;
        LinearLayout root = new LinearLayout(this);
        root.setOrientation(LinearLayout.VERTICAL);
        UiHelper.applySystemBarInsets(root, true);

        ScrollView scroll = new ScrollView(this);
        LinearLayout box = new LinearLayout(this);
        box.setOrientation(LinearLayout.VERTICAL);
        box.setPadding(UiHelper.dp(this, 22), UiHelper.dp(this, 40), UiHelper.dp(this, 22), UiHelper.dp(this, 32));
        scroll.addView(box);
        root.addView(scroll, new LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.MATCH_PARENT));

        box.addView(buildHeroShield(108, 56));

        TextView title = UiHelper.label(this, Lang.tr(this, "VaultPass", "वॉल्टपास", "વૉલ્ટપાસ"), 28, UiHelper.TEXT, true);
        title.setLetterSpacing(-0.03f);
        title.setGravity(Gravity.CENTER);
        box.addView(title, UiHelper.lpMatchWrap(this, 4, 4));

        LinearLayout pillWrap = new LinearLayout(this);
        pillWrap.setGravity(Gravity.CENTER);
        pillWrap.addView(UiHelper.badge(this,
                Lang.tr(this, "E2EE v4 · ZERO-CLOUD", "E2EE v4 · केवल डिवाइस पर", "E2EE v4 · ફક્ત ફોનમાં"),
                UiHelper.ACCENT_LIGHT, 0x2622D3EE, 0x5538BDF8));
        box.addView(pillWrap, UiHelper.lpMatchWrap(this, 0, 12));

        TextView sub = UiHelper.label(this,
                Lang.tr(this, "Encrypted password manager & autofill", "सुरक्षित पासवर्ड मैनेजर और ऑटोफ़िल", "સુરક્ષિત પાસવર્ડ મેનેજર અને ઓટોફિલ"),
                14, UiHelper.TEXT_SEC, false);
        sub.setGravity(Gravity.CENTER);
        box.addView(sub, UiHelper.lpMatchWrap(this, 0, 26));

        LinearLayout card = UiHelper.card(this, UiHelper.SURFACE, UiHelper.STROKE, 20, 20);
        String chosenMail = ThemeTokens.getProfileEmail(this);
        if (!chosenMail.isEmpty()) {
            LinearLayout acctBadge = new LinearLayout(this);
            acctBadge.setOrientation(LinearLayout.HORIZONTAL);
            acctBadge.setGravity(Gravity.CENTER_VERTICAL);
            acctBadge.setPadding(UiHelper.dp(this, 10), UiHelper.dp(this, 7), UiHelper.dp(this, 10), UiHelper.dp(this, 7));
            acctBadge.setBackground(UiHelper.roundRect(UiHelper.OK_SOFT, 0x4410B981, 1, this, 12));
            ImageView uIv = new ImageView(this);
            uIv.setImageResource(R.drawable.ic_user);
            uIv.setColorFilter(UiHelper.OK);
            acctBadge.addView(uIv, new LinearLayout.LayoutParams(UiHelper.dp(this, 16), UiHelper.dp(this, 16)));
            TextView mailTv = UiHelper.label(this, chosenMail, 12, UiHelper.OK, true);
            mailTv.setSingleLine(true);
            mailTv.setEllipsize(TextUtils.TruncateAt.END);
            LinearLayout.LayoutParams mlp = new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f);
            mlp.setMarginStart(UiHelper.dp(this, 8));
            acctBadge.addView(mailTv, mlp);
            card.addView(acctBadge, UiHelper.lpMatchWrap(this, 0, 12));
        }

        card.addView(UiHelper.label(this, Lang.tr(this, "Create Master Password", "मास्टर पासवर्ड बनाएँ", "માસ્ટર પાસવર્ડ બનાવો"), 17, UiHelper.TEXT, true));
        card.addView(UiHelper.label(this,
                Lang.tr(this, "Step 2 of 2 · Choose length (4, 6 or 8+).",
                        "चरण 2/2 · लंबाई चुनें (4 अंक, 6 अंक या 8+ अक्षर)।",
                        "પગલું 2/2 · લંબાઈ પસંદ કરો (4 અંક, 6 અંક કે 8+ અક્ષર)."),
                13, UiHelper.TEXT_SEC, false), UiHelper.lpMatchWrap(this, 4, 12));

        // Sleek Sliding Segmented Length Selector: 4 Digits | 6 Digits | 8+ Chars
        int[] lenOpts = {4, 6, 8};
        String[] lenLabels = {
                Lang.tr(this, "4 Digits", "4 अंक", "4 અંક"),
                Lang.tr(this, "6 Digits", "6 अंक", "6 અંક"),
                Lang.tr(this, "8+ Chars", "8+ अक्षर", "8+ અક્ષર")
        };
        FrameLayout lenRail = new FrameLayout(this);
        lenRail.setBackground(UiHelper.roundRect(
                UiHelper.isDark() ? 0xB80B1220 : 0xFFE5EAF3,
                UiHelper.isDark() ? 0x24FFFFFF : 0x160B0F19, 1, this, 15));
        int lPad = UiHelper.dp(this, 3);
        lenRail.setPadding(lPad, lPad, lPad, lPad);
        View lenPill = new View(this);
        lenPill.setBackground(UiHelper.gradientRect(UiHelper.ACCENT, UiHelper.ACCENT_DEEP, 0x3893C5FD, 1, this, 12));
        lenRail.addView(lenPill, new FrameLayout.LayoutParams(
                UiHelper.dp(this, 72), UiHelper.dp(this, 36), Gravity.START | Gravity.CENTER_VERTICAL));
        LinearLayout lenRow = new LinearLayout(this);
        lenRow.setOrientation(LinearLayout.HORIZONTAL);
        TextView[] lenBtns = new TextView[3];
        lenRail.addView(lenRow, new FrameLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, UiHelper.dp(this, 36)));
        card.addView(lenRail, UiHelper.lpMatchWrap(this, 0, 8));

        TextView pinNote = UiHelper.label(this,
                Lang.tr(this,
                        "Tip: 8+ characters is strongest. 4/6-digit PINs are easier to crack if backup is stolen.",
                        "सलाह: 8+ अक्षर सबसे सुरक्षित हैं। 4/6 अंक पिन कमज़ोर हो सकते हैं।",
                        "સલાહ: 8+ અક્ષર સૌથી સુરક્ષિત છે. 4/6 અંક પિન સરળતાથી તૂટી શકે."),
                11, UiHelper.WARN, false);
        pinNote.setVisibility(selectedMasterLen < 8 ? View.VISIBLE : View.GONE);
        card.addView(pinNote, UiHelper.lpMatchWrap(this, 0, 10));

        LinearLayout r1 = new LinearLayout(this);
        r1.setOrientation(LinearLayout.HORIZONTAL);
        r1.setGravity(Gravity.CENTER_VERTICAL);
        EditText pw1 = UiHelper.input(this, Lang.tr(this, "Master password", "मास्टर पासवर्ड", "માસ્ટર પાસવર્ડ"),
                InputType.TYPE_CLASS_TEXT | InputType.TYPE_TEXT_VARIATION_PASSWORD);
        r1.addView(pw1, new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f));
        final boolean[] s1 = {false};
        ImageButton eye1 = UiHelper.iconButton(this, R.drawable.ic_eye, UiHelper.TEXT_SEC, UiHelper.SURFACE2, 46);
        eye1.setContentDescription("Show or hide password");
        LinearLayout.LayoutParams elp1 = new LinearLayout.LayoutParams(UiHelper.dp(this, 46), UiHelper.dp(this, 46));
        elp1.setMarginStart(UiHelper.dp(this, 6));
        eye1.setOnClickListener(v -> {
            s1[0] = !s1[0];
            UiHelper.setPasswordVisible(pw1, s1[0], true);
            eye1.setImageResource(s1[0] ? R.drawable.ic_eye_off : R.drawable.ic_eye);
            eye1.setColorFilter(s1[0] ? UiHelper.ACCENT_LIGHT : UiHelper.TEXT_SEC);
        });
        r1.addView(eye1, elp1);
        card.addView(r1, UiHelper.lpMatchWrap(this, 0, 6));

        AnimHelper.StrengthBarView bar = new AnimHelper.StrengthBarView(this);
        card.addView(bar, new LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, UiHelper.dp(this, 4)));
        TextView strengthTv = UiHelper.label(this, "", 12, UiHelper.TEXT_MUTED, true);
        card.addView(strengthTv, UiHelper.lpMatchWrap(this, 4, 12));

        LinearLayout r2 = new LinearLayout(this);
        r2.setOrientation(LinearLayout.HORIZONTAL);
        r2.setGravity(Gravity.CENTER_VERTICAL);
        EditText pw2 = UiHelper.input(this, Lang.tr(this, "Confirm master password", "मास्टर पासवर्ड दोबारा लिखें", "માસ્ટર પાસવર્ડ ફરી લખો"),
                InputType.TYPE_CLASS_TEXT | InputType.TYPE_TEXT_VARIATION_PASSWORD);
        pw2.setImeOptions(EditorInfo.IME_ACTION_DONE);
        r2.addView(pw2, new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f));
        final boolean[] s2 = {false};
        ImageButton eye2 = UiHelper.iconButton(this, R.drawable.ic_eye, UiHelper.TEXT_SEC, UiHelper.SURFACE2, 46);
        eye2.setContentDescription("Show or hide confirm password");
        LinearLayout.LayoutParams elp2 = new LinearLayout.LayoutParams(UiHelper.dp(this, 46), UiHelper.dp(this, 46));
        elp2.setMarginStart(UiHelper.dp(this, 6));
        eye2.setOnClickListener(v -> {
            s2[0] = !s2[0];
            UiHelper.setPasswordVisible(pw2, s2[0], true);
            eye2.setImageResource(s2[0] ? R.drawable.ic_eye_off : R.drawable.ic_eye);
            eye2.setColorFilter(s2[0] ? UiHelper.ACCENT_LIGHT : UiHelper.TEXT_SEC);
        });
        r2.addView(eye2, elp2);
        card.addView(r2, UiHelper.lpMatchWrap(this, 0, 10));

        // Live rules checklist + No-recovery warning + Consent checkbox (4.3)
        boolean hiCv = Lang.isHindi(this);
        boolean guCv = Lang.isGujarati(this);
        final String[] sRuleLenHolder = {guCv ? "ઓછામાં ઓછા 8 અક્ષર" : (hiCv ? "कम से कम 8 अक्षर" : "At least 8 characters")};
        String sRuleStrong = guCv ? "સામાન્ય શબ્દ કે ક્રમ (1234/password) ન હોય" : (hiCv ? "आम शब्द या क्रम (1234/password) न हो" : "No common words or sequences");
        String sRuleMatch = guCv ? "બંને પાસવર્ડ એકસરખા હોય" : (hiCv ? "दोनों पासवर्ड एक जैसे हों" : "Passwords match");
        TextView ruleLen = UiHelper.label(this, "○  " + sRuleLenHolder[0], 12, UiHelper.TEXT_MUTED, false);
        TextView ruleStrong = UiHelper.label(this, "○  " + sRuleStrong, 12, UiHelper.TEXT_MUTED, false);
        TextView ruleMatch = UiHelper.label(this, "○  " + sRuleMatch, 12, UiHelper.TEXT_MUTED, false);
        card.addView(ruleLen, UiHelper.lpMatchWrap(this, 2, 2));
        card.addView(ruleStrong, UiHelper.lpMatchWrap(this, 0, 2));
        card.addView(ruleMatch, UiHelper.lpMatchWrap(this, 0, 10));

        LinearLayout warnBox = UiHelper.card(this, UiHelper.WARN_SOFT, UiHelper.WARN, 14, 10);
        warnBox.addView(UiHelper.label(this,
                guCv ? "⚠ Master Password ભૂલી જશો તો રિકવરી નહીં થાય (કોઈ ક્લાઉડ રીસેટ નથી)."
                        : (hiCv ? "⚠ Master Password भूल गए तो रिकवरी नहीं हो सकती (कोई क्लाउड रीसेट नहीं)।"
                        : "⚠ There is no recovery link. If you forget your Master Password, encrypted data cannot be recovered."),
                12, UiHelper.WARN, false));
        card.addView(warnBox, UiHelper.lpMatchWrap(this, 0, 8));

        android.widget.CheckBox consent = new android.widget.CheckBox(this);
        consent.setText(guCv ? "હું સમજું છું કે પાસવર્ડ રિકવરી શક્ય નથી"
                : (hiCv ? "मैं समझता/समझती हूँ कि रिकवरी संभव नहीं है" : "I understand there is no password recovery"));
        consent.setTextColor(UiHelper.TEXT_SEC);
        consent.setTextSize(TypedValue.COMPLEX_UNIT_SP, 12);
        consent.setTypeface(UiHelper.getFont(this, 500));
        consent.setButtonTintList(ColorStateList.valueOf(UiHelper.ACCENT));
        card.addView(consent, UiHelper.lpMatchWrap(this, 0, 6));

        Runnable updateRules = () -> {
            String a = pw1.getText().toString();
            String b = pw2.getText().toString();
            boolean isPin = selectedMasterLen < 8;
            boolean r1Ok = isPin ? (a.length() == selectedMasterLen && a.matches("^\\d+$")) : (a.length() >= 8);
            boolean r2Ok = isPin ? (r1Ok && !LockMethodStore.isWeakPin(a)) : (r1Ok && !PasswordGen.isCommonOrWeak(a));
            boolean r3Ok = !a.isEmpty() && a.equals(b);
            sRuleLenHolder[0] = isPin
                    ? Lang.tr(this, "Exactly " + selectedMasterLen + " digits", "ठीक " + selectedMasterLen + " अंक", "બરાબર " + selectedMasterLen + " અંક")
                    : Lang.tr(this, "At least 8 characters", "कम से कम 8 अक्षर", "ઓછામાં ઓછા 8 અક્ષર");
            ruleLen.setText((r1Ok ? "✓  " : "○  ") + sRuleLenHolder[0]);
            ruleLen.setTextColor(r1Ok ? UiHelper.OK : UiHelper.TEXT_MUTED);
            ruleStrong.setText((r2Ok ? "✓  " : "○  ") + sRuleStrong);
            ruleStrong.setTextColor(r2Ok ? UiHelper.OK : UiHelper.TEXT_MUTED);
            ruleMatch.setText((r3Ok ? "✓  " : "○  ") + sRuleMatch);
            ruleMatch.setTextColor(r3Ok ? UiHelper.OK : UiHelper.TEXT_MUTED);
        };

        Runnable applyMasterMode = () -> {
            int selIdx = selectedMasterLen == 4 ? 0 : (selectedMasterLen == 6 ? 1 : 2);
            boolean isPin = selectedMasterLen < 8;
            pinNote.setVisibility(isPin ? View.VISIBLE : View.GONE);
            pw1.setFilters(isPin
                    ? new android.text.InputFilter[]{new android.text.InputFilter.LengthFilter(selectedMasterLen)}
                    : new android.text.InputFilter[0]);
            pw2.setFilters(isPin
                    ? new android.text.InputFilter[]{new android.text.InputFilter.LengthFilter(selectedMasterLen)}
                    : new android.text.InputFilter[0]);
            int type = isPin
                    ? (InputType.TYPE_CLASS_NUMBER | InputType.TYPE_NUMBER_VARIATION_PASSWORD)
                    : (InputType.TYPE_CLASS_TEXT | InputType.TYPE_TEXT_VARIATION_PASSWORD);
            pw1.setInputType(type);
            pw2.setInputType(type);
            pw1.setHint(isPin
                    ? Lang.tr(this, selectedMasterLen + "-digit PIN", selectedMasterLen + "-अंक पिन", selectedMasterLen + "-અંક પિન")
                    : Lang.tr(this, "Master password", "मास्टर पासवर्ड", "માસ્ટર પાસવર્ડ"));
            pw2.setHint(isPin
                    ? Lang.tr(this, "Confirm " + selectedMasterLen + "-digit PIN", selectedMasterLen + "-अंक पिन दोबारा", selectedMasterLen + "-અંક પિન ફરી")
                    : Lang.tr(this, "Confirm master password", "मास्टर पासवर्ड दोबारा लिखें", "માસ્ટર પાસવર્ડ ફરી લખો"));
            for (int k = 0; k < 3; k++) {
                boolean on = k == selIdx;
                lenBtns[k].setTextColor(on ? UiHelper.ON_ACCENT : UiHelper.TEXT_SEC);
                lenBtns[k].setTypeface(UiHelper.getFont(this, on ? 700 : 500));
            }
            lenRow.post(() -> {
                TextView target = lenBtns[selIdx];
                if (target == null || target.getWidth() <= 0) return;
                ViewGroup.LayoutParams lp = lenPill.getLayoutParams();
                if (lp.width != target.getWidth()) {
                    lp.width = target.getWidth();
                    lenPill.setLayoutParams(lp);
                }
                if (AnimHelper.motionEnabled(this)) {
                    lenPill.animate().translationX(target.getX()).setDuration(240)
                            .setInterpolator(AnimHelper.EASE_SILKY).start();
                } else {
                    lenPill.setTranslationX(target.getX());
                }
            });
            updateRules.run();
        };
        for (int k = 0; k < 3; k++) {
            final int lv = lenOpts[k];
            TextView lb = UiHelper.label(this, lenLabels[k], 12, UiHelper.TEXT_SEC, false);
            lb.setGravity(Gravity.CENTER);
            lb.setSingleLine(true);
            lb.setIncludeFontPadding(false);
            lb.setOnClickListener(v -> {
                if (selectedMasterLen == lv) return;
                selectedMasterLen = lv;
                pw1.setText("");
                pw2.setText("");
                applyMasterMode.run();
                AnimHelper.bump(lb, 1.05f);
            });
            lenBtns[k] = lb;
            lenRow.addView(lb, new LinearLayout.LayoutParams(0, UiHelper.dp(this, 36), 1f));
        }
        lenRow.addOnLayoutChangeListener((v, l, t, r, b, ol, ot, or, ob) -> {
            int idx = selectedMasterLen == 4 ? 0 : (selectedMasterLen == 6 ? 1 : 2);
            TextView tv = lenBtns[idx];
            if (tv == null || tv.getWidth() <= 0) return;
            ViewGroup.LayoutParams lp = lenPill.getLayoutParams();
            if (lp.width != tv.getWidth()) { lp.width = tv.getWidth(); lenPill.setLayoutParams(lp); }
            lenPill.setTranslationX(tv.getX());
        });
        applyMasterMode.run();

        pw1.addTextChangedListener(new TextWatcher() {
            @Override public void beforeTextChanged(CharSequence s, int start, int count, int after) {}
            @Override public void onTextChanged(CharSequence s, int start, int before, int count) {
                double bits = PasswordGen.estimateEntropyBits(s.toString());
                bar.setStrength(bits, true);
                if (s.length() == 0) strengthTv.setText("");
                else {
                    strengthTv.setText(PasswordGen.strengthLabel(MainActivity.this, bits) + " · " + Math.round(bits) + " " + Lang.tr(MainActivity.this, "bits", "बिट्स", "બિટ્સ"));
                    strengthTv.setTextColor(PasswordGen.strengthColor(bits));
                }
                updateRules.run();
            }
            @Override public void afterTextChanged(Editable s) {}
        });
        pw2.addTextChangedListener(new TextWatcher() {
            @Override public void beforeTextChanged(CharSequence s, int start, int count, int after) {}
            @Override public void onTextChanged(CharSequence s, int start, int before, int count) { updateRules.run(); }
            @Override public void afterTextChanged(Editable s) {}
        });

        TextView err = UiHelper.label(this, "", 12, UiHelper.DANGER, false);
        err.setVisibility(View.GONE);
        card.addView(err, UiHelper.lpMatchWrap(this, 0, 8));

        Button create = UiHelper.primaryButton(this, guCv ? "વૉલ્ટ બનાવો" : (hiCv ? "वॉल्ट बनाएँ" : "Create Vault"));
        Runnable submit = () -> {
            if (!create.isEnabled()) return;
            String p1 = pw1.getText().toString();
            String p2 = pw2.getText().toString();
            boolean isPin = selectedMasterLen < 8;
            if (isPin) {
                if (p1.length() != selectedMasterLen || !p1.matches("^\\d+$")) {
                    err.setText(Lang.tr(this,
                            "Enter exactly " + selectedMasterLen + " digits.",
                            "ठीक " + selectedMasterLen + " अंक दर्ज करें।",
                            "બરાબર " + selectedMasterLen + " અંક લખો."));
                    err.setVisibility(View.VISIBLE);
                    AnimHelper.shake(card);
                    return;
                }
                if (LockMethodStore.isWeakPin(p1)) {
                    err.setText(Lang.tr(this,
                            "Avoid easy PINs like 1234 / 0000.",
                            "1234 / 0000 जैसे आसान पिन न रखें।",
                            "1234 / 0000 જેવા સરળ પિન ન રાખો."));
                    err.setVisibility(View.VISIBLE);
                    AnimHelper.shake(card);
                    return;
                }
            } else {
                if (p1.length() < 8) {
                    err.setText(guCv ? "ઓછામાં ઓછા 8 અક્ષર લખો." : (hiCv ? "कम से कम 8 अक्षर लिखें।" : "Use at least 8 characters."));
                    err.setVisibility(View.VISIBLE);
                    AnimHelper.shake(card);
                    return;
                }
                if (PasswordGen.isCommonOrWeak(p1)) {
                    err.setText(guCv ? "મજબૂત પાસવર્ડ પસંદ કરો (સામાન્ય શબ્દ/ક્રમ ટાળો)." : (hiCv ? "मज़बूत पासवर्ड चुनें (आम शब्द/क्रम से बचें)।" : "Choose a stronger password (avoid common words/sequences)."));
                    err.setVisibility(View.VISIBLE);
                    AnimHelper.shake(card);
                    return;
                }
            }
            if (!p1.equals(p2)) {
                err.setText(guCv ? "બંને પાસવર્ડ મેળ ખાતા નથી." : (hiCv ? "दोनों पासवर्ड मेल नहीं खाते।" : "Passwords do not match."));
                err.setVisibility(View.VISIBLE);
                AnimHelper.shake(card);
                return;
            }
            if (!consent.isChecked()) {
                err.setText(guCv ? "કૃપા કરીને સંમતિ બોક્સ પસંદ કરો." : (hiCv ? "कृपया सहमति बॉक्स चुनें।" : "Please check the no-recovery acknowledgment box."));
                err.setVisibility(View.VISIBLE);
                AnimHelper.shake(consent);
                return;
            }
            create.setEnabled(false);
            create.setText("Encrypting…");
            ObjectAnimator pulse = AnimHelper.startBusyPulse(create);
            err.setVisibility(View.GONE);
            char[] chars = p1.toCharArray();
            AppExecutors.CPU.execute(() -> {
                try {
                    CryptoStore.UnlockedVault uv = CryptoStore.createNewVault(this, chars);
                    runOnUiThread(() -> {
                        if (isFinishing() || isDestroyed()) return;
                        AnimHelper.stopBusyPulse(pulse, create);
                        pw1.setText("");
                        pw2.setText("");
                        VaultSession.setUnlocked(uv);
                        activeTab = TAB_VAULT;
                        forceBioSheetFromNotif = true;
                        syncScreen(false);
                    });
                } catch (Exception e) {
                    runOnUiThread(() -> {
                        if (isFinishing() || isDestroyed()) return;
                        AnimHelper.stopBusyPulse(pulse, create);
                        create.setEnabled(true);
                        create.setText(Lang.tr(this, "Create Vault", "वॉल्ट बनाएँ", "વૉલ્ટ બનાવો"));
                        err.setText(Lang.tr(this, "Setup failed: ", "सेटअप विफल: ", "સેટઅપ નિષ્ફળ: ") + e.getMessage());
                        err.setVisibility(View.VISIBLE);
                        AnimHelper.shake(card);
                    });
                } finally {
                    Arrays.fill(chars, '\0');
                }
            });
        };
        create.setOnClickListener(v -> submit.run());
        pw2.setOnEditorActionListener((tv, id, ev) -> {
            if (id == EditorInfo.IME_ACTION_DONE) { submit.run(); return true; }
            return false;
        });
        card.addView(create, UiHelper.lpMatchWrap(this, 6, 0));
        box.addView(card);
        AnimHelper.entranceRise(card, 120, 16, 0.97f);

        Button restore = UiHelper.secondaryButton(this, Lang.tr(this, "Restore Encrypted Backup", "एन्क्रिप्टेड बैकअप रिस्टोर करें", "એન્ક્રિપ્ટેડ બેકઅપ પાછું લાવો"));
        restore.setOnClickListener(v -> startImportBackup());
        box.addView(restore, UiHelper.lpMatchWrap(this, 12, 0));

        TextView foot = UiHelper.label(this, "E2EE v4 · AES-256-GCM + AAD · PBKDF2 600K", 12, UiHelper.TEXT_MUTED, false);
        foot.setGravity(Gravity.CENTER);
        box.addView(foot, UiHelper.lpMatchWrap(this, 22, 0));

        unlockFxHost = wrapWithAmbient(root);
        setContentView(unlockFxHost);
    }

    // ==================== UNLOCK (PASSWORD / PIN / PATTERN / KEYWORD / BIOMETRIC) ====================
    private void showUnlockScreen() {
        unlockTransitioning = false;
        LinearLayout root = new LinearLayout(this);
        root.setOrientation(LinearLayout.VERTICAL);
        UiHelper.applySystemBarInsets(root, true);

        ScrollView scroll = new ScrollView(this);
        scroll.setFillViewport(true);
        LinearLayout center = new LinearLayout(this);
        center.setOrientation(LinearLayout.VERTICAL);
        center.setGravity(Gravity.CENTER);
        center.setPadding(UiHelper.dp(this, 22), UiHelper.dp(this, 20), UiHelper.dp(this, 22), UiHelper.dp(this, 24));
        scroll.addView(center);
        root.addView(scroll, new LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.MATCH_PARENT));

        SecurityShield.DeviceReport unlockDev = SecurityShield.inspectDevice(this);
        cachedDeviceReport = unlockDev;
        boolean blockQuickBypass = SecurityShield.shouldBlockQuickBypass(this, unlockDev);
        if (blockQuickBypass) unlockForcePassword = true;
        String quickMethod = (unlockForcePassword || blockQuickBypass) ? LockMethodStore.METHOD_NONE : LockMethodStore.getMethod(this);
        boolean bioOn = !blockQuickBypass && BiometricStore.isEnabled(this);

        center.addView(buildHeroShield(96, 50));

        TextView title = UiHelper.label(this, Lang.tr(this, "VaultPass", "वॉल्टपास", "વૉલ્ટપાસ"), 26, UiHelper.TEXT, true);
        title.setLetterSpacing(-0.03f);
        title.setGravity(Gravity.CENTER);
        center.addView(title, UiHelper.lpMatchWrap(this, 2, 4));

        LinearLayout uPill = new LinearLayout(this);
        uPill.setGravity(Gravity.CENTER);
        uPill.addView(UiHelper.badge(this,
                Lang.tr(this, "E2EE v4 · ENCRYPTED", "E2EE v4 · एन्क्रिप्टेड", "E2EE v4 · એન્ક્રિપ્ટેડ"),
                UiHelper.ACCENT_LIGHT, 0x2622D3EE, 0x5538BDF8));
        center.addView(uPill, UiHelper.lpMatchWrap(this, 0, 6));

        String subTxt = LockMethodStore.METHOD_PIN.equals(quickMethod)
                ? Lang.tr(this, "Enter your PIN", "अपना पिन दर्ज करें", "તમારો પિન લખો")
                : (LockMethodStore.METHOD_PATTERN.equals(quickMethod)
                ? Lang.tr(this, "Draw your pattern", "अपना पैटर्न बनाएँ", "તમારી પેટર્ન દોરો")
                : (LockMethodStore.METHOD_KEYWORD.equals(quickMethod)
                ? Lang.tr(this, "Enter your keyword", "अपना कीवर्ड दर्ज करें", "તમારો કીવર્ડ લખો")
                : Lang.tr(this, "Enter master password", "मास्टर पासवर्ड दर्ज करें", "માસ્ટર પાસવર્ડ લખો")));
        TextView sub = UiHelper.label(this, subTxt, 14, UiHelper.TEXT_SEC, false);
        sub.setGravity(Gravity.CENTER);
        center.addView(sub, UiHelper.lpMatchWrap(this, 0, unlockDev.hasRisk() ? 10 : 18));

        if (unlockDev.hasRisk()) {
            LinearLayout riskPill = new LinearLayout(this);
            riskPill.setOrientation(LinearLayout.HORIZONTAL);
            riskPill.setGravity(Gravity.CENTER_VERTICAL);
            riskPill.setBackground(UiHelper.rippleLiquidGlass(this,
                    UiHelper.DANGER_SOFT, UiHelper.DANGER_SOFT, 0x22FFFFFF, 0x66F87171, 14));
            riskPill.setPadding(UiHelper.dp(this, 12), UiHelper.dp(this, 9), UiHelper.dp(this, 12), UiHelper.dp(this, 9));
            ImageView rIcon = new ImageView(this);
            rIcon.setImageResource(R.drawable.ic_shield_mono);
            rIcon.setColorFilter(UiHelper.DANGER);
            LinearLayout.LayoutParams rilp = new LinearLayout.LayoutParams(UiHelper.dp(this, 16), UiHelper.dp(this, 16));
            rilp.setMarginEnd(UiHelper.dp(this, 8));
            riskPill.addView(rIcon, rilp);
            String rMsg = SecurityShield.shortThreatMessage(this, unlockDev)
                    + (blockQuickBypass
                        ? Lang.tr(this, " · Master Password required", " · मास्टर पासवर्ड ज़रूरी", " · માસ્ટર પાસવર્ડ જરૂરી")
                        : "");
            TextView rTv = UiHelper.label(this, rMsg, 11, UiHelper.DANGER, true);
            rTv.setMaxLines(2);
            rTv.setEllipsize(TextUtils.TruncateAt.END);
            riskPill.addView(rTv, new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f));
            riskPill.setOnClickListener(v -> showSecurityAuditSheet());
            center.addView(riskPill, UiHelper.lpMatchWrap(this, 0, 14));
        }

        TextView err = UiHelper.label(this, "", 12, UiHelper.DANGER, true);
        err.setGravity(Gravity.CENTER);
        err.setVisibility(View.GONE);

        final Runnable[] bioTriggerHolder = new Runnable[1];
        if (bioOn) {
            bioTriggerHolder[0] = () -> {
                if (isFinishing() || isDestroyed() || !hasWindowFocus()
                        || shownScreen != SCREEN_UNLOCK || VaultSession.isUnlocked(this)) return;
                cancelBio();
                bioCancel = BiometricStore.promptUnlock(this,
                        Lang.tr(this, "Touch sensor to unlock VaultPass", "अनलॉक के लिए फ़िंगरप्रिंट छुएँ", "અનલૉક કરવા ફિંગરપ્રિન્ટ સ્પર્શો"),
                        new BiometricStore.Callback() {
                            @Override public void onSuccess(CryptoStore.UnlockedVault uv) {
                                bioCancel = null;
                                BruteForceGuard.recordSuccess(MainActivity.this);
                                triggerUnlockSuccess(uv);
                            }
                            @Override public void onFallbackToPassword(String optionalMessage) {
                                bioCancel = null;
                                if (isFinishing() || isDestroyed() || shownScreen != SCREEN_UNLOCK) return;
                                if (optionalMessage != null && !optionalMessage.isEmpty()) {
                                    err.setText(optionalMessage);
                                    err.setVisibility(View.VISIBLE);
                                }
                            }
                            @Override public void onError(String message) {
                                bioCancel = null;
                                if (isFinishing() || isDestroyed() || shownScreen != SCREEN_UNLOCK) return;
                                err.setText(message);
                                err.setVisibility(View.VISIBLE);
                            }
                        });
            };
        }

        if (LockMethodStore.METHOD_PIN.equals(quickMethod)) {
            center.addView(err, UiHelper.lpMatchWrap(this, 0, 6));
            PinPadView pad = new PinPadView(this, LockMethodStore.getPinLength(this), true, bioOn);
            pad.setListener(new PinPadView.Listener() {
                @Override public void onPinComplete(String pin) {
                    err.setVisibility(View.GONE);
                    AppExecutors.CPU.execute(() -> {
                        LockMethodStore.UnlockResult res = LockMethodStore.verifyAndUnlock(MainActivity.this, pin);
                        runOnUiThread(() -> {
                            if (isFinishing() || isDestroyed()) return;
                            if (res.vault != null) {
                                pad.showSuccess();
                                AnimHelper.pulseSuccess(pad);
                                triggerUnlockSuccess(res.vault);
                            } else if (res.lockedOut) {
                                unlockForcePassword = true;
                                UiHelper.toast(MainActivity.this, Lang.tr(MainActivity.this,
                                        "Too many attempts — use Master Password",
                                        "ज़्यादा गलत प्रयास — मास्टर पासवर्ड डालें",
                                        "વધુ ખોટા પ્રયાસો — માસ્ટર પાસવર્ડ લખો"));
                                showUnlockScreen();
                            } else {
                                pad.showError();
                                err.setText(Lang.tr(MainActivity.this,
                                        "Wrong PIN · " + res.remainingAttempts + " left",
                                        "गलत पिन · " + res.remainingAttempts + " प्रयास बाकी",
                                        "ખોટો પિન · " + res.remainingAttempts + " પ્રયાસ બાકી"));
                                err.setVisibility(View.VISIBLE);
                            }
                        });
                    });
                }
                @Override public void onFingerprintTap() {
                    if (bioTriggerHolder[0] != null) bioTriggerHolder[0].run();
                }
            });
            center.addView(pad);
            AnimHelper.entranceRise(pad, 80, 14, 0.96f);

            Button switchPw = UiHelper.pillButton(this, Lang.tr(this, "Use Master Password", "मास्टर पासवर्ड उपयोग करें", "માસ્ટર પાસવર્ડ વાપરો"), UiHelper.ACCENT_LIGHT,
                    UiHelper.rippleRect(Color.TRANSPARENT, 0, 0, this, 10), 13, 14);
            switchPw.setOnClickListener(v -> { unlockForcePassword = true; showUnlockScreen(); });
            LinearLayout.LayoutParams swLp = new LinearLayout.LayoutParams(
                    ViewGroup.LayoutParams.WRAP_CONTENT, UiHelper.dp(this, 38));
            swLp.topMargin = UiHelper.dp(this, 14);
            center.addView(switchPw, swLp);

        } else if (LockMethodStore.METHOD_PATTERN.equals(quickMethod)) {
            center.addView(err, UiHelper.lpMatchWrap(this, 0, 6));
            PatternLockView pat = new PatternLockView(this);
            pat.setListener(code -> {
                if (code.length() < 4) {
                    pat.showError();
                    err.setText(Lang.tr(this, "Connect at least 4 dots", "कम से कम 4 बिंदु जोड़ें", "ઓછામાં ઓછા 4 ટપકાં જોડો"));
                    err.setVisibility(View.VISIBLE);
                    return;
                }
                err.setVisibility(View.GONE);
                pat.setInputEnabled(false);
                AppExecutors.CPU.execute(() -> {
                    LockMethodStore.UnlockResult res = LockMethodStore.verifyAndUnlock(MainActivity.this, code);
                    runOnUiThread(() -> {
                        if (isFinishing() || isDestroyed()) return;
                        if (res.vault != null) {
                            pat.showSuccess();
                            AnimHelper.pulseSuccess(pat);
                            triggerUnlockSuccess(res.vault);
                        } else if (res.lockedOut) {
                            unlockForcePassword = true;
                            UiHelper.toast(MainActivity.this, Lang.tr(MainActivity.this,
                                    "Too many attempts — use Master Password",
                                    "ज़्यादा गलत प्रयास — मास्टर पासवर्ड डालें",
                                    "વધુ ખોટા પ્રયાસો — માસ્ટર પાસવર્ડ લખો"));
                            showUnlockScreen();
                        } else {
                            pat.showError();
                            err.setText(Lang.tr(MainActivity.this,
                                    "Wrong pattern · " + res.remainingAttempts + " left",
                                    "गलत पैटर्न · " + res.remainingAttempts + " प्रयास बाकी",
                                    "ખોટી પેટર્ન · " + res.remainingAttempts + " પ્રયાસ બાકી"));
                            err.setVisibility(View.VISIBLE);
                        }
                    });
                });
            });
            center.addView(pat);
            AnimHelper.entranceRise(pat, 80, 14, 0.96f);

            if (bioOn) {
                LinearLayout bioBtn = UiHelper.iconLabelButton(
                        this, R.drawable.ic_fingerprint, Lang.tr(this, "Use Fingerprint", "फ़िंगरप्रिंट उपयोग करें", "ફિંગરપ્રિન્ટ વાપરો"),
                        UiHelper.ACCENT_LIGHT, UiHelper.ACCENT_SOFT, 0x443B82F6);
                bioBtn.setOnClickListener(v -> { if (bioTriggerHolder[0] != null) bioTriggerHolder[0].run(); });
                center.addView(bioBtn, UiHelper.lpMatchWrap(this, 10, 0));
            }
            Button switchPw = UiHelper.pillButton(this, Lang.tr(this, "Use Master Password", "मास्टर पासवर्ड उपयोग करें", "માસ્ટર પાસવર્ડ વાપરો"), UiHelper.ACCENT_LIGHT,
                    UiHelper.rippleRect(Color.TRANSPARENT, 0, 0, this, 10), 13, 14);
            switchPw.setOnClickListener(v -> { unlockForcePassword = true; showUnlockScreen(); });
            LinearLayout.LayoutParams swLp = new LinearLayout.LayoutParams(
                    ViewGroup.LayoutParams.WRAP_CONTENT, UiHelper.dp(this, 38));
            swLp.topMargin = UiHelper.dp(this, 8);
            center.addView(switchPw, swLp);

        } else {
            boolean isKeyword = LockMethodStore.METHOD_KEYWORD.equals(quickMethod);
            LinearLayout card = UiHelper.card(this, UiHelper.SURFACE, UiHelper.STROKE, 20, 20);
            LinearLayout row = new LinearLayout(this);
            row.setOrientation(LinearLayout.HORIZONTAL);
            row.setGravity(Gravity.CENTER_VERTICAL);
            EditText pw = UiHelper.input(this,
                    isKeyword ? Lang.tr(this, "Secret keyword", "गुप्त कीवर्ड", "ગુપ્ત કીવર્ડ")
                            : Lang.tr(this, "Master password", "मास्टर पासवर्ड", "માસ્ટર પાસવર્ડ"),
                    InputType.TYPE_CLASS_TEXT | InputType.TYPE_TEXT_VARIATION_PASSWORD);
            pw.setImeOptions(EditorInfo.IME_ACTION_DONE);
            row.addView(pw, new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f));
            final boolean[] shown = {false};
            ImageButton eye = UiHelper.iconButton(this, R.drawable.ic_eye, UiHelper.TEXT_SEC, UiHelper.SURFACE2, 46);
            eye.setContentDescription("Show or hide password");
            LinearLayout.LayoutParams eLp = new LinearLayout.LayoutParams(UiHelper.dp(this, 46), UiHelper.dp(this, 46));
            eLp.setMarginStart(UiHelper.dp(this, 6));
            eye.setOnClickListener(v -> {
                shown[0] = !shown[0];
                UiHelper.setPasswordVisible(pw, shown[0], true);
                eye.setImageResource(shown[0] ? R.drawable.ic_eye_off : R.drawable.ic_eye);
                eye.setColorFilter(shown[0] ? UiHelper.ACCENT_LIGHT : UiHelper.TEXT_SEC);
            });
            row.addView(eye, eLp);
            card.addView(row, UiHelper.lpMatchWrap(this, 0, 8));
            card.addView(err, UiHelper.lpMatchWrap(this, 0, 8));

            Button unlock = UiHelper.primaryButton(this, Lang.tr(this, "Unlock", "अनलॉक करें", "અનલૉક કરો"));
            Runnable submit = () -> {
                if (!unlock.isEnabled()) return;
                String raw = pw.getText().toString();
                if (raw.isEmpty()) {
                    err.setText(isKeyword
                            ? Lang.tr(this, "Enter your keyword.", "अपना कीवर्ड दर्ज करें।", "તમારો કીવર્ડ લખો.")
                            : Lang.tr(this, "Enter your master password.", "अपना मास्टर पासवर्ड दर्ज करें।", "તમારો માસ્ટર પાસવર્ડ લખો."));
                    err.setVisibility(View.VISIBLE);
                    AnimHelper.shake(card);
                    return;
                }
                if (!isKeyword) {
                    int waitSec = BruteForceGuard.remainingCooldownSeconds(this);
                    if (waitSec > 0) {
                        err.setText(Lang.tr(this,
                                "Too many tries — wait " + waitSec + "s.",
                                "बहुत बार गलत — " + waitSec + " सेकंड प्रतीक्षा करें।",
                                "ઘણી વખત ખોટું — " + waitSec + " સેકન્ડ રાહ જુઓ."));
                        err.setVisibility(View.VISIBLE);
                        AnimHelper.shake(card);
                        return;
                    }
                }
                unlock.setEnabled(false);
                unlock.setText(Lang.tr(this, "Unlocking…", "खुल रहा है…", "ખુલી રહ્યું છે…"));
                ObjectAnimator pulse = AnimHelper.startBusyPulse(unlock);
                err.setVisibility(View.GONE);
                if (isKeyword) {
                    AppExecutors.CPU.execute(() -> {
                        LockMethodStore.UnlockResult res = LockMethodStore.verifyAndUnlock(MainActivity.this, raw);
                        runOnUiThread(() -> {
                            if (isFinishing() || isDestroyed()) return;
                            AnimHelper.stopBusyPulse(pulse, unlock);
                            if (res.vault != null) {
                                pw.setText("");
                                triggerUnlockSuccess(res.vault);
                            } else if (res.lockedOut) {
                                unlockForcePassword = true;
                                UiHelper.toast(MainActivity.this, Lang.tr(MainActivity.this,
                                        "Too many attempts — use Master Password",
                                        "ज़्यादा गलत प्रयास — मास्टर पासवर्ड डालें",
                                        "વધુ ખોટા પ્રયાસો — માસ્ટર પાસવર્ડ લખો"));
                                showUnlockScreen();
                            } else {
                                unlock.setEnabled(true);
                                unlock.setText(Lang.tr(MainActivity.this, "Unlock", "अनलॉक", "અનલૉક"));
                                err.setText(Lang.tr(MainActivity.this,
                                        "Wrong keyword · " + res.remainingAttempts + " left",
                                        "गलत कीवर्ड · " + res.remainingAttempts + " प्रयास बाकी",
                                        "ખોટો કીવર્ડ · " + res.remainingAttempts + " પ્રયાસ બાકી"));
                                err.setVisibility(View.VISIBLE);
                                AnimHelper.shake(card);
                            }
                        });
                    });
                } else {
                    char[] chars = raw.toCharArray();
                    AppExecutors.CPU.execute(() -> {
                        try {
                            CryptoStore.UnlockedVault uv = CryptoStore.unlockVault(this, chars);
                            BruteForceGuard.recordSuccess(this);
                            runOnUiThread(() -> {
                                if (isFinishing() || isDestroyed()) return;
                                AnimHelper.stopBusyPulse(pulse, unlock);
                                pw.setText("");
                                triggerUnlockSuccess(uv);
                            });
                        } catch (Exception e) {
                            int cd = BruteForceGuard.recordFailure(this);
                            runOnUiThread(() -> {
                                if (isFinishing() || isDestroyed()) return;
                                AnimHelper.stopBusyPulse(pulse, unlock);
                                unlock.setEnabled(true);
                                unlock.setText(Lang.tr(this, "Unlock", "अनलॉक करें", "અનલૉક કરો"));
                                err.setText(cd > 0
                                        ? Lang.tr(this, "Wrong password · locked for " + cd + "s", "गलत पासवर्ड · " + cd + " सेकंड लॉक", "ખોટો પાસવર્ડ · " + cd + " સેકન્ડ લૉક")
                                        : Lang.tr(this, "Wrong master password.", "गलत मास्टर पासवर्ड।", "ખોટો માસ્ટર પાસવર્ડ."));
                                err.setVisibility(View.VISIBLE);
                                AnimHelper.shake(card);
                            });
                        } finally {
                            Arrays.fill(chars, '\0');
                        }
                    });
                }
            };
            unlock.setOnClickListener(v -> submit.run());
            pw.setOnEditorActionListener((tv, id, ev) -> {
                if (id == EditorInfo.IME_ACTION_DONE) { submit.run(); return true; }
                return false;
            });
            card.addView(unlock, UiHelper.lpMatchWrap(this, 4, 0));

            if (bioOn) {
                LinearLayout bioBtn = UiHelper.iconLabelButton(
                        this, R.drawable.ic_fingerprint,
                        Lang.tr(this, "Unlock with Fingerprint", "फ़िंगरप्रिंट से अनलॉक करें", "ફિંગરપ્રિન્ટથી અનલૉક કરો"),
                        UiHelper.ACCENT_LIGHT, UiHelper.ACCENT_SOFT, 0x443B82F6);
                bioBtn.setOnClickListener(v -> {
                    v.performHapticFeedback(HapticFeedbackConstants.CLOCK_TICK);
                    AnimHelper.bump(bioBtn, 1.04f);
                    if (bioTriggerHolder[0] != null) bioTriggerHolder[0].run();
                });
                AnimHelper.attachPressBounce(bioBtn, 0.96f);
                card.addView(bioBtn, UiHelper.lpMatchWrap(this, 10, 0));
                AnimHelper.entranceRise(bioBtn, 160, 10, 0.96f);
            }
            center.addView(card, UiHelper.lpMatchWrap(this, 0, 0));
            AnimHelper.entranceRise(card, 90, 14, 0.97f);

            String savedMethod = LockMethodStore.getMethod(this);
            if (isKeyword) {
                Button switchPw = UiHelper.pillButton(this, Lang.tr(this, "Use Master Password", "मास्टर पासवर्ड उपयोग करें", "માસ્ટર પાસવર્ડ વાપરો"), UiHelper.ACCENT_LIGHT,
                        UiHelper.rippleRect(Color.TRANSPARENT, 0, 0, this, 10), 13, 14);
                switchPw.setOnClickListener(v -> { unlockForcePassword = true; showUnlockScreen(); });
                LinearLayout.LayoutParams swLp = new LinearLayout.LayoutParams(
                        ViewGroup.LayoutParams.WRAP_CONTENT, UiHelper.dp(this, 38));
                swLp.topMargin = UiHelper.dp(this, 12);
                center.addView(switchPw, swLp);
            } else if (unlockForcePassword && !blockQuickBypass && !LockMethodStore.METHOD_NONE.equals(savedMethod)) {
                Button switchBack = UiHelper.pillButton(this,
                        Lang.tr(this, "Use " + LockMethodStore.displayName(this), LockMethodStore.displayName(this) + " उपयोग करें", LockMethodStore.displayName(this) + " વાપરો"),
                        UiHelper.ACCENT_LIGHT,
                        UiHelper.rippleRect(Color.TRANSPARENT, 0, 0, this, 10), 13, 14);
                switchBack.setOnClickListener(v -> { unlockForcePassword = false; showUnlockScreen(); });
                LinearLayout.LayoutParams swLp = new LinearLayout.LayoutParams(
                        ViewGroup.LayoutParams.WRAP_CONTENT, UiHelper.dp(this, 38));
                swLp.topMargin = UiHelper.dp(this, 12);
                center.addView(switchBack, swLp);
            }
        }

        if (bioOn && BiometricStore.isAutoPromptEnabled(this) && !autoBioAttemptedThisLock && bioTriggerHolder[0] != null) {
            autoBioAttemptedThisLock = true;
            center.postDelayed(bioTriggerHolder[0], 260);
        }

        unlockFxHost = wrapWithAmbient(root);
        setContentView(unlockFxHost);
    }

    // ==================== PERSISTENT LIQUID GLASS SHELL ====================
    private void buildWorkspaceShell() {
        unlockTransitioning = false;
        unlockFxHost = null;
        unlockShieldRef = null;
        FrameLayout root = new FrameLayout(this);
        UiHelper.applySystemBarInsets(root, true);

        tabHost = new FrameLayout(this);
        root.addView(tabHost, new FrameLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.MATCH_PARENT));

        View dock = buildBottomNav();
        root.addView(dock, new FrameLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT, Gravity.BOTTOM));
        // Auto-hide floating bottom dock when soft keyboard opens so search results stay 100% visible
        final android.graphics.Rect visRect = new android.graphics.Rect();
        root.getViewTreeObserver().addOnGlobalLayoutListener(() -> {
            int fullH = root.getRootView().getHeight();
            if (fullH <= 0) return;
            root.getWindowVisibleDisplayFrame(visRect);
            int kbHeight = fullH - visRect.bottom;
            boolean kbOpen = kbHeight > UiHelper.dp(this, 140);
            int targetVis = kbOpen ? View.GONE : View.VISIBLE;
            if (dock.getVisibility() != targetVis) {
                dock.setVisibility(targetVis);
            }
        });
        setContentView(workspaceAmbientHost = wrapWithAmbient(root));

        // Automatically request notification permission once on Android 13+ (no Settings toggle needed)
        android.content.SharedPreferences np = getSharedPreferences("vaultpass_notif", MODE_PRIVATE);
        if (!np.getBoolean("auto_perm_asked", false)) {
            np.edit().putBoolean("auto_perm_asked", true).apply();
            NotificationHelper.requestPermissionIfNeeded(this, REQ_POST_NOTIF);
        }

        // Automatically prompt & notify new users to enable Fingerprint unlock
        maybeOfferBiometricSetup();
    }

    private void maybeOfferBiometricSetup() {
        if (BiometricStore.isEnabled(this)) {
            forceBioSheetFromNotif = false;
            return;
        }
        boolean ready = BiometricStore.isHardwareReady(this);
        boolean unenrolled = BiometricStore.hasUnenrolledSensor(this);
        if (!ready && !unenrolled) {
            BiometricStore.markOfferedSetup(this);
            forceBioSheetFromNotif = false;
            return;
        }
        boolean shouldPrompt = forceBioSheetFromNotif || !BiometricStore.hasOfferedSetup(this);
        if (!shouldPrompt || bioPromptQueuedThisRun) return;
        bioPromptQueuedThisRun = true;
        forceBioSheetFromNotif = false;
        BiometricStore.markOfferedSetup(this);
        if (ready) {
            NotificationHelper.postBiometricSetupNotification(this);
        }
        if (tabHost != null) {
            tabHost.postDelayed(() -> {
                if (!isFinishing() && !isDestroyed() && VaultSession.isUnlocked(this) && !BiometricStore.isEnabled(this)) {
                    showBiometricSetupSheet();
                }
            }, 520L);
        }
    }

    private void showBiometricSetupSheet() {
        if (isFinishing() || isDestroyed() || !VaultSession.isUnlocked(this) || BiometricStore.isEnabled(this)) return;
        boolean ready = BiometricStore.isHardwareReady(this);
        boolean unenrolled = BiometricStore.hasUnenrolledSensor(this);
        if (!ready && !unenrolled) return;

        LinearLayout sheet = UiHelper.glassModalCard(this, 28, 22);
        sheet.setGravity(Gravity.CENTER_HORIZONTAL);
        sheet.addView(UiHelper.sheetHandle(this));

        FrameLayout orbHost = new FrameLayout(this);
        orbHost.addView(new AnimHelper.RadarPulseView(this, UiHelper.ACCENT),
                new FrameLayout.LayoutParams(UiHelper.dp(this, 108), UiHelper.dp(this, 108), Gravity.CENTER));
        FrameLayout orb = new FrameLayout(this);
        orb.setBackground(UiHelper.liquidGlass(this, UiHelper.ACCENT_SOFT, UiHelper.ACCENT_SOFT,
                UiHelper.isDark() ? 0x44FFFFFF : 0xCCFFFFFF, UiHelper.ACCENT, 34));
        ImageView fpIcon = new ImageView(this);
        fpIcon.setImageResource(R.drawable.ic_fingerprint);
        fpIcon.setColorFilter(UiHelper.ACCENT_LIGHT);
        orb.addView(fpIcon, new FrameLayout.LayoutParams(UiHelper.dp(this, 36), UiHelper.dp(this, 36), Gravity.CENTER));
        orbHost.addView(orb, new FrameLayout.LayoutParams(UiHelper.dp(this, 68), UiHelper.dp(this, 68), Gravity.CENTER));
        sheet.addView(orbHost, new LinearLayout.LayoutParams(UiHelper.dp(this, 108), UiHelper.dp(this, 108)));
        AnimHelper.popIn(orb, 80);

        TextView title = UiHelper.label(this,
                Lang.tr(this, "Enable Fingerprint Unlock", "फ़िंगरप्रिंट अनलॉक चालू करें", "ફિંગરપ્રિન્ટ અનલૉક ચાલુ કરો"),
                21, UiHelper.TEXT, true);
        title.setGravity(Gravity.CENTER);
        sheet.addView(title, UiHelper.lpMatchWrap(this, 12, 6));

        String desc = ready
                ? Lang.tr(this,
                        "Unlock your vault in 1 touch with hardware-backed Android KeyStore protection. Your master password stays required after device restarts.",
                        "फ़िंगरप्रिंट से 1 टच में वॉल्ट अनलॉक करें। हार्डवेयर KeyStore सुरक्षा के साथ आपका मास्टर पासवर्ड हमेशा सुरक्षित रहेगा।",
                        "ફિંગરપ્રિન્ટથી 1 ટચમાં વૉલ્ટ અનલૉક કરો. હાર્ડવેર KeyStore સુરક્ષા સાથે તમારો માસ્ટર પાસવર્ડ હંમેશા સુરક્ષિત રહેશે.")
                : Lang.tr(this,
                        "Your phone has a fingerprint sensor, but no finger is added yet. Add a fingerprint in Android Settings to turn on 1-touch unlock.",
                        "आपके फ़ोन में फ़िंगरप्रिंट सेंसर है, पर अभी कोई फ़िंगरप्रिंट जोड़ा नहीं गया है। फ़ोन सेटिंग्स में जाकर जोड़ें।",
                        "તમારા ફોનમાં ફિંગરપ્રિન્ટ સેન્સર છે, પણ હજી કોઈ ફિંગરપ્રિન્ટ ઉમેરાઈ નથી. ફોન સેટિંગ્સમાં જઈને ઉમેરો.");
        TextView msg = UiHelper.label(this, desc, 13, UiHelper.TEXT_SEC, false);
        msg.setGravity(Gravity.CENTER);
        msg.setLineSpacing(UiHelper.dp(this, 3), 1f);
        sheet.addView(msg, UiHelper.lpMatchWrap(this, 0, 18));

        final AlertDialog[] ref = new AlertDialog[1];
        if (ready) {
            Button enable = UiHelper.primaryButton(this,
                    Lang.tr(this, "Enable Fingerprint", "फ़िंगरप्रिंट चालू करें", "ફિંગરપ્રિન્ટ ચાલુ કરો"));
            enable.setOnClickListener(v -> {
                if (ref[0] != null) ref[0].dismiss();
                enrollBiometric(() -> {
                    if (activeTab == TAB_SETTINGS) refreshLiveStatus();
                });
            });
            sheet.addView(enable, UiHelper.lpMatchWrap(this, 0, 10));
        } else {
            Button openSettings = UiHelper.primaryButton(this,
                    Lang.tr(this, "Open Security Settings", "फ़ोन सुरक्षा सेटिंग्स खोलें", "ફોન સુરક્ષા સેટિંગ્સ ખોલો"));
            openSettings.setOnClickListener(v -> {
                if (ref[0] != null) ref[0].dismiss();
                try {
                    VaultApp.suppressNextBackgroundLock();
                    startActivity(new Intent(android.provider.Settings.ACTION_SECURITY_SETTINGS));
                } catch (Throwable t) {
                    VaultApp.clearSuppressedLock();
                    UiHelper.toast(this, Lang.tr(this, "Open Android Settings → Security", "Android सेटिंग्स → सुरक्षा खोलें", "Android સેટિંગ્સ → સુરક્ષા ખોલો"));
                }
            });
            sheet.addView(openSettings, UiHelper.lpMatchWrap(this, 0, 10));
        }

        Button later = UiHelper.secondaryButton(this, Lang.tr(this, "Maybe Later", "अभी नहीं", "પછીથી"));
        later.setOnClickListener(v -> { if (ref[0] != null) ref[0].dismiss(); });
        sheet.addView(later);
        ref[0] = UiHelper.showGlassSheet(this, sheet, true);
    }

    private void switchTab(int targetTab, int direction, boolean initial) {
        activeTab = targetTab;
        updateNavVisuals(!initial);

        LinearLayout page = new LinearLayout(this);
        page.setOrientation(LinearLayout.VERTICAL);
        if (targetTab == TAB_VAULT) buildVaultTab(page);
        else if (targetTab == TAB_GEN) buildSecurityTab(page);
        else buildSettingsTab(page);

        tabHost.removeAllViews();
        tabHost.addView(page, new FrameLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.MATCH_PARENT));

        if (!initial) AnimHelper.transitionTab(page, direction);
        else AnimHelper.entranceRise(page, 0, 10, 0.99f);
    }

    private View buildBottomNav() {
        // Signature iPhone 18 Pro Max bottom bar:
        // [ Liquid Glass Capsule Dock: Vault | Generator | Settings ]  ( + Orb )
        LinearLayout outer = new LinearLayout(this);
        outer.setOrientation(LinearLayout.HORIZONTAL);
        outer.setGravity(Gravity.CENTER_VERTICAL);
        outer.setPadding(UiHelper.dp(this, 16), UiHelper.dp(this, 4), UiHelper.dp(this, 16), UiHelper.dp(this, 12));

        FrameLayout navWrap = new FrameLayout(this);
        navWrap.setBackground(UiHelper.liquidGlass(this,
                UiHelper.GLASS_DOCK_TOP, UiHelper.GLASS_DOCK_BOT,
                UiHelper.isDark() ? 0x44FFFFFF : 0xFFFFFFFF, UiHelper.GLASS_DOCK_RIM, 33));
        navWrap.setElevation(UiHelper.dp(this, 18));
        navWrap.setPadding(UiHelper.dp(this, 5), UiHelper.dp(this, 5), UiHelper.dp(this, 5), UiHelper.dp(this, 5));

        navPill = new View(this);
        navPill.setBackground(UiHelper.liquidGlass(this, UiHelper.ACCENT_SOFT, UiHelper.ACCENT_SOFT,
                UiHelper.isDark() ? 0x42FFFFFF : 0x88FFFFFF, UiHelper.ACCENT, 27));
        FrameLayout.LayoutParams pillLp = new FrameLayout.LayoutParams(
                UiHelper.dp(this, 82), UiHelper.dp(this, 52), Gravity.CENTER_VERTICAL | Gravity.START);
        navWrap.addView(navPill, pillLp);

        LinearLayout bar = new LinearLayout(this);
        bar.setOrientation(LinearLayout.HORIZONTAL);
        navWrap.addView(bar, new FrameLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT));
        outer.addView(navWrap, new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f));

        int[] icons = {R.drawable.ic_lock, R.drawable.ic_shield_mono, R.drawable.ic_settings};
        String[] labels = {
                Lang.tr(this, "Vault", "वॉल्ट", "વૉલ્ટ"),
                Lang.tr(this, "Security", "सुरक्षा", "સુરક્ષા"),
                Lang.tr(this, "Settings", "सेटिंग्स", "સેટિંગ્સ")
        };
        navItems = new LinearLayout[3];
        navIcons = new ImageView[3];
        navLabels = new TextView[3];

        for (int i = 0; i < 3; i++) {
            final int tab = i;
            LinearLayout item = new LinearLayout(this);
            item.setOrientation(LinearLayout.VERTICAL);
            item.setGravity(Gravity.CENTER);
            item.setPadding(0, UiHelper.dp(this, 7), 0, UiHelper.dp(this, 7));
            AnimHelper.attachPressBounce(item, 0.92f);

            ImageView iv = new ImageView(this);
            iv.setImageResource(icons[i]);
            item.addView(iv, new LinearLayout.LayoutParams(UiHelper.dp(this, 20), UiHelper.dp(this, 20)));

            TextView tv = UiHelper.label(this, labels[i], 10, UiHelper.TEXT_MUTED, false);
            tv.setSingleLine(true);
            tv.setMaxLines(1);
            tv.setEllipsize(TextUtils.TruncateAt.END);
            tv.setGravity(Gravity.CENTER);
            tv.setIncludeFontPadding(false);
            tv.setPadding(UiHelper.dp(this, 2), UiHelper.dp(this, 3), UiHelper.dp(this, 2), 0);
            item.addView(tv, new LinearLayout.LayoutParams(
                    ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT));

            item.setOnClickListener(v -> {
                if (activeTab == tab) return;
                switchTab(tab, tab > activeTab ? 1 : -1, false);
            });

            navItems[i] = item;
            navIcons[i] = iv;
            navLabels[i] = tv;
            bar.addView(item, new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f));
        }

        // Detached circular Liquid Glass (+) action orb right beside the dock
        dockAddOrb = new ImageButton(this);
        dockAddOrb.setImageResource(R.drawable.ic_plus);
        dockAddOrb.setColorFilter(UiHelper.ON_ACCENT);
        dockAddOrb.setScaleType(ImageView.ScaleType.CENTER_INSIDE);
        dockAddOrb.setBackground(UiHelper.rippleGradient(UiHelper.ACCENT, UiHelper.ACCENT_DEEP, this, 30));
        dockAddOrb.setElevation(UiHelper.dp(this, 18));
        int op = UiHelper.dp(this, 16);
        dockAddOrb.setPadding(op, op, op, op);
        dockAddOrb.setContentDescription(Lang.tr(this, "Add to vault", "वॉल्ट में जोड़ें", "વૉલ્ટમાં ઉમેરો"));
        AnimHelper.attachPressBounce(dockAddOrb, 0.88f);
        dockAddOrb.setOnClickListener(v -> {
            v.performHapticFeedback(HapticFeedbackConstants.CLOCK_TICK);
            AnimHelper.spinOnce(dockAddOrb, 90f, 220);
            showAddChooserSheet();
        });
        LinearLayout.LayoutParams orbLp = new LinearLayout.LayoutParams(
                UiHelper.dp(this, 60), UiHelper.dp(this, 60));
        orbLp.setMarginStart(UiHelper.dp(this, 11));
        outer.addView(dockAddOrb, orbLp);

        navWrap.addOnLayoutChangeListener((v, l, t, r, b, ol, ot, or, ob) -> {
            if (r - l != or - ol || b - t != ob - ot) updateNavVisuals(false);
        });
        navWrap.post(() -> updateNavVisuals(false));
        return outer;
    }

    private void updateNavVisuals(boolean animate) {
        if (navItems == null || navPill == null) return;
        for (int i = 0; i < 3; i++) {
            boolean act = i == activeTab;
            navIcons[i].setColorFilter(act ? UiHelper.ACCENT_LIGHT : UiHelper.TEXT_MUTED);
            navLabels[i].setTextColor(act ? UiHelper.TEXT : UiHelper.TEXT_MUTED);
            navLabels[i].setTypeface(UiHelper.getFont(this, act ? 700 : 500));
            if (act && animate) {
                final ImageView iconView = navIcons[i];
                final TextView lblView = navLabels[i];
                iconView.animate().cancel();
                iconView.animate().scaleX(1.18f).scaleY(1.18f).translationY(-UiHelper.dp(this, 1)).setDuration(120)
                        .withEndAction(() -> iconView.animate().scaleX(1f).scaleY(1f).translationY(0f)
                                .setDuration(200).setInterpolator(AnimHelper.EASE_BOUNCY).start()).start();
                lblView.animate().cancel();
                lblView.animate().alpha(1f).translationY(-UiHelper.dp(this, 1)).setDuration(180).start();
            } else {
                navIcons[i].setTranslationY(0f);
                navLabels[i].setTranslationY(act ? -UiHelper.dp(this, 1) : 0f);
                navLabels[i].setAlpha(act ? 1f : 0.78f);
            }
        }
        LinearLayout activeItem = navItems[activeTab];
        if (activeItem.getWidth() > 0 && activeItem.getHeight() > 0) {
            ViewGroup.LayoutParams plp = navPill.getLayoutParams();
            int targetW = Math.max(UiHelper.dp(this, 64), activeItem.getWidth() - UiHelper.dp(this, 10));
            int targetH = activeItem.getHeight();
            if (plp.width != targetW || plp.height != targetH) {
                plp.width = targetW;
                plp.height = targetH;
                navPill.setLayoutParams(plp);
            }
            float targetX = activeItem.getX() + UiHelper.dp(this, 5);
            if (animate) {
                navPill.animate().translationX(targetX).scaleX(1.06f).setDuration(150)
                        .setInterpolator(AnimHelper.EASE_OUT)
                        .withEndAction(() -> navPill.animate().scaleX(1f).setDuration(170)
                                .setInterpolator(AnimHelper.EASE_SPRING).start())
                        .start();
            } else {
                navPill.setTranslationX(targetX);
                navPill.setScaleX(1f);
            }
        }
    }

    // ==================== HOME SCREEN (v1.3.0 Command Deck Redesign — Zero Circle Ring) ====================
    private void buildVaultTab(LinearLayout body) {
        ScrollView scroll = new ScrollView(this);
        scroll.setVerticalScrollBarEnabled(false);
        LinearLayout content = new LinearLayout(this);
        content.setOrientation(LinearLayout.VERTICAL);
        content.setPadding(UiHelper.dp(this, 16), UiHelper.dp(this, 10), UiHelper.dp(this, 16), UiHelper.dp(this, 124));
        AnimHelper.enableSmoothLayout(content);
        scroll.addView(content);
        body.addView(scroll, new LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, 0, 1f));

        // 1. Minimal Editorial Masthead (Avatar + Bold Title/Subtitle + Lock Orb)
        LinearLayout topRow = new LinearLayout(this);
        topRow.setOrientation(LinearLayout.HORIZONTAL);
        topRow.setGravity(Gravity.CENTER_VERTICAL);
        topRow.setPadding(UiHelper.dp(this, 2), UiHelper.dp(this, 4), UiHelper.dp(this, 2), UiHelper.dp(this, 14));

        FrameLayout profileOrbWrap = new FrameLayout(this);
        int[] pCols = ProfileDialog.colorsFor(ThemeTokens.getProfileColorIndex(this));
        homeProfileOrb = new TextView(this);
        homeProfileOrb.setText(ProfileDialog.initialOf(ThemeTokens.getProfileName(this)));
        homeProfileOrb.setTextColor(Color.WHITE);
        homeProfileOrb.setTextSize(TypedValue.COMPLEX_UNIT_SP, 15);
        homeProfileOrb.setTypeface(UiHelper.getFont(this, 700));
        homeProfileOrb.setGravity(Gravity.CENTER);
        homeProfileOrb.setBackground(UiHelper.gradientRect(pCols[0], pCols[1], UiHelper.STROKE_BRIGHT, 1, this, 22));
        profileOrbWrap.addView(homeProfileOrb, new FrameLayout.LayoutParams(UiHelper.dp(this, 44), UiHelper.dp(this, 44), Gravity.CENTER));
        homeProfilePhoto = new ImageView(this);
        homeProfilePhoto.setScaleType(ImageView.ScaleType.CENTER_CROP);
        profileOrbWrap.addView(homeProfilePhoto, new FrameLayout.LayoutParams(UiHelper.dp(this, 44), UiHelper.dp(this, 44), Gravity.CENTER));
        syncHomeProfileAvatar();
        profileOrbWrap.setContentDescription(Lang.tr(this, "Profile", "प्रोफ़ाइल", "પ્રોફાઇલ"));
        profileOrbWrap.setOnClickListener(v -> startActivity(new Intent(this, ProfileActivity.class)));
        AnimHelper.attachPressBounce(profileOrbWrap, 0.90f);
        LinearLayout.LayoutParams avLp = new LinearLayout.LayoutParams(UiHelper.dp(this, 44), UiHelper.dp(this, 44));
        avLp.setMarginEnd(UiHelper.dp(this, 12));
        topRow.addView(profileOrbWrap, avLp);

        LinearLayout titleCol = new LinearLayout(this);
        titleCol.setOrientation(LinearLayout.VERTICAL);
        TextView brand = UiHelper.label(this, Lang.tr(this, "Vault", "वॉल्ट", "વૉલ્ટ"), 28, UiHelper.TEXT, true);
        brand.setLetterSpacing(-0.035f);
        brand.setIncludeFontPadding(false);
        titleCol.addView(brand);

        int hour = java.util.Calendar.getInstance().get(java.util.Calendar.HOUR_OF_DAY);
        String greet = Lang.tr(this,
                hour < 12 ? "Good morning" : (hour < 17 ? "Good afternoon" : "Good evening"),
                "नमस्ते",
                "નમસ્તે");
        homeGreetingSub = UiHelper.label(this, greet + " · E2EE v" + VaultSession.getActiveFormatVersion(),
                12, UiHelper.TEXT_SEC, false);
        homeGreetingSub.setSingleLine(true);
        homeGreetingSub.setEllipsize(TextUtils.TruncateAt.END);
        LinearLayout.LayoutParams gsLp = new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT);
        gsLp.topMargin = UiHelper.dp(this, 1);
        titleCol.addView(homeGreetingSub, gsLp);
        topRow.addView(titleCol, new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f));

        // Sleek Lock Orb (only right-side action for zero clutter)
        ImageButton lockOrb = UiHelper.iconButton(this, R.drawable.ic_lock, UiHelper.TEXT, UiHelper.SURFACE, 42);
        lockOrb.setContentDescription(Lang.tr(this, "Lock Vault", "वॉल्ट लॉक करें", "વૉલ્ટ લૉક કરો"));
        lockOrb.setOnClickListener(v -> {
            v.performHapticFeedback(HapticFeedbackConstants.CLOCK_TICK);
            AnimHelper.spinOnce(lockOrb, -22f, 160);
            lockOrb.animate().scaleX(0.86f).scaleY(0.86f).setDuration(120).withEndAction(() -> {
                if (isFinishing() || isDestroyed()) return;
                VaultSession.lock();
                syncScreen(false);
            }).start();
        });
        topRow.addView(lockOrb, new LinearLayout.LayoutParams(UiHelper.dp(this, 42), UiHelper.dp(this, 42)));
        content.addView(topRow);
        AnimHelper.staggerSection(topRow, 0);

        // Smooth masthead collapse on scroll
        scroll.setOnScrollChangeListener((v, sx, sy, osx, osy) -> {
            if (!AnimHelper.motionEnabled(this)) return;
            float frac = Math.min(1f, Math.max(0f, sy / (float) UiHelper.dp(this, 72)));
            brand.setScaleX(1f - 0.12f * frac);
            brand.setScaleY(1f - 0.12f * frac);
            brand.setPivotX(0f);
            brand.setPivotY(brand.getHeight());
            homeGreetingSub.setAlpha(1f - frac * 0.85f);
        });

        // 2. Crisp Symmetric Command Search Pill (fixed 52dp height, centered icon + animated clear)
        LinearLayout searchWrap = new LinearLayout(this);
        searchWrap.setOrientation(LinearLayout.HORIZONTAL);
        searchWrap.setGravity(Gravity.CENTER_VERTICAL);
        searchWrap.setMinimumHeight(UiHelper.dp(this, 52));
        searchWrap.setClipChildren(true);
        searchWrap.setClipToPadding(true);
        searchWrap.setClipToOutline(true);
        searchWrap.setBackground(UiHelper.liquidGlass(this,
                UiHelper.GLASS_INPUT_TOP, UiHelper.GLASS_INPUT_BOT,
                UiHelper.isDark() ? 0x26FFFFFF : 0xFFFFFFFF, UiHelper.STROKE_BRIGHT, 26));
        final int srPadStart = UiHelper.dp(this, 16);
        final int srPadEmptyEnd = UiHelper.dp(this, 16);
        final int srPadClearEnd = UiHelper.dp(this, 10);
        searchWrap.setPadding(srPadStart, 0, searchQuery.isEmpty() ? srPadEmptyEnd : srPadClearEnd, 0);
        searchWrap.setElevation(UiHelper.dp(this, 2));

        ImageView searchIcon = new ImageView(this);
        searchIcon.setImageResource(R.drawable.ic_search);
        searchIcon.setScaleType(ImageView.ScaleType.FIT_CENTER);
        searchIcon.setColorFilter(UiHelper.TEXT_MUTED);
        LinearLayout.LayoutParams siLp = new LinearLayout.LayoutParams(UiHelper.dp(this, 18), UiHelper.dp(this, 18));
        siLp.setMarginEnd(UiHelper.dp(this, 10));
        searchWrap.addView(searchIcon, siLp);

        EditText search = new EditText(this);
        search.setHint(Lang.tr(this, "Search logins, emails…", "लॉगिन या ईमेल खोजें…", "લૉગિન કે ઇમેઇલ શોધો…"));
        search.setHintTextColor(UiHelper.TEXT_MUTED);
        search.setTextColor(UiHelper.TEXT);
        search.setTextSize(TypedValue.COMPLEX_UNIT_SP, 15);
        search.setTypeface(UiHelper.getFont(this, 500));
        search.setInputType(InputType.TYPE_CLASS_TEXT);
        search.setImeOptions(EditorInfo.IME_ACTION_SEARCH);
        search.setSingleLine(true);
        search.setEllipsize(TextUtils.TruncateAt.END);
        search.setIncludeFontPadding(false);
        search.setMinHeight(UiHelper.dp(this, 48));
        search.setGravity(Gravity.CENTER_VERTICAL | Gravity.START);
        search.setBackgroundColor(Color.TRANSPARENT);
        search.setPadding(0, 0, UiHelper.dp(this, 4), 0);
        search.setText(searchQuery);
        search.setSelection(searchQuery.length());
        search.setImportantForAutofill(View.IMPORTANT_FOR_AUTOFILL_NO);
        searchWrap.addView(search, new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f));

        ImageButton clearBtn = UiHelper.iconButton(this, R.drawable.ic_close, UiHelper.TEXT_SEC,
                UiHelper.isDark() ? 0x22FFFFFF : 0x120B0F19, 30);
        clearBtn.setContentDescription(Lang.tr(this, "Clear", "साफ़ करें", "સાફ કરો"));
        clearBtn.setPadding(UiHelper.dp(this, 7), UiHelper.dp(this, 7), UiHelper.dp(this, 7), UiHelper.dp(this, 7));
        clearBtn.setVisibility(searchQuery.isEmpty() ? View.GONE : View.VISIBLE);
        clearBtn.setOnClickListener(v -> {
            v.performHapticFeedback(HapticFeedbackConstants.CLOCK_TICK);
            search.setText("");
        });
        LinearLayout.LayoutParams clrLp = new LinearLayout.LayoutParams(UiHelper.dp(this, 30), UiHelper.dp(this, 30));
        clrLp.setMarginStart(UiHelper.dp(this, 6));
        searchWrap.addView(clearBtn, clrLp);

        search.setOnFocusChangeListener((v, hasFocus) -> {
            searchWrap.setBackground(hasFocus
                    ? UiHelper.liquidGlass(this, UiHelper.GLASS_INPUT_FOCUS_TOP, UiHelper.GLASS_INPUT_FOCUS_BOT,
                            UiHelper.isDark() ? 0x38FFFFFF : 0xFFFFFFFF, UiHelper.GLASS_INPUT_FOCUS_RIM, 26)
                    : UiHelper.liquidGlass(this, UiHelper.GLASS_INPUT_TOP, UiHelper.GLASS_INPUT_BOT,
                            UiHelper.isDark() ? 0x26FFFFFF : 0xFFFFFFFF, UiHelper.STROKE_BRIGHT, 26));
            searchWrap.setPadding(srPadStart, 0, searchQuery.isEmpty() ? srPadEmptyEnd : srPadClearEnd, 0);
            searchIcon.setColorFilter(hasFocus ? UiHelper.ACCENT_LIGHT : UiHelper.TEXT_MUTED);
            if (AnimHelper.motionEnabled(this)) {
                searchIcon.animate().scaleX(hasFocus ? 1.06f : 1f).scaleY(hasFocus ? 1.06f : 1f)
                        .setDuration(180).setInterpolator(AnimHelper.EASE_SPRING).start();
                searchWrap.animate().translationZ(hasFocus ? UiHelper.dp(this, 4) : 0f)
                        .setDuration(180).start();
            }
        });

        search.addTextChangedListener(new TextWatcher() {
            @Override public void beforeTextChanged(CharSequence s, int start, int count, int after) {}
            @Override public void onTextChanged(CharSequence s, int start, int before, int count) {
                searchQuery = s.toString();
                boolean empty = searchQuery.isEmpty();
                searchWrap.setPadding(srPadStart, 0, empty ? srPadEmptyEnd : srPadClearEnd, 0);
                if (empty && clearBtn.getVisibility() == View.VISIBLE) {
                    clearBtn.animate().cancel();
                    if (AnimHelper.motionEnabled(MainActivity.this)) {
                        clearBtn.animate().alpha(0f).scaleX(0.6f).scaleY(0.6f).setDuration(140)
                                .withEndAction(() -> {
                                    if (searchQuery.isEmpty()) clearBtn.setVisibility(View.GONE);
                                }).start();
                    } else {
                        clearBtn.setVisibility(View.GONE);
                    }
                } else if (!empty) {
                    clearBtn.animate().cancel();
                    if (clearBtn.getVisibility() != View.VISIBLE) {
                        clearBtn.setVisibility(View.VISIBLE);
                        if (AnimHelper.motionEnabled(MainActivity.this)) {
                            clearBtn.setAlpha(0f);
                            clearBtn.setScaleX(0.6f);
                            clearBtn.setScaleY(0.6f);
                            clearBtn.animate().alpha(1f).scaleX(1f).scaleY(1f).setDuration(180)
                                    .setInterpolator(AnimHelper.EASE_BOUNCY).start();
                        } else {
                            clearBtn.setAlpha(1f);
                            clearBtn.setScaleX(1f);
                            clearBtn.setScaleY(1f);
                        }
                    } else {
                        clearBtn.setAlpha(1f);
                        clearBtn.setScaleX(1f);
                        clearBtn.setScaleY(1f);
                    }
                }
                searchHandler.removeCallbacks(debouncedSearchTask);
                searchHandler.postDelayed(debouncedSearchTask, 150L);
            }
            @Override public void afterTextChanged(Editable s) {}
        });
        content.addView(searchWrap, UiHelper.lpMatchWrap(this, 0, 12));
        AnimHelper.staggerSection(searchWrap, 1);

        // 3. Balanced 3-Column Metrics Deck + Linear Health Bar (generous spacing, tnum, NO circle ring!)
        FrameLayout metricHost = new FrameLayout(this);
        LinearLayout metricCard = new LinearLayout(this);
        metricCard.setOrientation(LinearLayout.VERTICAL);
        metricCard.setBackground(UiHelper.liquidGlass(this,
                UiHelper.GLASS_CARD_TOP, UiHelper.GLASS_CARD_BOT,
                UiHelper.GLASS_CARD_SPEC, UiHelper.GLASS_CARD_RIM, 22));
        metricCard.setPadding(UiHelper.dp(this, 10), UiHelper.dp(this, 16), UiHelper.dp(this, 10), UiHelper.dp(this, 14));

        LinearLayout metricRow = new LinearLayout(this);
        metricRow.setOrientation(LinearLayout.HORIZONTAL);
        metricRow.setGravity(Gravity.CENTER_VERTICAL);

        homeMetricTotal = UiHelper.label(this, "0", 24, UiHelper.ACCENT_LIGHT, true);
        homeMetricPinned = UiHelper.label(this, "0", 24, UiHelper.WARN, true);
        homeMetricRisk = UiHelper.label(this, "0", 24, UiHelper.OK, true);
        homeMetricTotal.setFontFeatureSettings("tnum");
        homeMetricPinned.setFontFeatureSettings("tnum");
        homeMetricRisk.setFontFeatureSettings("tnum");

        metricRow.addView(makeHomeMetricCell(
                Lang.tr(this, "SAVED", "सेव", "સેવ"), homeMetricTotal, v -> {
                    healthFilter = HEALTH_ALL;
                    refreshVaultList(true);
                }), new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f));
        metricRow.addView(makeVerticalHairline());
        metricRow.addView(makeHomeMetricCell(
                Lang.tr(this, "PINNED", "पिन", "પિન"), homeMetricPinned, v -> {
                    healthFilter = (healthFilter == HEALTH_PINNED) ? HEALTH_ALL : HEALTH_PINNED;
                    refreshVaultList(true);
                }), new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f));
        metricRow.addView(makeVerticalHairline());
        metricRow.addView(makeHomeMetricCell(
                Lang.tr(this, "ISSUES", "जोखिम", "જોખમ"), homeMetricRisk, v -> switchTab(TAB_GEN, 1, true)),
                new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f));
        metricCard.addView(metricRow);

        LinearLayout barCapRow = new LinearLayout(this);
        barCapRow.setOrientation(LinearLayout.HORIZONTAL);
        barCapRow.setGravity(Gravity.CENTER_VERTICAL);
        barCapRow.setPadding(UiHelper.dp(this, 8), UiHelper.dp(this, 14), UiHelper.dp(this, 8), UiHelper.dp(this, 6));
        barCapRow.addView(UiHelper.label(this,
                Lang.tr(this, "Vault Health", "वॉल्ट हेल्थ", "વૉલ્ટ હેલ્થ"),
                11, UiHelper.TEXT_SEC, true),
                new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f));
        homeHealthPctTv = UiHelper.label(this, "--", 11, UiHelper.TEXT_SEC, true);
        homeHealthPctTv.setFontFeatureSettings("tnum");
        homeHealthPctTv.setIncludeFontPadding(false);
        barCapRow.addView(homeHealthPctTv);
        metricCard.addView(barCapRow);

        homeHealthLinearBar = new AnimHelper.StrengthBarView(this);
        LinearLayout.LayoutParams lbLp = new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, UiHelper.dp(this, 6));
        lbLp.setMarginStart(UiHelper.dp(this, 8));
        lbLp.setMarginEnd(UiHelper.dp(this, 8));
        metricCard.addView(homeHealthLinearBar, lbLp);

        metricHost.addView(metricCard, new FrameLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT));
        metricHost.addView(new AnimHelper.ShimmerSweepView(this, 22, true), new FrameLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.MATCH_PARENT));
        content.addView(metricHost, UiHelper.lpMatchWrap(this, 0, 12));
        AnimHelper.staggerSection(metricHost, 2);

        // 4. Contextual 1-Line Smart Alert Banner (shown ONLY when Autofill is off or Backup is overdue)
        homeAlertBanner = new LinearLayout(this);
        homeAlertBanner.setOrientation(LinearLayout.HORIZONTAL);
        homeAlertBanner.setGravity(Gravity.CENTER_VERTICAL);
        homeAlertBanner.setPadding(UiHelper.dp(this, 13), UiHelper.dp(this, 10), UiHelper.dp(this, 12), UiHelper.dp(this, 10));
        homeAlertBanner.setVisibility(View.GONE);
        content.addView(homeAlertBanner, UiHelper.lpMatchWrap(this, 0, 10));

        // 4.5 Swipeable Card Wallet Carousel (shown when 1+ cards exist & no filter/search)
        homeCardsSection = new LinearLayout(this);
        homeCardsSection.setOrientation(LinearLayout.VERTICAL);
        homeCardsSection.setVisibility(View.GONE);
        homeCardsSection.addView(UiHelper.sectionHeader(this, Lang.tr(this, "My Cards", "मेरे कार्ड", "મારા કાર્ડ")),
                UiHelper.lpMatchWrap(this, 2, 7));
        HorizontalScrollView cardHsv = new HorizontalScrollView(this);
        cardHsv.setHorizontalScrollBarEnabled(false);
        homeCardsStrip = new LinearLayout(this);
        homeCardsStrip.setOrientation(LinearLayout.HORIZONTAL);
        homeCardsStrip.setPadding(0, 0, UiHelper.dp(this, 4), UiHelper.dp(this, 4));
        cardHsv.addView(homeCardsStrip);
        homeCardsSection.addView(cardHsv, UiHelper.lpMatchWrap(this, 0, 12));
        content.addView(homeCardsSection);

        // 5. Compact Pinned Favorites Quick-Copy Pill Strip (Category rail removed per user request)
        homePinnedSection = new LinearLayout(this);
        homePinnedSection.setOrientation(LinearLayout.VERTICAL);
        homePinnedSection.setVisibility(View.GONE);
        homePinnedSection.addView(UiHelper.sectionHeader(this, Lang.tr(this, "Pinned", "पिन किए", "પિન કરેલા")),
                UiHelper.lpMatchWrap(this, 2, 7));
        HorizontalScrollView hsv = new HorizontalScrollView(this);
        hsv.setHorizontalScrollBarEnabled(false);
        homePinnedStrip = new LinearLayout(this);
        homePinnedStrip.setOrientation(LinearLayout.HORIZONTAL);
        hsv.addView(homePinnedStrip);
        homePinnedSection.addView(hsv, UiHelper.lpMatchWrap(this, 0, 12));
        content.addView(homePinnedSection);

        // 7. Active Filter Banner (only when Weak / Reused / Pinned filter is active)
        healthFilterBanner = new LinearLayout(this);
        healthFilterBanner.setOrientation(LinearLayout.HORIZONTAL);
        healthFilterBanner.setGravity(Gravity.CENTER_VERTICAL);
        healthFilterBanner.setPadding(UiHelper.dp(this, 14), UiHelper.dp(this, 9), UiHelper.dp(this, 10), UiHelper.dp(this, 9));
        healthFilterBanner.setBackground(UiHelper.liquidGlass(this, UiHelper.WARN_SOFT, UiHelper.WARN_SOFT, 0x20FFFFFF, 0x55FBBF24, 16));
        healthFilterBanner.setVisibility(View.GONE);
        content.addView(healthFilterBanner, UiHelper.lpMatchWrap(this, 0, 10));

        // 8. Section Header + Count Pill + Unified Grouped Login Deck
        LinearLayout listHdr = new LinearLayout(this);
        listHdr.setOrientation(LinearLayout.HORIZONTAL);
        listHdr.setGravity(Gravity.CENTER_VERTICAL);
        homeListHeaderTitle = UiHelper.sectionHeader(this, Lang.tr(this, "All Items", "सभी आइटम", "બધી આઇટમ"));
        listHdr.addView(homeListHeaderTitle,
                new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f));
        homeSortPill = UiHelper.badge(this, sortModeLabel(), UiHelper.ACCENT_LIGHT, UiHelper.ACCENT_SOFT, 0);
        homeSortPill.setClickable(true);
        homeSortPill.setFocusable(true);
        homeSortPill.setOnClickListener(v -> {
            sortMode = (sortMode + 1) % 3;
            homeSortPill.setText(sortModeLabel());
            v.performHapticFeedback(HapticFeedbackConstants.CLOCK_TICK);
            AnimHelper.bump(homeSortPill, 1.08f);
            refreshVaultList(false);
            if (listContainer != null && AnimHelper.motionEnabled(this)) {
                listContainer.animate().cancel();
                listContainer.setAlpha(0.3f);
                listContainer.animate().alpha(1f).setDuration(200).setInterpolator(AnimHelper.EASE_SILKY).start();
            }
        });
        LinearLayout.LayoutParams sortLp = new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.WRAP_CONTENT);
        sortLp.setMarginEnd(UiHelper.dp(this, 6));
        listHdr.addView(homeSortPill, sortLp);
        homeListCountPill = UiHelper.badge(this, "0", UiHelper.TEXT_SEC, UiHelper.SURFACE2, UiHelper.STROKE);
        listHdr.addView(homeListCountPill);
        content.addView(listHdr, UiHelper.lpMatchWrap(this, 2, 8));

        listCard = new LinearLayout(this);
        listCard.setOrientation(LinearLayout.VERTICAL);
        listContainer = new LinearLayout(this);
        listContainer.setOrientation(LinearLayout.VERTICAL);
        listCard.addView(listContainer);
        content.addView(listCard);

        boolean animateNow = !lastListAnimated;
        lastListAnimated = true;
        refreshVaultList(animateNow);
    }

    private LinearLayout makeHomeMetricCell(String label, TextView valueTv, View.OnClickListener onClick) {
        LinearLayout cell = new LinearLayout(this);
        cell.setOrientation(LinearLayout.VERTICAL);
        cell.setGravity(Gravity.CENTER);
        cell.setMinimumHeight(UiHelper.dp(this, 64));
        cell.setPadding(UiHelper.dp(this, 6), UiHelper.dp(this, 8), UiHelper.dp(this, 6), UiHelper.dp(this, 8));
        cell.setBackground(UiHelper.rippleRect(Color.TRANSPARENT, Color.TRANSPARENT, 0, this, 14));
        valueTv.setGravity(Gravity.CENTER);
        valueTv.setSingleLine(true);
        valueTv.setIncludeFontPadding(false);
        cell.addView(valueTv, new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT));
        TextView cap = UiHelper.label(this, label, 11, UiHelper.TEXT_SEC, true);
        cap.setGravity(Gravity.CENTER);
        cap.setLetterSpacing(0.06f);
        cap.setSingleLine(true);
        cap.setEllipsize(TextUtils.TruncateAt.END);
        cap.setIncludeFontPadding(false);
        LinearLayout.LayoutParams clp = new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT);
        clp.topMargin = UiHelper.dp(this, 6);
        cell.addView(cap, clp);
        cell.setClickable(true);
        cell.setFocusable(true);
        AnimHelper.attachPressBounce(cell, 0.94f);
        cell.setOnClickListener(v -> {
            v.performHapticFeedback(HapticFeedbackConstants.CLOCK_TICK);
            AnimHelper.bump(valueTv, 1.14f);
            if (onClick != null) onClick.onClick(v);
        });
        return cell;
    }

    private View makeVerticalHairline() {
        View d = new View(this);
        d.setBackgroundColor(UiHelper.isDark() ? 0x26FFFFFF : 0x1E0B0F19);
        d.setLayoutParams(new LinearLayout.LayoutParams(UiHelper.dp(this, 1), UiHelper.dp(this, 36)));
        return d;
    }

    private void refreshHomeAlertBanner() {
        if (homeAlertBanner == null) return;
        homeAlertBanner.removeAllViews();
        SecurityShield.DeviceReport rep = cachedDeviceReport;
        if (rep == null) {
            rep = SecurityShield.inspectDevice(this);
            cachedDeviceReport = rep;
        }
        int intrudeFails = BruteForceGuard.getLastRecordedFailures(this);
        boolean afOn = UiHelper.isDefaultAutofillService(this);
        long lastBk = VaultSession.getLastBackupAt(this);
        boolean overdue = isBackupOverdue(lastBk);

        if (!rep.hasRisk() && intrudeFails == 0 && afOn && !overdue) {
            homeAlertBanner.setVisibility(View.GONE);
            return;
        }
        homeAlertBanner.setVisibility(View.VISIBLE);
        if (rep.hasRisk()) {
            homeAlertBanner.setBackground(UiHelper.rippleLiquidGlass(this,
                    UiHelper.DANGER_SOFT, UiHelper.DANGER_SOFT, 0x22FFFFFF, 0x66F87171, 16));
            ImageView iv = new ImageView(this);
            iv.setImageResource(R.drawable.ic_shield_mono);
            iv.setColorFilter(UiHelper.DANGER);
            LinearLayout.LayoutParams ilp = new LinearLayout.LayoutParams(UiHelper.dp(this, 18), UiHelper.dp(this, 18));
            ilp.setMarginEnd(UiHelper.dp(this, 10));
            homeAlertBanner.addView(iv, ilp);

            TextView tv = UiHelper.label(this, SecurityShield.shortThreatMessage(this, rep), 12, UiHelper.TEXT, true);
            tv.setSingleLine(true);
            tv.setEllipsize(TextUtils.TruncateAt.END);
            homeAlertBanner.addView(tv, new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f));

            TextView act = UiHelper.label(this, Lang.tr(this, "Audit", "जाँचें", "તપાસો"), 12, UiHelper.DANGER, true);
            LinearLayout.LayoutParams alp = new LinearLayout.LayoutParams(
                    ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.WRAP_CONTENT);
            alp.setMarginStart(UiHelper.dp(this, 8));
            homeAlertBanner.addView(act, alp);
            homeAlertBanner.setOnClickListener(v -> showSecurityAuditSheet());
        } else if (intrudeFails > 0) {
            homeAlertBanner.setBackground(UiHelper.rippleLiquidGlass(this,
                    UiHelper.DANGER_SOFT, UiHelper.DANGER_SOFT, 0x22FFFFFF, 0x66F87171, 16));
            ImageView iv = new ImageView(this);
            iv.setImageResource(R.drawable.ic_lock);
            iv.setColorFilter(UiHelper.DANGER);
            LinearLayout.LayoutParams ilp = new LinearLayout.LayoutParams(UiHelper.dp(this, 18), UiHelper.dp(this, 18));
            ilp.setMarginEnd(UiHelper.dp(this, 10));
            homeAlertBanner.addView(iv, ilp);

            TextView tv = UiHelper.label(this,
                    Lang.tr(this,
                            intrudeFails + " failed unlock attempt(s) logged",
                            intrudeFails + " गलत अनलॉक प्रयास दर्ज हुए",
                            intrudeFails + " ખોટા અનલૉક પ્રયાસો નોંધાયા"),
                    12, UiHelper.TEXT, true);
            tv.setSingleLine(true);
            tv.setEllipsize(TextUtils.TruncateAt.END);
            homeAlertBanner.addView(tv, new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f));

            TextView act = UiHelper.label(this, Lang.tr(this, "View", "देखें", "જુઓ"), 12, UiHelper.DANGER, true);
            LinearLayout.LayoutParams alp = new LinearLayout.LayoutParams(
                    ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.WRAP_CONTENT);
            alp.setMarginStart(UiHelper.dp(this, 8));
            homeAlertBanner.addView(act, alp);
            homeAlertBanner.setOnClickListener(v -> showSecurityAuditSheet());
        } else if (!afOn) {
            homeAlertBanner.setBackground(UiHelper.rippleLiquidGlass(this,
                    UiHelper.ACCENT_SOFT, UiHelper.ACCENT_SOFT, 0x22FFFFFF, 0x553B82F6, 16));
            ImageView iv = new ImageView(this);
            iv.setImageResource(R.drawable.ic_shield_mono);
            iv.setColorFilter(UiHelper.ACCENT_LIGHT);
            LinearLayout.LayoutParams ilp = new LinearLayout.LayoutParams(UiHelper.dp(this, 18), UiHelper.dp(this, 18));
            ilp.setMarginEnd(UiHelper.dp(this, 10));
            homeAlertBanner.addView(iv, ilp);

            TextView tv = UiHelper.label(this,
                    Lang.tr(this, "Enable Autofill for Chrome & apps", "Chrome और ऐप्स के लिए ऑटोफ़िल चालू करें", "Chrome અને એપ્સ માટે ઓટોફિલ ચાલુ કરો"),
                    12, UiHelper.TEXT, true);
            tv.setSingleLine(true);
            tv.setEllipsize(TextUtils.TruncateAt.END);
            homeAlertBanner.addView(tv, new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f));

            TextView act = UiHelper.label(this, Lang.tr(this, "Turn on", "चालू करें", "ચાલુ કરો"), 12, UiHelper.ACCENT_LIGHT, true);
            LinearLayout.LayoutParams alp = new LinearLayout.LayoutParams(
                    ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.WRAP_CONTENT);
            alp.setMarginStart(UiHelper.dp(this, 8));
            homeAlertBanner.addView(act, alp);
            homeAlertBanner.setOnClickListener(v -> UiHelper.openSetDefaultAutofill(this));
        } else {
            homeAlertBanner.setBackground(UiHelper.rippleLiquidGlass(this,
                    UiHelper.WARN_SOFT, UiHelper.WARN_SOFT, 0x22FFFFFF, 0x55FBBF24, 16));
            ImageView iv = new ImageView(this);
            iv.setImageResource(R.drawable.ic_history);
            iv.setColorFilter(UiHelper.WARN);
            LinearLayout.LayoutParams ilp = new LinearLayout.LayoutParams(UiHelper.dp(this, 18), UiHelper.dp(this, 18));
            ilp.setMarginEnd(UiHelper.dp(this, 10));
            homeAlertBanner.addView(iv, ilp);

            String bkLabel = lastBk == 0
                    ? Lang.tr(this, "No encrypted backup yet", "अभी कोई बैकअप नहीं है", "હજુ સુધી કોઈ બેકઅપ નથી")
                    : Lang.tr(this, "Backup overdue · " + formatBackupAge(lastBk),
                            "बैकअप पुराना है · " + formatBackupAge(lastBk),
                            "બેકઅપ જૂનું છે · " + formatBackupAge(lastBk));
            TextView tv = UiHelper.label(this, bkLabel, 12, UiHelper.TEXT, true);
            tv.setSingleLine(true);
            tv.setEllipsize(TextUtils.TruncateAt.END);
            homeAlertBanner.addView(tv, new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f));

            TextView act = UiHelper.label(this, Lang.tr(this, "Export", "सेव करें", "સેવ કરો"), 12, UiHelper.WARN, true);
            LinearLayout.LayoutParams alp = new LinearLayout.LayoutParams(
                    ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.WRAP_CONTENT);
            alp.setMarginStart(UiHelper.dp(this, 8));
            homeAlertBanner.addView(act, alp);
            homeAlertBanner.setOnClickListener(v -> startExportBackup());
        }
        AnimHelper.attachPressBounce(homeAlertBanner, 0.97f);
    }

    private void showAddChooserSheet() {
        LinearLayout sheet = UiHelper.glassModalCard(this, 28, 22);
        sheet.addView(UiHelper.sheetHandle(this));
        TextView ey = UiHelper.label(this, Lang.tr(this, "ADD TO VAULT", "वॉल्ट में जोड़ें", "વૉલ્ટમાં ઉમેરો"), 10, UiHelper.ACCENT_LIGHT, true);
        ey.setLetterSpacing(0.12f);
        sheet.addView(ey);
        sheet.addView(UiHelper.label(this,
                Lang.tr(this, "What would you like to add?", "आप क्या जोड़ना चाहते हैं?", "તમે શું ઉમેરવા માંગો છો?"),
                20, UiHelper.TEXT, true), UiHelper.lpMatchWrap(this, 4, 14));

        final AlertDialog[] ref = new AlertDialog[1];
        LinearLayout group = UiHelper.groupedCard(this);
        group.addView(UiHelper.actionRow(this, R.drawable.ic_key, UiHelper.ACCENT_LIGHT, UiHelper.ACCENT_SOFT,
                Lang.tr(this, "Add Login", "नया लॉगिन", "નવું લૉગિન"),
                Lang.tr(this, "Username, password & website", "यूज़रनेम, पासवर्ड और वेबसाइट", "યુઝરનેમ, પાસવર્ડ અને વેબસાઇટ"),
                null, true, v -> {
                    if (ref[0] != null) ref[0].dismiss();
                    Intent i = new Intent(this, EditEntryActivity.class);
                    i.putExtra(EditEntryActivity.EXTRA_ITEM_TYPE, VaultEntry.TYPE_LOGIN);
                    startActivity(i);
                }));
        group.addView(UiHelper.insetDivider(this, 58));
        group.addView(UiHelper.actionRow(this, R.drawable.ic_credit_card, 0xFFFBBF24, 0x26FBBF24,
                Lang.tr(this, "Credit / Debit Card", "क्रेडिट / डेबिट कार्ड", "ક્રેડિટ / ડેબિટ કાર્ડ"),
                Lang.tr(this, "Cardholder, number, expiry & CVV", "कार्ड धारक, नंबर, समाप्ति और CVV", "કાર્ડ ધારક, નંબર, સમાપ્તિ અને CVV"),
                null, true, v -> {
                    if (ref[0] != null) ref[0].dismiss();
                    Intent i = new Intent(this, EditEntryActivity.class);
                    i.putExtra(EditEntryActivity.EXTRA_ITEM_TYPE, VaultEntry.TYPE_CARD);
                    startActivity(i);
                }));
        sheet.addView(group, UiHelper.lpMatchWrap(this, 0, 14));
        AnimHelper.staggerSection(group, 0);

        Button cancel = UiHelper.secondaryButton(this, Lang.tr(this, "Cancel", "रद्द करें", "રદ કરો"));
        cancel.setOnClickListener(v -> { if (ref[0] != null) ref[0].dismiss(); });
        sheet.addView(cancel);
        ref[0] = UiHelper.showGlassSheet(this, sheet, true);
    }

    private void showHealthSheet() {
        List<VaultEntry> all = VaultSession.getEntriesCopy(this);
        Map<String, Integer> pwCounts = new HashMap<>();
        int weak = 0, loginCount = 0;
        for (VaultEntry e : all) {
            if (e.isCard()) continue;
            loginCount++;
            if (e.isWeakPassword()) weak++;
            if (e.password != null && !e.password.isEmpty())
                pwCounts.put(e.password, pwCounts.getOrDefault(e.password, 0) + 1);
        }
        int reused = 0;
        for (VaultEntry e : all) {
            if (e.isCard()) continue;
            if (e.password != null && !e.password.isEmpty() && pwCounts.getOrDefault(e.password, 0) > 1) reused++;
        }
        int score = loginCount == 0 ? 0 : (int) Math.max(10, Math.min(100,
                Math.round((1.0 - Math.min(0.9, (weak * 1.0 + reused * 0.7) / loginCount)) * 100)));

        LinearLayout sheet = UiHelper.glassModalCard(this, 28, 22);
        sheet.setGravity(Gravity.CENTER_HORIZONTAL);
        sheet.addView(UiHelper.sheetHandle(this));
        sheet.addView(UiHelper.label(this, Lang.tr(this, "Vault Health", "वॉल्ट हेल्थ", "વૉલ્ટ હેલ્થ"), 20, UiHelper.TEXT, true));
        AnimHelper.ScoreRingView ring = new AnimHelper.ScoreRingView(this);
        LinearLayout.LayoutParams rlp = new LinearLayout.LayoutParams(UiHelper.dp(this, 132), UiHelper.dp(this, 132));
        rlp.topMargin = UiHelper.dp(this, 14);
        rlp.bottomMargin = UiHelper.dp(this, 10);
        sheet.addView(ring, rlp);
        ring.setScore(score, loginCount > 0, true);
        if (loginCount > 0 && score == 100 && workspaceAmbientHost != null) {
            AnimHelper.fireConfetti(workspaceAmbientHost);
        }

        // Animated count-up Weak & Reused KPI strip
        LinearLayout kpiRow = new LinearLayout(this);
        kpiRow.setOrientation(LinearLayout.HORIZONTAL);
        TextView wkNum = UiHelper.label(this, "0", 20, weak > 0 ? UiHelper.WARN : UiHelper.OK, true);
        TextView ruNum = UiHelper.label(this, "0", 20, reused > 0 ? UiHelper.DANGER : UiHelper.OK, true);
        AnimHelper.animateCount(wkNum, 0, weak, "", "", 480);
        AnimHelper.animateCount(ruNum, 0, reused, "", "", 480);
        kpiRow.addView(buildHeroStatCell(Lang.tr(this, "WEAK", "कमज़ोर", "નબળા"), wkNum, null),
                new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f));
        kpiRow.addView(buildHeroStatCell(Lang.tr(this, "REUSED", "दोहराए", "ફરી વપરાયેલા"), ruNum, null),
                new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f));
        sheet.addView(kpiRow, UiHelper.lpMatchWrap(this, 0, 8));

        String summary = loginCount == 0
                ? Lang.tr(this, "Add logins to see your security score.", "सुरक्षा स्कोर देखने के लिए लॉगिन जोड़ें।", "સુરક્ષા સ્કોર જોવા લૉગિન ઉમેરો.")
                : (score == 100 ? Lang.tr(this, "Perfect! Every password is strong & unique.", "शानदार! सभी पासवर्ड मज़बूत और अलग हैं।", "શાનદાર! બધા પાસવર્ડ મજબૂત અને અલગ છે.")
                : (score >= 85 ? Lang.tr(this, "Excellent hygiene — passwords look strong & unique.", "बढ़िया सुरक्षा — लगभग सभी पासवर्ड मजबूत हैं।", "સરસ સુરક્ષા — બધા પાસવર્ડ મજબૂત લાગે છે.")
                : Lang.tr(this,
                        weak + " weak and " + reused + " reused password(s) detected.",
                        weak + " कमज़ोर और " + reused + " दोहराए पासवर्ड मिले।",
                        weak + " નબળા અને " + reused + " ફરી વપરાયેલા પાસવર્ડ મળ્યા.")));
        TextView stv = UiHelper.label(this, summary, 13, UiHelper.TEXT_SEC, false);
        stv.setGravity(Gravity.CENTER);
        sheet.addView(stv, UiHelper.lpMatchWrap(this, 0, 12));

        final AlertDialog[] ref = new AlertDialog[1];

        // Up to 3 inline Fix rows for weak/reused logins
        List<VaultEntry> risks = new ArrayList<>();
        for (VaultEntry e : all) {
            if (e.isCard()) continue;
            if (e.isWeakPassword() || (e.password != null && !e.password.isEmpty() && pwCounts.getOrDefault(e.password, 0) > 1)) {
                risks.add(e);
                if (risks.size() >= 3) break;
            }
        }
        if (!risks.isEmpty()) {
            LinearLayout riskCard = UiHelper.groupedCard(this);
            for (int ri = 0; ri < risks.size(); ri++) {
                final VaultEntry target = risks.get(ri);
                if (ri > 0) riskCard.addView(UiHelper.insetDivider(this, 16));
                riskCard.addView(UiHelper.actionRow(this, R.drawable.ic_key, UiHelper.WARN, UiHelper.WARN_SOFT,
                        target.title,
                        target.isWeakPassword()
                                ? Lang.tr(this, "Weak password", "कमज़ोर पासवर्ड", "નબળો પાસવર્ડ")
                                : Lang.tr(this, "Reused password", "दोहराया पासवर्ड", "ફરી વપરાયેલો પાસવર્ડ"),
                        Lang.tr(this, "Fix", "ठीक करें", "સુધારો"), true, v -> {
                            if (ref[0] != null) ref[0].dismiss();
                            Intent ei = new Intent(this, EditEntryActivity.class);
                            ei.putExtra(EditEntryActivity.EXTRA_ENTRY_ID, target.id);
                            startActivity(ei);
                        }));
            }
            sheet.addView(riskCard, UiHelper.lpMatchWrap(this, 0, 12));
        }

        LinearLayout btns = new LinearLayout(this);
        btns.setOrientation(LinearLayout.HORIZONTAL);
        Button fw = UiHelper.secondaryButton(this, Lang.tr(this, "Weak (" + weak + ")", "कमज़ोर (" + weak + ")", "નબળા (" + weak + ")"));
        fw.setOnClickListener(v -> {
            healthFilter = HEALTH_WEAK;
            refreshVaultList(true);
            if (ref[0] != null) ref[0].dismiss();
        });
        Button fr = UiHelper.secondaryButton(this, Lang.tr(this, "Reused (" + reused + ")", "दोहराए (" + reused + ")", "ફરી વપરાયેલા (" + reused + ")"));
        fr.setOnClickListener(v -> {
            healthFilter = HEALTH_REUSED;
            refreshVaultList(true);
            if (ref[0] != null) ref[0].dismiss();
        });
        LinearLayout.LayoutParams lp1 = new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f);
        lp1.setMarginEnd(UiHelper.dp(this, 8));
        btns.addView(fw, lp1);
        btns.addView(fr, new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f));
        sheet.addView(btns, UiHelper.lpMatchWrap(this, 0, 10));

        Button close = UiHelper.primaryButton(this, healthFilter != HEALTH_ALL
                ? Lang.tr(this, "Show All Logins", "सभी दिखाएँ", "બધા લૉગિન બતાવો")
                : Lang.tr(this, "Done", "हो गया", "થઈ ગયું"));
        close.setOnClickListener(v -> {
            if (healthFilter != HEALTH_ALL) {
                healthFilter = HEALTH_ALL;
                refreshVaultList(true);
            }
            if (ref[0] != null) ref[0].dismiss();
        });
        sheet.addView(close);
        ref[0] = UiHelper.showGlassSheet(this, sheet, true);
    }

    private void refreshVaultList(boolean animateRows) {
        if (listContainer == null) return;
        listContainer.removeAllViews();
        List<VaultEntry> all = VaultSession.getEntriesCopy(this);
        if (!backupRemindChecked && !all.isEmpty()) {
            backupRemindChecked = true;
            NotificationHelper.maybePostBackupReminder(this, all.size());
        }
        Map<String, Integer> pwCounts = new HashMap<>();
        int weakCount = 0, loginCount = 0;
        for (VaultEntry e : all) {
            if (e.isCard()) continue;
            loginCount++;
            if (e.isWeakPassword()) weakCount++;
            String p = e.password == null ? "" : e.password;
            if (!p.isEmpty()) pwCounts.put(p, pwCounts.getOrDefault(p, 0) + 1);
        }
        int reusedCount = 0;
        List<VaultEntry> pinnedList = new ArrayList<>();
        for (VaultEntry e : all) {
            if (!e.isCard()) {
                String p = e.password == null ? "" : e.password;
                if (!p.isEmpty() && pwCounts.getOrDefault(p, 0) > 1) reusedCount++;
            }
            if (e.favorite) pinnedList.add(e);
        }
        if (homeListHeaderTitle != null) {
            homeListHeaderTitle.setText(Lang.tr(this, "ALL ITEMS", "सभी आइटम", "બધી આઇટમ"));
        }

        // Update Command Deck Metrics (zero circular ring on Home; cards never penalize password score!)
        int riskCount = 0;
        for (VaultEntry e : all) {
            if (e.isCard()) continue;
            boolean isW = e.isWeakPassword();
            boolean isR = e.password != null && !e.password.isEmpty() && pwCounts.getOrDefault(e.password, 0) > 1;
            if (isW || isR) riskCount++;
        }
        int score = loginCount == 0 ? 0 : (int) Math.max(10, Math.min(100,
                Math.round((1.0 - Math.min(0.9, (weakCount * 1.0 + reusedCount * 0.7) / loginCount)) * 100)));
        if (homeGreetingSub != null) {
            int hour = java.util.Calendar.getInstance().get(java.util.Calendar.HOUR_OF_DAY);
            String greet = Lang.tr(this,
                    hour < 12 ? "Good morning" : (hour < 17 ? "Good afternoon" : "Good evening"),
                    "नमस्ते",
                    "નમસ્તે");
            int fv = VaultSession.getActiveFormatVersion();
            homeGreetingSub.setText(greet + " · E2EE v" + fv);
        }
        if (homeMetricTotal != null) {
            if (animateRows) AnimHelper.animateCount(homeMetricTotal, 0, all.size(), "", "", 380);
            else homeMetricTotal.setText(String.valueOf(all.size()));
        }
        if (homeMetricPinned != null) {
            if (animateRows) AnimHelper.animateCount(homeMetricPinned, 0, pinnedList.size(), "", "", 380);
            else homeMetricPinned.setText(String.valueOf(pinnedList.size()));
        }
        if (homeMetricRisk != null) {
            if (animateRows) AnimHelper.animateCount(homeMetricRisk, 0, riskCount, "", "", 380);
            else homeMetricRisk.setText(String.valueOf(riskCount));
            homeMetricRisk.setTextColor(riskCount == 0 ? UiHelper.OK : (reusedCount > 0 ? UiHelper.DANGER : UiHelper.WARN));
        }
        if (homeHealthPctTv != null) {
            if (loginCount == 0) {
                homeHealthPctTv.setText("--");
                homeHealthPctTv.setTextColor(UiHelper.TEXT_MUTED);
            } else {
                int sCol = score >= 85 ? UiHelper.OK : (score >= 60 ? UiHelper.WARN : UiHelper.DANGER);
                homeHealthPctTv.setTextColor(sCol);
                if (animateRows && lastHealthScore != score) {
                    AnimHelper.animateCount(homeHealthPctTv, Math.max(0, lastHealthScore), score, "", "%", 400);
                } else {
                    homeHealthPctTv.setText(score + "%");
                }
            }
        }
        if (homeHealthLinearBar != null) {
            boolean animBar = animateRows && lastHealthScore != score;
            homeHealthLinearBar.setScorePercent(loginCount == 0 ? 0 : score, animBar);
            lastHealthScore = score;
        }
        if (dockAddOrb != null) {
            if (all.isEmpty() && AnimHelper.motionEnabled(this)) {
                dockAddOrb.animate().cancel();
                dockAddOrb.animate().scaleX(1.06f).scaleY(1.06f).setDuration(380)
                        .withEndAction(() -> dockAddOrb.animate().scaleX(1f).scaleY(1f).setDuration(380).start())
                        .start();
            }
        }
        syncHomeProfileAvatar();
        refreshHomeAlertBanner();

        // Horizontal Card Wallet Carousel (last 4 digits only — never CVV!)
        List<VaultEntry> cardItems = new ArrayList<>();
        for (VaultEntry ce : all) {
            if (ce.isCard()) cardItems.add(ce);
        }
        if (homeCardsSection != null && homeCardsStrip != null) {
            boolean showCards = !cardItems.isEmpty() && searchQuery.isEmpty() && healthFilter == HEALTH_ALL;
            homeCardsSection.setVisibility(showCards ? View.VISIBLE : View.GONE);
            if (showCards) {
                homeCardsStrip.removeAllViews();
                for (int i = 0; i < cardItems.size(); i++) {
                    final VaultEntry ce = cardItems.get(i);
                    View tile = CardVisualView.createWalletTile(this, ce);
                    tile.setTransitionName("vp_avatar_" + ce.id);
                    tile.setOnClickListener(v -> openEntryDetail(ce, tile, null));
                    tile.setOnLongClickListener(v -> { showEntryQuickActions(ce, tile); return true; });
                    LinearLayout.LayoutParams tlp = new LinearLayout.LayoutParams(UiHelper.dp(this, 180), UiHelper.dp(this, 112));
                    if (i > 0) tlp.setMarginStart(UiHelper.dp(this, 10));
                    homeCardsStrip.addView(tile, tlp);
                    if (animateRows) AnimHelper.staggerItem(tile, i);
                }
                // Trailing "+ Add Card" ghost slot
                LinearLayout addSlot = new LinearLayout(this);
                addSlot.setOrientation(LinearLayout.VERTICAL);
                addSlot.setGravity(Gravity.CENTER);
                addSlot.setBackground(UiHelper.rippleRect(
                        UiHelper.isDark() ? 0x1AFFFFFF : 0x100B0F19,
                        UiHelper.STROKE_BRIGHT, 1, this, 16));
                ImageView pIv = new ImageView(this);
                pIv.setImageResource(R.drawable.ic_plus);
                pIv.setColorFilter(UiHelper.ACCENT_LIGHT);
                addSlot.addView(pIv, new LinearLayout.LayoutParams(UiHelper.dp(this, 24), UiHelper.dp(this, 24)));
                addSlot.addView(UiHelper.label(this, Lang.tr(this, "Add Card", "कार्ड जोड़ें", "કાર્ડ ઉમેરો"), 11, UiHelper.TEXT_SEC, true),
                        UiHelper.lpMatchWrap(this, 6, 0));
                ((TextView) addSlot.getChildAt(1)).setGravity(Gravity.CENTER);
                addSlot.setOnClickListener(v -> {
                    Intent i = new Intent(this, EditEntryActivity.class);
                    i.putExtra(EditEntryActivity.EXTRA_ITEM_TYPE, VaultEntry.TYPE_CARD);
                    startActivity(i);
                });
                AnimHelper.attachPressBounce(addSlot, 0.94f);
                LinearLayout.LayoutParams alp = new LinearLayout.LayoutParams(UiHelper.dp(this, 92), UiHelper.dp(this, 112));
                alp.setMarginStart(UiHelper.dp(this, 10));
                homeCardsStrip.addView(addSlot, alp);
            }
        }

        // Compact Pinned Favorites Quick-Copy Pill Strip
        if (homePinnedSection != null && homePinnedStrip != null) {
            boolean showPinned = !pinnedList.isEmpty() && searchQuery.isEmpty()
                    && healthFilter == HEALTH_ALL;
            homePinnedSection.setVisibility(showPinned ? View.VISIBLE : View.GONE);
            if (showPinned) {
                homePinnedStrip.removeAllViews();
                for (int i = 0; i < pinnedList.size(); i++) {
                    VaultEntry pe = pinnedList.get(i);
                    LinearLayout chip = new LinearLayout(this);
                    chip.setOrientation(LinearLayout.HORIZONTAL);
                    chip.setGravity(Gravity.CENTER_VERTICAL);
                    chip.setMinimumHeight(UiHelper.dp(this, 42));
                    chip.setBackground(UiHelper.rippleLiquidGlass(this,
                            UiHelper.GLASS_CARD_TOP, UiHelper.GLASS_CARD_BOT,
                            UiHelper.GLASS_CARD_SPEC, UiHelper.GLASS_CARD_RIM, 21));
                    chip.setPadding(UiHelper.dp(this, 7), UiHelper.dp(this, 6), UiHelper.dp(this, 10), UiHelper.dp(this, 6));

                    View pav;
                    if (pe.isCard()) {
                        pav = CardVisualView.createMiniCard(this, pe, 36, 24);
                        pav.setLayoutParams(new LinearLayout.LayoutParams(UiHelper.dp(this, 36), UiHelper.dp(this, 24)));
                    } else {
                        pav = UiHelper.avatar(this, pe.title, 28);
                    }
                    pav.setTransitionName("vp_avatar_" + pe.id);
                    chip.addView(pav);

                    TextView pt = UiHelper.label(this, pe.displayTitle(), 13, UiHelper.TEXT, true);
                    pt.setSingleLine(true);
                    pt.setMaxWidth(UiHelper.dp(this, 118));
                    pt.setEllipsize(TextUtils.TruncateAt.END);
                    pt.setTransitionName("vp_title_" + pe.id);
                    LinearLayout.LayoutParams ptlp = new LinearLayout.LayoutParams(
                            ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.WRAP_CONTENT);
                    ptlp.setMarginStart(UiHelper.dp(this, 8));
                    ptlp.setMarginEnd(UiHelper.dp(this, 6));
                    chip.addView(pt, ptlp);

                    ImageButton cp = UiHelper.iconButton(this, R.drawable.ic_copy, UiHelper.ACCENT_LIGHT, UiHelper.ACCENT_SOFT, 26);
                    cp.setContentDescription(pe.isCard()
                            ? Lang.tr(this, "Copy card number", "कार्ड नंबर कॉपी करें", "કાર્ડ નંબર કોપી કરો")
                            : Lang.tr(this, "Copy password", "पासवर्ड कॉपी करें", "પાસવર્ડ કોપી કરો"));
                    cp.setPadding(UiHelper.dp(this, 6), UiHelper.dp(this, 6), UiHelper.dp(this, 6), UiHelper.dp(this, 6));
                    cp.setOnClickListener(v -> {
                        String val = pe.isCard() ? VaultEntry.digitsOnly(pe.cardNumber) : pe.password;
                        UiHelper.copyToClipboard(this, pe.displayTitle(), val, true);
                        AnimHelper.flashCopyCheck(cp, R.drawable.ic_copy, UiHelper.ACCENT_LIGHT);
                    });
                    chip.addView(cp);

                    chip.setOnClickListener(v -> openEntryDetail(pe, pav, pt));
                    chip.setOnLongClickListener(v -> { showEntryQuickActions(pe, chip); return true; });
                    AnimHelper.attachPressBounce(chip, 0.95f);

                    LinearLayout.LayoutParams clp = new LinearLayout.LayoutParams(
                            ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.WRAP_CONTENT);
                    if (i > 0) clp.setMarginStart(UiHelper.dp(this, 8));
                    homePinnedStrip.addView(chip, clp);
                    if (animateRows) AnimHelper.staggerItem(chip, i);
                }
            }
        }

        if (healthFilterBanner != null) {
            healthFilterBanner.removeAllViews();
            if (healthFilter == HEALTH_ALL) {
                healthFilterBanner.setVisibility(View.GONE);
            } else {
                healthFilterBanner.setVisibility(View.VISIBLE);
                String fLabel = healthFilter == HEALTH_WEAK
                        ? Lang.tr(this, "Filter: Weak passwords", "फ़िल्टर: कमज़ोर पासवर्ड", "ફિલ્ટર: નબળા પાસવર્ડ")
                        : (healthFilter == HEALTH_REUSED
                        ? Lang.tr(this, "Filter: Reused passwords", "फ़िल्टर: दोहराए पासवर्ड", "ફિલ્ટર: ફરી વપરાયેલા પાસવર્ડ")
                        : Lang.tr(this, "Filter: Pinned favorites", "फ़िल्टर: पिन लॉगिन", "ફિલ્ટર: પિન કરેલા લૉગિન"));
                TextView msg = UiHelper.label(this, fLabel, 12, UiHelper.WARN, true);
                healthFilterBanner.addView(msg, new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f));
                Button clearFilter = UiHelper.pillButton(this, Lang.tr(this, "Show All", "सभी दिखाएँ", "બધા બતાવો"), UiHelper.TEXT,
                        UiHelper.rippleLiquidGlass(this, UiHelper.SURFACE2, UiHelper.SURFACE2,
                                UiHelper.isDark() ? 0x26FFFFFF : 0x66FFFFFF, UiHelper.STROKE_BRIGHT, 10), 11, 10);
                clearFilter.setOnClickListener(v -> {
                    healthFilter = HEALTH_ALL;
                    refreshVaultList(true);
                });
                healthFilterBanner.addView(clearFilter, new LinearLayout.LayoutParams(
                        ViewGroup.LayoutParams.WRAP_CONTENT, UiHelper.dp(this, 30)));
            }
        }

        // Apply active sort mode (A-Z / Recent / Cards First)
        if (sortMode == SORT_RECENT) {
            java.util.Collections.sort(all, (a, b) -> Long.compare(b.updatedAt, a.updatedAt));
        } else if (sortMode == SORT_CARDS) {
            java.util.Collections.sort(all, (a, b) -> {
                if (a.isCard() != b.isCard()) return a.isCard() ? -1 : 1;
                if (a.favorite != b.favorite) return a.favorite ? -1 : 1;
                return a.displayTitle().compareToIgnoreCase(b.displayTitle());
            });
        }

        int shown = 0;
        LinearLayout deck = UiHelper.groupedCard(this);
        for (VaultEntry e : all) {
            boolean isCardItem = e.isCard();
            boolean isWeak = !isCardItem && e.isWeakPassword();
            boolean isReused = !isCardItem && e.password != null && !e.password.isEmpty() && pwCounts.getOrDefault(e.password, 0) > 1;
            if (healthFilter == HEALTH_WEAK && !isWeak) continue;
            if (healthFilter == HEALTH_REUSED && !isReused) continue;
            if (healthFilter == HEALTH_PINNED && !e.favorite) continue;
            if (!e.matchesQuery(searchQuery)) continue;

            if (shown > 0) deck.addView(UiHelper.insetDivider(this, 68));

            LinearLayout row = new LinearLayout(this);
            row.setOrientation(LinearLayout.HORIZONTAL);
            row.setGravity(Gravity.CENTER_VERTICAL);
            row.setMinimumHeight(UiHelper.dp(this, 68));
            row.setPadding(UiHelper.dp(this, 14), UiHelper.dp(this, 12), UiHelper.dp(this, 12), UiHelper.dp(this, 12));
            row.setBackground(new RippleDrawable(
                    ColorStateList.valueOf(UiHelper.isDark() ? 0x1AFFFFFF : 0x120B0F19),
                    null, UiHelper.roundRect(Color.WHITE, 0, 0, this, 0)));

            // Squircle avatar (for logins) OR miniature metallic card (for cards) + optional pinned dot
            FrameLayout avWrap = new FrameLayout(this);
            View rav;
            if (isCardItem) {
                rav = CardVisualView.createMiniCard(this, e, 44, 29);
                avWrap.addView(rav, new FrameLayout.LayoutParams(
                        UiHelper.dp(this, 44), UiHelper.dp(this, 29), Gravity.CENTER));
            } else {
                rav = UiHelper.avatar(this, e.title, 42);
                avWrap.addView(rav, new FrameLayout.LayoutParams(
                        UiHelper.dp(this, 42), UiHelper.dp(this, 42), Gravity.CENTER));
            }
            rav.setTransitionName("vp_avatar_" + e.id);
            if (e.favorite) {
                View pinDot = new View(this);
                pinDot.setBackground(UiHelper.roundRect(UiHelper.WARN, UiHelper.SURFACE, 2, this, 6));
                FrameLayout.LayoutParams pdLp = new FrameLayout.LayoutParams(
                        UiHelper.dp(this, 11), UiHelper.dp(this, 11), Gravity.END | Gravity.BOTTOM);
                avWrap.addView(pinDot, pdLp);
            }
            row.addView(avWrap, new LinearLayout.LayoutParams(UiHelper.dp(this, 44), UiHelper.dp(this, 42)));

            LinearLayout meta = new LinearLayout(this);
            meta.setOrientation(LinearLayout.VERTICAL);
            TextView t = UiHelper.label(this, e.displayTitle(), 15, UiHelper.TEXT, true);
            t.setTextSize(TypedValue.COMPLEX_UNIT_SP, 15.5f);
            t.setSingleLine(true);
            t.setEllipsize(TextUtils.TruncateAt.END);
            t.setTransitionName("vp_title_" + e.id);
            meta.addView(t);

            LinearLayout subLine = new LinearLayout(this);
            subLine.setOrientation(LinearLayout.HORIZONTAL);
            subLine.setGravity(Gravity.CENTER_VERTICAL);
            TextView s = UiHelper.label(this, e.displaySubtitle(), 12, UiHelper.TEXT_SEC, false);
            s.setTextSize(TypedValue.COMPLEX_UNIT_SP, 12.5f);
            s.setSingleLine(true);
            s.setEllipsize(TextUtils.TruncateAt.END);
            if (isCardItem) s.setTypeface(Typeface.MONOSPACE);
            subLine.addView(s, new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f));

            if (isCardItem) {
                String tagTxt = e.isCardExpired()
                        ? Lang.tr(this, "· Expired", "· समाप्त", "· સમાપ્ત")
                        : (e.isDebitCard()
                                ? Lang.tr(this, "· Debit", "· डेबिट", "· ડેબિટ")
                                : Lang.tr(this, "· Credit", "· क्रेडिट", "· ક્રેડિટ"));
                TextView tag = UiHelper.label(this, tagTxt, 11,
                        e.isCardExpired() ? UiHelper.DANGER : UiHelper.ACCENT_LIGHT, true);
                LinearLayout.LayoutParams tagLp = new LinearLayout.LayoutParams(
                        ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.WRAP_CONTENT);
                tagLp.setMarginStart(UiHelper.dp(this, 6));
                subLine.addView(tag, tagLp);
            } else if (isReused || isWeak) {
                String tagTxt = isReused
                        ? Lang.tr(this, "· Reused", "· दोहराया", "· ફરી")
                        : Lang.tr(this, "· Weak", "· कमज़ोर", "· નબળો");
                TextView tag = UiHelper.label(this, tagTxt, 11, isReused ? UiHelper.DANGER : UiHelper.WARN, true);
                LinearLayout.LayoutParams tagLp = new LinearLayout.LayoutParams(
                        ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.WRAP_CONTENT);
                tagLp.setMarginStart(UiHelper.dp(this, 6));
                subLine.addView(tag, tagLp);
            }
            LinearLayout.LayoutParams subLp = new LinearLayout.LayoutParams(
                    ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT);
            subLp.topMargin = UiHelper.dp(this, 2);
            meta.addView(subLine, subLp);

            LinearLayout.LayoutParams mlp = new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f);
            mlp.setMarginStart(UiHelper.dp(this, 12));
            mlp.setMarginEnd(UiHelper.dp(this, 8));
            row.addView(meta, mlp);

            // Single clean squircle Copy pill (card number for cards, password for logins)
            ImageButton copyBtn = UiHelper.iconButton(this, R.drawable.ic_copy, UiHelper.ACCENT_LIGHT, UiHelper.ACCENT_SOFT, 38);
            copyBtn.setContentDescription(isCardItem
                    ? Lang.tr(this, "Copy card number", "कार्ड नंबर कॉपी करें", "કાર્ડ નંબર કોપી કરો")
                    : Lang.tr(this, "Copy password", "पासवर्ड कॉपी करें", "પાસવર્ડ કોપી કરો"));
            copyBtn.setPadding(UiHelper.dp(this, 9), UiHelper.dp(this, 9), UiHelper.dp(this, 9), UiHelper.dp(this, 9));
            copyBtn.setOnClickListener(v -> {
                String val = isCardItem ? VaultEntry.digitsOnly(e.cardNumber) : e.password;
                String lbl = isCardItem
                        ? Lang.tr(this, "Card number", "कार्ड नंबर", "કાર્ડ નંબર")
                        : e.displayTitle();
                UiHelper.copyToClipboard(this, lbl, val, true);
                AnimHelper.flashCopyCheck(copyBtn, R.drawable.ic_copy, UiHelper.ACCENT_LIGHT);
            });
            row.addView(copyBtn);

            row.setOnClickListener(v -> openEntryDetail(e, rav, t));
            row.setOnLongClickListener(v -> { showEntryQuickActions(e, row); return true; });

            deck.addView(row);
            if (animateRows) AnimHelper.staggerItem(row, shown);
            shown++;
        }

        if (shown > 0) {
            listContainer.addView(deck, UiHelper.lpMatchWrap(this, 0, 8));
        }

        if (homeListCountPill != null) {
            homeListCountPill.setText(shown == all.size() ? String.valueOf(all.size()) : (shown + " / " + all.size()));
        }

        if (shown == 0) {
            LinearLayout empty = UiHelper.glassModalCard(this, 28, 28);
            empty.setGravity(Gravity.CENTER_HORIZONTAL);
            FrameLayout well = new FrameLayout(this);
            well.setBackground(UiHelper.liquidGlass(this,
                    UiHelper.isDark() ? 0x55243558 : UiHelper.ACCENT_SOFT,
                    UiHelper.isDark() ? 0x380D1629 : UiHelper.SURFACE2,
                    UiHelper.isDark() ? 0x40FFFFFF : 0x66FFFFFF,
                    UiHelper.isDark() ? 0x44FFFFFF : UiHelper.STROKE_BRIGHT, 28));
            ImageView icon = new ImageView(this);
            icon.setImageResource(R.drawable.ic_shield);
            well.addView(icon, new FrameLayout.LayoutParams(UiHelper.dp(this, 32), UiHelper.dp(this, 32), Gravity.CENTER));
            empty.addView(well, new LinearLayout.LayoutParams(UiHelper.dp(this, 56), UiHelper.dp(this, 56)));
            AnimHelper.popIn(well, 60);

            String eTitle = all.isEmpty() ? Lang.tr(this, "Your Vault is Empty", "आपका वॉल्ट खाली है", "તમારું વૉલ્ટ ખાલી છે")
                    : (healthFilter == HEALTH_WEAK ? Lang.tr(this, "No weak passwords", "कोई कमज़ोर पासवर्ड नहीं", "કોઈ નબળો પાસવર્ડ નથી")
                    : (healthFilter == HEALTH_REUSED ? Lang.tr(this, "No reused passwords", "कोई दोहराया पासवर्ड नहीं", "કોઈ ફરી વપરાયેલો પાસવર્ડ નથી")
                    : (healthFilter == HEALTH_PINNED ? Lang.tr(this, "No pinned items", "कोई पिन आइटम नहीं", "કોઈ પિન કરેલી આઇટમ નથી")
                    : Lang.tr(this, "No matches found", "कोई परिणाम नहीं मिला", "કોઈ પરિણામ મળ્યું નથી"))));
            TextView et = UiHelper.label(this, eTitle, 18, UiHelper.TEXT, true);
            et.setGravity(Gravity.CENTER);
            empty.addView(et, UiHelper.lpMatchWrap(this, 14, 4));

            String eSub = all.isEmpty()
                    ? Lang.tr(this,
                            "Tap + next to Settings to add a login or card, or restore a backup.",
                            "नया लॉगिन या कार्ड जोड़ने के लिए + दबाएँ या बैकअप रिस्टोर करें।",
                            "નવું લૉગિન કે કાર્ડ ઉમેરવા + દબાવો અથવા બેકઅપ પાછું લાવો.")
                    : Lang.tr(this,
                            "Try clearing your search or showing all saved items.",
                            "अपनी खोज साफ़ करें या सभी आइटम देखें।",
                            "તમારી શોધ સાફ કરો અથવા બધી આઇટમ જુઓ.");
            TextView es = UiHelper.label(this, eSub, 13, UiHelper.TEXT_SEC, false);
            es.setGravity(Gravity.CENTER);
            empty.addView(es);

            if (all.isEmpty()) {
                LinearLayout ctaRow = new LinearLayout(this);
                ctaRow.setOrientation(LinearLayout.HORIZONTAL);
                Button add = UiHelper.primaryButton(this, Lang.tr(this, "+ Add", "+ जोड़ें", "+ ઉમેરો"));
                add.setOnClickListener(v -> showAddChooserSheet());
                Button rest = UiHelper.secondaryButton(this, Lang.tr(this, "Restore", "रिस्टोर", "પાછું લાવો"));
                rest.setOnClickListener(v -> startImportBackup());
                LinearLayout.LayoutParams aLp = new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1.3f);
                aLp.setMarginEnd(UiHelper.dp(this, 8));
                ctaRow.addView(add, aLp);
                ctaRow.addView(rest, new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f));
                empty.addView(ctaRow, UiHelper.lpMatchWrap(this, 20, 0));
            } else if (healthFilter != HEALTH_ALL || !searchQuery.isEmpty()) {
                Button resetF = UiHelper.secondaryButton(this, Lang.tr(this, "Show All Items", "सभी आइटम दिखाएँ", "બધી આઇટમ બતાવો"));
                resetF.setOnClickListener(v -> {
                    healthFilter = HEALTH_ALL;
                    if (!searchQuery.isEmpty()) {
                        searchQuery = "";
                        switchTab(TAB_VAULT, 0, false);
                    } else {
                        refreshVaultList(true);
                    }
                });
                empty.addView(resetF, UiHelper.lpMatchWrap(this, 16, 0));
            }
            listContainer.addView(empty);
        }
    }

    private void syncHomeProfileAvatar() {
        if (homeProfileOrb == null) return;
        int[] pCols = ProfileDialog.colorsFor(ThemeTokens.getProfileColorIndex(this));
        homeProfileOrb.setText(ProfileDialog.initialOf(ThemeTokens.getProfileName(this)));
        homeProfileOrb.setBackground(UiHelper.gradientRect(pCols[0], pCols[1], UiHelper.STROKE_BRIGHT, 1, this, 22));
        if (homeProfilePhoto != null) {
            android.graphics.Bitmap bmp = ThemeTokens.loadProfilePhoto(this);
            if (bmp != null) {
                homeProfilePhoto.setImageBitmap(bmp);
                homeProfilePhoto.setVisibility(View.VISIBLE);
                homeProfileOrb.setVisibility(View.INVISIBLE);
            } else {
                homeProfilePhoto.setImageDrawable(null);
                homeProfilePhoto.setVisibility(View.GONE);
                homeProfileOrb.setVisibility(View.VISIBLE);
            }
        }
    }

    private void openEntryDetail(VaultEntry e, View avatarView, View titleView) {
        Intent i = new Intent(this, EntryDetailActivity.class);
        i.putExtra(EntryDetailActivity.EXTRA_ENTRY_ID, e.id);
        try {
            if (avatarView != null && titleView != null && AnimHelper.motionEnabled(this)) {
                android.app.ActivityOptions opts = android.app.ActivityOptions.makeSceneTransitionAnimation(
                        this,
                        android.util.Pair.create(avatarView, "vp_avatar_" + e.id),
                        android.util.Pair.create(titleView, "vp_title_" + e.id));
                startActivity(i, opts.toBundle());
                return;
            }
        } catch (Throwable ignored) {}
        startActivity(i);
    }

    private void showEntryQuickActions(VaultEntry e, View rowView) {
        final boolean isCardItem = e.isCard();
        List<String> opts = new ArrayList<>();
        List<Integer> actIds = new ArrayList<>();
        List<Integer> iconList = new ArrayList<>();
        List<Integer> tintList = new ArrayList<>();
        if (isCardItem) {
            opts.add(Lang.tr(this, "Copy Card Number", "कार्ड नंबर कॉपी करें", "કાર્ડ નંબર કોપી કરો"));
            actIds.add(10); iconList.add(R.drawable.ic_credit_card); tintList.add(UiHelper.ACCENT_LIGHT);
            opts.add(Lang.tr(this, "Copy CVV", "CVV कॉपी करें", "CVV કોપી કરો"));
            actIds.add(11); iconList.add(R.drawable.ic_lock); tintList.add(UiHelper.WARN);
            if (!e.cardExpiry.isEmpty()) {
                opts.add(Lang.tr(this, "Copy Expiry", "समाप्ति तिथि कॉपी करें", "સમાપ્તિ તારીખ કોપી કરો"));
                actIds.add(12); iconList.add(R.drawable.ic_copy); tintList.add(UiHelper.TEXT);
            }
            if (!e.cardHolder.isEmpty()) {
                opts.add(Lang.tr(this, "Copy Cardholder", "कार्ड धारक कॉपी करें", "કાર્ડ ધારક કોપી કરો"));
                actIds.add(13); iconList.add(R.drawable.ic_user); tintList.add(UiHelper.TEXT);
            }
        } else {
            opts.add(Lang.tr(this, "Copy Password", "पासवर्ड कॉपी करें", "પાસવર્ડ કોપી કરો"));
            actIds.add(1); iconList.add(R.drawable.ic_copy); tintList.add(UiHelper.ACCENT_LIGHT);
            if (e.username != null && !e.username.isEmpty()) {
                opts.add(Lang.tr(this, "Copy Username", "यूज़रनेम कॉपी करें", "યુઝરનેમ કોપી કરો"));
                actIds.add(2); iconList.add(R.drawable.ic_user); tintList.add(UiHelper.TEXT);
            }
        }
        opts.add(e.favorite
                ? Lang.tr(this, "Unpin", "पिन हटाएँ", "પિન હટાવો")
                : Lang.tr(this, "Pin to Top", "ऊपर पिन करें", "ઉપર પિન કરો"));
        actIds.add(3);
        iconList.add(e.favorite ? R.drawable.ic_star : R.drawable.ic_star_filled);
        tintList.add(UiHelper.WARN);
        if (!isCardItem && (!e.packageName.isEmpty() || !e.url.isEmpty())) {
            opts.add(Lang.tr(this, "Open App / Website", "ऐप / वेबसाइट खोलें", "એપ / વેબસાઇટ ખોલો"));
            actIds.add(4); iconList.add(R.drawable.ic_apps); tintList.add(UiHelper.INDIGO);
        }
        opts.add(Lang.tr(this, "Share Encrypted (E2E)", "एन्क्रिप्टेड शेयर (E2E)", "એન્ક્રિપ્ટેડ શેર (E2E)"));
        actIds.add(5); iconList.add(R.drawable.ic_shield); tintList.add(UiHelper.OK);
        opts.add(Lang.tr(this, "Edit", "बदलें", "ફેરફાર"));
        actIds.add(6); iconList.add(R.drawable.ic_key); tintList.add(UiHelper.TEXT);
        opts.add(Lang.tr(this, "Delete", "हटाएँ", "કાઢી નાખો"));
        actIds.add(7); iconList.add(R.drawable.ic_trash); tintList.add(UiHelper.DANGER);

        int[] icons = new int[iconList.size()];
        int[] tints = new int[tintList.size()];
        for (int i = 0; i < icons.length; i++) { icons[i] = iconList.get(i); tints[i] = tintList.get(i); }

        String itemName = e.displayTitle();
        UiHelper.showGlassMenu(this, Lang.tr(this, "Quick Actions", "त्वरित विकल्प", "ઝડપી વિકલ્પો"),
                itemName, opts.toArray(new String[0]), icons, tints, which -> {
            int aid = actIds.get(which);
            if (aid == 1) UiHelper.copyToClipboard(this, Lang.tr(this, "Password", "पासवर्ड", "પાસવર્ડ"), e.password, true);
            else if (aid == 2) UiHelper.copyToClipboard(this, Lang.tr(this, "Username", "यूज़रनेम", "યુઝરનેમ"), e.username, false);
            else if (aid == 10) UiHelper.copyToClipboard(this, Lang.tr(this, "Card number", "कार्ड नंबर", "કાર્ડ નંબર"), VaultEntry.digitsOnly(e.cardNumber), true);
            else if (aid == 11) UiHelper.copyToClipboard(this, "CVV", VaultEntry.digitsOnly(e.cardCvv), true);
            else if (aid == 12) UiHelper.copyToClipboard(this, Lang.tr(this, "Expiry", "समाप्ति", "સમાપ્તિ"), e.cardExpiry, false);
            else if (aid == 13) UiHelper.copyToClipboard(this, Lang.tr(this, "Cardholder", "कार्ड धारक", "કાર્ડ ધારક"), e.cardHolder, false);
            else if (aid == 5) showShareE2eDialog(this, e);
            else if (aid == 3) {
                final VaultEntry snap = e.copy();
                snap.favorite = !snap.favorite;
                AppExecutors.DISK.execute(() -> {
                    try {
                        VaultSession.upsertEntry(this, snap);
                        runOnUiThread(() -> {
                            if (!isFinishing() && !isDestroyed()) refreshVaultList(true);
                        });
                    } catch (Exception ex) {
                        runOnUiThread(() -> UiHelper.toast(this, Lang.tr(this, "Update failed", "अपडेट विफल", "અપડેટ નિષ્ફળ")));
                    }
                });
            } else if (aid == 4) {
                try {
                    if (!e.packageName.isEmpty()) {
                        Intent li = getPackageManager().getLaunchIntentForPackage(e.packageName);
                        if (li != null) { VaultApp.suppressNextBackgroundLock(); startActivity(li); return; }
                    }
                    if (!e.url.isEmpty()) {
                        String u = e.url.startsWith("http") ? e.url : "https://" + e.url;
                        VaultApp.suppressNextBackgroundLock();
                        startActivity(new Intent(Intent.ACTION_VIEW, Uri.parse(u)));
                    }
                } catch (Throwable t) {
                    VaultApp.clearSuppressedLock();
                    UiHelper.toast(this, Lang.tr(this, "Could not launch", "खुल नहीं सका", "ખુલી શક્યું નહીં"));
                }
            } else if (aid == 6) {
                Intent i = new Intent(this, EditEntryActivity.class);
                i.putExtra(EditEntryActivity.EXTRA_ENTRY_ID, e.id);
                i.putExtra(EditEntryActivity.EXTRA_ITEM_TYPE, isCardItem ? VaultEntry.TYPE_CARD : VaultEntry.TYPE_LOGIN);
                startActivity(i);
            } else if (aid == 7) {
                String delMsg = isCardItem
                        ? Lang.tr(this, "This removes the card permanently from your vault.",
                                "यह कार्ड वॉल्ट से हमेशा के लिए हट जाएगा।",
                                "આ કાર્ડ વૉલ્ટમાંથી કાયમ માટે દૂર થઈ જશે.")
                        : Lang.tr(this, "This removes the login permanently from your vault.",
                                "यह लॉगिन वॉल्ट से हमेशा के लिए हट जाएगा।",
                                "આ લૉગિન વૉલ્ટમાંથી કાયમ માટે દૂર થઈ જશે.");
                UiHelper.showGlassConfirm(this, Lang.tr(this, "Danger Zone", "सावधान", "સાવધાન"),
                        Lang.tr(this, "Delete \"" + itemName + "\"?", "हटाएँ \"" + itemName + "\"?", "\"" + itemName + "\" કાઢી નાખવું છે?"),
                        delMsg,
                        Lang.tr(this, "Delete", "हटाएँ", "કાઢી નાખો"), true, () -> {
                            AppExecutors.DISK.execute(() -> {
                                try {
                                    final VaultEntry deletedCopy = e.copy();
                                    VaultSession.deleteEntry(this, e.id);
                                    runOnUiThread(() -> {
                                        if (isFinishing() || isDestroyed()) return;
                                        AnimHelper.animateRowCollapse(rowView, () -> refreshVaultList(false));
                                        showUndoDeleteBar(deletedCopy);
                                    });
                                } catch (Exception ex) {
                                    runOnUiThread(() -> UiHelper.toast(this, Lang.tr(this, "Delete failed", "हटाना विफल", "કાઢવામાં નિષ્ફળ")));
                                }
                            });
                        });
            }
        });
    }

    // ==================== SECURITY DASHBOARD TAB (REPLACES GENERATOR IN DOCK) ====================
    private void buildSecurityTab(LinearLayout body) {
        LinearLayout header = new LinearLayout(this);
        header.setOrientation(LinearLayout.VERTICAL);
        header.setPadding(UiHelper.dp(this, 18), UiHelper.dp(this, 14), UiHelper.dp(this, 18), UiHelper.dp(this, 10));
        TextView sTitle = UiHelper.label(this, Lang.tr(this, "Security", "सुरक्षा", "સુરક્ષા"), 34, UiHelper.TEXT, true);
        sTitle.setLetterSpacing(-0.04f);
        header.addView(sTitle);
        header.addView(UiHelper.label(this,
                Lang.tr(this, "Vault health, audit, quick tools & pinned", "सुरक्षा स्कोर, सुधार सूची, टूल्स और पिन", "સુરક્ષા સ્કોર, સુધારા યાદી, ટૂલ્સ અને પિન"),
                13, UiHelper.TEXT_MUTED, false));
        body.addView(header);

        ScrollView scroll = new ScrollView(this);
        scroll.setVerticalScrollBarEnabled(false);
        LinearLayout content = new LinearLayout(this);
        content.setOrientation(LinearLayout.VERTICAL);
        content.setPadding(UiHelper.dp(this, 16), UiHelper.dp(this, 2), UiHelper.dp(this, 16), UiHelper.dp(this, 138));
        scroll.addView(content);
        body.addView(scroll, new LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, 0, 1f));

        List<VaultEntry> all = VaultSession.getEntriesCopy(this);
        Map<String, Integer> pwCounts = new HashMap<>();
        int weak = 0, cardsCount = 0, loginCount = 0;
        List<VaultEntry> pinned = new ArrayList<>();
        List<VaultEntry> cardWatch = new ArrayList<>();
        for (VaultEntry e : all) {
            if (e.favorite) pinned.add(e);
            if (e.isCard()) {
                cardsCount++;
                if (e.isCardExpired() || e.isCardExpiringSoon()) cardWatch.add(e);
                continue;
            }
            loginCount++;
            if (e.isWeakPassword()) weak++;
            String p = e.password == null ? "" : e.password;
            if (!p.isEmpty()) pwCounts.put(p, pwCounts.getOrDefault(p, 0) + 1);
        }
        int reused = 0;
        List<VaultEntry> risks = new ArrayList<>();
        for (VaultEntry e : all) {
            if (e.isCard()) continue;
            boolean isWeak = e.isWeakPassword();
            boolean isReused = e.password != null && !e.password.isEmpty() && pwCounts.getOrDefault(e.password, 0) > 1;
            if (isReused) reused++;
            if (isWeak || isReused) risks.add(e);
        }
        int strongCount = Math.max(0, loginCount - risks.size());
        int score = loginCount == 0 ? 0 : (int) Math.max(10, Math.min(100,
                Math.round((1.0 - Math.min(0.9, (weak * 1.0 + reused * 0.7) / loginCount)) * 100)));

        // 1. Hero Score Ring + 4-KPI Count-Up Strip
        LinearLayout hero = UiHelper.card(this, UiHelper.SURFACE, UiHelper.STROKE, 24, 18);
        hero.setGravity(Gravity.CENTER_HORIZONTAL);
        AnimHelper.ScoreRingView ring = new AnimHelper.ScoreRingView(this);
        hero.addView(ring, new LinearLayout.LayoutParams(UiHelper.dp(this, 126), UiHelper.dp(this, 126)));
        ring.setScore(score, loginCount > 0, true);
        if (loginCount > 0 && score == 100 && workspaceAmbientHost != null) {
            AnimHelper.fireConfetti(workspaceAmbientHost);
        }

        String hMsg = loginCount == 0
                ? Lang.tr(this, "Add logins to analyze vault security", "सुरक्षा देखने के लिए लॉगिन जोड़ें", "સુરક્ષા જોવા લૉગિન ઉમેરો")
                : (score == 100
                        ? Lang.tr(this, "All passwords are strong & unique!", "सभी पासवर्ड मज़बूत और अलग हैं!", "બધા પાસવર્ડ મજબૂત અને અલગ છે!")
                        : Lang.tr(this, risks.size() + " login(s) need attention", risks.size() + " लॉगिन सुधारने की ज़रूरत है", risks.size() + " લૉગિન સુધારવા જરૂરી છે"));
        TextView msgTv = UiHelper.label(this, hMsg, 14, loginCount == 0 ? UiHelper.TEXT_SEC : (score >= 85 ? UiHelper.OK : UiHelper.WARN), true);
        msgTv.setGravity(Gravity.CENTER);
        hero.addView(msgTv, UiHelper.lpMatchWrap(this, 12, 12));

        LinearLayout kpi = new LinearLayout(this);
        kpi.setOrientation(LinearLayout.HORIZONTAL);
        TextView stNum = UiHelper.label(this, "0", 19, UiHelper.OK, true);
        TextView wkNum = UiHelper.label(this, "0", 19, weak > 0 ? UiHelper.WARN : UiHelper.TEXT_SEC, true);
        TextView ruNum = UiHelper.label(this, "0", 19, reused > 0 ? UiHelper.DANGER : UiHelper.TEXT_SEC, true);
        TextView cdNum = UiHelper.label(this, "0", 19, UiHelper.ACCENT_LIGHT, true);
        AnimHelper.animateCount(stNum, 0, strongCount, "", "", 440);
        AnimHelper.animateCount(wkNum, 0, weak, "", "", 440);
        AnimHelper.animateCount(ruNum, 0, reused, "", "", 440);
        AnimHelper.animateCount(cdNum, 0, cardsCount, "", "", 440);
        kpi.addView(buildHeroStatCell(Lang.tr(this, "STRONG", "मज़बूत", "મજબૂત"), stNum, null),
                new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f));
        kpi.addView(buildHeroStatCell(Lang.tr(this, "WEAK", "कमज़ोर", "નબળા"), wkNum, null),
                new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f));
        kpi.addView(buildHeroStatCell(Lang.tr(this, "REUSED", "दोहराए", "ફરી"), ruNum, null),
                new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f));
        final int totalCardsFinal = cardsCount;
        kpi.addView(buildHeroStatCell(Lang.tr(this, "CARDS", "कार्ड", "કાર્ડ"), cdNum, v -> {
                    if (totalCardsFinal == 0) {
                        Intent ci = new Intent(this, EditEntryActivity.class);
                        ci.putExtra(EditEntryActivity.EXTRA_ITEM_TYPE, VaultEntry.TYPE_CARD);
                        startActivity(ci);
                    } else {
                        sortMode = SORT_CARDS;
                        switchTab(TAB_VAULT, 0, true);
                    }
                }),
                new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f));
        hero.addView(kpi);
        content.addView(hero, UiHelper.lpMatchWrap(this, 0, 18));
        AnimHelper.staggerSection(hero, 0);

        // 2. Quick Tools (Generator Sheet, Security Audit, Backup)
        content.addView(UiHelper.sectionHeader(this, Lang.tr(this, "Quick Tools", "सुरक्षा टूल्स", "સુરક્ષા ટૂલ્સ")),
                UiHelper.lpMatchWrap(this, 2, 8));
        LinearLayout tools = UiHelper.groupedCard(this);
        tools.addView(UiHelper.actionRow(this, R.drawable.ic_key, UiHelper.ACCENT_LIGHT, UiHelper.ACCENT_SOFT,
                Lang.tr(this, "Password Generator", "पासवर्ड जनरेटर", "પાસવર્ડ જનરેટર"),
                Lang.tr(this, "Create strong random keys & PINs", "मज़बूत पासवर्ड और पिन बनाएँ", "મજબૂત પાસવર્ડ અને પિન બનાવો"),
                Lang.tr(this, "Open", "खोलें", "ખોલો"), true, v -> showGeneratorSheet()));
        tools.addView(UiHelper.insetDivider(this, 58));
        tools.addView(UiHelper.actionRow(this, R.drawable.ic_shield, UiHelper.OK, UiHelper.OK_SOFT,
                Lang.tr(this, "Security Audit", "सुरक्षा जाँच (E2EE)", "સુરક્ષા તપાસ (E2EE)"),
                Lang.tr(this, "Live cipher & device protection check", "एन्क्रिप्शन व फ़ोन सुरक्षा स्थिति", "એન્ક્રિપ્શન અને ફોન સુરક્ષા સ્થિતિ"),
                null, true, v -> showSecurityAuditSheet()));
        tools.addView(UiHelper.insetDivider(this, 58));
        tools.addView(UiHelper.actionRow(this, R.drawable.ic_apps, UiHelper.OK, UiHelper.OK_SOFT,
                Lang.tr(this, "Import from Chrome / CSV", "Chrome / CSV से इम्पोर्ट करें", "Chrome / CSV માંથી ઇમ્પોર્ટ"),
                Lang.tr(this, "Offline import (Chrome, Brave, Bitwarden)", "ऑफ़लाइन इम्पोर्ट (Chrome, Bitwarden)", "ઓફલાઇન ઇમ્પોર્ટ (Chrome, Bitwarden)"),
                null, true, v -> startImportCsv()));
        tools.addView(UiHelper.insetDivider(this, 58));
        tools.addView(UiHelper.actionRow(this, R.drawable.ic_history, UiHelper.INDIGO, UiHelper.ACCENT_SOFT,
                Lang.tr(this, "Export Encrypted Backup", "एन्क्रिप्टेड बैकअप लें", "એન્ક્રિપ્ટેડ બેકઅપ લો"),
                Lang.tr(this, "Save a safe .json copy offline", "सुरक्षित .json फ़ाइल सेव करें", "સુરક્ષિત .json ફાઇલ સેવ કરો"),
                null, true, v -> startExportBackup()));
        content.addView(tools, UiHelper.lpMatchWrap(this, 0, 18));
        AnimHelper.staggerSection(tools, 1);

        // 2.5 Card Expiry Watchlist (Expired or <= 60 days)
        if (!cardWatch.isEmpty()) {
            content.addView(UiHelper.sectionHeader(this, Lang.tr(this, "Card Watchlist", "कार्ड समाप्ति चेतावनी", "કાર્ડ સમાપ્તિ ચેતવણી")),
                    UiHelper.lpMatchWrap(this, 2, 8));
            LinearLayout cwCard = UiHelper.groupedCard(this);
            for (int i = 0; i < cardWatch.size(); i++) {
                final VaultEntry cw = cardWatch.get(i);
                if (i > 0) cwCard.addView(UiHelper.insetDivider(this, 58));
                boolean isExp = cw.isCardExpired();
                cwCard.addView(UiHelper.actionRow(this, R.drawable.ic_credit_card,
                        isExp ? UiHelper.DANGER : UiHelper.WARN,
                        isExp ? UiHelper.DANGER_SOFT : UiHelper.WARN_SOFT,
                        cw.displayTitle(),
                        isExp ? Lang.tr(this, "Expired (" + cw.cardExpiry + ")", "समाप्त हो गया (" + cw.cardExpiry + ")", "સમાપ્ત થયું (" + cw.cardExpiry + ")")
                                : Lang.tr(this, "Expiring soon (" + cw.cardExpiry + ")", "जल्द समाप्त होगा (" + cw.cardExpiry + ")", "જલ્દી સમાપ્ત થશે (" + cw.cardExpiry + ")"),
                        Lang.tr(this, "Update", "बदलें", "અપડેટ"), true, v -> {
                            Intent ei = new Intent(this, EditEntryActivity.class);
                            ei.putExtra(EditEntryActivity.EXTRA_ENTRY_ID, cw.id);
                            ei.putExtra(EditEntryActivity.EXTRA_ITEM_TYPE, VaultEntry.TYPE_CARD);
                            startActivity(ei);
                        }));
            }
            content.addView(cwCard, UiHelper.lpMatchWrap(this, 0, 18));
            AnimHelper.staggerSection(cwCard, 2);
        }

        // 3. Fix Weak / Reused Queue
        if (!risks.isEmpty()) {
            content.addView(UiHelper.sectionHeader(this, Lang.tr(this, "Needs Attention", "तुरंत सुधारें", "તરત સુધારો")),
                    UiHelper.lpMatchWrap(this, 2, 8));
            LinearLayout riskCard = UiHelper.groupedCard(this);
            int max = Math.min(risks.size(), 6);
            for (int i = 0; i < max; i++) {
                final VaultEntry target = risks.get(i);
                if (i > 0) riskCard.addView(UiHelper.insetDivider(this, 58));
                riskCard.addView(UiHelper.actionRow(this, R.drawable.ic_key, UiHelper.WARN, UiHelper.WARN_SOFT,
                        target.title,
                        target.isWeakPassword()
                                ? Lang.tr(this, "Weak password", "कमज़ोर पासवर्ड", "નબળો પાસવર્ડ")
                                : Lang.tr(this, "Reused password", "दोहराया पासवर्ड", "ફરી વપરાયેલો પાસવર્ડ"),
                        Lang.tr(this, "Fix", "ठीक करें", "સુધારો"), true, v -> {
                            Intent ei = new Intent(this, EditEntryActivity.class);
                            ei.putExtra(EditEntryActivity.EXTRA_ENTRY_ID, target.id);
                            startActivity(ei);
                        }));
            }
            content.addView(riskCard, UiHelper.lpMatchWrap(this, 0, 18));
            AnimHelper.staggerSection(riskCard, 2);
        }

        // 4. Favorites / Pinned Quick Access
        if (!pinned.isEmpty()) {
            content.addView(UiHelper.sectionHeader(this, Lang.tr(this, "Pinned Favorites", "पिन किए लॉगिन", "પિન કરેલા લૉગિન")),
                    UiHelper.lpMatchWrap(this, 2, 8));
            LinearLayout pinCard = UiHelper.groupedCard(this);
            for (int i = 0; i < pinned.size(); i++) {
                final VaultEntry pe = pinned.get(i);
                if (i > 0) pinCard.addView(UiHelper.insetDivider(this, 58));
                pinCard.addView(UiHelper.actionRow(this,
                        pe.isCard() ? R.drawable.ic_credit_card : R.drawable.ic_star_filled,
                        UiHelper.WARN, UiHelper.WARN_SOFT,
                        pe.displayTitle(), pe.displaySubtitle(),
                        Lang.tr(this, "Copy", "कॉपी", "કોપી"), true, v -> {
                            String val = pe.isCard() ? VaultEntry.digitsOnly(pe.cardNumber) : pe.password;
                            String lbl = pe.isCard()
                                    ? Lang.tr(this, "Card number", "कार्ड नंबर", "કાર્ડ નંબર")
                                    : Lang.tr(this, "Password", "पासवर्ड", "પાસવર્ડ");
                            UiHelper.copyToClipboard(this, lbl, val, true);
                        }));
            }
            content.addView(pinCard, UiHelper.lpMatchWrap(this, 0, 10));
            AnimHelper.staggerSection(pinCard, 3);
        }
    }

    private void showGeneratorSheet() {
        LinearLayout sheet = UiHelper.glassModalCard(this, 28, 14);
        sheet.addView(UiHelper.sheetHandle(this));
        LinearLayout holder = new LinearLayout(this);
        holder.setOrientation(LinearLayout.VERTICAL);
        buildGeneratorTab(holder, true);
        int maxH = Math.max(UiHelper.dp(this, 240), Math.min(UiHelper.dp(this, 560),
                getResources().getDisplayMetrics().heightPixels - UiHelper.dp(this, 200)));
        sheet.addView(holder, new LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, maxH));
        AlertDialog[] ref = new AlertDialog[1];
        Button done = UiHelper.secondaryButton(this, Lang.tr(this, "Done", "हो गया", "થઈ ગયું"));
        done.setOnClickListener(v -> { if (ref[0] != null) ref[0].dismiss(); });
        sheet.addView(done, UiHelper.lpMatchWrap(this, 8, 2));
        ref[0] = UiHelper.showGlassSheet(this, sheet, true);
    }

    private String formatCrackEstimate(double bits) {
        if (bits < 28) return Lang.tr(this, "Instant", "तुरंत", "તરત");
        if (bits < 40) return Lang.tr(this, "Minutes", "कुछ मिनट", "થોડી મિનિટ");
        if (bits < 52) return Lang.tr(this, "Days", "कुछ दिन", "થોડા દિવસ");
        if (bits < 64) return Lang.tr(this, "Years", "कई साल", "ઘણાં વર્ષ");
        if (bits < 80) return Lang.tr(this, "Centuries", "सदियों तक", "સદીઓ સુધી");
        if (bits < 100) return Lang.tr(this, "Millions of yrs", "लाखों साल", "લાખો વર્ષ");
        return Lang.tr(this, "Cosmic safe", "बेहद सुरक्षित", "અત્યંત સુરક્ષિત");
    }

    private View buildGlyphSquare(String glyph, int fgColor, int bgColor, int strokeColor) {
        TextView tv = UiHelper.label(this, glyph, 14, fgColor, true);
        tv.setTypeface(Typeface.MONOSPACE, Typeface.BOLD);
        tv.setGravity(Gravity.CENTER);
        tv.setIncludeFontPadding(false);
        tv.setBackground(UiHelper.liquidGlass(this, bgColor, bgColor,
                UiHelper.isDark() ? 0x26FFFFFF : 0x80FFFFFF, strokeColor, 11));
        int sz = UiHelper.dp(this, 36);
        tv.setLayoutParams(new LinearLayout.LayoutParams(sz, sz));
        return tv;
    }

    private LinearLayout buildPoolToggleRow(String glyph, int fg, int bg, int rim,
                                            String title, String subtitle, Switch sw) {
        LinearLayout row = new LinearLayout(this);
        row.setOrientation(LinearLayout.HORIZONTAL);
        row.setGravity(Gravity.CENTER_VERTICAL);
        row.setMinimumHeight(UiHelper.dp(this, 58));
        row.setPadding(UiHelper.dp(this, 14), UiHelper.dp(this, 10), UiHelper.dp(this, 14), UiHelper.dp(this, 10));
        row.addView(buildGlyphSquare(glyph, fg, bg, rim));

        LinearLayout textCol = new LinearLayout(this);
        textCol.setOrientation(LinearLayout.VERTICAL);
        TextView t = UiHelper.label(this, title, 15, UiHelper.TEXT, false);
        t.setTypeface(UiHelper.getFont(this, 600));
        t.setSingleLine(true);
        t.setEllipsize(TextUtils.TruncateAt.END);
        textCol.addView(t);
        TextView s = UiHelper.label(this, subtitle, 12, UiHelper.TEXT_SEC, false);
        s.setSingleLine(true);
        s.setEllipsize(TextUtils.TruncateAt.END);
        LinearLayout.LayoutParams slp = new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT);
        slp.topMargin = UiHelper.dp(this, 1);
        textCol.addView(s, slp);
        LinearLayout.LayoutParams tLp = new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f);
        tLp.setMarginStart(UiHelper.dp(this, 12));
        tLp.setMarginEnd(UiHelper.dp(this, 10));
        row.addView(textCol, tLp);

        sw.setText("");
        sw.setThumbTintList(AnimHelper.accentToggleTint());
        sw.setTrackTintList(AnimHelper.switchTrackTint());
        row.addView(sw);
        row.setOnClickListener(v -> {
            v.performHapticFeedback(HapticFeedbackConstants.CLOCK_TICK);
            if (sw.isEnabled()) sw.setChecked(!sw.isChecked());
        });
        return row;
    }

    private LinearLayout buildCompChip(String label, int dotColor) {
        LinearLayout chip = new LinearLayout(this);
        chip.setOrientation(LinearLayout.HORIZONTAL);
        chip.setGravity(Gravity.CENTER_VERTICAL);
        chip.setBackground(UiHelper.roundRect(
                UiHelper.isDark() ? 0x16FFFFFF : 0x0D0B0F19,
                UiHelper.isDark() ? 0x1CFFFFFF : 0x140B0F19, 1, this, 10));
        chip.setPadding(UiHelper.dp(this, 8), UiHelper.dp(this, 4), UiHelper.dp(this, 8), UiHelper.dp(this, 4));
        View dot = new View(this);
        dot.setBackground(UiHelper.roundRect(dotColor, 0, 0, this, 3));
        LinearLayout.LayoutParams dlp = new LinearLayout.LayoutParams(UiHelper.dp(this, 6), UiHelper.dp(this, 6));
        dlp.setMarginEnd(UiHelper.dp(this, 5));
        chip.addView(dot, dlp);
        TextView tv = UiHelper.label(this, label, 11, UiHelper.TEXT_SEC, true);
        tv.setTypeface(Typeface.MONOSPACE, Typeface.BOLD);
        tv.setIncludeFontPadding(false);
        chip.addView(tv);
        return chip;
    }

    // ==================== PASSWORD GENERATOR (FLAGSHIP REDESIGN) ====================
    private void buildGeneratorTab(LinearLayout body) {
        buildGeneratorTab(body, false);
    }

    private void buildGeneratorTab(LinearLayout body, boolean inSheet) {
        // 1. Clean Masthead
        LinearLayout header = new LinearLayout(this);
        header.setOrientation(LinearLayout.HORIZONTAL);
        header.setGravity(Gravity.CENTER_VERTICAL);
        header.setPadding(UiHelper.dp(this, inSheet ? 6 : 18), UiHelper.dp(this, inSheet ? 2 : 14),
                UiHelper.dp(this, inSheet ? 6 : 18), UiHelper.dp(this, 10));

        LinearLayout titleCol = new LinearLayout(this);
        titleCol.setOrientation(LinearLayout.VERTICAL);
        TextView gTitle = UiHelper.label(this,
                Lang.tr(this, "Password Generator", "पासवर्ड जनरेटर", "પાસવર્ડ જનરેટર"),
                inSheet ? 23 : 28, UiHelper.TEXT, true);
        gTitle.setLetterSpacing(-0.035f);
        gTitle.setSingleLine(true);
        gTitle.setEllipsize(TextUtils.TruncateAt.END);
        titleCol.addView(gTitle);
        TextView gSub = UiHelper.label(this,
                Lang.tr(this, "Cryptographic keys crafted offline", "ऑफ़लाइन तैयार सुरक्षित पासवर्ड", "ઑફલાઇન બનતા સુરક્ષિત પાસવર્ડ"),
                12, UiHelper.TEXT_SEC, false);
        LinearLayout.LayoutParams subLp = new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT);
        subLp.topMargin = UiHelper.dp(this, 2);
        titleCol.addView(gSub, subLp);
        header.addView(titleCol, new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f));

        TextView offlineChip = UiHelper.badge(this,
                Lang.tr(this, "CSPRNG", "सुरक्षित", "સુરક્ષિત"),
                UiHelper.ACCENT_LIGHT, UiHelper.ACCENT_SOFT, 0x403B82F6);
        header.addView(offlineChip);
        body.addView(header);

        ScrollView scroll = new ScrollView(this);
        scroll.setVerticalScrollBarEnabled(false);
        LinearLayout content = new LinearLayout(this);
        content.setOrientation(LinearLayout.VERTICAL);
        content.setPadding(UiHelper.dp(this, inSheet ? 4 : 16), UiHelper.dp(this, 4),
                UiHelper.dp(this, inSheet ? 4 : 16), UiHelper.dp(this, inSheet ? 16 : 138));
        scroll.addView(content);
        body.addView(scroll, new LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, 0, 1f));

        if (currentGenPw.isEmpty()) {
            currentGenPw = PasswordGen.generate(genLength, genUpper, genLower, genDigits, genSymbols, genNoAmb);
        }

        // 2. Hero Generated Password Vault Card
        LinearLayout outCard = UiHelper.card(this, UiHelper.SURFACE, UiHelper.STROKE, 26, 18);

        LinearLayout genTop = new LinearLayout(this);
        genTop.setOrientation(LinearLayout.HORIZONTAL);
        genTop.setGravity(Gravity.CENTER_VERTICAL);
        ImageView shieldMini = new ImageView(this);
        shieldMini.setImageResource(R.drawable.ic_shield_mono);
        shieldMini.setScaleType(ImageView.ScaleType.FIT_CENTER);
        shieldMini.setColorFilter(UiHelper.ACCENT_LIGHT);
        LinearLayout.LayoutParams smLp = new LinearLayout.LayoutParams(UiHelper.dp(this, 14), UiHelper.dp(this, 14));
        smLp.setMarginEnd(UiHelper.dp(this, 6));
        genTop.addView(shieldMini, smLp);
        TextView genMicro = UiHelper.label(this,
                Lang.tr(this, "GENERATED PASSWORD", "बनाया गया पासवर्ड", "બનેલો પાસવર્ડ"),
                10, UiHelper.TEXT_MUTED, true);
        genMicro.setLetterSpacing(0.10f);
        genTop.addView(genMicro, new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f));
        TextView strength = UiHelper.badge(this, "", UiHelper.OK, UiHelper.OK_SOFT, 0);
        genTop.addView(strength);
        outCard.addView(genTop, UiHelper.lpMatchWrap(this, 0, 12));

        // Recessed Cipher Well
        FrameLayout pwWellHost = new FrameLayout(this);
        pwWellHost.setClipChildren(true);
        pwWellHost.setClipToOutline(true);
        pwWellHost.setBackground(UiHelper.liquidGlass(this,
                UiHelper.GLASS_WELL_TOP, UiHelper.GLASS_WELL_BOT,
                UiHelper.isDark() ? 0x1AFFFFFF : 0xFFFFFFFF,
                UiHelper.isDark() ? 0x2AFFFFFF : 0x1A0B0F19, 20));
        LinearLayout pwWell = new LinearLayout(this);
        pwWell.setOrientation(LinearLayout.VERTICAL);
        pwWell.setGravity(Gravity.CENTER_HORIZONTAL);
        pwWell.setPadding(UiHelper.dp(this, 18), UiHelper.dp(this, 24), UiHelper.dp(this, 18), UiHelper.dp(this, 18));

        TextView pwText = UiHelper.label(this, "", genLength > 36 ? 15 : (genLength > 24 ? 17 : (genLength > 16 ? 19 : 23)),
                UiHelper.TEXT, true);
        pwText.setTypeface(Typeface.MONOSPACE, Typeface.BOLD);
        pwText.setText(AnimHelper.colorizePassword(currentGenPw));
        pwText.setTextIsSelectable(true);
        pwText.setLetterSpacing(0.03f);
        pwText.setGravity(Gravity.CENTER);
        pwText.setLineSpacing(UiHelper.dp(this, 6), 1f);
        pwWell.addView(pwText, new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT));

        // Live character composition legend strip inside well
        LinearLayout compRow = new LinearLayout(this);
        compRow.setOrientation(LinearLayout.HORIZONTAL);
        compRow.setGravity(Gravity.CENTER);
        LinearLayout.LayoutParams compLp = new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.WRAP_CONTENT);
        compLp.topMargin = UiHelper.dp(this, 14);
        pwWell.addView(compRow, compLp);

        pwWellHost.addView(pwWell, new FrameLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT));
        AnimHelper.ShimmerSweepView pwShimmer = new AnimHelper.ShimmerSweepView(this, 20, false);
        pwWellHost.addView(pwShimmer, new FrameLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.MATCH_PARENT));
        outCard.addView(pwWellHost, UiHelper.lpMatchWrap(this, 0, 14));

        // Animated Strength Meter + Dual Telemetry Strip
        AnimHelper.StrengthBarView bar = new AnimHelper.StrengthBarView(this);
        outCard.addView(bar, new LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, UiHelper.dp(this, 6)));

        LinearLayout teleRow = new LinearLayout(this);
        teleRow.setOrientation(LinearLayout.HORIZONTAL);
        teleRow.setGravity(Gravity.CENTER_VERTICAL);
        TextView bitsTv = UiHelper.label(this, "", 12, UiHelper.TEXT_SEC, true);
        TextView crackTv = UiHelper.label(this, "", 12, UiHelper.TEXT_MUTED, false);
        teleRow.addView(bitsTv, new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f));
        teleRow.addView(crackTv);
        outCard.addView(teleRow, UiHelper.lpMatchWrap(this, 8, 16));

        Runnable updateMeta = () -> {
            pwText.setTextSize(TypedValue.COMPLEX_UNIT_SP,
                    genLength > 36 ? 15 : (genLength > 24 ? 17 : (genLength > 16 ? 19 : 23)));
            double bits = PasswordGen.estimateEntropyBits(currentGenPw);
            int col = PasswordGen.strengthColor(bits);
            bar.setStrength(bits, true);
            strength.setText(PasswordGen.strengthLabel(this, bits).toUpperCase(Locale.ROOT));
            strength.setTextColor(col);
            strength.setBackground(UiHelper.liquidGlass(this,
                    (col & 0x00FFFFFF) | 0x22000000, (col & 0x00FFFFFF) | 0x1A000000,
                    0x20FFFFFF, (col & 0x00FFFFFF) | 0x55000000, 20));
            bitsTv.setText(Math.round(bits) + " " + Lang.tr(this, "bits entropy", "बिट्स शक्ति", "બિટ્સ શક્તિ"));
            bitsTv.setTextColor(col);
            crackTv.setText(Lang.tr(this, "Crack: ", "सुरक्षा: ", "સુરક્ષા: ") + formatCrackEstimate(bits));

            int letters = 0, digits = 0, symbols = 0;
            for (int i = 0; i < currentGenPw.length(); i++) {
                char ch = currentGenPw.charAt(i);
                if (ch >= '0' && ch <= '9') digits++;
                else if ((ch >= 'A' && ch <= 'Z') || (ch >= 'a' && ch <= 'z')) letters++;
                else symbols++;
            }
            compRow.removeAllViews();
            int gap = UiHelper.dp(this, 6);
            if (letters > 0) {
                LinearLayout c = buildCompChip("Aa " + letters, UiHelper.TEXT);
                LinearLayout.LayoutParams clp = new LinearLayout.LayoutParams(
                        ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.WRAP_CONTENT);
                clp.setMarginEnd(digits > 0 || symbols > 0 ? gap : 0);
                compRow.addView(c, clp);
            }
            if (digits > 0) {
                LinearLayout c = buildCompChip("09 " + digits, UiHelper.ACCENT_LIGHT);
                LinearLayout.LayoutParams clp = new LinearLayout.LayoutParams(
                        ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.WRAP_CONTENT);
                clp.setMarginEnd(symbols > 0 ? gap : 0);
                compRow.addView(c, clp);
            }
            if (symbols > 0) {
                compRow.addView(buildCompChip("!# " + symbols, UiHelper.ACCENT2));
            }
        };
        updateMeta.run();

        Runnable regenAnim = () -> {
            currentGenPw = PasswordGen.generate(genLength, genUpper, genLower, genDigits, genSymbols, genNoAmb);
            AnimHelper.scrambleReveal(pwText, currentGenPw);
            pwShimmer.sweepOnce();
            updateMeta.run();
        };
        Runnable regenFast = () -> {
            AnimHelper.cancelScramble(pwText);
            currentGenPw = PasswordGen.generate(genLength, genUpper, genLower, genDigits, genSymbols, genNoAmb);
            pwText.setText(AnimHelper.colorizePassword(currentGenPw));
            updateMeta.run();
        };

        // Balanced Primary Copy + Frosted Regenerate Icon Orb
        LinearLayout btnRow = new LinearLayout(this);
        btnRow.setOrientation(LinearLayout.HORIZONTAL);
        btnRow.setGravity(Gravity.CENTER_VERTICAL);

        Button copy = UiHelper.primaryButton(this, Lang.tr(this, "Copy Password", "पासवर्ड कॉपी करें", "પાસવર્ડ કોપી કરો"));
        copy.setMinHeight(UiHelper.dp(this, 50));
        copy.setMinimumHeight(UiHelper.dp(this, 50));
        copy.setOnClickListener(v -> {
            v.performHapticFeedback(HapticFeedbackConstants.CLOCK_TICK);
            final int tok = (copy.getTag() instanceof Integer ? (Integer) copy.getTag() : 0) + 1;
            copy.setTag(tok);
            UiHelper.copyToClipboard(this, "Generated password", currentGenPw, true);
            copy.setText(Lang.tr(this, "Copied ✓", "कॉपी हुआ ✓", "કોપી થયું ✓"));
            copy.setBackground(UiHelper.rippleGradient(UiHelper.OK, UiHelper.OK, this, 16));
            AnimHelper.bump(copy, 1.03f);
            pwShimmer.sweepOnce();
            copy.postDelayed(() -> {
                if (copy.isAttachedToWindow() && Integer.valueOf(tok).equals(copy.getTag())) {
                    copy.setText(Lang.tr(this, "Copy Password", "पासवर्ड कॉपी करें", "પાસવર્ડ કોપી કરો"));
                    copy.setBackground(UiHelper.rippleGradient(UiHelper.ACCENT, UiHelper.ACCENT_DEEP, this, 16));
                }
            }, 1300);
        });
        LinearLayout.LayoutParams copyLp = new LinearLayout.LayoutParams(0, UiHelper.dp(this, 50), 1f);
        copyLp.setMarginEnd(UiHelper.dp(this, 10));
        btnRow.addView(copy, copyLp);

        ImageButton regenOrb = UiHelper.iconButton(this, R.drawable.ic_refresh, UiHelper.TEXT,
                UiHelper.isDark() ? UiHelper.SURFACE2 : 0xFFE6ECF5, 50);
        regenOrb.setContentDescription(Lang.tr(this, "Regenerate", "नया बनाएँ", "નવું બનાવો"));
        regenOrb.setPadding(UiHelper.dp(this, 14), UiHelper.dp(this, 14), UiHelper.dp(this, 14), UiHelper.dp(this, 14));
        regenOrb.setOnClickListener(v -> {
            v.performHapticFeedback(HapticFeedbackConstants.CLOCK_TICK);
            AnimHelper.spinOnce(regenOrb, 360f, 380);
            regenAnim.run();
        });
        btnRow.addView(regenOrb, new LinearLayout.LayoutParams(UiHelper.dp(this, 50), UiHelper.dp(this, 50)));
        outCard.addView(btnRow);

        content.addView(outCard, UiHelper.lpMatchWrap(this, 0, 18));
        AnimHelper.staggerSection(outCard, 0);
        pwWellHost.postDelayed(pwShimmer::sweepOnce, 300);

        // 3. Sliding Segmented Presets Rail
        content.addView(UiHelper.sectionHeader(this, Lang.tr(this, "Quick Presets", "त्वरित प्रीसेट", "ઝડપી પ્રીસેટ")),
                UiHelper.lpMatchWrap(this, 2, 8));
        FrameLayout segHost = new FrameLayout(this);
        segHost.setBackground(UiHelper.liquidGlass(this,
                UiHelper.GLASS_GROUP_TOP, UiHelper.GLASS_GROUP_BOT,
                UiHelper.isDark() ? 0x1AFFFFFF : 0xD0FFFFFF, UiHelper.STROKE, 16));
        segHost.setPadding(UiHelper.dp(this, 4), UiHelper.dp(this, 4), UiHelper.dp(this, 4), UiHelper.dp(this, 4));
        View presetPill = new View(this);
        presetPill.setAlpha(0f);
        presetPill.setBackground(UiHelper.liquidGlass(this, UiHelper.ACCENT, UiHelper.ACCENT_DEEP,
                0x44FFFFFF, 0x5593C5FD, 12));
        segHost.addView(presetPill, new FrameLayout.LayoutParams(
                UiHelper.dp(this, 60), UiHelper.dp(this, 38), Gravity.START | Gravity.CENTER_VERTICAL));

        LinearLayout seg = new LinearLayout(this);
        seg.setOrientation(LinearLayout.HORIZONTAL);
        String[] pNames = {"PIN 8", "16", "24", "32"};
        int[] pLens = {8, 16, 24, 32};
        final List<Button> presetBtns = new ArrayList<>();
        final SeekBar[] sbHolder = new SeekBar[1];
        final TextView[] lenBadgeHolder = new TextView[1];
        final Switch[] swHolders = new Switch[5];
        final boolean[] presetUpdating = {false};
        final boolean[] presetFirst = {true};

        final Runnable[] stylePresetsRef = new Runnable[1];
        stylePresetsRef[0] = () -> {
            int selIdx = -1;
            for (int j = 0; j < presetBtns.size(); j++) {
                boolean isSel = (j == 0 && !genUpper && !genLower && !genSymbols && genLength == 8)
                        || (j > 0 && genUpper && genLower && genDigits && genSymbols && genLength == pLens[j]);
                if (isSel) selIdx = j;
                presetBtns.get(j).setTextColor(isSel ? UiHelper.ON_ACCENT : UiHelper.TEXT_SEC);
                presetBtns.get(j).setTypeface(UiHelper.getFont(this, isSel ? 700 : 500));
            }
            if (selIdx < 0) {
                presetPill.animate().alpha(0f).setDuration(140).start();
            } else {
                Button target = presetBtns.get(selIdx);
                if (target.getWidth() > 0) {
                    ViewGroup.LayoutParams pp = presetPill.getLayoutParams();
                    if (pp.width != target.getWidth()) {
                        pp.width = target.getWidth();
                        presetPill.setLayoutParams(pp);
                    }
                    if (presetFirst[0] || !AnimHelper.motionEnabled(this)) {
                        presetFirst[0] = false;
                        presetPill.setTranslationX(target.getX());
                        presetPill.setAlpha(1f);
                    } else {
                        presetPill.animate().alpha(1f).translationX(target.getX()).setDuration(260)
                                .setInterpolator(AnimHelper.EASE_SPRING).start();
                    }
                }
            }
        };
        Runnable stylePresets = () -> stylePresetsRef[0].run();

        for (int i = 0; i < pNames.length; i++) {
            final int idx = i;
            Button pb = UiHelper.pillButton(this, pNames[i], UiHelper.TEXT_SEC,
                    UiHelper.roundRect(Color.TRANSPARENT, 0, 0, this, 12), 13, 8);
            pb.setOnClickListener(v -> {
                v.performHapticFeedback(HapticFeedbackConstants.CLOCK_TICK);
                presetUpdating[0] = true;
                if (idx == 0) { genLength = 8; genUpper = false; genLower = false; genDigits = true; genSymbols = false; genNoAmb = false; }
                else { genLength = pLens[idx]; genUpper = true; genLower = true; genDigits = true; genSymbols = true; genNoAmb = true; }
                if (sbHolder[0] != null) sbHolder[0].setProgress(genLength - 8);
                if (lenBadgeHolder[0] != null) {
                    lenBadgeHolder[0].setText(genLength + " " + Lang.tr(this, "chars", "अक्षर", "અક્ષરો"));
                    AnimHelper.bump(lenBadgeHolder[0], 1.15f);
                }
                boolean[] vals = {genUpper, genLower, genDigits, genSymbols, genNoAmb};
                for (int k = 0; k < 5; k++) if (swHolders[k] != null) swHolders[k].setChecked(vals[k]);
                presetUpdating[0] = false;
                stylePresets.run();
                AnimHelper.bump(pb, 1.06f);
                regenAnim.run();
            });
            presetBtns.add(pb);
            seg.addView(pb, new LinearLayout.LayoutParams(0, UiHelper.dp(this, 38), 1f));
        }
        segHost.addView(seg, new FrameLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT));
        segHost.addOnLayoutChangeListener((v, l, t, r, b, ol, ot, or, ob) -> {
            if (r - l != or - ol) stylePresets.run();
        });
        segHost.post(stylePresets);
        content.addView(segHost, UiHelper.lpMatchWrap(this, 0, 18));
        AnimHelper.staggerSection(segHost, 1);

        // 4. Tactile Length Control Card (- / SeekBar / +)
        LinearLayout lenCard = UiHelper.groupedCard(this);
        LinearLayout lenInner = new LinearLayout(this);
        lenInner.setOrientation(LinearLayout.VERTICAL);
        lenInner.setPadding(UiHelper.dp(this, 16), UiHelper.dp(this, 16), UiHelper.dp(this, 16), UiHelper.dp(this, 14));

        LinearLayout lenTop = new LinearLayout(this);
        lenTop.setOrientation(LinearLayout.HORIZONTAL);
        lenTop.setGravity(Gravity.CENTER_VERTICAL);
        lenTop.addView(UiHelper.label(this, Lang.tr(this, "Password Length", "पासवर्ड की लंबाई", "પાસવર્ડની લંબાઈ"),
                15, UiHelper.TEXT, true), new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f));
        TextView lenBadge = UiHelper.badge(this,
                genLength + " " + Lang.tr(this, "chars", "अक्षर", "અક્ષરો"),
                UiHelper.ACCENT_LIGHT, UiHelper.ACCENT_SOFT, 0x403B82F6);
        lenBadgeHolder[0] = lenBadge;
        lenTop.addView(lenBadge);
        lenInner.addView(lenTop, UiHelper.lpMatchWrap(this, 0, 12));

        LinearLayout sliderRow = new LinearLayout(this);
        sliderRow.setOrientation(LinearLayout.HORIZONTAL);
        sliderRow.setGravity(Gravity.CENTER_VERTICAL);

        Button minusBtn = UiHelper.pillButton(this, "−", UiHelper.TEXT,
                UiHelper.rippleLiquidGlass(this, UiHelper.SURFACE2, UiHelper.SURFACE2,
                        UiHelper.isDark() ? 0x26FFFFFF : 0xCCFFFFFF, UiHelper.STROKE, 18), 18, 0);
        minusBtn.setContentDescription(Lang.tr(this, "Decrease length", "लंबाई घटाएँ", "લંબાઈ ઘટાડો"));
        Button plusBtn = UiHelper.pillButton(this, "+", UiHelper.TEXT,
                UiHelper.rippleLiquidGlass(this, UiHelper.SURFACE2, UiHelper.SURFACE2,
                        UiHelper.isDark() ? 0x26FFFFFF : 0xCCFFFFFF, UiHelper.STROKE, 18), 18, 0);
        plusBtn.setContentDescription(Lang.tr(this, "Increase length", "लंबाई बढ़ाएँ", "લંબાઈ વધારો"));

        SeekBar sb = new SeekBar(this);
        sbHolder[0] = sb;
        sb.setMax(56);
        sb.setProgress(genLength - 8);
        sb.setThumbTintList(ColorStateList.valueOf(UiHelper.ACCENT_LIGHT));
        sb.setProgressTintList(ColorStateList.valueOf(UiHelper.ACCENT));
        sb.setProgressBackgroundTintList(ColorStateList.valueOf(UiHelper.STROKE_BRIGHT));
        sb.setOnSeekBarChangeListener(new SeekBar.OnSeekBarChangeListener() {
            @Override public void onProgressChanged(SeekBar seekBar, int p, boolean fromUser) {
                genLength = p + 8;
                lenBadge.setText(genLength + " " + Lang.tr(MainActivity.this, "chars", "अक्षर", "અક્ષરો"));
                stylePresets.run();
                if (fromUser) regenFast.run();
            }
            @Override public void onStartTrackingTouch(SeekBar seekBar) {}
            @Override public void onStopTrackingTouch(SeekBar seekBar) {
                AnimHelper.bump(lenBadge, 1.15f);
                regenAnim.run();
            }
        });

        minusBtn.setOnClickListener(v -> {
            if (genLength <= 8) return;
            v.performHapticFeedback(HapticFeedbackConstants.CLOCK_TICK);
            genLength--;
            sb.setProgress(genLength - 8);
            AnimHelper.bump(lenBadge, 1.14f);
            regenAnim.run();
        });
        plusBtn.setOnClickListener(v -> {
            if (genLength >= 64) return;
            v.performHapticFeedback(HapticFeedbackConstants.CLOCK_TICK);
            genLength++;
            sb.setProgress(genLength - 8);
            AnimHelper.bump(lenBadge, 1.14f);
            regenAnim.run();
        });

        LinearLayout.LayoutParams btnSz = new LinearLayout.LayoutParams(UiHelper.dp(this, 36), UiHelper.dp(this, 36));
        sliderRow.addView(minusBtn, btnSz);
        LinearLayout.LayoutParams sbLp = new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f);
        sbLp.setMarginStart(UiHelper.dp(this, 6));
        sbLp.setMarginEnd(UiHelper.dp(this, 6));
        sliderRow.addView(sb, sbLp);
        sliderRow.addView(plusBtn, new LinearLayout.LayoutParams(UiHelper.dp(this, 36), UiHelper.dp(this, 36)));
        UiHelper.ensureMinTouchTarget(minusBtn);
        UiHelper.ensureMinTouchTarget(plusBtn);
        lenInner.addView(sliderRow);

        LinearLayout tickRow = new LinearLayout(this);
        tickRow.setOrientation(LinearLayout.HORIZONTAL);
        tickRow.setPadding(UiHelper.dp(this, 44), UiHelper.dp(this, 4), UiHelper.dp(this, 44), 0);
        TextView minTick = UiHelper.label(this, "8", 11, UiHelper.TEXT_MUTED, false);
        TextView midTick = UiHelper.label(this, "32", 11, UiHelper.TEXT_MUTED, false);
        midTick.setGravity(Gravity.CENTER);
        TextView maxTick = UiHelper.label(this, "64", 11, UiHelper.TEXT_MUTED, false);
        maxTick.setGravity(Gravity.END);
        tickRow.addView(minTick, new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f));
        tickRow.addView(midTick, new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f));
        tickRow.addView(maxTick, new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f));
        lenInner.addView(tickRow);

        lenCard.addView(lenInner);
        content.addView(lenCard, UiHelper.lpMatchWrap(this, 0, 18));
        AnimHelper.staggerSection(lenCard, 2);

        // 5. Grouped Character Pools Card (Monogrammed Icon Squares)
        content.addView(UiHelper.sectionHeader(this, Lang.tr(this, "Character Sets", "अक्षर विकल्प", "અક્ષર વિકલ્પો")),
                UiHelper.lpMatchWrap(this, 2, 8));
        LinearLayout optCard = UiHelper.groupedCard(this);

        swHolders[0] = makePoolSwitch(genUpper, c -> {
            if (presetUpdating[0]) return true;
            if (!c && !genLower && !genDigits && !genSymbols) return false;
            genUpper = c; stylePresets.run(); regenAnim.run(); return true;
        });
        optCard.addView(buildPoolToggleRow("A", UiHelper.TEXT,
                UiHelper.isDark() ? 0x1EFFFFFF : 0x120B0F19, UiHelper.STROKE,
                Lang.tr(this, "Uppercase", "बड़े अक्षर", "મોટા અક્ષરો"), "A–Z", swHolders[0]));

        optCard.addView(UiHelper.insetDivider(this, 62));
        swHolders[1] = makePoolSwitch(genLower, c -> {
            if (presetUpdating[0]) return true;
            if (!c && !genUpper && !genDigits && !genSymbols) return false;
            genLower = c; stylePresets.run(); regenAnim.run(); return true;
        });
        optCard.addView(buildPoolToggleRow("a", UiHelper.TEXT,
                UiHelper.isDark() ? 0x1EFFFFFF : 0x120B0F19, UiHelper.STROKE,
                Lang.tr(this, "Lowercase", "छोटे अक्षर", "નાના અક્ષરો"), "a–z", swHolders[1]));

        optCard.addView(UiHelper.insetDivider(this, 62));
        swHolders[2] = makePoolSwitch(genDigits, c -> {
            if (presetUpdating[0]) return true;
            if (!c && !genUpper && !genLower && !genSymbols) return false;
            genDigits = c; stylePresets.run(); regenAnim.run(); return true;
        });
        optCard.addView(buildPoolToggleRow("9", UiHelper.ACCENT_LIGHT,
                UiHelper.ACCENT_SOFT, 0x383B82F6,
                Lang.tr(this, "Numbers", "अंक", "અંકો"), "0–9", swHolders[2]));

        optCard.addView(UiHelper.insetDivider(this, 62));
        swHolders[3] = makePoolSwitch(genSymbols, c -> {
            if (presetUpdating[0]) return true;
            if (!c && !genUpper && !genLower && !genDigits) return false;
            genSymbols = c; stylePresets.run(); regenAnim.run(); return true;
        });
        optCard.addView(buildPoolToggleRow("#", UiHelper.ACCENT2,
                (UiHelper.ACCENT2 & 0x00FFFFFF) | 0x22000000, (UiHelper.ACCENT2 & 0x00FFFFFF) | 0x44000000,
                Lang.tr(this, "Symbols", "चिह्न", "ચિહ્નો"), "!@#$%^&*", swHolders[3]));

        optCard.addView(UiHelper.insetDivider(this, 62));
        swHolders[4] = makePoolSwitch(genNoAmb, c -> {
            if (presetUpdating[0]) return true;
            genNoAmb = c; stylePresets.run(); regenAnim.run(); return true;
        });
        optCard.addView(buildPoolToggleRow("ø", UiHelper.OK,
                UiHelper.OK_SOFT, 0x4010B981,
                Lang.tr(this, "Avoid ambiguous", "मिलते-जुलते अक्षर हटाएँ", "ગૂંચવતા અક્ષરો હટાવો"),
                Lang.tr(this, "Exclude 0, O, 1, l, I", "0, O, 1, l, I हटाएँ", "0, O, 1, l, I દૂર કરો"), swHolders[4]));

        content.addView(optCard);
        AnimHelper.staggerSection(optCard, 3);

        TextView genFoot = UiHelper.label(this,
                Lang.tr(this,
                        "Generated locally via Android SecureRandom · never leaves device",
                        "डिवाइस पर ऑफ़लाइन तैयार · कभी बाहर नहीं भेजा जाता",
                        "ફોનમાં ઑફલાઇન બને છે · ક્યારેય બહાર મોકલાતું નથી"),
                11, UiHelper.TEXT_MUTED, false);
        genFoot.setGravity(Gravity.CENTER);
        content.addView(genFoot, UiHelper.lpMatchWrap(this, 16, 4));
    }

    private interface PoolCb { boolean onChanged(boolean value); }

    private Switch makePoolSwitch(boolean initial, PoolCb cb) {
        Switch sw = new Switch(this);
        sw.setChecked(initial);
        final boolean[] ignore = {false};
        sw.setOnCheckedChangeListener((bv, isChecked) -> {
            if (ignore[0]) return;
            if (!cb.onChanged(isChecked)) {
                ignore[0] = true;
                bv.setChecked(true);
                ignore[0] = false;
                UiHelper.toast(this, Lang.tr(this, "Keep at least 1 character type", "कम से कम 1 विकल्प चालू रखें", "ઓછામાં ઓછો 1 વિકલ્પ ચાલુ રાખો"));
            }
        });
        return sw;
    }

    // ==================== SETTINGS TAB (100% REFERENCE-MATCHED DESIGN) ====================
    private String formatBackupAge(long lastBkMs) {
        if (lastBkMs <= 0) return Lang.tr(this, "Never", "कभी नहीं", "ક્યારેય નહીં");
        long diff = Math.max(0L, System.currentTimeMillis() - lastBkMs);
        long days = diff / (24L * 60L * 60L * 1000L);
        if (days == 0) return Lang.tr(this, "Today", "आज", "આજે");
        if (days == 1) return Lang.tr(this, "1d ago", "1 दिन पहले", "1 દિવસ પહેલાં");
        if (days < 30) return Lang.tr(this, days + "d ago", days + " दिन पहले", days + " દિવસ પહેલાં");
        int mo = (int) (days / 30);
        return Lang.tr(this, mo + "m ago", mo + " माह पहले", mo + " મહિના પહેલાં");
    }

    private LinearLayout buildHeroStatCell(String caption, TextView valueTv, View.OnClickListener onClick) {
        LinearLayout cell = new LinearLayout(this);
        cell.setOrientation(LinearLayout.VERTICAL);
        cell.setGravity(Gravity.CENTER);
        cell.setPadding(UiHelper.dp(this, 6), UiHelper.dp(this, 9), UiHelper.dp(this, 6), UiHelper.dp(this, 3));
        valueTv.setGravity(Gravity.CENTER);
        valueTv.setIncludeFontPadding(false);
        cell.addView(valueTv);
        TextView cap = UiHelper.label(this, caption, 10, UiHelper.TEXT_MUTED, true);
        cap.setLetterSpacing(0.08f);
        cap.setGravity(Gravity.CENTER);
        cap.setIncludeFontPadding(false);
        LinearLayout.LayoutParams clp = new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.WRAP_CONTENT);
        clp.topMargin = UiHelper.dp(this, 3);
        cell.addView(cap, clp);
        if (onClick != null) {
            cell.setClickable(true);
            cell.setFocusable(true);
            cell.setOnClickListener(onClick);
            AnimHelper.attachPressBounce(cell, 0.94f);
        }
        return cell;
    }

    private int settingsIconColor(int darkColor, int lightColor) {
        return UiHelper.isDark() ? darkColor : lightColor;
    }

    private int settingsCardFill() {
        return UiHelper.isDark() ? 0xF0131720 : 0xFFFFFFFF;
    }

    private int settingsCardStroke() {
        return UiHelper.isDark() ? 0x22FFFFFF : 0x180B0F19;
    }

    private int settingsDividerColor() {
        return UiHelper.isDark() ? 0x16FFFFFF : 0x120B0F19;
    }

    private LinearLayout settingsGroupCard() {
        LinearLayout card = new LinearLayout(this);
        card.setOrientation(LinearLayout.VERTICAL);
        card.setBackground(UiHelper.roundRect(settingsCardFill(), settingsCardStroke(), 1, this, 18));
        card.setClipToOutline(true);
        return card;
    }

    private TextView settingsSectionTitle(String title) {
        TextView tv = UiHelper.label(this, title, 13,
                UiHelper.isDark() ? 0xFFB8C0CC : 0xFF4B5563, false);
        tv.setTypeface(UiHelper.getFont(this, 600));
        tv.setIncludeFontPadding(false);
        tv.setPadding(UiHelper.dp(this, 4), 0, UiHelper.dp(this, 4), 0);
        return tv;
    }

    private View settingsInsetDivider() {
        View v = new View(this);
        v.setBackgroundColor(settingsDividerColor());
        LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, Math.max(1, UiHelper.dp(this, 1)));
        lp.setMarginStart(UiHelper.dp(this, 56));
        v.setLayoutParams(lp);
        return v;
    }

    private Switch buildRefToggleSwitch(boolean initial) {
        Switch sw = new Switch(this);
        sw.setText("");
        sw.setShowText(false);
        sw.setSplitTrack(false);

        int padPx = UiHelper.dp(this, 3);
        int thumbSz = UiHelper.dp(this, 22);
        android.graphics.drawable.GradientDrawable thumb = new android.graphics.drawable.GradientDrawable();
        thumb.setShape(android.graphics.drawable.GradientDrawable.OVAL);
        thumb.setSize(thumbSz, thumbSz);
        thumb.setColor(0xFFFFFFFF);
        thumb.setStroke(padPx, 0x00000000);
        sw.setThumbDrawable(thumb);
        sw.setThumbTextPadding(0);
        sw.setSwitchMinWidth(UiHelper.dp(this, 48));

        android.graphics.drawable.GradientDrawable trackOn = new android.graphics.drawable.GradientDrawable();
        trackOn.setShape(android.graphics.drawable.GradientDrawable.RECTANGLE);
        trackOn.setCornerRadius(UiHelper.dp(this, 14));
        trackOn.setColor(0xFF3B82F6);
        trackOn.setSize(UiHelper.dp(this, 48), UiHelper.dp(this, 28));

        android.graphics.drawable.GradientDrawable trackOff = new android.graphics.drawable.GradientDrawable();
        trackOff.setShape(android.graphics.drawable.GradientDrawable.RECTANGLE);
        trackOff.setCornerRadius(UiHelper.dp(this, 14));
        trackOff.setColor(UiHelper.isDark() ? 0xFFE5E7EB : 0xFFCBD5E1);
        trackOff.setSize(UiHelper.dp(this, 48), UiHelper.dp(this, 28));

        android.graphics.drawable.StateListDrawable track = new android.graphics.drawable.StateListDrawable();
        track.addState(new int[]{android.R.attr.state_checked}, trackOn);
        track.addState(new int[]{}, trackOff);
        sw.setTrackDrawable(track);

        // Keep white thumb high-contrast on OFF track in Dark mode (matches reference pill switch!)
        sw.setTrackTintList(new ColorStateList(
                new int[][]{new int[]{android.R.attr.state_checked}, new int[]{}},
                new int[]{0xFF3B82F6, UiHelper.isDark() ? 0xFF475060 : 0xFFCBD5E1}));
        sw.setThumbTintList(ColorStateList.valueOf(0xFFFFFFFF));
        sw.setChecked(initial);
        return sw;
    }

    private LinearLayout buildSettingsBaseRow(int iconRes, int iconTint, String title, String subtitle,
                                              View trailing, View.OnClickListener onClick, TextView[] subOut) {
        LinearLayout row = new LinearLayout(this);
        row.setOrientation(LinearLayout.HORIZONTAL);
        row.setGravity(Gravity.CENTER_VERTICAL);
        row.setMinimumHeight(UiHelper.dp(this, 60));
        row.setPadding(UiHelper.dp(this, 16), UiHelper.dp(this, 11), UiHelper.dp(this, 14), UiHelper.dp(this, 11));
        row.setBackground(new RippleDrawable(
                ColorStateList.valueOf(UiHelper.isDark() ? 0x1EFFFFFF : 0x140B0F19),
                null, UiHelper.roundRect(Color.WHITE, 0, 0, this, 0)));

        ImageView iv = new ImageView(this);
        iv.setImageResource(iconRes);
        iv.setScaleType(ImageView.ScaleType.FIT_CENTER);
        iv.setColorFilter(iconTint);
        row.addView(iv, new LinearLayout.LayoutParams(UiHelper.dp(this, 24), UiHelper.dp(this, 24)));

        LinearLayout textCol = new LinearLayout(this);
        textCol.setOrientation(LinearLayout.VERTICAL);
        TextView t = UiHelper.label(this, title, 15, UiHelper.TEXT, false);
        t.setTypeface(UiHelper.getFont(this, 500));
        t.setSingleLine(true);
        t.setEllipsize(TextUtils.TruncateAt.END);
        textCol.addView(t);

        if (subtitle != null && !subtitle.isEmpty()) {
            TextView s = UiHelper.label(this, subtitle, 12,
                    UiHelper.isDark() ? 0xFF8C96A8 : 0xFF6B7280, false);
            s.setMaxLines(2);
            s.setEllipsize(TextUtils.TruncateAt.END);
            LinearLayout.LayoutParams slp = new LinearLayout.LayoutParams(
                    ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT);
            slp.topMargin = UiHelper.dp(this, 2);
            textCol.addView(s, slp);
            if (subOut != null) subOut[0] = s;
        }
        LinearLayout.LayoutParams tLp = new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f);
        tLp.setMarginStart(UiHelper.dp(this, 16));
        tLp.setMarginEnd(UiHelper.dp(this, 10));
        row.addView(textCol, tLp);

        if (trailing != null) row.addView(trailing);

        if (onClick != null) {
            row.setClickable(true);
            row.setFocusable(true);
            row.setOnClickListener(onClick);
            AnimHelper.attachPressBounce(row, 0.985f);
        }
        return row;
    }

    private View makeSettingsChevron() {
        ImageView ch = new ImageView(this);
        ch.setImageResource(R.drawable.ic_chevron_right);
        ch.setColorFilter(UiHelper.isDark() ? 0xFF7B8599 : 0xFF9CA3AF);
        ch.setLayoutParams(new LinearLayout.LayoutParams(UiHelper.dp(this, 18), UiHelper.dp(this, 18)));
        return ch;
    }

    private LinearLayout makeInlineDropdown(String text, TextView[] valOut) {
        LinearLayout wrap = new LinearLayout(this);
        wrap.setOrientation(LinearLayout.HORIZONTAL);
        wrap.setGravity(Gravity.CENTER_VERTICAL);
        TextView tv = UiHelper.label(this, text, 13,
                UiHelper.isDark() ? 0xFFE5EAF2 : 0xFF1F2937, false);
        tv.setTypeface(UiHelper.getFont(this, 500));
        tv.setIncludeFontPadding(false);
        wrap.addView(tv);
        ImageView dn = new ImageView(this);
        dn.setImageResource(R.drawable.ic_chevron_down);
        dn.setColorFilter(UiHelper.isDark() ? 0xFFAEB8CC : 0xFF6B7280);
        LinearLayout.LayoutParams dlp = new LinearLayout.LayoutParams(UiHelper.dp(this, 16), UiHelper.dp(this, 16));
        dlp.setMarginStart(UiHelper.dp(this, 6));
        wrap.addView(dn, dlp);
        if (valOut != null) valOut[0] = tv;
        return wrap;
    }

    private LinearLayout makePillDropdown(String text, TextView[] valOut) {
        LinearLayout pill = new LinearLayout(this);
        pill.setOrientation(LinearLayout.HORIZONTAL);
        pill.setGravity(Gravity.CENTER_VERTICAL);
        pill.setBackground(UiHelper.roundRect(
                UiHelper.isDark() ? 0xFF1D2230 : 0xFFEEF2F7,
                UiHelper.isDark() ? 0x33FFFFFF : 0x220B0F19, 1, this, 18));
        pill.setPadding(UiHelper.dp(this, 14), UiHelper.dp(this, 6), UiHelper.dp(this, 10), UiHelper.dp(this, 6));
        TextView tv = UiHelper.label(this, text, 13,
                UiHelper.isDark() ? 0xFFF1F5F9 : 0xFF111827, false);
        tv.setTypeface(UiHelper.getFont(this, 500));
        tv.setSingleLine(true);
        tv.setIncludeFontPadding(false);
        pill.addView(tv);
        ImageView dn = new ImageView(this);
        dn.setImageResource(R.drawable.ic_chevron_down);
        dn.setColorFilter(UiHelper.isDark() ? 0xFFCBD5E1 : 0xFF4B5563);
        LinearLayout.LayoutParams dlp = new LinearLayout.LayoutParams(UiHelper.dp(this, 15), UiHelper.dp(this, 15));
        dlp.setMarginStart(UiHelper.dp(this, 6));
        pill.addView(dn, dlp);
        if (valOut != null) valOut[0] = tv;
        return pill;
    }

    private void addSearchableRow(SettingsSectionRef sec, LinearLayout card, View row, String title, String subtitle) {
        View div = null;
        if (!sec.rows.isEmpty()) {
            div = settingsInsetDivider();
            card.addView(div);
        }
        card.addView(row);
        sec.rows.add(new SettingsRowRef(row, div, (title == null ? "" : title) + " " + (subtitle == null ? "" : subtitle)));
    }

    private void applySettingsSearchFilter(String rawQuery) {
        String q = rawQuery == null ? "" : rawQuery.trim().toLowerCase(Locale.ROOT);
        settingsSearchQuery = q;
        int totalVisibleSections = 0;
        for (SettingsSectionRef sec : settingsSections) {
            int visRows = 0;
            for (SettingsRowRef r : sec.rows) {
                boolean match = q.isEmpty() || r.searchBlob.contains(q);
                r.rowView.setVisibility(match ? View.VISIBLE : View.GONE);
                if (r.dividerBefore != null) {
                    r.dividerBefore.setVisibility(match && visRows > 0 ? View.VISIBLE : View.GONE);
                }
                if (match) visRows++;
            }
            boolean showSec = visRows > 0;
            sec.headerView.setVisibility(showSec ? View.VISIBLE : View.GONE);
            sec.cardView.setVisibility(showSec ? View.VISIBLE : View.GONE);
            if (showSec) totalVisibleSections++;
        }
        if (settingsEmptySearchTv != null) {
            settingsEmptySearchTv.setVisibility(!q.isEmpty() && totalVisibleSections == 0 ? View.VISIBLE : View.GONE);
        }
    }

    private void syncSettingsProfileCard() {
        String pName = ThemeTokens.getProfileName(this);
        String pMail = ThemeTokens.getProfileEmail(this);
        if (settingsProfileTitle != null) {
            settingsProfileTitle.setText(pName.isEmpty()
                    ? Lang.tr(this, "VaultPass Profile", "वॉल्टपास प्रोफ़ाइल", "વૉલ્ટપાસ પ્રોફાઇલ") : pName);
        }
        if (settingsProfileSub != null) {
            settingsProfileSub.setText(pMail.isEmpty()
                    ? Lang.tr(this, "Offline encrypted vault", "ऑफ़लाइन सुरक्षित वॉल्ट", "ઑફલાઇન સુરક્ષિત વૉલ્ટ") : pMail);
        }
        if (settingsProfileOrb != null) {
            int cIdx = ThemeTokens.getProfileColorIndex(this);
            int[] pCols = cIdx == 0
                    ? new int[]{0xFF4F46E5, 0xFF4338CA}
                    : ProfileDialog.colorsFor(cIdx);
            settingsProfileOrb.setText(ProfileDialog.initialOf(pName));
            settingsProfileOrb.setBackground(UiHelper.gradientRect(pCols[0], pCols[1], 0x22FFFFFF, 1, this, 28));
        }
        if (settingsProfilePhoto != null) {
            android.graphics.Bitmap bmp = ThemeTokens.loadProfilePhoto(this);
            if (bmp != null) {
                settingsProfilePhoto.setImageBitmap(bmp);
                settingsProfilePhoto.setVisibility(View.VISIBLE);
                if (settingsProfileOrb != null) settingsProfileOrb.setVisibility(View.INVISIBLE);
            } else {
                settingsProfilePhoto.setImageDrawable(null);
                settingsProfilePhoto.setVisibility(View.GONE);
                if (settingsProfileOrb != null) settingsProfileOrb.setVisibility(View.VISIBLE);
            }
        }
    }

    private void buildSettingsTab(LinearLayout body) {
        settingsSections.clear();
        settingsSearchQuery = "";
        String curVer = UpdateManager.installedVersionName(this);

        // 1. Top App Bar — Menu | Settings | Search (100% matching reference image)
        LinearLayout topBar = new LinearLayout(this);
        topBar.setOrientation(LinearLayout.HORIZONTAL);
        topBar.setGravity(Gravity.CENTER_VERTICAL);
        topBar.setMinimumHeight(UiHelper.dp(this, 56));
        topBar.setPadding(UiHelper.dp(this, 6), UiHelper.dp(this, 6), UiHelper.dp(this, 6), UiHelper.dp(this, 4));

        ImageButton menuBtn = UiHelper.iconButton(this, R.drawable.ic_menu, UiHelper.TEXT, Color.TRANSPARENT, 44);
        menuBtn.setContentDescription(Lang.tr(this, "Menu", "मेनू", "મેનૂ"));
        menuBtn.setOnClickListener(v -> showSettingsDrawerSheet());
        topBar.addView(menuBtn);

        TextView sTitle = UiHelper.label(this, Lang.tr(this, "Settings", "सेटिंग्स", "સેટિંગ્સ"), 21, UiHelper.TEXT, true);
        sTitle.setLetterSpacing(-0.02f);
        sTitle.setSingleLine(true);
        LinearLayout.LayoutParams tLp = new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f);
        tLp.setMarginStart(UiHelper.dp(this, 8));
        topBar.addView(sTitle, tLp);

        ImageButton searchBtn = UiHelper.iconButton(this, R.drawable.ic_search, UiHelper.TEXT, Color.TRANSPARENT, 44);
        searchBtn.setContentDescription(Lang.tr(this, "Search settings", "सेटिंग्स खोजें", "સેટિંગ્સ શોધો"));
        searchBtn.setOnClickListener(v -> {
            if (settingsSearchBar == null) return;
            boolean show = settingsSearchBar.getVisibility() != View.VISIBLE;
            settingsSearchBar.setVisibility(show ? View.VISIBLE : View.GONE);
            if (show && settingsSearchEt != null) {
                settingsSearchEt.requestFocus();
                try {
                    android.view.inputmethod.InputMethodManager imm =
                            (android.view.inputmethod.InputMethodManager) getSystemService(INPUT_METHOD_SERVICE);
                    if (imm != null) imm.showSoftInput(settingsSearchEt, 0);
                } catch (Throwable ignored) {}
            } else if (settingsSearchEt != null) {
                settingsSearchEt.setText("");
                applySettingsSearchFilter("");
                try {
                    android.view.inputmethod.InputMethodManager imm =
                            (android.view.inputmethod.InputMethodManager) getSystemService(INPUT_METHOD_SERVICE);
                    if (imm != null) imm.hideSoftInputFromWindow(settingsSearchEt.getWindowToken(), 0);
                } catch (Throwable ignored) {}
            }
        });
        topBar.addView(searchBtn);
        body.addView(topBar);

        // Expandable inline Settings Search Bar
        settingsSearchBar = new LinearLayout(this);
        settingsSearchBar.setOrientation(LinearLayout.HORIZONTAL);
        settingsSearchBar.setGravity(Gravity.CENTER_VERTICAL);
        settingsSearchBar.setVisibility(View.GONE);
        settingsSearchBar.setPadding(UiHelper.dp(this, 14), UiHelper.dp(this, 0), UiHelper.dp(this, 14), UiHelper.dp(this, 10));
        settingsSearchEt = UiHelper.input(this,
                Lang.tr(this, "Search settings…", "सेटिंग्स खोजें…", "સેટિંગ્સ શોધો…"),
                InputType.TYPE_CLASS_TEXT | InputType.TYPE_TEXT_FLAG_NO_SUGGESTIONS);
        ImageButton clearSBtn = UiHelper.iconButton(this, R.drawable.ic_close, UiHelper.TEXT_MUTED, Color.TRANSPARENT, 34);
        clearSBtn.setContentDescription(Lang.tr(this, "Clear search", "खोज साफ़ करें", "શોધ સાફ કરો"));
        clearSBtn.setOnClickListener(v -> {
            if (settingsSearchEt != null) settingsSearchEt.setText("");
            applySettingsSearchFilter("");
            settingsSearchBar.setVisibility(View.GONE);
        });
        settingsSearchEt.addTextChangedListener(new TextWatcher() {
            @Override public void beforeTextChanged(CharSequence s, int start, int count, int after) {}
            @Override public void onTextChanged(CharSequence s, int start, int before, int count) {}
            @Override public void afterTextChanged(Editable s) {
                applySettingsSearchFilter(s == null ? "" : s.toString());
            }
        });
        settingsSearchBar.addView(UiHelper.glassInputRow(this, settingsSearchEt, R.drawable.ic_search, clearSBtn),
                new LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT));
        body.addView(settingsSearchBar);

        ScrollView scroll = new ScrollView(this);
        scroll.setVerticalScrollBarEnabled(false);
        LinearLayout content = new LinearLayout(this);
        content.setOrientation(LinearLayout.VERTICAL);
        content.setPadding(UiHelper.dp(this, 12), UiHelper.dp(this, 4), UiHelper.dp(this, 12), UiHelper.dp(this, 118));
        scroll.addView(content);
        body.addView(scroll, new LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, 0, 1f));

        // 2. Profile Hero Card (Circle Avatar + Online Green Dot + Name + Email + Chevron)
        LinearLayout profCard = new LinearLayout(this);
        profCard.setOrientation(LinearLayout.HORIZONTAL);
        profCard.setGravity(Gravity.CENTER_VERTICAL);
        profCard.setMinimumHeight(UiHelper.dp(this, 82));
        profCard.setBackground(UiHelper.rippleRect(settingsCardFill(), settingsCardStroke(), 1, this, 18));
        profCard.setPadding(UiHelper.dp(this, 14), UiHelper.dp(this, 14), UiHelper.dp(this, 16), UiHelper.dp(this, 14));
        profCard.setClickable(true);
        profCard.setFocusable(true);
        profCard.setOnClickListener(v -> startActivity(new Intent(this, ProfileActivity.class)));
        AnimHelper.attachPressBounce(profCard, 0.98f);

        FrameLayout avatarWrap = new FrameLayout(this);
        settingsProfileOrb = new TextView(this);
        settingsProfileOrb.setTextColor(Color.WHITE);
        settingsProfileOrb.setTextSize(TypedValue.COMPLEX_UNIT_SP, 22);
        settingsProfileOrb.setTypeface(UiHelper.getFont(this, 600));
        settingsProfileOrb.setGravity(Gravity.CENTER);
        settingsProfileOrb.setIncludeFontPadding(false);
        avatarWrap.addView(settingsProfileOrb, new FrameLayout.LayoutParams(
                UiHelper.dp(this, 56), UiHelper.dp(this, 56), Gravity.CENTER));
        settingsProfilePhoto = new ImageView(this);
        settingsProfilePhoto.setScaleType(ImageView.ScaleType.CENTER_CROP);
        avatarWrap.addView(settingsProfilePhoto, new FrameLayout.LayoutParams(
                UiHelper.dp(this, 56), UiHelper.dp(this, 56), Gravity.CENTER));
        View onlineDot = new View(this);
        onlineDot.setBackground(UiHelper.roundRect(0xFF22C55E, settingsCardFill(), 2, this, 8));
        FrameLayout.LayoutParams dotLp = new FrameLayout.LayoutParams(
                UiHelper.dp(this, 15), UiHelper.dp(this, 15), Gravity.BOTTOM | Gravity.END);
        dotLp.setMargins(0, 0, UiHelper.dp(this, 1), UiHelper.dp(this, 1));
        avatarWrap.addView(onlineDot, dotLp);
        profCard.addView(avatarWrap, new LinearLayout.LayoutParams(UiHelper.dp(this, 58), UiHelper.dp(this, 58)));

        LinearLayout idText = new LinearLayout(this);
        idText.setOrientation(LinearLayout.VERTICAL);
        settingsProfileTitle = UiHelper.label(this, "", 17, UiHelper.TEXT, true);
        settingsProfileTitle.setSingleLine(true);
        settingsProfileTitle.setEllipsize(TextUtils.TruncateAt.END);
        idText.addView(settingsProfileTitle);

        settingsProfileSub = UiHelper.label(this, "", 13,
                UiHelper.isDark() ? 0xFF9CA3AF : 0xFF6B7280, false);
        settingsProfileSub.setSingleLine(true);
        settingsProfileSub.setEllipsize(TextUtils.TruncateAt.END);
        LinearLayout.LayoutParams vsLp = new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT);
        vsLp.topMargin = UiHelper.dp(this, 2);
        idText.addView(settingsProfileSub, vsLp);

        LinearLayout.LayoutParams idtLp = new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f);
        idtLp.setMarginStart(UiHelper.dp(this, 14));
        idtLp.setMarginEnd(UiHelper.dp(this, 8));
        profCard.addView(idText, idtLp);
        profCard.addView(makeSettingsChevron());
        syncSettingsProfileCard();
        content.addView(profCard, UiHelper.lpMatchWrap(this, 2, 16));
        AnimHelper.staggerSection(profCard, 0);

        final int cBlue = settingsIconColor(0xFF3B82F6, 0xFF2563EB);
        final int cGreen = settingsIconColor(0xFF22C55E, 0xFF16A34A);
        final int cPurple = settingsIconColor(0xFF8B5CF6, 0xFF7C3AED);
        final int cAmber = settingsIconColor(0xFFF59E0B, 0xFFD97706);
        final int cCyan = settingsIconColor(0xFF22D3EE, 0xFF0891B2);
        final int cRed = settingsIconColor(0xFFEF4444, 0xFFDC2626);

        // 3. Account
        TextView acctHdr = settingsSectionTitle(Lang.tr(this, "Account", "खाता", "ખાતું"));
        LinearLayout acctCard = settingsGroupCard();
        SettingsSectionRef acctSec = new SettingsSectionRef(acctHdr, acctCard);
        String acctTitle = Lang.tr(this, "Account Information", "खाते की जानकारी", "ખાતાની માહિતી");
        String acctSub = Lang.tr(this, "View and manage your account", "अपना खाता देखें और बदलें", "તમારું ખાતું જુઓ અને બદલો");
        addSearchableRow(acctSec, acctCard,
                buildSettingsBaseRow(R.drawable.ic_user, cBlue, acctTitle, acctSub,
                        makeSettingsChevron(), v -> startActivity(new Intent(this, ProfileActivity.class)), null),
                acctTitle, acctSub);
        settingsSections.add(acctSec);
        content.addView(acctHdr, UiHelper.lpMatchWrap(this, 0, 6));
        content.addView(acctCard, UiHelper.lpMatchWrap(this, 0, 14));
        AnimHelper.staggerSection(acctCard, 1);

        // 4. Security
        TextView secHdr = settingsSectionTitle(Lang.tr(this, "Security", "सुरक्षा", "સુરક્ષા"));
        LinearLayout secCard = settingsGroupCard();
        SettingsSectionRef secSec = new SettingsSectionRef(secHdr, secCard);

        String secOptT = Lang.tr(this, "Security Options", "सुरक्षा विकल्प", "સુરક્ષા વિકલ્પો");
        String secOptS = Lang.tr(this, "Biometric, PIN and more", "बायोमेट्रिक, पिन और भी", "બાયોમેટ્રિક, પિન અને વધુ");
        addSearchableRow(secSec, secCard,
                buildSettingsBaseRow(R.drawable.ic_shield_lock, cGreen, secOptT, secOptS,
                        makeSettingsChevron(), v -> showSecurityOptionsSheet(), null),
                secOptT, secOptS);

        String cmpT = Lang.tr(this, "Change Master Password", "मास्टर पासवर्ड बदलें", "માસ્ટર પાસવર્ડ બદલો");
        String cmpS = Lang.tr(this, "Update your master password", "अपना मास्टर पासवर्ड अपडेट करें", "તમારો માસ્ટર પાસવર્ડ અપડેટ કરો");
        addSearchableRow(secSec, secCard,
                buildSettingsBaseRow(R.drawable.ic_key_diag, cPurple, cmpT, cmpS,
                        makeSettingsChevron(), v -> showChangePasswordDialog(), null),
                cmpT, cmpS);

        TextView[] autoValRef = new TextView[1];
        String alT = Lang.tr(this, "Auto Lock", "ऑटो लॉक", "ઓટો લૉક");
        String alS = Lang.tr(this, "Lock app automatically", "ऐप अपने आप लॉक करें", "એપ આપમેળે લૉક કરો");
        addSearchableRow(secSec, secCard,
                buildSettingsBaseRow(R.drawable.ic_clock, cBlue, alT, alS,
                        makeInlineDropdown(shortLockLabel(VaultSession.getLockMinutes(this)), autoValRef),
                        v -> showAutoLockDialog(), null),
                alT, alS);
        settingsAutoLockVal = autoValRef[0];
        settingsSections.add(secSec);
        content.addView(secHdr, UiHelper.lpMatchWrap(this, 0, 6));
        content.addView(secCard, UiHelper.lpMatchWrap(this, 0, 14));
        AnimHelper.staggerSection(secCard, 2);

        // 5. Privacy
        TextView privHdr = settingsSectionTitle(Lang.tr(this, "Privacy", "गोपनीयता", "ગોપનીયતા"));
        LinearLayout privCard = settingsGroupCard();
        SettingsSectionRef privSec = new SettingsSectionRef(privHdr, privCard);

        String privT = Lang.tr(this, "Privacy Settings", "गोपनीयता सेटिंग्स", "ગોપનીયતા સેટિંગ્સ");
        String privS = Lang.tr(this, "Control what you share", "जो शेयर करें उसे नियंत्रित करें", "તમે શું શેર કરો છો તે નિયંત્રિત કરો");
        addSearchableRow(privSec, privCard,
                buildSettingsBaseRow(R.drawable.ic_eye_off, cGreen, privT, privS,
                        makeSettingsChevron(), v -> showPrivacySettingsSheet(), null),
                privT, privS);

        settingsClipSw = buildRefToggleSwitch(VaultSession.isAutoClearClipboardEnabled(this));
        settingsClipSw.setOnCheckedChangeListener((b, ch) -> {
            if (settingsSuppressSwitch) return;
            VaultSession.setAutoClearClipboardEnabled(this, ch);
            UiHelper.toast(this, ch
                    ? Lang.tr(this, "Clipboard clears in 30s", "क्लिपबोर्ड 30 सेकंड में साफ़ होगा", "ક્લિપબોર્ડ 30 સેકન્ડમાં સાફ થશે")
                    : Lang.tr(this, "Auto-clear clipboard off", "क्लिपबोर्ड ऑटो-साफ़ बंद", "ક્લિપબોર્ડ ઓટો-સાફ બંધ"));
        });
        String ccT = Lang.tr(this, "Clear Clipboard", "क्लिपबोर्ड साफ़ करें", "ક્લિપબોર્ડ સાફ કરો");
        String ccS = Lang.tr(this, "Clear copied items automatically", "कॉपी आइटम अपने आप हटाएँ", "કોપી કરેલ આઇટમ આપમેળે હટાવો");
        addSearchableRow(privSec, privCard,
                buildSettingsBaseRow(R.drawable.ic_clipboard, cAmber, ccT, ccS,
                        settingsClipSw, v -> {
                            v.performHapticFeedback(HapticFeedbackConstants.CLOCK_TICK);
                            settingsClipSw.setChecked(!settingsClipSw.isChecked());
                        }, null),
                ccT, ccS);
        settingsSections.add(privSec);
        content.addView(privHdr, UiHelper.lpMatchWrap(this, 0, 6));
        content.addView(privCard, UiHelper.lpMatchWrap(this, 0, 14));
        AnimHelper.staggerSection(privCard, 3);

        // 6. Appearance
        TextView appHdr = settingsSectionTitle(Lang.tr(this, "Appearance", "दिखावट", "દેખાવ"));
        LinearLayout appCard = settingsGroupCard();
        SettingsSectionRef appSec = new SettingsSectionRef(appHdr, appCard);

        TextView[] thValRef = new TextView[1];
        String thT = Lang.tr(this, "Theme", "थीम", "થીમ");
        String thS = Lang.tr(this, "Choose your preferred theme", "अपनी पसंदीदा थीम चुनें", "તમારી મનપસંદ થીમ પસંદ કરો");
        addSearchableRow(appSec, appCard,
                buildSettingsBaseRow(R.drawable.ic_palette, cPurple, thT, thS,
                        makePillDropdown(ThemeTokens.themeLabel(this), thValRef),
                        v -> showThemePickerDialog(), null),
                thT, thS);
        settingsThemeVal = thValRef[0];

        TextView[] fnValRef = new TextView[1];
        String fnT = Lang.tr(this, "Font Size", "फ़ॉन्ट आकार", "ફોન્ટ સાઇઝ");
        String fnS = Lang.tr(this, "Adjust text size", "टेक्स्ट का आकार बदलें", "અક્ષરોનું કદ બદલો");
        addSearchableRow(appSec, appCard,
                buildSettingsBaseRow(R.drawable.ic_text_size, cBlue, fnT, fnS,
                        makePillDropdown(ThemeTokens.fontSizeLabel(this), fnValRef),
                        v -> showFontSizePickerDialog(), null),
                fnT, fnS);
        settingsFontVal = fnValRef[0];
        settingsSections.add(appSec);
        content.addView(appHdr, UiHelper.lpMatchWrap(this, 0, 6));
        content.addView(appCard, UiHelper.lpMatchWrap(this, 0, 14));
        AnimHelper.staggerSection(appCard, 4);

        // 7. Notifications
        TextView ntfHdr = settingsSectionTitle(Lang.tr(this, "Notifications", "सूचनाएँ", "સૂચનાઓ"));
        LinearLayout ntfCard = settingsGroupCard();
        SettingsSectionRef ntfSec = new SettingsSectionRef(ntfHdr, ntfCard);

        String nsT = Lang.tr(this, "Notification Settings", "सूचना सेटिंग्स", "સૂચના સેટિંગ્સ");
        String nsS = Lang.tr(this, "Manage app notifications", "ऐप सूचनाएँ नियंत्रित करें", "એપ સૂચનાઓનું સંચાલન કરો");
        addSearchableRow(ntfSec, ntfCard,
                buildSettingsBaseRow(R.drawable.ic_bell, cAmber, nsT, nsS,
                        makeSettingsChevron(), v -> showNotificationSettingsSheet(), null),
                nsT, nsS);

        settingsSecAlertSw = buildRefToggleSwitch(NotificationHelper.isSecurityAlertsEnabled(this));
        settingsSecAlertSw.setOnCheckedChangeListener((b, ch) -> {
            if (settingsSuppressSwitch) return;
            NotificationHelper.setSecurityAlertsEnabled(this, ch);
            UiHelper.toast(this, ch
                    ? Lang.tr(this, "Security alerts enabled", "सुरक्षा अलर्ट चालू", "સુરક્ષા અલર્ટ ચાલુ")
                    : Lang.tr(this, "Security alerts muted", "सुरक्षा अलर्ट बंद", "સુરક્ષા અલર્ટ બંધ"));
        });
        String saT = Lang.tr(this, "Security Alerts", "सुरक्षा अलर्ट", "સુરક્ષા અલર્ટ");
        String saS = Lang.tr(this, "Get alerts for suspicious activity", "संदिग्ध गतिविधि के अलर्ट पाएँ", "શંકાસ્પદ પ્રવૃત્તિ માટે અલર્ટ મેળવો");
        addSearchableRow(ntfSec, ntfCard,
                buildSettingsBaseRow(R.drawable.ic_shield_alert, cGreen, saT, saS,
                        settingsSecAlertSw, v -> {
                            v.performHapticFeedback(HapticFeedbackConstants.CLOCK_TICK);
                            settingsSecAlertSw.setChecked(!settingsSecAlertSw.isChecked());
                        }, null),
                saT, saS);
        settingsSections.add(ntfSec);
        content.addView(ntfHdr, UiHelper.lpMatchWrap(this, 0, 6));
        content.addView(ntfCard, UiHelper.lpMatchWrap(this, 0, 14));
        AnimHelper.staggerSection(ntfCard, 5);

        // 8. Others
        TextView othHdr = settingsSectionTitle(Lang.tr(this, "Others", "अन्य", "અન્ય"));
        LinearLayout othCard = settingsGroupCard();
        SettingsSectionRef othSec = new SettingsSectionRef(othHdr, othCard);

        TextView[] lgValRef = new TextView[1];
        String lgT = Lang.tr(this, "Language", "भाषा", "ભાષા");
        String lgS = Lang.tr(this, "Change app language", "ऐप की भाषा बदलें", "એપની ભાષા બદલો");
        addSearchableRow(othSec, othCard,
                buildSettingsBaseRow(R.drawable.ic_globe, cBlue, lgT, lgS,
                        makePillDropdown(Lang.langLabel(this), lgValRef),
                        v -> showLanguagePickerDialog(), null),
                lgT, lgS);
        settingsLangVal = lgValRef[0];

        String bkT = Lang.tr(this, "Backup & Restore", "बैकअप और रिस्टोर", "બેકઅપ અને રિસ્ટોર");
        String bkS = Lang.tr(this, "Backup your data or restore from backup", "डेटा का बैकअप लें या वापस लाएँ", "તમારો ડેટા બેકઅપ લો કે પાછો લાવો");
        addSearchableRow(othSec, othCard,
                buildSettingsBaseRow(R.drawable.ic_cloud_upload, cPurple, bkT, bkS,
                        makeSettingsChevron(), v -> showBackupRestoreSheet(), null),
                bkT, bkS);

        TextView[] abSubRef = new TextView[1];
        String abT = Lang.tr(this, "About App", "ऐप के बारे में", "એપ વિશે");
        String abS = Lang.tr(this, "Version ", "संस्करण ", "વર્ઝન ") + curVer;
        addSearchableRow(othSec, othCard,
                buildSettingsBaseRow(R.drawable.ic_info, cCyan, abT, abS,
                        makeSettingsChevron(), v -> showAboutAppSheet(), abSubRef),
                abT, abS);
        settingsAboutSub = abSubRef[0];

        String delT = Lang.tr(this, "Delete All Data", "सभी डेटा हटाएँ", "બધો ડેટા કાઢી નાખો");
        String delS = Lang.tr(this, "Permanently delete your data", "अपना डेटा हमेशा के लिए हटाएँ", "તમારો ડેટા કાયમ માટે કાઢી નાખો");
        addSearchableRow(othSec, othCard,
                buildSettingsBaseRow(R.drawable.ic_trash, cRed, delT, delS,
                        makeSettingsChevron(), v -> showDeleteAllDataDialog(), null),
                delT, delS);
        settingsSections.add(othSec);
        content.addView(othHdr, UiHelper.lpMatchWrap(this, 0, 6));
        content.addView(othCard, UiHelper.lpMatchWrap(this, 0, 8));
        AnimHelper.staggerSection(othCard, 6);

        settingsEmptySearchTv = UiHelper.label(this,
                Lang.tr(this, "No matching settings found", "कोई मिलती सेटिंग नहीं मिली", "કોઈ મળતું સેટિંગ મળ્યું નથી"),
                14, UiHelper.TEXT_MUTED, false);
        settingsEmptySearchTv.setGravity(Gravity.CENTER);
        settingsEmptySearchTv.setVisibility(View.GONE);
        content.addView(settingsEmptySearchTv, UiHelper.lpMatchWrap(this, 24, 16));
    }

    private void showSettingsDrawerSheet() {
        LinearLayout sheet = UiHelper.glassModalCard(this, 28, 20);
        sheet.addView(UiHelper.sheetHandle(this));
        TextView ey = UiHelper.label(this, "VAULTPASS", 10, UiHelper.ACCENT_LIGHT, true);
        ey.setLetterSpacing(0.14f);
        sheet.addView(ey);
        sheet.addView(UiHelper.label(this, Lang.tr(this, "Quick Menu", "त्वरित मेनू", "ઝડપી મેનૂ"), 20, UiHelper.TEXT, true),
                UiHelper.lpMatchWrap(this, 4, 14));

        LinearLayout menu = UiHelper.groupedCard(this);
        final AlertDialog[] ref = new AlertDialog[1];
        menu.addView(UiHelper.actionRow(this, R.drawable.ic_lock, UiHelper.ACCENT_LIGHT, UiHelper.ACCENT_SOFT,
                Lang.tr(this, "Vault", "वॉल्ट", "વૉલ્ટ"),
                Lang.tr(this, "Logins & cards", "लॉगिन और कार्ड", "લૉગિન અને કાર્ડ"),
                null, true, v -> { if (ref[0] != null) ref[0].dismiss(); switchTab(TAB_VAULT, -1, false); }));
        menu.addView(UiHelper.insetDivider(this, 58));
        menu.addView(UiHelper.actionRow(this, R.drawable.ic_shield_mono, UiHelper.OK, UiHelper.OK_SOFT,
                Lang.tr(this, "Security Dashboard", "सुरक्षा डैशबोर्ड", "સુરક્ષા ડેશબોર્ડ"),
                Lang.tr(this, "Vault health & watchlist", "सुरक्षा स्कोर व चेतावनी", "સુરક્ષા સ્કોર અને ચેતવણી"),
                null, true, v -> { if (ref[0] != null) ref[0].dismiss(); switchTab(TAB_GEN, -1, false); }));
        menu.addView(UiHelper.insetDivider(this, 58));
        menu.addView(UiHelper.actionRow(this, R.drawable.ic_key, UiHelper.INDIGO, UiHelper.ACCENT_SOFT,
                Lang.tr(this, "Password Generator", "पासवर्ड जनरेटर", "પાસવર્ડ જનરેટર"),
                Lang.tr(this, "Strong random keys & PINs", "मज़बूत पासवर्ड और पिन", "મજબૂત પાસવર્ડ અને પિન"),
                null, true, v -> { if (ref[0] != null) ref[0].dismiss(); showGeneratorSheet(); }));
        menu.addView(UiHelper.insetDivider(this, 58));
        menu.addView(UiHelper.actionRow(this, R.drawable.ic_refresh, UiHelper.ACCENT2, UiHelper.ACCENT_SOFT,
                Lang.tr(this, "Check for Updates", "अपडेट जाँचें", "અપડેટ તપાસો"),
                "v" + UpdateManager.installedVersionName(this),
                null, true, v -> { if (ref[0] != null) ref[0].dismiss(); triggerUpdateCheck(); }));
        sheet.addView(menu, UiHelper.lpMatchWrap(this, 0, 14));

        Button lockBtn = UiHelper.dangerButton(this, Lang.tr(this, "Lock Vault Now", "वॉल्ट अभी लॉक करें", "વૉલ્ટ હમણાં લૉક કરો"));
        lockBtn.setOnClickListener(v -> {
            if (ref[0] != null) ref[0].dismiss();
            VaultSession.lock();
            syncScreen(false);
        });
        sheet.addView(lockBtn, UiHelper.lpMatchWrap(this, 0, 8));
        Button done = UiHelper.secondaryButton(this, Lang.tr(this, "Close", "बंद करें", "બંધ કરો"));
        done.setOnClickListener(v -> { if (ref[0] != null) ref[0].dismiss(); });
        sheet.addView(done);
        ref[0] = UiHelper.showGlassSheet(this, sheet, true);
    }

    private void showSecurityOptionsSheet() {
        boolean bioOn = BiometricStore.isEnabled(this);
        boolean bioReady = BiometricStore.isHardwareReady(this);
        boolean afOn = UiHelper.isDefaultAutofillService(this);
        String lockLabel = LockMethodStore.displayName(this);

        LinearLayout sheet = UiHelper.glassModalCard(this, 28, 20);
        sheet.addView(UiHelper.sheetHandle(this));
        sheet.addView(UiHelper.label(this,
                Lang.tr(this, "Security Options", "सुरक्षा विकल्प", "સુરક્ષા વિકલ્પો"),
                20, UiHelper.TEXT, true), UiHelper.lpMatchWrap(this, 4, 4));
        sheet.addView(UiHelper.label(this,
                Lang.tr(this, "Biometric, quick lock, autofill & shield controls.", "बायोमेट्रिक, क्विक लॉक, ऑटोफ़िल व सुरक्षा शील्ड।", "બાયોમેટ્રિક, ઝડપી લૉક, ઓટોફિલ અને શીલ્ડ."),
                12, UiHelper.TEXT_SEC, false), UiHelper.lpMatchWrap(this, 0, 14));

        final AlertDialog[] ref = new AlertDialog[1];
        ScrollView sv = new ScrollView(this);
        LinearLayout grp = UiHelper.groupedCard(this);

        Switch bioSw = new Switch(this);
        bioSw.setChecked(bioOn);
        bioSw.setOnCheckedChangeListener((b, ch) -> {
            if (ch == BiometricStore.isEnabled(this)) return;
            if (ch) {
                if (!bioReady) {
                    bioSw.setChecked(false);
                    UiHelper.toast(this, BiometricStore.statusDescription(this));
                    return;
                }
                if (ref[0] != null) ref[0].dismiss();
                enrollBiometric(this::refreshLiveStatus);
            } else {
                BiometricStore.disable(this);
                refreshLiveStatus();
                UiHelper.toast(this, Lang.tr(this, "Fingerprint unlock disabled", "फ़िंगरप्रिंट अनलॉक बंद", "ફિંગરપ્રિન્ટ અનલૉક બંધ"));
            }
        });
        grp.addView(UiHelper.switchRow(this, R.drawable.ic_fingerprint, UiHelper.OK, UiHelper.OK_SOFT,
                Lang.tr(this, "Fingerprint Unlock", "फ़िंगरप्रिंट अनलॉक", "ફિંગરપ્રિન્ટ અનલૉક"),
                bioOn ? Lang.tr(this, "Hardware KeyStore active", "हार्डवेयर सेंसर सक्रिय", "હાર્ડવેર સેન્સર ચાલુ")
                        : (bioReady ? Lang.tr(this, "Class-3 biometric ready", "सेंसर तैयार है", "સેન્સર તૈયાર છે")
                                : Lang.tr(this, "Unavailable on this phone", "इस फ़ोन पर उपलब्ध नहीं", "આ ફોનમાં ઉપલબ્ધ નથી")),
                bioSw));

        if (bioOn) {
            grp.addView(UiHelper.insetDivider(this, 58));
            Switch autoBioSw = new Switch(this);
            autoBioSw.setChecked(BiometricStore.isAutoPromptEnabled(this));
            autoBioSw.setOnCheckedChangeListener((b, ch) -> BiometricStore.setAutoPromptEnabled(this, ch));
            grp.addView(UiHelper.switchRow(this, R.drawable.ic_fingerprint, UiHelper.ACCENT_LIGHT, UiHelper.ACCENT_SOFT,
                    Lang.tr(this, "Auto-prompt Fingerprint", "ऑटो फ़िंगरप्रिंट", "ઓટો ફિંગરપ્રિન્ટ"),
                    Lang.tr(this, "Open sensor right on unlock", "अनलॉक पर तुरंत सेंसर खुले", "અનલૉક પર તરત સેન્સર ખુલે"),
                    autoBioSw));
        }

        grp.addView(UiHelper.insetDivider(this, 58));
        grp.addView(UiHelper.actionRow(this, R.drawable.ic_lock, UiHelper.ACCENT_LIGHT, UiHelper.ACCENT_SOFT,
                Lang.tr(this, "App Lock Method", "ऐप लॉक तरीक़ा", "એપ લૉક પદ્ધતિ"),
                Lang.tr(this, "PIN, 3×3 Pattern or Keyword", "पिन, 3×3 पैटर्न या कीवर्ड", "પિન, 3×3 પેટર્ન કે કીવર્ડ"),
                lockLabel, true, v -> { if (ref[0] != null) ref[0].dismiss(); showLockMethodChooser(); }));

        grp.addView(UiHelper.insetDivider(this, 58));
        grp.addView(UiHelper.actionRow(this, R.drawable.ic_shield_mono, afOn ? UiHelper.OK : UiHelper.WARN,
                afOn ? UiHelper.OK_SOFT : UiHelper.WARN_SOFT,
                Lang.tr(this, "Autofill Service", "ऑटोफ़िल सेवा", "ઓટોફિલ સેવા"),
                afOn ? Lang.tr(this, "VaultPass is default provider", "वॉल्टपास डिफ़ॉल्ट सेवा है", "વૉલ્ટપાસ ડિફોલ્ટ સેવા છે")
                        : Lang.tr(this, "Tap to enable in Android", "चालू करने के लिए टैप करें", "ચાલુ કરવા ટૅપ કરો"),
                afOn ? Lang.tr(this, "On", "चालू", "ચાલુ") : Lang.tr(this, "Off", "बंद", "બંધ"),
                true, v -> { if (ref[0] != null) ref[0].dismiss(); UiHelper.openSetDefaultAutofill(this); }));

        grp.addView(UiHelper.insetDivider(this, 58));
        Switch screenOffSw = new Switch(this);
        screenOffSw.setChecked(VaultSession.isLockOnScreenOffEnabled(this));
        screenOffSw.setOnCheckedChangeListener((b, ch) -> VaultSession.setLockOnScreenOffEnabled(this, ch));
        grp.addView(UiHelper.switchRow(this, R.drawable.ic_lock, UiHelper.TEXT_SEC, UiHelper.SURFACE2,
                Lang.tr(this, "Lock on Screen Off", "स्क्रीन बंद पर लॉक", "સ્ક્રીન બંધ થાય ત્યારે લૉક"),
                Lang.tr(this, "Shred key when display sleeps", "स्क्रीन बंद होते ही कुंजी साफ़", "સ્ક્રીન બંધ થતાં જ કી સાફ"),
                screenOffSw));

        grp.addView(UiHelper.insetDivider(this, 58));
        grp.addView(UiHelper.actionRow(this, R.drawable.ic_shield, UiHelper.OK, UiHelper.OK_SOFT,
                Lang.tr(this, "Mobile Security Shield", "मोबाइल सुरक्षा शील्ड", "મોબાઇલ સુરક્ષા શીલ્ડ"),
                Lang.tr(this, "Anti-root, anti-hook & E2EE v4 audit", "एंटी-रूट, एंटी-हुक व E2EE जाँच", "એન્ટિ-રૂટ, એન્ટિ-હૂક અને E2EE તપાસ"),
                null, true, v -> { if (ref[0] != null) ref[0].dismiss(); showSecurityAuditSheet(); }));

        grp.addView(UiHelper.insetDivider(this, 58));
        grp.addView(UiHelper.actionRow(this, R.drawable.ic_key, UiHelper.INDIGO, UiHelper.ACCENT_SOFT,
                Lang.tr(this, "Vault Health Check", "वॉल्ट सुरक्षा जाँच", "વૉલ્ટ સુરક્ષા તપાસ"),
                Lang.tr(this, "Weak, reused & expiry report", "कमज़ोर व दोहराए पासवर्ड देखें", "નબળા અને ફરી વપરાયેલા પાસવર્ડ જુઓ"),
                null, true, v -> { if (ref[0] != null) ref[0].dismiss(); showHealthSheet(); }));

        sv.addView(grp);
        int maxH = Math.max(UiHelper.dp(this, 180), Math.min(UiHelper.dp(this, 430),
                getResources().getDisplayMetrics().heightPixels - UiHelper.dp(this, 260)));
        sheet.addView(sv, new LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, maxH));

        Button done = UiHelper.secondaryButton(this, Lang.tr(this, "Done", "हो गया", "થઈ ગયું"));
        done.setOnClickListener(v -> { if (ref[0] != null) ref[0].dismiss(); });
        sheet.addView(done, UiHelper.lpMatchWrap(this, 12, 0));
        ref[0] = UiHelper.showGlassSheet(this, sheet, true);
    }

    private void showPrivacySettingsSheet() {
        LinearLayout sheet = UiHelper.glassModalCard(this, 28, 20);
        sheet.addView(UiHelper.sheetHandle(this));
        sheet.addView(UiHelper.label(this,
                Lang.tr(this, "Privacy Settings", "गोपनीयता सेटिंग्स", "ગોપનીયતા સેટિંગ્સ"),
                20, UiHelper.TEXT, true), UiHelper.lpMatchWrap(this, 4, 4));
        sheet.addView(UiHelper.label(this,
                Lang.tr(this, "Your vault stays encrypted strictly offline on this phone.", "आपका डेटा केवल इसी फ़ोन में एन्क्रिप्टेड रहता है।", "તમારો ડેટા ફક્ત આ જ ફોનમાં એન્ક્રિપ્ટેડ રહે છે."),
                12, UiHelper.TEXT_SEC, false), UiHelper.lpMatchWrap(this, 0, 14));

        final AlertDialog[] ref = new AlertDialog[1];
        LinearLayout grp = UiHelper.groupedCard(this);

        Switch secFlagSw = new Switch(this);
        secFlagSw.setChecked(VaultSession.isSecureFlagEnabled(this));
        secFlagSw.setOnCheckedChangeListener((b, ch) -> {
            VaultSession.setSecureFlagEnabled(this, ch);
            UiHelper.applySecureFlag(this);
        });
        grp.addView(UiHelper.switchRow(this, R.drawable.ic_eye_off, UiHelper.OK, UiHelper.OK_SOFT,
                Lang.tr(this, "Hide Screen Preview", "स्क्रीन प्रीव्यू छुपाएँ", "સ્ક્રીન પ્રિવ્યૂ છુપાવો"),
                Lang.tr(this, "Block screenshots & app switcher", "स्क्रीनशॉट व रीसेंट प्रीव्यू रोकें", "સ્ક્રીનશૉટ અને રીસેન્ટ પ્રિવ્યૂ રોકો"),
                secFlagSw));

        grp.addView(UiHelper.insetDivider(this, 58));
        Switch screenOffSw = new Switch(this);
        screenOffSw.setChecked(VaultSession.isLockOnScreenOffEnabled(this));
        screenOffSw.setOnCheckedChangeListener((b, ch) -> VaultSession.setLockOnScreenOffEnabled(this, ch));
        grp.addView(UiHelper.switchRow(this, R.drawable.ic_lock, UiHelper.ACCENT_LIGHT, UiHelper.ACCENT_SOFT,
                Lang.tr(this, "Lock on Screen Off", "स्क्रीन बंद पर लॉक", "સ્ક્રીન બંધ થાય ત્યારે લૉક"),
                Lang.tr(this, "Shred memory key & clipboard", "मेमोरी कुंजी व क्लिपबोर्ड साफ़ करें", "મેમરી કી અને ક્લિપબોર્ડ સાફ કરો"),
                screenOffSw));

        grp.addView(UiHelper.insetDivider(this, 58));
        grp.addView(UiHelper.actionRow(this, R.drawable.ic_shield, UiHelper.INDIGO, UiHelper.ACCENT_SOFT,
                Lang.tr(this, "Receive Encrypted Login (E2E)", "एन्क्रिप्टेड लॉगिन प्राप्त करें", "એન્ક્રિપ્ટેડ લૉગિન મેળવો"),
                Lang.tr(this, "Decrypt VP-E2E packet offline", "ऑफ़लाइन VP-E2E कोड खोलें", "ઓફલાઇન VP-E2E કોડ ખોલો"),
                null, true, v -> { if (ref[0] != null) ref[0].dismiss(); showReceiveE2eDialog(); }));

        grp.addView(UiHelper.insetDivider(this, 58));
        grp.addView(UiHelper.actionRow(this, R.drawable.ic_shield_mono, UiHelper.OK, UiHelper.OK_SOFT,
                Lang.tr(this, "Device Shield Audit", "डिवाइस सुरक्षा जाँच", "ડિવાઇસ સુરક્ષા તપાસ"),
                Lang.tr(this, "Overlay block, root & hook check", "ओवरले रोक, रूट व हुक जाँच", "ઓવરલે રોક, રૂટ અને હૂક તપાસ"),
                null, true, v -> { if (ref[0] != null) ref[0].dismiss(); showSecurityAuditSheet(); }));

        sheet.addView(grp, UiHelper.lpMatchWrap(this, 0, 14));
        Button done = UiHelper.secondaryButton(this, Lang.tr(this, "Done", "हो गया", "થઈ ગયું"));
        done.setOnClickListener(v -> { if (ref[0] != null) ref[0].dismiss(); });
        sheet.addView(done);
        ref[0] = UiHelper.showGlassSheet(this, sheet, true);
    }

    private void showFontSizePickerDialog() {
        int cur = ThemeTokens.getFontSizeMode(this);
        String[] opts = {
                (cur == ThemeTokens.FONT_SMALL ? "✓  " : "") + Lang.tr(this, "Small (90%)", "छोटा (90%)", "નાનું (90%)"),
                (cur == ThemeTokens.FONT_MEDIUM ? "✓  " : "") + Lang.tr(this, "Medium (100%)", "मध्यम (100%)", "મધ્યમ (100%)"),
                (cur == ThemeTokens.FONT_LARGE ? "✓  " : "") + Lang.tr(this, "Large (115%)", "बड़ा (115%)", "મોટું (115%)")
        };
        int[] icons = {R.drawable.ic_text_size, R.drawable.ic_text_size, R.drawable.ic_text_size};
        int[] tints = {UiHelper.TEXT_SEC, UiHelper.ACCENT_LIGHT, UiHelper.INDIGO};
        UiHelper.showGlassMenu(this,
                Lang.tr(this, "Appearance", "दिखावट", "દેખાવ"),
                Lang.tr(this, "Choose Font Size", "फ़ॉन्ट आकार चुनें", "ફોન્ટ સાઇઝ પસંદ કરો"),
                opts, icons, tints, which -> {
                    ThemeTokens.setFontSizeMode(this, which);
                    recreate();
                });
    }

    private void showNotificationSettingsSheet() {
        boolean sysAllowed = NotificationHelper.hasSystemPermission(this);
        LinearLayout sheet = UiHelper.glassModalCard(this, 28, 20);
        sheet.addView(UiHelper.sheetHandle(this));
        sheet.addView(UiHelper.label(this,
                Lang.tr(this, "Notification Settings", "सूचना सेटिंग्स", "સૂચના સેટિંગ્સ"),
                20, UiHelper.TEXT, true), UiHelper.lpMatchWrap(this, 4, 4));
        sheet.addView(UiHelper.label(this,
                Lang.tr(this, "Control update pop-ups, security alerts & reminders.", "अपडेट, सुरक्षा अलर्ट व बैकअप यादगीरी नियंत्रित करें।", "અપડેટ, સુરક્ષા અલર્ટ અને બેકઅપ યાદગીરી નિયંત્રિત કરો."),
                12, UiHelper.TEXT_SEC, false), UiHelper.lpMatchWrap(this, 0, 14));

        final AlertDialog[] ref = new AlertDialog[1];
        LinearLayout grp = UiHelper.groupedCard(this);

        if (!sysAllowed) {
            grp.addView(UiHelper.actionRow(this, R.drawable.ic_bell, UiHelper.WARN, UiHelper.WARN_SOFT,
                    Lang.tr(this, "Allow System Notifications", "सिस्टम सूचना अनुमति दें", "સિસ્ટમ સૂચના પરવાનગી આપો"),
                    Lang.tr(this, "Currently blocked in Android", "अभी Android में बंद है", "હાલ Android માં બંધ છે"),
                    Lang.tr(this, "Allow", "चालू", "ચાલુ"), true, v -> {
                        if (ref[0] != null) ref[0].dismiss();
                        if (android.os.Build.VERSION.SDK_INT >= 33) {
                            NotificationHelper.requestPermissionIfNeeded(this, REQ_POST_NOTIF);
                        } else {
                            try {
                                Intent si = new Intent(android.provider.Settings.ACTION_APP_NOTIFICATION_SETTINGS)
                                        .putExtra(android.provider.Settings.EXTRA_APP_PACKAGE, getPackageName());
                                VaultApp.suppressNextBackgroundLock();
                                startActivity(si);
                            } catch (Throwable ignored) { VaultApp.clearSuppressedLock(); }
                        }
                    }));
            grp.addView(UiHelper.insetDivider(this, 58));
        }

        Switch allSw = new Switch(this);
        allSw.setChecked(NotificationHelper.isEnabled(this));
        allSw.setOnCheckedChangeListener((b, ch) -> NotificationHelper.setEnabled(this, ch));
        grp.addView(UiHelper.switchRow(this, R.drawable.ic_bell, UiHelper.WARN, UiHelper.WARN_SOFT,
                Lang.tr(this, "All Notifications", "सभी सूचनाएँ", "બધી સૂચનાઓ"),
                Lang.tr(this, "Master switch for VaultPass alerts", "सभी सूचनाओं का मुख्य स्विच", "બધી સૂચનાઓ માટે મુખ્ય સ્વિચ"),
                allSw));

        grp.addView(UiHelper.insetDivider(this, 58));
        Switch updSw = new Switch(this);
        updSw.setChecked(NotificationHelper.isUpdateAlertsEnabled(this));
        updSw.setOnCheckedChangeListener((b, ch) -> NotificationHelper.setUpdateAlertsEnabled(this, ch));
        grp.addView(UiHelper.switchRow(this, R.drawable.ic_refresh, UiHelper.ACCENT_LIGHT, UiHelper.ACCENT_SOFT,
                Lang.tr(this, "Update Alerts", "अपडेट सूचनाएँ", "અપડેટ સૂચનાઓ"),
                Lang.tr(this, "Notify when a new APK releases", "नया अपडेट आने पर बताएँ", "નવું અપડેટ આવે ત્યારે જણાવો"),
                updSw));

        grp.addView(UiHelper.insetDivider(this, 58));
        Switch secSw = new Switch(this);
        secSw.setChecked(NotificationHelper.isSecurityAlertsEnabled(this));
        secSw.setOnCheckedChangeListener((b, ch) -> {
            NotificationHelper.setSecurityAlertsEnabled(this, ch);
            settingsSuppressSwitch = true;
            if (settingsSecAlertSw != null) settingsSecAlertSw.setChecked(ch);
            settingsSuppressSwitch = false;
        });
        grp.addView(UiHelper.switchRow(this, R.drawable.ic_shield_alert, UiHelper.OK, UiHelper.OK_SOFT,
                Lang.tr(this, "Security Alerts", "सुरक्षा अलर्ट", "સુરક્ષા અલર્ટ"),
                Lang.tr(this, "Autofill save & security prompts", "ऑटोफ़िल सेव व सुरक्षा सूचना", "ઓટોફિલ સેવ અને સુરક્ષા સૂચના"),
                secSw));

        grp.addView(UiHelper.insetDivider(this, 58));
        Switch remSw = new Switch(this);
        remSw.setChecked(NotificationHelper.isRemindersEnabled(this));
        remSw.setOnCheckedChangeListener((b, ch) -> NotificationHelper.setRemindersEnabled(this, ch));
        grp.addView(UiHelper.switchRow(this, R.drawable.ic_history, UiHelper.INDIGO, UiHelper.ACCENT_SOFT,
                Lang.tr(this, "Backup Reminders", "बैकअप रिमाइंडर", "બેકઅપ યાદગીરી"),
                Lang.tr(this, "Weekly encrypted backup nudge", "साप्ताहिक बैकअप की याद", "સાપ્તાહિક બેકઅપની યાદ"),
                remSw));

        sheet.addView(grp, UiHelper.lpMatchWrap(this, 0, 14));
        Button testBtn = UiHelper.secondaryButton(this, Lang.tr(this, "Send Test Notification", "टेस्ट सूचना भेजें", "ટેસ્ટ સૂચના મોકલો"));
        testBtn.setOnClickListener(v -> {
            boolean ok = NotificationHelper.postTestNotification(this);
            UiHelper.toast(this, ok
                    ? Lang.tr(this, "Test notification sent!", "टेस्ट सूचना भेजी गई!", "ટેસ્ટ સૂચના મોકલાઈ!")
                    : Lang.tr(this, "Enable notification permission first", "पहले सूचना अनुमति चालू करें", "પહેલાં સૂચના પરવાનગી ચાલુ કરો"));
        });
        sheet.addView(testBtn, UiHelper.lpMatchWrap(this, 0, 8));
        Button done = UiHelper.primaryButton(this, Lang.tr(this, "Done", "हो गया", "થઈ ગયું"));
        done.setOnClickListener(v -> { if (ref[0] != null) ref[0].dismiss(); });
        sheet.addView(done);
        ref[0] = UiHelper.showGlassSheet(this, sheet, true);
    }

    private void showBackupRestoreSheet() {
        long lastBk = VaultSession.getLastBackupAt(this);
        boolean overdue = isBackupOverdue(lastBk);
        String bkStatus = lastBk == 0
                ? Lang.tr(this, "Never backed up · recommended", "अभी बैकअप नहीं लिया · ज़रूरी", "હજી બેકઅપ નથી · જરૂરી")
                : Lang.tr(this, "Last: ", "पिछला: ", "છેલ્લો: ")
                        + new SimpleDateFormat("dd MMM yyyy, HH:mm", Locale.getDefault()).format(new Date(lastBk))
                        + (overdue ? Lang.tr(this, " · overdue", " · पुराना", " · જૂનો") : "");

        LinearLayout sheet = UiHelper.glassModalCard(this, 28, 20);
        sheet.addView(UiHelper.sheetHandle(this));
        sheet.addView(UiHelper.label(this,
                Lang.tr(this, "Backup & Restore", "बैकअप और रिस्टोर", "બેકઅપ અને રિસ્ટોર"),
                20, UiHelper.TEXT, true), UiHelper.lpMatchWrap(this, 4, 4));
        sheet.addView(UiHelper.label(this, bkStatus, 12, overdue ? UiHelper.WARN : UiHelper.OK, false),
                UiHelper.lpMatchWrap(this, 0, 14));

        final AlertDialog[] ref = new AlertDialog[1];
        LinearLayout grp = UiHelper.groupedCard(this);
        grp.addView(UiHelper.actionRow(this, R.drawable.ic_cloud_upload,
                overdue ? UiHelper.WARN : UiHelper.OK,
                overdue ? UiHelper.WARN_SOFT : UiHelper.OK_SOFT,
                Lang.tr(this, "Export Encrypted Backup", "एन्क्रिप्टेड बैकअप एक्सपोर्ट", "એન્ક્રિપ્ટેડ બેકઅપ લો"),
                Lang.tr(this, "Save encrypted .json file offline", "सुरक्षित .json फ़ाइल सेव करें", "સુરક્ષિત .json ફાઇલ સેવ કરો"),
                null, true, v -> { if (ref[0] != null) ref[0].dismiss(); startExportBackup(); }));
        grp.addView(UiHelper.insetDivider(this, 58));
        grp.addView(UiHelper.actionRow(this, R.drawable.ic_history, UiHelper.INDIGO, UiHelper.ACCENT_SOFT,
                Lang.tr(this, "Restore Backup (.json)", "बैकअप रिस्टोर (.json)", "બેકઅપ પાછું લાવો (.json)"),
                Lang.tr(this, "Merge or replace existing vault", "मौजूदा वॉल्ट में मर्ज या बदलें", "હાલના વૉલ્ટમાં મર્જ કે બદલો"),
                null, true, v -> { if (ref[0] != null) ref[0].dismiss(); startImportBackup(); }));
        grp.addView(UiHelper.insetDivider(this, 58));
        grp.addView(UiHelper.actionRow(this, R.drawable.ic_apps, UiHelper.ACCENT_LIGHT, UiHelper.ACCENT_SOFT,
                Lang.tr(this, "Import from Chrome / CSV", "Chrome / CSV से इम्पोर्ट", "Chrome / CSV માંથી ઇમ્પોર્ટ"),
                Lang.tr(this, "Offline import (Chrome, Brave, Bitwarden)", "ऑफ़लाइन इम्पोर्ट (Chrome, Bitwarden)", "ઓફલાઇન ઇમ્પોર્ટ (Chrome, Bitwarden)"),
                null, true, v -> { if (ref[0] != null) ref[0].dismiss(); startImportCsv(); }));
        sheet.addView(grp, UiHelper.lpMatchWrap(this, 0, 14));

        Button done = UiHelper.secondaryButton(this, Lang.tr(this, "Done", "हो गया", "થઈ ગયું"));
        done.setOnClickListener(v -> { if (ref[0] != null) ref[0].dismiss(); });
        sheet.addView(done);
        ref[0] = UiHelper.showGlassSheet(this, sheet, true);
    }

    private void triggerUpdateCheck() {
        String curVer = UpdateManager.installedVersionName(this);
        UiHelper.toast(this, Lang.tr(this, "Checking for updates…", "अपडेट जाँचे जा रहे हैं…", "અપડેટ તપાસી રહ્યું છે…"));
        UpdateManager.checkNow(this, UpdateManager.getFeedUrl(this), true, new UpdateManager.CheckCallback() {
            @Override public void onUpdateAvailable(UpdateManager.UpdateInfo info) {
                if (isFinishing() || isDestroyed()) return;
                UpdateManager.showUpdateDialog(MainActivity.this, info);
            }
            @Override public void onUpToDate() {
                if (isFinishing() || isDestroyed()) return;
                UiHelper.toast(MainActivity.this, Lang.tr(MainActivity.this,
                        "VaultPass v" + curVer + " is up to date",
                        "VaultPass v" + curVer + " पहले से नया है",
                        "VaultPass v" + curVer + " અપ-ટુ-ડેટ છે"));
            }
            @Override public void onError(String message) {
                if (isFinishing() || isDestroyed()) return;
                UiHelper.toast(MainActivity.this, message == null || message.isEmpty()
                        ? Lang.tr(MainActivity.this, "Update check failed", "अपडेट जाँच विफल", "અપડેટ તપાસ નિષ્ફળ") : message);
            }
        });
    }

    private void showAboutAppSheet() {
        String curVer = UpdateManager.installedVersionName(this);
        int curVc = UpdateManager.installedVersionCode(this);
        int fv = VaultSession.getActiveFormatVersion();
        int itersK = Math.round(VaultSession.getActiveIterations() / 1000f);

        LinearLayout sheet = UiHelper.glassModalCard(this, 28, 20);
        sheet.addView(UiHelper.sheetHandle(this));
        sheet.addView(UiHelper.label(this, "VaultPass", 22, UiHelper.TEXT, true), UiHelper.lpMatchWrap(this, 4, 2));
        sheet.addView(UiHelper.label(this,
                Lang.tr(this, "Version ", "संस्करण ", "વર્ઝન ") + curVer + " (" + curVc + ") · E2EE v" + fv + " · AES-256-GCM",
                12, UiHelper.ACCENT_LIGHT, true), UiHelper.lpMatchWrap(this, 0, 14));

        final AlertDialog[] ref = new AlertDialog[1];
        LinearLayout grp = UiHelper.groupedCard(this);
        grp.addView(UiHelper.actionRow(this, R.drawable.ic_refresh, UiHelper.ACCENT_LIGHT, UiHelper.ACCENT_SOFT,
                Lang.tr(this, "Check for Updates", "अपडेट जाँचें", "અપડેટ તપાસો"),
                Lang.tr(this, "HTTPS update check only", "सिर्फ़ HTTPS अपडेट जाँच", "ફક્ત HTTPS અપડેટ તપાસ"),
                null, true, v -> { if (ref[0] != null) ref[0].dismiss(); triggerUpdateCheck(); }));
        grp.addView(UiHelper.insetDivider(this, 58));

        Switch reduceSw = new Switch(this);
        reduceSw.setChecked(ThemeTokens.isReduceMotion(this));
        reduceSw.setOnCheckedChangeListener((b, ch) -> {
            ThemeTokens.setReduceMotion(this, ch);
            AnimHelper.setReduceMotionOverride(ch);
            UiHelper.toast(this, ch
                    ? Lang.tr(this, "Reduced motion enabled", "मोशन कम कर दिया गया", "એનિમેશન ઓછું કર્યું")
                    : Lang.tr(this, "Ultra motion enabled", "अल्ट्रा मोशन चालू", "અલ્ટ્રા એનિમેશન ચાલુ"));
        });
        grp.addView(UiHelper.switchRow(this, R.drawable.ic_refresh, UiHelper.OK, UiHelper.OK_SOFT,
                Lang.tr(this, "Reduce Motion", "मोशन कम करें", "એનિમેશન ઓછું કરો"),
                Lang.tr(this, "Tone down ambient animations", "हल्के व शांत एनीमेशन रखें", "હળવા એનિમેશન રાખો"),
                reduceSw));
        grp.addView(UiHelper.insetDivider(this, 58));
        grp.addView(UiHelper.actionRow(this, R.drawable.ic_shield, UiHelper.OK, UiHelper.OK_SOFT,
                Lang.tr(this, "Security Architecture", "सुरक्षा तकनीक", "સુરક્ષા ટેકનોલોજી"),
                "PBKDF2-HMAC-SHA256 (" + itersK + "K) · StrongBox/TEE",
                null, true, v -> { if (ref[0] != null) ref[0].dismiss(); showSecurityAuditSheet(); }));
        sheet.addView(grp, UiHelper.lpMatchWrap(this, 0, 14));

        Button lockBtn = UiHelper.dangerButton(this, Lang.tr(this, "Lock Vault Now", "वॉल्ट अभी लॉक करें", "વૉલ્ટ હમણાં લૉક કરો"));
        lockBtn.setOnClickListener(v -> {
            if (ref[0] != null) ref[0].dismiss();
            VaultSession.lock();
            syncScreen(false);
        });
        sheet.addView(lockBtn, UiHelper.lpMatchWrap(this, 0, 8));
        Button done = UiHelper.secondaryButton(this, Lang.tr(this, "Close", "बंद करें", "બંધ કરો"));
        done.setOnClickListener(v -> { if (ref[0] != null) ref[0].dismiss(); });
        sheet.addView(done);
        ref[0] = UiHelper.showGlassSheet(this, sheet, true);
    }

    private void showDeleteAllDataDialog() {
        LinearLayout card = UiHelper.glassModalCard(this, 28, 22);
        TextView ey = UiHelper.label(this, Lang.tr(this, "DANGER ZONE", "ख़तरा", "જોખમ"), 10, UiHelper.DANGER, true);
        ey.setLetterSpacing(0.12f);
        card.addView(ey);
        card.addView(UiHelper.label(this,
                Lang.tr(this, "Delete All Data?", "सभी डेटा हटाएँ?", "બધો ડેટા કાઢી નાખવો છે?"),
                20, UiHelper.TEXT, true), UiHelper.lpMatchWrap(this, 4, 6));
        card.addView(UiHelper.label(this,
                Lang.tr(this,
                        "This permanently erases your encrypted vault, saved cards, profile, biometric & quick-lock keys. Export a backup first if you may need them later.\n\nType DELETE below to confirm.",
                        "यह आपका वॉल्ट, कार्ड, प्रोफ़ाइल, फ़िंगरप्रिंट और पिन कुंजी हमेशा के लिए हटा देगा। ज़रूरत हो तो पहले बैकअप लें।\n\nपुष्टि के लिए नीचे DELETE लिखें।",
                        "આ તમારું વૉલ્ટ, કાર્ડ, પ્રોફાઇલ, ફિંગરપ્રિન્ટ અને પિન કી કાયમ માટે કાઢી નાખશે. જરૂર હોય તો પહેલાં બેકઅપ લો.\n\nખાતરી કરવા નીચે DELETE લખો."),
                12, UiHelper.TEXT_SEC, false), UiHelper.lpMatchWrap(this, 0, 12));

        EditText confirmEt = UiHelper.input(this, "DELETE",
                InputType.TYPE_CLASS_TEXT | InputType.TYPE_TEXT_FLAG_CAP_CHARACTERS);
        card.addView(UiHelper.glassInputRow(this, confirmEt, R.drawable.ic_trash, null), UiHelper.lpMatchWrap(this, 0, 16));

        final AlertDialog[] ref = new AlertDialog[1];
        LinearLayout btns = new LinearLayout(this);
        btns.setOrientation(LinearLayout.HORIZONTAL);
        Button cancel = UiHelper.secondaryButton(this, Lang.tr(this, "Cancel", "रद्द करें", "રદ કરો"));
        cancel.setOnClickListener(v -> { if (ref[0] != null) ref[0].dismiss(); });
        Button wipe = UiHelper.dangerButton(this, Lang.tr(this, "Delete Forever", "हमेशा के लिए हटाएँ", "કાયમ માટે કાઢો"));
        LinearLayout.LayoutParams lp1 = new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f);
        lp1.setMarginEnd(UiHelper.dp(this, 8));
        btns.addView(cancel, lp1);
        btns.addView(wipe, new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1.2f));
        card.addView(btns);
        ref[0] = UiHelper.showGlassDialog(this, card, true);

        wipe.setOnClickListener(v -> {
            String typed = confirmEt.getText() == null ? "" : confirmEt.getText().toString().trim();
            if (!"DELETE".equalsIgnoreCase(typed)) {
                UiHelper.toast(this, Lang.tr(this, "Type DELETE to confirm", "पुष्टि के लिए DELETE लिखें", "ખાતરી કરવા DELETE લખો"));
                return;
            }
            if (ref[0] != null) ref[0].dismiss();
            deleteAllVaultDataNow();
        });
    }

    private void deleteAllVaultDataNow() {
        cancelBio();
        VaultSession.lock();
        UiHelper.clearClipboardNow(this);
        try { BiometricStore.disable(this); } catch (Throwable ignored) {}
        try { LockMethodStore.clearAll(this); } catch (Throwable ignored) {}
        try { ThemeTokens.clearProfile(this); } catch (Throwable ignored) {}
        try {
            java.io.File vf = CryptoStore.getVaultFile(this);
            if (vf.exists()) vf.delete();
            java.io.File bak = new java.io.File(vf.getParentFile(), vf.getName() + ".bak");
            if (bak.exists()) bak.delete();
            java.io.File nw = new java.io.File(vf.getParentFile(), vf.getName() + ".new");
            if (nw.exists()) nw.delete();
        } catch (Throwable ignored) {}
        String[] prefNames = {
                "vaultpass_prefs", "vaultpass_pending", "vaultpass_bio",
                "vaultpass_lock_method", "vaultpass_bruteforce",
                "vaultpass_security_shield", "vaultpass_notif"
        };
        for (String pn : prefNames) {
            try { getSharedPreferences(pn, MODE_PRIVATE).edit().clear().apply(); } catch (Throwable ignored) {}
        }
        activeTab = TAB_VAULT;
        skippedGoogleGate = false;
        lastListAnimated = false;
        shownScreen = SCREEN_NONE;
        UiHelper.toast(this, Lang.tr(this,
                "All VaultPass data deleted",
                "सभी वॉल्टपास डेटा हटा दिया गया",
                "બધો વૉલ્ટપાસ ડેટા કાઢી નાખ્યો"));
        syncScreen(true);
    }

    private void showThemePickerDialog() {
        int cur = ThemeTokens.getThemeMode(this);
        String[] opts = {
                (cur == ThemeTokens.THEME_SYSTEM ? "✓  " : "") + Lang.tr(this, "Follow System", "सिस्टम के अनुसार (System)", "સિસ્ટમ મુજબ (System)"),
                (cur == ThemeTokens.THEME_DARK ? "✓  " : "") + "Dark (#05070D)",
                (cur == ThemeTokens.THEME_LIGHT ? "✓  " : "") + "Light (#F2F2F7)"
        };
        int[] icons = {R.drawable.ic_settings, R.drawable.ic_lock, R.drawable.ic_eye};
        int[] tints = {UiHelper.ACCENT_LIGHT, UiHelper.INDIGO, UiHelper.WARN};
        UiHelper.showGlassMenu(this,
                Lang.tr(this, "Appearance", "दिखावट", "દેખાવ"),
                Lang.tr(this, "Choose Theme", "थीम चुनें", "થીમ પસંદ કરો"),
                opts, icons, tints, which -> {
                    ThemeTokens.setThemeMode(this, which);
                    recreate();
                });
    }

    private void showLanguagePickerDialog() {
        String cur = ThemeTokens.getLangMode(this);
        String[] opts = {
                ("system".equals(cur) ? "✓  " : "") + Lang.tr(this, "Follow System", "सिस्टम (System)", "સિસ્ટમ (System)"),
                ("en".equals(cur) ? "✓  " : "") + "English",
                ("hi".equals(cur) ? "✓  " : "") + "हिंदी (Hindi)",
                ("gu".equals(cur) ? "✓  " : "") + "ગુજરાતી (Gujarati)"
        };
        int[] icons = {R.drawable.ic_settings, R.drawable.ic_apps, R.drawable.ic_apps, R.drawable.ic_apps};
        int[] tints = {UiHelper.ACCENT_LIGHT, UiHelper.OK, UiHelper.WARN, UiHelper.INDIGO};
        UiHelper.showGlassMenu(this,
                Lang.tr(this, "Language", "भाषा", "ભાષા"),
                Lang.tr(this, "Choose Language", "भाषा चुनें", "ભાષા પસંદ કરો"),
                opts, icons, tints, which -> {
                    String next = which == 1 ? "en" : (which == 2 ? "hi" : (which == 3 ? "gu" : "system"));
                    ThemeTokens.setLangMode(this, next);
                    recreate();
                });
    }

    private boolean isBackupOverdue(long lastBkMs) {
        if (lastBkMs <= 0) return true;
        long now = System.currentTimeMillis();
        return lastBkMs > now || (now - lastBkMs) >= 7L * 24L * 60L * 60L * 1000L;
    }

    private void refreshBackupRowState() {
        // Backup status now renders dynamically inside the Backup & Restore sheet.
    }

    // ==================== LOCK METHOD SETUP (PIN / PATTERN / KEYWORD) ====================
    private void showLockMethodChooser() {
        List<String> opts = new ArrayList<>();
        List<Integer> icons = new ArrayList<>();
        List<Integer> tints = new ArrayList<>();
        opts.add(Lang.tr(this, "Set 4-digit PIN", "4-अंक पिन सेट करें", "4-અંક પિન સેટ કરો")); icons.add(R.drawable.ic_lock); tints.add(UiHelper.ACCENT_LIGHT);
        opts.add(Lang.tr(this, "Set 6-digit PIN", "6-अंक पिन सेट करें", "6-અંક પિન સેટ કરો")); icons.add(R.drawable.ic_lock); tints.add(UiHelper.ACCENT_LIGHT);
        opts.add(Lang.tr(this, "Set 3×3 Pattern Lock", "3×3 पैटर्न लॉक सेट करें", "3×3 પેટર્ન લૉક સેટ કરો")); icons.add(R.drawable.ic_apps); tints.add(UiHelper.INDIGO);
        opts.add(Lang.tr(this, "Set Secret Keyword", "गुप्त कीवर्ड सेट करें", "ગુપ્ત કીવર્ડ સેટ કરો")); icons.add(R.drawable.ic_key); tints.add(UiHelper.OK);
        if (!LockMethodStore.METHOD_NONE.equals(LockMethodStore.getMethod(this))) {
            opts.add(Lang.tr(this, "Remove Quick Lock", "त्वरित लॉक हटाएँ", "ઝડપી લૉક હટાવો")); icons.add(R.drawable.ic_trash); tints.add(UiHelper.DANGER);
        }
        int[] ic = new int[icons.size()], ti = new int[tints.size()];
        for (int i = 0; i < ic.length; i++) { ic[i] = icons.get(i); ti[i] = tints.get(i); }
        UiHelper.showGlassMenu(this,
                Lang.tr(this, "App Lock", "ऐप लॉक", "એપ લૉક"),
                Lang.tr(this, "Choose Lock Method", "लॉक तरीक़ा चुनें", "લૉક પદ્ધતિ પસંદ કરો"),
                opts.toArray(new String[0]), ic, ti, w -> {
            if (w == 0) showPinSetupDialog(4);
            else if (w == 1) showPinSetupDialog(6);
            else if (w == 2) showPatternSetupDialog();
            else if (w == 3) showKeywordSetupDialog();
            else {
                LockMethodStore.clearAll(this);
                refreshLiveStatus();
                UiHelper.toast(this, Lang.tr(this, "Quick lock removed", "त्वरित लॉक हट गया", "ઝડપી લૉક હટી ગયું"));
            }
        });
    }

    private void showPinSetupDialog(int len) {
        LinearLayout card = UiHelper.glassModalCard(this, 28, 20);
        card.setGravity(Gravity.CENTER_HORIZONTAL);
        TextView title = UiHelper.label(this,
                Lang.tr(this, "Create " + len + "-digit PIN", len + "-अंक पिन बनाएँ", len + "-અંક પિન બનાવો"),
                18, UiHelper.TEXT, true);
        card.addView(title);
        TextView sub = UiHelper.label(this,
                Lang.tr(this, "Encrypted with your vault key · 5-try lockout", "वॉल्ट कुंजी से सुरक्षित · 5 गलत प्रयास पर लॉक", "વૉલ્ટ કીથી સુરક્ષિત · 5 ખોટા પ્રયાસે લૉક"),
                12, UiHelper.TEXT_SEC, false);
        card.addView(sub, UiHelper.lpMatchWrap(this, 4, 10));
        sub.setGravity(Gravity.CENTER);

        final String[] firstPin = {null};
        PinPadView pad = new PinPadView(this, len, true, false);
        card.addView(pad);

        AlertDialog dialog = new AlertDialog.Builder(this, android.R.style.Theme_Material_Dialog_Alert)
                .setView(card).create();
        if (dialog.getWindow() != null) dialog.getWindow().setBackgroundDrawableResource(android.R.color.transparent);

        pad.setListener(new PinPadView.Listener() {
            @Override public void onPinComplete(String pin) {
                if (firstPin[0] == null) {
                    if (LockMethodStore.isWeakPin(pin)) {
                        sub.setText(Lang.tr(MainActivity.this, "Avoid easy or sequential PINs like 1234 / 0000", "1234 / 0000 जैसे आसान पिन न रखें", "1234 / 0000 જેવા સરળ પિન ન રાખો"));
                        sub.setTextColor(UiHelper.DANGER);
                        pad.showError();
                        return;
                    }
                    firstPin[0] = pin;
                    title.setText(Lang.tr(MainActivity.this, "Confirm " + len + "-digit PIN", len + "-अंक पिन दोबारा डालें", len + "-અંક પિન ફરી લખો"));
                    sub.setText(Lang.tr(MainActivity.this, "Enter the same PIN again", "वही पिन दोबारा दर्ज करें", "એ જ પિન ફરી લખો"));
                    sub.setTextColor(UiHelper.TEXT_SEC);
                    pad.clear();
                } else if (!firstPin[0].equals(pin)) {
                    firstPin[0] = null;
                    title.setText(Lang.tr(MainActivity.this, "Create " + len + "-digit PIN", len + "-अंक पिन बनाएँ", len + "-અંક પિન બનાવો"));
                    sub.setText(Lang.tr(MainActivity.this, "PINs did not match — try again", "पिन मेल नहीं खाए — फिर से प्रयास करें", "પિન મેળ ખાતા નથી — ફરી પ્રયાસ કરો"));
                    sub.setTextColor(UiHelper.DANGER);
                    pad.showError();
                } else {
                    saveQuickLockAsync(LockMethodStore.METHOD_PIN, pin, dialog, pad, null, null);
                }
            }
            @Override public void onFingerprintTap() {}
        });

        Button cancel = UiHelper.secondaryButton(this, "Cancel");
        cancel.setOnClickListener(v -> dialog.dismiss());
        card.addView(cancel, UiHelper.lpMatchWrap(this, 16, 0));
        if (!isFinishing() && !isDestroyed()) {
            dialog.show();
            AnimHelper.entranceRise(card, 0, 20, 0.92f);
        }
    }

    private void showPatternSetupDialog() {
        LinearLayout card = UiHelper.glassModalCard(this, 28, 20);
        card.setGravity(Gravity.CENTER_HORIZONTAL);
        TextView title = UiHelper.label(this, Lang.tr(this, "Draw Pattern", "पैटर्न बनाएँ", "પેટર્ન દોરો"), 18, UiHelper.TEXT, true);
        card.addView(title);
        TextView sub = UiHelper.label(this, Lang.tr(this, "Connect at least 4 dots", "कम से कम 4 बिंदु जोड़ें", "ઓછામાં ઓછા 4 ટપકાં જોડો"), 12, UiHelper.TEXT_SEC, false);
        sub.setGravity(Gravity.CENTER);
        card.addView(sub, UiHelper.lpMatchWrap(this, 4, 8));

        final String[] firstPat = {null};
        PatternLockView pat = new PatternLockView(this);
        card.addView(pat);

        AlertDialog dialog = new AlertDialog.Builder(this, android.R.style.Theme_Material_Dialog_Alert)
                .setView(card).create();
        if (dialog.getWindow() != null) dialog.getWindow().setBackgroundDrawableResource(android.R.color.transparent);

        LinearLayout btns = new LinearLayout(this);
        btns.setOrientation(LinearLayout.HORIZONTAL);
        Button redraw = UiHelper.secondaryButton(this, "Redraw");
        redraw.setVisibility(View.GONE);
        LinearLayout.LayoutParams rlp = new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f);
        rlp.setMarginEnd(UiHelper.dp(this, 8));
        Button cancel = UiHelper.secondaryButton(this, Lang.tr(this, "Cancel", "रद्द करें", "રદ કરો"));
        cancel.setOnClickListener(v -> dialog.dismiss());
        redraw.setOnClickListener(v -> {
            firstPat[0] = null;
            title.setText(Lang.tr(this, "Draw Pattern", "पैटर्न बनाएँ", "પેટર્ન દોરો"));
            sub.setText(Lang.tr(this, "Connect at least 4 dots", "कम से कम 4 बिंदु जोड़ें", "ઓછામાં ઓછા 4 બિંદુ જોડો"));
            sub.setTextColor(UiHelper.TEXT_SEC);
            redraw.setVisibility(View.GONE);
            pat.reset();
        });
        btns.addView(redraw, rlp);
        btns.addView(cancel, new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f));

        pat.setListener(code -> {
            if (code.length() < 4) {
                sub.setText(Lang.tr(this, "Connect at least 4 dots", "कम से कम 4 बिंदु जोड़ें", "ઓછામાં ઓછા 4 બિંદુ જોડો"));
                sub.setTextColor(UiHelper.DANGER);
                pat.showError();
                return;
            }
            if (firstPat[0] == null) {
                firstPat[0] = code;
                title.setText(Lang.tr(this, "Confirm Pattern", "पैटर्न दोबारा बनाएँ", "પેટર્ન ફરી દોરો"));
                sub.setText(Lang.tr(this, "Draw the same pattern again", "वही पैटर्न फिर से बनाएँ", "એ જ પેટર્ન ફરી દોરો"));
                sub.setTextColor(UiHelper.TEXT_SEC);
                redraw.setVisibility(View.VISIBLE);
                pat.reset();
            } else if (!firstPat[0].equals(code)) {
                firstPat[0] = null;
                title.setText(Lang.tr(this, "Draw Pattern", "पैटर्न बनाएँ", "પેટર્ન દોરો"));
                sub.setText(Lang.tr(this, "Patterns did not match — try again", "पैटर्न मेल नहीं खाए — फिर प्रयास करें", "પેટર્ન મેળ ખાતી નથી — ફરી પ્રયાસ કરો"));
                sub.setTextColor(UiHelper.DANGER);
                redraw.setVisibility(View.GONE);
                pat.showError();
            } else {
                redraw.setVisibility(View.GONE);
                saveQuickLockAsync(LockMethodStore.METHOD_PATTERN, code, dialog, null, pat, null);
            }
        });

        card.addView(btns, UiHelper.lpMatchWrap(this, 10, 0));
        if (!isFinishing() && !isDestroyed()) {
            dialog.show();
            AnimHelper.entranceRise(card, 0, 20, 0.92f);
        }
    }

    private void showKeywordSetupDialog() {
        LinearLayout card = UiHelper.glassModalCard(this, 28, 22);
        TextView ey = UiHelper.label(this, "QUICK LOCK", 10, UiHelper.ACCENT_LIGHT, true);
        ey.setLetterSpacing(0.12f);
        card.addView(ey);
        card.addView(UiHelper.label(this, Lang.tr(this, "Set Secret Keyword", "गुप्त कीवर्ड सेट करें", "ગુપ્ત કીવર્ડ સેટ કરો"), 19, UiHelper.TEXT, true), UiHelper.lpMatchWrap(this, 4, 6));
        card.addView(UiHelper.label(this, Lang.tr(this, "Encrypted locally with 5-try lockout.", "फ़ोन पर सुरक्षित · 5 गलत प्रयास पर लॉक।", "ફોનમાં સુરક્ષિત · 5 ખોટા પ્રયાસે લૉક."), 12, UiHelper.TEXT_SEC, false),
                UiHelper.lpMatchWrap(this, 0, 14));

        EditText k1 = UiHelper.input(this, Lang.tr(this, "Secret keyword (6+ chars)", "गुप्त कीवर्ड (6+ अक्षर)", "ગુપ્ત કીવર્ડ (6+ અક્ષર)"),
                InputType.TYPE_CLASS_TEXT | InputType.TYPE_TEXT_VARIATION_PASSWORD);
        EditText k2 = UiHelper.input(this, Lang.tr(this, "Confirm keyword", "कीवर्ड दोबारा लिखें", "કીવર્ડ ફરી લખો"),
                InputType.TYPE_CLASS_TEXT | InputType.TYPE_TEXT_VARIATION_PASSWORD);
        card.addView(k1, UiHelper.lpMatchWrap(this, 0, 10));
        card.addView(k2, UiHelper.lpMatchWrap(this, 0, 16));

        final AlertDialog[] ref = new AlertDialog[1];
        LinearLayout btns = new LinearLayout(this);
        btns.setOrientation(LinearLayout.HORIZONTAL);
        Button cancel = UiHelper.secondaryButton(this, Lang.tr(this, "Cancel", "रद्द करें", "રદ કરો"));
        cancel.setOnClickListener(v -> { if (ref[0] != null) ref[0].dismiss(); });
        Button pos = UiHelper.primaryButton(this, Lang.tr(this, "Save", "सेव करें", "સેવ કરો"));
        LinearLayout.LayoutParams lp1 = new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f);
        lp1.setMarginEnd(UiHelper.dp(this, 8));
        btns.addView(cancel, lp1);
        btns.addView(pos, new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f));
        card.addView(btns);

        AlertDialog dialog = UiHelper.showGlassDialog(this, card, true);
        ref[0] = dialog;
        pos.setOnClickListener(v -> {
            String a = k1.getText().toString();
            String b = k2.getText().toString();
            if (a.length() < 6 || !a.equals(b)) {
                UiHelper.toast(this, Lang.tr(this, "Use 6+ matching characters", "कम से कम 6 एक जैसे अक्षर लिखें", "ઓછામાં ઓછા 6 સરખા અક્ષર લખો"));
                return;
            }
            if (PasswordGen.isCommonOrWeak(a)) {
                UiHelper.toast(this, Lang.tr(this, "Avoid common or repeated keywords", "आम या दोहराए कीवर्ड से बचें", "સામાન્ય કે ફરી વપરાયેલા કીવર્ડ ટાળો"));
                return;
            }
            pos.setEnabled(false);
            pos.setText(Lang.tr(this, "Saving…", "सेव हो रहा…", "સેવ થઈ રહ્યું છે…"));
            saveQuickLockAsync(LockMethodStore.METHOD_KEYWORD, a, dialog, null, null, pos);
        });
    }

    private void saveQuickLockAsync(String method, String secret, AlertDialog dialog,
                                    PinPadView pad, PatternLockView pat, Button retryBtn) {
        byte[] rawKey = VaultSession.getActiveKeyBytesCopy(this);
        if (rawKey == null) {
            UiHelper.toast(this, Lang.tr(this, "Unlock vault first", "पहले वॉल्ट अनलॉक करें", "પહેલાં વૉલ્ટ અનલૉક કરો"));
            if (retryBtn != null) { retryBtn.setEnabled(true); retryBtn.setText(Lang.tr(this, "Save", "सेव करें", "સેવ કરો")); }
            dialog.dismiss();
            return;
        }
        if (pad != null) pad.showSuccess();
        if (pat != null) pat.showSuccess();
        AppExecutors.CPU.execute(() -> {
            try {
                LockMethodStore.save(this, method, secret, rawKey);
                runOnUiThread(() -> {
                    if (isFinishing() || isDestroyed()) return;
                    if (dialog.isShowing()) dialog.dismiss();
                    refreshLiveStatus();
                    UiHelper.toast(this, Lang.tr(this,
                            LockMethodStore.displayName(this) + " enabled",
                            LockMethodStore.displayName(this) + " चालू हो गया",
                            LockMethodStore.displayName(this) + " ચાલુ થયું"));
                });
            } catch (Exception e) {
                runOnUiThread(() -> {
                    if (isFinishing() || isDestroyed()) return;
                    if (pad != null) pad.showError();
                    if (pat != null) pat.showError();
                    if (retryBtn != null) { retryBtn.setEnabled(true); retryBtn.setText(Lang.tr(this, "Save", "सेव करें", "સેવ કરો")); }
                    UiHelper.toast(this, Lang.tr(this, "Could not save lock method: ", "लॉक विकल्प सेव नहीं हुआ: ", "લૉક પદ્ધતિ સેવ ન થઈ: ") + e.getMessage());
                });
            } finally {
                Arrays.fill(rawKey, (byte) 0);
            }
        });
    }

    private void enrollBiometric(Runnable onComplete) {
        byte[] rawKey = VaultSession.getActiveKeyBytesCopy(this);
        if (rawKey == null) {
            UiHelper.toast(this, Lang.tr(this, "Unlock vault first", "पहले वॉल्ट अनलॉक करें", "પહેલાં વૉલ્ટ અનલૉક કરો"));
            if (onComplete != null) onComplete.run();
            return;
        }
        cancelBio();
        bioCancel = BiometricStore.enable(this, rawKey, new BiometricStore.EnableCallback() {
            @Override public void onEnabled() {
                bioCancel = null;
                Arrays.fill(rawKey, (byte) 0);
                if (isFinishing() || isDestroyed()) return;
                UiHelper.toast(MainActivity.this, Lang.tr(MainActivity.this,
                        "Fingerprint unlock enabled", "फ़िंगरप्रिंट अनलॉक चालू हो गया", "ફિંગરપ્રિન્ટ અનલૉક ચાલુ થયું"));
                if (onComplete != null) onComplete.run();
            }
            @Override public void onCanceled() {
                bioCancel = null;
                Arrays.fill(rawKey, (byte) 0);
                if (isFinishing() || isDestroyed()) return;
                if (onComplete != null) onComplete.run();
            }
            @Override public void onError(String message) {
                bioCancel = null;
                Arrays.fill(rawKey, (byte) 0);
                if (isFinishing() || isDestroyed()) return;
                UiHelper.toast(MainActivity.this, message);
                if (onComplete != null) onComplete.run();
            }
        });
    }

    private String shortLockLabel(int mins) {
        if (mins == 0) return Lang.tr(this, "Instant", "तुरंत", "તરત");
        return Lang.tr(this, mins + " min", mins + " मि.", mins + " મિ.");
    }

    private void showAutoLockDialog() {
        int[] values = {0, 1, 2, 5, 15};
        int cur = VaultSession.getLockMinutes(this);
        String[] names = {
                (cur == 0 ? "✓  " : "") + Lang.tr(this, "Immediately on background", "तुरंत लॉक करें", "તરત લૉક કરો"),
                (cur == 1 ? "✓  " : "") + Lang.tr(this, "1 minute", "1 मिनट", "1 મિનિટ"),
                (cur == 2 ? "✓  " : "") + Lang.tr(this, "2 minutes", "2 मिनट", "2 મિનિટ"),
                (cur == 5 ? "✓  " : "") + Lang.tr(this, "5 minutes", "5 मिनट", "5 મિનિટ"),
                (cur == 15 ? "✓  " : "") + Lang.tr(this, "15 minutes", "15 मिनट", "15 મિનિટ")
        };
        int[] icons = {R.drawable.ic_lock, R.drawable.ic_history, R.drawable.ic_history, R.drawable.ic_history, R.drawable.ic_history};
        int[] tints = {
                cur == 0 ? UiHelper.OK : UiHelper.ACCENT_LIGHT,
                cur == 1 ? UiHelper.OK : UiHelper.TEXT_SEC,
                cur == 2 ? UiHelper.OK : UiHelper.TEXT_SEC,
                cur == 5 ? UiHelper.OK : UiHelper.TEXT_SEC,
                cur == 15 ? UiHelper.OK : UiHelper.TEXT_SEC
        };
        UiHelper.showGlassMenu(this,
                Lang.tr(this, "Timer", "समय", "સમય"),
                Lang.tr(this, "Auto-lock Timeout", "ऑटो-लॉक समय", "ઓટો-લૉક સમય"),
                names, icons, tints, which -> {
            VaultSession.setLockMinutes(this, values[which]);
            refreshLiveStatus();
        });
    }

    private void showChangePasswordDialog() {
        LinearLayout card = UiHelper.glassModalCard(this, 28, 22);
        TextView ey = UiHelper.label(this, "SECURITY · E2EE v4", 10, UiHelper.ACCENT_LIGHT, true);
        ey.setLetterSpacing(0.12f);
        card.addView(ey);
        card.addView(UiHelper.label(this, Lang.tr(this, "Change Master Password", "मास्टर पासवर्ड बदलें", "માસ્ટર પાસવર્ડ બદલો"), 19, UiHelper.TEXT, true),
                UiHelper.lpMatchWrap(this, 4, 6));
        card.addView(UiHelper.label(this, Lang.tr(this, "Upgrades vault key derivation to 600K PBKDF2 + 256-bit salt.", "सुरक्षा को 600K PBKDF2 और 256-बिट साल्ट तक अपग्रेड करता है।", "સુરક્ષા 600K PBKDF2 અને 256-બિટ સોલ્ટ પર અપગ્રેડ કરે છે."), 12, UiHelper.TEXT_SEC, false),
                UiHelper.lpMatchWrap(this, 0, 14));

        EditText curPw = UiHelper.input(this, Lang.tr(this, "Current password", "वर्तमान पासवर्ड", "હાલનો પાસવર્ડ"),
                InputType.TYPE_CLASS_TEXT | InputType.TYPE_TEXT_VARIATION_PASSWORD);
        EditText np1 = UiHelper.input(this, Lang.tr(this, "New password (8+ chars)", "नया पासवर्ड (8+ अक्षर)", "નવો પાસવર્ડ (8+ અક્ષર)"),
                InputType.TYPE_CLASS_TEXT | InputType.TYPE_TEXT_VARIATION_PASSWORD);
        EditText np2 = UiHelper.input(this, Lang.tr(this, "Confirm new password", "नया पासवर्ड दोबारा लिखें", "નવો પાસવર્ડ ફરી લખો"),
                InputType.TYPE_CLASS_TEXT | InputType.TYPE_TEXT_VARIATION_PASSWORD);
        card.addView(makePasswordGlassRow(curPw), UiHelper.lpMatchWrap(this, 0, 10));
        card.addView(makePasswordGlassRow(np1), UiHelper.lpMatchWrap(this, 0, 10));
        card.addView(makePasswordGlassRow(np2), UiHelper.lpMatchWrap(this, 0, 16));

        final AlertDialog[] ref = new AlertDialog[1];
        LinearLayout btns = new LinearLayout(this);
        btns.setOrientation(LinearLayout.HORIZONTAL);
        Button cancel = UiHelper.secondaryButton(this, Lang.tr(this, "Cancel", "रद्द करें", "રદ કરો"));
        cancel.setOnClickListener(v -> { if (ref[0] != null) ref[0].dismiss(); });
        Button pos = UiHelper.primaryButton(this, Lang.tr(this, "Update", "अपडेट करें", "અપડેટ કરો"));
        LinearLayout.LayoutParams lp1 = new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f);
        lp1.setMarginEnd(UiHelper.dp(this, 8));
        btns.addView(cancel, lp1);
        btns.addView(pos, new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f));
        card.addView(btns);

        AlertDialog dialog = UiHelper.showGlassDialog(this, card, true);
        ref[0] = dialog;
        pos.setOnClickListener(v -> {
            int waitSec = BruteForceGuard.remainingCooldownSeconds(this);
            if (waitSec > 0) {
                UiHelper.toast(this, Lang.tr(this,
                        "Too many tries — wait " + waitSec + "s",
                        "बहुत बार गलत — " + waitSec + " सेकंड प्रतीक्षा करें",
                        "ઘણી વખત ખોટું — " + waitSec + " સેકન્ડ રાહ જુઓ"));
                return;
            }
            String oldS = curPw.getText().toString();
            String a = np1.getText().toString();
            String b = np2.getText().toString();
            if (oldS.isEmpty()) {
                UiHelper.toast(this, Lang.tr(this, "Enter current password", "मौजूदा पासवर्ड लिखें", "હાલનો પાસવર્ડ લખો"));
                return;
            }
            if (a.length() < 8 || !a.equals(b)) {
                UiHelper.toast(this, Lang.tr(this, "New password must be 8+ matching chars", "नया पासवर्ड कम से कम 8 एक जैसे अक्षर का हो", "નવો પાસવર્ડ 8+ સરખા અક્ષરનો હોવો જોઈએ"));
                return;
            }
            if (PasswordGen.isCommonOrWeak(a)) {
                UiHelper.toast(this, Lang.tr(this, "Choose a stronger password (avoid common words/sequences)", "मज़बूत पासवर्ड चुनें (आम शब्द/क्रम से बचें)", "મજબૂત પાસવર્ડ પસંદ કરો (સામાન્ય શબ્દ/ક્રમ ટાળો)"));
                return;
            }
            pos.setEnabled(false);
            pos.setText(Lang.tr(this, "Updating…", "अपडेट हो रहा…", "અપડેટ થઈ રહ્યું છે…"));
            char[] oldC = oldS.toCharArray(), newC = a.toCharArray();
            AppExecutors.CPU.execute(() -> {
                try {
                    try {
                        CryptoStore.unlockVault(this, oldC);
                        BruteForceGuard.recordSuccess(this);
                    } catch (Exception authEx) {
                        int cd = BruteForceGuard.recordFailure(this);
                        runOnUiThread(() -> {
                            if (isFinishing() || isDestroyed()) return;
                            pos.setEnabled(true);
                            pos.setText(Lang.tr(this, "Update", "अपडेट करें", "અપડેટ કરો"));
                            UiHelper.toast(this, cd > 0
                                    ? Lang.tr(this, "Current password is wrong · wait " + cd + "s",
                                            "मौजूदा पासवर्ड गलत है · " + cd + " सेकंड रुकें",
                                            "હાલનો પાસવર્ડ ખોટો છે · " + cd + " સેકન્ડ રાહ જુઓ")
                                    : Lang.tr(this, "Current password is wrong", "मौजूदा पासवर्ड गलत है", "હાલનો પાસવર્ડ ખોટો છે"));
                        });
                        return;
                    }
                    try {
                        VaultSession.changeMasterPassword(this, newC);
                        runOnUiThread(() -> {
                            if (isFinishing() || isDestroyed()) return;
                            dialog.dismiss();
                            UiHelper.toast(this, Lang.tr(this,
                                    "Password updated · Re-enable fingerprint",
                                    "पासवर्ड बदल गया · फ़िंगरप्रिंट फिर चालू करें",
                                    "પાસવર્ડ બદલાયો · ફિંગરપ્રિન્ટ ફરી ચાલુ કરો"));
                            if (activeTab == TAB_SETTINGS) switchTab(TAB_SETTINGS, 0, false);
                        });
                    } catch (Exception saveEx) {
                        runOnUiThread(() -> {
                            if (isFinishing() || isDestroyed()) return;
                            pos.setEnabled(true);
                            pos.setText(Lang.tr(this, "Update", "अपडेट करें", "અપડેટ કરો"));
                            UiHelper.toast(this, Lang.tr(this, "Could not save updated vault: ", "वॉल्ट अपडेट सेव नहीं हुआ: ", "વૉલ્ટ અપડેટ સેવ ન થયું: ") + saveEx.getMessage());
                        });
                    }
                } finally {
                    Arrays.fill(oldC, '\0');
                    Arrays.fill(newC, '\0');
                }
            });
        });
    }

    private LinearLayout makePasswordGlassRow(EditText et) {
        final boolean[] vis = {false};
        ImageButton eye = UiHelper.iconButton(this, R.drawable.ic_eye, UiHelper.TEXT_SEC, Color.TRANSPARENT, 36);
        eye.setContentDescription("Show or hide password");
        eye.setOnClickListener(v -> {
            vis[0] = !vis[0];
            UiHelper.setPasswordVisible(et, vis[0], true);
            eye.setImageResource(vis[0] ? R.drawable.ic_eye_off : R.drawable.ic_eye);
            eye.setColorFilter(vis[0] ? UiHelper.ACCENT_LIGHT : UiHelper.TEXT_SEC);
        });
        return UiHelper.glassInputRow(this, et, 0, eye);
    }

    private String sortModeLabel() {
        if (sortMode == SORT_RECENT) return Lang.tr(this, "Recent", "नए", "નવા");
        if (sortMode == SORT_CARDS) return Lang.tr(this, "Cards", "कार्ड", "કાર્ડ");
        return "A–Z";
    }

    private void dismissUndoBar() {
        if (activeUndoBar != null) {
            View v = activeUndoBar;
            activeUndoBar = null;
            if (v.getParent() instanceof ViewGroup) {
                ViewGroup p = (ViewGroup) v.getParent();
                v.animate().cancel();
                v.animate().alpha(0f).translationY(UiHelper.dp(this, 24)).setDuration(180)
                        .withEndAction(() -> p.removeView(v)).start();
            }
        }
    }

    private void showUndoDeleteBar(VaultEntry deleted) {
        if (isFinishing() || isDestroyed() || deleted == null) return;
        searchHandler.removeCallbacks(clearUndoTask);
        dismissUndoBar();
        undoDeletedEntry = deleted;

        ViewGroup decor = (ViewGroup) getWindow().getDecorView();
        LinearLayout bar = new LinearLayout(this);
        bar.setOrientation(LinearLayout.VERTICAL);
        bar.setBackground(UiHelper.liquidGlass(this, UiHelper.GLASS_MODAL_TOP, UiHelper.GLASS_MODAL_BOT,
                UiHelper.GLASS_MODAL_SPEC, UiHelper.GLASS_MODAL_RIM, 18));
        bar.setElevation(UiHelper.dp(this, 22));
        bar.setPadding(UiHelper.dp(this, 16), UiHelper.dp(this, 12), UiHelper.dp(this, 10), UiHelper.dp(this, 10));

        LinearLayout row = new LinearLayout(this);
        row.setOrientation(LinearLayout.HORIZONTAL);
        row.setGravity(Gravity.CENTER_VERTICAL);
        TextView tv = UiHelper.label(this, Lang.tr(this,
                "Deleted \"" + deleted.displayTitle() + "\"",
                "\"" + deleted.displayTitle() + "\" हटाया गया",
                "\"" + deleted.displayTitle() + "\" કાઢી નાખ્યું"), 13, UiHelper.TEXT, true);
        tv.setSingleLine(true);
        tv.setEllipsize(TextUtils.TruncateAt.END);
        row.addView(tv, new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f));

        Button undoBtn = UiHelper.pillButton(this, Lang.tr(this, "Undo", "वापस लाएँ", "પાછું લાવો"),
                UiHelper.ACCENT_LIGHT,
                UiHelper.rippleRect(UiHelper.ACCENT_SOFT, 0x443B82F6, 1, this, 12), 12, 12);
        undoBtn.setMinimumHeight(UiHelper.dp(this, 34));
        undoBtn.setOnClickListener(v -> {
            final VaultEntry restore = undoDeletedEntry;
            undoDeletedEntry = null;
            searchHandler.removeCallbacks(clearUndoTask);
            dismissUndoBar();
            if (restore == null || !VaultSession.isUnlocked(this)) return;
            AppExecutors.DISK.execute(() -> {
                try {
                    VaultSession.upsertEntry(this, restore);
                    runOnUiThread(() -> {
                        if (isFinishing() || isDestroyed()) return;
                        refreshVaultList(true);
                        UiHelper.toast(this, Lang.tr(this, "Restored!", "वापस आ गया!", "પાછું આવી ગયું!"));
                    });
                } catch (Exception ex) {
                    runOnUiThread(() -> UiHelper.toast(this, Lang.tr(this, "Could not restore", "वापस नहीं आया", "પાછું ન આવ્યું")));
                }
            });
        });
        row.addView(undoBtn, new LinearLayout.LayoutParams(ViewGroup.LayoutParams.WRAP_CONTENT, UiHelper.dp(this, 34)));
        bar.addView(row);

        View progress = new View(this);
        progress.setBackground(UiHelper.roundRect(UiHelper.ACCENT_LIGHT, 0, 0, this, 2));
        LinearLayout.LayoutParams plp = new LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, UiHelper.dp(this, 3));
        plp.topMargin = UiHelper.dp(this, 8);
        bar.addView(progress, plp);

        FrameLayout.LayoutParams flp = new FrameLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT,
                Gravity.BOTTOM | Gravity.CENTER_HORIZONTAL);
        flp.setMargins(UiHelper.dp(this, 16), 0, UiHelper.dp(this, 16), UiHelper.dp(this, 114));
        bar.setAlpha(0f);
        bar.setTranslationY(UiHelper.dp(this, 24));
        decor.addView(bar, flp);
        activeUndoBar = bar;
        bar.animate().alpha(1f).translationY(0f).setDuration(240).setInterpolator(AnimHelper.EASE_SILKY).start();
        progress.setPivotX(0f);
        if (AnimHelper.motionEnabled(this)) {
            progress.animate().scaleX(0f).setDuration(5000L)
                    .setInterpolator(new android.view.animation.LinearInterpolator()).start();
        }
        searchHandler.postDelayed(clearUndoTask, 5000L);
    }

    private void startImportCsv() {
        VaultApp.suppressNextBackgroundLock();
        try {
            Intent i = new Intent(Intent.ACTION_OPEN_DOCUMENT);
            i.addCategory(Intent.CATEGORY_OPENABLE);
            i.setType("*/*");
            startActivityForResult(i, REQ_IMPORT_CSV);
        } catch (Throwable t) {
            VaultApp.clearSuppressedLock();
            UiHelper.toast(this, Lang.tr(this, "No file manager available", "फ़ाइल मैनेजर नहीं मिला", "ફાઇલ મેનેજર મળ્યું નથી"));
        }
    }

    private void showCsvImportPreview(CsvImporter.ParseResult res) {
        if (isFinishing() || isDestroyed()) return;
        if (res.entries.isEmpty()) {
            UiHelper.toast(this, Lang.tr(this,
                    "No valid logins found in CSV",
                    "CSV में कोई सही लॉगिन नहीं मिला",
                    "CSV માં કોઈ સાચું લૉગિન મળ્યું નથી"));
            return;
        }
        LinearLayout card = UiHelper.glassModalCard(this, 28, 22);
        TextView ey = UiHelper.label(this, "CSV IMPORT · OFFLINE", 10, UiHelper.OK, true);
        ey.setLetterSpacing(0.12f);
        card.addView(ey);
        card.addView(UiHelper.label(this,
                Lang.tr(this, "Ready to Import", "इम्पोर्ट के लिए तैयार", "ઇમ્પોર્ટ માટે તૈયાર"),
                20, UiHelper.TEXT, true), UiHelper.lpMatchWrap(this, 4, 8));
        String detail = Lang.tr(this,
                res.entries.size() + " login(s) detected"
                        + (res.skippedRows > 0 ? " (" + res.skippedRows + " skipped)" : "")
                        + ". Duplicates are skipped automatically and all entries are encrypted locally with E2EE v" + VaultSession.getActiveFormatVersion() + ".",
                res.entries.size() + " लॉगिन मिले"
                        + (res.skippedRows > 0 ? " (" + res.skippedRows + " छोड़े गए)" : "")
                        + "। दोहराए लॉगिन छोड़ दिए जाएँगे और सभी स्थानीय रूप से E2EE v" + VaultSession.getActiveFormatVersion() + " से एन्क्रिप्ट होंगे।",
                res.entries.size() + " લૉગિન મળ્યા"
                        + (res.skippedRows > 0 ? " (" + res.skippedRows + " છોડી દીધા)" : "")
                        + ". ડુપ્લિકેટ આપમેળે છૂટી જશે અને બધા E2EE v" + VaultSession.getActiveFormatVersion() + " થી એન્ક્રિપ્ટ થશે.");
        card.addView(UiHelper.label(this, detail, 13, UiHelper.TEXT_SEC, false), UiHelper.lpMatchWrap(this, 0, 16));

        final AlertDialog[] ref = new AlertDialog[1];
        LinearLayout btns = new LinearLayout(this);
        btns.setOrientation(LinearLayout.HORIZONTAL);
        Button cancel = UiHelper.secondaryButton(this, Lang.tr(this, "Cancel", "रद्द करें", "રદ કરો"));
        cancel.setOnClickListener(v -> { if (ref[0] != null) ref[0].dismiss(); });
        Button imp = UiHelper.primaryButton(this, Lang.tr(this, "Import (" + res.entries.size() + ")",
                "इम्पोर्ट (" + res.entries.size() + ")", "ઇમ્પોર્ટ (" + res.entries.size() + ")"));
        imp.setOnClickListener(v -> {
            imp.setEnabled(false);
            imp.setText(Lang.tr(this, "Encrypting…", "एन्क्रिप्ट हो रहा…", "એન્ક્રિપ્ટ થઈ રહ્યું છે…"));
            AppExecutors.DISK.execute(() -> {
                try {
                    int added = VaultSession.mergeEntries(this, res.entries, false);
                    runOnUiThread(() -> {
                        if (isFinishing() || isDestroyed()) return;
                        if (ref[0] != null) ref[0].dismiss();
                        lastListAnimated = false;
                        refreshLiveStatus();
                        if (activeTab == TAB_GEN) switchTab(TAB_GEN, 0, false);
                        UiHelper.toast(this, Lang.tr(this,
                                "Imported " + added + " login(s)!",
                                added + " लॉगिन इम्पोर्ट हो गए!",
                                added + " લૉગિન ઇમ્પોર્ટ થયા!"));
                    });
                } catch (Exception ex) {
                    runOnUiThread(() -> {
                        if (isFinishing() || isDestroyed()) return;
                        imp.setEnabled(true);
                        imp.setText(Lang.tr(this, "Retry", "दोबारा प्रयास", "ફરી પ્રયાસ"));
                        UiHelper.toast(this, Lang.tr(this, "Import failed: ", "इम्पोर्ट विफल: ", "ઇમ્પોર્ટ નિષ્ફળ: ") + ex.getMessage());
                    });
                }
            });
        });
        LinearLayout.LayoutParams l1 = new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f);
        l1.setMarginEnd(UiHelper.dp(this, 8));
        btns.addView(cancel, l1);
        btns.addView(imp, new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1.3f));
        card.addView(btns);
        ref[0] = UiHelper.showGlassDialog(this, card, true);
    }

    // ==================== BACKUP / RESTORE (SAF) ====================
    private void startExportBackup() {
        VaultApp.suppressNextBackgroundLock();
        try {
            Intent i = new Intent(Intent.ACTION_CREATE_DOCUMENT);
            i.addCategory(Intent.CATEGORY_OPENABLE);
            i.setType("application/json");
            i.putExtra(Intent.EXTRA_TITLE, "vaultpass-backup.json");
            startActivityForResult(i, REQ_EXPORT_BACKUP);
        } catch (Throwable t) {
            VaultApp.clearSuppressedLock();
            UiHelper.toast(this, "No file manager available for export");
        }
    }

    private void startImportBackup() {
        VaultApp.suppressNextBackgroundLock();
        try {
            Intent i = new Intent(Intent.ACTION_OPEN_DOCUMENT);
            i.addCategory(Intent.CATEGORY_OPENABLE);
            i.setType("*/*");
            startActivityForResult(i, REQ_IMPORT_BACKUP);
        } catch (Throwable t) {
            VaultApp.clearSuppressedLock();
            UiHelper.toast(this, "No file manager available for restore");
        }
    }

    @Override
    protected void onActivityResult(int requestCode, int resultCode, Intent data) {
        super.onActivityResult(requestCode, resultCode, data);
        if (requestCode == REQ_PICK_GOOGLE_FIRST_RUN) {
            if (resultCode == RESULT_OK && data != null) {
                String acct = data.getStringExtra(android.accounts.AccountManager.KEY_ACCOUNT_NAME);
                if (acct != null && !acct.trim().isEmpty()) {
                    String email = acct.trim();
                    String prefix = email.contains("@")
                            ? email.substring(0, email.indexOf('@')).replace('.', ' ').replace('_', ' ')
                            : email;
                    ThemeTokens.saveProfile(this, prefix, email, ThemeTokens.getProfileColorIndex(this));
                    UiHelper.toast(this, Lang.tr(this,
                            "Signed in as " + email,
                            email + " चुना गया",
                            email + " પસંદ થયું"));
                    syncScreen(true);
                }
            }
            return;
        }
        if (resultCode != RESULT_OK || data == null || data.getData() == null) return;
        Uri uri = data.getData();

        if (requestCode == REQ_EXPORT_BACKUP) {
            try (OutputStream os = getContentResolver().openOutputStream(uri)) {
                if (os == null) throw new Exception("Cannot open file");
                String blob = CryptoStore.readEncryptedBlob(this);
                os.write(blob.getBytes(StandardCharsets.UTF_8));
                VaultSession.markBackupNow(this);
                UiHelper.toast(this, Lang.tr(this, "Backup exported", "बैकअप एक्सपोर्ट हो गया", "બેકઅપ એક્સપોર્ટ થયું"));
                if (activeTab == TAB_SETTINGS) switchTab(TAB_SETTINGS, 0, false);
            } catch (Exception e) {
                UiHelper.toast(this, Lang.tr(this, "Export failed: ", "एक्सपोर्ट विफल: ", "એક્સપોર્ટ નિષ્ફળ: ") + e.getMessage());
            }
        } else if (requestCode == REQ_IMPORT_CSV) {
            AppExecutors.DISK.execute(() -> {
                try (InputStream is = getContentResolver().openInputStream(uri);
                     ByteArrayOutputStream bos = new ByteArrayOutputStream()) {
                    if (is == null) throw new Exception("Cannot read CSV");
                    byte[] buf = new byte[4096];
                    int n, total = 0;
                    while ((n = is.read(buf)) >= 0) {
                        total += n;
                        if (total > CsvImporter.MAX_CSV_BYTES) throw new Exception("CSV too large (max 5 MB)");
                        bos.write(buf, 0, n);
                    }
                    CsvImporter.ParseResult res = CsvImporter.parse(bos.toString("UTF-8"));
                    runOnUiThread(() -> showCsvImportPreview(res));
                } catch (Exception e) {
                    runOnUiThread(() -> UiHelper.toast(this, e.getMessage() == null ? "Could not read CSV file" : e.getMessage()));
                }
            });
        } else if (requestCode == REQ_IMPORT_BACKUP) {
            try (InputStream is = getContentResolver().openInputStream(uri);
                 ByteArrayOutputStream bos = new ByteArrayOutputStream()) {
                if (is == null) throw new Exception("Cannot read file");
                byte[] buf = new byte[4096];
                int n, total = 0;
                while ((n = is.read(buf)) >= 0) {
                    total += n;
                    if (total > MAX_BACKUP_BYTES) throw new Exception("Backup file too large (max 10 MB)");
                    bos.write(buf, 0, n);
                }
                promptDecryptBackup(bos.toString("UTF-8"));
            } catch (Exception e) {
                UiHelper.toast(this, e.getMessage() == null ? "Could not read backup file" : e.getMessage());
            }
        }
    }

    @Override
    public void onRequestPermissionsResult(int requestCode, String[] permissions, int[] grantResults) {
        super.onRequestPermissionsResult(requestCode, permissions, grantResults);
        if (requestCode == REQ_POST_NOTIF) {
            boolean granted = grantResults != null && grantResults.length > 0
                    && grantResults[0] == android.content.pm.PackageManager.PERMISSION_GRANTED;
            UiHelper.toast(this, granted
                    ? Lang.tr(this, "Notifications enabled", "सूचनाएँ चालू हुईं", "સૂચનાઓ ચાલુ થઈ")
                    : Lang.tr(this, "Notification permission denied", "सूचना अनुमति नहीं दी गई", "સૂચના પરવાનગી નકારાઈ"));
            if (granted && !BiometricStore.isEnabled(this) && BiometricStore.isHardwareReady(this)) {
                NotificationHelper.postBiometricSetupNotification(this);
            }
        }
    }

    private void promptDecryptBackup(String rawJson) {
        if (CryptoStore.vaultExists(this) && !VaultSession.isUnlocked(this)) {
            UiHelper.toast(this, "Unlock your existing vault first to restore or merge");
            return;
        }
        LinearLayout card = UiHelper.glassModalCard(this, 28, 22);
        TextView ey = UiHelper.label(this, "RESTORE", 10, UiHelper.ACCENT_LIGHT, true);
        ey.setLetterSpacing(0.12f);
        card.addView(ey);
        card.addView(UiHelper.label(this, "Decrypt Backup", 19, UiHelper.TEXT, true), UiHelper.lpMatchWrap(this, 4, 6));
        card.addView(UiHelper.label(this, "Enter the master password used for this backup.", 12, UiHelper.TEXT_SEC, false),
                UiHelper.lpMatchWrap(this, 0, 14));
        EditText pw = UiHelper.input(this, "Backup password",
                InputType.TYPE_CLASS_TEXT | InputType.TYPE_TEXT_VARIATION_PASSWORD);
        card.addView(makePasswordGlassRow(pw), UiHelper.lpMatchWrap(this, 0, 16));

        final AlertDialog[] ref = new AlertDialog[1];
        LinearLayout btns = new LinearLayout(this);
        btns.setOrientation(LinearLayout.HORIZONTAL);
        Button cancel = UiHelper.secondaryButton(this, "Cancel");
        cancel.setOnClickListener(v -> { if (ref[0] != null) ref[0].dismiss(); });
        Button decBtn = UiHelper.primaryButton(this, "Decrypt");
        LinearLayout.LayoutParams lp1 = new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f);
        lp1.setMarginEnd(UiHelper.dp(this, 8));
        btns.addView(cancel, lp1);
        btns.addView(decBtn, new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f));
        card.addView(btns);
        AlertDialog dialog = UiHelper.showGlassDialog(this, card, true);
        ref[0] = dialog;

        decBtn.setOnClickListener(v -> {
            String raw = pw.getText().toString();
            if (raw.isEmpty()) {
                UiHelper.toast(this, Lang.tr(this, "Enter the backup master password", "बैकअप का मास्टर पासवर्ड लिखें", "બેકઅપનો માસ્ટર પાસવર્ડ લખો"));
                return;
            }
            decBtn.setEnabled(false);
            decBtn.setText(Lang.tr(this, "Decrypting…", "डिक्रिप्ट हो रहा…", "ડિક્રિપ્ટ થઈ રહ્યું છે…"));
            char[] chars = raw.toCharArray();
            AppExecutors.CPU.execute(() -> {
                try {
                    CryptoStore.UnlockedVault imported = CryptoStore.decryptBlob(rawJson, chars);
                    boolean replaceVault = !CryptoStore.vaultExists(this);
                    CryptoStore.UnlockedVault rekeyed = null;
                    if (replaceVault) {
                        byte[] s = CryptoStore.newSalt();
                        javax.crypto.SecretKey k = CryptoStore.deriveKey(chars, s, CryptoStore.DEFAULT_ITERATIONS);
                        CryptoStore.saveVault(this, k, s, CryptoStore.DEFAULT_ITERATIONS, imported.entries);
                        rekeyed = new CryptoStore.UnlockedVault(k, s, CryptoStore.DEFAULT_ITERATIONS, imported.entries);
                    }
                    final CryptoStore.UnlockedVault finalRekeyed = rekeyed;
                    runOnUiThread(() -> {
                        if (isFinishing() || isDestroyed()) return;
                        dialog.dismiss();
                        if (finalRekeyed != null) {
                            BiometricStore.disable(this);
                            LockMethodStore.clearAll(this);
                            VaultSession.setUnlocked(finalRekeyed);
                            activeTab = TAB_VAULT;
                            lastListAnimated = false;
                            UiHelper.toast(this, Lang.tr(this,
                                    "Restored " + finalRekeyed.entries.size() + " logins",
                                    finalRekeyed.entries.size() + " लॉगिन रिस्टोर हुए",
                                    finalRekeyed.entries.size() + " લૉગિન પાછા આવ્યા"));
                            syncScreen(false);
                        } else {
                            promptMergeOrReplace(imported.entries);
                        }
                    });
                } catch (Exception e) {
                    runOnUiThread(() -> {
                        if (isFinishing() || isDestroyed()) return;
                        decBtn.setEnabled(true);
                        decBtn.setText(Lang.tr(this, "Decrypt", "डिक्रिप्ट करें", "ડિક્રિપ્ટ કરો"));
                        UiHelper.toast(this, Lang.tr(this, "Wrong password or invalid backup", "गलत पासवर्ड या अमान्य बैकअप", "ખોટો પાસવર્ડ કે અમાન્ય બેકઅપ"));
                    });
                } finally {
                    Arrays.fill(chars, '\0');
                }
            });
        });
    }

    private void promptMergeOrReplace(List<VaultEntry> incoming) {
        LinearLayout card = UiHelper.glassModalCard(this, 28, 22);
        TextView ey = UiHelper.label(this, "IMPORT", 10, UiHelper.ACCENT_LIGHT, true);
        ey.setLetterSpacing(0.12f);
        card.addView(ey);
        card.addView(UiHelper.label(this, "Import " + incoming.size() + " login(s)", 19, UiHelper.TEXT, true),
                UiHelper.lpMatchWrap(this, 4, 6));
        card.addView(UiHelper.label(this, "Merge with existing logins, or replace everything?", 13, UiHelper.TEXT_SEC, false),
                UiHelper.lpMatchWrap(this, 0, 16));
        final AlertDialog[] ref = new AlertDialog[1];
        Button merge = UiHelper.primaryButton(this, "Merge");
        merge.setOnClickListener(v -> { if (ref[0] != null) ref[0].dismiss(); applyImport(incoming, false); });
        Button rep = UiHelper.dangerButton(this, "Replace All");
        rep.setOnClickListener(v -> { if (ref[0] != null) ref[0].dismiss(); applyImport(incoming, true); });
        Button cancel = UiHelper.secondaryButton(this, "Cancel");
        cancel.setOnClickListener(v -> { if (ref[0] != null) ref[0].dismiss(); });
        card.addView(merge, UiHelper.lpMatchWrap(this, 0, 8));
        card.addView(rep, UiHelper.lpMatchWrap(this, 0, 8));
        card.addView(cancel);
        ref[0] = UiHelper.showGlassDialog(this, card, true);
    }

    private void applyImport(List<VaultEntry> incoming, boolean replaceAll) {
        AppExecutors.CPU.execute(() -> {
            try {
                int count = VaultSession.mergeEntries(this, incoming, replaceAll);
                runOnUiThread(() -> {
                    if (isFinishing() || isDestroyed()) return;
                    activeTab = TAB_VAULT;
                    lastListAnimated = false;
                    UiHelper.toast(this, (replaceAll ? "Replaced with " : "Added ") + count + " login(s)");
                    switchTab(TAB_VAULT, -1, false);
                });
            } catch (Exception ex) {
                runOnUiThread(() -> {
                    if (isFinishing() || isDestroyed()) return;
                    UiHelper.toast(this, "Import error: " + ex.getMessage());
                });
            }
        });
    }

    // ==================== ZERO-TRUST SECURITY AUDIT (E2EE v4 + DEVICE SHIELD) ====================
    private void showSecurityAuditSheet() {
        int fv = VaultSession.getActiveFormatVersion();
        int iters = VaultSession.getActiveIterations();
        boolean aadOk = fv >= 4;
        boolean kdfStrong = iters >= CryptoStore.DEFAULT_ITERATIONS;
        boolean screenOff = VaultSession.isLockOnScreenOffEnabled(this);
        boolean secureFlag = VaultSession.isSecureFlagEnabled(this);
        boolean clipClear = VaultSession.isAutoClearClipboardEnabled(this);
        boolean bioOn = BiometricStore.isEnabled(this);
        boolean quickOn = !LockMethodStore.METHOD_NONE.equals(LockMethodStore.getMethod(this));
        int failedAttempts = BruteForceGuard.getLastRecordedFailures(this);
        SecurityShield.DeviceReport dev = SecurityShield.inspectDevice(this);
        cachedDeviceReport = dev;
        long lastBk = VaultSession.getLastBackupAt(this);

        LinearLayout card = UiHelper.glassModalCard(this, 28, 20);
        card.addView(UiHelper.sheetHandle(this));
        boolean clean = !dev.hasRisk() && aadOk && kdfStrong && screenOff && secureFlag && clipClear;
        card.addView(UiHelper.badge(this,
                dev.hasRisk()
                        ? Lang.tr(this, "RISK DETECTED · " + dev.riskCount + " · " + dev.score + "/100",
                                "जोखिम मिला · " + dev.riskCount + " · " + dev.score + "/100",
                                "જોખમ મળ્યું · " + dev.riskCount + " · " + dev.score + "/100")
                        : (clean ? "SHIELD " + dev.score + "/100 · E2EE v4" : "E2EE v" + fv + " · " + dev.score + "/100"),
                dev.hasRisk() ? UiHelper.DANGER : (clean ? UiHelper.OK : UiHelper.ACCENT_LIGHT),
                dev.hasRisk() ? UiHelper.DANGER_SOFT : (clean ? UiHelper.OK_SOFT : UiHelper.ACCENT_SOFT), 0));
        card.addView(UiHelper.label(this, Lang.tr(this, "Mobile Security Shield", "मोबाइल सुरक्षा शील्ड", "મોબાઇલ સુરક્ષા શીલ્ડ"), 19, UiHelper.TEXT, true), UiHelper.lpMatchWrap(this, 8, 4));
        card.addView(UiHelper.label(this,
                Lang.tr(this,
                        "Anti-root, anti-hook, hardware keystore & E2EE v4 status:",
                        "एंटी-रूट, एंटी-हुक, हार्डवेयर कीस्टोर और E2EE v4 स्थिति:",
                        "એન્ટિ-રૂટ, એન્ટિ-હૂક, હાર્ડવેર કીસ્ટોર અને E2EE v4 સ્થિતિ:"),
                12, UiHelper.TEXT_SEC, false), UiHelper.lpMatchWrap(this, 0, 12));

        ScrollView sv = new ScrollView(this);
        LinearLayout rows = UiHelper.groupedCard(this);
        String sOn = Lang.tr(this, "ON", "चालू", "ચાલુ");
        String sOff = Lang.tr(this, "OFF", "बंद", "બંધ");
        String sAct = Lang.tr(this, "ACTIVE", "सक्रिय", "સક્રિય");

        addAuditRow(rows, Lang.tr(this, "Cipher & Auth Tag", "एन्क्रिप्शन", "એન્ક્રિપ્શન"), "AES-256-GCM (128-bit tag)", sAct, true);
        rows.addView(UiHelper.insetDivider(this, 14));
        addAuditRow(rows, Lang.tr(this, "Envelope AAD Format", "हेडर AAD सुरक्षा", "હેડર AAD સુરક્ષા"),
                aadOk ? Lang.tr(this, "E2EE v4 authenticated + 256-bit salt", "v4 हेडर + 256-बिट साल्ट", "v4 હેડર + 256-બિટ સોલ્ટ")
                        : Lang.tr(this, "Auto-upgrades to v4 on next save", "अगले सेव पर v4 अपग्रेड", "આગલા સેવ પર v4 અપગ્રેડ"),
                aadOk ? Lang.tr(this, "PASS", "ठीक", "પાસ") : Lang.tr(this, "V" + fv, "V" + fv, "V" + fv), aadOk);
        rows.addView(UiHelper.insetDivider(this, 14));
        addAuditRow(rows, Lang.tr(this, "Key Derivation (KDF)", "कुंजी सुरक्षा (KDF)", "કી સુરક્ષા (KDF)"),
                "PBKDF2-HMAC-SHA256 · " + String.format(Locale.US, "%,d", iters),
                kdfStrong ? "600K" : Lang.tr(this, "UPGRADE", "अपग्रेड", "અપગ્રેડ"), kdfStrong);
        rows.addView(UiHelper.insetDivider(this, 14));
        String ksSub = "STRONGBOX".equals(dev.keystoreLevel)
                ? Lang.tr(this, "Keys sealed in dedicated StrongBox chip", "StrongBox हार्डवेयर चिप सक्रिय", "StrongBox હાર્ડવેર ચિપ ચાલુ")
                : ("TEE".equals(dev.keystoreLevel)
                        ? Lang.tr(this, "Keys sealed in TEE secure hardware", "TEE सुरक्षित हार्डवेयर सक्रिय", "TEE સુરક્ષિત હાર્ડવેર ચાલુ")
                        : ("SOFTWARE".equals(dev.keystoreLevel)
                                ? Lang.tr(this, "Software-only keystore on this phone", "सॉफ़्टवेयर कीस्टोर (कमज़ोर)", "સૉફ્ટવેર કીસ્ટોર")
                                : (dev.strongBoxSupported
                                        ? Lang.tr(this, "StrongBox ready (enable Fingerprint/PIN)", "StrongBox तैयार (फ़िंगरप्रिंट/पिन चालू करें)", "StrongBox તૈયાર (ફિંગરપ્રિન્ટ/પિન ચાલુ કરો)")
                                        : Lang.tr(this, "TEE AndroidKeyStore ready", "TEE कीस्टोर तैयार", "TEE કીસ્ટોર તૈયાર"))));
        String ksBadge = "UNKNOWN".equals(dev.keystoreLevel) ? (dev.strongBoxSupported ? "STRONGBOX" : "TEE") : dev.keystoreLevel;
        addAuditRow(rows, Lang.tr(this, "Hardware Keystore", "हार्डवेयर कीस्टोर", "હાર્ડવેર કીસ્ટોર"),
                ksSub, ksBadge, !"SOFTWARE".equals(dev.keystoreLevel));
        rows.addView(UiHelper.insetDivider(this, 14));
        addAuditRow(rows, Lang.tr(this, "APK Signature Check", "APK सिग्नेचर जाँच", "APK સિગ્નેચર તપાસ"),
                dev.signatureValid
                        ? Lang.tr(this, "Official release cert verified", "असली रिलीज़ सिग्नेचर ठीक", "ઓરિજિનલ સિગ્નેચર ચકાસાયું")
                        : Lang.tr(this, "Signature mismatch / tampered APK", "संशोधित APK का जोखिम", "ફેરફાર થયેલ APK નું જોખમ"),
                dev.signatureValid ? Lang.tr(this, "VERIFIED", "ठीक", "ચકાસાયું") : Lang.tr(this, "ALERT", "ख़तरा", "ચેતવણી"),
                dev.signatureValid ? UiHelper.OK : UiHelper.DANGER,
                dev.signatureValid ? UiHelper.OK_SOFT : UiHelper.DANGER_SOFT);
        rows.addView(UiHelper.insetDivider(this, 14));
        boolean rootClean = !dev.rooted;
        addAuditRow(rows, Lang.tr(this, "Root / Magisk / KSU", "रूट / मैजिस्क / KSU", "રૂટ / મેજિસ્ક / KSU"),
                rootClean
                        ? Lang.tr(this, "No su, Magisk, KernelSU, APatch or rw /system", "कोई su, Magisk, KSU या APatch नहीं", "કોઈ su, Magisk, KSU કે APatch નથી")
                        : Lang.tr(this, "Detected: " + dev.rootSignal, "मिला: " + dev.rootSignal, "મળ્યું: " + dev.rootSignal),
                rootClean ? Lang.tr(this, "CLEAN", "साफ़", "સ્વચ્છ") : Lang.tr(this, "ROOTED", "रूटेड", "રૂટેડ"),
                rootClean ? UiHelper.OK : UiHelper.DANGER,
                rootClean ? UiHelper.OK_SOFT : UiHelper.DANGER_SOFT);
        rows.addView(UiHelper.insetDivider(this, 14));
        boolean hookClean = !dev.hookingDetected && !dev.debuggerAttached && !dev.debuggableBuild;
        String hookSub = hookClean
                ? Lang.tr(this, "No Frida, Xposed, LSPosed, Zygisk or tracer", "कोई Frida, Xposed, LSPosed या डीबगर नहीं", "કોઈ Frida, Xposed, LSPosed કે ડિબગર નથી")
                : (dev.hookingDetected
                        ? Lang.tr(this, "Hook detected: " + dev.hookSignal, "हुक मिला: " + dev.hookSignal, "હૂક મળ્યું: " + dev.hookSignal)
                        : (dev.debuggerAttached
                                ? Lang.tr(this, "Debugger / TracerPid active", "डीबगर सक्रिय", "ડિબગર ચાલુ")
                                : Lang.tr(this, "Debuggable APK flag active", "डीबग APK फ्लैग चालू", "ડિબગ APK ચાલુ")));
        addAuditRow(rows, Lang.tr(this, "Anti-Hook & Debugger", "एंटी-हुक और डीबगर", "એન્ટિ-હૂક અને ડિબગર"),
                hookSub, hookClean ? Lang.tr(this, "CLEAN", "साफ़", "સ્વચ્છ") : Lang.tr(this, "BLOCKED", "ब्लॉक", "બ્લૉક"),
                hookClean ? UiHelper.OK : UiHelper.DANGER,
                hookClean ? UiHelper.OK_SOFT : UiHelper.DANGER_SOFT);
        rows.addView(UiHelper.insetDivider(this, 14));
        addAuditRow(rows, Lang.tr(this, "USB Debugging (ADB)", "USB डीबगिंग (ADB)", "USB ડિબગિંગ (ADB)"),
                dev.adbEnabled
                        ? Lang.tr(this, "ADB enabled — turn off for max safety", "अधिक सुरक्षा के लिए ADB बंद करें", "વધુ સુરક્ષા માટે ADB બંધ રાખો")
                        : Lang.tr(this, "Disabled", "बंद है", "બંધ છે"),
                dev.adbEnabled ? Lang.tr(this, "ADVISORY", "सलाह", "સલાહ") : sOff, !dev.adbEnabled);
        rows.addView(UiHelper.insetDivider(this, 14));
        // Opt-in Strict Root Lock switch (only editable while vault is unlocked!)
        final boolean auditUnlocked = VaultSession.isUnlocked(this);
        if (auditUnlocked) {
            Switch strictSw = new Switch(this);
            strictSw.setChecked(SecurityShield.isStrictRootLockEnabled(this));
            strictSw.setOnCheckedChangeListener((b, ch) -> {
                SecurityShield.setStrictRootLockEnabled(this, ch);
                cachedDeviceReport = SecurityShield.inspectDevice(this);
                refreshHomeAlertBanner();
                UiHelper.toast(this, ch
                        ? Lang.tr(this, "Strict Root Lock enabled", "सख़्त रूट लॉक चालू", "કડક રૂટ લૉક ચાલુ")
                        : Lang.tr(this, "Strict Root Lock disabled", "सख़्त रूट लॉक बंद", "કડક રૂટ લૉક બંધ"));
            });
            rows.addView(UiHelper.switchRow(this, R.drawable.ic_lock, UiHelper.DANGER, UiHelper.DANGER_SOFT,
                    Lang.tr(this, "Strict Root Lock", "सख़्त रूट लॉक", "કડક રૂટ લૉક"),
                    Lang.tr(this, "If rooted: require Master Password & instant lock", "रूट होने पर मास्टर पासवर्ड व तुरंत लॉक", "રૂટ હોય તો માસ્ટર પાસવર્ડ અને તરત લૉક"),
                    strictSw));
        } else {
            boolean strictOn = SecurityShield.isStrictRootLockEnabled(this);
            addAuditRow(rows, Lang.tr(this, "Strict Root Lock", "सख़्त रूट लॉक", "કડક રૂટ લૉક"),
                    Lang.tr(this, "Unlock vault to change this setting", "बदलने के लिए वॉल्ट अनलॉक करें", "બદલવા વૉલ્ટ અનલૉક કરો"),
                    strictOn ? sOn : sOff, strictOn);
        }
        rows.addView(UiHelper.insetDivider(this, 14));
        addAuditRow(rows, Lang.tr(this, "Overlay & Tapjacking", "ओवरले सुरक्षा", "ઓવરલે સુરક્ષા"),
                Lang.tr(this, "HIDE_OVERLAY_WINDOWS + FilterTouches", "नक़ली ओवरले व टच ब्लॉक", "નકલી ઓવરલે અને ટચ બ્લૉક"), sOn, true);
        rows.addView(UiHelper.insetDivider(this, 14));
        addAuditRow(rows, Lang.tr(this, "Brute-Force & Intrusion", "ब्रूट-फ़ोर्स सुरक्षा", "બ્રૂટ-ફોર્સ સુરક્ષા"),
                failedAttempts > 0
                        ? Lang.tr(this, failedAttempts + " failed unlock(s) recorded", failedAttempts + " गलत प्रयास दर्ज", failedAttempts + " ખોટા પ્રયાસો નોંધાયા")
                        : (quickOn ? Lang.tr(this, "5-try wipe + 15m Master backoff", "5 प्रयास पर वाइप + 15 मि. लॉक", "5 પ્રયાસે વાઇપ + 15 મિ. લૉક")
                                : Lang.tr(this, "15-min escalating cooldown", "15 मिनट तक बढ़ता लॉकआउट", "15 મિનિટ સુધી વધતું લૉકઆઉટ")),
                failedAttempts > 0 ? Lang.tr(this, "CHECK", "देखें", "જુઓ") : sAct, failedAttempts == 0);
        rows.addView(UiHelper.insetDivider(this, 14));
        addAuditRow(rows, Lang.tr(this, "Screen Capture Block", "स्क्रीनशॉट रोक", "સ્ક્રીનશૉટ રોક"),
                secureFlag ? Lang.tr(this, "FLAG_SECURE blocks screenshots", "स्क्रीनशॉट ब्लॉक है", "સ્ક્રીનશૉટ બ્લૉક છે") : Lang.tr(this, "Screenshots allowed", "स्क्रीनशॉट अनुमति चालू", "સ્ક્રીનશૉટ ચાલુ છે"),
                secureFlag ? sOn : sOff, secureFlag);
        rows.addView(UiHelper.insetDivider(this, 14));
        addAuditRow(rows, Lang.tr(this, "Lock & Clipboard Shred", "लॉक व क्लिपबोर्ड साफ़", "લૉક અને ક્લિપબોર્ડ સાફ"),
                (screenOff && clipClear)
                        ? Lang.tr(this, "Key + clipboard wiped on screen off", "स्क्रीन बंद पर की व क्लिपबोर्ड साफ़", "સ્ક્રીન બંધ પર કી અને ક્લિપબોર્ડ સાફ")
                        : Lang.tr(this, "Enable both in Privacy settings", "गोपनीयता सेटिंग्स में दोनों चालू करें", "ગોપનીયતા સેટિંગ્સમાં બંને ચાલુ કરો"),
                (screenOff && clipClear) ? sOn : Lang.tr(this, "PARTIAL", "आंशिक", "અધૂરું"), screenOff && clipClear);
        rows.addView(UiHelper.insetDivider(this, 14));
        addAuditRow(rows, Lang.tr(this, "Hardware Biometrics", "फ़िंगरप्रिंट सुरक्षा", "ફિંગરપ્રિન્ટ સુરક્ષા"),
                bioOn ? Lang.tr(this, "BIOMETRIC_STRONG + AAD + Unlocked", "Class-3 + AAD हार्डवेयर कुंजी", "Class-3 + AAD હાર્ડવેર કી")
                        : Lang.tr(this, "Master / Quick-Lock only", "केवल पासवर्ड / पिन", "ફક્ત પાસવર્ડ / પિન"),
                bioOn ? sOn : sOff, bioOn);
        rows.addView(UiHelper.insetDivider(this, 14));
        addAuditRow(rows, Lang.tr(this, "Encrypted Files & Transfer Block", "एन्क्रिप्टेड फ़ाइलें व ट्रांसफ़र रोक", "એન્ક્રિપ્ટેડ ફાઇલો અને ટ્રાન્સફર રોક"),
                lastBk > 0 ? Lang.tr(this, "Vault + profile encrypted · backup saved · zero cloud/ADB transfer", "वॉल्ट व प्रोफ़ाइल एन्क्रिप्टेड · कोई क्लाउड/ADB ट्रांसफ़र नहीं", "વૉલ્ટ અને પ્રોફાઇલ એન્ક્રિપ્ટેડ · ક્લાઉડ/ADB ટ્રાન્સફર બંધ")
                        : Lang.tr(this, "Vault + profile encrypted · zero cloud/ADB transfer", "वॉल्ट व प्रोफ़ाइल एन्क्रिप्टेड · कोई क्लाउड/ADB ट्रांसफ़र नहीं", "વૉલ્ટ અને પ્રોફાઇલ એન્ક્રિપ્ટેડ · ક્લાઉડ/ADB ટ્રાન્સફર બંધ"),
                Lang.tr(this, "SEALED", "सील", "સીલ્ડ"), true);
        sv.addView(rows);

        int maxH = Math.max(UiHelper.dp(this, 160), Math.min(UiHelper.dp(this, 360),
                getResources().getDisplayMetrics().heightPixels - UiHelper.dp(this, 340)));
        card.addView(sv, new LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, maxH));

        final AlertDialog[] ref = new AlertDialog[1];
        if (auditUnlocked && failedAttempts > 0) {
            Button clearLog = UiHelper.secondaryButton(this,
                    Lang.tr(this, "Dismiss Intrusion Alert", "अलर्ट साफ़ करें", "ચેતવણી સાફ કરો"));
            clearLog.setOnClickListener(v -> {
                BruteForceGuard.clearIntrusionAlert(this);
                refreshHomeAlertBanner();
                if (ref[0] != null) ref[0].dismiss();
                UiHelper.toast(this, Lang.tr(this, "Alert cleared", "अलर्ट साफ़ हुआ", "ચેતવણી સાફ થઈ"));
            });
            card.addView(clearLog, UiHelper.lpMatchWrap(this, 10, 0));
        }
        if (auditUnlocked && !kdfStrong) {
            Button upg = UiHelper.primaryButton(this,
                    Lang.tr(this, "Upgrade to 600K PBKDF2", "600K PBKDF2 पर अपग्रेड करें", "600K PBKDF2 પર અપગ્રેડ કરો"));
            upg.setOnClickListener(v -> {
                if (ref[0] != null) ref[0].dismiss();
                showChangePasswordDialog();
            });
            card.addView(upg, UiHelper.lpMatchWrap(this, 10, 0));
        }
        Button done = (auditUnlocked && !kdfStrong)
                ? UiHelper.secondaryButton(this, Lang.tr(this, "Done", "हो गया", "થઈ ગયું"))
                : UiHelper.primaryButton(this, Lang.tr(this, "Done", "हो गया", "થઈ ગયું"));
        done.setOnClickListener(v -> { if (ref[0] != null) ref[0].dismiss(); });
        card.addView(done, UiHelper.lpMatchWrap(this, 10, 0));
        ref[0] = UiHelper.showGlassSheet(this, card, true);
    }

    private void addAuditRow(LinearLayout host, String title, String subtitle, String pill, boolean ok) {
        addAuditRow(host, title, subtitle, pill,
                ok ? UiHelper.OK : UiHelper.WARN,
                ok ? UiHelper.OK_SOFT : UiHelper.WARN_SOFT);
    }

    private void addAuditRow(LinearLayout host, String title, String subtitle, String pill, int fg, int bg) {
        LinearLayout row = new LinearLayout(this);
        row.setOrientation(LinearLayout.HORIZONTAL);
        row.setGravity(Gravity.CENTER_VERTICAL);
        row.setPadding(UiHelper.dp(this, 14), UiHelper.dp(this, 10), UiHelper.dp(this, 12), UiHelper.dp(this, 10));
        LinearLayout col = new LinearLayout(this);
        col.setOrientation(LinearLayout.VERTICAL);
        col.addView(UiHelper.label(this, title, 13, UiHelper.TEXT, true));
        col.addView(UiHelper.label(this, subtitle, 12, UiHelper.TEXT_SEC, false));
        row.addView(col, new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f));
        row.addView(UiHelper.badge(this, pill, fg, bg, 0));
        host.addView(row);
    }

    public static void showShareE2eDialog(Activity activity, VaultEntry entry) {
        if (activity.isFinishing() || activity.isDestroyed() || entry == null) return;
        LinearLayout card = UiHelper.glassModalCard(activity, 28, 22);
        TextView ey = UiHelper.label(activity, "E2EE SHARE", 10, UiHelper.ACCENT_LIGHT, true);
        ey.setLetterSpacing(0.12f);
        card.addView(ey);
        card.addView(UiHelper.label(activity, "Share Encrypted (E2E)", 19, UiHelper.TEXT, true),
                UiHelper.lpMatchWrap(activity, 4, 6));
        card.addView(UiHelper.label(activity,
                Lang.tr(activity,
                        "Encrypts \"" + entry.displayTitle() + "\" with AES-256-GCM + AAD (600K PBKDF2).",
                        "\"" + entry.displayTitle() + "\" को AES-256-GCM + AAD (600K PBKDF2) से सुरक्षित करता है।",
                        "\"" + entry.displayTitle() + "\" ને AES-256-GCM + AAD (600K PBKDF2) થી સુરક્ષિત કરે છે."),
                12, UiHelper.TEXT_SEC, false), UiHelper.lpMatchWrap(activity, 0, 14));

        EditText passEt = UiHelper.input(activity, "One-time passphrase (8+)",
                InputType.TYPE_CLASS_TEXT | InputType.TYPE_TEXT_VARIATION_VISIBLE_PASSWORD);
        passEt.setTypeface(Typeface.MONOSPACE);
        Button genBtn = UiHelper.pillButton(activity, "Gen", UiHelper.ACCENT_LIGHT,
                UiHelper.rippleLiquidGlass(activity, UiHelper.ACCENT_SOFT, UiHelper.ACCENT_SOFT, 0x26FFFFFF, 0x5538BDF8, 12), 12, 12);
        genBtn.setLayoutParams(new LinearLayout.LayoutParams(ViewGroup.LayoutParams.WRAP_CONTENT, UiHelper.dp(activity, 36)));
        genBtn.setOnClickListener(v -> passEt.setText(PasswordGen.generate(14, true, true, true, false, true)));
        card.addView(UiHelper.glassInputRow(activity, passEt, 0, genBtn), UiHelper.lpMatchWrap(activity, 0, 16));

        final AlertDialog[] ref = new AlertDialog[1];
        LinearLayout btns = new LinearLayout(activity);
        btns.setOrientation(LinearLayout.HORIZONTAL);
        Button cancel = UiHelper.secondaryButton(activity, "Cancel");
        cancel.setOnClickListener(v -> { if (ref[0] != null) ref[0].dismiss(); });
        Button pos = UiHelper.primaryButton(activity, "Encrypt");
        LinearLayout.LayoutParams lp1 = new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f);
        lp1.setMarginEnd(UiHelper.dp(activity, 8));
        btns.addView(cancel, lp1);
        btns.addView(pos, new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f));
        card.addView(btns);
        AlertDialog dialog = UiHelper.showGlassDialog(activity, card, true);
        ref[0] = dialog;

        pos.setOnClickListener(v -> {
            String raw = passEt.getText().toString();
            if (raw.length() < 8) {
                UiHelper.toast(activity, Lang.tr(activity, "Use at least 8 characters", "कम से कम 8 अक्षर लिखें", "ઓછામાં ઓછા 8 અક્ષર લખો"));
                return;
            }
            pos.setEnabled(false);
            pos.setText(Lang.tr(activity, "Encrypting…", "एन्क्रिप्ट हो रहा…", "એન્ક્રિપ્ટ થઈ રહ્યું છે…"));
            char[] chars = raw.toCharArray();
            AppExecutors.CPU.execute(() -> {
                try {
                    String packet = CryptoStore.encryptSharePacket(entry, chars);
                    activity.runOnUiThread(() -> {
                        if (activity.isFinishing() || activity.isDestroyed()) return;
                        dialog.dismiss();
                        showShareResultDialog(activity, entry.title, packet);
                    });
                } catch (Exception ex) {
                    activity.runOnUiThread(() -> {
                        if (activity.isFinishing() || activity.isDestroyed()) return;
                        pos.setEnabled(true);
                        pos.setText(Lang.tr(activity, "Encrypt", "एन्क्रिप्ट करें", "એન્ક્રિપ્ટ કરો"));
                        UiHelper.toast(activity, Lang.tr(activity, "Encryption failed: ", "एन्क्रिप्शन विफल: ", "એન્ક્રિપ્શન નિષ્ફળ: ") + ex.getMessage());
                    });
                } finally {
                    Arrays.fill(chars, '\0');
                }
            });
        });
    }

    private static void showShareResultDialog(Activity activity, String title, String packet) {
        if (activity.isFinishing() || activity.isDestroyed()) return;
        LinearLayout card = UiHelper.glassModalCard(activity, 28, 22);
        TextView ey = UiHelper.label(activity, "PACKET READY", 10, UiHelper.OK, true);
        ey.setLetterSpacing(0.12f);
        card.addView(ey);
        card.addView(UiHelper.label(activity, title, 19, UiHelper.TEXT, true), UiHelper.lpMatchWrap(activity, 4, 6));
        card.addView(UiHelper.label(activity,
                "Send this encrypted code via any app, and share the passphrase separately.",
                12, UiHelper.TEXT_SEC, false), UiHelper.lpMatchWrap(activity, 0, 12));
        TextView preview = UiHelper.label(activity,
                packet.length() > 110 ? packet.substring(0, 110) + "…" : packet,
                12, UiHelper.ACCENT_LIGHT, false);
        preview.setTypeface(Typeface.MONOSPACE);
        preview.setBackground(UiHelper.liquidGlass(activity,
                UiHelper.GLASS_WELL_TOP, UiHelper.GLASS_WELL_BOT,
                UiHelper.isDark() ? 0x1EFFFFFF : 0xFFFFFFFF, UiHelper.STROKE, 16));
        preview.setPadding(UiHelper.dp(activity, 12), UiHelper.dp(activity, 12), UiHelper.dp(activity, 12), UiHelper.dp(activity, 12));
        card.addView(preview, UiHelper.lpMatchWrap(activity, 0, 16));

        final AlertDialog[] ref = new AlertDialog[1];
        Button share = UiHelper.primaryButton(activity, "Share Code");
        share.setOnClickListener(v -> {
            try {
                VaultApp.suppressNextBackgroundLock();
                Intent send = new Intent(Intent.ACTION_SEND);
                send.setType("text/plain");
                send.putExtra(Intent.EXTRA_TEXT, packet);
                activity.startActivity(Intent.createChooser(send, "Share Encrypted VaultPass Login"));
            } catch (Throwable t) {
                VaultApp.clearSuppressedLock();
                UiHelper.toast(activity, "Could not open share sheet");
            }
        });
        LinearLayout row2 = new LinearLayout(activity);
        row2.setOrientation(LinearLayout.HORIZONTAL);
        Button cp = UiHelper.secondaryButton(activity, "Copy Code");
        cp.setOnClickListener(v -> UiHelper.copyToClipboard(activity, "E2E packet", packet, false));
        Button done = UiHelper.secondaryButton(activity, "Done");
        done.setOnClickListener(v -> { if (ref[0] != null) ref[0].dismiss(); });
        LinearLayout.LayoutParams l1 = new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f);
        l1.setMarginEnd(UiHelper.dp(activity, 8));
        row2.addView(cp, l1);
        row2.addView(done, new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f));
        card.addView(share, UiHelper.lpMatchWrap(activity, 0, 8));
        card.addView(row2);
        ref[0] = UiHelper.showGlassDialog(activity, card, true);
    }

    private void showReceiveE2eDialog() {
        LinearLayout card = UiHelper.glassModalCard(this, 28, 22);
        TextView ey = UiHelper.label(this, "E2EE IMPORT", 10, UiHelper.OK, true);
        ey.setLetterSpacing(0.12f);
        card.addView(ey);
        card.addView(UiHelper.label(this, "Receive E2E Login", 19, UiHelper.TEXT, true),
                UiHelper.lpMatchWrap(this, 4, 6));
        card.addView(UiHelper.label(this, "Decrypts locally with AAD + AES-256-GCM verification.",
                12, UiHelper.TEXT_SEC, false), UiHelper.lpMatchWrap(this, 0, 14));

        EditText codeEt = UiHelper.input(this, "Paste VP-E2E:v1:… packet",
                InputType.TYPE_CLASS_TEXT | InputType.TYPE_TEXT_FLAG_MULTI_LINE);
        codeEt.setMinLines(3);
        codeEt.setMaxLines(5);
        codeEt.setGravity(Gravity.TOP | Gravity.START);
        codeEt.setTypeface(Typeface.MONOSPACE);
        codeEt.setPadding(UiHelper.dp(this, 14), UiHelper.dp(this, 12), UiHelper.dp(this, 14), UiHelper.dp(this, 12));
        card.addView(UiHelper.glassInputRow(this, codeEt, 0, null), UiHelper.lpMatchWrap(this, 0, 10));

        EditText passEt = UiHelper.input(this, "One-time passphrase",
                InputType.TYPE_CLASS_TEXT | InputType.TYPE_TEXT_VARIATION_PASSWORD);
        card.addView(makePasswordGlassRow(passEt), UiHelper.lpMatchWrap(this, 0, 16));

        final AlertDialog[] ref = new AlertDialog[1];
        LinearLayout btns = new LinearLayout(this);
        btns.setOrientation(LinearLayout.HORIZONTAL);
        Button cancel = UiHelper.secondaryButton(this, "Cancel");
        cancel.setOnClickListener(v -> { if (ref[0] != null) ref[0].dismiss(); });
        Button pos = UiHelper.primaryButton(this, "Decrypt & Save");
        LinearLayout.LayoutParams lp1 = new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f);
        lp1.setMarginEnd(UiHelper.dp(this, 8));
        btns.addView(cancel, lp1);
        btns.addView(pos, new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1.3f));
        card.addView(btns);
        AlertDialog dialog = UiHelper.showGlassDialog(this, card, true);
        ref[0] = dialog;

        pos.setOnClickListener(v -> {
            String pkt = codeEt.getText().toString().trim();
            String pass = passEt.getText().toString();
            if (pkt.isEmpty() || pass.isEmpty()) {
                UiHelper.toast(this, Lang.tr(this, "Enter packet and passphrase", "कोड और पासफ़्रेज़ लिखें", "કોડ અને પાસફ્રેઝ લખો"));
                return;
            }
            pos.setEnabled(false);
            pos.setText(Lang.tr(this, "Decrypting…", "डिक्रिप्ट हो रहा…", "ડિક્રિપ્ટ થઈ રહ્યું છે…"));
            char[] chars = pass.toCharArray();
            AppExecutors.CPU.execute(() -> {
                try {
                    VaultEntry entry = CryptoStore.decryptSharePacket(pkt, chars);
                    VaultSession.upsertEntry(this, entry);
                    runOnUiThread(() -> {
                        if (isFinishing() || isDestroyed()) return;
                        dialog.dismiss();
                        lastListAnimated = false;
                        refreshLiveStatus();
                        UiHelper.toast(this, Lang.tr(this,
                                "Saved \"" + entry.title + "\" to vault",
                                "\"" + entry.title + "\" वॉल्ट में सेव हो गया",
                                "\"" + entry.title + "\" વૉલ્ટમાં સેવ થયું"));
                    });
                } catch (Exception ex) {
                    runOnUiThread(() -> {
                        if (isFinishing() || isDestroyed()) return;
                        pos.setEnabled(true);
                        pos.setText(Lang.tr(this, "Decrypt & Save", "डिक्रिप्ट और सेव", "ડિક્રિપ્ટ અને સેવ"));
                        UiHelper.toast(this, Lang.tr(this,
                                "Wrong passphrase or tampered E2E code",
                                "गलत पासफ़्रेज़ या बदला हुआ E2E कोड",
                                "ખોટો પાસફ્રેઝ કે બદલાયેલો E2E કોડ"));
                    });
                } finally {
                    Arrays.fill(chars, '\0');
                }
            });
        });
    }
}
