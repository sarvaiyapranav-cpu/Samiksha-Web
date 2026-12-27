================================================================================
SAMIKSHA WEB APP — PC & MAC INSTALLATION AND SHARING GUIDE
================================================================================

Samiksha is a warm editorial daily self-scoring and introspection journal that
runs 100% locally on your device (using IndexedDB / local storage with no
account or sign-in required).

Included in this package:
  - index.html             (Complete offline Samiksha web application)
  - manifest.webmanifest   (Desktop PWA install manifest)
  - sw.js                  (Offline service worker)
  - icon.svg               (Samiksha lotus-nib app icon)
  - start-windows.bat      (One-click Windows PC launcher)
  - start-mac.command      (One-click macOS Mac launcher)
  - package.json & electron-main.js (Optional native .exe / .dmg builder)

--------------------------------------------------------------------------------
INSTALLING ON WINDOWS (PC — WINDOWS 10 / 11)
--------------------------------------------------------------------------------
1. Extract this ZIP package to a permanent folder (e.g., Documents\Samiksha).
2. Double-click "start-windows.bat".
   (If Windows SmartScreen appears, click "More info" -> "Run anyway".)
   Samiksha opens automatically at http://127.0.0.1:8765/index.html.
3. Click "Install App" in Samiksha's top bar (or the install icon in Microsoft
   Edge / Google Chrome's address bar) -> "Install" to add Samiksha to your
   Start Menu and Desktop.

Quick Zero-Install Alternative:
  Double-click "index.html" directly to open Samiksha offline in any browser.

--------------------------------------------------------------------------------
INSTALLING ON MAC (macOS)
--------------------------------------------------------------------------------
1. Unzip this package into a permanent folder (e.g., Documents/Samiksha).
2. First-time setup (one time only): open Terminal, type "chmod +x ", drag
   "start-mac.command" into the Terminal window, and press Enter.
3. Double-click "start-mac.command" (or right-click -> Open).
   Samiksha opens automatically at http://127.0.0.1:8765/index.html.
4. Add as a standalone Mac app:
   - Safari (macOS Sonoma+): File -> Add to Dock...
   - Chrome / Edge / Brave:  Click "Install App" in Samiksha's top bar.

Quick Zero-Install Alternative:
  Double-click "index.html" directly to open Samiksha offline in Safari/Chrome.

--------------------------------------------------------------------------------
OPTIONAL: BUILD NATIVE .EXE / .DMG INSTALLERS (ELECTRON)
--------------------------------------------------------------------------------
With Node.js (https://nodejs.org) installed, open a terminal in this folder and run:
  npm install
  npm run build:win     (builds Windows .exe installer in dist/)
  npm run build:mac     (builds macOS .dmg installer in dist/)

--------------------------------------------------------------------------------
SHARING VIA GOOGLE DRIVE & BACKING UP DATA
--------------------------------------------------------------------------------
- To share this package: compress this folder into a .zip file, upload it to
  https://drive.google.com (+ New -> File upload), right-click -> Share.
- To back up or move your journal between PC, Mac, and Android:
  Click "Backup" -> "Export JSON" to save a backup file, and "Import JSON" on
  any other device to securely validate and merge your journal data.
================================================================================
