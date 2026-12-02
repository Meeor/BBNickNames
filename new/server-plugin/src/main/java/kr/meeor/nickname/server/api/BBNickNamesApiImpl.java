package kr.meeor.nickname.server.api;

import kr.meeor.nickname.api.ApiWriteResult;
import kr.meeor.nickname.api.BBNickNamesApi;
import kr.meeor.nickname.api.BBNickNamesResolveResult;
import kr.meeor.nickname.api.BBNickNamesSearchResult;
import kr.meeor.nickname.api.NicknamePlayerView;
import kr.meeor.nickname.common.text.NicknameRawText;
import kr.meeor.nickname.common.text.CompletionNormalizer;
import kr.meeor.nickname.server.profile.NicknameProfile;
import kr.meeor.nickname.server.profile.NicknameProfileRepository;
import kr.meeor.nickname.server.profile.NicknameResolveResult;
import kr.meeor.nickname.server.service.NicknameApplicationService;
import kr.meeor.nickname.server.util.MainThreadGuard;
import org.bukkit.Bukkit;
import org.bukkit.entity.Player;
import org.bukkit.plugin.Plugin;

import java.util.List;
import java.util.Optional;
import java.util.UUID;

public final class BBNickNamesApiImpl implements BBNickNamesApi {
    private final NicknameProfileRepository profiles;
    private final NicknameApplicationService nicknames;

    public BBNickNamesApiImpl(NicknameProfileRepository profiles, NicknameApplicationService nicknames) {
        this.profiles = profiles;
        this.nicknames = nicknames;
    }

    @Override
    public Optional<NicknamePlayerView> findByUuid(UUID ownerUuid) {
        requireMainThread("findByUuid");
        if (ownerUuid == null) {
            return Optional.empty();
        }
        return profiles.findProfile(ownerUuid)
                .map(this::toView)
                .or(() -> Optional.ofNullable(Bukkit.getPlayer(ownerUuid)).map(this::toOnlineView));
    }

    @Override
    public BBNickNamesResolveResult resolvePlayer(String query) {
        requireMainThread("resolvePlayer");
        NicknameResolveResult result = profiles.resolve(query, Bukkit.getOnlinePlayers());
        List<NicknamePlayerView> matches = result.matches().stream()
                .map(this::findByUuid)
                .flatMap(Optional::stream)
                .toList();
        return new BBNickNamesResolveResult(toApiStatus(result.status()), matches);
    }

    @Override
    public List<BBNickNamesSearchResult> searchPlayers(String query, int limit) {
        requireMainThread("searchPlayers");
        return profiles.search(query, Bukkit.getOnlinePlayers(), limit).stream()
                .map(result -> new BBNickNamesSearchResult(result.ownerUuid(), result.minecraftName(), result.nicknameRaw()))
                .toList();
    }

    @Override
    public List<String> completePlayerNames(String query, int limit) {
        requireMainThread("completePlayerNames");
        return searchPlayers(query, limit).stream()
                .map(this::completionName)
                .filter(name -> !name.isBlank())
                .distinct()
                .toList();
    }

    @Override
    public List<String> completeTabListNames(String query, int limit) {
        requireMainThread("completeTabListNames");
        return completePlayerNames(query, limit);
    }

    @Override
    public List<String> getNicknameSuggestions() {
        requireMainThread("getNicknameSuggestions");
        return Bukkit.getOnlinePlayers().stream()
                .map(player -> profiles.findProfile(player.getUniqueId()).map(NicknameProfile::nicknameRaw).orElse(null))
                .map(CompletionNormalizer::normalize)
                .filter(value -> !value.isBlank())
                .distinct()
                .sorted(String.CASE_INSENSITIVE_ORDER)
                .toList();
    }

    @Override
    public List<String> getNicknameDisplaySuggestions() {
        requireMainThread("getNicknameDisplaySuggestions");
        return Bukkit.getOnlinePlayers().stream()
                .map(player -> profiles.findProfile(player.getUniqueId()).map(NicknameProfile::nicknameRaw).orElse(null))
                .map(NicknameRawText::visibleText)
                .filter(value -> !value.isBlank())
                .distinct()
                .sorted(String.CASE_INSENSITIVE_ORDER)
                .toList();
    }

    @Override
    public BBNickNamesResolveResult resolveByNickname(String query) {
        requireMainThread("resolveByNickname");
        return resolvePlayer(query);
    }

    @Override
    public Optional<String> getNickname(UUID ownerUuid) {
        requireMainThread("getNickname");
        return findByUuid(ownerUuid)
                .map(NicknamePlayerView::nicknameRaw)
                .filter(value -> !value.isBlank());
    }

    @Override
    public Optional<String> getPrefix(UUID ownerUuid) {
        requireMainThread("getPrefix");
        return findByUuid(ownerUuid)
                .map(NicknamePlayerView::prefixRaw)
                .filter(value -> !value.isBlank());
    }

    @Override
    public Optional<String> getEffectivePrefix(UUID ownerUuid) {
        requireMainThread("getEffectivePrefix");
        return findByUuid(ownerUuid)
                .map(NicknamePlayerView::effectivePrefixRaw)
                .filter(value -> !value.isBlank());
    }

    @Override
    public ApiWriteResult setPrefix(Plugin sourcePlugin, Player player, String raw) {
        requireMainThread("setPrefix");
        if (sourcePlugin == null || player == null) {
            return ApiWriteResult.failure("nickname.invalid_source");
        }
        return toWriteResult(nicknames.setExternalPrefix(player, sourcePlugin.getName(), raw));
    }

    @Override
    public ApiWriteResult setPrefix(Plugin sourcePlugin, UUID ownerUuid, String raw) {
        requireMainThread("setPrefix");
        if (sourcePlugin == null || ownerUuid == null) {
            return ApiWriteResult.failure("nickname.invalid_source");
        }
        return toWriteResult(nicknames.setExternalPrefix(ownerUuid, sourcePlugin.getName(), raw));
    }

    @Override
    public ApiWriteResult clearPrefix(Plugin sourcePlugin, Player player) {
        requireMainThread("clearPrefix");
        if (sourcePlugin == null || player == null) {
            return ApiWriteResult.failure("nickname.invalid_source");
        }
        return toWriteResult(nicknames.clearExternalPrefix(player, sourcePlugin.getName()));
    }

    @Override
    public ApiWriteResult clearPrefix(Plugin sourcePlugin, UUID ownerUuid) {
        requireMainThread("clearPrefix");
        if (sourcePlugin == null || ownerUuid == null) {
            return ApiWriteResult.failure("nickname.invalid_source");
        }
        return toWriteResult(nicknames.clearExternalPrefix(ownerUuid, sourcePlugin.getName()));
    }

    @Override
    public ApiWriteResult setStatus(Plugin sourcePlugin, Player player, String raw) {
        requireMainThread("setStatus");
        if (sourcePlugin == null || player == null) {
            return ApiWriteResult.failure("nickname.invalid_source");
        }
        return toWriteResult(nicknames.setExternalStatus(player, sourcePlugin.getName(), raw));
    }

    @Override
    public ApiWriteResult setStatus(Plugin sourcePlugin, UUID ownerUuid, String raw) {
        requireMainThread("setStatus");
        if (sourcePlugin == null || ownerUuid == null) {
            return ApiWriteResult.failure("nickname.invalid_source");
        }
        return toWriteResult(nicknames.setExternalStatus(ownerUuid, sourcePlugin.getName(), raw));
    }

    @Override
    public ApiWriteResult clearStatus(Plugin sourcePlugin, Player player) {
        requireMainThread("clearStatus");
        if (sourcePlugin == null || player == null) {
            return ApiWriteResult.failure("nickname.invalid_source");
        }
        return toWriteResult(nicknames.clearExternalStatus(player, sourcePlugin.getName()));
    }

    @Override
    public ApiWriteResult clearStatus(Plugin sourcePlugin, UUID ownerUuid) {
        requireMainThread("clearStatus");
        if (sourcePlugin == null || ownerUuid == null) {
            return ApiWriteResult.failure("nickname.invalid_source");
        }
        return toWriteResult(nicknames.clearExternalStatus(ownerUuid, sourcePlugin.getName()));
    }

    private NicknamePlayerView toView(NicknameProfile profile) {
        Player online = Bukkit.getPlayer(profile.ownerUuid());
        String minecraftName = online == null ? nullToEmpty(profile.lastKnownMinecraftName()) : online.getName();
        return new NicknamePlayerView(
                profile.ownerUuid(),
                minecraftName,
                profile.nicknameRaw(),
                profile.prefixRaw(),
                profile.statusRaw(),
                profile.effectivePrefixRaw(),
                profile.effectiveStatusRaw()
        );
    }

    private NicknamePlayerView toOnlineView(Player player) {
        return new NicknamePlayerView(
                player.getUniqueId(),
                player.getName(),
                null,
                null,
                null,
                null,
                null
        );
    }

    private static void requireMainThread(String operation) {
        MainThreadGuard.requireMainThread("BBNickNamesApi." + operation);
    }

    private static BBNickNamesResolveResult.Status toApiStatus(NicknameResolveResult.Status status) {
        return switch (status) {
            case FOUND -> BBNickNamesResolveResult.Status.FOUND;
            case NOT_FOUND -> BBNickNamesResolveResult.Status.NOT_FOUND;
            case AMBIGUOUS -> BBNickNamesResolveResult.Status.AMBIGUOUS;
        };
    }

    private static ApiWriteResult toWriteResult(NicknameApplicationService.Result result) {
        return result.success() ? ApiWriteResult.ok() : ApiWriteResult.failure(result.key());
    }

    private String completionName(BBNickNamesSearchResult result) {
        return result.nicknameRaw() == null || result.nicknameRaw().isBlank()
                ? nullToEmpty(result.minecraftName())
                : CompletionNormalizer.normalize(result.nicknameRaw());
    }

    private static String nullToEmpty(String value) {
        return value == null ? "" : value;
    }
}
