# ProGuard / R8 rules for Khataba Misyar Release Builds
# Preserves stack traces, data models, Supabase REST/Storage layer, Firebase/Firestore, OkHttp, Coil, Coroutines, and org.json

-keepattributes SourceFile,LineNumberTable,Signature,InnerClasses,EnclosingMethod,*Annotation*

# ------------------------------------------------------------------------------
# App Data Models, Repositories & Supabase (Zwaj) Integration
# ------------------------------------------------------------------------------
-keep class com.example.model.** { *; }
-keepclassmembers class com.example.model.** { *; }

-keep class com.example.data.** { *; }
-keepclassmembers class com.example.data.** { *; }

-keep class com.example.supabase.** { *; }
-keepclassmembers class com.example.supabase.** { *; }

-keep class com.example.profiles.** { *; }
-keep class com.example.chat.** { *; }
-keep class com.example.stories.** { *; }
-keep class com.example.matchmakers.** { *; }
-keep class com.example.interactions.** { *; }
-keep class com.example.notifications.** { *; }
-keep class com.example.safety.** { *; }
-keep class com.example.search.** { *; }
-keep class com.example.media.** { *; }
-keep class com.example.auth.** { *; }

# Keep any Supabase / Kotlinx Serialization annotations or generated serializers
-keep class io.github.jan.supabase.** { *; }
-dontwarn io.github.jan.supabase.**
-keepattributes *Annotation*, InnerClasses
-dontnote kotlinx.serialization.AnnotationsKt
-keepclassmembers class kotlinx.serialization.json.** {
    *** Companion;
}
-keepclasseswithmembers class kotlinx.serialization.json.** {
    kotlinx.serialization.KSerializer serializer(...);
}
-dontwarn kotlinx.serialization.**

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
# OkHttp, Okio & TLS (Used by SupabaseClient & Coil)
# ------------------------------------------------------------------------------
-keep class okhttp3.** { *; }
-keep interface okhttp3.** { *; }
-keep class okio.** { *; }
-keep class javax.net.ssl.** { *; }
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
# org.json (Used for Supabase PostgREST JSON parsing/serialization)
# ------------------------------------------------------------------------------
-keep class org.json.** { *; }
-dontwarn org.json.**

# ------------------------------------------------------------------------------
# Coil Image Loader (Global DiskCache & MemoryCache)
# ------------------------------------------------------------------------------
-keep class coil.** { *; }
-keepclassmembers class coil.** { *; }
-dontwarn coil.**
