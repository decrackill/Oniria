# Oniria R8 / ProGuard keep rules

# Keep line numbers for crash diagnostics without leaking source file names
-keepattributes SourceFile,LineNumberTable
-renamesourcefileattribute SourceFile

# Preserve enums used via name/valueOf in Room converters, Intent extras, and DataStore
-keepclassmembers enum com.example.** {
    public static **[] values();
    public static ** valueOf(java.lang.String);
}

# Room database & DAOs
-keep class * extends androidx.room.RoomDatabase { <init>(); }
-keep @androidx.room.Entity class com.example.data.local.** { *; }
-dontwarn androidx.room.paging.**

# TensorFlow Lite (YAMNet sleep sound classifier)
-keep class org.tensorflow.lite.** { *; }
-dontwarn org.tensorflow.lite.**

# WorkManager workers instantiated reflectively
-keep class * extends androidx.work.ListenableWorker {
    public <init>(android.content.Context, androidx.work.WorkerParameters);
}

# Android entry points, receivers, services, and widgets
-keep public class com.example.OniriaApplication
-keep public class com.example.MainActivity
-keep public class com.example.ui.lucid.LucidAlarmActivity
-keep public class * extends android.app.Service
-keep public class * extends android.content.BroadcastReceiver
-keep public class * extends android.appwidget.AppWidgetProvider

# OkHttp optional platform warnings
-dontwarn okhttp3.internal.platform.**
-dontwarn org.conscrypt.**
-dontwarn org.bouncycastle.**
-dontwarn org.openjsse.**

# AndroidX Biometric
-keep class androidx.biometric.** { *; }
