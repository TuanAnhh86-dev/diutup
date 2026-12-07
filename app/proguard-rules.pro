# Proguard rules for Play It (Halo Player)

# Media3 & ExoPlayer
-keep class androidx.media3.** { *; }
-dontwarn androidx.media3.**

# Hilt, Hilt Work & Dagger
-keep class dagger.hilt.** { *; }
-keep class androidx.hilt.** { *; }
-dontwarn dagger.hilt.**
-dontwarn androidx.hilt.**
-dontwarn javax.annotation.**

# WorkManager
-keep class androidx.work.** { *; }
-keep class * extends androidx.work.ListenableWorker {
    public <init>(android.content.Context, androidx.work.WorkerParameters);
}
-dontwarn androidx.work.**

# Palette
-keep class androidx.palette.** { *; }
-dontwarn androidx.palette.**

# NewPipeExtractor, NanoJson, Jsoup, Protobuf & Mozilla Rhino JS Engine
-keep class org.schabi.newpipe.** { *; }
-dontwarn org.schabi.newpipe.**
-keep class org.mozilla.** { *; }
-dontwarn org.mozilla.**
-dontwarn javax.script.**
-keep class com.grack.nanojson.** { *; }
-dontwarn com.grack.nanojson.**
-keep class org.jsoup.** { *; }
-dontwarn org.jsoup.**
-keep class * extends com.google.protobuf.GeneratedMessageLite { *; }

# Google Play Services Auth
-keep class com.google.android.gms.auth.** { *; }
-dontwarn com.google.android.gms.**

# OkHttp & Okio
-dontwarn okhttp3.**
-dontwarn okio.**
-dontwarn org.conscrypt.**
-dontwarn org.bouncycastle.**
-dontwarn org.openjsse.**

# Room Database
-keep class * extends androidx.room.RoomDatabase
-keep class com.halo.player.core.database.** { *; }
-dontwarn androidx.room.paging.**

# Kotlin Coroutines
-keepnames class kotlinx.coroutines.internal.MainDispatcherFactory {}
-keepnames class kotlinx.coroutines.CoroutineExceptionHandler {}

# Preserve Domain Models, Mappers, Offline Download Workers, Playback Services/Managers & YouTube Extractor
-keepattributes *Annotation*, Signature, InnerClasses, EnclosingMethod
-keep class com.halo.player.domain.model.** { *; }
-keep class com.halo.player.data.mapper.** { *; }
-keep class com.halo.player.playback.** { *; }
-keep class com.halo.player.overlay.** { *; }
-keep class com.halo.player.share.** { *; }
-keep class com.halo.player.download.** { *; }
-keep class com.halo.player.integration.youtube.** { *; }
-keep class com.halo.player.integration.tiktok.** { *; }

# Coil Image Loader
-keep class coil.** { *; }
-dontwarn coil.**

# Kotlinx Serialization & Backup Engine
-keepattributes *Annotation*, InnerClasses
-dontnote kotlinx.serialization.AnnotationsKt
-keepclassmembers class kotlinx.serialization.json.** {
    *** Companion;
}
-keepclasseswithmembers class kotlinx.serialization.json.** {
    kotlinx.serialization.KSerializer serializer(...);
}
-keep,includedescriptorclasses class com.halo.player.download.**$$serializer { *; }
-keep,includedescriptorclasses class com.halo.player.core.backup.**$$serializer { *; }
-keepclassmembers class com.halo.player.core.backup.** {
    *** Companion;
}
-keepclasseswithmembers class com.halo.player.core.backup.** {
    kotlinx.serialization.KSerializer serializer(...);
}
-keep class com.halo.player.core.backup.** { *; }
