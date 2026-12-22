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
    implementation(libs.vosk)
}

compose.desktop {
    application {
        mainClass = "cz.embyplayer.desktop.MainKt"

        nativeDistributions {
            targetFormats(TargetFormat.Dmg, TargetFormat.Msi, TargetFormat.Deb)
            packageName = "EmbyPlayer"
            packageVersion = "1.0.0"

            macOS {
                iconFile.set(project.file("icons/embyplayer.icns"))
            }
            windows {
                iconFile.set(project.file("icons/embyplayer.ico"))
                menuGroup = "EmbyPlayer"
                shortcut = true
            }
            linux {
                iconFile.set(project.file("icons/embyplayer.png"))
            }
        }
    }
}
