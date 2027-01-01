plugins {
    alias(libs.plugins.android.library)
    alias(libs.plugins.kotlin.android)
    alias(libs.plugins.kotlin.serialization)
}

android {
    namespace = "tab.aid.data"
    compileSdk = 37
    // Compose 1.13.1 and PrismalAGSL 1.0.9 are compiled against android-37.2; the AAR
    // metadata check refuses them against 37.0 (the platform name is the same API level
    // plus a minor version, so this is not a targetSdk or behaviour change).
    compileSdkMinor = 2

    defaultConfig {
        minSdk = 26
        consumerProguardFiles("consumer-rules.pro")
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
    api(project(":domain"))

    implementation(libs.androidx.core.ktx)
    implementation(libs.androidx.fragment)
    implementation(libs.androidx.datastore.preferences)
    // The Ace ID SDK wraps BiometricPrompt; the artifact must be on the runtime classpath.
    api(libs.androidx.biometric)
    // The SDK opens the authorization endpoint with CustomTabsIntent. Its AAR is resolved
    // from flatDir, which carries no POM, so the SDK's own dependency on androidx.browser
    // is never resolved: without this line the first sign-in throws
    // NoClassDefFoundError and the user sees "Something went wrong. Try again.".
    implementation(libs.androidx.browser)
    implementation(libs.kotlinx.coroutines.android)
    implementation(libs.kotlinx.serialization.json)

    implementation(libs.retrofit)
    implementation(libs.retrofit.kotlinx.serialization)
    // `api`, not `implementation`: ApiFactory.okHttpClient() has OkHttpClient in its public
    // signature and :app builds the client itself. With `implementation` the type is absent
    // from :app's compile classpath and the failure is "Cannot access class 'OkHttpClient'".
    api(libs.okhttp)
    // Debug-build request metadata only; bodies are never logged (see ApiFactory).
    implementation(libs.okhttp.logging)

    // Official Ace ID Android SDK (tab.aid.sdk). The AAR is pinned and verified
    // in tools/fetch-ace-id-sdk.sh; see docs/build.md.
    //
    // The `@aar` artifact type is required, not stylistic. The AAR is resolved from a
    // `flatDir` repository, and with a bare coordinate Gradle asks for
    // `ace-id-sdk-android-0.2.8.jar` — which does not exist, because the file is an .aar.
    // The build then fails at dependency resolution with "Could not find
    // cc.ace-base:ace-id-sdk-android:0.2.8", a message that says nothing about the artifact
    // type. `@aar` also keeps this a plain artifact dependency rather than turning it into a
    // project substitution.
    api(variantOf(libs.ace.id.sdk) { artifactType("aar") })

    testImplementation(libs.junit)
    testImplementation(libs.kotlinx.coroutines.test)
    testImplementation(libs.okhttp.mockwebserver)
}
