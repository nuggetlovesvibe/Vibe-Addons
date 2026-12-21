package com.vibeaddons.features.renderoptimiser;

import com.mojang.authlib.properties.Property;
import com.vibeaddons.core.Category;
import com.vibeaddons.core.Feature;
import com.vibeaddons.features.tunnelmaps.Area;
import java.util.Collection;
import java.util.List;
import java.util.Set;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.client.gui.screens.inventory.AbstractContainerScreen;
import net.minecraft.network.protocol.Packet;
import net.minecraft.network.protocol.game.ClientboundAddEntityPacket;
import net.minecraft.network.protocol.game.ClientboundUpdateMobEffectPacket;
import net.minecraft.world.effect.MobEffects;
import net.minecraft.world.entity.EntityType;
import net.minecraft.core.component.DataComponents;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.EquipmentSlot;
import net.minecraft.world.entity.decoration.ArmorStand;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.component.ResolvableProfile;

/**
 * Render Optimiser: text shadow, container dim, fog, full bright, and hiding falling blocks, lightning,
 * blindness, fire, particles, potion bubbles and dungeon clutter.
 * Ported from quoi! 1.6.0 by jcnlk (https://github.com/jcnlk/quoi), GPL-3.0; see LICENSE-GPL-3.0.txt.
 */
public final class RenderOptimiser extends Feature {
   public static final RenderOptimiser INSTANCE = new RenderOptimiser();

   private static final String HEALER_FAIRY_TEXTURE =
      "ewogICJ0aW1lc3RhbXAiIDogMTcxOTQ2MzA5MTA0NywKICAicHJvZmlsZUlkIiA6ICIyNjRkYzBlYjVlZGI0ZmI3OTgxNWIyZGY1NGY0OTgyNCIsCiAgInByb2ZpbGVOYW1lIiA6ICJxdWludHVwbGV0IiwKICAic2lnbmF0dXJlUmVxdWlyZWQiIDogdHJ1ZSwKICAidGV4dHVyZXMiIDogewogICAgIlNLSU4iIDogewogICAgICAidXJsIiA6ICJodHRwOi8vdGV4dHVyZXMubWluZWNyYWZ0Lm5ldC90ZXh0dXJlLzJlZWRjZmZjNmExMWEzODM0YTI4ODQ5Y2MzMTZhZjdhMjc1MmEzNzZkNTM2Y2Y4NDAzOWNmNzkxMDhiMTY3YWUiCiAgICB9CiAgfQp9";
   private static final String SOUL_WEAVER_TEXTURE =
      "eyJ0aW1lc3RhbXAiOjE1NTk1ODAzNjI1NTMsInByb2ZpbGVJZCI6ImU3NmYwZDlhZjc4MjQyYzM5NDY2ZDY3MjE3MzBmNDUzIiwicHJvZmlsZU5hbWUiOiJLbGxscmFoIiwic2lnbmF0dXJlUmVxdWlyZWQiOnRydWUsInRleHR1cmVzIjp7IlNLSU4iOnsidXJsIjoiaHR0cDovL3RleHR1cmVzLm1pbmVjcmFmdC5uZXQvdGV4dHVyZS8yZjI0ZWQ2ODc1MzA0ZmE0YTFmMGM3ODViMmNiNmE2YTcyNTYzZTlmM2UyNGVhNTVlMTgxNzg0NTIxMTlhYTY2In19fQ==";
   private static final Set<String> HEALER_ORB_TEXTURES = Set.of(
      "ewogICJ0aW1lc3RhbXAiIDogMTYzODUyNDAzODE5OCwKICAicHJvZmlsZUlkIiA6ICIzOWEzOTMzZWE4MjU0OGU3ODQwNzQ1YzBjNGY3MjU2ZCIsCiAgInByb2ZpbGVOYW1lIiA6ICJkZW1pbmVjcmFmdGVybG9sIiwKICAic2lnbmF0dXJlUmVxdWlyZWQiIDogdHJ1ZSwKICAidGV4dHVyZXMiIDogewogICAgIlNLSU4iIDogewogICAgICAidXJsIiA6ICJodHRwOi8vdGV4dHVyZXMubWluZWNyYWZ0Lm5ldC90ZXh0dXJlLzVlZTRiYjQ4MjFkMGY1ZWQ4NjVjMjEwOTBhODBiNWVlN2Q1MjI2ODQ3NmVlMjVkMzg5NzEwZjdjYzlmMTEwZDYiCiAgICB9CiAgfQp9",
      "ewogICJ0aW1lc3RhbXAiIDogMTYwNTM1NjUyNzQzOSwKICAicHJvZmlsZUlkIiA6ICJhYTZhNDA5NjU4YTk0MDIwYmU3OGQwN2JkMzVlNTg5MyIsCiAgInByb2ZpbGVOYW1lIiA6ICJiejE0IiwKICAic2lnbmF0dXJlUmVxdWlyZWQiIDogdHJ1ZSwKICAidGV4dHVyZXMiIDogewogICAgIlNLSU4iIDogewogICAgICAidXJsIiA6ICJodHRwOi8vdGV4dHVyZXMubWluZWNyYWZ0Lm5ldC90ZXh0dXJlLzE1NzhiNGFmM2ZkZDkxNTFiODUwYjEzYzY3YzQ1ODAyMjRjN2Y2MDA1MjcxM2YyZDE1MWY3YzE1ZGMwZDdiMzQiCiAgICB9CiAgfQp9",
      "ewogICJ0aW1lc3RhbXAiIDogMTYwNDY4NDIxNTAyMCwKICAicHJvZmlsZUlkIiA6ICI3NzI3ZDM1NjY5Zjk0MTUxODAyM2Q2MmM2ODE3NTkxOCIsCiAgInByb2ZpbGVOYW1lIiA6ICJsaWJyYXJ5ZnJlYWsiLAogICJzaWduYXR1cmVSZXF1aXJlZCIgOiB0cnVlLAogICJ0ZXh0dXJlcyIgOiB7CiAgICAiU0tJTiIgOiB7CiAgICAgICJ1cmwiIDogImh0dHA6Ly90ZXh0dXJlcy5taW5lY3JhZnQubmV0L3RleHR1cmUvYWI4NmRhMmUyNDNjMDVkYzA4OThiMGNjNWQzZTY0ODc3MTczMTc3ZTBhMjM5NDQyNWNlYzEwMDI1OWNiNDUyNiIKICAgIH0KICB9Cn0="
   );
   private static final List<String> HEALER_ORB_NAMES = List.of("ABILITY DAMAGE", "DAMAGE", "DEFENSE");

   private RenderOptimiser() {
      super("renderoptimiser", "Render Optimiser", "Text shadow, fog, full bright, and hide particles, fire, blindness, inventory potion effects and dungeon clutter", Category.VISUAL, false);
   }

   @Override
   public void init() {
      RenderOptimiserConfig.get();
      com.vibeaddons.core.util.PacketHooks.register(RenderOptimiser::cancelPacket);
   }

   @Override
   public String icon() {
      return "⚡";
   }

   @Override
   public int iconColor() {
      return 0xFFFFD866;
   }

   @Override
   public Screen createSettingsScreen(Screen parent) {
      return new RenderOptimiserScreen(parent);
   }

   public static RenderOptimiserConfig c() {
      return RenderOptimiserConfig.get();
   }

   /** True when the module is on and the given option is on. Used by every mixin. */
   public static boolean should(boolean option) {
      return option && INSTANCE.isEnabled();
   }

   // ---------------------------------------------------------------- location checks (vanilla scoreboard only)

   private static boolean sidebarContains(String text) {
      for (String l : Area.sidebarLines()) {
         if (Area.plain(l).contains(text)) {
            return true;
         }
      }
      return false;
   }

   private static long cachedAt;
   private static boolean cachedDiana;
   private static boolean cachedGarden;
   private static boolean cachedDungeon;
   private static boolean cachedFloor7;

   private static void refresh() {
      long now = System.currentTimeMillis();
      if (now - cachedAt < 1000L) {
         return;
      }
      cachedAt = now;
      try {
         cachedGarden = sidebarContains("The Garden") || sidebarContains("Plot -");
         cachedDungeon = sidebarContains("The Catacombs");
         cachedFloor7 = sidebarContains("The Catacombs (F7)") || sidebarContains("The Catacombs (M7)");
         cachedDiana = dianaSpadeInHotbar();
      } catch (Throwable t) {
         cachedGarden = cachedDungeon = cachedFloor7 = cachedDiana = false;
      }
   }

   static boolean inDungeons() {
      refresh();
      return cachedDungeon;
   }

   /** A Diana spade (Ancestral/Archaic/Deific) in the hotbar: its guess trail and burrow particles must stay visible. */
   private static boolean dianaSpadeInHotbar() {
      var player = Minecraft.getInstance().player;
      if (player == null) {
         return false;
      }
      for (int i = 0; i < 9; i++) {
         if (com.vibeaddons.core.util.ItemData.id(player.getInventory().getItem(i)).endsWith("_SPADE")) {
            return true;
         }
      }
      return false;
   }

   /**
    * Particles stay on in the Garden, while a Diana spade is in the hotbar, and in Floor 7 phase 5 (dragons), where they matter.
    * Phase 5 is taken as "in F7/M7 and below y=45", the dragon arena floor.
    */
   private static boolean particlesExempt() {
      refresh();
      if (cachedGarden || cachedDiana) {
         return true;
      }
      var player = Minecraft.getInstance().player;
      return cachedFloor7 && player != null && player.getY() < 45.0;
   }

   /** Shared check for every particle hook. */
   public static boolean hideParticle(boolean isPotionEffect) {
      if (!INSTANCE.isEnabled()) {
         return false;
      }
      RenderOptimiserConfig c = c();
      return c.hideParticles && !particlesExempt() || c.hidePotionBubbles && isPotionEffect;
   }

   /** Final text shadow state: forced on inside containers if set, otherwise off if disabled. */
   public static boolean textShadow(boolean shadow) {
      if (!INSTANCE.isEnabled()) {
         return shadow;
      }
      RenderOptimiserConfig c = c();
      if (c.containerTextShadow && Minecraft.getInstance().gui.screen() instanceof AbstractContainerScreen) {
         return true;
      }
      return !c.disableTextShadow && shadow;
   }

   /** Clientbound packets to drop: falling blocks, lightning, your own blindness, and server particles. */
   public static boolean cancelPacket(Packet<?> packet) {
      if (!INSTANCE.isEnabled()) {
         return false;
      }
      RenderOptimiserConfig c = c();
      if (packet instanceof ClientboundAddEntityPacket p) {
         String path = EntityType.getKey(p.getType()).getPath();
         return c.hideFallingBlocks && path.equals("falling_block") || c.hideLightning && path.equals("lightning_bolt");
      }
      if (packet instanceof ClientboundUpdateMobEffectPacket p) {
         var player = Minecraft.getInstance().player;
         return c.hideBlindness && player != null && p.getEntityId() == player.getId() && p.getEffect().equals(MobEffects.BLINDNESS);
      }
      // Particle packets are never dropped: other mods (SkyHanni's Diana guess, waypoint solvers) read them.
      // Hidden particles are stopped client-side in ClientLevelParticlesMixin instead.
      return false;
   }

   private static String texture(ItemStack stack) {
      try {
         ResolvableProfile profile = stack.get(DataComponents.PROFILE);
         if (profile == null) {
            return null;
         }
         Collection<Property> props = profile.partialProfile().properties().get("textures");
         return props.isEmpty() ? null : props.iterator().next().value();
      } catch (Throwable t) {
         return null;
      }
   }

   /** Whether to skip rendering this entity (dungeon healer orbs, healer fairy, soul weaver skulls). */
   public static boolean hideEntity(Entity entity) {
      if (com.vibeaddons.features.bobber.HideBobbers.hide(entity)) {
         return true;
      }
      if (!(entity instanceof ArmorStand stand) || !INSTANCE.isEnabled()) {
         return false;
      }
      RenderOptimiserConfig c = c();
      if (!c.hideHealerOrbs && !c.hideHealerFairy && !c.hideSoulWeaver || !inDungeons()) {
         return false;
      }
      if (c.hideHealerOrbs) {
         String name = com.vibeaddons.core.util.Skyblock.strip(stand.getName().getString());
         for (String n : HEALER_ORB_NAMES) {
            if (name.startsWith(n)) {
               return true;
            }
         }
      }
      if (c.hideHealerOrbs || c.hideSoulWeaver) {
         String head = texture(stand.getItemBySlot(EquipmentSlot.HEAD));
         if (head != null && (c.hideHealerOrbs && HEALER_ORB_TEXTURES.contains(head) || c.hideSoulWeaver && head.equals(SOUL_WEAVER_TEXTURE))) {
            return true;
         }
      }
      return c.hideHealerFairy && HEALER_FAIRY_TEXTURE.equals(texture(stand.getItemBySlot(EquipmentSlot.MAINHAND)));
   }
}
