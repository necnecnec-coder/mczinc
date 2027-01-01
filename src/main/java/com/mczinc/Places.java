package com.mczinc;

import org.bukkit.Bukkit;
import org.bukkit.Location;
import org.bukkit.World;
import org.bukkit.WorldCreator;
import org.bukkit.WorldType;
import org.bukkit.configuration.ConfigurationSection;
import org.bukkit.configuration.file.YamlConfiguration;
import org.bukkit.entity.Player;
import org.bukkit.event.EventHandler;
import org.bukkit.event.Listener;
import org.bukkit.event.entity.EntityDamageEvent;
import org.bukkit.event.player.PlayerMoveEvent;
import org.bukkit.event.player.PlayerQuitEvent;
import org.bukkit.scheduler.BukkitTask;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.UUID;

/** Lobi, takim merkezleri, duello noktalari, warplar ve ek dunyalar. */
final class Places implements Listener {
    static final List<String> WORLD_TYPES = List.of("normal", "duz", "nether", "end");

    private final MCZinc plugin;
    private final YamlConfiguration yml;
    private final Map<UUID, BukkitTask> pending = new HashMap<>();

    Places(MCZinc plugin) {
        this.plugin = plugin;
        this.yml = Yml.load(plugin, "places.yml");
        ConfigurationSection worlds = yml.getConfigurationSection("worlds");
        if (worlds != null) {
            for (String name : worlds.getKeys(false)) load(name, worlds.getString(name, "normal"));
        }
    }

    private void save() {
        Yml.save(plugin, "places.yml", yml);
    }

    Location get(String key) {
        return Yml.loc(yml.getString("points." + key));
    }

    boolean has(String key) {
        return get(key) != null;
    }

    void set(String key, Location location) {
        yml.set("points." + key, location == null ? null : Yml.loc(location));
        save();
    }

    List<String> warps() {
        ConfigurationSection s = yml.getConfigurationSection("warps");
        return s == null ? List.of() : new ArrayList<>(s.getKeys(false));
    }

    Location warp(String name) {
        return Yml.loc(yml.getString("warps." + name.toLowerCase(Locale.ROOT)));
    }

    boolean setWarp(String name, Location location) {
        String id = name.toLowerCase(Locale.ROOT);
        if (!id.matches("[a-z0-9_-]{1,24}")) return false;
        yml.set("warps." + id, location == null ? null : Yml.loc(location));
        save();
        return true;
    }

    private World load(String name, String type) {
        WorldCreator creator = new WorldCreator(name);
        switch (type) {
            case "duz" -> creator.type(WorldType.FLAT);
            case "nether" -> creator.environment(World.Environment.NETHER);
            case "end" -> creator.environment(World.Environment.THE_END);
            default -> creator.environment(World.Environment.NORMAL);
        }
        return creator.createWorld();
    }

    /** Yeni dunya olusturur veya var olan klasoru yukler. */
    World createWorld(String name, String type) {
        if (!name.matches("[A-Za-z0-9_-]{1,32}") || !WORLD_TYPES.contains(type)) return null;
        World world = Bukkit.getWorld(name);
        if (world != null) return world;
        world = load(name, type);
        if (world != null) {
            yml.set("worlds." + name, type);
            save();
        }
        return world;
    }

    void teleport(Player p, Location to) {
        cancel(p, false);
        int seconds = plugin.getConfig().getInt("isinlanma.bekleme-saniye", 3);
        if (seconds <= 0 || plugin.isAdmin(p)) {
            p.teleport(to);
            return;
        }
        plugin.msg(p, "isinlaniyor", "n", seconds);
        pending.put(p.getUniqueId(), Bukkit.getScheduler().runTaskLater(plugin, () -> {
            pending.remove(p.getUniqueId());
            if (p.isOnline() && !plugin.duels.inDuel(p)) p.teleport(to);
        }, seconds * 20L));
    }

    private void cancel(Player p, boolean tell) {
        BukkitTask task = pending.remove(p.getUniqueId());
        if (task == null) return;
        task.cancel();
        if (tell) plugin.msg(p, "isinlanma-iptal");
    }

    @EventHandler
    public void onMove(PlayerMoveEvent e) {
        if (!pending.isEmpty() && e.hasChangedBlock()) cancel(e.getPlayer(), true);
    }

    @EventHandler(ignoreCancelled = true)
    public void onDamage(EntityDamageEvent e) {
        if (e.getEntity() instanceof Player p) cancel(p, true);
    }

    @EventHandler
    public void onQuit(PlayerQuitEvent e) {
        cancel(e.getPlayer(), false);
    }

    void commands() {
        plugin.command("warp", (s, args) -> {
            if (!(s instanceof Player p) || !plugin.auth.loggedIn(p)) return;
            Location to = args.length == 1 ? warp(args[0]) : null;
            if (to == null) plugin.msg(p, "warp-yok", "liste", String.join(", ", warps()));
            else teleport(p, to);
        }, (s, a) -> a.length == 1 ? warps() : List.of());

        plugin.playerCommand("setwarp", (p, args) -> {
            if (args.length == 1 && setWarp(args[0], p.getLocation())) plugin.msg(p, "warp-ayarlandi", "isim", args[0]);
            else plugin.say(p, "<red>Kullanım: /setwarp <isim> (harf, rakam, _ -)");
        });

        plugin.command("delwarp", (s, args) -> {
            if (args.length == 1 && warp(args[0]) != null && setWarp(args[0], null)) {
                plugin.msg(s, "warp-silindi", "isim", args[0]);
            } else {
                plugin.msg(s, "warp-yok", "liste", String.join(", ", warps()));
            }
        }, (s, a) -> warps());

        plugin.playerCommand("spawn", (p, args) -> {
            Location lobby = get("lobi");
            if (lobby == null) plugin.msg(p, "lobi-yok");
            else teleport(p, lobby);
        });
    }
}
