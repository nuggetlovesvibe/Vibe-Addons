package com.vibeaddons.features.partyfinder;

import com.mojang.brigadier.arguments.StringArgumentType;
import com.mojang.brigadier.builder.LiteralArgumentBuilder;
import com.vibeaddons.core.Category;
import com.vibeaddons.core.Feature;
import com.vibeaddons.core.JsonConfig;
import com.vibeaddons.core.ui.VibeScreen;
import com.vibeaddons.core.util.Chat;
import com.vibeaddons.features.partyfinder.FinderParty.Member;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.TreeMap;
import net.fabricmc.fabric.api.client.command.v2.ClientCommands;
import net.fabricmc.fabric.api.client.command.v2.FabricClientCommandSource;
import net.minecraft.client.gui.screens.Screen;

/** Party Blacklist: kicks listed players when they join your group, and warns when you join a group they're in. */
public final class PartyBlacklist extends Feature {
   public static final PartyBlacklist INSTANCE = new PartyBlacklist();

   private PartyBlacklist() {
      super("partyblacklist", "Party Blacklist", "Kicks blacklisted players when they join your Party Finder group, and warns you when you join a group they're in. Add names here or with /vibe blacklist add <name> [reason]", Category.DUNGEONS, false);
   }

   @Override
   public String icon() {
      return "✖";
   }

   @Override
   public int iconColor() {
      return 0xFFFF5555;
   }

   @Override
   public Screen createSettingsScreen(Screen parent) {
      return new SettingsScreen(parent);
   }

   @Override
   public void init() {
      PartyQueue.register();
      // First in line, so a blacklisted player isn't looked up for requirements first.
      PartyQueue.JOINED.add(0, m -> {
         if (this.isEnabled() && listed(m.name())) {
            if (com.vibeaddons.core.util.PartyTracker.isLeader()) {
               PartyQueue.kick(m.name(), "blacklisted" + (Config.get().announceReason ? plainReason(m.name()) : ""), Config.get().announce);
            } else {
               this.warn(List.of(m));
            }
         }
      });
   }

   void warn(List<Member> members) {
      if (!this.isEnabled()) {
         return;
      }
      for (Member m : members) {
         if (listed(m.name())) {
            Chat.mod("§c" + m.name() + " in this group is on your blacklist" + reasonSuffix(m.name()));
         }
      }
   }

   static boolean listed(String name) {
      return Config.get().players.containsKey(name.toLowerCase(Locale.ROOT));
   }

   private static String plainReason(String name) {
      String r = Config.get().players.getOrDefault(name.toLowerCase(Locale.ROOT), "");
      return r.isBlank() ? "" : ": " + r;
   }

   static String reasonSuffix(String name) {
      return "§7" + plainReason(name);
   }

   private static boolean add(String name, String reason) {
      if (!name.matches("\\w{1,16}")) {
         return false;
      }
      Config.get().players.put(name.toLowerCase(Locale.ROOT), reason.trim());
      Config.get().save();
      return true;
   }

   public static LiteralArgumentBuilder<FabricClientCommandSource> command() {
      return ClientCommands.literal("blacklist")
         .executes(ctx -> list())
         .then(ClientCommands.literal("list").executes(ctx -> list()))
         .then(ClientCommands.literal("add").then(ClientCommands.argument("player", StringArgumentType.word())
            .executes(ctx -> added(StringArgumentType.getString(ctx, "player"), ""))
            .then(ClientCommands.argument("reason", StringArgumentType.greedyString())
               .executes(ctx -> added(StringArgumentType.getString(ctx, "player"), StringArgumentType.getString(ctx, "reason"))))))
         .then(ClientCommands.literal("remove").then(ClientCommands.argument("player", StringArgumentType.word())
            .suggests((ctx, b) -> {
               Config.get().players.keySet().forEach(b::suggest);
               return b.buildFuture();
            })
            .executes(ctx -> {
               String n = StringArgumentType.getString(ctx, "player");
               boolean was = Config.get().players.remove(n.toLowerCase(Locale.ROOT)) != null;
               Config.get().save();
               Chat.mod(was ? "§7Removed §f" + n + " §7from the blacklist." : "§c" + n + " isn't on the blacklist.");
               return 1;
            })));
   }

   private static int added(String name, String reason) {
      if (!add(name, reason)) {
         Chat.mod("§cThat isn't a player name.");
      } else {
         Chat.mod("§7Blacklisted §f" + name + reasonSuffix(name) + (INSTANCE.isEnabled() ? "" : " §8(turn on Party Blacklist to use it)"));
      }
      return 1;
   }

   private static int list() {
      Map<String, String> p = Config.get().players;
      Chat.mod(p.isEmpty() ? "§7Your blacklist is empty. §f/vibe blacklist add <name> [reason]" : "§7Blacklist (" + p.size() + "):");
      p.forEach((n, r) -> Chat.mod("§f" + n + reasonSuffix(n)));
      return 1;
   }

   public static final class Config {
      private static Config instance;
      /** Lower-case name to reason. */
      public Map<String, String> players = new TreeMap<>();
      public boolean announce;
      public boolean announceReason;

      static Config get() {
         if (instance == null) {
            instance = JsonConfig.load("partyblacklist", Config.class, Config::new);
            if (instance.players == null) instance.players = new TreeMap<>();
         }
         return instance;
      }

      void save() {
         JsonConfig.save("partyblacklist", this);
      }
   }

   static final class SettingsScreen extends VibeScreen {
      private String name = "";
      private String reason = "";

      SettingsScreen(Screen parent) {
         super("Party Blacklist", parent);
      }

      @Override
      protected void buildRows() {
         Config c = Config.get();
         this.rows.add(new Toggle("Enabled", INSTANCE::isEnabled, INSTANCE::setEnabled));
         this.rows.add(new Toggle("Say it in party chat", () -> c.announce, v -> c.announce = v));
         this.rows.add(new Toggle("Include the reason in party chat", () -> c.announceReason, v -> c.announceReason = v));
         this.rows.add(new Header("Add a player"));
         this.rows.add(new TextInput("Name", "Player name", 16, () -> this.name, v -> this.name = v));
         this.rows.add(new TextInput("Reason", "Optional", 60, () -> this.reason, v -> this.reason = v));
         this.rows.add(new Action("Add to blacklist", () -> {
            if (add(this.name.trim(), this.reason)) {
               this.name = "";
               this.reason = "";
               this.rebuild();
            }
         }));
         this.rows.add(new Header("Blacklisted (" + c.players.size() + "), click to remove"));
         for (String n : new ArrayList<>(c.players.keySet())) {
            this.rows.add(new Action(n + plainReason(n), () -> {
               c.players.remove(n);
               c.save();
               this.rebuild();
            }));
         }
      }

      @Override
      protected void save() {
         Config.get().save();
      }
   }
}
