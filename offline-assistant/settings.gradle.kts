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

rootProject.name = "OfflineHebrewAssistant"
include(":app", ":smollm", ":whisper")
project(":smollm").projectDir = file("external/SmolChat-Android/smollm")
project(":whisper").projectDir = file("external/whisper.cpp/examples/whisper.android/lib")
