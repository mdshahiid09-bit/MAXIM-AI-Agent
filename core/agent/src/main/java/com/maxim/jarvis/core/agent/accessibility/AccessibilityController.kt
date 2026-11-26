package com.maxim.jarvis.core.agent.accessibility

import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import javax.inject.Inject
import javax.inject.Singleton

/**
 * Snapshot of a visible UI node exposed by the Android Accessibility Service.
 */
data class AccessibleNodeInfo(
    val text: String,
    val contentDescription: String,
    val className: String,
    val isClickable: Boolean,
    val isEditable: Boolean,
    val boundsSummary: String,
)

/**
 * Delegate implemented by `MaximAccessibilityService` when connected by the user.
 */
interface AccessibilityServiceBridge {
    fun performTap(x: Float, y: Float): Boolean
    fun performSwipe(startX: Float, startY: Float, endX: Float, endY: Float, durationMs: Long): Boolean
    fun performScroll(forward: Boolean): Boolean
    fun performTypeText(text: String): Boolean
    fun readVisibleNodes(): List<AccessibleNodeInfo>
    fun summarizeScreen(): String?
}

/**
 * Thread-safe bridge between `:core:agent` tools and the optional Android Accessibility Service.
 */
@Singleton
class AccessibilityController @Inject constructor() {

    private val lock = Any()

    @Volatile
    private var bridge: AccessibilityServiceBridge? = null

    private val _isServiceConnected = MutableStateFlow(false)
    val isServiceConnected: StateFlow<Boolean> = _isServiceConnected.asStateFlow()

    private val _screenSummary = MutableStateFlow<String?>(null)
    val screenSummary: StateFlow<String?> = _screenSummary.asStateFlow()

    /**
     * Registers an active [AccessibilityServiceBridge] when the user enables MAXIM's Accessibility Service.
     */
    fun attachService(serviceBridge: AccessibilityServiceBridge) {
        synchronized(lock) {
            bridge = serviceBridge
            _isServiceConnected.value = true
            _screenSummary.value = serviceBridge.summarizeScreen()
        }
    }

    /**
     * Unregisters the bridge when the Accessibility Service is disconnected or destroyed.
     */
    fun detachService() {
        synchronized(lock) {
            bridge = null
            _isServiceConnected.value = false
            _screenSummary.value = null
        }
    }

    fun updateScreenSummary(summary: String?) {
        _screenSummary.value = summary
    }

    fun dispatchTap(x: Float, y: Float): Boolean =
        synchronized(lock) { bridge?.performTap(x, y) } ?: false

    fun dispatchSwipe(
        startX: Float,
        startY: Float,
        endX: Float,
        endY: Float,
        durationMs: Long = 300L,
    ): Boolean = synchronized(lock) {
        bridge?.performSwipe(startX, startY, endX, endY, durationMs)
    } ?: false

    fun dispatchScroll(forward: Boolean = true): Boolean =
        synchronized(lock) { bridge?.performScroll(forward) } ?: false

    fun dispatchTypeText(text: String): Boolean =
        synchronized(lock) { bridge?.performTypeText(text) } ?: false

    fun readVisibleNodes(): List<AccessibleNodeInfo> =
        synchronized(lock) { bridge?.readVisibleNodes().orEmpty() }
}
