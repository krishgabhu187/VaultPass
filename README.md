<p align="center">
  <img src="res/mipmap-xxxhdpi/ic_launcher.png" width="108" height="108" alt="VaultPass Logo" />
</p>

<h1 align="center">VaultPass</h1>

<p align="center">
  Native Android Password Manager & Autofill Service — Editorial Obsidian & Sapphire UI, End-to-End Encryption (E2EE v3), hardware-backed Fingerprint unlock, PIN/Pattern/Keyword quick-unlock, and Google/Chrome Autofill.
</p>

<p align="center">
  <a href="https://github.com/krishgabhu187/VaultPass/releases/latest"><strong>Download Latest APK (v2.4.0)</strong></a>
</p>

---

## Features

- **Native Android Autofill Provider**: Select **VaultPass** as your default Autofill service in Android Settings (works with apps, Google/Gmail/YouTube/Drive/GMS, and Chrome/Brave/Edge/Firefox/Opera/Samsung).
- **End-to-End Encryption (`E2EE v3`)**: Vault stored strictly on-device (`vault.enc`) with **PBKDF2-HMAC-SHA256** (310,000 iterations OWASP baseline) + **AES-256-GCM** with AAD header binding (`allowBackup="false"`, zero storage permissions — uses Storage Access Framework).
- **Multiple Unlock Methods**:
  - Master Password (root recovery credential with escalating brute-force cooldown)
  - Hardware-backed **Fingerprint / Biometric** unlock (`AndroidKeyStore` + `BiometricPrompt.CryptoObject`, `BIOMETRIC_STRONG`, invalidated on new enrollment)
  - **4-digit / 6-digit PIN**, **3×3 Pattern Lock**, or **Secret Keyword** (AES-wrapped vault key with persistent 5-attempt lockout)
- **Zero-Knowledge E2E Sharing**: Share individual logins encrypted client-side as `VP-E2E:v1:` packets (AES-256-GCM + AAD, 310K PBKDF2).
- **Password Generator & Health Audit**: Entropy meter, quick presets (`PIN 8`, `16`, `24`, `32`), cipher scramble reveal, shimmer sweep, weak/reused password detection, and modal Vault Health donut gauge.
- **Per-Entry Password History**: Automatically keeps the last 5 previous passwords (including Autofill updates).
- **Daily (24h) Update Scanner + Manual Check**: Checks `https://raw.githubusercontent.com/krishgabhu187/VaultPass/main/update.json` once every 24 hours automatically, plus a **Check for Updates** row in Settings (HTTPS-only, restricted to official GitHub release downloads, manual SHA-256 verification label, zero vault data transmitted).
- **Encrypted Backup & Restore**: Export/import `.json` backups via SAF with Merge or Replace options (10 MB safety cap).
- **Privacy Controls**: `FLAG_SECURE` screen-capture protection, 30-second auto-clear clipboard (Android 9+), Lock on Screen Off, and configurable auto-lock timeout.
- **Ultra-Motion UI**: Titanium & Sapphire dark aesthetic, ambient drifting particles, dual orbital shield rings, unlock shockwave pulse, sliding segmented pills, sparkle pin bursts, and smooth staggered reveals.

## Automatic In-App Updates

VaultPass automatically checks this HTTPS feed once every **24 hours** (or anytime via **Settings → Check for Updates**):

```text
https://raw.githubusercontent.com/krishgabhu187/VaultPass/main/update.json
```

When a newer `versionCode` is published, VaultPass shows an automatic update pop-up and notification linking to the GitHub Release APK.

## Android Setup (Set as Default Autofill)

1. Install `VaultPass.apk` from the [Releases](https://github.com/krishgabhu187/VaultPass/releases) page (Android 8.0 / API 26+).
2. Open VaultPass and create your Master Password.
3. Go to **Settings → Autofill → Default Autofill Service** and select **VaultPass**.
4. For **Google Chrome**: open Chrome → `⋮` → **Settings → Autofill services → Autofill using another service** → restart Chrome.

## Permissions

| Permission | Purpose |
| --- | --- |
| `USE_BIOMETRIC` | Hardware-backed fingerprint unlock |
| `POST_NOTIFICATIONS` | Update, security & backup reminder notifications (Android 13+) |
| `INTERNET` | Strictly for daily HTTPS `update.json` checks (`usesCleartextTraffic="false"`, zero vault data sent) |

## Building from Source

VaultPass compiles directly with the Android CLI toolchain (`aapt2`, `javac`, `d8`, `apksigner`, `keytool`, `zip`, `python3`) — no Gradle required:

```bash
export SDK_JAR=/path/to/android-34/android.jar
export KEYSTORE_PASS="your-keystore-password"
export KEY_PASS="your-key-password"
./build_apk.sh
```

> Keystores (`*.jks`, `*.keystore`) and `.keystore.env` are gitignored so private signing keys are never committed.

## Version History

- **v2.4.0 (`vc 44`)**: **Deep Mobile Anti-Root & Anti-Hack Shield + Encrypted Files At Rest**:
  - **Multi-Vector Root Detection (`SecurityShield`, `AndroidManifest`)**: Scans `su`/`busybox` paths, `PATH` env, `Magisk` / `KernelSU` / `APatch` / `SuperSU` packages (`<queries>`), `/proc/self/mounts` (`magisk`, `ksu`, `apatch`, `rw /system`), `test-keys`, `ro.debuggable=1`, and `ro.secure=0`.
  - **Deep Anti-Hook & Debugger Defense**: Scans `/proc/self/maps` (`Frida`, `Xposed`, `LSPosed`, `Zygisk`, `Riru`, `SandHook`, `Dobby`, `Pine`), `/proc/self/task` instrumentation threads, hooked stack frames, `TracerPid`, and ADB advisory status.
  - **Zero-Plaintext-At-Rest File Protection (`ThemeTokens`, `data_extraction_rules.xml`, `AndroidManifest`)**: Hardware-encrypts profile name, email, and avatar (`profile_avatar.enc`) using StrongBox/TEE `AndroidKeyStore` AES-256-GCM with seamless migration and deletion of legacy plaintext files; blocks all Android 12+ cloud backups & USB/device-to-device file transfers (`dataExtractionRules` + `fullBackupContent="false"` + `extractNativeLibs="false"`).
  - **Live Keystore Hardware Attestation & Active Bypass Blocking**: Reports actual `KeyInfo` level (`STRONGBOX` / `TEE` / `SOFTWARE`), automatically disables Biometric & Quick-Lock bypass on tampered/hooked/debugged sessions (enforcing Master Password), shows crimson threat pills right on Unlock & Home screens, and adds an opt-in **Strict Root Lock** switch inside the **Mobile Security Shield** sheet (forces Master Password + immediate background lock on rooted phones).
- **v2.2.0 (`vc 42`)**: **E2EE v4 Zero-Trust Security Hardening (12 Defense Layers)**:
  - **E2EE v4 (`CryptoStore`)**: Upgraded PBKDF2-HMAC-SHA256 from `310,000` → **`600,000` iterations** (OWASP 2023 baseline), **256-bit (32-byte) salt**, domain-separated `v4` AAD header binding (100% backward-compatible with `v1`–`v3` vaults & backups), and `SecretKey.destroy()` zeroization on lock.
  - **Hardware StrongBox / TEE + Strict Biometrics (`SecurityShield`, `BiometricStore`, `LockMethodStore`)**: Prefers dedicated StrongBox hardware chip (automatic TEE fallback), enforces `setUnlockedDeviceRequired(true)` and `BIOMETRIC_STRONG` Class-3 auth, binds GCM AAD to wrapped keys, and upgrades Quick-Lock (PIN/Pattern/Keyword) to **`600K` PBKDF2 + 32B salt + AAD**.
  - **Anti-Compromise & Window Hardening (`SecurityShield`, `UiHelper`, `VaultApp`, `AndroidManifest`)**: Blocks malicious screen-overlay apps (`HIDE_OVERLAY_WINDOWS` on Android 12+) & tapjacking (`setFilterTouchesWhenObscured`), detects root/Magisk/KSU, debuggers/`TracerPid`, Frida/Xposed/LSPosed hooks, and APK signature tampering, and immediately wipes clipboard alongside vault keys on screen off.
  - **15-Minute Exponential Brute-Force Backoff & Intrusion Log (`BruteForceGuard`)**: Escalates lockouts up to 15 minutes across clock jumps/reboots and records unauthorized failed unlock attempts inside the upgraded **12-layer Security Audit** sheet (with 1-tap `600K` upgrade button).
- **v2.1.0 (`vc 41`)**: **Search Icon Alignment Fix + Flagship Password Generator & Settings Redesign**:
  - **Fixed Search & Input Icon Protrusion (`UiHelper`, `MainActivity`)**: Root-caused and fixed a `LayerDrawable` + `InsetDrawable` padding override in `UiHelper.liquidGlass(...)` that collapsed view padding to `1dp` on creation or focus change — fixing the magnifying glass icon inside *"Search logins, emails…"* and keeping icons cleanly centered inside every rounded input capsule across Dark & Light modes.
  - **Password Generator Redesign**: Upgraded to a flagship recessed cipher card with live character composition chips (`Aa`, `09`, `!#`), animated strength meter with entropy bits & offline crack-time estimate, wide Sapphire **Copy Password** pill + spinning frosted **Regenerate** orb, sliding segmented presets (`PIN 8` / `16` / `24` / `32`), tactile `−`/`+` length stepper flanking the slider, and monogrammed icon-square character set toggles (`A`, `a`, `9`, `#`, `ø`).
  - **Settings Redesign**: Upgraded to an airy editorial header, unified Profile & Vault Health Hero Card (user avatar, `E2EE v3` & version pills, linear health bar, 3-column tabular stats), equal-height pill-badged 2×2 Quick Control Deck (`Autofill`, `App Lock`, `Fingerprint`, `Auto-lock`), and cleanly spaced minimal grouped cards (`Security & Privacy`, `Preferences`, `Backup & Updates`) with zero clutter.
- **v2.0.0 (`vc 40`)**: **9 Luxury Card Themes Collection (5 Photo-Matched + 4 Original Editions)**:
  - **5 Photo-Matched Card Designs (`CardVisualView`)**: **Cosmic Blue-Violet Silk** (silk wave folds, diagonal glass split & silver world-map foil), **Black & Gold Glitter** (matte jet-black, liquid gold ribbons & sparkling 24K gold glitter arc), **Noir Art-Deco Fan** (overlapping concentric slate-teal/silver fan scales front & back), **Amber Priority Metal** (geometric dark shards, gold numbers, vertical `PRIORITY` bar, amber mag-stripe & back barcode), and **Obsidian Magenta Aurora** (crimson/magenta/violet silk smoke waves & world-map foil).
  - **4 Original Signature Editions**: **Cyber Hex Carbon** (honeycomb CNC mesh + cyan/emerald glow), **Rose Gold Marble** (rosewood alloy with rose-gold marble veining), **Arctic Frosted Titanium** (brushed gunmetal-steel with prismatic refraction), and **Royal Emerald Guilloché** (emerald rosette guilloché + gold pinstripe).
  - Fixed `VaultEntry` `cardColorIndex` clamp to persist all 9 themes (`0–8`) cleanly across vault reloads; upgraded Wallet Carousel tiles, mini-thumbnails & textured swatches to match every single theme.
- **v1.9.0 (`vc 39`)**: **Photorealistic Machined-Metal Credit & Debit Card Redesign (A-to-Z Anatomy)**:
  - **Authentic ISO/IEC 7810 ID-1 Hardware Realism (`CardVisualView`)**: True `14dp` card corner radius with matching `ViewOutlineProvider` drop shadow, CNC double-chamfer titanium/steel rim, dense brushed-metal alloy texture + anodized micro-bead grain, and anisotropic diagonal metal glare band tracking finger tilt.
  - **Complete Front Anatomy**: Laser-etched perimeter pinstripe (Titanium & 24K Gold), Bank Name + `METAL`/`PLATINUM` tier mark, recessed 8-pad curved ISO-7816 EMV smart chip (Gold or Platinum), 4-arc EMVCo contactless symbol, dual-bevel physically embossed metallic foil card number + 4-digit BIN micro-print, stacked `VALID THRU ▸ MM/YY`, embossed cardholder name, and authentic network emblems (`VISA`, blended `Mastercard` red/orange lens, velocity-chevron `RuPay`, boxed `AMEX`, `DISCOVER`, dashed `NETWORK` slot).
  - **Complete Back Anatomy**: Top micro-print bar, edge-to-edge **glossy black Hi-Co magnetic stripe** with sliding metallic glare, tamper-evident hatched signature panel with italic cursive preview, crisp white **CVV / CID box** + last-4 reference, metallic rainbow **globe hologram foil seal**, 3-line `E2EE v3` fine-print block, and bottom brand mark.
  - **Upgraded Wallet Tiles & Perspective 3D Flip**: Depth-scaled `0.94` mid-flip rotation + matching brushed-metal thumbnails across Vault Home Carousel & rows.
- **v1.8.0 (`vc 38`)**: **BIG UPDATE — Card Wallet Carousel, Offline Chrome/CSV Importer, Live Clipboard Pill & Undo Delete**:
  - **Card Wallet Carousel (`CardVisualView.createWalletTile`, `MainActivity`)**: Horizontal swipeable metallic card deck on Vault Home displaying Bank Name, chip, `CREDIT`/`DEBIT`, brand mark, and **last 4 digits only** (never CVV), plus a trailing `+ Add Card` tile.
  - **Offline Chrome / Brave / Bitwarden CSV Importer (`CsvImporter`)**: RFC-4180 parser (quoted cells, BOM, 5 MB cap, auto header mapping) launched from **Security → Quick Tools**, showing an import preview count before merging locally with `E2EE v3`.
  - **Live 30s Clipboard Auto-Clear Pill (`UiHelper`)**: Floating Liquid Glass countdown bar with 1-tap **Clear** button whenever copying sensitive secrets (passwords, card numbers, CVV).
  - **5-Second Undo Delete Bar**: Accidental deletions from Vault Home quick actions can be restored in 1 tap (memory wiped automatically after 5s or on destroy).
  - **1-Tap Vault Sort Pill (`A–Z` | `Recent` | `Cards`)**, **Card Expiry Watchlist** (`<= 60` days / Expired) inside Security Dashboard, **interactive `CARDS` KPI**, **EXIF orientation fix** on Profile photos, and lightweight `VaultSession.getEntryCount()`.
- **v1.7.0 (`vc 37`)**: **Strict Card Validation (Luhn, Expiry, AMEX CVV), Dark Metallic Default & Status States**:
  - **Strict Validation (`VaultEntry`, `EditEntryActivity`)**: Enforces network-specific digit lengths (`AMEX` 15, `VISA` 13/16/19, `MASTERCARD` 16, `DISCOVER` 16/19), **hard Luhn checksum verification**, rejects **expired `MM/YY` dates**, and requires exact CVV length (**4 digits for AMEX**, **3 digits for all others**) with live green/amber/red indicators.
  - **Card Preview Polish (`CardVisualView`)**: Defaults new cards to **Titanium Carbon** dark metallic finish, shows `BANK NAME` placeholder when label is empty, and renders a dedicated rounded `NETWORK` logo slot before brand auto-detection.
  - **Inline Save States**: Added animated **Loading / Success / Failure** status banner inside the card form (with spinner, `E2EE v3` confirmation showing last 4 digits only, and clear error retry cue).
- **v1.6.1 (`vc 36`)**: **Luxury Procedural Card Textures & Holographic Touch-Tilt**:
  - **6 Bespoke Offscreen-Cached Textures (`CardVisualView`)**: **Titanium Carbon** (2×2 twill weave + CNC brushed grain), **Sapphire Wave** (guilloché banknote waves + micro-starlight), **Emerald Silk** (topographic contour ribbons + diagonal satin), **Crimson Diamond** (watch-bezel cross-lattice), **Amethyst Prism** (crystalline facets + orbital hairline arcs), and **Solar Brushed Gold** (sunray radial brushing + champagne flecks) — all layered with anodized micro-noise grain.
  - **Holographic Sheen & Touch-Tilt**: Soft iridescent prism ribbon + interactive touch-tilt (`rotationX`/`rotationY` tracking finger light, spring reset), double-bevel embossed edges, glossy back magnetic stripe + holographic silver foil seal, textured mini-card thumbnails on Vault Home, and textured finish swatches with live texture names.
- **v1.6.0 (`vc 35`)**: **Credit & Debit Cards (Interactive 3D Flip) + Streamlined Vault UI**:
  - **Credit & Debit Card Vault (`E2EE v3`)**: Tapping `+` now opens a sleek 2-option Liquid Glass sheet (**Add Login** / **Credit / Debit Card**) supporting Cardholder Name, auto-spaced Card Number (live `VISA` / `Mastercard` / `RuPay` / `AMEX` / `DISCOVER` detection + gentle Luhn notice), Expiry (`MM/YY`), masked CVV, Credit/Debit segmented toggle, optional card label, and 6 metallic finishes.
  - **Interactive 3D Visual Card (`CardVisualView`)**: Live front/back Y-axis flip animation with EMV chip, contactless NFC arcs, magnetic stripe, signature strip, live CVV box, auto-flip on CVV focus, diagonal glass sheen sweep, and miniature metallic card thumbnails on Vault Home & Pinned rows (cards are completely isolated from Autofill & password health penalties).
  - **Streamlined Logins & Vault Home**: Removed Category (`Login / App / Web / Other`) rail/badges, `2FA / TOTP` secret UI/live card/badges, and `Notes` UI — keeping **Website / Domain** clean and focused. Security Dashboard now tracks **CARDS** count alongside Strong / Weak / Reused.
- **v1.5.0 (`vc 34`)**: **Full-Codebase Forensic Audit, Security Hardening & Bug Fixes Across All 27 Java Files**:
  - **Security & Autofill Hardening**: Cleared browser `packageName` in `onSaveRequest` and `VaultSession.upsertFromAutofill` (prevents cross-site overwrites in Chrome), enforced mandatory 64-hex SHA-256 + non-empty check and GitHub host allowlist on in-app APK redirects, added `16 MB` vault read cap, `volatile` background-lock suppression flag, `SecureRandom`-seeded Autofill `PendingIntent` IDs, `AutofillParser` scoped webDomain binding & word-boundary OTP filter, and `UPDATE_PACKAGES_WITHOUT_USER_ACTION` permission.
  - **Crash, State & UI Fixes**: Removed foreground blur from `EntryDetailActivity` sticky bar (was blurring buttons on Android 12+), fixed double `buildUi()` & stale `pwShown`, fixed `PatternLockView` `ACTION_CANCEL` unlock attempt bug, fixed `UiHelper.ensureMinTouchTarget` on `GONE` views and `Math.floorMod` `Integer.MIN_VALUE` crash, fixed `AnimHelper.attachDragDismiss()`, fixed `UpdateManager` unchecked `dismiss()` crash + cancel/concurrent-download race + `ETag/304` conditional caching, and fixed `UpdateInstallReceiver` background prompt handling & startup APK cache cleanup.
  - **Light Mode, Accessibility & 100% Pure EN/HI/GU**: Theme-aware ripples & rims across cards/rows/dialogs, scrollable 7-swatch avatar picker & `Patterns.EMAIL_ADDRESS` check in Profile, `34dp+` touch targets on `Unlink`/`Change Gmail`, reduced-motion compliance across `AnimHelper`/`PinPadView`/`PatternLockView`, `App Picker` try/catch & package deduplication, and full EN/HI/GU localization across Auth, Lock Methods, Backup, E2E Share/Receive, Biometric errors, Update popups & Notification channels.
- **v1.4.0 (`vc 33`)**: **Search Bar & Metrics Spacing Fix, Richer Animations & Mandatory New-User Fingerprint Prompt**:
  - **Fixed Vault Home Search Bar & Global `glassInputRow`**: Balanced symmetric `52dp` capsule padding (auto-adjusting when clear button appears/disappears), vertically centered text with `includeFontPadding(false)`, focus icon scale+tint & elevation lift.
  - **Fixed `0 | 0 | 0` Metrics Deck Alignment**: Generous `64dp` equal-width centered cells with tabular numerals (`tnum`), crisp `36dp` vertical hairlines, subtle glass `ShimmerSweepView`, live `Vault Health` % readout, and `6dp` animated horizontal linear bar.
  - **Automatic Fingerprint Setup Prompt + Notification**: Every new user (or existing user who hasn't been asked yet) receives an automatic **Fingerprint Setup** notification (`ID_BIO_SETUP`) and animated glass setup sheet (launching `BiometricPrompt` directly, or guiding to Android Security Settings if no finger is enrolled yet).
  - **Upgraded Motion Polish**: Smooth animations across search focus/clear, metric count-ups, health bar glide, empty-vault `+` orb pulse, and Unlock Fingerprint button entrance/bounce.
- **v1.3.0 (`vc 32`)**: **100% Redesigned Vault Home, Direct 1-Tap `+`, Max 2 Score Rings & Profile Email Switcher**:
  - **All-New Vault Home (Command Deck)**: Replaced the old hero dashboard with a sleek editorial masthead (avatar + greeting + lock orb), elevated pill search bar, compact 1-row metric strip (`Logins | Pinned | Issues`) with a slim linear progress bar (no circle ring on Home), contextual Autofill/Backup alert banner shown only when needed, compact quick-copy pinned pills, and a unified grouped login deck with clean hairline dividers.
  - **Direct 1-Tap `+` Button**: Removed the 3-option Quick-Create menu from the `+` orb — tapping `+` now opens **New Login** directly in 1 tap.
  - **Score Ring Limit (Max 2)**: Kept the circular `ScoreRingView` gauge in only **2 places** across the entire app (**Security Dashboard** & **Vault Health sheet**).
  - **Easier Gmail Switch in Profile**: Added an inline **Change Gmail** button beside the email field in `ProfileActivity` (plus dynamic **Change Google Account** button label when an email is already set).
- **v1.2.0 (`vc 31`)**: **First-Run Google (Gmail) Account Step + 4/6/8+ Master Password Length Selector**:
  - **New First-Time Setup Flow**: Step 1 opens Android's native Google Account picker (`AccountManager`) to detect and attach your real phone Gmail ID locally (with offline fallback if no Google account exists on device; existing vaults are never blocked).
  - **Selectable Master Password Length (`4 Digits | 6 Digits | 8+ Chars`)**: Sliding segmented selector on Create Vault switches seamlessly between numeric PIN (`4` / `6` digits, rejecting easy sequences like `1234`/`0000` with an honest security warning) and full `8+` character Master Password, all encrypted with `E2EE v3` (`AES-256-GCM + 310K PBKDF2`).
- **v1.1.0 (`vc 30`)**: **Security Dashboard Tab, 100% Pure EN/HI/GU Localization, 3s Update Check & Android Gmail Picker**:
  - **Bottom Dock Upgraded (`[Vault | Security | Settings] +`)**: Replaced Generator in the dock with a flagship **Security Dashboard** (animated Score Ring + 100% confetti, Strong/Weak/Reused/2FA KPI grid, 1-tap Fix Queue, Quick Tools including **Password Generator**, Security Audit & Backup, plus Pinned Favorites quick copy). Generator remains cleanly accessible from both **Security → Quick Tools** and the **`+` Quick-Create sheet**.
  - **100% Pure EN / HI / GU**: Localized `VaultPass`, `Autofill`, `App Lock`, `Fingerprint`, `Auto-lock`, `Vault Health`, `Strength` labels, `Unlock` & `Create Vault` screens, `Quick Actions` (action-ID switched), `Security Audit`, `Auto-lock` & `Lock Method` dialogs, `Edit`/`Detail`/`Profile`/`AutofillAuth`, `BiometricStore`, `NotificationHelper`, `UpdateManager`, `UiHelper`, and `ScoreRingView`.
  - **Fast 3s Update Check**: Checks GitHub Contents API `3s` after opening/resuming VaultPass and polls every `60s` in foreground (avoids GitHub 60/hr API rate limit) with `no-cache` headers and `raw` fallback.
  - **Real Android Google Account Picker**: Added built-in `AccountManager.newChooseAccountIntent` picker in **Profile** to detect and fill your real phone Gmail ID locally (zero extra permissions; notes honestly that verified OAuth 2.0 `Credential Manager` sign-in needs Web Client ID + Gradle/AndroidX).
- **v1.0.0 (`vc 29`)**: **Official v1.0.0 Release — Streamlined Settings, Gujarati Language & Instant Update Checks**:
  - **Version Reset to `v1.0.0`**: Displayed version set to `1.0.0` across app, manifest, README, `update.json`, and GitHub Release (`versionCode` incremented to `29` so `v6.3.0`/`v6.3.1` users can upgrade smoothly in-place without uninstalling!).
  - **Instant Update Checks Fix**: Fixed stale 5-minute `raw.githubusercontent.com` CDN caching in `UpdateManager` — now queries GitHub Contents API (`max-age=60`, instant push invalidation) first with `no-cache` headers and timestamp-busted `raw` fallback.
  - **Streamlined Settings**: Removed the **Notifications** row, **Receive E2E Login** row, **Google & Chrome Guide** row (plus unused guide dialog), and the bottom **GitHub** link below **Lock Vault Now**.
  - **Gujarati (`ગુજરાતી`) Language Support**: Added full Gujarati localization alongside English & Hindi (`Lang.java`, `res/values-gu/strings.xml`, Language Picker, Bottom Dock, Vault Home, Generator, Settings, Health, Onboarding, Create Vault, Detail, Edit, Profile, and Update dialogs).
- **v6.3.1 (`vc 28`)**: **Redesigned Category Segmented Rail (`All | Login | App | Web | Other`)**:
  - Replaced cluttered double-bordered chips with a sleek unified capsule segmented rail featuring a smoothly sliding Sapphire active pill (`translationX` + dynamic `width` spring glide, reduced-motion safe) in both **Vault Home** and **Add/Edit Entry**.
  - Added full bilingual labels (`सभी / लॉगिन / ऐप / वेब / अन्य`), subtle inline item counts, automatic horizontal scroll-to-active on narrow screens/200% font scale, dynamic section header titles (`Web Logins`, `App Logins`, etc.), and crisp Dark/Light contrast with zero clipping.
  - Fixed empty-state reset button & Pinned carousel filtering when a specific category is selected, plus state persistence for `catFilter` across theme/language recreation.
- **v6.3.0 (`vc 27`)**: **Built-in In-App Updater** (`PackageInstaller` — zero browser, zero Google Play!):
  - Downloads release APK directly inside VaultPass with live animated progress bar & MB counter (`AppExecutors.NET`, HTTPS-only redirects across GitHub Releases → `objects.githubusercontent.com`, 25 MB safety cap).
  - Automatic live **SHA-256 verification** before install (deletes & blocks tampered downloads).
  - Installs right inside VaultPass via native `PackageInstaller.Session` + `UpdateInstallReceiver` (`REQUEST_INSTALL_PACKAGES`, automatic 1-time permission guide).
- **v6.2.0 (`vc 26`)**: Full-Codebase Forensic Audit & Completion Polish (`4.1`–`4.14`):
  - **Inter v21 Everywhere**: Fixed 6 remaining raw `Typeface.DEFAULT`/`sans-serif` usages (bottom nav labels, settings pills, `ScoreRingView`, `CountdownRingView`, `PinPadView`, `ProfileDialog`).
  - **Light Mode Audit Fixes**: Fixed dark tracks inside `StrengthBarView`/`ScoreRingView`/`CountdownRingView`, `PatternLockView` unselected dots, password history well, share preview well, Settings stats separators & Auto-lock tile icon bg, and removed redundant `bg_screen_gradient` calls in Create/Unlock.
  - **4.1 / 4.2 / 4.3 / 4.6 / 4.10 / 4.11 Upgrades**: Saved `activeTab` & `splashShownOnce` across Theme/Language `recreate()` (no unexpected Splash replay or jump off Settings), Onboarding smooth snap-to-nearest-slide, Create Vault live rules checklist + no-recovery warning + consent checkbox, widened `88dp` swipe-down drag-dismiss zone on bottom sheets, Health sheet upgraded to draggable bottom sheet with animated Weak/Reused count-up, confetti at `100%`, and up to 3 inline **Fix / ठीक करें** rows, Security Audit upgraded to draggable bottom sheet, and live **Notifications On/Off** status in Settings.
- **v6.1.0 (`vc 25`)**: Bundled **Inter v21** Typography + Full Standalone **Profile Screen (`ProfileActivity`)**:
  - **Bundled Inter Font (`SIL OFL`)**: Official `inter_regular.ttf`, `inter_medium.ttf`, `inter_bold.ttf` bundled directly in `res/font/` + `res/font/inter.xml` family wired globally via `styles.xml` and `UiHelper.getFont()` (passwords & TOTP remain crisp monospace).
  - **Full 4.12 Profile (`ProfileActivity`)**: Circular local **photo picker** (`ACTION_OPEN_DOCUMENT` `image/*`, zero storage permission, scaled to 256px private PNG), **Remove Photo**, 7 animated avatar color swatches with sparkle bursts, Display Name & Email with inline validation, live vault summary strip, 1-tap Release SHA-1 copy for optional Google Sign-In setup, and safe Sign Out (never deletes vault data). Home Profile Orb displays your real saved photo automatically.
- **v6.0.0 (`vc 24`)**: Ultra-Animated Dual-Theme & Full Screen Suite Redesign (zero encryption/vault/backup format changes!):
  - **Dual Theme & Localization**: Complete Dark (`#05070D` / `#111827` / `#3B82F6`), Light (`#F2F2F7` / `#FFFFFF` / `#1D4ED8`), and Follow System themes + dynamic **System / English / हिंदी** language switcher (`Lang.java` + `res/values-hi/strings.xml`) + **Reduce Motion** toggle.
  - **New Screens (`4.1`–`4.12`)**: Animated `<580ms` **Splash** boot, 3-slide parallax **Onboarding** with expanding pill dots & Skip/Restore, dedicated **Entry Detail (`EntryDetailActivity`)** with live **TOTP** countdown ring (5s warning pulse), password reveal crossfade, website/linked app launchers, notes, 5-password history & sticky Share/Edit/Delete bar, full **Add/Edit** form (Category chips, inline validation, shimmer skeleton App Picker + real logos, live TOTP preview, Save morph), **Local Profile** sheet (`ProfileDialog`, offline by default + honest Google Sign-In requirements), Health **"Fix / ठीक करें"** one-tap jump, and Notifications status link.
  - **Ultra-Motion Engine (`AnimHelper`)**: Theme-aware `LiquidAuroraView` & `AmbientParticlesView`, `RadarPulseView` sonar waves, `ConfettiBurstView` at 100% Vault Score, `SkeletonShimmerView`, `animateRowCollapse` on delete, `revealCrossfade`, `400ms` cipher scramble reel, collapsible Vault header on scroll, shared-element row → detail transition, swipe-down `attachDragDismiss` bottom sheets, and API 31+ `RenderEffect` 24dp glass blur (solid fallback on API 26–30).
  - **QA Fix**: Removed 8 leftover hardcoded dark fills inside `MainActivity` found during Light Mode audit; 32/32 JVM QA tests passed (1,000 entries Hindi/emoji/filter in `84ms`, RFC 6238 `287082`, phishing/PSL spoofs, generator bounds).
- **v5.0.0 (`vc 23`)**: Comprehensive Security, Data-Loss & Accessibility Hardening Release (from `VaultPass-problems.md` audit):
  - **Autofill & Phishing Defense**: Exact registrable-label domain matching (no prefix/package-substring leaks), compact Public Suffix List (ccTLDs + multi-tenant hosts like `github.io`/`vercel.app`/`netlify.app`/`firebaseapp.com`), exact `BROWSER_PACKAGES` allowlist, strict `m.`/`www.` stripping (`m.co` preserved), deferred phone/account heuristics, and `>= 95` high-confidence auto-fill gate.
  - **Vault Integrity & Crypto Hardening**: Atomic `AtomicFile` saves preserving previous valid backup (`vault.enc.bak`), blocked locked-vault overwrite during backup restore, `mergeEntries` updates newer `updatedAt` conflicts, hardware-backed `AndroidKeyStore` sealing for quick-lock blobs and 5-min pending autofill saves, monotonic `elapsedRealtime` + `BOOT_COUNT` brute-force cooldown, `BruteForceGuard` + split auth/save error handling in Change Master Password, weak/common master password, PIN & 6+ char keyword rejection, stricter entropy scoring (`PasswordGen.isCommonOrWeak`), and private lock-screen notification text.
  - **Updates**: Switched auto-check from 3 min to **daily (24h)** with a **Check for Updates** button in Settings, restricted `apkUrl` strictly to official GitHub releases, made update dialogs always dismissible, and labeled checksum for manual verification.
  - **Performance, UI & Accessibility**: Shared bounded `AppExecutors` (`CPU`/`DISK`/`NET`), 180ms search debounce, reduced-motion gating (`ValueAnimator.areAnimatorsEnabled()`) on all infinite animators, Android 8 clipboard auto-clear fallback, `MultiTouchDelegate` (`>= 48dp` hitboxes), TalkBack `contentDescription` on icon buttons, centralized `UiHelper.GLASS_*` tokens, `>= 12sp` readable labels, and `strings.xml` extraction. Signature wallpaper kept unchanged.
- **v4.2.0 (`vc 22`)**: Fixed ALL 9 screenshot-reported UI bugs + **100% Liquid Glass Modal Conversion** — zero flat gray Android dialogs left anywhere (Choose App with **real installed app icons**, Quick Actions sheet, Change Master Password, Google & Chrome Guide with numbered steps, Receive/Share E2E, Decrypt Backup, Merge/Replace, App Lock, Auto-lock, Keyword Setup, Delete/Discard confirms, Password History). Fixed `Search` icon overlap & `EditText` focus padding reset, auto-hid bottom dock when keyboard is open so search results are always visible, replaced `ic_apps` with proper `ic_user` person icon on Copy Username orbs, defaulted Generator length to `16` (highlighting active preset immediately), brightened iOS green toggle tracks, hid scrollbars, and increased dock bottom clearance on Generator & Settings.
- **v4.1.0 (`vc 21`)**: Complete **100% Home Screen Redesign** (keeping the signature wallpaper unchanged!) — signature iPhone 18 Pro Max / iOS 26 decoupled bottom bar (`[Vault | Generator | Settings]` floating Liquid Glass dock + detached circular **`+`** orb opening a Quick-Create sheet), Spotlight Liquid Glass Hero Bento Dashboard with live Donut Gauge & interactive `ALL | WEAK | REUSED` filter pills, 2-column Smart Action tiles (`Autofill`/`Biometric`/`Pinned` | `Backup`), Pinned Favorites horizontal carousel, dual circular Username/Password copy orbs on every card, and sculpted empty-vault hero card.
- **v4.0.0 (`vc 20`)**: Flagship **Liquid Glass** redesign inspired by iPhone 18 Pro Max — multi-layer smoked translucent glass cards with specular top bevel rims, drifting chromatic caustic aurora canvas (`LiquidAuroraView`), floating glass capsule bottom dock overlaid over scrolling cards, circular frosted glass PIN pad orbs, Liquid Glass modal sheets, and streamlined zero-bloat Settings (removed manual `System & Updates` / `Notifications` / `Alert Preferences` rows; notifications request permission once and run automatically). Zero data loss.
- **v3.2.2 (`vc 19`)**: Complete screen-by-screen UI, button & text audit fixes — added Confirm Password & Quick Add eye toggles, Pattern `Redraw` button, visible Weak/Reused filter banner with `Clear`, hidden redundant empty-vault FAB, fixed Generator `bits` unit label, added `Unlink` app button + inline password eye + async App Picker in Edit Login, dynamic `E2EE v<n>` subtitle, live backup `Due`/`Safe` freshness status, dimmed `Alert Preferences` when Notifications are muted, and removed leftover dead update-feed code.
- **v3.2.1 (`vc 18`)**: Full second-pass forensic audit & hardening — fixed Google lookalike domain spoofing (`google.phish` / `google.xyz`), generic 3-char token autofill leaks (`com`/`app`/`web`), Autofill password-into-username fallback leak, duplicate stacked update pop-ups, `PinPadView`/`PatternLockView`/dialog double-submit races, backward clock-jump lockouts, missing SAF picker crash guards, biometric destroyed-activity callback guards, `AutofillParser` search/CC/placeholder/aria-label handling, and `StrengthBarView` gradient caching.
- **v3.2.0 (`vc 17`)**: Google & Chrome Autofill upgrade — `<compatibility-package>` support for Chrome/Brave/Edge/Firefox/Opera/Samsung/DuckDuckGo, Google 2-step Sign-in (`identifierId`) parsing, smart Google ecosystem matching (`Google`/`Gmail`/`YouTube`/`Drive`/`GMS`), token matching, browser SPA save flag, and browser-package leak fix.
- **v3.1.0 (`vc 16`)**: Editorial Obsidian polish — OLED carbon depth, crisp white-alpha specular borders, live identity avatar preview in Edit Login, hardware-key Generator display with inline strength badge, refined Sapphire floating pill dock & `SAVED LOGINS` hierarchy.
- **v3.0.0 (`vc 15`)**: Aurora Obsidian & Electric Ice whole-app redesign — floating glass pill bottom dock with Cyan-Sapphire sliding capsule, individual frosted glass login cards, gradient glowing buttons/FAB/strength bar, ambient nebula canvas, recessed cyan-focus inputs, and `E2EE v3` pill headers.
- **v2.6.0 (`vc 14`)**: Automatic 3-minute GitHub update scanning (removed from Settings UI), ultra-minimal 3-field login form (`App / Name`, `Username`, `Password`), removed folder chips/2FA/Website domain/Notes UI clutter.
- **v2.5.0 (`vc 13`)**: True End-to-End Encryption `E2EE v3` (AES-256-GCM + AAD, OWASP 310K PBKDF2), `VP-E2E:v1` encrypted login sharing, escalating Master Password brute-force cooldown, Lock-on-Screen-Off, live Security Audit sheet, update `sha256` support.
- **v2.4.0 (`vc 12`)**: Flagship Settings Control Deck (zero-duplicate 2×2 quick-control grid, Titanium glass Hero card with live Vault Health bar & backup age, 1-tap official GitHub auto-update feed, direct repo link).
- **v2.3.0 (`vc 11`)**: Brand-new 3D dual-facet Sapphire logo, executive Settings redesign with live hero stats (`Logins | 2FA | Health`) and quick-control deck.
- **v2.2.1 (`vc 10`)**: Full codebase audit & hardening (Autofill hidden/OTP guards, `PBEKeySpec` zeroing, `PatternLockView`/`PinPadView` timer races, 10 MB backup cap, `Locale.ROOT` safety).
- **v2.2.0 (`vc 9`)**: Ultra-Motion animation engine (ambient particles, orbital shield rings, unlock shockwave, shimmer sweeps, sliding pills, continuous 2FA ring).
- **v2.1.0 (`vc 8`)**: Encrypted PIN, 3×3 Pattern & Keyword quick-unlock.
- **v2.0.0 (`vc 7`)**: Titanium & Sapphire UI redesign.
