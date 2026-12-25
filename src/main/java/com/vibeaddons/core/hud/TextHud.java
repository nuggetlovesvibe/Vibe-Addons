package com.vibeaddons.core.hud;

import com.vibeaddons.VibeAddons;
import com.vibeaddons.core.util.SafeEvents;
import com.vibeaddons.core.util.Ticks;
import java.util.List;
import java.util.function.BooleanSupplier;
import java.util.function.Function;
import java.util.function.IntSupplier;
import java.util.function.Supplier;
import net.fabricmc.fabric.api.client.rendering.v1.hud.VanillaHudElements;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.Font;
import net.minecraft.client.gui.GuiGraphicsExtractor;

/**
 * A movable HUD of text lines in the mod's HUD style (Vibe or Wabi box from Menu Settings). The lines function gets
 * true for the Edit GUI preview and returns an empty list to hide.
 */
public final class TextHud {
   private final Function<Boolean, List<String>> lines;
   private final BooleanSupplier boxed;
   private final IntSupplier opacity;

   /** Lines and size of the live HUD, built once per tick: many of these search the whole sidebar or tab list. */
   private List<String> live = List.of();
   private int[] liveSize = new int[2];
   private long liveTick = -1L;

   private TextHud(Supplier<HudPos> pos, Function<Boolean, List<String>> lines, BooleanSupplier boxed, IntSupplier opacity) {
      this.lines = lines;
      this.boxed = boxed;
      this.opacity = opacity;
   }

   public static TextHud register(String name, String id, Supplier<HudPos> pos, HudPos defaults, BooleanSupplier enabled, Runnable save,
      BooleanSupplier boxed, IntSupplier opacity, Function<Boolean, List<String>> lines) {
      TextHud t = new TextHud(pos, lines, boxed, opacity);
      HudLayout.register(new PosElement(name, pos, defaults, () -> t.size(true)[0], () -> t.size(true)[1], g -> t.draw(g, true), save, enabled));
      SafeEvents.attachElementAfter(VanillaHudElements.OVERLAY_MESSAGE, VibeAddons.id(id), (g, delta) -> {
         Minecraft mc = Minecraft.getInstance();
         if (!enabled.getAsBoolean() || mc.player == null || mc.gui.screen() instanceof HudEditorScreen) {
            return;
         }
         HudPos p = pos.get();
         int w = mc.getWindow().getGuiScaledWidth();
         int h = mc.getWindow().getGuiScaledHeight();
         g.pose().pushMatrix();
         g.pose().translate(p.x(w), p.y(h));
         g.pose().scale(p.scale, p.scale);
         t.draw(g, false);
         g.pose().popMatrix();
      });
      return t;
   }

   int[] size(boolean preview) {
      return this.size(this.safe(preview));
   }

   /** Size of already-built lines, so drawing builds them once per frame instead of twice. */
   private int[] size(List<String> l) {
      Font f = Minecraft.getInstance().font;
      int w = 0;
      for (String s : l) {
         w = Math.max(w, f.width(s));
      }
      int h = Math.max(1, l.size()) * 10 - 2;
      boolean b = this.boxed.getAsBoolean();
      return new int[]{Math.max(20, w + (b ? HudStyle.padX() * 2 : 0)), h + (b ? HudStyle.padY() * 2 : 0)};
   }

   private List<String> safe(boolean preview) {
      try {
         List<String> l = this.lines.apply(preview);
         return l == null ? List.of() : l;
      } catch (Throwable t) {
         return List.of();
      }
   }

   void draw(GuiGraphicsExtractor g, boolean preview) {
      if (!preview && this.liveTick != Ticks.now()) {
         this.liveTick = Ticks.now();
         this.live = this.safe(false);
         this.liveSize = this.size(this.live);
      }
      List<String> l = preview ? this.safe(true) : this.live;
      if (l.isEmpty()) {
         return;
      }
      Font f = Minecraft.getInstance().font;
      boolean b = this.boxed.getAsBoolean();
      int[] sz = preview ? this.size(l) : this.liveSize;
      int px = 0;
      int py = 0;
      if (b) {
         HudStyle.box(g, sz[0], sz[1], this.opacity.getAsInt(), true);
         px = HudStyle.padX();
         py = HudStyle.padY();
      }
      int y = py;
      for (String s : l) {
         g.text(f, s, px, y, 0xFFFFFFFF, HudStyle.shadow(true));
         y += 10;
      }
   }
}
