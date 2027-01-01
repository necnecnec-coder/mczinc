package com.mczinc;

import net.kyori.adventure.text.Component;
import net.kyori.adventure.text.format.NamedTextColor;
import org.bukkit.Bukkit;
import org.bukkit.Location;
import org.bukkit.Material;
import org.bukkit.World;
import org.bukkit.command.CommandSender;
import org.bukkit.entity.Player;
import org.bukkit.inventory.ItemStack;
import org.bukkit.inventory.meta.SkullMeta;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;
import java.util.Locale;
import java.util.function.IntConsumer;

/** /admin: her sey buradan ayarlanir. */
final class AdminMenus {
    private final MCZinc plugin;

    AdminMenus(MCZinc plugin) {
        this.plugin = plugin;
    }

    private Menu menu(String title, int rows) {
        return new Menu("<dark_gray>" + title, rows);
    }

    private void back(Menu menu, Player p, int slot) {
        menu.set(slot, Text.item(Material.ARROW, "<gray>Geri"), e -> openMain(p));
    }

    private static String mark(boolean ok) {
        return ok ? "<green>✔ " : "<red>✘ ";
    }

    private static String onOff(boolean on) {
        return on ? "<green>Açık" : "<red>Kapalı";
    }

    private void setConfig(String path, Object value) {
        plugin.getConfig().set(path, value);
        plugin.saveConfig();
    }

    void openMain(Player p) {
        Menu menu = menu("MCZinc Yönetim", 4);
        menu.set(10, Text.item(Material.RED_BANNER, "<yellow>Takımlar", "<gray>Merkez, lider, açıklama"), e -> teams(p));
        menu.set(11, Text.item(Material.COMPASS, "<yellow>Konumlar ve Dünyalar", "<gray>Lobi, düello, warp, dünya"), e -> places(p));
        menu.set(12, Text.item(Material.IRON_BARS, "<yellow>Harita Sınırı", "<gray>Haritayı ikiye böl"), e -> border(p));
        menu.set(13, Text.item(Material.NAME_TAG, "<yellow>Rütbe ve Yetkiler", "<gray>Önek ve izinler"), e -> ranks(p));
        menu.set(14, Text.item(Material.PLAYER_HEAD, "<yellow>Oyuncular"), e -> players(p, 0));
        menu.set(15, Text.item(Material.CHEST, "<yellow>Kasalar", "<gray>İçerik, fiyat, alım hakkı"), e -> crates(p));
        menu.set(16, Text.item(Material.EMERALD, "<yellow>Satış Fiyatları"), e -> prices(p, 0, ""));
        menu.set(21, Text.item(Material.COMPARATOR, "<yellow>Ayarlar"), e -> settings(p));

        menu.set(22, Text.item(Material.OAK_SIGN, "<yellow>Ekran Yazıları", "<gray>Arada bir çıkan yazılar"), e -> screen(p));

        List<String> setup = new ArrayList<>();
        setup.add(mark(plugin.places.has("lobi")) + "Lobi");
        for (Team t : Team.values()) setup.add(mark(plugin.places.has("merkez-" + t.id)) + t.title + " merkezi");
        boolean arena = plugin.places.warp("duello") != null
                || (plugin.places.has("duello1") && plugin.places.has("duello2"));
        setup.add(mark(arena) + "Düello alanı");
        setup.add(mark(plugin.places.warp("duello") != null) + "/warp duello (izleyici noktası)");
        for (String id : plugin.crates.crates.keySet()) setup.add(mark(plugin.crates.hasPoint(id)) + "Kasa " + id + " haritada");
        setup.add(mark(plugin.getConfig().getBoolean("sinir.aktif")) + "Harita sınırı (isteğe bağlı)");
        menu.set(23, Text.named(new ItemStack(Material.BOOK), "<gold>Kurulum durumu", setup));
        menu.fill(0, 36);
        menu.open(p);
    }

    // ---- takimlar ----

    private void teams(Player p) {
        Menu menu = menu("Takımlar", 3);
        for (Team t : Team.values()) {
            menu.set(t == Team.KIRMIZI ? 11 : 15, Text.item(t.block, t.tag + t.title + " Takım",
                    "<gray>Lider: <white>" + Text.esc(plugin.teams.leaderName(t)),
                    "<gray>Üye: <white>" + plugin.teams.memberCount(t),
                    mark(plugin.places.has("merkez-" + t.id)) + "Merkez",
                    "",
                    "<yellow>Sol tık: merkezi buraya ayarla",
                    "<yellow>Sağ tık: açıklamayı değiştir",
                    "<yellow>Shift + tık: lideri kaldır"), e -> {
                if (e.isShiftClick()) {
                    plugin.teams.setLeader(t, null);
                    teams(p);
                } else if (e.isRightClick()) {
                    plugin.menus.prompt(p, "Açıklamayı yaz (satırları | ile ayır)", text -> {
                        plugin.teams.setInfo(t, Arrays.stream(text.split("\\|")).map(s -> "<gray>" + s.trim()).toList());
                        teams(p);
                    });
                } else {
                    plugin.places.set("merkez-" + t.id, p.getLocation());
                    teams(p);
                }
            });
        }
        back(menu, p, 22);
        menu.fill(0, 27);
        menu.open(p);
    }

    // ---- konumlar ----

    private void point(Menu menu, Player p, int slot, Material icon, String key, String title) {
        menu.set(slot, Text.item(icon, mark(plugin.places.has(key)) + title, "<yellow>Tıkla: durduğun yere ayarla"), e -> {
            plugin.places.set(key, p.getLocation());
            places(p);
        });
    }

    private void places(Player p) {
        Menu menu = menu("Konumlar ve Dünyalar", 6);
        point(menu, p, 1, Material.BEACON, "lobi", "Lobi (ana doğma)");
        point(menu, p, 3, Material.IRON_SWORD, "duello1", "Düello 1. oyuncu");
        point(menu, p, 5, Material.DIAMOND_SWORD, "duello2", "Düello 2. oyuncu");
        menu.set(7, Text.item(Material.ENDER_EYE, "<green>Yeni warp ekle", "<gray>Durduğun yere",
                "<gray>İzleyici noktası için adı: duello"), e -> {
            Location here = p.getLocation();
            plugin.menus.prompt(p, "Warp adı", name -> {
                if (!plugin.places.setWarp(name, here)) plugin.say(p, "<red>Geçersiz ad.");
                places(p);
            });
        });
        int slot = 9;
        for (String warp : plugin.places.warps()) {
            if (slot >= 27) break;
            menu.set(slot++, Text.item(Material.ENDER_PEARL, "<aqua>Warp: " + warp,
                    "<yellow>Tık: ışınlan", "<red>Shift + sağ tık: sil"), e -> {
                if (e.isShiftClick() && e.isRightClick()) {
                    plugin.places.setWarp(warp, null);
                    places(p);
                } else if (plugin.places.warp(warp) != null) {
                    p.closeInventory();
                    p.teleport(plugin.places.warp(warp));
                }
            });
        }
        slot = 27;
        for (World world : Bukkit.getWorlds()) {
            if (slot >= 45) break;
            menu.set(slot++, Text.item(Material.GRASS_BLOCK, "<green>Dünya: " + Text.esc(world.getName()),
                    "<yellow>Tık: ışınlan"), e -> {
                p.closeInventory();
                p.teleport(world.getSpawnLocation());
            });
        }
        menu.set(49, Text.item(Material.CRAFTING_TABLE, "<green>Dünya oluştur / yükle",
                "<gray>Yaz: isim tür", "<gray>Türler: " + String.join(", ", Places.WORLD_TYPES)), e ->
                plugin.menus.prompt(p, "Dünya adı ve türü (örnek: maden normal)", text -> {
                    String[] parts = text.split(" ");
                    World world = plugin.places.createWorld(parts[0],
                            parts.length > 1 ? parts[1].toLowerCase(Locale.ROOT) : "normal");
                    plugin.say(p, world == null ? "<red>Dünya oluşturulamadı (ad veya tür hatalı)." : "<green>Dünya hazır.");
                    places(p);
                }));
        back(menu, p, 45);
        menu.fill(45, 54);
        menu.open(p);
    }

    // ---- sinir ----

    private void toggle(Menu menu, int slot, Material icon, String title, String path, Runnable reopen, String... lore) {
        boolean on = plugin.getConfig().getBoolean(path);
        List<String> lines = new ArrayList<>(Arrays.asList(lore));
        lines.add("<yellow>Tıkla: değiştir");
        menu.set(slot, Text.named(new ItemStack(icon), "<white>" + title + ": " + onOff(on), lines), e -> {
            setConfig(path, !on);
            plugin.teams.setupScoreboard();
            plugin.glow.refresh();
            reopen.run();
        });
    }

    private void border(Player p) {
        Menu menu = menu("Harita Sınırı", 3);
        Runnable reopen = () -> border(p);
        toggle(menu, 10, Material.IRON_BARS, "Sınır", "sinir.aktif", reopen);
        String where = plugin.getConfig().getString("sinir.dunya") + " / "
                + plugin.getConfig().getString("sinir.eksen") + " = "
                + Math.round(plugin.getConfig().getDouble("sinir.konum"));
        for (String axis : new String[]{"X", "Z"}) {
            menu.set(axis.equals("X") ? 11 : 12, Text.item(Material.STICK, "<yellow>Çizgiyi buradan geçir (" + axis + ")",
                    "<gray>Şu an: <white>" + where, "<gray>Durduğun yerin " + axis + " değeri kullanılır."), e -> {
                setConfig("sinir.dunya", p.getWorld().getName());
                setConfig("sinir.eksen", axis);
                setConfig("sinir.konum", (double) Math.round(axis.equals("X") ? p.getLocation().getX() : p.getLocation().getZ()));
                setConfig("sinir.aktif", true);
                border(p);
            });
        }
        boolean redNegative = plugin.getConfig().getBoolean("sinir.kirmizi-eksi-tarafta", true);
        menu.set(13, Text.item(redNegative ? Material.RED_WOOL : Material.BLUE_WOOL, "<yellow>Tarafları değiştir",
                "<gray>Eksi taraf: " + (redNegative ? "<red>Kırmızı" : "<blue>Mavi")), e -> {
            setConfig("sinir.kirmizi-eksi-tarafta", !redNegative);
            border(p);
        });
        toggle(menu, 14, Material.LEATHER_BOOTS, "Düşman girebilir", "sinir.dusman-girebilir", reopen,
                "<gray>Kapalıyken hazırlık/barış modu.");
        toggle(menu, 15, Material.IRON_PICKAXE, "Düşman blok kırabilir", "sinir.dusman-kirabilir", reopen);
        toggle(menu, 16, Material.TNT, "Patlama koruması", "sinir.patlama-korumasi", reopen);
        back(menu, p, 22);
        menu.fill(0, 27);
        menu.open(p);
    }

    // ---- rutbeler ----

    private void ranks(Player p) {
        Menu menu = menu("Rütbeler", 6);
        int slot = 0;
        for (Ranks.Rank rank : plugin.ranks.ranks.values()) {
            if (slot >= 45) break;
            menu.set(slot++, Text.item(Material.NAME_TAG, "<white>" + rank.id,
                    "<gray>Önek: " + rank.prefix, "<gray>Öncelik: <white>" + rank.weight,
                    "<gray>Yetki sayısı: <white>" + rank.permissions.size()), e -> rank(p, rank));
        }
        menu.set(49, Text.item(Material.LIME_DYE, "<green>Yeni rütbe"), e ->
                plugin.menus.prompt(p, "Rütbe adı", name -> {
                    Ranks.Rank created = plugin.ranks.create(name);
                    if (created == null) {
                        plugin.say(p, "<red>Geçersiz veya var olan ad.");
                        ranks(p);
                    } else {
                        rank(p, created);
                    }
                }));
        back(menu, p, 45);
        menu.fill(45, 54);
        menu.open(p);
    }

    private void rank(Player p, Ranks.Rank rank) {
        Menu menu = menu("Rütbe: " + rank.id, 6);
        int slot = 0;
        for (String node : rank.permissions) {
            if (slot >= 45) break;
            menu.set(slot++, Text.item(Material.PAPER, "<white>" + Text.esc(node), "<red>Tıkla: sil"), e -> {
                rank.permissions.remove(node);
                plugin.ranks.changed();
                rank(p, rank);
            });
        }
        menu.set(46, Text.item(Material.OAK_SIGN, "<yellow>Öneki değiştir", "<gray>Şu an: " + rank.prefix,
                "<gray>Örnek: <<gold>>[VIP] "), e ->
                plugin.menus.prompt(p, "Yeni önek (renk: <red>, <gold> ... ; boş için: yok)", text -> {
                    rank.prefix = text.equalsIgnoreCase("yok") ? "" : text + " ";
                    plugin.ranks.changed();
                    rank(p, rank);
                }));
        menu.set(48, Text.item(Material.LIME_DYE, "<green>Yetki ekle", "<gray>Örnek: essentials.fly",
                "<gray>* hepsi, -yetki yasaklar"), e ->
                plugin.menus.prompt(p, "Yetki adı", text -> {
                    if (!text.contains(" ") && !rank.permissions.contains(text)) rank.permissions.add(text);
                    plugin.ranks.changed();
                    rank(p, rank);
                }));
        menu.set(50, Text.item(Material.ANVIL, "<yellow>Öncelik: " + rank.weight,
                "<gray>Sol tık +5, sağ tık -5"), e -> {
            rank.weight += e.isRightClick() ? -5 : 5;
            plugin.ranks.changed();
            rank(p, rank);
        });
        if (!Ranks.BUILT_IN.contains(rank.id)) {
            menu.set(52, Text.item(Material.LAVA_BUCKET, "<red>Rütbeyi sil", "<gray>Shift + tık"), e -> {
                if (!e.isShiftClick()) return;
                plugin.ranks.delete(rank.id);
                ranks(p);
            });
        }
        menu.set(45, Text.item(Material.ARROW, "<gray>Geri"), e -> ranks(p));
        menu.fill(45, 54);
        menu.open(p);
    }

    // ---- oyuncular ----

    private void players(Player p, int page) {
        List<Player> online = new ArrayList<>(Bukkit.getOnlinePlayers());
        Menu menu = menu("Oyuncular", 6);
        for (int i = 0; i < 45 && page * 45 + i < online.size(); i++) {
            Player target = online.get(page * 45 + i);
            ItemStack head = new ItemStack(Material.PLAYER_HEAD);
            if (head.getItemMeta() instanceof SkullMeta meta) {
                meta.setOwningPlayer(target);
                head.setItemMeta(meta);
            }
            Data.Profile profile = plugin.data.get(target);
            menu.set(i, Text.named(head, (profile.team == null ? "<white>" : profile.team.tag) + Text.esc(target.getName()),
                    List.of("<yellow>Tıkla: yönet")), e -> player(p, profile));
        }
        if (page > 0) menu.set(48, Text.item(Material.ARROW, "<gray>Önceki"), e -> players(p, page - 1));
        if ((page + 1) * 45 < online.size()) menu.set(50, Text.item(Material.ARROW, "<gray>Sonraki"), e -> players(p, page + 1));
        back(menu, p, 45);
        menu.fill(45, 54);
        menu.open(p);
    }

    private void player(Player p, Data.Profile target) {
        Menu menu = menu("Oyuncu: " + target.name, 6);
        for (Team t : Team.values()) {
            menu.set(t == Team.KIRMIZI ? 0 : 1, Text.item(t.block, t.tag + t.title + " takımına al"), e -> {
                plugin.teams.setTeam(target, t);
                player(p, target);
            });
        }
        menu.set(2, Text.item(Material.BARRIER, "<red>Takımı sıfırla", "<gray>Tekrar seçim yapar."), e -> {
            plugin.teams.setTeam(target, null);
            player(p, target);
        });
        if (target.team != null) {
            menu.set(3, Text.item(Material.GOLDEN_HELMET, "<gold>" + target.team.title + " lideri yap"), e -> {
                plugin.teams.setLeader(target.team, target);
                player(p, target);
            });
        }
        menu.set(5, Text.item(Material.GOLD_INGOT, "<green>Para: <white>" + Text.money(target.money), "<yellow>Tıkla: ayarla"), e ->
                plugin.menus.prompt(p, "Yeni para miktarı", text -> {
                    Double value = Economy.parse(text);
                    if (value == null) {
                        plugin.msg(p, "gecersiz-sayi");
                    } else {
                        target.money = value;
                        plugin.data.dirty();
                    }
                    player(p, target);
                }));
        menu.set(7, Text.item(Material.TRIPWIRE_HOOK, "<yellow>Anahtar alım haklarını sıfırla"), e -> {
            target.bought.clear();
            plugin.data.dirty();
            plugin.say(p, "<green>Sıfırlandı.");
        });
        menu.set(8, Text.item(Material.IRON_DOOR, "<red>Şifreyi sıfırla", "<gray>Shift + tık"), e -> {
            if (!e.isShiftClick()) return;
            resetPassword(p, target);
        });
        int slot = 18;
        for (Ranks.Rank rank : plugin.ranks.ranks.values()) {
            if (Ranks.BUILT_IN.contains(rank.id) || slot >= 45) continue;
            boolean has = target.ranks.contains(rank.id);
            menu.set(slot++, Text.item(has ? Material.LIME_DYE : Material.GRAY_DYE,
                    (has ? "<green>" : "<gray>") + rank.id, "<yellow>Tıkla: " + (has ? "kaldır" : "ver")), e -> {
                if (!target.ranks.remove(rank.id)) target.ranks.add(rank.id);
                plugin.data.dirty();
                Player online = Bukkit.getPlayer(target.id);
                if (online != null && plugin.auth.loggedIn(online)) plugin.teams.apply(online);
                player(p, target);
            });
        }
        menu.set(45, Text.item(Material.ARROW, "<gray>Geri"), e -> players(p, 0));
        menu.fill(45, 54);
        menu.open(p);
    }

    private void resetPassword(CommandSender by, Data.Profile target) {
        target.password = null;
        plugin.data.save(true);
        Player online = Bukkit.getPlayer(target.id);
        if (online != null && !online.equals(by)) online.kick(Text.c("<yellow>Şifren sıfırlandı, tekrar gir ve kayıt ol."));
        plugin.say(by, "<green>Şifre sıfırlandı. Oyuncu hemen girip yeni şifre belirlemeli.");
    }

    // ---- kasalar ----

    private void crates(Player p) {
        Menu menu = menu("Kasalar", 3);
        int slot = 11;
        for (Crates.Crate crate : plugin.crates.crates.values()) {
            menu.set(slot++, Text.item(Material.CHEST, crate.name,
                    "<gray>Fiyat: <gold>" + Text.money(crate.price),
                    "<gray>Eşya: <white>" + crate.items.size(),
                    "<gray>Satış değeri: " + (plugin.crates.sellValue(crate) >= crate.price ? "<red>" : "<green>")
                            + Text.money(plugin.crates.sellValue(crate)),
                    mark(plugin.crates.hasPoint(crate.id)) + "Haritada",
                    "<yellow>Tıkla: düzenle"), e -> crate(p, crate));
        }
        menu.set(20, Text.item(Material.OAK_SIGN, "<yellow>Haritaya yerleştirme",
                "<gray>Bir bloğa bak ve yaz:", "<white>/kasa koy 1..5",
                "<white>/kasa koy market | sat | yetenek", "<white>/kasa sil"));
        back(menu, p, 22);
        menu.fill(0, 27);
        menu.open(p);
    }

    private void stepper(Menu menu, int slot, Material icon, String title, int value, IntConsumer set) {
        menu.set(slot, Text.item(icon, "<white>" + title + ": <yellow>" + value,
                "<gray>Sol tık +1, sağ tık -1"), e -> set.accept(Math.max(0, value + (e.isRightClick() ? -1 : 1))));
    }

    private void crate(Player p, Crates.Crate crate) {
        Menu menu = menu("Kasa " + crate.id, 3);
        menu.set(10, Text.item(Material.CHEST, "<yellow>İçindeki eşyalar", "<gray>Koy / al"), e -> plugin.crates.openEditor(p, crate));
        menu.set(11, Text.item(Material.GOLD_INGOT, "<yellow>Fiyat: <gold>" + Text.money(crate.price)), e ->
                plugin.menus.prompt(p, "Anahtar fiyatı", text -> {
                    Double value = Economy.parse(text);
                    if (value == null) {
                        plugin.msg(p, "gecersiz-sayi");
                    } else {
                        crate.price = value;
                        plugin.crates.changed();
                        plugin.crates.warnProfit(p, crate);
                    }
                    crate(p, crate);
                }));
        stepper(menu, 12, Material.TRIPWIRE_HOOK, "Alım hakkı (0 = sınırsız)", crate.limit, v -> {
            crate.limit = v;
            plugin.crates.changed();
            crate(p, crate);
        });
        menu.set(13, Text.item(Material.HOPPER, "<white>Mod: <yellow>" + (crate.random ? "Rastgele" : "Hepsini ver"),
                "<yellow>Tıkla: değiştir"), e -> {
            crate.random = !crate.random;
            plugin.crates.changed();
            crate(p, crate);
        });
        stepper(menu, 14, Material.SLIME_BALL, "Rastgele modda eşya sayısı", crate.picks, v -> {
            crate.picks = Math.max(1, Math.min(9, v));
            plugin.crates.changed();
            crate(p, crate);
        });
        menu.set(15, Text.item(Material.NAME_TAG, "<yellow>Adı: " + crate.name), e ->
                plugin.menus.prompt(p, "Kasa adı (renk kullanabilirsin)", text -> {
                    crate.name = text;
                    plugin.crates.changed();
                    crate(p, crate);
                }));
        menu.set(22, Text.item(Material.ARROW, "<gray>Geri"), e -> crates(p));
        menu.fill(0, 27);
        menu.open(p);
    }

    // ---- fiyatlar ----

    private void prices(Player p, int page, String search) {
        List<Material> all = plugin.economy.sellable().stream()
                .filter(m -> m.name().contains(search)).toList();
        Menu menu = menu("Satış Fiyatları", 6);
        for (int i = 0; i < 45 && page * 45 + i < all.size(); i++) {
            Material m = all.get(page * 45 + i);
            ItemStack icon = new ItemStack(m);
            if (icon.getItemMeta() == null) continue;
            menu.set(i, Text.withLore(icon, "<gray>Satış: <gold>" + Text.money(plugin.economy.price(m)),
                    "<yellow>Sol tık: değiştir", "<yellow>Sağ tık: varsayılan"), e -> {
                if (e.isRightClick()) {
                    plugin.economy.setPrice(m, null);
                    prices(p, page, search);
                } else {
                    plugin.menus.prompt(p, m.name() + " fiyatı (0 = satılamaz)", text -> {
                        Double value = Economy.parse(text);
                        if (value == null) plugin.msg(p, "gecersiz-sayi");
                        else plugin.economy.setPrice(m, value);
                        prices(p, page, search);
                    });
                }
            });
        }
        if (page > 0) menu.set(48, Text.item(Material.ARROW, "<gray>Önceki"), e -> prices(p, page - 1, search));
        if ((page + 1) * 45 < all.size()) menu.set(50, Text.item(Material.ARROW, "<gray>Sonraki"), e -> prices(p, page + 1, search));
        menu.set(49, Text.item(Material.SPYGLASS, "<yellow>Ara", "<gray>İngilizce ad: diamond, log ..."), e ->
                plugin.menus.prompt(p, "Aranacak ad (hepsi için: hepsi)", text -> prices(p, 0,
                        text.equalsIgnoreCase("hepsi") ? "" : text.toUpperCase(Locale.ROOT).replace(' ', '_'))));
        back(menu, p, 45);
        menu.fill(45, 54);
        menu.open(p);
    }

    // ---- ayarlar ----

    private void number(Menu menu, int slot, Material icon, String title, String path, int step, Runnable reopen) {
        int value = plugin.getConfig().getInt(path);
        menu.set(slot, Text.item(icon, "<white>" + title + ": <yellow>" + value,
                "<gray>Sol tık +" + step + ", sağ tık -" + step), e -> {
            setConfig(path, Math.max(0, value + (e.isRightClick() ? -step : step)));
            reopen.run();
        });
    }

    private void settings(Player p) {
        Menu menu = menu("Ayarlar", 4);
        Runnable reopen = () -> settings(p);
        toggle(menu, 0, Material.IRON_SWORD, "Dost ateşi", "takim.dost-atesi", reopen);
        toggle(menu, 1, Material.GLOWSTONE_DUST, "Takım parlaması", "takim.parlama", reopen);
        toggle(menu, 2, Material.RED_BED, "Ölünce merkezde doğ", "takim.olunce-merkezde-dog", reopen);
        toggle(menu, 3, Material.GOLDEN_HELMET, "Lider merkez ayarlar", "takim.lider-merkez-ayarlar", reopen);
        toggle(menu, 4, Material.BEDROCK, "Bedrock şifresiz giriş", "giris.bedrock-otomatik-giris", reopen);
        toggle(menu, 5, Material.DIAMOND_SWORD, "Düello sadece rakip takım", "duello.sadece-rakip-takim", reopen);
        toggle(menu, 6, Material.EXPERIENCE_BOTTLE, "Sohbette seviye", "sohbet.seviye-goster", reopen);
        number(menu, 9, Material.SCAFFOLDING, "Takım denge farkı (0 = yok)", "takim.denge-farki", 1, reopen);
        number(menu, 10, Material.ENDER_PEARL, "Işınlanma bekleme (sn)", "isinlanma.bekleme-saniye", 1, reopen);
        number(menu, 11, Material.GOLD_INGOT, "Düello ödülü", "duello.kazanan-odulu", 50, reopen);
        number(menu, 12, Material.GOLD_NUGGET, "Başlangıç parası", "ekonomi.baslangic-parasi", 50, reopen);
        number(menu, 13, Material.EMERALD, "Seviye atlama parası", "yetenek.seviye-parasi", 50, reopen);
        number(menu, 14, Material.BOOK, "Maksimum seviye", "yetenek.max-seviye", 5, reopen);
        number(menu, 15, Material.CLOCK, "Giriş süresi (sn)", "giris.sure-saniye", 15, reopen);
        back(menu, p, 31);
        menu.fill(27, 36);
        menu.open(p);
    }

    // ---- ekran yazilari ----

    private void screen(Player p) {
        Menu menu = menu("Ekran Yazıları", 6);
        List<String> lines = new ArrayList<>(plugin.announcer.lines());
        for (int i = 0; i < Math.min(45, lines.size()); i++) {
            int index = i;
            String line = lines.get(i);
            menu.set(i, Text.item(Material.PAPER, line.replace("|", " <dark_gray>- <reset>"),
                    "<yellow>Tık: kendinde dene", "<red>Shift + sağ tık: sil"), e -> {
                if (e.isShiftClick() && e.isRightClick()) {
                    lines.remove(index);
                    setConfig("ekran-yazisi.yazilar", lines);
                    screen(p);
                } else {
                    p.closeInventory();
                    plugin.announcer.show(p, line);
                }
            });
        }
        toggle(menu, 46, Material.LEVER, "Otomatik yazı", "ekran-yazisi.aktif", () -> screen(p));
        number(menu, 47, Material.CLOCK, "Kaç saniyede bir", "ekran-yazisi.aralik-saniye", 30, () -> screen(p));
        number(menu, 48, Material.COMPASS, "Ekranda kalma (sn)", "ekran-yazisi.sure-saniye", 1, () -> screen(p));
        menu.set(49, Text.item(Material.PAINTING, "<white>Stil: <yellow>" + plugin.announcer.style(),
                "<gray>" + String.join(", ", Announcer.STYLES), "<yellow>Tıkla: değiştir"), e -> {
            int now = Announcer.STYLES.indexOf(plugin.announcer.style());
            setConfig("ekran-yazisi.stil", Announcer.STYLES.get((now + 1) % Announcer.STYLES.size()));
            screen(p);
        });
        menu.set(50, Text.item(Material.LIME_DYE, "<green>Yeni yazı ekle", "<gray>üst yazı|alt yazı"), e ->
                plugin.menus.prompt(p, "Yazı (üst|alt, {oyuncu} {takim} kullanabilirsin)", text -> {
                    lines.add(text);
                    setConfig("ekran-yazisi.yazilar", lines);
                    screen(p);
                }));
        menu.set(52, Text.item(Material.BELL, "<gold>Şimdi herkese göster"), e ->
                plugin.menus.prompt(p, "Herkesin ekranında çıkacak yazı", text -> plugin.announcer.showAll(text)));
        back(menu, p, 45);
        menu.fill(45, 54);
        menu.open(p);
    }

    // ---- komut ----

    void commands() {
        plugin.command("duyuru", (s, args) -> {
            if (args.length == 0) plugin.say(s, "<red>Kullanım: /duyuru <white>üst yazı|alt yazı");
            else plugin.announcer.showAll(String.join(" ", args));
        });
        plugin.command("admin", this::command, (s, a) -> {
            if (a.length == 1) return List.of("reload", "takim", "rutbe", "para", "anahtar", "sifresifirla", "dunya");
            return null;
        });
    }

    private void command(CommandSender s, String[] a) {
        if (s instanceof Player p && !plugin.auth.loggedIn(p)) return;
        String sub = a.length == 0 ? "" : a[0].toLowerCase(Locale.ROOT);
        switch (sub) {
            case "" -> {
                if (s instanceof Player p) openMain(p);
                else help(s);
            }
            case "reload" -> {
                try {
                    plugin.reloadAll();
                    plugin.say(s, "<green>Ayarlar yeniden yüklendi.");
                } catch (IllegalStateException e) {
                    plugin.say(s, "<red>" + Text.esc(e.getMessage()));
                }
            }
            case "takim" -> {
                Data.Profile target = a.length == 3 ? plugin.data.byName(a[1]) : null;
                if (target == null) {
                    help(s);
                } else {
                    plugin.teams.setTeam(target, Team.byId(a[2]));
                    plugin.say(s, "<green>Takım güncellendi.");
                }
            }
            case "para" -> {
                Data.Profile target = a.length == 4 ? plugin.data.byName(a[2]) : null;
                Double value = a.length == 4 ? Economy.parse(a[3]) : null;
                if (target == null || value == null) {
                    help(s);
                    return;
                }
                switch (a[1].toLowerCase(Locale.ROOT)) {
                    case "ver" -> plugin.economy.add(target, value);
                    case "al" -> plugin.economy.add(target, -value);
                    case "ayarla" -> target.money = value;
                    default -> {
                        help(s);
                        return;
                    }
                }
                plugin.data.dirty();
                plugin.say(s, "<green>Yeni bakiye: " + Text.money(target.money));
            }
            case "anahtar" -> {
                Data.Profile target = a.length == 4 ? plugin.data.byName(a[1]) : null;
                Double count = a.length == 4 ? Economy.parse(a[3]) : null;
                if (target == null || count == null || !plugin.crates.crates.containsKey(a[2])) {
                    help(s);
                } else {
                    target.keys.merge(a[2], count.intValue(), Integer::sum);
                    plugin.data.dirty();
                    plugin.say(s, "<green>Anahtar verildi.");
                }
            }
            case "sifresifirla" -> {
                Data.Profile target = a.length == 2 ? plugin.data.byName(a[1]) : null;
                if (target == null) plugin.msg(s, "oyuncu-yok");
                else resetPassword(s, target);
            }
            case "rutbe" -> rankCommand(s, a);
            case "dunya" -> {
                if (a.length >= 2 && a.length <= 3) {
                    World world = plugin.places.createWorld(a[1], a.length == 3 ? a[2] : "normal");
                    if (world == null) {
                        plugin.say(s, "<red>Dünya oluşturulamadı.");
                    } else if (s instanceof Player p) {
                        p.teleport(world.getSpawnLocation());
                    }
                } else {
                    help(s);
                }
            }
            default -> help(s);
        }
    }

    private void rankCommand(CommandSender s, String[] a) {
        String action = a.length > 1 ? a[1].toLowerCase(Locale.ROOT) : "";
        Ranks.Rank rank = a.length > 2 ? plugin.ranks.ranks.get(a[2].toLowerCase(Locale.ROOT)) : null;
        if (action.equals("olustur") && a.length == 3) {
            plugin.say(s, plugin.ranks.create(a[2]) == null ? "<red>Olmadı." : "<green>Rütbe oluşturuldu.");
        } else if (rank == null) {
            help(s);
        } else if (action.equals("sil")) {
            plugin.say(s, plugin.ranks.delete(rank.id) ? "<green>Silindi." : "<red>Bu rütbe silinemez.");
        } else if (action.equals("onek") && a.length > 3) {
            rank.prefix = String.join(" ", Arrays.copyOfRange(a, 3, a.length)) + " ";
            plugin.ranks.changed();
            plugin.say(s, "<green>Önek ayarlandı.");
        } else if (action.equals("yetki") && a.length == 5) {
            if (a[3].equalsIgnoreCase("ekle") && !rank.permissions.contains(a[4])) rank.permissions.add(a[4]);
            else rank.permissions.remove(a[4]);
            plugin.ranks.changed();
            plugin.say(s, "<green>Yetkiler güncellendi.");
        } else if (action.equals("oyuncu") && a.length == 5) {
            Data.Profile target = plugin.data.byName(a[4]);
            if (target == null) {
                plugin.msg(s, "oyuncu-yok");
                return;
            }
            if (a[3].equalsIgnoreCase("ekle")) target.ranks.add(rank.id);
            else target.ranks.remove(rank.id);
            plugin.data.dirty();
            Player online = Bukkit.getPlayer(target.id);
            if (online != null && plugin.auth.loggedIn(online)) plugin.teams.apply(online);
            plugin.say(s, "<green>Oyuncu güncellendi.");
        } else {
            help(s);
        }
    }

    private void help(CommandSender s) {
        for (String line : new String[]{
                "/admin - yönetim menüsü",
                "/admin reload",
                "/duyuru <üst yazı|alt yazı>",
                "/admin takim <oyuncu> <kirmizi|mavi|sifirla>",
                "/admin para <ver|al|ayarla> <oyuncu> <miktar>",
                "/admin anahtar <oyuncu> <1-5> <adet>",
                "/admin sifresifirla <oyuncu>",
                "/admin rutbe <olustur|sil> <ad>",
                "/admin rutbe onek <ad> <önek>",
                "/admin rutbe yetki <ad> <ekle|sil> <yetki>",
                "/admin rutbe oyuncu <ad> <ekle|sil> <oyuncu>",
                "/admin dunya <ad> [normal|duz|nether|end]"}) {
            s.sendMessage(Component.text(line, NamedTextColor.YELLOW));
        }
    }
}
