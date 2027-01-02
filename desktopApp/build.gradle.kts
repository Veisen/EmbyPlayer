import org.jetbrains.compose.desktop.application.dsl.TargetFormat
import org.jetbrains.kotlin.gradle.dsl.JvmTarget

plugins {
    alias(libs.plugins.kotlin.jvm)
    alias(libs.plugins.compose.multiplatform)
    alias(libs.plugins.compose.compiler)
    alias(libs.plugins.kotlin.serialization)
}

java {
    sourceCompatibility = JavaVersion.VERSION_17
    targetCompatibility = JavaVersion.VERSION_17
}

kotlin {
    compilerOptions {
        jvmTarget.set(JvmTarget.JVM_17)
        freeCompilerArgs.add("-Xreturn-value-checker=disable")
    }
}

dependencies {
    implementation(projects.shared)
    implementation(libs.compose.ui)
    implementation(libs.compose.foundation)
    implementation(libs.compose.material3)
    implementation(libs.kotlinx.coroutines.swing)
    implementation(libs.kotlinx.coroutines.core)
    implementation(libs.kotlinx.serialization.json)
    implementation(libs.vlcj)
    implementation(libs.mediamp.mpv)
    val hostOs = System.getProperty("os.name").lowercase()
    val hostArch = System.getProperty("os.arch").lowercase()
    val isArm64 = hostArch.contains("aarch64") || hostArch.contains("arm64")
    when {
        hostOs.contains("win") -> {
            if (isArm64) runtimeOnly(libs.mediamp.mpv.runtime.windows.arm64)
            else runtimeOnly(libs.mediamp.mpv.runtime.windows.x64)
        }
        hostOs.contains("mac") -> {
            if (isArm64) runtimeOnly(libs.mediamp.mpv.runtime.macos.arm64)
            else runtimeOnly(libs.mediamp.mpv.runtime.macos.x64)
        }
        hostOs.contains("linux") -> {
            if (!isArm64) runtimeOnly(libs.mediamp.mpv.runtime.linux.x64)
        }
    }
    implementation(libs.vosk)
    runtimeOnly(libs.slf4j.nop)
}

compose.desktop {
    application {
        mainClass = "cz.sferaplay.desktop.MainKt"
        if (JavaVersion.current().majorVersion.toInt() >= 22) {
            jvmArgs("--enable-native-access=ALL-UNNAMED")
        }

        nativeDistributions {
            targetFormats(TargetFormat.Dmg, TargetFormat.Msi, TargetFormat.Deb)
            packageName = "SferaPlay"
            packageVersion = "1.1.10"
            modules(
                "java.instrument",
                "java.logging",
                "java.management",
                "java.naming",
                "java.net.http",
                "java.prefs",
                "java.scripting",
                "java.security.jgss",
                "java.sql",
                "java.xml",
                "jdk.charsets",
                "jdk.crypto.ec",
                "jdk.localedata",
                "jdk.unsupported",
                "jdk.zipfs"
            )

            macOS {
                bundleID = "cz.sferaplay.desktop"
                iconFile.set(project.file("icons/sferaplay.icns"))
                infoPlist {
                    extraKeysRawXml = """
                        <key>NSMicrophoneUsageDescription</key>
                        <string>SferaPlay uses the microphone for voice search.</string>
                    """.trimIndent()
                }
            }
            windows {
                iconFile.set(project.file("icons/sferaplay.ico"))
                menuGroup = "SferaPlay"
                shortcut = true
                upgradeUuid = "c7b9f8e2-4a61-4d3e-9f25-8a1e3c4b5d6f"
            }
            linux {
                iconFile.set(project.file("icons/sferaplay.png"))
            }
        }
    }
}
