import java.util.Properties

plugins {
    alias(libs.plugins.androidApplication)
    alias(libs.plugins.jetbrainsKotlinAndroid)

    // Hilt Dependency Plugin
    alias(libs.plugins.devtools.ksp)
    alias(libs.plugins.androidHilt)

    // Google Services Plugin
    alias(libs.plugins.googleServices)
    alias(libs.plugins.kotlinCompose)
}

// The shared v2 path is opt-in for local builds: set V2_BASE_URL in local.properties. Release builds
// always stay on v1 until the backend cutover (Kritique-Backend#71).
val v2BaseUrl: String = Properties().apply {
    rootProject.file("local.properties").takeIf { it.exists() }?.inputStream()?.use { load(it) }
}.getProperty("V2_BASE_URL", "").trim().removeSurrounding("\"")

android {
    namespace = "in.iot.lab.kritique"
    compileSdk = 36

    defaultConfig {
        applicationId = "in.iot.lab.kritique"
        minSdk = 26
        targetSdk = 34
        versionCode = 4
        versionName = "2.0.0"

        testInstrumentationRunner = "androidx.test.runner.AndroidJUnitRunner"
        vectorDrawables {
            useSupportLibrary = true
        }
        buildConfigField("boolean", "USE_SHARED_V2", v2BaseUrl.isNotEmpty().toString())
        buildConfigField("String", "V2_BASE_URL", "\"$v2BaseUrl\"")
    }

    buildTypes {
        release {
            buildConfigField("boolean", "USE_SHARED_V2", "false")
            buildConfigField("String", "V2_BASE_URL", "\"\"")
            isDebuggable = false
            isMinifyEnabled = true
            isShrinkResources = true
            proguardFiles(
                getDefaultProguardFile("proguard-android-optimize.txt"),
                "proguard-rules.pro"
            )
            signingConfig = signingConfigs.getByName("debug")
        }
    }
    compileOptions {
        sourceCompatibility = JavaVersion.VERSION_1_8
        targetCompatibility = JavaVersion.VERSION_1_8
    }
    kotlinOptions {
        jvmTarget = "1.8"
    }
    buildFeatures {
        compose = true
        buildConfig = true
    }

    packaging {
        resources {
            excludes += "/META-INF/{AL2.0,LGPL2.1}"
        }
    }

    // CI gate: `./gradlew :app:lintDebug` lints this module and every module it depends on.
    // Existing issues live in the baseline; new errors fail the build.
    lint {
        checkDependencies = true
        abortOnError = true
        baseline = file("lint-baseline.xml")
    }
}

dependencies {

    // Base Dependencies :----------------------------------------------------
    implementation(libs.androidx.core.ktx)
    implementation(libs.androidx.lifecycle.runtime.ktx)
    implementation(libs.androidx.activity.compose)
    implementation(platform(libs.androidx.compose.bom))
    implementation(libs.androidx.ui)
    implementation(libs.androidx.ui.graphics)
    implementation(libs.androidx.ui.tooling.preview)
    testImplementation(libs.junit)
    testImplementation(libs.kotlinx.coroutines.test)
    androidTestImplementation(libs.androidx.junit)
    androidTestImplementation(libs.androidx.espresso.core)
    androidTestImplementation(platform(libs.androidx.compose.bom))
    androidTestImplementation(libs.androidx.ui.test.junit4)
    debugImplementation(libs.androidx.ui.tooling)
    debugImplementation(libs.androidx.ui.test.manifest)

    // Material 3 Dependency
    implementation(libs.androidx.material3)
    implementation(libs.material.icons.extended)

    // Navigation Dependency
    implementation(libs.androidx.navigation)
    // -----------------------------------------------------------------------

    // Google Play In-App Update
    implementation(libs.app.update.ktx)

    // Hilt Dependencies
    implementation(libs.com.google.dagger)
    ksp(libs.hilt.compiler)
    implementation(libs.androidx.hilt.navigation)

    implementation("dev.chrisbanes.haze:haze:1.5.1")
    implementation("dev.chrisbanes.haze:haze-materials:1.5.1")

    // Dependency of the design module
    implementation(project(":core:design"))

    // Dependency of the data module
    implementation(project(":data"))

    implementation(project(":shared"))

    implementation(platform(libs.firebase.bom))
    implementation(libs.firebase.auth)
    implementation(libs.kotlinx.coroutines.play.services)

    // Dependency of the auth module
    implementation(project(":auth"))

    // Dependency of the review module
    implementation(project(":review"))

    // Dependency of the history module
    implementation(project(":history"))

    // Dependency of the profile module
    implementation(project(":profile"))


}
