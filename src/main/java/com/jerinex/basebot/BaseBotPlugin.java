package com.jerinex.basebot;

import com.jerinex.basebot.tasks.ChestSortTask;
import com.jerinex.basebot.tasks.GapFillTask;
import com.jerinex.basebot.tasks.VillagerRerollTask;
import org.bukkit.NamespacedKey;
import org.bukkit.Registry;
import org.bukkit.command.Command;
import org.bukkit.command.CommandSender;
import org.bukkit.enchantments.Enchantment;
import org.bukkit.entity.Player;
import org.bukkit.plugin.java.JavaPlugin;

public class BaseBotPlugin extends JavaPlugin {
    private FakePlayerBot activeBot;
    private BotTask currentTask;

    @Override
    public void onEnable() {
        getServer().getScheduler().runTaskTimer(this, () -> {
            if (activeBot == null) return;
            activeBot.tickMovement();
            if (currentTask != null) {
                currentTask.tick();
                if (currentTask.isFinished()) {
                    currentTask = null;
                }
            }
        }, 1L, 1L);
    }

    @Override
    public void onDisable() {
        if (activeBot != null) {
            activeBot.despawn();
        }
    }

    @Override
    public boolean onCommand(CommandSender sender, Command cmd, String label, String[] args) {
        if (!(sender instanceof Player p) || args.length == 0) return false;

        switch (args[0].toLowerCase()) {
            case "spawn" -> {
                if (activeBot != null) activeBot.despawn();
                String botName = args.length >= 2 ? args[1] : "BaseHelper";
                activeBot = new FakePlayerBot(botName, p.getLocation());
                p.sendMessage("§aSpawned fake player bot §e" + botName);
            }
            case "reroll" -> {
                if (!requireBot(p)) return true;
                if (args.length < 2) {
                    p.sendMessage("§cUsage: /basebot reroll <enchant_name> [level]");
                    return true;
                }
                Enchantment ench = Registry.ENCHANTMENT.get(NamespacedKey.minecraft(args[1].toLowerCase()));
                if (ench == null) {
                    p.sendMessage("§cUnknown enchantment: " + args[1]);
                    return true;
                }
                int level = args.length >= 3 ? Integer.parseInt(args[2]) : ench.getMaxLevel();
                currentTask = new VillagerRerollTask(activeBot, ench, level);
                p.sendMessage("§e[BaseBot] Cycling lectern until §b" + args[1].toUpperCase() + " " + level + "§e...");
            }
            case "sort" -> {
                if (!requireBot(p)) return true;
                int radius = args.length >= 2 ? Integer.parseInt(args[1]) : 8;
                currentTask = new ChestSortTask(activeBot, p.getLocation(), radius);
                p.sendMessage("§e[BaseBot] Sorting chests within §b" + radius + " §eblocks...");
            }
            case "patch" -> {
                if (!requireBot(p)) return true;
                int radius = args.length >= 2 ? Integer.parseInt(args[1]) : 6;
                currentTask = new GapFillTask(activeBot, radius);
                p.sendMessage("§e[BaseBot] Scanning and patching wall/floor gaps within §b" + radius + " §eblocks...");
            }
            case "stop" -> {
                currentTask = null;
                if (activeBot != null) activeBot.setMoveTarget(null);
                p.sendMessage("§e[BaseBot] Stopped current task.");
            }
            case "despawn" -> {
                if (activeBot != null) {
                    activeBot.despawn();
                    activeBot = null;
                    currentTask = null;
                }
                p.sendMessage("§c[BaseBot] Despawned.");
            }
        }
        return true;
    }

    private boolean requireBot(Player p) {
        if (activeBot == null) {
            p.sendMessage("§cSpawn the bot first with /basebot spawn");
            return false;
        }
        return true;
    }
}
