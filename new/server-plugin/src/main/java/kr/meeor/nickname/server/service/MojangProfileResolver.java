package kr.meeor.nickname.server.service;

import com.destroystokyo.paper.profile.PlayerProfile;
import org.bukkit.Bukkit;
import org.bukkit.command.CommandSender;
import org.bukkit.entity.Player;
import org.bukkit.plugin.Plugin;

import java.util.Locale;
import java.util.Map;
import java.util.UUID;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.ConcurrentHashMap;
import java.util.function.Consumer;

public final class MojangProfileResolver {
    private static final String PLAYER_NAME_PATTERN = "[A-Za-z0-9_]{1,16}";

    private final Plugin plugin;
    private final Map<String, Result> verified = new ConcurrentHashMap<>();
    private final Map<String, CompletableFuture<Result>> inFlight = new ConcurrentHashMap<>();

    public MojangProfileResolver(Plugin plugin) {
        this.plugin = plugin;
    }

    public void resolve(CommandSender sender, String input, Consumer<Result> callback) {
        if (input == null || !input.matches(PLAYER_NAME_PATTERN)) {
            callback.accept(Result.notFound());
            return;
        }

        String key = input.toLowerCase(Locale.ROOT);
        Result cached = verified.get(key);
        if (cached != null) {
            callback.accept(cached);
            return;
        }

        CompletableFuture<Result> future = inFlight.computeIfAbsent(key, ignored -> query(input));
        future.whenComplete((result, failure) -> inFlight.remove(key, future));
        future.whenComplete((result, failure) -> Bukkit.getScheduler().runTask(plugin, () -> {
            if (sender instanceof Player player && !player.isOnline()) {
                return;
            }
            callback.accept(failure == null ? result : Result.unavailable());
        }));
    }

    private CompletableFuture<Result> query(String input) {
        CompletableFuture<Result> future;
        try {
            PlayerProfile unresolved = Bukkit.createProfile(input);
            future = unresolved.update().handle((profile, failure) -> {
                if (failure != null) {
                    return Result.unavailable();
                }
                UUID uniqueId = profile.getId();
                String name = profile.getName();
                if (uniqueId == null || name == null || name.isBlank() || !name.equalsIgnoreCase(input)) {
                    return Result.notFound();
                }
                Result found = Result.found(uniqueId, name);
                verified.put(input.toLowerCase(Locale.ROOT), found);
                verified.put(name.toLowerCase(Locale.ROOT), found);
                return found;
            });
        } catch (RuntimeException exception) {
            future = CompletableFuture.completedFuture(Result.unavailable());
        }
        return future;
    }

    public record Result(Status status, UUID uniqueId, String name) {
        public static Result found(UUID uniqueId, String name) {
            return new Result(Status.FOUND, uniqueId, name);
        }

        public static Result notFound() {
            return new Result(Status.NOT_FOUND, null, null);
        }

        public static Result unavailable() {
            return new Result(Status.UNAVAILABLE, null, null);
        }
    }

    public enum Status {
        FOUND,
        NOT_FOUND,
        UNAVAILABLE
    }
}
