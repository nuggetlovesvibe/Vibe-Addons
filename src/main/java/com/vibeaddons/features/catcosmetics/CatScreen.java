package com.vibeaddons.features.catcosmetics;

import com.vibeaddons.core.CosmeticFlags;
import com.vibeaddons.core.ui.VibeScreen;
import net.minecraft.client.gui.screens.Screen;

/** Settings for Cat Ears (ears = true) or Cat Tail. */
public class CatScreen extends VibeScreen {
   private final boolean ears;

   public CatScreen(Screen parent, boolean ears) {
      super(ears ? "Cat Ears" : "Cat Tail", parent);
      this.ears = ears;
   }

   private static String pct(double v) {
      return Math.round(v * 100.0) + "%";
   }

   @Override
   protected void buildRows() {
      CatConfig c = CatConfig.get();
      if (this.ears) {
         this.rows.add(new Toggle("Enabled", CatEars.INSTANCE::isEnabled, CatEars.INSTANCE::setEnabled));
         this.rows.add(new Header("Look"));
         this.rows.add(new ColorPicker("Colour", () -> c.earColor, v -> c.earColor = v));
         this.rows.add(new ColorPicker("Inner colour", () -> c.earInnerColor, v -> c.earInnerColor = v));
         this.rows.add(new Slider("Size", 0.5, 1.5, 0.05, () -> c.earSize, v -> c.earSize = (float)v, CatScreen::pct));
         this.rows.add(new Header("Movement"));
         this.rows.add(new Toggle("Physics", () -> c.earPhysics, v -> c.earPhysics = v));
         this.rows.add(new Slider("Bounciness", 0.0, 1.0, 0.05, () -> c.earBounce, v -> c.earBounce = (float)v, CatScreen::pct));
         this.rows.add(new Toggle("Random twitches", () -> c.earTwitch, v -> c.earTwitch = v));
         this.rows.add(new Header("Sharing"));
         this.rows.add(new Toggle("Show other players' ears", () -> c.earShowOthers, v -> c.earShowOthers = v));
      } else {
         this.rows.add(new Toggle("Enabled", CatTail.INSTANCE::isEnabled, CatTail.INSTANCE::setEnabled));
         this.rows.add(new Header("Look"));
         this.rows.add(new ColorPicker("Colour", () -> c.tailColor, v -> c.tailColor = v));
         this.rows.add(new Toggle("Coloured tip", () -> c.tailTip, v -> c.tailTip = v));
         this.rows.add(new ColorPicker("Tip colour", () -> c.tailTipColor, v -> c.tailTipColor = v));
         this.rows.add(new Slider("Length", 0.5, 1.5, 0.05, () -> c.tailLength, v -> c.tailLength = (float)v, CatScreen::pct));
         this.rows.add(new Slider("Thickness", 0.5, 1.5, 0.05, () -> c.tailThickness, v -> c.tailThickness = (float)v, CatScreen::pct));
         this.rows.add(new Header("Movement"));
         this.rows.add(new Toggle("Physics", () -> c.tailPhysics, v -> c.tailPhysics = v));
         this.rows.add(new Slider("Flow", 0.0, 1.0, 0.05, () -> c.tailFlow, v -> c.tailFlow = (float)v, CatScreen::pct));
         this.rows.add(new Header("Sharing"));
         this.rows.add(new Toggle("Show other players' tails", () -> c.tailShowOthers, v -> c.tailShowOthers = v));
      }
   }

   @Override
   protected boolean canReset() {
      return true;
   }

   @Override
   protected boolean reset() {
      CatConfig c = CatConfig.get();
      CatConfig d = new CatConfig();
      if (this.ears) {
         c.earColor = d.earColor;
         c.earInnerColor = d.earInnerColor;
         c.earSize = d.earSize;
         c.earBounce = d.earBounce;
         c.earPhysics = d.earPhysics;
         c.earTwitch = d.earTwitch;
         c.earShowOthers = d.earShowOthers;
      } else {
         c.tailColor = d.tailColor;
         c.tailTip = d.tailTip;
         c.tailTipColor = d.tailTipColor;
         c.tailLength = d.tailLength;
         c.tailThickness = d.tailThickness;
         c.tailFlow = d.tailFlow;
         c.tailPhysics = d.tailPhysics;
         c.tailShowOthers = d.tailShowOthers;
      }
      return true;
   }

   @Override
   protected void save() {
      CatConfig.get().save();
      CosmeticFlags.share();
   }
}
