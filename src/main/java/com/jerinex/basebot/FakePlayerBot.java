package com.jerinex.basebot;

import com.mojang.authlib.GameProfile;
import net.minecraft.network.Connection;
import net.minecraft.network.protocol.PacketFlow;
import net.minecraft.network.protocol.game.*;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ClientInformation;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.server.network.CommonListenerCookie;
import net.minecraft.server.network.ServerGamePacketListenerImpl;
import net.minecraft.world.InteractionHand;
import org.bukkit.Bukkit;
import org.bukkit.Location;
import org.bukkit.Material;
import org.bukkit.craftbukkit.CraftServer;
import org.bukkit.craftbukkit.CraftWorld;
import org.bukkit.craftbukkit.entity.CraftPlayer;
import org.bukkit.craftbukkit.inventory.CraftItemStack;
import org.bukkit.entity.Player;
import org.bukkit.inventory.ItemStack;
import org.bukkit.util.Vector;

import java.nio.charset.StandardCharsets;
import java.util.EnumSet;
import java.util.List;
import java.util.UUID;

public class FakePlayerBot {
    private final String name;
    private final ServerPlayer nmsPlayer;
    private Location moveTarget;

    public FakePlayerBot(String name, Location spawnLoc) {
        this.name = name;
        MinecraftServer server = ((CraftServer) Bukkit.getServer()).getServer();
        ServerLevel level = ((CraftWorld) spawnLoc.getWorld()).getHandle();

        UUID uuid = UUID.nameUUIDFromBytes(("BaseBot:" + name).getBytes(StandardCharsets.UTF_8));
        GameProfile profile = new GameProfile(uuid, name);

        this.nmsPlayer = new ServerPlayer(server, level, profile, ClientInformation.createDefault());
        this.nmsPlayer.setPos(spawnLoc.getX(), spawnLoc.getY(), spawnLoc.getZ());
        this.nmsPlayer.setYRot(spawnLoc.getYaw());
        this.nmsPlayer.setXRot(spawnLoc.getPitch());

        Connection dummyConn = new Connection(PacketFlow.SERVERBOUND);
        CommonListenerCookie cookie = CommonListenerCookie.createInitial(profile, false);
        this.nmsPlayer.connection = new ServerGamePacketListenerImpl(server, dummyConn, this.nmsPlayer, cookie);

        level.addNewPlayer(this.nmsPlayer);
        broadcastSpawn();
    }

    public void broadcastSpawn() {
        ClientboundPlayerInfoUpdatePacket infoPacket = new ClientboundPlayerInfoUpdatePacket(
                EnumSet.of(
                        ClientboundPlayerInfoUpdatePacket.Action.ADD_PLAYER,
                        ClientboundPlayerInfoUpdatePacket.Action.UPDATE_LISTED
                ),
                List.of(nmsPlayer)
        );
        ClientboundAddEntityPacket addPacket = new ClientboundAddEntityPacket(
                nmsPlayer.getId(),
                nmsPlayer.getUUID(),
                nmsPlayer.getX(),
                nmsPlayer.getY(),
                nmsPlayer.getZ(),
                nmsPlayer.getXRot(),
                nmsPlayer.getYRot(),
                nmsPlayer.getType(),
                0,
                nmsPlayer.getDeltaMovement(),
                nmsPlayer.getYHeadRot()
        );

        for (Player online : Bukkit.getOnlinePlayers()) {
            ServerPlayer viewer = ((CraftPlayer) online).getHandle();
            viewer.connection.send(infoPacket);
            viewer.connection.send(addPacket);
        }
    }

    public void setMoveTarget(Location target) {
        this.moveTarget = target;
    }

    public boolean isWithinReach(Location target, double reach) {
        return getBukkitEntity().getLocation().distanceSquared(target) <= (reach * reach);
    }

    public void tickMovement() {
        if (moveTarget == null) return;
        Location current = getBukkitEntity().getLocation();
        if (!current.getWorld().equals(moveTarget.getWorld())) return;

        double distSq = current.distanceSquared(moveTarget);
        if (distSq <= 2.25) {
            moveTarget = null;
            return;
        }

        Vector dir = moveTarget.toVector().subtract(current.toVector()).setY(0).normalize();
        float yaw = (float) Math.toDegrees(Math.atan2(-dir.getX(), dir.getZ()));
        nmsPlayer.setYRot(yaw);
        nmsPlayer.setYHeadRot(yaw);

        Location front = current.clone().add(dir.clone().multiply(0.6));
        double stepY = 0.0;
        if (front.getBlock().getType().isSolid() && !front.clone().add(0, 1, 0).getBlock().getType().isSolid()) {
            stepY = 1.05;
        }

        double speed = 0.24;
        Location next = current.clone().add(dir.getX() * speed, stepY, dir.getZ() * speed);
        nmsPlayer.moveTo(next.getX(), next.getY(), next.getZ(), yaw, 0f);
    }

    public void swingArm() {
        nmsPlayer.swing(InteractionHand.MAIN_HAND, true);
    }

    public void setHeldItem(Material mat) {
        ItemStack item = new ItemStack(mat);
        getBukkitEntity().getInventory().setItemInMainHand(item);
        nmsPlayer.setItemInHand(InteractionHand.MAIN_HAND, CraftItemStack.asNMSCopy(item));
    }

    public Player getBukkitEntity() {
        return nmsPlayer.getBukkitEntity();
    }

    public void despawn() {
        nmsPlayer.discard();
        ClientboundPlayerInfoRemovePacket removeInfo = new ClientboundPlayerInfoRemovePacket(List.of(nmsPlayer.getUUID()));
        ClientboundRemoveEntitiesPacket removeEntity = new ClientboundRemoveEntitiesPacket(nmsPlayer.getId());
        for (Player online : Bukkit.getOnlinePlayers()) {
            ServerPlayer viewer = ((CraftPlayer) online).getHandle();
            viewer.connection.send(removeInfo);
            viewer.connection.send(removeEntity);
        }
    }
}
