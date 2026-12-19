# Build Naghl Now (Android APK)

## Requirements
- JDK 17
- Android SDK 35
- Network (FFmpeg Kit + ML Kit from Maven)

## Local
```bash
chmod +x gradlew
./gradlew assembleDebug
# APK: app/build/outputs/apk/debug/app-debug.apk
```

## GitHub Actions
1. Push the **contents of this Android folder** as the repository root
2. Workflow `.github/workflows/build-apk.yml` runs on push to main
3. Download artifact **NaghlNow-debug-apk**

## Version
See `app/build.gradle.kts` → versionName / versionCode

## Notes
- Cleartext HTTP enabled for LAN transfers
- OCR (PDF→Word) uses ML Kit Latin model
- FFmpeg used for metadata strip + video compress
