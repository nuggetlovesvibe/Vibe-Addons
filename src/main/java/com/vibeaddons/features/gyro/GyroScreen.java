package com.vibeaddons.features.gyro;

import com.vibeaddons.core.JsonConfig;
import com.vibeaddons.core.ui.VibeScreen;
import net.minecraft.client.gui.screens.Screen;

public class GyroScreen extends VibeScreen {
   public GyroScreen(Screen parent) {
      super("Gyro Overlay", parent);
   }

   @Override
   protected void buildRows() {
      GyroConfig c = GyroConfig.get();
      this.rows.add(new Toggle("Enabled", GyroOverlay.INSTANCE::isEnabled, GyroOverlay.INSTANCE::setEnabled));
      this.rows.add(new Header("Ring"));
      this.rows.add(new ColorPicker("Color", () -> c.color, v -> c.color = v));
      this.rows.add(new Slider("Opacity", 10.0, 100.0, 1.0, () -> c.opacity, v -> c.opacity = (int)Math.round(v), v -> Math.round(v) + "%"));
      this.rows.add(new Slider("Height", 0.0, 3.0, 0.1, () -> c.height, v -> c.height = (float)v, v -> String.format("%.1f", v)));
      this.rows.add(new Slider("Line width", 0.5, 8.0, 0.5, () -> c.lineWidth, v -> c.lineWidth = (float)v, v -> String.format("%.1f", v)));
      this.rows.add(new Toggle("Show through walls", () -> c.throughWalls, v -> c.throughWalls = v));
      this.rows.add(new Header("Cooldown"));
      this.rows.add(new Toggle("Show cooldown", () -> c.showCooldown, v -> c.showCooldown = v));
      this.rows.add(new ColorPicker("Cooldown color", () -> c.cooldownColor, v -> c.cooldownColor = v));
      this.rows.add(new Toggle("Cooldown timer text", () -> c.cooldownText, v -> c.cooldownText = v));
   }

   @Override
   protected boolean canReset() {
      return true;
   }

   @Override
   protected boolean reset() {
      JsonConfig.assign(GyroConfig.get(), new GyroConfig());
      return true;
   }

   @Override
   protected void save() {
      GyroConfig.get().save();
   }
}
