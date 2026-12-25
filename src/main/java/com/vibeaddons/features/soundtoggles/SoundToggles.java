package com.vibeaddons.features.soundtoggles;

import com.vibeaddons.core.Category;
import com.vibeaddons.core.Feature;
import com.vibeaddons.core.JsonConfig;
import com.vibeaddons.core.ui.VibeScreen;
import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;
import java.util.Locale;
import java.util.Set;
import java.util.TreeSet;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.client.resources.sounds.SoundInstance;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.resources.Identifier;

/** Sound Toggles: mute every sound at once, whole groups (blocks, mobs, music...), or single sounds from a searchable list. */
public final class SoundToggles extends Feature {
   public static final SoundToggles INSTANCE = new SoundToggles();
   private static final int MAX_ROWS = 250;
   private static Set<String> mutedCache;
   /** muted() per sound id for the current muted set, so no id/group strings are built for every sound played. */
   private static final java.util.Map<Identifier, Boolean> ID_CACHE = new java.util.concurrent.ConcurrentHashMap<>();
   private static Set<String> idCacheFor;
   private static final java.util.Map<Identifier, Level> LEVEL_CACHE = new java.util.concurrent.ConcurrentHashMap<>();

   private SoundToggles() {
      super("soundtoggles", "Sound Toggles", "Turn sounds off all at once, by group or one by one, or right-click one to change its volume and pitch", Category.MISC, false);
   }

   @Override
   public String icon() {
      return "♪";
   }

   @Override
   public int iconColor() {
      return 0xFF7FD8FF;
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

   private static Set<String> mutedSet() {
      if (mutedCache == null) {
         mutedCache = new HashSet<>(c().muted);
      }
      return mutedCache;
   }

   private static String group(Identifier id) {
      String p = id.getPath();
      int dot = p.indexOf('.');
      String g = dot < 0 ? p : p.substring(0, dot);
      return "minecraft".equals(id.getNamespace()) ? g : id.getNamespace();
   }

   /** True when this sound should not play. */
   public static boolean muted(SoundInstance sound) {
      if (!INSTANCE.isEnabled() || sound == null) {
         return false;
      }
      if (c().muteAll) {
         return true;
      }
      Identifier id = sound.getIdentifier();
      if (id == null) {
         return false;
      }
      Set<String> m = mutedSet();
      if (m.isEmpty()) {
         return false;
      }
      if (m != idCacheFor) {
         ID_CACHE.clear();
         idCacheFor = m;
      }
      Boolean hit = ID_CACHE.get(id);
      if (hit == null) {
         hit = m.contains(id.toString()) || m.contains("group:" + group(id));
         if (ID_CACHE.size() > 4096) {
            ID_CACHE.clear();
         }
         ID_CACHE.put(id, hit);
      }
      return hit;
   }

   /** Volume and pitch multipliers for this sound (its own times its group's), or null when they're unchanged. */
   private static Level level(SoundInstance sound) {
      if (!INSTANCE.isEnabled() || sound == null || c().levels.isEmpty()) {
         return null;
      }
      Identifier id = sound.getIdentifier();
      if (id == null) {
         return null;
      }
      Level l = LEVEL_CACHE.get(id);
      if (l == null) {
         Level own = c().levels.get(id.toString());
         Level grp = c().levels.get("group:" + group(id));
         l = new Level();
         l.volume = (own == null ? 1.0F : own.volume) * (grp == null ? 1.0F : grp.volume);
         l.pitch = (own == null ? 1.0F : own.pitch) * (grp == null ? 1.0F : grp.pitch);
         if (LEVEL_CACHE.size() > 4096) {
            LEVEL_CACHE.clear();
         }
         LEVEL_CACHE.put(id, l);
      }
      return l;
   }

   public static float volume(SoundInstance sound, float volume) {
      Level l = level(sound);
      return l == null ? volume : volume * l.volume;
   }

   public static float pitch(SoundInstance sound, float pitch) {
      Level l = level(sound);
      return l == null ? pitch : pitch * l.pitch;
   }

   private static void changed() {
      mutedCache = null;
      LEVEL_CACHE.clear();
   }

   /** Every sound the game knows: built-in ones plus resource-pack (server pack) sounds. */
   static List<Identifier> allSounds() {
      Set<Identifier> out = new TreeSet<>();
      out.addAll(BuiltInRegistries.SOUND_EVENT.keySet());
      try {
         out.addAll(Minecraft.getInstance().getSoundManager().getAvailableSounds());
      } catch (Throwable ignored) {
      }
      return new ArrayList<>(out);
   }

   /** Multipliers, 1 = as the game plays it. */
   public static final class Level {
      public float volume = 1.0F;
      public float pitch = 1.0F;
   }

   public static final class Config {
      private static Config instance;
      public boolean muteAll = false;
      /** Sound ids ("minecraft:block.stone.break") and groups ("group:block"). */
      public List<String> muted = new ArrayList<>();
      /** Volume and pitch by the same keys as {@link #muted}. */
      public java.util.Map<String, Level> levels = new java.util.concurrent.ConcurrentHashMap<>();

      public static Config get() {
         if (instance == null) {
            instance = JsonConfig.load("soundtoggles", Config.class, Config::new);
            if (instance.muted == null) instance.muted = new ArrayList<>();
            // Played from the sound thread too, so it must stay a concurrent map after loading.
            instance.levels = instance.levels == null ? new java.util.concurrent.ConcurrentHashMap<>() : new java.util.concurrent.ConcurrentHashMap<>(instance.levels);
         }
         return instance;
      }

      public void save() {
         JsonConfig.save("soundtoggles", this);
      }
   }

   static final class SettingsScreen extends VibeScreen {
      private String query = "";
      private TextInput search;
      /** Rows that open a volume and pitch screen on right-click. */
      private final java.util.Map<Row, String[]> levelRows = new java.util.IdentityHashMap<>();

      SettingsScreen(Screen parent) {
         super("Sound Toggles", parent);
      }

      private static String pretty(Identifier id) {
         String s = "minecraft".equals(id.getNamespace()) ? id.getPath() : id.toString();
         return s.replace('_', ' ').replace('.', ' ');
      }

      private Toggle toggle(String label, String key) {
         Config c = Config.get();
         Level l = c.levels.get(key);
         String shown = l == null ? label : label + " §7(" + describe(l) + ")";
         Toggle t = new Toggle(shown, () -> !c.muted.contains(key), v -> {
            c.muted.remove(key);
            if (!v) {
               c.muted.add(key);
            }
            mutedCache = null;
         });
         this.levelRows.put(t, new String[]{label, key});
         return t;
      }

      private static String describe(Level l) {
         String v = Math.round(l.volume * 100.0F) + "%";
         return l.pitch == 1.0F ? v : v + ", pitch " + Math.round(l.pitch * 100.0F) + "%";
      }

      @Override
      public boolean mouseClicked(net.minecraft.client.input.MouseButtonEvent e, boolean doubleClick) {
         if (com.vibeaddons.core.util.Keys.button(e) == 1 && this.openDropdown == null) {
            Row r = this.rowAt(e.x(), e.y());
            String[] sound = r == null ? null : this.levelRows.get(r);
            if (sound != null) {
               this.minecraft.gui.setScreen(new LevelScreen(this, sound[0], sound[1]));
               return true;
            }
         }
         return super.mouseClicked(e, doubleClick);
      }

      @Override
      protected void buildRows() {
         Config c = Config.get();
         List<Identifier> sounds = allSounds();
         this.levelRows.clear();
         this.rows.add(new Toggle("Enabled", INSTANCE::isEnabled, INSTANCE::setEnabled));
         this.rows.add(new Toggle("Mute ALL sounds", () -> c.muteAll, v -> c.muteAll = v));
         this.rows.add(new Link("Unmute everything", () -> c.muted.size() + " muted", () -> {
            c.muted.clear();
            mutedCache = null;
            this.rebuild();
            return null;
         }));
         this.rows.add(new Link("Reset every volume and pitch", () -> c.levels.size() + " changed", () -> {
            c.levels.clear();
            changed();
            this.rebuild();
            return null;
         }));
         this.rows.add(new Header("Groups (right-click: volume and pitch)"));
         Set<String> groups = new TreeSet<>();
         for (Identifier id : sounds) {
            groups.add(group(id));
         }
         for (String g : groups) {
            this.rows.add(this.toggle(g.replace('_', ' '), "group:" + g));
         }
         this.search = new TextInput("Search", "e.g. stone break, villager, rain", 40, () -> this.query, v -> {
            this.query = v;
            this.rebuild();
            this.typing = this.search;
         });
         this.rows.add(new Header("Single sounds (right-click: volume and pitch)"));
         this.rows.add(this.search);
         String[] words = this.query.toLowerCase(Locale.ROOT).trim().split("\\s+");
         int shown = 0;
         int matched = 0;
         for (Identifier id : sounds) {
            String name = pretty(id);
            String full = id.toString();
            boolean ok = true;
            for (String w : words) {
               if (!w.isEmpty() && !name.contains(w) && !full.contains(w)) {
                  ok = false;
                  break;
               }
            }
            if (!ok) {
               continue;
            }
            matched++;
            if (shown < MAX_ROWS) {
               this.rows.add(this.toggle(name, full));
               shown++;
            }
         }
         if (matched > shown) {
            this.rows.add(new Header((matched - shown) + " more - type in Search to narrow it down"));
         }
      }

      @Override
      protected boolean canReset() {
         return true;
      }

      @Override
      protected boolean reset() {
         JsonConfig.assign(Config.get(), new Config());
         changed();
         this.rebuild();
         return true;
      }

      @Override
      protected void save() {
         Config.get().save();
         changed();
      }
   }

   /** Volume and pitch of one sound or group. */
   static final class LevelScreen extends VibeScreen {
      private final String key;

      LevelScreen(Screen parent, String label, String key) {
         super(label, parent);
         this.key = key;
      }

      private Level level() {
         Level l = Config.get().levels.get(this.key);
         return l == null ? new Level() : l;
      }

      private void set(float volume, float pitch) {
         if (volume == 1.0F && pitch == 1.0F) {
            Config.get().levels.remove(this.key);
         } else {
            Level l = new Level();
            l.volume = volume;
            l.pitch = pitch;
            Config.get().levels.put(this.key, l);
         }
         changed();
      }

      @Override
      protected void buildRows() {
         this.rows.add(new Slider("Volume", 0.0, 2.0, 0.05, () -> this.level().volume, v -> this.set((float)v, this.level().pitch), v -> Math.round(v * 100.0) + "%"));
         this.rows.add(new Slider("Pitch", 0.5, 2.0, 0.05, () -> this.level().pitch, v -> this.set(this.level().volume, (float)v), v -> Math.round(v * 100.0) + "%"));
         if (!this.key.startsWith("group:")) {
            this.rows.add(new Action("Play it", () -> {
               Identifier id = Identifier.tryParse(this.key);
               if (id != null) {
                  Minecraft.getInstance().getSoundManager().play(net.minecraft.client.resources.sounds.SimpleSoundInstance.forUI(
                     net.minecraft.sounds.SoundEvent.createVariableRangeEvent(id), 1.0F, 1.0F));
               }
            }));
         }
      }

      @Override
      protected boolean canReset() {
         return true;
      }

      @Override
      protected boolean reset() {
         this.set(1.0F, 1.0F);
         this.rebuild();
         return true;
      }

      @Override
      protected void save() {
         Config.get().save();
      }
   }
}
