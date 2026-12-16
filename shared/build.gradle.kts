import org.jetbrains.kotlin.gradle.plugin.mpp.apple.XCFramework

plugins {
    id("kritique.kmp.library")
}

kotlin {
    val frameworkName = "Shared"
    val xcFramework = XCFramework(frameworkName)
    listOf(iosArm64(), iosSimulatorArm64()).forEach { target ->
        target.binaries.framework {
            baseName = frameworkName
            xcFramework.add(this)
        }
    }

    sourceSets {
        commonTest.dependencies {
            implementation(kotlin("test"))
        }
    }
}

android {
    namespace = "in.iot.lab.kritique.shared"
}
