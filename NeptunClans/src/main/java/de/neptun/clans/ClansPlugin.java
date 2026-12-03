package de.neptun.clans;

import org.bukkit.Bukkit;
import org.bukkit.command.PluginCommand;
import org.bukkit.plugin.java.JavaPlugin;

public final class ClansPlugin extends JavaPlugin {
   private ClanManager manager;
   private Gui gui;

   public ClansPlugin() {
   }

   public void onEnable() {
      this.saveDefaultConfig();
      this.manager = new ClanManager(this);
      this.manager.load();
      this.gui = new Gui(this);
      Bukkit.getPluginManager().registerEvents(new GuiListener(this), this);
      Bukkit.getPluginManager().registerEvents(new ClanListener(this), this);
      PluginCommand cmd = this.getCommand("clan");
      if (cmd != null) {
         ClanCommand handler = new ClanCommand(this);
         cmd.setExecutor(handler);
         cmd.setTabCompleter(handler);
      }

      if (Bukkit.getPluginManager().getPlugin("PlaceholderAPI") != null) {
         new ClanExpansion(this).register();
         this.getLogger().info("PlaceholderAPI gefunden: %clan_tag% ist aktiv.");
      } else {
         this.getLogger().warning("PlaceholderAPI fehlt - die Anzeige in TAB funktioniert nicht.");
      }

      Bukkit.getScheduler().runTaskTimer(this, () -> this.manager.save(), 6000L, 6000L);
   }

   public void onDisable() {
      if (this.gui != null) {
         this.gui.closeAll();
      }

      if (this.manager != null) {
         this.manager.save();
      }
   }

   public ClanManager manager() {
      return this.manager;
   }

   public Gui gui() {
      return this.gui;
   }
}
