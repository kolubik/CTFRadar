plugins {
    id("com.android.application")
    id("org.jetbrains.kotlin.android")
}

android {
    namespace = "ua.ctfradar"
    compileSdk = 35

    defaultConfig {
        applicationId = "ua.ctfradar"
        minSdk = 26
        targetSdk = 34
        versionCode = 8
        versionName = "3.3"
    }

    // Release key comes from GitHub secrets (see .github/workflows/build.yml).
    // Local builds without these variables fall back to the standard debug key.
    val releaseKeystore = System.getenv("KEYSTORE_FILE")
    signingConfigs {
        create("release") {
            if (releaseKeystore != null) {
                storeFile = file(releaseKeystore)
                storePassword = System.getenv("KEYSTORE_PASSWORD")
                keyAlias = System.getenv("KEY_ALIAS")
                keyPassword = System.getenv("KEY_PASSWORD")
            }
        }
    }

    buildTypes {
        release {
            isMinifyEnabled = false
            signingConfig = if (releaseKeystore != null) signingConfigs.getByName("release")
            else signingConfigs.getByName("debug")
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
    implementation("com.airbnb.android:lottie:6.6.0")
}
