package cn.helilab.autorunner.widget

import android.app.AlarmManager
import android.app.PendingIntent
import android.appwidget.AppWidgetManager
import android.appwidget.AppWidgetProvider
import android.content.BroadcastReceiver
import android.content.ComponentName
import android.content.Context
import android.content.Intent
import android.graphics.Color
import android.os.Build
import android.os.SystemClock
import android.util.Log
import android.view.View
import android.widget.RemoteViews
import cn.helilab.autorunner.AppGraph
import cn.helilab.autorunner.MainActivity
import cn.helilab.autorunner.R
import cn.helilab.autorunner.core.model.AppSettings
import cn.helilab.autorunner.ui.remote.RemoteMonitorSummary
import cn.helilab.autorunner.ui.remote.RemoteTone
import cn.helilab.autorunner.ui.remote.fetchRemoteMonitorSummary
import cn.helilab.autorunner.ui.remote.remoteMonitorStatusUrl
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.launch

/**
 * 设备监控桌面小部件。
 *
 * 极简两行卡片：第一行是状态点、状态文案与已运行时长，第二行是
 * 「脚本名 · 轮次」。数据来自另一台设备开启的只读网页状态页，
 * 每分钟通过 [AlarmManager] 拉取一次；两次拉取之间由 `Chronometer`
 * 在本地继续走时，因此不需要更频繁的网络请求。
 *
 * 是否工作完全由设置页的「桌面小部件」开关控制：关闭时卡片保留在桌面，
 * 但只显示一行关闭提示，同时取消定时刷新。
 */
class RemoteMonitorWidgetProvider : AppWidgetProvider() {

    override fun onUpdate(
        context: Context,
        appWidgetManager: AppWidgetManager,
        appWidgetIds: IntArray,
    ) {
        syncAlarm(context)
        // 用 goAsync 延长进程存活时间，确保网络请求能写完 RemoteViews。
        refreshInBackground(context, goAsync())
    }

    override fun onEnabled(context: Context) {
        syncAlarm(context)
    }

    override fun onDisabled(context: Context) {
        cancelAlarm(context)
    }

    override fun onReceive(context: Context, intent: Intent) {
        if (intent.action == ACTION_REFRESH) {
            refreshInBackground(context, goAsync())
            return
        }
        super.onReceive(context, intent)
    }

    private fun refreshInBackground(context: Context, pending: BroadcastReceiver.PendingResult) {
        val appContext = context.applicationContext
        scope.launch {
            try {
                runCatching { updateAll(appContext) }
                    .onFailure { Log.w(TAG, "widget refresh failed: ${it.message}") }
            } finally {
                pending.finish()
            }
        }
    }

    companion object {
        /** 定时刷新的广播；与 `APPWIDGET_UPDATE` 共用同一个接收器。 */
        const val ACTION_REFRESH = "cn.helilab.autorunner.action.REFRESH_MONITOR_WIDGET"

        private const val TAG = "RemoteMonitorWidget"

        /** 刷新间隔。Chronometer 负责秒级走时，网络侧一分钟一次即可。 */
        private const val REFRESH_INTERVAL_MS = 60_000L

        /** 单次请求读超时；接收器只有约 10 秒的存活窗口。 */
        private const val READ_TIMEOUT_MS = 4_000

        private const val REQUEST_ALARM = 0x4d0d
        private const val REQUEST_OPEN = 0x4d0e

        private val scope = CoroutineScope(SupervisorJob() + Dispatchers.IO)

        /** 设置开关打开时安排重复刷新，否则取消。 */
        fun syncAlarm(context: Context) {
            val enabled = readSettings()?.remoteMonitorWidgetEnabled == true
            if (enabled) scheduleAlarm(context) else cancelAlarm(context)
        }

        fun scheduleAlarm(context: Context) {
            val alarmManager = context.getSystemService(AlarmManager::class.java) ?: return
            alarmManager.setInexactRepeating(
                AlarmManager.ELAPSED_REALTIME,
                SystemClock.elapsedRealtime() + REFRESH_INTERVAL_MS,
                REFRESH_INTERVAL_MS,
                alarmIntent(context),
            )
        }

        fun cancelAlarm(context: Context) {
            val alarmManager = context.getSystemService(AlarmManager::class.java) ?: return
            alarmManager.cancel(alarmIntent(context))
        }

        /**
         * 请求系统把卡片固定到桌面。
         *
         * 已经有卡片或系统不支持时直接返回 `true`，避免重复弹窗；
         * 返回 `false` 表示系统未接受请求（常见于部分定制 ROM），
         * 此时用户仍可长按桌面手动添加。
         */
        fun requestPin(context: Context): Boolean {
            if (Build.VERSION.SDK_INT < Build.VERSION_CODES.O) return false
            val manager = AppWidgetManager.getInstance(context)
            val provider = ComponentName(context, RemoteMonitorWidgetProvider::class.java)
            if (manager.getAppWidgetIds(provider).isNotEmpty()) return true
            if (!manager.isRequestPinAppWidgetSupported) return false
            return runCatching {
                manager.requestPinAppWidget(provider, null, null)
            }.getOrDefault(false)
        }

        /** 立即刷新所有已固定的小部件（不依赖接收器生命周期）。 */
        fun refreshWidgets(context: Context) {
            val appContext = context.applicationContext
            scope.launch {
                runCatching { updateAll(appContext) }
                    .onFailure { Log.w(TAG, "widget refresh failed: ${it.message}") }
            }
        }

        private suspend fun updateAll(context: Context) {
            val manager = AppWidgetManager.getInstance(context)
            val ids = manager.getAppWidgetIds(ComponentName(context, RemoteMonitorWidgetProvider::class.java))
            if (ids.isEmpty()) return

            val settings = readSettings()
            val summary = loadSummary(settings)
            val views = buildViews(
                context = context,
                enabled = settings?.remoteMonitorWidgetEnabled == true,
                configured = settings != null && remoteMonitorStatusUrl(settings.remoteMonitorHost, settings.remoteMonitorPort) != null,
                summary = summary,
            )
            ids.forEach { manager.updateAppWidget(it, views) }
        }

        private suspend fun loadSummary(settings: AppSettings?): RemoteMonitorSummary? {
            if (settings == null || !settings.remoteMonitorWidgetEnabled) return null
            val baseUrl = remoteMonitorStatusUrl(settings.remoteMonitorHost, settings.remoteMonitorPort) ?: return null
            return runCatching {
                fetchRemoteMonitorSummary("${baseUrl}api/status", READ_TIMEOUT_MS)
            }.getOrNull()
        }

        private fun readSettings(): AppSettings? =
            runCatching { AppGraph.requireContainer().settingsRepository.current }.getOrNull()

        private fun buildViews(
            context: Context,
            enabled: Boolean,
            configured: Boolean,
            summary: RemoteMonitorSummary?,
        ): RemoteViews {
            val views = RemoteViews(context.packageName, R.layout.widget_remote_monitor)
            views.setOnClickPendingIntent(R.id.widget_root, openAppIntent(context))

            when {
                !enabled -> {
                    applyIdle(views, "小部件已关闭", "在设置 → 设备监控中开启", neutralColor())
                }

                !configured -> {
                    applyIdle(views, "未设置监控目标", "点按填写对方的 IP 与端口", neutralColor())
                }

                summary == null -> {
                    applyIdle(views, "连接中断", "点按打开设备监控", failedColor())
                }

                else -> {
                    views.setTextViewText(R.id.widget_state, summary.stateLabel)
                    views.setTextColor(R.id.widget_state, toneColor(summary.tone))
                    views.setTextColor(R.id.widget_dot, toneColor(summary.tone))
                    views.setTextViewText(R.id.widget_subtitle, subtitleOf(summary))
                    views.setViewVisibility(R.id.widget_elapsed, View.VISIBLE)
                    // 用快照里的已运行时长反推计时起点，之后由 Chronometer 本地走时。
                    views.setChronometer(
                        R.id.widget_elapsed,
                        SystemClock.elapsedRealtime() - summary.elapsedMs,
                        null,
                        summary.running,
                    )
                }
            }
            return views
        }

        /** 关闭 / 未配置 / 断线时统一收起时长，只留状态与提示。 */
        private fun applyIdle(views: RemoteViews, state: String, hint: String, color: Int) {
            views.setTextViewText(R.id.widget_state, state)
            views.setTextColor(R.id.widget_state, color)
            views.setTextColor(R.id.widget_dot, color)
            views.setTextViewText(R.id.widget_subtitle, hint)
            views.setViewVisibility(R.id.widget_elapsed, View.GONE)
        }

        private fun subtitleOf(summary: RemoteMonitorSummary): String =
            listOf(summary.scriptName, summary.loopText)
                .filter { it.isNotBlank() }
                .joinToString(" · ")
                .ifBlank { "点按查看设备监控" }

        private fun openAppIntent(context: Context): PendingIntent {
            val intent = Intent(context, MainActivity::class.java).apply {
                action = Intent.ACTION_MAIN
                addCategory(Intent.CATEGORY_LAUNCHER)
                putExtra(MainActivity.EXTRA_DESTINATION, "monitor")
                flags = Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TOP
            }
            return PendingIntent.getActivity(
                context,
                REQUEST_OPEN,
                intent,
                PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE,
            )
        }

        private fun alarmIntent(context: Context): PendingIntent {
            val intent = Intent(context, RemoteMonitorWidgetProvider::class.java)
                .setAction(ACTION_REFRESH)
            return PendingIntent.getBroadcast(
                context,
                REQUEST_ALARM,
                intent,
                PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE,
            )
        }

        private fun toneColor(tone: RemoteTone): Int = when (tone) {
            RemoteTone.ACTIVE -> Color.parseColor("#34C759")
            RemoteTone.PAUSED -> Color.parseColor("#FF9F0A")
            RemoteTone.SUCCESS -> Color.parseColor("#34C759")
            RemoteTone.FAILED -> failedColor()
            RemoteTone.STOPPED, RemoteTone.NEUTRAL -> neutralColor()
        }

        private fun failedColor(): Int = Color.parseColor("#FF3B30")

        private fun neutralColor(): Int = Color.parseColor("#8E8E93")
    }
}
