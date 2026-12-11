plugins {
    alias(libs.plugins.kotlin.jvm)
    // Without this, `:app`'s lint run reports "Lint will treat :domain as an external
    // dependency and not analyze it" and skips the module: the domain layer - config,
    // token lifetimes, profile projection, failure types - is exactly the code the release
    // build minifies, so it is the last place to leave unanalyzed.
    alias(libs.plugins.android.lint)
}

kotlin {
    jvmToolchain(17)
}

dependencies {
    implementation(libs.kotlinx.coroutines.core)

    testImplementation(libs.junit)
    testImplementation(libs.kotlinx.coroutines.test)
}

tasks.test {
    useJUnit()
}

java {
    sourceCompatibility = JavaVersion.VERSION_17
    targetCompatibility = JavaVersion.VERSION_17
}
