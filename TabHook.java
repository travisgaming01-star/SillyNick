package com.silly.nick;

import org.bukkit.Bukkit;
import org.bukkit.entity.Player;

import java.lang.reflect.Method;
import java.util.HashMap;
import java.util.Map;
import java.util.UUID;

/**
 * Talks to the TAB plugin through reflection so SillyNick compiles without TAB and survives TAB API changes.
 * It only replaces the NAME part (customtabname / customtagname), so TAB prefixes and suffixes are kept.
 */
public final class TabHook {
    private final SillyNickPlugin plugin;
    private Object api;
    private boolean warned;
    private final Map<UUID, Integer> applied = new HashMap<>(); // identity of the TabPlayer we applied to

    public TabHook(SillyNickPlugin plugin) {
        this.plugin = plugin;
        if (!plugin.getConfig().getBoolean("tab.integration", true)) return;
        if (Bukkit.getPluginManager().getPlugin("TAB") == null) return;
        try {
            api = Class.forName("me.neznamy.tab.api.TabAPI").getMethod("getInstance").invoke(null);
            plugin.getLogger().info("TAB found - nicknames will be applied to the tab list and name tags.");
        } catch (Throwable t) {
            plugin.getLogger().warning("TAB is installed but its API could not be reached: " + t);
        }
    }

    public boolean available() { return api != null; }

    /** @param nick legacy-coded string (&a, &#rrggbb) or null to reset. Returns true if TAB accepted it. */
    public boolean apply(Player p, String nick) {
        if (api == null) return false;
        try {
            Object tp = call(api, "getPlayer", p.getUniqueId());
            if (tp == null) return false; // TAB has not loaded this player yet
            boolean ok = false;
            Object tab = call(api, "getTabListFormatManager");
            if (tab != null) { call(tab, "setName", tp, nick); ok = true; }
            Object tag = call(api, "getNameTagManager");
            if (tag != null) {
                try { call(tag, "setName", tp, nick); } catch (NoSuchMethodError ignored) { /* only unlimited name tags support it */ }
            }
            applied.put(p.getUniqueId(), System.identityHashCode(tp));
            return ok;
        } catch (Throwable t) {
            if (!warned) { warned = true; plugin.getLogger().warning("TAB integration failed (is your TAB version 4.0 or newer?): " + t); }
            return false;
        }
    }

    /** True when TAB replaced its player object (e.g. after /tab reload), meaning our name must be re-applied. */
    public boolean stale(Player p) {
        if (api == null) return false;
        try {
            Object tp = call(api, "getPlayer", p.getUniqueId());
            Integer last = applied.get(p.getUniqueId());
            return tp != null && (last == null || last != System.identityHashCode(tp));
        } catch (Throwable t) { return false; }
    }

    public void forget(UUID id) { applied.remove(id); }

    private static Object call(Object target, String name, Object... args) throws Exception {
        for (Method m : target.getClass().getMethods()) {
            if (!m.getName().equals(name) || m.getParameterCount() != args.length) continue;
            Class<?>[] pt = m.getParameterTypes();
            boolean ok = true;
            for (int i = 0; i < pt.length; i++) if (args[i] != null && !pt[i].isInstance(args[i])) { ok = false; break; }
            if (!ok) continue;
            m.setAccessible(true);
            try { return m.invoke(target, args); }
            catch (java.lang.reflect.InvocationTargetException e) { throw e.getCause() instanceof Exception ex ? ex : e; }
        }
        throw new NoSuchMethodError(name);
    }
}
