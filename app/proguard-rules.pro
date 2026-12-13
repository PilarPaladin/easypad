# Keep kotlinx.serialization models, storage payloads, polymorphic discriminators, and enums
-keepattributes *Annotation*, InnerClasses, Signature
-dontnote kotlinx.serialization.SerializationKt

-keepclassmembers class kotlinx.serialization.json.** {
    *** Companion;
}
-keepclasseswithmembers class kotlinx.serialization.json.** {
    kotlinx.serialization.KSerializer serializer(...);
}

-keep,includedescriptorclasses class io.github.pilarpaladin.easypad.model.**$$serializer { *; }
-keep class io.github.pilarpaladin.easypad.model.ControlElement { *; }
-keep class io.github.pilarpaladin.easypad.model.ControlElement$* { *; }
-keepclassmembers class io.github.pilarpaladin.easypad.model.** {
    *** Companion;
}
-keepclasseswithmembers class io.github.pilarpaladin.easypad.model.** {
    kotlinx.serialization.KSerializer serializer(...);
}
-keep enum io.github.pilarpaladin.easypad.model.** { *; }

-keep,includedescriptorclasses class io.github.pilarpaladin.easypad.storage.**$$serializer { *; }
-keepclassmembers class io.github.pilarpaladin.easypad.storage.** {
    *** Companion;
}
-keepclasseswithmembers class io.github.pilarpaladin.easypad.storage.** {
    kotlinx.serialization.KSerializer serializer(...);
}

-keep,includedescriptorclasses class io.github.pilarpaladin.easypad.data.**$$serializer { *; }
-keepclassmembers class io.github.pilarpaladin.easypad.data.** {
    *** Companion;
}
-keepclasseswithmembers class io.github.pilarpaladin.easypad.data.** {
    kotlinx.serialization.KSerializer serializer(...);
}
-keep enum io.github.pilarpaladin.easypad.data.** { *; }
