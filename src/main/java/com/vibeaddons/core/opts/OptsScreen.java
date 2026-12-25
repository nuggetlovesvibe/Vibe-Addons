package com.vibeaddons.core.opts;

import com.vibeaddons.core.Feature;
import com.vibeaddons.core.ui.VibeScreen;
import java.util.function.Consumer;
import java.util.function.DoubleFunction;
import net.minecraft.client.gui.screens.Screen;

/** Generic settings screen for modules whose options live in {@link Opts}. */
public class OptsScreen extends VibeScreen {
   private final Feature feature;
   private final Consumer<OptsScreen> builder;

   public OptsScreen(Screen parent, Feature feature, Consumer<OptsScreen> builder) {
      super(feature.name, parent);
      this.feature = feature;
      this.builder = builder;
   }

   @Override
   protected void buildRows() {
      this.rows.add(new Toggle("Enabled", this.feature::isEnabled, this.feature::setEnabled));
      this.builder.accept(this);
   }

   public OptsScreen header(String label) {
      this.rows.add(new Header(label));
      return this;
   }

   public OptsScreen toggle(String key, String label, boolean def) {
      String id = this.feature.id;
      this.rows.add(new Toggle(label, () -> Opts.b(id, key, def), v -> Opts.get().bools.put(id + "." + key, v)));
      return this;
   }

   public OptsScreen slider(String key, String label, double min, double max, double step, double def, DoubleFunction<String> fmt) {
      String id = this.feature.id;
      this.rows.add(new Slider(label, min, max, step, () -> Opts.n(id, key, def), v -> Opts.get().nums.put(id + "." + key, v), fmt));
      return this;
   }

   public OptsScreen dropdown(String key, String label, String[] options, int def) {
      String id = this.feature.id;
      this.rows.add(new Dropdown(label, options, () -> Opts.i(id, key, def), v -> Opts.get().nums.put(id + "." + key, (double)v)));
      return this;
   }

   public OptsScreen color(String key, String label, int def) {
      String id = this.feature.id;
      this.rows.add(new ColorPicker(label, () -> Opts.stored(id, key, def), v -> Opts.get().colors.put(id + "." + key, v)));
      return this;
   }

   @Override
   protected boolean canReset() {
      return true;
   }

   @Override
   protected boolean reset() {
      Opts.reset(this.feature.id);
      return true;
   }

   @Override
   protected void save() {
      Opts.save();
   }
}
