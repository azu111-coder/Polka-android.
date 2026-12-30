plugins {
    id("com.android.application")
    id("org.jetbrains.kotlin.android")
    id("org.jetbrains.kotlin.plugin.compose")
}
val buildNumber = System.getenv("VERSION_CODE")?.toIntOrNull() ?: 1
val keyFile = System.getenv("MURCHIK_KEYSTORE_FILE")
val keyStorePassword = System.getenv("MURCHIK_KEYSTORE_PASSWORD")
val keyAliasValue = System.getenv("MURCHIK_KEY_ALIAS")
val keyPasswordValue = System.getenv("MURCHIK_KEY_PASSWORD")
val hasSigning = !keyFile.isNullOrBlank() && !keyStorePassword.isNullOrBlank() &&
    !keyAliasValue.isNullOrBlank() && !keyPasswordValue.isNullOrBlank()

android {
    namespace = "com.murchik.pet"
    compileSdk = 35
    defaultConfig {
        applicationId = "com.murchik.pet"
        minSdk = 23
        targetSdk = 35
        versionCode = buildNumber
        versionName = "0.1.$buildNumber"
    }
    signingConfigs {
        if (hasSigning) {
            create("murchikRelease") {
                storeFile = file(keyFile!!)
                storePassword = keyStorePassword
                keyAlias = keyAliasValue
                keyPassword = keyPasswordValue
            }
        }
    }
    buildTypes {
        getByName("debug") {
            if (hasSigning) signingConfig = signingConfigs.getByName("murchikRelease")
        }
    }
    buildFeatures { compose = true }
    compileOptions {
        sourceCompatibility = JavaVersion.VERSION_17
        targetCompatibility = JavaVersion.VERSION_17
    }
    kotlinOptions { jvmTarget = "17" }
}
dependencies {
    implementation(platform("androidx.compose:compose-bom:2024.12.01"))
    implementation("androidx.activity:activity-compose:1.9.3")
    implementation("androidx.compose.ui:ui")
    implementation("androidx.compose.ui:ui-tooling-preview")
    implementation("androidx.compose.material3:material3")
    implementation("androidx.compose.material:material-icons-extended")
    implementation("androidx.core:core-ktx:1.15.0")
    debugImplementation("androidx.compose.ui:ui-tooling")
}
