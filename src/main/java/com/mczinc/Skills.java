package com.mczinc;

import net.kyori.adventure.title.Title;
import org.bukkit.Material;
import org.bukkit.NamespacedKey;
import org.bukkit.Tag;
import org.bukkit.attribute.Attribute;
import org.bukkit.attribute.AttributeInstance;
import org.bukkit.attribute.AttributeModifier;
import org.bukkit.block.Block;
import org.bukkit.block.data.Ageable;
import org.bukkit.enchantments.Enchantment;
import org.bukkit.entity.Boss;
import org.bukkit.entity.ElderGuardian;
import org.bukkit.entity.Item;
import org.bukkit.entity.Monster;
import org.bukkit.entity.Player;
import org.bukkit.entity.Warden;
import org.bukkit.event.EventHandler;
import org.bukkit.event.EventPriority;
import org.bukkit.event.Listener;
import org.bukkit.event.block.BlockBreakEvent;
import org.bukkit.event.block.BlockDropItemEvent;
import org.bukkit.event.entity.EntityDeathEvent;
import org.bukkit.inventory.EquipmentSlotGroup;
import org.bukkit.inventory.ItemStack;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.concurrent.ThreadLocalRandom;

/** XP, seviye ve yetenekler. */
final class Skills implements Listener {
    private enum Skill {
        GUC("guc", "Güç", Material.IRON_SWORD, Attribute.ATTACK_DAMAGE, false, "saldırı hasarı"),
        CAN("can", "Can", Material.APPLE, Attribute.MAX_HEALTH, false, "can puanı (2 = 1 kalp)"),
        SAVUNMA("savunma", "Savunma", Material.SHIELD, Attribute.ARMOR, false, "zırh"),
        MADENCILIK("madencilik", "Madencilik", Material.IRON_PICKAXE, Attribute.BLOCK_BREAK_SPEED, true, "kazma hızı"),
        HIZ("hiz", "Hız", Material.FEATHER, Attribute.MOVEMENT_SPEED, true, "yürüme hızı"),
        BEREKET("bereket", "Bereket", Material.EMERALD, null, true, "iki kat maden/ekin şansı");

        final String id;
        final String title;
        final Material icon;
        final Attribute attribute;
        final boolean percent;
        final String effect;

        Skill(String id, String title, Material icon, Attribute attribute, boolean percent, String effect) {
            this.id = id;
            this.title = title;
            this.icon = icon;
            this.attribute = attribute;
            this.percent = percent;
            this.effect = effect;
        }
    }

    private static final Set<Material> PRECIOUS = Set.of(Material.DIAMOND_ORE, Material.DEEPSLATE_DIAMOND_ORE,
            Material.EMERALD_ORE, Material.DEEPSLATE_EMERALD_ORE, Material.ANCIENT_DEBRIS);

    private final MCZinc plugin;
    /** Ayni kurbandan tekrar tekrar XP alinmasin (yan hesap kasilmasi). */
    private final Map<String, Long> recentKills = new HashMap<>();

    Skills(MCZinc plugin) {
        this.plugin = plugin;
    }

    private int max(Skill s) {
        return plugin.getConfig().getInt("yetenek.liste." + s.id + ".max");
    }

    private double step(Skill s) {
        return plugin.getConfig().getDouble("yetenek.liste." + s.id + ".deger");
    }

    private int level(Player p, Skill s) {
        return Math.min(plugin.data.get(p).skills.getOrDefault(s.id, 0), max(s));
    }

    private int needed(int level) {
        return plugin.getConfig().getInt("yetenek.xp-taban", 100)
                + (level - 1) * plugin.getConfig().getInt("yetenek.xp-artis", 50);
    }

    void apply(Player p) {
        for (Skill skill : Skill.values()) {
            if (skill.attribute == null) continue;
            AttributeInstance attribute = p.getAttribute(skill.attribute);
            if (attribute == null) continue;
            NamespacedKey key = new NamespacedKey(plugin, "skill_" + skill.id);
            attribute.removeModifier(key);
            double amount = level(p, skill) * step(skill);
            if (amount == 0) continue;
            attribute.addModifier(new AttributeModifier(key, amount,
                    skill.percent ? AttributeModifier.Operation.ADD_SCALAR : AttributeModifier.Operation.ADD_NUMBER,
                    EquipmentSlotGroup.ANY));
        }
    }

    private void addXp(Player p, int amount) {
        if (amount <= 0 || !plugin.auth.loggedIn(p)) return;
        Data.Profile profile = plugin.data.get(p);
        int maxLevel = plugin.getConfig().getInt("yetenek.max-seviye", 50);
        if (profile.level >= maxLevel) return;
        profile.xp += amount;
        boolean up = false;
        while (profile.level < maxLevel && profile.xp >= Math.max(1, needed(profile.level))) {
            profile.xp -= Math.max(1, needed(profile.level));
            profile.level++;
            profile.points += plugin.getConfig().getInt("yetenek.seviye-puani", 1);
            plugin.economy.add(profile, plugin.getConfig().getDouble("yetenek.seviye-parasi"));
            up = true;
        }
        plugin.data.dirty();
        if (up) {
            plugin.msg(p, "seviye-atladin", "n", profile.level);
            p.showTitle(Title.title(Text.c("<gold><bold>SEVİYE " + profile.level), Text.c("<gray>/yetenek")));
        }
        else p.sendActionBar(Text.c("<gray>+" + amount + " XP <dark_gray>(" + profile.xp + "/" + needed(profile.level) + ")"));
    }

    void open(Player p) {
        Data.Profile profile = plugin.data.get(p);
        Menu menu = new Menu("<dark_purple>Yetenekler", 4);
        menu.set(4, Text.item(Material.EXPERIENCE_BOTTLE, "<gold>Seviye " + profile.level,
                "<gray>XP: <white>" + profile.xp + "/" + needed(profile.level),
                "<gray>Yetenek puanı: <green>" + profile.points,
                "<dark_gray>Canavar kes, maden kaz, hasat yap."));
        int[] slots = {10, 11, 12, 14, 15, 16};
        for (Skill skill : Skill.values()) {
            int current = level(p, skill);
            String total = skill.percent ? "%" + Math.round(current * step(skill) * 100) : Text.money(current * step(skill));
            List<String> lore = new ArrayList<>();
            lore.add("<gray>Seviye: <white>" + current + "/" + max(skill));
            lore.add("<gray>Bonus: <green>+" + total + " " + skill.effect);
            lore.add("");
            lore.add(current >= max(skill) ? "<gold>Tamamlandı" : profile.points > 0 ? "<yellow>Tıkla: 1 puan harca" : "<red>Puanın yok");
            menu.set(slots[skill.ordinal()], Text.named(new ItemStack(skill.icon), "<aqua>" + skill.title, lore), e -> {
                if (profile.points > 0 && level(p, skill) < max(skill)) {
                    profile.points--;
                    profile.skills.merge(skill.id, 1, Integer::sum);
                    plugin.data.dirty();
                    apply(p);
                }
                open(p);
            });
        }
        double cost = plugin.getConfig().getDouble("yetenek.sifirlama-ucreti");
        menu.set(31, Text.item(Material.BARRIER, "<red>Yetenekleri sıfırla", "<gray>Ücret: <gold>" + Text.money(cost),
                "<gray>Puanların geri verilir."), e -> {
            int spent = profile.skills.values().stream().mapToInt(Integer::intValue).sum();
            if (spent == 0) return;
            if (!plugin.economy.take(profile, cost)) {
                plugin.msg(p, "para-yetersiz", "n", Text.money(cost));
                return;
            }
            profile.points += spent;
            profile.skills.clear();
            plugin.data.dirty();
            apply(p);
            open(p);
        });
        menu.fill(0, 36);
        menu.open(p);
    }

    void commands() {
        plugin.playerCommand("yetenek", (p, a) -> open(p));
    }

    private int xp(String key) {
        return plugin.getConfig().getInt("yetenek.xp." + key);
    }

    @EventHandler
    public void onDeath(EntityDeathEvent e) {
        Player killer = e.getEntity().getKiller();
        if (killer == null) return;
        if (e.getEntity() instanceof Player victim) {
            if (killer.equals(victim) || plugin.teams.teamOf(killer) == plugin.teams.teamOf(victim)) return;
            String pair = killer.getUniqueId() + ":" + victim.getUniqueId();
            long now = System.currentTimeMillis();
            if (now - recentKills.getOrDefault(pair, 0L) < 10 * 60_000L) return;
            recentKills.put(pair, now);
            addXp(killer, xp("oyuncu"));
        } else if (e.getEntity() instanceof Boss || e.getEntity() instanceof Warden
                || e.getEntity() instanceof ElderGuardian) {
            addXp(killer, xp("boss"));
        } else if (e.getEntity() instanceof Monster) {
            addXp(killer, xp("canavar"));
        }
    }

    private static boolean isOre(Material m) {
        return m.name().endsWith("_ORE") || m == Material.ANCIENT_DEBRIS;
    }

    private static boolean isGrownCrop(Block b) {
        return Tag.CROPS.isTagged(b.getType()) && b.getBlockData() instanceof Ageable a && a.getAge() == a.getMaximumAge();
    }

    @EventHandler(priority = EventPriority.MONITOR, ignoreCancelled = true)
    public void onBreak(BlockBreakEvent e) {
        Player p = e.getPlayer();
        // Ipeksi dokunusla alinip tekrar konan maden XP kasamasin
        if (p.getInventory().getItemInMainHand().containsEnchantment(Enchantment.SILK_TOUCH)) return;
        Block b = e.getBlock();
        if (isOre(b.getType())) {
            // Antik kalinti kendisini dusurdugu icin tekrar konup XP kasilabilir
            if (b.getType() == Material.ANCIENT_DEBRIS) return;
            addXp(p, xp(PRECIOUS.contains(b.getType()) ? "degerli-maden" : "maden"));
        } else if (isGrownCrop(b)) {
            addXp(p, xp("hasat"));
        }
    }

    @EventHandler(ignoreCancelled = true)
    public void onDrop(BlockDropItemEvent e) {
        Player p = e.getPlayer();
        Material type = e.getBlockState().getType();
        boolean ore = isOre(type) && type != Material.ANCIENT_DEBRIS
                && !p.getInventory().getItemInMainHand().containsEnchantment(Enchantment.SILK_TOUCH);
        boolean crop = Tag.CROPS.isTagged(type) && e.getBlockState().getBlockData() instanceof Ageable a
                && a.getAge() == a.getMaximumAge();
        if (!ore && !crop) return;
        if (ThreadLocalRandom.current().nextDouble() >= level(p, Skill.BEREKET) * step(Skill.BEREKET)) return;
        for (Item item : e.getItems()) {
            ItemStack extra = item.getItemStack().clone();
            item.getWorld().dropItemNaturally(item.getLocation(), extra);
        }
    }
}
