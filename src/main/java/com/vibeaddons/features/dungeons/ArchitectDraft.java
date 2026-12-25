package com.vibeaddons.features.dungeons;

import com.vibeaddons.core.Category;
import com.vibeaddons.core.Feature;
import com.vibeaddons.core.opts.Opts;
import com.vibeaddons.core.opts.OptsScreen;
import com.vibeaddons.core.ui.HudMessage;
import com.vibeaddons.core.util.Chat;
import com.vibeaddons.core.util.ChatBus;
import com.vibeaddons.core.util.Dungeon;
import com.vibeaddons.core.util.ItemData;
import com.vibeaddons.core.util.Skyblock;
import java.util.regex.Matcher;
import java.util.regex.Pattern;
import net.fabricmc.fabric.api.client.event.lifecycle.v1.ClientTickEvents;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.screens.Screen;

/** Architect Draft: when a puzzle is failed, pulls an Architect's First Draft from your sacks so you can reset it. */
public final class ArchitectDraft extends Feature {
   public static final ArchitectDraft INSTANCE = new ArchitectDraft();
   private static final String ID = "architectdraft";
   private static final String ITEM = "ARCHITECT_FIRST_DRAFT";
   static final Pattern FAIL = Pattern.compile("^PUZZLE FAIL! (\\w{1,16}) .+$|^\\[STATUE] Oruo the Omniscient: (\\w{1,16}) chose the wrong answer! .+$");
   private static final Pattern RESET = Pattern.compile("^You used the Architect's First Draft to reset (.+)!$");
   private long fetchAt = -1L;

   private ArchitectDraft() {
      super(ID, "Architect Draft", "Gets an Architect's First Draft from your sacks when you fail a puzzle", Category.DUNGEONS, false);
   }

   @Override
   public String icon() {
      return "✎";
   }

   @Override
   public int iconColor() {
      return 0xFF74C0FC;
   }

   /** Who failed the puzzle, or null when the line isn't a puzzle fail. */
   static String failedBy(String line) {
      Matcher m = FAIL.matcher(line);
      return !m.matches() ? null : m.group(1) != null ? m.group(1) : m.group(2);
   }

   @Override
   public void init() {
      ChatBus.listen((msg, overlay) -> {
         Minecraft mc = Minecraft.getInstance();
         if (overlay || !this.isEnabled() || mc.player == null || !Dungeon.inClear()) {
            return;
         }
         String s = Skyblock.strip(msg.getString()).trim();
         String who = failedBy(s);
         if (who != null) {
            if (who.equals(mc.player.getGameProfile().name()) || Opts.b(ID, "team", false)) {
               // The command right after the fail is often refused as "too fast".
               this.fetchAt = System.currentTimeMillis() + 1500L;
            }
            return;
         }
         Matcher m = RESET.matcher(s);
         if (m.matches() && Opts.b(ID, "party", false)) {
            Chat.command("pc Reset " + m.group(1) + " with a draft");
         }
      });
      ClientTickEvents.END_CLIENT_TICK.register(mc -> {
         if (this.fetchAt < 0L || System.currentTimeMillis() < this.fetchAt) {
            return;
         }
         this.fetchAt = -1L;
         if (mc.player == null || !this.isEnabled() || !Dungeon.inClear()) {
            return;
         }
         for (int i = 0; i < 36; i++) {
            if (ITEM.equals(ItemData.id(mc.player.getInventory().getItem(i)))) {
               HudMessage.show("§c§lPUZZLE FAILED! §eUse your draft", 3000L);
               return;
            }
         }
         HudMessage.show("§c§lPUZZLE FAILED! §eGetting a draft", 3000L);
         Chat.command("gfs " + ITEM.toLowerCase(java.util.Locale.ROOT) + " 1");
      });
   }

   @Override
   public Screen createSettingsScreen(Screen parent) {
      return new OptsScreen(parent, this, s -> s
         .toggle("team", "Also when a teammate fails", false)
         .toggle("party", "Tell party when you reset a puzzle", false));
   }
}
