import java.util.Properties

// :app — the Compose UI, notification service and alert scheduler.
plugins {
    alias(libs.plugins.android.application)
    alias(libs.plugins.kotlin.android)
    alias(libs.plugins.kotlin.compose)
}

// Release signing: the CI workflow writes the keystore into .ci-keystore/ and exports these
// env vars. With no keystore present (a plain local build) we fall back to the debug key so
// ./gradlew :app:assembleRelease still works.
val keystoreFile: String? = System.getenv("RADAR_KEYSTORE_FILE")
    ?: file("keystore.properties").takeIf { it.exists() }?.let { f ->
        Properties().apply { f.inputStream().use { load(it) } }.getProperty("storeFile")
    }

android {
    namespace = "com.kashmoni.radar.app"
    compileSdk = 36

    defaultConfig {
        applicationId = "com.kashmoni.radar"
        minSdk = 26
        targetSdk = 36
        versionCode = 31
        versionName = "2.0.1"
        resourceConfigurations += listOf("en")
    }

    signingConfigs {
        if (keystoreFile != null && file(keystoreFile).exists()) {
            create("radar") {
                storeFile = file(keystoreFile)
                storePassword = System.getenv("RADAR_KEYSTORE_PASSWORD") ?: "kashmoni-radar"
                keyAlias = System.getenv("RADAR_KEY_ALIAS") ?: "radar"
                keyPassword = System.getenv("RADAR_KEY_PASSWORD") ?: "kashmoni-radar"
            }
        }
    }

    buildTypes {
        debug {
            applicationIdSuffix = ".debug"
            versionNameSuffix = "-debug"
        }
        release {
            isMinifyEnabled = false
            isShrinkResources = false
            proguardFiles(getDefaultProguardFile("proguard-android-optimize.txt"), "proguard-rules.pro")
            // Signed with the stable CI key when available, so builds install over each other.
            signingConfig = signingConfigs.findByName("radar") ?: signingConfigs.getByName("debug")
        }
    }

    compileOptions {
        sourceCompatibility = JavaVersion.VERSION_17
        targetCompatibility = JavaVersion.VERSION_17
    }

    kotlinOptions {
        jvmTarget = "17"
    }

    buildFeatures {
        compose = true
    }

    packaging {
        resources.excludes += setOf("/META-INF/{AL2.0,LGPL2.1}")
    }
}

dependencies {
    implementation(project(":core"))
    implementation(project(":data"))

    implementation(libs.androidx.core.ktx)
    implementation(libs.androidx.lifecycle.runtime.ktx)
    implementation(libs.androidx.lifecycle.viewmodel.compose)
    implementation(libs.androidx.activity.compose)
    implementation(libs.kotlinx.coroutines.android)
    implementation(libs.play.billing)
    implementation(libs.kotlinx.serialization.json)

    implementation(platform(libs.androidx.compose.bom))
    implementation(libs.androidx.ui)
    implementation(libs.androidx.ui.graphics)
    implementation(libs.androidx.ui.tooling.preview)
    implementation(libs.androidx.material3)

    debugImplementation(libs.androidx.ui.tooling)
}
