package com.antigravity.skipapp

import android.accessibilityservice.AccessibilityService
import android.content.Context
import android.graphics.Bitmap
import android.os.Handler
import android.os.Build
import android.os.SystemClock
import android.view.Display
import java.util.concurrent.ExecutorService
import java.util.concurrent.Executors

/** Optional image fallback; ordinary node scans never wait for screenshots or image processing. */
class LeisuVisualFallback(private val service: SkipAccessibilityService, private val handler: Handler) {
    companion object {
        const val PACKAGE = "com.leisu.sports"
        const val PREFS = "visual_skip"
        const val MODE = "leisu_visual_mode"
        const val OFF = 0
        const val OBSERVE = 1
        const val CLICK = 2
        const val DEFAULT_MODE = CLICK
        fun preferences(context: Context) = context.createDeviceProtectedStorageContext().getSharedPreferences(PREFS, 0)
        private const val LAUNCH_MS = 6000L
        private const val FRAME_AGE_MS = 750L
        private const val CAPTURE_INTERVAL_MS = 450L
        private const val MAX_CAPTURES = 8
    }

    private var mode = readMode()
    private var foreground = ""
    private var enteredAt = 0L
    private var used = true
    private var token = 0
    private var windowId = -1
    private var busy = false
    private var captures = 0
    private var lastCaptureAt = 0L
    private var firstPoint = 0L
    private var firstWidth = 0
    private var firstHeight = 0
    private var firstAt = 0L
    private var executor: ExecutorService? = null
    private var captureLaunch = 0
    private var captureToken = -1
    private var paused = false
    private var entryFrom = ""
    private var terminalReason = SkipAccessibilityService.R_VISUAL_USED
    private var lastReported = 0
    private var windowSource = false
    private var windowAttempted = false
    private var firstSource = 0
    val enabled: Boolean get() = mode != OFF
    val retainingSystemPause: Boolean get() = paused && foreground == PACKAGE

    private fun readMode(): Int = preferences(service).getInt(MODE, DEFAULT_MODE)

    fun reloadMode() {
        cancel(SkipAccessibilityService.R_VISUAL_MODE)
        mode = readMode()
        if (mode == OFF) LeisuDiagnostics.clearPreview()
    }

    private fun report(reason: Int) {
        val changed = LeisuDiagnostics.visualState(reason, enteredAt, captures, mode, entryFrom)
        if (reason == SkipAccessibilityService.R_VISUAL_CAPTURE || changed || lastReported != reason) SkipAccessibilityService.diagRecord(reason, PACKAGE)
        lastReported = reason
    }

    fun pauseForSystem() {
        if (mode == OFF || foreground != PACKAGE || paused) return
        paused = true
        invalidate()
        report(SkipAccessibilityService.R_VISUAL_PAUSED)
    }

    /** Called with foreground roots, or the existing explicitly ignored desktop/system events. */
    fun foregroundChanged(pkg: String) {
        if (mode == OFF) return
        if (pkg == foreground) {
            if (paused) {
                paused = false
                if (!used && !active()) stop(SkipAccessibilityService.R_VISUAL_EXPIRED)
                else report(if (used) terminalReason else SkipAccessibilityService.R_VISUAL_RESUMED)
            }
            return
        }
        if (isTransient(pkg)) {
            if (foreground == PACKAGE) {
                pauseForSystem()
            } else foreground = pkg
            return
        }
        if (!used && foreground == PACKAGE) {
            report(SkipAccessibilityService.R_VISUAL_LEFT)
        }
        entryFrom = foreground
        invalidate()
        foreground = pkg
        paused = false
        used = true
        if (pkg == PACKAGE) {
            enteredAt = SystemClock.elapsedRealtime()
            captures = 0
            windowId = -1
            used = false
            windowSource = false
            windowAttempted = false
            terminalReason = SkipAccessibilityService.R_VISUAL_USED
            report(SkipAccessibilityService.R_VISUAL_ARMED)
        }
    }

    fun nodeScan(pkg: String, id: Int, hasTarget: Boolean) {
        if (mode == OFF) {
            if (pkg == PACKAGE) report(SkipAccessibilityService.R_VISUAL_OFF)
            return
        }
        foregroundChanged(pkg)
        if (pkg != PACKAGE) return
        if (used) { report(terminalReason); return }
        if (hasTarget) {
            stop(SkipAccessibilityService.R_VISUAL_NODE)
            return
        }
        if (windowId != -1 && windowId != id) invalidate()
        windowId = id
        if (busy) report(SkipAccessibilityService.R_VISUAL_PENDING)
        else if (LeisuDiagnostics.visualStatus == 0) report(SkipAccessibilityService.R_VISUAL_RESUMED)
        schedule()
    }

    private fun active(): Boolean = !used && !paused && foreground == PACKAGE && mode in OBSERVE..CLICK &&
            SystemClock.elapsedRealtime() - enteredAt in 0..LAUNCH_MS

    private fun schedule() {
        if (paused) return
        if (!active()) {
            if (!used) stop(SkipAccessibilityService.R_VISUAL_EXPIRED)
            return
        }
        if (busy || handler.hasCallbacks(captureRunnable)) return
        if (!hasCaptureBudget()) {
            stop(SkipAccessibilityService.R_VISUAL_CAPTURE_LIMIT)
            return
        }
        val now = SystemClock.elapsedRealtime()
        var wait = (lastCaptureAt + CAPTURE_INTERVAL_MS - now).coerceAtLeast(150L)
        if (firstPoint == 0L && captures > 0) {
            // Leave physical requests for a late-rendered ad, within the original deadline.
            val slot = (enteredAt + LAUNCH_MS - FRAME_AGE_MS - now) / (MAX_CAPTURES - captures)
            wait = maxOf(wait, slot)
        }
        handler.postDelayed(captureRunnable, wait)
    }

    // A match on the final ordinary capture needs one fresh frame to confirm it.
    private fun hasCaptureBudget(): Boolean = captures < MAX_CAPTURES ||
            captures == MAX_CAPTURES && firstPoint != 0L

    private val captureRunnable = Runnable {
        if (!active()) {
            if (!used) stop(SkipAccessibilityService.R_VISUAL_EXPIRED)
        } else if (!service.visualWindowSafe(windowId, 0, 0)) {
            stop(service.visualGateReason)
        } else {
            capture()
        }
    }

    private val captureTimeout = Runnable {
        if (busy && !used && captureToken == token && captureLaunch == LeisuDiagnostics.launchId) {
            SkipAccessibilityService.diagVisualError = -1
            stop(SkipAccessibilityService.R_VISUAL_ERROR)
        }
        // No cancellation API exists. Keep the physical gate until the old request completes.
    }

    private fun capture() {
        var requestSource = 1
        if (windowSource) {
            if (Build.VERSION.SDK_INT >= 34 && service.visualWindowCaptureSafe(windowId, 0, 0)) requestSource = 2
            else {
                windowSource = false
                firstPoint = 0L
                report(SkipAccessibilityService.R_VISUAL_SOURCE_REJECT)
            }
        }
        if (!active()) {
            if (!used && !paused) stop(SkipAccessibilityService.R_VISUAL_EXPIRED)
            return
        }
        // Window-source validation may have invalidated the first frame after scheduling.
        if (!hasCaptureBudget()) {
            stop(SkipAccessibilityService.R_VISUAL_CAPTURE_LIMIT)
            return
        }
        busy = true
        captures++
        lastCaptureAt = SystemClock.elapsedRealtime()
        val requestedAt = lastCaptureAt
        val requestToken = token
        val requestWindow = windowId
        val requestFingerprint = service.visualTreeFingerprint
        val requestLaunch = LeisuDiagnostics.launchId
        captureLaunch = requestLaunch
        captureToken = requestToken
        handler.postDelayed(captureTimeout, 1500L)
        SkipAccessibilityService.diagCounters[SkipAccessibilityService.C_VISUAL_CAPTURES]++
        report(SkipAccessibilityService.R_VISUAL_CAPTURE)
        val requestFrame = LeisuDiagnostics.imageCaptures
        val worker = executor ?: Executors.newSingleThreadExecutor { task ->
            Thread(task, "skip-visual")
        }.also { executor = it }
        try {
            val callback = object : AccessibilityService.TakeScreenshotCallback {
                override fun onSuccess(result: AccessibilityService.ScreenshotResult) {
                    var hardware: Bitmap? = null
                    var software: Bitmap? = null
                    var preview: Bitmap? = null
                    val evidence = IntArray(12)
                    var point = 0L
                    var width = 0
                    var height = 0
                    var failed = false
                    val startedAt = SystemClock.elapsedRealtime()
                    val buffer = result.hardwareBuffer
                    try {
                        hardware = Bitmap.wrapHardwareBuffer(buffer, result.colorSpace)
                        if (hardware != null && hardware.width in 316..2160 && hardware.height in 600..4800 &&
                            hardware.width.toLong() * hardware.height <= 4500000L) {
                            width = hardware.width
                            height = hardware.height
                            software = hardware.copy(Bitmap.Config.ARGB_8888, false)
                            if (software != null) {
                                val pixels = IntArray(width * height)
                                software.getPixels(pixels, 0, width, 0, 0, width, height)
                                point = LeisuVisualMatcher.find(pixels, width, height, evidence)
                                // 独立sRGB裁片，与识别使用完全相同的getPixels结果。
                                val left = width * 3 / 4
                                preview = Bitmap.createBitmap(pixels, left, width, width - left, height / 6, Bitmap.Config.ARGB_8888)
                            } else failed = true
                        } else failed = true
                    } catch (_: Exception) {
                        failed = true
                    } finally {
                        software?.recycle()
                        hardware?.recycle()
                        buffer.close()
                    }
                    val elapsed = SystemClock.elapsedRealtime() - startedAt
                    handler.post {
                        busy = false
                        handler.removeCallbacks(captureTimeout)
                        if (requestToken == token && requestLaunch == LeisuDiagnostics.launchId) {
                            // 截屏返回前可能已切走且事件尚未派发；其他窗口的像素不能进入雷速预览。
                            if (!service.visualWindowSafe(requestWindow, 0, 0)) {
                                preview?.recycle()
                                stop(SkipAccessibilityService.R_VISUAL_BLOCKED)
                                return@post
                            }
                            if (requestSource == 2 && !service.visualWindowCaptureSafe(requestWindow, width, height)) {
                                preview?.recycle()
                                windowSource = false
                                firstPoint = 0L
                                report(SkipAccessibilityService.R_VISUAL_SOURCE_REJECT)
                                schedule()
                                return@post
                            }
                            if (requestSource == 1 && !service.visualWindowSafe(requestWindow, width, height)) {
                                preview?.recycle()
                                stop(SkipAccessibilityService.R_VISUAL_BLOCKED)
                                return@post
                            }
                            val published = LeisuDiagnostics.publishFrame(requestLaunch, requestWindow, requestFrame,
                                requestedAt, width, height, if (point > 0L) evidence[11] else point.toInt(), elapsed, preview, evidence, requestSource)
                            if (!published) {
                                preview?.recycle()
                                stop(SkipAccessibilityService.R_VISUAL_BLOCKED)
                                return@post
                            }
                            SkipAccessibilityService.diagVisualMillis = elapsed
                            SkipAccessibilityService.diagVisualStage = if (point > 0L) evidence[11] else point.toInt()
                            SkipAccessibilityService.diagVisualWidth = width
                            SkipAccessibilityService.diagVisualHeight = height
                            SkipAccessibilityService.diagVisualError = 0
                            if (failed) stop(SkipAccessibilityService.R_VISUAL_ERROR)
                            else acceptFrame(requestWindow, requestedAt, requestFingerprint, point, width, height, requestSource)
                        } else {
                            preview?.recycle()
                            if (active()) schedule()
                        }
                    }
                }

                override fun onFailure(errorCode: Int) {
                    handler.post {
                        busy = false
                        handler.removeCallbacks(captureTimeout)
                        if (requestToken == token && requestLaunch == LeisuDiagnostics.launchId) {
                            SkipAccessibilityService.diagVisualError = errorCode
                            if (requestSource == 2 && errorCode != 6) {
                                windowSource = false
                                firstPoint = 0L
                                report(SkipAccessibilityService.R_VISUAL_SOURCE_REJECT)
                                schedule()
                            } else stop(SkipAccessibilityService.R_VISUAL_ERROR)
                        } else if (active()) schedule()
                    }
                }
            }
            if (requestSource == 2) {
                report(SkipAccessibilityService.R_VISUAL_WINDOW_SOURCE)
                service.takeScreenshotOfWindow(requestWindow, worker, callback)
            } else service.takeScreenshot(Display.DEFAULT_DISPLAY, worker, callback)
        } catch (_: Exception) {
            busy = false
            handler.removeCallbacks(captureTimeout)
            if (requestSource == 2) {
                windowSource = false
                firstPoint = 0L
                report(SkipAccessibilityService.R_VISUAL_SOURCE_REJECT)
                schedule()
            } else stop(SkipAccessibilityService.R_VISUAL_ERROR)
        }
    }

    private fun acceptFrame(id: Int, requestedAt: Long, fingerprint: Long, point: Long, width: Int, height: Int, source: Int) {
        val now = SystemClock.elapsedRealtime()
        if (!active()) {
            stop(SkipAccessibilityService.R_VISUAL_EXPIRED)
            return
        }
        if (readMode() != mode || id != windowId || !service.visualWindowSafe(id, width, height)) {
            stop(service.visualGateReason)
            return
        }
        if (service.visualTreeFingerprint != fingerprint) {
            firstPoint = 0L
            SkipAccessibilityService.diagRecord(SkipAccessibilityService.R_VISUAL_CHANGED, PACKAGE)
            schedule()
            return
        }
        if (now - requestedAt !in 0..FRAME_AGE_MS) {
            firstPoint = 0L
            SkipAccessibilityService.diagRecord(SkipAccessibilityService.R_VISUAL_STALE, PACKAGE)
            schedule()
            return
        }
        if (point <= 0L) {
            firstPoint = 0L
            val empty = point == -6L || point == -7L
            report(if (empty) SkipAccessibilityService.R_VISUAL_EMPTY else SkipAccessibilityService.R_VISUAL_NO_MATCH)
            if (empty && !windowAttempted && Build.VERSION.SDK_INT >= 34) {
                windowAttempted = true
                windowSource = true
            }
            schedule()
            return
        }
        SkipAccessibilityService.diagCounters[SkipAccessibilityService.C_VISUAL_MATCHES]++
        LeisuDiagnostics.imageMatch()
        val x = (point ushr 32).toInt()
        val y = point.toInt()
        val sameTarget = firstPoint != 0L && firstWidth == width && firstHeight == height &&
                firstSource == source &&
                requestedAt - firstAt in CAPTURE_INTERVAL_MS..2000L &&
                kotlin.math.abs(x - (firstPoint ushr 32).toInt()) <= width / 100 &&
                kotlin.math.abs(y - firstPoint.toInt()) <= width / 100
        if (!sameTarget) {
            firstPoint = point
            firstWidth = width
            firstHeight = height
            firstAt = requestedAt
            firstSource = source
            report(SkipAccessibilityService.R_VISUAL_FIRST)
            schedule()
            return
        }
        // Consume before dispatch. Rejected/cancelled gestures must never grant a second image tap.
        used = true
        terminalReason = SkipAccessibilityService.R_VISUAL_USED
        report(terminalReason)
        handler.removeCallbacks(captureRunnable)
        if (mode == OBSERVE) {
            SkipAccessibilityService.diagRecord(SkipAccessibilityService.R_VISUAL_OBSERVE, PACKAGE)
            DiagStore.append("VISUAL_OBSERVE", PACKAGE)
        } else if (!service.visualClick(id, width, height, x, y, fingerprint, source == 2)) {
            terminalReason = SkipAccessibilityService.R_VISUAL_BLOCKED
            report(terminalReason)
        }
    }

    private fun stop(reason: Int) {
        used = true
        terminalReason = reason
        invalidate()
        report(reason)
    }

    private fun invalidate() {
        token++
        firstPoint = 0L
        handler.removeCallbacks(captureRunnable)
    }

    fun cancel(reason: Int = SkipAccessibilityService.R_VISUAL_CANCELLED) {
        if (!used && foreground == PACKAGE) SkipAccessibilityService.diagRecord(reason, PACKAGE)
        invalidate()
        paused = false
        used = true
        terminalReason = reason
    }

    fun close() {
        cancel()
        handler.removeCallbacks(captureTimeout)
        executor?.shutdown()
        executor = null
    }

    private fun isTransient(pkg: String): Boolean = when (pkg) {
        "android", "com.android.systemui", "com.oplus.screenshot" -> true
        else -> false
    }
}
