import org.jetbrains.compose.desktop.application.dsl.TargetFormat
import org.jetbrains.kotlin.gradle.dsl.JvmTarget

// AutoRunner Monitor — 设备监控小软件。
//
// 卡片 UI 放在 commonMain，由桌面（JVM）与 macOS 原生（macosArm64）两个目标共用；
// 本模块只负责 JVM 版的窗口外壳与 Windows 打包，macOS 原生版在
// `:autorunner-monitor-macos`（Compose for macOS + nativeApplication）。
//
// 注意：这里只打包 Msi（Windows）。macOS 走原生版，避免再产出上百 MB 的 Dmg。
plugins {
    alias(libs.plugins.kotlin.multiplatform)
    alias(libs.plugins.compose.compiler)
    alias(libs.plugins.compose.multiplatform)
}

kotlin {
    jvmToolchain(libs.versions.jdk.get().toInt())

    jvm("desktop") {
        compilerOptions { jvmTarget.set(JvmTarget.JVM_21) }
    }

    macosArm64()

    sourceSets {
        commonMain.dependencies {
            api(project(":autorunner-remote"))
            api(libs.compose.runtime)
            api(libs.compose.foundation)
            api(libs.compose.ui)
            implementation(libs.kotlinx.coroutines.core)
        }
        getByName("desktopMain") {
            dependencies {
                // 桌面运行时（含 skiko 的 Windows 原生库；本模块只打包 Msi）。
                implementation(compose.desktop.windows_x64)
            }
        }
    }
}

compose.desktop {
    application {
        mainClass = "cn.helilab.autorunner.monitor.MainKt"

        nativeDistributions {
            targetFormats(TargetFormat.Msi)
            packageName = "AutoRunner Monitor"
            packageVersion = "1.0.0"
            description = "AutoRunner 设备监控小卡片"
            vendor = "AutoRunner"

            // 与 Android App 图标同源：由 ic_launcher_foreground.xml 的几何
            // 重新栅格化生成（#3482FF 底 + 白色圆环 / 播放三角）。
            windows {
                iconFile.set(project.file("icons/autorunner.ico"))
            }
        }
    }
}
