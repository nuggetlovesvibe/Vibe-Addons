package com.vibeaddons.features.playerscale;

import com.vibeaddons.core.ui.VibeScreen;
import java.util.function.Supplier;
import net.minecraft.client.gui.screens.Screen;

public class PlayerScaleScreen extends VibeScreen {
   public PlayerScaleScreen(Screen parent) {
      super("Player Scale", parent);
   }

   private static String mult(double v) {
      return String.format("%.2fx", v);
   }

   @Override
   protected void buildRows() {
      PlayerScaleConfig c = PlayerScaleConfig.get();
      this.rows.add(new Toggle("Enabled", PlayerScale.INSTANCE::isEnabled, PlayerScale.INSTANCE::setEnabled));
      this.rows.add(new Header("Size"));
      this.rows.add(new Slider("Width (X)", PlayerScale.MIN, PlayerScale.MAX, 0.05, () -> c.x, v -> c.x = (float)v, PlayerScaleScreen::mult));
      this.rows.add(new Slider("Height (Y)", PlayerScale.MIN, PlayerScale.MAX, 0.05, () -> c.y, v -> c.y = (float)v, PlayerScaleScreen::mult));
      this.rows.add(new Slider("Depth (Z)", PlayerScale.MIN, PlayerScale.MAX, 0.05, () -> c.z, v -> c.z = (float)v, PlayerScaleScreen::mult));
      this.rows.add(new Header("Spin"));
      this.rows.add(new Toggle("Spin", () -> c.spin, v -> c.spin = v));
      this.rows.add(new Slider("Spin speed", -PlayerScale.MAX_SPIN, PlayerScale.MAX_SPIN, 10.0, () -> c.spinSpeed, v -> c.spinSpeed = (float)v, v -> Math.round(v) + "°/s"));
      this.rows.add(new Header("Sharing"));
      this.rows.add(new Toggle("Show other players' scale", () -> c.showOthers, v -> c.showOthers = v));
      this.rows.add(new Status("Status", () -> PlayerScale.INSTANCE.syncStatus.isEmpty() ? "-" : PlayerScale.INSTANCE.syncStatus));
   }

   @Override
   protected boolean canReset() {
      return true;
   }

   @Override
   protected boolean reset() {
      PlayerScaleConfig c = PlayerScaleConfig.get();
      PlayerScaleConfig d = new PlayerScaleConfig();
      c.x = d.x;
      c.y = d.y;
      c.z = d.z;
      c.spin = d.spin;
      c.spinSpeed = d.spinSpeed;
      c.showOthers = d.showOthers;
      return true;
   }

   @Override
   protected boolean autoSave() {
      return false;
   }

   @Override
   protected void save() {
      PlayerScaleConfig.get().save();
      PlayerScale.INSTANCE.share();
   }

   /** Read-only row showing a live value. */
   private class Status extends Row {
      private final Supplier<String> value;

      Status(String label, Supplier<String> value) {
         super(label);
         this.value = value;
      }

      @Override
      protected String value() {
         String v = this.value.get();
         return v.length() > 34 ? v.substring(0, 33) + "…" : v;
      }
   }
}
