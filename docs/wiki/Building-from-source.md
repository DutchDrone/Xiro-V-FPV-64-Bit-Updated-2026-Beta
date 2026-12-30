# Building from source

Source on `main` is the Android project at the repository root.

## Requirements

- **JDK 17** (`jvmToolchain(17)`, Java/Kotlin target 17)
- Android SDK with **API 35** (`compileSdk` / `targetSdk` 35)
- Create a machine-local `local.properties` with your SDK path (not committed)
- For the virtual drone: **Python 3** and **ffmpeg**

Gradle wrapper: **8.9**.

## Build

```bash
./gradlew assembleDebug
```

Release signing uses the debug certificate unless all of these environment variables are set before `./gradlew assembleRelease`:

- `XIRO_RELEASE_STORE_FILE`
- `XIRO_RELEASE_STORE_PASSWORD`
- `XIRO_RELEASE_KEY_ALIAS`
- `XIRO_RELEASE_KEY_PASSWORD`

## Tests

```bash
./gradlew testDebugUnitTest
tools/virtual-drone/run_integration.sh
```

The virtual-drone suite is loopback test tooling. It is not packaged in the APK. The mock emits synthetic Dam Square telemetry (`52.37310, 4.89250`).

## CI

GitHub Actions workflow `.github/workflows/ci.yml` runs on push/PR to `main`:

1. **Unit tests and debug APK** — JDK 17, `./gradlew testDebugUnitTest assembleDebug`
2. **Virtual-drone integration** — Python 3, ffmpeg, `tools/virtual-drone/run_integration.sh`

CI does not start an Android emulator and does not talk to drone hardware.
