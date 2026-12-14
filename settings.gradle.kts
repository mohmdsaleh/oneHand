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
        // Only for the text recognition library.
        maven {
            url = uri("https://jitpack.io")
            content { includeGroupByRegex("com\\.github.*") }
        }
    }
}

rootProject.name = "OneHandPro"

include(":app")
include(":core:model")
include(":core:data")
include(":core:actions")
include(":core:ui")
include(":core:overlay")
include(":feature:home")
include(":feature:slices")
include(":feature:rings")
include(":feature:look")
include(":feature:handle")
include(":feature:settings")
include(":feature:onboarding")
