import java.util.Properties

plugins {
    alias(libs.plugins.android.application)
    alias(libs.plugins.kotlin.android)
    alias(libs.plugins.kotlin.compose)
}

// Uhr und Handy gehören zusammen: dieselbe Version, nur in app/build.gradle.kts gepflegt.
val phoneBuild = rootProject.file("app/build.gradle.kts").readText()
fun phone(pattern: String) = checkNotNull(Regex(pattern).find(phoneBuild)) { "$pattern fehlt in app/build.gradle.kts" }.groupValues[1]

android {
    namespace = "de.gymtracker.wear"
    compileSdk = 36

    defaultConfig {
        // Der Wearable Data Layer verbindet nur Apps mit gleicher App-ID und gleicher Signatur.
        applicationId = "de.stickpump.app"
        minSdk = 30
        targetSdk = 35
        versionCode = phone("versionCode = (\\d+)").toInt()
        versionName = phone("versionName = \"([^\"]+)\"")
    }

    // Derselbe Schlüssel wie die Handy-App, siehe app/build.gradle.kts.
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
            isMinifyEnabled = true
            isShrinkResources = true
            proguardFiles(getDefaultProguardFile("proguard-android-optimize.txt"), "../app/proguard-rules.pro")
            signingConfigs.findByName("release")?.let { signingConfig = it }
        }
    }

    compileOptions {
        sourceCompatibility = JavaVersion.VERSION_17
        targetCompatibility = JavaVersion.VERSION_17
    }

    testOptions {
        unitTests.isIncludeAndroidResources = true
        unitTests.all { it.useBundledAndroid() }
    }

    buildFeatures { compose = true }
}

// Floribär ist dieselbe Zeichnung wie in der Handy-App. Nur diese eine Datei aus :shared, der Rest gehört nicht auf die Uhr.
val floribaer by tasks.registering(Sync::class) {
    from(rootProject.file("shared/src/commonMain/kotlin/de/gymtracker/ui/common/FloribaerArt.kt"))
    into(layout.buildDirectory.dir("generated/floribaer"))
}

kotlin {
    compilerOptions { jvmTarget.set(org.jetbrains.kotlin.gradle.dsl.JvmTarget.JVM_17) }
    sourceSets.named("main") { kotlin.srcDir(floribaer) }
}

dependencies {
    implementation(project(":core"))

    implementation(libs.androidx.core.ktx)
    implementation(libs.androidx.activity.compose)
    implementation(platform(libs.androidx.compose.bom))
    implementation(libs.androidx.compose.ui)
    implementation(libs.androidx.compose.material.icons)
    implementation(libs.wear.compose.foundation)
    implementation(libs.wear.compose.material3)
    implementation(libs.wear.ongoing)

    implementation(libs.play.services.wearable)
    implementation(libs.health.services)

    testImplementation(libs.junit)
    testImplementation(libs.kotlin.test)
    testImplementation(libs.robolectric)
    testImplementation(libs.androidx.test.core)
    testImplementation(libs.androidx.compose.ui.test)
    debugImplementation(libs.androidx.compose.ui.test.manifest)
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
