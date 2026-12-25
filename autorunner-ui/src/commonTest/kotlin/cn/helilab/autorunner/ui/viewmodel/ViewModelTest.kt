package cn.helilab.autorunner.ui.viewmodel

import cn.helilab.autorunner.core.di.AppContainer
import cn.helilab.autorunner.core.di.AutoRunnerCore
import cn.helilab.autorunner.core.platform.ActionResult
import cn.helilab.autorunner.core.model.ActionStep
import cn.helilab.autorunner.core.model.CoordinateSpace
import cn.helilab.autorunner.core.model.ExecutionMode
import cn.helilab.autorunner.core.model.GamepadButton
import cn.helilab.autorunner.core.model.ScreenMetrics
import cn.helilab.autorunner.core.model.ScriptModel
import cn.helilab.autorunner.core.model.TapStep
import cn.helilab.autorunner.core.platform.AccessibilityController
import cn.helilab.autorunner.core.platform.PlatformServices
import cn.helilab.autorunner.core.serialization.ArScriptCodec
import cn.helilab.autorunner.core.storage.InMemoryKeyValueStore
import cn.helilab.autorunner.core.storage.InMemoryScriptStorage
import cn.helilab.autorunner.ui.format.IntervalUnit
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.test.TestScope
import kotlinx.coroutines.test.UnconfinedTestDispatcher
import kotlinx.coroutines.test.advanceUntilIdle
import kotlinx.coroutines.test.runCurrent
import kotlinx.coroutines.test.runTest
import kotlin.test.AfterTest
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertNotNull
import kotlin.test.assertNull
import kotlin.test.assertTrue

/**
 * ViewModel 层测试。
 *
 * 正因为共享的 `PlatformServices` 定位器，测试无需真机也能进行：
 * 测试注册一个假的 [AccessibilityController] 和内存脚本存储，
 * 然后驱动 Compose 页面所用的同一批 ViewModel。
 */
@OptIn(ExperimentalCoroutinesApi::class)
class ViewModelTest {

    private class FakeAccessibilityController(
        override var isConnected: Boolean = true,
    ) : AccessibilityController {
        val dispatched = mutableListOf<ActionStep>()

        override val supportsGestures: Boolean = true

        override val screenMetrics: ScreenMetrics = ScreenMetrics(1080, 2400, 2.75f)

        override fun refreshScreenMetrics(): ScreenMetrics = screenMetrics

        override suspend fun perform(step: ActionStep): ActionResult {
            if (!isConnected) return ActionResult.Failure("无障碍服务未连接", recoverable = true)
            dispatched += step
            return ActionResult.Success
        }

        override fun cancelPendingGestures() = Unit
    }

    /**
     * 构建一个作用域在测试调度器上立即运行的容器。
     *
     * ViewModel 会在应用生命周期内维持长生命周期的收集器，因此容器
     * 需要自己的作用域，而不是挂在测试 job 上（那将永远不会空闲）。
     */
    private fun TestScope.container(controller: AccessibilityController): AppContainer {
        PlatformServices.reset()
        PlatformServices.accessibilityController = controller
        val container = AutoRunnerCore.createContainer(
            scope = CoroutineScope(UnconfinedTestDispatcher(testScheduler)),
            scriptStorage = InMemoryScriptStorage(),
            keyValueStore = InMemoryKeyValueStore(),
            // Unconfined 让仓储的 IO 跑在测试调度器上。
            repositoryDispatcher = Dispatchers.Unconfined,
        )
        PlatformServices.reset()
        return container
    }

    @AfterTest
    fun tearDown() = PlatformServices.reset()

    // ------------------------------------------------------------------ 编辑器

    @Test
    fun editorBuildsAndStoresAScript() = runTest {
        val container = container(FakeAccessibilityController())
        val editor = ScriptEditorViewModel(container)

        editor.load(null)
        editor.setName("登录流程")
        editor.addStep(TapStep(100f, 200f))
        editor.addStep(TapStep(300f, 400f))
        editor.setRepeatCount(5)
        advanceUntilIdle()

        assertEquals(2, editor.flow.value.size)
        assertEquals(ExecutionMode.REPEAT, editor.execution.value.mode)
        assertEquals(5, editor.execution.value.repeatCount)
        assertTrue(editor.dirty.value)
        assertTrue(editor.validation.value.isValid)

        var savedId: String? = null
        editor.save { savedId = it.id }
        advanceUntilIdle()

        val record = container.scriptRepository.load(savedId!!)
        assertNotNull(record)
        assertEquals("登录流程", record.name)
        assertEquals(2, record.stepCount)
        assertFalse(editor.dirty.value)

        // device 块来自无障碍控制器上报的屏幕尺寸。
        assertEquals(1080, record.script.info.device.width)
        assertEquals(2400, record.script.info.device.height)
    }

    @Test
    fun editorReordersDuplicatesAndRemovesSteps() = runTest {
        val container = container(FakeAccessibilityController())
        val editor = ScriptEditorViewModel(container)
        editor.load(null)
        editor.addStep(TapStep(1f, 1f))
        editor.addStep(TapStep(2f, 2f))
        editor.addStep(TapStep(3f, 3f))

        editor.moveStep(2, 0)
        assertEquals(listOf(3f, 1f, 2f), editor.flow.value.map { (it as TapStep).x })

        editor.duplicateStep(0)
        assertEquals(4, editor.flow.value.size)
        // 默认插在原动作正下方。
        assertEquals(listOf(3f, 3f, 1f, 2f), editor.flow.value.map { (it as TapStep).x })

        editor.removeStep(1)
        assertEquals(listOf(3f, 1f, 2f), editor.flow.value.map { (it as TapStep).x })

        // 复制到末尾：副本追加到最后，选中项跟随到末尾。
        editor.duplicateStep(0, atEnd = true)
        assertEquals(4, editor.flow.value.size)
        assertEquals(listOf(3f, 1f, 2f, 3f), editor.flow.value.map { (it as TapStep).x })
        assertEquals(3, editor.selectedIndex.value)

        editor.removeStep(3)
        assertEquals(3, editor.flow.value.size)
        assertEquals(listOf(3f, 1f, 2f), editor.flow.value.map { (it as TapStep).x })
    }

    @Test
    fun editorConvertsBetweenAbsoluteAndNormalisedCoordinates() = runTest {
        val container = container(FakeAccessibilityController())
        val editor = ScriptEditorViewModel(container)
        editor.load(null)
        editor.addStep(TapStep(540f, 1200f))

        editor.toggleCoordinateSpace()
        assertEquals(CoordinateSpace.NORMALIZED, editor.coordinateSpace.value)
        val normalised = editor.currentScript.flow.single() as TapStep
        assertEquals(0.5f, normalised.x)
        assertEquals(0.5f, normalised.y)

        editor.toggleCoordinateSpace()
        assertEquals(CoordinateSpace.ABSOLUTE, editor.coordinateSpace.value)
    }

    @Test
    fun editorReportsValidationErrorsInline() = runTest {
        val container = container(FakeAccessibilityController())
        val editor = ScriptEditorViewModel(container)
        editor.load(null)
        advanceUntilIdle()

        // 还没有任何动作。
        assertFalse(editor.validation.value.isValid)
        assertTrue(editor.validation.value.errors.any { it.code == "empty_flow" })

        editor.addStep(TapStep(1f, 1f, duration = 0L))
        advanceUntilIdle()
        assertTrue(editor.validation.value.errors.any { it.code == "non_positive_duration" })
    }

    @Test
    fun editorAdoptsTheLoadedIntervalUnitAndAcceptsASelectedOne() = runTest {
        val container = container(FakeAccessibilityController())
        val record = container.scriptRepository.save(
            null,
            ScriptModel(
                execution = cn.helilab.autorunner.core.model.ExecutionConfig(
                    mode = ExecutionMode.REPEAT,
                    repeatCount = 0,
                    intervalMs = 14 * 60_000L,
                ),
                flow = listOf(TapStep(1f, 1f)),
            ),
        )
        advanceUntilIdle()

        val editor = ScriptEditorViewModel(container)
        editor.load(record.id)
        advanceUntilIdle()

        // 840000ms 是整分钟，默认按「分钟」展示。
        assertEquals(IntervalUnit.MINUTES, editor.intervalUnit.value)

        editor.setIntervalUnit(IntervalUnit.SECONDS)
        assertEquals(IntervalUnit.SECONDS, editor.intervalUnit.value)
    }

    // --------------------------------------------------------------- 执行

    @Test
    fun executionPanelRunsTheSelectedScriptToCompletion() = runTest {
        val controller = FakeAccessibilityController()
        val container = container(controller)
        val record = container.scriptRepository.save(
            null,
            ScriptModel(flow = listOf(TapStep(10f, 10f), TapStep(20f, 20f))),
        )
        advanceUntilIdle()

        val execution = ExecutionViewModel(container)
        execution.refreshScripts()
        advanceUntilIdle()
        execution.selectScript(record.id)
        advanceUntilIdle()

        execution.setRepeatCount(3)
        assertEquals(ExecutionMode.REPEAT, execution.mode.value)
        assertEquals(3, execution.buildConfig().repeatCount)

        execution.start(record.id)
        advanceUntilIdle()

        assertEquals(6, controller.dispatched.size)
        assertFalse(execution.isRunning)
        assertNotNull(execution.lastReport.value)
        assertEquals(3, execution.lastReport.value!!.completedLoops)
    }

    /**
     * 回归测试：脚本库的 ▶ 直接调用 `start(id)`，因此必须采纳脚本自身的
     * `execution` 块（此处为「重复 20 次」）——过去它会被忽略，
     * 任务只运行一次。
     */
    @Test
    fun startingAScriptFromTheLibraryAdoptsItsStoredRepeatConfig() = runTest {
        val controller = FakeAccessibilityController()
        val container = container(controller)
        val record = container.scriptRepository.save(
            null,
            ScriptModel(
                execution = cn.helilab.autorunner.core.model.ExecutionConfig(
                    mode = ExecutionMode.REPEAT,
                    repeatCount = 20,
                    intervalMs = 1_000,
                ),
                flow = listOf(TapStep(1f, 1f)),
            ),
        )
        advanceUntilIdle()

        val execution = ExecutionViewModel(container)
        execution.refreshScripts()
        advanceUntilIdle()

        execution.start(record.id)
        advanceUntilIdle()

        val report = execution.lastReport.value
        assertNotNull(report)
        assertEquals(20, report.totalLoops)
        assertEquals(20, report.completedLoops)
        assertEquals(20, controller.dispatched.size)
    }

    @Test
    fun aPanelTweakIsNotOverwrittenWhenRestartingTheSameScript() = runTest {
        val controller = FakeAccessibilityController()
        val container = container(controller)
        val record = container.scriptRepository.save(
            null,
            ScriptModel(
                execution = cn.helilab.autorunner.core.model.ExecutionConfig(
                    mode = ExecutionMode.REPEAT,
                    repeatCount = 20,
                ),
                flow = listOf(TapStep(1f, 1f)),
            ),
        )
        advanceUntilIdle()

        val execution = ExecutionViewModel(container)
        execution.refreshScripts()
        advanceUntilIdle()
        execution.selectScript(record.id)
        advanceUntilIdle()

        // 用户在面板中把运行次数收窄为 3 次循环。
        execution.setRepeatCount(3)
        execution.start(record.id)
        advanceUntilIdle()

        assertEquals(3, execution.lastReport.value?.totalLoops)
    }

    /** 已开始的运行不得用对话框打断用户。 */
    @Test
    fun startingARunDoesNotShowADialog() = runTest {
        val controller = FakeAccessibilityController()
        val container = container(controller)
        val record = container.scriptRepository.save(
            null,
            ScriptModel(
                execution = cn.helilab.autorunner.core.model.ExecutionConfig(
                    mode = ExecutionMode.REPEAT,
                    repeatCount = 5,
                    intervalMs = 10_000,
                ),
                flow = listOf(TapStep(1f, 1f)),
            ),
        )
        advanceUntilIdle()

        val execution = ExecutionViewModel(container)
        execution.refreshScripts()
        advanceUntilIdle()

        execution.start(record.id)
        runCurrent()
        assertNull(execution.message.value, "starting a run must not pop a dialog")
        assertTrue(execution.isRunning)

        execution.stop()
        advanceUntilIdle()
    }

    @Test
    fun executionRefusesToRunWithoutTheAccessibilityService() = runTest {
        val controller = FakeAccessibilityController(isConnected = false)
        val container = container(controller)
        val record = container.scriptRepository.save(null, ScriptModel(flow = listOf(TapStep(1f, 1f))))
        advanceUntilIdle()

        val execution = ExecutionViewModel(container)
        execution.refreshScripts()
        advanceUntilIdle()
        execution.start(record.id)
        advanceUntilIdle()

        assertEquals("无障碍服务未连接，无法执行", execution.message.value)
        assertTrue(controller.dispatched.isEmpty())
    }

    @Test
    fun executionAdoptsTheScriptStoredConfiguration() = runTest {
        val container = container(FakeAccessibilityController())
        val record = container.scriptRepository.save(
            null,
            ScriptModel(
                execution = cn.helilab.autorunner.core.model.ExecutionConfig(
                    mode = ExecutionMode.REPEAT,
                    repeatCount = 12,
                    intervalMs = 500,
                ),
                flow = listOf(TapStep(1f, 1f)),
            ),
        )
        advanceUntilIdle()

        val execution = ExecutionViewModel(container)
        execution.refreshScripts()
        advanceUntilIdle()
        execution.selectScript(record.id)
        advanceUntilIdle()

        assertEquals(ExecutionMode.REPEAT, execution.mode.value)
        assertEquals(12, execution.repeatCount.value)
        assertEquals(500L, execution.intervalMs.value)
    }

    // ------------------------------------------------------------- 脚本列表

    @Test
    fun listFiltersImportsAndDeletes() = runTest {
        val container = container(FakeAccessibilityController())
        container.scriptRepository.save(
            null,
            ScriptModel(info = cn.helilab.autorunner.core.model.ScriptInfo(name = "签到"), flow = listOf(TapStep(1f, 1f))),
        )
        container.scriptRepository.save(
            null,
            ScriptModel(info = cn.helilab.autorunner.core.model.ScriptInfo(name = "刷视频"), flow = listOf(TapStep(2f, 2f))),
        )
        advanceUntilIdle()

        val list = ScriptListViewModel(container)
        list.refresh()
        advanceUntilIdle()
        assertEquals(2, list.visibleScripts.value.size)

        list.setQuery("签到")
        assertEquals(1, list.visibleScripts.value.size)
        assertEquals("签到", list.visibleScripts.value.single().name)

        list.setQuery("")

        // 导入一段由编解码器生成的载荷。
        val payload = ArScriptCodec().encode(
            ScriptModel(
                info = cn.helilab.autorunner.core.model.ScriptInfo(name = "导入脚本"),
                flow = listOf(TapStep(3f, 3f)),
            ),
        )
        list.importText(payload, "imported.arscript")
        advanceUntilIdle()
        assertEquals(3, list.visibleScripts.value.size)

        list.delete(list.visibleScripts.value.first { it.name == "签到" }.id)
        advanceUntilIdle()
        assertEquals(2, list.visibleScripts.value.size)
    }

    // ------------------------------------------------------------- 手柄标定

    @Test
    fun calibrationSavesDefaultPressDuration() = runTest {
        val container = container(FakeAccessibilityController())
        val calibration = GamepadCalibrationViewModel(container)
        calibration.ensureLayout(1080f, 2400f)
        advanceUntilIdle()

        // 标定页不再提供时长编辑，保存时按键沿用默认按压时长。
        assertEquals(
            GamepadCalibrationViewModel.DEFAULT_PRESS_DURATION_MS,
            calibration.targets.value.first { it.button == GamepadButton.A }.durationMs,
        )
        calibration.save()
        advanceUntilIdle()

        val mode = container.settingsRepository.current.gamepadMode
        val mappings = container.settingsRepository.current.gamepadMappingsFor(mode)
        assertEquals(GamepadCalibrationViewModel.DEFAULT_PRESS_DURATION_MS, mappings.mappingFor(GamepadButton.A)?.durationMs)
        assertTrue(mappings.mappingFor(GamepadButton.A)?.configured == true)
    }

    @Test
    fun calibrationRelayoutsWhenCanvasOrientationFlips() = runTest {
        val container = container(FakeAccessibilityController())
        val calibration = GamepadCalibrationViewModel(container)

        // 竖屏桌面首次布局。
        calibration.ensureLayout(1080f, 2400f)
        val portrait = calibration.targets.value

        // 画布横竖翻转（标定中「转屏」、进入横屏游戏）后按新方向重铺布局。
        calibration.ensureLayout(2400f, 1080f)
        val landscape = calibration.targets.value
        assertTrue(portrait.isNotEmpty() && landscape.isNotEmpty())
        // 按键默认按屏幕高度的比例落位，横竖翻转后坐标必然整体变化。
        assertTrue(portrait != landscape)

        // 与一块全新横屏画布铺出的布局一致（含已配置坐标的解析路径）。
        val fresh = GamepadCalibrationViewModel(container)
        fresh.ensureLayout(2400f, 1080f)
        assertEquals(fresh.targets.value, landscape)

        // 方向没变时保持幂等，不覆盖用户拖动结果。
        val moved = landscape.first { it.button == GamepadButton.A }
        calibration.moveTarget(moved.id, 10f, 10f)
        calibration.ensureLayout(2400f, 1080f)
        assertTrue(calibration.targets.value.first { it.button == GamepadButton.A }.x > moved.x)
    }

    // --------------------------------------------------------------- 设置

    @Test
    fun settingsWriteThroughToTheRepository() = runTest {
        val container = container(FakeAccessibilityController())
        val settings = SettingsViewModel(container)

        settings.setThemeMode(cn.helilab.autorunner.core.model.ThemeMode.DARK)
        settings.setDefaultRepeatCount(7)
        settings.setDefaultIntervalMs(1500)
        settings.setFailureStrategy(cn.helilab.autorunner.core.model.FailureStrategy.SKIP_ACTION)
        settings.setKeepScreenOn(false)
        settings.setCaptureMultiTouch(false)
        advanceUntilIdle()

        val stored = container.settingsRepository.current
        assertEquals(cn.helilab.autorunner.core.model.ThemeMode.DARK, stored.themeMode)
        assertEquals(7, stored.defaultExecution.repeatCount)
        assertEquals(1500L, stored.defaultExecution.intervalMs)
        assertEquals(cn.helilab.autorunner.core.model.FailureStrategy.SKIP_ACTION, stored.failureStrategy)
        // 该策略同样会镜像进默认执行块。
        assertEquals(
            cn.helilab.autorunner.core.model.FailureStrategy.SKIP_ACTION,
            stored.defaultExecution.failureStrategy,
        )
        assertFalse(stored.keepScreenOnWhileRunning)
        assertFalse(stored.recording.captureMultiTouch)

        settings.resetSettings()
        advanceUntilIdle()
        assertEquals(cn.helilab.autorunner.core.model.AppSettings.Default, container.settingsRepository.current)
    }

    @Test
    fun setAllGamepadDurationsUnifiesEveryMappedButton() = runTest {
        val container = container(FakeAccessibilityController())
        val settings = SettingsViewModel(container)

        settings.setGamepadMapping(GamepadButton.A, 100f, 200f, durationMs = 60L)
        settings.setGamepadMapping(GamepadButton.B, 300f, 400f, durationMs = 300L)
        advanceUntilIdle()

        // 一键统一：全部已映射按键改为同一个时长；低于下限的值被夹取。
        settings.setAllGamepadDurations(260L)
        settings.setAllGamepadDurations(5L)
        advanceUntilIdle()

        val mappings = container.settingsRepository.current.currentGamepadMappings
        assertEquals(20L, mappings.mappingFor(GamepadButton.A)?.durationMs)
        assertEquals(20L, mappings.mappingFor(GamepadButton.B)?.durationMs)
    }

    // ---------------------------------------------------- 平板键盘映射

    private fun AppContainer.keyOf(button: GamepadButton): Int? =
        settingsRepository.current.currentGamepadMappings.buttons
            .firstOrNull { it.button == button }?.keyCode

    @Test
    fun tabletFlagIsExposedOnlyWhenRequested() = runTest {
        val container = container(FakeAccessibilityController())
        assertFalse(SettingsViewModel(container).isTabletDevice)
        assertTrue(SettingsViewModel(container, isTabletDevice = true).isTabletDevice)
    }

    @Test
    fun keyboardBindingIsStoredThenCleared() = runTest {
        val container = container(FakeAccessibilityController())
        val settings = SettingsViewModel(container, isTabletDevice = true)

        settings.setGamepadMapping(GamepadButton.A, 100f, 200f, durationMs = 60L)
        settings.bindGamepadKey(GamepadButton.A, 29) // KEYCODE_A
        advanceUntilIdle()
        assertEquals(29, container.keyOf(GamepadButton.A))

        settings.clearGamepadKey(GamepadButton.A)
        advanceUntilIdle()
        assertNull(container.keyOf(GamepadButton.A))
        // 清键位不影响已拾取的坐标
        assertTrue(
            container.settingsRepository.current.currentGamepadMappings
                .mappingFor(GamepadButton.A)?.configured == true,
        )
    }

    @Test
    fun theSameKeyCannotBeBoundToTwoButtons() = runTest {
        val container = container(FakeAccessibilityController())
        val settings = SettingsViewModel(container, isTabletDevice = true)

        settings.setGamepadMapping(GamepadButton.A, 100f, 200f, durationMs = 60L)
        settings.bindGamepadKey(GamepadButton.A, 29)
        advanceUntilIdle()

        // 同一个键（29=A）再绑给 B：拒绝并保留原有归属。
        settings.setGamepadMapping(GamepadButton.B, 300f, 400f, durationMs = 60L)
        settings.bindGamepadKey(GamepadButton.B, 29)
        advanceUntilIdle()

        assertNotNull(settings.message.value)
        assertEquals(29, container.keyOf(GamepadButton.A))
        assertNull(container.keyOf(GamepadButton.B))
    }

    @Test
    fun systemKeysAreRejectedAsBindings() = runTest {
        val container = container(FakeAccessibilityController())
        val settings = SettingsViewModel(container, isTabletDevice = true)

        settings.setGamepadMapping(GamepadButton.A, 100f, 200f, durationMs = 60L)
        settings.bindGamepadKey(GamepadButton.A, 3) // KEYCODE_HOME
        advanceUntilIdle()

        assertNotNull(settings.message.value)
        assertNull(container.keyOf(GamepadButton.A))
    }

    @Test
    fun keyCanBeBoundBeforePickingCoordinatesAndSurvivesLaterSave() = runTest {
        val container = container(FakeAccessibilityController())
        val settings = SettingsViewModel(container, isTabletDevice = true)

        // 允许先绑键（此时尚无屏幕位置，运行时不会触发点击）。
        settings.bindGamepadKey(GamepadButton.X, 30) // KEYCODE_B
        advanceUntilIdle()
        assertEquals(30, container.keyOf(GamepadButton.X))
        assertTrue(
            container.settingsRepository.current.currentGamepadMappings
                .mappingFor(GamepadButton.X) == null,
        )

        // 之后在对话框保存坐标：键位必须原样保留。
        settings.setGamepadMapping(GamepadButton.X, 500f, 900f, durationMs = 120L)
        advanceUntilIdle()
        val saved = container.settingsRepository.current.currentGamepadMappings
            .mappingFor(GamepadButton.X)
        assertNotNull(saved)
        assertEquals(30, saved.keyCode)
        assertTrue(saved.configured)
    }
}
