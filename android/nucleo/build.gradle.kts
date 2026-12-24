// La lógica pura: tipos del modelo, prescripción, RPE, cargas, cálculos y sugerencia. Corre en la JVM
// de la PC para los tests (`./gradlew :nucleo:jvmTest`), sin teléfono.
plugins {
    id("org.jetbrains.kotlin.multiplatform")
    id("com.android.kotlin.multiplatform.library")
    id("org.jetbrains.kotlin.plugin.serialization")
}

kotlin {
    jvmToolchain(21)
    android {
        namespace = "entreno.nucleo"
        compileSdk { version = release(37) { minorApiLevel = 2 } }
        minSdk = 31
        buildToolsVersion = "37.0.0"
    }
    jvm()
    sourceSets {
        commonMain.dependencies {
            api("org.jetbrains.kotlinx:kotlinx-serialization-json:1.13.0")
            api("org.jetbrains.kotlinx:kotlinx-datetime:0.8.0")
        }
        jvmTest.dependencies {
            implementation(kotlin("test"))
        }
    }
}

// EscalaTest lee los fuentes de :pantallas: son entradas del test, si no Gradle lo da por al día.
tasks.named<Test>("jvmTest") { inputs.dir("../pantallas/src").withPropertyName("fuentesPantallas") }
// GuionesRotacionTest lee su fuente: cambiar una constante por su número da el mismo bytecode.
tasks.named<Test>("jvmTest") { inputs.file("src/commonMain/kotlin/entreno/nucleo/GuionesRotacion.kt").withPropertyName("fuenteGuiones") }
