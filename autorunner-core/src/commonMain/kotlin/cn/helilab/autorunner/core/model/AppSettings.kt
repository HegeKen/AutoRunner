package cn.helilab.autorunner.core.model

import kotlinx.serialization.SerialName
import kotlinx.serialization.Serializable

/**
 * 模拟输入的实现方式。
 *
 * [ACCESSIBILITY] 用无障碍 `dispatchGesture`（默认，兼容性最好）；
 * [ROOT] 把动作写进 Magisk/KSU 模块提供的命令文件，由 root 调 `input` 注入。
 */
@Serializable
enum class InputMode(val displayName: String) {
    ACCESSIBILITY("无障碍服务"),
    ROOT("Root 注入"),
    ;

    companion object {
        val Default: InputMode = ACCESSIBILITY
    }
}

/**
 * 传给 MIUIX `ThemeController`（`ColorSchemeMode`）的外观模式。
 *
 * AutoRunner 只提供一套固定配色（品牌主色 `#2655FF`），分浅色与深色两种
 * 变体；此前的 Monet 动态取色模式和用户自选种子色已被有意移除。
 */
enum class ThemeMode(val displayName: String) {
    @SerialName("system") SYSTEM("跟随系统"),
    @SerialName("light") LIGHT("浅色"),
    @SerialName("dark") DARK("深色"),
    ;

    companion object {
        val Default: ThemeMode = SYSTEM
    }
}

/** 手柄映射列表中显示的按键命名预设（仅影响外观）。 */
@Serializable
enum class GamepadMode(val displayName: String, val hidName: String) {
    @SerialName("xbox") XBOX("Xbox 手柄", "AutoRunner Gamepad"),
    @SerialName("dualsense") DUALSENSE("PS 手柄", "AutoRunner DualSense"),
    @SerialName("switch_pro") SWITCH_PRO("Switch 手柄", "AutoRunner Pro Controller"),
    ;

    companion object {
        val Default: GamepadMode = XBOX
    }
}

/** 录制时使用的手势分类器微调参数。 */
@Serializable
data class RecordingConfig(
    /** 位移小于该像素数视为原地按压。 */
    @SerialName("tapSlopPx") val tapSlopPx: Float = 24f,
    /** 按压超过该时长即成为 `longPress` 动作。 */
    @SerialName("longPressThresholdMs") val longPressThresholdMs: Long = 500L,
    /** 按压短于该时长视为误触而丢弃。 */
    @SerialName("minTapDurationMs") val minTapDurationMs: Long = 20L,
    /** 采样点间距小于该距离时在构建滑动路径中被合并。 */
    @SerialName("minSampleDistancePx") val minSampleDistancePx: Float = 8f,
    /** 记录为 `multiTouch` 动作，而不是丢弃多指手势。 */
    @SerialName("captureMultiTouch") val captureMultiTouch: Boolean = true,
    /** 以归一化（`0.0..1.0`）坐标保存流程。 */
    @SerialName("normaliseCoordinates") val normaliseCoordinates: Boolean = false,
    /** 已录制动作数上限，超长录制时保护内存。 */
    @SerialName("maxSteps") val maxSteps: Int = 5_000,
    /** 每个已录制动作之后写入的默认延时。 */
    @SerialName("defaultDelayMs") val defaultDelayMs: Long = 300L,
) {
    companion object {
        val Default = RecordingConfig()
    }
}

/**
 * 用户可配置的全部内容；经
 * [cn.helilab.autorunner.core.storage.KeyValueStore] 持久化。
 */
@Serializable
data class AppSettings(
    @SerialName("themeMode") val themeMode: ThemeMode = ThemeMode.Default,
    /** 应用到新录制脚本的执行默认值。 */
    @SerialName("defaultExecution") val defaultExecution: ExecutionConfig = ExecutionConfig(),
    @SerialName("failureStrategy") val failureStrategy: FailureStrategy = FailureStrategy.ABORT_SCRIPT,
    @SerialName("recording") val recording: RecordingConfig = RecordingConfig.Default,
    /** 应用启动时显示悬浮控制球。 */
    @SerialName("showFloatingBallOnStart") val showFloatingBallOnStart: Boolean = true,
    /** 脚本运行期间保持屏幕常亮。 */
    @SerialName("keepScreenOnWhileRunning") val keepScreenOnWhileRunning: Boolean = true,
    /** 把执行进度发布到 `autorunner_execution` 通知。 */
    @SerialName("executionNotification") val executionNotification: Boolean = true,
    /**
     * 脚本运行期间显示简短的 toast 提示（开始 / 暂停 / 恢复、
     * 节流后的循环进度以及最终报告）。
     */
    @SerialName("executionReminder") val executionReminder: Boolean = true,
    /**
     * 开启内置的只读网页状态页。
     *
     * 开启后会在本机监听一个局域网端口，同一网络内的其他设备可以用浏览器
     * 查看运行状态、脚本库与运行环境；服务不提供任何控制接口。
     */
    @SerialName("webStatusEnabled") val webStatusEnabled: Boolean = false,
    /**
     * 上一次在 App 内查看的另一台设备的地址（IP / 主机名）与端口。
     *
     * 设备监控页用它预填输入框，避免每次重新输入；监控本身是纯客户端行为，
     * 不依赖本机的网页状态页开关。
     */
    @SerialName("remoteMonitorHost") val remoteMonitorHost: String = "",
    @SerialName("remoteMonitorPort") val remoteMonitorPort: Int = 8720,
    /**
     * 在系统桌面固定一张设备监控小部件。
     *
     * 开启后由 AppWidget 定时拉取 [remoteMonitorHost] / [remoteMonitorPort]
     * 的状态，以极简卡片展示状态、轮次与时长；关闭时卡片停止刷新。
     */
    @SerialName("remoteMonitorWidgetEnabled") val remoteMonitorWidgetEnabled: Boolean = false,
    /** 在动作边界震动（录制期间的调试辅助）。 */
    @SerialName("hapticFeedback") val hapticFeedback: Boolean = true,
    /** 运行开始后立即把悬浮面板收起为小球。 */
    @SerialName("autoCollapsePanel") val autoCollapsePanel: Boolean = true,
    /**
     * 黑屏挂机期间在黑屏层上显示新到的手机通知。
     *
     * 需要「通知使用权」（[AppSettings] 之外的系统授权，由 Root 模块或设置页授予）；
     * 默认关闭，避免验证码等敏感内容在用户没有预期时出现在屏幕上。
     */
    @SerialName("idleNotificationDisplay") val idleNotificationDisplay: Boolean = false,
    /**
     * 黑屏挂机期间显示焦点通知（小米超级岛）的进行中状态。
     *
     * 与 [idleNotificationDisplay] 的 8 秒卡片不同，焦点通知代表仍在进行的服务
     * （外卖、打车、计时……），只要系统里这条通知还在，岛状态行就持续显示。
     * 同样依赖「通知使用权」；默认开启，可在设置里关闭。
     */
    @SerialName("idleFocusDisplay") val idleFocusDisplay: Boolean = true,
    /**
     * 黑屏挂机期间的弹窗守护：检测到下层应用的确认框 / 异常弹窗时，
     * 自动退出黑屏挂机并暂停脚本，避免注入的触摸继续盲点「确认购买」之类的按钮。
     */
    @SerialName("hangDialogGuard") val hangDialogGuard: Boolean = true,
    /** 手柄模拟总开关（可选功能）。 */
    @SerialName("gamepadEnabled") val gamepadEnabled: Boolean = false,
    /** 按键映射列表使用的命名预设（同时是新脚本的默认值）。 */
    @SerialName("gamepadMode") val gamepadMode: GamepadMode = GamepadMode.Default,
    /** 每个手柄按键在屏幕上的位置以及虚拟摇杆中心，按模式区分。 */
    @SerialName("gamepadMappingsByMode") val gamepadMappingsByMode: Map<GamepadMode, GamepadMappings> = emptyMap(),
    /**
     * 平板键盘映射总开关（仅平板设备展示入口）。
     *
     * 开启后，连接物理键盘时按下手柄按键所绑定的键，会在该按键
     * 标定的屏幕位置上注入一次点击；键位保存在各按键的
     * [GamepadButtonMapping.keyCode] 中，由无障碍服务拦截键盘事件。
     */
    @SerialName("gamepadKeyboardEnabled") val gamepadKeyboardEnabled: Boolean = false,
    /**
     * WASD 控制左摇杆开关（独立开关，仅依赖 [gamepadEnabled]）。
     *
     * 开启后，W/A/S/D 键不再查找逐键标定，而是合成为一个指向
     * 虚拟左摇杆（[GamepadMappings.stickCenterX/Y] + [GamepadMappings.stickRadius]）
     * 边缘的方向向量并按住注入手势：单键=上下左右，相邻两键=对角，
     * 松开所有键后摇杆回中。
     */
    @SerialName("gamepadKeyboardStickEnabled") val gamepadKeyboardStickEnabled: Boolean = false,
    /**
     * 鼠标 / 触控板控制右摇杆开关（需 Android 14+，仅依赖 [gamepadEnabled]）。
     *
     * 开启后，无障碍服务通过 `AccessibilityServiceInfo.motionEventSources`
     * 接管鼠标与触控板事件：指针位移按增益换算为指向
     * [GamepadMappings.rightStickCenterX/Y] + [GamepadMappings.stickRadius]
     * 边缘的推杆向量，指针停移后摇杆自动回中抬起。注意被接管的来源事件
     * 不会再分发给其他应用——本功能的语义就是「把鼠标当成右摇杆」。
     */
    @SerialName("gamepadMouseStickEnabled") val gamepadMouseStickEnabled: Boolean = false,
    /**
     * 校准按模式拆分之前写入的旧版单手柄校准。
     *
     * 之所以保留为可空字段，只是为了让旧设置能无损解码；[sanitized] 会把它
     * 折叠进 [gamepadMappingsByMode] 中 [gamepadMode] 对应的条目并清空它
     * （由于 `explicitNulls = false`，它永远不会被写回）。
     */
    @SerialName("gamepadMappings") val legacyGamepadMappings: GamepadMappings? = null,
    /** 跳过厂商特定的权限引导流程。 */
    @SerialName("skipOemGuidance") val skipOemGuidance: Boolean = false,

    /** 模拟输入方式；Root 需安装 AutoRunner Root Bridge 模块。 */
    @SerialName("inputMode") val inputMode: InputMode = InputMode.Default,
    /** 脚本保留的天数；`0` 表示不清理。 */
    @SerialName("scriptRetentionDays") val scriptRetentionDays: Int = 0,

    /**
     * 开启了「调试」开关的脚本 id 集合。
     *
     * 运行这些脚本时，Toast 会在每个动作边界提示当前步骤序号与内容，
     * 便于在编辑 / 创建脚本时精准定位需要修改的位置。
     */
    @SerialName("debugScriptIds") val debugScriptIds: Set<String> = emptySet(),
) {
    fun sanitized(): AppSettings {
        val folded = legacyGamepadMappings
            ?.takeIf { !gamepadMappingsByMode.containsKey(gamepadMode) }
            ?.let { gamepadMappingsByMode + (gamepadMode to it) }
            ?: gamepadMappingsByMode
        return copy(
            defaultExecution = defaultExecution.sanitized(),
            recording = recording.copy(
                tapSlopPx = recording.tapSlopPx.coerceIn(1f, 200f),
                longPressThresholdMs = recording.longPressThresholdMs.coerceIn(100L, 10_000L),
                minTapDurationMs = recording.minTapDurationMs.coerceIn(0L, 1_000L),
                minSampleDistancePx = recording.minSampleDistancePx.coerceIn(0f, 200f),
                maxSteps = recording.maxSteps.coerceIn(100, 100_000),
                defaultDelayMs = recording.defaultDelayMs.coerceIn(0L, 60_000L),
            ),
            scriptRetentionDays = scriptRetentionDays.coerceAtLeast(0),
            remoteMonitorHost = remoteMonitorHost.trim(),
            remoteMonitorPort = remoteMonitorPort.coerceIn(1, 65_535),
            gamepadMappingsByMode = folded.mapValues { (_, mappings) ->
                mappings.copy(
                    stickRadius = mappings.stickRadius.coerceIn(20f, 2000f),
                    buttons = mappings.buttons.map { it.copy(durationMs = it.durationMs.coerceIn(20L, 10_000L)) },
                )
            },
            legacyGamepadMappings = null,
        )
    }

    /** 为 [mode] 保存的按键布局 / 摇杆校准（从未校准过时为空）。 */
    fun gamepadMappingsFor(mode: GamepadMode): GamepadMappings =
        gamepadMappingsByMode[mode] ?: GamepadMappings.Empty

    /** 当前所选 [gamepadMode] 的校准。 */
    val currentGamepadMappings: GamepadMappings get() = gamepadMappingsFor(gamepadMode)

    companion object {
        val Default = AppSettings()
    }
}
