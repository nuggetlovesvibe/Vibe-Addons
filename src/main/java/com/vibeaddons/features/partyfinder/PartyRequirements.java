package com.vibeaddons.features.partyfinder;

import com.vibeaddons.core.Category;
import com.vibeaddons.core.Feature;
import com.vibeaddons.core.JsonConfig;
import com.vibeaddons.core.ui.VibeScreen;
import com.vibeaddons.core.util.Chat;
import com.vibeaddons.core.util.PartyTracker;
import com.vibeaddons.features.partyfinder.FinderParty.Member;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import net.minecraft.client.gui.screens.Screen;

/**
 * Party Requirements: while you lead a Party Finder group, kicks joiners who miss the floor's requirements. Someone
 * whose stats can't be read is never kicked for it (unless you choose to kick for a disabled inventory API).
 */
public final class PartyRequirements extends Feature {
   public static final PartyRequirements INSTANCE = new PartyRequirements();
   private static final String[] FLOORS = {"F1", "F2", "F3", "F4", "F5", "F6", "F7", "M1", "M2", "M3", "M4", "M5", "M6", "M7"};

   /** One floor's requirements. 0 or "" = not checked. */
   public static final class Req {
      public int classLevel;
      public int cata;
      /** Slowest accepted S+ time, in seconds. */
      public int sPlusSeconds;
      public int secretsK;
      public int magicalPower;
      /** Comma separated item names or ids, "a|b" = either. */
      public String items = "";

      boolean needsStats() {
         return this.cata > 0 || this.sPlusSeconds > 0 || this.secretsK > 0 || this.magicalPower > 0 || !this.items.isBlank();
      }
   }

   private PartyRequirements() {
      super("partyrequirements", "Party Requirements", "While you lead a Party Finder group, automatically kicks joiners below your class level, Catacombs level, S+ time, secrets, magical power or item requirements, set per floor. Can also kick duplicate classes", Category.DUNGEONS, false);
   }

   @Override
   public String icon() {
      return "✔";
   }

   @Override
   public int iconColor() {
      return 0xFFFF6B6B;
   }

   @Override
   public Screen createSettingsScreen(Screen parent) {
      return new SettingsScreen(parent);
   }

   @Override
   public void init() {
      PartyQueue.register();
      PartyQueue.JOINED.add(this::onJoin);
   }

   private void onJoin(Member m) {
      Config c = Config.get();
      if (!this.isEnabled() || !PartyTracker.isLeader() || c.exempt(m.name()) || PartyQueue.recentlyKicked(m.name())) {
         return;
      }
      if (c.duplicates) {
         for (Member o : PartyQueue.members()) {
            if (!o.name().equalsIgnoreCase(m.name()) && o.clazz().equals(m.clazz())) {
               PartyQueue.kick(m.name(), "duplicate " + m.clazz(), c.announce);
               return;
            }
         }
      }
      int floor = PartyQueue.floor();
      boolean master = PartyQueue.master();
      Req req = c.floors.get(FinderParty.floorName(floor, master));
      if (req == null) {
         return;
      }
      if (m.level() < req.classLevel) {
         PartyQueue.kick(m.name(), "class level " + m.level() + "/" + req.classLevel, c.announce);
         return;
      }
      if (!req.needsStats()) {
         return;
      }
      if (!HypixelStats.hasKey()) {
         Chat.mod("§eCan't check " + m.name() + "'s stats without a Hypixel API key (/vibe hypixelkey), not kicking.");
         return;
      }
      HypixelStats.get(m.name(), r -> {
         // The lookup takes a moment: they may have left, or leadership may have moved.
         if (!this.isEnabled() || !PartyTracker.MEMBERS.contains(m.name()) || PartyQueue.recentlyKicked(m.name())) {
            return;
         }
         if (r.stats() == null) {
            Chat.mod("§eCouldn't check " + m.name() + " (" + r.error() + "), not kicking.");
            return;
         }
         List<String> why = failures(req, floor, master, r.stats(), c.kickApiOff);
         if (!why.isEmpty()) {
            PartyQueue.kick(m.name(), String.join(", ", why), c.announce);
         }
      });
   }

   /** Every stat requirement the player misses, as short "have/need" text. */
   static List<String> failures(Req q, int floor, boolean master, PlayerStats s, boolean kickApiOff) {
      List<String> out = new ArrayList<>();
      if (q.cata > 0 && s.cata() < q.cata) {
         out.add("Cata " + (int)s.cata() + "/" + q.cata);
      }
      if (q.sPlusSeconds > 0) {
         long pb = s.sPlusOn(floor, master);
         String need = PlayerStats.time(q.sPlusSeconds * 1000L);
         if (pb <= 0) {
            out.add("no " + FinderParty.floorName(floor, master) + " S+");
         } else if (pb / 1000L > q.sPlusSeconds) {
            out.add("S+ " + PlayerStats.time(pb) + "/" + need);
         }
      }
      if (q.secretsK > 0 && s.secrets() < q.secretsK * 1000L) {
         out.add(String.format(Locale.ROOT, "secrets %.1fk/%dk", s.secrets() / 1000.0, q.secretsK));
      }
      if (q.magicalPower > 0 && s.magicalPower() >= 0 && s.magicalPower() < q.magicalPower) {
         out.add("MP " + s.magicalPower() + "/" + q.magicalPower);
      }
      if (!q.items.isBlank()) {
         if (!s.inventoryApi()) {
            if (kickApiOff) {
               out.add("inventory API off");
            }
         } else {
            for (String item : q.items.split(",")) {
               if (!item.isBlank() && !s.owns(item)) {
                  out.add("no " + item.trim().replace("|", " or "));
               }
            }
         }
      }
      return out;
   }

   public static final class Config {
      private static Config instance;
      public Map<String, Req> floors = new HashMap<>();
      public boolean duplicates;
      public boolean announce;
      public boolean kickApiOff;
      public String never = "";

      static Config get() {
         if (instance == null) {
            instance = JsonConfig.load("partyrequirements", Config.class, Config::new);
            if (instance.floors == null) instance.floors = new HashMap<>();
            if (instance.never == null) instance.never = "";
         }
         return instance;
      }

      boolean exempt(String name) {
         for (String n : this.never.split("[,\\s]+")) {
            if (n.equalsIgnoreCase(name)) {
               return true;
            }
         }
         return false;
      }

      void save() {
         JsonConfig.save("partyrequirements", this);
      }
   }

   static final class SettingsScreen extends VibeScreen {
      private int floor;

      SettingsScreen(Screen parent) {
         super("Party Requirements", parent);
         String now = FinderParty.floorName(PartyQueue.floor(), PartyQueue.master());
         this.floor = Math.max(0, List.of(FLOORS).indexOf(now));
      }

      private static String off(double v, String text) {
         return Math.round(v) == 0 ? "Off" : text;
      }

      @Override
      protected void buildRows() {
         Config c = Config.get();
         this.rows.add(new Toggle("Enabled", INSTANCE::isEnabled, INSTANCE::setEnabled));
         this.rows.add(new Toggle("Kick duplicate classes", () -> c.duplicates, v -> c.duplicates = v));
         this.rows.add(new Toggle("Say why in party chat", () -> c.announce, v -> c.announce = v));
         this.rows.add(new TextInput("Never kick", "Names, comma separated", 200, () -> c.never, v -> c.never = v));
         this.rows.add(new Header("Requirements per floor"));
         this.rows.add(new Dropdown("Floor to edit", FLOORS, () -> this.floor, v -> this.floor = v));
         this.rows.add(new Slider("Class level", 0, 50, 1, () -> this.view().classLevel, v -> this.edit().classLevel = (int)Math.round(v), v -> off(v, String.valueOf(Math.round(v)))));
         this.rows.add(new Header("Need a Hypixel API key"));
         this.rows.add(new Action("Hypixel API key: " + HypixelStats.keyState() + " (click to paste)", PartyJoinProfile::pasteKey));
         this.rows.add(new Slider("Catacombs level", 0, 60, 1, () -> this.view().cata, v -> this.edit().cata = (int)Math.round(v), v -> off(v, String.valueOf(Math.round(v)))));
         this.rows.add(new Slider("S+ time or faster", 0, 900, 5, () -> this.view().sPlusSeconds, v -> this.edit().sPlusSeconds = (int)Math.round(v), v -> off(v, PlayerStats.time(Math.round(v) * 1000L))));
         this.rows.add(new Slider("Secrets", 0, 200, 1, () -> this.view().secretsK, v -> this.edit().secretsK = (int)Math.round(v), v -> off(v, Math.round(v) + "k")));
         this.rows.add(new Slider("Magical power", 0, 2000, 10, () -> this.view().magicalPower, v -> this.edit().magicalPower = (int)Math.round(v), v -> off(v, String.valueOf(Math.round(v)))));
         this.rows.add(new TextInput("Items", "Hyperion|Valkyrie, Terminator", 200, () -> this.view().items, v -> this.edit().items = v));
         this.rows.add(new Toggle("Kick when items can't be checked (API off)", () -> c.kickApiOff, v -> c.kickApiOff = v));
      }

      private Req view() {
         return Config.get().floors.getOrDefault(FLOORS[this.floor], new Req());
      }

      private Req edit() {
         return Config.get().floors.computeIfAbsent(FLOORS[this.floor], k -> new Req());
      }

      @Override
      protected void save() {
         Config.get().save();
      }
   }
}
