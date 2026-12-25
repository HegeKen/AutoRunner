package cn.helilab.autorunner.monitor

/**
 * 监控目标地址的本地持久化。
 *
 * 桌面（JVM）写到 `~/.autorunner/monitor.properties`，macOS 原生写到
 * `NSUserDefaults`；返回 `host to port`，从未保存过时回退到 `"" to 8720`。
 */
expect object MonitorPrefs {
    fun load(): Pair<String, Int>

    fun save(host: String, port: Int)
}

/** 状态页默认端口，与 Android 端的默认值保持一致。 */
const val DEFAULT_MONITOR_PORT = 8720
