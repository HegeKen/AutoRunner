package cn.helilab.autorunner.overlay

import android.annotation.SuppressLint
import android.content.Context
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.Paint
import android.graphics.Path
import android.graphics.PixelFormat
import android.graphics.RectF
import android.os.Build
import android.os.Handler
import android.os.Looper
import android.os.SystemClock
import android.util.Log
import android.util.TypedValue
import android.view.Gravity
import android.view.MotionEvent
import android.view.View
import android.view.WindowManager
import cn.helilab.autorunner.AutoRunnerApplication
import cn.helilab.autorunner.notification.IdleMediaState
import java.util.concurrent.CountDownLatch
import java.util.concurrent.TimeUnit
import kotlin.math.roundToInt

/** 黑屏挂机层上可点按的媒体动作。 */
internal enum class IdleMediaAction {
    PREVIOUS,
    TOGGLE_PLAY_PAUSE,
    NEXT,
}

/** 滚动文字块内按钮行在屏幕上的位置（像素，含状态栏 / 刘海坐标系）。 */
internal data class IdleActionBounds(val left: Float, val top: Float)

/**
 * 黑屏挂机层的媒体控制按钮窗口。
 *
 * 黑屏层本身是 `FLAG_NOT_TOUCHABLE` 的（触摸必须穿透给下层游戏），因此按钮
 * 不能画在那一层里。这里单独添加一个**只有按钮大小**的可触摸窗口，并让它跟着
 * 滚动文字块移动：触摸落在按钮窗口之外时，`FLAG_NOT_TOUCH_MODAL` 保证事件
 * 继续投递给下层游戏。
 *
 * 但按钮矩形本身仍会截获注入的点击（InputDispatcher 一旦选中本窗口，即使
 * 视图不消费也不会再下传），因此脚本注入期间由 [IdleInjectionPassthrough]
 * 通过 [setTouchable] 把窗口临时设为不可触摸，注入结束后恢复真实手指可点。
 *
 * 窗口在「本次挂机期间播放过音乐」时由 [IdleScreenOverlay] 添加；暂停后保留，
 * 会话彻底消失后立即移除。
 */
internal class IdleMediaControlWindow(
    private val context: Context,
    private val windowManager: WindowManager?,
    private val windowType: Int,
    private val onAction: (IdleMediaAction) -> Unit,
) {

    private var view: IdleMediaControlView? = null

    private var layoutParams: WindowManager.LayoutParams? = null

    /** 最近一次由滚动文字块报告的位置；窗口尚未添加时先缓存。 */
    private var pendingX = Int.MIN_VALUE

    private var pendingY = Int.MIN_VALUE

    val isShowing: Boolean get() = view != null

    /** 添加按钮窗口并更新当前播放状态。 */
    fun show(state: IdleMediaState) {
        val existing = view
        if (existing != null) {
            existing.state = state
            return
        }
        val manager = windowManager ?: return
        val control = IdleMediaControlView(context, onAction).apply { this.state = state }
        val params = buildLayoutParams().apply {
            // 首次布局完成前可能还拿不到文字块位置：先放到屏幕外，等下一帧
            // moveTo() 再移入可视区，避免按钮先在左上角闪一下。
            val metrics = context.resources.displayMetrics
            x = if (pendingX != Int.MIN_VALUE) pendingX else metrics.widthPixels
            y = if (pendingY != Int.MIN_VALUE) pendingY else metrics.heightPixels
        }
        runCatching { manager.addView(control, params) }
            .onFailure { error ->
                Log.w(AutoRunnerApplication.TAG, "media control window attach failed", error)
            }
            .onSuccess {
                view = control
                layoutParams = params
            }
    }

    /** 移除按钮窗口；没有添加过时调用也是安全的。 */
    fun hide() {
        val current = view ?: return
        view = null
        layoutParams = null
        runCatching { windowManager?.removeViewImmediate(current) }.onFailure { }
    }

    /** 跟随滚动文字块移动；位置按像素变化逐帧提交。 */
    fun moveTo(bounds: IdleActionBounds) {
        val x = bounds.left.roundToInt()
        val y = bounds.top.roundToInt()
        pendingX = x
        pendingY = y
        val control = view ?: return
        val params = layoutParams ?: return
        if (params.x == x && params.y == y) return
        // 面板本身以 60fps 平滑移动。这里若做 40ms 节流，按钮会以 ~20fps
        // 一跳 2~3px 地追赶面板，视觉上就是按钮相对边框来回抖动；小窗口的
        // updateViewLayout 开销可以接受，必须与面板同帧更新。
        params.x = x
        params.y = y
        runCatching { windowManager?.updateViewLayout(control, params) }.onFailure { }
    }

    /**
     * 切换窗口是否接收触摸。
     *
     * 脚本注入期间必须传 `false`：注入的点击一旦压到按钮矩形，就会被本窗口
     * 消费而不再下传，导致本应发生在下层应用上的操作失效。恢复 `true` 让真实
     * 手指重新可以点按按钮。
     */
    fun setTouchable(touchable: Boolean) {
        val control = view ?: return
        val params = layoutParams ?: return
        val flags = if (touchable) {
            params.flags and WindowManager.LayoutParams.FLAG_NOT_TOUCHABLE.inv()
        } else {
            params.flags or WindowManager.LayoutParams.FLAG_NOT_TOUCHABLE
        }
        if (flags == params.flags) return
        params.flags = flags
        runCatching { windowManager?.updateViewLayout(control, params) }.onFailure { }
    }

    private fun buildLayoutParams(): WindowManager.LayoutParams =
        WindowManager.LayoutParams(
            WindowManager.LayoutParams.WRAP_CONTENT,
            WindowManager.LayoutParams.WRAP_CONTENT,
            windowType,
            // NOT_TOUCH_MODAL 是黑屏挂机可用性的关键：窗口矩形之外的触摸
            // 继续投递给下层的游戏窗口，只有按钮本身会消费事件。
            WindowManager.LayoutParams.FLAG_NOT_FOCUSABLE or
                WindowManager.LayoutParams.FLAG_NOT_TOUCH_MODAL or
                WindowManager.LayoutParams.FLAG_LAYOUT_IN_SCREEN or
                WindowManager.LayoutParams.FLAG_LAYOUT_NO_LIMITS or
                WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON,
            PixelFormat.TRANSLUCENT,
        ).apply {
            gravity = Gravity.TOP or Gravity.START
            layoutInDisplayCutoutMode = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R) {
                WindowManager.LayoutParams.LAYOUT_IN_DISPLAY_CUTOUT_MODE_ALWAYS
            } else {
                WindowManager.LayoutParams.LAYOUT_IN_DISPLAY_CUTOUT_MODE_SHORT_EDGES
            }
        }
}

/**
 * 上一首 / 播放暂停 / 下一首三个圆形按钮。
 *
 * 背景透明，只绘制按钮本身；按下时高亮，播放器不支持的动作用低透明度表示。
 * 视图尺寸固定，[IdleMediaControlWindow] 直接把它作为一个贴合按钮行的窗口。
 */
@SuppressLint("ViewConstructor")
internal class IdleMediaControlView(
    context: Context,
    private val onAction: (IdleMediaAction) -> Unit,
) : View(context) {

    var state: IdleMediaState? = null
        set(value) {
            field = value
            syncProgressTicker()
            invalidate()
        }

    private val buttonSize = dp(BUTTON_SIZE_DP)

    private val gap = dp(GAP_DP)

    private val contentWidth = buttonSize * BUTTON_COUNT + gap * (BUTTON_COUNT - 1)

    private var pressedIndex = -1

    private val backgroundPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        color = Color.argb(222, 26, 26, 26)
        style = Paint.Style.FILL
    }

    private val pressedPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        color = Color.argb(240, 68, 68, 68)
        style = Paint.Style.FILL
    }

    private val borderPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        color = Color.argb(64, 255, 255, 255)
        style = Paint.Style.STROKE
        strokeWidth = dp(1f)
    }

    /** 播放进度圆环的底槽：暂停按钮内侧一圈极淡的白线。 */
    private val progressTrackPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        color = Color.argb(40, 255, 255, 255)
        style = Paint.Style.STROKE
        strokeCap = Paint.Cap.ROUND
        strokeWidth = dp(2f)
    }

    /** 播放进度圆环：运行中为青色，暂停后变暗，提示进度已停表。 */
    private val progressArcPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        color = Color.argb(235, 96, 210, 255)
        style = Paint.Style.STROKE
        strokeCap = Paint.Cap.ROUND
        strokeWidth = dp(2f)
    }

    private val progressRect = RectF()

    /**
     * 播放中每秒刷新一次进度圆环。
     *
     * `PlaybackState.position` 只在状态变化时更新，圆环本身需要按时间插值；
     * 每秒重绘一次对小尺寸视图足够平滑，也不会像逐帧重绘那样耗电。
     */
    private val progressTicker = object : Runnable {
        override fun run() {
            if (!isAttachedToWindow) return
            invalidate()
            if (shouldTickProgress()) postDelayed(this, PROGRESS_TICK_MS)
        }
    }

    private val iconPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        color = Color.argb(238, 245, 245, 245)
        style = Paint.Style.FILL
    }

    private val disabledIconPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        color = Color.argb(76, 220, 220, 220)
        style = Paint.Style.FILL
    }

    private val iconPath = Path()

    private val centerY = (buttonSize / 2f)

    override fun onMeasure(widthMeasureSpec: Int, heightMeasureSpec: Int) {
        // 窗口用 WRAP_CONTENT：尺寸完全由三个按钮决定。
        setMeasuredDimension(contentWidth.roundToInt(), buttonSize.roundToInt())
    }

    override fun onAttachedToWindow() {
        super.onAttachedToWindow()
        syncProgressTicker()
    }

    override fun onDetachedFromWindow() {
        removeCallbacks(progressTicker)
        super.onDetachedFromWindow()
    }

    /** 只有「有确定时长且正在播放」时才需要持续重绘进度圆环。 */
    private fun shouldTickProgress(): Boolean {
        val playback = state ?: return false
        return playback.isPlaying && playback.hasProgress
    }

    private fun syncProgressTicker() {
        removeCallbacks(progressTicker)
        if (isAttachedToWindow && shouldTickProgress()) {
            postDelayed(progressTicker, PROGRESS_TICK_MS)
        }
    }

    override fun onDraw(canvas: Canvas) {
        super.onDraw(canvas)
        val playback = state
        for (index in 0 until BUTTON_COUNT) {
            val left = index * (buttonSize + gap)
            val centerX = left + buttonSize / 2f
            val enabled = isEnabled(index, playback)
            val fill = if (index == pressedIndex) pressedPaint else backgroundPaint
            val icon = if (enabled) iconPaint else disabledIconPaint
            canvas.drawCircle(centerX, centerY, buttonSize / 2f, fill)
            canvas.drawCircle(centerX, centerY, buttonSize / 2f - dp(0.5f), borderPaint)
            when (index) {
                INDEX_PREVIOUS -> drawSkipIcon(canvas, centerX, centerY, previous = true, paint = icon)
                INDEX_TOGGLE -> {
                    playback?.let { drawProgressRing(canvas, centerX, centerY, it) }
                    if (playback?.isPlaying == true) {
                        drawPauseIcon(canvas, centerX, centerY, icon)
                    } else {
                        drawPlayIcon(canvas, centerX, centerY, icon)
                    }
                }

                INDEX_NEXT -> drawSkipIcon(canvas, centerX, centerY, previous = false, paint = icon)
            }
        }
    }

    /**
     * 在播放 / 暂停按钮外围绘制播放进度圆环。
     *
     * 圆环放在按钮边框内侧，从 12 点方向顺时针增长；没有确定时长（直播 /
     * 元数据缺失）时只保留普通边框。
     */
    private fun drawProgressRing(
        canvas: Canvas,
        centerX: Float,
        centerY: Float,
        playback: IdleMediaState,
    ) {
        if (!playback.hasProgress) return
        val radius = buttonSize / 2f - dp(2.8f)
        progressRect.set(centerX - radius, centerY - radius, centerX + radius, centerY + radius)
        canvas.drawArc(progressRect, -90f, 360f, false, progressTrackPaint)
        val ratio = playback.progressFractionAt(SystemClock.elapsedRealtime())
        if (ratio <= 0f) return
        progressArcPaint.color = if (playback.isPlaying) {
            Color.argb(235, 96, 210, 255)
        } else {
            Color.argb(120, 150, 205, 255)
        }
        canvas.drawArc(progressRect, -90f, 360f * ratio, false, progressArcPaint)
    }

    override fun onTouchEvent(event: MotionEvent): Boolean {
        // 注入期间到达本窗口的触摸一律视为脚本输入：窗口本应已让出触摸，
        // 这里兜底处理标志尚未生效的瞬间，避免脚本误触控制按钮。
        if (IdleInjectionPassthrough.isHolding) {
            pressedIndex = -1
            invalidate()
            return false
        }
        val index = buttonAt(event.x, event.y)
        when (event.actionMasked) {
            MotionEvent.ACTION_DOWN -> {
                if (index < 0) return false
                pressedIndex = index
                parent?.requestDisallowInterceptTouchEvent(true)
                invalidate()
                return true
            }

            MotionEvent.ACTION_MOVE -> {
                val next = buttonAt(event.x, event.y)
                if (next != pressedIndex) {
                    pressedIndex = next
                    invalidate()
                }
                return true
            }

            MotionEvent.ACTION_UP -> {
                val pressed = pressedIndex
                pressedIndex = -1
                invalidate()
                if (pressed >= 0 && pressed == index && isEnabled(pressed, state)) {
                    performClick()
                    onAction(actionOf(pressed))
                }
                return true
            }

            MotionEvent.ACTION_CANCEL -> {
                pressedIndex = -1
                invalidate()
                return true
            }
        }
        return super.onTouchEvent(event)
    }

    override fun performClick(): Boolean {
        super.performClick()
        return true
    }

    private fun buttonAt(x: Float, y: Float): Int {
        if (y < 0f || y > buttonSize) return -1
        for (index in 0 until BUTTON_COUNT) {
            val left = index * (buttonSize + gap)
            if (x >= left && x <= left + buttonSize) return index
        }
        return -1
    }

    private fun isEnabled(index: Int, playback: IdleMediaState?): Boolean {
        if (playback == null) return false
        return when (index) {
            INDEX_PREVIOUS -> playback.canSkipPrevious
            INDEX_TOGGLE -> playback.canTogglePlayPause
            INDEX_NEXT -> playback.canSkipNext
            else -> false
        }
    }

    private fun actionOf(index: Int): IdleMediaAction = when (index) {
        INDEX_PREVIOUS -> IdleMediaAction.PREVIOUS
        INDEX_TOGGLE -> IdleMediaAction.TOGGLE_PLAY_PAUSE
        else -> IdleMediaAction.NEXT
    }

    private fun drawPlayIcon(canvas: Canvas, centerX: Float, centerY: Float, paint: Paint) {
        val size = dp(14f)
        iconPath.reset()
        iconPath.moveTo(centerX - size * 0.34f, centerY - size * 0.5f)
        iconPath.lineTo(centerX + size * 0.52f, centerY)
        iconPath.lineTo(centerX - size * 0.34f, centerY + size * 0.5f)
        iconPath.close()
        canvas.drawPath(iconPath, paint)
    }

    private fun drawPauseIcon(canvas: Canvas, centerX: Float, centerY: Float, paint: Paint) {
        val height = dp(15f)
        val barWidth = dp(3.5f)
        val halfGap = dp(2.5f)
        canvas.drawRect(
            centerX - halfGap - barWidth,
            centerY - height / 2f,
            centerX - halfGap,
            centerY + height / 2f,
            paint,
        )
        canvas.drawRect(
            centerX + halfGap,
            centerY - height / 2f,
            centerX + halfGap + barWidth,
            centerY + height / 2f,
            paint,
        )
    }

    private fun drawSkipIcon(
        canvas: Canvas,
        centerX: Float,
        centerY: Float,
        previous: Boolean,
        paint: Paint,
    ) {
        val size = dp(13f)
        // previous=true 时整组图形沿 x 轴镜像，箭头朝左。
        val direction = if (previous) -1f else 1f
        val half = size / 2f
        iconPath.reset()
        // 双三角：第一个三角从 -0.56 指到 -0.06，第二个从 -0.14 指到 +0.36。
        iconPath.moveTo(centerX - direction * size * 0.56f, centerY - half)
        iconPath.lineTo(centerX - direction * size * 0.06f, centerY)
        iconPath.lineTo(centerX - direction * size * 0.56f, centerY + half)
        iconPath.close()
        iconPath.moveTo(centerX - direction * size * 0.14f, centerY - half)
        iconPath.lineTo(centerX + direction * size * 0.36f, centerY)
        iconPath.lineTo(centerX - direction * size * 0.14f, centerY + half)
        iconPath.close()
        canvas.drawPath(iconPath, paint)
        // 末尾竖条：⏮ / ⏭ 的「到列表首 / 尾」标记。
        val barCenter = centerX + direction * size * 0.5f
        canvas.drawRect(
            barCenter - size * 0.06f,
            centerY - half,
            barCenter + size * 0.06f,
            centerY + half,
            paint,
        )
    }

    private fun dp(value: Float): Float =
        TypedValue.applyDimension(TypedValue.COMPLEX_UNIT_DIP, value, resources.displayMetrics)

    companion object {
        /** 单个按钮直径（dp）。 */
        const val BUTTON_SIZE_DP = 44f

        /** 按钮间距（dp）。 */
        const val GAP_DP = 8f

        /** 按钮数量：上一首 / 播放暂停 / 下一首。 */
        const val BUTTON_COUNT = 3

        /** 按钮行总宽度（dp），滚动文字块据此为按钮预留位置。 */
        const val WIDTH_DP = BUTTON_SIZE_DP * BUTTON_COUNT + GAP_DP * (BUTTON_COUNT - 1)

        /** 按钮行高度（dp）。 */
        const val HEIGHT_DP = BUTTON_SIZE_DP

        private const val INDEX_PREVIOUS = 0
        private const val INDEX_TOGGLE = 1
        private const val INDEX_NEXT = 2

        /** 播放进度圆环的重绘间隔；进度环尺寸很小，一秒一跳足够。 */
        private const val PROGRESS_TICK_MS = 1_000L
    }
}

/**
 * 脚本注入期间的触摸让行开关（进程内单例）。
 *
 * 黑屏层的媒体按钮与任务控制按钮窗口是可触摸的悬浮层，注入的点击只要落在
 * 按钮矩形上就会被它们消费，无法穿透到下层应用。两条注入路径（无障碍
 * `dispatchGesture` 与 Root `input`）在注入前调用 [beginInjection]，把按钮窗口
 * 临时设为不可触摸，注入完成后调用 [endInjection] 恢复，真实手指仍可点按按钮。
 *
 * 「完成」由注入路径回执，而不是按固定时长猜：
 * * 无障碍 `dispatchGesture` 在手势回调返回后结束；
 * * Root 文件桥由守护进程执行完命令后回写序号（`root_input.ack`）；
 * * `su -c input` 本身会阻塞到注入完成。
 * 只有不认识回执的旧版守护进程才退回 [holdForInjection] 的固定时长让行。
 *
 * 重叠注入用计数管理，任意一段注入未结束都不会提前恢复；[bind] 由
 * [IdleScreenOverlay] 在显示期间登记，黑屏层收起后不再有窗口需要让行。
 */
internal object IdleInjectionPassthrough {

    /** 收到完成回执后的短暂余量，等输入系统把这一串事件的派发收尾。 */
    private const val SETTLE_MARGIN_MS = 180L

    /** 旧版守护进程的固定让行余量：覆盖文件桥轮询与 `input` 进程启动开销。 */
    private const val LEGACY_HOLD_MARGIN_MS = 900L

    /** 回执丢失时的兜底上限，避免按钮窗口永久不可点。 */
    private const val MAX_HOLD_MS = 15_000L

    /** 子线程调用 [beginInjection] 时等待主线程应用标志的上限。 */
    private const val MAIN_THREAD_TIMEOUT_MS = 2_000L

    private val mainHandler = Handler(Looper.getMainLooper())

    /** 当前黑屏层登记的回调；黑屏层同一时刻只会有一个。 */
    private var listener: ((Boolean) -> Unit)? = null

    /** 尚未收到完成回执的注入数量。 */
    private var activeInjections = 0

    /** 按钮窗口当前是否已让出触摸。 */
    private var holding = false

    /** 是否正处于脚本注入期间；按钮视图用它兜底过滤注入事件。 */
    val isHolding: Boolean get() = holding

    /** 回执之后延迟恢复触摸。 */
    private val settleRunnable = Runnable {
        if (activeInjections == 0) applyHolding(false)
    }

    /** 兜底：任何一段注入的回执都没到达时强制恢复。 */
    private val expireRunnable = Runnable {
        activeInjections = 0
        applyHolding(false)
    }

    /** 登记 / 撤销黑屏层的回调；登记时同步一次当前状态，避免新窗口带着旧标志出现。 */
    fun bind(callback: ((Boolean) -> Unit)?) {
        if (Looper.myLooper() == Looper.getMainLooper()) {
            applyBind(callback)
        } else {
            mainHandler.post { applyBind(callback) }
        }
    }

    /** 身份比较后再撤销，避免误清掉后来登记的回调。 */
    fun unbind(callback: (Boolean) -> Unit) {
        mainHandler.post {
            if (listener === callback) listener = null
        }
    }

    /**
     * 标记一段注入开始，按钮窗口立即让出触摸。
     *
     * 在子线程调用时会阻塞到主线程完成 `updateViewLayout`（同步 binder），
     * 保证注入的第一个事件到达前 WMS 已经应用 `FLAG_NOT_TOUCHABLE`。
     */
    fun beginInjection() {
        if (Looper.myLooper() == Looper.getMainLooper()) {
            applyBegin()
        } else {
            val latch = CountDownLatch(1)
            mainHandler.post {
                applyBegin()
                latch.countDown()
            }
            runCatching { latch.await(MAIN_THREAD_TIMEOUT_MS, TimeUnit.MILLISECONDS) }.onFailure { }
        }
    }

    /** 一段注入的触摸流已经结束：等 [SETTLE_MARGIN_MS] 后恢复触摸。 */
    fun endInjection() {
        mainHandler.post {
            if (activeInjections > 0) activeInjections--
            if (activeInjections == 0) {
                mainHandler.removeCallbacks(expireRunnable)
                mainHandler.removeCallbacks(settleRunnable)
                mainHandler.postDelayed(settleRunnable, SETTLE_MARGIN_MS)
            }
        }
    }

    /**
     * 旧版 Root 守护进程没有完成回执时的兼容让行：固定「动作时长 + 余量」。
     */
    fun holdForInjection(actionDurationMs: Long) {
        beginInjection()
        mainHandler.postDelayed(
            { endInjection() },
            actionDurationMs.coerceAtLeast(0L) + LEGACY_HOLD_MARGIN_MS,
        )
    }

    private fun applyBind(callback: ((Boolean) -> Unit)?) {
        listener = callback
        callback?.invoke(holding)
    }

    private fun applyBegin() {
        activeInjections++
        mainHandler.removeCallbacks(settleRunnable)
        mainHandler.removeCallbacks(expireRunnable)
        mainHandler.postDelayed(expireRunnable, MAX_HOLD_MS)
        applyHolding(true)
    }

    private fun applyHolding(value: Boolean) {
        if (holding == value) return
        holding = value
        listener?.invoke(value)
    }
}
