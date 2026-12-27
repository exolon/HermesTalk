# HermesTalk R8 / ProGuard rules
-keepattributes *Annotation*, InnerClasses, Signature

# sherpa-onnx JNI native bindings (must never be renamed or stripped by R8)
-keep class com.k2fsa.sherpa.onnx.** { *; }
-dontwarn com.k2fsa.sherpa.onnx.**

# AndroidSVG vector parsing and rendering entry points
-keep class com.caverock.androidsvg.** { *; }
-dontwarn com.caverock.androidsvg.**

# Google Play In-App Updates & Play Services Auth (isolated behind AppUpdateChecker / AndroidDriveAuthManager)
-dontwarn com.google.android.play.core.**
-dontwarn com.google.android.gms.**

# kotlinx.serialization runtime & all HermesTalk JSON models
# (UserProfile, OBF boards/manifests, tile symbol/visibility overrides, pack manifests)
-dontnote kotlinx.serialization.AnnotationsKt
-keepclassmembers class kotlinx.serialization.json.** {
    *** Companion;
}
-keepclasseswithmembers class kotlinx.serialization.json.** {
    kotlinx.serialization.KSerializer serializer(...);
}
-keep @kotlinx.serialization.Serializable class org.hermestalk.aac.** { *; }
-keep,includedescriptorclasses class org.hermestalk.aac.data.model.**$$serializer { *; }
-keep,includedescriptorclasses class org.hermestalk.aac.data.repository.**$$serializer { *; }
-keep,includedescriptorclasses class org.hermestalk.aac.drive.**$$serializer { *; }
-keep,includedescriptorclasses class org.hermestalk.aac.audio.**$$serializer { *; }
-keep,includedescriptorclasses class org.hermestalk.aac.symbols.**$$serializer { *; }
-keep,includedescriptorclasses class org.hermestalk.aac.keyboard.**$$serializer { *; }
-keepclassmembers class org.hermestalk.aac.keyboard.** {
    *** Companion;
}
-keepclassmembers class org.hermestalk.aac.data.model.** {
    *** Companion;
}
-keepclassmembers class org.hermestalk.aac.data.repository.** {
    *** Companion;
}
-keepclassmembers class org.hermestalk.aac.drive.** {
    *** Companion;
}
-keepclassmembers class org.hermestalk.aac.audio.** {
    *** Companion;
}
-keepclassmembers class org.hermestalk.aac.symbols.** {
    *** Companion;
}
-keep class org.hermestalk.aac.symbols.BatchApplyOptions { *; }
-keep class org.hermestalk.aac.symbols.BatchApplyProgress { *; }
-keep class org.hermestalk.aac.symbols.BatchApplySummary { *; }
-keep class org.hermestalk.aac.symbols.BatchApplyResult { *; }
-keepclasseswithmembers class org.hermestalk.aac.** {
    kotlinx.serialization.KSerializer serializer(...);
}

# Strip verbose, debug, and info Android Log calls in release builds (F75)
-assumenosideeffects class android.util.Log {
    public static int v(...);
    public static int d(...);
    public static int i(...);
}
