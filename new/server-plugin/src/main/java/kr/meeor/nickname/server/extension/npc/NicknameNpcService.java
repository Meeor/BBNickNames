package kr.meeor.nickname.server.extension.npc;

import kr.meeor.nickname.server.config.PluginConfig;
import kr.meeor.nickname.server.mod.ModMessageService;
import kr.meeor.nickname.server.service.NicknameApplicationService;
import net.kyori.adventure.text.Component;
import org.bukkit.Bukkit;
import org.bukkit.Location;
import org.bukkit.NamespacedKey;
import org.bukkit.World;
import org.bukkit.configuration.ConfigurationSection;
import org.bukkit.configuration.InvalidConfigurationException;
import org.bukkit.configuration.file.YamlConfiguration;
import org.bukkit.entity.Entity;
import org.bukkit.entity.EntityType;
import org.bukkit.entity.LivingEntity;
import org.bukkit.entity.Player;
import org.bukkit.command.CommandSender;
import org.bukkit.event.EventHandler;
import org.bukkit.event.Listener;
import org.bukkit.event.entity.CreatureSpawnEvent;
import org.bukkit.event.entity.EntityDamageEvent;
import org.bukkit.event.player.PlayerInteractEntityEvent;
import org.bukkit.event.player.PlayerQuitEvent;
import org.bukkit.inventory.EquipmentSlot;
import org.bukkit.persistence.PersistentDataType;
import org.bukkit.plugin.java.JavaPlugin;

import java.io.File;
import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.StandardCopyOption;
import java.util.LinkedHashSet;
import java.util.Map;
import java.util.Set;
import java.util.UUID;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.ThreadLocalRandom;
import java.util.logging.Level;

public final class NicknameNpcService implements Listener, ModMessageService.GuiMessageHandler {
    private static final String PLAYER_NAME_PATTERN = "[A-Za-z0-9_]{1,16}";
    private static final String MANNEQUIN = "MANNEQUIN";

    private final JavaPlugin plugin;
    private volatile PluginConfig config;
    private final ModMessageService modMessages;
    private final NicknameApplicationService nicknames;
    private final NamespacedKey markerKey;
    private final File file;
    private final Map<UUID, Long> pendingRequests = new ConcurrentHashMap<>();

    public NicknameNpcService(JavaPlugin plugin, PluginConfig config, ModMessageService modMessages, NicknameApplicationService nicknames) {
        this.plugin = plugin;
        this.config = config;
        this.modMessages = modMessages;
        this.nicknames = nicknames;
        this.markerKey = new NamespacedKey(plugin, "nickname_npc");
        this.file = new File(plugin.getDataFolder(), "npcs.yml");
    }

    public void updateConfig(PluginConfig config) {
        this.config = java.util.Objects.requireNonNull(config, "config");
        YamlConfiguration yaml = YamlConfiguration.loadConfiguration(file);
        Location location = loadLocation(yaml.getConfigurationSection("npc.location"));
        if (location == null || location.getWorld() == null) {
            return;
        }
        for (Entity entity : location.getWorld().getNearbyEntities(location, 2.0D, 2.0D, 2.0D)) {
            if (!isNicknameNpc(entity)) {
                continue;
            }
            applyDisplayName(entity);
        }
    }

    public void restoreConfiguredNpc() {
        try {
            YamlConfiguration yaml = loadNpcFile();
            if (!yaml.isBoolean("npc.enabled")) {
                return;
            }
            Location location = savedNpcLocation(yaml);
            if (!yaml.getBoolean("npc.enabled")) {
                findMarkedNpcs(location).forEach(Entity::remove);
                return;
            }
            if (!yaml.getBoolean("npc.respawn-on-start", true)) {
                return;
            }

            boolean mannequin = MANNEQUIN.equalsIgnoreCase(yaml.getString("npc.entity-type"));
            String profileName = mannequin ? yaml.getString("npc.profile") : null;
            if (mannequin && !validProfileName(profileName)) {
                plugin.getLogger().warning("Cannot restore BBNickNames mannequin because npcs.yml has no valid profile name.");
                return;
            }
            Set<Entity> previous = findMarkedNpcs(location);
            spawnEntity(location, profileName);
            previous.forEach(Entity::remove);
        } catch (IOException | InvalidConfigurationException | RuntimeException exception) {
            plugin.getLogger().log(Level.SEVERE, "Failed to restore BBNickNames NPC", exception);
        }
    }

    public void spawnAt(Player player, String profileName) {
        String normalizedProfile = normalizeProfileName(profileName);
        if (profileName != null && !validProfileName(normalizedProfile)) {
            send(player, "마네킹 스킨에 사용할 플레이어 이름이 올바르지 않습니다.");
            return;
        }

        Location location = player.getLocation();
        Set<Entity> previous;
        Entity replacement;
        try {
            previous = findMarkedNpcs(savedNpcLocation(loadNpcFile()));
            replacement = spawnEntity(location, normalizedProfile);
        } catch (IOException | InvalidConfigurationException | RuntimeException exception) {
            plugin.getLogger().log(Level.SEVERE, "Failed to prepare BBNickNames NPC replacement", exception);
            send(player, "닉네임 변경 NPC를 소환하지 못했습니다. 자세한 원인은 서버 로그를 확인해주세요.");
            return;
        }

        try {
            saveYaml(file.toPath(), npcConfiguration(location, normalizedProfile));
        } catch (IOException | RuntimeException exception) {
            replacement.remove();
            plugin.getLogger().log(Level.SEVERE, "Failed to save BBNickNames npcs.yml", exception);
            send(player, "NPC 설정 저장에 실패해 소환을 취소했습니다.");
            return;
        }

        previous.forEach(Entity::remove);
        if (normalizedProfile == null) {
            send(player, "주민 닉네임 변경 NPC를 소환했습니다.");
        } else if (replacement.getType() == EntityType.VILLAGER) {
            send(player, "이 서버 버전에서는 마네킹 대신 주민 닉네임 변경 NPC를 소환했습니다.");
        } else {
            send(player, normalizedProfile + " 스킨의 마네킹 닉네임 변경 NPC를 소환했습니다.");
        }
    }

    public void remove(CommandSender player) {
        Set<Entity> previous;
        try {
            YamlConfiguration yaml = loadNpcFile();
            previous = findMarkedNpcs(savedNpcLocation(yaml));
            yaml.set("npc.enabled", false);
            saveYaml(file.toPath(), yaml);
        } catch (IOException | InvalidConfigurationException | RuntimeException exception) {
            plugin.getLogger().log(Level.SEVERE, "Failed to disable BBNickNames NPC", exception);
            send(player, "닉네임 변경 NPC를 제거하지 못했습니다. 자세한 원인은 서버 로그를 확인해주세요.");
            return;
        }

        previous.forEach(Entity::remove);
        send(player, "닉네임 변경 NPC를 제거했습니다. 제거 수: " + previous.size());
    }

    @Override
    public void onNicknameSubmit(Player player, long requestId, String raw) {
        Long expected = pendingRequests.remove(player.getUniqueId());
        if (expected == null || expected != requestId) {
            modMessages.sendCloseNicknameGui(player, requestId);
            send(player, "만료된 닉네임 변경 요청입니다. NPC를 다시 우클릭해주세요.");
            return;
        }

        NicknameApplicationService.Result result = nicknames.setNicknameFromNpc(player, raw, config.npcMaxSuccessfulChanges());
        modMessages.sendCloseNicknameGui(player, requestId);
        if (result.success()) {
            send(player, "닉네임을 " + raw + "로 변경했습니다.");
            return;
        }
        send(player, failureMessage(result.key()));
    }

    @Override
    public void onGuiClosed(Player player, long requestId) {
        pendingRequests.remove(player.getUniqueId(), requestId);
    }

    @EventHandler
    public void onInteract(PlayerInteractEntityEvent event) {
        if (event.getHand() != EquipmentSlot.HAND) {
            return;
        }
        Entity entity = event.getRightClicked();
        if (!isNicknameNpc(entity)) {
            return;
        }

        event.setCancelled(true);
        Player player = event.getPlayer();
        if (!modMessages.sessions().isModCapable(player.getUniqueId())) {
            send(player, "전용 모드가 설치되지 않았습니다. NPC를 통한 닉네임 변경이 불가합니다.");
            return;
        }

        long requestId = ThreadLocalRandom.current().nextLong(1L, Long.MAX_VALUE);
        pendingRequests.put(player.getUniqueId(), requestId);
        modMessages.sendOpenNicknameGui(player, requestId);
    }

    @EventHandler
    public void onQuit(PlayerQuitEvent event) {
        pendingRequests.remove(event.getPlayer().getUniqueId());
    }

    @EventHandler
    public void onDamage(EntityDamageEvent event) {
        if (isNicknameNpc(event.getEntity())) {
            event.setCancelled(true);
        }
    }

    private Entity spawnEntity(Location location, String profileName) {
        EntityType entityType = profileName == null ? EntityType.VILLAGER : NpcMannequinSupport.entityType();
        Entity entity = location.getWorld().spawnEntity(
                location, entityType, CreatureSpawnEvent.SpawnReason.CUSTOM,
                candidate -> configureEntity(candidate, profileName)
        );
        if (!entity.isValid()) {
            throw new IllegalStateException("NPC spawn was cancelled or the entity was removed during spawning");
        }
        return entity;
    }

    private void configureEntity(Entity entity, String profileName) {
        entity.getPersistentDataContainer().set(markerKey, PersistentDataType.BYTE, (byte) 1);
        entity.setPersistent(true);
        entity.setInvulnerable(true);
        entity.setSilent(true);
        entity.setGravity(false);
        applyDisplayName(entity);
        if (entity instanceof LivingEntity livingEntity) {
            livingEntity.setAI(false);
            livingEntity.setCollidable(false);
            livingEntity.setRemoveWhenFarAway(false);
        }
        NpcMannequinSupport.configure(entity, profileName);
    }

    private void applyDisplayName(Entity entity) {
        Component displayName = Component.text(config.npcDisplayName());
        NpcMannequinSupport.clearDescription(entity);
        entity.customName(displayName);
        entity.setCustomNameVisible(true);
    }

    private boolean isNicknameNpc(Entity entity) {
        Byte marker = entity.getPersistentDataContainer().get(markerKey, PersistentDataType.BYTE);
        return marker != null && marker == (byte) 1;
    }

    private Set<Entity> findMarkedNpcs(Location savedLocation) {
        Set<Entity> marked = new LinkedHashSet<>();
        if (savedLocation != null) {
            for (Entity entity : savedLocation.getChunk().getEntities()) {
                if (isNicknameNpc(entity)) {
                    marked.add(entity);
                }
            }
        }

        for (World world : Bukkit.getWorlds()) {
            for (Entity entity : world.getEntities()) {
                if (isNicknameNpc(entity)) {
                    marked.add(entity);
                }
            }
        }
        return marked;
    }

    private YamlConfiguration loadNpcFile() throws IOException, InvalidConfigurationException {
        YamlConfiguration yaml = new YamlConfiguration();
        if (!Files.notExists(file.toPath())) {
            yaml.load(file);
        }
        return yaml;
    }

    private static Location savedNpcLocation(YamlConfiguration yaml) throws IOException {
        Location location = loadLocation(yaml.getConfigurationSection("npc.location"));
        if (location == null && yaml.getBoolean("npc.enabled", false)) {
            throw new IOException("The saved NPC location in npcs.yml could not be resolved");
        }
        return location;
    }

    private static YamlConfiguration npcConfiguration(Location location, String profileName) {
        YamlConfiguration yaml = new YamlConfiguration();
        yaml.set("npc.enabled", true);
        yaml.set("npc.respawn-on-start", true);
        yaml.set("npc.entity-type", profileName == null ? EntityType.VILLAGER.name() : MANNEQUIN);
        yaml.set("npc.profile", profileName);
        yaml.set("npc.location.world", location.getWorld().getName());
        yaml.set("npc.location.x", location.getX());
        yaml.set("npc.location.y", location.getY());
        yaml.set("npc.location.z", location.getZ());
        yaml.set("npc.location.yaw", location.getYaw());
        yaml.set("npc.location.pitch", location.getPitch());
        return yaml;
    }

    private static void saveYaml(Path target, YamlConfiguration yaml) throws IOException {
        Path directory = Files.createDirectories(target.getParent());
        Path temporary = Files.createTempFile(directory, "npcs-", ".tmp");
        try {
            yaml.save(temporary.toFile());
            Files.move(temporary, target, StandardCopyOption.ATOMIC_MOVE, StandardCopyOption.REPLACE_EXISTING);
        } catch (IOException | RuntimeException exception) {
            try {
                Files.deleteIfExists(temporary);
            } catch (IOException cleanupFailure) {
                exception.addSuppressed(cleanupFailure);
            }
            throw exception;
        }
    }

    private static Location loadLocation(ConfigurationSection section) {
        if (section == null) {
            return null;
        }
        World world = Bukkit.getWorld(section.getString("world", ""));
        if (world == null) {
            return null;
        }
        return new Location(
                world,
                section.getDouble("x"),
                section.getDouble("y"),
                section.getDouble("z"),
                (float) section.getDouble("yaw"),
                (float) section.getDouble("pitch")
        );
    }

    private static String normalizeProfileName(String raw) {
        return raw == null || raw.isBlank() ? null : raw.trim();
    }

    private static boolean validProfileName(String raw) {
        return raw != null && raw.matches(PLAYER_NAME_PATTERN);
    }

    private static String failureMessage(String key) {
        return switch (key) {
            case "nickname.npc_color_forbidden" -> "NPC를 통한 닉네임 설정에서는 색상 코드를 사용할 수 없습니다.";
            case "nickname.npc_newline_forbidden" -> "NPC를 통한 닉네임 설정에서는 줄바꿈을 사용할 수 없습니다.";
            case "nickname.npc_change_limit" -> "NPC를 통한 닉네임 변경 가능 횟수를 모두 사용했습니다.";
            case "nickname.duplicate_nickname" -> "이미 사용 중인 닉네임입니다.";
            case "nickname.duplicate_minecraft_name" -> "다른 플레이어의 실제 Minecraft 이름과 충돌합니다.";
            case "nickname.save_failed" -> "저장에 실패해 변경을 적용하지 않았습니다.";
            default -> "입력값을 사용할 수 없습니다: " + key;
        };
    }

    private static void send(CommandSender player, String message) {
        player.sendMessage(Component.text("[닉네임] " + message));
    }
}
