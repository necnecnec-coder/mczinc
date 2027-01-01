package com.mczinc;

import org.bukkit.Bukkit;
import org.bukkit.Material;
import org.bukkit.block.ShulkerBox;
import org.bukkit.configuration.file.YamlConfiguration;
import org.bukkit.entity.Player;
import org.bukkit.event.Listener;
import org.bukkit.inventory.Inventory;
import org.bukkit.inventory.ItemStack;
import org.bukkit.inventory.Recipe;
import org.bukkit.inventory.RecipeChoice;
import org.bukkit.inventory.ShapedRecipe;
import org.bukkit.inventory.ShapelessRecipe;
import org.bukkit.inventory.StonecuttingRecipe;
import org.bukkit.inventory.meta.BlockStateMeta;
import org.bukkit.inventory.meta.BundleMeta;
import org.bukkit.inventory.meta.Damageable;
import org.bukkit.inventory.meta.ItemMeta;

import java.util.ArrayList;
import java.util.EnumMap;
import java.util.EnumSet;
import java.util.Iterator;
import java.util.List;
import java.util.Map;
import java.util.Set;

/** Para, /shop (anahtar marketi) ve /sell. */
final class Economy implements Listener {
    private static final int SELL_SLOTS = 45;

    private final MCZinc plugin;
    private final YamlConfiguration overrides;
    private final Map<Material, Double> prices = new EnumMap<>(Material.class);

    Economy(MCZinc plugin) {
        this.plugin = plugin;
        this.overrides = Yml.load(plugin, "prices.yml");
    }

    // ---- para ----

    void add(Data.Profile p, double amount) {
        p.money = Math.max(0, Math.round((p.money + amount) * 100) / 100.0);
        plugin.data.dirty();
    }

    boolean take(Data.Profile p, double amount) {
        if (p.money + 1e-9 < amount) return false;
        add(p, -amount);
        return true;
    }

    // ---- fiyatlar ----

    double price(Material m) {
        return prices.getOrDefault(m, 0.0);
    }

    List<Material> sellable() {
        List<Material> out = new ArrayList<>();
        for (Material m : Material.values()) if (!m.isLegacy() && m.isItem() && !m.isAir()) out.add(m);
        return out;
    }

    void setPrice(Material m, Double value) {
        overrides.set(m.name(), value);
        Yml.save(plugin, "prices.yml", overrides);
        recalculatePrices();
    }

    /**
     * Uretilen esyanin fiyati hammaddelerinin toplamini gecemez;
     * boylece crafting yaparak bedavadan para kazanilamaz.
     */
    void recalculatePrices() {
        prices.clear();
        Set<Material> fixed = EnumSet.noneOf(Material.class);
        double fallback = plugin.getConfig().getDouble("ekonomi.varsayilan-satis-fiyati", 1.0);

        List<Recipe> recipes = new ArrayList<>();
        Set<Material> craftable = EnumSet.noneOf(Material.class);
        for (Iterator<Recipe> it = Bukkit.recipeIterator(); it.hasNext(); ) {
            Recipe r = it.next();
            if (r instanceof ShapedRecipe || r instanceof ShapelessRecipe || r instanceof StonecuttingRecipe) {
                recipes.add(r);
                craftable.add(r.getResult().getType());
            }
        }

        for (Material m : sellable()) {
            if (overrides.contains(m.name())) {
                prices.put(m, Math.max(0, overrides.getDouble(m.name())));
                fixed.add(m);
                continue;
            }
            Double base = basePrice(m);
            if (base != null) prices.put(m, base);
            else if (!craftable.contains(m)) prices.put(m, fallback);
        }

        boolean changed = true;
        for (int round = 0; changed && round < 30; round++) {
            changed = false;
            for (Recipe recipe : recipes) {
                Material result = recipe.getResult().getType();
                if (fixed.contains(result)) continue;
                Double cost = cost(recipe);
                if (cost == null) continue;
                double each = Math.floor(cost / recipe.getResult().getAmount() * 100 + 1e-6) / 100.0;
                Double current = prices.get(result);
                if (current == null || each < current - 1e-9) {
                    prices.put(result, Math.max(0, each));
                    changed = true;
                }
            }
        }
        for (Material m : sellable()) prices.putIfAbsent(m, fallback);
    }

    private Double cost(Recipe recipe) {
        List<RecipeChoice> inputs = new ArrayList<>();
        if (recipe instanceof ShapedRecipe shaped) {
            for (String row : shaped.getShape()) {
                for (char c : row.toCharArray()) {
                    RecipeChoice choice = shaped.getChoiceMap().get(c);
                    if (choice != null) inputs.add(choice);
                }
            }
        } else if (recipe instanceof ShapelessRecipe shapeless) {
            inputs.addAll(shapeless.getChoiceList());
        } else if (recipe instanceof StonecuttingRecipe cutting) {
            inputs.add(cutting.getInputChoice());
        }
        if (inputs.isEmpty()) return null;

        double total = 0;
        for (RecipeChoice choice : inputs) {
            List<Material> options = new ArrayList<>();
            if (choice instanceof RecipeChoice.MaterialChoice mc) options.addAll(mc.getChoices());
            else if (choice instanceof RecipeChoice.ExactChoice ec) ec.getChoices().forEach(i -> options.add(i.getType()));
            Double cheapest = null;
            for (Material m : options) {
                Double price = prices.get(m);
                if (price == null) continue;
                // Geri verilen kova/sise gibi kaplar maliyetten dusulur
                Material back = m.getCraftingRemainingItem();
                if (back != null) price = Math.max(0, price - prices.getOrDefault(back, 0.0));
                if (cheapest == null || price < cheapest) cheapest = price;
            }
            if (cheapest == null) return null;
            total += cheapest;
        }
        return total;
    }

    private static Double basePrice(Material m) {
        String n = m.name();
        Double exact = switch (n) {
            case "BEDROCK", "BARRIER", "COMMAND_BLOCK", "CHAIN_COMMAND_BLOCK", "REPEATING_COMMAND_BLOCK",
                 "COMMAND_BLOCK_MINECART", "STRUCTURE_BLOCK", "STRUCTURE_VOID", "JIGSAW", "DEBUG_STICK", "LIGHT",
                 "KNOWLEDGE_BOOK", "SPAWNER", "TRIAL_SPAWNER", "VAULT", "END_PORTAL_FRAME" -> 0.0;
            case "COBBLESTONE", "DIRT", "NETHERRACK", "SAND", "GRAVEL", "STONE" -> 0.25;
            case "COAL", "CHARCOAL" -> 3.0;
            case "RAW_IRON", "IRON_INGOT", "IRON_ORE", "DEEPSLATE_IRON_ORE" -> 8.0;
            case "RAW_COPPER", "COPPER_INGOT", "COPPER_ORE", "DEEPSLATE_COPPER_ORE" -> 3.0;
            case "RAW_GOLD", "GOLD_INGOT", "GOLD_ORE", "DEEPSLATE_GOLD_ORE" -> 12.0;
            case "REDSTONE", "LAPIS_LAZULI", "GLOWSTONE_DUST", "QUARTZ" -> 2.0;
            case "DIAMOND", "DIAMOND_ORE", "DEEPSLATE_DIAMOND_ORE" -> 60.0;
            case "EMERALD", "EMERALD_ORE", "DEEPSLATE_EMERALD_ORE" -> 25.0;
            case "ANCIENT_DEBRIS", "NETHERITE_SCRAP" -> 150.0;
            case "OBSIDIAN" -> 5.0;
            case "WHEAT", "CARROT", "POTATO", "BEETROOT", "NETHER_WART", "SUGAR_CANE", "APPLE" -> 2.0;
            case "PUMPKIN", "MELON" -> 3.0;
            case "MELON_SLICE", "BAMBOO", "CACTUS", "KELP", "WHEAT_SEEDS" -> 0.3;
            case "STRING", "BONE", "ROTTEN_FLESH", "SPIDER_EYE" -> 2.0;
            case "GUNPOWDER", "SLIME_BALL", "LEATHER" -> 5.0;
            case "ENDER_PEARL", "BLAZE_ROD" -> 10.0;
            case "GHAST_TEAR", "PHANTOM_MEMBRANE" -> 15.0;
            case "SHULKER_SHELL" -> 60.0;
            case "NETHER_STAR" -> 1000.0;
            case "ELYTRA" -> 2000.0;
            case "TOTEM_OF_UNDYING" -> 200.0;
            case "BEEF", "PORKCHOP", "CHICKEN", "MUTTON", "RABBIT", "COD", "SALMON" -> 3.0;
            default -> null;
        };
        if (exact != null) return exact;
        if (n.endsWith("_SPAWN_EGG")) return 50.0;
        if (n.endsWith("_LOG") || n.endsWith("_STEM") && !n.contains("MUSHROOM")) return 4.0;
        if (n.startsWith("COOKED_")) return 4.0;
        if (n.endsWith("_WOOL")) return 2.0;
        return null;
    }

    // ---- /sell ----

    /** 0 = satilamaz. Hasarli esyanin fiyati dayanikliligina gore duser. */
    double value(ItemStack item) {
        if (item == null || item.getType().isAir()) return 0;
        ItemMeta meta = item.getItemMeta();
        if (meta instanceof BlockStateMeta state && state.hasBlockState()
                && state.getBlockState() instanceof ShulkerBox box && !box.getInventory().isEmpty()) return 0;
        if (meta instanceof BundleMeta bundle && bundle.hasItems()) return 0;
        double each = price(item.getType());
        int max = item.getType().getMaxDurability();
        if (meta instanceof Damageable d && max > 0) each *= Math.max(0, max - d.getDamage()) / (double) max;
        return Math.floor(each * item.getAmount() * 100) / 100.0;
    }

    private void sold(Player p, int count, double total) {
        if (count == 0) {
            plugin.msg(p, "satilacak-yok");
            return;
        }
        add(plugin.data.get(p), total);
        plugin.msg(p, "satildi", "adet", count, "n", Text.money(total));
    }

    /** Ana envanterdeki ayni turden her seyi (veya sadece eldekini) satar. */
    private void sellHand(Player p, boolean all) {
        ItemStack hand = p.getInventory().getItemInMainHand();
        if (hand.getType().isAir()) {
            plugin.msg(p, "satilacak-yok");
            return;
        }
        Material type = hand.getType();
        int count = 0;
        double total = 0;
        ItemStack[] contents = p.getInventory().getStorageContents();
        for (int i = 0; i < contents.length; i++) {
            ItemStack item = contents[i];
            if (item == null || item.getType() != type) continue;
            if (!all && i != p.getInventory().getHeldItemSlot()) continue;
            double v = value(item);
            if (v <= 0) continue;
            total += v;
            count += item.getAmount();
            p.getInventory().setItem(i, null);
        }
        sold(p, count, total);
    }

    void openSell(Player p) {
        Menu menu = new Menu("<dark_green>Eşya Sat", 6);
        menu.freeSlots = SELL_SLOTS;
        Inventory inv = menu.getInventory();
        Runnable update = () -> {
            double total = 0;
            for (int i = 0; i < SELL_SLOTS; i++) total += value(inv.getItem(i));
            menu.set(49, Text.item(Material.EMERALD, "<green><bold>SAT", "<gray>Toplam: <white>" + Text.money(total),
                    "<gray>Satılamayan eşyalar geri verilir."), e -> {
                int count = 0;
                double sum = 0;
                for (int i = 0; i < SELL_SLOTS; i++) {
                    double v = value(inv.getItem(i));
                    if (v <= 0) continue;
                    sum += v;
                    count += inv.getItem(i).getAmount();
                    inv.setItem(i, null);
                }
                sold(p, count, sum);
                p.closeInventory();
            });
        };
        menu.onChange = update;
        menu.onClose = player -> {
            for (int i = 0; i < SELL_SLOTS; i++) {
                ItemStack item = inv.getItem(i);
                if (item == null) continue;
                inv.setItem(i, null);
                player.getInventory().addItem(item).values()
                        .forEach(rest -> player.getWorld().dropItem(player.getLocation(), rest));
            }
        };
        update.run();
        menu.fill(SELL_SLOTS, 54);
        menu.open(p);
    }

    // ---- /shop ----

    void openShop(Player p) {
        Data.Profile profile = plugin.data.get(p);
        Menu menu = new Menu("<gold>Anahtar Marketi", 3);
        int slot = 11;
        for (Crates.Crate crate : plugin.crates.crates.values()) {
            int bought = profile.bought.getOrDefault(crate.id, 0);
            boolean soldOut = crate.limit > 0 && bought >= crate.limit;
            List<String> lore = new ArrayList<>();
            lore.add("<gray>Fiyat: <gold>" + Text.money(crate.price));
            lore.add("<gray>Elindeki anahtar: <white>" + profile.keys.getOrDefault(crate.id, 0));
            if (crate.limit > 0) lore.add("<gray>Alım hakkı: <white>" + bought + "/" + crate.limit);
            lore.add("");
            lore.add(soldOut ? "<red>Alım hakkın doldu" : "<yellow>Satın almak için tıkla");
            menu.set(slot++, Text.named(new ItemStack(soldOut ? Material.BARRIER : Material.TRIPWIRE_HOOK),
                    crate.name + " <gray>Anahtarı", lore), soldOut ? null : e -> confirmBuy(p, crate));
        }
        menu.set(22, Text.item(Material.GOLD_NUGGET, "<green>Paran: <white>" + Text.money(profile.money)));
        menu.fill(0, 27);
        menu.open(p);
    }

    private void confirmBuy(Player p, Crates.Crate crate) {
        Menu menu = new Menu("<gold>Satın alınsın mı?", 3);
        menu.set(13, Text.item(Material.TRIPWIRE_HOOK, crate.name + " <gray>Anahtarı",
                "<gray>Fiyat: <gold>" + Text.money(crate.price)));
        menu.set(11, Text.item(Material.LIME_DYE, "<green><bold>Satın al"), e -> {
            buy(p, crate);
            openShop(p);
        });
        menu.set(15, Text.item(Material.BARRIER, "<red>Vazgeç"), e -> openShop(p));
        menu.fill(0, 27);
        menu.open(p);
    }

    private void buy(Player p, Crates.Crate crate) {
        Data.Profile profile = plugin.data.get(p);
        if (crate.limit > 0 && profile.bought.getOrDefault(crate.id, 0) >= crate.limit) {
            plugin.msg(p, "anahtar-limit");
        } else if (!take(profile, crate.price)) {
            plugin.msg(p, "para-yetersiz", "n", Text.money(crate.price));
        } else {
            profile.bought.merge(crate.id, 1, Integer::sum);
            profile.keys.merge(crate.id, 1, Integer::sum);
            plugin.data.save(true);
            p.sendMessage(Text.c(plugin.text("anahtar-alindi", "kasa", "§").replace("§", crate.name + "<reset>")));
        }
    }

    // ---- komutlar ----

    void commands() {
        plugin.playerCommand("shop", (p, a) -> openShop(p));
        plugin.command("sell", (s, args) -> {
            if (!(s instanceof Player p) || !plugin.auth.loggedIn(p)) return;
            if (args.length == 0) openSell(p);
            else if (args[0].equalsIgnoreCase("el")) sellHand(p, false);
            else if (args[0].equalsIgnoreCase("hepsi")) sellHand(p, true);
            else plugin.say(p, "<red>Kullanım: /sell, /sell el, /sell hepsi");
        }, (s, a) -> a.length == 1 ? List.of("el", "hepsi") : List.of());
        plugin.playerCommand("para", (p, a) -> plugin.msg(p, "para", "n", Text.money(plugin.data.get(p).money)));
        plugin.playerCommand("paragonder", (p, args) -> {
            if (args.length != 2) {
                plugin.say(p, "<red>Kullanım: /paragonder <oyuncu> <miktar>");
                return;
            }
            Player to = Bukkit.getPlayerExact(args[0]);
            Double amount = parse(args[1]);
            if (to == null || to.equals(p) || !plugin.auth.loggedIn(to)) {
                plugin.msg(p, "oyuncu-yok");
            } else if (amount == null || amount < 1) {
                plugin.msg(p, "gecersiz-sayi");
            } else if (!take(plugin.data.get(p), amount)) {
                plugin.msg(p, "para-yetersiz", "n", Text.money(amount));
            } else {
                add(plugin.data.get(to), amount);
                plugin.msg(p, "para-gonderildi", "oyuncu", to.getName(), "n", Text.money(amount));
                plugin.msg(to, "para-geldi", "oyuncu", p.getName(), "n", Text.money(amount));
            }
        });
    }

    /** Sonlu, negatif olmayan sayi; degilse null. */
    static Double parse(String s) {
        try {
            double v = Double.parseDouble(s.replace(',', '.'));
            return Double.isFinite(v) && v >= 0 && v <= 1e12 ? Math.round(v * 100) / 100.0 : null;
        } catch (NumberFormatException e) {
            return null;
        }
    }
}
