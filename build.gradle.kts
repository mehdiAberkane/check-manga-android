plugins {
    // AGP 9 compile Kotlin lui-même : plus de plugin org.jetbrains.kotlin.android.
    alias(libs.plugins.android.application) apply false
    alias(libs.plugins.kotlin.compose) apply false
    alias(libs.plugins.cyclonedx) apply false
    alias(libs.plugins.spotless)
}

// Formatage du code : spotlessCheck le vérifie (CI), spotlessApply le corrige. Règles dans .editorconfig.
spotless {
    kotlin {
        target("app/src/**/*.kt")
        ktlint(libs.versions.ktlint.get())
    }
    kotlinGradle {
        target("*.gradle.kts", "app/*.gradle.kts")
        ktlint(libs.versions.ktlint.get())
    }
}
