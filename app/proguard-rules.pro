# Add project specific ProGuard rules here.
# You can control the set of applied configuration files using the
# proguardFiles setting in build.gradle.
#
# For more details, see
#   http://developer.android.com/guide/developing/tools/proguard.html

# If your project uses WebView with JS, uncomment the following
# and specify the fully qualified class name to the JavaScript interface
# class:
#-keepclassmembers class fqcn.of.javascript.interface.for.webview {
#   public *;
#}

# Targeted R8/ProGuard rules for AR Creator Studio (Room, Moshi, Firebase, WorkManager)

-keepattributes SourceFile,LineNumberTable
-keepattributes *Annotation*,Signature,InnerClasses,EnclosingMethod

# Moshi reflection models used via KotlinJsonAdapterFactory
-keepclassmembers class com.alaminitbd.onecreatorsoft.audio.dsp.** { <init>(...); <fields>; }
-keepclassmembers class com.alaminitbd.onecreatorsoft.audio.mastering.** { <init>(...); <fields>; }
-keepclassmembers class com.alaminitbd.onecreatorsoft.ui.editor.** { <init>(...); <fields>; }
-keepclassmembers class com.alaminitbd.onecreatorsoft.data.** { <init>(...); <fields>; }

# Room entities and database implementations
-keep class * extends androidx.room.RoomDatabase
-keep @androidx.room.Entity class *
-dontwarn androidx.room.paging.**

# WorkManager scheduled workers instantiated by reflection
-keep class com.alaminitbd.onecreatorsoft.audio.mastering.RecycleBinCleanupWorker {
    public <init>(android.content.Context, androidx.work.WorkerParameters);
}

# Firebase Firestore / Realtime Database model serialization
-keepclassmembers class com.alaminitbd.onecreatorsoft.data.DeviceRecord { *; }
-keepclassmembers class com.alaminitbd.onecreatorsoft.data.LicenseInfo { *; }
-keepclassmembers class com.alaminitbd.onecreatorsoft.data.UserAccountState { *; }

# Kotlin Metadata needed by moshi-kotlin KotlinJsonAdapterFactory
-keep class kotlin.Metadata { *; }

