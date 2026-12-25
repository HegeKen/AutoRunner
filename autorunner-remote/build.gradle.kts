import org.jetbrains.kotlin.gradle.dsl.JvmTarget

// AutoRunner Remote — 另一台设备的状态快照解析与只读 HTTP 拉取。
//
// 不带任何 Compose / Android UI 依赖，因此可以同时编译到 Android、桌面 JVM
// 与 macOS 原生（Kotlin/Native），供监控页、桌面小软件与原生小软件复用。
plugins {
    alias(libs.plugins.kotlin.multiplatform)
    alias(libs.plugins.kotlin.serialization)
    alias(libs.plugins.android.kmp.library)
}

kotlin {
    jvmToolchain(libs.versions.jdk.get().toInt())

    android {
        namespace = "cn.helilab.autorunner.remote"
        compileSdk {
            version = release(libs.versions.compileSdk.get().toInt()) {
                minorApiLevel = libs.versions.compileSdkMinor.get().toInt()
            }
        }
        minSdk = libs.versions.minSdk.get().toInt()
        compilerOptions { jvmTarget.set(JvmTarget.JVM_21) }
        withHostTest { }
    }

    jvm("desktop") {
        compilerOptions { jvmTarget.set(JvmTarget.JVM_21) }
    }

    macosArm64()

    sourceSets {
        commonMain.dependencies {
            api(libs.kotlinx.serialization.json)
            api(libs.kotlinx.coroutines.core)
        }
        commonTest.dependencies {
            implementation(kotlin("test"))
        }
    }
}
