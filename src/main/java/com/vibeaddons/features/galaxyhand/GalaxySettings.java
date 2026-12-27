package com.vibeaddons.features.galaxyhand;

import com.google.gson.Gson;
import com.google.gson.GsonBuilder;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.List;
import net.fabricmc.loader.api.FabricLoader;

public final class GalaxySettings {
   public static final String[] STYLE_NAMES = new String[]{
      "Nebula",
      "Deep Space",
      "Aurora",
      "Inferno",
      "Ocean",
      "Void",
      "Sakura",
      "Rainbow",
      "Midnight",
      "Sunset",
      "Emerald",
      "Royal Gold",
      "Blood Moon",
      "Cotton Candy",
      "Toxic",
      "Frost",
      "Lavender Dusk"
   };
   /** Pattern drawn in the chosen colour. Saved and shared by index: only add at the end (up to 16). */
   public static final String[] LOOKS = new String[]{"Classic", "Deep Nebula", "Spiral Galaxies", "Cosmic Silk", "Constellations"};
   /** Saved and shared by index, like LOOKS: only add at the end (up to 31). Simple is the original thin line. */
   public static final String[] OUTLINES = new String[]{"Simple", "Neon", "Plasma", "Crystal"};
   public static final String[] VAPOR_DIRECTIONS = new String[]{
      "North", "North-East", "East", "South-East", "South", "South-West", "West", "North-West", "Random"
   };
   public static final String[] STAR_DRIFT = new String[]{
      "North", "North-East", "East", "South-East", "South", "South-West", "West", "North-West", "Random", "Still"
   };
   public static final String[] BACKGROUND_MODES = new String[]{"Follow look", "Still"};
   public int style = 1;
   public int look = 0;
   public int outlineStyle = 1;
   /**
    * How much of the world shows through the arm, body or item (0..0.8). The original skin or texture never does.
    * Bright stars and the outline stay more solid. Replaces the old seeThrough and galaxyOpacity settings.
    */
   public float transparency = 0.15F;
   public boolean outline = true;
   public float starDensity = 0.1F;
   public int vaporDirection = 2;
   public int backgroundMode = 0;
   public int starDrift = 8;
   public boolean twinkle = true;
   public float twinkleBrightness = 0.6F;
   public List<String> whitelist = new ArrayList<>();
   public List<String> whitelistNames = new ArrayList<>();
   public float brightness = 1.0F;
   public float vaporSpeed = 1.0F;
   public float vaporOpacity = 0.35F;
   /** Galaxy on your whole character (seen in F5), not just the hand. */
   public boolean wholeBody = false;
   public boolean bodyOutline = true;
   /** Outline line + edge glow brightness (1 = original look). */
   public float outlineBrightness = 1.0F;
   /** Draw other Vibe Addons users' galaxy. */
   public boolean showOthers = true;
   /** Let the whole-body galaxy cover capes too. */
   public boolean galaxyCape = false;
   private static final Gson GSON = new GsonBuilder().setPrettyPrinting().create();
   private static GalaxySettings instance;

   public static GalaxySettings get() {
      if (instance == null) {
         instance = load();
      }

      return instance;
   }

   private static Path file() {
      return com.vibeaddons.core.ConfigFolder.dir().resolve("galaxyhand.json");
   }

   /** Settings file of the standalone Galaxy Hand mod, imported on first launch. */
   private static Path legacyFile() {
      return FabricLoader.getInstance().getConfigDir().resolve("galaxyhand.json");
   }

   private static GalaxySettings load() {
      try {
         Path f = Files.exists(file()) ? file() : legacyFile();
         if (Files.exists(f)) {
            GalaxySettings s = GSON.fromJson(Files.readString(f), GalaxySettings.class);
            if (s != null) {
               s.clamp();
               return s;
            }
         }
      } catch (Exception var2) {
      }

      return new GalaxySettings();
   }

   public void save() {
      this.clamp();

      try {
         Files.createDirectories(file().getParent());
         com.vibeaddons.core.util.SafeFiles.writeString(file(), GSON.toJson(this));
      } catch (Exception var2) {
      }
   }

   public void copyFrom(GalaxySettings o) {
      this.style = o.style;
      this.look = o.look;
      this.outlineStyle = o.outlineStyle;
      this.transparency = o.transparency;
      this.outline = o.outline;
      this.starDensity = o.starDensity;
      this.vaporDirection = o.vaporDirection;
      this.backgroundMode = o.backgroundMode;
      this.twinkle = o.twinkle;
      this.starDrift = o.starDrift;
      this.twinkleBrightness = o.twinkleBrightness;
      this.brightness = o.brightness;
      this.vaporSpeed = o.vaporSpeed;
      this.vaporOpacity = o.vaporOpacity;
      this.wholeBody = o.wholeBody;
      this.bodyOutline = o.bodyOutline;
      this.outlineBrightness = o.outlineBrightness;
      this.showOthers = o.showOthers;
      this.galaxyCape = o.galaxyCape;
   }

   public void clamp() {
      this.style = Math.floorMod(this.style, STYLE_NAMES.length);
      this.look = this.look < 0 || this.look >= LOOKS.length ? 0 : this.look;
      this.outlineStyle = this.outlineStyle < 0 || this.outlineStyle >= OUTLINES.length ? 0 : this.outlineStyle;
      this.transparency = Math.max(0.0F, Math.min(0.8F, this.transparency));
      this.brightness = Math.max(0.2F, Math.min(3.0F, this.brightness));
      this.vaporSpeed = Math.max(0.0F, Math.min(3.0F, this.vaporSpeed));
      this.vaporOpacity = Math.max(0.0F, Math.min(1.0F, this.vaporOpacity));
      this.outlineBrightness = Math.max(0.0F, Math.min(2.0F, this.outlineBrightness));
      this.starDensity = Math.max(0.0F, Math.min(0.5F, this.starDensity));
      this.vaporDirection = Math.floorMod(this.vaporDirection, VAPOR_DIRECTIONS.length);
      this.backgroundMode = Math.floorMod(this.backgroundMode, BACKGROUND_MODES.length);
      this.twinkleBrightness = Math.max(0.0F, Math.min(1.0F, this.twinkleBrightness));
      this.starDrift = Math.floorMod(this.starDrift, STAR_DRIFT.length);
      if (this.whitelist == null) {
         this.whitelist = new ArrayList<>();
      }

      if (this.whitelistNames == null) {
         this.whitelistNames = new ArrayList<>();
      }

      while (this.whitelistNames.size() < this.whitelist.size()) {
         this.whitelistNames.add(this.whitelist.get(this.whitelistNames.size()));
      }

      while (this.whitelistNames.size() > this.whitelist.size()) {
         this.whitelistNames.remove(this.whitelistNames.size() - 1);
      }
   }
}
