# Keep Kotlin serialization-generated serializers.
-keep class kotlinx.serialization.** { *; }
-keepclassmembers class ** implements kotlinx.serialization.KSerializer { *; }
-dontwarn com.google.errorprone.annotations.**
