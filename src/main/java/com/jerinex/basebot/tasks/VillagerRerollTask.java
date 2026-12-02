package com.jerinex.basebot.tasks;

import com.jerinex.basebot.BotTask;
import com.jerinex.basebot.FakePlayerBot;
import org.bukkit.Bukkit;
import org.bukkit.Location;
import org.bukkit.Material;
import org.bukkit.Sound;
import org.bukkit.block.Block;
import org.bukkit.enchantments.Enchantment;
import org.bukkit.entity.Entity;
import org.bukkit.entity.Villager;
import org.bukkit.inventory.ItemStack;
import org.bukkit.inventory.MerchantRecipe;
import org.bukkit.inventory.meta.EnchantmentStorageMeta;

public class VillagerRerollTask implements BotTask {
    private final FakePlayerBot bot;
    private final Enchantment targetEnchant;
    private final int targetLevel;
    private Villager villager;
    private Block lecternBlock;
    private int cooldownTicks = 0;
    private boolean finished = false;

    public VillagerRerollTask(FakePlayerBot bot, Enchantment targetEnchant, int targetLevel) {
        this.bot = bot;
        this.targetEnchant = targetEnchant;
        this.targetLevel = targetLevel;
        locateTargets();
    }

    private void locateTargets() {
        Location loc = bot.getBukkitEntity().getLocation();
        double closestVillager = Double.MAX_VALUE;
        for (Entity e : loc.getWorld().getNearbyEntities(loc, 8, 4, 8)) {
            if (e instanceof Villager v && v.getVillagerExperience() == 0) {
                double d = e.getLocation().distanceSquared(loc);
                if (d < closestVillager) {
                    closestVillager = d;
                    this.villager = v;
                }
            }
        }

        double closestLectern = Double.MAX_VALUE;
        for (int x = -6; x <= 6; x++) {
            for (int y = -2; y <= 3; y++) {
                for (int z = -6; z <= 6; z++) {
                    Block b = loc.clone().add(x, y, z).getBlock();
                    if (b.getType() == Material.LECTERN) {
                        double d = b.getLocation().distanceSquared(loc);
                        if (d < closestLectern) {
                            closestLectern = d;
                            this.lecternBlock = b;
                        }
                    }
                }
            }
        }
    }

    @Override
    public boolean isFinished() {
        return finished;
    }

    @Override
    public void tick() {
        if (finished) return;
        if (villager == null || !villager.isValid() || lecternBlock == null) {
            Bukkit.broadcastMessage("§c[BaseBot] Need an unlocked villager and a Lectern within 6 blocks!");
            finished = true;
            return;
        }

        Location workPos = lecternBlock.getLocation().add(0.5, 0, 0.5);
        if (!bot.isWithinReach(workPos, 3.0)) {
            bot.setMoveTarget(workPos);
            return;
        }

        if (cooldownTicks > 0) {
            cooldownTicks--;
            return;
        }

        if (villager.getProfession() == Villager.Profession.LIBRARIAN) {
            for (MerchantRecipe recipe : villager.getRecipes()) {
                ItemStack result = recipe.getResult();
                if (result.getType() == Material.ENCHANTED_BOOK && result.getItemMeta() instanceof EnchantmentStorageMeta meta) {
                    int level = meta.getStoredEnchantLevel(targetEnchant);
                    if (level >= targetLevel) {
                        int emeralds = recipe.getIngredients().get(0).getAmount();
                        Bukkit.broadcastMessage("§a[BaseBot] JACKPOT! Rolled §e" + targetEnchant.getKey().getKey().toUpperCase()
                                + " " + level + " §afor §2" + emeralds + " emeralds§a!");
                        villager.getWorld().playSound(villager.getLocation(), Sound.ENTITY_PLAYER_LEVELUP, 1f, 1.2f);
                        finished = true;
                        return;
                    }
                }
            }
        }

        if (lecternBlock.getType() == Material.LECTERN) {
            bot.setHeldItem(Material.NETHERITE_AXE);
            bot.swingArm();
            lecternBlock.setType(Material.AIR);
            lecternBlock.getWorld().playSound(workPos, Sound.BLOCK_WOOD_BREAK, 0.8f, 1f);
            cooldownTicks = 15;
        } else {
            bot.setHeldItem(Material.LECTERN);
            bot.swingArm();
            lecternBlock.setType(Material.LECTERN);
            lecternBlock.getWorld().playSound(workPos, Sound.BLOCK_WOOD_PLACE, 0.8f, 1f);
            cooldownTicks = 25;
        }
    }
}
