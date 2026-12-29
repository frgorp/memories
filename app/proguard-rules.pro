# Keep kotlinx.serialization serializers
-keepattributes *Annotation*, InnerClasses
-dontnote kotlinx.serialization.AnnotationsKt
-keepclassmembers class kotlinx.serialization.json.** {
    *** Companion;
}
-keepclasseswithmembers class kotlinx.serialization.json.** {
    kotlinx.serialization.KSerializer serializer(...);
}
-keep,includedescriptorclasses class com.frgorp.memories.model.**$$serializer { *; }
-keepclassmembers class com.frgorp.memories.model.** {
    *** Companion;
}
-keepclasseswithmembers class com.frgorp.memories.model.** {
    kotlinx.serialization.KSerializer serializer(...);
}
