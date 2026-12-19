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
        maven(url = "https://jitpack.io")
        // FFmpegKit community builds (if not on Maven Central mirror)
        maven(url = "https://www.jitpack.io")
    }
}

rootProject.name = "NaghlNow"
include(":app")
