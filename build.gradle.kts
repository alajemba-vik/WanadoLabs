plugins {
    // this is necessary to avoid the plugins to be loaded multiple times
    // in each subproject's classloader
    alias(libs.plugins.androidApplication) apply false
    alias(libs.plugins.androidMultiplatformLibrary) apply false
    alias(libs.plugins.composeMultiplatform) apply false
    alias(libs.plugins.composeCompiler) apply false
    alias(libs.plugins.kotlinMultiplatform) apply false
    alias(libs.plugins.kotlinSerialization) apply false
    alias(libs.plugins.buildkonfig) apply false
    alias(libs.plugins.spotless)
}

// One code style for every module: Kotlin's official conventions, lines up to 100 columns.
// A trailing comma keeps a parameter list one-per-line (signatures with three or more parameters).
// `./gradlew spotlessApply` formats; `./gradlew spotlessCheck` fails the build on drift.
spotless {
    kotlin {
        target("*/src/**/*.kt")
        targetExclude("**/build/**")
        ktfmt(libs.versions.ktfmt.get()).kotlinlangStyle().configure {
            it.setMaxWidth(100)
            it.setTrailingCommaManagementStrategy(
                com.diffplug.spotless.kotlin.KtfmtStep.TrailingCommaManagementStrategy.ONLY_ADD
            )
        }
    }
}