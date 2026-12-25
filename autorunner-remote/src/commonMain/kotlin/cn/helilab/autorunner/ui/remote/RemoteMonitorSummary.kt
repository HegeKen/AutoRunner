package cn.helilab.autorunner.ui.remote

/**
 * 一段脚本的极简进度，给监控卡片里每一行独立渲染用。
 *
 * 组合运行有多段（A/B 槽位），单脚本执行永远只有一段。
 */
data class MonitorSlotSummary(
    /** 角色标签（「A」「B」或单脚本时为空）。 */
    val roleLabel: String,
    /** 脚本名。 */
    val scriptName: String,
    /** 轮次文案，如「15/50」或「7/∞」。 */
    val loopText: String,
    /** 当前这段的进度 0..1；拿不到时为 null，卡片会隐藏进度条。 */
    val progress: Float?,
)

/**
 * 设备监控的极简摘要，供 Android 桌面小部件与 Mac / Windows 小软件复用。
 *
 * 与完整的 [RemoteStatusSnapshot] 不同，这里只保留「一眼看懂」的字段：
 * 当前状态、各段脚本的名字 / 轮次 / 进度与总时长。时长在两次请求之间由
 * 本地时钟推进，调用方只需按秒刷新 [elapsedMs] 即可，无需重新请求对方设备。
 */
data class RemoteMonitorSummary(
    /** 服务端给出的本地化状态文案（如「运行中」「已暂停」）。 */
    val stateLabel: String,
    /** 状态语气，仅用于配色。 */
    val tone: RemoteTone,
    /** 正在运行（或刚完成）的脚本名；组合运行时为两段脚本名。 */
    val scriptName: String,
    /** 轮次文案；空闲时为空串。 */
    val loopText: String,
    /** 已运行毫秒数，调用方可在此基础上叠加本地增量。 */
    val elapsedMs: Long,
    /** 与 [elapsedMs] 对应的 `mm:ss` / `h:mm:ss` 文案。 */
    val elapsedText: String,
    /** 是否处于运行中（决定本地计时是否继续推进）。 */
    val running: Boolean,
    /** 每段脚本的独立摘要，用于卡片里逐行渲染；至少 1 段。 */
    val slots: List<MonitorSlotSummary>,
)

/**
 * 把一次状态快照压缩成极简摘要。
 *
 * 组合运行优先于单脚本执行：组合的 elapsed / state 才是用户在小卡片上
 * 最关心的总进度。旧服务端缺少 `combo` 字段时自然回退到单脚本。
 */
fun RemoteStatusSnapshot.toMonitorSummary(): RemoteMonitorSummary {
    val comboState = combo
    if (comboState != null && comboState.state.isNotBlank()) {
        val slots = comboState.slots.map { slot ->
            val role = slot.roleLabel.ifBlank { slot.role.ifBlank { "" } }
            val total = slot.totalLoops?.toString() ?: "∞"
            MonitorSlotSummary(
                roleLabel = role,
                scriptName = slot.scriptName.trim(),
                loopText = "$role ${slot.completedLoops}/$total".trim(),
                progress = slot.cycleFraction?.toFloat()
                    ?: loopFraction(slot.completedLoops, slot.totalLoops),
            )
        }
        return RemoteMonitorSummary(
            stateLabel = comboState.stateLabel.ifBlank { stateText(comboState.state) },
            tone = executionTone(comboState.state),
            scriptName = slots.map { it.scriptName }.filter { it.isNotEmpty() }.distinct()
                .joinToString(" / ").ifBlank { "组合运行" },
            loopText = slots.joinToString(" · ") { it.loopText },
            elapsedMs = comboState.elapsedMs,
            elapsedText = formatClock(comboState.elapsedMs),
            running = comboState.state == "RUNNING",
            slots = slots.ifEmpty {
                listOf(MonitorSlotSummary("", "组合运行", "", null))
            },
        )
    }

    val exec = execution
    val active = exec.state.isNotBlank() && exec.state != "IDLE"
    val total = exec.totalLoops?.toString() ?: "∞"
    val loopText = if (active) "${exec.completedLoops}/$total" else ""
    val slots = listOf(
        MonitorSlotSummary(
            roleLabel = "",
            scriptName = exec.scriptName,
            loopText = loopText,
            progress = exec.loopFraction?.toFloat()
                ?: loopFraction(exec.completedLoops, exec.totalLoops),
        ),
    )
    return RemoteMonitorSummary(
        stateLabel = exec.stateLabel.ifBlank { stateText(exec.state) },
        tone = executionTone(exec.state),
        scriptName = exec.scriptName,
        loopText = loopText,
        elapsedMs = exec.elapsedMs,
        elapsedText = formatClock(exec.elapsedMs),
        running = exec.state == "RUNNING",
        slots = slots,
    )
}

/**
 * 由已完成与总轮次算一个粗略进度 0..1；total 为 null / 0 / infinite 时返回 null。
 * 旧服务端没给 loopFraction / cycleFraction 时用作退化方案。
 */
private fun loopFraction(completed: Int, total: Int?): Float? {
    val t = total ?: return null
    if (t <= 0) return null
    return (completed.toFloat() / t).coerceIn(0f, 1f)
}

/**
 * 把用户输入的地址整理成带尾斜杠的状态页根地址；无效输入返回 `null`。
 *
 * 桌面小软件与 Android 小部件共用同一套解析规则（允许直接粘贴
 * `192.168.1.5:8720` 或 `http://192.168.1.5:8720/`）。
 */
fun remoteMonitorStatusUrl(host: String, port: Int): String? =
    buildRemoteStatusUrl(host, port.toString())

/**
 * 拉取一次极简摘要；异常（连接失败 / 超时 / 非 2xx）直接抛给调用方处理。
 *
 * @param readTimeoutMs 读超时；小部件与桌面小软件的轮询周期较长，默认 4 秒足够。
 */
suspend fun fetchRemoteMonitorSummary(
    url: String,
    readTimeoutMs: Int = 4_000,
): RemoteMonitorSummary = fetchRemoteStatus(url, readTimeoutMs).toMonitorSummary()

/** 状态文案兜底：旧服务端可能只给 `state` 而不给 `stateLabel`。 */
private fun stateText(state: String): String = when (state) {
    "RUNNING" -> "运行中"
    "PAUSED" -> "已暂停"
    "COMPLETED" -> "已完成"
    "STOPPED" -> "已停止"
    "IDLE", "" -> "空闲"
    else -> state
}
