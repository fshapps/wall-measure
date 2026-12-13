# WallMeasure

Native Android application (Kotlin + Jetpack Compose + ARCore + Depth API) for measuring the **width, height, and area** of full walls, floor-up wall sections, and floating mid-wall sections directly in 3D—with no physical reference object required.

## Features
- **3-Tap Wall & Floor-Up Section Measurement**: Mark bottom-left and bottom-right along the baseboard to lock horizontal width and a gravity-aligned vertical wall plane (`WallPlane`), then tilt up to the ceiling (or any target height) for true plumb height—even on blank painted walls or wide walls requiring left-to-right panning.
- **2-Tap Floating Mid-Wall & Multi-Section Support**: Outline arbitrary rectangular regions anywhere on a locked wall plane (e.g., TV space, framed artwork, backsplash above a counter) with automatic height-above-floor calculation.
- **ARCore + Depth API**: Uses `PlaneFindingMode.HORIZONTAL_AND_VERTICAL` and `DepthMode.AUTOMATIC` with rolling median smoothing (`HitPointSmoother`) and graceful plane fallback.
- **Live Units & Named Scan Persistence**: Toggle `ft/in` (`sq ft`) ↔ `m` (`m²`) anytime, and name/save/rename/copy/delete scans locally via lightweight atomic JSON storage (`saved_scans.json`).

## Project Structure
- `app/src/main/java/com/wallmeasure/domain/geometry/` — Pure-Kotlin 3D math (`Vec3`, `Mat4`, `Ray3D`, `WallPlane`, `WallMeasurementEngine`, `HitPointSmoother`, `WallUnitFormatter`)
- `app/src/main/java/com/wallmeasure/data/` — Atomic local JSON persistence (`FileSavedScansStore`)
- `app/src/main/java/com/wallmeasure/ar/` — ARCore session manager, Depth/plane hit resolver, and OpenGL ES 2.0 renderers
- `app/src/main/java/com/wallmeasure/ui/measure/` — Compose Material 3 AR HUD, `ArMeasureViewModel`, and `SavedScansSheet`

## Build & Test
Requires JDK 17+ and Android SDK 35:

```bash
./gradlew testDebugUnitTest
./gradlew assembleDebug
```

Install on an ARCore-compatible Android device:

```bash
adb install app/build/outputs/apk/debug/app-debug.apk
```

## License
This project is licensed under the MIT License — see [LICENSE](LICENSE) for details.
