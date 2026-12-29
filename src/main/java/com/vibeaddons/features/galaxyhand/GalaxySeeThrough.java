package com.vibeaddons.features.galaxyhand;

import net.minecraft.client.Minecraft;
import net.minecraft.client.renderer.Sheets;
import net.minecraft.client.renderer.rendertype.RenderType;

/** Picks the blended render type for held items whose galaxy is see-through. */
public final class GalaxySeeThrough {
   private GalaxySeeThrough() {
   }

   /** Whether these settings let the world show through at all. */
   private static boolean on(GalaxySettings s) {
      return s.transparency > 0.0F;
   }

   /** Your own first-person arm is see-through. Its sleeve layer is left out then: two layers look like an arm in an arm. */
   public static boolean hidesSleeve() {
      return GalaxyHandFeature.INSTANCE.isEnabled() && on(GalaxySettings.get());
   }

   public static RenderType itemType(RenderType type, int light, boolean firstPerson) {
      GalaxySettings s = settingsFor(light & 15);
      if (s == null || !on(s)
         // "Improved transparency" draws blended items in a separate pass, so items out in the world stay solid there.
         || !firstPerson && Minecraft.getInstance().options.improvedTransparency().get()) {
         return type;
      }
      if (type == Sheets.cutoutItemSheet()) {
         return Sheets.translucentItemSheet();
      }
      if (type == Sheets.cutoutBlockItemSheet()) {
         return Sheets.translucentBlockItemSheet();
      }
      //#if MC >= 26.3
      //$$ if (type == Sheets.cutoutItemGlintSheet()) {
      //$$    return Sheets.translucentItemGlintSheet();
      //$$ }
      //$$ if (type == Sheets.cutoutItemGlintSpecialSheet()) {
      //$$    return Sheets.translucentItemGlintSpecialSheet();
      //$$ }
      //$$ if (type == Sheets.cutoutBlockItemGlintSheet()) {
      //$$    return Sheets.translucentBlockItemGlintSheet();
      //$$ }
      //$$ if (type == Sheets.cutoutBlockItemGlintSpecialSheet()) {
      //$$    return Sheets.translucentBlockItemGlintSpecialSheet();
      //$$ }
      //#endif
      return type;
   }

   /** Whose galaxy a light tag stands for (see GalaxyTag and GalaxySync.tagFor), or null if it isn't one. */
   private static GalaxySettings settingsFor(int tag) {
      if (tag >= 1 && tag <= 3) {
         return GalaxySettings.get();
      }
      return tag >= 4 ? GalaxySync.slotSettings()[(tag - 4) / 2] : null;
   }
}
