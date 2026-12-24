pluginManagement {
    repositories {
        google()
        mavenCentral()
        gradlePluginPortal()
    }
}

dependencyResolutionManagement {
    repositoriesMode.set(RepositoriesMode.FAIL_ON_PROJECT_REPOS)
    repositories {
        google()
        mavenCentral()
        // Werkzeuge für das Web-Ziel. Kotlin trägt sie sonst je Projekt ein, das verbietet FAIL_ON_PROJECT_REPOS.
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
}

rootProject.name = "GymTracker"
include(":app", ":core", ":shared", ":wear", ":web")
