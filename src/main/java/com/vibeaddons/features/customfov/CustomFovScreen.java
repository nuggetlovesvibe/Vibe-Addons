package com.vibeaddons.features.customfov;

import com.vibeaddons.core.JsonConfig;
import com.vibeaddons.core.ui.VibeScreen;
import net.minecraft.client.gui.screens.Screen;

public class CustomFovScreen extends VibeScreen {
   public CustomFovScreen(Screen parent) {
      super("Custom FOV", parent);
   }

   @Override
   protected void buildRows() {
      CustomFovConfig c = CustomFovConfig.get();
      this.rows.add(new Toggle("Enabled", CustomFov.INSTANCE::isEnabled, CustomFov.INSTANCE::setEnabled));
      this.rows.add(new Slider("FOV", CustomFov.MIN, CustomFov.MAX, 1.0, () -> c.fov, v -> c.fov = (float)v, v -> String.format("%.0f", v)));
      this.rows.add(new Toggle("Dynamic FOV effects", () -> c.dynamic, v -> c.dynamic = v));
   }

   @Override
   protected boolean canReset() {
      return true;
   }

   @Override
   protected boolean reset() {
      JsonConfig.assign(CustomFovConfig.get(), new CustomFovConfig());
      this.rebuild();
      return true;
   }

   @Override
   protected void save() {
      CustomFovConfig.get().save();
   }
}
