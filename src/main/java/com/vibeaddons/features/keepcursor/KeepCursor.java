package com.vibeaddons.features.keepcursor;

import com.vibeaddons.core.opts.Opts;
import com.vibeaddons.core.opts.OptsScreen;
import net.minecraft.client.gui.screens.Screen;

import com.vibeaddons.core.Category;
import com.vibeaddons.core.Feature;
import com.vibeaddons.core.util.ContainerHooks;
import net.minecraft.client.Minecraft;

/**
 * Keep Cursor Position: when a menu closes and the next one opens right after (clicking through SkyBlock menus),
 * the cursor stays where it was instead of jumping to the middle of the screen.
 */
public final class KeepCursor extends Feature {
   public static final KeepCursor INSTANCE = new KeepCursor();
   /** A menu opening this soon after one closed counts as "the next menu". */
   private static final long WINDOW_MS = 1500;
   private double x;
   private double y;
   private long closedAt;

   private KeepCursor() {
      super("keepcursor", "Keep Cursor Position", "Your cursor stays in the same spot when a new menu opens instead of jumping to the center", Category.MISC, true);
   }

   @Override
   public String icon() {
      return "⌖";
   }

   @Override
   public void init() {
      ContainerHooks.CLOSE.add(() -> {
         Minecraft mc = Minecraft.getInstance();
         this.x = mc.mouseHandler.xpos();
         this.y = mc.mouseHandler.ypos();
         this.closedAt = System.currentTimeMillis();
      });
   }

   /** Where to put the cursor as a menu opens, or null to leave vanilla's centred cursor. */
   public static double[] restore() {
      KeepCursor k = INSTANCE;
      if (!k.isEnabled() || k.closedAt == 0 || System.currentTimeMillis() - k.closedAt > (long)Opts.n("keepcursor", "window", WINDOW_MS)) {
         return null;
      }
      k.closedAt = 0;
      return new double[]{k.x, k.y};
   }

   @Override
   public Screen createSettingsScreen(Screen parent) {
      return new OptsScreen(parent, this, s -> s.slider("window", "Remember for", 250, 5000, 250, 1500, v -> Math.round(v) + " ms"));
   }
}
