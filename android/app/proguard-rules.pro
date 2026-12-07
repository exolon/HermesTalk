# HermesTalk ProGuard rules
-keepattributes *Annotation*, InnerClasses
-dontnote kotlinx.serialization.AnnotationsKt
-keepclassmembers class kotlinx.serialization.json.** {
    *** Companion;
}
-keepclasseswithmembers class kotlinx.serialization.json.** {
    kotlinx.serialization.KSerializer serializer(...);
}
-keep,includedescriptorclasses class org.hermestalk.aac.data.model.**$$serializer { *; }
-keepclassmembers class org.hermestalk.aac.data.model.** {
    *** Companion;
}
-keepclasseswithmembers class org.hermestalk.aac.data.model.** {
    kotlinx.serialization.KSerializer serializer(...);
}
