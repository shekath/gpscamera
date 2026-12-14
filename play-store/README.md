# Publishing GPS Stamp Camera on Google Play

Everything needed for the Play Console is in this folder. **New to Play Console?** Open `guide/index.html` in a browser: a click-by-click checklist with copy buttons.

| What | File |
|---|---|
| App bundle to upload | `../apk/GPSStampCamera-v1.2.2.aab` (signed with your upload key, version 1.2.2 / code 5, target API 36) |
| App title (30 chars) | `listing/en-US/title.txt` |
| Short description (80 chars) | `listing/en-US/short-description.txt` |
| Full description (4000 chars) | `listing/en-US/full-description.txt` |
| Release notes | `listing/en-US/release-notes.txt` |
| App icon 512 × 512 | `graphics/icon-512.png` |
| Feature graphic 1024 × 500 | `graphics/feature-graphic-1024x500.png` |
| Phone screenshots 1080 × 1920 (8) | `graphics/screenshot-01…08-*.png` |
| Privacy policy | `privacy-policy.md`, web page `../docs/privacy-policy.html` |
| Data safety answers | `data-safety.md` |
| Other declarations, content rating, category | `app-content-declarations.md` |
| Source of the graphics | `source/` (re-render with `node play-store/source/render.js`) |

---

## Step 1 – Before you start

1. **Developer account.** Sign up at play.google.com/console (one-time US$25 fee) and complete identity verification.
2. **Package name.** The app id is `com.gpsstamp.camera`. It must be unique on Play and **can never be changed after the first upload**. Open `https://play.google.com/store/apps/details?id=com.gpsstamp.camera`; if an app already exists there, ask for the id to be changed and the bundle rebuilt before uploading.
3. **Upload key.** You received `gpsstamp-upload-key.jks` and `KEY-INFO.txt` (password) separately. They are **not** in this repository. Back them up somewhere safe: you need them to sign every future update. If they are lost, Google Play support can reset the upload key.

## Step 2 – Publish the privacy policy

Play requires a public privacy policy because the app uses the camera, location and microphone.

1. The policy names **SSAlabs** as the developer and **contact@shekathali.com** as the contact. Make sure that mailbox receives mail.
2. Host it. The repository is public, so GitHub Pages is free: GitHub → repository **Settings → Pages → Build and deployment → Deploy from a branch**, branch `claude/youthful-davinci-i7aglg`, folder `/docs`, Save.
3. After a minute it is live at `https://shekath.github.io/gpscamera/privacy-policy.html`. The app's Settings screen and first-run dialog already link to this address. If you host it elsewhere, change `privacy_url` in `app/src/main/res/values/strings.xml` and rebuild.

## Step 3 – Create the app

Play Console → **Create app**:
- App name: `GPS Stamp Camera: Geotag Photo`
- Package name: `com.gpsstamp.camera` (click **Check availability**; must match the bundle)
- Default language: English (United States), or English (India)
- App or game: **App**. Free or paid: **Free**
- Developer name shown on Play: **SSAlabs** (set in Play Console → Settings → Developer account)
- Contact email: **contact@shekathali.com**
- Accept the declarations

## Step 4 – Store listing

**Grow users → Store presence → Main store listing**: paste the title, short and full description, then upload:
- App icon: `graphics/icon-512.png`
- Feature graphic: `graphics/feature-graphic-1024x500.png`
- Phone screenshots: all 8 `graphics/screenshot-*.png`, in order

The screenshots recreate the app's real screens (same layout and the same stamp drawing code) with sample locations and stock photos. If you can, also take a few real screenshots on your phone and add them. Play asks that screenshots show the actual in-app experience.

Tablet screenshots are optional. Leave them empty.

## Step 5 – App content

**Policy and programs → App content**: fill in every section using `app-content-declarations.md` and `data-safety.md`.

## Step 6 – Upload the bundle and test

**New personal developer accounts must run a closed test first:** at least **12 testers** opted in for **14 days in a row** before you can apply for production access. Organisation accounts can go straight to production.

1. **Test and release → Testing → Closed testing → Create track** (or use "Alpha").
2. Add testers (an email list or a Google Group), save.
3. **Create new release.** When asked about app signing, keep **"Use Google-generated key"** (Play App Signing). Your `.jks` is only the *upload* key.
4. Upload `apk/GPSStampCamera-v1.2.2.aab`.
5. Release name `1.2.2`. Paste the release notes from `listing/en-US/release-notes.txt`.
6. **Review release → Start rollout.** Share the opt-in link with your testers.
7. After 14 days with 12+ testers: **Dashboard → Apply for production**, answer the short questionnaire, then promote the release to Production.

Google's first review usually takes a few days.

## Step 7 – Future updates

1. Increase the version: in `build-apk.sh` the defaults `VERSION_NAME` / `VERSION_CODE`, and the same numbers in `app/build.gradle`. **The version code must always go up.**
2. Build a signed bundle:
   ```bash
   UPLOAD_KEYSTORE=/path/to/gpsstamp-upload-key.jks UPLOAD_KS_PASS='your-password' ./build-apk.sh
   ```
   Or with Android Studio: **Build → Generate Signed App Bundle** with the same key.
3. CI alternative: add repository secrets `UPLOAD_KEYSTORE_BASE64` (output of `base64 -w0 gpsstamp-upload-key.jks`) and `UPLOAD_KS_PASS`. Every push then produces a Play-ready `.aab` in the workflow's `GPSStampCamera-apk` artifact.

## Before the app grows: map tiles

The map on the stamp uses free public tile servers: OpenStreetMap, OpenTopoMap and Esri World Imagery. That is fine for testing and a small user base, but:
- OpenStreetMap's tile policy does not allow heavy use by apps with many users;
- Esri's imagery terms expect commercial apps to use an ArcGIS account.

If the app picks up many users, switch `MapTiles.url()` to a provider with an API key and a free tier (MapTiler, Stadia Maps or Thunderforest, for example), and update the attribution and privacy policy.
