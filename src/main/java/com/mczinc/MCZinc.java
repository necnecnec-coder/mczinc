package com.mczinc;

import org.bukkit.Bukkit;
import org.bukkit.command.CommandSender;
import org.bukkit.command.PluginCommand;
import org.bukkit.command.TabExecutor;
import org.bukkit.configuration.file.YamlConfiguration;
import org.bukkit.entity.Player;
import org.bukkit.event.Listener;
import org.bukkit.plugin.java.JavaPlugin;

import java.io.File;
import java.io.InputStreamReader;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import java.util.Objects;
import java.util.function.BiFunction;

public final class MCZinc extends JavaPlugin {
    Data data;
    Menus menus;
    Places places;
    Ranks ranks;
    Teams teams;
    Auth auth;
    Glow glow;
    Duels duels;
    Economy economy;
    Crates crates;
    Skills skills;
    AdminMenus admin;
    Announcer announcer;

    private YamlConfiguration messages;
    private boolean ready;

    @Override
    public void onEnable() {
        saveDefaultConfig();
        if (!new File(getDataFolder(), "messages.yml").exists()) saveResource("messages.yml", false);
        try {
            loadMessages();
            data = new Data(this);
            places = new Places(this);
            ranks = new Ranks(this);
            teams = new Teams(this);
            menus = new Menus(this);
            auth = new Auth(this);
            glow = new Glow(this);
            duels = new Duels(this);
            skills = new Skills(this);
            crates = new Crates(this);
            economy = new Economy(this);
            admin = new AdminMenus(this);
            announcer = new Announcer(this);
        } catch (IllegalStateException e) {
            // Bozuk veri dosyasinin uzerine yazmamak icin plugin kapatilir.
            getLogger().severe(e.getMessage());
            Bukkit.getPluginManager().disablePlugin(this);
            return;
        }

        for (Listener listener : new Listener[]{menus, auth, new Guard(this), teams, places, glow, duels,
                skills, crates, economy}) {
            Bukkit.getPluginManager().registerEvents(listener, this);
        }

        auth.commands();
        teams.commands();
        places.commands();
        duels.commands();
        economy.commands();
        crates.commands();
        skills.commands();
        admin.commands();

        auth.installLogFilter();
        teams.setupScoreboard();
        glow.start();
        crates.start();
        announcer.start();
        data.startAutoSave();
        // Tarifler ve dunyalar hazir olduktan sonra
        Bukkit.getScheduler().runTask(this, economy::recalculatePrices);
        ready = true;
    }

    @Override
    public void onDisable() {
        if (!ready) return;
        duels.shutdown();
        crates.shutdown();
        for (Player p : Bukkit.getOnlinePlayers()) {
            if (p.getOpenInventory().getTopInventory().getHolder() instanceof Menu menu) {
                if (menu.onClose != null) menu.onClose.accept(p);
                p.closeInventory();
            }
        }
        glow.shutdown();
        auth.shutdown();
        ranks.shutdown();
        data.save(false);
    }

    void reloadAll() {
        reloadConfig();
        loadMessages();
        ranks.load();
        crates.load();
        teams.setupScoreboard();
        economy.recalculatePrices();
        for (Player p : Bukkit.getOnlinePlayers()) {
            if (auth.loggedIn(p)) teams.apply(p);
        }
    }

    private void loadMessages() {
        messages = Yml.load(this, "messages.yml");
        YamlConfiguration defaults = YamlConfiguration.loadConfiguration(new InputStreamReader(
                Objects.requireNonNull(getResource("messages.yml")), StandardCharsets.UTF_8));
        messages.setDefaults(defaults);
    }

    /** pairs: "anahtar", deger, ... */
    String text(String key, Object... pairs) {
        String s = messages.getString(key, key);
        for (int i = 0; i + 1 < pairs.length; i += 2) {
            s = s.replace("{" + pairs[i] + "}", Text.esc(String.valueOf(pairs[i + 1])));
        }
        return s;
    }

    void msg(CommandSender to, String key, Object... pairs) {
        to.sendMessage(Text.c(messages.getString("prefix", "") + text(key, pairs)));
    }

    void say(CommandSender to, String miniMessage) {
        to.sendMessage(Text.c(messages.getString("prefix", "") + miniMessage));
    }

    boolean locked(Player p) {
        return !auth.loggedIn(p) || teams.mustChoose(p);
    }

    boolean isAdmin(CommandSender s) {
        return s.hasPermission("mczinc.admin");
    }

    interface Handler {
        void run(CommandSender sender, String[] args);
    }

    void command(String name, Handler handler) {
        command(name, handler, null);
    }

    void command(String name, Handler handler, BiFunction<CommandSender, String[], List<String>> tab) {
        PluginCommand cmd = Objects.requireNonNull(getCommand(name), name);
        TabExecutor executor = new TabExecutor() {
            @Override
            public boolean onCommand(CommandSender s, org.bukkit.command.Command c, String label, String[] args) {
                handler.run(s, args);
                return true;
            }

            @Override
            public List<String> onTabComplete(CommandSender s, org.bukkit.command.Command c, String label, String[] args) {
                List<String> options = tab == null ? null : tab.apply(s, args);
                if (options == null) return null;
                String last = args[args.length - 1].toLowerCase(Locale.ROOT);
                List<String> out = new ArrayList<>();
                for (String o : options) if (o.toLowerCase(Locale.ROOT).startsWith(last)) out.add(o);
                return out;
            }
        };
        cmd.setExecutor(executor);
        cmd.setTabCompleter(executor);
    }

    /** Sadece oyuncularin kullanabildigi, giris gerektiren komut. */
    void playerCommand(String name, java.util.function.BiConsumer<Player, String[]> handler) {
        command(name, (s, args) -> {
            if (s instanceof Player p) {
                if (auth.loggedIn(p)) handler.accept(p, args);
            } else {
                s.sendMessage("Bu komut sadece oyun icinden kullanilir.");
            }
        });
    }
}
