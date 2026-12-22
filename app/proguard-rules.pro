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

# Keep ML Kit Text Recognition, VisionKit JNI, and bundled Protobuf classes intact under R8
-keep class com.google.mlkit.** { *; }
-keep class com.google.android.libraries.vision.** { *; }
-keep class com.google.android.gms.internal.mlkit_vision_text_bundled_common.** { *; }
-keep class com.google.android.gms.internal.mlkit_vision_text_common.** { *; }
-keep class com.google.android.gms.internal.mlkit_vision_common.** { *; }
-keep class com.google.android.gms.internal.mlkit_common.** { *; }
-keep class com.google.firebase.components.** { *; }
-keep class com.google.android.odml.** { *; }
-keep class com.google.android.gms.internal.mlkit_** { *; }
-keep class * implements com.google.firebase.components.ComponentRegistrar {
    <init>();
}
-keep,allowshrinking interface com.google.firebase.components.ComponentRegistrar
-keep class com.google.firebase.encoders.** { *; }
-keep class com.google.firebase.inject.** { *; }
-keep class com.google.firebase.events.** { *; }
-dontwarn com.google.android.odml.**
-dontwarn com.google.mlkit.**
-dontwarn com.google.android.libraries.vision.**
