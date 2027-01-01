plugins {
    alias(libs.plugins.android.library)
    alias(libs.plugins.kotlin.android)
    alias(libs.plugins.kotlin.compose)
}

android {
    namespace = "tab.aid.design"
    compileSdk = 37
    // Compose 1.13.1 and PrismalAGSL 1.0.9 are compiled against android-37.2; the AAR
    // metadata check refuses them against 37.0 (the platform name is the same API level
    // plus a minor version, so this is not a targetSdk or behaviour change).
    compileSdkMinor = 2

    defaultConfig {
        minSdk = 26
    }

    buildFeatures {
        compose = true
    }

    compileOptions {
        sourceCompatibility = JavaVersion.VERSION_17
        targetCompatibility = JavaVersion.VERSION_17
    }

    testOptions {
        unitTests {
            isIncludeAndroidResources = true
            isReturnDefaultValues = true
        }
    }

    lint {
        // A finding that does not fail the build is a finding nobody reads. `:app` already
        // gates on errors; these two modules are where the DTOs, the R8 keep rules, the
        // session storage and the whole design system live, and a lint error there is as
        // real as one in the app. Warnings stay warnings - the pinning warnings this project
        // accepts on purpose (see app/lint.xml) are not errors, and making every warning
        // fatal would mean a dependency bump breaks the build for being newer than the
        // pin.
        abortOnError = true
        warningsAsErrors = false
        checkDependencies = true
        // No `disable` for GradleDependency/AndroidGradlePluginVersion here on purpose:
        // `disable` in a library module also applies to the projects that depend on it, so
        // repeating :app's exclusions would quietly turn those checks off app-wide. Errors
        // only; an outdated-pin warning in a library is not a build failure.
    }
}

kotlin {
    jvmToolchain(17)
}

dependencies {
    implementation(platform(libs.compose.bom))
    implementation(libs.compose.ui)
    implementation(libs.compose.ui.graphics)
    implementation(libs.compose.material3)
    // Liquid glass surfaces (styropyr0/PrismalAGSL). `api`, not `implementation`: the
    // glass helpers in AceGlass.kt have PrismalBackdrop and PrismalGlassLayer in their
    // signatures, so :app cannot call them without the types on its compile classpath.
    api(libs.prismal)
    implementation(libs.compose.ui.tooling.preview)
    implementation(libs.androidx.core.ktx)

    debugImplementation(libs.compose.ui.tooling)

    testImplementation(libs.junit)
    testImplementation(libs.robolectric)
    testImplementation(libs.androidx.test.core)
    testImplementation(libs.androidx.test.ext.junit)
    testImplementation(platform(libs.compose.bom))
    testImplementation(libs.compose.ui.test.junit4)
    testImplementation(libs.compose.ui.test.manifest)
}

// Robolectric resolves its Android runtime (android-all-instrumented) at test time, outside
// Gradle's repositories and cache. Pinning it as a test-only dependency makes Gradle fetch and
// cache it, and points Robolectric at that copy, so a test run does not depend on a separate
// download. The coordinate is the one Robolectric 4.16 requests for this suite (SDK 34).
val robolectricRuntime by configurations.creating {
    isTransitive = false
}

dependencies {
    robolectricRuntime("org.robolectric:android-all-instrumented:14-robolectric-10818077-i7")
}

val robolectricRuntimeDir = layout.buildDirectory.dir("robolectric-runtime")

val resolveRobolectricRuntime by tasks.registering(Copy::class) {
    from(robolectricRuntime)
    into(robolectricRuntimeDir)
}

tasks.withType<Test>().configureEach {
    dependsOn(resolveRobolectricRuntime)
    systemProperty("robolectric.dependency.dir", robolectricRuntimeDir.get().asFile.absolutePath)
}
