import com.codingfeline.buildkonfig.compiler.FieldSpec.Type.STRING
import java.util.Properties
import org.jetbrains.kotlin.gradle.ExperimentalKotlinGradlePluginApi
import org.jetbrains.kotlin.gradle.ExperimentalWasmDsl
import org.jetbrains.kotlin.gradle.dsl.JvmTarget

plugins {
    alias(libs.plugins.kotlinMultiplatform)
    alias(libs.plugins.androidMultiplatformLibrary)
    alias(libs.plugins.composeMultiplatform)
    alias(libs.plugins.composeCompiler)
    alias(libs.plugins.kotlinSerialization)
    alias(libs.plugins.buildkonfig)
}

kotlin {
    // Android, through the Android Gradle plugin's Kotlin Multiplatform library plugin.
    android {
        namespace = "com.wanadolabs.shared"
        compileSdk = libs.versions.android.compileSdk.get().toInt()
        minSdk = libs.versions.android.minSdk.get().toInt()
        // Matches androidApp's JVM 11.
        compilerOptions {
            jvmTarget.set(JvmTarget.JVM_11)
        }
        // Compose resources (Puff-Puff, the bundled lab packs) need Android resources switched on.
        androidResources {
            enable = true
        }
        // Creates the androidHostTest source set: tests that run on the computer's JVM.
        withHostTest {}
    }

    listOf(iosArm64(), iosSimulatorArm64()).forEach { target ->
        target.binaries.framework {
            baseName = "Shared" // iosApp imports this name
            isStatic = true
        }
    }

    @OptIn(ExperimentalWasmDsl::class)
    wasmJs {
        browser()
    }

    // iOS and the web both draw with Skia, so code that uses it directly is written once, in
    // src/skiaMain.
    @OptIn(ExperimentalKotlinGradlePluginApi::class)
    applyDefaultHierarchyTemplate {
        common {
            group("skia") {
                withIosArm64()
                withIosSimulatorArm64()
                withWasmJs()
            }
        }
    }

    sourceSets {
        commonMain.dependencies {
            implementation(libs.compose.runtime)
            implementation(libs.compose.foundation)
            implementation(libs.compose.ui)
            implementation(libs.compose.components.resources)
            implementation(libs.androidx.lifecycle.viewmodelCompose)
            implementation(libs.androidx.lifecycle.runtimeCompose)
            implementation(libs.navigation.compose)
            implementation(libs.navigationevent.compose)
            implementation(libs.koin.core)
            implementation(libs.koin.compose)
            implementation(libs.koin.compose.viewmodel)
            implementation(libs.kotlinx.serialization.json)
            implementation(libs.multiplatform.settings)
            implementation(libs.ktor.client.core)
            implementation(libs.ktor.client.content.negotiation)
            implementation(libs.ktor.serialization.kotlinx.json)
        }
        androidMain.dependencies {
            implementation(libs.androidx.activity.compose)
            implementation(libs.koin.android)
            implementation(libs.ktor.client.okhttp)
        }
        iosMain.dependencies {
            implementation(libs.ktor.client.darwin)
        }
        wasmJsMain {
            // The web build talks to the browser through js("…") bridges by design.
            languageSettings.optIn("kotlin.js.ExperimentalWasmJsInterop")
            dependencies { implementation(libs.ktor.client.js) }
        }
        commonTest.dependencies {
            implementation(libs.kotlin.test)
            implementation(libs.koin.test)
            implementation(libs.multiplatform.settings.test)
        }
        getByName("androidHostTest").dependencies {
            implementation(libs.kotlin.test)
            implementation(libs.kotlin.testJunit)
            implementation(libs.ktor.client.mock)
        }
    }
}

// Configuration the app reads as BuildKonfig.*. A value set in local.properties wins; otherwise the
// project's own public addresses below are used, so a fresh clone builds and runs as is.
// None of these are secrets: Firestore's rules, not the API key, keep each person's labs private.
val localProperties =
    Properties().apply {
        rootProject.file("local.properties").takeIf { it.isFile }?.reader()?.use(::load)
    }

fun config(name: String, default: String): String =
    localProperties.getProperty(name) ?: providers.gradleProperty(name).orNull ?: default

buildkonfig {
    packageName = "com.wanadolabs"
    defaultConfigs {
        // Where content packs are downloaded from. Blank uses only the copy bundled in the app.
        buildConfigField(
            STRING,
            "PACKS_BASE_URL",
            config("PACKS_BASE_URL", "https://wanadolabs.web.app/packs"),
        )
        // Firebase console > Project settings > General > Your apps (Web app). Blank hides
        // accounts and "My labs".
        buildConfigField(
            STRING,
            "FIREBASE_API_KEY",
            config("FIREBASE_API_KEY", "AIzaSyC05QbDGhpZmLviqVg1BURs54WFgBAwlx8"),
        )
        buildConfigField(STRING, "FIREBASE_PROJECT_ID", config("FIREBASE_PROJECT_ID", "wanadolabs"))
        // The Cloudflare Worker in ai-proxy/ that lets Lab Studio write labs with no key: it adds
        // the Anthropic key itself and keeps a daily limit. Blank hides "WanadoLabs AI".
        buildConfigField(
            STRING,
            "AI_PROXY_URL",
            config("AI_PROXY_URL", "https://wanadolabs-ai.menulango.workers.dev"),
        )
        // For local testing only: the host running the Firebase emulators (firebase.json's ports),
        // e.g. -PFIREBASE_EMULATOR_HOST=localhost. Blank, the default, uses the real Firebase.
        buildConfigField(STRING, "FIREBASE_EMULATOR_HOST", config("FIREBASE_EMULATOR_HOST", ""))
        // What Settings › About shows. Keep them equal to androidApp's versionName and versionCode
        // and iosApp's MARKETING_VERSION and CURRENT_PROJECT_VERSION.
        buildConfigField(STRING, "APP_VERSION", config("APP_VERSION", "1.0"))
        buildConfigField(STRING, "APP_BUILD", config("APP_BUILD", "1"))
    }
}
