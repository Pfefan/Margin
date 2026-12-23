-keepattributes *Annotation*,InnerClasses,EnclosingMethod,Signature

-keep,includedescriptorclasses class app.margin.core.data.**$$serializer { *; }
-keepclassmembers class app.margin.core.data.** {
    *** Companion;
}
-keepclasseswithmembers class app.margin.core.data.** {
    kotlinx.serialization.KSerializer serializer(...);
}
-keepclassmembers @kotlinx.serialization.Serializable class ** {
    *** Companion;
    kotlinx.serialization.KSerializer serializer(...);
}

-keep class net.zetetic.database.** { *; }
-keep class net.sqlcipher.** { *; }

-keep class * extends androidx.work.ListenableWorker {
    <init>(android.content.Context, androidx.work.WorkerParameters);
}

-keep class * implements androidx.glance.appwidget.action.ActionCallback {
    public <init>();
}

-keep class com.google.crypto.tink.** { *; }
-dontwarn com.google.errorprone.annotations.**
-dontwarn javax.annotation.**
