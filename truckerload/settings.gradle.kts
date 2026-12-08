pluginManagement {
    repositories {
        google {
            content {
                includeGroupByRegex("com\\.android.*")
                includeGroupByRegex("com\\.google.*")
                includeGroupByRegex("androidx.*")
            }
        }
        mavenCentral()
        gradlePluginPortal()
    }
}
dependencyResolutionManagement {
    repositoriesMode.set(RepositoriesMode.FAIL_ON_PROJECT_REPOS)
    repositories {
        val robolectricPrefetch = rootDir.resolve("build/robolectric-prefetch")
        robolectricPrefetch.mkdirs()
        maven { url = uri(robolectricPrefetch) }
        google()
        mavenCentral()
        maven { url = uri("https://jitpack.io") }
    }
}

rootProject.name = "TruckoRig"
include(":app")
include(":baselineprofile")
include(":shared")
include(":shared:contract")
include(":shared:domain")
