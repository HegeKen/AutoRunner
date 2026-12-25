import org.jetbrains.compose.desktop.application.dsl.TargetFormat

// AutoRunner Monitor（macOS 原生版）。
//
// 用 Compose for macOS + Kotlin/Native 直接出可执行文件，再由 compose 打成 Dmg，
// 体积约十几 MB；JVM 版（`:autorunner-monitor`）只负责 Windows。
//
// 打包：`./gradlew :autorunner-monitor-macos:packageDmg`
plugins {
    alias(libs.plugins.kotlin.multiplatform)
    alias(libs.plugins.compose.compiler)
    alias(libs.plugins.compose.multiplatform)
}

kotlin {
    macosArm64 {
        binaries.executable {
            entryPoint = "main"
            binaryOption("bundleId", "cn.helilab.autorunner.monitor")
            // 关闭 K/N 的运行时断言等，进一步缩小可执行文件。
            binaryOption("smallBinary", "true")
        }
    }

    sourceSets {
        macosMain.dependencies {
            implementation(project(":autorunner-monitor"))
            implementation(libs.compose.runtime)
            implementation(libs.compose.foundation)
            implementation(libs.compose.ui)
            implementation(libs.kotlinx.coroutines.core)
        }
    }
}

compose.desktop {
    nativeApplication {
        targets(kotlin.targets.getByName("macosArm64"))

        distributions {
            targetFormats(TargetFormat.Dmg)
            packageName = "AutoRunner Monitor"
            packageVersion = "1.0.0"
            description = "AutoRunner 设备监控小卡片"
            copyright = "© AutoRunner"

            // 与 Android App 图标同源，见 :autorunner-monitor/icons。
            macOS {
                bundleID = "cn.helilab.autorunner.monitor"
                iconFile.set(project.file("../autorunner-monitor/icons/autorunner.icns"))
            }
        }
    }
}

// ---------------------------------------------------------------------------
// 补齐 Info.plist
//
// Compose 1.12.1 的 nativeApplication 只写固定的几个键：DSL 里的 bundleID 不会生效，
// 也没有 infoPlist { } 入口。这里在 app 目录生成之后把缺的键补上：
// - CFBundleIdentifier：改成反向域名（默认会写成含空格的包名）；
// - NSLocalNetworkUsageDescription：macOS 15 起访问局域网地址需要这条说明；
// - NSAppTransportSecurity：状态页是局域网明文 http，没有 TLS，需要放开 ATS；
// - CFBundleIconFile：与 Resources 里实际的 icns 文件名对齐。
// 改完还要重新签名：默认产物是 linker-signed（Identifier 是可执行文件名、
// Info.plist 未绑定），系统无法据此把「本地网络」授权关联到这个 App，
// 访问局域网设备时会被直接判成断网（-1009）。用 adhoc 重签让 plist 进入签名范围。
// ---------------------------------------------------------------------------
val macAppImageDir = layout.buildDirectory.dir("compose/binaries/main/native-macosArm64-release-app-image")

val patchMacAppInfoPlist = tasks.register("patchMacAppInfoPlist") {
    group = "compose desktop"
    description = "为 macOS 原生 app 补齐本地网络 / 明文 HTTP 相关的 Info.plist 键"
    dependsOn("createDistributableNativeReleaseMacosArm64")

    doLast {
        val plist = macAppImageDir.get().asFile.resolve("AutoRunner Monitor.app/Contents/Info.plist")
        require(plist.isFile) { "未找到 Info.plist：$plist" }

        // 键已存在用 -replace，不存在再 -insert，保证任务可重复执行。
        fun setValue(key: String, vararg typeAndValue: String) {
            val replaced = ProcessBuilder("plutil", "-replace", key, *typeAndValue, plist.path)
                .redirectErrorStream(true)
                .start()
            val replaceOutput = replaced.inputStream.readBytes().decodeToString()
            if (replaced.waitFor() == 0) return

            val inserted = ProcessBuilder("plutil", "-insert", key, *typeAndValue, plist.path)
                .redirectErrorStream(true)
                .start()
            val insertOutput = inserted.inputStream.readBytes().decodeToString()
            check(inserted.waitFor() == 0) { "写入 $key 失败：$replaceOutput$insertOutput" }
        }

        setValue("CFBundleIdentifier", "-string", "cn.helilab.autorunner.monitor")
        setValue("CFBundleIconFile", "-string", "AutoRunner Monitor")
        setValue(
            "NSLocalNetworkUsageDescription",
            "-string",
            "用于连接同一局域网内另一台设备的 AutoRunner 状态页",
        )
        setValue(
            "NSAppTransportSecurity",
            "-xml",
            "<dict><key>NSAllowsArbitraryLoads</key><true/><key>NSAllowsLocalNetworking</key><true/></dict>",
        )

        // 重新做 adhoc 签名：把改好的 Info.plist 绑进签名，并显式指定 identifier，
        // 这样「系统设置 → 隐私与安全性 → 本地网络」里的授权才能对上这个 App。
        val app = plist.parentFile.parentFile
        val sign = ProcessBuilder(
            "codesign",
            "--force",
            "--deep",
            "--sign",
            "-",
            "--identifier",
            "cn.helilab.autorunner.monitor",
            app.path,
        ).redirectErrorStream(true).start()
        val signOutput = sign.inputStream.readBytes().decodeToString()
        check(sign.waitFor() == 0) { "重新签名失败：$signOutput" }
    }
}

// Dmg 必须在 Info.plist 修好之后再打，否则装出来的 App 仍然连不上。
tasks.matching { it.name == "packageDmgNativeReleaseMacosArm64" }.configureEach {
    dependsOn(patchMacAppInfoPlist)
}
