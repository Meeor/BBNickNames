import java.util.Properties

group = "kr.meeor.nickname"
version = "1.0.0"

val release = providers.gradleProperty("target_minecraft").orElse(providers.gradleProperty("minecraft_version")).get()
val fabricApis = Properties().apply {
    file("gradle/minecraft-fabric-api.properties").inputStream().use(::load)
}
val pinnedFabricApi = checkNotNull(fabricApis.getProperty(release)) {
    "Unknown target_minecraft '$release'. Choose an exact release from gradle/minecraft-fabric-api.properties."
}
val fabricApi = if (release == "1.21.11") providers.gradleProperty("fabric_api_version").orElse(pinnedFabricApi).get() else pinnedFabricApi
val minecraftJava = when (release) {
    "1.20.1", "1.20.2", "1.20.3", "1.20.4" -> 17
    else -> if (release.startsWith("26.")) 25 else 21
}
val fabricLoader = if (release == "1.21.11") providers.gradleProperty("fabric_loader_version").get() else "0.20.1"
val targetProperties = mapOf(
    "minecraftTarget" to release,
    "minecraftJavaVersion" to minecraftJava,
    "minecraftFabricApiVersion" to fabricApi,
    "minecraftFabricLoaderVersion" to fabricLoader
)
targetProperties.forEach { (key, value) -> extra[key] = value }

subprojects {
    group = rootProject.group
    version = rootProject.version
    targetProperties.forEach { (key, value) -> extra[key] = value }

    plugins.withType<JavaPlugin> {
        extensions.configure<JavaPluginExtension> {
            toolchain {
                languageVersion.set(JavaLanguageVersion.of(if (project.name == "common") 21 else minecraftJava))
            }
        }

        tasks.withType<JavaCompile>().configureEach {
            options.encoding = "UTF-8"
            options.compilerArgs.add("-Xlint:deprecation")
        }
    }
}
