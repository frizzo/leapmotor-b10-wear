import java.util.Properties

plugins {
    id("com.android.application")
    id("org.jetbrains.kotlin.android")
    id("org.jetbrains.kotlin.plugin.compose")
}

// Firma: se esiste keys/keystore.properties (vedi keystore.properties.example) usa la tua chiave,
// altrimenti la chiave di debug del tuo computer. Telefono e orologio devono essere firmati con
// la STESSA chiave: compilali sulla stessa macchina.
val ksFile = rootProject.file("keys/keystore.properties")
val ks = Properties().apply { if (ksFile.exists()) ksFile.inputStream().use { load(it) } }

android {
    namespace = "it.numa.b10"
    compileSdk = 35
    defaultConfig {
        applicationId = "it.numa.b10"
        minSdk = 29
        targetSdk = 35
        versionCode = 6
        versionName = "1.5"
    }
    if (ksFile.exists()) {
        signingConfigs {
            create("b10") {
                storeFile = rootProject.file(ks["storeFile"] as String)
                storePassword = ks["storePassword"] as String
                keyAlias = ks["keyAlias"] as String
                keyPassword = ks["keyPassword"] as String
            }
        }
    }
    buildTypes {
        if (ksFile.exists()) {
            getByName("debug") { signingConfig = signingConfigs.getByName("b10") }
            getByName("release") {
                isMinifyEnabled = false
                signingConfig = signingConfigs.getByName("b10")
            }
        } else {
            getByName("release") { isMinifyEnabled = false; signingConfig = signingConfigs.getByName("debug") }
        }
    }
    compileOptions {
        sourceCompatibility = JavaVersion.VERSION_17
        targetCompatibility = JavaVersion.VERSION_17
    }
    kotlinOptions { jvmTarget = "17" }
    buildFeatures { compose = true; buildConfig = true }
}

dependencies {
    implementation(platform("androidx.compose:compose-bom:2024.12.01"))
    implementation("androidx.activity:activity-compose:1.9.3")
    implementation("androidx.compose.ui:ui")
    implementation("androidx.compose.material3:material3")
    implementation("com.google.android.gms:play-services-wearable:19.0.0")
}
