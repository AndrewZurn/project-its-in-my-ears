# Pixel Hearing Aid Audio Output Shortcut — Implementation Plan

## 1. Objective
Build a minimal, accessible Android application for Google Pixel phones that helps a hearing-aid user move **media audio** from connected hearing aids to the phone's built-in speaker with as few actions as Android permits. Provide a home-screen shortcut labeled **Phone Speaker**, and ideally a second shortcut labeled **Hearing Aids**.

**Critical distinction:** This project targets **media playback** (music, video, podcasts, navigation prompts). Phone-call routing is a separate feature with different permissions/APIs and is **out of scope for v1**. Do not promise that tapping a shortcut will silently change the output of another app: Android may restrict routing of audio owned by other applications.

## 2. Intended User Experience
- Parent taps **Phone Speaker** on the Pixel home screen.
- If an authorized, supported direct route change is possible, perform it and show a brief confirmation.
- Otherwise, open the closest available system audio-output control and show a short instruction such as “Select This phone.”
- Never silently disconnect or unpair the hearing aids; preserve their connection for calls and future media use.
- Offer a companion **Hearing Aids** shortcut to reverse the process if feasible.
- Keep the UI large, high-contrast, readable, and free of configuration jargon.

### Success metrics
1. A user can reach the system media-output picker from the home screen in one tap where supported.
2. Switching to the phone speaker takes at most a few simple, clearly explained steps in the fallback path.
3. Hearing aids remain paired and connected.
4. No root, ADB-granted elevated privileges, accessibility-service automation, or unsupported hidden APIs are required for the production app.

## 3. Platform Research and Feasibility Gate (DO THIS FIRST)
Before implementing routing, inspect **current official Android documentation and actual Pixel device behavior**. Record the model, Android version/API level, hearing-aid brand/model, connection protocol, and playback app. Verify behavior with active media playing and with no media playing.

Investigate:
- Android media output switcher and whether a documented public Intent or API can launch it for **other apps' active media sessions**. Do **not** assume a public, stable launch Intent exists.
- `MediaRouter2`, `MediaRouter2Manager`, `RoutingSessionInfo`, `MediaRoute2Info`, `AudioManager`, `AudioDeviceInfo`, `AudioDeviceCallback`, `MediaSessionManager`, and `AudioRouting` APIs, including their permissions, caller scope, and restrictions. In particular, `AudioRouting.setPreferredDevice()` applies to the app's own audio objects, not arbitrary third-party media playback.
- Hearing aid transport: ASHA, Bluetooth LE Audio, or classic Bluetooth, as applicable. Test separately where possible.
- Accessibility > Hearing devices > audio/media settings on the target Pixel and whether they affect media routing or hearing-aid streaming preferences. Menu paths vary by Android version and hearing aid.
- Whether `Settings.ACTION_BLUETOOTH_SETTINGS`, `Settings.ACTION_ACCESSIBILITY_SETTINGS`, or a documented hearing-device-specific Settings Intent is a viable fallback. Verify each Intent exists and resolves before launching.
- Whether notification shade media controls expose an output picker consistently on the target device.
- `MediaSessionManager` notification-listener access, if considered: justify the user-facing permission and confirm it does not grant unrestricted route switching.

### Mandatory feasibility decision
Write `docs/feasibility.md` with an evidence table:

| Candidate mechanism | Public API? | Can control another app's media? | Permission / restrictions | Verified on Pixel? | Decision |
|---|---|---|---|---|---|
| Media output switcher entry point | TBD | TBD | TBD | TBD | TBD |
| MediaRouter2 / MediaRouter2Manager | TBD | TBD | TBD | TBD | TBD |
| AudioRouting preferred device | Yes, scoped to owned audio objects | No, not generally | API-specific | TBD | Not primary |
| System Settings deep link | Yes, for documented actions | Indirect only | Activity availability | TBD | Fallback |
| Disconnect Bluetooth device | Restricted / disruptive | Potentially | Device/profile-specific | TBD | Reject for v1 |

**Stop condition:** If no supported third-party API can directly select the phone speaker for another app, implement the best **assisted switching** UX. Do not claim one-tap direct routing is supported or fabricate a Settings deep link.

## 4. Architecture
**Stack:** Kotlin, Android SDK, Gradle Kotlin DSL, Jetpack Compose (minimal), minSdk chosen after device inventory; targetSdk current stable and Play-compliant if distribution is planned.

Suggested modules/classes:
```
app/
  src/main/java/.../
    MainActivity.kt                 # Two large actions, setup, help
    ShortcutEntryActivity.kt        # Handles home-screen shortcut intents
    AudioRouteCoordinator.kt        # Selects direct or assisted strategy
    AudioRouteCapabilityProbe.kt    # Detects documented supported capabilities
    OutputControlLauncher.kt        # Opens validated system UI / fallback
    HearingDeviceStatus.kt          # Observes connection only with allowed APIs
    ui/AccessibleActionScreen.kt
  src/main/res/
    drawable/                       # Clear speaker / hearing-aid icons
    values/strings.xml
  src/test/...                      # Unit tests
  src/androidTest/...               # Device UI tests

docs/
  feasibility.md
  device-test-matrix.md
  privacy.md
  setup-for-parents.md
```

Keep routing behind an interface:
```kotlin
interface AudioOutputController {
    suspend fun switchToPhoneSpeaker(): SwitchResult
    suspend fun switchToHearingAids(): SwitchResult
}

sealed interface SwitchResult {
    data object Switched : SwitchResult
    data class NeedsUserAction(val instruction: String) : SwitchResult
    data class Unavailable(val reason: String) : SwitchResult
}
```
`Switched` must only be returned after a verified route change, not simply after launching Settings or requesting a route.

## 5. Implementation Phases

### Phase A — Discovery / proof of concept
1. Inventory target Pixel phones, Android builds, hearing-aid models and protocols.
2. Test media playback from YouTube, Spotify (if installed), and a browser/video app.
3. Identify the shortest **documented and reproducible** path to select “This phone.”
4. Prototype only supported APIs; document permission and OS limitations.
5. Decide whether direct switching is actually possible for third-party playback. If not, lock scope to assisted switching.

**Deliverable:** `docs/feasibility.md`, with tested API paths and official Android documentation links.

### Phase B — Minimal Android application
1. Create a Kotlin/Compose app with two 56dp-or-larger touch targets: **Phone Speaker** and **Hearing Aids**.
2. Implement the `AudioOutputController` strategy selected in Phase A.
3. Use `PackageManager.resolveActivity()` (or equivalent safe launch handling) to check Settings Intents. If unavailable, show instructions instead of crashing.
4. Detect the presence of active media / connected hearing aids only if feasible without unnecessary permissions.
5. Show an actionable status message: “Choose This phone,” “Choose your hearing aids,” or “No active media found.”
6. Avoid making unsupported promises of route changes. If route verification isn't possible, display “Opened audio controls” rather than “Switched.”
7. Add a simple help page with screenshots from the **actual target Pixel**, not generic Android mockups.

### Phase C — Home-screen entry points
1. Implement two manifest-declared static app shortcuts or pin-able shortcuts using documented `ShortcutManager` APIs, as supported by the launcher.
2. Provide distinct icons and labels **Phone Speaker** and **Hearing Aids**.
3. If the launcher doesn't permit independent home-screen pinned icons through the selected approach, use two small widgets or documented pinned-shortcut requests as the fallback.
4. Ensure shortcuts work after reboot, app update, and when no media is playing.
5. Provide a guided setup flow to add the icons to the home screen.

### Phase D — Accessibility and resilience
- Large text and controls; TalkBack labels; sufficient contrast; support font scaling and landscape.
- No complex onboarding after initial setup.
- Clear recovery path if the hearing aids aren't connected or media controls aren't available.
- No persistent background service unless demonstrably necessary.
- Avoid Bluetooth toggling, forced disconnection, hidden APIs, `WRITE_SECURE_SETTINGS`, root, and automated tapping via Accessibility Services.
- No analytics or personal/audio-data collection; local-only operation.

### Phase E — Verification and release
- Unit-test strategy selection and error/fallback handling.
- Instrumented tests for shortcut dispatch and Settings launch failure.
- Manually test real devices; an emulator is insufficient for hearing-aid routing.
- Produce a signed APK or an installable internal distribution artifact.
- Deliver `README.md` with build, installation, permissions, and parent-friendly usage steps.

## 6. Device Test Matrix
Record **actual** outcomes, not assumptions:

| Scenario | Expected behavior |
|---|---|
| Hearing aids connected; Spotify playing | Phone Speaker opens/executes best available supported path |
| Hearing aids connected; YouTube playing | Same behavior |
| Hearing aids connected; no media playing | Graceful guidance; no misleading success |
| Hearing aids disconnected | Clear message; no crash |
| Switch back to hearing aids | Reversible via supported control or instructions |
| During a phone call | Explain media-only scope; do not change call routing |
| Pixel locked | Follow Android lock-screen rules; no bypass |
| Accessibility large-font/TalkBack | Fully usable |
| Reboot / app upgrade | Shortcuts continue to work |

## 7. Acceptance Criteria
- [ ] Two home-screen actions are installable and have clear labels.
- [ ] Speaker action works with **minimum supported user interaction** on actual target Pixel devices.
- [ ] No unsupported cross-app audio-routing claims.
- [ ] Hearing aids remain paired and connected throughout normal operation.
- [ ] Switching back is documented and tested.
- [ ] No root, hidden API, ADB-only privileges, or intrusive automation.
- [ ] Errors and missing controls have understandable recovery instructions.
- [ ] Real-device test results and Android documentation are included.
- [ ] APK and simple setup instructions are provided.

## 8. Instructions to the Coding Agent
**Build this project end-to-end, beginning with an evidence-based feasibility assessment.** Prefer a truly one-tap route change only if a documented, permission-compatible API supports controlling the active third-party media session on the target Pixel. Otherwise deliver the fastest reliable assisted route switcher. Never silently disconnect hearing aids as a substitute for selecting the speaker. Implement in Kotlin using native Android SDK APIs, keep permissions minimal, include tests, and provide an installable APK and concise instructions. Clearly identify anything requiring manual testing on the parents' actual devices.

## 9. Open Inputs (Nonblocking for Initial Scaffold)
- Pixel model(s) and Android version(s).
- Hearing-aid brand/model(s), and whether they use ASHA or LE Audio.
- Whether the intended audio is **media**, **phone calls**, or both (v1 assumes media only).
- Preferred distribution: sideloaded APK, internal testing, or Play Store.

## 10. Official Starting References
- Android MediaRouter2: https://developer.android.com/reference/android/media/MediaRouter2
- Android MediaRouter2Manager: https://developer.android.com/reference/android/media/MediaRouter2Manager
- Android AudioRouting: https://developer.android.com/reference/android/media/AudioRouting
- Android ShortcutManager: https://developer.android.com/reference/android/content/pm/ShortcutManager
- Android Settings Intents: https://developer.android.com/reference/android/provider/Settings
- Android hearing aid support: https://source.android.com/docs/core/connect/bluetooth/hearing-aid

Consult the current versions of these references; documentation links are starting points, not proof that a given API can redirect other applications' audio.
