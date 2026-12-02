pluginManagement {
    plugins {
        id("fabric-loom") version "1.17.20"
        id("net.fabricmc.fabric-loom") version "1.17.20"
    }
    resolutionStrategy.eachPlugin {
        if (requested.id.id == "net.fabricmc.fabric-loom") {
            useModule("net.fabricmc:fabric-loom:${requested.version ?: "1.17.20"}")
        }
    }
    repositories {
        gradlePluginPortal()
        mavenCentral()
        maven("https://maven.fabricmc.net/")
    }
}

dependencyResolutionManagement {
    repositoriesMode.set(RepositoriesMode.PREFER_PROJECT)
    repositories {
        mavenCentral()
        maven("https://repo.papermc.io/repository/maven-public/")
        maven("https://maven.fabricmc.net/")
    }
}

rootProject.name = "BBNickNamesNew"

include("common")
when (val platform = providers.gradleProperty("target_platform").orNull) {
    null -> include("server-plugin", "client-fabric", "server-fabric")
    "paper" -> include("server-plugin")
    "fabric-client" -> include("client-fabric")
    "fabric-server" -> include("server-fabric")
    else -> error("Unknown target_platform '$platform'. Use paper, fabric-client, or fabric-server.")
}
