package com.vibeaddons.features.fancytab;

import com.vibeaddons.core.JsonConfig;
import com.vibeaddons.core.ui.VibeScreen;
import net.minecraft.client.gui.screens.Screen;

public class FancyTabScreen extends VibeScreen {
   public FancyTabScreen(Screen parent) {
      super("Fancy Tab List", parent);
   }

   @Override
   protected void buildRows() {
      FancyTabConfig c = FancyTabConfig.get();
      this.rows.add(new Toggle("Enabled", FancyTabList.INSTANCE::isEnabled, FancyTabList.INSTANCE::setEnabled));
      this.rows.add(new Toggle("Horizontal layout", () -> c.horizontal, v -> c.horizontal = v));
   }

   @Override
   protected boolean canReset() {
      return true;
   }

   @Override
   protected boolean reset() {
      JsonConfig.assign(FancyTabConfig.get(), new FancyTabConfig());
      return true;
   }

   @Override
   protected void save() {
      FancyTabConfig.get().save();
   }
}
