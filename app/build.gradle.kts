plugins {
    id("com.android.application")
    id("org.jetbrains.kotlin.android")
}

android {
    namespace = "com.glasskeys.keyboard"
    compileSdk = 34
    defaultConfig {
        applicationId = "com.glasskeys.keyboard"
        minSdk = 24
        targetSdk = 34
        versionCode = 46
        versionName = "4.5-fix"
        // GIPHY key built into the app so users never have to enter one.
        // Set it with the GIPHY_API_KEY secret in GitHub Actions, or in gradle.properties (GIPHY_API_KEY=...).
        val giphyKey = System.getenv("GIPHY_API_KEY")
            ?: (project.findProperty("GIPHY_API_KEY") as String?) ?: ""
        buildConfigField("String", "GIPHY_API_KEY", "\"" + giphyKey.trim() + "\"")
    }
    buildFeatures { buildConfig = true }
    // Release signing key comes from environment variables (GitHub Actions secrets).
    // The SAME key must be used for every release, otherwise Android refuses to update the app.
    val ksPath = System.getenv("KEYSTORE_FILE")
    val hasKeystore = ksPath != null && File(ksPath).exists()
    signingConfigs {
        if (hasKeystore) {
            create("release") {
                storeFile = File(ksPath!!)
                storePassword = System.getenv("KEYSTORE_PASSWORD")
                keyAlias = System.getenv("KEY_ALIAS")
                keyPassword = System.getenv("KEY_PASSWORD")
            }
        }
    }
    buildTypes {
        release {
            isMinifyEnabled = false
            if (hasKeystore) signingConfig = signingConfigs.getByName("release")
        }
    }
    lint { checkReleaseBuilds = false }
    compileOptions {
        sourceCompatibility = JavaVersion.VERSION_17
        targetCompatibility = JavaVersion.VERSION_17
    }
    kotlinOptions { jvmTarget = "17" }
}

dependencies {
    implementation("androidx.core:core-ktx:1.13.1")
    implementation("androidx.appcompat:appcompat:1.7.0")
    implementation("androidx.activity:activity-ktx:1.9.2")
    implementation("androidx.preference:preference-ktx:1.2.1")
    implementation("androidx.recyclerview:recyclerview:1.3.2")
}
