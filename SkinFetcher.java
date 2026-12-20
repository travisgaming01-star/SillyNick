package com.silly.nick;

import com.destroystokyo.paper.profile.PlayerProfile;
import com.destroystokyo.paper.profile.ProfileProperty;
import org.bukkit.Bukkit;

import java.util.Locale;
import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;
import java.util.function.Consumer;

/** Looks up a player's skin by name (async, cached). Uses Paper's own profile completion, so no HTTP code needed. */
public final class SkinFetcher {
    public record Skin(String value, String signature, long fetchedAt) {}

    private final SillyNickPlugin plugin;
    private final Map<String, Skin> cache = new ConcurrentHashMap<>();

    public SkinFetcher(SillyNickPlugin plugin) { this.plugin = plugin; }

    /** Callback runs on the main thread; null means "not found". */
    public void fetch(String name, Consumer<Skin> done) {
        String key = name.toLowerCase(Locale.ROOT);
        long ttl = plugin.getConfig().getInt("skin.cache-minutes", 15) * 60_000L;
        Skin hit = cache.get(key);
        if (hit != null && System.currentTimeMillis() - hit.fetchedAt() < ttl) { done.accept(hit); return; }

        Bukkit.getScheduler().runTaskAsynchronously(plugin, () -> {
            Skin result = null;
            try {
                PlayerProfile prof = Bukkit.createProfile(name);
                if (prof.complete(true)) {
                    for (ProfileProperty pp : prof.getProperties()) {
                        if (pp.getName().equals("textures") && pp.isSigned()) { result = new Skin(pp.getValue(), pp.getSignature(), System.currentTimeMillis()); break; }
                    }
                }
            } catch (Exception e) { plugin.getLogger().warning("Skin lookup for " + name + " failed: " + e.getMessage()); }
            final Skin r = result;
            if (r != null) cache.put(key, r);
            Bukkit.getScheduler().runTask(plugin, () -> done.accept(r));
        });
    }
}
