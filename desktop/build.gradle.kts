plugins {
    kotlin("jvm")
    id("org.jetbrains.compose")
    id("org.jetbrains.kotlin.plugin.compose")
}
dependencies {
    implementation(project(":core"))
    implementation(compose.desktop.currentOs)
    implementation("org.jetbrains.kotlinx:kotlinx-coroutines-swing:1.8.1")
}
kotlin { jvmToolchain(17) }
compose.desktop {
    application {
        mainClass = "pro.clownclient.desktop.MainKt"
        nativeDistributions {
            targetFormats(org.jetbrains.compose.desktop.application.dsl.TargetFormat.Deb, org.jetbrains.compose.desktop.application.dsl.TargetFormat.AppImage)
            packageName = "ClownClient"
            packageVersion = "1.0.0"
            description = "ClownClient Minecraft Java Launcher"
            vendor = "ClownClient"
            linux {
                appCategory = "Game"
                debMaintainer = "ClownClient Team"
            }
        }
    }
}
