// La aplicación de Android: la actividad, la alarma del descanso, las notificaciones y los archivos.
import java.util.Properties

plugins {
    id("com.android.application")
    id("org.jetbrains.kotlin.plugin.compose")
}

// La clave de firma vive fuera del repo; `android/keystore.properties` (ignorado por git) dice dónde.
val firma = Properties().apply {
    val f = rootProject.file("keystore.properties")
    if (f.exists()) f.inputStream().use { load(it) }
}

android {
    namespace = "entreno.app"
    compileSdk { version = release(37) { minorApiLevel = 2 } }
    buildToolsVersion = "37.0.0"
    defaultConfig {
        applicationId = "ar.entreno"
        // Android 16, desde donde existen las Live Updates: la app es para un solo teléfono.
        minSdk = 36
        targetSdk = 37
        versionCode = 1
        versionName = "0.1"
    }
    buildFeatures { compose = true }
    signingConfigs {
        if (firma.containsKey("archivo")) create("release") {
            storeFile = file(firma.getProperty("archivo"))
            storePassword = firma.getProperty("clave")
            keyAlias = firma.getProperty("alias")
            keyPassword = firma.getProperty("clave")
        }
    }
    buildTypes {
        debug { applicationIdSuffix = ".prueba" }
        release { signingConfigs.findByName("release")?.let { signingConfig = it } }
    }
}

kotlin { jvmToolchain(21) }

dependencies {
    implementation(project(":pantallas"))
    implementation("org.jetbrains.compose.runtime:runtime:1.13.0")
    implementation("org.jetbrains.compose.ui:ui:1.13.0")
    implementation("androidx.activity:activity-compose:1.13.0")
}
