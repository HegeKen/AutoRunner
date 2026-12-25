rootProject.name = "AutoRunner"

pluginManagement {
    repositories {
        google {
            content {
                includeGroupByRegex("com\\.android.*")
                includeGroupByRegex("com\\.google.*")
                includeGroupByRegex("androidx.*")
            }
        }
        mavenCentral()
        gradlePluginPortal()
    }
}

dependencyResolutionManagement {
    repositories {
        google {
            content {
                includeGroupByRegex("com\\.android.*")
                includeGroupByRegex("com\\.google.*")
                includeGroupByRegex("androidx.*")
            }
        }
        mavenCentral()
    }
}

// ---------------------------------------------------------------------------
// AutoRunner — Kotlin Multiplatform module graph
//
//   autorunner-app     : Android application (services, overlay, manifest)，
//                        同时内置 LSPosed 超级岛解锁模块（不再单独打包）
//   autorunner-ui      : shared Compose Multiplatform UI built on MIUIX
//   autorunner-gamepad : optional Bluetooth HID gamepad simulation
//   autorunner-core    : platform-agnostic script model / engine / recording
//   autorunner-remote  : 另一台设备的状态快照解析 / 只读 HTTP 拉取（无 UI）
//   autorunner-monitor : Windows 设备监控小软件（JVM 置顶极简卡片）
//   autorunner-monitor-macos : macOS 设备监控小软件（Kotlin/Native 原生打包）
// ---------------------------------------------------------------------------
include(":autorunner-core")
include(":autorunner-gamepad")
include(":autorunner-ui")
include(":autorunner-app")
include(":autorunner-remote")
include(":autorunner-monitor")
include(":autorunner-monitor-macos")
