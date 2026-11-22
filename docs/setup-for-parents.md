# Setup & Everyday Guide — Moving Sound Between Hearing Aids and Your Phone Speaker

This guide explains how to put **Phone Speaker** and **Hearing Aids** icons on your Google Pixel home screen and use them whenever you want video or music sound to play out loud instead of in your hearing aids.

> **Important to know:**
> - This app is for **music, videos, podcasts, and websites**.
> - It **never disconnects your hearing aids** or turns off Bluetooth — your hearing aids stay ready for phone calls.
> - **Phone calls work separately:** During a phone call, use the **Speaker** button right on your Pixel's phone-call screen.

---

## Step 1: Install the App on Your Pixel

If a family member already installed **Audio Output** for you, skip straight to **Step 2**.

1. Open the **Files** app (or the browser/message where the `.apk` file was shared with you, such as `app-debug.apk` or a signed release APK).
2. Tap the `.apk` file.
3. If your Pixel asks for permission to install from this app:
   - Tap **Settings** on the popup.
   - Turn on **Allow from this source**.
   - Tap the **Back** arrow at the top left.
4. Tap **Install**.
5. When installation finishes, tap **Open**.

*(Optional for a family helper using a computer with USB debugging turned on: run `adb install -r app/build/outputs/apk/debug/app-debug.apk`.)*

> **[Wave 4 Screenshot Placeholder — APK Install & Open App]**  
> _Insert actual Pixel screenshot here during Wave 4 verification showing the installed **Audio Output** app screen on the target Pixel (no generic Android mockups)._

---

## Step 2: Put "Phone Speaker" and "Hearing Aids" on Your Home Screen

You can add both icons to your home screen using whichever method feels easiest.

### Option A: Use the Buttons Inside the App (Easiest)

1. Open the **Audio Output** app.
2. Scroll down to the **Add to Home Screen** section.
3. Tap **Add "Phone Speaker" Shortcut**.
4. When your Pixel asks **"Add to home screen?"**, tap **Add to home screen** (or **Add automatically**).
5. Tap **Add "Hearing Aids" Shortcut** and confirm the same way.

### Option B: Touch and Hold the App Icon

1. Find the **Audio Output** icon on your home screen or in your app list.
2. **Touch and hold** the icon for about one second until a small menu pops up.
3. Touch and hold **Phone Speaker**, then drag it onto an empty spot on your home screen.
4. Repeat for **Hearing Aids**.

### Option C: Add the 1x1 Home-Screen Widgets (Fallback)

If your home screen doesn't let you pin shortcuts with Option A or B:

1. **Touch and hold** an empty spot on your Pixel home screen.
2. Tap **Widgets**.
3. Scroll down and tap **Audio Output**.
4. Touch and hold the **Phone Speaker** 1x1 widget and drag it onto your home screen.
5. Repeat for the **Hearing Aids** 1x1 widget.

> **[Wave 4 Screenshot Placeholder — Pixel Home Screen With Both Icons]**  
> _Insert actual Pixel home-screen screenshot here during Wave 4 verification showing the **Phone Speaker** and **Hearing Aids** icons/widgets side by side._

---

## Step 3: Everyday Use — Play Music or Video Out Loud on Your Phone Speaker

When you are watching a video (like YouTube or in Chrome) or listening to music (like Spotify) in your hearing aids and want others nearby to hear it—or just want it out loud:

1. Go to your home screen and tap **Phone Speaker**.
2. Your Pixel's **audio controls** will pop up on the screen.
3. Tap **This phone** in the list. *(Exact label on your Pixel build will be confirmed during Wave 4 testing.)*
4. Tap **Done** (or tap anywhere outside the popup) to go back to your video or music.

Your video or music will now play through the Pixel's speaker, and **your hearing aids stay paired and connected**.

> **[Wave 4 Screenshot Placeholder — Pixel Audio Controls Showing "This phone"]**  
> _Insert actual Pixel screenshot here during Wave 4 verification showing the opened System Output Switcher (or Volume Panel fallback) with **This phone** highlighted._

---

## Step 4: Switch Back to Your Hearing Aids

When you are ready for video or music sound to go back into your hearing aids:

1. Go to your home screen and tap **Hearing Aids**.
2. When the audio controls pop up, tap **your hearing aids' name**.
3. Tap **Done** (or tap outside the popup).

> **[Wave 4 Screenshot Placeholder — Pixel Audio Controls Showing Hearing Aids Selected]**  
> _Insert actual Pixel screenshot here during Wave 4 verification showing the hearing aids listed and selectable in the Pixel Output Switcher._

---

## What to Expect in Common Situations

### What if no video or music is playing?
- The app still tries to open audio controls, or tells you **no active media was detected**.
- It will **never** falsely say `"Switched"` when nothing was changed.
- Simply start your video or music first, then tap **Phone Speaker** (or **Hearing Aids**) again.

### What if my hearing aids aren't connected?
- The app displays **No hearing aids connected**.
- Tapping **Hearing Aids** shows a gentle reminder to make sure your hearing aids are turned on and paired in **Settings > Connected devices** (or **Settings > Accessibility > Hearing devices**).
- Your phone speaker still works normally on its own.

> **[Wave 4 Screenshot Placeholder — Pixel Accessibility > Hearing devices Menu]**  
> _Insert actual Pixel screenshot here during Wave 4 verification showing the exact menu path on the target Pixel OS version._

### What if I am on a phone call?
- While you are on a regular phone call or video/voice call, the app shows a clear notice: **Phone call in progress — this app only controls media audio.**
- It will **not** interrupt or change your phone-call sound.
- To use the speakerphone during a call, tap the **Speaker** button directly on your Pixel's Phone call screen.

### What if my Pixel screen is locked?
- For your security, Android asks you to unlock your Pixel (with your fingerprint, face, or PIN) before opening audio controls from a locked screen.

---

## Need Help Checking If Everything Works?

Open the **Audio Output** app and tap **Help & Guide** anytime for an on-phone reminder of these steps, or tap **Device Diagnostics** at the bottom of the main screen to share a local technical summary with a family helper. (See [Privacy Statement](privacy.md) for why zero data ever leaves your phone.)
