plugins {
    id("com.android.library")
}

android {
    compileSdk = 36

    defaultConfig {
        minSdk = 26
    }

    compileOptions {
        sourceCompatibility = androidJvmTarget
        targetCompatibility = androidJvmTarget
    }
}
