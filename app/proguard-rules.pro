# MAXIM JARVIS ProGuard / R8 Rules

# Keep Kotlinx Serialization generated serializers
-keepattributes *Annotation*, InnerClasses
-dontnote kotlinx.serialization.AnnotationsKt
-keepclassmembers class kotlinx.serialization.json.** {
    *** Companion;
}
-keepclasseswithmembers class kotlinx.serialization.json.** {
    kotlinx.serialization.KSerializer serializer(...);
}
-keep,includedescriptorclasses class com.maxim.jarvis.**$$serializer { *; }
-keepclassmembers class com.maxim.jarvis.** {
    *** Companion;
}
-keepclasseswithmembers class com.maxim.jarvis.** {
    kotlinx.serialization.KSerializer serializer(...);
}
-keepclassmembers,allowobfuscation class com.maxim.jarvis.core.navigation.MaximRoute** {
    *** INSTANCE;
}
-keep class com.maxim.jarvis.core.navigation.MaximRoute** { *; }
-keep class com.maxim.jarvis.core.network.model.** { *; }

# Keep Retrofit service interfaces and annotations
-keepattributes Signature, Exceptions
-keepclassmembers,allowshrinking,allowobfuscation interface * {
    @retrofit2.http.* <methods>;
}
-dontwarn org.codehaus.mojo.animal_sniffer.IgnoreJRERequirement
-dontwarn javax.annotation.**

# OkHttp & Ktor
-dontwarn okhttp3.**
-dontwarn okio.**
-dontwarn io.ktor.**

# Room
-keep class * extends androidx.room.RoomDatabase
-dontwarn androidx.room.paging.**

# Biometric & Security Crypto
-keep class androidx.biometric.** { *; }
-keep class androidx.security.crypto.** { *; }

# Keep source file and line numbers for crash stack traces
-keepattributes SourceFile,LineNumberTable
-renamesourcefileattribute SourceFile
