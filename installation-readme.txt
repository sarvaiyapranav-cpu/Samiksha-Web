================================================================================
SAMIKSHA WEB APP — iOS (iPHONE & iPAD) PWA DEPLOYMENT & INSTALLATION GUIDE
================================================================================

This guide explains how to host Samiksha web app over HTTPS and install it onto
an iPhone or iPad Home Screen as a full-screen standalone Progressive Web App
(PWA) that runs locally with no sign-in required.

All web PWA files are located inside the "samiksha-desktop" folder:
  - index.html             (Main app with iOS meta tags and safe-area layout)
  - manifest.json          (Web App Manifest with 192x192 & 512x512 icons)
  - sw.js                  (Offline shell service worker; skips API requests)
  - apple-touch-icon.png   (180x180 iOS Home Screen icon)
  - icon-192.png           (192x192 PWA icon)
  - icon-512.png           (512x512 PWA icon)
  - icon.svg               (Vector icon)

--------------------------------------------------------------------------------
STEP 1: HOST / DEPLOY THE WEB APP OVER HTTPS
--------------------------------------------------------------------------------
iOS requires a secure HTTPS URL to install a PWA cleanly and enable offline
support. Export your project ZIP from AI Studio, unzip it, and deploy the
"samiksha-desktop" folder using any of the options below:

Option A — GitHub Pages (Recommended, Free HTTPS)
  1. Push this project to a GitHub repository using the GitHub button in AI Studio.
  2. Open your repository on GitHub -> "Settings" -> "Pages".
  3. Under "Build and deployment" -> "Source", select "GitHub Actions".
  4. The included workflow (.github/workflows/deploy.yml) will deploy the
     "samiksha-desktop" folder automatically (or click Actions -> "Deploy
     Samiksha PWA to GitHub Pages" -> "Run workflow").
  5. GitHub Pages publishes your live HTTPS URL:
     https://<your-username>.github.io/<your-repo-name>/

Option B — Netlify Drop (Fastest Drag-and-Drop, Free)
  1. Go to https://app.netlify.com/drop in your browser.
  2. Drag and drop the "samiksha-desktop" folder onto the page.
  3. Netlify immediately publishes the app and gives you an HTTPS URL
     (for example: https://samiksha-journal.netlify.app).

Option B — Vercel
  1. Install Node.js (https://nodejs.org) if not installed.
  2. Open a terminal inside the "samiksha-desktop" folder and run:
       npx vercel --prod
  3. Follow the prompts to receive your live HTTPS URL.
  (Or push the repo to GitHub, import it at https://vercel.com/new, and set the
   Root Directory to "samiksha-desktop".)

Option C — Google Cloud Run
  1. Place a minimal Dockerfile inside "samiksha-desktop":
       FROM nginx:alpine
       COPY . /usr/share/nginx/html
       EXPOSE 8080
       RUN sed -i 's/listen  *80;/listen 8080;/' /etc/nginx/conf.d/default.conf
  2. From inside "samiksha-desktop", deploy with the Google Cloud CLI:
       gcloud run deploy samiksha-web-app --source . --region us-central1 --allow-unauthenticated
  3. Cloud Run prints your live HTTPS service URL.

--------------------------------------------------------------------------------
STEP 2: INSTALL ON iPHONE OR iPAD (USING SAFARI)
--------------------------------------------------------------------------------
1. Open the Safari browser on your iPhone or iPad.
2. Visit your deployed HTTPS URL (e.g., your Netlify, Vercel, or Cloud Run link).
3. Wait for Samiksha to finish loading.
4. Tap the Share icon:
   - On iPhone: the square with an upward arrow at the bottom center of Safari.
   - On iPad: the square with an upward arrow in the top-right toolbar.
5. Scroll down the Share sheet and tap "Add to Home Screen".
6. Confirm the app name ("Samiksha") and icon preview, then tap "Add" in the
   top-right corner.
7. Return to your Home Screen and tap the new Samiksha icon — it now opens in
   full-screen standalone mode without Safari's address bar!

--------------------------------------------------------------------------------
STEP 3: TROUBLESHOOTING NOTES
--------------------------------------------------------------------------------
- Use Safari on iOS (not Chrome or Firefox):
  Apple's "Add to Home Screen" standalone PWA installation works most reliably
  in Safari on iPhone and iPad. If you don't see "Add to Home Screen", make
  sure you opened the link in Safari rather than an in-app browser (like Gmail,
  Messages, or Instagram).
- Must be served over HTTPS:
  Service workers, offline caching, and full PWA features require an HTTPS URL.
  Opening index.html as a local file or over plain HTTP will not install as a
  proper standalone PWA on iOS.
- Updating after a new deployment:
  If you deploy changes and your iPhone still shows an older version, close the
  Samiksha app from the iOS App Switcher and reopen it (or pull down / reload
  in Safari). The service worker automatically refreshes the cached shell when
  online.
- Data stays local on your device:
  Journal entries are saved locally in IndexedDB/localStorage on your iPhone or
  iPad. Use the "Backup" button in Samiksha to export a JSON backup before
  clearing Safari website data or switching devices.

--------------------------------------------------------------------------------
STEP 4: CUSTOMIZING THE APP ICONS (OPTIONAL)
--------------------------------------------------------------------------------
We generated ready-to-use Samiksha lotus-nib PNG icons directly in
"samiksha-desktop/":
  - apple-touch-icon.png  (180x180 px — used for iPhone/iPad Home Screen)
  - icon-192.png          (192x192 px — standard PWA icon)
  - icon-512.png          (512x512 px — high-res PWA & splash icon)

If you ever want to swap in different artwork, simply replace those three PNG
files using the exact same filenames and pixel dimensions (180x180, 192x192,
and 512x512) and redeploy. For iOS, keep apple-touch-icon.png opaque (no
transparent corners), as iOS applies its own rounded icon mask automatically.

--------------------------------------------------------------------------------
STEP 5: OPTIONAL END-TO-END ENCRYPTED MULTI-DEVICE CLOUD SYNC
--------------------------------------------------------------------------------
Samiksha still works 100% locally without signing in. If you want your daily
scores, reflections, and custom categories to sync automatically across your
phone, tablet, and computer with zero-knowledge privacy:
  1. Open Settings / Cloud Sync in Samiksha and tap "Sign in with Google".
  2. On your first signed-in device, create a personal Sync Passphrase (at least
     8 characters). All categories, scores, dates, and reflections are encrypted
     on your device with AES-256-GCM before upload — neither the app owner nor
     Firebase database admins can read your journal content.
  3. On any additional device (Android, iPhone, Mac, PC), sign in with the same
     Google account and enter your Sync Passphrase once to decrypt and sync.
     Keep your passphrase safe (for example, in a password manager), because no
     one — including admins — can recover or reset it if forgotten.
  4. One-time GitHub Pages setup for Google Sign-In on the web:
     - Open the Firebase Console (https://console.firebase.google.com) for
       project "gen-lang-client-0356632336".
     - Go to Authentication -> Settings -> Authorized domains -> Add domain.
     - Add your GitHub Pages hostname: <your-username>.github.io
     - Once added, Google Sign-In works seamlessly on GitHub Pages, iOS Safari
       PWA, desktop browsers, and the Android app.
================================================================================

