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
            isMinifyEnabled = false
            val ks = System.getenv("LOOP_KEY_STORE")
            if (!ks.isNullOrBlank()) {
                signingConfig = signingConfigs.create("release") {
                    storeFile = file(ks)
                    storePassword = System.getenv("LOOP_STORE_PASSWORD")
                    keyAlias = System.getenv("LOOP_KEY_ALIAS")
                    keyPassword = System.getenv("LOOP_KEY_PASSWORD")
                }
            }
        }
    }
}
dependencies { testImplementation("junit:junit:4.13.2") }
