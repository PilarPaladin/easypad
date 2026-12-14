import java.util.Properties

plugins {
    id("com.android.application")
    id("org.jetbrains.kotlin.android")
    id("org.jetbrains.kotlin.plugin.compose")
    id("org.jetbrains.kotlin.plugin.serialization")
}

val keystorePropertiesFile = rootProject.file("keystore.properties")
val keystoreProperties = Properties().apply {
    if (keystorePropertiesFile.exists()) {
        keystorePropertiesFile.inputStream().use { load(it) }
    }
}

val envStoreFile = System.getenv("EASYPAD_KEYSTORE_FILE")?.takeIf { it.isNotBlank() }
val envStorePassword = System.getenv("EASYPAD_KEYSTORE_PASSWORD")?.takeIf { it.isNotBlank() }
val envKeyAlias = System.getenv("EASYPAD_KEY_ALIAS")?.takeIf { it.isNotBlank() }
val envKeyPassword = System.getenv("EASYPAD_KEY_PASSWORD")?.takeIf { it.isNotBlank() }
val hasCompleteEnvSigning =
    envStoreFile != null && envStorePassword != null && envKeyAlias != null && envKeyPassword != null

val propStoreFile = keystoreProperties.getProperty("storeFile")?.takeIf { it.isNotBlank() }
val propStorePassword = keystoreProperties.getProperty("storePassword")?.takeIf { it.isNotBlank() }
val propKeyAlias = keystoreProperties.getProperty("keyAlias")?.takeIf { it.isNotBlank() }
val propKeyPassword = keystoreProperties.getProperty("keyPassword")?.takeIf { it.isNotBlank() }
val hasCompleteFileSigning =
    keystorePropertiesFile.exists() &&
        propStoreFile != null && propStorePassword != null && propKeyAlias != null && propKeyPassword != null

val hasReleaseSigning = hasCompleteEnvSigning || hasCompleteFileSigning

android {
    namespace = "io.github.pilarpaladin.easypad"
    compileSdk = 36

    defaultConfig {
        applicationId = "io.github.pilarpaladin.easypad"
        minSdk = 28
        targetSdk = 36
        versionCode = 1
        versionName = "1.0.0"

        testInstrumentationRunner = "androidx.test.runner.AndroidJUnitRunner"
    }

    signingConfigs {
        if (hasCompleteEnvSigning) {
            create("release") {
                storeFile = rootProject.file(envStoreFile!!)
                storePassword = envStorePassword
                keyAlias = envKeyAlias
                keyPassword = envKeyPassword
            }
        } else if (hasCompleteFileSigning) {
            create("release") {
                storeFile = rootProject.file(propStoreFile!!)
                storePassword = propStorePassword
                keyAlias = propKeyAlias
                keyPassword = propKeyPassword
            }
        }
    }

    buildTypes {
        release {
            isMinifyEnabled = true
            isShrinkResources = true
            proguardFiles(
                getDefaultProguardFile("proguard-android-optimize.txt"),
                "proguard-rules.pro"
            )
            if (hasReleaseSigning) {
                signingConfig = signingConfigs.getByName("release")
            }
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
        buildConfig = true
    }

    testOptions {
        unitTests.isReturnDefaultValues = true
    }
}

dependencies {
    val composeBom = platform("androidx.compose:compose-bom:2025.10.00")
    implementation(composeBom)
    androidTestImplementation(composeBom)

    implementation("androidx.core:core-ktx:1.15.0")
    implementation("androidx.activity:activity-compose:1.10.0")
    implementation("androidx.compose.ui:ui")
    implementation("androidx.compose.ui:ui-graphics")
    implementation("androidx.compose.material3:material3")
    implementation("androidx.compose.foundation:foundation")
    implementation("androidx.datastore:datastore-preferences:1.1.1")
    implementation("org.jetbrains.kotlinx:kotlinx-serialization-json:1.7.3")

    testImplementation("junit:junit:4.13.2")
    testImplementation("org.jetbrains.kotlinx:kotlinx-coroutines-test:1.9.0")
}
