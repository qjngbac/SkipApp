package com.antigravity.skipapp

import android.app.Activity
import android.os.Bundle
import android.os.SystemClock
import android.view.View
import android.widget.ImageView
import android.widget.TextView

/** 把服务侧的诊断环与计数器渲染成中文，用户不需要 adb 就能看到"为什么没跳"。 */
class DiagActivity : Activity() {

    private lateinit var summary: TextView
    private lateinit var logView: TextView
    private lateinit var leisuSummary: TextView
    private lateinit var leisuLog: TextView
    private lateinit var leisuPreview: ImageView

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        setContentView(R.layout.activity_diag)
        DiagStore.init(applicationContext)
        summary = findViewById(R.id.tv_diag_summary)
        logView = findViewById(R.id.tv_diag_log)
        leisuSummary = findViewById(R.id.tv_leisu_summary)
        leisuLog = findViewById(R.id.tv_leisu_log)
        leisuPreview = findViewById(R.id.iv_leisu_preview)
        findViewById<TextView>(R.id.btn_diag_reset).setOnClickListener {
            SkipAccessibilityService.resetDiagnostics()
            DiagStore.clearStore()
            render()
        }
    }

    override fun onResume() {
        super.onResume()
        LeisuDiagnostics.leave()
        render()
    }

    override fun onDestroy() {
        leisuPreview.setImageDrawable(null)
        super.onDestroy()
    }

    private fun reasonText(code: Int): String = when (code) {
        SkipAccessibilityService.R_SESSION -> "开始扫描新窗口"
        SkipAccessibilityService.R_IGNORED -> "白名单静默（桌面/系统/金融 App，刻意不跳）"
        SkipAccessibilityService.R_SLEEP -> "熄屏或锁屏，暂停扫描"
        SkipAccessibilityService.R_NO_SIGN -> "本帧没有跳过迹象（没有跳过/Skip/倒计时标签）"
        SkipAccessibilityService.R_ZONE -> "拒绝：控件不在上下边缘带"
        SkipAccessibilityService.R_SIZE -> "拒绝：控件尺寸超过 220x85dp"
        SkipAccessibilityService.R_BUSINESS -> "拒绝：命中业务图标词（搜索/头像/静音等）"
        SkipAccessibilityService.R_LIST -> "拒绝：列表行或开关形态"
        SkipAccessibilityService.R_TEXT -> "拒绝：文本不符合短标签规则"
        SkipAccessibilityService.R_NO_AD -> "拒绝：没有广告上下文证据"
        SkipAccessibilityService.R_STATE -> "拒绝：节点不可见/不可用/不属于当前窗口"
        SkipAccessibilityService.R_CLICK_NODE -> "已点击跳过控件（ACTION_CLICK）"
        SkipAccessibilityService.R_CLICK_GESTURE -> "已点击跳过控件（物理手势）"
        SkipAccessibilityService.R_GESTURE_REJECT -> "系统未接受手势"
        SkipAccessibilityService.R_REFRESH_FAIL -> "命中候选但节点刷新失败，未发出点击"
        SkipAccessibilityService.R_EXHAUSTED -> "重开预算用尽，本窗口收束"
        SkipAccessibilityService.R_TIMEOUT -> "手势回调超时"
        SkipAccessibilityService.R_WINDOW_DONE -> "本窗口判定结束"
        SkipAccessibilityService.R_WATCHDOG -> "看门狗发现新会话"
        SkipAccessibilityService.R_VISUAL_CAPTURE -> "雷速图像：请求本地截屏"
        SkipAccessibilityService.R_VISUAL_NO_MATCH -> "雷速图像：画面证据不足，不点击"
        SkipAccessibilityService.R_VISUAL_FIRST -> "雷速图像：首帧识别通过，等待第二帧"
        SkipAccessibilityService.R_VISUAL_OBSERVE -> "雷速图像：两帧确认，仅观察未点击"
        SkipAccessibilityService.R_VISUAL_CLICK -> "雷速图像：两帧确认，已发出唯一一次点击"
        SkipAccessibilityService.R_VISUAL_NODE -> "雷速图像：已有跳过节点，交给普通流程"
        SkipAccessibilityService.R_VISUAL_BLOCKED -> "雷速图像：前台/窗口/屏幕或节点状态改变，取消"
        SkipAccessibilityService.R_VISUAL_STALE -> "雷速图像：截屏超过 750ms，丢弃旧画面"
        SkipAccessibilityService.R_VISUAL_ERROR -> "雷速图像：截屏或读取失败，停止兜底"
        SkipAccessibilityService.R_VISUAL_EXPIRED -> "雷速图像：原 6 秒观察期限已到"
        SkipAccessibilityService.R_VISUAL_CHANGED -> "雷速图像：节点树变化，丢弃旧帧并在原预算内重查"
        SkipAccessibilityService.R_VISUAL_CANCELLED -> "雷速图像：服务或会话重置，已取消复查"
        SkipAccessibilityService.R_VISUAL_LEFT -> "雷速图像：真实前台已离开雷速，已取消复查"
        SkipAccessibilityService.R_VISUAL_MODE -> "雷速图像：模式设置改变，已取消复查"
        SkipAccessibilityService.R_SDM_NODE_REJECT -> "雷速 SDM 节点：系统未接受节点点击，不补坐标"
        SkipAccessibilityService.R_VISUAL_ARMED -> "雷速图像：确认真实前台进入，6 秒观察已启动"
        SkipAccessibilityService.R_VISUAL_PAUSED -> "雷速图像：临时系统界面，暂停且保留原预算"
        SkipAccessibilityService.R_VISUAL_USED -> "雷速图像：本次进入的点击机会已消费"
        SkipAccessibilityService.R_VISUAL_OFF -> "雷速图像：设置为关闭，保留节点流程"
        SkipAccessibilityService.R_VISUAL_EMPTY -> "雷速图像：搜索区纯白或透明，等待有效画面"
        SkipAccessibilityService.R_VISUAL_CAPTURE_LIMIT -> "雷速图像：常规截屏及可用的额外确认次数已用尽"
        SkipAccessibilityService.R_VISUAL_WINDOW_SOURCE -> "雷速图像：尝试当前应用窗口截图"
        SkipAccessibilityService.R_VISUAL_SOURCE_REJECT -> "雷速图像：窗口来源不可用/尺寸改变/被遮挡，回屏幕来源"
        SkipAccessibilityService.R_VISUAL_RESUMED -> "雷速图像：返回原前台，在原截止时间内恢复"
        SkipAccessibilityService.R_VISUAL_REJECTED_HINT -> "雷速图像：仅有已被节点规则拒绝的字样，继续图像检查"
        SkipAccessibilityService.R_VISUAL_OCCLUDED -> "雷速图像：可能点击区被更高层窗口遮挡，停止"
        SkipAccessibilityService.R_VISUAL_PENDING -> "雷速图像：已有物理截屏未回调，等待且不并发新请求"
        else -> "未记录"
    }

    private fun imageStageText(stage: Int): String = when (stage) {
        1 -> "文字、圆环与底部标识均匹配"
        2 -> "文字、白底长圆弧与底部标识均匹配"
        3 -> "文字、浅背景长圆弧与底部标识均匹配"
        -1 -> "图像尺寸或方向不符"
        -2 -> "雷速底部标识未匹配（可能仍是启动过渡画面）"
        -3 -> "跳过文字未匹配"
        -4 -> "文字已匹配，但圆形细边证据不足"
        -5 -> "出现多个目标，拒绝猜测"
        -6 -> "整个跳过搜索区接近纯白，没有有效按钮画面"
        -7 -> "整个跳过搜索区透明，没有有效按钮画面"
        else -> "尚无有效图像结果"
    }

    private fun renderLeisu() {
        val d = LeisuDiagnostics
        val head = StringBuilder()
        head.append(if (SkipAccessibilityService.isConnected) "服务状态：正在运行\n" else "服务状态：未运行（回系统无障碍重新开启）\n")
        if (d.launchId == 0) {
            head.append("最近一次雷速观察段：暂无\n尚未观察到雷速真实前台根节点。清空后打开雷速，再回到本页查看。")
        } else {
            val end = if (d.active) SystemClock.elapsedRealtime() else d.endedAt
            head.append("最近一次雷速观察段 #").append(d.launchId)
                .append(if (d.active) "（观察中）\n" else "（观察已结束）\n")
            head.append("由已确认的前台根节点分段，同一前台内切换窗口不另起一段；不等同于精确冷启动。\n")
            head.append("当前窗口 ").append(d.windowId).append(" · 观察时长 ")
                .append((end - d.startedAt).coerceAtLeast(0L)).append("ms\n")
            head.append("节点扫描 ").append(d.scans).append(" 帧 · 候选 ").append(d.candidates).append(" 次\n")
            head.append("节点点击 ").append(d.nodeClicks).append(" 次 · 手势点击 ").append(d.gestureClicks)
                .append(" 次（其中图像点击 ").append(d.imageClicks).append(" 次）\n")
            head.append("图像截屏请求 ").append(d.imageCaptures).append(" 次 · 图像命中 ").append(d.imageMatches).append(" 帧\n")
            head.append("图像流程：").append(if (d.visualStatus == 0) "本段尚未记录启动资格" else reasonText(d.visualStatus)).append('\n')
            if (d.visualEnteredAt > 0L) {
                head.append("本次进入来源：").append(d.visualFrom?.takeIf { it.isNotEmpty() } ?: "首次确认前台")
                    .append(" · 常规截图已用 ").append(minOf(d.visualCaptures, 8)).append("/8")
                if (d.visualCaptures > 8) head.append(" · 额外确认 ").append(d.visualCaptures - 8).append(" 次")
                head.append('\n')
            }
            if (d.targetId != null || d.targetText != null) {
                head.append("\n本段最近候选：").append(d.targetId ?: "（无 id）").append(" / ").append(d.targetText ?: "（无文本）").append('\n')
            }
            if (d.nearId != null || d.nearText != null || d.nearReject != 0) {
                val r = d.nearRect
                val w = d.nearWin
                val st = d.nearState
                head.append("\n本段最近被拒节点（真机树实况）\n文本：").append(d.nearText ?: "（无）")
                    .append("\nid：").append(d.nearId ?: "（无）").append("\n类名：").append(d.nearClass ?: "（无）").append('\n')
                head.append("位置：").append(r[0]).append(',').append(r[1]).append(',').append(r[2]).append(',').append(r[3]).append('\n')
                head.append("窗口：").append(w[0]).append(',').append(w[1]).append(',').append(w[2]).append(',').append(w[3]).append('\n')
                head.append("状态：").append(if (st and 1 != 0) "可见 " else "不可见 ")
                    .append(if (st and 2 != 0) "可用 " else "disabled ")
                    .append(if (st and 4 != 0) "可点 " else "自身不可点 ")
                    .append(if (st and 8 != 0) "可编辑(必被拒) " else "")
                    .append(if (st and 32 != 0) "文字在描述里 " else "").append('\n')
                head.append("拒绝原因：").append(reasonText(d.nearReject)).append('\n')
            } else if (d.scans > 0 && d.candidates == 0) {
                head.append("\n本段已扫描但未发现可识别的跳过节点；结合下方图像判定与分段记录查看原因。\n")
            }
        }
        if (d.previewFrame != 0) {
            val sameSegment = d.previewLaunchId == d.launchId
            head.append(if (sameSegment) "\n本段实际截屏" else "\n保留的上一次实际截屏（历史图像）")
                .append(" · 来源观察段 #").append(d.previewLaunchId).append('\n')
            if (!sameSegment) head.append("当前观察段尚无有效截屏。下图属于旧段，仅供排查，不代表当前画面，不用于点击。\n")
            head.append("第 ").append(d.previewFrame).append(" 帧 · 窗口 ").append(d.previewWindowId)
                .append(" · 距来源段开始 +").append((d.previewAt - d.previewStartedAt).coerceAtLeast(0L)).append("ms\n")
            head.append("原图 ").append(d.imageWidth).append('×').append(d.imageHeight)
                .append(" · 处理 ").append(d.imageMillis).append("ms\n")
            head.append("该图判定 ").append(d.imageStage).append("：").append(imageStageText(d.imageStage)).append('\n')
            head.append("实际截图来源：").append(if (d.imageSource == 2) "当前应用窗口" else "整个屏幕").append('\n')
            val e = d.textEvidence
            if (e[0] >= 0) {
                head.append(if (d.imageStage > 0) "命中文字区域（归一化）：" else "文字参考区域（归一化）：").append(e[0]).append(',').append(e[1])
                    .append(" · 亮度切分 ").append(e[2]).append('\n')
                head.append("缺失笔画 ").append(e[3]).append('/').append(e[9])
                    .append("（上限18%）· 背景误判 ").append(e[4]).append('/').append(e[10]).append("（上限12%）\n")
                head.append("区域亮度和 ").append(e[6]).append("～").append(e[7])
                    .append(" · 非不透明像素 ").append(e[8]).append('\n')
            }
        }
        val bitmap = d.preview
        leisuPreview.setImageBitmap(bitmap)
        leisuPreview.visibility = if (bitmap == null) View.GONE else View.VISIBLE
        if (bitmap != null) {
            head.append("下图：来源段 #").append(d.previewLaunchId).append(" 的实际截屏右上角 ").append(bitmap.width).append('×').append(bitmap.height)
                .append(" 像素裁片，仅在本机内存保留。")
        } else {
            head.append("\n尚无保留的实际截图预览。")
        }
        leisuSummary.text = head
        val lines = StringBuilder()
        var printed = 0
        var i = d.cursor
        for (k in d.codes.indices) {
            if (d.codes[i] != 0) {
                lines.append('+').append((d.times[i] - d.startedAt).coerceAtLeast(0L)).append("ms  [窗口 ")
                    .append(d.windows[i]).append("] ").append(reasonText(d.codes[i])).append('\n')
                printed++
            }
            i = (i + 1) % d.codes.size
        }
        leisuLog.text = if (printed == 0) "本段雷速记录：暂无。" else "本段雷速记录 $printed 条（最早 → 最新，+毫秒距本段开始）\n$lines"
    }

    private fun render() {
        renderLeisu()
        val connected = SkipAccessibilityService.isConnected
        val c = SkipAccessibilityService.diagCounters
        val head = StringBuilder()
        head.append("跨应用累计统计（含其他应用与历史观察段）\n")
        head.append(if (connected) "服务状态：正在运行\n" else "服务状态：未运行（回系统无障碍重新开启）\n")
        head.append("窗口会话 ${c[SkipAccessibilityService.C_SESSIONS]} 个 · 扫描 ${c[SkipAccessibilityService.C_SCANS]} 帧\n")
        head.append("命中候选 ${c[SkipAccessibilityService.C_CANDIDATES]} 次 · 已发出点击 ")
            .append(c[SkipAccessibilityService.C_NODE_CLICKS] + c[SkipAccessibilityService.C_GESTURE_CLICKS])
            .append(" 次（节点 ${c[SkipAccessibilityService.C_NODE_CLICKS]} / 手势 ${c[SkipAccessibilityService.C_GESTURE_CLICKS]}）\n")
        head.append("系统拒收手势 ${c[SkipAccessibilityService.C_GESTURE_REJECTED]} 次 · 刷新失败 ${c[SkipAccessibilityService.C_REFRESH_FAIL]} 次\n")
        head.append("白名单静默帧 ${c[SkipAccessibilityService.C_IGNORED]} 次\n")
        val visualMode = LeisuVisualFallback.preferences(this).getInt(LeisuVisualFallback.MODE, LeisuVisualFallback.DEFAULT_MODE)
        head.append("\n雷速图像兜底当前设置：").append(when (visualMode) {
            LeisuVisualFallback.OBSERVE -> "仅识别记录"
            LeisuVisualFallback.CLICK -> "识别后点击（实验）"
            else -> "关闭"
        }).append('\n')
        head.append("历史累计截屏 ${c[SkipAccessibilityService.C_VISUAL_CAPTURES]} 次 · 图像命中 ${c[SkipAccessibilityService.C_VISUAL_MATCHES]} 帧 · 图像点击 ${c[SkipAccessibilityService.C_VISUAL_CLICKS]} 次\n")
        head.append("历史最近图像处理 ${SkipAccessibilityService.diagVisualMillis}ms · 截屏错误码 ${SkipAccessibilityService.diagVisualError}\n")
        head.append("历史最近图像 ${SkipAccessibilityService.diagVisualWidth}×${SkipAccessibilityService.diagVisualHeight} · 判定：")
            .append(imageStageText(SkipAccessibilityService.diagVisualStage)).append('\n')
        val lastPkg = SkipAccessibilityService.diagLastScanPkg
        val lastClass = SkipAccessibilityService.diagLastScanClass
        if (lastPkg != null) {
            head.append("\n跨应用最近扫描：$lastPkg\n类名：$lastClass")
        } else {
            head.append("\n还没有扫描过任何应用窗口：说明系统没把事件派发给本服务，或服务未连接。")
        }
        val historicalId = SkipAccessibilityService.diagTargetId
        val historicalText = SkipAccessibilityService.diagTargetText
        if (historicalId != null || historicalText != null) {
            head.append("\n跨应用历史最近候选（不属于当前段结论）：")
                .append(historicalId ?: "-").append(" / ").append(historicalText ?: "-")
        }
        val historicalNear = SkipAccessibilityService.diagNearId
        val historicalNearText = SkipAccessibilityService.diagNearText
        if (historicalNear != null || historicalNearText != null) {
            val r = SkipAccessibilityService.diagNearRect
            head.append("\n跨应用历史最后被拒控件（可能来自其他启动）：\n")
                .append(historicalNear ?: "-").append(" / ").append(historicalNearText ?: "-")
                .append("\n位置：").append(r[0]).append(',').append(r[1]).append(',').append(r[2]).append(',').append(r[3])
                .append("\n原因：").append(reasonText(SkipAccessibilityService.diagNearReject))
        }
        head.append("\n\n注：统计与记录存在内存里，进程重新启动后会归零；服务是否重新连接由系统决定。")

        // 落盘记录可能同时包含当前和之前的进程，不能据此断定某次退出原因。
        val tail = DiagStore.readTail(14)
        if (tail.isNotEmpty()) {
            head.append("\n—— 最近落盘记录（可能包含本次运行，最新在上）——\n")
            for (line in tail) head.append(line).append('\n')
            head.append("\n这些记录可能来自不同进程，不能单凭它们确定退出原因。")
        }
        summary.text = head

        // 诊断环按写入顺序还原成"最早 → 最新"
        val slots = SkipAccessibilityService.DIAG_SLOTS
        val sb = StringBuilder()
        var previous = -1L
        var printed = 0
        var i = SkipAccessibilityService.diagCursor
        for (k in 0 until slots) {
            val code = SkipAccessibilityService.diagCode[i]
            if (code != 0) {
                val t = SkipAccessibilityService.diagTime[i]
                val delta = if (previous < 0 || t < previous) 0L else t - previous
                sb.append("+").append(delta).append("ms  ").append(reasonText(code))
                SkipAccessibilityService.diagPkg[i]?.let { sb.append("  [").append(it).append("]") }
                sb.append('\n')
                previous = t
                printed++
            }
            i = (i + 1) % slots
        }
        logView.text = if (printed == 0)
            "跨应用历史记录：暂无。清空后打开一个带开屏广告的 App，再回到这一页查看。"
        else
            "跨应用历史最近 $printed 条（+毫秒为距上一条的间隔，可能属于不同观察段）\n$sb"
    }
}
