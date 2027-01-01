# Reticle — Beginner Installation Guide (Nothing Phone 2a)

This app is for your personal use. It has **no ads, no internet permission, and no tracking**.

---

## Option A — Easiest (copy the APK onto your phone)

1. Connect your Nothing Phone (2a) to your PC with a USB cable (or send the file to yourself via a private transfer / Quick Share / Nearby Share).
   - If using USB, swipe down on your phone's notification shade, tap **Charging this device via USB**, and pick **File transfer**.
2. Copy this file from your PC onto your phone's **Download** folder:
   ```text
   reticle-camera/app/build/outputs/apk/debug/app-debug.apk
   ```
3. On your phone, open the **Files** app → **Downloads** → tap **`app-debug.apk`**.
4. Android will say *"For your security, your phone is not allowed to install unknown apps from this source."*
   - Tap **Settings** → turn on **Allow from this source** → press **Back**.
5. Tap **Install**.
6. Open **Reticle** from your app drawer and tap **Allow Camera** (choose **While using the app**).

> **Note:** Android may show a *"Play Protect"* warning because the app is not from the Play Store. That is normal for personal apps you build yourself. Tap **More details → Install anyway**.

---

## Option B — USB Install (fastest for testing Step 2 and Step 3 updates)

1. On your Nothing Phone (2a), open **Settings → About phone → Software information**.
   - Tap **Build number** 7 times quickly until you see *"You are now a developer!"*
2. Go back to **Settings → System → Developer options**.
3. Turn on **USB debugging**.
4. Plug your phone into this PC with a USB cable.
5. When your phone pops up **"Allow USB debugging?"**, tick **Always allow from this computer** and tap **Allow**.
6. Then either tell me it's plugged in (I can install updates and read the probe report automatically), or run:
   ```powershell
   & "$env:LOCALAPPDATA\Android\Sdk\platform-tools\adb.exe" install -r "reticle-camera\app\build\outputs\apk\debug\app-debug.apk"
   ```

---

## What to test first (Step 1 + Camera2 Probe)

1. Open **Reticle** and make sure the live camera preview looks smooth.
2. Tap the large shutter button to take a photo.
   - Check that the thumbnail appears in the bottom-left circle.
   - Tap the thumbnail (or open your Gallery / Google Photos) and confirm it saved inside **DCIM / Reticle**.
3. Tap the flip icon (bottom-right) to test the front camera.
   - If you see a lens pill above the shutter button (e.g. `0.6x` / `1x`), test switching between them too.
4. Tap **`PROBE`** in the top-right corner of the app.
   - Tap **`COPY`** (or **`SAVE`** to save a `.txt` file to `Download/Reticle`).
   - Paste that report back to me so we know **exactly** which cameras, resolutions, frame rates (4K30 / 1080p60 / 1080p120), and manual controls (ISO / shutter / focus / WB / RAW) your Nothing Phone (2a) actually exposes to third-party apps.

Once you confirm Step 1 runs and share the probe report, we will build **Step 2** (Photo/Video/Pro modes, 0.6x/1x/2x zoom + pinch, tap-to-focus, exposure slider, flash, timer, grid, level, 4:3/16:9/1:1, ISO/shutter/WB/manual focus — hiding anything unsupported).
