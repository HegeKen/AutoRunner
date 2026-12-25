package cn.helilab.autorunner.ui.components

import androidx.compose.ui.graphics.vector.ImageVector
import top.yukonga.miuix.kmp.symbol.SymbolWeights
import top.yukonga.miuix.kmp.symbol.VariableSymbol
import top.yukonga.miuix.kmp.symbol.toImageVector

/**
 * 可变 Symbol 图标 → 静态 [ImageVector] 的桥接。
 *
 * MIUIX 0.9.5 起图标体系换成可变字重的 `MiuixIcons.Symbol`（`VariableSymbol`），
 * 而大量组件参数（`ArrowPreference.icon`、`BasicComponent` 的行图标、
 * `GlassNavigationItem.icon` 等）仍要求 [ImageVector]。这里统一在首次访问时把
 * Symbol 光栅化成路径并缓存，避免每次重组都重建一遍路径数据。
 *
 * 缓存只会在 UI 线程被读写，与 Compose 的组合/绘制线程模型一致，不需要额外同步。
 */
private val imageVectorCache = HashMap<VariableSymbol, ImageVector>()

/** 以常规字重把 Symbol 固化为 [ImageVector]，按 Symbol 缓存复用。 */
val VariableSymbol.vector: ImageVector
    get() = imageVectorCache.getOrPut(this) { toImageVector(SymbolWeights.Regular) }
