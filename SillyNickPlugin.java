package com.silly.nick;

import net.kyori.adventure.text.minimessage.MiniMessage;
import org.bukkit.Bukkit;
import org.bukkit.command.CommandSender;
import org.bukkit.entity.Player;
import net.kyori.adventure.text.Component;
import org.bukkit.event.EventHandler;
import org.bukkit.event.EventPriority;
import org.bukkit.event.Listener;
import org.bukkit.event.player.PlayerJoinEvent;
import org.bukkit.event.player.PlayerQuitEvent;
import org.bukkit.plugin.java.JavaPlugin;

public final class SillyNickPlugin extends JavaPlugin implements Listener {
    private static final MiniMessage MM = MiniMessage.miniMessage();
    private NickManager nicks;
    private SkinFetcher skins;
    private TabHook tab;

    @Override
    public void onEnable() {
        saveDefaultConfig();
        tab = new TabHook(this);
        nicks = new NickManager(this);
        skins = new SkinFetcher(this);
        nicks.load();

        getServer().getPluginManager().registerEvents(this, this);
        NickCommands cmds = new NickCommands(this);
        for (String c : new String[]{"nick", "skin", "realname", "sillynick", "identity", "joinmsg", "quitmsg"}) {
            var pc = getCommand(c);
            if (pc != null) { pc.setExecutor(cmds); pc.setTabCompleter(cmds); }
        }
        if (Bukkit.getPluginManager().getPlugin("PlaceholderAPI") != null) new PapiExpansion(this).register();

        Bukkit.getScheduler().runTaskTimer(this, () -> nicks.sweep(), 100L, 100L);
        for (Player p : Bukkit.getOnlinePlayers()) nicks.onJoin(p); // /reload safety
    }

    @Override
    public void onDisable() { if (nicks != null) nicks.save(); }

    public void reload() {
        reloadConfig();
        nicks.load();
        for (Player p : Bukkit.getOnlinePlayers()) { nicks.onJoin(p); }
    }

    @EventHandler(priority = EventPriority.LOWEST)
    public void onJoin(PlayerJoinEvent e) { nicks.onJoin(e.getPlayer()); }

    @EventHandler(priority = EventPriority.HIGH)
    public void onJoinMessage(PlayerJoinEvent e) {
        Component c = nicks.message(e.getPlayer(), true);
        if (c != null) e.joinMessage(c == NickManager.NONE ? null : c);
    }

    @EventHandler(priority = EventPriority.HIGH)
    public void onQuitMessage(PlayerQuitEvent e) {
        Component c = nicks.message(e.getPlayer(), false);
        if (c != null) e.quitMessage(c == NickManager.NONE ? null : c);
    }
    @EventHandler(priority = EventPriority.MONITOR)
    public void onQuit(PlayerQuitEvent e) { nicks.onQuit(e.getPlayer()); }

    public NickManager nicks() { return nicks; }
    public SkinFetcher skins() { return skins; }
    public TabHook tab() { return tab; }

    public String msg(String key, String... pairs) {
        String s = getConfig().getString("messages." + key, key);
        for (int i = 0; i + 1 < pairs.length; i += 2) s = s.replace("{" + pairs[i] + "}", pairs[i + 1]);
        return s;
    }

    public void send(CommandSender to, String mini) {
        to.sendMessage(MM.deserialize(getConfig().getString("messages.prefix", "") + mini));
    }

    public static String esc(String s) { return MM.escapeTags(s); }
}
