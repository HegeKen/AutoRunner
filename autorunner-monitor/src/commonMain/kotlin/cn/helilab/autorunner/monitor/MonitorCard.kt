package cn.helilab.autorunner.monitor

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.hoverable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsHoveredAsState
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicText
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.TextUnit
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import cn.helilab.autorunner.ui.remote.MonitorSlotSummary
import cn.helilab.autorunner.ui.remote.RemoteMonitorSummary
import cn.helilab.autorunner.ui.remote.RemoteTone
import cn.helilab.autorunner.ui.remote.fetchRemoteMonitorSummary
import cn.helilab.autorunner.ui.remote.remoteMonitorStatusUrl
import kotlin.time.TimeSource
import kotlinx.coroutines.delay
import kotlinx.coroutines.isActive

/** 监控目标：对方设备状态页的主机与端口。 */
data class MonitorTarget(val host: String, val port: Int)

/**
 * 设备监控卡片：第一行状态、第二行脚本与轮次。
 *
 * 卡片本身不含任何窗口 / 平台代码，桌面 JVM 与 macOS 原生共用同一份 Compose 实现；
 * 窗口拖动、红绿灯动作由平台入口通过参数注入。
 *
 * @param dark 由平台入口决定深浅色（桌面用系统主题，macOS 原生读 `NSApp` 外观）。
 * @param dragModifier 平台提供的拖动修饰符；macOS 原生用 `movableByWindowBackground`，传空即可。
 */
@Composable
fun MonitorCard(
    target: MonitorTarget,
    isMac: Boolean,
    dark: Boolean,
    dragModifier: Modifier,
    onClose: () -> Unit,
    onMinimize: () -> Unit,
    onZoom: () -> Unit,
) {
    val palette = if (dark) DarkPalette else LightPalette

    var current by remember { mutableStateOf(target) }
    var hostInput by remember { mutableStateOf(target.host) }
    var portInput by remember { mutableStateOf(target.port.toString()) }
    var editing by remember { mutableStateOf(target.host.isBlank()) }

    var summary by remember { mutableStateOf<RemoteMonitorSummary?>(null) }
    var connected by remember { mutableStateOf(false) }
    var everConnected by remember { mutableStateOf(false) }
    var anchor by remember { mutableStateOf(TimeSource.Monotonic.markNow()) }

    val url = remember(current) { remoteMonitorStatusUrl(current.host, current.port) }

    LaunchedEffect(url) {
        connected = false
        everConnected = false
        summary = null
        if (url == null) return@LaunchedEffect
        while (isActive) {
            runCatching { fetchRemoteMonitorSummary("${url}api/status", 3_000) }
                .onSuccess {
                    summary = it
                    connected = true
                    everConnected = true
                    anchor = TimeSource.Monotonic.markNow()
                }
                .onFailure {
                    connected = false
                }
            delay(5_000)
        }
    }

    // 秒级重绘：已运行时长在两次请求之间由本地时钟推进。
    var clockTick by remember { mutableIntStateOf(0) }
    LaunchedEffect(Unit) {
        while (isActive) {
            delay(1_000)
            clockTick++
        }
    }
    clockTick

    val elapsedMs = summary?.let { base ->
        if (base.running) base.elapsedMs + anchor.elapsedNow().inWholeMilliseconds else base.elapsedMs
    } ?: 0L

    val stateLabel: String
    val dotColor: Color
    val slots: List<MonitorSlotSummary>
    when {
        editing -> {
            stateLabel = "设置监控目标"
            dotColor = palette.accent
            slots = emptyList()
        }

        url == null -> {
            stateLabel = "未设置目标"
            dotColor = palette.secondary
            slots = emptyList()
        }

        connected && summary != null -> {
            stateLabel = summary!!.stateLabel
            dotColor = toneColor(summary!!.tone, palette)
            slots = summary!!.slots
        }

        everConnected -> {
            stateLabel = "连接中断"
            dotColor = palette.failed
            slots = emptyList()
        }

        else -> {
            stateLabel = "连接中"
            dotColor = palette.secondary
            slots = emptyList()
        }
    }

    Box(
        modifier = Modifier
            .fillMaxSize()
            .clip(RoundedCornerShape(16.dp))
            .background(palette.card)
            .border(1.dp, palette.border, RoundedCornerShape(16.dp)),
    ) {
        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(horizontal = 14.dp, vertical = 12.dp),
        ) {
            // 顶栏：红绿灯 + 时长 + 设置，拖拽整行移动窗口。
            Row(
                modifier = Modifier.fillMaxWidth().then(dragModifier),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(6.dp),
            ) {
                if (isMac) {
                    MacTrafficLights(
                        onClose = onClose,
                        onMinimize = onMinimize,
                        onZoom = onZoom,
                    )
                }
                Spacer(Modifier.weight(1f))
                if (connected && summary != null) {
                    TinyText(
                        text = formatElapsed(elapsedMs),
                        color = palette.secondary,
                        size = 11.sp,
                    )
                }
                TinyText(
                    text = if (editing) "取消" else "设置",
                    color = palette.secondary,
                    size = 10.sp,
                    modifier = Modifier
                        .clip(RoundedCornerShape(6.dp))
                        .clickable {
                            if (editing) {
                                hostInput = current.host
                                portInput = current.port.toString()
                            }
                            editing = !editing
                        }
                        .padding(horizontal = 4.dp, vertical = 2.dp),
                )
                if (!isMac) {
                    TinyText(
                        text = "✕",
                        color = palette.secondary,
                        size = 12.sp,
                        modifier = Modifier
                            .clip(RoundedCornerShape(6.dp))
                            .clickable(onClick = onClose)
                            .padding(horizontal = 4.dp, vertical = 2.dp),
                    )
                }
            }

            if (editing) {
                Spacer(Modifier.height(6.dp))
                SettingsPanel(
                    palette = palette,
                    host = hostInput,
                    port = portInput,
                    onHostChange = { hostInput = it },
                    onPortChange = { value -> portInput = value.filter(Char::isDigit).take(5) },
                    onConnect = {
                        val port = portInput.toIntOrNull()
                        val host = hostInput.trim()
                        if (host.isNotEmpty() && port != null) {
                            MonitorPrefs.save(host, port)
                            current = MonitorTarget(host, port)
                            editing = false
                        }
                    },
                )
            } else {
                Spacer(Modifier.height(6.dp))

                // 状态行：单独一行，● + 运行中，从顶栏移下来让顶栏更干净。
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                ) {
                    Dot(dotColor)
                    TinyText(
                        text = stateLabel,
                        color = dotColor,
                        size = 13.sp,
                        weight = FontWeight.SemiBold,
                    )
                }

                Spacer(Modifier.height(8.dp))

                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    for ((i, slot) in slots.withIndex()) {
                        SlotRow(
                            slot = slot,
                            palette = palette,
                            tone = summary?.tone,
                        )
                    }
                    if (slots.isEmpty()) {
                        TinyText(
                            text = when {
                                everConnected -> "点按「设置」修改目标"
                                else -> "正在连接 ${current.host}:${current.port}"
                            },
                            color = palette.secondary,
                            size = 11.sp,
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun SettingsPanel(
    palette: MonitorPalette,
    host: String,
    port: String,
    onHostChange: (String) -> Unit,
    onPortChange: (String) -> Unit,
    onConnect: () -> Unit,
) {
    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            InputField(
                value = host,
                onValueChange = onHostChange,
                placeholder = "IP / 主机名",
                palette = palette,
                modifier = Modifier.weight(1f),
            )
            InputField(
                value = port,
                onValueChange = onPortChange,
                placeholder = "端口",
                palette = palette,
                modifier = Modifier.width(68.dp),
            )
        }
        Box(
            modifier = Modifier
                .clip(RoundedCornerShape(8.dp))
                .background(palette.accent)
                .clickable(onClick = onConnect)
                .padding(horizontal = 12.dp, vertical = 6.dp),
        ) {
            TinyText(text = "连接", color = Color.White, size = 12.sp, weight = FontWeight.Medium)
        }
    }
}

@Composable
private fun InputField(
    value: String,
    onValueChange: (String) -> Unit,
    placeholder: String,
    palette: MonitorPalette,
    modifier: Modifier = Modifier,
) {
    Box(
        modifier = modifier
            .clip(RoundedCornerShape(8.dp))
            .background(palette.field)
            .padding(horizontal = 8.dp, vertical = 6.dp),
    ) {
        if (value.isEmpty()) {
            TinyText(text = placeholder, color = palette.secondary, size = 11.sp)
        }
        BasicTextField(
            value = value,
            onValueChange = onValueChange,
            singleLine = true,
            textStyle = TextStyle(color = palette.primary, fontSize = 11.sp),
            cursorBrush = SolidColor(palette.accent),
            modifier = Modifier.fillMaxWidth(),
        )
    }
}

@Composable
private fun MacTrafficLights(
    onClose: () -> Unit,
    onMinimize: () -> Unit,
    onZoom: () -> Unit,
) {
    // 与 macOS 原生行为一致：鼠标移入整组按钮时才显示各自符号。
    // 用 hoverable 而不是 onPointerEvent，保证在 JVM 与 macOS 原生都能编译。
    val interaction = remember { MutableInteractionSource() }
    val hovered by interaction.collectIsHoveredAsState()
    Row(
        modifier = Modifier.hoverable(interaction),
        horizontalArrangement = Arrangement.spacedBy(6.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        TrafficLight(Color(0xFFFF5F57), if (hovered) "✕" else null, onClose)
        TrafficLight(Color(0xFFFEBC2E), if (hovered) "−" else null, onMinimize)
        TrafficLight(Color(0xFF28C840), if (hovered) "＋" else null, onZoom)
    }
}

@Composable
private fun TrafficLight(color: Color, symbol: String?, onClick: () -> Unit) {
    Box(
        modifier = Modifier
            .size(11.dp)
            .clip(CircleShape)
            .background(color)
            .clickable(onClick = onClick),
        contentAlignment = Alignment.Center,
    ) {
        if (symbol != null) {
            BasicText(
                text = symbol,
                style = TextStyle(
                    color = Color(0x8A000000),
                    fontSize = 7.sp,
                    fontWeight = FontWeight.Bold,
                ),
            )
        }
    }
}

@Composable
private fun Dot(color: Color) {
    Box(
        modifier = Modifier
            .size(8.dp)
            .clip(CircleShape)
            .background(color),
    )
}

/**
 * 一段脚本的独立行：名字 + 轮次 + 进度条。
 *
 * 组合运行有 A / B 槽位时 roleLabel 会显示；单脚本执行时为空，行高自然更紧凑。
 */
@Composable
private fun SlotRow(
    slot: MonitorSlotSummary,
    palette: MonitorPalette,
    tone: RemoteTone?,
) {
    val name = slot.scriptName.ifBlank { "脚本" }
    val nameColor = palette.primary
    val progressColor = when (tone) {
        RemoteTone.ACTIVE, RemoteTone.SUCCESS -> Color(0xFF34C759)
        RemoteTone.PAUSED -> Color(0xFFFF9F0A)
        RemoteTone.FAILED -> palette.failed
        else -> palette.accent
    }

    Column(
        modifier = Modifier.fillMaxWidth(),
        verticalArrangement = Arrangement.spacedBy(3.dp),
    ) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(6.dp),
        ) {
            if (slot.roleLabel.isNotBlank()) {
                TinyText(
                    text = slot.roleLabel,
                    color = palette.secondary,
                    size = 10.sp,
                    weight = FontWeight.SemiBold,
                )
            }
            TinyText(
                text = name,
                color = nameColor,
                size = 11.sp,
                weight = FontWeight.Medium,
                maxLines = 1,
                modifier = Modifier.weight(1f),
            )
            if (slot.loopText.isNotBlank()) {
                TinyText(
                    text = slot.loopText,
                    color = palette.secondary,
                    size = 10.sp,
                )
            }
        }
        slot.progress?.coerceIn(0f, 1f)?.let { p ->
            ProgressBar(
                progress = p,
                color = progressColor,
                trackColor = palette.border,
                modifier = Modifier.fillMaxWidth().height(3.dp),
            )
        }
    }
}

/** 极简圆角进度条：track 浅，fill 按状态色。 */
@Composable
private fun ProgressBar(
    progress: Float,
    color: Color,
    trackColor: Color,
    modifier: Modifier = Modifier,
) {
    Box(
        modifier = modifier
            .clip(RoundedCornerShape(2.dp))
            .background(trackColor),
    ) {
        Box(
            modifier = Modifier
                .fillMaxWidth(progress)
                .height(3.dp)
                .clip(RoundedCornerShape(2.dp))
                .background(color),
        )
    }
}

@Composable
private fun TinyText(
    text: String,
    color: Color,
    size: TextUnit,
    weight: FontWeight = FontWeight.Normal,
    maxLines: Int = 1,
    modifier: Modifier = Modifier,
) {
    BasicText(
        text = text,
        style = TextStyle(color = color, fontSize = size, fontWeight = weight),
        maxLines = maxLines,
        overflow = TextOverflow.Ellipsis,
        modifier = modifier,
    )
}

private data class MonitorPalette(
    val card: Color,
    val primary: Color,
    val secondary: Color,
    val field: Color,
    val border: Color,
    val accent: Color,
    val failed: Color,
)

private val LightPalette = MonitorPalette(
    card = Color(0xFFFDFDFD),
    primary = Color(0xFF1B1B1F),
    secondary = Color(0xFF8A8A91),
    field = Color(0xFFF1F1F4),
    border = Color(0x14000000),
    accent = Color(0xFF2655FF),
    failed = Color(0xFFFF3B30),
)

private val DarkPalette = MonitorPalette(
    card = Color(0xFF1C1C1E),
    primary = Color(0xFFF5F5F7),
    secondary = Color(0xFF9A9AA2),
    field = Color(0xFF2C2C2E),
    border = Color(0x22FFFFFF),
    accent = Color(0xFF5B7CFF),
    failed = Color(0xFFFF453A),
)

private fun toneColor(tone: RemoteTone, palette: MonitorPalette): Color = when (tone) {
    RemoteTone.ACTIVE, RemoteTone.SUCCESS -> Color(0xFF34C759)
    RemoteTone.PAUSED -> Color(0xFFFF9F0A)
    RemoteTone.FAILED -> palette.failed
    RemoteTone.STOPPED, RemoteTone.NEUTRAL -> palette.secondary
}

private fun formatElapsed(millis: Long): String {
    val totalSeconds = millis.coerceAtLeast(0) / 1_000
    val hours = totalSeconds / 3_600
    val minutes = (totalSeconds % 3_600) / 60
    val seconds = totalSeconds % 60
    fun pad(value: Long): String = value.toString().padStart(2, '0')
    return if (hours > 0) "$hours:${pad(minutes)}:${pad(seconds)}" else "${pad(minutes)}:${pad(seconds)}"
}

/** 命令行覆盖：`--host=192.168.1.5 --port=8720`。 */
data class MonitorArgs(val host: String?, val port: Int?) {
    companion object {
        fun parse(args: Array<String>): MonitorArgs {
            val host = args.firstOrNull { it.startsWith("--host=") }
                ?.substringAfter("--host=")
                ?.takeIf { it.isNotBlank() }
            val port = args.firstOrNull { it.startsWith("--port=") }
                ?.substringAfter("--port=")
                ?.toIntOrNull()
            return MonitorArgs(host = host, port = port)
        }
    }
}
