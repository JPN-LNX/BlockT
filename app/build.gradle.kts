plugins {
    id("com.android.application")
    id("org.jetbrains.kotlin.android")
    id("org.jetbrains.kotlin.plugin.compose")
    id("org.jetbrains.kotlin.plugin.serialization")
    id("com.google.devtools.ksp")
}

// Builds GitHub Actions personnels : versionCode = numéro de build s'il est plus grand,
// pour que chaque APK s'installe par-dessus le précédent.
// + 1000 : les builds de ce dépôt passent au-dessus des builds de l'ancien dépôt privé CT (environ 210),
// pour qu'un APK de BlockT s'installe par-dessus une version construite dans CT.
val ciBuildNumber = System.getenv("GITHUB_RUN_NUMBER")?.toIntOrNull()?.plus(1000)

// Clé de signature hors du dépôt : fournie par les secrets GitHub (voir README).
// Sans clé, l'APK release n'est pas signé (cas de F-Droid, qui signe avec sa propre clé).
val keystorePath = System.getenv("CT_KEYSTORE_FILE")
val keystoreFile = keystorePath?.let { rootProject.file(it) }?.takeIf { it.exists() }

android {
    namespace = "com.jpnlnx.ct"
    compileSdk = 35

    defaultConfig {
        applicationId = "com.jpnlnx.ct"
        // Android 8.0 : java.time, canaux de notification et service au premier plan y sont natifs.
        minSdk = 26
        targetSdk = 35
        // Version publiée. F-Droid lit ces deux lignes telles quelles (nombre et texte écrits en dur, premières
        // occurrences du fichier) pour détecter les nouvelles versions : ne pas les remplacer par une expression.
        // À chaque nouvelle version publiée : augmenter les deux, ajouter
        // fastlane/metadata/android/*/changelogs/<code>.txt et poser le tag git v<versionName>.
        versionCode = 62
        versionName = "1.3.0"
        if (ciBuildNumber != null) {
            val publishedName = versionName
            versionCode = maxOf(versionCode ?: 0, ciBuildNumber)
            versionName = "$publishedName-build.$ciBuildNumber"
        }
        testInstrumentationRunner = "androidx.test.runner.AndroidJUnitRunner"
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

    // Pas de bloc « dependency metadata » chiffré pour Google dans l'APK : F-Droid le refuse (blob illisible).
    dependenciesInfo {
        includeInApk = false
        includeInBundle = false
    }

    // Contrôle en CI qu'aucun appel ne demande une version d'Android plus récente que minSdk sans vérification.
    lint {
        checkOnly += setOf("NewApi", "InlinedApi")
        abortOnError = true
        warningsAsErrors = false
        checkReleaseBuilds = false
    }
    testOptions {
        // Assets (bibliothèque d'exercices) et ressources lisibles par les tests Robolectric.
        unitTests.isIncludeAndroidResources = true
        // Sauvegardes abîmées (MistreatedBackupTest) : des milliers de restaurations d'une sauvegarde complète.
        // Robolectric télécharge ses jars Android depuis le miroir Google de Maven Central : repo1.maven.org répond
        // souvent 429 (limite de débit) aux machines de GitHub Actions.
        unitTests.all {
            it.maxHeapSize = "2g"
            it.systemProperty("robolectric.dependency.repo.url", "https://maven-central.storage-download.googleapis.com/maven2")
        }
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

    // Visite de l'appli dans un émulateur (workflow « Contrôle de l'affichage ») : captures et arbre d'accessibilité.
    androidTestImplementation("androidx.test:runner:1.6.2")
    androidTestImplementation("androidx.test.ext:junit:1.2.1")
    androidTestImplementation("androidx.test.uiautomator:uiautomator:2.3.0")

    testImplementation("junit:junit:4.13.2")
    // Démarrage sur une base existante (Room, vrai SQLite d'Android) testé sur la JVM.
    testImplementation("org.robolectric:robolectric:4.14.1")
    testImplementation("androidx.test:core-ktx:1.6.1")
    // Séances complètes déroulées par le chrono en temps virtuel.
    testImplementation("org.jetbrains.kotlinx:kotlinx-coroutines-test:1.9.0")
}

// Message complet d'un test en échec dans le journal de la CI (liste des plantages des sauvegardes abîmées).
tasks.withType<Test>().configureEach {
    testLogging { exceptionFormat = org.gradle.api.tasks.testing.logging.TestExceptionFormat.FULL }
}
