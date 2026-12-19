// Top-level build file where you can add configuration options common to all sub-projects/modules.
plugins {
    alias(libs.plugins.androidApplication) apply false
    alias(libs.plugins.jetbrainsKotlinAndroid) apply false
    alias(libs.plugins.kotlinMultiplatform) apply false
    alias(libs.plugins.kotlinSerialization) apply false
    alias(libs.plugins.androidLibrary) apply false
    alias(libs.plugins.sqldelight) apply false
    alias(libs.plugins.skie) apply false
    alias(libs.plugins.kover) apply false

    // Hilt
    alias(libs.plugins.androidHilt) apply false
    alias(libs.plugins.devtools.ksp) apply false

    // Google Services
    alias(libs.plugins.googleServices) apply false

    // Static analysis (CI gate): `./gradlew detekt`
    alias(libs.plugins.detekt)
}

// One detekt run over every module's sources. Existing findings live in the baseline;
// regenerate it only when deliberately accepting debt: `./gradlew detektBaseline`.
detekt {
    source.setFrom(subprojects.map { it.file("src") })
    buildUponDefaultConfig = true
    config.setFrom(file("config/detekt/detekt.yml"))
    baseline = file("config/detekt/baseline.xml")
    parallel = true
}

dependencies {
    detektPlugins(libs.detekt.formatting)
}
