# Carrom Pool Shot Assistant — Android Studio & APK Build Guide

Designed specifically for **Carrom Pool by Miniclip** using supported screen analysis (`PickVisualMedia` & `MediaProjection`) and manual board calibration without modifying the game or bypassing game security.

## Requirements
- Android Studio Meerkat or newer
- JDK 17+
- Android SDK 36 (`compileSdk = 36`, `minSdk = 24`, `targetSdk = 36`)

## Build Debug APK (Command Line)
```bash
./gradlew :app:assembleDebug
```
Output APK: `app/build/outputs/apk/debug/app-debug.apk`

## Build Release APK (Android Studio)
1. Open the project root directory in Android Studio and let Gradle sync finish.
2. Select **Build > Generate Signed App Bundle / APK... > APK**.
3. Choose or create your upload keystore and select the `release` build variant.

## Run Unit Tests
```bash
./gradlew :app:testDebugUnitTest
```
