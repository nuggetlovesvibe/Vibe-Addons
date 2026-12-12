package com.vibeaddons.features.compactdamage;

import com.vibeaddons.core.Category;
import com.vibeaddons.core.Feature;
import com.vibeaddons.core.JsonConfig;
import com.vibeaddons.core.ui.VibeScreen;
import com.vibeaddons.features.dps.DpsMeter;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Optional;
import java.util.Set;
import net.fabricmc.fabric.api.client.event.lifecycle.v1.ClientTickEvents;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.network.chat.Component;
import net.minecraft.network.chat.MutableComponent;
import net.minecraft.network.chat.Style;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.decoration.ArmorStand;

/**
 * Compact Damage: rewrites the floating damage numbers in short form (3,865,659 → 3.9m), keeping their colours and
 * symbols. The original value is kept so the DPS Meter still counts the exact damage.
 */
public final class CompactDamage extends Feature {
   public static final CompactDamage INSTANCE = new CompactDamage();
   private static final String[] SUFFIX = {"", "k", "m", "b", "t"};

   /** Exact damage of stands this module rewrote, by entity id. */
   private final Map<Integer, Double> originals = new HashMap<>();
   private final Set<Integer> done = new HashSet<>();

   private CompactDamage() {
      super("compactdamage", "Compact Damage", "Shortens floating damage numbers, like 3865659 to 3.9m", Category.COMBAT, false);
   }

   @Override
   public String icon() {
      return "✧";
   }

   @Override
   public int iconColor() {
      return 0xFFFFAA00;
   }

   @Override
   public Screen createSettingsScreen(Screen parent) {
      return new SettingsScreen(parent);
   }

   @Override
   public void init() {
      Config.get();
      ClientTickEvents.START_CLIENT_TICK.register(mc -> {
         if (!this.isEnabled() || mc.player == null || mc.level == null) {
            return;
         }
         for (Entity e : mc.level.entitiesForRendering()) {
            if (e instanceof ArmorStand stand && stand.tickCount <= 20 && stand.hasCustomName() && !this.done.contains(stand.getId())) {
               this.done.add(stand.getId());
               this.rewrite(stand);
            }
         }
         if (this.done.size() > 4096) {
            this.done.clear();
            this.originals.clear();
         }
      });
   }

   /** Exact damage of a stand this module shortened, or null. */
   public static Double original(int entityId) {
      return INSTANCE.originals.get(entityId);
   }

   private void rewrite(ArmorStand stand) {
      Component name = stand.getCustomName();
      if (name == null) {
         return;
      }
      double value = DpsMeter.parse(name.getString());
      if (value < 1000.0) {
         return;
      }
      // Flatten to visible chars, each with its style and any legacy § codes in front of it.
      List<Integer> cps = new ArrayList<>();
      List<Style> styles = new ArrayList<>();
      List<String> prefixes = new ArrayList<>();
      StringBuilder pending = new StringBuilder();
      name.visit((style, text) -> {
         int[] arr = text.codePoints().toArray();
         for (int i = 0; i < arr.length; i++) {
            if (arr[i] == '§' && i + 1 < arr.length) {
               pending.append('§').appendCodePoint(arr[++i]);
               continue;
            }
            cps.add(arr[i]);
            styles.add(style);
            prefixes.add(pending.toString());
            pending.setLength(0);
         }
         return Optional.empty();
      }, Style.EMPTY);
      int start = -1;
      int end = -1;
      for (int i = 0; i < cps.size(); i++) {
         int cp = cps.get(i);
         boolean num = Character.isDigit(cp) || (start >= 0 && (cp == ',' || cp == '.'));
         if (num) {
            if (start < 0) start = i;
            end = i + 1;
         } else if (start >= 0) {
            break;
         }
      }
      if (start < 0 || (end < cps.size() && Character.isLetter(cps.get(end)))) {
         return; // no number, or already shortened by Hypixel
      }
      String compact = format(value, Config.get().decimals, Config.get().trimZeros);
      int len = end - start;
      MutableComponent out = Component.empty();
      for (int i = 0; i < start; i++) {
         out.append(Component.literal(prefixes.get(i) + new String(Character.toChars(cps.get(i)))).setStyle(styles.get(i)));
      }
      for (int j = 0; j < compact.length(); j++) {
         int src = start + Math.min(len - 1, (int)((long)j * len / compact.length()));
         out.append(Component.literal(prefixes.get(src) + compact.charAt(j)).setStyle(styles.get(src)));
      }
      for (int i = end; i < cps.size(); i++) {
         out.append(Component.literal(prefixes.get(i) + new String(Character.toChars(cps.get(i)))).setStyle(styles.get(i)));
      }
      this.originals.put(stand.getId(), value);
      stand.setCustomName(out);
   }

   /** 3865659 → "3.9m" (1 decimal), with k/m/b/t. */
   public static String format(double v, int decimals, boolean trim) {
      int unit = 0;
      double n = v;
      while (unit < SUFFIX.length - 1 && Math.abs(n) >= 1000.0) {
         n /= 1000.0;
         unit++;
      }
      String s = String.format(Locale.ROOT, "%." + decimals + "f", n);
      if (unit < SUFFIX.length - 1 && unit > 0 && Double.parseDouble(s) >= 1000.0) {
         unit++;
         s = String.format(Locale.ROOT, "%." + decimals + "f", n / 1000.0);
      }
      if (trim && s.indexOf('.') >= 0) {
         s = s.replaceAll("0+$", "").replaceAll("\\.$", "");
      }
      String suffix = SUFFIX[unit];
      return s + (Config.get().uppercase ? suffix.toUpperCase(Locale.ROOT) : suffix);
   }

   public static final class Config {
      private static Config instance;
      public int decimals = 1;
      public boolean trimZeros = false;
      public boolean uppercase = false;

      public static Config get() {
         if (instance == null) {
            instance = JsonConfig.load("compactdamage", Config.class, Config::new);
         }
         return instance;
      }

      public void save() {
         JsonConfig.save("compactdamage", this);
      }
   }

   static final class SettingsScreen extends VibeScreen {
      SettingsScreen(Screen parent) {
         super("Compact Damage", parent);
      }

      @Override
      protected void buildRows() {
         Config c = Config.get();
         this.rows.add(new Toggle("Enabled", INSTANCE::isEnabled, INSTANCE::setEnabled));
         this.rows.add(new Slider("Decimals", 0.0, 3.0, 1.0, () -> c.decimals, v -> c.decimals = (int)Math.round(v),
            v -> Math.round(v) + "  (" + format(3_865_659, (int)Math.round(v), c.trimZeros) + ")"));
         this.rows.add(new Toggle("Trim trailing zeros", () -> c.trimZeros, v -> c.trimZeros = v));
         this.rows.add(new Toggle("Uppercase suffix (M instead of m)", () -> c.uppercase, v -> c.uppercase = v));
      }

      @Override
      protected boolean canReset() {
         return true;
      }

      @Override
      protected boolean reset() {
         JsonConfig.assign(Config.get(), new Config());
         this.rebuild();
         return true;
      }

      @Override
      protected void save() {
         Config.get().save();
      }
   }
}
