// Servidor MCP de solo lectura sobre el respaldo de la app: le da a una IA el registro ya calculado con
// :nucleo. Habla por stdin y stdout. `./gradlew :mcp:installDist`; se instala con `mcp/instalar.sh`.
plugins {
    id("org.jetbrains.kotlin.jvm")
    application
}

kotlin { jvmToolchain(21) }

dependencies {
    implementation(project(":nucleo"))
    testImplementation(kotlin("test"))
}

application {
    mainClass = "entreno.mcp.ServidorKt"
    applicationName = "entreno-mcp"
}
