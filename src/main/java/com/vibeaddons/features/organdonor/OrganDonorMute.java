package com.vibeaddons.features.organdonor;

import com.vibeaddons.core.Category;
import com.vibeaddons.core.Feature;
import com.vibeaddons.core.JsonConfig;
import com.vibeaddons.core.ui.VibeScreen;
import com.vibeaddons.core.util.Skyblock;
import com.vibeaddons.core.util.SoundLog;
import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;
import java.util.Set;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.client.resources.sounds.SoundInstance;
import net.minecraft.resources.Identifier;

/**
 * Organ Donor Mute: silences the "ding" the Organ Donor Talisman / Ring / Artifact plays near unlooted Frozen Corpses in
 * Glacite Mineshafts. The exact sound isn't documented, so common ding sounds are muted by default, and the settings list
 * what you just heard so you can pick the right one.
 */
public final class OrganDonorMute extends Feature {
   public static final OrganDonorMute INSTANCE = new OrganDonorMute();
   static final List<String> DEFAULTS = List.of("minecraft:block.note_block.pling", "minecraft:block.note_block.bell", "minecraft:block.note_block.chime");
   private static Set<String> mutedCache;

   private OrganDonorMute() {
      super("organdonor", "Organ Donor Mute", "Mute the Organ Donor accessory's corpse ding in Mineshafts", Category.MINING, false);
   }

   @Override
   public String icon() {
      return "✕";
   }

   @Override
   public int iconColor() {
      return 0xFF8FD3FF;
   }

   @Override
   public Screen createSettingsScreen(Screen parent) {
      return new SettingsScreen(parent);
   }

   static Config c() {
      return Config.get();
   }

   @Override
   public void init() {
      Config.get();
   }

   private static boolean inMineshaft() {
      return Skyblock.inMineshaft();
   }

   /** True when this sound is the Organ Donor ding (one of the chosen sounds, from the world, in a Mineshaft). */
   public static boolean muted(SoundInstance sound) {
      if (!INSTANCE.isEnabled() || sound == null || sound.isRelative()) {
         return false; // relative = played by a mod / the UI, never the server's ding
      }
      Identifier id = sound.getIdentifier();
      if (id == null) {
         return false;
      }
      if (mutedCache == null) {
         mutedCache = new HashSet<>(c().sounds);
      }
      if (!mutedCache.contains(id.toString())) {
         return false;
      }
      return !c().mineshaftOnly || inMineshaft();
   }

   public static final class Config {
      private static Config instance;
      public boolean mineshaftOnly = true;
      public List<String> sounds = new ArrayList<>(DEFAULTS);

      public static Config get() {
         if (instance == null) {
            instance = JsonConfig.load("organdonor", Config.class, Config::new);
            if (instance.sounds == null) instance.sounds = new ArrayList<>(DEFAULTS);
         }
         return instance;
      }

      public void save() {
         JsonConfig.save("organdonor", this);
      }
   }

   static final class SettingsScreen extends VibeScreen {
      SettingsScreen(Screen parent) {
         super("Organ Donor Mute", parent);
      }

      private Toggle toggle(String id) {
         Config c = Config.get();
         String label = id.startsWith("minecraft:") ? id.substring(10) : id;
         return new Toggle(label, () -> c.sounds.contains(id), v -> {
            c.sounds.remove(id);
            if (v) {
               c.sounds.add(id);
            }
            mutedCache = null;
         });
      }

      @Override
      protected void buildRows() {
         Config c = Config.get();
         this.rows.add(new Toggle("Enabled", INSTANCE::isEnabled, INSTANCE::setEnabled));
         this.rows.add(new Toggle("Only in Glacite Mineshafts", () -> c.mineshaftOnly, v -> c.mineshaftOnly = v));
         this.rows.add(new Header("Muted (on = muted)"));
         Set<String> listed = new HashSet<>();
         for (String id : new ArrayList<>(c.sounds)) {
            this.rows.add(this.toggle(id));
            listed.add(id);
         }
         for (String id : DEFAULTS) {
            if (listed.add(id)) {
               this.rows.add(this.toggle(id));
            }
         }
         this.rows.add(new Header("Heard in the last 30s - turn on the ding"));
         this.rows.add(new Link("Refresh list", () -> "Refresh", () -> {
            this.rebuild();
            return null;
         }));
         int n = 0;
         for (SoundLog.Heard h : SoundLog.recent(30_000L, true)) {
            if (listed.contains(h.id()) || h.id().contains(".step") || h.id().contains(".hit")) {
               continue;
            }
            this.rows.add(this.toggle(h.id()));
            if (++n >= 15) {
               break;
            }
         }
         if (n == 0) {
            this.rows.add(new Header("Stand near a corpse, wait for the ding, then Refresh"));
         }
      }

      @Override
      protected boolean canReset() {
         return true;
      }

      @Override
      protected boolean reset() {
         JsonConfig.assign(Config.get(), new Config());
         mutedCache = null;
         this.rebuild();
         return true;
      }

      @Override
      protected void save() {
         Config.get().save();
         mutedCache = null;
      }
   }
}
