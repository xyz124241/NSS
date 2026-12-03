package de.neptun.tab;

import net.kyori.adventure.text.Component;
import net.kyori.adventure.text.minimessage.MiniMessage;
import org.bukkit.Bukkit;
import org.bukkit.World;
import org.bukkit.command.Command;
import org.bukkit.command.CommandSender;
import org.bukkit.entity.Player;
import org.bukkit.event.EventHandler;
import org.bukkit.event.Listener;
import org.bukkit.event.player.PlayerChangedWorldEvent;
import org.bukkit.event.player.PlayerJoinEvent;
import org.bukkit.plugin.java.JavaPlugin;

import java.util.List;

public final class NeptunTab extends JavaPlugin implements Listener {
    private final MiniMessage miniMessage = MiniMessage.miniMessage();

    @Override
    public void onEnable() {
        saveDefaultConfig();
        getServer().getPluginManager().registerEvents(this, this);
        if (getCommand("ntab") != null) getCommand("ntab").setExecutor(this);
        Bukkit.getOnlinePlayers().forEach(this::apply);
        long ticks = Math.max(20L, getConfig().getLong("refresh-ticks", 40L));
        Bukkit.getScheduler().runTaskTimer(this, () -> Bukkit.getOnlinePlayers().forEach(this::apply), ticks, ticks);
        getLogger().info("NeptunTab enabled.");
    }

    @EventHandler public void onJoin(PlayerJoinEvent event) { apply(event.getPlayer()); }
    @EventHandler public void onWorld(PlayerChangedWorldEvent event) { apply(event.getPlayer()); }

    private void apply(Player player) {
        String world = player.getWorld().getName();
        String key = getConfig().contains("worlds." + world) ? "worlds." + world : "default";
        List<String> header = getConfig().getStringList(key + ".header");
        List<String> footer = getConfig().getStringList(key + ".footer");
        Component h = render(header, player, player.getWorld());
        Component ft = render(footer, player, player.getWorld());
        player.sendPlayerListHeaderAndFooter(h, ft);
    }

    private Component render(List<String> lines, Player player, World world) {
        String text = String.join("\n", lines)
            .replace("<player>", player.getName())
            .replace("<world>", world.getName())
            .replace("<online>", Integer.toString(Bukkit.getOnlinePlayers().size()))
            .replace("<max>", Integer.toString(Bukkit.getMaxPlayers()));
        return miniMessage.deserialize(text);
    }

    @Override
    public boolean onCommand(CommandSender sender, Command command, String label, String[] args) {
        if (!sender.hasPermission("neptuntab.admin")) {
            sender.sendMessage(miniMessage.deserialize("<red>Dazu hast du keine Berechtigung."));
            return true;
        }
        if (args.length == 1 && args[0].equalsIgnoreCase("reload")) {
            reloadConfig();
            Bukkit.getOnlinePlayers().forEach(this::apply);
            sender.sendMessage(miniMessage.deserialize("<green>NeptunTab wurde neu geladen."));
            return true;
        }
        sender.sendMessage(miniMessage.deserialize("<aqua>/ntab reload <gray>- Konfiguration neu laden"));
        return true;
    }
}
