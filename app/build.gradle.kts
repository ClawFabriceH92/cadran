import java.io.File
import java.util.Base64
import java.util.Properties

plugins {
    id("com.android.application")
    id("org.jetbrains.kotlin.android")
}

/**
 * La clé de signature doit être la MÊME à chaque build, sinon l'installation
 * par-dessus l'app existante échoue et l'auto-update est mort. Les mots de
 * passe viennent de l'environnement en CI, et des fichiers secrets locaux
 * pendant le développement.
 */
fun secretFromFiles(key: String): String? {
    val candidates = listOf(
        File("/root/.secrets/keystores-android/cadran-keystore.env"),
        File("/root/.secrets/keystores-android/passwords.env"),
    )
    for (file in candidates) {
        if (!file.exists()) continue
        val props = Properties()
        file.inputStream().use { props.load(it) }
        val value = props.getProperty(key) ?: props.getProperty(key.replaceFirst("CADRAN_", ""))
        if (!value.isNullOrBlank()) return value
    }
    return null
}

val storePassword: String? = System.getenv("CADRAN_KEYSTORE_PASSWORD")
    ?: secretFromFiles("CADRAN_KEYSTORE_PASSWORD")
val keyAliasValue: String = System.getenv("CADRAN_KEY_ALIAS") ?: "cadran"
val keyPasswordValue: String? = System.getenv("CADRAN_KEY_PASSWORD") ?: storePassword

// En CI le keystore arrive en base64 par un secret ; en local il est sur disque.
val keystoreFile: File? = run {
    val local = File("/root/.secrets/keystores-android/cadran-release.keystore")
    val b64 = System.getenv("CADRAN_KEYSTORE_B64")
    when {
        !b64.isNullOrBlank() -> {
            val target = File(System.getenv("RUNNER_TEMP") ?: System.getProperty("java.io.tmpdir"), "cadran-release.keystore")
            target.writeBytes(Base64.getDecoder().decode(b64))
            target
        }
        local.exists() -> local
        else -> null
    }
}

android {
    namespace = "com.trucdecomptable.cadran"
    compileSdk = 35

    defaultConfig {
        applicationId = "com.trucdecomptable.cadran"
        minSdk = 26
        targetSdk = 35
        versionCode = 1
        versionName = "1.0.0"
        resourceConfigurations += listOf("fr")
    }

    signingConfigs {
        if (keystoreFile != null && storePassword != null) {
            create("release") {
                storeFile = keystoreFile
                storePassword = this@Build_gradle.storePassword
                keyAlias = keyAliasValue
                keyPassword = keyPasswordValue
            }
        }
    }

    buildTypes {
        release {
            isMinifyEnabled = false
            signingConfig = signingConfigs.findByName("release")
            proguardFiles(getDefaultProguardFile("proguard-android-optimize.txt"), "proguard-rules.pro")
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
        buildConfig = true
    }

    packaging {
        resources.excludes += setOf("/META-INF/{AL2.0,LGPL2.1}")
    }
}

dependencies {
    implementation("androidx.core:core-ktx:1.13.1")
    implementation("androidx.activity:activity-ktx:1.9.3")
    implementation("androidx.lifecycle:lifecycle-runtime-ktx:2.8.7")
    implementation("org.jetbrains.kotlinx:kotlinx-coroutines-android:1.9.0")
    implementation("com.squareup.okhttp3:okhttp:4.12.0")

    testImplementation("junit:junit:4.13.2")
    testImplementation("org.json:json:20231013")
}
