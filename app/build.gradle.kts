import java.util.Properties

plugins {
    alias(libs.plugins.android.application)
    alias(libs.plugins.kotlin.android)
    alias(libs.plugins.kotlin.compose)
}

/**
 * Environment configuration is read from Gradle properties (`gradle.properties`,
 * `local.properties`, or `-P` flags) and compiled into BuildConfig. Only public
 * values are allowed here: an OIDC public client has no secret, and no privileged
 * key may ever be compiled into the APK.
 */
val aceIdProperties = Properties().apply {
    val files = listOf(
        rootProject.file("gradle.properties"),
        rootProject.file("local.properties"),
    )
    files.filter { it.exists() }.forEach { file -> file.inputStream().use { load(it) } }
}

fun aceIdProperty(name: String, default: String = ""): String =
    (project.findProperty(name) as String?)?.takeIf { it.isNotBlank() }
        // A property that is present but blank (e.g. `aceid.issuer=`) must be treated as
        // absent, not as the empty string: getProperty(name, default) returns the blank
        // value and would otherwise hand an empty issuer to Retrofit, which then throws a
        // cryptic IllegalArgumentException at first API use. Treat blank as absent so the
        // default (or BuildConfig) applies and the app routes to configuration, not a crash.
        ?: aceIdProperties.getProperty(name)?.takeIf { it.isNotBlank() }
        ?: default

val aceIdIssuer = aceIdProperty("aceid.issuer", "https://identity.ace-base.cc")
val aceIdClientId = aceIdProperty("aceid.clientId", "")

android {
    namespace = "app.tab.aid"
    compileSdk = 37
    // Compose 1.13.1 and PrismalAGSL 1.0.9 are compiled against android-37.2; the AAR
    // metadata check refuses them against 37.0 (the platform name is the same API level
    // plus a minor version, so this is not a targetSdk or behaviour change).
    compileSdkMinor = 2

    defaultConfig {
        applicationId = "app.tab.aid"
        minSdk = 26
        targetSdk = 36
        versionCode = 1
        versionName = "1.0.0"

        testInstrumentationRunner = "androidx.test.runner.AndroidJUnitRunner"
        vectorDrawables.useSupportLibrary = true

        buildConfigField("String", "ACE_ID_ISSUER", "\"$aceIdIssuer\"")
        buildConfigField("String", "ACE_ID_CLIENT_ID", "\"$aceIdClientId\"")
        // The redirect scheme is a private-use scheme owned by this app. It is kept
        // stable per build type so a debug build can coexist with a release build
        // and each has its own URI registered in AIDC.
        manifestPlaceholders["oauthScheme"] = "app.tab.aid"
        buildConfigField("String", "ACE_ID_REDIRECT_URI", "\"app.tab.aid:/oauth/callback\"")
    }

    /*
     * Release signing.
     *
     * The keystore is never committed. CI decodes ACEID_KEYSTORE_BASE64 into a temporary
     * file and exports its path (ACEID_KEYSTORE_FILE) plus the passwords and alias; a local
     * `assembleRelease` without those variables stays unsigned, which is what it should be.
     */
    signingConfigs {
        create("release") {
            val storePath = System.getenv("ACEID_KEYSTORE_FILE")
            if (!storePath.isNullOrBlank()) {
                storeFile = file(storePath)
                // The generated release key is a PKCS#12 store; naming the type keeps the
                // build from guessing from the file extension.
                storeType = "PKCS12"
                storePassword = System.getenv("ACEID_KEYSTORE_PASSWORD")
                keyAlias = System.getenv("ACEID_KEY_ALIAS")
                keyPassword = System.getenv("ACEID_KEY_PASSWORD")
            }
        }
    }

    buildTypes {
        debug {
            applicationIdSuffix = ".debug"
            versionNameSuffix = "-debug"
            buildConfigField("boolean", "VERBOSE_HTTP_LOGS", "true")
            // Separate scheme so a debug build never steals the release redirect.
            manifestPlaceholders["oauthScheme"] = "app.tab.aid.debug"
            buildConfigField("String", "ACE_ID_REDIRECT_URI", "\"app.tab.aid.debug:/oauth/callback\"")
        }
        release {
            // Only when a keystore was supplied: an empty signing config fails the build
            // with "Keystore file not set", which is the wrong error for a local build.
            if (!System.getenv("ACEID_KEYSTORE_FILE").isNullOrBlank()) {
                signingConfig = signingConfigs.getByName("release")
            }
            isMinifyEnabled = true
            isShrinkResources = true
            proguardFiles(
                getDefaultProguardFile("proguard-android-optimize.txt"),
                "proguard-rules.pro",
            )
            buildConfigField("boolean", "VERBOSE_HTTP_LOGS", "false")
        }
    }

    buildFeatures {
        compose = true
        buildConfig = true
    }

    compileOptions {
        sourceCompatibility = JavaVersion.VERSION_17
        targetCompatibility = JavaVersion.VERSION_17
    }

    /*
     * Per-ABI APKs, opt-in with -PabiSplits=true.
     *
     * The APK carries four small native libraries (androidx.graphics.path and the
     * datastore counter), one copy per architecture, so a split hands each device only
     * the one it runs and drops the rest. The universal APK is what a plain
     * assembleDebug / assembleRelease builds, so nothing changes unless the property is
     * passed.
     */
    splits {
        abi {
            isEnable = providers.gradleProperty("abiSplits").orNull == "true"
            reset()
            include("armeabi-v7a", "arm64-v8a", "x86", "x86_64")
            isUniversalApk = false
        }
    }

    packaging {
        resources {
            excludes += setOf(
                "/META-INF/{AL2.0,LGPL2.1}",
                "/META-INF/LICENSE*",
                "/META-INF/*.kotlin_module",
            )
        }
    }

    lint {
        abortOnError = true
        warningsAsErrors = false
        checkDependencies = true
        disable += setOf("GradleDependency", "AndroidGradlePluginVersion")
        // app/lint.xml carries one scoped exception (a documented API-27 attribute in an
        // API-26 app); everything else stays an error.
        lintConfig = file("lint.xml")
    }

    testOptions {
        unitTests {
            isIncludeAndroidResources = true
            isReturnDefaultValues = true
        }
    }
}

/**
 * A release build must not be assembled with an identity configuration that cannot work.
 *
 * The app already refuses to start an authorization when `AceIdConfig.isConfigured` is false,
 * which is the right runtime behaviour for a debug build someone forgot to configure. For a
 * release artifact that is not acceptable: it would ship an app that cannot sign anyone in,
 * and the failure would be discovered by a user rather than by CI.
 *
 * The redirect is checked for *shape* as well as presence. `app.tab.aid:/oauth/callback` is a
 * private-use URI with no authority; `app.tab.aid://callback` and an `https` URL both parse
 * perfectly and are still not what the identity provider registered for this client, so they
 * would fail at the token exchange instead of here. This duplicates one rule from
 * `AceIdConfig.isUsableRedirect` because a Gradle script cannot call Kotlin in `:domain`;
 * `EnvironmentTest` is what keeps the two agreeing, and the shared cases are listed there.
 */
val releaseRedirectUri = "app.tab.aid:/oauth/callback"

fun redirectShapeProblem(uri: String): String? {
    val scheme = uri.substringBefore(":", missingDelimiterValue = "")
    if (scheme.isEmpty()) return "has no scheme"
    if (!scheme.all { it.isLetterOrDigit() || it == '.' || it == '+' || it == '-' }) return "has an invalid scheme"
    if (scheme.equals("http", ignoreCase = true)) return "uses http"
    if (scheme.equals("https", ignoreCase = true)) return "uses https; this is a private-use scheme"
    val rest = uri.substringAfter(":", missingDelimiterValue = "")
    if (!rest.startsWith("/") || rest.startsWith("//")) return "has an authority or no path"
    if (rest.removePrefix("/").isBlank()) return "has an empty path"
    return null
}

val requireReleaseIdentityConfiguration by tasks.registering {
    // Everything this action needs is resolved at configuration time and captured as a
    // plain value. That is not tidiness: with the configuration cache on, a task action is
    // serialised and the script object it was declared in is not, so calling a function
    // declared in this file from inside `doLast` dereferences a null receiver at execution
    // ("Cannot invoke Build_gradle.redirectShapeProblem because <local5> is null") and only
    // on a run that replays the cache entry - the first run passes.
    val clientId = aceIdClientId
    val issuer = aceIdIssuer
    val redirect = releaseRedirectUri
    val redirectProblem = redirectShapeProblem(redirect)
    doLast {
        val problems = buildList {
            if (clientId.isBlank()) {
                add("aceid.clientId is not set (expected a registered public client id, e.g. aid-app)")
            }
            if (issuer.isBlank()) {
                add("aceid.issuer is not set")
            } else if (!issuer.startsWith("https://")) {
                add("aceid.issuer must be https for a release build, was: $issuer")
            }
            redirectProblem?.let { add("the release redirect $redirect $it") }
        }
        if (problems.isNotEmpty()) {
            throw GradleException(
                "Release identity configuration is incomplete:\n" +
                    problems.joinToString("\n") { "  - $it" } +
                    "\nSet these in gradle.properties or with -P. See docs/build.md.",
            )
        }
    }
}

tasks.matching { it.name == "preReleaseBuild" }.configureEach {
    dependsOn(requireReleaseIdentityConfiguration)
}

kotlin {
    jvmToolchain(17)
}

dependencies {
    implementation(project(":domain"))
    implementation(project(":data"))
    implementation(project(":designsystem"))

    implementation(libs.androidx.core.ktx)
    implementation(libs.androidx.core.splashscreen)
    implementation(libs.androidx.activity.compose)
    implementation(libs.androidx.fragment)
    implementation(libs.androidx.lifecycle.runtime.ktx)
    implementation(libs.androidx.lifecycle.runtime.compose)
    implementation(libs.androidx.lifecycle.viewmodel.compose)
    implementation(libs.androidx.navigation.compose)
    implementation(libs.kotlinx.coroutines.android)

    // QR scanning (ScanScreen.kt): the camera preview and its frame stream, and ZXing to
    // decode the code. camera-view carries PreviewView; camera-camera2 is the Camera2
    // backend the provider needs.
    implementation(libs.androidx.camera.core)
    implementation(libs.androidx.camera.camera2)
    implementation(libs.androidx.camera.lifecycle)
    implementation(libs.androidx.camera.view)
    implementation(libs.zxing.core)
    implementation(libs.androidx.work.runtime)
    // The notification marker (NotificationMarker.kt) keeps its cursor in DataStore.
    implementation(libs.androidx.datastore.preferences)

    implementation(platform(libs.compose.bom))
    implementation(libs.compose.ui)
    implementation(libs.compose.ui.graphics)
    implementation(libs.compose.material3)
    implementation(libs.compose.ui.tooling.preview)
    debugImplementation(libs.compose.ui.tooling)
    debugImplementation(libs.compose.ui.test.manifest)
    // Leak detection in debug builds only (performance checklist 65): it installs an
    // Activity/Fragment watcher and reports retained objects after a GC. Not in release.
    debugImplementation(libs.leakcanary.android)

    testImplementation(libs.junit)
    testImplementation(libs.kotlinx.coroutines.test)
    testImplementation(libs.robolectric)
    testImplementation(libs.androidx.test.core)
    testImplementation(libs.androidx.test.ext.junit)
    testImplementation(platform(libs.compose.bom))
    testImplementation(libs.compose.ui.test.junit4)

    androidTestImplementation(platform(libs.compose.bom))
    androidTestImplementation(libs.androidx.test.ext.junit)
    androidTestImplementation(libs.androidx.espresso.core)
    androidTestImplementation(libs.compose.ui.test.junit4)
    androidTestImplementation(libs.androidx.test.runner)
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
