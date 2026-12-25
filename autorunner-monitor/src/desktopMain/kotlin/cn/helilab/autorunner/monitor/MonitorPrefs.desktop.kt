package cn.helilab.autorunner.monitor

import java.io.File
import java.util.Properties

/**
 * 桌面（JVM）持久化：写到 `~/.autorunner/monitor.properties`。
 *
 * Android 版把目标地址存在 SharedPreferences，桌面版沿用原来的 properties 文件，
 * 便于用户手工编辑与迁移。
 */
actual object MonitorPrefs {
    private val file: File
        get() = File(System.getProperty("user.home"), ".autorunner/monitor.properties")

    actual fun load(): Pair<String, Int> = runCatching {
        if (!file.isFile) return "" to DEFAULT_MONITOR_PORT
        val properties = Properties().apply { file.inputStream().use { load(it) } }
        val host = properties.getProperty("host").orEmpty()
        val port = properties.getProperty("port")?.toIntOrNull() ?: DEFAULT_MONITOR_PORT
        host to port
    }.getOrDefault("" to DEFAULT_MONITOR_PORT)

    actual fun save(host: String, port: Int) {
        runCatching {
            file.parentFile?.mkdirs()
            val properties = Properties().apply {
                setProperty("host", host)
                setProperty("port", port.toString())
            }
            file.outputStream().use { properties.store(it, "AutoRunner Monitor") }
        }
    }
}
