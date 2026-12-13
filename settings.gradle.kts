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
        google()
        mavenCentral()
    }
}

rootProject.name = "VinyllaTV"
include(":app")
include(":core:designsystem")
include(":core:player")
include(":core:source")
include(":core:metadata")
include(":core:library")
include(":feature:designdemo")
include(":feature:home")
include(":feature:playlist")
include(":feature:player")
include(":feature:search")
include(":feature:settings")
include(":feature:toplist")
include(":feature:library")
