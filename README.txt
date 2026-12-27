================================================================================
SAMIKSHA WEB APP — PC & MAC INSTALLATION AND SHARING GUIDE
================================================================================

Samiksha is a warm editorial daily self-scoring and introspection journal that
runs 100% locally on your device (using IndexedDB / local storage with no
account or sign-in required).

The shareable PC & Mac package is located in the "samiksha-desktop" folder:
  - index.html             (Complete offline Samiksha web application)
  - manifest.webmanifest   (Desktop PWA install manifest)
  - sw.js                  (Offline service worker)
  - icon.svg               (Samiksha lotus-nib app icon)
  - start-windows.bat      (One-click Windows PC launcher)
  - start-mac.command      (One-click macOS Mac launcher)
  - package.json & electron-main.js (Optional native .exe / .dmg builder)

--------------------------------------------------------------------------------
PART 1: HOW TO PACKAGE & UPLOAD TO GOOGLE DRIVE FOR SHARING
--------------------------------------------------------------------------------
1. In Google AI Studio, open the project settings menu and click "Export as ZIP"
   (or download the project files to your computer).
2. Extract the downloaded ZIP file and locate the "samiksha-desktop" folder.
3. Compress the "samiksha-desktop" folder into a single ZIP file named
   "Samiksha-Desktop-Package.zip":
     - Windows: Right-click "samiksha-desktop" -> Compress to ZIP file.
     - Mac:     Right-click "samiksha-desktop" -> Compress "samiksha-desktop".
4. Open https://drive.google.com in your browser and sign in to Google Drive.
5. Click "+ New" -> "File upload" and select "Samiksha-Desktop-Package.zip"
   (or drag and drop the ZIP file directly into Google Drive).
6. To share it with others:
     - Right-click the uploaded ZIP in Google Drive -> "Share".
     - Add recipients or set General Access to "Anyone with the link" (Viewer).
     - Click "Copy link" and send it to anyone on PC or Mac!

--------------------------------------------------------------------------------
PART 2: INSTALLING ON WINDOWS (PC — WINDOWS 10 / 11)
--------------------------------------------------------------------------------
Step 1: Download "Samiksha-Desktop-Package.zip" from Google Drive.
Step 2: Right-click the ZIP file -> "Extract All..." and choose a permanent
        folder (for example, Documents\Samiksha).
Step 3: Open the extracted folder and double-click "start-windows.bat".
        (If Windows SmartScreen shows a prompt, click "More info" -> "Run anyway".)
        Samiksha will open automatically in Microsoft Edge or Google Chrome at
        http://127.0.0.1:8765/index.html.
Step 4: Install as a Standalone Desktop App:
        - In Microsoft Edge or Google Chrome, click the "Install App" button in
          the top-right bar of Samiksha (or the install icon in the browser's
          address bar), then click "Install".
        - Samiksha will now appear in your Start Menu and Desktop as its own
          standalone app window!

Quick Zero-Install Alternative (Windows):
  You can also simply double-click "index.html" directly to open Samiksha in
  your browser with no local server at all.

--------------------------------------------------------------------------------
PART 3: INSTALLING ON MAC (macOS)
--------------------------------------------------------------------------------
Step 1: Download "Samiksha-Desktop-Package.zip" from Google Drive and
        double-click it to unzip into a permanent folder (e.g., Applications or
        Documents/Samiksha).
Step 2: First-time permission for the Mac launcher (one time only):
        - Open Terminal, type: chmod +x 
        - Drag "start-mac.command" into the Terminal window and press Enter.
Step 3: Double-click "start-mac.command" (or right-click -> Open if macOS asks
        to confirm). Samiksha opens automatically at http://127.0.0.1:8765/index.html.
Step 4: Install as a Standalone Mac App:
        - In Safari (macOS Sonoma or newer): Click "File" -> "Add to Dock...".
        - In Google Chrome / Brave / Edge: Click "Install App" in Samiksha's
          top bar (or the install icon in the address bar) -> "Install".
        - Samiksha will now launch from your Dock or Launchpad in its own window!

Quick Zero-Install Alternative (Mac):
  You can also double-click "index.html" directly to run Samiksha locally in
  Safari or Chrome immediately.

--------------------------------------------------------------------------------
PART 4: OPTIONAL — BUILD STANDALONE .EXE (WINDOWS) & .DMG (MAC) INSTALLERS
--------------------------------------------------------------------------------
If you want native double-click installers (.exe for Windows / .dmg for Mac)
instead of a browser-installed app, install Node.js (https://nodejs.org) and
run these commands inside the "samiksha-desktop" folder:

  npm install
  npm run build:win     (creates Windows .exe installer in dist/)
  npm run build:mac     (creates macOS .dmg installer in dist/)

--------------------------------------------------------------------------------
PART 5: MOVING YOUR JOURNAL DATA BETWEEN PC, MAC, AND ANDROID
--------------------------------------------------------------------------------
All journal data stays 100% local on your device. To back up or sync between
devices without any cloud account:
  1. Open Samiksha -> click "Backup" (Desktop) or the Settings gear icon
     (Android) -> "Export JSON".
  2. Save the .json backup file (you can also store this backup in Google Drive).
  3. On your other device, open Samiksha -> Backup/Settings -> "Import JSON"
     and select the file to safely validate and merge your categories, scores,
     and reflections without overwriting existing history.
================================================================================
