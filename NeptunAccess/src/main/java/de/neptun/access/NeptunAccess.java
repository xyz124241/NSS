package de.neptun.access;

import org.bukkit.command.Command;
import org.bukkit.command.CommandSender;
import org.bukkit.entity.Player;
import org.bukkit.plugin.java.JavaPlugin;

public class NeptunAccess extends JavaPlugin {

    private Prompts prompts;
    private Access access;

    @Override
    public void onEnable() {
        saveDefaultConfig();
        prompts = new Prompts(this);
        access = new Access(this);
        getServer().getPluginManager().registerEvents(new GuiListener(), this);
        getServer().getPluginManager().registerEvents(prompts, this);
        getServer().getPluginManager().registerEvents(access, this);
    }

    public Prompts prompts() {
        return prompts;
    }

    @Override
    public boolean onCommand(CommandSender sender, Command command, String label, String[] args) {
        if (args.length > 0 && args[0].equalsIgnoreCase("reload")) {
            reloadConfig();
            getServer().getOnlinePlayers().forEach(Player::updateCommands);
            sender.sendMessage(Gui.gray("NeptunAccess reloaded."));
            return true;
        }
        if (sender instanceof Player p) {
            access.openCategories(p);
        } else {
            sender.sendMessage(Gui.gray("Only players can open the menu. Use /naccess reload."));
        }
        return true;
    }
}
