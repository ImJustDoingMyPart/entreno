// La interfaz en Compose Multiplatform: por ahora compila solo para Android (PLAN-nativo.md, "Arquitectura").
// Lo propio de Android (alarma, notificaciones, archivos) va en `:app`, que es la aplicación.
plugins {
    id("org.jetbrains.kotlin.multiplatform")
    id("com.android.kotlin.multiplatform.library")
    id("org.jetbrains.kotlin.plugin.compose")
    id("org.jetbrains.compose")
}

kotlin {
    jvmToolchain(21)
    // Solo para dibujar el muestrario en la PC (`:pantallas:jvmTest`): la app sigue siendo de Android.
    jvm()
    android {
        namespace = "entreno.ui"
        compileSdk { version = release(37) { minorApiLevel = 2 } }
        minSdk = 36
        buildToolsVersion = "37.0.0"
    }
    sourceSets {
        commonMain.dependencies {
            api(project(":datos"))
            implementation("org.jetbrains.compose.runtime:runtime:1.13.0")
            implementation("org.jetbrains.compose.foundation:foundation:1.13.0")
            implementation("org.jetbrains.compose.ui:ui:1.13.0")
            implementation("org.jetbrains.compose.animation:animation:1.13.0")
            // La navegación entre pantallas, con el gesto de atrás del sistema (PLAN-nativo.md, "Etapa 5").
            implementation("org.jetbrains.androidx.navigation3:navigation3-ui:1.2.0")
        }
        jvmTest.dependencies {
            implementation(kotlin("test"))
            implementation(compose.desktop.currentOs)
        }
    }
}
