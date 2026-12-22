plugins {
    alias(libs.plugins.kotlin.multiplatform)
}

kotlin {
    jvm()
    iosArm64()
    iosSimulatorArm64()

    sourceSets {
        commonMain.dependencies {
            api(libs.kotlinx.datetime)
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
