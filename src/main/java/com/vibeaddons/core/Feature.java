package com.vibeaddons.core;

import net.minecraft.client.gui.screens.Screen;

/**
 * One self-contained module of the client. Its on/off state is stored by {@link FeatureConfig};
 * its own settings live wherever the feature wants (usually config/vibeaddons/&lt;id&gt;.json).
 */
public abstract class Feature {
   public final String id;
   public final String name;
   public final String description;
   public final Category category;
   private final boolean enabledByDefault;

   protected Feature(String id, String name, String description, Category category, boolean enabledByDefault) {
      this.id = id;
      this.name = name;
      this.description = description;
      this.category = category;
      this.enabledByDefault = enabledByDefault;
   }

   /** Glyph shown on the module's card in the menu. */
   public String icon() {
      return "◆";
   }

   /** ARGB colour of {@link #icon()}. */
   public int iconColor() {
      return 0xFFF6D6FA;
   }

   /** Called once at client start, whether or not the feature is enabled. Register events, keys and commands here. */
   public abstract void init();

   /** Settings screen for this feature, or null if it has none. Used by the main menu. */
   public Screen createSettingsScreen(Screen parent) {
      return null;
   }

   /** Old default; only used to migrate old configs. New installs start with every module off. */
   boolean enabledByDefault() {
      return this.enabledByDefault;
   }

   public boolean isEnabled() {
      return License.allowed() && LicenseProof.good() && FeatureConfig.get().isEnabled(this.id);
   }

   public void setEnabled(boolean enabled) {
      if (enabled != this.isEnabled()) {
         FeatureConfig.get().setEnabled(this.id, enabled);
         this.onToggle(enabled);
      }
   }

   protected void onToggle(boolean enabled) {
   }
}
