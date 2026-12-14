package com.vibeaddons.features.dungeons;

import com.vibeaddons.core.Category;
import com.vibeaddons.core.Feature;
import com.vibeaddons.core.JsonConfig;
import com.vibeaddons.core.hud.Bubble;
import com.vibeaddons.core.hud.HudPos;
import com.vibeaddons.core.ui.VibeScreen;
import com.vibeaddons.core.util.ChatBus;
import com.vibeaddons.core.util.Dungeon;
import com.vibeaddons.core.util.Skyblock;
import com.vibeaddons.features.dungeons.map.DungeonScan;
import java.util.HashSet;
import java.util.Set;
import java.util.regex.Matcher;
import java.util.regex.Pattern;
import net.fabricmc.fabric.api.client.event.lifecycle.v1.ClientTickEvents;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.client.resources.sounds.SimpleSoundInstance;
import net.minecraft.sounds.SoundEvents;

/**
 * Room Notifications: a bubble when the dungeon room you're in gets cleared (its map checkmark appears) and when you've
 * found all of its secrets (the action bar's "X/Y Secrets" reaches Y/Y).
 */
public final class RoomNotifications extends Feature {
   public static final RoomNotifications INSTANCE = new RoomNotifications();
   private static final Pattern SECRETS = Pattern.compile("(\\d+)/(\\d+) Secrets");
   /** How long after leaving a room its checkmark still counts as yours (the map lags behind). */
   private static final long LEAVE_GRACE_MS = 3000L;
   private final Bubble bubble = new Bubble("✔", () -> c().bubble, () -> c().bubblePos);
   private final DungeonScan.State[] last = new DungeonScan.State[121];
   /** Rooms where we saw fewer than all secrets, and rooms already announced as done. */
   private final Set<Object> incomplete = new HashSet<>();
   private final Set<Object> secretsDone = new HashSet<>();
   private Object room;
   private Object prevRoom;
   private long leftAt;
   private ClientLevel level;

   private RoomNotifications() {
      super("roomnotifications", "Room Notifications", "Notifies you when your dungeon room is cleared and when all its secrets are found", Category.DUNGEONS, true);
   }

   @Override
   public String icon() {
      return "✔";
   }

   @Override
   public int iconColor() {
      return 0xFF55FF55;
   }

   @Override
   public Screen createSettingsScreen(Screen parent) {
      return new SettingsScreen(parent);
   }

   static Config c() {
      return Config.get();
   }

   @Override
   public void init() {
      Config.get();
      this.bubble.register("Room Notifications", "roomnotifications_bubble", this::isEnabled, () -> c().save(), "§a§lRoom Cleared!", "§fCheckmark on the map", new HudPos(0.40F, 0.27F));
      ClientTickEvents.END_CLIENT_TICK.register(mc -> {
         try {
            this.tick(mc);
         } catch (Throwable ignored) {
         }
      });
      ChatBus.listen((msg, overlay) -> {
         if (!overlay || !this.isEnabled() || !c().secrets) {
            return;
         }
         Matcher m = SECRETS.matcher(Skyblock.strip(msg.getString()));
         if (!m.find()) {
            return;
         }
         int found = Integer.parseInt(m.group(1));
         int total = Integer.parseInt(m.group(2));
         Minecraft.getInstance().execute(() -> this.secrets(found, total));
      });
   }

   /** The room you're standing in: the scanner's room when it knows it, else the map cell. */
   private static Object roomKey(Minecraft mc) {
      DungeonScan.Unique u = DungeonScan.roomAt(mc.player.getX(), mc.player.getZ());
      return u != null ? u : DungeonScan.cellAt(mc.player.getX(), mc.player.getZ());
   }

   private void secrets(int found, int total) {
      Minecraft mc = Minecraft.getInstance();
      if (mc.player == null || total <= 0 || !Dungeon.inDungeon() || Dungeon.inBoss()) {
         return;
      }
      Object key = roomKey(mc);
      if (found < total) {
         this.incomplete.add(key);
         this.secretsDone.remove(key);
         return;
      }
      // Only rooms we watched go from incomplete to done: walking into a finished room says nothing.
      if (this.incomplete.remove(key) && this.secretsDone.add(key)) {
         this.show("§b§lSecrets Done!", "§f" + total + "/" + total + " secrets found");
      }
   }

   private void tick(Minecraft mc) {
      if (mc.level != this.level) {
         this.level = mc.level;
         java.util.Arrays.fill(this.last, null);
         this.incomplete.clear();
         this.secretsDone.clear();
         this.room = this.prevRoom = null;
      }
      if (mc.player == null || !this.isEnabled() || !Dungeon.inDungeon() || Dungeon.inBoss()) {
         return;
      }
      Object now = roomKey(mc);
      if (!now.equals(this.room)) {
         this.prevRoom = this.room;
         this.leftAt = System.currentTimeMillis();
         this.room = now;
      }
      boolean fire = false;
      for (int i = 0; i < 121; i++) {
         DungeonScan.Tile t = DungeonScan.GRID[i];
         DungeonScan.State s = t == null || t.door ? null : t.state;
         DungeonScan.State before = this.last[i];
         this.last[i] = s;
         if (s == null || before == null || cleared(before) || !cleared(s)) {
            continue;
         }
         Object key = t.unique != null ? t.unique : (Object)i;
         if (key.equals(this.room) || key.equals(this.prevRoom) && System.currentTimeMillis() - this.leftAt < LEAVE_GRACE_MS) {
            fire = true;
         }
      }
      if (fire && c().cleared) {
         this.show("§a§lRoom Cleared!", "§fCheckmark on the map");
      }
   }

   private static boolean cleared(DungeonScan.State s) {
      return s == DungeonScan.State.CLEARED || s == DungeonScan.State.GREEN;
   }

   private void show(String top, String sub) {
      this.bubble.show(top, sub);
      if (c().sound) {
         Minecraft.getInstance().getSoundManager().play(SimpleSoundInstance.forUI(SoundEvents.NOTE_BLOCK_PLING.value(), 1.5F, 0.6F));
      }
   }

   public static final class Config {
      private static Config instance;
      public boolean cleared = true;
      public boolean secrets = true;
      public boolean sound = true;
      public Bubble.Style bubble = style();
      public HudPos bubblePos = new HudPos(0.40F, 0.27F);

      private static Bubble.Style style() {
         Bubble.Style s = new Bubble.Style();
         s.seconds = 2.0F;
         return s;
      }

      public static Config get() {
         if (instance == null) {
            instance = JsonConfig.load("roomnotifications", Config.class, Config::new);
            Config d = new Config();
            if (instance.bubble == null) instance.bubble = d.bubble;
            if (instance.bubblePos == null) instance.bubblePos = d.bubblePos;
         }
         return instance;
      }

      public void save() {
         JsonConfig.save("roomnotifications", this);
      }
   }

   static final class SettingsScreen extends VibeScreen {
      SettingsScreen(Screen parent) {
         super("Room Notifications", parent);
      }

      @Override
      protected void buildRows() {
         Config c = Config.get();
         this.rows.add(new Toggle("Enabled", INSTANCE::isEnabled, INSTANCE::setEnabled));
         this.rows.add(new Toggle("Room Cleared notification", () -> c.cleared, v -> c.cleared = v));
         this.rows.add(new Toggle("Secrets Done notification", () -> c.secrets, v -> c.secrets = v));
         this.rows.add(new Toggle("Sound", () -> c.sound, v -> c.sound = v));
         Bubble.rows(this, this.rows, c.bubble);
      }

      @Override
      protected void save() {
         Config.get().save();
      }
   }
}
