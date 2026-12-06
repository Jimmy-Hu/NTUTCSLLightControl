# CSL Light Control (`AndroidBTControl`)

Modernized Android Bluetooth Classic (SPP / RFCOMM) light controller and serial monitor for **City Science @ Taipei Tech (MIT Media Lab Cooperation)**, designed to communicate with **Arduino Due + HC-06** lighting hardware.

## Highlights

- **100% Kotlin + Jetpack Compose (Material 3)**: Reactive MVVM architecture (`LightControlViewModel` + app-scoped `LightControllerRepository`) with full edge-to-edge support (`minSdk 26`, `targetSdk 36`, `compileSdk 36`).
- **Modern Bluetooth Classic SPP Stack**:
  - Runtime permission orchestration across Android 8.0–11 (`ACCESS_FINE_LOCATION` for discovery) and Android 12–16 (`BLUETOOTH_CONNECT`, `BLUETOOTH_SCAN` with `neverForLocation`).
  - Paired device list, in-app nearby Bluetooth Classic discovery & one-tap pairing, explicit disconnect, quick reconnect, and optional insecure RFCOMM fallback for clone HC-06 modules.
  - Survives screen rotation, theme switching, and per-app language changes without dropping active RFCOMM sockets.
- **Hardware-Compatible Light Protocol & Custom Presets**:
  - Preserves default `"poweron"` and legacy `"powerof"` (single-`f`) commands for backward compatibility with original 2017 Arduino Due firmware.
  - User-editable primary power payloads, custom quick-command presets, configurable line endings (`LF`, `CRLF`, `CR`, `None`), and optional auto-send on connect persisted via Jetpack DataStore.
- **Multi-Mode Serial Terminal**:
  - Live `Text`, legacy `[char] (ASCII)` (`[A] (65),[B] (66)`), and `Hex` views with directional filters (`All`, `RX`, `TX`), byte counters, bounded 500-entry ring buffer, clipboard export, and auto-scroll.
- **Simulated HC-06 Demo Mode**:
  - Built-in virtual `HC-06 (CSL Light Simulator)` toggleable in **Devices & Settings** so full light control and serial terminal workflows can be tested on emulators or without physical hardware nearby.
- **Bilingual UI**: Complete English (`en`) and Traditional Chinese (`zh-TW` / `繁體中文`) localization with an in-app language switcher and custom `CS++` Adaptive Launcher Icon.

## Build & Verification

```bash
./gradlew testDebugUnitTest lintDebug assembleDebug assembleRelease
```

## Historical Release Notes

- **2026-11 (v2.0.0)**: Full Kotlin + Jetpack Compose (Material 3) modernization (`tw.edu.ntut.csl.lightcontrol`), Gradle Kotlin DSL + Version Catalog migration, Android 12–16 Bluetooth permission support, multi-byte RX formatter fix, Simulated HC-06 Demo Mode, bilingual `en`/`zh-TW` UI, and automated JUnit + Compose test suites.
- **2017-07-06 (v1.0)**:
  - Updated layout and removed `http://android-er.blogspot.com/` placeholder text.
  - Added vertical scrolling to received data views.
  - Displayed received ASCII codes in brackets separated by commas, e.g. `[A] (65),[B] (66)`.
  - Automatically cleared received text view when exceeding 100 lines.
