# Project Baby OS - R8 / ProGuard Hardening Rules
-repackageclasses 'b.o'
-allowaccessmodification
-optimizations !code/simplification/arithmetic,!code/simplification/cast,!field/*,!class/merging/*

# Keep Kotlin Serialization & Data Models
-keepattributes *Annotation*, InnerClasses, Signature, EnclosingMethod
-keepclassmembers class * {
    @kotlinx.serialization.Serializable <fields>;
}
-keep,includedescriptorclasses class com.projectbaby.ai.**$$serializer { *; }
-keepclassmembers class com.projectbaby.ai.** {
    *** Companion;
}

# Keep Room & SQLCipher JNI bindings
-keep class net.sqlcipher.** { *; }
-keep class net.zetetic.** { *; }
-keep class * extends androidx.room.RoomDatabase
-keep @androidx.room.Entity class *
-dontwarn net.sqlcipher.**

# Keep ONNX Runtime JNI
-keep class ai.onnxruntime.** { *; }

# Keep Shizuku IPC Binder interfaces
-keep class rikka.shizuku.** { *; }
-keep class moe.shizuku.** { *; }

# Keep Accessibility / Voice / Call Services
-keep class com.projectbaby.ai.automation.** { *; }
-keep class com.projectbaby.ai.voice.** { *; }
-keep class com.projectbaby.ai.service.** { *; }

# Strip debug logging in release builds
-assumenosideeffects class android.util.Log {
    public static int v(...);
    public static int d(...);
}