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
        // Android 12. Lo que es de versiones más nuevas (Live Updates, permisos) se decide en `Versiones.kt` y `Principal.kt`.
        minSdk = 31
        targetSdk = 37
        versionCode = 14
        versionName = "0.14"
        // El SQLite que trae la app, solo para ese teléfono. `-Pabi=x86_64` es para probar en el emulador.
        ndk { abiFilters += providers.gradleProperty("abi").getOrElse("arm64-v8a") }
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
        release {
            isMinifyEnabled = true
            isShrinkResources = true
            proguardFiles(getDefaultProguardFile("proguard-android-optimize.txt"), "r8.pro")
            signingConfigs.findByName("release")?.let { signingConfig = it }
        }
    }
}

kotlin { jvmToolchain(21) }

dependencies {
    implementation(project(":pantallas"))
    implementation("org.jetbrains.compose.runtime:runtime:1.13.0")
    implementation("org.jetbrains.compose.ui:ui:1.13.0")
    implementation("androidx.activity:activity-compose:1.13.0")
    // El mapa del recorrido. La variante OpenGL y no la que elige el motor: las fallas por chip de los últimos
    // lanzamientos son casi todas de Vulkan, y acá solo se dibuja una línea sobre un mapa plano.
    implementation("org.maplibre.gl:android-sdk-opengl:13.9.0")
}
