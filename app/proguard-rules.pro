# Orhun - règles ProGuard/R8

# Pont JNI vers llama.cpp
-keep class com.harputoglu.orhun.ai.LlmNative { *; }
-keep class com.harputoglu.orhun.util.NativeLib { *; }
-keepclasseswithmembernames class * {
    native <methods>;
}

# Vosk / JNA
-keep class org.vosk.** { *; }
-keep class com.sun.jna.** { *; }
-dontwarn com.sun.jna.**
-dontwarn org.slf4j.**

# Modèles sérialisés et réflexion Room
-keep class com.harputoglu.orhun.data.local.entity.** { *; }
-keep class * extends androidx.room.RoomDatabase
-keep @androidx.room.Entity class * { *; }

# PDFBox : filtres JPEG2000 optionnels non inclus dans pdfbox-android
-dontwarn com.gemalto.jp2.JP2Decoder
-dontwarn com.gemalto.jp2.JP2Encoder

# TextView / Compose ne nécessite rien de spécial.
