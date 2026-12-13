package com.vibeaddons.features.autocommission;

import com.vibeaddons.core.Category;
import com.vibeaddons.core.Feature;
import com.vibeaddons.core.JsonConfig;
import com.vibeaddons.core.ui.VibeScreen;
import com.vibeaddons.core.util.ChatBus;
import com.vibeaddons.core.util.ItemData;
import com.vibeaddons.core.util.Skyblock;
import com.vibeaddons.features.commissionhighlight.CommissionHighlight;
import java.util.HashMap;
import java.util.Locale;
import java.util.Map;
import net.fabricmc.fabric.api.client.event.lifecycle.v1.ClientTickEvents;
import net.minecraft.client.KeyMapping;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.client.gui.screens.inventory.AbstractContainerScreen;
import net.minecraft.client.player.LocalPlayer;
import net.minecraft.world.inventory.AbstractContainerMenu;
import net.minecraft.world.inventory.ContainerInput;
import net.minecraft.world.inventory.Slot;

/**
 * Auto Claim Commission: clicks every finished commission in the Royal Pigeon / Commissions menu. Optionally uses the
 * Royal Pigeon from your hotbar the moment chat says a commission is complete, claims it, then closes the menu.
 * Automates menu clicks, so it may be bannable. Own implementation.
 */
public final class AutoClaimCommission extends Feature {
   public static final AutoClaimCommission INSTANCE = new AutoClaimCommission();
   /** Ticks before the same slot may be clicked again if it still shows as completed. */
   private static final int RECLICK_TICKS = 20;
   /** Ticks to wait for the menu after using the pigeon before giving up. */
   private static final int OPEN_TIMEOUT = 60;

   private int ticks;
   private int containerId = -1;
   private int wait;
   private final Map<Integer, Integer> clickedAt = new HashMap<>();
   private int claimedHere;
   private int idleTicks;

   // Royal Pigeon use: -1 idle, else ticks until use.
   private int pigeonIn = -1;
   private int swapBackSlot = -1;
   private int swapBackIn = -1;
   private int autoOpenedUntil = -1;

   private AutoClaimCommission() {
      super("autoclaimcommission", "Auto Claim Commission",
         "Claims finished commissions in the Royal Pigeon menu, optionally opening it when one completes. May be bannable", Category.MINING, false);
   }

   @Override
   public String icon() {
      return "⛏";
   }

   @Override
   public int iconColor() {
      return 0xFFFFAA00;
   }

   @Override
   public Screen createSettingsScreen(Screen parent) {
      return new SettingsScreen(parent);
   }

   private static Config c() {
      return Config.get();
   }

   @Override
   public void init() {
      Config.get();
      ClientTickEvents.END_CLIENT_TICK.register(this::tick);
      // Detection through ChatBus so chat hiders can't starve it.
      ChatBus.listen((msg, overlay) -> {
         if (overlay || !this.isEnabled() || !c().usePigeon || !Skyblock.inSkyblock()) {
            return;
         }
         if (isCompleteLine(msg.getString()) && this.pigeonIn < 0) {
            this.pigeonIn = Math.max(1, c().pigeonDelay);
         }
      });
   }

   static boolean isCompleteLine(String raw) {
      String lower = Skyblock.strip(raw).toLowerCase(Locale.ROOT);
      int idx = lower.indexOf("commission complete");
      // A colon before it means a player typed it.
      return idx >= 0 && lower.lastIndexOf(':', idx) < 0;
   }

   private void tick(Minecraft mc) {
      this.ticks++;
      LocalPlayer p = mc.player;
      if (!this.isEnabled() || p == null || mc.gameMode == null) {
         this.reset();
         return;
      }
      this.swapBack(p);
      this.usePigeon(mc, p);
      if (!(mc.gui.screen() instanceof AbstractContainerScreen<?> screen) || !CommissionHighlight.commissionMenu(screen)) {
         this.containerId = -1;
         if (this.autoOpenedUntil >= 0 && this.ticks > this.autoOpenedUntil) {
            this.autoOpenedUntil = -1;
         }
         return;
      }
      AbstractContainerMenu menu = screen.getMenu();
      if (menu.containerId != this.containerId) {
         this.containerId = menu.containerId;
         this.clickedAt.clear();
         this.claimedHere = 0;
         this.idleTicks = 0;
         this.wait = c().startDelay;
      }
      if (this.wait > 0) {
         this.wait--;
         return;
      }
      int containerSlots = menu.slots.size() - 36;
      for (int i = 0; i < containerSlots; i++) {
         Slot slot = menu.slots.get(i);
         if (slot.getItem().isEmpty() || !CommissionHighlight.completed(slot.getItem()) || !isCommissionItem(slot)) {
            continue;
         }
         Integer at = this.clickedAt.get(i);
         if (at != null && this.ticks - at < RECLICK_TICKS) {
            continue;
         }
         this.clickedAt.put(i, this.ticks);
         mc.gameMode.handleContainerInput(menu.containerId, i, 0, ContainerInput.PICKUP, p);
         this.claimedHere++;
         this.idleTicks = 0;
         this.wait = Math.max(0, c().clickDelay - 1);
         return;
      }
      // Nothing left: close the menu if we opened it ourselves (or always, if set).
      this.idleTicks++;
      boolean opened = this.autoOpenedUntil >= 0;
      if (this.idleTicks >= 10 && (opened && c().closeAfter || c().closeAlways && this.claimedHere > 0)) {
         this.autoOpenedUntil = -1;
         p.closeContainer();
      }
   }

   /** Only real commission items, not milestones or navigation. */
   private static boolean isCommissionItem(Slot slot) {
      String name = Skyblock.strip(slot.getItem().getHoverName().getString()).toLowerCase(Locale.ROOT);
      if (name.contains("commission")) {
         return true;
      }
      for (String line : ItemData.lore(slot.getItem())) {
         if (Skyblock.strip(line).toLowerCase(Locale.ROOT).contains("click to claim")) {
            return true;
         }
      }
      return false;
   }

   private void usePigeon(Minecraft mc, LocalPlayer p) {
      if (this.pigeonIn < 0) {
         return;
      }
      if (mc.gui.screen() != null) {
         // Wait until no menu is open; give up after a while.
         if (++this.pigeonIn > 200) {
            this.pigeonIn = -1;
         }
         return;
      }
      if (--this.pigeonIn > 0) {
         return;
      }
      this.pigeonIn = -1;
      var inv = p.getInventory();
      int current = inv.getSelectedSlot();
      for (int i = 0; i < 9; i++) {
         if ("ROYAL_PIGEON".equals(ItemData.id(inv.getItem(i)))) {
            if (i != current) {
               inv.setSelectedSlot(i);
               this.swapBackSlot = current;
               this.swapBackIn = 2;
               // Click on the next tick so the server sees the slot change first.
               this.pigeonClickNext = true;
            } else {
               KeyMapping.click(mc.options.keyUse.key);
            }
            this.autoOpenedUntil = this.ticks + OPEN_TIMEOUT;
            return;
         }
      }
   }

   private boolean pigeonClickNext;

   private void swapBack(LocalPlayer p) {
      if (this.pigeonClickNext) {
         this.pigeonClickNext = false;
         KeyMapping.click(Minecraft.getInstance().options.keyUse.key);
         return;
      }
      if (this.swapBackIn < 0) {
         return;
      }
      if (--this.swapBackIn <= 0) {
         if (this.swapBackSlot >= 0 && this.swapBackSlot < 9) {
            p.getInventory().setSelectedSlot(this.swapBackSlot);
         }
         this.swapBackSlot = -1;
         this.swapBackIn = -1;
      }
   }

   private void reset() {
      this.containerId = -1;
      this.pigeonIn = -1;
      this.pigeonClickNext = false;
      this.swapBackIn = -1;
      this.swapBackSlot = -1;
      this.autoOpenedUntil = -1;
   }

   public static final class Config {
      private static Config instance;
      public int startDelay = 4;
      public int clickDelay = 5;
      public boolean usePigeon = false;
      public int pigeonDelay = 10;
      public boolean closeAfter = true;
      public boolean closeAlways = false;

      public static Config get() {
         if (instance == null) {
            instance = JsonConfig.load("autoclaimcommission", Config.class, Config::new);
         }
         return instance;
      }

      public void save() {
         JsonConfig.save("autoclaimcommission", this);
      }
   }

   static final class SettingsScreen extends VibeScreen {
      SettingsScreen(Screen parent) {
         super("Auto Claim Commission", parent);
      }

      @Override
      protected void buildRows() {
         Config c = Config.get();
         this.rows.add(new Toggle("Enabled", INSTANCE::isEnabled, INSTANCE::setEnabled));
         this.rows.add(new Header("§c⚠ Automates menu clicks: may be bannable"));
         this.rows.add(new Header("Claiming"));
         this.rows.add(new Slider("First click delay", 0.0, 20.0, 1.0, () -> c.startDelay, v -> c.startDelay = (int)Math.round(v), v -> Math.round(v) + " ticks"));
         this.rows.add(new Slider("Click delay", 1.0, 20.0, 1.0, () -> c.clickDelay, v -> c.clickDelay = (int)Math.round(v), v -> Math.round(v) + " ticks"));
         this.rows.add(new Toggle("Close menu after claiming", () -> c.closeAlways, v -> c.closeAlways = v));
         this.rows.add(new Header("Royal Pigeon"));
         this.rows.add(new Toggle("Use pigeon when a commission completes", () -> c.usePigeon, v -> c.usePigeon = v));
         this.rows.add(new Slider("Pigeon delay", 1.0, 60.0, 1.0, () -> c.pigeonDelay, v -> c.pigeonDelay = (int)Math.round(v), v -> Math.round(v) + " ticks"));
         this.rows.add(new Toggle("Close menu it opened", () -> c.closeAfter, v -> c.closeAfter = v));
      }

      @Override
      protected boolean canReset() {
         return true;
      }

      @Override
      protected boolean reset() {
         JsonConfig.assign(Config.get(), new Config());
         this.rebuild();
         return true;
      }

      @Override
      protected void save() {
         Config.get().save();
      }
   }
}
