package com.vibeaddons.features.renderoptimiser;

import com.vibeaddons.core.ui.VibeScreen;
import net.minecraft.client.gui.screens.Screen;

public class RenderOptimiserScreen extends VibeScreen {
   public RenderOptimiserScreen(Screen parent) {
      super("Render Optimiser", parent);
   }

   @Override
   protected void buildRows() {
      RenderOptimiserConfig c = RenderOptimiserConfig.get();
      this.rows.add(new Toggle("Enabled", RenderOptimiser.INSTANCE::isEnabled, RenderOptimiser.INSTANCE::setEnabled));
      this.rows.add(new Header("Text and menus"));
      this.rows.add(new Toggle("Disable text shadow", () -> c.disableTextShadow, v -> c.disableTextShadow = v));
      this.rows.add(new Toggle("Container text shadow", () -> c.containerTextShadow, v -> c.containerTextShadow = v));
      this.rows.add(new Slider("Container dim", 0.0, 100.0, 1.0, () -> c.containerDim, v -> c.containerDim = (int)Math.round(v), v -> Math.round(v) + "%"));
      this.rows.add(new Toggle("Hide potion effects in inventory", () -> c.hideInventoryEffects, v -> c.hideInventoryEffects = v));
      this.rows.add(new Header("World"));
      this.rows.add(new Toggle("Disable fog", () -> c.disableFog, v -> c.disableFog = v));
      this.rows.add(new Toggle("Full bright", () -> c.fullBright, v -> c.fullBright = v));
      this.rows.add(new Toggle("Hide falling blocks", () -> c.hideFallingBlocks, v -> c.hideFallingBlocks = v));
      this.rows.add(new Toggle("Hide lightning", () -> c.hideLightning, v -> c.hideLightning = v));
      this.rows.add(new Toggle("Hide particles", () -> c.hideParticles, v -> c.hideParticles = v));
      this.rows.add(new Toggle("Hide potion bubbles", () -> c.hidePotionBubbles, v -> c.hidePotionBubbles = v));
      this.rows.add(new Header("You"));
      this.rows.add(new Toggle("Hide blindness", () -> c.hideBlindness, v -> c.hideBlindness = v));
      this.rows.add(new Toggle("Hide nausea", () -> c.hideNausea, v -> c.hideNausea = v));
      this.rows.add(new Toggle("Hide fire overlay", () -> c.hideFire, v -> c.hideFire = v));
      this.rows.add(new Header("Dungeons"));
      this.rows.add(new Toggle("Hide soul weaver", () -> c.hideSoulWeaver, v -> c.hideSoulWeaver = v));
      this.rows.add(new Toggle("Hide healer fairy", () -> c.hideHealerFairy, v -> c.hideHealerFairy = v));
      this.rows.add(new Toggle("Hide healer orbs", () -> c.hideHealerOrbs, v -> c.hideHealerOrbs = v));
   }

   @Override
   protected boolean canReset() {
      return true;
   }

   @Override
   protected boolean reset() {
      RenderOptimiserConfig d = new RenderOptimiserConfig();
      RenderOptimiserConfig c = RenderOptimiserConfig.get();
      c.disableTextShadow = d.disableTextShadow;
      c.containerTextShadow = d.containerTextShadow;
      c.containerDim = d.containerDim;
      c.disableFog = d.disableFog;
      c.fullBright = d.fullBright;
      c.hideFallingBlocks = d.hideFallingBlocks;
      c.hideLightning = d.hideLightning;
      c.hideBlindness = d.hideBlindness;
      c.hideNausea = d.hideNausea;
      c.hideFire = d.hideFire;
      c.hideParticles = d.hideParticles;
      c.hidePotionBubbles = d.hidePotionBubbles;
      c.hideInventoryEffects = d.hideInventoryEffects;
      c.hideSoulWeaver = d.hideSoulWeaver;
      c.hideHealerFairy = d.hideHealerFairy;
      c.hideHealerOrbs = d.hideHealerOrbs;
      return true;
   }

   @Override
   protected void save() {
      RenderOptimiserConfig.get().save();
   }
}
