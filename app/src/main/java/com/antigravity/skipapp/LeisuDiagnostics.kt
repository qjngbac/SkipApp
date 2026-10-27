package com.antigravity.skipapp

import android.graphics.Bitmap
import android.graphics.Rect
import android.os.SystemClock

/** 当前段统计与最后有效截屏分开；旧图只用于诊断，不参与点击确认。 */
object LeisuDiagnostics {
    @JvmField var launchId = 0
    @JvmField var startedAt = 0L
    @JvmField var endedAt = 0L
    @JvmField var active = false
    @JvmField var windowId = -1
    @JvmField var scans = 0
    @JvmField var candidates = 0
    @JvmField var nodeClicks = 0
    @JvmField var gestureClicks = 0
    @JvmField var imageCaptures = 0
    @JvmField var imageMatches = 0
    @JvmField var imageClicks = 0
    @JvmField var targetId: String? = null
    @JvmField var targetText: CharSequence? = null
    @JvmField var nearId: String? = null
    @JvmField var nearText: CharSequence? = null
    @JvmField var nearClass: CharSequence? = null
    @JvmField var nearReject = 0
    @JvmField var nearState = 0
    @JvmField val nearRect = IntArray(4)
    @JvmField val nearWin = IntArray(4)
    @JvmField var preview: Bitmap? = null
    @JvmField var previewLaunchId = 0
    @JvmField var previewStartedAt = 0L
    @JvmField var previewWindowId = -1
    @JvmField var previewFrame = 0
    @JvmField var previewAt = 0L
    @JvmField var imageWidth = 0
    @JvmField var imageHeight = 0
    @JvmField var imageStage = 0
    @JvmField var imageMillis = 0L
    @JvmField val textEvidence = IntArray(12).also { it[0] = -1 }
    @JvmField var imageSource = 0
    @JvmField var visualStatus = 0
    @JvmField var visualEnteredAt = 0L
    @JvmField var visualCaptures = 0
    @JvmField var visualMode = 0
    @JvmField var visualFrom: String? = null
    @JvmField val codes = IntArray(64)
    @JvmField val times = LongArray(64)
    @JvmField val windows = IntArray(64)
    @JvmField var cursor = 0
    private var nextId = 0

    fun observeRoot(pkg: String, id: Int, now: Long) {
        if (pkg != LeisuVisualFallback.PACKAGE) {
            if (active) {
                active = false
                endedAt = now
            }
            return
        }
        if (!active) {
            resetObservation()
            nextId++
            launchId = nextId
            startedAt = now
            active = true
        }
        windowId = id
    }

    fun leave() {
        if (active) {
            active = false
            endedAt = SystemClock.elapsedRealtime()
        }
    }

    fun clear() {
        resetObservation()
        clearPreview()
    }

    private fun resetObservation() {
        launchId = 0
        startedAt = 0L
        endedAt = 0L
        active = false
        windowId = -1
        scans = 0
        candidates = 0
        nodeClicks = 0
        gestureClicks = 0
        imageCaptures = 0
        imageMatches = 0
        imageClicks = 0
        targetId = null
        targetText = null
        nearId = null
        nearText = null
        nearClass = null
        nearReject = 0
        nearState = 0
        nearRect.fill(0)
        nearWin.fill(0)
        codes.fill(0)
        times.fill(0L)
        windows.fill(0)
        cursor = 0
        visualStatus = 0
        visualEnteredAt = 0L
        visualCaptures = 0
        visualMode = 0
        visualFrom = null
    }

    fun visualState(reason: Int, entered: Long, captures: Int, mode: Int, from: String): Boolean {
        if (!active || launchId == 0) return false
        val changed = visualStatus != reason
        visualStatus = reason
        visualEnteredAt = entered
        visualCaptures = captures
        visualMode = mode
        visualFrom = from
        return changed
    }

    fun record(reason: Int, pkg: String?, now: Long) {
        if (launchId == 0 || pkg != LeisuVisualFallback.PACKAGE) return
        if (!active) {
            when (reason) {
                SkipAccessibilityService.R_VISUAL_LEFT, SkipAccessibilityService.R_VISUAL_CANCELLED,
                SkipAccessibilityService.R_VISUAL_MODE, SkipAccessibilityService.R_VISUAL_BLOCKED,
                SkipAccessibilityService.R_VISUAL_PAUSED,
                SkipAccessibilityService.R_VISUAL_ERROR -> Unit
                else -> return
            }
        }
        codes[cursor] = reason
        times[cursor] = now
        windows[cursor] = windowId
        cursor = (cursor + 1) % codes.size
        when (reason) {
            SkipAccessibilityService.R_CLICK_NODE -> nodeClicks++
            SkipAccessibilityService.R_CLICK_GESTURE -> gestureClicks++
            SkipAccessibilityService.R_VISUAL_CLICK -> {
                gestureClicks++
                imageClicks++
            }
            SkipAccessibilityService.R_VISUAL_CAPTURE -> imageCaptures++
        }
    }

    fun scanned() {
        if (active && launchId != 0) scans++
    }

    fun candidate(id: String?, text: CharSequence?) {
        if (!active || launchId == 0) return
        candidates++
        targetId = id
        targetText = text
    }

    fun nearMiss(id: String?, text: CharSequence?, cls: CharSequence?, rect: Rect, win: Rect, state: Int, reason: Int) {
        if (!active || launchId == 0) return
        nearId = id
        nearText = text
        nearClass = cls
        nearReject = reason
        nearState = state
        nearRect[0] = rect.left
        nearRect[1] = rect.top
        nearRect[2] = rect.right
        nearRect[3] = rect.bottom
        nearWin[0] = win.left
        nearWin[1] = win.top
        nearWin[2] = win.right
        nearWin[3] = win.bottom
    }

    fun imageMatch() {
        if (active && launchId != 0) imageMatches++
    }

    @JvmOverloads
    fun publishFrame(launch: Int, window: Int, frame: Int, at: Long, width: Int, height: Int, stage: Int, millis: Long, bitmap: Bitmap?, evidence: IntArray? = null, source: Int = 1): Boolean {
        if (!active || launchId == 0 || launch != launchId) return false
        // 当前请求失败可继续记录错误，但空图不能抹除上一张实际截图。
        if (bitmap == null) return true
        preview = bitmap
        previewLaunchId = launch
        previewStartedAt = startedAt
        previewWindowId = window
        previewFrame = frame
        previewAt = at
        imageWidth = width
        imageHeight = height
        imageStage = stage
        imageMillis = millis
        imageSource = source
        textEvidence.fill(0)
        textEvidence[0] = -1
        if (evidence != null) evidence.copyInto(textEvidence)
        return true
    }

    fun clearPreview() {
        // ImageView 可能仍持有上一帧，不主动 recycle；引用释放后交给 GC。
        preview = null
        previewLaunchId = 0
        previewStartedAt = 0L
        previewWindowId = -1
        previewFrame = 0
        previewAt = 0L
        imageWidth = 0
        imageHeight = 0
        imageStage = 0
        imageMillis = 0L
        imageSource = 0
        textEvidence.fill(0)
        textEvidence[0] = -1
    }
}
