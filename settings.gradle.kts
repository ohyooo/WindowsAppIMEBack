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
        google {
            content {
                includeGroupByRegex("com\\.android.*")
                includeGroupByRegex("com\\.google.*")
                includeGroupByRegex("androidx.*")
            }
        }
        mavenCentral()
        exclusiveContent {
            forRepository {
                maven {
                    name = "Xposed"
                    url = uri("https://api.xposed.info/")
                }
            }
            filter { includeVersion("de.robv.android.xposed", "api", "82") }
        }
    }
}

rootProject.name = "WindowsAppIMEBack"
include(":app")
