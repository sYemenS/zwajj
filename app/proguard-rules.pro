# ProGuard / R8 rules for Khataba Misyar Release Builds
# Preserves stack traces, data models, Firebase/Firestore, OkHttp, Coroutines, and org.json

-keepattributes SourceFile,LineNumberTable,Signature,InnerClasses,EnclosingMethod,*Annotation*

# ------------------------------------------------------------------------------
# App Data Models, Repositories & Serialization
# ------------------------------------------------------------------------------
-keep class com.example.model.** { *; }
-keepclassmembers class com.example.model.** { *; }

-keep class com.example.data.** { *; }
-keepclassmembers class com.example.data.** { *; }

-keep class com.example.supabase.** { *; }
-keep class com.example.media.** { *; }
-keep class com.example.auth.** { *; }

# ------------------------------------------------------------------------------
# Firebase, Firestore, Firebase Auth & Google Play Services
# ------------------------------------------------------------------------------
-keep class com.google.firebase.** { *; }
-keepclassmembers class com.google.firebase.** { *; }
-keep class com.google.android.gms.** { *; }
-keepclassmembers class com.google.android.gms.** { *; }

-keep @com.google.firebase.firestore.IgnoreExtraProperties class * { *; }
-keepclassmembers class * {
    @com.google.firebase.firestore.PropertyName *;
    @com.google.firebase.firestore.DocumentId *;
    @com.google.firebase.firestore.ServerTimestamp *;
    @com.google.firebase.firestore.Exclude *;
}

-dontwarn com.google.firebase.**
-dontwarn com.google.android.gms.**
-dontwarn com.google.errorprone.annotations.**
-dontwarn javax.annotation.**

# ------------------------------------------------------------------------------
# OkHttp & Okio
# ------------------------------------------------------------------------------
-keep class okhttp3.** { *; }
-keep interface okhttp3.** { *; }
-keep class okio.** { *; }
-dontwarn okhttp3.**
-dontwarn okio.**
-dontwarn org.codehaus.mojo.animal_sniffer.IgnoreJRERequirement
-dontwarn org.conscrypt.**
-dontwarn org.bouncycastle.**
-dontwarn org.openjsse.**

# ------------------------------------------------------------------------------
# Kotlin Coroutines & Kotlin Metadata
# ------------------------------------------------------------------------------
-keep class kotlinx.coroutines.** { *; }
-keepclassmembers class kotlinx.coroutines.** {
    volatile <fields>;
}
-keepnames class kotlinx.coroutines.internal.MainDispatcherFactory {}
-keepnames class kotlinx.coroutines.CoroutineExceptionHandler {}
-keepclassmembers class kotlinx.coroutines.android.AndroidDispatcherFactory {
    *;
}
-keep class kotlin.Metadata { *; }
-dontwarn kotlinx.coroutines.**

# ------------------------------------------------------------------------------
# org.json
# ------------------------------------------------------------------------------
-keep class org.json.** { *; }
-dontwarn org.json.**

# ------------------------------------------------------------------------------
# Coil Image Loader
# ------------------------------------------------------------------------------
-keep class coil.** { *; }
-dontwarn coil.**
