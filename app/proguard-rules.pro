# Keep rules if isMinifyEnabled is turned on later for release builds.
-keepattributes *Annotation*, InnerClasses
-dontnote kotlinx.serialization.AnnotationsKt

-keepclassmembers class kotlinx.serialization.json.** {
    *** Companion;
}
-keepclasseswithmembers class kotlinx.serialization.json.** {
    kotlinx.serialization.KSerializer serializer(...);
}

-keep,includedescriptorclasses class id.kas.buku.data.**$$serializer { *; }
-keepclassmembers class id.kas.buku.data.** {
    *** Companion;
}
-keepclasseswithmembers class id.kas.buku.data.** {
    kotlinx.serialization.KSerializer serializer(...);
}
