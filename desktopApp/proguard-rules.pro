# Note: Compose Desktop automatically includes default-compose-desktop-rules.pro
# (which already keeps MainKt, kotlin.**, skiko, coroutines, and kotlinx.serialization basics).

# Preserve Kotlin metadata & annotations for serialization / reflection
-keepattributes *Annotation*, Signature, InnerClasses, EnclosingMethod, RuntimeVisibleAnnotations, RuntimeVisibleParameterAnnotations, RuntimeVisibleTypeAnnotations

# kotlinx.serialization models & serializers in EmbyPlayer
-keep,includedescriptorclasses class cz.embyplayer.**$$serializer { *; }
-keepclassmembers class cz.embyplayer.** {
    *** Companion;
}
-keepclasseswithmembers class cz.embyplayer.** {
    kotlinx.serialization.KSerializer serializer(...);
}
-keep @kotlinx.serialization.Serializable class cz.embyplayer.** { *; }

# Keep enums used in serialization / UI state
-keepclassmembers enum cz.embyplayer.** {
    public static **[] values();
    public static ** valueOf(java.lang.String);
}

# JNA / WindowsBorderlessFullscreen / native interop
-keep class com.sun.jna.** { *; }
-keep class * implements com.sun.jna.Library { *; }
-keep class * implements com.sun.jna.Callback { *; }
-keep class * extends com.sun.jna.Structure { *; }
-keepclassmembers class * extends com.sun.jna.Structure {
    public <fields>;
    public <methods>;
}
-keep class cz.embyplayer.desktop.WindowsBorderlessFullscreen** { *; }

# VLCJ & MediaMP (libmpv native bindings)
-keep class uk.co.caprica.vlcj.** { *; }
-keep class org.openani.mediamp.** { *; }

# Vosk offline speech recognition (JNA native bindings)
-keep class org.vosk.** { *; }

# Ktor / Coil / YAML config
-keep class io.ktor.** { *; }
-keep class coil3.** { *; }
-keep class com.charleskorn.kaml.** { *; }
-keep class it.krzeminski.snakeyaml.** { *; }

# NewPipeExtractor, Protobuf, Rhino JS engine & HTML/JSON parsers (YouTube playback)
-keep class org.schabi.newpipe.** { *; }
-keep class com.google.protobuf.** { *; }
-keep class org.mozilla.javascript.** { *; }
-keep class org.mozilla.classfile.** { *; }
-keep class org.jsoup.** { *; }
-keep class com.grack.nanojson.** { *; }

# ZXing QR code generation
-keep class com.google.zxing.** { *; }

# Suppress optional / platform-specific dependency warnings in desktop runtime
-dontwarn org.slf4j.**
-dontwarn javax.annotation.**
-dontwarn org.jspecify.**
-dontwarn org.jetbrains.annotations.**
-dontwarn java.lang.invoke.**
-dontwarn sun.misc.**
-dontwarn com.sun.jna.**
-dontwarn uk.co.caprica.vlcj.**
-dontwarn org.openani.mediamp.**
-dontwarn org.vosk.**
-dontwarn org.schabi.newpipe.**
-dontwarn com.google.protobuf.**
-dontwarn org.mozilla.javascript.**
-dontwarn org.mozilla.classfile.**
-dontwarn org.jsoup.**
-dontwarn com.grack.nanojson.**
-dontwarn com.charleskorn.kaml.**
-dontwarn it.krzeminski.snakeyaml.**
-dontwarn com.google.zxing.**
-dontwarn io.ktor.**
-dontwarn kotlin.**
-dontwarn kotlinx.**
-dontwarn coil3.**
-dontwarn okio.**
-dontwarn androidx.**
