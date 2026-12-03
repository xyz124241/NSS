package de.neptun.crates;

import org.bukkit.Bukkit;
import org.bukkit.command.Command;
import org.bukkit.command.CommandSender;
import org.bukkit.entity.Player;
import org.bukkit.plugin.java.JavaPlugin;

public class NeptunCrates extends JavaPlugin {

    private Prompts prompts;
    private Crates crates;
    private Menus menus;

    @Override
    public void onEnable() {
        prompts = new Prompts(this);
        crates = new Crates(this);
        menus = new Menus(this);
        getServer().getPluginManager().registerEvents(new GuiListener(), this);
        getServer().getPluginManager().registerEvents(prompts, this);
        getServer().getPluginManager().registerEvents(crates, this);
        crates.start();
    }

    public Prompts prompts() {
        return prompts;
    }

    public Crates crates() {
        return crates;
    }

    public Menus menus() {
        return menus;
    }

    @Override
    public boolean onCommand(CommandSender sender, Command command, String label, String[] args) {
        if (args.length > 0 && args[0].equalsIgnoreCase("reload")) {
            crates.load();
            sender.sendMessage(Gui.gray("Crates reloaded."));
            return true;
        }
        if (args.length >= 3 && args[0].equalsIgnoreCase("key")) {
            Player target = Bukkit.getPlayerExact(args[1]);
            Crate c = crates.all().get(args[2].toLowerCase());
            if (target == null || c == null) {
                sender.sendMessage(Gui.gray("Usage: /ncrates key <player> <crate> [amount]"));
                return true;
            }
            int amount = 1;
            if (args.length > 3) {
                try {
                    amount = Math.max(1, Math.min(64, Integer.parseInt(args[3])));
                } catch (NumberFormatException ex) {
                    amount = 1;
                }
            }
            target.getInventory().addItem(crates.makeKey(c, amount));
            sender.sendMessage(Gui.gray("Gave " + amount + " key(s) to " + target.getName() + "."));
            return true;
        }
        if (sender instanceof Player p) {
            menus.openList(p);
        } else {
            sender.sendMessage(Gui.gray("Console: /ncrates key <player> <crate> [amount] or /ncrates reload."));
        }
        return true;
    }
}
