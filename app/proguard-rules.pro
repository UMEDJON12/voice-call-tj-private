-keep class com.umedjon.voicecalltj.tinyasr.TinyAsrNative { *; }
-keep class com.umedjon.voicecalltj.updates.** { *; }
-keep class androidx.work.** { *; }
-keepclassmembers class * extends androidx.work.ListenableWorker {
    public <init>(android.content.Context, androidx.work.WorkerParameters);
}
-keepattributes *Annotation*,Signature,InnerClasses,EnclosingMethod
-dontwarn okhttp3.**
-dontwarn okio.**
-dontwarn com.android.apksig.**
-dontwarn javax.annotation.**
