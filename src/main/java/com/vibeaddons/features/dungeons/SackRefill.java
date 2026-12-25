package com.vibeaddons.features.dungeons;

import com.vibeaddons.core.Category;
import com.vibeaddons.core.Feature;
import com.vibeaddons.core.opts.Opts;
import com.vibeaddons.core.opts.OptsScreen;
import com.vibeaddons.core.util.Chat;
import com.vibeaddons.core.util.ChatBus;
import com.vibeaddons.core.util.Dungeon;
import com.vibeaddons.core.util.ItemData;
import com.vibeaddons.core.util.Skyblock;
import java.util.HashSet;
import java.util.Locale;
import java.util.Set;
import java.util.regex.Matcher;
import java.util.regex.Pattern;
import net.fabricmc.fabric.api.client.event.lifecycle.v1.ClientTickEvents;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.world.item.ItemStack;

/** Sack Refill: tops up pearls, leaps, superboom and jerries from your sacks (/gfs) while you're in a dungeon. */
public final class SackRefill extends Feature {
   public static final SackRefill INSTANCE = new SackRefill();
   private static final String ID = "sackrefill";
   private static final Pattern EMPTY = Pattern.compile("^You have no (.+) in your Sacks!$");

   enum Item {
      PEARL("ENDER_PEARL", "Ender Pearls", 16, true), LEAP("SPIRIT_LEAP", "Spirit Leaps", 16, true), BOOM("SUPERBOOM_TNT", "Superboom TNT", 64, true),
      JERRY("INFLATABLE_JERRY", "Inflatable Jerries", 64, false);

      final String id;
      final String label;
      final int max;
      final boolean def;

      Item(String id, String label, int max, boolean def) {
         this.id = id;
         this.label = label;
         this.max = max;
         this.def = def;
      }
   }

   /** Items you carried this run: only those are refilled, so nothing you didn't bring lands in your inventory. */
   private final Set<Item> carried = new HashSet<>();
   private final Set<String> emptySacks = new HashSet<>();
   private Object level;
   private long nextAt;
   private int cursor;

   private SackRefill() {
      super(ID, "Sack Refill", "Refills pearls, leaps, superboom and jerries from your sacks when they run low in a dungeon", Category.DUNGEONS, false);
   }

   @Override
   public String icon() {
      return "⇪";
   }

   @Override
   public int iconColor() {
      return 0xFF8CE99A;
   }

   /** How many to fetch, or 0 when there's still enough. */
   static int need(int have, int max, int percent) {
      return have * 100 <= max * percent ? max - have : 0;
   }

   /** "Ender Pearl" from the server's message to ENDER_PEARL. */
   static String key(String name) {
      return name.trim().toUpperCase(Locale.ROOT).replace(' ', '_');
   }

   @Override
   public void init() {
      ChatBus.listen((msg, overlay) -> {
         if (overlay || !this.isEnabled()) {
            return;
         }
         Matcher m = EMPTY.matcher(Skyblock.strip(msg.getString()).trim());
         if (m.matches()) {
            this.emptySacks.add(key(m.group(1)));
         }
      });
      ClientTickEvents.END_CLIENT_TICK.register(mc -> {
         try {
            this.tick(mc);
         } catch (Throwable ignored) {
         }
      });
   }

   private void tick(Minecraft mc) {
      if (mc.level != this.level) {
         this.level = mc.level;
         this.carried.clear();
         this.emptySacks.clear();
         this.nextAt = System.currentTimeMillis() + 5000L;
      }
      if (mc.level == null || mc.player == null || !this.isEnabled() || mc.player.tickCount % 10 != 0 || !Dungeon.inDungeon()) {
         return;
      }
      Item[] all = Item.values();
      int[] have = new int[all.length];
      for (int i = 0; i < 36; i++) {
         ItemStack st = mc.player.getInventory().getItem(i);
         if (st.isEmpty()) {
            continue;
         }
         String id = ItemData.id(st);
         for (Item it : all) {
            if (it.id.equals(id)) {
               have[it.ordinal()] += st.getCount();
               this.carried.add(it);
            }
         }
      }
      long now = System.currentTimeMillis();
      if (now < this.nextAt || mc.gui.screen() != null || !Opts.b(ID, "boss", true) && Dungeon.inBoss()) {
         return;
      }
      Dungeon.Teammate me = Dungeon.teammate(mc.player.getGameProfile().name());
      if (me != null && me.dead()) {
         return;
      }
      int percent = Opts.i(ID, "below", 50);
      for (int n = 0; n < all.length; n++) {
         Item it = all[(this.cursor + n) % all.length];
         if (!Opts.b(ID, it.name().toLowerCase(Locale.ROOT), it.def) || !this.carried.contains(it) || this.emptySacks.contains(it.id)) {
            continue;
         }
         int need = need(have[it.ordinal()], it.max, percent);
         if (need > 0) {
            this.cursor = it.ordinal() + 1;
            this.nextAt = now + Opts.i(ID, "delay", 10) * 1000L;
            Chat.command("gfs " + it.id.toLowerCase(Locale.ROOT) + " " + need);
            return;
         }
      }
   }

   @Override
   public Screen createSettingsScreen(Screen parent) {
      return new OptsScreen(parent, this, s -> {
         s.slider("below", "Refill at or below", 10, 90, 5, 50, v -> Math.round(v) + "%")
            .slider("delay", "Time between refills", 5, 60, 1, 10, v -> Math.round(v) + "s")
            .toggle("boss", "Refill in boss", true)
            .header("Items");
         for (Item it : Item.values()) {
            s.toggle(it.name().toLowerCase(Locale.ROOT), it.label, it.def);
         }
      });
   }
}
