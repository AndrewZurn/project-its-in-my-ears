# Audio Output — Pixel Hearing Aid Audio Shortcut

An accessible, local-only Android application for Google Pixel phones (`minSdk = 31`, `targetSdk = 35`) that helps hearing-aid users move **media playback** (music, video, podcasts, browser audio) between connected hearing aids and the phone's built-in speaker with minimal taps.

---

## Honest v1 Scope & Platform Guarantees

Android does not grant third-party apps permission to silently transfer another application's active media session (`MediaRouter2Manager`, `MEDIA_CONTENT_CONTROL`, and `MEDIA_ROUTING_CONTROL` are restricted to system apps or `COMPANION_DEVICE_WATCH`). Accordingly, v1 implements **Tiered Assisted Switching** verified in [docs/feasibility.md](docs/feasibility.md):

1. **Pre-flight Call Guard:** Reads `AudioManager.mode` and blocks switching during active cellular/VoIP calls (`MODE_IN_CALL`, `MODE_IN_COMMUNICATION`, `MODE_RINGTONE`, etc.), instructing the user to use the Phone call screen's Speaker button. **Phone-call routing is out of scope for v1.**
2. **Tier 1 (`SYSTEM_OUTPUT_SWITCHER`, API 34+):** Calls `MediaRouter2.showSystemOutputSwitcher()` from a visibly foregrounded `Activity` (`MainActivity` or `ShortcutEntryActivity`).
3. **Tier 2 (`VOLUME_PANEL`, API 31+ fallback / API 31–33 primary):** Calls `AudioManager.adjustStreamVolume(STREAM_MUSIC, ADJUST_SAME, FLAG_SHOW_UI)` to display Pixel's volume/output overlay without altering volume.
4. **Tier 3 (`SYSTEM_SETTINGS`, fallback):** Launches the first `PackageManager.resolveActivity()`-verified public Settings Intent (`ACTION_SOUND_SETTINGS` -> `ACTION_BLUETOOTH_SETTINGS` -> `ACTION_ACCESSIBILITY_SETTINGS`).
5. **Tier 4 (`MANUAL_INSTRUCTIONS_ONLY`):** Shows clear step-by-step instructions if no system UI surface can be opened.

### Key UX & Safety Invariants
- **Truthful status:** `SwitchResult.Switched` is **never** returned unless a route change is genuinely verified. Assisted paths return `SwitchResult.NeedsUserAction` with `"Opened audio controls"` semantics and clear next-step guidance (`"Select This phone"` or `"Select your hearing aids"`).
- **Never disconnects Bluetooth:** Hearing aids stay paired and connected at all times so call readiness is preserved.
- **No hidden APIs or intrusive privileges:** No `@hide` Settings constants, no deprecated `Settings.Panel.ACTION_VOLUME`, no root/ADB grants, no `NotificationListenerService`, and no `AccessibilityService` automation.

---

## Architecture Overview

Package root: `dev.itsinmyears.audioshortcut` (`applicationId = "dev.itsinmyears.audioshortcut"`)

```text
app/src/main/java/dev/itsinmyears/audioshortcut/
├── AppContainer.kt                   # Dependency wiring for audio & shortcut controllers
├── AudioShortcutApp.kt               # Application host implementing domain.AppHost
├── MainActivity.kt                   # Main Compose Activity (controls, pinning, Help, Diagnostics)
├── domain/
│   └── AudioOutputController.kt      # Frozen contracts: AppHost, AudioOutputController,
│                                     #   ShortcutPinningController, SwitchResult,
│                                     #   AudioEnvironmentState, DiagnosticReport, enums
├── audio/
│   ├── AudioRouteCapabilityProbe.kt  # SDK tier detection, Settings resolution, DiagnosticReport
│   ├── HearingDeviceStatus.kt        # AudioManager + AudioDeviceCallback observer (ASHA / LE Audio)
│   ├── OutputControlLauncher.kt      # Tier 1/2/3 system UI launchers with safe guards
│   └── AudioRouteCoordinator.kt      # Implements AudioOutputController with call/device guards
├── shortcut/
│   ├── ShortcutIntents.kt            # Explicit intents & action constants for shortcuts/widgets
│   ├── ShortcutEntryActivity.kt      # Foreground Activity launched by shortcuts & 1x1 widgets
│   ├── HomeShortcutManager.kt        # ShortcutManagerCompat pinning controller
│   └── AudioShortcutWidgets.kt       # 1x1 AppWidgetProvider fallbacks (Speaker & Hearing Aids)
└── ui/
    ├── theme/AccessibleTheme.kt      # High-contrast light/dark Material 3 theme (sp-scaled)
    ├── AccessibleActionScreen.kt     # >= 72dp main targets, >= 56dp buttons, TalkBack labels
    ├── HelpScreen.kt                 # Parent-friendly instructions & Wave 4 screenshot slots
    └── DiagnosticsSheet.kt           # Local-only Device Diagnostics view + Copy Diagnostics

app/src/test/java/dev/itsinmyears/audioshortcut/
├── AudioShortcutAppTest.kt           # Application wiring, foreground Activity tracking & host tests
├── domain/DomainContractSmokeTest.kt # Frozen contract smoke tests
├── audio/                            # Unit tests for probe, device status, coordinator
├── shortcut/                         # Unit/Robolectric tests for intents, pinning, entry activity
└── ui/                               # Robolectric Compose accessibility & state tests

app/src/androidTest/java/dev/itsinmyears/audioshortcut/
└── AppInstrumentedTest.kt            # On-device/emulator Compose & shortcut launch tests
```

### Documentation
- [docs/feasibility.md](docs/feasibility.md) — Platform research, 10-row feasibility matrix, and Android SDK documentation links
- [docs/device-test-matrix.md](docs/device-test-matrix.md) — Device inventory template, Diagnostic Report capture guide, and 9-scenario real-Pixel QA matrix
- [docs/setup-for-parents.md](docs/setup-for-parents.md) — Large, jargon-free parent setup & everyday usage guide
- [docs/privacy.md](docs/privacy.md) — Plain-language local-only privacy commitment

---

## Permissions Transparency

`app/src/main/AndroidManifest.xml` declares **zero `<uses-permission>` entries** (no normal permissions and no dangerous/runtime permissions).

| Permission | Declared? | Reason / Alternative Used |
|---|---|---|
| `INTERNET` | **No** | 100% local-only execution; zero network calls, telemetry, or analytics. |
| `BLUETOOTH_CONNECT` / `BLUETOOTH_PRIVILEGED` | **No** | Reads output device types (`TYPE_HEARING_AID`, `TYPE_BLE_HEADSET`, `TYPE_BLE_SPEAKER`, `TYPE_BUILTIN_SPEAKER`) via public `AudioManager.getDevices(GET_DEVICES_OUTPUTS)` and `AudioDeviceCallback`; never disconnects Bluetooth. |
| `MEDIA_CONTENT_CONTROL` / `MEDIA_ROUTING_CONTROL` | **No** | Restricted to system/watch apps; uses public `MediaRouter2.showSystemOutputSwitcher()` and `AudioManager.adjustStreamVolume(..., FLAG_SHOW_UI)` instead. |
| `BIND_NOTIFICATION_LISTENER_SERVICE` | **No** | Avoids exposing private notifications; uses `AudioManager.isMusicActive` / `activePlaybackConfigurations` for advisory media hints. |
| `BIND_ACCESSIBILITY_SERVICE` / `WRITE_SECURE_SETTINGS` | **No** | No automated UI clicking or privileged settings writes. |
| `RECORD_AUDIO` / `READ_PHONE_STATE` | **No** | Never records audio; call-guard checks `AudioManager.mode` via public audio APIs. |

---

## Local Build & Test Commands

**Toolchain requirements (configured in `gradle/libs.versions.toml` and `app/build.gradle.kts`):**
- **JDK 21** for Gradle (`AGP 8.9.1`, `Gradle 8.11.1`, `Kotlin 2.1.20`; Java/Kotlin bytecode target `17`). Pin `JAVA_HOME` to JDK 21:
  ```bash
  export JAVA_HOME=/Users/andrewzurn/.sdkman/candidates/java/21.0.8-tem
  export ANDROID_HOME=/Users/andrewzurn/Library/Android/sdk
  ```
- Optional local Gradle cache override if running isolated builds: `export GRADLE_USER_HOME=/tmp/gradle-itsinmyears`

### Build APKs
```bash
# Debug APK -> app/build/outputs/apk/debug/app-debug.apk
./gradlew assembleDebug

# Release APK -> app/build/outputs/apk/release/app-release-unsigned.apk (or signed if keystore.properties exists)
./gradlew assembleRelease
```

### Optional Release Signing (`keystore.properties`)
`app/build.gradle.kts` checks for an optional `keystore.properties` file at the repository root. If absent, `assembleRelease` produces an unsigned APK cleanly. To produce a signed release APK locally (do **not** commit `keystore.properties` or `.jks` keystores):

```properties
storeFile=/absolute/or/relative/path/to/release.jks
storePassword=your-store-password
keyAlias=your-key-alias
keyPassword=your-key-password
```

### Unit Tests, Lint & Android Instrumented Tests
```bash
# Run JVM / Robolectric unit tests
./gradlew testDebugUnitTest

# Run Android Lint checks
./gradlew lintDebug

# Compile Android instrumented tests (AppInstrumentedTest)
./gradlew compileDebugAndroidTestKotlin

# Execute instrumented tests on a connected Pixel / emulator
./gradlew connectedDebugAndroidTest
```

---

## Sideloading onto a Google Pixel

### Via `adb` (USB Debugging)
1. Enable **Developer options** and **USB debugging** on the Pixel, connect via USB, and verify detection:
   ```bash
   adb devices
   ```
2. Install (or upgrade in place with `-r`):
   ```bash
   adb install -r app/build/outputs/apk/debug/app-debug.apk
   ```
   *(Replace the path with your signed release APK for long-term parent deployment.)*

### Directly on the Pixel (Android APK Install)
Copy the APK onto the Pixel, open it in **Files**, grant **Install unknown apps** for the Files app when prompted, and tap **Install**. Full jargon-free steps are in [docs/setup-for-parents.md](docs/setup-for-parents.md).

---

## Wave 4 Real-Pixel Manual Validation

An emulator cannot test Bluetooth ASHA or LE Audio hearing-aid routing or Pixel SystemUI's Output Switcher with real media apps. Before deploying to parents' phones, complete all checks in:
- **[docs/device-test-matrix.md](docs/device-test-matrix.md)** — Device inventory, **Device Diagnostics** report capture, and all 9 verification scenarios across YouTube, Spotify, and Chrome/browser playback.
- **[docs/feasibility.md](docs/feasibility.md#4-open-real-pixel-validation-checklist)** — Open real-Pixel checklist for ASHA vs. LE Audio transport detection, Tier 1/2/3 fallback verification, DND/Silent mode behavior, and capturing actual Pixel screenshots for [docs/setup-for-parents.md](docs/setup-for-parents.md).
