plugins {
    id("com.android.application")
}

android {
    namespace = "ink.paper"
    compileSdk = 36
    enableKotlin = true

    defaultConfig {
        applicationId = "ink.paper"
        minSdk = 17
        targetSdk = 36
        versionCode = 1
        versionName = "1.0"
    }

    signingConfigs {
        create("release") {
            storeFile = file(System.getProperty("user.home") + "/.android/debug.keystore")
            storePassword = "android"
            keyAlias = "androiddebugkey"
            keyPassword = "android"
        }
    }

    buildTypes {
        release {
            isMinifyEnabled = true
            isShrinkResources = true
            signingConfig = signingConfigs.getByName("release")
            proguardFiles(
                getDefaultProguardFile("proguard-android-optimize.txt"),
                "proguard-rules.pro"
            )
        }
    }

    compileOptions {
        sourceCompatibility = JavaVersion.VERSION_17
        targetCompatibility = JavaVersion.VERSION_17
    }

    packaging {
        resources {
            excludes += setOf(
                "META-INF/DEPENDENCIES",
                "META-INF/LICENSE",
                "META-INF/LICENSE.txt",
                // Kotlin builtins metadata is only needed by kotlin-reflect,
                // which this app does not ship.
                "kotlin/**"
            )
        }
    }
}

dependencies {
    // The only external library: QR codes for WiFi transfer.
    implementation(files("../libs/zxing-core-3.5.1.jar"))

    testImplementation("junit:junit:4.13.2")
    testImplementation("org.json:json:20240303")
}
