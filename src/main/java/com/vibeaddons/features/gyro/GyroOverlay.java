package com.vibeaddons.features.gyro;

import com.vibeaddons.core.Category;
import com.vibeaddons.core.Feature;
import com.vibeaddons.core.render.WorldBoxes;
import com.vibeaddons.core.ui.Palette;
import com.vibeaddons.core.util.ChatBus;
import com.vibeaddons.core.util.Dungeon;
import com.vibeaddons.core.util.ItemData;
import com.vibeaddons.core.util.Skyblock;
import java.util.regex.Matcher;
import java.util.regex.Pattern;
import net.fabricmc.fabric.api.client.rendering.v1.level.LevelRenderContext;
import net.fabricmc.fabric.api.client.rendering.v1.level.LevelRenderEvents;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.client.player.LocalPlayer;
import net.minecraft.core.BlockPos;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.phys.HitResult;
import net.minecraft.world.phys.Vec3;

/**
 * Gyro Overlay: while holding a Gyrokinetic Wand, draws Gravity Storm's 10-block pull radius where it would land
 * (aimed block up to 25 blocks away), recoloured while the ability is on cooldown.
 * Ported from Odin's Gyro Wand module by odtheking (https://github.com/odtheking/Odin), BSD-3-Clause.
 */
public final class GyroOverlay extends Feature {
   public static final GyroOverlay INSTANCE = new GyroOverlay();
   private static final String ITEM_ID = "GYROKINETIC_WAND";
   private static final double RANGE = 25.0;
   private static final float RADIUS = 10.0F;
   private static final long BASE_COOLDOWN_MS = 30_000L;
   private static final Pattern ON_COOLDOWN = Pattern.compile("This ability is on cooldown for (\\d+)s");

   /** Time the cooldown ends (System.currentTimeMillis). */
   private long cooldownEnd;

   private GyroOverlay() {
      super("gyro", "Gyro Overlay", "Shows the Gyrokinetic Wand's pull radius where you aim and its cooldown", Category.DUNGEONS, false);
   }

   @Override
   public String icon() {
      return "◎";
   }

   @Override
   public int iconColor() {
      return 0xFFAA00AA;
   }

   @Override
   public Screen createSettingsScreen(Screen parent) {
      return new GyroScreen(parent);
   }

   private static GyroConfig c() {
      return GyroConfig.get();
   }

   @Override
   public void init() {
      GyroConfig.get();
      LevelRenderEvents.COLLECT_SUBMITS.register(ctx -> {
         try {
            this.render(ctx);
         } catch (Throwable ignored) {
         }
      });
      ChatBus.listen((message, overlay) -> {
         try {
            this.onMessage(Skyblock.strip(message.getString()), overlay);
         } catch (Throwable ignored) {
         }
      });
   }

   private void onMessage(String s, boolean overlay) {
      if (!this.isEnabled()) {
         return;
      }
      long now = System.currentTimeMillis();
      // Using the ability puts "-X Mana (Gravity Storm)" in the action bar.
      if (overlay && s.contains("(Gravity Storm)")) {
         if (now >= this.cooldownEnd) {
            this.cooldownEnd = now + Math.round(BASE_COOLDOWN_MS * mageMultiplier());
         }
         return;
      }
      // Clicking during the cooldown tells the exact time left; resync from it.
      Matcher m = ON_COOLDOWN.matcher(s);
      if (m.find() && holdingGyro()) {
         this.cooldownEnd = now + Long.parseLong(m.group(1)) * 1000L;
      }
   }

   /** Mage's class passive cuts ability cooldowns by 25% in dungeons (Odin's estimate, without the class-level bonus). */
   private static double mageMultiplier() {
      Minecraft mc = Minecraft.getInstance();
      if (mc.player == null || !Dungeon.inDungeon()) {
         return 1.0;
      }
      Dungeon.Teammate me = Dungeon.teammate(mc.player.getName().getString());
      return me != null && "Mage".equals(me.clazz()) ? 0.75 : 1.0;
   }

   private static boolean holdingGyro() {
      Minecraft mc = Minecraft.getInstance();
      return mc.player != null && ITEM_ID.equals(ItemData.id(mc.player.getMainHandItem()));
   }

   private void render(LevelRenderContext ctx) {
      Minecraft mc = Minecraft.getInstance();
      if (!this.isEnabled() || mc.gui.screen() != null || mc.player == null || mc.level == null || !holdingGyro()) {
         return;
      }
      LocalPlayer p = mc.player;
      float pt = mc.getDeltaTracker().getGameTimeDeltaPartialTick(false);
      HitResult hit = p.pick(RANGE, pt, false);
      if (!(hit instanceof BlockHitResult bh) || hit.getType() != HitResult.Type.BLOCK) {
         return;
      }
      GyroConfig c = c();
      BlockPos pos = bh.getBlockPos();
      Vec3 center = new Vec3(pos.getX() + 0.5, pos.getY() + 1.0, pos.getZ() + 0.5);
      long left = this.cooldownEnd - System.currentTimeMillis();
      boolean cooling = c.showCooldown && left > 0L;
      int argb = Palette.argb(cooling ? c.cooldownColor : c.color, 0.0F, c.opacity / 100.0F);
      WorldBoxes.cylinder(ctx, center, RADIUS, c.height, 64, argb, c.lineWidth, c.throughWalls);
      if (cooling && c.cooldownText) {
         WorldBoxes.text(ctx, center.add(0.0, c.height + 0.6, 0.0), String.format("%.1fs", left / 1000.0), argb & 0xFFFFFF, 1.5F, c.throughWalls);
      }
   }
}
