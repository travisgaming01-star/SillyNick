package com.silly.nick;

import net.kyori.adventure.text.Component;
import net.kyori.adventure.text.serializer.legacy.LegacyComponentSerializer;
import net.kyori.adventure.text.serializer.plain.PlainTextComponentSerializer;
import com.destroystokyo.paper.profile.PlayerProfile;
import com.destroystokyo.paper.profile.ProfileProperty;
import org.bukkit.Bukkit;
import org.bukkit.OfflinePlayer;
import org.bukkit.command.CommandSender;
import org.bukkit.configuration.file.YamlConfiguration;
import org.bukkit.entity.Player;

import java.io.File;
import java.io.IOException;
import java.util.*;
import java.util.regex.Pattern;

public final class NickManager {
    public static final class Data {
        public String nick;                       // raw, with & colour codes
        public String skinName, skinValue, skinSig;
        public String joinMsg, quitMsg;          // custom join/quit message templates (null = default)
    }

    private static final LegacyComponentSerializer LEGACY = LegacyComponentSerializer.builder().character('&').hexColors().build();
    private static final Pattern CODES = Pattern.compile("(?i)&#[0-9a-f]{6}|&[0-9a-fk-or]");

    private final SillyNickPlugin plugin;
    private final File file;
    private final Map<UUID, Data> data = new HashMap<>();
    private final Map<UUID, ProfileProperty> originalSkin = new HashMap<>();
    private final Map<UUID, Long> lastChange = new HashMap<>();

    public NickManager(SillyNickPlugin plugin) {
        this.plugin = plugin;
        this.file = new File(plugin.getDataFolder(), "data.yml");
    }

    // ------------------------------------------------------------------ storage

    public void load() {
        data.clear();
        YamlConfiguration y = YamlConfiguration.loadConfiguration(file);
        var root = y.getConfigurationSection("players");
        if (root == null) return;
        for (String k : root.getKeys(false)) {
            try {
                Data d = new Data();
                var s = root.getConfigurationSection(k);
                d.nick = s.getString("nick");
                d.skinName = s.getString("skin-name");
                d.skinValue = s.getString("skin-value");
                d.skinSig = s.getString("skin-signature");
                d.joinMsg = s.getString("join-message");
                d.quitMsg = s.getString("quit-message");
                data.put(UUID.fromString(k), d);
            } catch (IllegalArgumentException ignored) { }
        }
    }

    public void save() {
        YamlConfiguration y = new YamlConfiguration();
        data.forEach((id, d) -> {
            if (d.nick == null && d.skinValue == null && d.joinMsg == null && d.quitMsg == null) return;
            String p = "players." + id + ".";
            y.set(p + "nick", d.nick);
            y.set(p + "skin-name", d.skinName);
            y.set(p + "skin-value", d.skinValue);
            y.set(p + "skin-signature", d.skinSig);
            y.set(p + "join-message", d.joinMsg);
            y.set(p + "quit-message", d.quitMsg);
        });
        try { y.save(file); } catch (IOException e) { plugin.getLogger().warning("Could not save data.yml: " + e.getMessage()); }
    }

    public Data data(UUID id) { return data.get(id); }
    private Data dataFor(UUID id) { return data.computeIfAbsent(id, k -> new Data()); }

    // ------------------------------------------------------------------ text helpers

    public static String strip(String raw) { return CODES.matcher(raw).replaceAll(""); }
    public static String plain(String raw) { return PlainTextComponentSerializer.plainText().serialize(LEGACY.deserialize(raw)); }

    public Component component(String raw) {
        String prefix = plugin.getConfig().getString("nick.prefix", "");
        return LEGACY.deserialize(prefix + raw);
    }

    public String displayName(Player p) {
        Data d = data.get(p.getUniqueId());
        return d != null && d.nick != null ? plain(d.nick) : p.getName();
    }

    // ------------------------------------------------------------------ validation

    /** Returns an error message (MiniMessage) or null. Also returns the cleaned nick via out[0]. */
    public String validate(CommandSender setter, Player target, String raw, String[] out) {
        if (!setter.hasPermission("sillynick.nick.color")) raw = strip(raw);
        String plain = plain(raw).trim();
        out[0] = raw.trim();
        if (setter.hasPermission("sillynick.nick.bypass")) return null;

        var c = plugin.getConfig();
        int min = c.getInt("nick.min-length", 3), max = c.getInt("nick.max-length", 16);
        if (plain.length() < min || plain.length() > max) return "<red>Nicknames must be " + min + "-" + max + " characters (colours do not count).";
        if (!plain.matches(c.getString("nick.allowed-regex", "^[A-Za-z0-9_ ]+$"))) return "<red>That nickname contains characters that are not allowed.";
        String low = plain.toLowerCase(Locale.ROOT);
        for (String w : c.getStringList("nick.blocked-words")) if (!w.isBlank() && low.contains(w.toLowerCase(Locale.ROOT))) return "<red>That nickname is not allowed.";

        for (Player o : Bukkit.getOnlinePlayers()) {
            if (o.getUniqueId().equals(target.getUniqueId())) continue;
            if (o.getName().equalsIgnoreCase(plain) || displayName(o).equalsIgnoreCase(plain)) return "<red>Someone is already using that name.";
        }
        for (Map.Entry<UUID, Data> e : data.entrySet())
            if (!e.getKey().equals(target.getUniqueId()) && e.getValue().nick != null && plain(e.getValue().nick).equalsIgnoreCase(plain))
                return "<red>Someone is already using that name.";
        if (c.getBoolean("nick.block_real_names", c.getBoolean("nick.block-real-names", true))) {
            OfflinePlayer known = Bukkit.getOfflinePlayerIfCached(plain);
            if (known != null && !known.getUniqueId().equals(target.getUniqueId())) return "<red>That is a real player's name.";
        }
        return null;
    }

    public long cooldownLeft(Player p) {
        if (p.hasPermission("sillynick.nick.bypass")) return 0;
        long cd = plugin.getConfig().getInt("nick.cooldown-seconds", 10) * 1000L;
        long left = lastChange.getOrDefault(p.getUniqueId(), 0L) + cd - System.currentTimeMillis();
        return Math.max(0, (left + 999) / 1000);
    }

    public void touchCooldown(Player p) { lastChange.put(p.getUniqueId(), System.currentTimeMillis()); }

    // ------------------------------------------------------------------ join / quit messages

    /** Returned by {@link #message} when the message should be suppressed entirely. */
    public static final Component NONE = Component.text("none");

    public void setJoinMsg(UUID id, String tpl) { dataFor(id).joinMsg = tpl; save(); }
    public void setQuitMsg(UUID id, String tpl) { dataFor(id).quitMsg = tpl; save(); }

    /** null = leave the vanilla message alone, NONE = hide it, otherwise the replacement. */
    public Component message(Player p, boolean join) {
        Data d = data.get(p.getUniqueId());
        if (d == null) return null;
        String custom = join ? d.joinMsg : d.quitMsg;
        if (custom != null) return custom.equalsIgnoreCase("none") ? NONE : render(custom, p, d);
        if (d.nick != null && plugin.getConfig().getBoolean("join-messages.use-nick-by-default", true))
            return render(plugin.getConfig().getString(join ? "join-messages.default-join" : "join-messages.default-quit",
                    join ? "<yellow>{nick} joined the game" : "<yellow>{nick} left the game"), p, d);
        return null;
    }

    private Component render(String tpl, Player p, Data d) {
        String nickRaw = d.nick != null ? d.nick : p.getName();
        boolean mm = tpl.contains("<");
        String t = tpl.replace("{name}", p.getName())
                .replace("{nick}", mm ? net.kyori.adventure.text.minimessage.MiniMessage.miniMessage().escapeTags(plain(nickRaw)) : nickRaw);
        return mm ? net.kyori.adventure.text.minimessage.MiniMessage.miniMessage().deserialize(t) : LEGACY.deserialize(t);
    }

    /** Full identity: nick + skin + default join/quit messages. Wipes custom message overrides. */
    public void clearIdentity(Player p) {
        Data d = data.get(p.getUniqueId());
        if (d != null) { d.joinMsg = null; d.quitMsg = null; }
        clearNick(p);
        resetSkin(p);
    }

    // ------------------------------------------------------------------ nick

    public void setNick(Player p, String raw) {
        dataFor(p.getUniqueId()).nick = raw;
        save();
        applyNick(p);
    }

    public void clearNick(Player p) {
        Data d = data.get(p.getUniqueId());
        if (d != null) d.nick = null;
        save();
        applyNick(p);
    }

    /** Applies display name, vanilla tab name and TAB. Safe to call repeatedly. */
    public void applyNick(Player p) {
        Data d = data.get(p.getUniqueId());
        String nick = d == null ? null : d.nick;
        if (nick == null) { p.displayName(null); } else p.displayName(component(nick));
        boolean tab = plugin.tab().apply(p, nick);
        // Without TAB managing the list, use the vanilla tab name.
        p.playerListName(tab ? null : nick == null ? null : LEGACY.deserialize(nick));
    }

    // ------------------------------------------------------------------ skin

    public void rememberOriginal(Player p) {
        originalSkin.computeIfAbsent(p.getUniqueId(), k -> {
            for (ProfileProperty pp : p.getPlayerProfile().getProperties()) if (pp.getName().equals("textures")) return pp;
            return null;
        });
    }

    public void applySkin(Player p, String value, String sig) {
        PlayerProfile prof = p.getPlayerProfile();
        prof.removeProperty("textures");
        if (value != null) prof.setProperty(new ProfileProperty("textures", value, sig));
        p.setPlayerProfile(prof);
        if (plugin.getConfig().getBoolean("skin.refresh-others", true)) {
            for (Player o : Bukkit.getOnlinePlayers()) if (o != p) o.hidePlayer(plugin, p);
            Bukkit.getScheduler().runTaskLater(plugin, () -> {
                for (Player o : Bukkit.getOnlinePlayers()) if (o != p) o.showPlayer(plugin, p);
                applyNick(p); // TAB may have redrawn the entry; make sure the nick is still there
            }, 3L);
        }
    }

    public void setSkin(Player p, String name, String value, String sig) {
        Data d = dataFor(p.getUniqueId());
        d.skinName = name; d.skinValue = value; d.skinSig = sig;
        save();
        applySkin(p, value, sig);
    }

    public void resetSkin(Player p) {
        Data d = data.get(p.getUniqueId());
        if (d != null) { d.skinName = null; d.skinValue = null; d.skinSig = null; }
        save();
        ProfileProperty o = originalSkin.get(p.getUniqueId());
        applySkin(p, o == null ? null : o.getValue(), o == null ? null : o.getSignature());
    }

    // ------------------------------------------------------------------ lifecycle

    public void onJoin(Player p) {
        rememberOriginal(p);
        Data d = data.get(p.getUniqueId());
        if (d == null) return;
        // Apply the skin and nick immediately so nobody sees the real skin/name first...
        if (d.skinValue != null) {
            PlayerProfile prof = p.getPlayerProfile();
            prof.removeProperty("textures");
            prof.setProperty(new ProfileProperty("textures", d.skinValue, d.skinSig));
            p.setPlayerProfile(prof);
        }
        if (d.nick != null) p.displayName(component(d.nick));
        // ...then finish once TAB has loaded the player (the periodic sweep also catches late loads).
        Bukkit.getScheduler().runTaskLater(plugin, () -> {
            if (!p.isOnline()) return;
            if (d.skinValue != null) applySkin(p, d.skinValue, d.skinSig);
            applyNick(p);
        }, 20L);
    }

    public void onQuit(Player p) {
        originalSkin.remove(p.getUniqueId());
        plugin.tab().forget(p.getUniqueId());
    }

    /** Re-applies nicknames whenever TAB has rebuilt its player objects (/tab reload) or loaded late. */
    public void sweep() {
        for (Player p : Bukkit.getOnlinePlayers()) {
            Data d = data.get(p.getUniqueId());
            if (d != null && d.nick != null && plugin.tab().stale(p)) applyNick(p);
        }
    }

    public Player findByNick(String name) {
        for (Player o : Bukkit.getOnlinePlayers()) if (displayName(o).equalsIgnoreCase(name)) return o;
        return null;
    }
}
