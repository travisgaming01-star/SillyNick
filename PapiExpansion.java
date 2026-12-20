package com.silly.nick;

import me.clip.placeholderapi.expansion.PlaceholderExpansion;
import org.bukkit.OfflinePlayer;
import org.bukkit.entity.Player;
import org.jetbrains.annotations.NotNull;

/**
 * %sillynick_name% (nick, or real name if none), %sillynick_real%, %sillynick_nick% (nick or empty).
 * Lets TAB users write e.g.  customtabname: "%sillynick_name%"  if they prefer config over the API hook.
 */
public final class PapiExpansion extends PlaceholderExpansion {
    private final SillyNickPlugin plugin;

    public PapiExpansion(SillyNickPlugin plugin) { this.plugin = plugin; }

    @Override public @NotNull String getIdentifier() { return "sillynick"; }
    @Override public @NotNull String getAuthor() { return "Silly"; }
    @Override public @NotNull String getVersion() { return plugin.getPluginMeta().getVersion(); }
    @Override public boolean persist() { return true; }

    @Override
    public String onRequest(OfflinePlayer player, @NotNull String params) {
        if (player == null) return "";
        NickManager.Data d = plugin.nicks().data(player.getUniqueId());
        String real = player.getName() == null ? "" : player.getName();
        return switch (params.toLowerCase()) {
            case "name" -> d != null && d.nick != null ? d.nick.replace('&', '\u00a7') : real;
            case "nick" -> d != null && d.nick != null ? d.nick.replace('&', '\u00a7') : "";
            case "real" -> real;
            default -> null;
        };
    }
}
