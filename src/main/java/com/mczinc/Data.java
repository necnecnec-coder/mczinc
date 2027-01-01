package com.mczinc;

import org.bukkit.Bukkit;
import org.bukkit.configuration.ConfigurationSection;
import org.bukkit.configuration.file.YamlConfiguration;
import org.bukkit.entity.Player;

import java.util.Collection;
import java.util.HashMap;
import java.util.LinkedHashSet;
import java.util.Map;
import java.util.Set;
import java.util.UUID;
import java.util.concurrent.ConcurrentHashMap;

final class Data {
    static final class Profile {
        final UUID id;
        volatile String name = "";
        String password;
        Team team;
        final Set<String> ranks = new LinkedHashSet<>();
        double money;
        int level = 1;
        int xp;
        int points;
        final Map<String, Integer> skills = new HashMap<>();
        final Map<String, Integer> keys = new HashMap<>();
        final Map<String, Integer> bought = new HashMap<>();
        boolean glowHidden;
        /** Duello sirasinda sunucu kapanirsa donulecek yer. */
        String returnLocation;

        Profile(UUID id) {
            this.id = id;
        }
    }

    private final MCZinc plugin;
    private final Map<UUID, Profile> profiles = new ConcurrentHashMap<>();
    private boolean dirty;
    private long version;
    private long written;

    Data(MCZinc plugin) {
        this.plugin = plugin;
        load();
    }

    Profile get(Player p) {
        Profile profile = profiles.computeIfAbsent(p.getUniqueId(), id -> {
            Profile created = new Profile(id);
            created.money = plugin.getConfig().getDouble("ekonomi.baslangic-parasi", 100);
            return created;
        });
        profile.name = p.getName();
        return profile;
    }

    Profile get(UUID id) {
        return id == null ? null : profiles.get(id);
    }

    Profile byName(String name) {
        Profile found = null;
        for (Profile p : profiles.values()) {
            if (!p.name.equalsIgnoreCase(name)) continue;
            // Ayni isimde birden fazlaysa kayitli olani tercih et
            if (p.password != null) return p;
            found = p;
        }
        return found;
    }

    Collection<Profile> all() {
        return profiles.values();
    }

    void dirty() {
        dirty = true;
    }

    void startAutoSave() {
        Bukkit.getScheduler().runTaskTimer(plugin, () -> {
            if (dirty) save(true);
        }, 200L, 200L);
    }

    void save(boolean async) {
        dirty = false;
        YamlConfiguration yml = new YamlConfiguration();
        for (Profile p : profiles.values()) {
            // Hic kayit olmamis oyunculari (botlar vb.) dosyaya yazma
            if (p.password == null && p.team == null && p.level <= 1 && p.xp == 0
                    && p.bought.isEmpty() && p.ranks.isEmpty()) continue;
            ConfigurationSection s = yml.createSection("players." + p.id);
            s.set("name", p.name);
            s.set("password", p.password);
            s.set("team", p.team == null ? null : p.team.id);
            s.set("ranks", p.ranks.stream().toList());
            s.set("money", p.money);
            s.set("level", p.level);
            s.set("xp", p.xp);
            s.set("points", p.points);
            s.createSection("skills", p.skills);
            s.createSection("keys", p.keys);
            s.createSection("bought", p.bought);
            s.set("glow-hidden", p.glowHidden);
            s.set("return", p.returnLocation);
        }
        String content = yml.saveToString();
        long mine = ++version;
        if (async) {
            Bukkit.getScheduler().runTaskAsynchronously(plugin, () -> write(mine, content));
        } else {
            write(mine, content);
        }
    }

    /** Eski bir kaydin yenisinin uzerine yazmasini engeller. */
    private synchronized void write(long mine, String content) {
        if (mine < written) return;
        written = mine;
        Yml.write(plugin, "players.yml", content);
    }

    private void load() {
        ConfigurationSection root = Yml.load(plugin, "players.yml").getConfigurationSection("players");
        if (root == null) return;
        for (String key : root.getKeys(false)) {
            ConfigurationSection s = root.getConfigurationSection(key);
            if (s == null) continue;
            Profile p = new Profile(UUID.fromString(key));
            p.name = s.getString("name", "");
            p.password = s.getString("password");
            p.team = Team.byId(s.getString("team", ""));
            p.ranks.addAll(s.getStringList("ranks"));
            p.money = s.getDouble("money");
            p.level = s.getInt("level", 1);
            p.xp = s.getInt("xp");
            p.points = s.getInt("points");
            readInts(s, "skills", p.skills);
            readInts(s, "keys", p.keys);
            readInts(s, "bought", p.bought);
            p.glowHidden = s.getBoolean("glow-hidden");
            p.returnLocation = s.getString("return");
            profiles.put(p.id, p);
        }
    }

    private static void readInts(ConfigurationSection s, String key, Map<String, Integer> into) {
        ConfigurationSection c = s.getConfigurationSection(key);
        if (c == null) return;
        for (String k : c.getKeys(false)) into.put(k, c.getInt(k));
    }
}
