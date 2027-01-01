package com.mczinc;

import org.bukkit.Bukkit;
import org.bukkit.entity.Player;

import java.util.UUID;

/** Floodgate kuruluysa Bedrock oyuncusunu tanir (derleme bagimliligi olmadan). */
final class Bedrock {
    private Bedrock() {
    }

    static boolean is(Player p) {
        if (!Bukkit.getPluginManager().isPluginEnabled("floodgate")) return false;
        try {
            Class<?> api = Class.forName("org.geysermc.floodgate.api.FloodgateApi");
            Object instance = api.getMethod("getInstance").invoke(null);
            return (boolean) api.getMethod("isFloodgatePlayer", UUID.class).invoke(instance, p.getUniqueId());
        } catch (ReflectiveOperationException e) {
            return false;
        }
    }
}
