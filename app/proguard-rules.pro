# SK — правила ProGuard/R8.

# Room
-keep class * extends androidx.room.RoomDatabase { <init>(); }
-dontwarn androidx.room.paging.**

# Kotlinx Serialization
-keepattributes *Annotation*, InnerClasses
-dontnote kotlinx.serialization.**
-keepclassmembers class com.sk.app.** {
    *** Companion;
}
-keepclasseswithmembers class com.sk.app.** {
    kotlinx.serialization.KSerializer serializer(...);
}
-keep,includedescriptorclasses class com.sk.app.**$$serializer { *; }

# Compose
-dontwarn androidx.compose.**

# Entities / DTO
-keep class com.sk.app.data.db.entity.** { *; }

# App
-keep class com.sk.app.SkApplication { *; }
