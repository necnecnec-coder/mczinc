package com.mczinc;

import org.bukkit.Bukkit;
import org.bukkit.Material;
import org.bukkit.entity.Player;
import org.bukkit.event.inventory.InventoryClickEvent;
import org.bukkit.inventory.Inventory;
import org.bukkit.inventory.InventoryHolder;
import org.bukkit.inventory.ItemStack;

import java.util.HashMap;
import java.util.Map;
import java.util.function.Consumer;

final class Menu implements InventoryHolder {
    private final Inventory inventory;
    final Map<Integer, Consumer<InventoryClickEvent>> actions = new HashMap<>();
    /** Ilk kac yuva oyuncu tarafindan degistirilebilir (satis ve kasa duzenleme). */
    int freeSlots;
    Consumer<Player> onClose;
    Runnable onChange;

    Menu(String title, int rows) {
        this.inventory = Bukkit.createInventory(this, rows * 9, Text.c(title));
    }

    Menu set(int slot, ItemStack item) {
        return set(slot, item, null);
    }

    Menu set(int slot, ItemStack item, Consumer<InventoryClickEvent> action) {
        inventory.setItem(slot, item);
        if (action == null) actions.remove(slot);
        else actions.put(slot, action);
        return this;
    }

    Menu fill(int from, int to) {
        ItemStack pane = Text.item(Material.GRAY_STAINED_GLASS_PANE, " ");
        for (int i = from; i < to; i++) if (inventory.getItem(i) == null) inventory.setItem(i, pane);
        return this;
    }

    void open(Player p) {
        p.openInventory(inventory);
    }

    @Override
    public Inventory getInventory() {
        return inventory;
    }
}
