// Port of Skyblocker's Custom Items (https://github.com/SkyblockerMod/Skyblocker), LGPL-3.0: see LICENSE-LGPL-3.0.txt.
package com.vibeaddons.features.customitems;

import com.vibeaddons.core.JsonConfig;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

/** Per-item looks, keyed by the item's SkyBlock UUID. Saved to config/vibeaddons/customitems.json. */
public final class CustomItemsConfig {
   private static CustomItemsConfig instance;

   public boolean names = true;
   public boolean dyes = true;
   public boolean trims = true;
   public boolean glint = true;
   public boolean heads = true;
   public boolean models = true;

   /** Name with &amp; colour codes (&amp;#RRGGBB for hex). */
   public Map<String, String> customNames = new HashMap<>();
   /** Base colour of the name (RGB), used where the name has no colour code. */
   public Map<String, Integer> nameColors = new HashMap<>();
   /** End colour of a gradient across the name, from the name colour (or white). */
   public Map<String, Integer> nameGradients = new HashMap<>();
   public Map<String, Boolean> nameBold = new HashMap<>();
   public Map<String, Integer> dyeColors = new HashMap<>();
   public Map<String, AnimatedDye> animatedDyes = new HashMap<>();
   public Map<String, Trim> armorTrims = new HashMap<>();
   public Map<String, Boolean> glints = new HashMap<>();
   /** Base64 skin texture value. */
   public Map<String, String> helmetTextures = new HashMap<>();
   public Map<String, String> itemModels = new HashMap<>();
   public Map<String, String> armorModels = new HashMap<>();

   public static final class Trim {
      public String material;
      public String pattern;

      public Trim() {
      }

      public Trim(String material, String pattern) {
         this.material = material;
         this.pattern = pattern;
      }

      String key() {
         return this.material + "|" + this.pattern;
      }
   }

   public static final class Keyframe {
      public int color;
      public float time;

      public Keyframe() {
      }

      public Keyframe(int color, float time) {
         this.color = color;
         this.time = time;
      }
   }

   public static final class AnimatedDye {
      public List<Keyframe> keyframes = new ArrayList<>();
      public boolean cycleBack = true;
      /** Seconds before the animation starts. */
      public float delay;
      /** Seconds for one pass through every keyframe. */
      public float duration = 2.0F;

      public AnimatedDye() {
      }

      public AnimatedDye(int from, int to, float duration, boolean cycleBack, float delay) {
         this.keyframes.add(new Keyframe(from, 0.0F));
         this.keyframes.add(new Keyframe(to, 1.0F));
         this.duration = duration;
         this.cycleBack = cycleBack;
         this.delay = delay;
      }

      boolean valid() {
         return this.keyframes != null && this.keyframes.size() >= 2 && this.duration > 0.0F;
      }
   }

   public static CustomItemsConfig get() {
      if (instance == null) {
         CustomItemsConfig c = JsonConfig.load("customitems", CustomItemsConfig.class, CustomItemsConfig::new);
         if (c.customNames == null) c.customNames = new HashMap<>();
         if (c.nameColors == null) c.nameColors = new HashMap<>();
         if (c.nameGradients == null) c.nameGradients = new HashMap<>();
         if (c.nameBold == null) c.nameBold = new HashMap<>();
         if (c.dyeColors == null) c.dyeColors = new HashMap<>();
         if (c.animatedDyes == null) c.animatedDyes = new HashMap<>();
         if (c.armorTrims == null) c.armorTrims = new HashMap<>();
         if (c.glints == null) c.glints = new HashMap<>();
         if (c.helmetTextures == null) c.helmetTextures = new HashMap<>();
         if (c.itemModels == null) c.itemModels = new HashMap<>();
         if (c.armorModels == null) c.armorModels = new HashMap<>();
         c.animatedDyes.values().removeIf(d -> d == null || !d.valid());
         instance = c;
      }
      return instance;
   }

   /** Number of items with at least one customisation. */
   public int count() {
      java.util.Set<String> all = new java.util.HashSet<>();
      all.addAll(this.customNames.keySet());
      all.addAll(this.nameColors.keySet());
      all.addAll(this.nameGradients.keySet());
      all.addAll(this.nameBold.keySet());
      all.addAll(this.dyeColors.keySet());
      all.addAll(this.animatedDyes.keySet());
      all.addAll(this.armorTrims.keySet());
      all.addAll(this.glints.keySet());
      all.addAll(this.helmetTextures.keySet());
      all.addAll(this.itemModels.keySet());
      all.addAll(this.armorModels.keySet());
      return all.size();
   }

   public boolean isEmpty() {
      return this.customNames.isEmpty() && this.nameColors.isEmpty() && this.nameGradients.isEmpty() && this.nameBold.isEmpty() && this.dyeColors.isEmpty() && this.animatedDyes.isEmpty() && this.armorTrims.isEmpty()
         && this.glints.isEmpty() && this.helmetTextures.isEmpty() && this.itemModels.isEmpty() && this.armorModels.isEmpty();
   }

   public void clear(String uuid) {
      this.customNames.remove(uuid);
      this.nameColors.remove(uuid);
      this.nameGradients.remove(uuid);
      this.nameBold.remove(uuid);
      this.dyeColors.remove(uuid);
      this.animatedDyes.remove(uuid);
      this.armorTrims.remove(uuid);
      this.glints.remove(uuid);
      this.helmetTextures.remove(uuid);
      this.itemModels.remove(uuid);
      this.armorModels.remove(uuid);
   }

   public void clearAll() {
      this.customNames.clear();
      this.nameColors.clear();
      this.nameGradients.clear();
      this.nameBold.clear();
      this.dyeColors.clear();
      this.animatedDyes.clear();
      this.armorTrims.clear();
      this.glints.clear();
      this.helmetTextures.clear();
      this.itemModels.clear();
      this.armorModels.clear();
   }

   public void save() {
      JsonConfig.save("customitems", this);
      CustomItems.refresh();
   }
}
