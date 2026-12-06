# FASTORDER PRO R8 / ProGuard Keep Rules

# Keep annotations & Hilt generated entry points
-keepattributes *Annotation*
-keepattributes Signature,InnerClasses,EnclosingMethod

# kotlinx.serialization models used in DataStore / JSON configs
-keepattributes *Annotation*,InnerClasses
-dontnote kotlinx.serialization.AnnotationsKt
-keepclassmembers class kotlinx.serialization.json.** { *** Companion; }
-keepclasseswithmembers class kotlinx.serialization.json.** { kotlinx.serialization.KSerializer serializer(...); }
-keep,includedescriptorclasses class com.fastorderpro.**$$serializer { *; }
-keepclassmembers class com.fastorderpro.** {
    *** Companion;
}

# Razorpay Checkout SDK
-keepclassmembers class * {
    @android.webkit.JavascriptInterface <methods>;
}
-keepattributes JavascriptInterface
-keep class com.razorpay.** { *; }
-dontwarn com.razorpay.**

# Room database & entities
-keep class * extends androidx.room.RoomDatabase
-keep @androidx.room.Entity class *
-dontwarn androidx.room.paging.**
