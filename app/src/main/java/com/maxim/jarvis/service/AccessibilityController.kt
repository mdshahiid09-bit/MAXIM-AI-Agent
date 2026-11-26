package com.maxim.jarvis.service

import android.graphics.Rect
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import timber.log.Timber
import java.lang.ref.WeakReference
import javax.inject.Inject
import javax.inject.Singleton

/**
 * Scroll direction supported by [AccessibilityController.scroll].
 */
enum class ScrollDirection {
    UP,
    DOWN,
    LEFT,
    RIGHT,
}

/**
 * Immutable snapshot of an Android accessibility UI node for safe agent inspection.
 */
data class UiTreeNode(
    val viewIdResourceName: String?,
    val className: String?,
    val text: String?,
    val contentDescription: String?,
    val boundsInScreen: Rect,
    val isClickable: Boolean,
    val isEditable: Boolean,
    val isScrollable: Boolean,
    val isFocused: Boolean,
    val children: List<UiTreeNode> = emptyList(),
)

/**
 * Singleton bridge between [MaximAccessibilityService] and in-app automation/agent callers.
 */
@Singleton
class AccessibilityController @Inject constructor() {

    private val lock = Any()
    private var serviceRef: WeakReference<MaximAccessibilityService>? = null

    private val _isConnected = MutableStateFlow(false)
    val isConnected: StateFlow<Boolean> = _isConnected.asStateFlow()

    private val _activePackageName = MutableStateFlow<String?>(null)
    val activePackageName: StateFlow<String?> = _activePackageName.asStateFlow()

    private val _lastEventTimestampMs = MutableStateFlow<Long?>(null)
    val lastEventTimestampMs: StateFlow<Long?> = _lastEventTimestampMs.asStateFlow()

    internal fun attachService(service: MaximAccessibilityService) {
        synchronized(lock) {
            serviceRef = WeakReference(service)
            _isConnected.value = true
        }
        Timber.i("MaximAccessibilityService attached to AccessibilityController")
    }

    internal fun detachService(service: MaximAccessibilityService) {
        synchronized(lock) {
            val current = serviceRef?.get()
            if (current == null || current === service) {
                serviceRef = null
                _isConnected.value = false
                _activePackageName.value = null
            }
        }
        Timber.i("MaximAccessibilityService detached from AccessibilityController")
    }

    internal fun onWindowEvent(packageName: String?, timestampMs: Long) {
        if (!packageName.isNullOrBlank()) {
            _activePackageName.value = packageName
        }
        _lastEventTimestampMs.value = timestampMs
    }

    private fun currentService(): MaximAccessibilityService? = synchronized(lock) {
        val service = serviceRef?.get()
        if (service == null && _isConnected.value) {
            _isConnected.value = false
        }
        service
    }

    fun dispatchGlobalAction(action: Int): Boolean {
        val service = currentService() ?: return false
        return service.dispatchGlobalAction(action)
    }

    suspend fun tap(x: Float, y: Float, durationMs: Long = 100L): Boolean {
        val service = currentService() ?: return false
        return service.dispatchTap(x = x, y = y, durationMs = durationMs)
    }

    suspend fun swipe(
        startX: Float,
        startY: Float,
        endX: Float,
        endY: Float,
        durationMs: Long = 300L,
    ): Boolean {
        val service = currentService() ?: return false
        return service.dispatchSwipe(
            startX = startX,
            startY = startY,
            endX = endX,
            endY = endY,
            durationMs = durationMs,
        )
    }

    suspend fun scroll(
        direction: ScrollDirection,
        distancePx: Float = 600f,
    ): Boolean {
        val service = currentService() ?: return false
        return service.dispatchScroll(direction = direction, distancePx = distancePx)
    }

    fun injectText(text: String, targetQuery: String? = null): Boolean {
        val service = currentService() ?: return false
        return service.injectNodeText(text = text, targetQuery = targetQuery)
    }

    fun clickNode(query: String): Boolean {
        val service = currentService() ?: return false
        return service.clickNodeByQuery(query = query)
    }

    fun readUiTree(maxDepth: Int = DEFAULT_MAX_TREE_DEPTH): UiTreeNode? {
        val service = currentService() ?: return null
        return service.readSafeUiTree(maxDepth = maxDepth)
    }

    fun findNodesByText(query: String, maxDepth: Int = DEFAULT_MAX_TREE_DEPTH): List<UiTreeNode> {
        val root = readUiTree(maxDepth = maxDepth) ?: return emptyList()
        val normalized = query.trim()
        if (normalized.isEmpty()) return emptyList()
        val matches = mutableListOf<UiTreeNode>()
        collectMatchingNodes(root, normalized, matches)
        return matches
    }

    private fun collectMatchingNodes(
        node: UiTreeNode,
        query: String,
        out: MutableList<UiTreeNode>,
    ) {
        val matchesText = node.text?.contains(query, ignoreCase = true) == true
        val matchesDesc = node.contentDescription?.contains(query, ignoreCase = true) == true
        val matchesId = node.viewIdResourceName?.contains(query, ignoreCase = true) == true
        if (matchesText || matchesDesc || matchesId) {
            out.add(node)
        }
        node.children.forEach { child ->
            collectMatchingNodes(child, query, out)
        }
    }

    companion object {
        const val DEFAULT_MAX_TREE_DEPTH = 12
    }
}
