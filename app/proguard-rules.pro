# Promise-Me R8 / ProGuard Rules (Phase 1 Hardening)

# Preserve Kotlinx Serialization classes used for type-safe Navigation Compose routes
-keepattributes *Annotation*, InnerClasses
-dontnote kotlinx.serialization.AnnotationsKt
-keepclassmembers class kotlinx.serialization.json.** {
    *** Companion;
}
-keepclasseswithmembers class kotlinx.serialization.json.** {
    kotlinx.serialization.KSerializer serializer(...);
}
-keep,includedescriptorclasses class com.promiseme.**$$serializer { *; }
-keepclassmembers class com.promiseme.** {
    *** Companion;
}
-keepclasseswithmembers class com.promiseme.** {
    kotlinx.serialization.KSerializer serializer(...);
}

# Preserve Room entities and DAOs
-keep class * extends androidx.room.RoomDatabase
-keep @androidx.room.Entity class *
-dontwarn androidx.room.paging.**

# Preserve Tink cryptographic primitives
-keepclassmembers class * extends com.google.crypto.tink.shaded.protobuf.GeneratedMessageLite {
    <fields>;
}

# Strip debug/verbose logs in release builds to protect local usage privacy
-assumenosideeffects class android.util.Log {
    public static int v(...);
    public static int d(...);
}
