package com.vibeaddons.features.autosell;

import com.vibeaddons.core.ui.VibeScreen;
import java.util.ArrayList;
import net.minecraft.client.gui.screens.Screen;

public class AutoSellScreen extends VibeScreen {
   private String pending = "";

   public AutoSellScreen(Screen parent) {
      super("Auto Sell", parent);
   }

   @Override
   protected void buildRows() {
      AutoSellConfig c = AutoSellConfig.get();
      this.rows.add(new Toggle("Enabled", AutoSell.INSTANCE::isEnabled, AutoSell.INSTANCE::setEnabled));
      this.rows.add(new Header("Timing"));
      this.rows.add(new Slider("Start delay", 0, 20, 1, () -> c.startDelay, v -> c.startDelay = (int) Math.round(v), v -> (int) Math.round(v) + "t"));
      this.rows.add(new Slider("Click delay", 1, 20, 1, () -> c.clickDelay, v -> c.clickDelay = (int) Math.round(v), v -> (int) Math.round(v) + "t"));
      this.rows.add(new Header("Keybind"));
      this.rows.add(new Keybind("Add/remove hovered item", AutoSell.toggleKey));
      this.rows.add(new Toggle("Added/removed notification", () -> c.notify, v -> c.notify = v));
      this.rows.add(new Header("Sell list (" + c.items.size() + ")"));
      this.rows.add(new TextInput("New item", "Type a name...", 48, () -> this.pending, v -> this.pending = v));
      this.rows.add(new Link("Add item", () -> "", () -> {
         if (AutoSell.set(this.pending, true) == 1) {
            this.pending = "";
            this.rebuild();
         }
         return null;
      }));
      for (String item : new ArrayList<>(c.items)) {
         this.rows.add(new Link(item, () -> "§cRemove", () -> {
            AutoSell.set(item, false);
            this.rebuild();
            return null;
         }));
      }
      this.rows.add(new Header("List"));
      this.rows.add(new Link("Reset list to defaults", () -> "", () -> {
         c.items = new ArrayList<>(AutoSellConfig.DEFAULT_ITEMS);
         c.save();
         this.rebuild();
         return null;
      }));
      this.rows.add(new Link("Clear list", () -> "", () -> {
         c.items.clear();
         c.save();
         this.rebuild();
         return null;
      }));
   }

   @Override
   protected void save() {
      AutoSellConfig.get().save();
   }
}
