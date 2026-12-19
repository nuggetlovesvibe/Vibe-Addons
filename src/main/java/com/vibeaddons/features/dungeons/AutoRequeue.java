package com.vibeaddons.features.dungeons;

import com.vibeaddons.core.Category;
import com.vibeaddons.core.Feature;
import com.vibeaddons.core.opts.Opts;
import com.vibeaddons.core.opts.OptsScreen;
import com.vibeaddons.core.util.Chat;
import com.vibeaddons.core.util.ChatBus;
import com.vibeaddons.core.util.Dungeon;
import com.vibeaddons.core.util.PartyTracker;
import com.vibeaddons.core.util.Skyblock;
import com.vibeaddons.core.util.Ticks;
import com.vibeaddons.features.chatcommands.ChatCommands;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.network.chat.ClickEvent;
import net.minecraft.network.chat.Component;
import net.minecraft.network.chat.Style;

/**
 * Auto Requeue: when a Catacombs run ends ("> EXTRA STATS <") and you are the party leader (or solo), joins the same
 * floor again after a chosen delay. Skipped when someone asked for downtime (!dt); "/vibe requeue cancel" or the
 * [Cancel] button in chat stops a pending requeue.
 */
public final class AutoRequeue extends Feature {
   public static final AutoRequeue INSTANCE = new AutoRequeue();
   private static final String ID = "autorequeue";
   private static final String[] FLOORS = {"ONE", "TWO", "THREE", "FOUR", "FIVE", "SIX", "SEVEN"};
   /** Bumped on every schedule / cancel so a stale delayed task does nothing. */
   private int token;
   private boolean pending;

   private AutoRequeue() {
      super(ID, "Auto Requeue", "When a dungeon run ends and you're the party leader (or solo), joins the same floor again after a delay you choose (1-15s)", Category.DUNGEONS, false);
   }

   @Override
   public String icon() {
      return "↻";
   }

   @Override
   public Screen createSettingsScreen(Screen parent) {
      return new OptsScreen(parent, this, s -> s
         .slider("delay", "Delay after the run ends", 1, 15, 1, 5, v -> (int) v + "s")
         .toggle("dt", "Skip when someone asked for downtime (!dt)", true)
         .toggle("feedback", "Chat message with a Cancel button", true));
   }

   /** joininstance name of a floor: 0 = Entrance, 1-7 = F1-F7 / M1-M7. */
   static String instance(int floor, boolean master) {
      if (floor == 0) {
         return "CATACOMBS_ENTRANCE";
      }
      return (master ? "MASTER_CATACOMBS_FLOOR_" : "CATACOMBS_FLOOR_") + FLOORS[floor - 1];
   }

   /** Stops a pending requeue. Returns whether one was pending. */
   public boolean cancel() {
      this.token++;
      boolean was = this.pending;
      this.pending = false;
      return was;
   }

   @Override
   protected void onToggle(boolean enabled) {
      this.cancel();
   }

   @Override
   public void init() {
      ChatBus.listen((message, overlay) -> {
         if (overlay || !this.isEnabled()) {
            return;
         }
         try {
            String plain = Skyblock.strip(message.getString());
            if (plain.trim().equals("> EXTRA STATS <")) {
               this.onRunEnd();
            }
         } catch (Throwable ignored) {
         }
      });
   }

   private void onRunEnd() {
      if (!Dungeon.inDungeon()) {
         return;
      }
      int floor = Dungeon.floor();
      boolean master = Dungeon.master();
      if (floor < 0 || floor > 7) {
         this.say("§cCouldn't read the floor, not requeueing.");
         return;
      }
      if (PartyTracker.inParty && !PartyTracker.isLeader()) {
         return; // only the host queues
      }
      if (Opts.b(ID, "dt", true) && ChatCommands.INSTANCE.downtimeRequested()) {
         this.say("§eDowntime requested, not requeueing.");
         return;
      }
      String inst = instance(floor, master);
      String label = floor == 0 ? "Entrance" : (master ? "M" : "F") + floor;
      int delay = Math.max(1, Math.min(15, Opts.i(ID, "delay", 5)));
      int my = ++this.token;
      this.pending = true;
      if (Opts.b(ID, "feedback", true)) {
         Chat.mod(Component.literal("§bRequeueing §f" + label + " §bin §f" + delay + "s ")
            .append(Component.literal("§c[Cancel]").withStyle(Style.EMPTY.withClickEvent(new ClickEvent.RunCommand("/vibe requeue cancel")))));
      }
      Ticks.later(delay * 20, () -> {
         if (my != this.token || !this.pending || !this.isEnabled()) {
            return;
         }
         this.pending = false;
         if (PartyTracker.inParty && !PartyTracker.isLeader()) {
            this.say("§eNo longer party leader, not requeueing.");
            return;
         }
         if (Opts.b(ID, "dt", true) && ChatCommands.INSTANCE.downtimeRequested()) {
            this.say("§eDowntime requested, not requeueing.");
            return;
         }
         Chat.command("joininstance " + inst);
      });
   }

   private void say(String msg) {
      if (Opts.b(ID, "feedback", true)) {
         Chat.mod("§bAuto Requeue §7» " + msg);
      }
   }
}
