plugins {
    java
}

val target = extra["minecraftTarget"] as String
val javaVersion = extra["minecraftJavaVersion"] as Int
val defaultTarget = "1.21.11"
val legacyTargets = setOf("1.20.1", "1.20.2", "1.20.3", "1.20.4")
val snapshotTargets = legacyTargets + setOf(
    "1.20.5", "1.20.6", "1.21", "1.21.1", "1.21.3", "1.21.4", "1.21.5",
    "1.21.6", "1.21.7", "1.21.8", "1.21.9", "1.21.10", defaultTarget
)
val releaseArtifacts = mapOf(
    "26.1.1" to "26.1.1.build.29-alpha",
    "26.1.2" to "26.1.2.build.74-stable",
    "26.2" to "26.2.build.135-stable",
    "26.3" to "26.3.build.273-stable"
)
val paperApiVersion = releaseArtifacts[target]
    ?: if (target in snapshotTargets) "$target-R0.1-SNAPSHOT"
    else error("Paper has no configured release API for Minecraft $target.")
val mannequinAvailable = target in releaseArtifacts || target in setOf("1.21.9", "1.21.10", defaultTarget)
val apiVersion = if (target in legacyTargets) "1.20" else target
val commonSourceSets = project(":common").extensions.getByType<SourceSetContainer>()

if (target != defaultTarget) {
    layout.buildDirectory.set(layout.projectDirectory.dir("build/versions/$target"))
}

sourceSets.main {
    java.srcDir(if (mannequinAvailable) "src/mannequin/java" else "src/villagerOnly/java")
}

if (target == "1.20.5") {
    repositories {
        exclusiveContent {
            forRepository {
                maven("https://repo.papermc.io/repository/maven-public/") {
                    name = "paperArchivedApi"
                    metadataSources { artifact() }
                }
            }
            filter { includeVersion("io.papermc.paper", "paper-api", paperApiVersion) }
        }
        mavenCentral()
        maven("https://repo.papermc.io/repository/maven-public/") {
            content { includeGroup("net.md-5") }
        }
    }
}

dependencies {
    implementation(project(":common"))
    if (target == "1.20.5") {
        // The archived Paper POM imports an Adventure snapshot the upstream repository no longer serves.
        compileOnly("io.papermc.paper:paper-api:$paperApiVersion@jar")
        compileOnly("net.kyori:adventure-api:4.17.0")
        compileOnly("net.kyori:adventure-text-serializer-legacy:4.17.0")
        compileOnly("net.md-5:bungeecord-chat:1.20-R0.2-deprecated+build.18")
    } else {
        compileOnly("io.papermc.paper:paper-api:$paperApiVersion")
    }
}

tasks.processResources {
    filteringCharset = "UTF-8"
    inputs.property("version", project.version)
    inputs.property("apiVersion", apiVersion)
    inputs.property("minecraftVersion", target)
    inputs.property("javaVersion", javaVersion)
    filesMatching("plugin.yml") {
        expand("version" to project.version, "apiVersion" to apiVersion)
    }
    filesMatching("META-INF/bbnicknames/paper-target.properties") {
        expand("minecraftVersion" to target, "javaVersion" to javaVersion)
    }
}

tasks.jar {
    archiveBaseName.set(if (target == defaultTarget) "BBNick-server-plugin" else "BBNick-server-plugin-$target")
    dependsOn(project(":common").tasks.named("classes"))
    from(commonSourceSets.named("main").map { it.output })
    duplicatesStrategy = DuplicatesStrategy.EXCLUDE
}
