# Preserve generic signatures, inner classes, enclosing methods, and runtime annotations
# required by kotlinx.serialization, Kotlin coroutines, and Android/Firebase SDKs.
-keepattributes Signature, InnerClasses, EnclosingMethod, *Annotation*

# Keep kotlinx.serialization serializers across ALL packages (model, data.gemini, data.local, etc.)
-dontnote kotlinx.serialization.AnnotationsKt

# Keep every @Serializable class (including StructuredCreatorReplyPayload, StructuredCreatorCitationDto,
# StructuredBookClubReplyPayload, StructuredClubTurnDto, Conversation, DeletionTombstones, etc.)
-keep,includedescriptorclasses @kotlinx.serialization.Serializable class * {
    *;
}

# Keep Companion objects and serializer(...) factory methods on @Serializable classes
-keepclassmembers @kotlinx.serialization.Serializable class * {
    static *** Companion;
    kotlinx.serialization.KSerializer serializer(...);
}
-keepclasseswithmembers,includedescriptorclasses class * {
    kotlinx.serialization.KSerializer serializer(...);
}

# Keep all generated $$serializer classes (implements GeneratedSerializer) across any package
-keep,includedescriptorclasses class * implements kotlinx.serialization.internal.GeneratedSerializer {
    *;
}
-keep,includedescriptorclasses class **$$serializer {
    *;
}

# Keep @Serializable enum classes and their standard lookup methods
-keepclassmembers @kotlinx.serialization.Serializable enum * {
    public static **[] values();
    public static ** valueOf(java.lang.String);
}

# Keep kotlinx.serialization.json built-in companions & serializers
-keepclassmembers class kotlinx.serialization.json.** {
    *** Companion;
}
-keepclasseswithmembers class kotlinx.serialization.json.** {
    kotlinx.serialization.KSerializer serializer(...);
}
