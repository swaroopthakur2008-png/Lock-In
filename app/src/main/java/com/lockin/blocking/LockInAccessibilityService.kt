package com.lockin.blocking

import android.accessibilityservice.AccessibilityService
import android.content.Intent
import android.util.Log
import android.view.accessibility.AccessibilityEvent
import android.view.accessibility.AccessibilityNodeInfo
import com.lockin.data.FocusRepository
import com.lockin.ui.BlockedActivity

class LockInAccessibilityService : AccessibilityService() {
    private var lastBlockedAt = 0L
    private var lastPackage = ""

    override fun onAccessibilityEvent(event: AccessibilityEvent?) {
        if (event == null || event.eventType != AccessibilityEvent.TYPE_WINDOW_STATE_CHANGED &&
            event.eventType != AccessibilityEvent.TYPE_WINDOW_CONTENT_CHANGED
        ) return
        val packageName = event.packageName?.toString() ?: return
        if (packageName == applicationInfo.packageName || packageName == lastPackage &&
            System.currentTimeMillis() - lastBlockedAt < BLOCK_COOLDOWN_MS
        ) return

        val repository = FocusRepository(this)
        if (repository.activeEndTime() <= System.currentTimeMillis()) return
        val settings = repository.settings()
        val reason = when {
            packageName in settings.blockedPackages -> "This app is on your focus blocklist."
            else -> {
                val label = findExactShortFormLabel(rootInActiveWindow, settings.blockShorts, settings.blockReels)
                if (label != null) "LOCK IN detected the \"$label\" label during your focus session." else return
            }
        }
        lastPackage = packageName
        lastBlockedAt = System.currentTimeMillis()
        try {
            startActivity(Intent(this, BlockedActivity::class.java).apply {
                addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TOP)
                putExtra(BlockedActivity.EXTRA_REASON, reason)
            })
        } catch (error: Exception) {
            Log.w(TAG, "Unable to open the focus block screen.", error)
        }
    }

    private fun findExactShortFormLabel(
        root: AccessibilityNodeInfo?,
        blockShorts: Boolean,
        blockReels: Boolean
    ): String? {
        if (root == null || (!blockShorts && !blockReels)) return null
        val packageName = root.packageName?.toString() ?: return null
        if (packageName != BlockingRules.YOUTUBE_PACKAGE && packageName != BlockingRules.INSTAGRAM_PACKAGE) return null
        val expected = when {
            blockShorts && packageName == BlockingRules.YOUTUBE_PACKAGE -> "Shorts"
            blockReels && packageName == BlockingRules.INSTAGRAM_PACKAGE -> "Reels"
            else -> return null
        }
        val stack = ArrayDeque<AccessibilityNodeInfo>()
        stack.add(root)
        var inspected = 0
        while (stack.isNotEmpty() && inspected++ < MAX_NODES) {
            val node = stack.removeLast()
            val text = node.text?.toString().orEmpty()
            val description = node.contentDescription?.toString().orEmpty()
            if (BlockingRules.isSelectedShortFormLabel(
                    packageName, text, node.isSelected, blockShorts, blockReels
                ) || BlockingRules.isSelectedShortFormLabel(
                    packageName, description, node.isSelected, blockShorts, blockReels
                )
            ) return expected
            for (index in 0 until node.childCount) node.getChild(index)?.let(stack::add)
        }
        return null
    }

    override fun onInterrupt() = Unit

    companion object {
        private const val BLOCK_COOLDOWN_MS = 2_500L
        private const val MAX_NODES = 500
        private const val TAG = "LockInAccessibility"
    }
}
