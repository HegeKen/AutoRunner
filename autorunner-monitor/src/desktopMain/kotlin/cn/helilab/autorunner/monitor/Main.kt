package cn.helilab.autorunner.monitor

import androidx.compose.foundation.gestures.detectDragGestures
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.Window
import androidx.compose.ui.window.WindowPosition
import androidx.compose.ui.window.application
import androidx.compose.ui.window.rememberWindowState
import java.awt.Point
import java.awt.Rectangle
import java.awt.Toolkit
import kotlin.math.roundToInt

/**
 * AutoRunner Monitor —— Windows 上的设备监控小软件（JVM 桌面版）。
 *
 * 一个无边框、置顶的极简卡片：第一行是状态点、状态文案与已运行时长，
 * 第二行是脚本名与轮次。卡片内容在 `commonMain/MonitorCard.kt`，与 macOS
 * 原生版共用；这里只负责窗口外壳（拖动、最小化、缩放）。
 *
 * 运行：`./gradlew :autorunner-monitor:run`
 * 打包：Windows `:autorunner-monitor:packageMsi`；macOS 见 `:autorunner-monitor-macos`。
 */
fun main(args: Array<String>) {
    val cli = MonitorArgs.parse(args)
    val saved = MonitorPrefs.load()
    val initial = MonitorTarget(
        host = cli.host ?: saved.first,
        port = cli.port ?: saved.second,
    )
    val isMac = System.getProperty("os.name").orEmpty().startsWith("Mac", ignoreCase = true)

    application {
        val windowState = rememberWindowState(
            width = 320.dp,
            height = 148.dp,
            position = WindowPosition(Alignment.TopEnd),
        )
        Window(
            onCloseRequest = ::exitApplication,
            title = "AutoRunner 设备监控",
            icon = painterResource("autorunner_icon.png"),
            state = windowState,
            undecorated = true,
            transparent = true,
            resizable = false,
            alwaysOnTop = true,
        ) {
            // 无边框窗口没有系统标题栏，用顶栏拖动窗口。
            val dragModifier = Modifier.pointerInput(Unit) {
                detectDragGestures { change, dragAmount ->
                    change.consume()
                    window.location = Point(
                        window.location.x + dragAmount.x.roundToInt(),
                        window.location.y + dragAmount.y.roundToInt(),
                    )
                }
            }
            // macOS 红绿灯的「缩放」：在卡片原尺寸与屏幕可用区域之间切换。
            var zoomedBounds by remember { mutableStateOf<Rectangle?>(null) }
            MonitorCard(
                target = initial,
                isMac = isMac,
                dark = isSystemInDarkTheme(),
                dragModifier = dragModifier,
                onClose = ::exitApplication,
                onMinimize = {
                    val frame = window as? java.awt.Frame
                    if (frame != null) {
                        frame.extendedState = frame.extendedState or java.awt.Frame.ICONIFIED
                    }
                },
                onZoom = {
                    val restore = zoomedBounds
                    if (restore == null) {
                        zoomedBounds = window.bounds
                        val screen = window.graphicsConfiguration
                        val insets = Toolkit.getDefaultToolkit().getScreenInsets(screen)
                        window.bounds = Rectangle(
                            screen.bounds.x + insets.left,
                            screen.bounds.y + insets.top,
                            screen.bounds.width - insets.left - insets.right,
                            screen.bounds.height - insets.top - insets.bottom,
                        )
                    } else {
                        window.bounds = restore
                        zoomedBounds = null
                    }
                },
            )
        }
    }
}
