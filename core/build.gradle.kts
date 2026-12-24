plugins {
    alias(libs.plugins.kotlin.multiplatform)
    alias(libs.plugins.kotlin.serialization)
}

kotlin {
    jvm()
    iosArm64()
    iosSimulatorArm64()
    // Nur im eigenen Bau der Web-App (web/settings.gradle.kts), sonst lädt jeder Android-Bau die Web-Werkzeuge mit.
    if (rootProject.name == "stickpump-web") {
        @OptIn(org.jetbrains.kotlin.gradle.ExperimentalWasmDsl::class)
        wasmJs { nodejs() }
        // Die Tests rechnen mit benannten Zeitzonen, die App nur mit der des Geräts. Darum gehören die Tabellen nicht in die App.
        sourceSets.getByName("wasmJsTest").dependencies { implementation(npm("@js-joda/timezone", "2.22.0")) }
    }

    sourceSets {
        commonMain.dependencies {
            api(libs.kotlinx.datetime)
            implementation(libs.serialization.json)
        }
        commonTest.dependencies {
            implementation(libs.kotlin.test)
        }
        jvmTest.dependencies {
            // Nur für Tests: Seed-JSON lesen, um den Generator gegen die echte Übungsdatenbank zu prüfen.
            implementation("org.json:json:20240303")
        }
    }
}
