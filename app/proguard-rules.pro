# Keep kotlinx.serialization classes and serializers
-keepattributes *Annotation*, InnerClasses
-dontnote kotlinx.serialization.AnnotationsKt

-keepclassmembers class kotlinx.serialization.json.** {
    *** Companion;
}
-keepclasseswithmembers class kotlinx.serialization.json.** {
    kotlinx.serialization.KSerializer serializer(...);
}
-keep,includedescriptorclasses class com.pyroquill.app.data.**$$serializer { *; }
-keepclassmembers class com.pyroquill.app.data.** {
    *** Companion;
}
-keepclasseswithmembers class com.pyroquill.app.data.** {
    kotlinx.serialization.KSerializer serializer(...);
}

# Keep enum values used in serialization
-keepclassmembers enum com.pyroquill.app.data.** { *; }

# OkHttp optional platform warnings
-dontwarn okhttp3.**
-dontwarn okio.**
-dontwarn org.conscrypt.**
-dontwarn org.bouncycastle.**
-dontwarn org.openjsse.**
