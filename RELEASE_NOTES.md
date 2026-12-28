# Samiksha Release Notes

## Version 2.0 — Zero-Knowledge End-to-End Encrypted Multi-Device Sync
**Release Date:** December 28, 2026

### Highlights
- **Client-Side End-to-End Encryption (Zero-Knowledge Privacy):**
  - Added optional **Google Sign-In + Cloud Sync** protected by client-side **AES-256-GCM** encryption (`PBKDF2-HMAC-SHA256`, 250,000 iterations) on both Android and the Web/iOS PWA.
  - All categories, daily scores, dates, reflections, and theme preferences are encrypted on the user's device before leaving the device, with opaque HMAC-SHA256 record IDs so neither the app owner nor Firebase database admins can read journal content or see which dates were logged.
  - Updated Cloud Firestore security rules to enforce strict per-user isolation and block any plaintext journal writes server-side, while automatically cleaning up any earlier unencrypted records.
- **Passphrase Setup & Multi-Device Unlock Experience:**
  - On first Google Sign-In, users create a personal **Sync Passphrase** (minimum 8 characters) with clear on-screen guidance explaining what is encrypted, how to unlock on additional devices, and why the passphrase must be saved safely (cannot be reset or recovered if forgotten).
  - Signing in on another phone, tablet, or computer prompts once for the passphrase to decrypt and keep entries synced in real time across Android, iPhone/iPad PWA, Mac, and PC.
  - **Local-Only Mode remains 100% supported:** Users who prefer not to sign in can continue using Samiksha completely offline on their device with JSON export/import backup.

### Previous Improvements Included in This Release
- **Explicit Save Controls & Auto-Save:**
  - Added dedicated **Save Check-In** and **Save Reflection** buttons on both Android and Web/PWA, with automatic saving of check-in scores whenever switching between days.
- **Installable iOS & Desktop PWA:**
  - Added Web App Manifest (`manifest.json`), iOS Safari standalone meta tags, 180×180 / 192×192 / 512×512 app icons, safe-area inset padding for iPhone notch/Dynamic Island and home indicator, and an offline shell Service Worker (`sw.js`).
- **Automated GitHub Pages Deployment:**
  - Configured relative asset paths (`./...`) and added `.github/workflows/deploy.yml` to publish `samiksha-desktop/` automatically on every push to `main`.
  - Added `installation-readme.txt` with step-by-step HTTPS deployment, iOS Safari Home Screen installation, and Firebase Authorized Domain instructions.

### Updating Existing Installations
- **Hosted Website & Installed iOS/Desktop PWAs:** Pushing to GitHub (`main`) automatically publishes the update via GitHub Pages. Online users pick up the new version automatically (on an iPhone/iPad Home Screen PWA, close and reopen the app once to refresh).
- **Native Android App:** Requires exporting/building a new APK/AAB and installing or publishing the updated build on Android devices.
