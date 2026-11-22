# Platform Feasibility Assessment — Pixel Hearing Aid Audio Output Shortcut

**Target Platform:** Google Pixel (Android 12+ / API 31+, with primary target Android 14–16 / API 34–36)  
**Target Scope (v1):** Media playback routing assistance (**Phone Speaker** <-> **Hearing Aids**) with zero dangerous or privileged permissions  
**Out of Scope (v1):** Cellular/VoIP phone-call routing, root/ADB privileges, Accessibility Service UI automation, hidden APIs, and forced Bluetooth disconnection  
**Workspace Status:** Research and SDK verification completed against Android SDK 35/36/37 metadata and official Android documentation; physical Pixel hardware validation remains **pending** (see [Open Real-Pixel Validation Checklist](#open-real-pixel-validation-checklist)).

---

## 1. Executive Summary

Android does **not** expose a public, permission-compatible API for a third-party application to silently transfer another application's active media playback (e.g., YouTube, Spotify, Chrome) between connected hearing aids and the phone's built-in speaker. System-wide cross-app media route transfer APIs (`MediaRouter2Manager`, `MEDIA_CONTENT_CONTROL`, and API 35's `MEDIA_ROUTING_CONTROL`) are restricted to platform/system apps or the `COMPANION_DEVICE_WATCH` role.

Accordingly, v1 is locked to **Tiered Assisted Switching**: launch the shortest documented system audio-output control from a foregrounded Activity context, show large, unambiguous guidance (e.g., *"Select This phone"* or *"Select your hearing aids"*), preserve the hearing-aid connection at all times, and never claim a verified switch unless an actual route change has been verified.

---

## 2. Mandatory Feasibility Evidence Table

| Candidate mechanism | Public API? | Can control another app's media? | Permission / restrictions | Verified on Pixel? | Decision |
|---|---|---|---|---|---|
| 1. `MediaRouter2.showSystemOutputSwitcher()` | Yes (API 34+, `android.media.MediaRouter2`) | User-assisted only: opens the system Output Switcher dialog so the user taps the target device; no silent transfer or switch confirmation | Zero dangerous permissions. Requires a visibly foregrounded `Activity` context; returns `Boolean` (`true` if shown, `false` if ignored/ineligible). Zero-arg overload used at `compileSdk = 35` (`showSystemOutputSwitcher(MediaSession.Token)` added in API 36.1) | **Pending real-Pixel test** (must verify with active `MediaSession` in YouTube, Spotify, Chrome vs. idle) | **Adopt as Tier-1 primary (API 34+)** |
| 2. `MediaRouter2Manager` | **No** (not in public `android.jar` for API 35/36/37; system-level reference API) | Designed for system UI / privileged components to transfer other apps' routing sessions | Requires signature/privileged `android.permission.MEDIA_CONTENT_CONTROL` ("not for use by third-party applications"); throws `SecurityException` for third-party apps. (API 35 `MEDIA_ROUTING_CONTROL` is likewise restricted to `COMPANION_DEVICE_WATCH` role) | N/A (blocked by signature/role restriction) | **Reject** |
| 3. `AudioRouting.setPreferredDevice()` | Yes (API 24+, `AudioTrack` / `AudioRecord` / `MediaPlayer`) | **No** — scoped strictly to audio objects owned by the calling app | Cannot inspect or reroute audio streams belonging to YouTube, Spotify, Chrome, or other third-party apps; hint only | N/A (architecturally scoped to own app) | **Reject as primary** |
| 4. `AudioManager.adjustStreamVolume(STREAM_MUSIC, ADJUST_SAME, FLAG_SHOW_UI)` | Yes (API 1+, `android.media.AudioManager`; project `minSdk = 31`) | User-assisted only: opens the Pixel system volume dialog for `STREAM_MUSIC` without altering volume, exposing output controls | Zero dangerous permissions. Works across API >= 31; returns `Unit`/`void` so it cannot confirm whether the user switched output | **Pending real-Pixel test** (confirm output button reachability on target Pixel build & DND behavior) | **Adopt as Tier-2 assisted fallback** (primary on API 31–33; fallback on API 34+ if Tier 1 returns `false`) |
| 5. Public `Settings` Intents (`ACTION_SOUND_SETTINGS`, `ACTION_BLUETOOTH_SETTINGS`, `ACTION_ACCESSIBILITY_SETTINGS`) | Yes (`android.provider.Settings`, API 1+ / 5+) | Indirect only: navigates user to system Settings screens | Zero dangerous permissions. Must check `PackageManager.resolveActivity()` (using `ResolveInfoFlags` on API 33+) and catch `ActivityNotFoundException` before launching; cannot verify route change | **Pending real-Pixel test** (confirm exact Pixel menu labels for parent instructions) | **Adopt as Tier-3 fallback** |
| 6. `Settings.Panel.ACTION_VOLUME` | Constant in SDK (API 29+), **retiring in AOSP** | Indirect only (floating volume overlay) | Internal host `SettingsPanelActivity` / `VolumePanel` marked `@Deprecated(forRemoval = true)` ("no longer used after V and will be removed") and phased out/rerouted in Android 15/16; superseded by SystemUI volume dialog (`adjustStreamVolume`) | N/A (deprecated for removal in Android 15/16) | **Reject** |
| 7. `Settings.ACTION_HEARING_DEVICES_SETTINGS` (`"android.settings.HEARING_DEVICES_SETTINGS"`) | **No** (`@hide` internal framework constant; absent from public `android.jar`) | Indirect only (Hearing devices settings page if present) | Hidden API; unsupported by public SDK contract and unstable across OEMs/OS releases. Hardcoding hidden action strings violates project policy | N/A (excluded by policy) | **Reject** (do not hardcode hidden APIs) |
| 8. `AudioManager.getDevices(GET_DEVICES_OUTPUTS)` + `AudioDeviceCallback` + `AudioManager.mode` + `isMusicActive` / `activePlaybackConfigurations` | Yes (API 23+ devices/callback, API 1+ mode/music, API 26+ playback configs) | **No** (read-only observation) | Zero dangerous permissions. Detects `TYPE_HEARING_AID` (ASHA, API 28+), `TYPE_BLE_HEADSET` / `TYPE_BLE_SPEAKER` (LE Audio, API 31+; `TYPE_BLE_HEARING_AID` added in API 37.0), `TYPE_BUILTIN_SPEAKER`, and active call modes (`MODE_IN_CALL`, `MODE_IN_COMMUNICATION`, etc.). Note: `AudioPlaybackConfiguration.getAudioDeviceInfo()` (API 31) is **deprecated in API 36** because the platform never reliably populated it, so it cannot verify cross-app route changes | **Pending real-Pixel test** (verify ASHA vs. LE Audio `AudioDeviceInfo` types and `productName` on actual hearing aids) | **Adopt for observation & call guard** |
| 9. `MediaSessionManager` with `NotificationListenerService` | Yes (API 21+, requires `BIND_NOTIFICATION_LISTENER_SERVICE`) | **No route transfer** — `MediaController` supports playback transport/volume only, not cross-app output switching | Requires intrusive user-granted Notification Access exposing all notifications (messages, 2FA codes, calls) and high setup friction, while still failing to provide silent cross-app route switching | N/A (rejected on privacy, UX, and missing capability) | **Reject for v1** |
| 10. Force-disconnecting Bluetooth hearing aids | **No public disconnect API** (`BluetoothProfile` exposes read-only state; `disconnect()` is privileged/`@SystemApi`) | Only as an unintended side effect of tearing down the entire Bluetooth link | Requires `BLUETOOTH_PRIVILEGED` (and `BLUETOOTH_CONNECT` for proxies on API 31+), breaks call readiness on the hearing aids, and violates the UX contract | N/A (rejected by policy & SDK limits) | **Reject for v1** |

---

## 3. Feasibility Decision (Locked v1 Scope)

### 3.1 Tiered Assisted Switching Strategy

The v1 implementation is locked to **Tiered Assisted Switching**, executed from a foregrounded `Activity` (both in-app buttons and home-screen shortcut launches via `ShortcutEntryActivity`):

1. **Pre-flight Call Guard (`AudioManager.mode`):**
   - Check `AudioManager.getMode()` for active call/telephony states (`MODE_IN_CALL`, `MODE_IN_COMMUNICATION`, `MODE_RINGTONE`, `MODE_CALL_SCREENING`, `MODE_CALL_REDIRECT`, `MODE_COMMUNICATION_REDIRECT`).
   - If a call is active, do **not** attempt to alter call audio routing; surface `SwitchResult.NeedsUserAction` (or call-specific guidance) clearly explaining that v1 targets media playback only and call audio remains controlled by the Phone/call screen.
2. **Tier 1 (`OutputSwitcherTier.SYSTEM_OUTPUT_SWITCHER`, API 34+):**
   - Invoke `MediaRouter2.getInstance(activityContext).showSystemOutputSwitcher()` only when the `Activity` is visibly foregrounded.
   - If it returns `true`, return `SwitchResult.NeedsUserAction` with `openedControlLabel = "Opened audio controls"` and target-specific guidance (e.g., `"Select This phone"` or `"Select your hearing aids"`).
   - If it returns `false` or throws, immediately fall through to Tier 2.
3. **Tier 2 (`OutputSwitcherTier.VOLUME_PANEL`, API 31+ fallback / primary on API 31–33):**
   - Call `AudioManager.adjustStreamVolume(AudioManager.STREAM_MUSIC, AudioManager.ADJUST_SAME, AudioManager.FLAG_SHOW_UI)` to open the Pixel system volume dialog without modifying the current volume level.
   - Return `SwitchResult.NeedsUserAction` instructing the user to tap the output switcher chip / device selector in the volume overlay and pick the target output.
4. **Tier 3 (`OutputSwitcherTier.SYSTEM_SETTINGS`, safe Settings Intent fallback):**
   - Resolve public Settings Intents via `PackageManager.resolveActivity()` (using `PackageManager.ResolveInfoFlags` on API 33+) in priority order:
     1. `Settings.ACTION_SOUND_SETTINGS`
     2. `Settings.ACTION_BLUETOOTH_SETTINGS`
     3. `Settings.ACTION_ACCESSIBILITY_SETTINGS`
   - Launch the first resolvable Intent inside a `try/catch (ActivityNotFoundException)` and return `SwitchResult.NeedsUserAction` with screen-specific instructions.
5. **Tier 4 (`OutputSwitcherTier.MANUAL_INSTRUCTIONS_ONLY`):**
   - If no system dialog or Settings Activity can be launched, return `SwitchResult.NeedsUserAction` with clear step-by-step manual instructions (press a volume button -> tap the output selector -> choose **This phone** or the hearing aids).

### 3.2 Truthfulness Invariant (`SwitchResult.Switched`)

> **Mandatory Rule:** `SwitchResult.Switched` **MUST NOT** be returned unless a real, verified media-route change has occurred.

- `MediaRouter2.showSystemOutputSwitcher() == true`, `adjustStreamVolume(..., FLAG_SHOW_UI)`, and `startActivity(SettingsIntent)` only prove that **controls were opened**, not that the user tapped a route or that another app's playback moved.
- `AudioPlaybackConfiguration.getAudioDeviceInfo()` is deprecated in API 36 because the platform never reliably populated per-player routed devices; therefore it must not be used to fabricate `SwitchResult.Switched`.
- Consequently, all assisted paths in v1 return `SwitchResult.NeedsUserAction` with `"Opened audio controls"` semantics rather than claiming `"Switched"`.

### 3.3 Observation, Shortcuts, and Permission Boundaries

- **Hearing-aid & playback observation:** Observe `AudioManager.getDevices(GET_DEVICES_OUTPUTS)` and `AudioDeviceCallback` for:
  - `AudioDeviceInfo.TYPE_HEARING_AID` -> `HearingAidConnectionState.CONNECTED_ASHA`
  - `AudioDeviceInfo.TYPE_BLE_HEADSET` / `AudioDeviceInfo.TYPE_BLE_SPEAKER` -> `HearingAidConnectionState.CONNECTED_LE_AUDIO`
  - `AudioDeviceInfo.TYPE_BUILTIN_SPEAKER` -> built-in speaker availability
  - `AudioManager.isMusicActive` and `AudioManager.activePlaybackConfigurations.size` -> advisory `isMediaLikelyActive` indicator (never treated as guaranteed).
- **Home-screen entry points:** Declare static shortcuts and offer user-initiated pinned shortcuts via `ShortcutManagerCompat` / `ShortcutManager` (API 26+) that open a foreground `Activity` (`ShortcutEntryActivity`) so Tier-1 and Tier-2 UI triggers satisfy Android's foreground requirement.
- **Zero prohibited permissions:** `AndroidManifest.xml` must declare zero dangerous or privileged permissions (specifically no `INTERNET`, `MEDIA_CONTENT_CONTROL`, `MEDIA_ROUTING_CONTROL`, `WRITE_SECURE_SETTINGS`, `BLUETOOTH_*`, `BIND_NOTIFICATION_LISTENER_SERVICE`, or `BIND_ACCESSIBILITY_SERVICE`).

---

## 4. Open Real-Pixel Validation Checklist

Because no physical Pixel device or paired hearing aid is attached to this development environment, the following checks **must** be executed on the parents' actual Pixel phone(s) and hearing aids before finalizing user-facing help text and screenshots:

- [ ] **Device & OS Inventory:** Record exact Pixel model (e.g., Pixel 7 / 8 / 9), Android version (`Build.VERSION.RELEASE`), API level (`Build.VERSION.SDK_INT`), build number, and Pixel Launcher version using the app's Diagnostic Report.
- [ ] **Hearing-Aid Inventory & Protocol Detection:** Record hearing-aid brand/model and verify from Diagnostic Report `outputDevicesSummary` whether the Pixel reports `TYPE_HEARING_AID` (ASHA), `TYPE_BLE_HEADSET` / `TYPE_BLE_SPEAKER` (LE Audio), or both, and confirm `productName` readability without Bluetooth permissions.
- [ ] **Tier-1 `showSystemOutputSwitcher()` Behavior by Playback App (API 34+):**
  - [ ] **YouTube playing** -> tap **Phone Speaker** shortcut -> confirm Output Switcher opens, lists both hearing aids and **This phone**, and tapping **This phone** transfers YouTube audio cleanly.
  - [ ] **Spotify playing** -> tap **Phone Speaker** shortcut -> verify same behavior.
  - [ ] **Chrome / browser video playing** -> tap **Phone Speaker** shortcut -> verify same behavior.
  - [ ] **No media playing (idle)** -> tap **Phone Speaker** shortcut -> record whether `showSystemOutputSwitcher()` returns `true` (and shows selectable output or empty state) or returns `false` and cleanly falls back to Tier 2.
- [ ] **Reversibility (*Hearing Aids* shortcut):** After switching media to **This phone**, tap **Hearing Aids** shortcut while media plays and verify the user can switch audio back to the hearing aids with minimal taps.
- [ ] **Tier-2 Volume Panel Verification:** Trigger Tier-2 fallback (`adjustStreamVolume(STREAM_MUSIC, ADJUST_SAME, FLAG_SHOW_UI)`) and verify the Pixel volume slider exposes the media output chip/button without changing media volume, including when Do Not Disturb or silent mode is active.
- [ ] **Tier-3 Settings Intent Verification:** Confirm `ACTION_SOUND_SETTINGS`, `ACTION_BLUETOOTH_SETTINGS`, and `ACTION_ACCESSIBILITY_SETTINGS` resolve in Diagnostic Report and capture actual Pixel screenshots/menu paths (`Settings > Accessibility > Hearing devices`) for `docs/setup-for-parents.md`.
- [ ] **Call-Guard Verification:** During an active cellular call and a VoIP call, verify the app detects call mode, warns that v1 is media-only, and does not disrupt hearing-aid call routing.
- [ ] **Shortcuts, Lock Screen & Accessibility:** Verify pinned **Phone Speaker** and **Hearing Aids** icons persist across Pixel reboot and app update, obey lock-screen unlock prompts cleanly, and work smoothly with TalkBack and largest font/display scaling.

---

## 5. Official Android Documentation Links

- **MediaRouter2 (`showSystemOutputSwitcher`):** <https://developer.android.com/reference/android/media/MediaRouter2>
- **MediaRouter2Manager (system-level media routing manager):** <https://developer.android.com/reference/android/media/MediaRouter2Manager>
- **Routing between devices (Output Switcher overview):** <https://developer.android.com/media/grow/routing-between-devices>
- **Handling changes in audio output:** <https://developer.android.com/media/optimize/audio-output-changes>
- **AudioManager (`adjustStreamVolume`, `getDevices`, `getMode`, `isMusicActive`, `getActivePlaybackConfigurations`):** <https://developer.android.com/reference/android/media/AudioManager>
- **AudioDeviceInfo (`TYPE_HEARING_AID`, `TYPE_BLE_HEADSET`, `TYPE_BLE_SPEAKER`, `TYPE_BUILTIN_SPEAKER`):** <https://developer.android.com/reference/android/media/AudioDeviceInfo>
- **AudioDeviceCallback:** <https://developer.android.com/reference/android/media/AudioDeviceCallback>
- **AudioPlaybackConfiguration (`getAudioDeviceInfo` deprecated in API 36):** <https://developer.android.com/reference/android/media/AudioPlaybackConfiguration>
- **AudioRouting (`setPreferredDevice`):** <https://developer.android.com/reference/android/media/AudioRouting>
- **MediaSessionManager:** <https://developer.android.com/reference/android/media/session/MediaSessionManager>
- **MediaController:** <https://developer.android.com/reference/android/media/session/MediaController>
- **Manifest.permission (`MEDIA_CONTENT_CONTROL`, `MEDIA_ROUTING_CONTROL`, `BLUETOOTH_PRIVILEGED`):** <https://developer.android.com/reference/android/Manifest.permission>
- **Settings Intents (`ACTION_SOUND_SETTINGS`, `ACTION_BLUETOOTH_SETTINGS`, `ACTION_ACCESSIBILITY_SETTINGS`):** <https://developer.android.com/reference/android/provider/Settings>
- **Settings.Panel (`ACTION_VOLUME`):** <https://developer.android.com/reference/android/provider/Settings.Panel>
- **PackageManager (`resolveActivity`, `ResolveInfoFlags`):** <https://developer.android.com/reference/android/content/pm/PackageManager>
- **ShortcutManager:** <https://developer.android.com/reference/android/content/pm/ShortcutManager>
- **ShortcutManagerCompat:** <https://developer.android.com/reference/androidx/core/content/pm/ShortcutManagerCompat>
- **BluetoothHearingAid:** <https://developer.android.com/reference/android/bluetooth/BluetoothHearingAid>
- **BluetoothLeAudio:** <https://developer.android.com/reference/android/bluetooth/BluetoothLeAudio>
- **Bluetooth LE Audio developer guide:** <https://developer.android.com/guide/topics/connectivity/bluetooth/le-audio>
- **Android Hearing Aid Support (ASHA / LE Audio architecture):** <https://source.android.com/docs/core/connect/bluetooth/hearing-aid>
