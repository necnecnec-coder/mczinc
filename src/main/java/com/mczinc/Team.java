package com.mczinc;

import net.kyori.adventure.text.format.NamedTextColor;
import org.bukkit.Material;

enum Team {
    KIRMIZI("kirmizi", "Kırmızı", "<red>", NamedTextColor.RED, Material.RED_CONCRETE, Material.RED_BANNER),
    MAVI("mavi", "Mavi", "<blue>", NamedTextColor.BLUE, Material.BLUE_CONCRETE, Material.BLUE_BANNER);

    final String id;
    final String title;
    final String tag;
    final NamedTextColor color;
    final Material block;
    final Material banner;

    Team(String id, String title, String tag, NamedTextColor color, Material block, Material banner) {
        this.id = id;
        this.title = title;
        this.tag = tag;
        this.color = color;
        this.block = block;
        this.banner = banner;
    }

    Team other() {
        return this == KIRMIZI ? MAVI : KIRMIZI;
    }

    String colored() {
        return tag + title + "<reset>";
    }

    static Team byId(String id) {
        for (Team t : values()) if (t.id.equalsIgnoreCase(id)) return t;
        return null;
    }
}
