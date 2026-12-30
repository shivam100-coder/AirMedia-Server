# Android Build & APK Guide

## Build in Android Studio
1. Clone or open the repository root in **Android Studio** (compatible with AGP `9.1.1`, Kotlin `2.4.21`, Java `11+`).
2. Wait for Gradle Sync to download dependencies (`androidx.datastore`, `com.google.zxing:core`, Compose BOM, Material 3).
3. Select a connected Android device or emulator and click **Run**, or build the APK from the menu:
   - **Build → Build Bundle(s) / APK(s) → Build APK(s)**
4. Locate the generated debug APK at:
   `app/build/outputs/apk/debug/app-debug.apk`

## Build via Command Line
```bash
./gradlew :app:assembleDebug
```

## Run Unit Tests
```bash
./gradlew :app:testDebugUnitTest
```

## Release Signing (Production APK/AAB)
Configure signing credentials via environment variables (never commit `.jks` keystores or passwords to Git):
- `KEYSTORE_PATH`
- `STORE_PASSWORD`
- `KEY_PASSWORD`

Then run:
```bash
./gradlew :app:assembleRelease
```
