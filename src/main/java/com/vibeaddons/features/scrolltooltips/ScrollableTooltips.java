package com.vibeaddons.features.scrolltooltips;

import com.vibeaddons.core.Category;
import com.vibeaddons.core.Feature;
import com.vibeaddons.core.JsonConfig;
import com.vibeaddons.core.ui.VibeScreen;
import com.vibeaddons.core.util.ContainerHooks;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.client.gui.screens.inventory.AbstractContainerScreen;
import net.minecraft.world.inventory.Slot;
import net.minecraft.world.item.ItemStack;
import org.joml.Vector2i;
import org.joml.Vector2ic;

/**
 * Scrollable Tooltips: item tooltips taller than the screen can be scrolled with the mouse wheel.
 * Idea from the Scrollable Tooltips mod (modrinth.com/mod/scrollabletips); written from scratch, no code copied.
 */
public final class ScrollableTooltips extends Feature {
   public static final ScrollableTooltips INSTANCE = new ScrollableTooltips();
   /** Gap kept between the tooltip and the screen edge (covers the frame drawn around the content). */
   private static final int MARGIN = 4;

   public static final class Config {
      /** Pixels moved per wheel notch. */
      public int speed = 12;
      public boolean invert = false;
      public boolean smooth = true;
      /** Shift + wheel moves the tooltip left / right. */
      public boolean sideways = true;
   }

   private static Config config;
   /** Target scroll in px from the top, and the eased value actually drawn. */
   private double target;
   private double shown;
   private long lastFrame;
   /** The hovered item the scroll belongs to; a new one resets it. */
   private Slot slot;
   private ItemStack stack = ItemStack.EMPTY;
   /** How far the last oversized tooltip could scroll, and when it was drawn. */
   private int maxScroll;
   private long drawnAt;
   /** Sideways offset (Shift + wheel) and how far it can go left / right. */
   private double side;
   private int minSide;
   private int maxSide;

   private ScrollableTooltips() {
      super("scrolltooltips", "Scrollable Tooltips", "Scroll item tooltips that are taller than the screen with the mouse wheel, Shift + wheel moves them sideways", Category.MISC, false);
   }

   @Override
   public String icon() {
      return "↕";
   }

   @Override
   public int iconColor() {
      return 0xFFA8C8FF;
   }

   static Config c() {
      if (config == null) {
         config = JsonConfig.load("scrolltooltips", Config.class, Config::new);
      }
      return config;
   }

   @Override
   public void init() {
      c();
      // First in line so a scrollable tooltip wins over other scroll handlers (e.g. Storage Overlay).
      ContainerHooks.SCROLLS.add(0, (s, mx, my, amount) -> this.scroll(s, amount));
      ContainerHooks.CLOSE.add(this::reset);
   }

   @Override
   protected void onToggle(boolean enabled) {
      this.reset();
   }

   private void reset() {
      this.target = 0;
      this.shown = 0;
      this.slot = null;
      this.stack = ItemStack.EMPTY;
      this.maxScroll = 0;
      this.side = 0;
   }

   private static boolean shift() {
      return com.vibeaddons.core.util.Compat.keyDown(com.mojang.blaze3d.platform.InputConstants.KEY_LSHIFT)
         || com.vibeaddons.core.util.Compat.keyDown(com.mojang.blaze3d.platform.InputConstants.KEY_RSHIFT);
   }

   private boolean scroll(AbstractContainerScreen<?> s, double amount) {
      boolean sideways = c().sideways && shift();
      if (!this.isEnabled() || this.maxScroll <= 0 && !sideways || System.currentTimeMillis() - this.drawnAt > 250) {
         return false;
      }
      Slot h = ContainerHooks.hovered(s);
      if (h == null || !h.hasItem() || h != this.slot) {
         return false;
      }
      double dir = c().invert ? -amount : amount;
      if (sideways) {
         this.side = Math.clamp(this.side + dir * c().speed, this.minSide, this.maxSide);
         return true;
      }
      this.target = Math.clamp(this.target - dir * c().speed, 0.0, this.maxScroll);
      return true;
   }

   /** Called for every tooltip drawn, with vanilla's chosen position. Returns where to draw it instead. */
   public static Vector2ic position(Vector2ic vanilla, int screenWidth, int screenHeight, int tooltipWidth, int tooltipHeight) {
      ScrollableTooltips t = INSTANCE;
      if (!t.isEnabled() || !(Minecraft.getInstance().gui.screen() instanceof AbstractContainerScreen<?> s)) {
         return vanilla;
      }
      int max = tooltipHeight + MARGIN * 2 - screenHeight;
      if (max <= 0 && !c().sideways) {
         return vanilla;
      }
      Slot h = ContainerHooks.hovered(s);
      ItemStack st = h == null ? ItemStack.EMPTY : h.getItem();
      if (h != t.slot || st != t.stack) {
         t.slot = h;
         t.stack = st;
         t.target = 0;
         t.shown = 0;
         t.side = 0;
      }
      long now = System.currentTimeMillis();
      // Any part of the tooltip can be brought on screen, whichever side it hangs off.
      t.minSide = Math.min(0, screenWidth - MARGIN - tooltipWidth - vanilla.x());
      t.maxSide = Math.max(0, MARGIN - vanilla.x());
      if (tooltipWidth + MARGIN * 2 < screenWidth) {
         // It fits: let it slide over the whole width, to uncover what's behind it.
         t.minSide = MARGIN - vanilla.x();
         t.maxSide = Math.max(t.minSide, screenWidth - MARGIN - tooltipWidth - vanilla.x());
      }
      t.side = Math.clamp(t.side, Math.min(0, t.minSide), Math.max(0, t.maxSide));
      int x = vanilla.x() + (int)Math.round(t.side);
      t.maxScroll = Math.max(0, max);
      if (max <= 0) {
         t.drawnAt = now;
         return t.side == 0 ? vanilla : new Vector2i(x, vanilla.y());
      }
      t.target = Math.clamp(t.target, 0.0, max);
      if (c().smooth) {
         double dt = Math.min(100, now - t.lastFrame) / 1000.0;
         t.shown += (t.target - t.shown) * (1 - Math.exp(-dt * 18));
         if (Math.abs(t.target - t.shown) < 0.5) {
            t.shown = t.target;
         }
      } else {
         t.shown = t.target;
      }
      t.lastFrame = now;
      t.drawnAt = now;
      return new Vector2i(x, MARGIN - (int)Math.round(t.shown));
   }

   @Override
   public Screen createSettingsScreen(Screen parent) {
      return new VibeScreen("Scrollable Tooltips", parent) {
         @Override
         protected void buildRows() {
            Config c = c();
            this.rows.add(new Toggle("Enabled", ScrollableTooltips.INSTANCE::isEnabled, ScrollableTooltips.INSTANCE::setEnabled));
            this.rows.add(new Slider("Scroll speed", 4.0, 40.0, 2.0, () -> c.speed, v -> c.speed = (int)Math.round(v), v -> Math.round(v) + " px"));
            this.rows.add(new Toggle("Smooth scrolling", () -> c.smooth, v -> c.smooth = v));
            this.rows.add(new Toggle("Shift + wheel moves it sideways", () -> c.sideways, v -> c.sideways = v));
            this.rows.add(new Toggle("Invert scroll direction", () -> c.invert, v -> c.invert = v));
         }

         @Override
         protected boolean canReset() {
            return true;
         }

         @Override
         protected boolean reset() {
            JsonConfig.assign(c(), new Config());
            this.rebuild();
            return true;
         }

         @Override
         protected void save() {
            JsonConfig.save("scrolltooltips", c());
         }
      };
   }
}
