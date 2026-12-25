package cn.helilab.autorunner.widget

import android.content.Context
import cn.helilab.autorunner.ui.platform.RemoteWidgetController

/**
 * Android 端的设备监控小部件控制器。
 *
 * 设置页把开关值写入 `AppSettings` 后调用 [setEnabled]：
 * 开启时请求系统把卡片固定到桌面并安排每分钟刷新；
 * 关闭时取消定时刷新，并立即刷新一次让已固定的卡片显示「已关闭」。
 */
class AndroidRemoteWidgetController(private val context: Context) : RemoteWidgetController {

    override val supported: Boolean = true

    override fun setEnabled(enabled: Boolean) {
        if (enabled) {
            RemoteMonitorWidgetProvider.requestPin(context)
            RemoteMonitorWidgetProvider.scheduleAlarm(context)
        } else {
            RemoteMonitorWidgetProvider.cancelAlarm(context)
        }
        RemoteMonitorWidgetProvider.refreshWidgets(context)
    }
}
