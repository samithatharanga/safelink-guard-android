# Preserve SafeLink Guard domain models and remote proxy DTOs for R8/ProGuard minification
-keep class com.example.domain.** { *; }
-keep class com.example.data.remote.** { *; }

# Moshi & OkHttp keep rules
-keepattributes Signature, *Annotation*
-keepclassmembers class com.squareup.moshi.** { *; }
-dontwarn okhttp3.**
-dontwarn okio.**
-dontwarn javax.annotation.**
