plugins {
    id("com.android.application") version "9.0.1" apply false
    id("com.google.devtools.ksp") version "2.3.2" apply false
    // Compose: el compilador va con la misma versión de Kotlin que trae el Android Gradle Plugin (2.2.10).
    id("org.jetbrains.kotlin.plugin.compose") version "2.2.10" apply false
}
