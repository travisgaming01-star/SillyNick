package com.silly.nick;

import org.bukkit.Bukkit;
import org.bukkit.command.Command;
import org.bukkit.command.CommandSender;
import org.bukkit.command.TabExecutor;
import org.bukkit.entity.Player;

import java.util.*;

public final class NickCommands implements TabExecutor {
    private final SillyNickPlugin plugin;

    public NickCommands(SillyNickPlugin plugin) { this.plugin = plugin; }

    private static boolean off(String s) { return s.equalsIgnoreCase("off") || s.equalsIgnoreCase("reset") || s.equalsIgnoreCase("clear"); }

    private Player resolve(CommandSender s, String name) {
        Player p = Bukkit.getPlayerExact(name);
        if (p == null) plugin.send(s, plugin.msg("player-not-found"));
        return p;
    }

    @Override
    public boolean onCommand(CommandSender sender, Command cmd, String label, String[] a) {
        switch (cmd.getName().toLowerCase(Locale.ROOT)) {
            case "nick" -> nick(sender, a);
            case "skin" -> skin(sender, a);
            case "realname" -> realname(sender, a);
            case "identity" -> identity(sender, a);
            case "joinmsg" -> message(sender, a, true);
            case "quitmsg" -> message(sender, a, false);
            case "sillynick" -> {
                if (a.length > 0 && a[0].equalsIgnoreCase("reload")) { plugin.reload(); plugin.send(sender, "<green>Reloaded."); }
                else plugin.send(sender, "<gray>/sillynick reload");
            }
        }
        return true;
    }

    // ------------------------------------------------------------------ /nick

    private void nick(CommandSender s, String[] a) {
        if (a.length == 0) { plugin.send(s, "<gray>Usage: <white>/nick <name|off></white> or <white>/nick <player> <name|off></white>"); return; }
        Player target;
        String value;
        if (a.length >= 2) {
            if (!s.hasPermission("sillynick.nick.others")) { plugin.send(s, plugin.msg("no-permission")); return; }
            target = resolve(s, a[0]);
            if (target == null) return;
            value = String.join(" ", Arrays.copyOfRange(a, 1, a.length));
        } else {
            if (!(s instanceof Player p)) { plugin.send(s, "<red>Console must specify a player."); return; }
            target = p;
            value = a[0];
        }
        boolean self = s instanceof Player sp && sp.getUniqueId().equals(target.getUniqueId());
        if (self) {
            long left = plugin.nicks().cooldownLeft(target);
            if (left > 0) { plugin.send(s, plugin.msg("cooldown", "seconds", String.valueOf(left))); return; }
        }

        if (off(value)) {
            plugin.nicks().clearNick(target);
            if (self) { plugin.send(s, plugin.msg("nick-off")); plugin.nicks().touchCooldown(target); }
            else { plugin.send(s, plugin.msg("nick-off-other", "player", target.getName())); plugin.send(target, plugin.msg("nick-off")); }
            log(s, target.getName() + " nickname removed");
            return;
        }
        String[] out = new String[1];
        String err = plugin.nicks().validate(s, target, value, out);
        if (err != null) { plugin.send(s, err); return; }
        plugin.nicks().setNick(target, out[0]);
        String shown = SillyNickPlugin.esc(NickManager.plain(out[0]));
        if (self) { plugin.send(s, plugin.msg("nick-set", "nick", shown)); plugin.nicks().touchCooldown(target); }
        else { plugin.send(s, plugin.msg("nick-set-other", "player", target.getName(), "nick", shown)); plugin.send(target, plugin.msg("nick-set", "nick", shown)); }
        log(s, target.getName() + " nicked as '" + NickManager.plain(out[0]) + "'");
    }

    // ------------------------------------------------------------------ /skin

    private void skin(CommandSender s, String[] a) {
        if (a.length == 0) { plugin.send(s, "<gray>Usage: <white>/skin <player-name|off></white> or <white>/skin <player> <skin|off></white>"); return; }
        Player target;
        String value;
        if (a.length >= 2) {
            if (!s.hasPermission("sillynick.skin.others")) { plugin.send(s, plugin.msg("no-permission")); return; }
            target = resolve(s, a[0]);
            if (target == null) return;
            value = a[1];
        } else {
            if (!(s instanceof Player p)) { plugin.send(s, "<red>Console must specify a player."); return; }
            target = p;
            value = a[0];
        }
        if (off(value)) {
            plugin.nicks().resetSkin(target);
            plugin.send(target, plugin.msg("skin-off"));
            if (target != s) plugin.send(s, plugin.msg("skin-off"));
            return;
        }
        if (!value.matches("[A-Za-z0-9_]{1,16}")) { plugin.send(s, "<red>Skin names are 1-16 letters, numbers or underscores."); return; }
        plugin.send(s, plugin.msg("skin-fetching"));
        plugin.skins().fetch(value, skin -> {
            if (!target.isOnline()) return;
            if (skin == null) { plugin.send(s, plugin.msg("skin-failed", "skin", SillyNickPlugin.esc(value))); return; }
            plugin.nicks().setSkin(target, value, skin.value(), skin.signature());
            plugin.send(target, plugin.msg("skin-set", "skin", SillyNickPlugin.esc(value)));
            if (target != s) plugin.send(s, plugin.msg("skin-set", "skin", SillyNickPlugin.esc(value)));
            log(s, target.getName() + " skin set to " + value);
        });
    }

    // ------------------------------------------------------------------ /identity /joinmsg /quitmsg

    /** One command to become someone: nick + skin + join/quit messages. */
    private void identity(CommandSender s, String[] a) {
        if (a.length == 0) { plugin.send(s, "<gray>Usage: <white>/identity <name></white> | <white>/identity off</white> | <white>/identity <player> <name|off></white>"); return; }
        Player target;
        String value;
        if (a.length >= 2) {
            if (!s.hasPermission("sillynick.nick.others")) { plugin.send(s, plugin.msg("no-permission")); return; }
            target = resolve(s, a[0]);
            if (target == null) return;
            value = a[1];
        } else {
            if (!(s instanceof Player p)) { plugin.send(s, "<red>Console must specify a player."); return; }
            target = p;
            value = a[0];
        }
        if (off(value)) {
            plugin.nicks().clearIdentity(target);
            plugin.send(target, "<gray>Your identity was reset to <white>" + target.getName() + "</white>.");
            if (target != s) plugin.send(s, "<gray>Reset identity of " + target.getName() + ".");
            return;
        }
        if (!value.matches("[A-Za-z0-9_]{1,16}")) { plugin.send(s, "<red>Identity names are 1-16 letters, numbers or underscores."); return; }
        plugin.send(s, plugin.msg("skin-fetching"));
        plugin.skins().fetch(value, skin -> {
            if (!target.isOnline()) return;
            if (skin == null) { plugin.send(s, plugin.msg("skin-failed", "skin", SillyNickPlugin.esc(value))); return; }
            plugin.nicks().setNick(target, value);                       // chat, tab list, TAB, name tag via TAB
            plugin.nicks().setSkin(target, value, skin.value(), skin.signature());
            plugin.nicks().setJoinMsg(target.getUniqueId(), null);       // default messages now use the nick
            plugin.nicks().setQuitMsg(target.getUniqueId(), null);
            plugin.send(target, "<gray>You are now <white>" + SillyNickPlugin.esc(value) + "</white>: nick, skin and join/leave messages.");
            if (target != s) plugin.send(s, "<gray>" + target.getName() + " is now " + SillyNickPlugin.esc(value) + ".");
            log(s, target.getName() + " identity set to " + value);
        });
    }

    private void message(CommandSender s, String[] a, boolean join) {
        if (!(s instanceof Player p)) { plugin.send(s, "<red>Players only."); return; }
        if (a.length == 0) {
            plugin.send(s, "<gray>Usage: <white>/" + (join ? "joinmsg" : "quitmsg") + " <text|none|off></white> <dark_gray>- use {nick} and {name}; 'none' hides it, 'off' restores default");
            return;
        }
        String text = String.join(" ", a);
        String store = off(text) ? null : text;
        if (join) plugin.nicks().setJoinMsg(p.getUniqueId(), store); else plugin.nicks().setQuitMsg(p.getUniqueId(), store);
        plugin.send(s, store == null ? "<gray>Default message restored." : "<gray>Message set.");
    }

    // ------------------------------------------------------------------ /realname

    private void realname(CommandSender s, String[] a) {
        if (a.length != 1) { plugin.send(s, "<gray>Usage: <white>/realname <nick></white>"); return; }
        Player p = plugin.nicks().findByNick(a[0]);
        if (p == null) p = Bukkit.getPlayerExact(a[0]);
        if (p == null) { plugin.send(s, plugin.msg("player-not-found")); return; }
        plugin.send(s, "<white>" + SillyNickPlugin.esc(a[0]) + "</white> <gray>is really <white>" + p.getName() + "</white>.");
    }

    private void log(CommandSender by, String what) {
        if (plugin.getConfig().getBoolean("log-changes", true)) plugin.getLogger().info("[" + by.getName() + "] " + what);
    }

    @Override
    public List<String> onTabComplete(CommandSender s, Command cmd, String label, String[] a) {
        String n = cmd.getName().toLowerCase(Locale.ROOT);
        List<String> out = new ArrayList<>();
        if (a.length == 1) {
            if (n.equals("nick") || n.equals("skin") || n.equals("identity") || n.equals("joinmsg") || n.equals("quitmsg")) out.add("off");
            if (n.equals("joinmsg") || n.equals("quitmsg")) out.add("none");
            if ((n.equals("nick") && s.hasPermission("sillynick.nick.others")) || (n.equals("skin") && s.hasPermission("sillynick.skin.others"))
                    || n.equals("realname")) for (Player p : Bukkit.getOnlinePlayers()) out.add(p.getName());
            if (n.equals("sillynick")) out.add("reload");
        } else if (a.length == 2 && n.equals("skin")) out.add("off");
        String last = a[a.length - 1].toLowerCase(Locale.ROOT);
        out.removeIf(x -> !x.toLowerCase(Locale.ROOT).startsWith(last));
        return out;
    }
}
