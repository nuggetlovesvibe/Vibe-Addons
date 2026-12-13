package com.vibeaddons.core.hud;

import java.util.function.BooleanSupplier;
import java.util.function.Consumer;
import java.util.function.IntSupplier;
import java.util.function.Supplier;
import net.minecraft.client.gui.GuiGraphicsExtractor;

/** A {@link Movable} backed by a {@link HudPos}. */
public final class PosElement implements Movable {
   private final String name;
   private final Supplier<HudPos> pos;
   private final HudPos defaults;
   private final IntSupplier width;
   private final IntSupplier height;
   private final Consumer<GuiGraphicsExtractor> preview;
   private final Runnable save;
   private final BooleanSupplier visible;

   public PosElement(String name, Supplier<HudPos> pos, HudPos defaults, IntSupplier width, IntSupplier height,
                     Consumer<GuiGraphicsExtractor> preview, Runnable save, BooleanSupplier visible) {
      this.name = name;
      this.pos = pos;
      this.defaults = defaults;
      this.width = width;
      this.height = height;
      this.preview = preview;
      this.save = save;
      this.visible = visible;
   }

   @Override
   public String name() {
      return this.name;
   }

   @Override
   public int x(int w, int h) {
      return this.pos.get().x(w);
   }

   @Override
   public int y(int w, int h) {
      return this.pos.get().y(h);
   }

   @Override
   public float scale() {
      return this.pos.get().scale;
   }

   @Override
   public int baseWidth() {
      return Math.max(8, this.width.getAsInt());
   }

   @Override
   public int baseHeight() {
      return Math.max(8, this.height.getAsInt());
   }

   @Override
   public void set(int x, int y, float scale, int w, int h) {
      this.pos.get().set(x, y, scale, w, h, this.baseWidth() * scale, this.baseHeight() * scale);
   }

   @Override
   public void drawPreview(GuiGraphicsExtractor g) {
      this.preview.accept(g);
   }

   @Override
   public void reset() {
      this.pos.get().copy(this.defaults);
   }

   @Override
   public void save() {
      this.save.run();
   }

   @Override
   public boolean visible() {
      return this.visible.getAsBoolean();
   }
}
