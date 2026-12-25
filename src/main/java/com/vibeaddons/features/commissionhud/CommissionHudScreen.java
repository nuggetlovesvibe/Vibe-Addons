package com.vibeaddons.features.commissionhud;

import com.vibeaddons.core.JsonConfig;
import com.vibeaddons.core.hud.HudEditorScreen;
import com.vibeaddons.core.ui.VibeScreen;
import net.minecraft.client.gui.screens.Screen;

public class CommissionHudScreen extends VibeScreen {
   public CommissionHudScreen(Screen parent) {
      super("Commissions HUD", parent);
   }

   @Override
   protected void buildRows() {
      CommissionHudConfig c = CommissionHudConfig.get();
      this.rows.add(new Toggle("Enabled", CommissionHud.INSTANCE::isEnabled, CommissionHud.INSTANCE::setEnabled));
      this.rows.add(new Link("Move / resize", () -> "Edit GUI", () -> new HudEditorScreen(this)));
      this.rows.add(new Header("Display"));
      this.rows.add(new Dropdown("Style", CommissionHud.STYLES, () -> c.style, v -> {
         c.style = v;
         this.rebuild();
      }));
      this.rows.add(new Toggle("Transparent", () -> c.transparent, v -> c.transparent = v));
      this.rows.add(new Toggle("Background", () -> c.background, v -> c.background = v));
      this.rows.add(new Slider("Background opacity", 0.0, 100.0, 5.0, () -> c.opacity, v -> c.opacity = (int)Math.round(v), v -> Math.round(v) + "%"));
      this.rows.add(new Toggle("Outline", () -> c.outline, v -> c.outline = v));
      this.rows.add(new Toggle("Text shadow", () -> c.textShadow, v -> c.textShadow = v));
      if (c.style == CommissionHud.STYLE_PANEL) {
         this.rows.add(new Dropdown("Layout", CommissionHud.LAYOUTS, () -> c.layout, v -> c.layout = v));
      } else {
         this.rows.add(new Toggle("Show header", () -> c.showHeader, v -> c.showHeader = v));
         this.rows.add(new Toggle("Progress colours", () -> c.progressColors, v -> c.progressColors = v));
         this.rows.add(new ColorPicker("Header colour", () -> c.headerColor, v -> c.headerColor = v));
         this.rows.add(new ColorPicker("Name colour", () -> c.nameColor, v -> c.nameColor = v));
         this.rows.add(new ColorPicker("Percent colour", () -> c.percentColor, v -> c.percentColor = v));
         this.rows.add(new ColorPicker("Done colour", () -> c.doneColor, v -> c.doneColor = v));
      }
      this.rows.add(new Header("When to show"));
      this.rows.add(new Toggle("Show over Commissions menu", () -> c.showOverMenus, v -> c.showOverMenus = v));
      this.rows.add(new Toggle("Only in Glacite areas", () -> c.glaciteOnly, v -> c.glaciteOnly = v));
   }

   @Override
   protected boolean canReset() {
      return true;
   }

   @Override
   protected boolean reset() {
      JsonConfig.assign(CommissionHudConfig.get(), new CommissionHudConfig());
      this.rebuild();
      return true;
   }

   @Override
   protected void save() {
      CommissionHudConfig.get().save();
   }
}
