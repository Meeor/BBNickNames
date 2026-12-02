package kr.meeor.nickname.api;

import org.bukkit.entity.Player;
import org.bukkit.plugin.Plugin;

import java.util.List;
import java.util.Optional;
import java.util.UUID;

/**
 * Public Paper API for BBNickNames. All methods must be called from the Bukkit main thread.
 */
public interface BBNickNamesApi {
    Optional<NicknamePlayerView> findByUuid(UUID ownerUuid);

    BBNickNamesResolveResult resolvePlayer(String query);

    List<BBNickNamesSearchResult> searchPlayers(String query, int limit);

    List<String> completePlayerNames(String query, int limit);

    List<String> completeTabListNames(String query, int limit);

    List<String> getNicknameSuggestions();

    List<String> getNicknameDisplaySuggestions();

    BBNickNamesResolveResult resolveByNickname(String query);

    Optional<String> getNickname(UUID ownerUuid);

    Optional<String> getPrefix(UUID ownerUuid);

    Optional<String> getEffectivePrefix(UUID ownerUuid);

    ApiWriteResult setPrefix(Plugin sourcePlugin, Player player, String raw);

    ApiWriteResult setPrefix(Plugin sourcePlugin, UUID ownerUuid, String raw);

    ApiWriteResult clearPrefix(Plugin sourcePlugin, Player player);

    ApiWriteResult clearPrefix(Plugin sourcePlugin, UUID ownerUuid);

    ApiWriteResult setStatus(Plugin sourcePlugin, Player player, String raw);

    ApiWriteResult setStatus(Plugin sourcePlugin, UUID ownerUuid, String raw);

    ApiWriteResult clearStatus(Plugin sourcePlugin, Player player);

    ApiWriteResult clearStatus(Plugin sourcePlugin, UUID ownerUuid);
}
