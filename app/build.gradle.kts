import java.util.Properties

plugins {
    // AGP 9 compile le Kotlin nativement (« built-in Kotlin ») : pas besoin du plugin kotlin-android.
    alias(libs.plugins.android.application)
}

// ---------------------------------------------------------------------------
// Signature de la version Play Store.
// Les secrets sont lus depuis <racine>/keystore.properties (ignoré par git),
// ou depuis des variables d'environnement (pratique en CI).
// Voir docs/PUBLICATION_PLAY_STORE.md, étape « Clé d'importation ».
// ---------------------------------------------------------------------------
val keystoreProps = Properties().apply {
    val f = rootProject.file("keystore.properties")
    if (f.exists()) f.inputStream().use { load(it) }
}

fun signingValue(key: String, env: String): String? =
    keystoreProps.getProperty(key) ?: System.getenv(env)

val releaseStoreFile = signingValue("storeFile", "EMOJET_STORE_FILE")

android {
    namespace = "app.emojet.keyboard"
    compileSdk = 37

    defaultConfig {
        // Identifiant unique sur le Play Store : NE PLUS LE CHANGER après la première publication.
        applicationId = "app.emojet.keyboard"
        minSdk = 24          // Android 7.0 : ~99 % des appareils actifs
        targetSdk = 36       // Android 16 : exigé par Google Play pour les nouvelles apps depuis août 2026
        versionCode = 12      // À incrémenter à CHAQUE envoi sur le Play Store
        versionName = "3.3.0"

        testInstrumentationRunner = "androidx.test.runner.AndroidJUnitRunner"
    }

    signingConfigs {
        if (releaseStoreFile != null) {
            create("release") {
                storeFile = rootProject.file(releaseStoreFile)
                storePassword = signingValue("storePassword", "EMOJET_STORE_PASSWORD")
                keyAlias = signingValue("keyAlias", "EMOJET_KEY_ALIAS")
                keyPassword = signingValue("keyPassword", "EMOJET_KEY_PASSWORD")
            }
        }
    }

    buildTypes {
        release {
            isMinifyEnabled = true        // R8 : réduit et optimise le code
            isShrinkResources = true      // supprime les ressources inutilisées
            proguardFiles(
                getDefaultProguardFile("proguard-android-optimize.txt"),
                "proguard-rules.pro",
            )
            if (releaseStoreFile != null) {
                signingConfig = signingConfigs.getByName("release")
            }
        }
        debug {
            applicationIdSuffix = ".debug"   // permet d'installer debug et release côte à côte
            versionNameSuffix = "-debug"
        }
    }

    compileOptions {
        sourceCompatibility = JavaVersion.VERSION_17
        targetCompatibility = JavaVersion.VERSION_17
    }

    // Android 13+ : la langue d'Emojet se choisit dans les réglages du téléphone (Langues par application).
    androidResources {
        generateLocaleConfig = true
    }

    // Toutes les langues dans chaque installation : sans cela, le Play Store n'envoie que celle du téléphone.
    bundle {
        language {
            enableSplit = false
        }
    }

    buildFeatures {
        buildConfig = true
    }

    testOptions {
        unitTests {
            isIncludeAndroidResources = true   // nécessaire pour Robolectric
            all { it.maxParallelForks = (Runtime.getRuntime().availableProcessors() / 2).coerceAtLeast(1) }
        }
    }

    lint {
        abortOnError = true
        checkReleaseBuilds = true
        warningsAsErrors = false
    }

    bundle {
        language {
            // Toutes les langues restent dans l'APK installé : le clavier peut
            // afficher ses réglages dans n'importe quelle langue système.
            enableSplit = false
        }
    }
}

dependencies {
    implementation(libs.androidx.core.ktx)
    implementation(libs.androidx.appcompat)
    implementation(libs.material)
    implementation(libs.androidx.preference.ktx)
    implementation(libs.androidx.recyclerview)
    implementation(libs.androidx.customview)

    testImplementation(libs.junit)
    testImplementation(libs.robolectric)
    testImplementation(libs.androidx.test.core)
    testImplementation(libs.androidx.test.ext.junit)
}
