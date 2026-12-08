package com.example.capture.accessibility

import android.accessibilityservice.AccessibilityService
import android.content.ComponentName
import android.content.Context
import android.graphics.Rect
import android.provider.Settings
import android.text.TextUtils
import android.view.accessibility.AccessibilityEvent
import android.view.accessibility.AccessibilityNodeInfo
import com.example.CaptionSignal
import com.example.HalaAppContainer

class HalaCaptionAccessibilityService : AccessibilityService() {

    private var lastEmittedCaption: String = ""
    private var lastEmitTimeMs: Long = 0L

    override fun onServiceConnected() {
        super.onServiceConnected()
        isServiceConnected = true
    }

    override fun onAccessibilityEvent(event: AccessibilityEvent?) {
        if (event == null) return
        val pkg = event.packageName?.toString().orEmpty()
        if (pkg.isBlank() || pkg == packageName) return

        val root = rootInActiveWindow ?: return
        val screenHeight = resources.displayMetrics.heightPixels.coerceAtLeast(1)
        val candidates = mutableListOf<String>()

        collectCaptionNodes(
            node = root,
            pkg = pkg,
            screenHeight = screenHeight,
            out = candidates,
            depth = 0
        )

        val combined = candidates
            .distinct()
            .joinToString(" ")
            .replace(Regex("\\s+"), " ")
            .trim()

        if (combined.length >= 3) {
            val now = System.currentTimeMillis()
            if (combined != lastEmittedCaption || (now - lastEmitTimeMs) > 4000L) {
                lastEmittedCaption = combined
                lastEmitTimeMs = now
                HalaAppContainer.get(applicationContext).emitCaptionSignal(
                    CaptionSignal(
                        text = combined,
                        sourcePackage = pkg,
                        timestamp = now
                    )
                )
            }
        }
    }

    override fun onInterrupt() = Unit

    override fun onDestroy() {
        isServiceConnected = false
        super.onDestroy()
    }

    private fun collectCaptionNodes(
        node: AccessibilityNodeInfo,
        pkg: String,
        screenHeight: Int,
        out: MutableList<String>,
        depth: Int
    ) {
        if (depth > 18) return

        // Privacy guarantee: never inspect password fields or editable text inputs
        if (node.isPassword || node.isEditable) return
        val cls = node.className?.toString().orEmpty()
        if (cls.contains("EditText", ignoreCase = true)) return

        val viewId = node.viewIdResourceName?.lowercase().orEmpty()
        val text = node.text?.toString()?.trim().orEmpty()

        val isKnownCaptionView = viewId.contains("subtitle") ||
            viewId.contains("caption") ||
            viewId.contains("cc_") ||
            cls.contains("SubtitleView", ignoreCase = true)

        if (text.length >= 3 && !isIgnoredUiText(text)) {
            if (isKnownCaptionView) {
                out.add(text)
            } else if (isLikelyVideoPlayerCaption(pkg, viewId, text, node, screenHeight)) {
                out.add(text)
            }
        }

        for (i in 0 until node.childCount) {
            val child = node.getChild(i) ?: continue
            collectCaptionNodes(child, pkg, screenHeight, out, depth + 1)
        }
    }

    private fun isLikelyVideoPlayerCaption(
        pkg: String,
        viewId: String,
        text: String,
        node: AccessibilityNodeInfo,
        screenHeight: Int
    ): Boolean {
        if (pkg !in TARGET_VIDEO_PACKAGES) return false
        if (viewId.contains("title") || viewId.contains("author") || viewId.contains("button")) {
            return false
        }
        val bounds = Rect()
        node.getBoundsInScreen(bounds)
        val isInVideoBand = bounds.top > (screenHeight * 0.12f) && bounds.bottom < (screenHeight * 0.88f)
        val hasSentenceShape = text.contains(' ') && text.length in 6..180
        return isInVideoBand && hasSentenceShape && !node.isClickable
    }

    private fun isIgnoredUiText(text: String): Boolean {
        val lower = text.lowercase().trim()
        if (lower.matches(Regex("^\\d{1,2}:\\d{2}(:\\d{2})?(\\s*/\\s*\\d{1,2}:\\d{2}(:\\d{2})?)?$"))) {
            return true
        }
        return lower in IGNORED_UI_LABELS
    }

    companion object {
        @Volatile
        var isServiceConnected: Boolean = false
            private set

        private val TARGET_VIDEO_PACKAGES = setOf(
            "com.google.android.youtube",
            "com.facebook.katana",
            "com.facebook.lite"
        )

        private val IGNORED_UI_LABELS = setOf(
            "subscribe", "subscribed", "like", "dislike", "share", "comment", "comments",
            "skip ad", "skip ads", "watch later", "save", "remix", "download", "live",
            "اشتراك", "مشترك", "إعجاب", "مشاركة", "تعليق", "تعليقات", "تخطي الإعلان", "بث مباشر"
        )

        fun isAccessibilityEnabled(context: Context): Boolean {
            if (isServiceConnected) return true
            val enabledServices = Settings.Secure.getString(
                context.contentResolver,
                Settings.Secure.ENABLED_ACCESSIBILITY_SERVICES
            ) ?: return false
            val expectedComponent = ComponentName(context, HalaCaptionAccessibilityService::class.java)
            val splitter = TextUtils.SimpleStringSplitter(':')
            splitter.setString(enabledServices)
            while (splitter.hasNext()) {
                val componentName = ComponentName.unflattenFromString(splitter.next())
                if (componentName == expectedComponent) {
                    return true
                }
            }
            return false
        }
    }
}
