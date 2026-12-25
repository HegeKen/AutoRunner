package cn.helilab.autorunner.overlay

import android.content.Context
import android.os.SystemClock
import android.widget.Toast
import cn.helilab.autorunner.core.model.ExecutionProgress
import cn.helilab.autorunner.core.model.ExecutionReport
import cn.helilab.autorunner.core.model.ExecutionState
import cn.helilab.autorunner.ui.viewmodel.ExecutionViewModel
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.launch

/**
 * 运行期间的轻量提醒：开始 / 暂停 / 继续、循环进度和结束结果用短时 Toast 提示。
 *
 * 为避免 Toast 堆积阻塞，采取两条措施：
 *
 * 1. **新提示出现前取消上一条**：任何时刻最多存在一条 Toast，系统不会逐条
 *    排队阻塞；每次用新实例渲染（HyperOS 上复用实例无法即时刷新文字）；
 * 2. **循环进度限频**：两次循环提示至少间隔 [MIN_LOOP_INTERVAL_MS]；状态变化
 *    （暂停、继续）和结束报告不受限频影响，保证重要提示不丢。
 *
 * 此外，脚本卡片上打开「调试」开关的脚本（见 [isScriptDebugEnabled]）在运行时
 * 会逐步 Toast 提示当前步骤序号与内容，便于在编辑 / 创建脚本时精准定位；
 * 调试提示不受 `executionReminder` 总开关约束，也不参与循环限频。
 */
class ExecutionToastNotifier(
    private val context: Context,
    private val isReminderEnabled: () -> Boolean,
    private val isScriptDebugEnabled: (String?) -> Boolean = { false },
) {

    private var toast: Toast? = null

    private var lastState: ExecutionState? = null

    private var lastCompletedLoops = 0

    private var lastLoopToastAt = 0L

    private var latestProgress: ExecutionProgress? = null

    private var lastReport: ExecutionReport? = null

    /**
     * 上一条调试提示的指纹（脚本 + 循环 + 步骤序号 + 文案）；变化时才发新
     * 提示，避免 StateFlow 合并出的同一快照重复刷 Toast。
     */
    private var lastDebugKey: String? = null

    /**
     * 为 `true` 表示发生了一次启动状态切换，但其 Toast 因首个进度快照（携带
     * 脚本名）尚未到达而被推迟。
     */
    private var pendingStartToast = false

    fun bind(scope: CoroutineScope, viewModel: ExecutionViewModel) {
        scope.launch { viewModel.state.collect(::onStateChanged) }
        scope.launch { viewModel.progress.collect(::onProgress) }
        scope.launch {
            viewModel.lastReport.collect { report ->
                if (report != null && report !== lastReport) {
                    lastReport = report
                    show(report.summary)
                }
            }
        }
    }

    private fun onStateChanged(state: ExecutionState) {
        val previous = lastState
        lastState = state
        // 首次收集只建立基线，不提示；状态未变也不提示。
        if (previous == null || previous == state) return
        when (state) {
            ExecutionState.RUNNING -> {
                if (previous == ExecutionState.PAUSED) {
                    pendingStartToast = false
                    show("已继续执行")
                } else {
                    val name = latestProgress?.scriptName?.takeIf { it.isNotBlank() }
                    if (name != null) {
                        pendingStartToast = false
                        show("开始执行「$name」")
                    } else {
                        // 脚本名随首个进度快照才到：先挂起，由 onProgress 补发。
                        pendingStartToast = true
                    }
                }
            }
            ExecutionState.PAUSED -> show("已暂停执行")
            // STOPPED / COMPLETED 的提示由结束报告承载，信息更完整。
            else -> Unit
        }
    }

    private fun onProgress(progress: ExecutionProgress) {
        latestProgress = progress

        if (pendingStartToast && progress.state == ExecutionState.RUNNING) {
            val name = progress.scriptName.takeIf { it.isNotBlank() }
            if (name != null) {
                pendingStartToast = false
                show("开始执行「$name」")
            }
        }

        // 放在「开始执行」提示之后：同一帧里调试步骤提示应当胜出。
        notifyDebugStep(progress)

        val completed = progress.completedLoops

        // 新的一次运行（循环计数归零）：重置跟踪，不提示。
        if (completed < lastCompletedLoops) {
            lastCompletedLoops = completed
            lastLoopToastAt = 0L
            return
        }
        if (completed == lastCompletedLoops || completed == 0) {
            lastCompletedLoops = completed
            return
        }
        lastCompletedLoops = completed

        val now = SystemClock.uptimeMillis()
        if (now - lastLoopToastAt < MIN_LOOP_INTERVAL_MS) return
        lastLoopToastAt = now

        val text = when {
            progress.isInfinite || progress.totalLoops <= 0 -> "已完成 $completed 轮"
            else -> "循环 $completed/${progress.totalLoops} 完成"
        }
        show(text)
    }

    /**
     * 「调试」逐步提示：脚本处于调试模式且动作边界发生变化（新脚本 / 新循环 /
     * 新步骤 / 新的失败原因）时，Toast 显示当前步骤序号与内容。
     */
    private fun notifyDebugStep(progress: ExecutionProgress) {
        if (progress.state != ExecutionState.RUNNING) return
        if (progress.currentActionIndex < 0) return
        if (!isScriptDebugEnabled(progress.scriptId)) return

        val key = listOf(
            progress.scriptId.orEmpty(),
            progress.completedLoops.toString(),
            progress.currentActionIndex.toString(),
            progress.currentActionLabel,
            progress.message.orEmpty(),
        ).joinToString("|")
        if (key == lastDebugKey) return
        lastDebugKey = key

        val position = if (progress.totalActions > 0) {
            "${progress.currentActionIndex + 1}/${progress.totalActions}"
        } else {
            "${progress.currentActionIndex + 1}"
        }
        val text = buildString {
            append("步骤 ")
            append(position)
            if (progress.currentActionLabel.isNotBlank()) {
                append("：")
                append(progress.currentActionLabel)
            }
            progress.message?.takeIf { it.isNotBlank() }?.let {
                append("（")
                append(it)
                append("）")
            }
        }
        show(text, force = true)
    }

    /**
     * 显示 [text]；先取消上一条 Toast，确保消息不会排队堆积。每次都会创建
     * 全新的 [Toast] 实例：在部分 ROM（实测 HyperOS）上，复用同一实例调用
     * `setText` —— 即便先 `cancel()` —— 也不会刷新可见的提示窗口，而新实例
     * 能立即渲染。
     *
     * @param force `true` 时忽略 `executionReminder` 总开关（调试提示专用）。
     */
    private fun show(text: String, force: Boolean = false) {
        if (!force && !isReminderEnabled()) return
        toast?.cancel()
        toast = Toast.makeText(context, text, Toast.LENGTH_SHORT).also { it.show() }
    }

    private companion object {
        /** 两次循环进度提示的最小间隔。 */
        const val MIN_LOOP_INTERVAL_MS = 5_000L
    }
}
