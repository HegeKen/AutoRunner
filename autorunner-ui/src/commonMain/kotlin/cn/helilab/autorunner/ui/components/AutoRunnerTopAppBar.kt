package cn.helilab.autorunner.ui.components

import androidx.compose.foundation.layout.RowScope
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.layout.positionInRoot
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.unit.Dp
import top.yukonga.miuix.kmp.basic.ScrollBehavior
import top.yukonga.miuix.kmp.glass.GlassTopAppBar
import cn.helilab.autorunner.ui.adaptive.AutoRunnerWindowSize
import kotlin.math.roundToInt

/**
 * 全应用共用的 MIUIX Glass 顶栏。
 *
 * 大标题只在手机竖屏这类「高且窄」的窗口启用（[AutoRunnerWindowSize.showTopAppBar]）：
 * 矮 / 横屏窗口里它既占掉宝贵高度，又会把滚动手势吃掉；平板 / 折叠屏上实测同样会把
 * 纵向滚动全部吞掉（页面无法上下滑动）。这些情况都通过 `expandable = false` 保持紧凑
 * 标题。
 *
 * 背景采样取自 [LocalBackdrop]：外壳把「背景 + 页面内容」记录成 backdrop，顶栏作为采样层
 * 之外的兄弟节点叠在上面，滚动时标题区域会呈现玻璃折射与渐隐底色。
 *
 * 调用方需把 [scrollBehavior] 的 `nestedScrollConnection` 挂在“不滚动的外层容器”上，
 * 大标题才会随内容滚动折叠。
 */
@Composable
fun AutoRunnerTopAppBar(
    windowSize: AutoRunnerWindowSize,
    title: String,
    subtitle: String,
    scrollBehavior: ScrollBehavior,
    modifier: Modifier = Modifier,
    largeTitle: String = title,
    navigationIcon: @Composable () -> Unit = {},
    actions: @Composable RowScope.() -> Unit = {},
) {
    val obstructionStart = LocalTopBarObstruction.current
    val density = LocalDensity.current
    // [LocalTopBarObstruction] 是相对根节点的全局起点（由顶栏之外的外壳侧栏量出），
    // 而 GlassTopAppBar 的 centerObstructionStart 是相对顶栏自身的坐标。分栏 / 列表-详情
    // 模式下顶栏从面板起始位置开始，直接传全局值会让避让区间整体右移，
    // 标题仍会被折叠后的侧栏胶囊盖住，因此这里减去顶栏自身的起始偏移。
    var barStartPx by remember { mutableIntStateOf(0) }
    val centerObstructionStart = if (obstructionStart == Dp.Unspecified) {
        Dp.Unspecified
    } else {
        with(density) { (obstructionStart.toPx() - barStartPx).toDp() }
    }
    GlassTopAppBar(
        title = title,
        largeTitle = largeTitle,
        subtitle = subtitle,
        expandable = windowSize.showTopAppBar,
        backdrop = LocalBackdrop.current,
        scrollBehavior = scrollBehavior,
        centerObstructionStart = centerObstructionStart,
        defaultWindowInsetsPadding = true,
        modifier = modifier.onGloballyPositioned { coordinates ->
            barStartPx = coordinates.positionInRoot().x.roundToInt()
        },
        navigationIcon = navigationIcon,
        actions = actions,
    )
}
