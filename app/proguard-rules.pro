# Proguard rules for Play It (Halo Player)

# Media3 & ExoPlayer
-keep class androidx.media3.** { *; }
-dontwarn androidx.media3.**

# Room Database
-keep class * extends androidx.room.RoomDatabase
-dontwarn androidx.room.paging.**

# Kotlin Coroutines
-keepnames class kotlinx.coroutines.internal.MainDispatcherFactory {}
-keepnames class kotlinx.coroutines.CoroutineExceptionHandler {}

# JavaScript Interface for YouTube Headless Player
-keepclassmembers class * {
    @android.webkit.JavascriptInterface <methods>;
}

# Preserve Domain Models & Playback Services
-keep class com.halo.player.domain.model.** { *; }
-keep class com.halo.player.playback.service.** { *; }
-keep class com.halo.player.companion.youtube.** { *; }
-keep class com.halo.player.companion.accessibility.** { *; }
-keep class com.halo.player.companion.blackscreen.** { *; }

# Coil Image Loader
-keep class coil.** { *; }
-dontwarn coil.**
