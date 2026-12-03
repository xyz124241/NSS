package de.neptun.pets;

import org.bukkit.command.PluginCommand;
import org.bukkit.plugin.PluginManager;
import org.bukkit.plugin.java.JavaPlugin;

public final class NeptunPets extends JavaPlugin {
   private PetManager pets;
   private Menus menus;
   private AnvilNamer anvil;

   public NeptunPets() {
   }

   public void onEnable() {
      PetData.init(this);
      this.pets = new PetManager(this);
      this.anvil = new AnvilNamer(this);
      this.menus = new Menus(this);
      PluginManager pm = this.getServer().getPluginManager();
      pm.registerEvents(this.pets, this);
      pm.registerEvents(this.anvil, this);
      pm.registerEvents(this.menus, this);

      try {
         pm.registerEvents(new PushListener(), this);
      } catch (Throwable var4) {
         this.getLogger().warning("Schubsen-Einstellung nicht verf\u00fcgbar auf dieser Version: " + var4);
      }

      PluginCommand np = this.getCommand("np");
      if (np != null) {
         PetCommand handler = new PetCommand(this);
         np.setExecutor(handler);
         np.setTabCompleter(handler);
      }

      this.pets.start();
      this.getLogger().info("NeptunPets aktiv.");
   }

   PetManager pets() {
      return this.pets;
   }

   Menus menus() {
      return this.menus;
   }

   AnvilNamer anvil() {
      return this.anvil;
   }
}
