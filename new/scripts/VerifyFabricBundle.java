import net.fabricmc.api.EnvType;
import net.fabricmc.loader.api.Version;
import net.fabricmc.loader.api.metadata.ModDependency;
import net.fabricmc.loader.impl.FabricLoaderImpl;
import net.fabricmc.loader.impl.discovery.ArgumentModCandidateFinder;
import net.fabricmc.loader.impl.discovery.ModCandidateImpl;
import net.fabricmc.loader.impl.discovery.ModDiscoverer;
import net.fabricmc.loader.impl.discovery.ModResolutionException;
import net.fabricmc.loader.impl.discovery.ModResolver;
import net.fabricmc.loader.impl.game.GameProvider;
import net.fabricmc.loader.impl.launch.FabricLauncher;
import net.fabricmc.loader.impl.launch.FabricLauncherBase;
import net.fabricmc.loader.impl.metadata.BuiltinModMetadata;
import net.fabricmc.loader.impl.metadata.DependencyOverrides;
import net.fabricmc.loader.impl.metadata.VersionOverrides;
import net.fabricmc.loader.impl.util.Arguments;

import java.io.File;
import java.lang.reflect.Proxy;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Properties;
import java.util.Set;
import java.util.stream.Collectors;
import java.util.zip.ZipFile;

/**
 * Runs Fabric's metadata discovery and dependency solver without Minecraft or
 * mod entrypoints. Run with the Fabric Loader and its ASM libraries on the
 * classpath, on each Java release under test.
 */
class VerifyFabricBundle {
    private static final String COMMON_ID = "kr_meeor_nickname_common";
    private static final String YAML_ID = "org_yaml_snakeyaml";
    private static final String DEFAULT_TARGET = "1.21.11";
    private static final String VERSIONED_LOADER = "0.20.1";
    private static final String BASE_LOADER = "0.19.4";
    private static final int JAVA = Runtime.version().feature();
    private static EnvType activeEnvironment;

    private record Bundle(Path path, EnvType environment, String implementationId) {
        String outerId() {
            return implementationId + "_bundle";
        }
    }

    public static void main(String[] args) throws Exception {
        if (args.length != 3) {
            throw new IllegalArgumentException(
                    "Usage: VerifyFabricBundle.java <fabric-server.jar> <fabric-client.jar> <minecraft-fabric-api.properties>"
            );
        }
        Bundle server = new Bundle(Path.of(args[0]).toAbsolutePath(), EnvType.SERVER, "bbnicknames_server");
        Bundle client = new Bundle(Path.of(args[1]).toAbsolutePath(), EnvType.CLIENT, "bbnicknames");
        var matrix = new Properties();
        try (var reader = Files.newBufferedReader(Path.of(args[2]))) {
            matrix.load(reader);
        }
        require(!matrix.isEmpty(), "Minecraft/Fabric API support table is empty");
        require(Files.isRegularFile(server.path()) && Files.isRegularFile(client.path()), "Fabric bundle file is missing");
        installDiscoveryLauncher();

        Path scratch = Files.createTempDirectory("bbnick-verifier-");
        int selected = 0;
        int rejected = 0;
        int wrongSide = 0;
        int staleCopies = 0;
        try {
            for (Bundle bundle : List.of(server, client)) {
                Bundle other = bundle == server ? client : server;
                for (String version : matrix.stringPropertyNames().stream().sorted().toList()) {
                    String api = matrix.getProperty(version);
                    List<Path> installed = List.of(bundle.path(), other.path());
                    if (JAVA < requiredJava(version) || !loaderSupports(version)) {
                        assertRejected(discover(version, api, bundle.environment(), installed, scratch));
                        rejected++;
                    } else {
                        var resolved = resolve(discover(version, api, bundle.environment(), installed, scratch));
                        assertSelected(resolved, bundle, other, version);
                        System.out.printf("PASS %s %s -> %s%n", bundle.environment(), version, resolved.get(bundle.implementationId()));
                        selected++;
                    }
                }

                for (String version : List.of("1.19.4", "26.4")) {
                    assertRejected(discover(version, matrix.getProperty("1.20.1"), bundle.environment(), List.of(bundle.path()), scratch));
                    rejected++;
                }
                String probe = loaderSupports("1.20.1") ? "1.20.1" : DEFAULT_TARGET;
                var oppositeOnly = resolve(discover(probe, matrix.getProperty(probe), other.environment(), List.of(bundle.path()), scratch));
                for (String id : Set.of(bundle.outerId(), bundle.implementationId(), COMMON_ID, YAML_ID)) {
                    require(!oppositeOnly.containsKey(id), "Wrong physical side loaded " + id);
                }
                wrongSide++;
                if (JAVA >= requiredJava(probe)) {
                    assertRejected(discover(probe, null, bundle.environment(), List.of(bundle.path()), scratch));
                    assertRejected(discover(probe, "0.0.0", bundle.environment(), List.of(bundle.path()), scratch));
                    assertStaleStandaloneDoesNotDisplace(bundle, probe, matrix.getProperty(probe), scratch);
                    staleCopies++;
                    rejected += 2;
                }
            }
            System.out.printf("Fabric Loader %s / Java %d: %d proper selections, %d rejected combinations, %d ignored opposite-side bundles, %d ignored stale standalone copies%n",
                    FabricLoaderImpl.VERSION, JAVA, selected, rejected, wrongSide, staleCopies);
        } finally {
            Files.deleteIfExists(scratch);
        }
    }

    private record Discovery(
            List<ModCandidateImpl> candidates,
            Map<String, Set<ModCandidateImpl>> disabledByEnvironment,
            EnvType environment
    ) {}

    private static Discovery discover(String minecraft, String api, EnvType environment, List<Path> installed, Path scratch)
            throws ModResolutionException {
        activeEnvironment = environment;
        FabricLoaderImpl loader = FabricLoaderImpl.INSTANCE;
        var builtins = new java.util.ArrayList<GameProvider.BuiltinMod>();
        builtins.add(builtin("minecraft", minecraft, scratch));
        builtins.add(builtin("fabricloader", FabricLoaderImpl.VERSION, scratch));
        if (api != null) {
            builtins.add(builtin("fabric-api", api, scratch));
        }
        Arguments launchArguments = new Arguments();
        launchArguments.put(Arguments.ADD_MODS, installed.stream().map(Path::toString).collect(Collectors.joining(File.pathSeparator)));
        GameProvider provider = (GameProvider) Proxy.newProxyInstance(
                VerifyFabricBundle.class.getClassLoader(), new Class<?>[]{GameProvider.class},
                (proxy, method, args) -> switch (method.getName()) {
                    case "getBuiltinMods" -> builtins;
                    case "getLaunchDirectory" -> scratch;
                    case "getGameId" -> "minecraft";
                    case "getGameName" -> "Minecraft (bundle metadata verification)";
                    case "getRawGameVersion", "getNormalizedGameVersion" -> minecraft;
                    case "getArguments" -> launchArguments;
                    default -> throw new UnsupportedOperationException(method.getName());
                }
        );
        loader.setGameProvider(provider);

        var discoverer = new ModDiscoverer(new VersionOverrides(), new DependencyOverrides(scratch));
        discoverer.addCandidateFinder(new ArgumentModCandidateFinder(false));
        var disabled = new HashMap<String, Set<ModCandidateImpl>>();
        return new Discovery(discoverer.discoverMods(loader, disabled), disabled, environment);
    }

    private static void installDiscoveryLauncher() {
        FabricLauncherBase.setLauncher((FabricLauncher) Proxy.newProxyInstance(
                VerifyFabricBundle.class.getClassLoader(), new Class<?>[]{FabricLauncher.class},
                (proxy, method, args) -> switch (method.getName()) {
                    case "getEnvironmentType" -> activeEnvironment;
                    case "isDevelopment" -> false;
                    default -> throw new UnsupportedOperationException(method.getName());
                }
        ));
    }

    private static GameProvider.BuiltinMod builtin(String id, String version, Path scratch) {
        return new GameProvider.BuiltinMod(List.of(scratch), new BuiltinModMetadata.Builder(id, version).build());
    }

    private static Map<String, ModCandidateImpl> resolve(Discovery discovery) throws ModResolutionException {
        var selected = new HashMap<String, ModCandidateImpl>();
        for (var candidate : ModResolver.resolve(discovery.candidates(), discovery.environment(), discovery.disabledByEnvironment())) {
            require(selected.putIfAbsent(candidate.getId(), candidate) == null,
                    "Multiple resolved candidates for " + candidate.getId());
        }
        return selected;
    }

    private static void assertRejected(Discovery discovery) {
        try {
            resolve(discovery);
        } catch (ModResolutionException expected) {
            return;
        }
        throw new AssertionError("Unsupported combination passed dependency resolution");
    }

    private static void assertStaleStandaloneDoesNotDisplace(Bundle bundle, String probe, String api, Path scratch) throws Exception {
        String staleVersion = probe.equals(DEFAULT_TARGET) ? "1.20.1" : DEFAULT_TARGET;
        Path leftover = scratch.resolve("standalone.jar");
        try {
            try (var archive = new ZipFile(bundle.path().toFile());
                 var entry = archive.getInputStream(archive.getEntry("META-INF/jars/mc-" + staleVersion + ".jar"))) {
                Files.copy(entry, leftover);
            }
            var discovery = discover(probe, api, bundle.environment(), List.of(bundle.path(), leftover), scratch);
            Path origin = leftover.toRealPath();
            require(discovery.candidates().stream().anyMatch(candidate -> candidate.getOriginPaths() != null
                            && candidate.getOriginPaths().contains(origin)),
                    "The old standalone JAR was not discovered");
            var selected = resolve(discovery).get(bundle.implementationId());
            require(selected != null && !selected.isRoot() && selected.getLocalPath().endsWith("/mc-" + probe + ".jar"),
                    "An old standalone JAR displaced the compatible nested implementation");
        } finally {
            Files.deleteIfExists(leftover);
        }
    }

    private static void assertSelected(Map<String, ModCandidateImpl> resolved, Bundle expected, Bundle other, String minecraft)
            throws Exception {
        var outer = resolved.get(expected.outerId());
        var implementation = resolved.get(expected.implementationId());
        var common = resolved.get(COMMON_ID);
        require(outer != null && implementation != null && common != null, "Missing bundle, compatible implementation or common JAR: " + resolved.keySet());
        require(!resolved.containsKey(other.outerId()) && !resolved.containsKey(other.implementationId()),
                "Incompatible physical side selected an implementation");
        require(outer.getMetadata().getEntrypointKeys().isEmpty() && outer.getMetadata().getMixinConfigs(expected.environment()).isEmpty(),
                "The outer bundle declares executable mod metadata");
        require(implementation.getLocalPath().endsWith("/mc-" + minecraft + ".jar")
                        && implementation.getParentMods().contains(outer)
                        && implementation.getMetadata().loadsInEnvironment(expected.environment())
                        && !implementation.getMetadata().loadsInEnvironment(other.environment()),
                "Wrong nested implementation selected: " + implementation.getLocalPath());
        String expectedKey = expected.environment().name().toLowerCase(java.util.Locale.ROOT);
        require(implementation.getMetadata().getEntrypointKeys().equals(Set.of(expectedKey))
                        && implementation.getMetadata().getEntrypoints(expectedKey).size() == 1,
                "Selected implementation does not have exactly one expected entrypoint");
        Version game = Version.parse(minecraft);
        var requiredMinecraft = implementation.getDependencies().stream()
                .filter(dependency -> dependency.getKind() == ModDependency.Kind.DEPENDS && dependency.getModId().equals("minecraft"))
                .findFirst().orElseThrow();
        require(requiredMinecraft.matches(game) && !requiredMinecraft.matches(Version.parse("26.4")),
                "Selected implementation metadata does not match its game target");
        require(common.getParentMods().contains(implementation), "Shared common JAR is not nested under the selected implementation");
        require((expected.environment() == EnvType.SERVER) == resolved.containsKey(YAML_ID), "SnakeYAML leaked across distributions or is absent on the server");
    }

    private static boolean loaderSupports(String minecraft) {
        String required = minecraft.equals(DEFAULT_TARGET) ? BASE_LOADER : VERSIONED_LOADER;
        try {
            return Version.parse(FabricLoaderImpl.VERSION).compareTo(Version.parse(required)) >= 0;
        } catch (Exception impossible) {
            throw new IllegalStateException("Could not compare Fabric Loader version", impossible);
        }
    }

    private static int requiredJava(String minecraft) {
        if (minecraft.startsWith("26.")) {
            return 25;
        }
        return Set.of("1.20.1", "1.20.2", "1.20.3", "1.20.4").contains(minecraft) ? 17 : 21;
    }

    private static void require(boolean condition, String problem) {
        if (!condition) {
            throw new AssertionError(problem);
        }
    }
}
