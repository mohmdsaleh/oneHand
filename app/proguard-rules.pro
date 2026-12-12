# kotlinx.serialization: keep generated serializers for the settings model.
-keepattributes *Annotation*, InnerClasses
-dontnote kotlinx.serialization.**
-keepclassmembers class com.appname.onehand.core.model.** {
    *** Companion;
    kotlinx.serialization.KSerializer serializer(...);
}
-keep,includedescriptorclasses class com.appname.onehand.core.model.**$$serializer { *; }
-keepclasseswithmembers class com.appname.onehand.core.model.** {
    kotlinx.serialization.KSerializer serializer(...);
}

# Services and receivers referenced from the manifest are kept by AAPT; keep the accessibility
# service name stable because PermissionChecker compares it as a string.
-keep class com.appname.onehand.core.overlay.EdgeAccessibilityService
-keep class com.appname.onehand.core.actions.MediaNotificationListener

# Shizuku: newProcess is called through reflection.
-keep class rikka.shizuku.Shizuku { *; }
-keep class rikka.shizuku.ShizukuRemoteProcess { *; }
-dontwarn rikka.**

# Hidden API calls through reflection (Clear recent apps).
-keep class org.lsposed.hiddenapibypass.** { *; }
-dontwarn android.app.IActivityTaskManager*
-dontwarn android.app.IActivityManager*
