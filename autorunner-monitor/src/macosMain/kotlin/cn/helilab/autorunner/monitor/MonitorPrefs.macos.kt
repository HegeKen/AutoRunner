package cn.helilab.autorunner.monitor

import platform.Foundation.NSNumber
import platform.Foundation.NSUserDefaults

/**
 * macOS 原生持久化：写到 `NSUserDefaults`（随 App 的 bundleId 归档）。
 *
 * 与桌面版使用同一组键名（host / port），只是存储介质不同；首次启动没有
 * 配置时回退到空主机 + 默认端口 8720，卡片会直接进入「设置监控目标」状态。
 */
actual object MonitorPrefs {
    private const val KEY_HOST = "host"
    private const val KEY_PORT = "port"

    /**
     * 旧版 bundleId 对应的偏好域，按新到旧排列。
     *
     * `com.autorunner.monitor` 是上一版 bundleId；「AutoRunner Monitor」是更早把
     * 打包名当 bundleId 的产物。
     */
    private val LEGACY_DOMAINS = listOf("com.autorunner.monitor", "AutoRunner Monitor")

    actual fun load(): Pair<String, Int> {
        val defaults = NSUserDefaults.standardUserDefaults
        val host = defaults.stringForKey(KEY_HOST).orEmpty()
        val port = defaults.integerForKey(KEY_PORT).toInt().takeIf { it in 1..65535 } ?: DEFAULT_MONITOR_PORT
        if (host.isNotEmpty()) return host to port

        // App 的 bundleId 改为 cn.helilab.autorunner.monitor 后，旧版本保存的地址留在
        // 旧域里；按新到旧读一次并写回当前域，完成一次性迁移，用户无需重新填写。
        for (domain in LEGACY_DOMAINS) {
            val legacy = defaults.persistentDomainForName(domain) ?: continue
            val legacyHost = legacy[KEY_HOST] as? String
            if (legacyHost.isNullOrBlank()) continue
            val legacyPort = (legacy[KEY_PORT] as? NSNumber)?.intValue?.toInt()
                ?.takeIf { it in 1..65535 }
                ?: DEFAULT_MONITOR_PORT
            save(legacyHost, legacyPort)
            return legacyHost to legacyPort
        }
        return "" to port
    }

    actual fun save(host: String, port: Int) {
        val defaults = NSUserDefaults.standardUserDefaults
        defaults.setObject(host, forKey = KEY_HOST)
        defaults.setInteger(port.toLong(), forKey = KEY_PORT)
        defaults.synchronize()
    }
}
