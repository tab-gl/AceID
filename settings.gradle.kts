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
        // The Ace ID Android SDK is published as a release artifact by tab-gl/aid-sdk.
        // A future release will also appear on Maven Central as cc.ace-base:ace-id-android;
        // see docs/build.md for how to switch.
        flatDir {
            dirs(rootProject.layout.projectDirectory.dir("libs"))
        }
    }
}

rootProject.name = "AceID"

include(":app", ":domain", ":data", ":designsystem")
