package com.halo.player.overlay

import android.app.Activity
import android.app.Application
import android.os.Bundle
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import javax.inject.Inject
import javax.inject.Singleton

/**
 * Tracks whether any Play It Activity is currently visible in the foreground
 * so the custom Origin Island capsule can hide while inside the app and appear
 * automatically when the user leaves to Home or another app.
 */
@Singleton
class AppVisibilityTracker @Inject constructor() : Application.ActivityLifecycleCallbacks {

    private val startedActivityIds = HashSet<Int>()

    private val _isAppInForeground = MutableStateFlow(false)
    val isAppInForeground: StateFlow<Boolean> = _isAppInForeground.asStateFlow()

    private val _previewTriggerAtMs = MutableStateFlow(0L)
    val previewTriggerAtMs: StateFlow<Long> = _previewTriggerAtMs.asStateFlow()

    fun triggerTemporaryPreview() {
        _previewTriggerAtMs.value = System.currentTimeMillis()
    }

    override fun onActivityCreated(activity: Activity, savedInstanceState: Bundle?) = Unit

    override fun onActivityStarted(activity: Activity) {
        startedActivityIds.add(System.identityHashCode(activity))
        _isAppInForeground.value = startedActivityIds.isNotEmpty()
    }

    override fun onActivityResumed(activity: Activity) {
        startedActivityIds.add(System.identityHashCode(activity))
        _isAppInForeground.value = true
    }

    override fun onActivityPaused(activity: Activity) = Unit

    override fun onActivityStopped(activity: Activity) {
        startedActivityIds.remove(System.identityHashCode(activity))
        _isAppInForeground.value = startedActivityIds.isNotEmpty()
    }

    override fun onActivitySaveInstanceState(activity: Activity, outState: Bundle) = Unit

    override fun onActivityDestroyed(activity: Activity) {
        startedActivityIds.remove(System.identityHashCode(activity))
        _isAppInForeground.value = startedActivityIds.isNotEmpty()
    }
}
