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
        // Liquid glass (styropyr0/PrismalAGSL) is published on JitPack only; the artifact
        // is com.github.styropyr0:PrismalAGSL:<tag>. Scoped to that group so no other
        // dependency can ever be resolved from jitpack.io.
        maven("https://jitpack.io") {
            content { includeGroup("com.github.styropyr0.PrismalAGSL") }
        }
        // The Ace ID Android SDK is published as a release artifact by tab-gl/aid-sdk.
        // A future release will also appear on Maven Central as cc.ace-base:ace-id-android;
        // see docs/build.md for how to switch.
        flatDir {
            // In settings.gradle.kts, `rootProject` is the *Settings* object, which has no
            // `layout`. The settings directory is the repository root, so `dir("libs")` is
            // relative to it and resolves to the same place without touching rootProject.
            // (This was the first thing a real Gradle run caught — the whole build failed to
            // configure because of it, and no amount of static checking could have.)
            dirs(rootDir.resolve("libs"))
        }
    }
}

rootProject.name = "AceID"

include(":app", ":domain", ":data", ":designsystem")
