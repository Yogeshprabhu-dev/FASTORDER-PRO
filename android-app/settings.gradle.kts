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

rootProject.name = "FASTORDER-PRO"

include(":app")
include(":core:common")
include(":core:design-system")
include(":core:database")
include(":core:permissions")
include(":core:accessibility")
include(":core:notifications")
include(":engine:data-extraction")
include(":engine:event-detection")
include(":engine:decision-engine")
include(":engine:verification")
include(":engine:acceptance")
include(":platform-profiles:rapido")
include(":platform-profiles:uber")
include(":platform-profiles:ola")
include(":platform-profiles:namma-yatri")
include(":platform-profiles:porter")
include(":feature:authentication")
include(":feature:dashboard")
include(":feature:smart-filters")
include(":feature:app-connections")
include(":feature:history")
include(":feature:membership")
include(":feature:owner")
include(":feature:support")
