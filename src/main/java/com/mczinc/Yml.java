package com.mczinc;

import org.bukkit.Bukkit;
import org.bukkit.Location;
import org.bukkit.World;
import org.bukkit.configuration.InvalidConfigurationException;
import org.bukkit.configuration.file.YamlConfiguration;

import java.io.File;
import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.StandardCopyOption;
import java.util.Locale;

final class Yml {
    private Yml() {
    }

    static YamlConfiguration load(MCZinc plugin, String name) {
        File file = new File(plugin.getDataFolder(), name);
        YamlConfiguration yml = new YamlConfiguration();
        if (!file.exists()) return yml;
        try {
            yml.load(file);
        } catch (IOException | InvalidConfigurationException e) {
            throw new IllegalStateException(name + " okunamadi, dosyayi duzelt: " + e.getMessage(), e);
        }
        return yml;
    }

    static void save(MCZinc plugin, String name, YamlConfiguration yml) {
        write(plugin, name, yml.saveToString());
    }

    static synchronized void write(MCZinc plugin, String name, String content) {
        try {
            Path target = plugin.getDataFolder().toPath().resolve(name);
            Files.createDirectories(target.getParent());
            Path temp = target.resolveSibling(name + ".tmp");
            Files.writeString(temp, content, StandardCharsets.UTF_8);
            Files.move(temp, target, StandardCopyOption.REPLACE_EXISTING);
        } catch (IOException e) {
            plugin.getLogger().severe(name + " kaydedilemedi: " + e.getMessage());
        }
    }

    static String loc(Location l) {
        return String.format(Locale.ROOT, "%s;%.2f;%.2f;%.2f;%.1f;%.1f",
                l.getWorld().getName(), l.getX(), l.getY(), l.getZ(), l.getYaw(), l.getPitch());
    }

    static Location loc(String s) {
        if (s == null) return null;
        String[] p = s.split(";");
        if (p.length != 6) return null;
        World world = Bukkit.getWorld(p[0]);
        if (world == null) return null;
        return new Location(world, Double.parseDouble(p[1]), Double.parseDouble(p[2]), Double.parseDouble(p[3]),
                Float.parseFloat(p[4]), Float.parseFloat(p[5]));
    }
}
