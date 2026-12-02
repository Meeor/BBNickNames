import net.fabricmc.loom.api.LoomGradleExtensionAPI
import net.fabricmc.loom.api.fabricapi.FabricApiExtension
import org.apache.tools.ant.filters.ReplaceTokens
import org.gradle.api.tasks.bundling.AbstractArchiveTask

plugins {
    java
    id("fabric-loom") apply false
    id("net.fabricmc.fabric-loom") apply false
}

val minecraftVersion = extra["minecraftTarget"] as String
val javaVersion = extra["minecraftJavaVersion"] as Int
val fabricLoaderVersion = extra["minecraftFabricLoaderVersion"] as String
val fabricApiVersion = extra["minecraftFabricApiVersion"] as String
val isDefaultTarget = minecraftVersion == "1.21.11"
val unobfuscated = minecraftVersion.startsWith("26.")
val releaseParts = minecraftVersion.split('.').map(String::toInt)
val legacyRelease = releaseParts[1] * 100 + releaseParts.getOrElse(2) { 0 }
val identifierClass = if (unobfuscated || legacyRelease >= 2111) "Identifier" else "ResourceLocation"
val typedPayload = unobfuscated || legacyRelease >= 2005
val stateRenderer = unobfuscated || legacyRelease >= 2102
val avatarRenderer = unobfuscated || legacyRelease >= 2109
val modernClick = unobfuscated || legacyRelease >= 2109
val guiPipeline = unobfuscated || legacyRelease >= 2106
val guiRenderType = !unobfuscated && legacyRelease in 2102..2105
val nameTagDelta = !stateRenderer && legacyRelease >= 2005
val modernDistanceParameter = !unobfuscated || releaseParts[1] == 1
val guiOwnsScreen = unobfuscated && releaseParts[1] >= 2

if (!isDefaultTarget) {
    layout.buildDirectory.set(layout.projectDirectory.dir("build/targets/$minecraftVersion"))
}

apply(plugin = if (unobfuscated) "net.fabricmc.fabric-loom" else "fabric-loom")
val loomExtension = extensions.getByType<LoomGradleExtensionAPI>()
val fabricApi = extensions.getByType<FabricApiExtension>()

dependencies {
    add("minecraft", "com.mojang:minecraft:$minecraftVersion")
    if (!unobfuscated) {
        add("mappings", loomExtension.officialMojangMappings())
    }
    val modDependency = if (unobfuscated) "implementation" else "modImplementation"
    add(modDependency, "net.fabricmc:fabric-loader:$fabricLoaderVersion")
    add(modDependency, fabricApi.module("fabric-networking-api-v1", fabricApiVersion))
    implementation(project(":common"))
    add("include", project(":common"))
}

val textureLayer = when {
    guiPipeline -> "RenderPipelines.GUI_TEXTURED, "
    guiRenderType -> "RenderType::guiTextured, "
    else -> ""
}
val textureBlit = if (guiPipeline || guiRenderType) {
    "${textureLayer}BACKGROUND_TEXTURE, panel.x(), panel.y(), BACKGROUND_CONTENT_X, BACKGROUND_CONTENT_Y, " +
            "panel.width(), panel.height(), BACKGROUND_CONTENT_WIDTH, BACKGROUND_CONTENT_HEIGHT, BACKGROUND_WIDTH, BACKGROUND_HEIGHT"
} else {
    "BACKGROUND_TEXTURE, panel.x(), panel.y(), panel.width(), panel.height(), BACKGROUND_CONTENT_X, BACKGROUND_CONTENT_Y, " +
            "BACKGROUND_CONTENT_WIDTH, BACKGROUND_CONTENT_HEIGHT, BACKGROUND_WIDTH, BACKGROUND_HEIGHT"
}

val aliases = mapOf(
    "identifierClass" to identifierClass,
    "serverboundPlay" to if (unobfuscated) "serverboundPlay" else "playC2S",
    "clientboundPlay" to if (unobfuscated) "clientboundPlay" else "playS2C",
    "graphicsClass" to if (unobfuscated) "GuiGraphicsExtractor" else "GuiGraphics",
    "renderLayerImport" to when {
        guiPipeline -> "import net.minecraft.client.renderer.RenderPipelines;"
        guiRenderType -> "import net.minecraft.client.renderer.RenderType;"
        else -> ""
    },
    "mouseEventImport" to if (modernClick) "import net.minecraft.client.input.MouseButtonEvent;" else "",
    "renderMethod" to if (unobfuscated) "extractRenderState" else "render",
    "widgetMethod" to if (unobfuscated) "extractWidgetRenderState" else "renderWidget",
    "centeredText" to if (unobfuscated) "centeredText" else "drawCenteredString",
    "screenOwner" to if (guiOwnsScreen) ".gui" else "",
    "currentScreen" to if (guiOwnsScreen) ".gui.screen()" else ".screen",
    "blitArguments" to textureBlit,
    "clickArguments" to if (modernClick) "MouseButtonEvent event, boolean doubleClick" else "double mouseX, double mouseY",
    "legacyNameDescriptor" to if (nameTagDelta) "F" else "",
    "legacyNameArgument" to if (nameTagDelta) ", float partialTick" else "",
    "legacyNamePass" to if (nameTagDelta) ", partialTick" else "",
    "renderStateClass" to if (avatarRenderer) "AvatarRenderState" else "PlayerRenderState",
    "avatarNameMethod" to if (unobfuscated) "submitNameDisplay" else "submitNameTag",
    "cameraStatePrefix" to if (unobfuscated) "level." else "",
    "cameraStateDescriptor" to if (unobfuscated) "level/" else "",
    "nameTagDistance" to if (modernDistanceParameter) "avatar.distanceToCameraSq, " else ""
)
val templates = layout.projectDirectory.dir("src/main/templates")
val generatedSources = layout.buildDirectory.dir("generated/sources/minecraft/main")
val generateMinecraftSources = tasks.register<Sync>("generateMinecraftSources") {
    inputs.properties(aliases)
    from(templates.dir("gui"))
    from(templates.dir(if (typedPayload) "network-typed" else "network-buffer"))
    if (stateRenderer) {
        from(templates.dir("render-state"))
    }
    from(templates.dir(when {
        avatarRenderer -> "render-avatar"
        stateRenderer -> "render-player-state"
        else -> "render-player"
    }))
    filteringCharset = "UTF-8"
    filter(ReplaceTokens::class, "tokens" to aliases)
    into(generatedSources)
}

sourceSets.main {
    java.srcDir(generateMinecraftSources)
}

val mixinNames = when {
    avatarRenderer -> listOf("AvatarRenderStateMixin", "AvatarRendererMixin")
    stateRenderer -> listOf("AvatarRenderStateMixin", "PlayerStateRendererMixin")
    else -> listOf("LegacyPlayerRendererMixin")
}

tasks.processResources {
    filteringCharset = "UTF-8"
    val metadata = mapOf(
        "version" to project.version,
        "minecraft_version" to minecraftVersion,
        "fabric_loader_version" to fabricLoaderVersion,
        "fabric_api_version" to fabricApiVersion,
        "java_version" to javaVersion,
        "mixin_classes" to mixinNames.joinToString(",\n    ") { "\"$it\"" }
    )
    inputs.properties(metadata)
    filesMatching(listOf("fabric.mod.json", "bbnicknames.mixins.json")) {
        expand(metadata)
    }
}

val archiveName = if (isDefaultTarget) "BBNick-client-fabric" else "BBNick-client-fabric-$minecraftVersion"
tasks.jar {
    archiveBaseName.set(archiveName)
}
tasks.withType<AbstractArchiveTask>().matching { it.name == "remapJar" }.configureEach {
    archiveBaseName.set(archiveName)
}
