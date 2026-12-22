# Android Native Implementation Guide
**Pace Plot for Android (`com.stridecircuit.paceplot`)**

This document details the native Kotlin + Jetpack Compose Android implementation in [`android/`](android/) designed for **$0/month** core map, routing, geocoding, weather, and local storage costs while syncing cleanly with Pace Plot's Firebase backend.

---

## 1. Technical Stack

* **UI**: Kotlin 2.0 + Jetpack Compose (Material 3) with Brand Terracotta (`#E15A2B`), Obsidian (`#0B0C0E`), Cream (`#FBF9F7`), and SafeGuard Emerald (`#10B981`)
* **Map Engine**: MapLibre Native SDK for Android (`org.maplibre.gl:android-sdk:11.5.1`)
* **Vector Tiles**: OpenStreetMap via OpenFreeMap Liberty style (Zero API key, $0/mo)
* **Routing & Geocoding**: OSRM Foot Routing + Komoot Photon / Nominatim API (Free OSM)
* **Live Weather**: Open-Meteo API (Zero API key)
* **Navigation Voice**: Native Android `TextToSpeech` with transient audio ducking (`AUDIOFOCUS_GAIN_TRANSIENT_MAY_DUCK`) + `VibrationEffect` haptics
* **Health & Biometrics**: Android Jetpack Health Connect (`androidx.health.connect:connect-client:1.1.0-alpha11`) + Native Bluetooth LE GATT Heart Rate Monitor (`0x180D` / `0x2A37`)
* **Local Storage**: Offline-first Room Database (SQLite) for saved routes, emergency contacts, run history, and 4-week training plan progress
* **Cloud Sync & Auth**: Firebase Auth + Firestore (`ai-studio-paceplot-29011bb5-3641-4453-92c0-c7b8e8a472b8`), aligned with `firebase-blueprint.json` and `firestore.rules` (gracefully operates offline-only until `android/app/google-services.json` is added)

---

## 2. Key Modules & Android Services

### Foreground Navigation Service (`service/NavigationService.kt`)
* Runs as a `FOREGROUND_SERVICE_LOCATION` service with persistent live distance/pace/turn notification.
* Continuous GPS polling via `FusedLocationProviderClient` plus an indoor/emulator **Sim Run** mode.
* Filters GPS jitter (< 2.5m), low-accuracy fixes (> 80m), and teleports (> 250m) via `GpsMathEngine`.
* Dispatches advance voice warnings at 35 meters, haptic vibration pulses at 10 meters, and off-route alerts (> 45m).

### Safety Scoring Engine (`domain/SafeRouteCalculator.kt`)
* Evaluates street safety using OpenStreetMap metadata tags:
  * `highway=footway|path|pedestrian`: +15 score bonus (traffic-free paths)
  * `lit=yes`: +10 score bonus (illuminated streets)
  * `sidewalk=both|left|right`: +8 score bonus (dedicated pedestrian buffer)
  * `highway=primary|trunk`: -30 penalty (avoids busy arterial roads)
* Generates 3 rotatable closed-loop variants per target distance & surface preference with offline geometric fallback and `.gpx` 1.1 export.

### Stride SafeGuard™ Emergency Live Beacon (`service/SafeGuardMonitor.kt`)
* Generates a shareable `https://stridecircuit.com/?track=stride-safe-<token>` live beacon session.
* Monitors accelerometer motion for unexpected stops (> 3 minutes) and runs a 45-second audible/haptic SOS countdown.
* Dispatches emergency GPS coordinates via native `SmsManager` (with automatic `ACTION_SENDTO` composer fallback if `SEND_SMS` permission is not granted).

---

## 3. Building & Testing Locally

```bash
cd android
gradle testDebugUnitTest assembleDebug
```

* Debug APK output: `android/app/build/outputs/apk/debug/app-debug.apk`
* To enable live Firebase Auth & Firestore cloud sync, download `google-services.json` for `com.stridecircuit.paceplot` from the Firebase Console and place it at `android/app/google-services.json`.
