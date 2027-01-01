package com.mczinc;

import org.bukkit.Bukkit;
import org.bukkit.configuration.ConfigurationSection;
import org.bukkit.configuration.file.YamlConfiguration;
import org.bukkit.entity.Player;
import org.bukkit.permissions.Permission;
import org.bukkit.permissions.PermissionAttachment;

import java.util.ArrayList;
import java.util.Comparator;
import java.util.HashMap;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.UUID;

/** Kendi rutbe (grup), onek ve yetki sistemimiz. */
final class Ranks {
    static final class Rank {
        final String id;
        String prefix = "";
        int weight;
        final List<String> permissions = new ArrayList<>();

        Rank(String id) {
            this.id = id;
        }
    }

    static final String DEFAULT = "varsayilan";
    static final String LEADER = "lider";
    static final Set<String> BUILT_IN = Set.of(DEFAULT, LEADER, "kirmizi", "mavi");

    private final MCZinc plugin;
    final Map<String, Rank> ranks = new LinkedHashMap<>();
    private final Map<UUID, PermissionAttachment> attachments = new HashMap<>();

    Ranks(MCZinc plugin) {
        this.plugin = plugin;
        load();
    }

    void load() {
        ranks.clear();
        ConfigurationSection root = Yml.load(plugin, "ranks.yml").getConfigurationSection("ranks");
        if (root != null) {
            for (String id : root.getKeys(false)) {
                Rank r = new Rank(id);
                r.prefix = root.getString(id + ".prefix", "");
                r.weight = root.getInt(id + ".weight");
                r.permissions.addAll(root.getStringList(id + ".permissions"));
                ranks.put(id, r);
            }
        }
        boolean added = builtIn(DEFAULT, "<gray>", 0);
        added |= builtIn("kirmizi", "<red>[Kırmızı] ", 10);
        added |= builtIn("mavi", "<blue>[Mavi] ", 10);
        added |= builtIn(LEADER, "<gold>[Lider] ", 50);
        if (added) save();
    }

    private boolean builtIn(String id, String prefix, int weight) {
        if (ranks.containsKey(id)) return false;
        Rank r = new Rank(id);
        r.prefix = prefix;
        r.weight = weight;
        ranks.put(id, r);
        return true;
    }

    void save() {
        YamlConfiguration yml = new YamlConfiguration();
        for (Rank r : ranks.values()) {
            yml.set("ranks." + r.id + ".prefix", r.prefix);
            yml.set("ranks." + r.id + ".weight", r.weight);
            yml.set("ranks." + r.id + ".permissions", r.permissions);
        }
        Yml.save(plugin, "ranks.yml", yml);
    }

    /** Degisiklikten sonra kaydet ve cevrimici oyunculara uygula. */
    void changed() {
        save();
        for (Player p : Bukkit.getOnlinePlayers()) {
            if (plugin.auth.loggedIn(p)) plugin.teams.apply(p);
        }
    }

    Rank create(String name) {
        String id = name.toLowerCase(java.util.Locale.ROOT);
        if (!id.matches("[a-z0-9_-]{1,24}") || ranks.containsKey(id)) return null;
        Rank r = new Rank(id);
        r.weight = 20;
        r.prefix = "<gray>[" + name + "] ";
        ranks.put(id, r);
        changed();
        return r;
    }

    boolean delete(String id) {
        if (BUILT_IN.contains(id) || ranks.remove(id) == null) return false;
        for (Data.Profile p : plugin.data.all()) p.ranks.remove(id);
        plugin.data.dirty();
        changed();
        return true;
    }

    /** Oyuncunun rutbeleri, dusuk oncelikten yuksege. */
    List<Rank> of(Data.Profile profile) {
        List<String> ids = new ArrayList<>();
        ids.add(DEFAULT);
        if (profile.team != null) {
            ids.add(profile.team.id);
            if (profile.id.equals(plugin.teams.leader(profile.team))) ids.add(LEADER);
        }
        ids.addAll(profile.ranks);
        return ids.stream().distinct().map(ranks::get).filter(java.util.Objects::nonNull)
                .sorted(Comparator.comparingInt((Rank r) -> r.weight)).toList();
    }

    String prefix(Data.Profile profile) {
        StringBuilder out = new StringBuilder();
        List<Rank> list = of(profile);
        for (int i = list.size() - 1; i >= 0; i--) {
            String prefix = list.get(i).prefix;
            if (!prefix.isEmpty()) out.append(prefix).append("<reset>");
        }
        return out.toString();
    }

    void apply(Player p) {
        remove(p);
        PermissionAttachment attachment = p.addAttachment(plugin);
        for (Rank rank : of(plugin.data.get(p))) {
            for (String node : rank.permissions) {
                boolean value = !node.startsWith("-");
                String name = value ? node : node.substring(1);
                attachment.setPermission(name, value);
                if (name.endsWith("*")) {
                    String start = name.substring(0, name.length() - 1);
                    for (Permission known : Bukkit.getPluginManager().getPermissions()) {
                        if (known.getName().startsWith(start)) attachment.setPermission(known.getName(), value);
                    }
                }
            }
        }
        attachments.put(p.getUniqueId(), attachment);
        p.recalculatePermissions();
        p.updateCommands();
    }

    void remove(Player p) {
        PermissionAttachment old = attachments.remove(p.getUniqueId());
        if (old != null) p.removeAttachment(old);
    }

    void shutdown() {
        for (Player p : Bukkit.getOnlinePlayers()) remove(p);
    }
}
