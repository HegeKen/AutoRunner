import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.ExperimentalComposeUiApi
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.DpSize
import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.Window
import cn.helilab.autorunner.monitor.MonitorArgs
import cn.helilab.autorunner.monitor.MonitorCard
import cn.helilab.autorunner.monitor.MonitorPrefs
import cn.helilab.autorunner.monitor.MonitorTarget
import kotlinx.cinterop.ExperimentalForeignApi
import kotlinx.cinterop.useContents
import kotlinx.coroutines.delay
import platform.AppKit.NSApplication
import platform.AppKit.NSApplicationActivationPolicy
import platform.AppKit.NSApplicationDelegateProtocol
import platform.AppKit.NSColor
import platform.AppKit.NSFloatingWindowLevel
import platform.AppKit.NSScreen
import platform.AppKit.NSWindow
import platform.AppKit.NSWindowCollectionBehaviorCanJoinAllSpaces
import platform.AppKit.NSWindowCollectionBehaviorStationary
import platform.AppKit.NSWindowStyleMaskBorderless
import platform.CoreGraphics.CGRectMake
import platform.Foundation.NSProcessInfo
import platform.Foundation.NSUserDefaults
import platform.darwin.NSObject

/** 卡片尺寸，与 JVM 版保持一致。 */
private const val CARD_WIDTH = 320.0
private const val CARD_HEIGHT = 148.0

/** 卡片圆角，与 `MonitorCard` 里的 `RoundedCornerShape(16.dp)` 一致。 */
private const val CARD_CORNER_RADIUS = 16.0

/**
 * AutoRunner Monitor —— macOS 原生版入口。
 *
 * 与 JVM 版共用 `commonMain/MonitorCard.kt` 里的卡片 UI，这里只负责：
 * 把窗口改成无边框 / 透明 / 置顶的可拖动卡片，并把红绿灯接到 NSWindow 上。
 */
@OptIn(ExperimentalComposeUiApi::class, ExperimentalForeignApi::class)
fun main() {
    val cli = MonitorArgs.parse(NSProcessInfo.processInfo.arguments.map { it.toString() }.toTypedArray())
    val saved = MonitorPrefs.load()
    val initial = MonitorTarget(
        host = cli.host ?: saved.first,
        port = cli.port ?: saved.second,
    )

    // 有 Dock 图标与菜单栏，才符合「小软件」的直觉；否则是无主窗口的后台进程。
    val app = NSApplication.sharedApplication()
    app.setActivationPolicy(NSApplicationActivationPolicy.NSApplicationActivationPolicyRegular)
    val delegate = MonitorDelegate()
    app.delegate = delegate

    Window(
        title = "AutoRunner 设备监控",
        size = DpSize(CARD_WIDTH.dp, CARD_HEIGHT.dp),
    ) {
        val nsWindow = window
        LaunchedEffect(nsWindow) { nsWindow.configureAsCard() }

        var dark by remember { mutableStateOf(isDarkAppearance()) }
        LaunchedEffect(Unit) {
            while (true) {
                delay(2_000)
                val now = isDarkAppearance()
                if (now != dark) dark = now
            }
        }

        var zoomed by remember { mutableStateOf(false) }
        MonitorCard(
            target = initial,
            isMac = true,
            dark = dark,
            // 无边框窗口已开启 movableByWindowBackground，无需额外拖动修饰符。
            dragModifier = Modifier,
            onClose = { app.terminate(null) },
            // 红绿灯的黄色：隐藏应用，点 Dock 图标可重新回到前台。
            onMinimize = { app.hide(null) },
            onZoom = {
                zoomed = !zoomed
                nsWindow.toggleZoom(zoomed)
            },
        )
    }

    app.activateIgnoringOtherApps(true)
    app.run()
}

/** 深色外观：Compose for macOS 没有 isSystemInDarkTheme，直接读系统偏好。 */
private fun isDarkAppearance(): Boolean =
    NSUserDefaults.standardUserDefaults.stringForKey("AppleInterfaceStyle") == "Dark"

/** 无边框透明置顶卡片。 */
@OptIn(ExperimentalForeignApi::class)
private fun NSWindow.configureAsCard() {
    styleMask = NSWindowStyleMaskBorderless
    opaque = false
    backgroundColor = NSColor.clearColor
    // 透明窗口的系统阴影是矩形，和圆角卡片不匹配；卡片自身的 1dp 描边已足够。
    hasShadow = false
    movableByWindowBackground = true
    level = NSFloatingWindowLevel
    // 切换桌面 Space 时也保持可见，像悬浮窗一样跟着用户。
    collectionBehavior = NSWindowCollectionBehaviorCanJoinAllSpaces or NSWindowCollectionBehaviorStationary
    roundContentCorners()
    placeAtTopEnd()
}

/**
 * 把窗口内容裁成圆角。
 *
 * Compose for macOS 的 `Window` 没有 `transparent` 参数（只有 title / size / content），
 * 窗口内容区总会铺一层不透明底色，卡片内部的 `clip(RoundedCornerShape(16.dp))`
 * 只作用于内容，四角仍会露出方形白底。这里在 AppKit 层把根视图的 layer 也裁成同样的
 * 圆角：圆角半径跟着视图尺寸自动更新，红绿灯缩放后同样生效。
 */
@OptIn(ExperimentalForeignApi::class)
private fun NSWindow.roundContentCorners() {
    val view = contentView ?: return
    view.wantsLayer = true
    view.layer?.cornerRadius = CARD_CORNER_RADIUS
    view.layer?.masksToBounds = true
}

/** 默认位置：屏幕右上角，留 16pt 边距（与 JVM 版的 TopEnd 一致）。 */
@OptIn(ExperimentalForeignApi::class)
private fun NSWindow.placeAtTopEnd() {
    val screen = NSScreen.mainScreen ?: return
    screen.visibleFrame.useContents {
        val x = origin.x + size.width - CARD_WIDTH - 16.0
        val y = origin.y + size.height - CARD_HEIGHT - 16.0
        setFrame(CGRectMake(x, y, CARD_WIDTH, CARD_HEIGHT), display = true)
    }
}

/** 红绿灯的绿色：在卡片尺寸与屏幕可用区域之间切换。 */
@OptIn(ExperimentalForeignApi::class)
private fun NSWindow.toggleZoom(zoomed: Boolean) {
    if (zoomed) {
        val screen = NSScreen.mainScreen ?: return
        screen.visibleFrame.useContents {
            setFrame(CGRectMake(origin.x, origin.y, size.width, size.height), display = true)
        }
    } else {
        val (x, y, width, height) = frame.useContents {
            listOf(origin.x, origin.y, size.width, size.height)
        }
        setFrame(
            CGRectMake(x + width - CARD_WIDTH, y + height - CARD_HEIGHT, CARD_WIDTH, CARD_HEIGHT),
            display = true,
        )
    }
}

/**
 * 应用代理：最后一个小窗关闭即退出；点 Dock 图标把隐藏的卡片重新叫回来。
 * 用局部变量持有，避免被 GC 回收后 NSApplication 拿到空代理。
 */
private class MonitorDelegate : NSObject(), NSApplicationDelegateProtocol {
    override fun applicationShouldTerminateAfterLastWindowClosed(sender: NSApplication): Boolean = true

    override fun applicationShouldHandleReopen(sender: NSApplication, hasVisibleWindows: Boolean): Boolean {
        if (!hasVisibleWindows) {
            sender.windows.forEach { (it as? NSWindow)?.makeKeyAndOrderFront(null) }
        }
        return true
    }
}
