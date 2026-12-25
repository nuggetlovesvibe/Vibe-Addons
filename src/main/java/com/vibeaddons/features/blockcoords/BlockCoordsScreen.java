package com.vibeaddons.features.blockcoords;

import com.vibeaddons.core.JsonConfig;
import com.vibeaddons.core.hud.HudEditorScreen;
import com.vibeaddons.core.ui.VibeScreen;
import net.minecraft.client.gui.screens.Screen;

public class BlockCoordsScreen extends VibeScreen {
   public BlockCoordsScreen(Screen parent) {
      super("Block Coords", parent);
   }

   @Override
   protected void buildRows() {
      BlockCoordsConfig c = BlockCoordsConfig.get();
      this.rows.add(new Toggle("Enabled", BlockCoords.INSTANCE::isEnabled, BlockCoords.INSTANCE::setEnabled));
      this.rows.add(new Link("Move / resize", () -> "Edit GUI", () -> new HudEditorScreen(this)));
      this.rows.add(new Header("Display"));
      this.rows.add(new Toggle("Show block name", () -> c.showName, v -> c.showName = v));
      this.rows.add(new Slider("Range", 3.0, 100.0, 1.0, () -> c.range, v -> c.range = Math.round(v), v -> Math.round(v) + " blocks"));
      this.rows.add(new Toggle("Hide when not looking at a block", () -> c.hideWhenNone, v -> c.hideWhenNone = v));
      this.rows.add(new Toggle("Only in SkyBlock", () -> c.onlyInSkyblock, v -> c.onlyInSkyblock = v));
      this.rows.add(new Toggle("Transparent", () -> c.transparent, v -> c.transparent = v));
      this.rows.add(new Toggle("Outline", () -> c.outline, v -> c.outline = v));
      this.rows.add(new Slider("Background", 0.0, 100.0, 5.0, () -> c.background, v -> c.background = (int)Math.round(v), v -> Math.round(v) + "%"));
   }

   @Override
   protected boolean canReset() {
      return true;
   }

   @Override
   protected boolean reset() {
      JsonConfig.assign(BlockCoordsConfig.get(), new BlockCoordsConfig());
      this.rebuild();
      return true;
   }

   @Override
   protected void save() {
      BlockCoordsConfig.get().save();
   }
}
