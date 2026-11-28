# ==============================================================================
# MyPay POS Release R8 / ProGuard Hardening Rules
# Preserves Moshi serialization, Room entities/DAOs, Retrofit/OkHttp, ZXing,
# AndroidX Biometric, and readable release crash stack traces.
# ==============================================================================

# Preserve stack trace metadata for Play Console / Crashlytics diagnostics
-keepattributes SourceFile,LineNumberTable
-keepattributes Signature,InnerClasses,EnclosingMethod
-keepattributes RuntimeVisibleAnnotations,RuntimeVisibleParameterAnnotations,AnnotationDefault

# ------------------------------------------------------------------------------
# 1. App Data Models, TOTP, Bulk Import & Sync Payloads (Moshi / JSON / Prefs)
# ------------------------------------------------------------------------------
-keep class com.MyPay.pos.data.model.** { *; }
-keep class com.MyPay.pos.totp.** { *; }
-keep class com.MyPay.pos.bulkimport.** { *; }
-keep class com.MyPay.pos.data.sync.** { *; }
-keep class com.MyPay.pos.security.** { *; }

# Moshi reflective & codegen adapters
-keep @com.squareup.moshi.JsonClass class * { *; }
-keepclassmembers class * {
    @com.squareup.moshi.Json <fields>;
}
-keepclassmembers class * {
    @com.squareup.moshi.FromJson <methods>;
    @com.squareup.moshi.ToJson <methods>;
}
-keep class * extends com.squareup.moshi.JsonAdapter {
    public <init>(com.squareup.moshi.Moshi);
    public <init>(com.squareup.moshi.Moshi, java.lang.reflect.Type[]);
}
-keep class com.squareup.moshi.kotlin.reflect.KotlinJsonAdapterFactory { *; }
-dontwarn com.squareup.moshi.**
-dontwarn kotlin.reflect.**

# ------------------------------------------------------------------------------
# 2. Room Database, Entities, DAOs & TypeConverters
# ------------------------------------------------------------------------------
-keep class * extends androidx.room.RoomDatabase
-keep @androidx.room.Entity class * { *; }
-keep @androidx.room.Dao class * { *; }
-keepclassmembers class * {
    @androidx.room.TypeConverter <methods>;
}
-keep class androidx.room.RoomDatabase { *; }
-dontwarn androidx.room.paging.**

# ------------------------------------------------------------------------------
# 3. Retrofit & OkHttp
# ------------------------------------------------------------------------------
-keepattributes Exceptions
-keep class retrofit2.** { *; }
-keepclassmembers,allowshrinking,allowobfuscation interface * {
    @retrofit2.http.* <methods>;
}
-dontwarn retrofit2.Platform$Java8
-dontwarn retrofit2.Platform$Java14
-dontwarn org.codehaus.mojo.animal_sniffer.IgnoreJRERequirement
-dontwarn javax.annotation.**
-dontwarn kotlin.Unit
-dontwarn retrofit2.KotlinExtensions
-dontwarn retrofit2.KotlinExtensions$*

-dontwarn okhttp3.**
-dontwarn okio.**
-dontwarn javax.net.ssl.**
-dontwarn org.conscrypt.**
-dontwarn org.openjsse.**
-dontwarn org.bouncycastle.**

# ------------------------------------------------------------------------------
# 4. ZXing QR Code Generation & Scanning
# ------------------------------------------------------------------------------
-keep class com.google.zxing.** { *; }
-dontwarn com.google.zxing.**

# ------------------------------------------------------------------------------
# 5. AndroidX Biometric
# ------------------------------------------------------------------------------
-keep class androidx.biometric.** { *; }
-dontwarn androidx.biometric.**

# ------------------------------------------------------------------------------
# 6. Kotlin Coroutines
# ------------------------------------------------------------------------------
-keepnames class kotlinx.coroutines.internal.MainDispatcherFactory {}
-keepnames class kotlinx.coroutines.CoroutineExceptionHandler {}
-dontwarn kotlinx.coroutines.**
