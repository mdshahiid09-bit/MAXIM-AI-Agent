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

rootProject.name = "MAXIM"

include(":app")
include(
    ":core:common",
    ":core:designsystem",
    ":core:database",
    ":core:network",
    ":core:security",
    ":core:permissions",
    ":core:navigation",
    ":core:notifications",
    ":core:downloads",
    ":core:updates",
    ":core:voice",
    ":core:memory",
    ":core:agent",
    ":core:automation",
    ":core:integrations",
)
include(
    ":feature:onboarding",
    ":feature:dashboard",
    ":feature:chat",
    ":feature:personas",
    ":feature:settings",
    ":feature:providers",
    ":feature:voiceassistant",
    ":feature:devicecontrol",
    ":feature:terminal",
    ":feature:coding",
    ":feature:research",
    ":feature:files",
    ":feature:downloads",
    ":feature:updatecenter",
    ":feature:memory",
    ":feature:activity",
    ":feature:privacy",
)
include(":domain", ":data")
