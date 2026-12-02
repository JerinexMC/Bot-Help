package com.jerinex.basebot.tasks;

import com.jerinex.basebot.BotTask;
import com.jerinex.basebot.FakePlayerBot;
import org.bukkit.Bukkit;
import org.bukkit.Location;
import org.bukkit.Material;
import org.bukkit.Sound;
import org.bukkit.block.Block;
import org.bukkit.block.BlockFace;
import org.bukkit.block.Chest;
import org.bukkit.inventory.Inventory;
import org.bukkit.inventory.ItemStack;

import java.util.ArrayDeque;
import java.util.Deque;
import java.util.HashMap;
import java.util.Map;

public class GapFillTask implements BotTask {
    private static final BlockFace[] NEIGHBORS = {
            BlockFace.DOWN, BlockFace.UP, BlockFace.NORTH, BlockFace.SOUTH, BlockFace.EAST, BlockFace.WEST
    };

    private final FakePlayerBot bot;
    private final Deque<GapTarget> queue = new ArrayDeque<>();
    private GapTarget currentGap;
    private int cooldownTicks = 0;
    private boolean finished = false;

    private record GapTarget(Location blockLoc, Material fillMaterial) {}

    public GapFillTask(FakePlayerBot bot, int radius) {
        this.bot = bot;
        scanGaps(bot.getBukkitEntity().getLocation(), radius);
    }

    private void scanGaps(Location origin, int radius) {
        for (int x = -radius; x <= radius; x++) {
            for (int y = -2; y <= 3; y++) {
                for (int z = -radius; z <= radius; z++) {
                    Block b = origin.clone().add(x, y, z).getBlock();
                    if (b.getType() == Material.AIR || b.getType() == Material.CAVE_AIR) {
                        Material matched = detectSurroundingMaterial(b);
                        if (matched != null) {
                            queue.add(new GapTarget(b.getLocation(), matched));
                        }
                    }
                }
            }
        }
    }

    private Material detectSurroundingMaterial(Block gap) {
        Map<Material, Integer> counts = new HashMap<>();
        for (BlockFace face : NEIGHBORS) {
            Block adj = gap.getRelative(face);
            Material mat = adj.getType();
            if (mat.isSolid() && mat.isOccluding()) {
                counts.put(mat, counts.getOrDefault(mat, 0) + 1);
            }
        }
        Material best = null;
        int bestCount = 0;
        for (Map.Entry<Material, Integer> entry : counts.entrySet()) {
            if (entry.getValue() >= 2 && entry.getValue() > bestCount) {
                best = entry.getKey();
                bestCount = entry.getValue();
            }
        }
        return best;
    }

    private boolean pullMaterialFromNearbyChest(Material mat) {
        Location center = bot.getBukkitEntity().getLocation();
        for (int x = -6; x <= 6; x++) {
            for (int y = -2; y <= 3; y++) {
                for (int z = -6; z <= 6; z++) {
                    Block b = center.clone().add(x, y, z).getBlock();
                    if (b.getType() == Material.CHEST && b.getState() instanceof Chest chest) {
                        Inventory inv = chest.getBlockInventory();
                        for (int i = 0; i < inv.getSize(); i++) {
                            ItemStack item = inv.getItem(i);
                            if (item != null && item.getType() == mat && item.getAmount() > 0) {
                                item.setAmount(item.getAmount() - 1);
                                inv.setItem(i, item.getAmount() > 0 ? item : null);
                                return true;
                            }
                        }
                    }
                }
            }
        }
        return false;
    }

    @Override
    public boolean isFinished() {
        return finished;
    }

    @Override
    public void tick() {
        if (finished) return;
        if (cooldownTicks > 0) {
            cooldownTicks--;
            return;
        }

        if (currentGap == null) {
            currentGap = queue.pollFirst();
            if (currentGap == null) {
                Bukkit.broadcastMessage("§a[BaseBot] No matching wall/floor gaps left to patch!");
                finished = true;
                return;
            }
        }

        Block targetBlock = currentGap.blockLoc().getBlock();
        if (targetBlock.getType() != Material.AIR && targetBlock.getType() != Material.CAVE_AIR) {
            currentGap = null;
            return;
        }

        Location standSpot = currentGap.blockLoc().clone().add(0.5, 0, 0.5);
        if (!bot.isWithinReach(standSpot, 3.5)) {
            bot.setMoveTarget(standSpot);
            return;
        }

        Material needed = currentGap.fillMaterial();
        if (!pullMaterialFromNearbyChest(needed)) {
            Bukkit.broadcastMessage("§e[BaseBot] Out of §f" + needed.name() + " §ein nearby chests for a gap; skipping.");
            currentGap = null;
            return;
        }

        bot.setHeldItem(needed);
        bot.swingArm();
        targetBlock.setType(needed);
        targetBlock.getWorld().playSound(standSpot, Sound.BLOCK_STONE_PLACE, 0.8f, 1.0f);
        currentGap = null;
        cooldownTicks = 6;
    }
}
