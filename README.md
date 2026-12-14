# GPS Stamp Camera (Android)

A GPS map camera for Android that needs **no login or account**. It stamps every photo with a
map, address, coordinates, date/time, weather and compass heading. You can pick from **8 stamp templates**.

**Download:** [`apk/GPSStampCamera-v1.2.2.apk`](apk/GPSStampCamera-v1.2.2.apk). Copy it to your phone,
open it, and allow "Install unknown apps" when Android asks. Works on Android 7.0 (API 24) and newer; targets Android 16 (API 36).

**Publishing on Google Play:** see [`play-store/README.md`](play-store/README.md). It covers the signed `.aab`
(`apk/GPSStampCamera-v1.2.2.aab`), store listing text, icon, feature graphic, screenshots, privacy policy and
Data safety answers.

## Features

| Area | What it does |
|---|---|
| Modes | **Share Photo** (the share menu for WhatsApp, Gmail, Drive and so on opens right after each shot), **Photo**, **Video** |
| Video | Records MP4 (720×960 or 1080×1440, with sound) with the GPS stamp **burned into the video**; the time on the stamp updates every second. After recording: Share / Play |
| Camera | Live preview, tap to focus, pinch to zoom, flash (off / auto / on), front/back camera, 3/5/10 s timer, grid, volume-key shutter |
| Live stamp | The stamp is drawn on the preview exactly as it will be saved. Swipe left/right on the preview to change template |
| Location | GPS + network fix, accuracy, altitude, reverse-geocoded place name and full address (uses the phone's built-in geocoder) |
| Map | Map thumbnail on the stamp: Standard (OpenStreetMap), Satellite, Terrain, Hybrid; zoom 12–19; tiles cached offline for 14 days |
| Weather | Temperature, conditions, humidity, wind, pressure from Open-Meteo (free, no API key) |
| Compass | Heading from the rotation-vector sensor (e.g. `NE 48°`) |
| Formats | Coordinates as Decimal, DMS, Degrees + minutes, or UTM; 6 date formats; 12/24 h; GMT offset; metric/imperial |
| Custom text | Title / project name and a note line |
| Styling | Stamp at top or bottom, 8 accent colours, background opacity, text size |
| Saving | Photos: JPEG to `Pictures/GPS Stamp Camera` with GPS EXIF tags (option to also keep the un-stamped original). Videos: `Movies/GPS Stamp Camera` |
| Gallery | Built-in gallery of your photos and videos, with full-screen view, video playback, share and delete |
| Privacy | No account, no analytics, no ads. Network is only used for map tiles and weather |

### Templates

1. **Classic**: dark card with map, place, address, coordinates, date/time
2. **Advanced**: Classic plus chips for weather, humidity, wind, pressure, compass, altitude, accuracy
3. **Minimal**: shadowed text in the corner with a small map, no background
4. **Report**: full-width "site report" bar with a coloured title header and a data table
5. **Coordinates**: large coordinates on a band, for survey work
6. **Badge**: compact pill-shaped badge with a round map
7. **Ribbon**: coloured title ribbon on top, details on a gradient at the bottom
8. **Field Log**: monospaced log with every reading and a crosshair map

Every template follows the "Show on stamp" toggles in Settings (map, address, lat/long, date & time,
time zone, weather, compass, altitude, accuracy, note, app tag).

## Building

### Android Studio / Gradle

Open the folder in Android Studio, or run:

```bash
./gradlew assembleDebug
```

The APK is written to `app/build/outputs/apk/debug/`. GitHub Actions (`.github/workflows/build-apk.yml`)
builds debug and release APKs on every push and uploads them as the `GPSStampCamera-apk` artifact.

### Without Android Studio (Debian/Ubuntu)

`build-apk.sh` builds a signed APK using only command-line tools from the distro:

```bash
sudo apt-get install android-sdk-platform-23 android-sdk-build-tools dalvik-exchange apksigner zipalign openjdk-17-jdk
```

```bash
./build-apk.sh
```

The first run creates a signing key at `~/.android/gpsstamp-release.jks`. Keep that file: Android only
installs an update over an existing install when both are signed with the same key.

## Project layout

```
app/src/main/java/com/gpsstamp/camera/
  CameraActivity.java     camera preview, controls, capture pipeline
  StampRenderer.java      all 8 templates (one renderer for preview, picker and saved photo)
  LocationTracker.java    GPS/network location, geocoding, compass, triggers map + weather fetches
  MapTiles.java           slippy-map tile download, stitching and cache
  Weather.java            Open-Meteo current weather
  Formats.java            coordinate (incl. UTM), date, unit formatting
  VideoPipeline.java      OpenGL path for video: camera frames + stamp overlay -> preview and encoder
  PhotoSaver.java         MediaStore save (photos + videos) + GPS EXIF
  TemplatesActivity.java  template picker with live previews
  SettingsActivity.java   all options, with a live stamp preview
  GalleryActivity.java / ViewerActivity.java
```

The app uses only the Android framework (no AndroidX or third-party libraries), so the APK is about 120 KB.

## Attribution

Map data © OpenStreetMap contributors, © OpenTopoMap (CC-BY-SA), imagery © Esri and its partners.
Weather data by [Open-Meteo.com](https://open-meteo.com). The tile servers have fair-use policies. They are
fine for personal use. If you distribute the app widely, switch to a tile provider you have an agreement with
(edit `MapTiles.url`).
