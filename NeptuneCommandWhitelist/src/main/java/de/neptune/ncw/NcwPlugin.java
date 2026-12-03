package de.neptune.ncw;

import io.papermc.paper.event.player.AsyncChatEvent;
import java.io.File;
import java.io.IOException;
import java.util.ArrayList;
import java.util.Collection;
import java.util.Collections;
import java.util.Comparator;
import java.util.EnumMap;
import java.util.HashMap;
import java.util.HashSet;
import java.util.Iterator;
import java.util.LinkedHashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Set;
import java.util.TreeMap;
import java.util.TreeSet;
import java.util.UUID;
import java.util.Map.Entry;
import java.util.concurrent.ConcurrentHashMap;
import java.util.function.Consumer;
import java.util.function.IntConsumer;
import java.util.stream.Collectors;
import net.kyori.adventure.text.Component;
import net.kyori.adventure.text.format.NamedTextColor;
import net.kyori.adventure.text.format.TextDecoration;
import net.kyori.adventure.text.serializer.plain.PlainTextComponentSerializer;
import net.luckperms.api.LuckPerms;
import net.luckperms.api.LuckPermsProvider;
import net.luckperms.api.model.group.Group;
import net.luckperms.api.model.user.User;
import net.luckperms.api.node.Node;
import net.luckperms.api.node.NodeType;
import net.luckperms.api.node.types.InheritanceNode;
import net.luckperms.api.node.types.PermissionNode;
import net.luckperms.api.query.QueryOptions;
import org.bukkit.Bukkit;
import org.bukkit.Material;
import org.bukkit.command.Command;
import org.bukkit.command.CommandSender;
import org.bukkit.command.PluginCommand;
import org.bukkit.command.TabExecutor;
import org.bukkit.configuration.ConfigurationSection;
import org.bukkit.configuration.file.YamlConfiguration;
import org.bukkit.entity.Player;
import org.bukkit.event.EventHandler;
import org.bukkit.event.EventPriority;
import org.bukkit.event.Listener;
import org.bukkit.event.inventory.InventoryClickEvent;
import org.bukkit.event.inventory.InventoryDragEvent;
import org.bukkit.event.player.PlayerCommandPreprocessEvent;
import org.bukkit.event.player.PlayerCommandSendEvent;
import org.bukkit.event.player.PlayerQuitEvent;
import org.bukkit.inventory.Inventory;
import org.bukkit.inventory.InventoryHolder;
import org.bukkit.inventory.ItemStack;
import org.bukkit.inventory.meta.ItemMeta;
import org.bukkit.permissions.Permission;
import org.bukkit.plugin.java.JavaPlugin;

public final class NcwPlugin extends JavaPlugin implements Listener, TabExecutor {
   private static final String PREFIX = "\u00a78[\u00a7bNCW\u00a78] \u00a77";
   private LuckPerms lp;
   private File dataFile;
   private boolean enabled = false;
   private String ownerGroup = "";
   private final Map<NcwPlugin.Category, String> managers = new EnumMap<>(NcwPlugin.Category.class);
   private final Map<String, NcwPlugin.Category> categories = new HashMap<>();
   private final Map<String, Set<String>> allowed = new HashMap<>();
   static final List<String> BASIC_COMMANDS = List.of(
      "home",
      "homes",
      "sethome",
      "delhome",
      "removehome",
      "rtp",
      "wild",
      "betterrtp",
      "spawn",
      "msg",
      "tell",
      "w",
      "r",
      "reply",
      "tpa",
      "tpaccept",
      "tpdeny",
      "tpcancel",
      "tpahere",
      "help",
      "rules"
   );
   static final List<String> BASIC_PERMS = List.of(
      "essentials.home",
      "essentials.sethome",
      "essentials.delhome",
      "essentials.spawn",
      "essentials.msg",
      "essentials.tpa",
      "essentials.tpaccept",
      "essentials.tpdeny",
      "essentials.tpahere",
      "betterrtp.use"
   );
   private final Map<UUID, Consumer<String>> pendingInput = new ConcurrentHashMap<>();
   private boolean refreshPending = false;

   public NcwPlugin() {
   }

   void scheduleRefresh() {
      if (this.isEnabled() && !this.refreshPending) {
         this.refreshPending = true;
         Bukkit.getScheduler().runTaskLater(this, () -> {
            this.refreshPending = false;

            for (Player pl : Bukkit.getOnlinePlayers()) {
               pl.updateCommands();
            }
         }, 5L);
      }
   }

   public void onEnable() {
      try {
         this.lp = LuckPermsProvider.get();
      } catch (IllegalStateException var3) {
         this.getLogger().severe("LuckPerms nicht gefunden - Plugin wird deaktiviert.");
         this.getServer().getPluginManager().disablePlugin(this);
         return;
      }

      this.dataFile = new File(this.getDataFolder(), "data.yml");
      boolean firstStart = !this.dataFile.exists();
      this.loadData();
      if (firstStart) {
         this.allowedOf("default").addAll(BASIC_COMMANDS);
         this.saveData();
      }

      PluginCommand cmd = this.getCommand("ncw");
      if (cmd != null) {
         cmd.setExecutor(this);
         cmd.setTabCompleter(this);
      }

      this.getServer().getPluginManager().registerEvents(this, this);
      this.getLogger().info("NCW aktiv. Whitelist ist " + (this.enabled ? "AN" : "AUS (erst konfigurieren, dann /ncw enable)"));
   }

   public void onDisable() {
      if (this.dataFile != null) {
         this.saveData();
      }
   }

   private void loadData() {
      this.enabled = false;
      this.ownerGroup = "";
      this.managers.clear();
      this.categories.clear();
      this.allowed.clear();
      if (this.dataFile.exists()) {
         YamlConfiguration y = YamlConfiguration.loadConfiguration(this.dataFile);
         this.enabled = y.getBoolean("enabled", false);
         this.ownerGroup = y.getString("owner-group", "");
         ConfigurationSection m = y.getConfigurationSection("managers");
         if (m != null) {
            for (String k : m.getKeys(false)) {
               NcwPlugin.Category c = NcwPlugin.Category.parse(k);
               String g = m.getString(k, "");
               if (c != null && !g.isEmpty()) {
                  this.managers.put(c, g.toLowerCase(Locale.ROOT));
               }
            }
         }

         ConfigurationSection c = y.getConfigurationSection("categories");
         if (c != null) {
            for (String g : c.getKeys(false)) {
               NcwPlugin.Category cat = NcwPlugin.Category.parse(c.getString(g));
               if (cat != null) {
                  this.categories.put(g.toLowerCase(Locale.ROOT), cat);
               }
            }
         }

         ConfigurationSection a = y.getConfigurationSection("allowed");
         if (a != null) {
            for (String gx : a.getKeys(false)) {
               this.allowed.put(gx.toLowerCase(Locale.ROOT), new TreeSet<>(a.getStringList(gx)));
            }
         }
      }
   }

   void saveData() {
      this.scheduleRefresh();
      YamlConfiguration y = new YamlConfiguration();
      y.set("enabled", this.enabled);
      y.set("owner-group", this.ownerGroup);

      for (Entry<NcwPlugin.Category, String> e : this.managers.entrySet()) {
         y.set("managers." + e.getKey().name(), e.getValue());
      }

      for (Entry<String, NcwPlugin.Category> e : this.categories.entrySet()) {
         y.set("categories." + e.getKey(), e.getValue().name());
      }

      for (Entry<String, Set<String>> e : this.allowed.entrySet()) {
         y.set("allowed." + e.getKey(), new ArrayList<>(e.getValue()));
      }

      try {
         this.getDataFolder().mkdirs();
         y.save(this.dataFile);
      } catch (IOException var4) {
         this.getLogger().severe("Konnte data.yml nicht speichern: " + var4.getMessage());
      }
   }

   LuckPerms lp() {
      return this.lp;
   }

   Set<String> groupsOf(Player p) {
      User u = this.lp.getUserManager().getUser(p.getUniqueId());
      if (u == null) {
         return Collections.emptySet();
      } else {
         Set<String> s = new HashSet<>();

         for (Group g : u.getInheritedGroups(QueryOptions.nonContextual())) {
            s.add(g.getName().toLowerCase(Locale.ROOT));
         }

         s.add(u.getPrimaryGroup().toLowerCase(Locale.ROOT));
         return s;
      }
   }

   boolean isAdmin(CommandSender s) {
      if (s instanceof Player p) {
         return p.hasPermission("ncw.admin") ? true : !this.ownerGroup.isEmpty() && this.groupsOf(p).contains(this.ownerGroup);
      } else {
         return true;
      }
   }

   boolean canManage(CommandSender s, String group) {
      if (this.isAdmin(s)) {
         return true;
      } else if (s instanceof Player p) {
         NcwPlugin.Category cat = this.categories.get(group.toLowerCase(Locale.ROOT));
         if (cat == null) {
            return false;
         } else {
            String mgr = this.managers.get(cat);
            return mgr != null && this.groupsOf(p).contains(mgr);
         }
      } else {
         return false;
      }
   }

   boolean canUse(CommandSender s) {
      if (this.isAdmin(s)) {
         return true;
      } else if (s instanceof Player p) {
         Set g = this.groupsOf(p);

         for (String m : this.managers.values()) {
            if (g.contains(m)) {
               return true;
            }
         }

         return false;
      } else {
         return false;
      }
   }

   NcwPlugin.Category categoryOf(String group) {
      return this.categories.get(group.toLowerCase(Locale.ROOT));
   }

   Set<String> allowedOf(String group) {
      return this.allowed.computeIfAbsent(group.toLowerCase(Locale.ROOT), k -> new TreeSet<>());
   }

   boolean hasAll(String group) {
      return this.allowedOf(group).contains("*");
   }

   boolean toggleCommand(String group, String command) {
      Set<String> s = this.allowedOf(group);
      String c = command.toLowerCase(Locale.ROOT);
      boolean now;
      if (s.contains(c)) {
         s.remove(c);
         now = false;
      } else {
         s.add(c);
         now = true;
      }

      this.saveData();
      return now;
   }

   void setCategory(String group, NcwPlugin.Category c) {
      if (c == null) {
         this.categories.remove(group.toLowerCase(Locale.ROOT));
      } else {
         this.categories.put(group.toLowerCase(Locale.ROOT), c);
      }

      this.saveData();
   }

   private Set<String> candidates(String label) {
      String l = label.toLowerCase(Locale.ROOT);
      Set<String> c = new HashSet<>();
      c.add(l);
      int i = l.indexOf(58);
      String base = i >= 0 ? l.substring(i + 1) : l;
      c.add(base);
      Command cmd = Bukkit.getCommandMap().getCommand(l);
      if (cmd == null) {
         cmd = Bukkit.getCommandMap().getCommand(base);
      }

      if (cmd != null) {
         c.add(cmd.getName().toLowerCase(Locale.ROOT));

         for (String a : cmd.getAliases()) {
            c.add(a.toLowerCase(Locale.ROOT));
         }
      }

      return c;
   }

   List<String> sourcesOf(String group) {
      String g = group.toLowerCase(Locale.ROOT);
      Set<String> out = new LinkedHashSet<>();
      out.add(g);
      out.add("default");
      Group lg = this.lp.getGroupManager().getGroup(g);
      if (lg != null) {
         for (Group parent : lg.getInheritedGroups(QueryOptions.nonContextual())) {
            out.add(parent.getName().toLowerCase(Locale.ROOT));
         }

         NcwPlugin.Category cat = this.categories.get(g);
         if (cat != null) {
            int w = lg.getWeight().orElse(0);

            for (Entry<String, NcwPlugin.Category> e : this.categories.entrySet()) {
               if (e.getValue() == cat) {
                  Group other = this.lp.getGroupManager().getGroup(e.getKey());
                  if (other != null && other.getWeight().orElse(0) < w) {
                     out.add(e.getKey());
                  }
               }
            }
         }
      }

      return new ArrayList<>(out);
   }

   String inheritedFrom(String group, List<String> sources, String command) {
      String self = group.toLowerCase(Locale.ROOT);

      for (String src : sources) {
         if (!src.equals(self)) {
            Set<String> s = this.allowed.get(src);
            if (s != null && (s.contains("*") || s.contains(command))) {
               return src;
            }
         }
      }

      return null;
   }

   Set<String> mergedAllowed(Player p) {
      Set<String> srcs = new HashSet<>();
      srcs.add("default");

      for (String g : this.groupsOf(p)) {
         srcs.addAll(this.sourcesOf(g));
      }

      Set<String> merged = new HashSet<>();

      for (String s : srcs) {
         Set<String> set = this.allowed.get(s);
         if (set != null) {
            merged.addAll(set);
         }
      }

      return merged;
   }

   boolean allows(Set<String> merged, String label) {
      if (merged.contains("*")) {
         return true;
      } else {
         for (String c : this.candidates(label)) {
            if (c.equals("ncw") || merged.contains(c)) {
               return true;
            }
         }

         return false;
      }
   }

   boolean isAllowed(Player p, String label) {
      return this.enabled && !this.isAdmin(p) ? this.allows(this.mergedAllowed(p), label) : true;
   }

   Map<String, String> allCommands() {
      Map<String, String> out = new TreeMap<>();

      for (Entry<String, Command> e : Bukkit.getCommandMap().getKnownCommands().entrySet()) {
         String name = e.getKey();
         if (!name.contains(":")) {
            Command c = e.getValue();
            String owner = c instanceof PluginCommand pc ? pc.getPlugin().getName() : "Minecraft/Server";
            out.put(name.toLowerCase(Locale.ROOT), owner);
         }
      }

      return out;
   }

   List<String> allPermissions() {
      return Bukkit.getPluginManager()
         .getPermissions()
         .stream()
         .<String>map(Permission::getName)
         .map(s -> s.toLowerCase(Locale.ROOT))
         .distinct()
         .sorted()
         .collect(Collectors.toList());
   }

   boolean hasPerm(String group, String node) {
      Group g = this.lp.getGroupManager().getGroup(group);
      return g == null ? false : g.getNodes(NodeType.PERMISSION).stream().anyMatch(n -> n.getKey().equalsIgnoreCase(node) && n.getValue() && !n.hasExpiry());
   }

   void setPerm(String group, String node, Boolean value) {
      Group g = this.lp.getGroupManager().getGroup(group);
      if (g != null) {
         g.data().clear(NodeType.PERMISSION.predicate(n -> n.getKey().equalsIgnoreCase(node) && n.getContexts().isEmpty()));
         if (value != null) {
            g.data().add(Node.builder(node).value(value).build());
         }

         this.lp.getGroupManager().saveGroup(g);
         this.scheduleRefresh();
      }
   }

   void togglePerm(String group, String node) {
      this.setPerm(group, node, this.hasPerm(group, node) ? null : Boolean.TRUE);
   }

   Set<String> directPerms(String group) {
      Group g = this.lp.getGroupManager().getGroup(group);
      if (g == null) {
         return Collections.emptySet();
      } else {
         Set<String> out = new HashSet<>();

         for (PermissionNode n : g.getNodes(NodeType.PERMISSION)) {
            if (n.getValue() && !n.hasExpiry()) {
               out.add(n.getKey().toLowerCase(Locale.ROOT));
            }
         }

         return out;
      }
   }

   boolean effectivePerm(String group, String node) {
      Group g = this.lp.getGroupManager().getGroup(group);
      return g == null ? false : g.getCachedData().getPermissionData(QueryOptions.nonContextual()).checkPermission(node).asBoolean();
   }

   int syncInheritance() {
      int changes = 0;

      for (Group g : this.lp.getGroupManager().getLoadedGroups()) {
         if (!g.getName().equalsIgnoreCase("default") && this.addParent(g, "default")) {
            changes++;
         }
      }

      for (NcwPlugin.Category cat : NcwPlugin.Category.values()) {
         List<Group> list = new ArrayList<>();

         for (Entry<String, NcwPlugin.Category> e : this.categories.entrySet()) {
            if (e.getValue() == cat) {
               Group gx = this.lp.getGroupManager().getGroup(e.getKey());
               if (gx != null) {
                  list.add(gx);
               }
            }
         }

         list.sort(Comparator.comparingInt(gx -> gx.getWeight().orElse(0)));

         for (int i = 1; i < list.size(); i++) {
            Group lower = list.get(i - 1);
            Group higher = list.get(i);
            if (higher.getWeight().orElse(0) > lower.getWeight().orElse(0) && this.addParent(higher, lower.getName())) {
               changes++;
            }
         }
      }

      return changes;
   }

   private boolean addParent(Group g, String parent) {
      if (g.getName().equalsIgnoreCase(parent)) {
         return false;
      } else {
         InheritanceNode n = (InheritanceNode)InheritanceNode.builder(parent).build();
         if (g.data().add(n).wasSuccessful()) {
            this.lp.getGroupManager().saveGroup(g);
            this.scheduleRefresh();
            return true;
         } else {
            return false;
         }
      }
   }

   void applyDefaults() {
      this.allowedOf("default").addAll(BASIC_COMMANDS);
      this.saveData();
      if (this.lp.getGroupManager().getGroup("default") != null) {
         for (String perm : BASIC_PERMS) {
            this.setPerm("default", perm, Boolean.TRUE);
         }
      }
   }

   void awaitInput(Player p, Consumer<String> callback) {
      this.pendingInput.put(p.getUniqueId(), callback);
   }

   @EventHandler(
      priority = EventPriority.LOWEST
   )
   public void onCommand(PlayerCommandPreprocessEvent e) {
      String msg = e.getMessage();
      String label = msg.startsWith("/") ? msg.substring(1) : msg;
      int sp = label.indexOf(32);
      if (sp >= 0) {
         label = label.substring(0, sp);
      }

      if (!label.isEmpty()) {
         if (!this.isAllowed(e.getPlayer(), label)) {
            e.setCancelled(true);
            e.getPlayer().sendMessage(Component.text("Unknown command. Type \"/help\" for help.", NamedTextColor.RED));
         }
      }
   }

   @EventHandler(
      priority = EventPriority.HIGHEST
   )
   public void onSend(PlayerCommandSendEvent e) {
      if (this.enabled && !this.isAdmin(e.getPlayer())) {
         Set<String> merged = this.mergedAllowed(e.getPlayer());
         e.getCommands().removeIf(name -> !this.allows(merged, name));
      }
   }

   @EventHandler(
      priority = EventPriority.LOWEST
   )
   public void onChat(AsyncChatEvent e) {
      Consumer<String> cb = this.pendingInput.remove(e.getPlayer().getUniqueId());
      if (cb != null) {
         e.setCancelled(true);
         String text = PlainTextComponentSerializer.plainText().serialize(e.message()).trim();
         Bukkit.getScheduler().runTask(this, () -> cb.accept(text));
      }
   }

   @EventHandler
   public void onQuit(PlayerQuitEvent e) {
      this.pendingInput.remove(e.getPlayer().getUniqueId());
   }

   @EventHandler
   public void onClick(InventoryClickEvent e) {
      if (e.getInventory().getHolder() instanceof NcwPlugin.Menu menu) {
         e.setCancelled(true);
         if (e.getClickedInventory() != null && e.getClickedInventory() == e.getInventory()) {
            menu.click(e.getRawSlot());
         }
      }
   }

   @EventHandler
   public void onDrag(InventoryDragEvent e) {
      if (e.getInventory().getHolder() instanceof NcwPlugin.Menu) {
         e.setCancelled(true);
      }
   }

   private void msg(CommandSender s, String m) {
      s.sendMessage("\u00a78[\u00a7bNCW\u00a78] \u00a77" + m);
   }

   private boolean groupExists(CommandSender s, String name) {
      if (this.lp.getGroupManager().getGroup(name) != null) {
         return true;
      } else {
         this.msg(s, "\u00a7cDie LuckPerms-Gruppe \u00a7f" + name + " \u00a7cgibt es nicht.");
         return false;
      }
   }

   private void help(CommandSender s) {
      this.msg(s, "\u00a7bNeptune Command Whitelist");
      s.sendMessage("\u00a7f/ncw gui \u00a77- Menue oeffnen");
      s.sendMessage("\u00a7f/ncw list \u00a77- Raenge und Kategorien");
      s.sendMessage("\u00a7f/ncw info <rang> \u00a77- Freigaben eines Rangs");
      s.sendMessage("\u00a7f/ncw allow <rang> <befehl|*> \u00a77- Befehl freigeben");
      s.sendMessage("\u00a7f/ncw deny <rang> <befehl|*> \u00a77- Befehl sperren");
      s.sendMessage("\u00a7f/ncw perm <rang> <permission> <true|false|unset> \u00a77- LuckPerms-Recht setzen");
      if (this.isAdmin(s)) {
         s.sendMessage("\u00a7f/ncw category <rang> <staff|buy|other|none> \u00a77- Kategorie");
         s.sendMessage("\u00a7f/ncw manager <staff|buy|other> <rang|none> \u00a77- Oberster Rang der Kategorie");
         s.sendMessage("\u00a7f/ncw owner <rang|none> \u00a77- Rang, der alles darf");
         s.sendMessage("\u00a7f/ncw sync \u00a77- Vererbung herstellen (default -> alle, Kategorie nach Gewicht)");
         s.sendMessage("\u00a7f/ncw defaults \u00a77- Grund-Befehle setzen (home, rtp, ...)");
         s.sendMessage("\u00a7f/ncw enable|disable \u00a77- Whitelist an/aus");
         s.sendMessage("\u00a7f/ncw reload \u00a77- Daten neu laden");
      }
   }

   public boolean onCommand(CommandSender s, Command c, String label, String[] a) {
      if (!this.canUse(s)) {
         this.msg(s, "\u00a7cDazu hast du keine Berechtigung.");
         return true;
      } else {
         String sub = a.length == 0 ? "gui" : a[0].toLowerCase(Locale.ROOT);
         switch (sub) {
            case "help":
               this.help(s);
               break;
            case "gui":
            case "menu":
               if (s instanceof Player p) {
                  new NcwPlugin.Menu(this, p).openGroups(0);
               } else {
                  this.msg(s, "\u00a7cDas Menue gibt es nur im Spiel.");
               }
               break;
            case "list":
               this.msg(s, "\u00a77Raenge:");

               for (Group g : this.sortedGroups()) {
                  if (this.canManage(s, g.getName())) {
                     NcwPlugin.Category catx = this.categoryOf(g.getName());
                     s.sendMessage(
                        " \u00a7f"
                           + g.getName()
                           + " \u00a78| \u00a77"
                           + (catx == null ? "keine Kategorie" : catx.label)
                           + " \u00a78| \u00a77"
                           + this.allowedOf(g.getName()).size()
                           + " Eintraege"
                     );
                  }
               }

               this.msg(
                  s,
                  "\u00a77Whitelist: "
                     + (this.enabled ? "\u00a7aAN" : "\u00a7cAUS")
                     + " \u00a78| \u00a77Owner: \u00a7f"
                     + (this.ownerGroup.isEmpty() ? "-" : this.ownerGroup)
               );

               for (NcwPlugin.Category catx : NcwPlugin.Category.values()) {
                  s.sendMessage(" \u00a77" + catx.label + ": \u00a7f" + this.managers.getOrDefault(catx, "-"));
               }
               break;
            case "info":
               if (a.length < 2 || !this.groupExists(s, a[1])) {
                  return true;
               }

               if (!this.canManage(s, a[1])) {
                  this.msg(s, "\u00a7cDiesen Rang darfst du nicht verwalten.");
                  return true;
               }

               NcwPlugin.Category catx = this.categoryOf(a[1]);
               this.msg(s, "\u00a7f" + a[1] + " \u00a78| \u00a77" + (catx == null ? "keine Kategorie" : catx.label));
               Set<String> set = this.allowedOf(a[1]);
               s.sendMessage(" \u00a77Befehle: \u00a7f" + (set.isEmpty() ? "-" : String.join(", ", set)));
               break;
            case "allow":
            case "deny":
               if (a.length < 3 || !this.groupExists(s, a[1])) {
                  this.msg(s, "\u00a77Nutzung: /ncw " + sub + " <rang> <befehl|*>");
                  return true;
               }

               if (!this.canManage(s, a[1])) {
                  this.msg(s, "\u00a7cDiesen Rang darfst du nicht verwalten.");
                  return true;
               }

               String cmdName = a[2].toLowerCase(Locale.ROOT);
               if (cmdName.startsWith("/")) {
                  cmdName = cmdName.substring(1);
               }

               Set<String> set = this.allowedOf(a[1]);
               if (sub.equals("allow")) {
                  set.add(cmdName);
               } else {
                  set.remove(cmdName);
               }

               this.saveData();
               this.msg(s, "\u00a7f/" + cmdName + " \u00a77fuer \u00a7f" + a[1] + (sub.equals("allow") ? " \u00a7afreigegeben" : " \u00a7cgesperrt"));
               break;
            case "perm":
               if (a.length < 4 || !this.groupExists(s, a[1])) {
                  this.msg(s, "\u00a77Nutzung: /ncw perm <rang> <permission> <true|false|unset>");
                  return true;
               }

               if (!this.canManage(s, a[1])) {
                  this.msg(s, "\u00a7cDiesen Rang darfst du nicht verwalten.");
                  return true;
               }

               String set = a[3].toLowerCase(Locale.ROOT);

               Boolean v = switch (set) {
                  case "true" -> Boolean.TRUE;
                  case "false" -> Boolean.FALSE;
                  case "unset" -> null;
                  default -> {
                     this.msg(s, "\u00a7cWert muss true, false oder unset sein.");
                     yield Boolean.FALSE;
                  }
               };
               if (!a[3].equalsIgnoreCase("true") && !a[3].equalsIgnoreCase("false") && !a[3].equalsIgnoreCase("unset")) {
                  return true;
               }

               this.setPerm(a[1], a[2], v);
               this.msg(s, "\u00a77Recht \u00a7f" + a[2] + " \u00a77fuer \u00a7f" + a[1] + " \u00a77-> \u00a7f" + (v == null ? "entfernt" : v));
               break;
            case "category":
               if (!this.isAdmin(s)) {
                  this.msg(s, "\u00a7cNur Admins duerfen Kategorien aendern.");
                  return true;
               }

               if (a.length < 3 || !this.groupExists(s, a[1])) {
                  this.msg(s, "\u00a77Nutzung: /ncw category <rang> <staff|buy|other|none>");
                  return true;
               }

               if (a[2].equalsIgnoreCase("none")) {
                  this.setCategory(a[1], null);
                  this.msg(s, "\u00a7f" + a[1] + " \u00a77hat jetzt keine Kategorie.");
               } else {
                  NcwPlugin.Category catx = NcwPlugin.Category.parse(a[2]);
                  if (catx == null) {
                     this.msg(s, "\u00a7cKategorie: staff, buy, other oder none.");
                     return true;
                  }

                  this.setCategory(a[1], catx);
                  this.msg(s, "\u00a7f" + a[1] + " \u00a77ist jetzt in \u00a7f" + catx.label);
               }
               break;
            case "manager":
               if (!this.isAdmin(s)) {
                  this.msg(s, "\u00a7cNur Admins duerfen das aendern.");
                  return true;
               }

               if (a.length < 3) {
                  this.msg(s, "\u00a77Nutzung: /ncw manager <staff|buy|other> <rang|none>");
                  return true;
               }

               NcwPlugin.Category cat = NcwPlugin.Category.parse(a[1]);
               if (cat == null) {
                  this.msg(s, "\u00a7cKategorie: staff, buy oder other.");
                  return true;
               }

               if (a[2].equalsIgnoreCase("none")) {
                  this.managers.remove(cat);
               } else {
                  if (!this.groupExists(s, a[2])) {
                     return true;
                  }

                  this.managers.put(cat, a[2].toLowerCase(Locale.ROOT));
               }

               this.saveData();
               this.msg(s, "\u00a77Oberster Rang fuer \u00a7f" + cat.label + "\u00a77: \u00a7f" + this.managers.getOrDefault(cat, "-"));
               break;
            case "owner":
               if (!this.isAdmin(s)) {
                  this.msg(s, "\u00a7cNur Admins duerfen das aendern.");
                  return true;
               }

               if (a.length < 2) {
                  this.msg(s, "\u00a77Nutzung: /ncw owner <rang|none>");
                  return true;
               }

               if (a[1].equalsIgnoreCase("none")) {
                  this.ownerGroup = "";
               } else {
                  if (!this.groupExists(s, a[1])) {
                     return true;
                  }

                  this.ownerGroup = a[1].toLowerCase(Locale.ROOT);
               }

               this.saveData();
               this.msg(s, "\u00a77Owner-Rang: \u00a7f" + (this.ownerGroup.isEmpty() ? "-" : this.ownerGroup));
               break;
            case "enable":
            case "disable":
               if (!this.isAdmin(s)) {
                  this.msg(s, "\u00a7cNur Admins duerfen das aendern.");
                  return true;
               }

               this.enabled = sub.equals("enable");
               this.saveData();
               this.msg(s, "\u00a77Whitelist ist jetzt " + (this.enabled ? "\u00a7aAN" : "\u00a7cAUS"));
               if (this.enabled) {
                  this.msg(s, "\u00a77Tipp: Gib dem Rang 'default' z.B. /spawn, /msg usw., sonst kann niemand etwas tippen.");
               }
               break;
            case "sync":
               if (!this.isAdmin(s)) {
                  this.msg(s, "\u00a7cNur Admins duerfen das aendern.");
                  return true;
               }

               int n = this.syncInheritance();
               this.msg(s, "\u00a77Vererbung abgeglichen (\u00a7f" + n + " \u00a77neue Verknuepfungen).");
               this.msg(s, "\u00a77Tipp: Staff-Raenge brauchen ein Gewicht, z.B. /lp group owner setweight 100");
               break;
            case "defaults":
               if (!this.isAdmin(s)) {
                  this.msg(s, "\u00a7cNur Admins duerfen das aendern.");
                  return true;
               }

               this.applyDefaults();
               this.msg(s, "\u00a77Grund-Befehle (home, sethome, delhome, rtp, spawn, msg, tpa ...) fuer \u00a7fdefault \u00a77gesetzt.");
               break;
            case "reload":
               if (!this.isAdmin(s)) {
                  this.msg(s, "\u00a7cNur Admins duerfen das aendern.");
                  return true;
               }

               this.loadData();
               this.msg(s, "\u00a77Daten neu geladen.");
               break;
            default:
               this.help(s);
         }

         return true;
      }
   }

   List<Group> sortedGroups() {
      List<Group> list = new ArrayList<>(this.lp.getGroupManager().getLoadedGroups());
      list.sort(Comparator.<Group>comparingInt(g -> g.getWeight().orElse(0)).reversed().thenComparing(Group::getName));
      return list;
   }

   private List<String> filter(Collection<String> options, String typed) {
      String t = typed.toLowerCase(Locale.ROOT);
      return options.stream().filter(o -> o.toLowerCase(Locale.ROOT).startsWith(t)).limit(80L).collect(Collectors.toList());
   }

   private List<String> groupNames() {
      return this.lp.getGroupManager().getLoadedGroups().stream().<String>map(Group::getName).sorted().collect(Collectors.toList());
   }

   public List<String> onTabComplete(CommandSender s, Command c, String alias, String[] a) {
      if (!this.canUse(s)) {
         return Collections.emptyList();
      } else if (a.length == 1) {
         List<String> subs = new ArrayList<>(List.of("gui", "help", "list", "info", "allow", "deny", "perm"));
         if (this.isAdmin(s)) {
            subs.addAll(List.of("category", "manager", "owner", "sync", "defaults", "enable", "disable", "reload"));
         }

         return this.filter(subs, a[0]);
      } else {
         String sub = a[0].toLowerCase(Locale.ROOT);
         if (a.length == 2) {
            return switch (sub) {
               case "info", "allow", "deny", "perm", "category" -> this.filter(this.groupNames(), a[1]);
               case "manager" -> this.filter(List.of("staff", "buy", "other"), a[1]);
               case "owner" -> {
                  List<String> o = new ArrayList<>(this.groupNames());
                  o.add("none");
                  yield this.filter(o, a[1]);
               }
               default -> Collections.emptyList();
            };
         } else if (a.length == 3) {
            switch (sub) {
               case "allow": {
                  List<String> o = new ArrayList<>(this.allCommands().keySet());
                  o.add("*");
                  return this.filter(o, a[2]);
               }
               case "deny":
                  return this.filter(this.allowedOf(a[1]), a[2]);
               case "perm":
                  return this.filter(this.allPermissions(), a[2]);
               case "category":
                  return this.filter(List.of("staff", "buy", "other", "none"), a[2]);
               case "manager": {
                  List<String> o = new ArrayList<>(this.groupNames());
                  o.add("none");
                  return this.filter(o, a[2]);
               }
               default:
                  return Collections.emptyList();
            }
         } else {
            return a.length == 4 && sub.equals("perm") ? this.filter(List.of("true", "false", "unset"), a[3]) : Collections.emptyList();
         }
      }
   }

   public static enum Category {
      STAFF("Staff-Mitglieder", Material.DIAMOND),
      BUY("Buy-Ranks", Material.EMERALD),
      OTHER("Sonstige (Media, Friend, ...)", Material.AMETHYST_SHARD);

      public final String label;
      public final Material icon;

      private Category(String label, Material icon) {
         this.label = label;
         this.icon = icon;
      }

      public static NcwPlugin.Category parse(String s) {
         if (s == null) {
            return null;
         } else {
            String var1 = s.toLowerCase(Locale.ROOT);

            return switch (var1) {
               case "staff", "team", "mitglieder" -> STAFF;
               case "buy", "buyranks", "kauf", "shop" -> BUY;
               case "other", "sonstige", "andere", "media" -> OTHER;
               default -> null;
            };
         }
      }
   }

   static final class Menu implements InventoryHolder {
      private static final int PAGE_SIZE = 45;
      private final NcwPlugin plugin;
      private final Player viewer;
      private Inventory inv;
      private final Map<Integer, Runnable> handlers = new HashMap<>();
      private String search = "";

      Menu(NcwPlugin plugin, Player viewer) {
         this.plugin = plugin;
         this.viewer = viewer;
      }

      public Inventory getInventory() {
         return this.inv;
      }

      void click(int slot) {
         Runnable r = this.handlers.get(slot);
         if (r != null) {
            r.run();
         }
      }

      private static Component text(String s, NamedTextColor color) {
         return Component.text(s, color).decoration(TextDecoration.ITALIC, false);
      }

      private static ItemStack item(Material m, String name, NamedTextColor color, String... lore) {
         ItemStack it = new ItemStack(m);
         ItemMeta meta = it.getItemMeta();
         meta.displayName(text(name, color));
         List<Component> l = new ArrayList<>();

         for (String s : lore) {
            l.add(text(s, NamedTextColor.GRAY));
         }

         meta.lore(l);
         it.setItemMeta(meta);
         return it;
      }

      private void reset(int size, String title) {
         this.handlers.clear();
         this.inv = Bukkit.createInventory(this, size, Component.text(title));
      }

      private void set(int slot, ItemStack it, Runnable onClick) {
         this.inv.setItem(slot, it);
         if (onClick != null) {
            this.handlers.put(slot, onClick);
         }
      }

      private boolean stillAllowed(String group) {
         if (this.plugin.canManage(this.viewer, group)) {
            return true;
         } else {
            this.viewer.sendMessage("\u00a78[\u00a7bNCW\u00a78] \u00a7cDiesen Rang darfst du nicht verwalten.");
            this.viewer.closeInventory();
            return false;
         }
      }

      private void show() {
         this.viewer.openInventory(this.inv);
      }

      private void paged(
         String title, List<ItemStack> items, List<Runnable> actions, int page, IntConsumer reopen, Runnable back, ItemStack extra, Runnable extraAction
      ) {
         this.paged(title, items, actions, page, reopen, back, extra, extraAction, false);
      }

      private void paged(
         String title,
         List<ItemStack> items,
         List<Runnable> actions,
         int page,
         IntConsumer reopen,
         Runnable back,
         ItemStack extra,
         Runnable extraAction,
         boolean searchable
      ) {
         int pages = Math.max(1, (items.size() + 45 - 1) / 45);
         int p = Math.min(Math.max(page, 0), pages - 1);
         this.reset(54, title + " \u00a78(" + (p + 1) + "/" + pages + ")");
         int start = p * 45;

         for (int i = 0; i < 45 && start + i < items.size(); i++) {
            this.set(i, items.get(start + i), actions.get(start + i));
         }

         ItemStack filler = item(Material.GRAY_STAINED_GLASS_PANE, " ", NamedTextColor.GRAY);

         for (int i = 45; i < 54; i++) {
            this.set(i, filler, null);
         }

         if (p > 0) {
            this.set(45, item(Material.ARROW, "Vorherige Seite", NamedTextColor.YELLOW), () -> reopen.accept(p - 1));
         }

         if (back != null) {
            this.set(49, item(Material.BARRIER, "Zurueck", NamedTextColor.RED), back);
         }

         if (p < pages - 1) {
            this.set(53, item(Material.ARROW, "Naechste Seite", NamedTextColor.YELLOW), () -> reopen.accept(p + 1));
         }

         if (extra != null) {
            this.set(47, extra, extraAction);
         }

         if (searchable) {
            this.set(
               51,
               item(
                  Material.COMPASS,
                  this.search.isEmpty() ? "Suchen" : "Suche: " + this.search,
                  NamedTextColor.AQUA,
                  "Klicken, dann Begriff in den Chat schreiben",
                  "z.B. essentials oder home",
                  this.search.isEmpty() ? "" : "Im Chat '-' schreiben, um die Suche zu loeschen"
               ),
               () -> {
                  this.viewer.closeInventory();
                  this.viewer
                     .sendMessage(
                        "\u00a78[\u00a7bNCW\u00a78] \u00a77Schreibe den Suchbegriff in den Chat \u00a78(\u00a7f-\u00a78 = Suche loeschen, \u00a7fabbrechen\u00a78 = nichts aendern)\u00a77:"
                     );
                  this.plugin.awaitInput(this.viewer, text -> {
                     if (!text.equalsIgnoreCase("abbrechen")) {
                        if (text.equals("-")) {
                           this.search = "";
                        } else {
                           this.search = text.toLowerCase(Locale.ROOT);
                        }
                     }

                     reopen.accept(0);
                  });
               }
            );
         }

         this.show();
      }

      private boolean matches(String... fields) {
         if (this.search.isEmpty()) {
            return true;
         } else {
            for (String f : fields) {
               if (f != null && f.toLowerCase(Locale.ROOT).contains(this.search)) {
                  return true;
               }
            }

            return false;
         }
      }

      void openGroups(int page) {
         List<ItemStack> items = new ArrayList<>();
         List<Runnable> actions = new ArrayList<>();

         for (Group g : this.plugin.sortedGroups()) {
            String name = g.getName();
            if (this.plugin.canManage(this.viewer, name)) {
               NcwPlugin.Category cat = this.plugin.categoryOf(name);
               Material mat = cat == null ? Material.PAPER : cat.icon;
               items.add(
                  item(
                     mat,
                     name,
                     NamedTextColor.AQUA,
                     "Kategorie: " + (cat == null ? "keine" : cat.label),
                     "Freigaben: " + (this.plugin.hasAll(name) ? "ALLE" : String.valueOf(this.plugin.allowedOf(name).size())),
                     "Klicken zum Bearbeiten"
                  )
               );
               actions.add(() -> this.openGroup(name));
            }
         }

         this.paged("NCW - Raenge", items, actions, page, this::openGroups, null, null, null);
      }

      void openGroup(String group) {
         if (this.stillAllowed(group)) {
            this.reset(27, "NCW - " + group);
            NcwPlugin.Category cat = this.plugin.categoryOf(group);
            this.set(10, item(Material.COMMAND_BLOCK, "Befehle", NamedTextColor.GREEN, "Befehle aller Plugins", "freigeben oder sperren"), () -> {
               this.search = "";
               this.openCommands(group, 0, 0);
            });
            this.set(
               12, item(Material.WRITABLE_BOOK, "Berechtigungen", NamedTextColor.GOLD, "LuckPerms-Rechte aller Plugins", "setzen oder entfernen"), () -> {
                  this.search = "";
                  this.openPerms(group, 0, 0);
               }
            );
            boolean all = this.plugin.hasAll(group);
            this.set(
               14,
               item(
                  all ? Material.LIME_CONCRETE : Material.RED_CONCRETE,
                  "Alle Befehle: " + (all ? "AN" : "AUS"),
                  all ? NamedTextColor.GREEN : NamedTextColor.RED,
                  "Klicken zum Umschalten"
               ),
               () -> {
                  if (this.stillAllowed(group)) {
                     this.plugin.toggleCommand(group, "*");
                     this.openGroup(group);
                  }
               }
            );
            boolean admin = this.plugin.isAdmin(this.viewer);
            this.set(
               16,
               item(
                  cat == null ? Material.PAPER : cat.icon,
                  "Kategorie: " + (cat == null ? "keine" : cat.label),
                  NamedTextColor.LIGHT_PURPLE,
                  admin ? "Klicken zum Wechseln" : "Nur Admins koennen das aendern"
               ),
               admin ? () -> {
                  NcwPlugin.Category[] all2 = NcwPlugin.Category.values();
                  NcwPlugin.Category next;
                  if (cat == null) {
                     next = all2[0];
                  } else if (cat.ordinal() + 1 < all2.length) {
                     next = all2[cat.ordinal() + 1];
                  } else {
                     next = null;
                  }

                  this.plugin.setCategory(group, next);
                  this.openGroup(group);
               } : null
            );
            this.set(22, item(Material.BARRIER, "Zurueck", NamedTextColor.RED), () -> this.openGroups(0));
            this.show();
         }
      }

      private void openCommands(String group, int page, int filterIdx) {
         if (this.stillAllowed(group)) {
            Map<String, String> cmds = new TreeMap<>(this.plugin.allCommands());

            for (String s : this.plugin.allowedOf(group)) {
               if (!s.equals("*")) {
                  cmds.putIfAbsent(s, "Eigener Eintrag");
               }
            }

            List<String> owners = new ArrayList<>(new TreeSet<>(cmds.values()));
            owners.add(0, "Alle Plugins");
            int fi = Math.floorMod(filterIdx, owners.size());
            String filter = owners.get(fi);
            List<ItemStack> items = new ArrayList<>();
            List<Runnable> actions = new ArrayList<>();
            Set<String> set = this.plugin.allowedOf(group);
            boolean all = set.contains("*");
            List<String> sources = this.plugin.sourcesOf(group);

            for (Entry<String, String> e : cmds.entrySet()) {
               if (fi == 0 || e.getValue().equals(filter)) {
                  String cmd = e.getKey();
                  if (this.matches(cmd, e.getValue())) {
                     boolean own = all || set.contains(cmd);
                     String from = own ? null : this.plugin.inheritedFrom(group, sources, cmd);
                     boolean on = own || from != null;
                     if (from != null) {
                        items.add(
                           item(
                              Material.GREEN_DYE,
                              "/" + cmd,
                              NamedTextColor.DARK_GREEN,
                              "Plugin: " + e.getValue(),
                              "Geerbt von: " + from,
                              "Dort aendern, nicht hier"
                           )
                        );
                        actions.add(
                           () -> this.viewer
                              .sendMessage(
                                 "\u00a78[\u00a7bNCW\u00a78] \u00a77/"
                                    + cmd
                                    + " kommt von \u00a7f"
                                    + from
                                    + "\u00a77. Aendere es dort, dann gilt es automatisch ueberall."
                              )
                        );
                     } else {
                        items.add(
                           item(
                              on ? Material.LIME_DYE : Material.GRAY_DYE,
                              "/" + cmd,
                              on ? NamedTextColor.GREEN : NamedTextColor.RED,
                              "Plugin: " + e.getValue(),
                              on ? "Freigegeben" : "Gesperrt",
                              "Klicken zum Umschalten"
                           )
                        );
                        actions.add(() -> {
                           if (this.stillAllowed(group)) {
                              this.plugin.toggleCommand(group, cmd);
                              this.openCommands(group, page, fi);
                           }
                        });
                     }
                  }
               }
            }

            ItemStack f = item(Material.HOPPER, "Filter: " + filter, NamedTextColor.YELLOW, "Klicken fuer naechstes Plugin");
            this.paged(
               "NCW - Befehle " + group,
               items,
               actions,
               page,
               pg -> this.openCommands(group, pg, fi),
               () -> this.openGroup(group),
               f,
               () -> this.openCommands(group, 0, fi + 1),
               true
            );
         }
      }

      private void openPerms(String group, int page, int filterIdx) {
         if (this.stillAllowed(group)) {
            List<String> perms = this.plugin.allPermissions();
            TreeSet<String> prefixes = new TreeSet<>();

            for (String p : perms) {
               int i = p.indexOf(46);
               prefixes.add(i > 0 ? p.substring(0, i) : p);
            }

            List<String> filters = new ArrayList<>(prefixes);
            filters.add(0, "Alle");
            int fi = Math.floorMod(filterIdx, filters.size());
            String filter = filters.get(fi);
            List<ItemStack> items = new ArrayList<>();
            List<Runnable> actions = new ArrayList<>();
            Set<String> own = this.plugin.directPerms(group);
            Map<String, Set<String>> parentPerms = new LinkedHashMap<>();

            for (String src : this.plugin.sourcesOf(group)) {
               if (!src.equalsIgnoreCase(group)) {
                  parentPerms.put(src, this.plugin.directPerms(src));
               }
            }

            Iterator var21 = perms.iterator();

            while (true) {
               String pre;
               String node;
               do {
                  if (!var21.hasNext()) {
                     ItemStack f = item(Material.HOPPER, "Filter: " + filter, NamedTextColor.YELLOW, "Klicken fuer naechsten Bereich");
                     this.paged(
                        "NCW - Rechte " + group,
                        items,
                        actions,
                        page,
                        pg -> this.openPerms(group, pg, fi),
                        () -> this.openGroup(group),
                        f,
                        () -> this.openPerms(group, 0, fi + 1),
                        true
                     );
                     return;
                  }

                  node = (String)var21.next();
                  if (fi == 0) {
                     break;
                  }

                  int i = node.indexOf(46);
                  pre = i > 0 ? node.substring(0, i) : node;
               } while (!pre.equals(filter));

               if (this.matches(node)) {
                  String from = null;
                  if (!own.contains(node)) {
                     for (Entry<String, Set<String>> pe : parentPerms.entrySet()) {
                        if (pe.getValue().contains(node)) {
                           from = pe.getKey();
                           break;
                        }
                     }
                  }

                  if (from != null) {
                     pre = from;
                     items.add(item(Material.GREEN_DYE, node, NamedTextColor.DARK_GREEN, "Geerbt von: " + pre, "Dort aendern, nicht hier"));
                     actions.add(
                        () -> this.viewer
                           .sendMessage(
                              "\u00a78[\u00a7bNCW\u00a78] \u00a77"
                                 + node
                                 + " kommt von \u00a7f"
                                 + pre
                                 + "\u00a77. Aendere es dort, dann gilt es automatisch ueberall."
                           )
                     );
                  } else {
                     boolean on = own.contains(node);
                     items.add(
                        item(
                           on ? Material.LIME_DYE : Material.GRAY_DYE,
                           node,
                           on ? NamedTextColor.GREEN : NamedTextColor.RED,
                           on ? "Gesetzt (true)" : "Nicht gesetzt",
                           "Klicken zum Umschalten"
                        )
                     );
                     actions.add(() -> {
                        if (this.stillAllowed(group)) {
                           this.plugin.togglePerm(group, node);
                           this.openPerms(group, page, fi);
                        }
                     });
                  }
               }
            }
         }
      }
   }
}
