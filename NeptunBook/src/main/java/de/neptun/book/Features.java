package de.neptun.book;

import org.bukkit.Bukkit;
import org.bukkit.configuration.ConfigurationSection;
import org.bukkit.configuration.file.FileConfiguration;
import org.bukkit.plugin.Plugin;

/** Asks NeptunAccess whether a feature is switched on in the category of a world. */
public final class Features {

    private Features() {
    }

    public static boolean enabled(String world, String feature) {
        Plugin access = Bukkit.getPluginManager().getPlugin("NeptunAccess");
        if (access == null || !access.isEnabled()) {
            return true;
        }
        FileConfiguration c = access.getConfig();
        String category = "default";
        ConfigurationSection cats = c.getConfigurationSection("categories");
        if (cats != null) {
            for (String k : cats.getKeys(false)) {
                if (c.getStringList("categories." + k + ".worlds").contains(world)) {
                    category = k;
                    break;
                }
            }
        }
        return !c.getStringList("categories." + category + ".disabled-features").contains(feature);
    }
}
