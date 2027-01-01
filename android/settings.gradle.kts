pluginManagement {
    repositories { google(); mavenCentral(); gradlePluginPortal() }
}
dependencyResolutionManagement {
    repositories { google(); mavenCentral() }
}
rootProject.name = "entreno"
include(":nucleo", ":datos", ":pantallas", ":app", ":mcp")
