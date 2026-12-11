plugins {
    alias(libs.plugins.android.library)
    alias(libs.plugins.kotlin.android)
    alias(libs.plugins.kotlin.compose)
}

android {
    namespace = "tab.aid.design"
    compileSdk = 36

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
