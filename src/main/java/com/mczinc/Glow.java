package com.mczinc;

import io.netty.channel.Channel;
import io.netty.channel.ChannelHandlerContext;
import io.netty.channel.ChannelOutboundHandlerAdapter;
import io.netty.channel.ChannelPromise;
import io.papermc.paper.event.player.PlayerTrackEntityEvent;
import net.minecraft.network.protocol.Packet;
import net.minecraft.network.protocol.game.ClientGamePacketListener;
import net.minecraft.network.protocol.game.ClientboundBundlePacket;
import net.minecraft.network.protocol.game.ClientboundSetEntityDataPacket;
import net.minecraft.network.syncher.EntityDataSerializers;
import net.minecraft.network.syncher.SynchedEntityData;
import net.minecraft.server.level.ServerPlayer;
import org.bukkit.Bukkit;
import org.bukkit.craftbukkit.entity.CraftPlayer;
import org.bukkit.entity.Player;
import org.bukkit.event.EventHandler;
import org.bukkit.event.Listener;
import org.bukkit.event.player.PlayerQuitEvent;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.UUID;
import java.util.concurrent.ConcurrentHashMap;

/**
 * Takim arkadaslarini sadece kendi takimina parlak gosterir.
 * Sunucudaki oyuncunun durumu degismez; yalnizca izleyene giden paket degistirilir.
 */
final class Glow implements Listener {
    private static final String HANDLER = "mczinc_glow";
    private static final byte GLOW_BIT = 0x40;

    private static final class Rewriter extends ChannelOutboundHandlerAdapter {
        final Set<Integer> ids = ConcurrentHashMap.newKeySet();

        @Override
        public void write(ChannelHandlerContext ctx, Object msg, ChannelPromise promise) throws Exception {
            super.write(ctx, rewrite(msg), promise);
        }

        @SuppressWarnings("unchecked")
        private Object rewrite(Object msg) {
            if (ids.isEmpty()) return msg;
            if (msg instanceof ClientboundSetEntityDataPacket packet && ids.contains(packet.id())) {
                List<SynchedEntityData.DataValue<?>> values = new ArrayList<>(packet.packedItems());
                for (int i = 0; i < values.size(); i++) {
                    SynchedEntityData.DataValue<?> value = values.get(i);
                    if (value.id() == 0 && value.value() instanceof Byte flags) {
                        values.set(i, flagsValue((byte) (flags | GLOW_BIT)));
                    }
                }
                return new ClientboundSetEntityDataPacket(packet.id(), values);
            }
            if (msg instanceof ClientboundBundlePacket bundle) {
                List<Packet<? super ClientGamePacketListener>> packets = new ArrayList<>();
                for (Packet<? super ClientGamePacketListener> sub : bundle.subPackets()) {
                    packets.add((Packet<? super ClientGamePacketListener>) rewrite(sub));
                }
                return new ClientboundBundlePacket(packets);
            }
            return msg;
        }
    }

    private final MCZinc plugin;
    private final Map<UUID, Rewriter> rewriters = new HashMap<>();

    Glow(MCZinc plugin) {
        this.plugin = plugin;
    }

    void start() {
        // Egilme, kosma vb. durumlarda kaybolmasin diye duzenli tazelenir
        Bukkit.getScheduler().runTaskTimer(plugin, this::refresh, 40L, 40L);
    }

    private boolean shouldGlow(Player viewer, Player target) {
        if (!plugin.getConfig().getBoolean("takim.parlama", true)) return false;
        if (viewer.equals(target) || !plugin.auth.loggedIn(viewer) || !plugin.auth.loggedIn(target)) return false;
        Data.Profile profile = plugin.data.get(viewer);
        return !profile.glowHidden && profile.team != null && profile.team == plugin.teams.teamOf(target);
    }

    private static SynchedEntityData.DataValue<Byte> flagsValue(byte flags) {
        return new SynchedEntityData.DataValue<>(0, EntityDataSerializers.BYTE, flags);
    }

    private static void send(Player viewer, Player target, boolean glowing) {
        ServerPlayer handle = ((CraftPlayer) target).getHandle();
        byte flags = 0;
        List<SynchedEntityData.DataValue<?>> current = handle.getEntityData().getNonDefaultValues();
        if (current != null) {
            for (SynchedEntityData.DataValue<?> value : current) {
                if (value.id() == 0 && value.value() instanceof Byte b) flags = b;
            }
        }
        if (glowing) flags |= GLOW_BIT;
        ((CraftPlayer) viewer).getHandle().connection.send(
                new ClientboundSetEntityDataPacket(handle.getId(), List.of(flagsValue(flags))));
    }

    private Rewriter rewriter(Player p) {
        return rewriters.computeIfAbsent(p.getUniqueId(), id -> {
            Rewriter rewriter = new Rewriter();
            Channel channel = ((CraftPlayer) p).getHandle().connection.connection.channel;
            channel.eventLoop().execute(() -> {
                if (channel.pipeline().get(HANDLER) != null) channel.pipeline().remove(HANDLER);
                if (channel.pipeline().get("packet_handler") != null) {
                    channel.pipeline().addBefore("packet_handler", HANDLER, rewriter);
                }
            });
            return rewriter;
        });
    }

    void refresh() {
        for (Player viewer : Bukkit.getOnlinePlayers()) {
            Rewriter rewriter = rewriter(viewer);
            Set<Integer> wanted = new HashSet<>();
            for (Player target : viewer.getWorld().getPlayers()) {
                if (shouldGlow(viewer, target) && viewer.canSee(target)) {
                    wanted.add(target.getEntityId());
                    rewriter.ids.add(target.getEntityId());
                    send(viewer, target, true);
                } else if (rewriter.ids.remove(target.getEntityId())) {
                    send(viewer, target, false);
                }
            }
            rewriter.ids.retainAll(wanted);
        }
    }

    @EventHandler
    public void onTrack(PlayerTrackEntityEvent e) {
        if (!(e.getEntity() instanceof Player target)) return;
        Player viewer = e.getPlayer();
        if (!shouldGlow(viewer, target)) return;
        rewriter(viewer).ids.add(target.getEntityId());
        Bukkit.getScheduler().runTask(plugin, () -> {
            if (viewer.isOnline() && target.isOnline() && shouldGlow(viewer, target)) send(viewer, target, true);
        });
    }

    @EventHandler
    public void onQuit(PlayerQuitEvent e) {
        rewriters.remove(e.getPlayer().getUniqueId());
    }

    void shutdown() {
        for (Player p : Bukkit.getOnlinePlayers()) {
            Rewriter rewriter = rewriters.remove(p.getUniqueId());
            if (rewriter == null) continue;
            rewriter.ids.clear();
            Channel channel = ((CraftPlayer) p).getHandle().connection.connection.channel;
            channel.eventLoop().execute(() -> {
                if (channel.pipeline().get(HANDLER) != null) channel.pipeline().remove(HANDLER);
            });
        }
    }
}
