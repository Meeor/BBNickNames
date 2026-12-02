import net.fabricmc.loom.api.LoomGradleExtensionAPI
import net.fabricmc.loom.api.fabricapi.FabricApiExtension

plugins {
    id("fabric-loom") apply false
    id("net.fabricmc.fabric-loom") apply false
}

val minecraftVersion = extra["minecraftTarget"] as String
val javaVersion = extra["minecraftJavaVersion"] as Int
val fabricLoaderVersion = extra["minecraftFabricLoaderVersion"] as String
val fabricApiVersion = extra["minecraftFabricApiVersion"] as String
val unobfuscated = minecraftVersion.startsWith("26.")
val versions = minecraftVersion.split('.').map(String::toInt)
val is120 = !unobfuscated && versions[1] == 20
val patch = versions.getOrElse(2) { 0 }
val legacyNetworking = is120 && patch <= 4
val classicPlatform = !unobfuscated && (is120 || patch < 9)
val modernIdentifiers = unobfuscated || !is120 && patch >= 11
val modernPlayerLevel = unobfuscated || !is120 && patch >= 6

pluginManager.apply(if (unobfuscated) "net.fabricmc.fabric-loom" else "fabric-loom")

extensions.configure<LoomGradleExtensionAPI> {
    serverOnlyMinecraftJar()
}
val loomExtension = extensions.getByType<LoomGradleExtensionAPI>()
val fabricApi = extensions.getByType<FabricApiExtension>()
val javaSources = extensions.getByType<SourceSetContainer>()
javaSources.named("main") {
    java.srcDir(if (classicPlatform) "src/legacy/java" else "src/modern/java")
    java.srcDir(if (modernIdentifiers) "src/identifier/java" else "src/resource-location/java")
    java.srcDir(if (modernIdentifiers) "src/permission-set/java" else "src/permission-level/java")
    java.srcDir(if (modernPlayerLevel) "src/current-player-level/java" else "src/legacy-player-level/java")
    if (classicPlatform) {
        java.srcDir(if (is120 || patch <= 1) "src/basic-villager-factory/java" else "src/spawn-reason-villager-factory/java")
    }
    java.srcDir(if (legacyNetworking) "src/byte-buffer-network/java" else "src/payload-network/java")
    if (!legacyNetworking) {
        java.srcDir(if (unobfuscated) "src/named-payload-registry/java" else "src/remapped-payload-registry/java")
    }
    java.srcDir(when {
        minecraftVersion == "26.3" -> "src/current-entity-state/java"
        unobfuscated -> "src/named-entity-state/java"
        else -> "src/legacy-entity-state/java"
    })
}

if (minecraftVersion != "1.21.11") {
    layout.buildDirectory.set(layout.projectDirectory.dir("build/targets/$minecraftVersion"))
}

dependencies {
    add("minecraft", "com.mojang:minecraft:$minecraftVersion")
    if (!unobfuscated) {
        add("mappings", loomExtension.officialMojangMappings())
    }
    val fabricConfiguration = if (unobfuscated) "implementation" else "modImplementation"
    add(fabricConfiguration, "net.fabricmc:fabric-loader:$fabricLoaderVersion")
    for (module in listOf(
        "fabric-command-api-v2",
        "fabric-entity-events-v1",
        "fabric-events-interaction-v0",
        "fabric-lifecycle-events-v1",
        "fabric-networking-api-v1"
    )) {
        add(fabricConfiguration, fabricApi.module(module, fabricApiVersion))
    }
    add("implementation", project(":common"))
    add("include", project(":common"))
    add("implementation", "org.yaml:snakeyaml:2.2")
    add("include", "org.yaml:snakeyaml:2.2")
    add("testImplementation", "org.junit.jupiter:junit-jupiter:5.14.1")
    add("testRuntimeOnly", "org.junit.platform:junit-platform-launcher")
}

tasks.named<ProcessResources>("processResources") {
    filteringCharset = "UTF-8"
    inputs.property("version", project.version)
    inputs.property("minecraft_version", minecraftVersion)
    inputs.property("fabric_loader_version", fabricLoaderVersion)
    inputs.property("fabric_api_version", fabricApiVersion)
    inputs.property("java_version", javaVersion)
    filesMatching(listOf("fabric.mod.json", "bbnicknames-server.mixins.json")) {
        expand(
            "version" to project.version,
            "minecraft_version" to minecraftVersion,
            "fabric_loader_version" to fabricLoaderVersion,
            "fabric_api_version" to fabricApiVersion,
            "java_version" to javaVersion
        )
    }
}

tasks.withType<AbstractArchiveTask>().configureEach {
    archiveBaseName.set("BBNick-server-fabric")
    if (minecraftVersion != "1.21.11") {
        archiveVersion.set("${project.version}+mc$minecraftVersion")
    }
}

tasks.named<Test>("test") {
    useJUnitPlatform()
}
