package com.vibeaddons.features.bobber;

import com.vibeaddons.core.Category;
import com.vibeaddons.core.Feature;
import net.minecraft.client.Minecraft;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.projectile.FishingHook;

/** Hide Other Bobbers: other players' fishing bobbers and lines aren't drawn. */
public final class HideBobbers extends Feature {
   public static final HideBobbers INSTANCE = new HideBobbers();

   private HideBobbers() {
      super("hidebobbers", "Hide Other Bobbers", "Hides other players' fishing bobbers and lines, so you only see your own", Category.FISHING, false);
   }

   @Override
   public String icon() {
      return "⚓";
   }

   @Override
   public void init() {
   }

   /** True when entity is someone else's bobber and the feature is on. */
   public static boolean hide(Entity entity) {
      if (!(entity instanceof FishingHook hook) || !INSTANCE.isEnabled()) return false;
      var me = Minecraft.getInstance().player;
      return me != null && hook.getPlayerOwner() != me;
   }
}
