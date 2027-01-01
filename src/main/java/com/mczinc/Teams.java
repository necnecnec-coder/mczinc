package com.mczinc;

import io.papermc.paper.chat.ChatRenderer;
import io.papermc.paper.event.player.AsyncChatEvent;
import net.kyori.adventure.text.Component;
import net.kyori.adventure.text.minimessage.tag.resolver.Placeholder;
import net.kyori.adventure.title.Title;
import org.bukkit.Bukkit;
import org.bukkit.GameMode;
import org.bukkit.Location;
import org.bukkit.Material;
import org.bukkit.Tag;
import org.bukkit.block.Banner;
import org.bukkit.block.Block;
import org.bukkit.block.BlockFace;
import org.bukkit.block.Container;
import org.bukkit.configuration.file.YamlConfiguration;
import org.bukkit.entity.AreaEffectCloud;
import org.bukkit.entity.Entity;
import org.bukkit.entity.Player;
import org.bukkit.entity.Projectile;
import org.bukkit.entity.TNTPrimed;
import org.bukkit.entity.Tameable;
import org.bukkit.event.EventHandler;
import org.bukkit.event.EventPriority;
import org.bukkit.event.Listener;
import org.bukkit.event.block.Action;
import org.bukkit.event.block.BlockBreakEvent;
import org.bukkit.event.block.BlockExplodeEvent;
import org.bukkit.event.block.BlockPlaceEvent;
import org.bukkit.event.entity.EntityDamageByEntityEvent;
import org.bukkit.event.entity.EntityExplodeEvent;
import org.bukkit.event.player.PlayerBucketEmptyEvent;
import org.bukkit.event.player.PlayerBucketFillEvent;
import org.bukkit.event.player.PlayerInteractEvent;
import org.bukkit.event.player.PlayerMoveEvent;
import org.bukkit.event.player.PlayerQuitEvent;
import org.bukkit.event.player.PlayerRespawnEvent;
import org.bukkit.event.player.PlayerTeleportEvent;
import org.bukkit.inventory.ItemStack;
import org.bukkit.inventory.meta.BannerMeta;
import org.bukkit.scoreboard.Scoreboard;

import java.time.Duration;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import java.util.concurrent.ConcurrentHashMap;

final class Teams implements Listener {
    private final MCZinc plugin;
    private final YamlConfiguration yml;
    /** Sohbet async oldugu icin isim satiri onceden hazirlanir. */
    private final Map<UUID, Head> chatHeads = new ConcurrentHashMap<>();

    private record Head(String prefix, String name) {
    }

    Teams(MCZinc plugin) {
        this.plugin = plugin;
        this.yml = Yml.load(plugin, "teams.yml");
        for (Team t : Team.values()) {
            if (!yml.contains(t.id + ".info")) {
                yml.set(t.id + ".info", List.of("<gray>" + t.title + " takımına katıl,",
                        "<gray>kendi tarafında güçlen ve", "<gray>rakip takımı yen!"));
            }
        }
    }

    private void save() {
        Yml.save(plugin, "teams.yml", yml);
    }

    // ---- bilgiler ----

    UUID leader(Team t) {
        String s = yml.getString(t.id + ".leader");
        return s == null ? null : UUID.fromString(s);
    }

    String leaderName(Team t) {
        Data.Profile p = plugin.data.get(leader(t));
        return p == null ? "yok" : p.name;
    }

    List<String> info(Team t) {
        return yml.getStringList(t.id + ".info");
    }

    void setInfo(Team t, List<String> lines) {
        yml.set(t.id + ".info", lines);
        save();
    }

    long memberCount(Team t) {
        return plugin.data.all().stream().filter(p -> p.team == t).count();
    }

    private long onlineCount(Team t) {
        return Bukkit.getOnlinePlayers().stream().filter(p -> teamOf(p) == t).count();
    }

    Team teamOf(Player p) {
        Data.Profile profile = plugin.data.get(p.getUniqueId());
        return profile == null ? null : profile.team;
    }

    boolean mustChoose(Player p) {
        return teamOf(p) == null && !p.hasPermission("mczinc.admin");
    }

    ItemStack flag(Team t) {
        ItemStack stored = yml.getItemStack(t.id + ".banner");
        return stored == null ? new ItemStack(t.banner) : stored.clone();
    }

    // ---- giris ve uygulama ----

    void afterLogin(Player p) {
        Data.Profile profile = plugin.data.get(p);
        apply(p);
        plugin.duels.restore(p);
        if (profile.team == null) {
            Location lobby = plugin.places.get("lobi");
            if (lobby != null) p.teleport(lobby);
            Bukkit.getScheduler().runTaskLater(plugin, () -> {
                if (p.isOnline() && teamOf(p) == null) openChoice(p);
            }, 5L);
        }
    }

    void apply(Player p) {
        Data.Profile profile = plugin.data.get(p);
        plugin.ranks.apply(p);
        Scoreboard board = Bukkit.getScoreboardManager().getMainScoreboard();
        for (Team t : Team.values()) {
            org.bukkit.scoreboard.Team st = board.getTeam("mz_" + t.id);
            if (st == null) continue;
            if (profile.team == t) st.addEntry(p.getName());
            else st.removeEntry(p.getName());
        }
        String color = profile.team == null ? "<white>" : profile.team.tag;
        String name = plugin.ranks.prefix(profile) + color + Text.esc(p.getName());
        p.displayName(Text.c(color + Text.esc(p.getName())));
        p.playerListName(Text.c(name));
        chatHeads.put(p.getUniqueId(), new Head(plugin.ranks.prefix(profile), color + Text.esc(p.getName())));
        plugin.skills.apply(p);
        plugin.glow.refresh();
    }

    void setupScoreboard() {
        Scoreboard board = Bukkit.getScoreboardManager().getMainScoreboard();
        for (Team t : Team.values()) {
            org.bukkit.scoreboard.Team st = board.getTeam("mz_" + t.id);
            if (st == null) st = board.registerNewTeam("mz_" + t.id);
            st.color(t.color);
            // Dost atesi onDamage icinde engellenir
            st.setAllowFriendlyFire(true);
            st.setCanSeeFriendlyInvisibles(true);
        }
    }

    // ---- takim secimi ----

    void openChoice(Player p) {
        Menu menu = new Menu("<dark_gray>Takımını seç!", 3);
        int[] slots = {11, 15};
        for (Team t : Team.values()) {
            List<String> lore = new ArrayList<>(info(t));
            lore.add("");
            lore.add("<gray>Üye: <white>" + memberCount(t) + " <gray>Çevrimiçi: <white>" + onlineCount(t));
            lore.add("<gray>Lider: <white>" + Text.esc(leaderName(t)));
            lore.add("");
            lore.add("<yellow>Seçmek için tıkla");
            menu.set(slots[t.ordinal()], Text.named(new ItemStack(t.block), t.tag + "<bold>" + t.title + " Takım", lore),
                    e -> confirm(p, t));
        }
        menu.fill(0, 27);
        menu.onClose = this::reopenIfNeeded;
        menu.open(p);
    }

    private void confirm(Player p, Team t) {
        Menu menu = new Menu("<dark_gray>" + t.title + " takımı?", 3);
        menu.set(13, Text.named(new ItemStack(t.block), t.tag + "<bold>" + t.title + " Takım", info(t)));
        menu.set(11, Text.item(Material.LIME_DYE, "<green><bold>Onayla", "<gray>Takımını sonradan değiştiremezsin."),
                e -> choose(p, t));
        menu.set(15, Text.item(Material.BARRIER, "<red>Geri"), e -> openChoice(p));
        menu.fill(0, 27);
        menu.onClose = this::reopenIfNeeded;
        menu.open(p);
    }

    private void reopenIfNeeded(Player p) {
        if (!plugin.isEnabled()) return;
        Bukkit.getScheduler().runTaskLater(plugin, () -> {
            if (p.isOnline() && plugin.auth.loggedIn(p) && mustChoose(p)
                    && !(p.getOpenInventory().getTopInventory().getHolder() instanceof Menu)) {
                openChoice(p);
            }
        }, 2L);
    }

    private void choose(Player p, Team t) {
        if (teamOf(p) != null) {
            p.closeInventory();
            return;
        }
        int limit = plugin.getConfig().getInt("takim.denge-farki");
        if (limit > 0 && memberCount(t) - memberCount(t.other()) >= limit) {
            plugin.msg(p, "takim-dolu");
            openChoice(p);
            return;
        }
        setTeam(plugin.data.get(p), t);
        p.closeInventory();
        p.showTitle(Title.title(Text.c(t.tag + "<bold>" + t.title + " TAKIM"), Text.c("<gray>Başarılar!"),
                Title.Times.times(Duration.ofMillis(300), Duration.ofSeconds(2), Duration.ofMillis(500))));
        plugin.msg(p, "takim-katildin", "takim", t.title);
        Location base = plugin.places.get("merkez-" + t.id);
        if (base != null) p.teleport(base);
        else plugin.msg(p, "merkez-yok");
    }

    void setTeam(Data.Profile profile, Team t) {
        for (Team other : Team.values()) {
            if (other != t && profile.id.equals(leader(other))) {
                yml.set(other.id + ".leader", null);
                save();
            }
        }
        profile.team = t;
        plugin.data.save(true);
        Player online = Bukkit.getPlayer(profile.id);
        if (online != null && plugin.auth.loggedIn(online)) {
            apply(online);
            if (t == null) openChoice(online);
        }
    }

    void setLeader(Team t, Data.Profile profile) {
        UUID old = leader(t);
        if (profile != null && profile.team != t) setTeam(profile, t);
        yml.set(t.id + ".leader", profile == null ? null : profile.id.toString());
        save();
        for (UUID id : new UUID[]{old, profile == null ? null : profile.id}) {
            Player online = id == null ? null : Bukkit.getPlayer(id);
            if (online != null && plugin.auth.loggedIn(online)) apply(online);
        }
        if (profile != null) {
            for (Player p : Bukkit.getOnlinePlayers()) {
                plugin.msg(p, "yeni-lider", "takim", t.title, "oyuncu", profile.name);
            }
        }
    }

    // ---- menuler ----

    private void openTeamMenu(Player p) {
        Team t = teamOf(p);
        if (t == null) {
            openChoice(p);
            return;
        }
        Data.Profile profile = plugin.data.get(p);
        Menu menu = new Menu(t.tag + t.title + " Takım", 3);
        List<String> lore = new ArrayList<>();
        lore.add("<gray>Lider: <white>" + Text.esc(leaderName(t)));
        lore.add("<gray>Üye: <white>" + memberCount(t));
        lore.add("<gray>Çevrimiçi:");
        Bukkit.getOnlinePlayers().stream().filter(o -> teamOf(o) == t).limit(15)
                .forEach(o -> lore.add(t.tag + " • " + Text.esc(o.getName())));
        menu.set(4, Text.named(flag(t), t.tag + "<bold>" + t.title + " Takım", lore));
        menu.set(11, Text.item(Material.ENDER_PEARL, "<green>Takım merkezine git"), e -> {
            p.closeInventory();
            goBase(p);
        });
        menu.set(13, Text.item(Material.GLOWSTONE_DUST, "<yellow>Takım parlaması: " + (profile.glowHidden ? "<red>Kapalı" : "<green>Açık"),
                "<gray>Tıkla: aç/kapat"), e -> {
            profile.glowHidden = !profile.glowHidden;
            plugin.data.dirty();
            plugin.glow.refresh();
            openTeamMenu(p);
        });
        if (p.getUniqueId().equals(leader(t))) {
            menu.set(15, Text.item(Material.GOLDEN_HELMET, "<gold>Lider menüsü"), e -> openLeaderMenu(p));
        }
        menu.fill(0, 27);
        menu.open(p);
    }

    private void openLeaderMenu(Player p) {
        Team t = teamOf(p);
        if (t == null || !p.getUniqueId().equals(leader(t))) {
            plugin.msg(p, "lider-degilsin");
            return;
        }
        Menu menu = new Menu("<gold>Lider Menüsü", 3);
        menu.set(10, Text.named(flag(t), "<yellow>Bayrağı ayarla",
                List.of("<gray>Elindeki bayrağı takım", "<gray>bayrağı yapar.")), e -> {
            ItemStack hand = p.getInventory().getItemInMainHand();
            if (!Tag.ITEMS_BANNERS.isTagged(hand.getType())) {
                plugin.msg(p, "bayrak-elde");
                return;
            }
            ItemStack copy = hand.clone();
            copy.setAmount(1);
            yml.set(t.id + ".banner", copy);
            save();
            plugin.msg(p, "bayrak-ayarlandi");
            openLeaderMenu(p);
        });
        menu.set(12, Text.item(Material.OAK_FENCE, "<yellow>Bayrağı buraya dik",
                "<gray>Takım bayrağını durduğun yere diker."), e -> {
            p.closeInventory();
            plantFlag(p, t);
        });
        menu.set(14, Text.item(Material.BELL, "<yellow>Takıma duyuru"), e ->
                plugin.menus.prompt(p, "Duyurunu yaz", text -> {
                    if (!p.getUniqueId().equals(leader(t))) return;
                    for (Player o : Bukkit.getOnlinePlayers()) {
                        if (teamOf(o) != t) continue;
                        o.showTitle(Title.title(Text.c(t.tag + "Lider duyurusu"), Text.c("<white>" + Text.esc(text))));
                        plugin.say(o, t.tag + "[Duyuru] " + Text.esc(p.getName()) + ": <white>" + Text.esc(text));
                    }
                }));
        if (plugin.getConfig().getBoolean("takim.lider-merkez-ayarlar")) {
            menu.set(16, Text.item(Material.RED_BED, "<yellow>Takım merkezini buraya ayarla"), e -> {
                p.closeInventory();
                if (inEnemySide(t, p.getLocation())) {
                    plugin.msg(p, "dusman-bolge");
                    return;
                }
                plugin.places.set("merkez-" + t.id, p.getLocation());
                plugin.say(p, "<green>Takım merkezi ayarlandı.");
            });
        }
        menu.fill(0, 27);
        menu.open(p);
    }

    private void plantFlag(Player p, Team t) {
        if (!yml.contains(t.id + ".banner")) {
            plugin.msg(p, "bayrak-yok");
            return;
        }
        Block block = p.getLocation().getBlock();
        if (!block.getType().isAir() || !block.getRelative(BlockFace.DOWN).getType().isSolid()
                || !block.getRelative(BlockFace.UP).getType().isAir() || inEnemySide(t, block.getLocation())) {
            plugin.msg(p, "bayrak-yer");
            return;
        }
        Location old = Yml.loc(yml.getString(t.id + ".flag"));
        if (old != null && Tag.BANNERS.isTagged(old.getBlock().getType())) old.getBlock().setType(Material.AIR);
        ItemStack item = flag(t);
        block.setType(item.getType());
        if (block.getState() instanceof Banner state && item.getItemMeta() instanceof BannerMeta meta) {
            state.setPatterns(meta.getPatterns());
            state.update();
        }
        yml.set(t.id + ".flag", Yml.loc(block.getLocation()));
        save();
        plugin.msg(p, "bayrak-dikildi");
    }

    private boolean isFlagArea(Block block) {
        for (Team t : Team.values()) {
            Location flag = Yml.loc(yml.getString(t.id + ".flag"));
            if (flag == null) continue;
            Block b = flag.getBlock();
            if (!Tag.BANNERS.isTagged(b.getType())) continue;
            if (b.equals(block) || b.getRelative(BlockFace.DOWN).equals(block)) return true;
        }
        return false;
    }

    void goBase(Player p) {
        Team t = teamOf(p);
        Location base = t == null ? null : plugin.places.get("merkez-" + t.id);
        if (base == null) plugin.msg(p, t == null ? "takim-yok" : "merkez-yok");
        else plugin.places.teleport(p, base);
    }

    // ---- komutlar ----

    void commands() {
        plugin.playerCommand("takim", (p, a) -> openTeamMenu(p));
        plugin.playerCommand("lider", (p, a) -> openLeaderMenu(p));
        plugin.playerCommand("us", (p, a) -> goBase(p));
        plugin.playerCommand("tc", (p, args) -> {
            Team t = teamOf(p);
            if (t == null) {
                plugin.msg(p, "takim-yok");
            } else if (args.length == 0) {
                plugin.msg(p, "takim-sohbet-kullanim");
            } else {
                String line = t.tag + "[Takım] " + Text.esc(p.getName()) + ": <white>" + Text.esc(String.join(" ", args));
                for (Player o : Bukkit.getOnlinePlayers()) {
                    if (teamOf(o) == t && plugin.auth.loggedIn(o)) o.sendMessage(Text.c(line));
                }
                Bukkit.getConsoleSender().sendMessage(Text.c(line));
            }
        });
        for (Team t : Team.values()) {
            plugin.command(t.id + "takimlider", (s, args) -> {
                if (args.length != 1) {
                    plugin.say(s, "<red>Kullanım: /" + t.id + "takimlider <oyuncu|kaldir>");
                    return;
                }
                if (args[0].equalsIgnoreCase("kaldir")) {
                    setLeader(t, null);
                    plugin.say(s, "<green>Lider kaldırıldı.");
                    return;
                }
                Data.Profile profile = plugin.data.byName(args[0]);
                if (profile == null) plugin.msg(s, "oyuncu-yok");
                else setLeader(t, profile);
            });
        }
    }

    // ---- olaylar ----

    @EventHandler(priority = EventPriority.HIGH, ignoreCancelled = true)
    public void onChat(AsyncChatEvent e) {
        Head head = chatHeads.getOrDefault(e.getPlayer().getUniqueId(),
                new Head("", Text.esc(e.getPlayer().getName())));
        Data.Profile profile = plugin.data.get(e.getPlayer().getUniqueId());
        String level = profile != null && plugin.getConfig().getBoolean("sohbet.seviye-goster", true)
                ? "<dark_gray>[<yellow>" + profile.level + "<dark_gray>] <reset>" : "";
        String format = plugin.getConfig().getString("sohbet.format", "{seviye}{onek}{isim}: {mesaj}")
                .replace("{seviye}", level).replace("{onek}", head.prefix()).replace("{isim}", head.name() + "<reset>")
                .replace("{mesaj}", "<mesaj>");
        e.renderer(ChatRenderer.viewerUnaware((source, displayName, message) ->
                Text.MM.deserialize(format, Placeholder.component("mesaj", (Component) message))));
    }

    static Player attacker(Entity damager) {
        if (damager instanceof Player p) return p;
        if (damager instanceof Projectile pr && pr.getShooter() instanceof Player p) return p;
        if (damager instanceof TNTPrimed tnt && tnt.getSource() instanceof Player p) return p;
        if (damager instanceof AreaEffectCloud c && c.getSource() instanceof Player p) return p;
        if (damager instanceof Tameable tame && tame.getOwner() instanceof Player p) return p;
        return null;
    }

    @EventHandler(priority = EventPriority.NORMAL, ignoreCancelled = true)
    public void onDamage(EntityDamageByEntityEvent e) {
        if (!(e.getEntity() instanceof Player victim)) return;
        Player attacker = attacker(e.getDamager());
        if (attacker == null || attacker.equals(victim)) return;
        if (plugin.duels.inDuel(attacker) && plugin.duels.inDuel(victim)) return;
        if (!plugin.getConfig().getBoolean("takim.dost-atesi")
                && teamOf(victim) != null && teamOf(victim) == teamOf(attacker)) {
            e.setCancelled(true);
        }
    }

    @EventHandler
    public void onQuit(PlayerQuitEvent e) {
        chatHeads.remove(e.getPlayer().getUniqueId());
        plugin.ranks.remove(e.getPlayer());
    }

    @EventHandler
    public void onRespawn(PlayerRespawnEvent e) {
        Player p = e.getPlayer();
        Team t = teamOf(p);
        if (t != null && !e.isBedSpawn() && !e.isAnchorSpawn()
                && plugin.getConfig().getBoolean("takim.olunce-merkezde-dog")) {
            Location base = plugin.places.get("merkez-" + t.id);
            if (base != null) e.setRespawnLocation(base);
        }
    }

    // ---- sinir ----

    private boolean splitWorld(Location loc) {
        return plugin.getConfig().getBoolean("sinir.aktif")
                && loc.getWorld().getName().equals(plugin.getConfig().getString("sinir.dunya"));
    }

    /** Konum, verilen takima gore rakip tarafta mi? */
    boolean inEnemySide(Team t, Location loc) {
        if (t == null || !splitWorld(loc)) return false;
        double value = "Z".equalsIgnoreCase(plugin.getConfig().getString("sinir.eksen")) ? loc.getZ() : loc.getX();
        boolean negative = value < plugin.getConfig().getDouble("sinir.konum");
        boolean redNegative = plugin.getConfig().getBoolean("sinir.kirmizi-eksi-tarafta", true);
        Team owner = negative == redNegative ? Team.KIRMIZI : Team.MAVI;
        return owner != t;
    }

    private boolean buildBlocked(Player p, Block block) {
        if (p.getGameMode() == GameMode.CREATIVE && plugin.isAdmin(p)) return false;
        if (isFlagArea(block)) return true;
        if (plugin.getConfig().getBoolean("sinir.dusman-kirabilir")) return false;
        if (!inEnemySide(teamOf(p), block.getLocation())) return false;
        plugin.msg(p, "dusman-bolge");
        return true;
    }

    @EventHandler(priority = EventPriority.NORMAL, ignoreCancelled = true)
    public void onBreak(BlockBreakEvent e) {
        if (buildBlocked(e.getPlayer(), e.getBlock())) e.setCancelled(true);
    }

    @EventHandler(priority = EventPriority.NORMAL, ignoreCancelled = true)
    public void onPlace(BlockPlaceEvent e) {
        if (buildBlocked(e.getPlayer(), e.getBlock())) e.setCancelled(true);
    }

    @EventHandler(ignoreCancelled = true)
    public void onBucketEmpty(PlayerBucketEmptyEvent e) {
        if (buildBlocked(e.getPlayer(), e.getBlock())) e.setCancelled(true);
    }

    @EventHandler(ignoreCancelled = true)
    public void onBucketFill(PlayerBucketFillEvent e) {
        if (buildBlocked(e.getPlayer(), e.getBlock())) e.setCancelled(true);
    }

    @EventHandler
    public void onInteract(PlayerInteractEvent e) {
        Block block = e.getClickedBlock();
        if (e.getAction() == Action.RIGHT_CLICK_BLOCK && block != null && block.getState() instanceof Container
                && buildBlocked(e.getPlayer(), block)) {
            e.setCancelled(true);
        }
    }

    private boolean entryBlocked(Player p, Location to) {
        return !plugin.getConfig().getBoolean("sinir.dusman-girebilir", true) && !plugin.isAdmin(p)
                && !plugin.duels.inDuel(p)
                && inEnemySide(teamOf(p), to);
    }

    @EventHandler(ignoreCancelled = true)
    public void onMove(PlayerMoveEvent e) {
        if (!e.hasChangedBlock() || !entryBlocked(e.getPlayer(), e.getTo())) return;
        // Zaten rakip taraftaysa merkeze gonder, degilse geri it
        if (entryBlocked(e.getPlayer(), e.getFrom())) {
            Location base = plugin.places.get("merkez-" + teamOf(e.getPlayer()).id);
            if (base != null) e.setTo(base);
        } else {
            e.setTo(e.getFrom());
        }
        plugin.msg(e.getPlayer(), "dusman-bolge");
    }

    @EventHandler(ignoreCancelled = true)
    public void onTeleport(PlayerTeleportEvent e) {
        PlayerTeleportEvent.TeleportCause cause = e.getCause();
        boolean self = cause == PlayerTeleportEvent.TeleportCause.ENDER_PEARL
                || cause == PlayerTeleportEvent.TeleportCause.CONSUMABLE_EFFECT;
        if (self && entryBlocked(e.getPlayer(), e.getTo())) e.setCancelled(true);
    }

    @EventHandler(ignoreCancelled = true)
    public void onEntityExplode(EntityExplodeEvent e) {
        protectExplosion(e.getLocation(), e.blockList());
    }

    @EventHandler(ignoreCancelled = true)
    public void onBlockExplode(BlockExplodeEvent e) {
        protectExplosion(e.getBlock().getLocation(), e.blockList());
    }

    private void protectExplosion(Location at, List<Block> blocks) {
        if (splitWorld(at) && plugin.getConfig().getBoolean("sinir.patlama-korumasi")) blocks.clear();
        else blocks.removeIf(this::isFlagArea);
    }
}
