plugins {
    alias(libs.plugins.android.library)
    alias(libs.plugins.kotlin.android)
    alias(libs.plugins.kotlin.serialization)
}

android {
    namespace = "space.bitos.pocketzap.core.ai"
    compileSdk = 36
    defaultConfig {
        minSdk = 26
        // Store builds hide the Lightning credit top-up flow: Google Play and
        // the App Store require their own billing for in-app digital goods.
        buildConfigField(
            "boolean",
            "STORE_BUILD",
            (project.findProperty("storeBuild") as String? ?: "false"),
        )
    }
    buildFeatures { buildConfig = true }
    compileOptions {
        sourceCompatibility = JavaVersion.VERSION_17
        targetCompatibility = JavaVersion.VERSION_17
    }
    kotlinOptions { jvmTarget = "17" }
}

dependencies {
    implementation(project(":core:rust-bridge"))
    implementation(project(":core:security"))
    implementation(libs.androidx.core.ktx)
    implementation(libs.kotlinx.serialization.json)
    implementation(libs.kotlinx.coroutines.core)
    implementation(libs.kotlinx.coroutines.android)
}
