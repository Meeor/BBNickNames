package kr.meeor.nickname.server.bootstrap;

import org.bukkit.plugin.java.JavaPlugin;

import java.io.ByteArrayInputStream;
import java.io.File;
import java.io.IOException;
import java.io.InputStream;
import java.util.HashMap;
import java.util.Map;
import java.util.Properties;
import java.util.Set;
import java.util.zip.ZipEntry;
import java.util.zip.ZipFile;
import java.util.zip.ZipInputStream;

public final class PaperRuntimeLoader extends ClassLoader {
    private static final String SERVER_PACKAGE = "kr.meeor.nickname.server.";
    private static final String RUNTIME_CLASS = SERVER_PACKAGE + "PaperPluginRuntime";
    private static final String TARGET_LIST = "supported-targets.properties";
    private static final String TARGET_METADATA = "META-INF/bbnicknames/paper-target.properties";
    private static final String EMBEDDED_BASE = "META-INF/bbnicknames/paper/";
    private static final Set<String> SHARED_CLASSES = Set.of(
            SERVER_PACKAGE + "NicknamePlugin",
            SERVER_PACKAGE + "config.MessageConfig",
            SERVER_PACKAGE + "config.ConfigLoader",
            SERVER_PACKAGE + "profile.NicknameProfile",
            SERVER_PACKAGE + "profile.PrefixStatusSlots"
    );

    private final Map<String, byte[]> entries;

    private PaperRuntimeLoader(ClassLoader parent, Map<String, byte[]> entries) {
        super(parent);
        this.entries = Map.copyOf(entries);
    }

    /**
     * Selects exactly one bundled implementation. Individual development JARs have no target list.
     */
    public static PaperRuntimeLoader select(File distribution, ClassLoader parent, String gameVersion, int javaVersion)
            throws IOException {
        try (ZipFile bundle = new ZipFile(distribution)) {
            ZipEntry targetList = bundle.getEntry(TARGET_LIST);
            if (targetList == null) {
                return null;
            }
            Properties supported;
            try (InputStream input = bundle.getInputStream(targetList)) {
                supported = readProperties(input);
            }
            String requirement = supported.getProperty(gameVersion);
            if (requirement == null) {
                throw new IOException("Minecraft " + gameVersion + " is missing from this Paper distribution's supported targets.");
            }
            int requiredJava = javaRequirement(requirement);
            if (javaVersion < requiredJava) {
                throw new IOException("Minecraft " + gameVersion + " requires Java " + requiredJava
                        + " with this Paper distribution (current Java: " + javaVersion + ").");
            }
            ZipEntry artifact = bundle.getEntry(EMBEDDED_BASE + gameVersion + ".jar");
            if (artifact == null || artifact.isDirectory()) {
                throw new IOException("This Paper distribution is missing its Minecraft " + gameVersion + " implementation JAR.");
            }
            try (InputStream input = bundle.getInputStream(artifact)) {
                return readImplementation(parent, gameVersion, requiredJava, input);
            }
        }
    }

    private static PaperRuntimeLoader readImplementation(ClassLoader parent, String gameVersion, int requiredJava, InputStream input)
            throws IOException {
        Map<String, byte[]> entries = new HashMap<>();
        try (ZipInputStream implementation = new ZipInputStream(input)) {
            for (ZipEntry entry; (entry = implementation.getNextEntry()) != null; ) {
                if (!entry.isDirectory() && entries.putIfAbsent(entry.getName(), implementation.readAllBytes()) != null) {
                    throw new IOException("Duplicate entry in the Paper implementation: " + entry.getName());
                }
            }
        }
        byte[] metadata = entries.get(TARGET_METADATA);
        if (metadata == null) {
            throw new IOException("This Paper implementation is missing its target metadata.");
        }
        Properties target = readProperties(new ByteArrayInputStream(metadata));
        if (!gameVersion.equals(target.getProperty("minecraftVersion"))
                || requiredJava != javaRequirement(target.getProperty("javaVersion"))) {
            throw new IOException("Embedded Paper target metadata does not match Minecraft " + gameVersion + " / Java "
                    + requiredJava + ".");
        }
        return new PaperRuntimeLoader(parent, entries);
    }

    public static PaperLifecycle instantiate(ClassLoader loader, JavaPlugin owner) throws ReflectiveOperationException {
        return Class.forName(RUNTIME_CLASS, true, loader)
                .asSubclass(PaperLifecycle.class)
                .getConstructor(JavaPlugin.class)
                .newInstance(owner);
    }

    public InputStream openResource(String name) {
        if (name == null || name.endsWith(".class") || name.equals("plugin.yml") || name.startsWith("META-INF/")) {
            return null;
        }
        byte[] bytes = entries.get(name);
        return bytes == null ? null : new ByteArrayInputStream(bytes);
    }

    @Override
    public InputStream getResourceAsStream(String name) {
        InputStream resource = openResource(name);
        return resource == null ? super.getResourceAsStream(name) : resource;
    }

    @Override
    protected Class<?> loadClass(String name, boolean resolve) throws ClassNotFoundException {
        if (!isImplementationClass(name)) {
            return super.loadClass(name, resolve);
        }
        synchronized (getClassLoadingLock(name)) {
            Class<?> type = findLoadedClass(name);
            if (type == null) {
                byte[] bytecode = entries.get(name.replace('.', '/') + ".class");
                if (bytecode == null) {
                    throw new ClassNotFoundException(name + " is missing from the selected Paper implementation");
                }
                type = defineClass(name, bytecode, 0, bytecode.length);
            }
            if (resolve) {
                resolveClass(type);
            }
            return type;
        }
    }

    private static boolean isImplementationClass(String name) {
        return name.startsWith(SERVER_PACKAGE)
                && !name.startsWith(SERVER_PACKAGE + "bootstrap.")
                && !name.startsWith(SERVER_PACKAGE + "profile.NicknameProfile$")
                && !SHARED_CLASSES.contains(name);
    }

    private static Properties readProperties(InputStream input) throws IOException {
        Properties properties = new Properties();
        properties.load(input);
        return properties;
    }

    private static int javaRequirement(String value) throws IOException {
        try {
            int requirement = Integer.parseInt(value);
            if (requirement >= 17) {
                return requirement;
            }
        } catch (NumberFormatException ignored) {
            // A missing or invalid Java requirement makes the bundle unusable.
        }
        throw new IOException("Invalid Paper implementation Java requirement: " + value);
    }
}
