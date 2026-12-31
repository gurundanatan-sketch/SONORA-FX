plugins {
    id("com.android.library")
    id("org.jetbrains.kotlin.android")

}
android {
    namespace = "id.natarastudio.sonorafx.download"
    compileSdk = 35
    defaultConfig { minSdk = 24 }
    compileOptions { sourceCompatibility = JavaVersion.VERSION_17; targetCompatibility = JavaVersion.VERSION_17 }
    kotlinOptions { jvmTarget = "17" }

}
dependencies {
    implementation(project(":core:data"))
    api("androidx.work:work-runtime-ktx:2.10.0")
}
