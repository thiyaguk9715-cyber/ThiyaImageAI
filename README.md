# Thiya Image AI

Lightweight native Android Kotlin launcher dedicated exclusively to AI Image Generation and AI Photo Editing on Arena AI (`https://arena.ai/image`).

## Highlights

- **Direct Image Arena Launch** — Opens `https://arena.ai/image` directly on launch (never opens `https://arena.ai/`).
- **Nothing OS Inspired AMOLED UI** — Pure `#000000` black theme, subtle dot-matrix backdrop, minimal white typography, Nothing Red `#D71921` accents, and a custom vector AI Camera adaptive + monochrome icon.
- **AndroidX Browser Custom Tabs (`1.10.0`)** — Full-screen dark AMOLED toolbar, automatic URL bar hiding on scroll where supported, smooth 120 Hz transitions tuned for Nothing Phone (3a), and standard external browser fallback if no Custom Tabs provider is installed.
- **All Arena Image Features Preserved** — Text-to-image, image-to-image editing, single & multiple gallery uploads, model selection, side-by-side comparison, original-quality downloads, prompt copy/paste, Tamil & English prompt support, Google Login, and persistent login sessions.
- **Privacy & Footprint** — Only `INTERNET` and `ACCESS_NETWORK_STATE` permissions. No ads, no analytics, no custom backend, no API keys, and no unnecessary screens or menus.
- **Compatibility** — Android 8.0 (API 26) through Android 17 (API 37) compatible (`minSdk = 26`, `compileSdk = 36`, `targetSdk = 36`), edge-to-edge display cutout handling, adaptive resizability, and predictive back support.

## Project Structure

- `app/src/main/kotlin/com/thiya/imageai/AppConfig.kt` — Strict launch URL configuration (`https://arena.ai/image`).
- `app/src/main/kotlin/com/thiya/imageai/BrowserResolver.kt` — Respects default browser for persistent Google Login sessions, falls back across Custom Tabs providers and external browsers.
- `app/src/main/kotlin/com/thiya/imageai/CustomTabLauncher.kt` — Non-blocking Custom Tabs pre-warming and pure AMOLED `CustomTabsIntent` builder.
- `app/src/main/kotlin/com/thiya/imageai/LaunchState.kt` — Lifecycle state machine preventing infinite relaunch loops on Back navigation.
- `app/src/main/kotlin/com/thiya/imageai/NetworkMonitor.kt` — Live `ConnectivityManager` reachability monitoring.
- `app/src/main/kotlin/com/thiya/imageai/DotMatrixBackdropView.kt` — Lightweight static Nothing OS dot-matrix canvas.
- `app/src/main/kotlin/com/thiya/imageai/MainActivity.kt` — Smooth splash screen, edge-to-edge insets, offline error card with Retry, and immediate launch.

## Build

```bash
./gradlew :app:testDebugUnitTest :app:assembleDebug
```

Debug APK output:

```
app/build/outputs/apk/debug/app-debug.apk
```
