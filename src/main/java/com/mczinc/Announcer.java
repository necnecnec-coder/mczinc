package com.mczinc;

import net.kyori.adventure.bossbar.BossBar;
import net.kyori.adventure.title.Title;
import org.bukkit.Bukkit;
import org.bukkit.entity.Player;

import java.time.Duration;
import java.util.List;

/** Oyuncularin ekraninda arada bir cikan yazilar. */
final class Announcer {
    static final List<String> STYLES = List.of("baslik", "alt-bar", "boss-bar");

    private final MCZinc plugin;
    private int waited;
    private int next;

    Announcer(MCZinc plugin) {
        this.plugin = plugin;
    }

    void start() {
        Bukkit.getScheduler().runTaskTimer(plugin, () -> {
            if (!plugin.getConfig().getBoolean("ekran-yazisi.aktif", true)) return;
            if (++waited < Math.max(15, plugin.getConfig().getInt("ekran-yazisi.aralik-saniye", 180))) return;
            waited = 0;
            List<String> lines = lines();
            if (!lines.isEmpty()) showAll(lines.get(Math.floorMod(next++, lines.size())));
        }, 20L, 20L);
    }

    List<String> lines() {
        return plugin.getConfig().getStringList("ekran-yazisi.yazilar");
    }

    String style() {
        String style = plugin.getConfig().getString("ekran-yazisi.stil", "baslik");
        return STYLES.contains(style) ? style : "baslik";
    }

    /** Duelloda olanlar rahatsiz edilmez. */
    void showAll(String line) {
        for (Player p : Bukkit.getOnlinePlayers()) {
            if (!plugin.locked(p) && !plugin.duels.inDuel(p)) show(p, line);
        }
    }

    /** "ust yazi|alt yazi"; {oyuncu} ve {takim} degisir. */
    void show(Player p, String line) {
        Team team = plugin.teams.teamOf(p);
        String text = line.replace("{oyuncu}", Text.esc(p.getName()))
                .replace("{takim}", team == null ? "" : team.colored());
        String oneLine = text.replace("|", " <dark_gray>- <reset>");
        Duration stay = Duration.ofSeconds(Math.max(1, plugin.getConfig().getInt("ekran-yazisi.sure-saniye", 4)));
        switch (style()) {
            case "alt-bar" -> p.sendActionBar(Text.c(oneLine));
            case "boss-bar" -> {
                BossBar bar = BossBar.bossBar(Text.c(oneLine), 1f, BossBar.Color.YELLOW, BossBar.Overlay.PROGRESS);
                p.showBossBar(bar);
                Bukkit.getScheduler().runTaskLater(plugin, () -> p.hideBossBar(bar), stay.toSeconds() * 20L);
            }
            default -> {
                String[] parts = text.split("\\|", 2);
                p.showTitle(Title.title(Text.c(parts[0]), Text.c(parts.length > 1 ? parts[1] : ""),
                        Title.Times.times(Duration.ofMillis(500), stay, Duration.ofMillis(500))));
            }
        }
    }
}
