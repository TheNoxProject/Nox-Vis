# Nox Diet - R8 / ProGuard rules for release builds.

# Keep kotlinx-serialization generated serializers and @Serializable models.
-keepattributes *Annotation*, InnerClasses, Signature, RuntimeVisibleAnnotations
-dontnote kotlinx.serialization.AnnotationsKt
-keepclassmembers class kotlinx.serialization.json.** { *** Companion; }
-keepclasseswithmembers class kotlinx.serialization.json.** { kotlinx.serialization.KSerializer serializer(...); }
-keep,includedescriptorclasses class com.noxproject.noxdiet.**$$serializer { *; }
-keepclassmembers class com.noxproject.noxdiet.** {
    *** Companion;
}
-keepclasseswithmembers class com.noxproject.noxdiet.** {
    kotlinx.serialization.KSerializer serializer(...);
}

# Retrofit / OkHttp
-dontwarn okhttp3.**
-dontwarn okio.**
-dontwarn retrofit2.**
-keepattributes Exceptions
-if interface * { @retrofit2.http.* <methods>; }
-keep,allowobfuscation interface <1>

# Room entities and DAOs are handled by generated code; keep the generated database impl.
-keep class * extends androidx.room.RoomDatabase
-dontwarn androidx.room.paging.**

# Glance widget receiver must survive shrinking.
-keep class com.noxproject.noxdiet.widget.** { *; }
