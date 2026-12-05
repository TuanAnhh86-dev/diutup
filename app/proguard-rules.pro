# Proguard rules for Play It (Halo Player)

# Media3 & ExoPlayer
-keep class androidx.media3.** { *; }
-dontwarn androidx.media3.**

# Hilt & Dagger
-keep class dagger.hilt.** { *; }
-dontwarn dagger.hilt.**
-dontwarn javax.annotation.**

# NewPipeExtractor & Mozilla Rhino JS Engine
-keep class org.schabi.newpipe.** { *; }
-dontwarn org.schabi.newpipe.**
-keep class org.mozilla.javascript.** { *; }
-keep class org.mozilla.classfile.ClassFileWriter
-dontwarn org.mozilla.javascript.**

# OkHttp & Okio
-dontwarn okhttp3.**
-dontwarn okio.**
-dontwarn org.conscrypt.**
-dontwarn org.bouncycastle.**
-dontwarn org.openjsse.**

# Room Database
-keep class * extends androidx.room.RoomDatabase
-dontwarn androidx.room.paging.**

# Kotlin Coroutines
-keepnames class kotlinx.coroutines.internal.MainDispatcherFactory {}
-keepnames class kotlinx.coroutines.CoroutineExceptionHandler {}

# Preserve Domain Models, DI, YouTube Extractor & Playback Services
-keep class com.halo.player.domain.model.** { *; }
-keep class com.halo.player.playback.service.** { *; }
-keep class com.halo.player.integration.youtube.** { *; }
-keep class com.halo.player.companion.blackscreen.** { *; }
-keep class com.halo.player.companion.bubble.** { *; }

# Coil Image Loader
-keep class coil.** { *; }
-dontwarn coil.**
