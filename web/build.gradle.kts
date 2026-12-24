import org.jetbrains.kotlin.gradle.ExperimentalWasmDsl

plugins {
    alias(libs.plugins.kotlin.multiplatform)
    alias(libs.plugins.kotlin.compose)
    alias(libs.plugins.compose.multiplatform)
    alias(libs.plugins.ksp)
}

/*
 * Web-App (PWA). Nutzt denselben Code wie Android und iOS aus `:shared`.
 * Room 2 läuft nicht im Browser, Room 3 schon, heißt aber `androidx.room3`. Damit Android und iOS unverändert bei Room 2
 * bleiben, übersetzt dieses Modul eine Kopie der gemeinsamen Quellen, in der nur diese Namen ausgetauscht sind.
 * Sobald `:shared` auf Room 3 umsteigt, entfällt die Kopie und `:web` hängt direkt von `:shared` ab.
 */
val sharedForWeb by tasks.registering(Sync::class) {
    from(rootDir.resolve("shared/src/commonMain/kotlin"))
    into(layout.buildDirectory.dir("sharedForWeb"))
    filteringCharset = "UTF-8"
    inputs.file("build.gradle.kts") // Gradle bemerkt Änderungen an den Ersetzungen unten sonst nicht
    val typeConverter = Regex("\\bTypeConverter")
    filter { line: String -> line.replace("androidx.room.", "androidx.room3.").replace(typeConverter, "ColumnTypeConverter") }
    // @Relation nimmt in Room 3 eine Liste von Spalten.
    val relation = Regex("(parentColumn|entityColumn) = (\"\\w+\")")
    filesMatching("**/entity/*.kt") { filter { line: String -> line.replace(relation, "$1s = [$2]") } }
    filesMatching("**/Migrations.kt") {
        filter { line: String -> line.replace("override fun migrate(", "override suspend fun migrate(") }
    }
    // SQLite im Browser kennt nur FTS5. `scripts/build_pwa.py` baut die Lebensmitteldatenbank passend um.
    filesMatching("**/FoodDatabase.kt") {
        filter { line: String -> line.replace("Fts4", "Fts5").replace("SELECT docid FROM", "SELECT rowid FROM") }
    }
}

val appVersion = Regex("versionName = \"(.+?)\"").find(rootDir.resolve("app/build.gradle.kts").readText())!!.groupValues[1]
val buildInfo by tasks.registering {
    val version = appVersion
    val out = layout.buildDirectory.dir("buildInfo")
    inputs.property("version", version)
    outputs.dir(out)
    doLast { out.get().file("BuildInfo.kt").asFile.writeText("package de.gymtracker\n\ninternal const val APP_VERSION = \"$version\"\n") }
}

compose.resources {
    packageOfResClass = "de.gymtracker.shared.resources"
    customDirectory("commonMain", provider { rootProject.layout.projectDirectory.dir("shared/src/commonMain/composeResources") })
}

kotlin {
    @OptIn(ExperimentalWasmDsl::class)
    wasmJs {
        outputModuleName.set("stickpump")
        browser { commonWebpackConfig { outputFileName = "stickpump.js" } }
        binaries.executable()
    }

    compilerOptions { freeCompilerArgs.addAll("-Xexpect-actual-classes") }

    sourceSets {
        commonMain {
            kotlin.srcDir(sharedForWeb)
            dependencies {
                implementation(project(":core"))
                implementation(libs.room3.runtime)
                implementation(libs.serialization.json)
                implementation(libs.cmp.runtime)
                implementation(libs.cmp.foundation)
                implementation(libs.cmp.ui)
                implementation(libs.cmp.material3)
                implementation(libs.cmp.material.icons)
                implementation(libs.cmp.resources)
                implementation(libs.lifecycle.runtime.compose)
                implementation(libs.lifecycle.viewmodel.compose)
                implementation(libs.navigation.compose)
                implementation(libs.cmp.backhandler)
            }
        }
        wasmJsMain {
            kotlin.srcDir(buildInfo)
            dependencies {
                implementation(libs.sqlite.web)
                implementation(npm("@sqlite.org/sqlite-wasm", "3.55.0-build1"))
                implementation(npm("zxing-wasm", "3.1.9"))
                implementation(npm("fflate", "0.8.4"))
            }
        }
    }
}

// Compose 1.10 verliert im Browser nach dem ersten Bildschirmwechsel die Beschriftungen für Bildschirmleser, 1.12 nicht mehr.
// Android und iOS bleiben bei ihrer Version. Nur diese Gruppen tragen die gemeinsame Versionsnummer, Material zählt eigen.
val composeWeb = libs.versions.composeWeb.get()
configurations.configureEach {
    resolutionStrategy.eachDependency {
        if (requested.group in setOf("ui", "foundation", "animation", "runtime", "components").map { "org.jetbrains.compose.$it" }) useVersion(composeWeb)
    }
}

dependencies { add("kspWasmJs", libs.room3.compiler) }
