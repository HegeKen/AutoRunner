package cn.helilab.autorunner.ui.components

import androidx.compose.runtime.compositionLocalOf
import androidx.compose.ui.Modifier
import androidx.compose.ui.layout.layout
import androidx.compose.ui.unit.Dp
import top.yukonga.miuix.kmp.blur.Backdrop
import top.yukonga.miuix.kmp.glass.GlassNavigationRailDefaults
import top.yukonga.miuix.kmp.glass.GlassNavigationRailState

/**
 * 全应用共享的玻璃背景采样。
 *
 * 外壳（`AutoRunnerApp`）用一个 `rememberLayerBackdrop()` 记录「不透明背景 + 页面内容」，
 * 顶栏、底部导航、侧边导航、悬浮按钮与弹窗都作为采样层之外的兄弟节点叠在上面，
 * 通过这个 CompositionLocal 取同一个 backdrop 做毛玻璃采样。
 *
 * 采样层必须排除玻璃表面自身，否则会触发自采样保护而退回不透明填色。
 */
val LocalBackdrop = compositionLocalOf<Backdrop?> { null }

/**
 * 折叠后的 `GlassNavigationRail` 胶囊占据的顶部横向起点（相对根节点的全局坐标）。
 *
 * 侧栏折叠后会移动到顶部居中，压在页面顶栏的标题区域上；[AutoRunnerTopAppBar] 会把
 * 它换算成相对自身的坐标后交给 `GlassTopAppBar` 的 `centerObstructionStart` 避让这段区间，
 * 这样列表-详情等分栏布局的顶栏也能正确避让。`Dp.Unspecified` 表示不避让。
 */
val LocalTopBarObstruction = compositionLocalOf<Dp> { Dp.Unspecified }

/**
 * 给页面内容 / 顶栏让出 `GlassNavigationRail` 面板占用的起始宽度。
 *
 * 侧栏是覆盖在页面之上的浮层，展开与收起的宽度变化由 [GlassNavigationRailState.progress]
 * 驱动；在布局阶段读取进度，逐帧让位时不会触发内容重组。
 */
fun Modifier.railContentClearance(
    state: GlassNavigationRailState,
    expandedWidth: Dp = GlassNavigationRailDefaults.ExpandedWidth,
): Modifier = layout { measurable, constraints ->
    val fraction = state.progress.coerceIn(0f, 1f)
    val reserved = (GlassNavigationRailDefaults.Margin + expandedWidth).toPx() * fraction
    val startPx = reserved.toInt().coerceIn(0, constraints.maxWidth)
    val placeable = measurable.measure(
        constraints.copy(
            minWidth = (constraints.minWidth - startPx).coerceAtLeast(0),
            maxWidth = (constraints.maxWidth - startPx).coerceAtLeast(0),
        ),
    )
    layout(placeable.width + startPx, placeable.height) {
        placeable.place(startPx, 0)
    }
}
