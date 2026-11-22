# Real-Device Verification Matrix — Pixel Hearing Aid Audio Output Shortcut

**Status:** Pending Wave 4 physical Pixel + hearing-aid verification (no physical Pixel or paired hearing aids were attached during Wave 1–3 build verification; an emulator cannot validate Bluetooth ASHA/LE Audio routing or Pixel SystemUI media output switcher behavior).  
**Related Docs:** [Platform Feasibility Assessment](feasibility.md) · [Parent Setup Guide](setup-for-parents.md) · [Privacy Statement](privacy.md) · [Implementation Plan](../pixel-hearing-aid-audio-shortcut-plan.md)

---

## 1. Opening the In-App Device Diagnostics Panel & Recording Results

Before running the scenario matrix on a target Pixel, capture an exact snapshot of the device, Android build, output devices, and resolved controls using the built-in **Device Diagnostics** screen (100% local, zero permissions required):

1. Pair and connect the parents' hearing aids to the Pixel as they normally wear them.
2. Open the **Audio Output** app (`dev.itsinmyears.audioshortcut`).
3. Scroll to the bottom of the main screen and tap **Device Diagnostics**.
4. Confirm all `DiagnosticReport` fields are visible:
   - `deviceManufacturer` / `deviceModel`
   - `androidRelease` / `sdkInt`
   - `supportsSystemOutputSwitcher` (expected `true` on Android 14 / API 34+)
   - `resolvableSettingsActions` (resolved public `Settings` fallback actions)
   - `outputDevicesSummary` (look for `TYPE_HEARING_AID` for ASHA or `TYPE_BLE_HEADSET` / `TYPE_BLE_SPEAKER` for LE Audio, plus `productName` and `TYPE_BUILTIN_SPEAKER`)
   - `audioModeDescription` (expected `MODE_NORMAL` when idle)
   - `isMusicActive` / `activePlaybackCount`
5. Tap **Copy Diagnostics** (displays `"Copied diagnostics"` confirmation).
6. Paste the copied report into **Section 3 (Captured Diagnostic Reports)** below.
7. Also record the **Pixel Launcher** version (`Settings > Apps > See all apps > Pixel Launcher` -> scroll to the bottom for the version string) and exact OS build number (`Settings > About phone > Build number`) into the Device Inventory table.

---

## 2. Device Inventory Template

Record one row per `(Pixel phone, Hearing aid)` pair tested in Wave 4.

| Device ID | Pixel Model | Android Version / API Level | Build Number | Hearing-Aid Brand & Model | Transport (`TYPE_HEARING_AID` ASHA vs `TYPE_BLE_HEADSET` / `TYPE_BLE_SPEAKER` LE Audio) | `productName` Visible Without BT Perms? | Pixel Launcher Version | Diagnostic Report Ref |
|---|---|---|---|---|---|---|---|---|
| `PIXEL-01` | _e.g., Pixel 8a_ | _Pending_ | _Pending_ | _Pending_ | _Pending (`TYPE_HEARING_AID` / `TYPE_BLE_HEADSET` / `TYPE_BLE_SPEAKER`)_ | _Pending (Yes/No)_ | _Pending_ | `DIAG-01` |
| `PIXEL-02` | _Optional second parent phone_ | _Pending_ | _Pending_ | _Pending_ | _Pending_ | _Pending_ | _Pending_ | `DIAG-02` |

---

## 3. Captured Diagnostic Reports

Paste the exact text from **Device Diagnostics -> Copy Diagnostics** for each inventoried device below:

```text
[DIAG-01] Pending Wave 4 capture on target Pixel
Manufacturer / Model:
Android Release / SDK:
Build Number / Pixel Launcher Version:
Supports System Output Switcher:
Resolvable Settings Actions:
Output Devices Summary:
Audio Mode:
Is Music Active / Active Playback Count:
```

---

## 4. Real-Device Verification Matrix (All 9 Plan Scenarios Across YouTube, Spotify & Chrome)

Record **actual observed behavior**, not assumptions. All 9 scenarios from Section 6 of [pixel-hearing-aid-audio-shortcut-plan.md](../pixel-hearing-aid-audio-shortcut-plan.md) are expanded across **YouTube**, **Spotify**, and **Chrome / browser playback** below.

> **Truthfulness check on every row:** Verify that after tapping **Phone Speaker** or **Hearing Aids**, the app shows `"Opened audio controls"` (or `"Opened audio settings"` / `"Manual steps required"`) with clear next-step guidance, and **never** claims `"Switched"` before the user picks the device in Android's system UI. Also confirm hearing aids remain **paired and connected** in Bluetooth settings after every test.

| Scenario | Playback App | Expected Behavior | Observed Outcome | Pass/Fail | Notes/Screenshot Ref |
|---|---|---|---|---|---|
| 1. Hearing aids connected; Spotify playing (**Phone Speaker** action) | Spotify | Tier 1 `MediaRouter2.showSystemOutputSwitcher()` opens Pixel Output Switcher (or falls back cleanly to Tier 2 volume panel on API 31–33 / if `false`). UI shows `"Opened audio controls"` + `"Select This phone"`. Tapping **This phone** moves Spotify audio to the phone speaker while hearing aids remain connected. | _Pending Wave 4 real-device test_ | _Pending_ | _Ref: `IMG_S1_SPOTIFY`_ |
| 2. Hearing aids connected; YouTube playing (**Phone Speaker** action) | YouTube | Tier 1 Output Switcher opens (or Tier 2 fallback). UI shows `"Opened audio controls"` + `"Select This phone"`. Tapping **This phone** moves YouTube audio to the phone speaker while hearing aids remain connected. | _Pending Wave 4 real-device test_ | _Pending_ | _Ref: `IMG_S2_YOUTUBE`_ |
| 2b. Hearing aids connected; Chrome / browser video playing (**Phone Speaker** action) | Chrome / Browser | Tier 1 Output Switcher opens for browser `MediaSession` (or Tier 2 fallback if browser session is not eligible). UI shows `"Opened audio controls"` + `"Select This phone"`. Tapping **This phone** moves browser audio to the phone speaker; hearing aids stay paired/connected. | _Pending Wave 4 real-device test_ | _Pending_ | _Ref: `IMG_S2B_CHROME`_ |
| 3. Hearing aids connected; no media playing (idle) | None (Idle) | Graceful guidance with no misleading `"Switched"` claim. Record whether `showSystemOutputSwitcher()` returns `true` or returns `false` and falls back to Tier 2 (`adjustStreamVolume`). Guidance notes no active media was detected and explains starting playback or choosing **This phone**. | _Pending Wave 4 real-device test_ | _Pending_ | _Ref: `IMG_S3_IDLE`_ |
| 4. Hearing aids disconnected | YouTube / Spotify / Chrome (or Idle) | No crash. Status clearly reports `"No hearing aids connected"`. Tapping **Hearing Aids** returns clear `Unavailable` guidance (`"No hearing aids are connected..."`) without opening misleading switcher controls; **Phone Speaker** remains safe and crash-free. | _Pending Wave 4 real-device test_ | _Pending_ | _Ref: `IMG_S4_DISCONNECTED`_ |
| 5a. Switch back to hearing aids (**Hearing Aids** action) | Spotify | After moving Spotify to **This phone**, tapping **Hearing Aids** opens audio controls with `"Select your hearing aids"` guidance; tapping hearing aids transfers Spotify playback back to hearing aids cleanly. | _Pending Wave 4 real-device test_ | _Pending_ | _Ref: `IMG_S5A_SPOTIFY_BACK`_ |
| 5b. Switch back to hearing aids (**Hearing Aids** action) | YouTube | After moving YouTube to **This phone**, tapping **Hearing Aids** opens audio controls; tapping hearing aids transfers YouTube playback back to hearing aids cleanly. | _Pending Wave 4 real-device test_ | _Pending_ | _Ref: `IMG_S5B_YOUTUBE_BACK`_ |
| 5c. Switch back to hearing aids (**Hearing Aids** action) | Chrome / Browser | After moving browser video to **This phone**, tapping **Hearing Aids** opens audio controls; tapping hearing aids transfers browser playback back to hearing aids cleanly. | _Pending Wave 4 real-device test_ | _Pending_ | _Ref: `IMG_S5C_CHROME_BACK`_ |
| 6. During a phone call (cellular or VoIP) | Cellular Phone / VoIP Call | Pre-flight call guard detects `AudioManager.mode` (`MODE_IN_CALL` / `MODE_IN_COMMUNICATION`), shows call warning banner and `Unavailable` message explaining media-only scope (`"use the Speaker button on your call screen"`), and does **not** alter call routing or drop hearing aids. | _Pending Wave 4 real-device test_ | _Pending_ | _Ref: `IMG_S6_CALL_GUARD`_ |
| 7. Pixel locked (shortcut or app invoked from locked state) | YouTube / Spotify / Chrome (backgrounded) | Follows standard Android lock-screen rules (prompts for PIN/biometric/unlock before opening controls or Settings if required); no lock-screen bypass attempted and no crash on unlock/cancel. | _Pending Wave 4 real-device test_ | _Pending_ | _Ref: `IMG_S7_LOCKED`_ |
| 8. Accessibility: largest font scale (200%), Largest display size, and TalkBack | N/A (Main App, Shortcut Entry, Help, Diagnostics + YouTube/Spotify/Chrome flow) | All primary controls (`>= 72dp`) and secondary/shortcut buttons (`>= 56dp`) remain visible via scrolling with no clipped/overlapping text; TalkBack reads distinct labels, roles, and instructions clearly. | _Pending Wave 4 real-device test_ | _Pending_ | _Ref: `IMG_S8_A11Y`_ |
| 9. Reboot / app upgrade (`adb install -r` or APK update) | YouTube / Spotify / Chrome (post-reboot & post-upgrade) | Both home-screen entry points (**Phone Speaker** and **Hearing Aids** pinned shortcuts, app-icon long-press static shortcuts, and 1x1 widgets) persist across Pixel reboot and app upgrade and launch `ShortcutEntryActivity` cleanly. | _Pending Wave 4 real-device test_ | _Pending_ | _Ref: `IMG_S9_REBOOT_UPGRADE`_ |

---

## 5. Additional Platform & Fallback Checks (from `docs/feasibility.md`)

Verify these platform behaviors during Wave 4 and capture exact Pixel screenshots for [docs/setup-for-parents.md](setup-for-parents.md):

| Check | Expected Behavior | Observed Outcome | Pass/Fail | Screenshot / Notes |
|---|---|---|---|---|
| Tier-2 Volume Panel reachability (including Do Not Disturb / Silent mode) | `AudioManager.adjustStreamVolume(STREAM_MUSIC, ADJUST_SAME, FLAG_SHOW_UI)` opens Pixel's volume slider without changing volume and exposes the media output chip/selector, even under DND/Silent mode. | _Pending Wave 4_ | _Pending_ | _Ref: `IMG_TIER2_VOLUME`_ |
| Tier-3 Settings Intents (`ACTION_SOUND_SETTINGS`, `ACTION_BLUETOOTH_SETTINGS`, `ACTION_ACCESSIBILITY_SETTINGS`) | All three public actions resolve cleanly in Device Diagnostics; exact Pixel menu wording (`Settings > Accessibility > Hearing devices`, button label `"This phone"`) recorded for parent docs. | _Pending Wave 4_ | _Pending_ | _Ref: `IMG_TIER3_SETTINGS`_ |
| Home-screen launcher pinning (`ShortcutManagerCompat`) vs 1x1 Widget fallback | Pixel Launcher pins **Phone Speaker** and **Hearing Aids** shortcuts with distinct icons/labels; 1x1 widgets (`PhoneSpeakerWidgetProvider`, `HearingAidsWidgetProvider`) also work independently on the home screen. | _Pending Wave 4_ | _Pending_ | _Ref: `IMG_HOME_ICONS`_ |
| Bluetooth stability & permission audit | Hearing aids remain connected across 5+ consecutive **Phone Speaker** <-> **Hearing Aids** cycles; Pixel **App info -> Permissions** shows **No permissions requested**. | _Pending Wave 4_ | _Pending_ | _Ref: `IMG_APP_PERMS`_ |

---

## 6. Wave 4 Sign-Off Checklist

- [ ] At least one physical target Pixel + paired hearing aid inventoried in Section 2 with pasted diagnostics in Section 3.
- [ ] All 9 scenarios (including YouTube, Spotify, and Chrome/browser playback) executed and marked `Pass` or documented with follow-up notes in Section 4.
- [ ] Exact Pixel UI labels (e.g., `"This phone"` vs `"Phone speaker"`, hearing-aid menu path) verified and reflected in [docs/setup-for-parents.md](setup-for-parents.md).
- [ ] Real-Pixel screenshots captured and linked into [docs/setup-for-parents.md](setup-for-parents.md) and in-app help.
