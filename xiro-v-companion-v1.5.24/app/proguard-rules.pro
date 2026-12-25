# XIRO V Companion — R8 keep rules for the shrunk release APK.

-keepattributes SourceFile,LineNumberTable,Signature,*Annotation*,InnerClasses,EnclosingMethod
-renamesourcefileattribute SourceFile

# App entry points
-keep class nl.xiro.xplorerv.XiroApp { *; }
-keep class nl.xiro.xplorerv.MainActivity { *; }
-keep class * extends androidx.lifecycle.ViewModel { *; }
-keep class * extends androidx.lifecycle.AndroidViewModel { *; }

# Compose / lifecycle
-keep class androidx.compose.** { *; }
-dontwarn androidx.compose.**
-keep class androidx.lifecycle.** { *; }

# OkHttp / Okio
-dontwarn okhttp3.**
-dontwarn okio.**
-dontwarn org.conscrypt.**
-keep class okhttp3.** { *; }
-keep interface okhttp3.** { *; }
-keep class okio.** { *; }

# Media3 / ExoPlayer RTSP
-keep class androidx.media3.** { *; }
-dontwarn androidx.media3.**

# Kotlin coroutines
-keepnames class kotlinx.coroutines.internal.MainDispatcherFactory {}
-keepnames class kotlinx.coroutines.CoroutineExceptionHandler {}
-dontwarn kotlinx.coroutines.**

# DataStore / Preferences
-keep class androidx.datastore.** { *; }
-keep class androidx.datastore.preferences.** { *; }
-keepclassmembers class * extends androidx.datastore.preferences.protobuf.GeneratedMessageLite { *; }

# Google Flogger — MediaPipe Graph.<clinit> calls FluentLogger.forEnclosingClass().
# StackBasedCallerFinder matches Class.getName() against stack frames. Renaming
# FluentLogger to R.d made v1.5.16 throw "no caller found on the stack for: R.d".
# Keep names, members, constructors, caller finders, backend factories. No shrink.
-keep class com.google.common.flogger.** { *; }
-keep interface com.google.common.flogger.** { *; }
-keepclassmembers class com.google.common.flogger.** { *; }
-keepclassmembers class com.google.common.flogger.** {
    <init>(...);
    public static *** forEnclosingClass();
    public static *** forEnclosingClass(...);
}
-keepnames class com.google.common.flogger.**
-keepnames class com.google.common.flogger.backend.**
-keepnames class com.google.common.flogger.backend.system.**
-keepnames class com.google.common.flogger.util.**
-keep class com.google.common.flogger.backend.system.DefaultPlatform { *; }
-keep class com.google.common.flogger.backend.system.StackBasedCallerFinder { *; }
-keep class com.google.common.flogger.backend.system.SimpleBackendFactory { *; }
-keep class com.google.common.flogger.util.CallerFinder { *; }
-keep class com.google.common.flogger.util.FastStackGetter { *; }
-keep class * extends com.google.common.flogger.backend.Platform { *; }
-keep class * extends com.google.common.flogger.backend.Platform$LogCallerFinder { *; }
-dontwarn com.google.common.flogger.**
-dontwarn com.google.common.**

# MediaPipe / TFLite object detector (JNI + native + protobuf)
-keep class com.google.mediapipe.** { *; }
-keep class com.google.mediapipe.tasks.** { *; }
-keep class com.google.mediapipe.framework.** { *; }
-keep class com.google.mediapipe.framework.Graph { *; }
-keep class com.google.mediapipe.framework.Packet { *; }
-keep class com.google.mediapipe.framework.PacketCreator { *; }
-keep class com.google.mediapipe.framework.MediaPipeException { *; }
-keepclassmembers class com.google.mediapipe.** {
    native <methods>;
    public static *** create*(...);
}
-keepclasseswithmembers class com.google.mediapipe.** {
    native <methods>;
}
-keep class com.google.mediapipe.formats.proto.** { *; }
-keep class com.google.mediapipe.formats.proto.DetectionProto { *; }
-keep class com.google.mediapipe.formats.proto.DetectionProto$Detection { *; }
-keep class com.google.mediapipe.formats.proto.ClassificationProto { *; }
-keep class com.google.mediapipe.formats.proto.ClassificationProto$Classification { *; }
-keep class com.google.mediapipe.formats.proto.LocationDataProto { *; }
-keep class com.google.mediapipe.formats.proto.LocationDataProto$LocationData { *; }
-keep class com.google.mediapipe.framework.image.BitmapImageBuilder { *; }
-keep class com.google.mediapipe.framework.image.MPImage { *; }
-keep class com.google.mediapipe.tasks.vision.objectdetector.ObjectDetector { *; }
-keep class com.google.mediapipe.proto.** { *; }
-keepclassmembers class com.google.mediapipe.** {
    static <clinit>();
    *;
}
-keepclassmembers class com.google.mediapipe.formats.proto.** { *; }
-keepclassmembers class androidx.datastore.preferences.protobuf.** {
    static <clinit>();
    *;
}
-dontwarn com.google.mediapipe.**
-keep class com.google.protobuf.** { *; }
-keep class com.google.protobuf.GeneratedMessageLite { *; }
-keepclassmembers class * extends com.google.protobuf.GeneratedMessageLite {
    static <clinit>();
    <fields>;
    <methods>;
}
-dontwarn com.google.protobuf.**
-keep class com.google.android.datatransport.** { *; }
-dontwarn com.google.android.datatransport.**
-keep class com.google.auto.value.** { *; }
-dontwarn com.google.auto.value.**
-keep class org.tensorflow.lite.** { *; }
-dontwarn org.tensorflow.lite.**
-keepclasseswithmembernames class * {
    native <methods>;
}
-keep class nl.xiro.xplorerv.vision.** { *; }
-keep class nl.xiro.xplorerv.data.** { *; }
-dontwarn javax.lang.model.SourceVersion
-dontwarn javax.lang.model.element.Element
-dontwarn javax.lang.model.element.ElementKind
-dontwarn javax.lang.model.type.TypeMirror
-dontwarn javax.lang.model.type.TypeVisitor
-dontwarn javax.lang.model.util.SimpleTypeVisitor8
