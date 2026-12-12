# Keep kotlinx.serialization models, polymorphic discriminators, and enums
-keepattributes *Annotation*, InnerClasses
-dontnote kotlinx.serialization.SerializationKt

-keepclassmembers class kotlinx.serialization.json.** {
    *** Companion;
}
-keepclasseswithmembers class kotlinx.serialization.json.** {
    kotlinx.serialization.KSerializer serializer(...);
}

-keep,includedescriptorclasses class io.github.pilarpaladin.easypad.model.**$$serializer { *; }
-keepclassmembers class io.github.pilarpaladin.easypad.model.** {
    *** Companion;
}
-keepclasseswithmembers class io.github.pilarpaladin.easypad.model.** {
    kotlinx.serialization.KSerializer serializer(...);
}
-keep enum io.github.pilarpaladin.easypad.model.** { *; }
