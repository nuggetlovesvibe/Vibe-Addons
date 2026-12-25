package com.vibeaddons.features.zoom;

import com.vibeaddons.core.JsonConfig;
import com.vibeaddons.core.ui.VibeScreen;
import net.minecraft.client.gui.screens.Screen;

public class ZoomScreen extends VibeScreen {
   public ZoomScreen(Screen parent) {
      super("Zoom", parent);
   }

   @Override
   protected void buildRows() {
      ZoomConfig c = ZoomConfig.get();
      this.rows.add(new Toggle("Enabled", Zoom.INSTANCE::isEnabled, Zoom.INSTANCE::setEnabled));
      this.rows.add(new Keybind("Zoom key", Zoom.key));
      this.rows.add(new Dropdown("Key mode", Zoom.MODES, () -> c.mode, v -> c.mode = v));
      this.rows.add(new Slider("Zoom amount", 1.5, 10.0, 0.5, () -> c.zoom, v -> c.zoom = (float)v, v -> String.format("%.1fx", v)));
      this.rows.add(new Toggle("Scroll to zoom", () -> c.scrollZoom, v -> c.scrollZoom = v));
      this.rows.add(new Toggle("Smooth zoom in", () -> c.smooth, v -> c.smooth = v));
      this.rows.add(new Toggle("Lower mouse sensitivity", () -> c.lowerSensitivity, v -> c.lowerSensitivity = v));
      this.rows.add(new Toggle("Hide hand while zoomed", () -> c.hideHand, v -> c.hideHand = v));
   }

   @Override
   protected boolean canReset() {
      return true;
   }

   @Override
   protected boolean reset() {
      JsonConfig.assign(ZoomConfig.get(), new ZoomConfig());
      this.rebuild();
      return true;
   }

   @Override
   protected void save() {
      ZoomConfig.get().save();
   }
}
