package com.maxim.jarvis.service

import android.accessibilityservice.AccessibilityService
import android.accessibilityservice.GestureDescription
import android.content.Intent
import android.graphics.Path
import android.graphics.Rect
import android.os.Build
import android.os.Bundle
import android.view.accessibility.AccessibilityEvent
import android.view.accessibility.AccessibilityNodeInfo
import dagger.hilt.EntryPoint
import dagger.hilt.InstallIn
import dagger.hilt.android.EntryPointAccessors
import dagger.hilt.components.SingletonComponent
import kotlinx.coroutines.suspendCancellableCoroutine
import timber.log.Timber
import kotlin.coroutines.resume

/**
 * Accessibility service enabling MAXIM to inspect on-screen UI context,
 * perform global navigation actions, dispatch touch gestures, and inject text
 * into editable fields on behalf of the user.
 */
class MaximAccessibilityService : AccessibilityService() {

    @EntryPoint
    @InstallIn(SingletonComponent::class)
    interface AccessibilityEntryPoint {
        fun accessibilityController(): AccessibilityController
    }

    private val controller: AccessibilityController by lazy {
        EntryPointAccessors.fromApplication(
            applicationContext,
            AccessibilityEntryPoint::class.java,
        ).accessibilityController()
    }

    override fun onServiceConnected() {
        super.onServiceConnected()
        controller.attachService(this)
    }

    override fun onAccessibilityEvent(event: AccessibilityEvent?) {
        if (event == null) return
        val pkg = event.packageName?.toString()
        controller.onWindowEvent(
            packageName = pkg,
            timestampMs = System.currentTimeMillis(),
        )
    }

    override fun onInterrupt() {
        Timber.w("MaximAccessibilityService interrupted by system")
    }

    override fun onUnbind(intent: Intent?): Boolean {
        controller.detachService(this)
        return super.onUnbind(intent)
    }

    override fun onDestroy() {
        controller.detachService(this)
        super.onDestroy()
    }

    fun dispatchGlobalAction(action: Int): Boolean {
        return try {
            performGlobalAction(action)
        } catch (t: Throwable) {
            Timber.e(t, "Failed to perform global action=%d", action)
            false
        }
    }

    suspend fun dispatchTap(
        x: Float,
        y: Float,
        durationMs: Long = 100L,
    ): Boolean {
        val safeDuration = durationMs.coerceIn(MIN_GESTURE_DURATION_MS, MAX_GESTURE_DURATION_MS)
        val path = Path().apply {
            moveTo(x.coerceAtLeast(0f), y.coerceAtLeast(0f))
        }
        val stroke = GestureDescription.StrokeDescription(path, 0L, safeDuration)
        return dispatchSingleStrokeGesture(stroke)
    }

    suspend fun dispatchSwipe(
        startX: Float,
        startY: Float,
        endX: Float,
        endY: Float,
        durationMs: Long = 300L,
    ): Boolean {
        val safeDuration = durationMs.coerceIn(MIN_GESTURE_DURATION_MS, MAX_GESTURE_DURATION_MS)
        val path = Path().apply {
            moveTo(startX.coerceAtLeast(0f), startY.coerceAtLeast(0f))
            lineTo(endX.coerceAtLeast(0f), endY.coerceAtLeast(0f))
        }
        val stroke = GestureDescription.StrokeDescription(path, 0L, safeDuration)
        return dispatchSingleStrokeGesture(stroke)
    }

    suspend fun dispatchScroll(
        direction: ScrollDirection,
        distancePx: Float = 600f,
    ): Boolean {
        val metrics = resources.displayMetrics
        val centerX = metrics.widthPixels / 2f
        val centerY = metrics.heightPixels / 2f
        val clampedDistance = distancePx.coerceIn(50f, maxOf(metrics.widthPixels, metrics.heightPixels).toFloat())
        val half = clampedDistance / 2f

        return when (direction) {
            ScrollDirection.DOWN -> dispatchSwipe(centerX, centerY + half, centerX, (centerY - half).coerceAtLeast(0f))
            ScrollDirection.UP -> dispatchSwipe(centerX, (centerY - half).coerceAtLeast(0f), centerX, centerY + half)
            ScrollDirection.RIGHT -> dispatchSwipe(centerX + half, centerY, (centerX - half).coerceAtLeast(0f), centerY)
            ScrollDirection.LEFT -> dispatchSwipe((centerX - half).coerceAtLeast(0f), centerY, centerX + half, centerY)
        }
    }

    fun injectNodeText(text: String, targetQuery: String? = null): Boolean {
        val root = rootInActiveWindow ?: return false
        return try {
            val targetNode = if (!targetQuery.isNullOrBlank()) {
                findFirstEditableOrMatchingNode(root, targetQuery.trim())
            } else {
                root.findFocus(AccessibilityNodeInfo.FOCUS_INPUT)
                    ?: findFirstEditableNode(root)
            } ?: return false

            try {
                val args = Bundle().apply {
                    putCharSequence(AccessibilityNodeInfo.ACTION_ARGUMENT_SET_TEXT_CHARSEQUENCE, text)
                }
                targetNode.performAction(AccessibilityNodeInfo.ACTION_SET_TEXT, args)
            } finally {
                if (targetNode !== root) {
                    safeRecycle(targetNode)
                }
            }
        } catch (t: Throwable) {
            Timber.e(t, "Failed to inject text into accessibility node")
            false
        } finally {
            safeRecycle(root)
        }
    }

    fun clickNodeByQuery(query: String): Boolean {
        val normalized = query.trim()
        if (normalized.isEmpty()) return false
        val root = rootInActiveWindow ?: return false
        return try {
            val target = findFirstMatchingNode(root, normalized) ?: return false
            try {
                performClickOnSelfOrParent(target)
            } finally {
                if (target !== root) {
                    safeRecycle(target)
                }
            }
        } catch (t: Throwable) {
            Timber.e(t, "Failed to click node matching '%s'", normalized)
            false
        } finally {
            safeRecycle(root)
        }
    }

    fun readSafeUiTree(maxDepth: Int = AccessibilityController.DEFAULT_MAX_TREE_DEPTH): UiTreeNode? {
        val root = rootInActiveWindow ?: return null
        return try {
            snapshotNode(root, depth = 0, maxDepth = maxDepth.coerceIn(1, MAX_ALLOWED_TREE_DEPTH))
        } catch (t: Throwable) {
            Timber.e(t, "Failed to read accessibility UI tree")
            null
        } finally {
            safeRecycle(root)
        }
    }

    private suspend fun dispatchSingleStrokeGesture(
        stroke: GestureDescription.StrokeDescription,
    ): Boolean = suspendCancellableCoroutine { continuation ->
        val gesture = GestureDescription.Builder()
            .addStroke(stroke)
            .build()

        val dispatched = dispatchGesture(
            gesture,
            object : GestureResultCallback() {
                override fun onCompleted(gestureDescription: GestureDescription?) {
                    if (continuation.isActive) {
                        continuation.resume(true)
                    }
                }

                override fun onCancelled(gestureDescription: GestureDescription?) {
                    if (continuation.isActive) {
                        continuation.resume(false)
                    }
                }
            },
            null,
        )

        if (!dispatched && continuation.isActive) {
            continuation.resume(false)
        }
    }

    private fun snapshotNode(
        node: AccessibilityNodeInfo,
        depth: Int,
        maxDepth: Int,
    ): UiTreeNode {
        val bounds = Rect()
        node.getBoundsInScreen(bounds)

        val children = if (depth < maxDepth) {
            val count = node.childCount.coerceAtMost(MAX_CHILDREN_PER_NODE)
            buildList(count) {
                for (index in 0 until count) {
                    val child = node.getChild(index) ?: continue
                    try {
                        add(snapshotNode(child, depth + 1, maxDepth))
                    } finally {
                        safeRecycle(child)
                    }
                }
            }
        } else {
            emptyList()
        }

        return UiTreeNode(
            viewIdResourceName = node.viewIdResourceName,
            className = node.className?.toString(),
            text = node.text?.toString(),
            contentDescription = node.contentDescription?.toString(),
            boundsInScreen = bounds,
            isClickable = node.isClickable,
            isEditable = node.isEditable,
            isScrollable = node.isScrollable,
            isFocused = node.isFocused,
            children = children,
        )
    }

    private fun findFirstEditableNode(node: AccessibilityNodeInfo, depth: Int = 0): AccessibilityNodeInfo? {
        if (depth > MAX_ALLOWED_TREE_DEPTH) return null
        if (node.isEditable && node.isVisibleToUser) return node
        for (i in 0 until node.childCount.coerceAtMost(MAX_CHILDREN_PER_NODE)) {
            val child = node.getChild(i) ?: continue
            val match = findFirstEditableNode(child, depth + 1)
            if (match != null) {
                if (match !== child) safeRecycle(child)
                return match
            }
            safeRecycle(child)
        }
        return null
    }

    private fun findFirstEditableOrMatchingNode(
        node: AccessibilityNodeInfo,
        query: String,
        depth: Int = 0,
    ): AccessibilityNodeInfo? {
        if (depth > MAX_ALLOWED_TREE_DEPTH) return null
        if (node.isEditable && nodeMatchesQuery(node, query)) return node
        for (i in 0 until node.childCount.coerceAtMost(MAX_CHILDREN_PER_NODE)) {
            val child = node.getChild(i) ?: continue
            val match = findFirstEditableOrMatchingNode(child, query, depth + 1)
            if (match != null) {
                if (match !== child) safeRecycle(child)
                return match
            }
            safeRecycle(child)
        }
        return null
    }

    private fun findFirstMatchingNode(
        node: AccessibilityNodeInfo,
        query: String,
        depth: Int = 0,
    ): AccessibilityNodeInfo? {
        if (depth > MAX_ALLOWED_TREE_DEPTH) return null
        if (node.isVisibleToUser && nodeMatchesQuery(node, query)) return node
        for (i in 0 until node.childCount.coerceAtMost(MAX_CHILDREN_PER_NODE)) {
            val child = node.getChild(i) ?: continue
            val match = findFirstMatchingNode(child, query, depth + 1)
            if (match != null) {
                if (match !== child) safeRecycle(child)
                return match
            }
            safeRecycle(child)
        }
        return null
    }

    private fun nodeMatchesQuery(node: AccessibilityNodeInfo, query: String): Boolean {
        val textMatch = node.text?.toString()?.contains(query, ignoreCase = true) == true
        val descMatch = node.contentDescription?.toString()?.contains(query, ignoreCase = true) == true
        val idMatch = node.viewIdResourceName?.contains(query, ignoreCase = true) == true
        val hintMatch = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            node.hintText?.toString()?.contains(query, ignoreCase = true) == true
        } else {
            false
        }
        return textMatch || descMatch || idMatch || hintMatch
    }

    private fun performClickOnSelfOrParent(node: AccessibilityNodeInfo): Boolean {
        if (node.isClickable) {
            return node.performAction(AccessibilityNodeInfo.ACTION_CLICK)
        }
        var currentParent = node.parent
        var hops = 0
        while (currentParent != null && hops < 5) {
            val clickable = currentParent.isClickable
            if (clickable) {
                val clicked = currentParent.performAction(AccessibilityNodeInfo.ACTION_CLICK)
                safeRecycle(currentParent)
                return clicked
            }
            val nextParent = currentParent.parent
            safeRecycle(currentParent)
            currentParent = nextParent
            hops++
        }
        if (currentParent != null) {
            safeRecycle(currentParent)
        }
        return node.performAction(AccessibilityNodeInfo.ACTION_CLICK)
    }

    private fun safeRecycle(node: AccessibilityNodeInfo) {
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.UPSIDE_DOWN_CAKE) {
            @Suppress("DEPRECATION")
            node.recycle()
        }
    }

    private companion object {
        const val MIN_GESTURE_DURATION_MS = 25L
        const val MAX_GESTURE_DURATION_MS = 10_000L
        const val MAX_ALLOWED_TREE_DEPTH = 24
        const val MAX_CHILDREN_PER_NODE = 64
    }
}
