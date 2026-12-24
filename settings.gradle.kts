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
    }
}

rootProject.name = "Stickpump"
include(":app", ":core", ":shared", ":wear")
