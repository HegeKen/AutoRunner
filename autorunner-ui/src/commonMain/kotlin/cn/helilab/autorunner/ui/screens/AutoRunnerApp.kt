package cn.helilab.autorunner.ui.screens

import cn.helilab.autorunner.core.model.InputMode
import cn.helilab.autorunner.ui.platform.AutoRunnerPermission
import cn.helilab.autorunner.ui.components.AppButtonTone
import cn.helilab.autorunner.ui.components.AutoRunnerTopAppBar
import cn.helilab.autorunner.ui.components.ConfirmDialog
import cn.helilab.autorunner.ui.components.LocalBackdrop
import cn.helilab.autorunner.ui.components.LocalTopBarObstruction
import cn.helilab.autorunner.ui.components.MessageDialog
import cn.helilab.autorunner.ui.components.railContentClearance
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.WindowInsetsSides
import androidx.compose.foundation.layout.displayCutout
import androidx.compose.foundation.layout.navigationBars
import androidx.compose.foundation.layout.only
import androidx.compose.foundation.layout.systemBars
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.adaptive.currentWindowAdaptiveInfoV2
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.ExperimentalComposeUiApi
import androidx.navigationevent.NavigationEventInfo
import androidx.navigationevent.compose.NavigationBackHandler
import androidx.navigationevent.compose.rememberNavigationEventState
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.ui.draw.clip
import top.yukonga.miuix.kmp.icon.symbol.Report
import androidx.compose.ui.input.nestedscroll.nestedScroll
import top.yukonga.miuix.kmp.basic.MiuixScrollBehavior
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import androidx.window.core.layout.WindowSizeClass
import top.yukonga.miuix.kmp.glass.GlassCard
import top.yukonga.miuix.kmp.basic.Icon
import top.yukonga.miuix.kmp.basic.Scaffold
import top.yukonga.miuix.kmp.basic.Text
import cn.helilab.autorunner.ui.components.CenteredText
import top.yukonga.miuix.kmp.basic.TextButton
import top.yukonga.miuix.kmp.blur.layerBackdrop
import top.yukonga.miuix.kmp.blur.rememberLayerBackdrop
import top.yukonga.miuix.kmp.glass.GlassFloatingActionButton
import top.yukonga.miuix.kmp.glass.GlassNavigationBar
import top.yukonga.miuix.kmp.glass.GlassNavigationItem
import top.yukonga.miuix.kmp.glass.GlassNavigationRail
import top.yukonga.miuix.kmp.glass.rememberGlassNavigationRailState
import top.yukonga.miuix.kmp.icon.MiuixIcons
import top.yukonga.miuix.kmp.icon.symbol.Add
import top.yukonga.miuix.kmp.icon.symbol.AppRecording
import top.yukonga.miuix.kmp.icon.symbol.Delete
import top.yukonga.miuix.kmp.icon.symbol.Download
import top.yukonga.miuix.kmp.icon.symbol.Import
import top.yukonga.miuix.kmp.icon.symbol.Info
import top.yukonga.miuix.kmp.icon.symbol.Merge
import top.yukonga.miuix.kmp.icon.symbol.Play
import top.yukonga.miuix.kmp.icon.symbol.Settings
import top.yukonga.miuix.kmp.icon.symbol.Tasks
import top.yukonga.miuix.kmp.icon.symbol.Timer
import top.yukonga.miuix.kmp.theme.MiuixTheme
import cn.helilab.autorunner.core.di.AppContainer
import cn.helilab.autorunner.core.model.ExecutionState
import cn.helilab.autorunner.ui.adaptive.AutoRunnerWindowSize
import cn.helilab.autorunner.ui.adaptive.rememberAutoRunnerWindowSize
import cn.helilab.autorunner.ui.platform.GamepadStatusProvider
import cn.helilab.autorunner.ui.platform.PermissionController
import cn.helilab.autorunner.ui.platform.RemoteWidgetController
import cn.helilab.autorunner.ui.platform.ScriptTransferController
import cn.helilab.autorunner.ui.platform.WebStatusProvider
import cn.helilab.autorunner.ui.state.Destination
import cn.helilab.autorunner.ui.theme.AutoRunnerTheme
import cn.helilab.autorunner.ui.theme.Dimens
import cn.helilab.autorunner.ui.viewmodel.ComboViewModel
import kotlinx.coroutines.launch
import cn.helilab.autorunner.ui.viewmodel.ExecutionViewModel
import cn.helilab.autorunner.ui.viewmodel.RecordingViewModel
import cn.helilab.autorunner.ui.viewmodel.ScriptEditorViewModel
import cn.helilab.autorunner.ui.viewmodel.ScriptListViewModel
import cn.helilab.autorunner.ui.viewmodel.SettingsViewModel
import cn.helilab.autorunner.ui.components.vector

/**
 * AutoRunner 的根组合函数。
 *
 * 处理 §5 要求的三个层次的适配：
 *
 * 1. **窗口尺寸等级**（Material 3 Adaptive 的 [WindowSizeClass]）决定使用
 *    compact、medium 还是 expanded 布局。
 * 2. **导航**在 MIUIX `GlassNavigationBar`（手机）与 `GlassNavigationRail`（平板）
 *    之间切换——最常见的 MIUIX 自适应模式，均为悬浮玻璃表面。
 * 3. **面板布局**在逐步导航（手机）与 List-Detail / Supporting Pane 模式（平板）
 *    之间切换。
 *
 * 每个页面都是同一套；只有外壳形态在变。
 */
@OptIn(ExperimentalComposeUiApi::class)
@Composable
fun AutoRunnerApp(
    container: AppContainer,
    modifier: Modifier = Modifier,
    permissionController: PermissionController? = null,
    transferController: ScriptTransferController? = null,
    gamepadStatusProvider: GamepadStatusProvider? = null,
    /** 只读网页状态页的运行时信息；平台不支持时为 `null`。 */
    webStatusProvider: WebStatusProvider? = null,
    /** 设备监控桌面小部件能力；不支持小部件的平台为 `null`。 */
    remoteWidgetController: RemoteWidgetController? = null,
    windowSizeClass: WindowSizeClass = currentWindowAdaptiveInfoV2().windowSizeClass,
    /** 设备本身是否为平板（最小宽度 >= 600dp）；用于展示平板专属的键盘映射。 */
    isTabletDevice: Boolean = false,
    /** 让自动化 UI 检查（或分享 Intent）能直接打开指定页面。 */
    initialDestination: Destination = Destination.Scripts,
) {
    // 生命周期感知的收集：activity 停止时外壳会停止观察，
    // 这对长生命周期的服务流很重要。
    val settings by container.settings.collectAsStateWithLifecycle()

    // 每个手柄类型各自标定；编辑器据此判断脚本类型是否已标定。
    val calibratedGamepadModes = settings.gamepadMappingsByMode
        .filterValues { it.calibrated }
        .keys

    AutoRunnerTheme(themeMode = settings.themeMode) {
        val windowSize = rememberAutoRunnerWindowSize(windowSizeClass)

        val scriptListViewModel = remember(container) { ScriptListViewModel(container, transferController) }
        val editorViewModel = remember(container) { ScriptEditorViewModel(container) }
        val recordingViewModel = remember(container) { RecordingViewModel(container) }
        val settingsViewModel = remember(
            container,
            isTabletDevice,
            webStatusProvider,
            transferController,
            remoteWidgetController,
        ) {
            SettingsViewModel(
                container = container,
                permissions = permissionController,
                gamepad = gamepadStatusProvider,
                isTabletDevice = isTabletDevice,
                webStatusProvider = webStatusProvider,
                transfer = transferController,
                remoteWidget = remoteWidgetController,
            )
        }
        val executionViewModel = remember(container) { ExecutionViewModel(container) }
        val comboViewModel = remember(container) { ComboViewModel(container) }

        var destination by remember { mutableStateOf(initialDestination) }

        val permissionStatus by settingsViewModel.permissionStatus.collectAsStateWithLifecycle()
        val recordingStatus by recordingViewModel.status.collectAsStateWithLifecycle()
        val highlightedScriptId by scriptListViewModel.selectedId.collectAsStateWithLifecycle()
        val storedScripts by scriptListViewModel.scripts.collectAsStateWithLifecycle()
        val comboState by comboViewModel.state.collectAsStateWithLifecycle()
        val armedCombo by comboViewModel.armedCombo.collectAsStateWithLifecycle()
        val comboExportScope = rememberCoroutineScope()
        var showClearAllDialog by remember { mutableStateOf(false) }
        // 驱动脚本库顶栏可折叠的大标题。
        val scrollBehavior = MiuixScrollBehavior()

        // 轻量"上一级"返回栈：不引入导航库，只记住上一页，供系统返回键回退。
        val backStack = remember { mutableStateListOf<Destination>() }

        // 切换到目标 destination 并执行对应的加载副作用。
        val open: (Destination) -> Unit = { target ->
            destination = target
            when (target) {
                is Destination.Editor -> editorViewModel.load(target.scriptId)
                Destination.Scripts -> scriptListViewModel.refresh()
                Destination.Combo -> comboViewModel.refreshScripts()
                Destination.Record, Destination.Settings, Destination.Monitor -> Unit
            }
        }

        val importComboAction: () -> Unit = {
            val transfer = transferController
            if (transfer == null) {
                comboViewModel.reportMessage("当前平台不支持导入组合任务")
            } else {
                transfer.onComboPicked = { _, content -> comboViewModel.importCombo(content) }
                if (!transfer.pickComboFile()) {
                    comboViewModel.reportMessage("无法打开文件选择器")
                }
            }
        }
        val exportComboAction: () -> Unit = {
            comboExportScope.launch {
                comboViewModel.buildExportFile()?.let { (fileName, content) ->
                    val transfer = transferController
                    if (transfer == null) {
                        comboViewModel.reportMessage("当前平台不支持导出组合任务")
                    } else {
                        transfer.exportCombo(fileName, content)
                    }
                }
            }
        }

        val navigate: (Destination) -> Unit = { target ->
            if (target != destination) {
                // 顶部导航（脚本/录制/设置）是同级切换，进入时清空返回栈；
                // 进入二级页面（编辑器）则记录当前页，供返回键回退。
                if (target in Destination.topLevel) backStack.clear() else backStack.add(destination)
            }
            open(target)
        }

        // 系统返回键：优先回到上一级；栈空且不在首页时回到首页，避免在二级页面
        // 直接退出到桌面；只有在首页（脚本库）时才放行给系统退出应用。
        val backState = rememberNavigationEventState(NavigationEventInfo.None)
        NavigationBackHandler(
            state = backState,
            isBackEnabled = backStack.isNotEmpty() || destination != Destination.Scripts,
            onBackCompleted = {
                open(if (backStack.isNotEmpty()) backStack.removeAt(backStack.lastIndex) else Destination.Scripts)
            },
        )

        // 响应 intent extra 指定的目标页（自动化 UI 测试用，因为 MIUI 屏蔽了
        // `adb shell input tap`）。
        androidx.compose.runtime.LaunchedEffect(initialDestination) {
            navigate(initialDestination)
        }


        // 全应用共享的玻璃采样层：记录「不透明背景 + 页面内容」，
        // 各玻璃表面作为采样层之外的兄弟节点叠在上面。
        val backdrop = rememberLayerBackdrop()
        // 侧栏展开时让出面板宽度；折叠后胶囊移到顶部居中，顶栏标题需要避让。
        val railState = rememberGlassNavigationRailState(initialExpanded = true)
        val topBarObstruction = if (windowSize.useNavigationRail && !railState.expanded) {
            railState.collapsedStart
        } else {
            Dp.Unspecified
        }
        CompositionLocalProvider(
            LocalBackdrop provides backdrop,
            LocalTopBarObstruction provides topBarObstruction,
        ) {
        // GlassNavigationRail 是覆盖页面的浮层：与 Scaffold 平级放在 Box 末尾，
        // 保证展开面板与折叠胶囊绘制在顶栏、内容与 FAB 之上，不被它们遮挡。
        Box(modifier = modifier.fillMaxSize()) {
        Scaffold(
            modifier = Modifier.fillMaxSize(),
            containerColor = Color.Transparent,
            // 有意置零：否则 MIUIX 会按状态栏给*内容*加内边距。
            // 顶栏并不位于那块内边距区域内，于是各页面自己的顶栏都会比
            // 应在位置低一个状态栏。改为由每个顶栏自行应用该 inset
            //（defaultWindowInsetsPadding = true）。
            contentWindowInsets = WindowInsets(0, 0, 0, 0),
            topBar = {
                // 只有脚本库复用 Shell 顶栏；录制页与设置页各自持有带更丰富内容的
                // Scaffold 顶栏，两处同时渲染会出现两个叠起来的标题。
                //
                // List-Detail（列表 + 编辑器并排）时改由左右两个面板各自持有顶栏
                // （列表见 ScriptListScreen、编辑器见 PageScaffold），这里不再渲染，
                // 否则会在编辑器上方叠出第二条标题。
                //
                // 注意这里不再用 showTopAppBar 作为开关：矮窗口（横屏）里它会让整个
                // 顶栏消失，脚本列表便没有任何顶栏，内容直接顶进状态栏被遮挡。
                // AutoRunnerTopAppBar 自己会在矮窗口退回 SmallTopAppBar。
                if (destination == Destination.Scripts && !windowSize.useListDetail) {
                    // 折叠后的胶囊位于顶部居中，脚本库标题左对齐，平板上两者不会相撞；
                    // 因此不做横向避让，避免标题被无谓截断。
                    CompositionLocalProvider(LocalTopBarObstruction provides Dp.Unspecified) {
                        AutoRunnerTopAppBar(
                            windowSize = windowSize,
                            // 只剩导航栏偏移：顶栏自身带标题内边距，各页内容自带屏幕边距，
                            // 两者叠加即可对齐（再补屏幕边距会右移约 20dp）。
                            modifier = if (windowSize.useNavigationRail) {
                                Modifier.railContentClearance(railState)
                            } else {
                                Modifier
                            },
                            title = Destination.labelOf(destination),
                            subtitle = "无障碍自动化录制与回放",
                            scrollBehavior = scrollBehavior,
                        )
                    }
                }
            },
            bottomBar = {
                if (!windowSize.useNavigationRail) {
                    GlassNavigationBar(
                        items = Destination.topLevel.map { item ->
                            GlassNavigationItem(
                                icon = item.icon(),
                                label = Destination.labelOf(item),
                            )
                        },
                        selectedIndex = Destination.topLevel.indexOf(destination).coerceAtLeast(0),
                        onSelect = { index -> navigate(Destination.topLevel[index]) },
                        backdrop = backdrop,
                        // MIUIX 底栏默认贴满屏宽，两端只有 2dp 余量，视觉上过宽；
                        // 收进与页面内容一致的左右边距，胶囊边缘与卡片对齐。
                        modifier = Modifier.padding(horizontal = Dimens.ScreenPadding),
                    )
                }
            },
            floatingActionButton = {
                Column(
                    horizontalAlignment = Alignment.End,
                    verticalArrangement = Arrangement.spacedBy(12.dp),
                ) {
                // 缺权限提醒与新建/导入等按钮同侧堆叠：平板上放在左下角会压住
                // 左侧列表的内容（用户已反馈）。
                // Root 注入就绪时不再把无障碍算作缺失项：注入不需要无障碍服务，
                // 继续提示会让用户以为模块没生效（只有"录制"必须依赖无障碍采集）。
                val rootInputReady = executionViewModel.rootInputAvailable &&
                    executionViewModel.inputMode == InputMode.ROOT
                val missing = permissionStatus.missingCore()
                    .filterNot { rootInputReady && it == AutoRunnerPermission.ACCESSIBILITY }
                if (missing.isNotEmpty()) {
                    PermissionFab(
                        missingCount = missing.size,
                        onClick = { navigate(Destination.Settings) },
                    )
                }
                when (destination) {
                    // 脚本库的新建 / 导入 / 整理类操作放在这里，
                    // 作为右下角的悬浮按钮。
                    Destination.Scripts -> {
                        GlassFloatingActionButton(
                            onClick = scriptListViewModel::launchImportPicker,
                            backdrop = backdrop,
                        ) {
                            Icon(
                                imageVector = MiuixIcons.Symbol.Import.vector,
                                contentDescription = "导入 .arscript",
                                tint = MiuixTheme.colorScheme.onPrimary,
                            )
                        }
                        if (storedScripts.isNotEmpty()) {
                            GlassFloatingActionButton(
                                onClick = { showClearAllDialog = true },
                                backdrop = backdrop,
                            ) {
                                Icon(
                                    imageVector = MiuixIcons.Symbol.Delete.vector,
                                    contentDescription = "清空全部脚本",
                                    tint = MiuixTheme.colorScheme.onPrimary,
                                )
                            }
                        }
                        GlassFloatingActionButton(
                            onClick = { navigate(Destination.Editor(null)) },
                            backdrop = backdrop,
                        ) {
                            Icon(
                                imageVector = MiuixIcons.Symbol.Add.vector,
                                contentDescription = "新建空白脚本",
                                tint = MiuixTheme.colorScheme.onPrimary,
                            )
                        }
                    }

                    Destination.Record -> GlassFloatingActionButton(
                        onClick = {
                            if (recordingStatus == cn.helilab.autorunner.core.platform.RecordingStatus.RECORDING) {
                                recordingViewModel.stop()
                            } else {
                                recordingViewModel.start()
                            }
                        },
                        backdrop = backdrop,
                    ) {
                        Icon(
                            imageVector = if (recordingStatus == cn.helilab.autorunner.core.platform.RecordingStatus.RECORDING) {
                                MiuixIcons.Symbol.Timer.vector
                            } else {
                                MiuixIcons.Symbol.AppRecording.vector
                            },
                            contentDescription = "录制",
                            tint = MiuixTheme.colorScheme.onPrimary,
                        )
                    }

                    Destination.Combo -> {
                        GlassFloatingActionButton(
                            onClick = importComboAction,
                            backdrop = backdrop,
                        ) {
                            Icon(
                                imageVector = MiuixIcons.Symbol.Import.vector,
                                contentDescription = "导入组合任务",
                                tint = MiuixTheme.colorScheme.onPrimary,
                            )
                        }
                        GlassFloatingActionButton(
                            onClick = exportComboAction,
                            backdrop = backdrop,
                        ) {
                            Icon(
                                imageVector = MiuixIcons.Symbol.Download.vector,
                                contentDescription = "导出组合任务",
                                tint = MiuixTheme.colorScheme.onPrimary,
                            )
                        }
                        if (!comboState.isActive && armedCombo == null) {
                            GlassFloatingActionButton(
                                onClick = comboViewModel::start,
                                backdrop = backdrop,
                            ) {
                                Icon(
                                    imageVector = MiuixIcons.Symbol.Play.vector,
                                    contentDescription = "开始组合",
                                    tint = MiuixTheme.colorScheme.onPrimary,
                                )
                            }
                        }
                    }

                    else -> Unit
                }
                }
            },
        ) { padding ->
            Box(modifier = Modifier.fillMaxSize()) {
            // 破坏性操作与脚本列表里的删除共用同一套弹窗与语气（Danger），
            // 避免同一个「删除」在不同位置呈现不同的风险等级。
            ConfirmDialog(
                show = showClearAllDialog,
                title = "清空全部脚本",
                message = "该操作会删除全部 ${storedScripts.size} 个 .arscript 文件，且无法撤销。",
                confirmLabel = "确认清空",
                confirmTone = AppButtonTone.Danger,
                onConfirm = {
                    scriptListViewModel.deleteAll()
                    showClearAllDialog = false
                },
                onDismiss = { showClearAllDialog = false },
            )
            // 采样层：不透明背景 + 页面内容。顶栏 / 导航栏 / 侧栏 / FAB / 弹窗都放在
            // 采样层之外（作为兄弟节点叠在上面），否则玻璃表面会自采样而退回不透明填色。
            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .layerBackdrop(backdrop)
                    .background(MiuixTheme.colorScheme.surface)
                    // 只消费顶栏高度：底部导航是悬浮玻璃胶囊，内容需要一直铺到屏幕底边，
                    // 从胶囊下方穿过（玻璃才能采样到真实内容，卡片也不会在导航栏上沿被硬截断）。
                    // 各页面滚动容器自己留出底部清除区（约 96dp），保证最后一项能滚到胶囊之上。
                    .padding(top = padding.calculateTopPadding())
                    .then(
                        if (windowSize.useNavigationRail) {
                            Modifier.railContentClearance(railState)
                        } else {
                            Modifier
                        },
                    ),
            ) {
                Column(modifier = Modifier.fillMaxSize()) {
                    // 从列表运行脚本过去是不可见的：进度只存在于悬浮面板。
                    // 下面的横幅加对话框让每个页面都能立刻看到反馈。
                    if (destination == Destination.Scripts) {
                        RunStatusBanner(
                            executionViewModel = executionViewModel,
                            windowSize = windowSize,
                        )
                    }

                    Box(
                        modifier = Modifier
                            .fillMaxSize()
                            .then(
                                if (windowSize.showTopAppBar) {
                                    Modifier.nestedScroll(scrollBehavior.nestedScrollConnection)
                                } else {
                                    Modifier
                                },
                            ),
                    ) {
                        when (val current = destination) {
                            Destination.Scripts -> {
                                if (windowSize.useListDetail) {
                                    Row(modifier = Modifier.fillMaxSize()) {
                                        ScriptListScreen(
                                            viewModel = scriptListViewModel,
                                            windowSize = windowSize,
                                            onOpen = { navigate(Destination.Editor(it)) },
                                            onCreate = { navigate(Destination.Editor(null)) },
                                            onImport = scriptListViewModel::launchImportPicker,
                                            onRun = { executionViewModel.armAndGoHome(it) },
                                            selectedId = highlightedScriptId,
                                            onSelect = { navigate(Destination.Editor(it)) },
                                            // 固定主栏宽度，编辑器独占剩余空间；否则
                                            // 列表 + 编辑器 + 编辑器参数三栏互相挤压。
                                            modifier = Modifier
                                                .width(360.dp)
                                                .fillMaxHeight(),
                                        )
                                        ScriptEditorScreen(
                                            viewModel = editorViewModel,
                                            windowSize = windowSize,
                                            onBack = { navigate(Destination.Scripts) },
                                            onExport = { fileName, content ->
                                                transferController?.exportScript(fileName, content)
                                            },
                                            onCaptureRequest = { onPicked ->
                                                container.recordingController.pickAction(onPicked)
                                            },
                                            onGamepadCalibration = { mode ->
                                                container.settingsRepository.setGamepadMode(mode)
                                                container.gamepadCalibrationController.arm()
                                            },
                                            calibratedGamepadModes = calibratedGamepadModes,
                                            forceSinglePane = true,
                                            modifier = Modifier.weight(1f),
                                        )
                                    }
                                } else {
                                    ScriptListScreen(
                                        viewModel = scriptListViewModel,
                                        windowSize = windowSize,
                                        onOpen = { navigate(Destination.Editor(it)) },
                                        onCreate = { navigate(Destination.Editor(null)) },
                                        onImport = scriptListViewModel::launchImportPicker,
                                        onRun = { executionViewModel.armAndGoHome(it) },
                                    )
                                }
                            }

                            is Destination.Editor -> ScriptEditorScreen(
                                viewModel = editorViewModel,
                                windowSize = windowSize,
                                onBack = { navigate(Destination.Scripts) },
                                onExport = { fileName, content ->
                                    transferController?.exportScript(fileName, content)
                                },
                                onCaptureRequest = { onPicked ->
                                    container.recordingController.pickAction(onPicked)
                                },
                                onGamepadCalibration = { mode ->
                                    container.settingsRepository.setGamepadMode(mode)
                                    container.gamepadCalibrationController.arm()
                                },
                                calibratedGamepadModes = calibratedGamepadModes,
                            )

                            Destination.Combo -> ComboScreen(
                                viewModel = comboViewModel,
                                windowSize = windowSize,
                            )

                            Destination.Record -> RecordingScreen(
                                viewModel = recordingViewModel,
                                windowSize = windowSize,
                                onOpenEditor = { id -> navigate(Destination.Editor(id)) },
                            )

                            Destination.Settings -> SettingsScreen(
                                viewModel = settingsViewModel,
                                windowSize = windowSize,
                                onOpenRemoteMonitor = { navigate(Destination.Monitor) },
                            )

                            Destination.Monitor -> RemoteMonitorScreen(
                                windowSize = windowSize,
                                onBack = {
                                    open(
                                        if (backStack.isNotEmpty()) {
                                            backStack.removeAt(backStack.lastIndex)
                                        } else {
                                            Destination.Settings
                                        },
                                    )
                                },
                                initialHost = settings.remoteMonitorHost,
                                initialPort = settings.remoteMonitorPort,
                                onRememberTarget = settingsViewModel::rememberRemoteMonitorTarget,
                            )
                        }

                    }
                }
            }
            }
        }
        if (windowSize.useNavigationRail) {
            GlassNavigationRail(
                items = Destination.topLevel.map { item ->
                    GlassNavigationItem(
                        icon = item.icon(),
                        label = Destination.labelOf(item),
                    )
                },
                selectedIndex = Destination.topLevel.indexOf(destination).coerceAtLeast(0),
                onSelect = { index -> navigate(Destination.topLevel[index]) },
                backdrop = backdrop,
                modifier = Modifier.fillMaxSize(),
                state = railState,
                expandContentDescription = "展开导航栏",
                collapseContentDescription = "收起导航栏",
            )
        }
        }
        }
    }
}

/**
 * 显示在脚本库上方的紧凑运行状态：循环计数、当前动作以及暂停 / 停止控件，
 * 让从列表启动脚本不再是一次悄无声息的空操作。
 */
@Composable
private fun RunStatusBanner(
    executionViewModel: ExecutionViewModel,
    windowSize: AutoRunnerWindowSize,
) {
    val progress by executionViewModel.progress.collectAsStateWithLifecycle()
    val state by executionViewModel.state.collectAsStateWithLifecycle()
    val message by executionViewModel.message.collectAsStateWithLifecycle()

    val horizontal = if (windowSize.isTablet) Dimens.ScreenPaddingWide else Dimens.ScreenPadding

    val visible = state.isActive || message != null ||
        (progress.completedLoops > 0 && progress.scriptName.isNotBlank())

    if (visible) {
        GlassCard(
            modifier = Modifier
                .fillMaxWidth()
                // List-Detail 时外壳不再为脚本页渲染顶栏，运行状态卡需要自己避让状态栏，
                // 否则横屏下会被状态栏遮挡。
                .then(
                    if (windowSize.useListDetail) {
                        Modifier.windowInsetsPadding(
                            WindowInsets.systemBars.only(WindowInsetsSides.Top),
                        )
                    } else {
                        Modifier
                    },
                )
                .padding(horizontal = horizontal, vertical = 8.dp),
            insideMargin = PaddingValues(14.dp),
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween,
            ) {
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = progress.scriptName.ifBlank { "未选择脚本" },
                        style = MiuixTheme.textStyles.title4,
                        color = MiuixTheme.colorScheme.onSurface,
                    )
                    Text(
                        text = "循环 ${progress.loopLabel} · 耗时 ${progress.elapsedLabel}" +
                            if (progress.totalActions > 0 && progress.currentActionIndex >= 0) {
                                " · 动作 ${progress.currentActionIndex + 1}/${progress.totalActions}"
                            } else {
                                ""
                            },
                        modifier = Modifier.padding(top = 2.dp),
                        style = MiuixTheme.textStyles.footnote1,
                        color = MiuixTheme.colorScheme.onSurfaceVariantSummary,
                    )
                    progress.message?.let {
                        Text(
                            text = it,
                            modifier = Modifier.padding(top = 2.dp),
                            style = MiuixTheme.textStyles.footnote1,
                            color = MiuixTheme.colorScheme.error,
                        )
                    }
                }
                Row(verticalAlignment = Alignment.CenterVertically) {
                    if (state.isActive) {
                        TextButton(
                            text = if (state == ExecutionState.PAUSED) "继续" else "暂停",
                            onClick = { executionViewModel.togglePause() },
                        )
                        TextButton(
                            text = "停止",
                            onClick = { executionViewModel.stop() },
                        )
                    } else {
                        TextButton(
                            text = "清除",
                            onClick = { executionViewModel.reset() },
                        )
                    }
                }
            }
        }
    }

    MessageDialog(
        message = message,
        onDismiss = executionViewModel::dismissMessage,
        title = if (state.isActive) "执行提示" else "执行结果",
    )
}

/** 每个导航项对应的 MIUIX 图标。 */
private fun Destination.icon() = when (this) {
    Destination.Scripts -> MiuixIcons.Symbol.Tasks.vector
    Destination.Combo -> MiuixIcons.Symbol.Merge.vector
    Destination.Record -> MiuixIcons.Symbol.AppRecording.vector
    Destination.Settings -> MiuixIcons.Symbol.Settings.vector
    Destination.Monitor -> MiuixIcons.Symbol.Info.vector
    is Destination.Editor -> MiuixIcons.Symbol.Play.vector
}

/** 仍缺少必要权限时显示的提醒（§9）。 */
@Composable
private fun PermissionFab(
    missingCount: Int,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
) {
    Box(modifier = modifier) {
        GlassFloatingActionButton(
            onClick = onClick,
            backdrop = LocalBackdrop.current,
        ) {
            Icon(
                imageVector = MiuixIcons.Symbol.Report.vector,
                contentDescription = "还缺少 $missingCount 项必要权限，点击前往开启",
                tint = MiuixTheme.colorScheme.onPrimary,
            )
        }
        // 数量角标，让按钮一眼就能看出还缺多少项权限。
        Box(
            modifier = Modifier
                .align(Alignment.TopEnd)
                .offset(x = 4.dp, y = (-4).dp)
                .size(20.dp)
                .clip(CircleShape)
                .background(MiuixTheme.colorScheme.error),
            contentAlignment = Alignment.Center,
        ) {
            CenteredText(
                text = missingCount.toString(),
                style = MiuixTheme.textStyles.footnote2,
                color = MiuixTheme.colorScheme.onError,
            )
        }
    }
}
