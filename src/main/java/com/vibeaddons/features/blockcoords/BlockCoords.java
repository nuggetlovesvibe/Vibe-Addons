package com.vibeaddons.features.blockcoords;

import com.vibeaddons.VibeAddons;
import com.vibeaddons.core.Category;
import com.vibeaddons.core.Feature;
import com.vibeaddons.core.hud.HudEditorScreen;
import com.vibeaddons.core.hud.HudLayout;
import com.vibeaddons.core.hud.HudPos;
import com.vibeaddons.core.hud.HudStyle;
import com.vibeaddons.core.hud.PosElement;
import com.vibeaddons.core.ui.Fonts;
import com.vibeaddons.core.util.Skyblock;
import net.fabricmc.fabric.api.client.rendering.v1.hud.HudElementRegistry;
import net.fabricmc.fabric.api.client.rendering.v1.hud.VanillaHudElements;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.core.BlockPos;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.phys.HitResult;

/** Block Coords: movable HUD with the X, Y, Z (and name) of the block you're looking at. */
public final class BlockCoords extends Feature {
   public static final BlockCoords INSTANCE = new BlockCoords();

   private BlockCoords() {
      super("blockcoords", "Block Coords", "Shows the coordinates of the block you're looking at", Category.MISC, false);
   }

   @Override
   public String icon() {
      return "⌖";
   }

   @Override
   public int iconColor() {
      return 0xFF55FFFF;
   }

   @Override
   public Screen createSettingsScreen(Screen parent) {
      return new BlockCoordsScreen(parent);
   }

   static BlockCoordsConfig c() {
      return BlockCoordsConfig.get();
   }

   @Override
   public void init() {
      BlockCoordsConfig.get();
      HudPos def = new HudPos();
      def.copy(new BlockCoordsConfig().pos);
      HudLayout.register(new PosElement(
         "Block Coords", () -> c().pos, def,
         () -> width(preview()), () -> HudStyle.lineBoxH(),
         g -> draw(g, preview()),
         () -> c().save(),
         this::isEnabled
      ));
      HudElementRegistry.attachElementAfter(VanillaHudElements.OVERLAY_MESSAGE, VibeAddons.id("block_coords"), (g, delta) -> {
         if (!this.isEnabled()) {
            return;
         }
         Minecraft mc = Minecraft.getInstance();
         BlockCoordsConfig c = c();
         if (mc.player == null || mc.level == null || mc.gui.screen() instanceof HudEditorScreen
            || c.onlyInSkyblock && !Skyblock.inSkyblock()) {
            return;
         }
         String text = label(mc);
         if (text == null) {
            return;
         }
         int w = mc.getWindow().getGuiScaledWidth();
         int h = mc.getWindow().getGuiScaledHeight();
         g.pose().pushMatrix();
         g.pose().translate(c.pos.x(w), c.pos.y(h));
         g.pose().scale(c.pos.scale, c.pos.scale);
         draw(g, text);
         g.pose().popMatrix();
      });
   }

   private static String preview() {
      return format(new BlockPos(-12, 64, 205), "Stone");
   }

   /** Text for the block under the crosshair, or null when not looking at one. */
   private static String label(Minecraft mc) {
      BlockCoordsConfig c = c();
      float pt = mc.getDeltaTracker().getGameTimeDeltaPartialTick(false);
      HitResult hit = mc.player.pick(c.range, pt, false);
      if (!(hit instanceof BlockHitResult bh) || hit.getType() != HitResult.Type.BLOCK) {
         return c.hideWhenNone ? null : "§7No block";
      }
      BlockPos pos = bh.getBlockPos();
      return format(pos, mc.level.getBlockState(pos).getBlock().getName().getString());
   }

   private static String format(BlockPos pos, String name) {
      BlockCoordsConfig c = c();
      String coords = "§f" + pos.getX() + "§7, §f" + pos.getY() + "§7, §f" + pos.getZ();
      return c.showName ? "§b" + name + " §7» " + coords : coords;
   }

   private static int width(String text) {
      return Fonts.width(Minecraft.getInstance().font, text) + HudStyle.padX() * 2;
   }

   private static void draw(GuiGraphicsExtractor g, String text) {
      BlockCoordsConfig c = c();
      int w = width(text);
      int h = HudStyle.lineBoxH();
      HudStyle.box(g, w, h, c.background, c.outline, c.transparent);
      HudStyle.centered(g, Minecraft.getInstance().font, text, w, h, 0xFFFFFFFF);
   }
}
