import org.jetbrains.kotlin.gradle.dsl.JvmTarget

plugins {
    id("kritique.android.library")
    id("org.jetbrains.kotlin.multiplatform")
}

kotlin {
    androidTarget {
        compilerOptions {
            jvmTarget.set(JvmTarget.fromTarget(androidJvmTarget.toString()))
        }
    }
}
