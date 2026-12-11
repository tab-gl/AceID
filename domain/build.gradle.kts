plugins {
    alias(libs.plugins.kotlin.jvm)
}

// Lint, applied in the body rather than in the plugins block.
//
// Without it, `:app`'s lint run prints "Lint will treat :domain as an external dependency
// and not analyze it" and skips this module - the layer that holds AceIdConfig, the token
// lifetimes, ProfileProjector and the failure types, which is exactly what R8 minifies in
// release. It cannot go in the plugins block: com.android.lint ships inside AGP and has no
// plugin marker of its own, so a versioned request fails with "already on the classpath
// with an unknown version" and an unversioned one with "must include a version number".
// Applying it from the body uses AGP, which the root script already puts on the classpath.
apply(plugin = "com.android.lint")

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
