package cn.helilab.autorunner.ui.platform

/**
 * 设备监控桌面小部件（Android AppWidget）的平台入口。
 *
 * 设置页只负责保存开关值；「请求固定到桌面 / 启停定时刷新」这类系统能力
 * 由各平台实现。桌面预览等不支持小部件的平台注入 `null`，开关自动隐藏。
 */
interface RemoteWidgetController {
    /** 当前平台是否支持桌面小部件。 */
    val supported: Boolean

    /**
     * 应用小部件开关。
     *
     * 开启时应尽量把卡片固定到桌面并立即拉取一次状态；关闭时停止后台刷新，
     * 并把已固定的卡片切换成「已关闭」提示。
     */
    fun setEnabled(enabled: Boolean)
}
