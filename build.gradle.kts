// Root build script. Plugin versions are declared once here and applied by modules;
// the version catalog (gradle/libs.versions.toml) carries dependency coordinates.

plugins {
    alias(libs.plugins.android.application) apply false
    alias(libs.plugins.android.library) apply false
    alias(libs.plugins.kotlin.android) apply false
    alias(libs.plugins.kotlin.jvm) apply false
    alias(libs.plugins.kotlin.compose) apply false
    alias(libs.plugins.kotlin.serialization) apply false
    // com.android.lint ships inside AGP, which is already on the build classpath: asking
    // for it at a version fails with "the plugin is already on the classpath with an
    // unknown version", so it is applied by id here and in the module that needs it.
    id("com.android.lint") apply false
}

// Keep the Gradle-managed JDK and the Kotlin/JVM toolchain in step with the modules.
tasks.withType<org.jetbrains.kotlin.gradle.tasks.KotlinCompile>().configureEach {
    compilerOptions {
        freeCompilerArgs.addAll("-Xjvm-default=all")
    }
}
