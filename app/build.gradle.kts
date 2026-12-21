plugins {
    id("com.android.application")
    id("org.jetbrains.kotlin.android")
    id("org.jetbrains.kotlin.plugin.compose")
    id("org.jetbrains.kotlin.plugin.serialization")
    id("com.google.devtools.ksp")
}

// Version publiée (F-Droid lit ces deux valeurs et le tag git v<versionName>).
// À chaque nouvelle version publiée : augmenter les deux, ajouter fastlane/metadata/android/*/changelogs/<code>.txt
// et poser le tag git correspondant.
val releaseVersionCode = 61
val releaseVersionName = "1.2.0"

// Builds GitHub Actions personnels : versionCode = numéro de build s'il est plus grand,
// pour que chaque APK s'installe par-dessus le précédent.
val ciBuildNumber = System.getenv("GITHUB_RUN_NUMBER")?.toIntOrNull()

// Clé de signature hors du dépôt : fournie par les secrets GitHub (voir README).
// Sans clé, l'APK release n'est pas signé (cas de F-Droid, qui signe avec sa propre clé).
val keystorePath = System.getenv("CT_KEYSTORE_FILE")
val keystoreFile = keystorePath?.let { rootProject.file(it) }?.takeIf { it.exists() }

android {
    namespace = "com.jpnlnx.ct"
    compileSdk = 35

    defaultConfig {
        applicationId = "com.jpnlnx.ct"
        minSdk = 33
        targetSdk = 35
        versionCode = maxOf(releaseVersionCode, ciBuildNumber ?: 0)
        versionName = if (ciBuildNumber != null) "$releaseVersionName-build.$ciBuildNumber" else releaseVersionName
    }

    signingConfigs {
        if (keystoreFile != null) {
            create("ct") {
                storeFile = keystoreFile
                storePassword = System.getenv("CT_KEYSTORE_PASSWORD")
                keyAlias = System.getenv("CT_KEY_ALIAS") ?: "ct"
                keyPassword = System.getenv("CT_KEY_PASSWORD") ?: System.getenv("CT_KEYSTORE_PASSWORD")
            }
        }
    }

    buildTypes {
        debug {
            if (keystoreFile != null) signingConfig = signingConfigs.getByName("ct")
        }
        release {
            // R8 retire le code inutilisé des bibliothèques : APK bien plus léger.
            isMinifyEnabled = true
            isShrinkResources = true
            proguardFiles(getDefaultProguardFile("proguard-android-optimize.txt"), "proguard-rules.pro")
            if (keystoreFile != null) signingConfig = signingConfigs.getByName("ct")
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
}

ksp {
    arg("room.schemaLocation", "$projectDir/schemas")
}

dependencies {
    implementation(project(":core"))

    implementation("androidx.core:core-ktx:1.15.0")
    implementation("androidx.activity:activity-compose:1.9.3")
    implementation("androidx.lifecycle:lifecycle-viewmodel-compose:2.8.7")
    implementation("androidx.lifecycle:lifecycle-runtime-compose:2.8.7")
    implementation("androidx.navigation:navigation-compose:2.8.5")

    implementation(platform("androidx.compose:compose-bom:2024.12.01"))
    implementation("androidx.compose.ui:ui")
    implementation("androidx.compose.foundation:foundation")
    implementation("androidx.compose.material3:material3")
    implementation("androidx.compose.material:material-icons-core")

    implementation("androidx.room:room-runtime:2.6.1")
    implementation("androidx.room:room-ktx:2.6.1")
    ksp("androidx.room:room-compiler:2.6.1")

    implementation("org.jetbrains.kotlinx:kotlinx-serialization-json:1.7.3")
    implementation("org.jetbrains.kotlinx:kotlinx-coroutines-android:1.9.0")

    testImplementation("junit:junit:4.13.2")
}
