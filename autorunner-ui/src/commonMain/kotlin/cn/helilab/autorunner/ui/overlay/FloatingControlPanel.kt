package cn.helilab.autorunner.ui.overlay

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.unit.IntSize
import androidx.compose.ui.unit.dp
import top.yukonga.miuix.kmp.icon.MiuixIcons
import top.yukonga.miuix.kmp.icon.symbol.AppRecording
import top.yukonga.miuix.kmp.icon.symbol.Close1
import top.yukonga.miuix.kmp.icon.symbol.Hide
import top.yukonga.miuix.kmp.icon.symbol.Ok
import top.yukonga.miuix.kmp.icon.symbol.Pause
import top.yukonga.miuix.kmp.icon.symbol.Play
import top.yukonga.miuix.kmp.icon.symbol.Show
import cn.helilab.autorunner.core.model.ExecutionState
import cn.helilab.autorunner.ui.theme.AutoRunnerColors
import cn.helilab.autorunner.ui.theme.accentColor
import cn.helilab.autorunner.ui.components.vector

/**
 * 悬浮控制窗的内容（`AutoRunnerOverlayService`，§6.4.3）。
 *
 * 编辑、录入、执行、标定手柄四处共用同一个悬浮球：单击触发当前状态的主操作，长按
 * 展开 [MiniActionMenu] 迷你快捷菜单。悬浮窗始终只有「球」与「球 + 菜单」两种形态，
 * 不再有输入框、模式选择或进度卡。
 *
 * 球的强调色与球内图标由 [state] 与录制标志决定；菜单内容同样随状态变化。
 *
 * @param alignEnd 球贴靠屏幕右侧时为 `true`，菜单与球一起右对齐；否则左对齐。
 * @param menuAbove 菜单画在球的上方（球位于屏幕下半部分时由宿主决定）。窗口坐标
 *   由宿主按内容尺寸回推，球在屏幕上的位置保持不变。
 * @param isLandscape 横屏时菜单按钮排成一行（竖屏排成一列）。
 * @param onContentSizeChanged 内容尺寸变化回调：宿主用它把悬浮窗收紧到实际大小，
 *   避免空白区域吞掉游戏里的触摸。
 * @param onPrimaryAction 单击球：空闲→开始执行，运行中→暂停，已暂停→恢复，
 *   已就绪→开始采集，录制中→停止录制，已完成→复位。
 * @param blackScreen 黑屏挂机覆盖层是否正在显示；菜单里用「隐藏 / 显示」图标表示。
 * @param onToggleBlackScreen 切换黑屏挂机模式。
 */
@Composable
fun FloatingControlPanel(
    state: ExecutionState,
    menuOpen: Boolean,
    alignEnd: Boolean,
    onPrimaryAction: () -> Unit,
    onToggleMenu: () -> Unit,
    onStop: () -> Unit,
    onClose: () -> Unit,
    modifier: Modifier = Modifier,
    recording: Boolean = false,
    recordingArmed: Boolean = false,
    menuAbove: Boolean = false,
    isLandscape: Boolean = false,
    blackScreen: Boolean = false,
    onToggleBlackScreen: () -> Unit = {},
    onContentSizeChanged: (IntSize) -> Unit = {},
    dragModifier: Modifier = Modifier,
) {
    val accent = if (recording || recordingArmed) {
        AutoRunnerColors.Recording
    } else {
        state.accentColor()
    }
    val glyph = when {
        // 录制中 → 自绘圆角方块（停止）
        recording -> null
        // 录制已就绪 → 录制图标
        recordingArmed -> MiuixIcons.Symbol.AppRecording.vector
        state == ExecutionState.PAUSED -> MiuixIcons.Symbol.Play.vector
        state == ExecutionState.COMPLETED -> MiuixIcons.Symbol.Ok.vector
        state.isActive -> MiuixIcons.Symbol.Pause.vector
        else -> MiuixIcons.Symbol.Play.vector
    }

    // 菜单里的动作统一成与主球同款的圆形图标按钮，不再有文字提示。
    // 菜单**不重复**放主球当前的主操作（运行 / 暂停 / 恢复 / 停止录制）：球本身就在
    // 菜单旁边，再放一个一模一样的按钮会让人以为出现了两个控件。
    val closeAction = MiniAction(onClick = onClose, glyph = MiuixIcons.Symbol.Close1.vector, iconOnly = true)

    // 黑屏挂机：显示时用「眼睛」图标提示可以恢复，隐藏时用「划掉的眼睛」。
    val blackScreenAction = MiniAction(
        label = if (blackScreen) "退出黑屏" else "黑屏挂机",
        onClick = onToggleBlackScreen,
        glyph = if (blackScreen) MiuixIcons.Symbol.Show.vector else MiuixIcons.Symbol.Hide.vector,
        iconOnly = true,
    )

    val menuActions = when {
        // 录制中：单击球即停止录制，菜单只保留「关闭悬浮窗」。
        recording -> listOf(closeAction)

        recordingArmed -> listOf(closeAction)

        // 运行 / 暂停：球本身负责暂停 / 恢复，菜单不再重复放同一个按钮。
        state.isActive -> listOf(
            MiniAction(label = "停止", onClick = onStop, glyph = null, danger = true, iconOnly = true),
            blackScreenAction,
            closeAction,
        )

        else -> listOf(blackScreenAction, closeAction)
    }

    Column(
        modifier = modifier.onSizeChanged(onContentSizeChanged),
        horizontalAlignment = if (alignEnd) Alignment.End else Alignment.Start,
        verticalArrangement = if (menuOpen) Arrangement.spacedBy(8.dp) else Arrangement.Top,
    ) {
        // 球在下半屏时菜单朝上展开：先画菜单、再画球，球的屏幕位置由宿主保持不变。
        if (menuOpen && menuAbove) {
            MiniActionMenu(
                rows = listOf(menuActions),
                alignEnd = alignEnd,
                isLandscape = isLandscape,
            )
        }
        FloatingBall(
            accent = accent,
            onClick = onPrimaryAction,
            onLongClick = onToggleMenu,
            modifier = dragModifier,
        ) { tint ->
            BallGlyph(glyph = glyph, tint = tint, size = 26.dp)
        }
        if (menuOpen && !menuAbove) {
            MiniActionMenu(
                rows = listOf(menuActions),
                alignEnd = alignEnd,
                isLandscape = isLandscape,
            )
        }
    }
}

/** 窗口宿主使用的透明颜色常量。 */
val TransparentWindowColor: Color = Color.Transparent
