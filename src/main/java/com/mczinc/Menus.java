package com.mczinc;

import io.papermc.paper.event.player.AsyncChatEvent;
import net.kyori.adventure.text.serializer.plain.PlainTextComponentSerializer;
import org.bukkit.Bukkit;
import org.bukkit.entity.Player;
import org.bukkit.event.EventHandler;
import org.bukkit.event.EventPriority;
import org.bukkit.event.Listener;
import org.bukkit.event.inventory.ClickType;
import org.bukkit.event.inventory.InventoryClickEvent;
import org.bukkit.event.inventory.InventoryCloseEvent;
import org.bukkit.event.inventory.InventoryDragEvent;
import org.bukkit.event.player.PlayerQuitEvent;

import java.util.Map;
import java.util.UUID;
import java.util.concurrent.ConcurrentHashMap;
import java.util.function.Consumer;

/** Menu tiklamalari ve sohbetten deger isteme. */
final class Menus implements Listener {
    private final MCZinc plugin;
    private final Map<UUID, Consumer<String>> prompts = new ConcurrentHashMap<>();

    Menus(MCZinc plugin) {
        this.plugin = plugin;
    }

    void prompt(Player p, String question, Consumer<String> answer) {
        p.closeInventory();
        prompts.put(p.getUniqueId(), answer);
        plugin.say(p, "<yellow>" + question + " <gray>(sohbete yaz, vazgecmek icin: iptal)");
    }

    @EventHandler(priority = EventPriority.LOWEST)
    public void onChat(AsyncChatEvent e) {
        Consumer<String> answer = prompts.remove(e.getPlayer().getUniqueId());
        if (answer == null) return;
        e.setCancelled(true);
        String text = PlainTextComponentSerializer.plainText().serialize(e.message()).trim();
        Bukkit.getScheduler().runTask(plugin, () -> {
            if (!e.getPlayer().isOnline() || text.equalsIgnoreCase("iptal")) return;
            answer.accept(text);
        });
    }

    @EventHandler
    public void onQuit(PlayerQuitEvent e) {
        prompts.remove(e.getPlayer().getUniqueId());
    }

    @EventHandler(priority = EventPriority.LOW)
    public void onClick(InventoryClickEvent e) {
        if (!(e.getView().getTopInventory().getHolder() instanceof Menu menu)) return;
        int raw = e.getRawSlot();
        int size = e.getView().getTopInventory().getSize();
        boolean free = menu.freeSlots > 0 && e.getClick() != ClickType.DOUBLE_CLICK
                && (raw >= size || raw < 0 || raw < menu.freeSlots);
        if (free) {
            if (menu.onChange != null) Bukkit.getScheduler().runTask(plugin, menu.onChange);
            return;
        }
        e.setCancelled(true);
        Consumer<InventoryClickEvent> action = menu.actions.get(raw);
        if (action == null) return;
        // Menu degistiren islemler bir tick sonra yapilir
        Bukkit.getScheduler().runTask(plugin, () -> {
            if (e.getWhoClicked().getOpenInventory().getTopInventory().getHolder() == menu) action.accept(e);
        });
    }

    @EventHandler(priority = EventPriority.LOW)
    public void onDrag(InventoryDragEvent e) {
        if (!(e.getView().getTopInventory().getHolder() instanceof Menu menu)) return;
        int size = e.getView().getTopInventory().getSize();
        for (int raw : e.getRawSlots()) {
            if (menu.freeSlots == 0 || (raw < size && raw >= menu.freeSlots)) {
                e.setCancelled(true);
                return;
            }
        }
        if (menu.onChange != null) Bukkit.getScheduler().runTask(plugin, menu.onChange);
    }

    @EventHandler
    public void onClose(InventoryCloseEvent e) {
        if (e.getInventory().getHolder() instanceof Menu menu && menu.onClose != null
                && e.getPlayer() instanceof Player p) {
            menu.onClose.accept(p);
        }
    }
}
