/*
 * Eigener Gradle-Bau für die Web-App: gradle -p web wasmJsBrowserDistribution
 * Sie braucht neuere Versionen von Kotlin und Compose als Android und iOS (erst Compose 1.13 beschreibt die Oberfläche im Browser
 * vollständig für VoiceOver) und Room 3. So bleibt der Bau der beiden Apps davon unberührt.
 */
pluginManagement {
    repositories {
        google()
        // Googles Spiegel von Maven Central: Das Original weist die CI oft mit 429 ab. Was dort fehlt, kommt weiter von Maven Central.
        maven("https://maven-central.storage-download.googleapis.com/maven2")
        mavenCentral()
        gradlePluginPortal()
    }
}

dependencyResolutionManagement {
    repositoriesMode.set(RepositoriesMode.FAIL_ON_PROJECT_REPOS)
    repositories {
        google()
        maven("https://maven-central.storage-download.googleapis.com/maven2")
        mavenCentral()
        // Werkzeuge fürs Web. Kotlin trägt sie sonst je Projekt ein, das verbietet FAIL_ON_PROJECT_REPOS.
        fun tool(name: String, url: String, module: String, pattern: String) = exclusiveContent {
            forRepository {
                ivy(url) {
                    this.name = name
                    patternLayout { artifact(pattern) }
                    metadataSources { artifact() }
                }
            }
            filter { includeModule(module.substringBefore(':'), module.substringAfter(':')) }
        }
        tool("Node.js", "https://nodejs.org/dist", "org.nodejs:node", "v[revision]/[artifact](-v[revision]-[classifier]).[ext]")
        tool("Yarn", "https://github.com/yarnpkg/yarn/releases/download", "com.yarnpkg:yarn", "v[revision]/[artifact](-v[revision]).[ext]")
        tool("Binaryen", "https://github.com/WebAssembly/binaryen/releases/download", "com.github.webassembly:binaryen", "version_[revision]/[module]-version_[revision]-[classifier].[ext]")
    }
    versionCatalogs {
        create("libs") {
            from(files("../gradle/libs.versions.toml"))
            version("kotlin", "2.4.20")
            version("composeMultiplatform", "1.13.0")
        }
    }
}

rootProject.name = "stickpump-web"
include(":core")
project(":core").projectDir = file("../core")

// Beide Gradle-Bauten übersetzen `:core`, mit verschiedenen Kotlin-Versionen. Sie dürfen sich die Ausgabe nicht teilen.
gradle.beforeProject { if (path == ":core") layout.buildDirectory.set(rootDir.resolve("build/core")) }
