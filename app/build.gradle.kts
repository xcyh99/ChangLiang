plugins {
    id("com.android.application")
    id("org.jetbrains.kotlin.android")
}

android {
    namespace = "com.shizi.changliang"
    compileSdk = 36
    defaultConfig {
        applicationId = "com.shizi.changliang"
        minSdk = 23
        targetSdk = 35
        versionCode = 100
        versionName = "1.0"
    }
    compileOptions {
        sourceCompatibility = JavaVersion.VERSION_17
        targetCompatibility = JavaVersion.VERSION_17
    }
    kotlin {
        compilerOptions {
            jvmTarget.set(org.jetbrains.kotlin.gradle.dsl.JvmTarget.JVM_17)
        }
    }
    buildTypes {
        release {
            // R8 removes unused code and optimizes the small standalone APK.
            isMinifyEnabled = true
            isShrinkResources = true
            // Keep release artifacts installable for this test/distribution workflow.
            signingConfig = signingConfigs.getByName("debug")
            proguardFiles(
                getDefaultProguardFile("proguard-android-optimize.txt"),
                "proguard-rules.pro"
            )
        }
    }
}
dependencies { testImplementation("junit:junit:4.13.2") }
