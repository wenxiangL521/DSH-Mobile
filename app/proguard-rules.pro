# DSH Mobile ProGuard rules (release build).
# Minification is still disabled in build.gradle.kts. These rules were validated with
# R8 (2026-12-17): :app:assembleGithubRelease and :app:bundlePlayRelease build
# successfully with minification + resource shrinking enabled using them (GitHub
# release APK ~7.9 MB; Play AAB ~13 MB). Enabling in shipped builds still needs a
# release APK runtime smoke on a device, and R8 emits Kotlin metadata parse warnings
# with the current AGP/Kotlin versions, so keep isMinifyEnabled=false until then.
# They cover kotlinx.serialization DTOs and runtime manifests, Hilt/Compose
# consumer rules, and OkHttp/optional platform warnings.

# kotlinx.serialization
-keepattributes *Annotation*, InnerClasses, Signature, RuntimeVisibleAnnotations, RuntimeVisibleParameterAnnotations, AnnotationDefault, EnclosingMethod
-dontnote kotlinx.serialization.**
-keepclassmembers class kotlinx.serialization.json.** {
    *** Companion;
}
-keepclasseswithmembers class com.labteto.dshmobile.** {
    kotlinx.serialization.KSerializer serializer(...);
}
-keep,allowoptimization,allowobfuscation,allowshrinking class com.labteto.dshmobile.**$$serializer {
    *;
}
-keepclassmembers class com.labteto.dshmobile.** {
    *** Companion;
}
-keepclassmembers class com.labteto.dshmobile.core.wire.dto.** {
    *** Companion;
}
-keepclasseswithmembers class com.labteto.dshmobile.core.wire.dto.** {
    kotlinx.serialization.KSerializer serializer(...);
}

# Hilt / Dagger generated entry points
-keep class dagger.hilt.** { *; }
-keep class * extends dagger.hilt.internal.GeneratedComponent { *; }
-keep class * extends dagger.hilt.internal.GeneratedComponentManager { *; }
-keepclassmembers class * {
    @dagger.hilt.android.qualifiers.* <fields>;
}

# AndroidX lifecycle / Compose reflection-free, keep ViewModel constructors
-keepclassmembers class * extends androidx.lifecycle.ViewModel {
    <init>(...);
}

# OkHttp / Conscrypt optional platform integrations
-dontwarn okhttp3.**
-dontwarn okio.**
-dontwarn org.conscrypt.**
-dontwarn org.bouncycastle.**
-dontwarn org.openjsse.**

-dontwarn sun.security.x509.X509Key
