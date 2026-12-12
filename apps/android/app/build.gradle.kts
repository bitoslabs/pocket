import java.util.Properties

plugins {
    alias(libs.plugins.android.application)
    alias(libs.plugins.kotlin.android)
    alias(libs.plugins.kotlin.compose)
}

val pocketZapVersionName = rootProject.file("../../VERSION")
    .takeIf { it.isFile }
    ?.readText()
    ?.trim()
    ?.takeIf { it.matches(Regex("""\d+\.\d+\.\d+""")) }
    ?: "1.0.0"

val pocketZapVersionParts = pocketZapVersionName.split('.').map(String::toInt)
// 100000 base = above the legacy 1.0.x builds (1.0.1 -> 10101) and keeps room
// for future majors. Keep in sync with scripts/sync-version.mjs and
// scripts/release/resolve-version.sh.
val pocketZapVersionCode = (
    100000 +
        pocketZapVersionParts[0] * 10000 +
        pocketZapVersionParts[1] * 100 +
        pocketZapVersionParts[2]
    ).coerceAtLeast(1)

android {
    namespace = "space.bitos.pocketzap"
    compileSdk = 36

    defaultConfig {
        applicationId = "space.bitos.pocketzap"
        minSdk = 26
        targetSdk = 36
        versionCode = (project.findProperty("versionCode") as String?)?.toIntOrNull() ?: pocketZapVersionCode
        versionName = (project.findProperty("versionName") as String?) ?: pocketZapVersionName
    }

    // Release signing can come from CI environment variables or a local
    // apps/android/keystore.properties file (gitignored). Never commit either.
    val keystoreProperties = Properties().apply {
        val file = rootProject.file("keystore.properties")
        if (file.isFile) file.inputStream().use { load(it) }
    }
    fun signingValue(env: String, key: String): String? =
        System.getenv(env)?.takeIf { it.isNotBlank() }
            ?: keystoreProperties.getProperty(key)?.takeIf { it.isNotBlank() }

    val keystorePath = signingValue("ANDROID_KEYSTORE_PATH", "storeFile")
    val hasReleaseKeystore = !keystorePath.isNullOrBlank() && file(keystorePath).exists()
    val requireReleaseSigning =
        (project.findProperty("requireSigning") as String?)?.toBoolean() == true

    if (requireReleaseSigning && !hasReleaseKeystore) {
        throw GradleException(
            "A release keystore is required for store builds. Set ANDROID_KEYSTORE_PATH " +
                "or apps/android/keystore.properties (see docs/store-release.md).",
        )
    }

    signingConfigs {
        if (hasReleaseKeystore) {
            create("release") {
                storeFile = file(keystorePath!!)
                storePassword = signingValue("ANDROID_KEYSTORE_PASSWORD", "storePassword") ?: ""
                keyAlias = signingValue("ANDROID_KEY_ALIAS", "keyAlias") ?: ""
                keyPassword = signingValue("ANDROID_KEY_PASSWORD", "keyPassword") ?: ""
            }
        }
    }

    buildTypes {
        release {
            isMinifyEnabled = false
            ndk {
                debugSymbolLevel = "SYMBOL_TABLE"
            }
            signingConfig = if (hasReleaseKeystore) {
                signingConfigs.getByName("release")
            } else {
                signingConfigs.getByName("debug")
            }
        }
    }

    bundle {
        language {
            // The app switches between en/th/lo in-app; Play must not strip
            // resource languages that the current device locale does not use.
            enableSplit = false
        }
    }

    buildFeatures {
        compose = true
    }

    compileOptions {
        sourceCompatibility = JavaVersion.VERSION_17
        targetCompatibility = JavaVersion.VERSION_17
    }

    kotlinOptions {
        jvmTarget = "17"
    }

    packaging {
        resources {
            excludes += setOf("META-INF/AL2.0", "META-INF/LGPL2.1", "META-INF/LICENSE*", "META-INF/NOTICE*")
        }
    }
}

dependencies {
    implementation(libs.androidx.core.ktx)
    implementation(libs.androidx.activity.compose)
    implementation(libs.androidx.fragment.ktx)
    implementation(platform(libs.androidx.compose.bom))
    implementation(libs.androidx.compose.ui)
    implementation(libs.androidx.compose.ui.tooling.preview)
    implementation(libs.androidx.compose.foundation)
    implementation(libs.androidx.compose.material3)
    implementation(libs.androidx.compose.material.icons.extended)
    implementation(libs.androidx.lifecycle.runtime.compose)
    implementation(libs.androidx.lifecycle.viewmodel.ktx)
    implementation(libs.androidx.lifecycle.viewmodel.compose)
    implementation(libs.androidx.navigation.compose)

    implementation(project(":core:designsystem"))
    implementation(project(":core:ui"))
    implementation(project(":core:rust-bridge"))
    implementation(project(":core:security"))
    implementation(project(":core:ai"))
    implementation(project(":feature:auth"))
    implementation(project(":feature:dashboard"))
    implementation(project(":feature:transactions"))
    implementation(project(":feature:journal"))
    implementation(project(":feature:budgets"))
    implementation(project(":feature:settings"))
    implementation(project(":feature:assistant"))

    debugImplementation(libs.androidx.compose.ui.tooling)
}
