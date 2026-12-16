@file:Suppress("UnstableApiUsage")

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
        maven("https://jitpack.io")
    }
}
rootProject.name = "IoT Teacher Review"
include(":app")
include(":core:network")
include(":data")
include(":core:design")
include(":history")
include(":profile")
include(":auth")
include(":review")
include(":shared")
