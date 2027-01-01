package com.mczinc;

import org.apache.logging.log4j.LogManager;
import org.apache.logging.log4j.core.LogEvent;
import org.apache.logging.log4j.core.Logger;
import org.apache.logging.log4j.core.filter.AbstractFilter;
import org.bukkit.Bukkit;
import org.bukkit.entity.Player;
import org.bukkit.event.EventHandler;
import org.bukkit.event.EventPriority;
import org.bukkit.event.Listener;
import org.bukkit.event.player.AsyncPlayerPreLoginEvent;
import org.bukkit.event.player.PlayerJoinEvent;
import org.bukkit.event.player.PlayerQuitEvent;
import org.bukkit.potion.PotionEffect;
import org.bukkit.potion.PotionEffectType;
import org.bukkit.scheduler.BukkitRunnable;

import javax.crypto.SecretKeyFactory;
import javax.crypto.spec.PBEKeySpec;
import java.security.GeneralSecurityException;
import java.security.MessageDigest;
import java.security.SecureRandom;
import java.util.Base64;
import java.util.HashMap;
import java.util.HashSet;
import java.util.Locale;
import java.util.Map;
import java.util.Set;
import java.util.UUID;
import java.util.concurrent.ConcurrentHashMap;
import java.util.regex.Pattern;

final class Auth implements Listener {
    private static final int ITERATIONS = 120_000;
    private static final Pattern SECRET_COMMAND = Pattern.compile(
            "issued server command: /(mczinc:)?(login|giris|register|kayit|sifredegistir)\\b", Pattern.CASE_INSENSITIVE);

    private final MCZinc plugin;
    private final Set<UUID> loggedIn = ConcurrentHashMap.newKeySet();
    private final Set<String> loggedNames = ConcurrentHashMap.newKeySet();
    private final Map<String, Long> blockedAddresses = new ConcurrentHashMap<>();
    private final Map<String, Integer> failures = new HashMap<>();
    private final Set<UUID> busy = new HashSet<>();

    Auth(MCZinc plugin) {
        this.plugin = plugin;
    }

    boolean loggedIn(Player p) {
        return loggedIn.contains(p.getUniqueId());
    }

    /** Sifreler konsola ve log dosyasina yazilmasin. */
    void installLogFilter() {
        ((Logger) LogManager.getRootLogger()).addFilter(new AbstractFilter() {
            @Override
            public Result filter(LogEvent event) {
                if (event == null || event.getMessage() == null) return Result.NEUTRAL;
                String message = event.getMessage().getFormattedMessage();
                return message != null && SECRET_COMMAND.matcher(message).find() ? Result.DENY : Result.NEUTRAL;
            }
        });
    }

    void shutdown() {
        for (Player p : Bukkit.getOnlinePlayers()) p.removePotionEffect(PotionEffectType.BLINDNESS);
    }

    void commands() {
        plugin.command("register", (s, args) -> {
            if (s instanceof Player p) register(p, args);
        }, (s, a) -> java.util.List.of());
        plugin.command("login", (s, args) -> {
            if (s instanceof Player p) login(p, args);
        }, (s, a) -> java.util.List.of());
        plugin.command("sifredegistir", (s, args) -> {
            if (s instanceof Player p && loggedIn(p)) changePassword(p, args);
        }, (s, a) -> java.util.List.of());
    }

    private void register(Player p, String[] args) {
        Data.Profile profile = plugin.data.get(p);
        if (loggedIn(p)) {
            plugin.msg(p, "zaten-giris");
        } else if (profile.password != null) {
            plugin.msg(p, "zaten-kayitli");
        } else if (args.length != 2) {
            plugin.msg(p, "kayit-ol");
        } else if (!args[0].equals(args[1])) {
            plugin.msg(p, "sifre-uyusmuyor");
        } else if (args[0].length() < minLength()) {
            plugin.msg(p, "sifre-kisa", "n", minLength());
        } else {
            String password = args[0];
            later(p, () -> hash(password), hash -> {
                if (profile.password != null) return;
                profile.password = hash;
                plugin.data.save(true);
                succeed(p);
            });
        }
    }

    private void login(Player p, String[] args) {
        Data.Profile profile = plugin.data.get(p);
        if (loggedIn(p)) {
            plugin.msg(p, "zaten-giris");
        } else if (profile.password == null) {
            plugin.msg(p, "kayitli-degil");
        } else if (args.length != 1) {
            plugin.msg(p, "giris-yap");
        } else {
            String password = args[0];
            String stored = profile.password;
            later(p, () -> verify(password, stored), ok -> {
                if (ok) {
                    failures.remove(p.getName().toLowerCase(Locale.ROOT));
                    succeed(p);
                    return;
                }
                int max = plugin.getConfig().getInt("giris.max-deneme", 5);
                int count = failures.merge(p.getName().toLowerCase(Locale.ROOT), 1, Integer::sum);
                if (count >= max) {
                    failures.remove(p.getName().toLowerCase(Locale.ROOT));
                    blockedAddresses.put(address(p), System.currentTimeMillis() + 5 * 60_000L);
                    p.kick(Text.c(plugin.text("cok-deneme")));
                } else {
                    plugin.msg(p, "sifre-yanlis", "n", max - count);
                }
            });
        }
    }

    private void changePassword(Player p, String[] args) {
        Data.Profile profile = plugin.data.get(p);
        if (args.length != 2) {
            plugin.say(p, "<red>Kullanim: /sifredegistir <eski> <yeni>");
            return;
        }
        if (args[1].length() < minLength()) {
            plugin.msg(p, "sifre-kisa", "n", minLength());
            return;
        }
        String stored = profile.password;
        later(p, () -> stored == null || verify(args[0], stored) ? hash(args[1]) : "", result -> {
            if (result.isEmpty()) {
                plugin.say(p, "<red>Eski sifre yanlis.");
                return;
            }
            profile.password = result;
            plugin.data.save(true);
            plugin.msg(p, "sifre-degisti");
        });
    }

    private int minLength() {
        return plugin.getConfig().getInt("giris.min-sifre-uzunlugu", 6);
    }

    /** Agir sifre islemini arka planda yapar, sonucu ana threadde isler. */
    private <T> void later(Player p, java.util.function.Supplier<T> work, java.util.function.Consumer<T> done) {
        if (!busy.add(p.getUniqueId())) {
            plugin.msg(p, "bekle");
            return;
        }
        Bukkit.getScheduler().runTaskAsynchronously(plugin, () -> {
            T result = work.get();
            Bukkit.getScheduler().runTask(plugin, () -> {
                busy.remove(p.getUniqueId());
                if (p.isOnline()) done.accept(result);
            });
        });
    }

    private void succeed(Player p) {
        loggedIn.add(p.getUniqueId());
        loggedNames.add(p.getName().toLowerCase(Locale.ROOT));
        p.removePotionEffect(PotionEffectType.BLINDNESS);
        plugin.data.dirty();
        plugin.msg(p, "giris-basarili", "oyuncu", p.getName());
        plugin.teams.afterLogin(p);
    }

    @EventHandler
    public void onPreLogin(AsyncPlayerPreLoginEvent e) {
        String name = e.getName().toLowerCase(Locale.ROOT);
        Long until = blockedAddresses.get(e.getAddress().getHostAddress());
        if (until != null && until > System.currentTimeMillis()) {
            e.disallow(AsyncPlayerPreLoginEvent.Result.KICK_OTHER, Text.c(plugin.text("cok-deneme")));
            return;
        }
        if (loggedNames.contains(name)) {
            e.disallow(AsyncPlayerPreLoginEvent.Result.KICK_OTHER, Text.c(plugin.text("zaten-oyunda")));
            return;
        }
        Data.Profile known = plugin.data.byName(e.getName());
        if (known != null && known.password != null && !known.name.equals(e.getName())) {
            e.disallow(AsyncPlayerPreLoginEvent.Result.KICK_OTHER,
                    Text.c(plugin.text("nick-farkli", "isim", known.name)));
        }
    }

    @EventHandler(priority = EventPriority.LOW)
    public void onJoin(PlayerJoinEvent e) {
        Player p = e.getPlayer();
        Data.Profile profile = plugin.data.get(p);
        if (plugin.getConfig().getBoolean("giris.bedrock-otomatik-giris", true) && Bedrock.is(p)) {
            Bukkit.getScheduler().runTask(plugin, () -> {
                if (p.isOnline()) succeed(p);
            });
            return;
        }
        p.addPotionEffect(new PotionEffect(PotionEffectType.BLINDNESS, PotionEffect.INFINITE_DURATION, 0, false, false));
        int timeout = plugin.getConfig().getInt("giris.sure-saniye", 60);
        new BukkitRunnable() {
            int seconds;

            @Override
            public void run() {
                if (!p.isOnline() || loggedIn(p)) {
                    cancel();
                } else if (seconds >= timeout) {
                    p.kick(Text.c(plugin.text("giris-suresi")));
                    cancel();
                } else {
                    if (seconds % 5 == 0) plugin.msg(p, profile.password == null ? "kayit-ol" : "giris-yap");
                    seconds++;
                }
            }
        }.runTaskTimer(plugin, 10L, 20L);
    }

    @EventHandler(priority = EventPriority.MONITOR)
    public void onQuit(PlayerQuitEvent e) {
        Player p = e.getPlayer();
        if (loggedIn.remove(p.getUniqueId())) {
            loggedNames.remove(p.getName().toLowerCase(Locale.ROOT));
        } else {
            p.removePotionEffect(PotionEffectType.BLINDNESS);
        }
    }

    private static String address(Player p) {
        return p.getAddress() == null ? "" : p.getAddress().getAddress().getHostAddress();
    }

    static String hash(String password) {
        byte[] salt = new byte[16];
        new SecureRandom().nextBytes(salt);
        Base64.Encoder b64 = Base64.getEncoder();
        return ITERATIONS + ":" + b64.encodeToString(salt) + ":" + b64.encodeToString(pbkdf2(password, salt, ITERATIONS));
    }

    static boolean verify(String password, String stored) {
        String[] parts = stored.split(":");
        if (parts.length != 3) return false;
        byte[] salt = Base64.getDecoder().decode(parts[1]);
        byte[] expected = Base64.getDecoder().decode(parts[2]);
        return MessageDigest.isEqual(expected, pbkdf2(password, salt, Integer.parseInt(parts[0])));
    }

    private static byte[] pbkdf2(String password, byte[] salt, int iterations) {
        try {
            PBEKeySpec spec = new PBEKeySpec(password.toCharArray(), salt, iterations, 256);
            return SecretKeyFactory.getInstance("PBKDF2WithHmacSHA256").generateSecret(spec).getEncoded();
        } catch (GeneralSecurityException e) {
            throw new IllegalStateException(e);
        }
    }
}
