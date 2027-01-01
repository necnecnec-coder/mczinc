package com.mczinc;

import net.kyori.adventure.title.Title;
import org.bukkit.Bukkit;
import org.bukkit.Location;
import org.bukkit.Material;
import org.bukkit.attribute.Attribute;
import org.bukkit.attribute.AttributeInstance;
import org.bukkit.entity.Player;
import org.bukkit.event.EventHandler;
import org.bukkit.event.EventPriority;
import org.bukkit.event.Listener;
import org.bukkit.event.entity.EntityDamageByEntityEvent;
import org.bukkit.event.entity.EntityDamageEvent;
import org.bukkit.event.entity.PlayerDeathEvent;
import org.bukkit.event.player.PlayerCommandPreprocessEvent;
import org.bukkit.event.player.PlayerMoveEvent;
import org.bukkit.event.player.PlayerQuitEvent;
import org.bukkit.event.player.PlayerRespawnEvent;
import org.bukkit.scheduler.BukkitRunnable;
import org.bukkit.scheduler.BukkitTask;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.UUID;

final class Duels implements Listener {
    private record Request(UUID from, long expires) {
    }

    private static final class Duel {
        final UUID a;
        final UUID b;
        boolean fighting;
        BukkitTask countdown;

        Duel(UUID a, UUID b) {
            this.a = a;
            this.b = b;
        }

        boolean has(UUID id) {
            return a.equals(id) || b.equals(id);
        }

        UUID other(UUID id) {
            return a.equals(id) ? b : a;
        }
    }

    private final MCZinc plugin;
    private final Map<UUID, Request> requests = new HashMap<>();
    private final Map<UUID, Location> respawns = new HashMap<>();
    private Duel duel;

    Duels(MCZinc plugin) {
        this.plugin = plugin;
    }

    boolean inDuel(Player p) {
        return duel != null && duel.has(p.getUniqueId());
    }

    void commands() {
        plugin.command("duello", (s, args) -> {
            if (!(s instanceof Player p) || !plugin.auth.loggedIn(p)) return;
            if (args.length != 1) {
                plugin.msg(p, "duello-kullanim");
                return;
            }
            switch (args[0].toLowerCase(Locale.ROOT)) {
                case "kabul" -> accept(p);
                case "red" -> deny(p);
                default -> invite(p, Bukkit.getPlayerExact(args[0]));
            }
        }, (s, a) -> {
            if (a.length != 1) return List.of();
            List<String> names = new ArrayList<>(List.of("kabul", "red"));
            Bukkit.getOnlinePlayers().forEach(o -> names.add(o.getName()));
            return names;
        });
    }

    private void invite(Player from, Player to) {
        if (to == null || !plugin.auth.loggedIn(to)) {
            plugin.msg(from, "oyuncu-yok");
        } else if (to.equals(from)) {
            plugin.msg(from, "duello-kendin");
        } else if (plugin.teams.teamOf(from) == null || plugin.teams.teamOf(to) == null) {
            plugin.msg(from, "takim-yok");
        } else if (plugin.getConfig().getBoolean("duello.sadece-rakip-takim", true)
                && plugin.teams.teamOf(from) == plugin.teams.teamOf(to)) {
            plugin.msg(from, "duello-ayni-takim");
        } else {
            long life = plugin.getConfig().getInt("duello.davet-suresi-saniye", 30) * 1000L;
            requests.put(to.getUniqueId(), new Request(from.getUniqueId(), System.currentTimeMillis() + life));
            plugin.msg(from, "duello-gonderildi", "oyuncu", to.getName());
            plugin.msg(to, "duello-davet", "oyuncu", from.getName());
        }
    }

    private void deny(Player p) {
        Request request = requests.remove(p.getUniqueId());
        if (request == null) {
            plugin.msg(p, "duello-davet-yok");
            return;
        }
        Player from = Bukkit.getPlayer(request.from());
        if (from != null) plugin.msg(from, "duello-reddedildi");
    }

    private Location arena(String key) {
        Location l = plugin.places.get(key);
        return l != null ? l : plugin.places.warp("duello");
    }

    private void accept(Player p) {
        Request request = requests.get(p.getUniqueId());
        if (request == null || request.expires() < System.currentTimeMillis()) {
            requests.remove(p.getUniqueId());
            plugin.msg(p, "duello-davet-yok");
            return;
        }
        Player from = Bukkit.getPlayer(request.from());
        Location first = arena("duello1");
        Location second = arena("duello2");
        if (from == null || !plugin.auth.loggedIn(from) || from.isDead() || p.isDead()) {
            plugin.msg(p, "duello-mesgul");
        } else if (first == null || second == null) {
            plugin.msg(p, "duello-alan-yok");
        } else if (duel != null) {
            plugin.msg(p, "duello-dolu");
        } else {
            requests.remove(p.getUniqueId());
            start(from, p, first, second);
        }
    }

    private void start(Player a, Player b, Location first, Location second) {
        duel = new Duel(a.getUniqueId(), b.getUniqueId());
        prepare(a, first);
        prepare(b, second);
        for (Player o : Bukkit.getOnlinePlayers()) {
            plugin.msg(o, "duello-basladi", "a", a.getName(), "b", b.getName());
        }
        Duel mine = duel;
        mine.countdown = new BukkitRunnable() {
            int left = plugin.getConfig().getInt("duello.geri-sayim-saniye", 5);

            @Override
            public void run() {
                for (Player p : new Player[]{a, b}) {
                    p.showTitle(Title.title(Text.c(left > 0 ? "<yellow>" + left : "<red><bold>DÖVÜŞ!"), Text.c("")));
                }
                if (left <= 0) {
                    mine.fighting = true;
                    cancel();
                }
                left--;
            }
        }.runTaskTimer(plugin, 0L, 20L);
    }

    private void prepare(Player p, Location arena) {
        p.closeInventory();
        p.leaveVehicle();
        plugin.data.get(p).returnLocation = Yml.loc(p.getLocation());
        plugin.data.save(true);
        heal(p);
        p.teleport(arena);
    }

    private static void heal(Player p) {
        AttributeInstance max = p.getAttribute(Attribute.MAX_HEALTH);
        if (max != null && !p.isDead()) p.setHealth(max.getValue());
        p.setFoodLevel(20);
        p.setSaturation(10);
        p.setFireTicks(0);
        p.setFallDistance(0);
    }

    /** Sunucu duello ortasinda kapandiysa oyuncuyu eski yerine gonderir. */
    void restore(Player p) {
        Data.Profile profile = plugin.data.get(p);
        if (profile.returnLocation == null || inDuel(p)) return;
        Location back = Yml.loc(profile.returnLocation);
        if (back != null && !p.teleport(back)) return;
        profile.returnLocation = null;
        plugin.data.dirty();
    }

    private void end(UUID loserId) {
        Duel done = duel;
        if (done == null) return;
        duel = null;
        if (done.countdown != null) done.countdown.cancel();
        Player loser = Bukkit.getPlayer(loserId);
        Player winner = Bukkit.getPlayer(done.other(loserId));
        for (Player p : new Player[]{loser, winner}) {
            if (p == null) continue;
            if (p.isDead()) {
                Location back = Yml.loc(plugin.data.get(p).returnLocation);
                if (back != null) respawns.put(p.getUniqueId(), back);
                plugin.data.get(p).returnLocation = null;
            } else {
                heal(p);
                restore(p);
            }
        }
        if (winner == null || loser == null) return;
        double prize = plugin.getConfig().getDouble("duello.kazanan-odulu");
        if (prize > 0) plugin.economy.add(plugin.data.get(winner), prize);
        for (Player o : Bukkit.getOnlinePlayers()) {
            plugin.msg(o, "duello-kazandi", "a", winner.getName(), "b", loser.getName());
        }
    }

    void shutdown() {
        if (duel == null) return;
        Duel done = duel;
        duel = null;
        for (UUID id : new UUID[]{done.a, done.b}) {
            Player p = Bukkit.getPlayer(id);
            if (p != null) restore(p);
        }
    }

    @EventHandler(priority = EventPriority.HIGHEST, ignoreCancelled = true)
    public void onDamage(EntityDamageEvent e) {
        if (duel == null || !(e.getEntity() instanceof Player victim) || !duel.has(victim.getUniqueId())) return;
        if (!duel.fighting) {
            e.setCancelled(true);
            return;
        }
        if (e instanceof EntityDamageByEntityEvent by) {
            Player attacker = Teams.attacker(by.getDamager());
            if (attacker != null && !duel.has(attacker.getUniqueId())) {
                e.setCancelled(true);
                return;
            }
        }
        boolean totem = victim.getInventory().getItemInMainHand().getType() == Material.TOTEM_OF_UNDYING
                || victim.getInventory().getItemInOffHand().getType() == Material.TOTEM_OF_UNDYING;
        if (!totem && e.getFinalDamage() >= victim.getHealth()) {
            // Olum ekrani ve esya kaybi olmadan duello biter
            e.setCancelled(true);
            end(victim.getUniqueId());
        }
    }

    @EventHandler(priority = EventPriority.HIGH)
    public void onDeath(PlayerDeathEvent e) {
        if (!inDuel(e.getEntity())) return;
        e.setKeepInventory(true);
        e.setKeepLevel(true);
        e.getDrops().clear();
        e.setDroppedExp(0);
        end(e.getEntity().getUniqueId());
    }

    @EventHandler(priority = EventPriority.HIGHEST)
    public void onRespawn(PlayerRespawnEvent e) {
        Location back = respawns.remove(e.getPlayer().getUniqueId());
        if (back != null) e.setRespawnLocation(back);
    }

    @EventHandler(priority = EventPriority.LOW)
    public void onQuit(PlayerQuitEvent e) {
        requests.remove(e.getPlayer().getUniqueId());
        if (inDuel(e.getPlayer())) end(e.getPlayer().getUniqueId());
    }

    @EventHandler(ignoreCancelled = true)
    public void onMove(PlayerMoveEvent e) {
        if (duel == null || duel.fighting || !inDuel(e.getPlayer()) || !e.hasChangedPosition()) return;
        Location held = e.getFrom().clone();
        held.setYaw(e.getTo().getYaw());
        held.setPitch(e.getTo().getPitch());
        e.setTo(held);
    }

    @EventHandler(priority = EventPriority.LOW, ignoreCancelled = true)
    public void onCommand(PlayerCommandPreprocessEvent e) {
        if (!inDuel(e.getPlayer()) || plugin.isAdmin(e.getPlayer())) return;
        e.setCancelled(true);
        plugin.msg(e.getPlayer(), "duello-komut");
    }
}
