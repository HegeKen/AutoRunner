package cn.helilab.autorunner.ui.platform

import androidx.compose.ui.input.key.KeyEvent

internal actual fun KeyEvent.platformNativeKeyCode(): Int = nativeKeyEvent.keyCode
