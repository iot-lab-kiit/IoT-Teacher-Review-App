import org.jetbrains.kotlin.gradle.plugin.mpp.apple.XCFramework

plugins {
    id("kritique.kmp.library")
    alias(libs.plugins.sqldelight)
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
        androidMain.dependencies {
            implementation(libs.sqldelight.android.driver)
        }
        androidUnitTest.dependencies {
            implementation(libs.sqldelight.sqlite.driver)
        }
        iosMain.dependencies {
            implementation(libs.sqldelight.native.driver)
        }
    }
}

android {
    namespace = "in.iot.lab.kritique.shared"
}

sqldelight {
    databases {
        create("KritiqueDatabase") {
            packageName.set("in.iot.lab.kritique.shared.storage")
        }
    }
}
