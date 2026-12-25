plugins {
    id("com.android.application")
    id("org.jetbrains.kotlin.android")
}

android {
    namespace = "com.personal.transformos"
    compileSdk = 34

    defaultConfig {
        applicationId = "com.personal.transformos"
        minSdk = 26
        targetSdk = 34
        versionCode = 49
        versionName = "5.26-MorningSleepDuaReusableRoutine"
    }

    signingConfigs {
        create("fixedDebug") {
            storeFile = file("transformos-fixed.jks")
            storePassword = "TransformOS2026"
            keyAlias = "transformos"
            keyPassword = "TransformOS2026"
        }
    }

    buildTypes {
        getByName("debug") {
            signingConfig = signingConfigs.getByName("fixedDebug")
        }
        release {
            isMinifyEnabled = false
            signingConfig = signingConfigs.getByName("fixedDebug")
        }
    }
    compileOptions {
        sourceCompatibility = JavaVersion.VERSION_17
        targetCompatibility = JavaVersion.VERSION_17
    }
    kotlinOptions {
        jvmTarget = "17"
    }
}

dependencies {
    implementation("androidx.core:core-ktx:1.13.1")
    implementation("androidx.appcompat:appcompat:1.7.0")
    implementation("com.google.android.material:material:1.12.0")
    implementation("androidx.recyclerview:recyclerview:1.3.2")
}
