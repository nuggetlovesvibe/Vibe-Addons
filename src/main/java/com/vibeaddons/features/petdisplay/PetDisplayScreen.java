package com.vibeaddons.features.petdisplay;

import com.vibeaddons.core.JsonConfig;
import com.vibeaddons.core.hud.HudEditorScreen;
import com.vibeaddons.core.ui.VibeScreen;
import net.minecraft.client.gui.screens.Screen;

public class PetDisplayScreen extends VibeScreen {
   public PetDisplayScreen(Screen parent) {
      super("Pet Display", parent);
   }

   @Override
   protected void buildRows() {
      PetDisplayConfig c = PetDisplayConfig.get();
      this.rows.add(new Toggle("Enabled", PetDisplay.INSTANCE::isEnabled, PetDisplay.INSTANCE::setEnabled));
      this.rows.add(new Link("Move / resize", () -> "Edit GUI", () -> new HudEditorScreen(this)));
      this.rows.add(new Header("Display"));
      this.rows.add(new Toggle("Show level", () -> c.showLevel, v -> c.showLevel = v));
      this.rows.add(new Toggle("Transparent", () -> c.transparent, v -> c.transparent = v));
      this.rows.add(new Toggle("Outline", () -> c.outline, v -> c.outline = v));
      this.rows.add(new Slider("Background", 0.0, 100.0, 5.0, () -> c.background, v -> c.background = (int)Math.round(v), v -> Math.round(v) + "%"));
      this.rows.add(new Toggle("Hide when no pet", () -> c.hideWhenNone, v -> c.hideWhenNone = v));
      this.rows.add(new Toggle("Only in SkyBlock", () -> c.onlyInSkyblock, v -> c.onlyInSkyblock = v));
   }

   @Override
   protected boolean canReset() {
      return true;
   }

   @Override
   protected boolean reset() {
      PetDisplayConfig c = PetDisplayConfig.get();
      String name = c.petName;
      int level = c.petLevel;
      JsonConfig.assign(c, new PetDisplayConfig());
      c.petName = name;
      c.petLevel = level;
      this.rebuild();
      return true;
   }

   @Override
   protected void save() {
      PetDisplayConfig.get().save();
   }
}
