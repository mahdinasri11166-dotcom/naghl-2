# انتشار رسمی نقل نو ۲.۰.۰

## چک‌لیست قبل از انتشار

1. `./gradlew assembleRelease` (پس از تنظیم signing)
2. تست روی حداقل ۲ گوشی واقعی (ارسال + دریافت + QR + متادیتا + PIN)
3. تست زبان فارسی و یک زبان دیگر
4. Privacy Policy داخل اپ (`PrivacyActivity`) را بخوانید و در فروشگاه لینک دهید
5. `applicationId` در صورت نیاز به دامنه اختصاصی عوض شود

## امضای Release

در `app/build.gradle.kts`:

```kotlin
android {
    signingConfigs {
        create("release") {
            storeFile = file("keystore.jks")
            storePassword = System.getenv("KEYSTORE_PASSWORD")
            keyAlias = System.getenv("KEY_ALIAS")
            keyPassword = System.getenv("KEY_PASSWORD")
        }
    }
    buildTypes {
        release {
            signingConfig = signingConfigs.getByName("release")
            isMinifyEnabled = false
        }
    }
}
```

keystore را هرگز در Git نگذارید.

## فروشگاه‌ها

- GitHub Releases (APK + این ZIP سورس)
- Google Play: نیاز به حساب توسعه‌دهنده، Privacy Policy URL، تصاویر
- کافه‌بازار / مایکت: مشابه با سیاست هر فروشگاه

## نسخه

| فیلد | مقدار |
|------|--------|
| versionName | 2.0.0 |
| versionCode | 22 |
