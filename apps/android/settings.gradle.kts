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
    }
}

rootProject.name = "PocketZapAndroid"

include(
    ":app",
    ":core:designsystem",
    ":core:ui",
    ":core:rust-bridge",
    ":core:security",
    ":feature:auth",
    ":feature:dashboard",
    ":feature:transactions",
    ":feature:journal",
    ":feature:budgets",
    ":feature:settings",
)
