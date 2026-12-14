// Port of Skyblocker's Custom Items (https://github.com/SkyblockerMod/Skyblocker), LGPL-3.0: see LICENSE-LGPL-3.0.txt.
package com.vibeaddons.features.customitems;

import com.vibeaddons.core.ui.VibeScreen;
import net.minecraft.client.gui.screens.Screen;

public class CustomItemsScreen extends VibeScreen {
   public CustomItemsScreen(Screen parent) {
      super("Custom Items", parent);
   }

   @Override
   protected void buildRows() {
      CustomItemsConfig c = CustomItemsConfig.get();
      this.rows.add(new Toggle("Enabled", CustomItems.INSTANCE::isEnabled, CustomItems.INSTANCE::setEnabled));
      this.rows.add(new Link("Customize held item", () -> "/customitem", () -> CustomItems.editorFor(this)));
      this.rows.add(new Header("Show"));
      this.rows.add(new Toggle("Custom names", () -> c.names, v -> c.names = v));
      this.rows.add(new Toggle("Dye colours", () -> c.dyes, v -> c.dyes = v));
      this.rows.add(new Toggle("Armor trims", () -> c.trims, v -> c.trims = v));
      this.rows.add(new Toggle("Enchant glint", () -> c.glint, v -> c.glint = v));
      this.rows.add(new Toggle("Head textures", () -> c.heads, v -> c.heads = v));
      this.rows.add(new Toggle("Item and armor models", () -> c.models, v -> c.models = v));
      this.rows.add(new Header("Saved"));
      this.rows.add(new Link("Clear every custom item", () -> c.count() + " items", () -> {
         c.clearAll();
         c.save();
         return null;
      }));
   }

   @Override
   protected void save() {
      CustomItemsConfig.get().save();
   }
}
