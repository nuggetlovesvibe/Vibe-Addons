package com.vibeaddons.features.trophyfish;

import com.vibeaddons.core.Category;
import com.vibeaddons.core.Feature;
import com.vibeaddons.core.util.Chat;
import com.vibeaddons.core.util.ChatBus;
import com.vibeaddons.core.util.ItemData;
import com.vibeaddons.core.util.SafeEvents;
import com.vibeaddons.core.util.Skyblock;
import net.fabricmc.fabric.api.client.command.v2.ClientCommandRegistrationCallback;
import net.fabricmc.fabric.api.client.command.v2.ClientCommands;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.client.gui.screens.inventory.AbstractContainerScreen;
import net.minecraft.world.entity.player.Inventory;
import net.minecraft.world.inventory.Slot;

/** Trophy Fish Menu: /tf shows every trophy fish, how many you caught in each tier and how to catch it. */
public final class TrophyFishMenu extends Feature {
   public static final TrophyFishMenu INSTANCE = new TrophyFishMenu();
   private boolean open;
   private Screen screen;
   private int ticks;

   private TrophyFishMenu() {
      super("trophyfishmenu", "Trophy Fish Menu", "/tf or /trophyfish shows every trophy fish, how many you have in each tier and how to catch it", Category.FISHING, false);
   }

   @Override
   public String icon() {
      return "🐟";
   }

   @Override
   public int iconColor() {
      return 0xFFFFAA00;
   }

   @Override
   public void init() {
      ClientCommandRegistrationCallback.EVENT.register((d, ctx) -> {
         for (String cmd : new String[]{"tf", "trophyfish"}) {
            d.register(ClientCommands.literal(cmd).executes(c -> this.open()));
         }
      });
      ChatBus.listen((msg, overlay) -> {
         if (!overlay && this.isEnabled()) {
            TrophyCounts.chat(Skyblock.strip(msg.getString()));
         }
      });
      SafeEvents.END_CLIENT_TICK.register(this::tick);
   }

   private int open() {
      if (!this.isEnabled()) {
         Chat.mod("§7Turn on Trophy Fish Menu in the Vibe menu first.");
         return 0;
      }
      this.open = true; // next tick: the chat screen closes itself after running a command
      return 1;
   }

   private void tick(Minecraft mc) {
      if (this.open && mc.player != null) {
         this.open = false;
         mc.gui.setScreen(new TrophyFishScreen());
      }
      Screen s = mc.gui.screen();
      if (s != this.screen) {
         this.screen = s;
         this.ticks = 0;
      }
      // Menus fill a moment after they open.
      if (++this.ticks % 10 == 5 && this.ticks < 60 && s instanceof AbstractContainerScreen<?> cs && this.isEnabled()
         && Skyblock.strip(s.getTitle().getString()).trim().equals("Trophy Fish")) {
         this.odger(cs);
      }
   }

   /** Odger's menu lists the exact counts. */
   private void odger(AbstractContainerScreen<?> s) {
      TrophyCounts.Profile p = TrophyCounts.current();
      boolean any = false;
      for (Slot slot : s.getMenu().slots) {
         if (!(slot.container instanceof Inventory) && slot.hasItem()) {
            any |= TrophyCounts.odger(p, Skyblock.strip(slot.getItem().getHoverName().getString()),
               ItemData.lore(slot.getItem()).stream().map(Skyblock::strip).toList());
         }
      }
      if (any) {
         TrophyCounts.odgerDone();
      }
   }
}
