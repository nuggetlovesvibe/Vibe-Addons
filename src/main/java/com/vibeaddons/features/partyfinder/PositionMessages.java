package com.vibeaddons.features.partyfinder;

import com.mojang.brigadier.arguments.IntegerArgumentType;
import com.mojang.brigadier.arguments.StringArgumentType;
import com.mojang.brigadier.builder.LiteralArgumentBuilder;
import com.vibeaddons.core.Category;
import com.vibeaddons.core.Feature;
import com.vibeaddons.core.JsonConfig;
import com.vibeaddons.core.ui.VibeScreen;
import com.vibeaddons.core.util.Chat;
import com.vibeaddons.core.util.Dungeon;
import com.vibeaddons.core.util.PartyTracker;
import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;
import java.util.Set;
import net.fabricmc.fabric.api.client.command.v2.ClientCommands;
import net.fabricmc.fabric.api.client.command.v2.FabricClientCommandSource;
import net.fabricmc.fabric.api.client.event.lifecycle.v1.ClientTickEvents;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.client.multiplayer.ClientLevel;

/**
 * Position Messages: sends a party chat message the first time you reach a saved spot in a boss room each run. Spots
 * belong to the floor they were made on. Boss rooms only, because the other rooms move between runs.
 */
public final class PositionMessages extends Feature {
   public static final PositionMessages INSTANCE = new PositionMessages();

   public static final class Spot {
      public String floor = "";
      public double x;
      public double y;
      public double z;
      public String message = "";

      boolean near(double px, double py, double pz, double radius) {
         double dx = px - this.x;
         double dy = py - this.y;
         double dz = pz - this.z;
         return dx * dx + dy * dy + dz * dz <= radius * radius;
      }
   }

   private final Set<Spot> sent = new HashSet<>();
   private ClientLevel level;
   private long lastSent;

   private PositionMessages() {
      super("positionmessages", "Position Messages", "Sends a party message when you reach a saved spot in a dungeon boss room, once per run. Stand on the spot and use /vibe posmsg add <message>", Category.DUNGEONS, false);
   }

   @Override
   public String icon() {
      return "✉";
   }

   @Override
   public int iconColor() {
      return 0xFF74C0FC;
   }

   @Override
   public Screen createSettingsScreen(Screen parent) {
      return new SettingsScreen(parent);
   }

   @Override
   public void init() {
      ClientTickEvents.END_CLIENT_TICK.register(mc -> {
         if (mc.level != this.level) {
            this.level = mc.level;
            this.sent.clear();
         }
         if (!this.isEnabled() || mc.player == null || Config.get().spots.isEmpty() || !PartyTracker.inParty || !Dungeon.inBoss()) {
            return;
         }
         long now = System.currentTimeMillis();
         if (now - this.lastSent < 1000L || mc.player.isSpectator()) {
            return;
         }
         String floor = FinderParty.floorName(Dungeon.floor(), Dungeon.master());
         for (Spot s : Config.get().spots) {
            if (!s.message.isBlank() && s.floor.equals(floor) && !this.sent.contains(s) && s.near(mc.player.getX(), mc.player.getY(), mc.player.getZ(), Config.get().radius)) {
               this.sent.add(s);
               this.lastSent = now;
               Chat.command("pc " + s.message);
               return;
            }
         }
      });
   }

   public static LiteralArgumentBuilder<FabricClientCommandSource> command() {
      return ClientCommands.literal("posmsg")
         .executes(ctx -> list())
         .then(ClientCommands.literal("list").executes(ctx -> list()))
         .then(ClientCommands.literal("add").then(ClientCommands.argument("message", StringArgumentType.greedyString())
            .executes(ctx -> add(StringArgumentType.getString(ctx, "message")))))
         .then(ClientCommands.literal("remove").then(ClientCommands.argument("number", IntegerArgumentType.integer(1))
            .executes(ctx -> {
               int i = IntegerArgumentType.getInteger(ctx, "number") - 1;
               List<Spot> spots = Config.get().spots;
               if (i >= spots.size()) {
                  Chat.mod("§cNo spot with that number.");
                  return 0;
               }
               Chat.mod("§7Removed: §f" + label(spots.remove(i)));
               Config.get().save();
               return 1;
            })));
   }

   private static int add(String message) {
      Minecraft mc = Minecraft.getInstance();
      if (mc.player == null || !Dungeon.inBoss()) {
         Chat.mod("§cStand in a dungeon boss room to save a spot (other rooms move between runs).");
         return 0;
      }
      Spot s = new Spot();
      s.floor = FinderParty.floorName(Dungeon.floor(), Dungeon.master());
      s.x = mc.player.getX();
      s.y = mc.player.getY();
      s.z = mc.player.getZ();
      s.message = message;
      Config.get().spots.add(s);
      Config.get().save();
      INSTANCE.sent.add(s); // you're standing on it: don't send it right away
      Chat.mod("§7Saved §f" + label(s) + (INSTANCE.isEnabled() ? "" : " §8(turn on Position Messages to use it)"));
      return 1;
   }

   private static int list() {
      List<Spot> spots = Config.get().spots;
      Chat.mod(spots.isEmpty() ? "§7No spots saved. Stand in a boss room and use §f/vibe posmsg add <message>" : "§7Saved spots:");
      for (int i = 0; i < spots.size(); i++) {
         Chat.mod("§7" + (i + 1) + ". §f" + label(spots.get(i)));
      }
      return 1;
   }

   private static String label(Spot s) {
      return s.floor + " (" + (int)Math.floor(s.x) + ", " + (int)Math.floor(s.y) + ", " + (int)Math.floor(s.z) + "): " + s.message;
   }

   public static final class Config {
      private static Config instance;
      public List<Spot> spots = new ArrayList<>();
      public double radius = 2.0;

      static Config get() {
         if (instance == null) {
            instance = JsonConfig.load("positionmessages", Config.class, Config::new);
            if (instance.spots == null) instance.spots = new ArrayList<>();
         }
         return instance;
      }

      void save() {
         JsonConfig.save("positionmessages", this);
      }
   }

   static final class SettingsScreen extends VibeScreen {
      SettingsScreen(Screen parent) {
         super("Position Messages", parent);
      }

      @Override
      protected void buildRows() {
         Config c = Config.get();
         this.rows.add(new Toggle("Enabled", INSTANCE::isEnabled, INSTANCE::setEnabled));
         this.rows.add(new Slider("Distance to the spot", 1, 8, 0.5, () -> c.radius, v -> c.radius = v, v -> String.format(java.util.Locale.ROOT, "%.1f blocks", v)));
         this.rows.add(new Header("Add spots with /vibe posmsg add <message>"));
         for (Spot s : new ArrayList<>(c.spots)) {
            this.rows.add(new TextInput(s.floor + " " + (int)Math.floor(s.x) + " " + (int)Math.floor(s.y) + " " + (int)Math.floor(s.z), "Message", 200, () -> s.message, v -> s.message = v));
            this.rows.add(new Action("Remove this spot", () -> {
               c.spots.remove(s);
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
