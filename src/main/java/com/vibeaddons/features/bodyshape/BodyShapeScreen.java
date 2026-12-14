package com.vibeaddons.features.bodyshape;

import com.vibeaddons.core.CosmeticFlags;
import com.vibeaddons.core.ui.VibeScreen;
import net.minecraft.client.gui.screens.Screen;

public class BodyShapeScreen extends VibeScreen {
   public BodyShapeScreen(Screen parent) {
      super("Body Shape", parent);
   }

   private static String pct(double v) {
      return Math.round(v * 100.0 / BodyShape.MAX) + "%";
   }

   @Override
   protected void buildRows() {
      BodyShapeConfig c = BodyShapeConfig.get();
      this.rows.add(new Toggle("Enabled", BodyShape.INSTANCE::isEnabled, BodyShape.INSTANCE::setEnabled));
      this.rows.add(new Header("Size"));
      this.rows.add(new Slider("Chest", 0, BodyShape.MAX, 1.0, () -> c.chest, v -> c.chest = (int)Math.round(v), BodyShapeScreen::pct));
      this.rows.add(new Slider("Hips", 0, BodyShape.MAX, 1.0, () -> c.hips, v -> c.hips = (int)Math.round(v), BodyShapeScreen::pct));
      this.rows.add(new Header("Sharing"));
      this.rows.add(new Toggle("Show other players' shape", () -> c.showOthers, v -> c.showOthers = v));
   }

   @Override
   protected boolean canReset() {
      return true;
   }

   @Override
   protected boolean reset() {
      BodyShapeConfig c = BodyShapeConfig.get();
      BodyShapeConfig d = new BodyShapeConfig();
      c.chest = d.chest;
      c.hips = d.hips;
      c.showOthers = d.showOthers;
      return true;
   }

   @Override
   protected boolean autoSave() {
      return false;
   }

   @Override
   protected void save() {
      BodyShapeConfig.get().save();
      CosmeticFlags.share();
   }
}
