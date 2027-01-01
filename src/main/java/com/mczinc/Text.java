package com.mczinc;

import net.kyori.adventure.text.Component;
import net.kyori.adventure.text.format.TextDecoration;
import net.kyori.adventure.text.minimessage.MiniMessage;
import org.bukkit.Material;
import org.bukkit.inventory.ItemFlag;
import org.bukkit.inventory.ItemStack;
import org.bukkit.inventory.meta.ItemMeta;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;
import java.util.Locale;

final class Text {
    static final MiniMessage MM = MiniMessage.miniMessage();

    private Text() {
    }

    static Component c(String s) {
        return MM.deserialize(s).decorationIfAbsent(TextDecoration.ITALIC, TextDecoration.State.FALSE);
    }

    static String esc(String s) {
        return MM.escapeTags(s);
    }

    static String money(double v) {
        return v == Math.floor(v) ? String.format(Locale.US, "%,.0f", v) : String.format(Locale.US, "%,.2f", v);
    }

    static ItemStack item(Material m, String name, String... lore) {
        return named(new ItemStack(m), name, Arrays.asList(lore));
    }

    static ItemStack named(ItemStack stack, String name, List<String> lore) {
        ItemMeta meta = stack.getItemMeta();
        if (meta == null) return stack;
        meta.displayName(c(name));
        meta.lore(lore.stream().map(Text::c).toList());
        meta.addItemFlags(ItemFlag.HIDE_ATTRIBUTES);
        stack.setItemMeta(meta);
        return stack;
    }

    /** Esyanin kendi adi ve aciklamasi korunur, altina satir eklenir. */
    static ItemStack withLore(ItemStack original, String... extra) {
        ItemStack stack = original.clone();
        ItemMeta meta = stack.getItemMeta();
        if (meta == null) return stack;
        List<Component> lore = meta.lore() == null ? new ArrayList<>() : new ArrayList<>(meta.lore());
        for (String line : extra) lore.add(c(line));
        meta.lore(lore);
        stack.setItemMeta(meta);
        return stack;
    }

    static String pretty(Material m) {
        return "<lang:" + m.translationKey() + ">";
    }
}
