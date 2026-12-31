plugins {
    id("com.android.application")
    id("org.jetbrains.kotlin.android")
    id("org.jetbrains.kotlin.plugin.compose")
}
val buildNumber = (System.getenv("BUILD_NUMBER") ?: "1").toInt()
val keystorePath: String? = System.getenv("SIGNING_STORE_FILE")

android {
    namespace = "id.natarastudio.sonorafx"
    compileSdk = 35
    defaultConfig {
        applicationId = "id.natarastudio.sonorafx"
        minSdk = 24
        targetSdk = 35
        versionCode = buildNumber
        versionName = "1.0.$buildNumber"
        buildConfigField("String", "API_BASE", "\"https://sonora-fx-api.natara-studio.workers.dev\"")
        buildConfigField("String", "UPDATE_REPO", "\"gurundanatan-sketch/SONORA-FX\"")
    }
    signingConfigs {
        if (keystorePath != null) create("natan") {
            storeFile = file(keystorePath)
            storeType = "pkcs12"
            storePassword = System.getenv("SIGNING_PASSWORD")
            keyAlias = "sonora"
            keyPassword = System.getenv("SIGNING_PASSWORD")
        }
    }
    buildTypes {
        debug { applicationIdSuffix = ".debug" }
        release {
            isMinifyEnabled = false
            if (keystorePath != null) signingConfig = signingConfigs.getByName("natan")
        }
    }
    buildFeatures { compose = true; buildConfig = true }
    compileOptions { sourceCompatibility = JavaVersion.VERSION_17; targetCompatibility = JavaVersion.VERSION_17 }
    kotlinOptions {
        jvmTarget = "17"
        freeCompilerArgs += listOf(
            "-opt-in=androidx.compose.material3.ExperimentalMaterial3Api",
            "-opt-in=androidx.compose.foundation.layout.ExperimentalLayoutApi",
        )
    }
    lint { abortOnError = false; checkReleaseBuilds = false }
}
dependencies {
    implementation(project(":core:data"))
    implementation(project(":core:player"))
    implementation(project(":core:download"))
    implementation(project(":core:design"))
    implementation("androidx.core:core-ktx:1.15.0")
    implementation("androidx.activity:activity-compose:1.9.3")
    implementation("androidx.navigation:navigation-compose:2.8.5")
    implementation("androidx.lifecycle:lifecycle-viewmodel-compose:2.8.7")
    implementation("androidx.lifecycle:lifecycle-runtime-compose:2.8.7")
}
