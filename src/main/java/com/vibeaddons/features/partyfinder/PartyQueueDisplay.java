package com.vibeaddons.features.partyfinder;

import com.vibeaddons.core.Category;
import com.vibeaddons.core.Feature;
import com.vibeaddons.core.JsonConfig;
import com.vibeaddons.core.hud.HudPos;
import com.vibeaddons.core.hud.TextHud;
import com.vibeaddons.core.ui.VibeScreen;
import com.vibeaddons.core.util.Dungeon;
import com.vibeaddons.features.partyfinder.FinderParty.Member;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import net.minecraft.client.gui.screens.Screen;

/** Party Queue Display: a HUD with your group's members, classes and levels while it's in the dungeon finder. */
public final class PartyQueueDisplay extends Feature {
   public static final PartyQueueDisplay INSTANCE = new PartyQueueDisplay();

   private PartyQueueDisplay() {
      super("partyqueuedisplay", "Party Queue Display", "While your group is queued in Party Finder, a HUD shows each member's class, class level and Catacombs level, and which classes are missing", Category.DUNGEONS, false);
   }

   @Override
   public String icon() {
      return "≡";
   }

   @Override
   public int iconColor() {
      return 0xFF51CF66;
   }

   @Override
   public Screen createSettingsScreen(Screen parent) {
      return new SettingsScreen(parent);
   }

   @Override
   public void init() {
      PartyQueue.register();
      TextHud.register("Party Queue Display", "party_queue_display", () -> Config.get().pos, new Config().pos, this::isEnabled, () -> Config.get().save(),
         () -> Config.get().box, () -> Config.get().opacity, this::lines);
   }

   private List<String> lines(boolean preview) {
      if (preview) {
         return build(List.of(new Member("Steve", "Mage", 50), new Member("Alex", "Archer", 46), new Member("Herobrine", "Tank", 42)), 7, true, 83_000L, false);
      }
      if (!PartyQueue.queued() || Dungeon.inDungeon()) {
         return List.of();
      }
      return build(PartyQueue.members(), PartyQueue.floor(), PartyQueue.master(), System.currentTimeMillis() - PartyQueue.since(), PartyQueue.full());
   }

   private static List<String> build(List<Member> members, int floor, boolean master, long ms, boolean full) {
      Config c = Config.get();
      List<String> out = new ArrayList<>();
      out.add("§b§lParty Queue" + (floor >= 0 ? " §r§c" + FinderParty.floorName(floor, master) : "") + " §7" + members.size() + "/5 §8" + PlayerStats.time(Math.max(1000L, ms)));
      List<String> missing = new ArrayList<>(List.of(PartyFinderHelper.CLASSES));
      for (Member m : members) {
         HypixelStats.Result r = c.stats ? HypixelStats.peek(m.name()) : null;
         // Someone who was in the party before it was queued: chat never said their class, but Hypixel's API does.
         String clazz = m.clazz().isEmpty() && r != null && r.stats() != null ? r.stats().className() : m.clazz();
         missing.remove(clazz);
         String line = "§f" + m.name() + (clazz.isEmpty() ? " §8?" : " " + code(clazz) + clazz + (m.level() > 0 ? " §7" + m.level() : ""));
         if (r != null && r.stats() != null) {
            line += " §8| §7Cata §e" + String.format(Locale.ROOT, "%.1f", r.stats().cata());
         }
         out.add(line);
      }
      if (full) {
         out.add("§aGroup is full!");
      } else if (c.missing && !missing.isEmpty()) {
         StringBuilder b = new StringBuilder("§7Missing: ");
         for (int i = 0; i < missing.size(); i++) {
            b.append(i > 0 ? "§8, " : "").append(code(missing.get(i))).append(missing.get(i));
         }
         out.add(b.toString());
      }
      return out;
   }

   /** Class colour as a § code, the same colours as Dungeon.classColor. */
   static String code(String clazz) {
      return switch (clazz) {
         case "Archer" -> "§c";
         case "Tank" -> "§a";
         case "Berserk" -> "§6";
         case "Healer" -> "§d";
         case "Mage" -> "§b";
         default -> "§7";
      };
   }

   public static final class Config {
      private static Config instance;
      public HudPos pos = new HudPos(0.01F, 0.35F);
      public boolean box = true;
      public int opacity = 60;
      public boolean missing = true;
      public boolean stats = true;

      static Config get() {
         if (instance == null) {
            instance = JsonConfig.load("partyqueuedisplay", Config.class, Config::new);
         }
         return instance;
      }

      void save() {
         JsonConfig.save("partyqueuedisplay", this);
      }
   }

   static final class SettingsScreen extends VibeScreen {
      SettingsScreen(Screen parent) {
         super("Party Queue Display", parent);
      }

      @Override
      protected void buildRows() {
         Config c = Config.get();
         this.rows.add(new Toggle("Enabled", INSTANCE::isEnabled, INSTANCE::setEnabled));
         this.rows.add(new Toggle("Missing classes", () -> c.missing, v -> c.missing = v));
         this.rows.add(new Toggle("Catacombs level (needs a Hypixel API key)", () -> c.stats, v -> c.stats = v));
         this.rows.add(new Action("Hypixel API key: " + HypixelStats.keyState() + " (click to paste)", () -> PartyJoinProfile.pasteKey()));
         this.rows.add(new Toggle("Background", () -> c.box, v -> c.box = v));
         this.rows.add(new Slider("Background opacity", 0, 100, 1, () -> c.opacity, v -> c.opacity = (int)Math.round(v), v -> Math.round(v) + "%"));
      }

      @Override
      protected void save() {
         Config.get().save();
      }
   }
}
