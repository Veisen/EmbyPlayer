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
    }
}

dependencies {
    implementation(projects.shared)
    implementation(compose.desktop.currentOs)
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
}

val desktopJavaHomeWithJmods: String? =
    providers.environmentVariable("JAVA_HOME").orNull
        ?.takeIf { it.isNotBlank() && file("$it/jmods").isDirectory }

compose.desktop {
    application {
        mainClass = "cz.embyplayer.desktop.MainKt"

        // Gradle daemon uses JDK 25 (Temurin 25 omits jmods/ under JEP 493),
        // which causes ProGuard to miss java.lang.* classes. Use JAVA_HOME when it has jmods/.
        if (desktopJavaHomeWithJmods != null) {
            javaHome = desktopJavaHomeWithJmods
        }

        buildTypes.release.proguard {
            version.set("7.10.0")
            isEnabled.set(true)
            optimize.set(true)
            obfuscate.set(false)
            configurationFiles.from(project.file("proguard-rules.pro"))
        }

        nativeDistributions {
            targetFormats(TargetFormat.Dmg, TargetFormat.Msi, TargetFormat.Exe, TargetFormat.Deb)
            packageName = "EmbyPlayer"
            packageVersion = "1.1.3"
            modules(
                "java.instrument",
                "java.management",
                "java.naming",
                "java.net.http",
                "java.prefs",
                "java.security.jgss",
                "java.sql",
                "java.xml",
                "jdk.crypto.ec",
                "jdk.unsupported"
            )

            macOS {
                bundleID = "cz.embyplayer.desktop"
                iconFile.set(project.file("icons/embyplayer.icns"))
                infoPlist {
                    extraKeysRawXml = """
                        <key>NSMicrophoneUsageDescription</key>
                        <string>EmbyPlayer uses the microphone for voice search.</string>
                    """.trimIndent()
                }
            }
            windows {
                iconFile.set(project.file("icons/embyplayer.ico"))
                menuGroup = "EmbyPlayer"
                shortcut = true
                upgradeUuid = "c7b9f8e2-4a61-4d3e-9f25-8a1e3c4b5d6f"
            }
            linux {
                iconFile.set(project.file("icons/embyplayer.png"))
            }
        }
    }
}

if (desktopJavaHomeWithJmods != null) {
    tasks.withType<org.jetbrains.compose.desktop.application.tasks.AbstractProguardTask>().configureEach {
        javaHome.set(desktopJavaHomeWithJmods)
    }
}
