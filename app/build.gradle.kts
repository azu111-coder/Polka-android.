plugins {
    id("com.android.application")
    id("org.jetbrains.kotlin.android")
    id("org.jetbrains.kotlin.plugin.compose")
    id("com.google.devtools.ksp")
}

val ciVersionCode = System.getenv("VERSION_CODE")?.toIntOrNull() ?: 1

val polkaStoreFile = System.getenv("POLKA_KEYSTORE_FILE")
val polkaStorePassword = System.getenv("POLKA_KEYSTORE_PASSWORD")
val polkaKeyAlias = System.getenv("POLKA_KEY_ALIAS")
val polkaKeyPassword = System.getenv("POLKA_KEY_PASSWORD")
val hasPolkaSigning = !polkaStoreFile.isNullOrBlank() &&
    !polkaStorePassword.isNullOrBlank() &&
    !polkaKeyAlias.isNullOrBlank() &&
    !polkaKeyPassword.isNullOrBlank()

android {
    namespace = "com.polka.app"
    compileSdk = 35

    defaultConfig {
        applicationId = "com.polka.app"
        minSdk = 23
        targetSdk = 35
        versionCode = ciVersionCode
        versionName = "0.1.$ciVersionCode"
    }

    signingConfigs {
        if (hasPolkaSigning) {
            create("polkaRelease") {
                storeFile = file(polkaStoreFile!!)
                storePassword = polkaStorePassword
                keyAlias = polkaKeyAlias
                keyPassword = polkaKeyPassword
            }
        }
    }

    buildTypes {
        getByName("debug") {
            if (hasPolkaSigning) {
                signingConfig = signingConfigs.getByName("polkaRelease")
            }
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
}

dependencies {
    implementation(platform("androidx.compose:compose-bom:2024.12.01"))
    implementation("androidx.activity:activity-compose:1.9.3")
    implementation("androidx.compose.ui:ui")
    implementation("androidx.compose.ui:ui-tooling-preview")
    implementation("androidx.compose.material3:material3")
    implementation("androidx.compose.material:material-icons-extended")
    implementation("io.coil-kt:coil-compose:2.7.0")
    implementation("androidx.lifecycle:lifecycle-runtime-ktx:2.8.7")

    implementation("androidx.room:room-runtime:2.6.1")
    implementation("androidx.room:room-ktx:2.6.1")
    ksp("androidx.room:room-compiler:2.6.1")

    testImplementation("junit:junit:4.13.2")

    debugImplementation("androidx.compose.ui:ui-tooling")
}
