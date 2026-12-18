# NTUTCSLLightControl

[![Android Build CI](https://github.com/Jimmy-Hu/NTUTCSLLightControl/actions/workflows/android.yml/badge.svg)](https://github.com/Jimmy-Hu/NTUTCSLLightControl/actions/workflows/android.yml)

Bluetooth Classic (SPP / RFCOMM) lighting controller ecosystem developed for **MIT: City Science Lab @ Taipei Tech (國立臺北科技大學城市科學實驗室)**.

## Projects

- **[AndroidBTControl](./AndroidBTControl)** — Modernized Android application (`tw.edu.ntut.csl.lightcontrol`) built with **Kotlin**, **Jetpack Compose (Material 3)**, **Coroutines/Flow**, and **Jetpack DataStore** targeting Android 8.0–16 (`minSdk 26`, `targetSdk 36`). Supports physical Arduino Due + HC-06 serial controllers as well as a built-in simulated HC-06 demo mode.

## Quick Build

```bash
cd AndroidBTControl
./gradlew testDebugUnitTest lintDebug assembleDebug
```

