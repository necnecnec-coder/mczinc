package com.mczinc;

import org.bukkit.Bukkit;
import org.bukkit.Location;
import org.bukkit.Material;
import org.bukkit.Sound;
import org.bukkit.World;
import org.bukkit.block.Block;
import org.bukkit.block.BlockFace;
import org.bukkit.command.CommandSender;
import org.bukkit.configuration.ConfigurationSection;
import org.bukkit.configuration.file.YamlConfiguration;
import org.bukkit.enchantments.Enchantment;
import org.bukkit.entity.ArmorStand;
import org.bukkit.entity.Entity;
import org.bukkit.entity.Player;
import org.bukkit.event.EventHandler;
import org.bukkit.event.EventPriority;
import org.bukkit.event.Listener;
import org.bukkit.event.block.Action;
import org.bukkit.event.block.BlockBreakEvent;
import org.bukkit.event.block.BlockExplodeEvent;
import org.bukkit.event.block.BlockPistonExtendEvent;
import org.bukkit.event.block.BlockPistonRetractEvent;
import org.bukkit.event.entity.EntityExplodeEvent;
import org.bukkit.event.player.PlayerInteractEvent;
import org.bukkit.event.player.PlayerQuitEvent;
import org.bukkit.inventory.EquipmentSlot;
import org.bukkit.inventory.ItemStack;
import org.bukkit.inventory.meta.EnchantmentStorageMeta;
import org.bukkit.inventory.meta.ItemMeta;
import org.bukkit.inventory.meta.PotionMeta;
import org.bukkit.potion.PotionType;
import org.bukkit.scheduler.BukkitRunnable;

import java.util.ArrayList;
import java.util.Collections;
import java.util.HashMap;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import java.util.concurrent.ThreadLocalRandom;

/** 5 kasa, haritaya yerlestirilen noktalar ve hologramlar. */
final class Crates implements Listener {
    static final class Crate {
        final String id;
        String name;
        double price;
        int limit = 1;
        boolean random;
        int picks = 3;
        final List<ItemStack> items = new ArrayList<>();

        Crate(String id) {
            this.id = id;
        }
    }

    private static final Map<String, Material> STATION_BLOCKS = Map.of(
            "market", Material.EMERALD_BLOCK, "sat", Material.GOLD_BLOCK, "yetenek", Material.ENCHANTING_TABLE);
    static final List<String> POINT_TYPES = List.of("1", "2", "3", "4", "5", "market", "sat", "yetenek");
    private static final String HOLOGRAM_TAG = "mczinc_hologram";

    private final MCZinc plugin;
    final Map<String, Crate> crates = new LinkedHashMap<>();
    /** blok anahtari -> tur */
    private final Map<String, String> points = new LinkedHashMap<>();
    private final Map<String, List<ArmorStand>> holograms = new HashMap<>();
    /** Cekilis animasyonu bitmeden cikan oyunculara oduller kaybolmasin. */
    private final Map<UUID, List<ItemStack>> pending = new HashMap<>();

    Crates(MCZinc plugin) {
        this.plugin = plugin;
        load();
    }

    void load() {
        clearHolograms();
        crates.clear();
        points.clear();
        YamlConfiguration yml = Yml.load(plugin, "crates.yml");
        ConfigurationSection root = yml.getConfigurationSection("crates");
        if (root == null) {
            defaults();
            save();
        } else {
            for (String id : root.getKeys(false)) {
                Crate c = new Crate(id);
                c.name = root.getString(id + ".name", "Kasa " + id);
                c.price = root.getDouble(id + ".price");
                c.limit = root.getInt(id + ".limit", 1);
                c.random = root.getBoolean(id + ".random");
                c.picks = root.getInt(id + ".picks", 3);
                for (Object o : root.getList(id + ".items", List.of())) {
                    if (o instanceof ItemStack item) c.items.add(item);
                }
                crates.put(id, c);
            }
        }
        for (String line : yml.getStringList("points")) {
            int split = line.indexOf('=');
            if (split > 0) points.put(line.substring(0, split), line.substring(split + 1));
        }
    }

    void save() {
        YamlConfiguration yml = new YamlConfiguration();
        for (Crate c : crates.values()) {
            String path = "crates." + c.id;
            yml.set(path + ".name", c.name);
            yml.set(path + ".price", c.price);
            yml.set(path + ".limit", c.limit);
            yml.set(path + ".random", c.random);
            yml.set(path + ".picks", c.picks);
            yml.set(path + ".items", c.items);
        }
        yml.set("points", points.entrySet().stream().map(e -> e.getKey() + "=" + e.getValue()).toList());
        Yml.save(plugin, "crates.yml", yml);
    }

    // ---- varsayilan kasalar ----

    private void defaults() {
        Crate one = create("1", "<white>Başlangıç Kasası", 500, false);
        Collections.addAll(one.items,
                enchanted(Material.IRON_PICKAXE, Enchantment.EFFICIENCY, 1),
                new ItemStack(Material.IRON_AXE), new ItemStack(Material.IRON_SWORD),
                new ItemStack(Material.SHIELD), new ItemStack(Material.BREAD, 16),
                new ItemStack(Material.TORCH, 64), new ItemStack(Material.OAK_LOG, 32),
                new ItemStack(Material.WHITE_BED));

        Crate two = create("2", "<green>Madenci Kasası", 1500, false);
        Collections.addAll(two.items,
                enchanted(Material.DIAMOND_PICKAXE, Enchantment.EFFICIENCY, 2),
                new ItemStack(Material.IRON_HELMET), new ItemStack(Material.IRON_CHESTPLATE),
                new ItemStack(Material.IRON_LEGGINGS), new ItemStack(Material.IRON_BOOTS),
                new ItemStack(Material.COOKED_BEEF, 32), new ItemStack(Material.GOLDEN_APPLE, 4),
                new ItemStack(Material.IRON_INGOT, 16), new ItemStack(Material.WATER_BUCKET));

        Crate three = create("3", "<red>Nether Kasası", 4000, false);
        Collections.addAll(three.items,
                new ItemStack(Material.BLAZE_ROD, 8), new ItemStack(Material.NETHER_WART, 16),
                new ItemStack(Material.GLOWSTONE, 32), new ItemStack(Material.QUARTZ, 32),
                new ItemStack(Material.OBSIDIAN, 16), new ItemStack(Material.ENDER_PEARL, 8),
                potion(PotionType.LONG_FIRE_RESISTANCE), potion(PotionType.STRONG_HEALING),
                new ItemStack(Material.MAGMA_CREAM, 8), new ItemStack(Material.GOLDEN_CARROT, 32),
                new ItemStack(Material.DIAMOND, 4), enchanted(Material.DIAMOND_SWORD, Enchantment.FIRE_ASPECT, 1));

        Crate four = create("4", "<light_purple>End Kasası", 10000, false);
        Collections.addAll(four.items,
                new ItemStack(Material.ENDER_PEARL, 16), new ItemStack(Material.ENDER_EYE, 12),
                new ItemStack(Material.SHULKER_SHELL, 2), new ItemStack(Material.ENDER_CHEST),
                new ItemStack(Material.END_ROD, 16), new ItemStack(Material.DIAMOND, 8),
                new ItemStack(Material.EXPERIENCE_BOTTLE, 32), book(Enchantment.MENDING, 1),
                enchanted(Material.BOW, Enchantment.POWER, 2), new ItemStack(Material.ARROW, 64),
                enchanted(Material.DIAMOND_PICKAXE, Enchantment.EFFICIENCY, 3),
                enchanted(Material.DIAMOND_BOOTS, Enchantment.FEATHER_FALLING, 3),
                new ItemStack(Material.GOLDEN_APPLE, 16), new ItemStack(Material.SHULKER_BOX));

        Crate five = create("5", "<gradient:gold:yellow><bold>Efsane Kasa</bold></gradient>", 50000, true);
        Collections.addAll(five.items,
                new ItemStack(Material.ELYTRA), new ItemStack(Material.MACE),
                new ItemStack(Material.VILLAGER_SPAWN_EGG, 2),
                enchanted(Material.DIAMOND_SWORD, Enchantment.SHARPNESS, 2),
                enchanted(Material.DIAMOND_CHESTPLATE, Enchantment.PROTECTION, 2),
                enchanted(Material.DIAMOND_LEGGINGS, Enchantment.PROTECTION, 2),
                enchanted(Material.DIAMOND_HELMET, Enchantment.PROTECTION, 2),
                enchanted(Material.DIAMOND_BOOTS, Enchantment.PROTECTION, 2),
                new ItemStack(Material.TOTEM_OF_UNDYING), new ItemStack(Material.ENCHANTED_GOLDEN_APPLE, 2),
                new ItemStack(Material.TRIDENT), new ItemStack(Material.FIREWORK_ROCKET, 64),
                book(Enchantment.FORTUNE, 2));
    }

    private Crate create(String id, String name, double price, boolean random) {
        Crate c = new Crate(id);
        c.name = name;
        c.price = price;
        c.random = random;
        crates.put(id, c);
        return c;
    }

    private static ItemStack enchanted(Material m, Enchantment e, int level) {
        ItemStack item = new ItemStack(m);
        item.addUnsafeEnchantment(e, level);
        return item;
    }

    private static ItemStack book(Enchantment e, int level) {
        ItemStack item = new ItemStack(Material.ENCHANTED_BOOK);
        ItemMeta meta = item.getItemMeta();
        if (meta instanceof EnchantmentStorageMeta storage) storage.addStoredEnchant(e, level, true);
        item.setItemMeta(meta);
        return item;
    }

    private static ItemStack potion(PotionType type) {
        ItemStack item = new ItemStack(Material.POTION);
        ItemMeta meta = item.getItemMeta();
        if (meta instanceof PotionMeta potion) potion.setBasePotionType(type);
        item.setItemMeta(meta);
        return item;
    }

    // ---- sat-kas kontrolu ----

    /** Kasadan cikanlar /sell ile ne eder (rastgele kasada ortalama). */
    double sellValue(Crate c) {
        double total = 0;
        for (ItemStack item : c.items) total += plugin.economy.value(item);
        if (c.random && !c.items.isEmpty()) total = total / c.items.size() * Math.min(c.picks, c.items.size());
        return total;
    }

    void warnProfit(CommandSender to, Crate c) {
        double value = sellValue(c);
        if (value >= c.price) {
            plugin.say(to, "<red>Uyarı: Kasa " + c.id + " içindekiler " + Text.money(value)
                    + " ediyor, anahtar " + Text.money(c.price) + ". Oyuncular satıp para kasabilir!");
        }
    }

    // ---- noktalar ve hologram ----

    private static String key(Block b) {
        return b.getWorld().getName() + ";" + b.getX() + ";" + b.getY() + ";" + b.getZ();
    }

    private static boolean isContainerBlock(Material m) {
        return m == Material.CHEST || m == Material.TRAPPED_CHEST || m == Material.ENDER_CHEST
                || m == Material.BARREL || m.name().endsWith("SHULKER_BOX");
    }

    boolean hasPoint(String type) {
        return points.containsValue(type);
    }

    private void place(Player p, String type) {
        Block target = p.getTargetBlockExact(6);
        if (target == null) {
            plugin.say(p, "<red>Bir bloğa bakman lazım.");
            return;
        }
        Material block = STATION_BLOCKS.getOrDefault(type, type.equals("5") ? Material.ENDER_CHEST : Material.CHEST);
        if (!isContainerBlock(target.getType()) && !points.containsKey(key(target))) {
            target = target.getRelative(BlockFace.UP);
            if (!target.getType().isAir()) {
                plugin.say(p, "<red>Bloğun üstü boş olmalı.");
                return;
            }
            target.setType(block);
        }
        remove(key(target));
        points.put(key(target), type);
        save();
        plugin.say(p, "<green>Nokta yerleştirildi: <white>" + type);
    }

    private void remove(String key) {
        points.remove(key);
        List<ArmorStand> stands = holograms.remove(key);
        if (stands != null) stands.forEach(Entity::remove);
    }

    private List<String> lines(String type) {
        Crate crate = crates.get(type);
        if (crate != null) {
            return List.of(crate.name, "<gray>Anahtar: <gold>" + Text.money(crate.price), "<yellow>Sağ tıkla");
        }
        String title = switch (type) {
            case "market" -> "<gold><bold>Market";
            case "sat" -> "<green><bold>Eşya Sat";
            default -> "<light_purple><bold>Yetenekler";
        };
        return List.of(title, "<yellow>Sağ tıkla");
    }

    void start() {
        Bukkit.getScheduler().runTaskTimer(plugin, this::refreshHolograms, 20L, 40L);
    }

    private void refreshHolograms() {
        for (Map.Entry<String, String> entry : points.entrySet()) {
            String[] parts = entry.getKey().split(";");
            World world = Bukkit.getWorld(parts[0]);
            if (world == null) continue;
            int x = Integer.parseInt(parts[1]);
            int y = Integer.parseInt(parts[2]);
            int z = Integer.parseInt(parts[3]);
            if (!world.isChunkLoaded(x >> 4, z >> 4)) continue;
            List<ArmorStand> existing = holograms.get(entry.getKey());
            if (existing != null && existing.stream().allMatch(ArmorStand::isValid)) continue;
            if (existing != null) existing.forEach(Entity::remove);
            List<String> lines = lines(entry.getValue());
            List<ArmorStand> stands = new ArrayList<>();
            double height = y + 1.1 + (lines.size() - 1) * 0.28;
            for (String line : lines) {
                stands.add(world.spawn(new Location(world, x + 0.5, height, z + 0.5), ArmorStand.class, a -> {
                    a.setMarker(true);
                    a.setInvisible(true);
                    a.setGravity(false);
                    a.setPersistent(false);
                    a.addScoreboardTag(HOLOGRAM_TAG);
                    a.customName(Text.c(line));
                    a.setCustomNameVisible(true);
                }));
                height -= 0.28;
            }
            holograms.put(entry.getKey(), stands);
        }
    }

    void clearHolograms() {
        holograms.values().forEach(list -> list.forEach(Entity::remove));
        holograms.clear();
    }

    /** Ayar degisince kaydet ve hologramlari yenile. */
    void changed() {
        save();
        clearHolograms();
    }

    void shutdown() {
        for (UUID id : new ArrayList<>(pending.keySet())) {
            Player p = Bukkit.getPlayer(id);
            if (p != null) deliver(p);
        }
        clearHolograms();
    }

    // ---- acma ----

    void openCrate(Player p, Crate crate) {
        Data.Profile profile = plugin.data.get(p);
        int keys = profile.keys.getOrDefault(crate.id, 0);
        Menu menu = new Menu(crate.name, 6);
        for (int i = 0; i < Math.min(45, crate.items.size()); i++) menu.set(i, crate.items.get(i).clone());
        String mode = crate.random ? "<gray>Rastgele <white>" + crate.picks + " <gray>eşya çıkar"
                : "<gray>İçindeki <white>her şeyi <gray>alırsın";
        menu.set(49, Text.item(Material.TRIPWIRE_HOOK, keys > 0 ? "<green><bold>KASAYI AÇ" : "<red>Anahtarın yok",
                mode, "<gray>Anahtar: <white>" + keys), e -> open(p, crate));
        menu.set(53, Text.item(Material.EMERALD, "<gold>Anahtar marketi"), e -> plugin.economy.openShop(p));
        menu.fill(45, 54);
        menu.open(p);
    }

    private void open(Player p, Crate crate) {
        Data.Profile profile = plugin.data.get(p);
        if (pending.containsKey(p.getUniqueId())) return;
        if (crate.items.isEmpty()) {
            plugin.say(p, "<red>Bu kasa boş.");
            return;
        }
        if (profile.keys.getOrDefault(crate.id, 0) < 1) {
            plugin.msg(p, "anahtar-yok");
            return;
        }
        profile.keys.merge(crate.id, -1, Integer::sum);
        plugin.data.save(true);
        List<ItemStack> won = new ArrayList<>();
        if (crate.random) {
            List<ItemStack> pool = new ArrayList<>(crate.items);
            Collections.shuffle(pool, ThreadLocalRandom.current());
            for (int i = 0; i < Math.max(1, crate.picks) && i < pool.size(); i++) won.add(pool.get(i).clone());
            pending.put(p.getUniqueId(), won);
            animate(p, crate, won);
        } else {
            crate.items.forEach(i -> won.add(i.clone()));
            pending.put(p.getUniqueId(), won);
            p.closeInventory();
            deliver(p);
            p.playSound(p.getLocation(), Sound.ENTITY_PLAYER_LEVELUP, 1f, 1f);
            p.sendMessage(Text.c(plugin.text("kasa-acildi", "kasa", "§").replace("§", crate.name + "<reset>")));
        }
    }

    private void animate(Player p, Crate crate, List<ItemStack> won) {
        Menu menu = new Menu(crate.name, 3);
        menu.fill(0, 27);
        menu.open(p);
        new BukkitRunnable() {
            int step;

            @Override
            public void run() {
                if (!p.isOnline() || !pending.containsKey(p.getUniqueId())) {
                    cancel();
                    return;
                }
                if (step++ < 25 && !crate.items.isEmpty()) {
                    ItemStack random = crate.items.get(ThreadLocalRandom.current().nextInt(crate.items.size()));
                    menu.set(13, random.clone());
                    p.playSound(p.getLocation(), Sound.UI_BUTTON_CLICK, 0.4f, 1.4f);
                    return;
                }
                cancel();
                menu.set(13, null);
                for (int i = 0; i < Math.min(9, won.size()); i++) menu.set(9 + (9 - Math.min(9, won.size())) / 2 + i, won.get(i).clone());
                List<String> names = won.stream().map(i -> Text.pretty(i.getType())
                        + (i.getAmount() > 1 ? " x" + i.getAmount() : "")).toList();
                String line = plugin.text("kasa-kazanildi", "oyuncu", p.getName(), "kasa", "§k", "esya", "§e")
                        .replace("§k", crate.name + "<reset>").replace("§e", String.join(", ", names));
                Bukkit.getOnlinePlayers().forEach(o -> o.sendMessage(Text.c(line)));
                p.playSound(p.getLocation(), Sound.UI_TOAST_CHALLENGE_COMPLETE, 1f, 1f);
                deliver(p);
            }
        }.runTaskTimer(plugin, 2L, 3L);
    }

    private void deliver(Player p) {
        List<ItemStack> items = pending.remove(p.getUniqueId());
        if (items == null) return;
        for (ItemStack item : items) {
            p.getInventory().addItem(item).values().forEach(rest ->
                    // Sigmayan esya yere duser, sadece sahibi alabilir
                    p.getWorld().dropItem(p.getLocation(), rest).setOwner(p.getUniqueId()));
        }
    }

    // ---- duzenleme ----

    void openEditor(Player p, Crate crate) {
        Menu menu = new Menu("<dark_red>Düzenle: Kasa " + crate.id, 6);
        menu.freeSlots = 45;
        for (int i = 0; i < Math.min(45, crate.items.size()); i++) menu.getInventory().setItem(i, crate.items.get(i).clone());
        menu.set(49, Text.item(Material.WRITABLE_BOOK, "<yellow>Eşyaları buraya koy veya al",
                "<gray>Menüyü kapatınca kaydedilir."));
        menu.fill(45, 54);
        menu.onClose = player -> {
            crate.items.clear();
            for (int i = 0; i < 45; i++) {
                ItemStack item = menu.getInventory().getItem(i);
                if (item != null && !item.getType().isAir()) crate.items.add(item.clone());
            }
            save();
            plugin.say(player, "<green>Kasa " + crate.id + " kaydedildi (" + crate.items.size() + " eşya).");
            warnProfit(player, crate);
        };
        menu.open(p);
    }

    void commands() {
        plugin.command("kasa", (s, args) -> {
            if (!(s instanceof Player p) || !plugin.auth.loggedIn(p)) return;
            String action = args.length == 0 ? "" : args[0].toLowerCase(java.util.Locale.ROOT);
            if (action.equals("koy") && args.length == 2 && POINT_TYPES.contains(args[1])) {
                place(p, args[1]);
            } else if (action.equals("sil")) {
                Block target = p.getTargetBlockExact(6);
                if (target == null || !points.containsKey(key(target))) {
                    plugin.say(p, "<red>Bir kasaya bakman lazım.");
                } else {
                    remove(key(target));
                    save();
                    plugin.say(p, "<green>Kasa kaldırıldı. Bloğu artık kırabilirsin.");
                }
            } else if (action.equals("duzenle") && args.length == 2 && crates.containsKey(args[1])) {
                openEditor(p, crates.get(args[1]));
            } else {
                plugin.say(p, "<yellow>/kasa koy <1-5|market|sat|yetenek>, /kasa sil, /kasa duzenle <1-5>");
            }
        }, (s, a) -> {
            if (a.length == 1) return List.of("koy", "sil", "duzenle");
            return a.length == 2 ? POINT_TYPES : List.of();
        });
    }

    // ---- olaylar ----

    @EventHandler(priority = EventPriority.NORMAL)
    public void onInteract(PlayerInteractEvent e) {
        Block block = e.getClickedBlock();
        if (e.getAction() != Action.RIGHT_CLICK_BLOCK || block == null) return;
        String type = points.get(key(block));
        if (type == null || plugin.locked(e.getPlayer())) return;
        e.setCancelled(true);
        if (e.getHand() != EquipmentSlot.HAND) return;
        Player p = e.getPlayer();
        Crate crate = crates.get(type);
        if (crate != null) openCrate(p, crate);
        else if (type.equals("market")) plugin.economy.openShop(p);
        else if (type.equals("sat")) plugin.economy.openSell(p);
        else plugin.skills.open(p);
    }

    @EventHandler(priority = EventPriority.LOW, ignoreCancelled = true)
    public void onBreak(BlockBreakEvent e) {
        if (points.containsKey(key(e.getBlock()))) e.setCancelled(true);
    }

    @EventHandler(ignoreCancelled = true)
    public void onEntityExplode(EntityExplodeEvent e) {
        e.blockList().removeIf(b -> points.containsKey(key(b)));
    }

    @EventHandler(ignoreCancelled = true)
    public void onBlockExplode(BlockExplodeEvent e) {
        e.blockList().removeIf(b -> points.containsKey(key(b)));
    }

    @EventHandler(ignoreCancelled = true)
    public void onExtend(BlockPistonExtendEvent e) {
        if (e.getBlocks().stream().anyMatch(b -> points.containsKey(key(b)))) e.setCancelled(true);
    }

    @EventHandler(ignoreCancelled = true)
    public void onRetract(BlockPistonRetractEvent e) {
        if (e.getBlocks().stream().anyMatch(b -> points.containsKey(key(b)))) e.setCancelled(true);
    }

    @EventHandler(priority = EventPriority.LOW)
    public void onQuit(PlayerQuitEvent e) {
        deliver(e.getPlayer());
    }
}
