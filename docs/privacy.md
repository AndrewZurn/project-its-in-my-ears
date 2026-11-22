# Privacy Statement — Audio Output

**Audio Output** (`dev.itsinmyears.audioshortcut`) is built to do one simple job safely on your phone: open Android's own audio controls so you can move music or video sound between your hearing aids and your phone's speaker.

## Plain-Language Privacy Promise

1. **100% local-only execution:** Everything this app does happens directly on your Google Pixel phone. Nothing leaves your phone, and nothing is uploaded to any server or cloud service.
2. **Zero analytics or telemetry:** There are no analytics SDKs, no usage trackers, no crash-reporting beacons, and no advertising libraries anywhere in the app.
3. **Zero `INTERNET` permission (zero permissions overall):** The app's `AndroidManifest.xml` declares **no permissions at all** — not even `INTERNET`. Android physically prevents the app from opening network connections or sending data over Wi-Fi or cellular data.
4. **Zero audio recording or personal data collection:**
   - The app never uses your microphone and never records, listens to, or inspects any sound or speech.
   - The app never reads what song, video, website, or app you are watching or listening to.
   - The app never reads your notifications, text messages, emails, contacts, call history, or location.
5. **Zero hidden background services:** The app does not run silently in the background, does not wake up on a timer, and does not monitor you when closed. It runs only while you have it open on screen or at the moment you tap a home-screen shortcut or widget.
6. **No intrusive system privileges:** The app does not use Accessibility Services to tap screens for you, does not ask for Notification Access, does not require root or special developer settings, and never turns off Bluetooth or disconnects your hearing aids.

---

## What the App Checks Locally (and Why)

While the app is open on your screen, it asks Android's built-in audio system (`AudioManager`, `MediaRouter2`, and `PackageManager`) a few basic, non-personal yes/no questions solely to show helpful messages:

| Local Check | Why It Is Checked | Stored or Shared? |
|---|---|---|
| Are hearing aids or a built-in speaker attached as output devices? | Shows whether hearing aids are connected (`ASHA` or `LE Audio`) and avoids sending you into a dead end if they are disconnected. | Never stored; never leaves your phone. |
| Is a phone call currently active (`AudioManager.mode`)? | Prevents confusion during a call by reminding you to use the Phone app's own **Speaker** button. | Never stored; never leaves your phone. |
| Does media appear to be playing right now? | Shows a helpful tip if no video or music is currently playing. | Never stored; never leaves your phone. (Does **not** see which app, song, or video is playing.) |
| Which Android audio controls or Settings screens exist on this phone? | Opens the fastest available Android audio switcher (`MediaRouter2` Output Switcher, Volume panel, or Sound/Bluetooth/Accessibility Settings). | Never stored; never leaves your phone. |

### About the "Device Diagnostics" Screen

Inside the app, **Device Diagnostics** displays a technical summary (Pixel model, Android version, supported audio control tiers, and connected audio device types) solely on your screen to help a family member or tester troubleshoot real-device behavior. Nothing is logged to disk or sent anywhere. Text is copied to your phone's clipboard **only** if you explicitly tap **Copy Diagnostics**.

---

## How to Verify This Yourself on Your Pixel

1. Open your Pixel's **Settings** app.
2. Tap **Apps** -> **See all apps** -> **Audio Output**.
3. Tap **Permissions**.
4. You will see **No permissions allowed** / **No permissions requested** (not even Internet, Microphone, Contacts, Notifications, or Nearby Devices).
