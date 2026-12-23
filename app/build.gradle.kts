import java.util.Properties

plugins {
    alias(libs.plugins.android.application)
    alias(libs.plugins.kotlin.android)
    alias(libs.plugins.kotlin.compose)
}

android {
    namespace = "de.gymtracker"
    compileSdk = 36

    defaultConfig {
        applicationId = "de.stickpump.app"
        minSdk = 26
        targetSdk = 36
        versionCode = 35
        versionName = "4.4.0-beta"
    }

    // Signaturschlüssel liegen bewusst NICHT im Repository. Pfad zur Datei mit storeFile, storePassword,
    // keyAlias und keyPassword: -PsigningProps=/pfad/keystore.properties oder Standard ../signing/keystore.properties
    // (neben dem Projektordner). Ohne diese Datei entsteht ein unsignierter Release-APK.
    val signingFile = file(providers.gradleProperty("signingProps").orNull ?: "$rootDir/../signing/keystore.properties")
    val signingProps = Properties().also { props -> if (signingFile.exists()) signingFile.inputStream().use { props.load(it) } }

    signingConfigs {
        if (signingFile.exists()) {
            create("release") {
                storeFile = file(signingProps.getProperty("storeFile"))
                storePassword = signingProps.getProperty("storePassword")
                keyAlias = signingProps.getProperty("keyAlias")
                keyPassword = signingProps.getProperty("keyPassword")
            }
        }
    }

    buildTypes {
        debug { buildConfigField("boolean", "SELF_UPDATE", "true") }
        release {
            // R8 entfernt ungenutzten Code und Ressourcen. Die Regeln für Room, WorkManager usw. bringen die Bibliotheken mit.
            isMinifyEnabled = true
            isShrinkResources = true
            proguardFiles(getDefaultProguardFile("proguard-android-optimize.txt"), "proguard-rules.pro")
            isDebuggable = false
            buildConfigField("boolean", "SELF_UPDATE", "true")
            signingConfigs.findByName("release")?.let { signingConfig = it }
        }
        // Google-Play-Variante (`gradle :app:bundlePlay`): wie Release, aber ohne Selbst-Update aus GitHub.
        // Play verbietet Updates außerhalb von Google Play; src/play/AndroidManifest.xml entfernt REQUEST_INSTALL_PACKAGES,
        // SELF_UPDATE=false lässt R8 den Download-Installer entfernen. Signiert mit dem Upload-Schlüssel.
        create("play") {
            initWith(getByName("release"))
            matchingFallbacks += listOf("release")
            signingConfigs.findByName("release")?.let { signingConfig = it }
            buildConfigField("boolean", "SELF_UPDATE", "false")
        }
        // Schneller Testbuild: wie Release (nicht debugbar, Compose ohne Debug-Overhead, Baseline-Profile der
        // Bibliotheken werden installiert), aber mit dem Debug-Schlüssel signiert. Gleiche App-ID wie Debug,
        // installiert sich also als Update über die Debug-Version, Daten bleiben erhalten.
        create("fast") {
            initWith(getByName("release"))
            signingConfig = signingConfigs.getByName("debug")
            matchingFallbacks += listOf("release")
        }
    }

    compileOptions {
        sourceCompatibility = JavaVersion.VERSION_17
        targetCompatibility = JavaVersion.VERSION_17
    }

    testOptions {
        unitTests.isIncludeAndroidResources = true
        unitTests.all {
            it.systemProperty("robolectric.dependency.repo.url", "https://repo.maven.apache.org/maven2")
        }
    }

    buildFeatures {
        compose = true
        buildConfig = true
    }
}

kotlin {
    compilerOptions {
        jvmTarget.set(org.jetbrains.kotlin.gradle.dsl.JvmTarget.JVM_17)
    }
}

dependencies {
    implementation(project(":core"))
    implementation(project(":shared"))

    implementation(libs.androidx.core.ktx)
    implementation(libs.androidx.activity.compose)
    implementation(libs.androidx.work.runtime)

    implementation(platform(libs.androidx.compose.bom))
    implementation(libs.androidx.compose.ui)
    implementation(libs.androidx.compose.ui.tooling.preview)
    implementation(libs.androidx.compose.material3)
    implementation(libs.androidx.compose.material.icons)
    debugImplementation(libs.androidx.compose.ui.tooling)

    implementation(libs.room.runtime)
    implementation(libs.room.ktx)

    implementation(libs.health.connect)
    implementation(libs.play.services.auth)
    // Abgleich mit der Uhr-App (:wear)
    implementation(libs.play.services.wearable)
    implementation(libs.wear.remote)
    implementation(libs.coroutines.guava)

    // Barcode-Scan: ZXing erkennt offline und ohne Google-Dienste.
    implementation(libs.camera.camera2)
    implementation(libs.camera.view)
    implementation(libs.zxing.core)

    testImplementation(libs.junit)
    testImplementation(libs.kotlin.test)
    testImplementation(libs.robolectric)
    testImplementation(libs.androidx.test.core)
    testImplementation(libs.coroutines.test)
    testImplementation(libs.room.testing)
    testImplementation(platform(libs.androidx.compose.bom))
    testImplementation(libs.androidx.compose.ui.test)
}
