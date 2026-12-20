// Room 3 con una tabla por cada tabla de Dexie, los DAO y la importación y exportación del respaldo.
plugins {
    id("org.jetbrains.kotlin.multiplatform")
    id("com.android.kotlin.multiplatform.library")
    id("com.google.devtools.ksp")
    id("androidx.room3")
}

kotlin {
    jvmToolchain(21)
    android {
        namespace = "entreno.datos"
        compileSdk { version = release(37) { minorApiLevel = 2 } }
        minSdk = 36
        buildToolsVersion = "37.0.0"
    }
    jvm()
    sourceSets {
        commonMain.dependencies {
            api(project(":nucleo"))
            api("androidx.room3:room3-runtime:3.0.3")
            implementation("androidx.sqlite:sqlite-bundled:2.7.1")
            api("org.jetbrains.kotlinx:kotlinx-coroutines-core:1.11.0")
        }
        // El SDK de Garmin es Java: lo comparten la JVM (tests) y Android, no el código común.
        val jvmYAndroid by creating {
            dependsOn(commonMain.get())
            dependencies { implementation("com.garmin:fit:21.223.0") }
        }
        jvmMain { dependsOn(jvmYAndroid) }
        androidMain { dependsOn(jvmYAndroid) }
        jvmTest.dependencies {
            implementation(kotlin("test"))
            implementation("org.jetbrains.kotlinx:kotlinx-coroutines-test:1.11.0")
        }
        // El respaldo de prueba lo escribe la PWA junto a los vectores del núcleo.
        jvmTest { resources.srcDir("../nucleo/src/jvmTest/resources") }
    }
}

dependencies {
    add("kspAndroid", "androidx.room3:room3-compiler:3.0.3")
    add("kspJvm", "androidx.room3:room3-compiler:3.0.3")
}

// Que cambiar el respaldo real vuelva a correr los tests (ver DatosTest).
tasks.withType<Test>().configureEach {
    inputs.property("respaldoReal", providers.environmentVariable("ENTRENO_RESPALDO").orElse(""))
    inputs.property("fitReal", providers.environmentVariable("ENTRENO_FIT").orElse(""))
    testLogging { showStandardStreams = true }
}

// Cada versión del esquema queda en el repo: los cambios llevan migración y test (PLAN-nativo.md, "Datos").
room3 { schemaDirectory("$projectDir/schemas") }
