import org.gradle.nativeplatform.platform.internal.DefaultNativePlatform

plugins {
    alias(libs.plugins.android.application) apply false
    alias(libs.plugins.android.library) apply false
    alias(libs.plugins.compose.compiler) apply false
}

// The native CoMaps core needs generated resources (drules, symbols, strings): configure.sh makes them.
tasks.register<Exec>(name = "executeConfigureScript") {
    description = "Runs configure.sh of the CoMaps core"
    workingDir = project.file("..")
    environment("SKIP_MAP_DOWNLOAD", "1")
    if (DefaultNativePlatform.getCurrentOperatingSystem().isWindows) {
        environment("PYTHONUTF8", "1")
        commandLine = listOf("C:/Program Files/Git/bin/bash.exe", "./configure.sh")
    } else {
        commandLine = listOf("bash", "./configure.sh")
    }
}
