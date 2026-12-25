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
        targetSdk = 35
        versionCode = 48
        versionName = "5.3.0-beta"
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
        release {
            // R8 entfernt ungenutzten Code und Ressourcen. Die Regeln für Room, WorkManager usw. bringen die Bibliotheken mit.
            isMinifyEnabled = true
            isShrinkResources = true
            proguardFiles(getDefaultProguardFile("proguard-android-optimize.txt"), "proguard-rules.pro")
            isDebuggable = false
            signingConfigs.findByName("release")?.let { signingConfig = it }
        }
        // Schneller Testbuild: wie Release (nicht debugbar, Compose ohne Debug-Overhead, Baseline-Profile der
        // Bibliotheken werden installiert), aber mit dem Debug-Schlüssel signiert. Gleiche App-ID wie Debug,
        // installiert sich also als Update über die Debug-Version, Daten bleiben erhalten.
        // Test-Variante "Foto-Test": eigene App-ID neben der normalen Stickpump-App, eigene Daten, kein Release.
        // Enthält die lokale KI (LiteRT-LM) nur hier. Siehe src/phototest und docs/FOTO-TEST.md.
        create("phototest") {
            initWith(getByName("debug"))
            applicationIdSuffix = ".phototest"
            versionNameSuffix = "-phototest"
            matchingFallbacks += listOf("debug")
        }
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
            it.useBundledAndroid()
            // Enum-Beschriftungen entstehen einmal pro JVM in der Sprache des Starts: Der englische Bildertest läuft darum allein (-PonlyEnglish).
            if (project.hasProperty("onlyEnglish")) it.filter.includeTestsMatching("*EnglishRenderTest") else it.filter.excludeTestsMatching("*EnglishRenderTest")
        }
    }

    buildFeatures {
        compose = true
    }
}

kotlin {
    compilerOptions {
        jvmTarget.set(org.jetbrains.kotlin.gradle.dsl.JvmTarget.JVM_17)
    }
}

dependencies {
    "phototestImplementation"("com.google.ai.edge.litertlm:litertlm-android:0.21.0")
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

// Robolectric lädt sein Android sonst selbst bei Maven Central und scheitert, sobald der Server Anfragen begrenzt (24.12.2026 in der CI).
// Über Gradle liegt es im Cache. Zwei Ablagen, weil Gradle sonst nur die neuere Fassung behält: 14 für die Tests, 15 für die Ressourcen.
val robolectricAndroid14: Configuration by configurations.creating
val robolectricAndroid15: Configuration by configurations.creating
val robolectricJars by tasks.registering(Sync::class) {
    from(robolectricAndroid14, robolectricAndroid15)
    into(layout.buildDirectory.dir("robolectric"))
}

dependencies {
    robolectricAndroid14(libs.robolectric.android14) { isTransitive = false }
    robolectricAndroid15(libs.robolectric.android15) { isTransitive = false }
}

fun Test.useBundledAndroid() {
    dependsOn(robolectricJars)
    systemProperty("robolectric.offline", "true")
    systemProperty("robolectric.dependency.dir", layout.buildDirectory.dir("robolectric").get().asFile.path)
}
