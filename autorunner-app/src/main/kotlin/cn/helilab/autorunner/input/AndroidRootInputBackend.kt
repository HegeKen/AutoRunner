package cn.helilab.autorunner.input

import android.content.ContentValues
import android.content.Context
import android.os.Build
import android.os.Environment
import android.os.SystemClock
import android.provider.MediaStore
import android.util.Log
import cn.helilab.autorunner.AutoRunnerApplication
import cn.helilab.autorunner.overlay.IdleInjectionPassthrough
import cn.helilab.autorunner.core.BuildInfo
import cn.helilab.autorunner.core.model.ActionStep
import cn.helilab.autorunner.core.model.LongPressStep
import cn.helilab.autorunner.core.model.MultiTouchStep
import cn.helilab.autorunner.core.model.SwipeStep
import cn.helilab.autorunner.core.model.TapStep
import cn.helilab.autorunner.core.platform.ActionResult
import cn.helilab.autorunner.core.platform.RootInputBackend
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext
import java.io.File
import java.io.FileOutputStream
import java.util.concurrent.atomic.AtomicLong
import kotlin.math.roundToInt

/**
 * Root 模式输入注入。
 *
 * 指令写进 AutoRunner 私有目录下的命令文件（0700，只有本应用与 root 可写），
 * Magisk / KernelSU 模块里的守护进程以 root 读取后调用 `input` 执行，因此绕过了
 * MIUI 对 `INJECT_EVENTS` 与无障碍开关的限制。
 *
 * 坐标动作会带一个单调递增的序号；新版守护进程执行完把序号写回 `root_input.ack`，
 * 让 App 能准确知道注入何时结束（黑屏层按钮窗口据此恢复触摸）。旧版守护进程
 * 不认识序号，退回到「动作时长 + 余量」的估算方式。
 *
 * 模块是否就绪以 `/data/local/tmp/autorunner_root/mode` 为准：该目录由模块以 root
 * 创建（0755），普通应用只能读、无法伪造。
 */
class AndroidRootInputBackend(
    private val context: Context,
    private val metrics: () -> Pair<Int, Int>,
    private val normalised: () -> Boolean,
) : RootInputBackend {

    private val marker = File(MARKER_DIR, "mode")
    private val scope = CoroutineScope(Dispatchers.IO + SupervisorJob())

    /** 守护进程执行完命令后写回序号的回执文件。 */
    private val ackFile = File(context.filesDir, ACK_FILE)

    /** 命令序号：单调递增，用来确认「这一条」命令已经执行完。 */
    private val ackSequence = AtomicLong()

    /** 串行化回执能力探测，组合运行的两个执行器不会重复探测。 */
    private val ackLock = Mutex()

    /** 守护进程是否支持完成回执；`null` 表示尚未探测。 */
    @Volatile
    private var ackSupported: Boolean? = null

    /** root 管理器（Magisk/KernelSU）已授权本应用时为 true。 */
    @Volatile
    private var suGranted = false

    /** 可用的 su 路径。 */
    @Volatile
    private var suPath: String? = null

    init {
        probe()
    }

    override val moduleInstalled: Boolean
        get() = marker.isFile

    override val isAvailable: Boolean
        get() = moduleInstalled || suGranted

    /**
     * 探测 root：直接执行 `su -c id`。Magisk / KernelSU 会弹一次授权框，
     * 允许之后本应用即可直接调用 `su -c input ...` 注入，无需安装模块。
     */
    override fun probe() {
        scope.launch {
            val candidates = listOf(
                "su",
                "/system/bin/su",
                // KernelSU 模块
                "/data/adb/ksu/bin/su",
                // Magisk 模块
                "/debug_ramdisk/su",
                "/sbin/su",
            )
            for (path in candidates) {
                val granted = runCatching {
                    val process = ProcessBuilder(path, "-c", "id")
                        .redirectErrorStream(true)
                        .start()
                    val output = process.inputStream.bufferedReader().readText()
                    val code = process.waitFor()
                    diagnose("$path -> exit=$code out=${output.trim().take(120)}")
                    output.contains("uid=0")
                }.getOrElse { error ->
                    diagnose("$path -> ${error.javaClass.simpleName}: ${error.message}")
                    false
                }
                if (granted) {
                    suPath = path
                    suGranted = true
                    diagnose("GRANTED via $path")
                    Log.i(AutoRunnerApplication.TAG, "root granted via '$path'")
                    return@launch
                }
            }
            diagnose("NOT GRANTED (tried ${candidates.joinToString()})")
            Log.i(AutoRunnerApplication.TAG, "root not granted (tried ${candidates.joinToString()})")
        }
    }

    override suspend fun perform(step: ActionStep): ActionResult {
        if (!isAvailable) return ActionResult.Failure("Root 桥未就绪", recoverable = true)
        val (line, durationMs) = when (step) {
            is TapStep -> "tap ${px(step.x, true)} ${px(step.y, false)}" to step.duration
            is LongPressStep ->
                "long ${px(step.x, true)} ${px(step.y, false)} ${step.duration}" to step.duration
            is SwipeStep ->
                (
                    "swipe ${px(step.fromX, true)} ${px(step.fromY, false)} " +
                        "${px(step.toX, true)} ${px(step.toY, false)} ${step.duration}"
                    ) to step.duration
            is MultiTouchStep -> return ActionResult.Unsupported("Root 注入暂不支持多点触控")
            else -> return ActionResult.Unsupported("Root 注入不支持该动作")
        }
        // 注入期间黑屏层的控制按钮窗口必须让出触摸，否则落在按钮矩形上的点击
        // 会被悬浮窗截获，甚至触发暂停 / 退出熄屏。
        if (!moduleInstalled) {
            // su 会阻塞到 `input` 把事件注入完毕，结束后即可恢复。
            IdleInjectionPassthrough.beginInjection()
            return try {
                execSu(line)
            } finally {
                IdleInjectionPassthrough.endInjection()
            }
        }
        if (!supportsInjectionAck()) {
            // 旧版守护进程不认识序号：只能按「动作时长 + 余量」估算注入结束。
            IdleInjectionPassthrough.holdForInjection(durationMs)
            return write(line)
        }
        return injectWithAck(line, durationMs)
    }

    /**
     * 新版守护进程执行完一条带序号的命令后，会把序号写回 ack 文件。
     *
     * 首次坐标注入前用一条 `ping` 探测：新版立即回写，旧版只会记一条
     * unknown command。结果缓存，之后不再产生额外等待。
     */
    private suspend fun supportsInjectionAck(): Boolean {
        ackSupported?.let { return it }
        return ackLock.withLock {
            ackSupported?.let { return@withLock it }
            val supported = withContext(Dispatchers.IO) {
                runCatching { ackFile.delete() }.onFailure { }
                if (!write(ACK_PING).isSuccess) return@withContext false
                val deadline = SystemClock.uptimeMillis() + ACK_PROBE_TIMEOUT_MS
                while (SystemClock.uptimeMillis() < deadline) {
                    val text = runCatching { ackFile.readText().trim() }.getOrNull()
                    if (text == ACK_PING) return@withContext true
                    delay(ACK_POLL_MS)
                }
                false
            }
            ackSupported = supported
            Log.i(
                AutoRunnerApplication.TAG,
                "root bridge ack ${if (supported) "enabled" else "unsupported (module needs update)"}",
            )
            supported
        }
    }

    /** 文件桥注入：等守护进程回写序号后再恢复按钮触摸，完成时间不再靠猜。 */
    private suspend fun injectWithAck(line: String, durationMs: Long): ActionResult {
        val sequence = ackSequence.incrementAndGet()
        IdleInjectionPassthrough.beginInjection()
        val written = write("$line $sequence")
        if (!written.isSuccess) {
            IdleInjectionPassthrough.endInjection()
            return written
        }
        withContext(Dispatchers.IO) {
            val deadline = SystemClock.uptimeMillis() +
                durationMs.coerceAtLeast(0L) + ACK_WAIT_MARGIN_MS
            var acked = false
            while (SystemClock.uptimeMillis() < deadline) {
                val value = runCatching { ackFile.readText().trim().toLongOrNull() }.getOrNull()
                if (value != null && value >= sequence) {
                    acked = true
                    break
                }
                delay(ACK_POLL_MS)
            }
            if (!acked) {
                Log.w(AutoRunnerApplication.TAG, "root bridge ack timeout for seq=$sequence")
            }
        }
        IdleInjectionPassthrough.endInjection()
        return ActionResult.Success
    }

    /** 把协议行转换成 `input` 的子命令。 */
    private fun toInputArgs(line: String): String = rootInputArgs(line)

    private suspend fun execSu(line: String): ActionResult =
        kotlinx.coroutines.withContext(Dispatchers.IO) {
            val su = suPath ?: return@withContext ActionResult.Failure(
                "未获得 root 授权",
                recoverable = true,
            )
            runCatching {
                val process = ProcessBuilder(su, "-c", "input ${toInputArgs(line)}")
                    .redirectErrorStream(true)
                    .start()
                val output = process.inputStream.bufferedReader().readText().trim()
                val code = process.waitFor()
                if (code == 0) {
                    Log.i(AutoRunnerApplication.TAG, "root input: input ${toInputArgs(line)}")
                    ActionResult.Success
                } else {
                    ActionResult.Failure("root 注入失败($code) ${output.take(120)}")
                }
            }.getOrElse { error ->
                Log.w(AutoRunnerApplication.TAG, "root input failed", error)
                ActionResult.Failure(error.message ?: "root 注入异常")
            }
        }

    /** 自检：写入一条无害按键，确认命令文件可写（设置页用来显示"已连通"）。 */
    fun selfCheck(): Boolean = write("key KEYCODE_WAKEUP") == ActionResult.Success

    /**
     * 按需补回无障碍条目：模块在时写一行 `a11y`，由守护进程幂等地重新写入
     * `enabled_accessibility_services`。未装模块时设备上没有对应的 enable 脚本，
     * 返回 false 交由用户手动开启。
     */
    override fun repairAccessibility(): Boolean {
        if (!moduleInstalled) return false
        return write("a11y") == ActionResult.Success
    }

    /**
     * 按需补授通知 / 悬浮窗等权限，两条路径双写：
     * 装了模块 → 下发 `perms` 由守护进程执行 grant_permissions.sh；
     * root 已授权 → 再经 su 内联执行同一套命令（模块脚本未更新 / 旧守护进程
     * 不认识 perms 时由此兜底，两边都新时只是幂等重放）。
     */
    override fun repairPermissions(): Boolean {
        var dispatched = false
        if (moduleInstalled) {
            // 文件桥：装了新模块时由守护进程执行；旧模块上的旧守护进程不认识
            // perms（会记 unknown command），此时靠下面的 su 内联兜底。
            dispatched = write("perms") == ActionResult.Success
        }
        if (suGranted) {
            // 双写内联：旧守护进程 / 模块脚本未更新时仍能即时补授；
            // 两边都新时只是一次无害的幂等重放。
            if (execPermissionsInline()) dispatched = true
        }
        return dispatched
    }

    /** 直接经 su 执行整套授权命令；单条失败不中断，命令全部退出即视为已尽力。 */
    private fun execPermissionsInline(): Boolean {
        val su = suPath ?: return false
        return runCatching {
            val joined = SU_PERMISSION_COMMANDS.joinToString("; ")
            val process = ProcessBuilder(su, "-c", joined)
                .redirectErrorStream(true)
                .start()
            val output = process.inputStream.bufferedReader().readText().trim()
            val code = process.waitFor()
            Log.i(AutoRunnerApplication.TAG, "root perms inline exit=$code out=$output")
            code == 0
        }.getOrElse { error ->
            Log.w(AutoRunnerApplication.TAG, "root perms inline failed", error)
            false
        }
    }

    private fun write(line: String): ActionResult = runCatching {
        FileOutputStream(File(context.filesDir, COMMAND_FILE), true).use { out ->
            out.write((line + "\n").toByteArray())
            out.flush()
        }
        Log.i(AutoRunnerApplication.TAG, "root input dispatched: $line")
        ActionResult.Success
    }.getOrElse { error ->
        Log.w(AutoRunnerApplication.TAG, "root input failed", error)
        ActionResult.Failure(error.message ?: "Root 注入写入失败")
    }

    private fun px(value: Float, horizontal: Boolean): Int =
        rootPx(value, horizontal, normalised(), metrics)

    /**
     * 导出内置模块 zip 到下载目录。
     *
     * Android 10+ 用 MediaStore 写入公共下载目录（无需存储权限）；旧版本退回
     * 公共 Downloads 路径（需要 WRITE_EXTERNAL_STORAGE，失败时返回 null）。
     */
    override fun exportModule(): String? = runCatching {
        val resolver = context.contentResolver
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
            val values = ContentValues().apply {
                put(MediaStore.MediaColumns.DISPLAY_NAME, MODULE_FILE)
                put(MediaStore.MediaColumns.MIME_TYPE, "application/zip")
                put(MediaStore.MediaColumns.RELATIVE_PATH, Environment.DIRECTORY_DOWNLOADS)
            }
            val uri = resolver.insert(MediaStore.Downloads.EXTERNAL_CONTENT_URI, values)
                ?: return@runCatching null
            resolver.openOutputStream(uri)?.use { out ->
                context.assets.open(MODULE_ASSET).copyTo(out)
            } ?: return@runCatching null
            "Downloads/$MODULE_FILE"
        } else {
            val dir = Environment.getExternalStoragePublicDirectory(Environment.DIRECTORY_DOWNLOADS)
            if (!dir.exists() && !dir.mkdirs()) return@runCatching null
            val file = File(dir, MODULE_FILE)
            FileOutputStream(file).use { out -> context.assets.open(MODULE_ASSET).copyTo(out) }
            file.absolutePath
        }
    }.getOrElse { error ->
        Log.w(AutoRunnerApplication.TAG, "export module failed", error)
        null
    }

    /** 把探测结果写到 files/root_probe.txt：部分 ROM 会屏蔽第三方日志。 */
    private fun diagnose(line: String) {
        runCatching {
            FileOutputStream(File(context.filesDir, "root_probe.txt"), true).use { out ->
                out.write((line + "\n").toByteArray())
            }
        }.onFailure { }
    }

    companion object {
        const val MARKER_DIR = "/data/local/tmp/autorunner_root"
        const val COMMAND_FILE = "root_input.cmd"

        /** 命令回执文件：守护进程执行完一条带序号的命令后把序号写进来。 */
        private const val ACK_FILE = "root_input.ack"

        /** 探测回执能力的命令；新版守护进程会把它原样写回 ack 文件。 */
        private const val ACK_PING = "ping"

        /** 探测等待上限：覆盖守护进程 0.2s 轮询与 shell 启动开销。 */
        private const val ACK_PROBE_TIMEOUT_MS = 1_200L

        /** 等待一次命令回执的余量（不含动作本身的时长）。 */
        private const val ACK_WAIT_MARGIN_MS = 2_000L

        private const val ACK_POLL_MS = 25L

        /** 内置模块（assets）与导出后的文件名；版本与内置模块一致。 */
        const val MODULE_ASSET = "autorunner_root.zip"
        val MODULE_FILE = "autorunner_root-v${BuildInfo.VERSION_NAME}.zip"

        /**
         * 未装模块时直接经 su 执行的授权命令，须与 root-module 里
         * grant_permissions.sh 的内容保持一致（单条失败不中断后续）。
         */
        private val SU_PERMISSION_COMMANDS = listOf(
            "pm grant $PACKAGE android.permission.POST_NOTIFICATIONS",
            "appops set $PACKAGE SYSTEM_ALERT_WINDOW allow",
            "appops set $PACKAGE 10008 allow",
            "appops set $PACKAGE 10021 allow",
            "dumpsys deviceidle whitelist +$PACKAGE",
            "appops set $PACKAGE RUN_IN_BACKGROUND allow",
            "appops set $PACKAGE RUN_ANY_IN_BACKGROUND allow",
            "appops set $PACKAGE START_FOREGROUND allow",
            // 通知使用权：并入 secure settings（保留用户已授权的其它 listener）。
            // 读不到列表时跳过写入，避免把其它 App 的授权清空。
            "list=\$(settings get secure enabled_notification_listeners 2>/dev/null); " +
                "if [ -n \"\$list\" ]; then case \"\$list\" in " +
                "*\"$NOTIFICATION_LISTENER\"*) ;; " +
                "null) settings put secure enabled_notification_listeners " +
                "\"$NOTIFICATION_LISTENER\" ;; " +
                "*) settings put secure enabled_notification_listeners " +
                "\"\$list:$NOTIFICATION_LISTENER\" ;; esac; fi",
            "cmd notification allow_listener $NOTIFICATION_LISTENER 2>/dev/null",
            // Android 15+ 的敏感通知（验证码等）需要单独 appop 才能读到正文。
            "appops set $PACKAGE RECEIVE_SENSITIVE_NOTIFICATIONS allow",
            "am set-inactive $PACKAGE false",
        )

        private const val PACKAGE = "cn.helilab.autorunner"

        /** 通知监听组件；须与 `AutoRunnerNotificationListener` 的包名 / 类名一致。 */
        private const val NOTIFICATION_LISTENER =
            "cn.helilab.autorunner/cn.helilab.autorunner.notification.AutoRunnerNotificationListener"
    }
}

/**
 * 把协议行转换成 `input` 的子命令：`long x y duration` 没有对应的 `input`
 * 子命令，转成同起点/终点的短 swipe 实现长按。
 *
 * 纯函数（不依赖 Context / Android API），便于 JVM 单测。
 */
internal fun rootInputArgs(line: String): String {
    val parts = line.split(" ")
    return if (parts.size >= 4 && parts[0] == "long") {
        "swipe ${parts[1]} ${parts[2]} ${parts[1]} ${parts[2]} ${parts[3]}"
    } else {
        line
    }
}

/**
 * 归一化（0..1）坐标按屏幕尺寸换算为像素；`normalised=false` 时视为像素原样取整。
 *
 * 纯函数（不依赖 Context / Android API），便于 JVM 单测。
 */
internal fun rootPx(
    value: Float,
    horizontal: Boolean,
    normalised: Boolean,
    metrics: () -> Pair<Int, Int>,
): Int {
    if (!normalised) return value.roundToInt()
    val (w, h) = metrics()
    return (value * (if (horizontal) w else h)).roundToInt()
}
