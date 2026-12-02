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
        // QuickJS (JavaScript для деяких джерел манги)
        maven(url = "https://www.jitpack.io")
    }
}

rootProject.name = "Simba"
include(":app")
