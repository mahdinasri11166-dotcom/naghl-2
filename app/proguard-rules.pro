# Naghl Now — keep networking / media / OCR
-keep class com.offlineshare.** { *; }
-keepclassmembers class com.offlineshare.** { *; }

# ZXing
-keep class com.google.zxing.** { *; }
-keep class com.journeyapps.barcodescanner.** { *; }

# FFmpeg Kit
-keep class com.arthenica.ffmpegkit.** { *; }
-dontwarn com.arthenica.ffmpegkit.**

# ML Kit
-keep class com.google.mlkit.** { *; }
-dontwarn com.google.mlkit.**
-keep class com.google.android.gms.internal.mlkit_** { *; }

# Coroutines
-keepnames class kotlinx.coroutines.internal.MainDispatcherFactory {}
-keepnames class kotlinx.coroutines.CoroutineExceptionHandler {}
-keepclassmembers class kotlinx.coroutines.** { volatile <fields>; }

# Ok keep JSON
-keepclassmembers class * {
    @android.webkit.JavascriptInterface <methods>;
}

# Tesseract
-keep class com.googlecode.tesseract.** { *; }
-keep class com.googlecode.tesseract.android.** { *; }
-dontwarn com.googlecode.tesseract.**
