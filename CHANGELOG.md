# 更新日志

本文件记录 AutoRunner 的所有重要变更。

## v1.1.5 - 2026-12-25

UI 全面升级到 MIUIX 0.9.5 的 Glass 组件体系：外壳与浮层改为毛玻璃材质，页面卡片与下拉选择同步换成玻璃风格；模块包名统一到 `cn.helilab.autorunner`，编译 SDK 与各项依赖跟进到最新，同时清理了全部构建警告并修复平板分栏下侧栏切换时的遮挡问题。

### Changed

- **模块包名统一到 `cn.helilab.autorunner`**：`autorunner-core` / `autorunner-ui` / `autorunner-gamepad` / `autorunner-remote` 的 Kotlin 包名与 Android `namespace` 从 `com.autorunner.*` 迁移到 `cn.helilab.autorunner.*`，与 App 包名 `cn.helilab.autorunner` 对齐；`autorunner-monitor` 桌面小软件的包名与 macOS bundleId 也改为 `cn.helilab.autorunner.monitor`，macOS 版启动时会从旧域 `com.autorunner.monitor` / `AutoRunner Monitor` 读取已保存的监控地址并写回新域，无需重新填写。
- **MIUIX 升级到 0.9.5-rc06（Kotlin 2.5.0 / Compose Multiplatform 1.13.0）**：新增 `miuix-glass`、`miuix-material` 依赖；图标体系迁移到可变字重的 `miuix-icons-symbol`（`MiuixIcons.Symbol.*.vector`，见 `AppIcons.kt` 的缓存桥接）。MIUIX 0.9.5 要求 `compileSdk` 至少 37.2，所有 Android 模块通过 `compileSdkMinor = 2`（KMP 库用 `compileSdk { version = release(37) { minorApiLevel = 2 } }`）把编译 SDK 升到 android-37.2。
- **依赖全面升级**：AGP 9.2.1 → 9.5.3、kotlinx.serialization 1.11.0 → 1.13.0、AndroidX activity 1.13.0 → 1.13.1、core-ktx 1.19.1 → 1.20.0；同步把 KMP 模块的 `androidLibrary {}` 改为 `android {}`、`autorunner-monitor` 的 `by getting` 与 `compose.desktop.currentOs` 换成显式写法，消除 Gradle 脚本弃用告警。设置页「技术栈与致谢」同步列出当前版本（Kotlin 2.5.0 / Compose Multiplatform 1.13.0 / MIUIX 0.9.5-rc06 Glass / Material 3 Adaptive 1.3.0 等）。
- **外壳玻璃化**：外壳记录「不透明背景 + 页面内容」作为共享 `Backdrop` 采样层，顶栏换成 `GlassTopAppBar`（滚动时呈现玻璃折射与渐隐底色）、底部导航换成 `GlassNavigationBar`、宽屏侧栏换成可展开 / 折叠的 `GlassNavigationRail`（折叠后变为顶部居中胶囊，顶栏标题自动避让；内容区在布局阶段按 `progress` 逐帧让位）；「缺少必要权限」提醒与各页悬浮操作按钮全部换成 `GlassFloatingActionButton`。
- **弹窗玻璃化**：`ConfirmDialog` / `InputDialog` / `FormDialog` / `MessageDialog` 的骨架从 `OverlayDialog` 换成 `GlassDialog`，确认 / 取消改为 `GlassDialogButton`（破坏性操作使用 `Destructive` 角色）。
- **内容层玻璃化**：脚本列表项、设置分组卡片（`SectionCard`）、录制页 / 编辑器 / 组合页 / 设备监控页的卡片统一改用 `GlassCard`；设置里的外观模式与手柄类型下拉改为 `GlassDropdownPreference`，选项弹层由根 Scaffold 承载并做毛玻璃采样。
- **编译警告清零**：文本输入统一迁移到 `TextFieldState`（新增 `SyncedTextFieldState` 桥接外部字符串状态），替换 `currentWindowAdaptiveInfo`、`BackHandler` 等弃用 API 为 `currentWindowAdaptiveInfoV2` 与 `NavigationBackHandler`（新增 `navigationevent-compose` 依赖），并为约 48 处 `runCatching` 补充 `.onFailure { }` 处理未使用返回值告警；App 侧与桌面目标构建均为零警告。

### Fixed

- **平板侧栏挡住顶栏 / 内容 / FAB**：`GlassNavigationRail` 原先位于 Scaffold 内容区内，展开面板与折叠胶囊会被顶栏、页面内容与悬浮操作按钮盖住。现在将其移出为与 Scaffold 平级的兄弟节点放在外层 `Box` 末尾（与官方文档一致），始终绘制在最上层；仍通过 `Modifier.railContentClearance` 在布局阶段按 `railState.progress` 逐帧让位。
- **折叠侧栏胶囊挡住分栏顶栏标题**：`LocalTopBarObstruction` 传递的 `railState.collapsedStart` 是相对根节点的全局坐标，而列表-详情分栏右侧面板的顶栏从面板起点开始，直接传给 `GlassTopAppBar` 后避让区间整体右移，折叠胶囊仍会盖住返回键旁的标题。`AutoRunnerTopAppBar` 现在通过 `onGloballyPositioned` 量出自身根坐标并换算成局部 `centerObstructionStart`，标题（含截断省略）始终停在胶囊左侧，不再被遮挡；全屏页面结果与之前一致。

## v1.1.3 - 2026-11-23

把「设备监控」做成随时可见的极简卡片：Android 以系统桌面小部件实现，Mac / Windows 为独立的置顶小软件，两者都只读取对方设备的 `/api/status`，显示状态、轮次与时长。

### Added

- **Android 桌面小部件「设备监控」**：设置 → 网页状态页 → 「桌面小部件」开关打开后，通过系统 `requestPinAppWidget` 弹出固定请求，把一张 3×1 的极简卡片放到桌面（不支持一键固定的启动器仍可在小部件列表里手动添加）。卡片第一行是状态点、状态文案与已运行时长，第二行是当前脚本与轮次（组合运行显示「A 3/50 · B 1/∞」）。点击卡片直接打开 App 的设备监控页。已运行时长由 `Chronometer` 在本地按秒推进，不需要频繁唤醒；`AlarmManager` 每 60 秒触发一次后台刷新，`goAsync()` + 4 秒读超时保证小部件进程能拿到结果，网络不可用时显示「连接中断」并在下一分钟自动重试。目标地址复用设备监控页已保存的 IP / 端口。
- **Mac / Windows 设备监控小软件**：无边框、透明、始终置顶的 320×148 卡片，顶栏可拖动，右上角「设置」可填写对方设备的 IP 与端口，「✕」退出。状态点颜色跟随运行状态，轮次与时长每 5 秒拉取一次快照、秒数由本地时钟推进。macOS 顶栏左侧使用红黄绿控制按钮（关闭 / 最小化 / 缩放，悬停显示符号），Windows 保留右上角「✕」。窗口与安装包图标复用 Android 应用图标（`#3482FF` 底 + 白色圆环 / 播放三角，`.icns` / `.ico` 由同一几何生成）。目标地址在 Windows 上保存在 `~/.autorunner/monitor.properties`、在 macOS 上保存在 App 的 `NSUserDefaults`，也支持启动参数 `--host=192.168.1.5 --port=8720`。
- **macOS 版改为 Kotlin/Native 原生打包（`autorunner-monitor-macos`）**：参照 [Updater-KMP](https://github.com/YuKongA/Updater-KMP) 的做法，用 Compose for macOS 直接编译原生可执行文件（`smallBinary`）并由 `nativeApplication` 生成 Dmg。卡片 UI 与 JVM 版共用同一份 `MonitorCard.kt`，窗口外壳换成 `NSWindow`（无边框 / 透明 / 置顶 / 可拖动，红绿灯接到 `terminate` / `hide` / 缩放）。Dmg 从原来的 137.2 MB `.app`（jlink 运行时 74 MB + skiko/Compose 57 MB）降到 **10 MB**。运行 `./gradlew :autorunner-monitor-macos:runReleaseExecutableMacosArm64`，打包 `./gradlew :autorunner-monitor-macos:packageDmgNativeReleaseMacosArm64`（仅 Apple Silicon）。
- **Windows 版保留 JVM（`:autorunner-monitor`）**：不再依赖整个 `autorunner-ui`（MIUIX / Material / lifecycle 等不再进入运行时），只依赖新的无 UI 数据层 `autorunner-remote`；打包目标收敛为 Msi 一个。运行 `./gradlew :autorunner-monitor:run`，打包 `./gradlew :autorunner-monitor:packageMsi`。
- **共享的极简摘要 API（新模块 `autorunner-remote`）**：把 `RemoteMonitorSummary` / `RemoteTone` / `fetchRemoteMonitorSummary` 与状态快照解析、轮次时长格式化从 `autorunner-ui` 拆成独立的无 UI 模块（Android / JVM / macOS 三个目标），供 Android 小部件、JVM 小软件与 macOS 原生小软件共用，避免各端各写一套状态映射；HTTP 拉取按平台分别用 `HttpURLConnection` 与 `NSURLSession`。

### Changed

- **设备监控卡片重新排版并新增每段脚本进度条**：
  - **红绿灯独立顶栏**：顶栏只保留红绿灯 / 时长 / 设置，去掉了挤在一起的「● 运行中」，整行更干净；
  - **状态行下沉**：● + 状态文案（运行中 / 暂停 / 失败等）单独一行，用 SemiBold + 状态色突出，一眼就能扫到；
  - **每段脚本独立一行 + 进度条**：组合运行的 A / B 槽位不再用 `·` 挤在同一段里，而是每段脚本单独一行——左侧 `A / B` 角色标签 + 脚本名 + 轮次（如 `15/50` / `7/∞`），下面一条 3dp 高圆角进度条。进度优先用服务端上报的 `cycleFraction` / `loopFraction`，旧服务端没给时退化到 `completedLoops / totalLoops`。颜色按状态区分：运行中绿色（`#34C759`）、暂停橙色、失败红色、其余品牌蓝；拿不到进度时不渲染进度条。
  - 数据层 `RemoteMonitorSummary` 新增 `MonitorSlotSummary`（`roleLabel / scriptName / loopText / progress`）与 `slots` 字段，`toMonitorSummary()` 对组合运行拆 `combo.slots`，对单脚本执行包一层空 role；所有端（Android 桌面小部件 / Mac / Windows 小软件）共用同一份 `MonitorCard.kt`，同步生效。
- **「桌面小部件」开关**：位于设置 → 网页状态页的「设备监控」分组，默认关闭，持久化在 `AppSettings.remoteMonitorWidgetEnabled`；打开时请求固定小部件并启动每分钟刷新，关闭时取消刷新。非 Android 平台不显示该开关。

### Fixed

- **macOS 小软件四角是直角**：Compose for macOS 的 `Window` 只接受 `title` / `size` / `content`，没有 `transparent` 参数，窗口内容区总会铺一层不透明底色；卡片自身的 `clip(RoundedCornerShape(16.dp))` 只作用于内容，四角仍露出方形白底。现在在 `configureAsCard()` 里把窗口根视图的 layer 一起设成 `cornerRadius = 16` + `masksToBounds = true`，四角真正透明，红绿灯缩放后同样生效。
- **macOS 小软件一直停在「连接中」**：根因是签名，不是 ATS。Compose 的 `nativeApplication` 产出的是 linker-signed 的 adhoc 签名——`Identifier` 被写成可执行文件名（`autorunner-monitor-macos.kexe`）、`Info.plist` 未绑定，系统无法把「本地网络」授权关联到这个 App，于是访问另一台局域网设备的 `http://192.168.x.x:8720` 时直接被判成断网，`NSURLSession` 返回 -1009（「似乎已断开与互联网的连接。」），即使「系统设置 → 隐私与安全性 → 本地网络」里的开关已经打开也没用。现在 `createDistributable` 之后除了补写 `CFBundleIdentifier=com.autorunner.monitor`、`NSLocalNetworkUsageDescription`（中文说明）、`NSAppTransportSecurity`（`NSAllowsArbitraryLoads` + `NSAllowsLocalNetworking`）与 `CFBundleIconFile`，还会用 `codesign --force --sign - --identifier com.autorunner.monitor` 重新签名，把 Info.plist 绑进签名范围（`Info.plist entries=14`、`Sealed Resources files=1`），Dmg 里装出来的 App 直接可用。改 bundleId 后旧版本保存的地址会落在旧偏好域，启动时会自动迁移一次，不需要重新填写 IP。

## v1.1.2 - 2026-11-21

修复手机端「设备监控」偶发「连接中断 / Read timed out」：长轮询不再在页面切后台 / 息屏期间挂着一条注定超时的请求，回到前台立即重连；状态接口的挂起上限从 55 秒收紧到 20 秒并用单调时钟计时。组合运行的时间显示改为每段脚本「当前这一轮」的运行 / 等待时长。

### Added

- **熄屏媒体控制器显示播放进度圆环**：媒体状态新增总时长、播放位置与上报时间，暂停 / 播放按钮外围绘制一圈青色进度弧；播放中按单调时钟插值推进、每秒重绘，暂停后变暗停表。直播或播放器未提供时长时不显示圆环，保持原有边框。
- **熄屏模式新增暂停 / 退出按钮**：任务进度圆环下方左右各新增一个圆形按钮，左侧控制任务暂停 / 继续（无运行中任务时置灰），右侧主动退出熄屏模式。两个按钮使用独立的小窗口跟随面板移动，注入期间同样临时让出触摸，不会拦截游戏点击。

### Changed

- **网页状态页的无限循环槽位与顶部一致显示「N / ∞」**：组合槽位此前只写「循环 3」，看不出是无限还是有限；现在无限循环写成「循环 3 / ∞」，与首屏「4 / ∞」同一套记法（App 端本来就显示「无限循环」）。这一步也顺带说明：槽位显示无限，是**组合配置里该槽位的「重复次数」为 0**（0 = 无限循环），不是显示层把有限次数读丢了。
- **监控页的时长数字改为等宽（tnum），秒数跳动不再左右抖**：默认字体里「1」比「8」窄，秒级刷新的时长每次进位，后面的单位、「/ 14:00」这类分隔符都会跟着左右移。照熄屏挂机时钟的做法把数字固定成等宽：App 侧新增 `TabularNumbers`（OpenType `tnum`，中文单位仍用原字体），用在设备监控的数值行与组合槽位行；网页状态页给组合槽位行和页脚补上 `font-variant-numeric: tabular-nums`（首屏大字与统计卡本来就有）。实测槽位行宽度在 5 次采样（01:40 → 02:01）里保持 604px / 748px 完全一致。
- **组合运行的时间显示改为「当前这一轮」**：页面顶部的「已运行」已经是整段的总时长，组合卡片里再重复一遍没有信息量。`/api/status` 的槽位新增 `loopElapsedMs`——执行器在真正拿到派发权、开始一轮时才起算，轮末定格，轮间等待 / 首轮等待期间停在上一轮的时长上（暂停时长不计入）。网页与 App 设备监控的槽位行因此变成「循环 3 / 50 · 动作 2/8 · 本轮 04:21」或「循环 3 / 50 · 循环间隔 · 已等待 03:58 / 14:00」，等待进度精确到秒，不再整分钟才跳一次。

### Fixed

- **平板页面无法上下滑动**：平板 / 折叠屏此前仍启用展开式大标题顶栏，MIUIX 的 `TopAppBar` 会把纵向滚动手势全部吞掉——tap / 横向滑块都正常，只有列表滑不动。真机（Xiaomi Pad 8 Pro）上把窗口高度压到断点以下退回小顶栏后，同一页面立即恢复滚动；同一高度、只把宽度从 710dp 调到 720dp 的 A/B 也复现了这个分界。现在大标题只在手机竖屏这类窄窗口启用，宽度达到 medium 及以上统一使用 `SmallTopAppBar`，也不再挂那颗会吃掉手势的 `nestedScrollConnection`。
- **手机端「设备监控」偶发「连接中断 + Read timed out」**：`/api/status?wait=1` 会把连接挂起最多 55 秒且期间不收发任何字节。电脑浏览器一直醒着，所以网页端看起来正常；手机端一切后台 / 息屏，进程会被系统冻结、Wi-Fi 也会进省电，这条挂起的请求往往等不到响应，直到客户端 70 秒读超时才抛 `SocketTimeoutException: Read timed out`。更糟的是 `LaunchedEffect` 重启（切后台回来、点「立即刷新」）只是取消了协程，阻塞读照样跑到超时，于是每次重启都留一条僵尸长轮询，既占着服务端处理线程、又和下一次请求抢同一条链路。现在：
  - 监控页只在**可见**时轮询：`ON_STOP` 直接取消循环（分屏里另一侧有焦点时仍算可见，继续刷新），`HttpURLConnection` 实现会在取消时主动 `disconnect()`（Android / 桌面两套实现都改了），连接立刻释放，不再有僵尸请求；
  - `ON_START` 立刻用 `since=0` 取一份新快照（服务端对 `since=0` 立即返回），回到页面就是最新的，不用等旧请求自然超时，也不会再看到上一轮的红色「连接中断」；
  - 读超时改为按对方上报的 `longPollMs` 计算（+15 秒余量），旧服务端没有该字段时仍按 55 秒兜底，跨版本混用不会误判；
  - 单次失败先把状态显示成「重连中 / 正在重试」并在 1 秒内重试，连续失败才显示「连接中断」并退到 5 秒间隔，切后台、换 Wi-Fi 这类单次抖动不会再闪红。
- **状态接口的长轮询挂起上限从 55 秒收紧到 20 秒**：`StatusWebServer.STATUS_LONG_POLL_MS` 改为 20 秒，并在 `/api/status` 里新增 `longPollMs` 告诉客户端。手机端 Wi-Fi 省电、Doze、路由器 / 运营商的空闲连接回收都在 30–60 秒量级，挂起越久，一条被中间设备悄悄丢掉的连接就越晚才被发现。状态变化仍然是即时返回，只有空闲时才每 20 秒校准一次。
- **长轮询等待改用单调时钟**：`awaitChange` 以前用 `System.currentTimeMillis()` 算截止时间，系统对时 / 时区调整造成一次回拨就会把「最多 20 秒」拉长到超过客户端的读超时，从而误报「连接中断」。现在用 `SystemClock.elapsedRealtime()`，等待时长只受真实流逝时间影响。
- **状态服务不再因为一次瞬时错误「假装在运行」**：`acceptLoop` 以前任何 `accept()` 异常都会 `break` 退出循环，设置页仍显示「运行中」但实际不再接受连接；现在只有监听套接字被关闭才退出，其余错误记日志后继续，并在派发失败时关闭客户端连接。请求头的读取超时同时从 5 秒放宽到 10 秒，弱网下慢半拍发完请求头不会被直接掐断。
- **网页状态页回到前台立即重连**：`status.html` 监听 `visibilitychange` / `focus` / `online` / `pageshow`，一回到前台或网络恢复就中止挂起的旧长轮询并立刻取新快照；每次请求带 `AbortController` 超时（按 `longPollMs` + 15 秒），对端不响应时主动重试，不会永远停在「实时」；首次重试间隔也从 5 秒缩短到 1 秒。

## v1.1.1 - 2026-11-14

新增局域网只读网页状态页与 App 内「设备监控」，状态页沿用 MIUIX 视觉、支持地址复制、本地计时与长轮询；手柄标定新增转屏、穿透与音量减键退出，同时修复窗口模式退回桌面与转屏后悬浮球越界。

### Added

- **App 内「设备监控」页（读取对方的 `/api/status`）**：设置 → 网页状态页新增「查看其他设备」入口，输入另一台设备的 IP 与端口后，App 直接通过 HTTP 长轮询读取对方的 `/api/status`，把 JSON 解析成原生列表展示——连接状态、当前脚本与执行状态胶囊、循环进度条、轮次 / 已运行 / 当前动作 / 循环间隔 / 首轮等待、跳过数与提示信息；组合运行额外展示 A/B 槽位的角色、脚本、循环与单轮进度，另外列出最近一次运行结果、脚本库（动作数、循环配置、大小）、运行环境（输入方式、无障碍、悬浮窗、Root、手柄、黑屏挂机配置、电量）与设备信息（版本、Android、状态接口地址、运行时长）。不内嵌 WebView，连接后通过长轮询刷新：脚本状态变化即时更新，平时约每分钟校准一次，运行时长由本地时钟每秒推进；只读展示。地址输入支持直接粘贴 `192.168.1.5:8720` / `http://192.168.1.5:8720/`，主机内嵌端口优先于端口输入框。最后连接的地址持久化在 `AppSettings.remoteMonitorHost` / `remoteMonitorPort`，下次打开自动预填。Android 清单补充 `usesCleartextTraffic` 以允许局域网明文 HTTP。
- **只读网页状态页（局域网）**：设置 → 新增「网页状态页」分类，打开开关后 App 进程内启动一个极简 HTTP 服务（`StatusWebServer`，仅 `ServerSocket`，无第三方依赖），同一局域网内的电脑 / 平板用浏览器即可查看运行状态。页面为内嵌的 `assets/web/status.html`：当前脚本、状态徽章、循环进度条、已运行时长、当前动作、跳过数、循环间隔 / 首轮等待；组合运行额外展示 A/B 两个槽位的状态、循环数与单轮进度；同时列出上次运行结果、脚本库（动作数、循环配置、更新时间）与运行环境（输入方式、无障碍、悬浮窗、Root、手柄、通知使用权、屏幕、电量）。页面通过长轮询刷新：脚本状态变化即时更新，平时约每分钟校准一次，运行时长由本地时钟每秒推进，并带断线重连提示。JSON 快照在 `/api/status`，页面自身在 `/`；服务只读、不提供任何控制接口。端口默认 8720，被占用时自动尝试 8721–8729；监听 `0.0.0.0` 并优先展示局域网 IPv4 地址，Wi-Fi 在服务开启后才连上也会在 5 秒内刷新出访问地址。开关默认关闭，持久化在 `AppSettings.webStatusEnabled`，服务随 App 进程启停（完全退出应用后地址失效），需要新增 `INTERNET` 权限。设置页实时显示全部可访问地址，并提示访问范围与生命周期。视觉上沿用 MIUIX / HyperOS 设计令牌：浅色为白底 + `#F7F7F7` 分组卡片，深色为 `#242424` 底 + 黑色卡片，品牌主色固定 `#2655FF`；分区标题置于卡片外、状态使用实色胶囊、列表行带内缩分隔线，与 App 设置页保持同一套视觉语言。页面还会读取 `AppSettings.themeMode` 跟随 App 的浅色 / 深色设置，`SYSTEM` 时交给浏览器 `prefers-color-scheme`。
- **标定层「暂时穿透」**：悬浮球长按菜单新增「穿透」——把整个标定窗口临时设为 `FLAG_NOT_TOUCHABLE`，全部触摸落到下层真实页面，便于用户先启动游戏、进入带目标按钮的场景，再恢复拖拽标定（穿透期间按键芯片保持可见作为位置参照）。因为穿透后悬浮球自己也点不到，新增独立的常驻小型悬浮窗 [CalibrationPassthroughWindow]「恢复标定操作」胶囊（顶部居中、`WRAP_CONTENT`、`FLAG_NOT_FOCUSABLE`，不遮挡真实页面），点按恢复标定层触摸并撤掉自己；胶囊若因权限问题加挂失败会立即把触摸还给标定层，避免用户失去唯一操作入口。穿透期间长按音量减键退出仍然可用。`GamepadCalibrationWindowHost.setTouchable` 负责切换 `FLAG_NOT_TOUCHABLE`（与黑屏挂机 `setCaptureTouchable` 同款机制）。
- **手柄标定支持「转屏」一键横屏**：开始标定后退到桌面，而桌面通常锁竖屏、手柄游戏是横屏，标定层的悬浮球长按菜单因此新增「转横屏」开关——用一个不可见、不可触摸的 `TYPE_APPLICATION_OVERLAY` 窗口携带 `screenOrientation = SCREEN_ORIENTATION_LANDSCAPE` 参数，在其可见期间把整块屏幕（含桌面）固定为横屏，再点一次「恢复方向」移除窗口恢复系统方向（第三方屏幕方向控制类应用的标准做法，与标定悬浮层共用「显示在其他应用上层」授权，无新增权限）。画布随屏幕旋转缩放后，`GamepadCalibrationViewModel.ensureLayout` 检测到画布横竖翻转时会按新方向重铺一次默认布局（含已配置的标定坐标——它们本来就落在横屏空间里）；从竖屏桌面进入横屏游戏时的整体错位问题也由此一并解决。补充 `ViewModelTest.calibrationRelayoutsWhenCanvasOrientationFlips`。
- **标定期间长按音量减键退出绑定流程**：标定层盖在真实游戏页面上，此前想中途放弃只能长按悬浮球找「取消」。现在标定存活期间长按音量减键（与黑屏挂机同款 600ms 阈值）直接停止标定服务并 Toast「已退出手柄按键标定」；按下到抬起之间的音量减键事件全部吞掉，不会误调音量。无障碍服务的音量减键长按退出处理从黑屏挂机泛化为统一入口（`handleVolumeDownExitKey`）：黑屏挂机优先，其次手柄标定层。标定层顶部提示条与设置页 / 编辑器的「标定手柄按键位置」确认弹窗文案同步补充该退出方式。

### Changed

- **App 窗口模式下开始标定不再退回桌面**：自由窗口 / 分屏运行时 `AppGraph.mainActivity.isInMultiWindowMode()` 命中，`AndroidGamepadCalibrationController.arm` 留在原地不执行 `goHome`，用户可同屏打开真实游戏页面并标定；全屏运行仍退到桌面。
- **网页状态页访问地址支持点击复制**：设置 → 网页状态页中的每个局域网地址行现在可点击，点击后用 `ScriptTransferController.copyToClipboard` 把完整 `http://ip:port` 写入系统剪贴板，并 toast「访问地址已复制」，方便直接粘贴到另一台设备的浏览器。
- **网页状态页的已运行 / 间隔 / 首轮等待停在整分钟**：执行器对长间隔与首轮等待按分钟上报一次进度，页面直接展示快照值，两次上报之间会一直停在 `00:00`。`StatusWebServer` 现在用 `ComboProgress.liveElapsedMs`、`ComboSlotProgress.updatedAtEpochMs` 以及单脚本快照的观察时间做挂钟插值，按秒补齐已运行时长、循环间隔与首轮等待；组合槽位的「循环间隔 6/14 分钟」「等待首轮 6/26 分钟」文案也改为实时生成，到下一次上报时自然对齐。
- **网页与 App 设备监控的时长改为本地计时**：`/api/status` 的已运行、间隔、首轮等待作为锚点，网页和 App 监控页各自每秒本地推进，并在每次轮询响应到达时重新校准偏移；暂停 / 停止时自动停走，执行器按分钟上报也不会再让显示卡住。服务端补充了槽位的 `intervalTotalMs` / `startDelayTotalMs`，客户端据此重建「循环间隔」「等待首轮」文案。
- **状态接口改为长轮询**：`/api/status` 支持 `wait=1&since=<stateVersion>`，脚本开始 / 暂停 / 停止、运行结束、悬浮球就绪态变化会立即返回；没有事件时最多挂起约 55 秒，作为每分钟一次的校准。网页与 App 设备监控都改用该协议，不再每 2 秒轮询，平时由本地时钟推进时长。

### Fixed

- **手柄标定手动转横屏后悬浮球跑到屏幕外**：`GamepadCalibrationPanel` 只在首次测量时定位悬浮球，竖屏转横屏后旧坐标（尤其是纵向位置）仍按竖屏画布计算，悬浮球连同长按菜单里的「保存并退出」一起落到可见区域之外。现在画布尺寸变化时会把悬浮球位置夹取到新画布的可见范围（首次仍默认底部居中），转屏、分屏拖拽改变尺寸后主控制按钮始终可达。
- **窗口模式下开始运行不再退回桌面**：`AndroidOverlayManager.goHome` 在 `AppGraph.mainActivity.isInMultiWindowMode()` 命中时改用 `moveTaskToBack(true)` 收起 App 任务，悬浮球留在当前窗口之上，用户可以直接操作原本同屏的应用；全屏运行仍按原行为回到桌面。

## v1.1.0 - 2026-11-12

挂机期间来电、闹钟响铃自动退出黑屏并暂停脚本，挂断 / 停响后自动恢复黑屏挂机；黑屏挂机进度圆环下方新增「距下一轮开始」的剩余时间倒计时。

### Added

- **挂机重要情况自动让出屏幕 + 结束后自动恢复**：黑屏层会盖住整屏，此前来电或闹钟响铃时用户看不到、也点不到，只能长按音量减键退出；挂断后还得手动重新打开黑屏。现在挂机期间检测到**来电 / 通话**与**闹钟**会先暂停脚本、再撤掉黑屏层（顺序不能反，否则撤层瞬间仍在途的手势会落到来电界面或闹钟按钮上），并 Toast 提示「检测到来电 / 闹钟，已退出黑屏挂机并暂停脚本；结束后自动恢复」；挂断电话 / 闹钟停响后延迟 2 秒（让系统挂断动画先走），若脚本仍在运行、用户没手动退出黑屏，则自动恢复黑屏层 + 继续脚本执行，Toast 「已恢复黑屏挂机并继续运行」。两路信号互补：`IdleCallMonitor` 每 500ms 轮询 `AudioManager.getMode`，命中 `MODE_RINGTONE` / `MODE_IN_CALL` / `MODE_IN_COMMUNICATION` 即触发，读取音频模式不需要任何权限；`AutoRunnerNotificationListener` 另外识别 `CATEGORY_CALL` / `CATEGORY_ALARM` 的通知，覆盖响铃期间不改音频模式的第三方通话应用。CallMonitor 在触发 start 后不立即 stop，继续轮询等待音频模式回到挂机前的基线；NotificationListener 在那条来电 / 闹钟通知被系统撤掉时补发 resolved。两条 resolved 信号都汇入同一条恢复路径。进入挂机时的音频模式作为基线，游戏内语音或通话中再开挂机不会被立刻踢出。整个 interruption 监听从 `IdleScreenOverlay` 提升到无障碍服务 / 悬浮窗服务层：overlay 自己 hide() 时不再一并清掉 callMonitor 和 feed.observer，它们会在自动退出后继续存活、等待 resolved；overlay 构造函数也因此去掉了 `onInterruption` 参数。用户**主动干预**时不会自动恢复：长按音量减键 / 悬浮球菜单手动退出黑屏、或脚本已被手动停止，都会清掉自动恢复标记，resolved 信号到达时检查不通过、直接放弃。该行为不受「显示手机通知」开关影响，也不依赖「电话状态」权限；与弹窗守护共用同一次挂机的 `hangDialogTriggered` 标记，不会重复暂停 / 重复 Toast。
- **双任务按轮顺延，动作不再交错**：组合运行中一轮动作（含轮内延时）现在整体占用动作派发权；B 到点（首轮延迟结束或循环间隔结束）时若 A 正在执行本轮，B 会顺延到 A 本轮动作全部执行完毕再开始，而不是插在 A 的两条动作之间。`ActionDispatchGate` 新增 `runRound`，`AutoRunnerScriptExecutor` 按轮持锁、轮内直接派发；循环间隔与首轮等待仍在轮外、不占锁。补充 `ActionDispatchGateTest.holdsTheGateUntilTheWholeRoundFinishes` 与 `ExecutionControllerComboTest.theSecondSlotWaitsUntilSlotAFinishesItsRound`。
- **Xposed 超级岛解锁模块并入主 App，不再单独打包**：删除 `:autorunner-xposed` 模块，`AutoRunnerXposed` 迁到 App 的 `cn.helilab.autorunner.xposed` 包；主 APK 增加 `xposedmodule` 清单声明与 `META-INF/xposed/java_init.list` / `module.prop`，以 `compileOnly` 引入 libxposed API，release 构建补充对应的 keep 规则。root-module 的 `build.sh` / `service.sh` / `install_focus_unlock.sh` / `uninstall.sh` 不再安装或卸载单独的解锁 APK，只检测主 App 已安装后写入 `/data/local/tmp/autorunner_root/focus_unlock` 标记。
- **复制动作支持两种落点**：动作列表与管理面板的「复制」保持原有行为，副本插在当前动作正下方，方便在同一位置继续微调；新增「复制到末尾」，把副本追加到动作列表最后一个，用于把同一动作补到循环末尾。`ScriptEditorViewModel.duplicateStep` 新增 `atEnd` 参数（选中项跟随到副本位置），并补充单元测试；管理按钮改为紧凑样式，窄屏或平板分栏下「上移 / 下移 / 复制 / 复制到末尾 + 删除」也不会溢出被裁切。
- **黑屏挂机圆环剩余时间**：进度圆环下方新增一行更淡的倒计时，显示距下一轮开始还剩多久——组合运行两个圆环各显示自己的剩余时间，单脚本在首轮等待 / 循环间隔阶段显示，其余阶段（动作执行中）因没有逐动作耗时、估算反而误导而不显示。满 1 分钟按分钟向上取整（`14m`），不足 1 分钟显示秒数（`45s`）；暂停时挂钟不再推进，剩余时间随之冻结。核心层新增 `ComboSlotProgress.remainingCycleMs`（首轮等待返回距第一轮开始的时间，其余阶段为 `cycleFractionAt` 的反面并包含循环间隔），并补充对应单元测试。

### Changed

- **时钟行按「圆环 + 剩余时间」整块排版**：`clockRowHeight` / `drawRings` 改用 `ringBlockHeight`（圆环 + 间距 + 文字高度），时钟与圆环仍保持同心、只向下扩展，秒数与剩余时间变化都不会改变面板宽度。

## v1.0.9 - 2026-10-28

单脚本运行也能上小米超级岛；黑屏挂机时钟行新增执行进度圆环，媒体歌名超长改为跑马灯；修复黑屏层可触摸窗口拦截脚本注入点击、时钟秒数导致面板抖动等问题。

### Added

- **单脚本运行的小米超级岛焦点通知**：此前超级岛只在组合运行时上报，普通脚本运行仍只有普通通知。现在 `ExecutionFocusIsland.buildSinglePayload` 为单脚本生成「脚本名 + 循环 n/N + 已运行 mm:ss」的 `baseInfo`、一条 `progressInfo` 进度条，以及大岛 A 区一张运行时生成的百分比圆环位图（`miui.focus.pic_single_ring`，环内显示 0–100 数字）；`ExecutionNotifications.buildFocusIsland` 在组合运行时仍上报 A/B 双进度，否则回退单脚本负载；`AutoRunnerOverlayService` 的 5 秒 ticker 从「仅组合」扩展到任意执行中状态，停止 / 完成时清理。调试 `focus_payload` 同步支持单脚本。
- **黑屏挂机显示执行进度圆环**：挂机期间时钟行两侧新增执行进度圆环——组合运行在左右分别显示 A / B 圆环，单脚本只在右侧（电量下方）显示一个百分比圆环；进度优先取首轮等待 / 循环间隔的插值，否则取当前轮动作完成度，逐帧按时间重算，等待阶段也平滑推进。运行中为青色、暂停时变琥珀色；圆环数量变化时才重新测量面板，空闲 / 结束自动收起。
- **黑屏挂机媒体歌名跑马灯**：超长歌名不再以省略号截断，而是在面板内容区内逐帧左移无缝循环（两段文本间隔 48dp），曲目切换时从头开始；面板宽度固定为「时钟 + 左右圆环」槽位，歌名长度与圆环数量不再改变边框尺寸。

### Fixed

- **黑屏挂机时脚本注入的点击被悬浮窗拦截**：`TYPE_ACCESSIBILITY_OVERLAY` 黑屏层盖住了悬浮球，但球窗口仍可触摸，注入点击落在球矩形内会被吞掉、无法下传到游戏；现在进入黑屏时把悬浮球窗口设为 `FLAG_NOT_TOUCHABLE`，退出黑屏恢复。媒体控制按钮窗口同理：新增进程内 `IdleInjectionPassthrough`，无障碍 `dispatchGesture` 与 Root `input` 在注入前按「动作时长 + 600ms 余量」临时让出触摸，结束后自动恢复，真实手指仍可点按按钮；重叠注入取最大截止时间，不会提前恢复。
- **黑屏挂机时钟随秒数跳动 / 面板忽宽忽窄**：此前秒数变化会重新测量整个面板，某些秒数字形稍宽就触发省略号截断，下一秒又恢复，表现为时间疯狂乱跳。现在时钟使用固定槽位宽度（按 `88:88:88` 预留）与居中对齐，秒数变化只重绘不重排；面板宽度恒定，不再随歌名、圆环或秒数变化。

### Changed

- **黑屏挂机面板标题简化**：顶部标题由「AutoRunner 挂机中」改为「AutoRunner」，面板宽度固定后标题与右上角电量标识的排布保持稳定。

## v1.0.8 - 2026-10-26

新增「组合」页支持两段脚本并行运行；黑屏挂机补齐通知看板、媒体控制、电量与超级岛焦点通知、弹窗守护；脚本编辑页显示循环任务预计总时长；修复媒体按钮抖动与悬浮球菜单被裁切。

### Added

- **组合运行（两段脚本并行）**：新增「组合」页，可把两段脚本放进同一个运行会话。A 立即进入循环，B 按可配置的**首轮延迟**跟进（例如 A 每 14 分钟一轮、B 每 50 分钟一轮，并让 B 在组合启动 10 分钟后才开始第一轮）；首轮之后 B 仍按自己的循环间隔推进。实现上 `ExecutionController.startCombo` 为 B 槽位创建独立执行器，两个执行器共享 `ActionDispatchGate`（`Mutex`）串行化手势派发，避免并发 `dispatchGesture` 互相取消；状态与进度聚合为一份 `state` / `progress`，悬浮球、通知栏、屏幕常亮与键盘/鼠标映射无需区分单脚本或组合，组合页另有 `comboProgress` 展示两个槽位的循环数、当前动作、首轮等待与循环间隔。启动沿用「武装到悬浮球 → 回到桌面 → 单击悬浮球开始」流程；组合配置持久化在 `combo.config`。`.arscript` 的 `execution` 块新增可选 `startDelayMs`；调试通道新增 `run_combo`。
- 调试广播 `state` 增加组合运行的逐槽位循环计数；`--es destination combo` 可直接打开组合页。
- **小米超级岛状态通知（组合运行）**：组合运行期间新增独立焦点通知，按「文本组件 2 + 识别图形组件 1 + 进度组件 3」模板上岛：展开态显示「组合运行」标题、循环次数、当前运行时间，以及 `points=1` 的两段进度条（标题标注 A/B 各自循环进度）；摘要态 A/B 区各用一个运行时生成的圆环位图显示两个任务各自的当前循环进度（原生大岛没有两个独立进度字段），并提供 `ticker` / `aodTitle` 兜底。进度按「当前轮动作估算 + 间隔等待」计算，间隔期间用快照间插值平滑推进；运行中每 5 秒刷新一次，结束 / 停止 / 服务销毁时取消。仅 OS3 超级岛、且满足「配置 `com.xiaomi.xms.APP_ID`」或「安装 Root Bridge 的超级岛解锁模块」之一，并开启焦点通知权限时展示（`filterWhenNoPermission=true`）；两条路都没有时不会投递，避免留下无法上岛的普通通知。调试通道新增 `focus_payload` / `focus_permission`。
- **组合页操作改为右下角悬浮按钮**：导入、导出、开始组合统一成与脚本库 / 录制页一致的悬浮按钮，按「导入 → 导出 → 开始」从下往上排列；移除顶栏导入导出和「运行控制」卡片里的开始按钮，运行中自动隐藏开始按钮（暂停 / 停止仍在卡片和悬浮球里）；底部内容留白相应加大，避免最后一个卡片被按钮遮住。
- **组合页滑动优化**：滚动容器改为铺满整页（此前只有居中 720dp 宽，平板/宽屏从左右留白滑动不生效）；实时状态单独订阅 `comboProgress` / `lastReport`，进度每秒变化时只重组状态卡，不再带着两个滑杆、输入框和整条 LazyColumn 一起重组；各卡片加稳定 key。本机 `dumpsys gfxinfo` 连续滑动 2834 帧无 jank，说明至少在这台设备上卡顿不是渲染掉帧，更可能是滚动热区 / 外部悬浮窗遮挡。
- **页面底部留白统一**：脚本库、录制页、脚本编辑器、设置页分别加大底部 `contentPadding`，避免最后一张卡片或空状态被右下角悬浮按钮 / 底部操作栏遮住。
- **修复组合运行时前台通知消失**：此前把前台服务通知设成 `groupSummary` 以和超级岛焦点通知合并，但 MIUI 在分组只有摘要、没有子通知时会把整组隐藏，导致通知栏里看不到「组合：A + B 运行中」。已移除标准通知与焦点通知的 `setGroup` / `setGroupSummary`；前台通知恢复为独立常驻条目，焦点通知（若上岛条件满足）单独显示。
- **组合页表单对齐修复**：`重复次数` 标题原先使用 0dp 行内边距，导致它比 `选择脚本` / `循环间隔` 少缩进 16dp；现统一为 96px 对齐。`循环间隔` / `首轮延迟` 的数字输入框与单位下拉原先被塞在 endActions 里，窄屏下单位按钮只有 18dp 宽、文字被裁切，且 TextField 与 TextButton 默认高度不一致；现改为标题下方独立一行，数字框占满剩余宽度，单位按钮最小 88dp，两者固定同高 56dp。卡片保持整页宽度，不为悬浮按钮缩窄内容；只保留底部留白，保证滚到底时最后一张卡片不被按钮遮住。
- **组合任务导入 / 导出**：组合页右下角悬浮按钮提供「导入 / 导出」，使用自包含的 `.arcombo` 文件：`ComboBundle` 同时包含两段脚本原文、两个槽位的循环参数与 B 的首轮延迟；导入时先落盘嵌入脚本（已有相同内容则复用），再重映射槽位脚本 id 并保存组合配置，支持跨设备备份 / 分享。新增 `ComboBundleCodec`、`AndroidScriptTransferController` 独立组合文件选择器，以及 `.arcombo` 格式/版本校验。
- **组合页全宽滚动**：组合页的 `LazyColumn` 原先只有居中 720dp 宽，平板上从左右留白处开始滑动不会落到滚动容器；现在滚动容器铺满整页，内容通过 `BoxWithConstraints` 的左右内边距居中，边缘滑动也能滚动。
- **Root 模块：超级岛解锁（LSPosed）**：新增 `:autorunner-xposed` LSPosed 模块，随 Root Bridge 安装 `autorunner-xposed.apk`。模块在 `com.xiaomi.xmsf` 的 `AuthSession.getAuthError` 中清零错误码并返回成功，在 `com.miui.systemui` 的 `canShowFocusState` / `canShowFocusStateApp` 中只对 `cn.helilab.autorunner` 返回允许；实机日志从 `onAuthFailed / -300` 变为 `onAuthSuccess` + `updateDynamicIslandView`，无需平台 APP_ID。App 通过 `/data/local/tmp/autorunner_root/focus_unlock` 标记识别解锁模块；LSPosed 作用域（系统界面 + 小米服务框架）需在管理器中勾选一次。
- **超级岛双环**：原生大岛只有一个进度组件，无法并排显示两个独立进度圈；改为 A/B 区各一张运行时生成的圆环位图（`miui.focus.pics`），每个环内标注 A/B 并绘制该任务的当前循环弧。收起态空间很小，环与百分比会偏小；展开通知仍保留原生两段进度条、循环数和耗时。
- **超级岛鉴权配置**：debug 构建注入 `com.xiaomi.xms.BUILD_TYPE_DEBUG=true`，`com.xiaomi.xms.APP_ID` 改为通过 `autorunner.xiaomiXmsAppId` Gradle 属性注入（不填则为空）。新增 `focus_permission` 调试命令，打印 `canShowFocus`、协议、APP_ID、debug 标记与 `focus_notifs`。实机验证发现 payload 能正常 inflate，但 XMS 鉴权返回 `-300 scope mismatch`，需要小米开放平台为当前包名/签名开通超级岛 scope（见 docs/xiaomi-super-island/README.md）。
- **编辑器顶部显示循环任务预计总时长**：脚本编辑页顶部信息卡新增「循环任务预计总时长」，按用户在循环间隔控件里选择的单位（毫秒 / 秒 / 分钟）显示总时长，并附带「共 N 轮 · 每轮约 X · 轮间间隔 Y」的拆分；无限循环显示「无限循环」与每轮耗时，空脚本给出添加动作提示。总时长包含首轮延迟、每轮动作耗时与轮间间隔，间隔单位切换时同步刷新；「预览与校验」里的单轮耗时也改用同一单位。

- **黑屏挂机显示焦点通知（小米超级岛）状态**：`AutoRunnerNotificationListener` 在挂机期间额外识别带 `miui.focus.param` 的通知（外卖、打车、计时等仍在进行的服务），把负载解析成「应用名 · 主文案 / 补充说明 / 进度条」常驻显示在时钟下方：最多 2 条、按最近更新排序，服务结束（通知被移除或 `param_v2.cancel=true`）后立即消失。解析器同时兼容 MiPush 场景化模板（`scene=foodDelivery`）与 `param_v2` 模板，只保留展示字段，不持有完整 `Notification`。它与「显示手机通知」的 8 秒卡片是两条独立链路（新增 `idleFocusDisplay` 开关，默认开启，同样依赖「通知使用权」），同一条焦点通知不会再重复弹卡片。调试新增 `fake_focus` / `clear_focus` 命令，`hang_state` 增加 `focusObserved` / `showFocus` / `focusCount`。
- **黑屏挂机显示当前时间**：滚动文字块新增一行等宽字体的时 / 分 / 秒，每秒刷新；字体等宽避免秒数跳动时文字块左右抖动。时间随整个文字块缓慢反弹，不会固定在 AMOLED 同一位置。
- **黑屏挂机发光边框与电量指示**：滚动文字外加一圈圆角发光边框（多层描边模拟泛光，内部极淡底色），面板最大宽度限制为 430dp，超长内容在边框内截断。边框本体即碰撞边界：面板贴到屏幕边缘才反弹（旧版保留 24dp 安全距离），贴边时外层泛光由屏幕自然裁切。右上角显示电量百分比、电池图标与充电闪电标识：电池按电量填充，充电时变绿并叠加闪电，低电量（≤15%）显示红色；电量来自 `ACTION_BATTERY_CHANGED` 粘性广播，仅在黑屏层可见期间注册监听。
- **黑屏挂机媒体控制**：通过「通知使用权」调用 `MediaSessionManager` 读取当前播放会话，音乐播放时在滚动文字下方加入「上一首 / 播放暂停 / 下一首」三个按钮与歌曲信息（标题 · 歌手，取不到标题时退回应用名）。歌名过长时在面板边框内以省略号截断，不会撑大边框。按钮画在独立的、只有按钮大小的可触摸窗口中并跟随文字面板移动；按钮矩形之外的触摸仍通过 `FLAG_NOT_TOUCH_MODAL` 穿透给下层游戏。暂停后保留按钮（图标变为播放）以便恢复；会话消失或进入挂机时本来就处于暂停状态则不显示。缺少「通知使用权」时静默降级，不影响挂机本身。
- **媒体通知不再转发为挂机卡片**：媒体控制接管媒体会话后，`AutoRunnerNotificationListener` 识别 `CATEGORY_TRANSPORT`、`EXTRA_MEDIA_SESSION` 或 `MediaStyle` 模板的通知并直接丢弃，不再通过 `IdleNotificationFeed` 显示成普通通知卡片，避免歌曲信息在面板与通知卡片里重复出现。非媒体通知不受影响。
- 调试广播 `hang_state` 增加 `mediaControls` / `mediaSession` 字段（会话数、是否正在播放、当前标题），便于在实机确认媒体会话读取是否生效。
- **黑屏挂机显示手机通知**：新增可选的 `NotificationListenerService`（`AutoRunnerNotificationListener`），挂机期间把新到的手机通知以只读卡片叠在黑屏层顶部——应用图标 + 应用名 + 标题 + 正文，最多 3 条、8 秒后自动消失。通知只在黑屏层可见时收集，不落盘、不上传；卡片只读，因为黑屏窗口保持 `FLAG_NOT_TOUCHABLE`，触摸必须继续穿透给脚本。需要系统「通知使用权」（设置 → 悬浮窗 → 黑屏挂机 可开关与查看授权状态，默认关闭）；Root 模块会在开机与 `perms` 时把本应用并入 `enabled_notification_listeners`，并在 Android 15+ 授予 `RECEIVE_SENSITIVE_NOTIFICATIONS` appop 以读取验证码等敏感通知正文。
- **弹窗守护**：挂机期间监听无障碍窗口事件，发现**挂机后新出现**的应用窗口带有确认类文案（确定 / 同意 / 立即购买…）时，先暂停脚本、再自动退出黑屏挂机，并 Toast 提示。判定只认新窗口，游戏主界面常驻的确定 / 取消不会误报；系统窗口、输入法、Toast 一律忽略。扫描有 400ms 去抖与节点数 / 深度上限，默认开启，可在设置 → 悬浮窗 → 黑屏挂机 关闭。
- 调试广播新增 `hang_state`（通知使用权 / 敏感通知 appop / 通知看板 / 弹窗守护基线）与 `fake_notification`（向可见黑屏层投递一条测试通知）命令；`AutoRunnerNotificationListener` 在丢弃通知（开关关闭 / 取不到标题正文）时补打日志，便于区分「没收到」与「被过滤」。
- Root 模块同步处理通知使用权：`grant_permissions.sh` 授权时并入列表（读不到列表时不写入，避免清掉其它应用的授权）、`uninstall.sh` 卸载时移除；未装模块时 `su` 内联授权路径同样支持。

### Fixed

- **黑屏挂机媒体按钮抖动**：媒体按钮位于跟随面板移动的独立小窗口中，窗口位置此前被限制为最多每 40ms 更新一次，而面板在 60/120Hz 下逐帧平滑移动。按钮窗口因此以约 20–25fps 一跳 2–3px 地追赶面板，视觉上就是按钮相对边框来回抖动。现在只要像素位置变化就逐帧提交小窗口位置，按钮与面板同帧移动；实测 709 帧（约 120fps）内按钮相对边框的垂直偏移稳定在 ±2px 的像素取整范围内。
- **悬浮球贴近屏幕底部时长按菜单被裁掉**：菜单此前固定向球的下方展开、窗口 y 恒为球坐标，球在屏幕底部时按钮会渲染到可视区域之外。现在按球所在的上下半屏决定展开方向（下半屏向上展开、上半屏向下展开），窗口坐标按内容实测尺寸回推并整体夹取到屏幕内，球在屏幕上的位置保持不变；首帧用上一次菜单尺寸估算，避免展开瞬间的位置跳动。
- **长按展开的菜单重复出现运行 / 暂停按钮**：菜单里再次渲染了与悬浮球完全相同的主操作（运行 / 暂停 / 继续），录制状态下同样重复了「停止录制」。现在菜单只保留球本身不具备的动作，主操作只由悬浮球承载。

## v1.0.7 - 2026-10-17

悬浮球菜单新增「黑屏挂机」，整屏纯黑但保持屏幕点亮、注入的触摸继续穿透给下层游戏；脚本运行（含暂停）期间自动保持屏幕常亮；修复暂停时间被计入脚本总耗时的问题。

### Added

- **黑屏挂机**：悬浮球菜单新增「黑屏挂机」开关（运行 / 暂停 / 空闲均提供，录制与待录制菜单除外）。开启后收起菜单并添加一层全屏纯黑窗口，`FLAG_KEEP_SCREEN_ON` 让 display 保持点亮、`FLAG_NOT_TOUCHABLE` 让脚本注入的触摸照常落到下层游戏，从而绕开「display 熄灭后 InputDispatcher 丢弃注入触摸」导致的脚本空跑。窗口优先由无障碍服务以 `TYPE_ACCESSIBILITY_OVERLAY` 添加（MIUI/HyperOS 会把第三方全屏 `TYPE_APPLICATION_OVERLAY` 强制压到 80% 不透明度，无法纯黑）；无障碍服务不可用时回退普通悬浮窗，并把悬浮球重新置顶以便继续操作。层内仅有「AutoRunner 挂机中」提示文字，以约 18dp/s 沿屏幕边缘反弹，避免 AMOLED 长时间显示同一位置造成烧屏。
- **长按音量减键退出黑屏**：黑屏期间按住音量减键 600ms 即退出挂机；按下到抬起之间的事件全部由无障碍服务吞掉，不会触发系统调音量。部分设备长按期间不派发重复事件，松手时按实际按住时长再判定一次兜底；退出后残留到松手前的重复 DOWN / UP 也一并吞掉。悬浮窗服务销毁时自动关闭黑屏层。
- **黑屏挂机调试广播**：debug 构建支持 `adb shell am broadcast -a cn.helilab.autorunner.DEBUG_COMMAND --es command black_screen --ez enabled true|false`，便于自动化测试直接开关黑屏层。
- **脚本运行期间屏幕常亮**：执行器状态为运行 / 暂停时自动持有 `SCREEN_BRIGHT_WAKE_LOCK`（进程级、非引用计数、重复获取幂等），停止 / 完成后释放。脚本可能在没有 Activity 与悬浮窗的场景下运行（通知栏、Root 注入、后台唤起），WakeLock 可覆盖全部入口，避免屏幕超时熄灭后脚本空跑。

### Fixed

- **暂停时长不再计入脚本总耗时**：此前暂停期间 `elapsedMs` 仍随挂钟继续增长，进度与执行报告里的总耗时会把暂停时间算进去；现在暂停时记录 `pauseAt` 冻结计时，恢复时把暂停段从起始时间中扣除，耗时从中断点继续累计。

## v1.0.6 - 2026-10-16

脚本卡片新增「调试」开关，运行时逐步提示步骤序号与内容；键盘 / 鼠标映射改为仅在脚本待运行或运行期间监听，空闲时不再拦截输入。

### Added

- **脚本卡片「调试」开关**：脚本库每张卡片新增「调试」开关（按脚本独立持久化于 `AppSettings.debugScriptIds`）。开启后运行该脚本时逐步 Toast 提示「步骤 n/总数：动作内容」（动作被跳过时附带失败原因），便于在编辑 / 创建脚本时精准定位需要修改的动作位置。调试提示由执行进度快照的指纹（脚本 + 循环 + 步骤 + 文案）去重，不受「运行状态提醒」总开关与循环限频约束。

### Changed

- **键盘 / 鼠标映射仅在脚本待运行或运行期间监听**：此前只要「手柄模拟」相关开关开启，无障碍服务便全天候拦截物理键盘事件、并在开启鼠标右摇杆时持续捕获鼠标 / 触控板输入，导致其他应用里键盘按键被误吞、指针失灵。现改为仅当存在「待运行」脚本（已武装到悬浮球、等待点击开始）或脚本正在运行 / 暂停时才接管输入，其余时间按键与指针事件全部穿透给前台应用；监听窗口由进程级「待运行」标记（ExecutionController.armed）与执行状态实时驱动，脚本启动 / 停止 / 完成、悬浮球关闭、设置开关切换均即时生效，无需重启无障碍服务；窗口关闭瞬间自动抬起所有按住的摇杆与长按键指针、清掉排队点击，避免指针卡在屏幕上。

## v1.0.5 - 2026-10-11

键盘映射新增 WASD 按住模拟左摇杆与逐键长按输入；手柄标定新增右摇杆中心，鼠标 / 触控板可直接控制右摇杆；按压时长调整入口从标定页迁至设置页并支持一键整体调整；修复实机手机上 WASD 开关不显示的问题。

### Added

- **WASD 按住模拟左摇杆**：设置 → 手柄模拟 二级页新增「WASD 控制左摇杆」独立开关（依赖「键盘映射」，W/A/S/D 键位固定无需逐键标定）。开启后 W/A/S/D 合成一个指向已标定虚拟左摇杆（中心 + 半径）边缘的方向向量：单键上下左右、相邻两键 45° 对角、相反两键抵消回中；按下即从中心推杆并持续按住（`willContinue` 笔画保持指针按下），松开全部按键滑回中心抬起，按住期间变更按键只改方向不抬起。手势执行期间的按键变化排队到完成回调再派发（`dispatchGesture` 会取消在途手势），用户触摸抢占导致手势取消时若键仍按着则自动从中心重新按下。未标定摇杆中心时开关给出提示并禁用注入。
- **右摇杆中心标定**：手柄标定页新增「◎右」芯片（默认落在 R3 按键位置），与「◎左」并列，中心坐标按手柄模式分别持久化（`rightStickCenterX/Y/Configured`）。此前只有单一虚拟摇杆中心，鼠标 / 触控板推右摇杆无从计算目标点。设置页手柄模拟二级页同步新增「右摇杆中心」行，未标定时给出说明并可直接对话框微调或在标定页拖点。
- **鼠标 / 触控板控制右摇杆**：设置 → 手柄模拟新增「鼠标 / 触控板控制右摇杆」开关（需 Android 14+，已标定右摇杆中心）。开启时无障碍服务按需声明 `motionEventSources = SOURCE_MOUSE | SOURCE_TOUCHPAD`（仅 API 34+，关闭或条件不满足即撤回 0），捕获到的鼠标 / 触控板移动事件**不会下发系统**——鼠标即变成右摇杆：每次移动取「事件位置差 × 增益（30）」作为推杆向量并夹到摇杆半径内，位移越快推杆越满；停移 100ms 或指针离开后笔画收回中心抬起。服务侧摇杆状态机重构为左（WASD）/右（鼠标）两个独立槽位，单次手势只携带发生变化一侧的笔画，两侧可同时使用（如 WASD 走位 + 鼠标视角）；任一侧取消（用户触摸抢占）仅重置双侧按需从中心重按。开关与事件捕获由设置 Flow 实时驱动，无需重启无障碍服务。
- **键盘映射按键长按输入**：逐键映射对话框新增「长按（按住到松开）」开关。开启后该键按下即注入 `willContinue` 笔画保持指针按住，直到物理键抬起才收笔抬起，按住时长完全由按住时间决定（不再使用按压时长字段）；未开启的按键保持原有「按下注入一次固定时长点击」行为。长按期间该键的自动重复 DOWN 与 UP 事件全部吞掉，不会漏给前台应用；手势执行中按住状态排队等完成后再派发，被用户触摸抢占时自动收笔并在键仍按着时重新按下。
- **轻推 WASD**：WASD 模拟左摇杆下短促点按一下即注入一次「推杆—回中」，把角色轻推一小步，按住不放才持续推满——谁说键盘不能像 PS 手柄那样轻推摇杆走细碎小步。
- **手柄模拟一键统一按压时长**：设置 → 手柄模拟 二级页新增「整体按压时长」滑块（20–2000ms，20ms 步进），拖动一次即把当前手柄类型的全部已映射按键改为该时长（持久化时按 20..10000ms 夹取），时长随映射按手柄模式分别保存，回放时各按键按各自时长注入触摸。部分设备 / 游戏对按压识别时长不同（60ms 可触发、部分需 200ms 以上），不触发时整体调大即可，不必逐个按键调整；单个按键仍可在下方按键列表的映射对话框里单独覆盖。

### Fixed

- **实机（手机）上「WASD 控制左摇杆」开关不显示**：该开关此前嵌套在「键盘映射」且与平板键盘映射等条目一起被 `isTabletDevice`（最小宽度 ≥ 600dp）门槛包裹，手机实机渲染不到它；现将其移出手柄模拟二级页的平板条件块无条件展示，服务侧 WASD 注入入口闸门同步降为仅依赖「手柄模拟」总开关（逐键点击仍单独受「键盘映射」控制）。

### Changed

- **按压时长编辑入口从标定页迁至设置页**：手柄标定页不再提供逐键的时长编辑气泡，标定只负责位置；时长改由设置页手柄模拟二级页的「整体按压时长」滑块统一调整，单个按键仍在按键列表的映射对话框里单独覆盖。

## v1.0.4 - 2026-10-10

修复设置二级页面按系统返回键直接回落首页的问题；手柄标定页支持为每个按键单独设置按压时长，适配不同设备的触发阈值；Root 模式下 App 重装/更新后被重置的权限可按需自动补授；构建链迁移至 Gradle 9.8 与 AGP 9 专为 KMP 提供的新插件。

### Added

- **手柄标定页可手动设置按压时长**：点按任意按键圆形节点（与拖拽自动区分）即在该按键附近弹出时长编辑器，含滑块（20–2000ms，20ms 步进）与 60/150/300ms 快捷预设；时长随映射按手柄模式分别保存，回放时各按键按各自时长注入触摸。部分设备 / 游戏对按压识别时长不同（60ms 可触发、部分需 200ms 以上），不触发时可直接在标定页调大。
- **Root 模式权限按需自愈**：守护进程新增 `perms` 命令，与既有 `a11y` 无障碍自愈同构；授权脚本补授 MIUI 专有 appop（`10008` 自启动、`10021` 后台弹出界面），并对每一项授权做回读校验，不再被命令的假成功蒙蔽。App 在设置页检测到通知 / 悬浮窗权限缺失时自动下发一次补授（事件驱动，无轮询），稍后重读刷新 UI。
- **共享模块测试在 Android 主机目标运行**：`androidLibrary` 启用 `withHostTest`，commonTest 用例不再只跑 desktop 目标，同时消除「commonTest 存在但未启用 android host test」的构建告警。

### Fixed

- **设置二级页面按系统返回键不再回落首页**：此前设置页只处理了顶栏返回箭头，系统返回键事件冒泡给外层 Shell 的全局 BackHandler，被直接带回脚本库首页；现在窄屏处于权限、外观、执行等二级分类页时，按返回键先回到设置分类列表，再按一次才回首页（内层 BackHandler 优先消费）。宽屏双栏布局行为不变。
- **Root 模块在 App 重装/更新后无法授予通知、悬浮窗权限**：模块此前只在开机时授权一次，而重装或商店更新会把 `POST_NOTIFICATIONS` 运行时权限与 `SYSTEM_ALERT_WINDOW` appop 重置为默认拒绝（实测为 `granted=false` / `ignore`），须等下次重启才恢复；现由 App 检测缺失后经 `perms` 命令即时补授。另有**双路径兜底**：装了模块走守护进程，同时若 su 已授权再内联直授——用户装了新 APK 但还没重刷模块（旧守护进程不认识 `perms`）时也能立即生效。守护进程路径需在 App 内导出并重刷一次模块（随 APK 打包的 zip 已含新脚本）。

### Changed

- **Release 工作流改为单一触发源**：`android-release.yml` 删除 `push tags` 触发，仅保留「发布 Release」与手动 `workflow_dispatch`；此前推 tag 与发布 Release 会把同一版本各打包一次，挂附件步骤同步去掉不再需要的自动建 Release 兜底。发布流程变为推 tag 后在 GitHub 发布 Release 即触发打包。
- **构建链迁移至 Gradle 9.8 + AGP 9 新 KMP 插件**：Gradle 9.4.1 升级至 9.8.0；`autorunner-core` / `gamepad` / `ui` 三个共享模块由 `com.android.library` 改为 `com.android.kotlin.multiplatform.library`（`androidTarget {}` → `androidLibrary {}`，删除顶层 `android {}`）；`autorunner-app` 去 KMP 化变为标准 Android 应用（AGP 9 内置 Kotlin，源码目录 `androidMain → main`、`androidUnitTest → test`）；临时兼容开关 `android.builtInKotlin` / `android.newDsl` 随之移除，AGP 废弃告警清零。
- **设置页底部留白**：分类列表与二级页的滚动内容底部增加 16dp 呼吸位，不再与底部 tab 紧贴；宽屏双栏布局不变。
- **Release 开启 R8 代码与资源裁剪**：此前 release 关闭混淆（`isMinifyEnabled=false`），Compose / MIUIX / androidx.core 等框架整包打入；现开启 R8 树裁剪与资源压缩，release APK 由 25 MB 降至 3.3 MB（约 −87%），DEX 由 30 MB 降至 3.1 MB。项目无反射调用、序列化走编译期生成，零自定义 keep 规则且 R8 无告警；新增 `proguard-rules.pro` 作为规则入口，debug 构建行为不变。

## v1.0.3 - 2026-10-09

修复测试审查发现的多处代码缺陷与真机崩溃隐患，循环任务通知新增间隔进度显示，CI 补齐测试与 lint 门禁，全项目注释汉化。

### Added

- **通知栏显示循环间隔进度**：进入循环间隔后，通知文案追加「间隔 7/14 分钟」（已过时长/总时长；间隔不足 1 分钟时按秒显示）。上报粒度跟随文案精度自适应——≥1 分钟的间隔每 60 秒刷新一次（14 分钟间隔全程仅 15 次更新），不足 1 分钟才按秒刷新，避免高频通知 IPC 造成额外功耗；间隔结束后文案自动消失。间隔等待仍可被「停止」按钮立即中断。
- **CI 补齐质量门禁**：`android-release.yml` 新增「Run unit tests」与「Run Android lint」两步，测试或 lint 不通过即中止，不再产出 Release 包。
- **app 模块补齐单元测试**：此前 app 模块零测试；新增 `RootInputProtocolTest`（Root 注入参数协议，8 例）、`MatchesAccessibilityComponentTest`（无障碍组件匹配，6 例）等共 16 个用例，并为 `androidUnitTest` 补上 `kotlin("test")` 依赖。

### Fixed

- **循环任务执行状态不再跨 run 泄漏 / 串扰**：每次执行使用独立计数器与独立停止信号（`RunCounters` + 单调 runId 守卫），被淘汰的旧 run 不再回写状态 / 进度 / 报告，循环次数与耗时不会被新 run 重置；`stop()` 可即时中断间隔等待，间隔走完后不会再"复活"执行动作（真机排查记录见 `debug-loop-interval-not-applied.md`）。
- **录制触摸镜像标记用 `try/finally` 保护**（`mirrorInFlight`）：镜像回放抛异常时不再永久卡住后续录制。
- **悬浮窗服务 `startForeground` 失败时 `stopSelf`**，避免前台通知失败后服务变僵尸。
- **脚本识别误判修复**（`looksLikeScript` 判断条件修正）：非脚本内容不再被误当 `.arscript` 解析。
- **超长按键文本校验补全**：`MAX_KEY_TEXT_LENGTH`（10_000）超限由警告升级为 `ERROR`，导出前即可拦截非法脚本。
- **同名脚本唯一化扫描修复**（`uniqueBaseName` 按最大后缀递增）：导入 / 保存重名脚本不再因扫描范围不足而覆盖已有脚本。
- **Android 14 及以下设备无障碍服务连接崩溃修复**：`motionEventSources` / `setMotionEventSources` 为 API 34+，`minSdk 28` 下 `onServiceConnected` 会抛 `NoSuchMethodError`；现已加版本守卫（Android Lint NewApi 揪出）。
- **Root 注入参数协议与无障碍组件匹配逻辑抽为可测纯函数**（`rootInputArgs` / `rootPx`、`matchesAccessibilityComponent`），配套测试锁定行为。

### Changed

- **全项目英文注释翻译为中文**：约 1000 行注释覆盖 core / ui / gamepad / app 四个模块；KDoc 符号引用 `[...]`、`§章节号`、代码示例与字符串、标识符原样保留。

## v1.0.1 - 2026-10-08

修复手势回放失败被吞、横屏打孔屏坐标偏移两处真机问题，并校正手柄标定默认键位。

### Fixed

- **手势构建失败不再被静默吞掉**：`buildGesture` 此前用 `runCatching{}.getOrNull()` 把所有异常统一兜底成 `null`，坐标越界等真实失败会被误报成「不支持的动作」，真机难以排查；现在只有确实没有手势形态的动作（delay / gamepad / key、并发笔画超限）才返回 `null`，其余异常抛出并写入 `WARN` 日志，向用户回报「手势构建失败：<原因>」。
- **手势坐标夹取到屏幕范围**：点击 / 长按 / 滑动的起点终点、多点触控各点均按屏幕宽高夹取到 `[0, 屏幕尺寸]`，避免平台对负边界笔画的拒绝。
- **横屏打孔屏下悬浮球 / 标定层坐标偏移**：给悬浮球窗口（`ComposeWindowHost`）与手柄标定窗口（`GamepadCalibrationWindowHost`）补上 `layoutInDisplayCutoutMode`（API 30+ 用 `ALWAYS`，API 28/29 回退 `SHORT_EDGES`），窗口铺满含 cutout 的物理屏，内容原点固定为物理 `(0, 0)`；修掉此前窗口被 cutout letterbox、球的坐标与标定结果整体偏移一个 cutout inset（如 144px / 48dp）的问题。

### Changed

- **手柄标定默认键位贴合 PS Remote Play 原生虚拟手柄（DualSense）真实布局**：以相对屏幕宽高的比例铺开（取自 2608x1200 横屏全屏截图实测的按键中心），取代此前的顺序网格；左肩 L2/L1、右肩 R2/R1、左十字键、右 △□○×、底部 BACK/GUIDE/START、摇杆 L3/R3 及摇杆中心各就各位。三种手柄模式共用同一套物理落点，品牌差异只体现在标签上。
- **手柄动作默认延迟由 `100ms` 调整为 `300ms`**（`GamepadStep.DEFAULT_DELAY`），README 与 `ActionStep` 文档示例同步更新，避免过快回放漏触发。
- **debug 构建复用 release 签名**：设备上若装过 GitHub Release 包，签名一致的 debug 包才能原地覆盖安装，避免跨签名报 `INSTALL_FAILED_DUPLICATE_PERMISSION`；未提供 `ANDROID_KEYSTORE_*` 变量时仍回退到项目内 `debug.keystore`，本地行为保持不变。

### 构建 / CI

- Release 附件 APK 更名为带版本号的 `autorunner-<version>.apk`，并清理同一 Release 下可能残留的无版本号旧附件，避免重复；改动集中在 `.github/workflows/android-release.yml`。

## v1.0.0 - 2026-10-08

首个正式版本：基于 Kotlin Multiplatform + Compose Multiplatform 的原生 Android 自动化录制与回放应用，UI 采用 MIUIX（HyperOS 设计语言）。

### Added

- **手势录制**：透明 `TYPE_ACCESSIBILITY_OVERLAY` 捕获层，识别点击 / 长按 / 滑动 / 多点触控；录制时以 `dispatchGesture` 同步回放（触摸镜像），所见即所得。
- **手势回放**：基于 `dispatchGesture(GestureDescription)` 逐条动作回放。
- **脚本格式 `.arscript`**（内部 JSON）：含 `version` / `info` / `execution` / `flow`，支持 `tap` / `longPress` / `swipe` / `multiTouch` / `gamepad` / `delay` 多种动作。
- **可视化脚本编辑器**：动作增删改排序、参数编辑、absolute ↔ normalized 坐标换算、实时校验、导入导出。
- **单次 / 重复执行**：`mode=once` 或 `mode=repeat` + `repeatCount`（`0` = 无限）+ `intervalMs`，支持暂停 / 恢复 / 停止与失败策略（跳过 / 终止 / 重连重试）。
- **执行进度反馈**：循环次数、当前动作、已运行时长、状态，同步到悬浮窗与通知栏。
- **悬浮控制面板**：可自由拖动悬浮球 + 展开面板（录制、脚本选择、运行 / 暂停 / 停止、重复次数输入），并提供「到位再执行」流程（回桌面 → 悬浮球单击开始）。
- **多重停止入口**：录制期间常驻「停止录制」胶囊 + 悬浮球单击 + 通知栏停止。
- **多设备适配**：WindowSizeClass 驱动，手机底部导航 / 平板侧边导航，支持 List-Detail 与 Supporting Pane 布局。
- **主题**：浅色 / 深色 / 跟随系统三档（固定品牌色 `#2655FF`）。
- **权限适配**：无障碍、悬浮窗、通知、忽略电池优化，含 MIUI / ColorOS / OriginOS / EMUI 引导；缺权限时列表页浮标与设置首页摘要卡直接列出缺失项。
- **Root 注入（可选）**：设置 → 执行 可切换「无障碍服务 / Root 注入」；配套 Magisk / KernelSU 模块（开机自动开无障碍 + 默认授权 + 注入守护进程），未装模块时可从应用内导出 zip 到下载目录。
- **手柄模拟（可选）**：把脚本中的手柄按键映射为本机触摸 / 摇杆拖动并直接注入当前设备，无需任何蓝牙权限；支持按手柄类型保存独立映射。
- **首次启动示例脚本**：自动导入内置 `ar_paging_test.arscript` 等示例，便于快速上手。
- **UI 设计系统基座**：`ConfirmDialog` / `InputDialog` / `FormDialog`（统一确认 / 输入 / 表单弹窗）、`PageScaffold`（页面脚手架）、`PreferenceRow` / `MetricsRow`（设置行）、`CenteredText`（居中文字）、共享 `GamepadCalibrationEntry`（设置页与编辑器同一份标定入口），以及 `Dimens` 行内边距令牌；同类界面不再各写一套。
- **数值输入的防御性校验**：`parseNumberInput` 把「末尾小数点」（如 `540.`）当作合法中间状态解析，解析失败时输入框显示错误态并禁用「保存 / 应用」，不再用 `?: 0f` 把非法输入兜底成 `0`。
- 新增 `IntervalUnitTest`（循环间隔取整规则）与 `GamepadVocabularyTest`（手柄按键品牌命名映射）两组单元测试。

### Changed

- 版本号收敛为**单一来源**：根 `gradle.properties` 的 `autorunner.versionName` / `autorunner.versionCode`，联动 APK 版本、应用内「关于」页，并在打包 root-module 时注入其 `module.prop`（仓库内的 `module.prop` 仅作模板，构建时被覆盖）。
- Android 构建时自动打包最新版 root-module：`:autorunner-app:buildRootModule` 复用 `root-module/build.sh` 生成 `autorunner_root.zip`，并经 Variant API 作为 assets 并入 APK，保证内置模块版本与 APK 版本始终一致。
- 手柄标定页的拖拽提示由常驻通知改为自动消失的 toast，避免遮挡标定按钮。
- 悬浮球长按菜单里的「关闭悬浮窗」取消文字提示，改为与主球（运行）同款的纯图标圆形按钮，交互与视觉统一。
- 悬浮球长按菜单全部图标化（暂停 / 继续、停止、停止录制、关闭），并按屏幕方向排布：竖屏上下排成一列，横屏排成一行；窗口随之按内容自适应收紧，避免空白区域吞掉触摸。
- 手柄标定页的「重置 / 取消 / 保存并退出」由并排文字按钮改为悬浮球长按后在球正上方弹出的三个独立圆形图标按钮，与悬浮球统一设计。
- 运行 / 录制悬浮球取消边缘吸附：拖动后停在屏幕任意位置，不再吸附到左 / 右边缘；球的绝对坐标为位置真源，所在半屏仅决定长按菜单的展开方向。
- 脚本编辑页把脚本级「执行模式」设置上移到脚本卡片（`ScriptMetaCard`）：以整段脚本为循环主体，可直接在卡片内设置单次 / 重复、循环次数、循环间隔与失败策略；动作详情面板不再重复提供同一组设置。
- 脚本库列表卡片（`ScriptListItem`）在标题右侧新增循环徽标（`重复 N 次` / `无限循环`），重复执行的脚本一眼可辨。
- **破坏性操作统一语气**：删除脚本 / 清空全部 / 恢复默认全部走 `ConfirmDialog` + `AppButtonTone.Danger`（此前删除脚本用主色、清空全部用危险色，同一个动作给出两种风险暗示）。
- **弹窗显隐统一由 `show` 驱动**（含 `MessageDialog`）：不再用 `target?.let { OverlayDialog(show = true, …) }` 在外层摘节点，退场动画不再被截断；需要清空数据源时用 `onDismissFinished` 收尾。
- **设置页行内边距收敛为 `Dimens` 令牌**：权限行 / 存储行（12dp）、技术栈 / 关于行（10dp）、表单行（0×8dp）等 6 种手写值统一，同类行行高不再肉眼可见地不齐。
- **编辑器参数草稿改用稳定身份 key**（序号 + 动作类型）：普通重组不再清空用户正在输入的内容；ViewModel 从外部整体改写步骤（坐标空间转换、列表排序、录制回填）时同步新值并**明确提示**，不再静默丢弃未应用的修改。
- **循环间隔单位切换回调改为 `remember` 的稳定实例**（调用时读取最新 State），取整规则抽成纯函数 `IntervalUnit.snap`，不再依赖读者理解 `rememberUpdatedState` 才能改对。
- **手柄按键展示统一按脚本手柄类型渲染**（时间线 / 详情 / 执行进度 / 设置提示），`.arscript` 里仍存跨厂商中立标识；约定见 README §7.8。
- `LocalPageTitle` 收窄为模块内 `internal`，不再作为全局 API 暴露。

### Fixed

- 修复点击脚本列表的「运行」按钮后应用异常退出的问题：悬浮窗服务在属性初始化阶段（构造期）读取 `resources`，此时 base context 尚未附加，`getResources()` 返回 null 触发 NPE，导致 `Unable to create service AutoRunnerOverlayService`。改为在 `onCreate()` 中读取屏幕方向。
- 修复横屏下左侧导航栏图标变小的问题：Shell 之前用固定 80dp 宽的 `Column` 包裹 MIUIX `NavigationRail`，横屏刘海在左时约 48dp 的 displayCutout inset 被消耗在 80dp 之内，内容列仅剩约 32dp，图标被压缩成一个小点；改为直接把 `NavigationRail` 放入 `Row`，其总宽 = 刘海 inset + 80dp，图标恢复 28dp，页面内容也不再压在刘海下方。
- 修复横竖屏切换后悬浮球跑到屏幕外的问题：方向变化时按新屏幕尺寸重新夹取球坐标，使球始终停留在可见区域内。
- 修复横屏下脚本库中间列表内容上升进状态栏被遮挡的问题：分栏（List-Detail）布局下中间列表列此前不自带顶栏，滚动内容会顶到状态栏下方；现为该列补上独立顶栏（标题「脚本」+ 副标题），并在分栏时给运行状态横幅补充顶部 systemBars inset，使中间列与右侧编辑器顶栏对齐、内容整体位于状态栏之下。
- 修复 Root 模式下 `am force-stop`（含 Gradle 安装调试）后无障碍权限丢失、且要等到重启才恢复的问题：系统强停会 unbind 并重写 `enabled_accessibility_services` 移除本服务，而模块此前仅在开机补写一次；现由 App 在启动/回前台检测到条目缺失时经命令桥下发 `a11y`，守护进程在既有循环里即时幂等补回，实现按需自愈（无周期性轮询，避免额外耗电）。
- 修复分段选择器**选中项文字贴着蓝色胶囊左边缘**的问题（真机截图可见「DualSense」顶到左边缘）：此前只依赖 `Box(contentAlignment = Center)`，而 Android 上 `BasicText` 会把节点撑满可用宽度，居中约束不再产生位移；新增 `CenteredText`（`fillMaxWidth` + `TextAlign.Center`）并同样修掉屏幕手柄按键字、摇杆圆盘提示、标定悬浮层标签、缺权限计数徽标等同类隐患。
- 修复手柄动作在列表 / 详情里显示 `.arscript` 的中立标识、与手柄图对不上的问题：例如 PS 手柄脚本里点中的「×」显示成「手柄 A click」，Switch 手柄出现 A/B 互换的错觉；现统一按脚本手柄类型渲染（`ActionStep.labelFor/displayLabel`、注入失败提示也用品牌命名）。
- 修复 DualSense 按键字形：叉由拉丁字母 `X`（U+0058）改为 `×`（U+00D7）、圈由全角 `〇`（U+3007）改为 `○`（U+25CB），避免 PS 的叉被看成 Xbox 的 X 键。
- 修复脚本编辑器数值输入的两处静默丢失：输入 `540.` 时输入框已更新但值未生效（现在按 `540` 解析并写入），以及手柄坐标对话框里清空 / 非法输入被 `?: 0f` 兜底成 `0` 写回设置（现在显示错误态并禁用保存）。
- 修复「从实际操作录入」会吞掉用户为该步骤自定义的名称的问题（覆盖坐标与时长时保留名称与延迟）。

### 说明

- 桌面（desktop）target 仅用于编译校验、单元测试与 UI 预览，不提供手势回放与悬浮窗能力。
- 单元测试共 78 个用例（core 53 / gamepad 8 / ui 17），全部在 JVM/desktop target 上运行，无需模拟器。
