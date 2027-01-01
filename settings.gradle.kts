pluginManagement {
    includeBuild("build-logic")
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

plugins {
    id("org.gradle.toolchains.foojay-resolver-convention") version "1.0.0"
}

dependencyResolutionManagement {
    repositoriesMode.set(RepositoriesMode.FAIL_ON_PROJECT_REPOS)
    repositories {
        google()
        mavenCentral()
    }
}

rootProject.name = "Privacy"
include(":app")

include(":core:model")
include(":core:common")
include(":core:designsystem")
include(":core:testing")
include(":core:network")
include(":core:data")
include(":core:navigation")
include(":core:database")
include(":core:datastore")
include(":core:domain")
include(":core:crypto")
include(":core:ui")
include(":core:notifications")
include(":core:media")
include(":feature:auth")
include(":feature:onboarding")
include(":feature:contacts")
include(":feature:chatlist")
include(":feature:chat")
include(":feature:settings")
include(":sync")
include(":core:media")
