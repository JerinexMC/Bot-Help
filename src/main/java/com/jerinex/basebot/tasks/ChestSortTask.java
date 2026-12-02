package com.jerinex.basebot.tasks;

import com.jerinex.basebot.BotTask;
import com.jerinex.basebot.FakePlayerBot;
import org.bukkit.Bukkit;
import org.bukkit.Location;
import org.bukkit.Material;
import org.bukkit.Sound;
import org.bukkit.block.Block;
import org.bukkit.block.Chest;
import org.bukkit.inventory.Inventory;
import org.bukkit.inventory.ItemStack;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

public class ChestSortTask implements BotTask {
    private final FakePlayerBot bot;
    private final Chest sourceChest;
    private final List<Chest> storageChests = new ArrayList<>();
    private final Map<String, List<Chest>> categoryBuckets = new HashMap<>();

    private Chest activeTargetChest;
    private ItemStack pendingItem;
    private int cooldownTicks = 0;
    private boolean finished = false;

    public ChestSortTask(FakePlayerBot bot, Location center, int radius) {
        this.bot = bot;
        this.sourceChest = findNearestChest(center, 5);
        collectStorageChests(center, radius);
        assignBuckets();
    }

    private Chest findNearestChest(Location origin, int maxRadius) {
        Chest best = null;
        double bestDist = Double.MAX_VALUE;
        for (int x = -maxRadius; x <= maxRadius; x++) {
            for (int y = -2; y <= 3; y++) {
                for (int z = -maxRadius; z <= maxRadius; z++) {
                    Block b = origin.clone().add(x, y, z).getBlock();
                    if (b.getType() == Material.CHEST && b.getState() instanceof Chest c) {
                        double d = b.getLocation().distanceSquared(origin);
                        if (d < bestDist) {
                            bestDist = d;
                            best = c;
                        }
                    }
                }
            }
        }
        return best;
    }

    private void collectStorageChests(Location center, int radius) {
        for (int x = -radius; x <= radius; x++) {
            for (int y = -3; y <= 4; y++) {
                for (int z = -radius; z <= radius; z++) {
                    Block b = center.clone().add(x, y, z).getBlock();
                    if (b.getType() == Material.CHEST && b.getState() instanceof Chest c) {
                        if (sourceChest == null || !c.getLocation().equals(sourceChest.getLocation())) {
                            storageChests.add(c);
                        }
                    }
                }
            }
        }
    }

    private void assignBuckets() {
        String[] keys = {"BLOCKS", "GEAR", "FOOD", "VALUABLES", "MISC"};
        for (String k : keys) {
            categoryBuckets.put(k, new ArrayList<>());
        }
        for (int i = 0; i < storageChests.size(); i++) {
            String bucket = keys[i % keys.length];
            categoryBuckets.get(bucket).add(storageChests.get(i));
        }
    }

    private String classify(Material mat) {
        String name = mat.name();
        if (mat.isEdible()) return "FOOD";
        if (name.endsWith("_SWORD") || name.endsWith("_AXE") || name.endsWith("_PICKAXE")
                || name.endsWith("_SHOVEL") || name.endsWith("_HOE")
                || name.endsWith("_HELMET") || name.endsWith("_CHESTPLATE")
                || name.endsWith("_LEGGINGS") || name.endsWith("_BOOTS")
                || mat == Material.SHIELD || mat == Material.BOW || mat == Material.CROSSBOW || mat == Material.MACE) {
            return "GEAR";
        }
        if (name.contains("DIAMOND") || name.contains("EMERALD") || name.contains("NETHERITE")
                || name.contains("GOLD") || name.contains("IRON") || name.contains("ANCIENT_DEBRIS")
                || mat == Material.REDSTONE || mat == Material.LAPIS_LAZULI) {
            return "VALUABLES";
        }
        if (mat.isBlock()) return "BLOCKS";
        return "MISC";
    }

    @Override
    public boolean isFinished() {
        return finished;
    }

    @Override
    public void tick() {
        if (finished) return;
        if (sourceChest == null || storageChests.isEmpty()) {
            Bukkit.broadcastMessage("§c[BaseBot] Need a source chest and at least 1 other chest nearby to sort.");
            finished = true;
            return;
        }
        if (cooldownTicks > 0) {
            cooldownTicks--;
            return;
        }

        if (pendingItem == null) {
            Inventory srcInv = sourceChest.getBlockInventory();
            ItemStack found = null;
            int foundSlot = -1;
            for (int i = 0; i < srcInv.getSize(); i++) {
                ItemStack item = srcInv.getItem(i);
                if (item != null && item.getType() != Material.AIR) {
                    found = item.clone();
                    foundSlot = i;
                    break;
                }
            }

            if (found == null) {
                Bukkit.broadcastMessage("§a[BaseBot] Chest sorting complete!");
                finished = true;
                return;
            }

            Location srcPos = sourceChest.getLocation().add(0.5, 0, 0.5);
            if (!bot.isWithinReach(srcPos, 3.0)) {
                bot.setMoveTarget(srcPos);
                return;
            }

            srcInv.setItem(foundSlot, null);
            pendingItem = found;
            bot.setHeldItem(pendingItem.getType());
            bot.swingArm();
            sourceChest.getWorld().playSound(srcPos, Sound.BLOCK_CHEST_OPEN, 0.6f, 1.1f);
            cooldownTicks = 6;
            return;
        }

        if (activeTargetChest == null) {
            String bucket = classify(pendingItem.getType());
            List<Chest> candidates = new ArrayList<>(categoryBuckets.getOrDefault(bucket, List.of()));
            for (Chest c : storageChests) {
                if (!candidates.contains(c)) candidates.add(c);
            }
            for (Chest c : candidates) {
                if (c.getBlockInventory().firstEmpty() != -1 || hasPartialStack(c.getBlockInventory(), pendingItem)) {
                    activeTargetChest = c;
                    break;
                }
            }
            if (activeTargetChest == null) {
                Bukkit.broadcastMessage("§c[BaseBot] Nearby storage chests are full! Stopping sort.");
                finished = true;
                return;
            }
        }

        Location dstPos = activeTargetChest.getLocation().add(0.5, 0, 0.5);
        if (!bot.isWithinReach(dstPos, 3.0)) {
            bot.setMoveTarget(dstPos);
            return;
        }

        Map<Integer, ItemStack> leftover = activeTargetChest.getBlockInventory().addItem(pendingItem);
        bot.swingArm();
        activeTargetChest.getWorld().playSound(dstPos, Sound.BLOCK_CHEST_CLOSE, 0.6f, 1.0f);

        if (leftover.isEmpty()) {
            pendingItem = null;
            activeTargetChest = null;
        } else {
            pendingItem = leftover.values().iterator().next();
            activeTargetChest = null;
        }
        cooldownTicks = 6;
    }

    private boolean hasPartialStack(Inventory inv, ItemStack incoming) {
        for (ItemStack slot : inv.getContents()) {
            if (slot != null && slot.isSimilar(incoming) && slot.getAmount() < slot.getMaxStackSize()) {
                return true;
            }
        }
        return false;
    }
}
