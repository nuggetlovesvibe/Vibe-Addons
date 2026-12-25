package com.vibeaddons.features.profileviewer;

import java.util.List;
import java.util.UUID;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.gui.screens.inventory.InventoryScreen;
import net.minecraft.client.player.RemotePlayer;
import net.minecraft.client.renderer.RenderPipelines;
import net.minecraft.resources.Identifier;
import net.minecraft.world.entity.EquipmentSlot;
import net.minecraft.world.entity.player.PlayerSkin;
import net.minecraft.world.item.ItemStack;
import org.slf4j.LoggerFactory;

/** The viewed player in their skin and armor, looking at the mouse. */
final class PvModel {
   private static final EquipmentSlot[] ARMOR = {EquipmentSlot.HEAD, EquipmentSlot.CHEST, EquipmentSlot.LEGS, EquipmentSlot.FEET};
   private boolean broken;

   /** armor is helmet first. Falls back to a flat picture of the skin if the model can't be drawn. */
   void draw(PvUi ui, PvData data, List<ItemStack> armor, int x, int y, int w, int h) {
      UUID id = PvSkin.parse(data.uuid());
      if (!this.broken) {
         try {
            RemotePlayer p = PvSkin.model(id, data.name());
            if (p != null) {
               for (int i = 0; i < ARMOR.length; i++) {
                  ItemStack s = i < armor.size() ? armor.get(i) : ItemStack.EMPTY;
                  if (p.getItemBySlot(ARMOR[i]) != s) {
                     p.setItemSlot(ARMOR[i], s);
                  }
               }
               int size = Math.max(20, Math.min(h * 30 / 72, w * 30 / 36));
               InventoryScreen.extractEntityInInventoryFollowsMouse(ui.g, x, y, x + w, y + h, size, 0.0625F, ui.mx, ui.my, p);
               return;
            }
         } catch (Throwable t) {
            this.broken = true;
            LoggerFactory.getLogger("vibeaddons").warn("PV model failed", t);
         }
      }
      PlayerSkin skin = PvSkin.skin(id);
      if (skin != null) {
         flat(ui.g, skin.body().texturePath(), x, y, w, h);
      }
   }

   /** Front view of a 64x64 skin: head, body, arms and legs, each with its outer layer. */
   private static void flat(GuiGraphicsExtractor g, Identifier tex, int x, int y, int w, int h) {
      int s = Math.max(1, Math.min(h / 32, w / 16));
      int ox = x + (w - 16 * s) / 2, oy = y + (h - 32 * s) / 2;
      int[][] parts = {
         {8, 8, 8, 8, 4, 0}, {20, 20, 8, 12, 4, 8}, {44, 20, 4, 12, 0, 8}, {36, 52, 4, 12, 12, 8}, {4, 20, 4, 12, 4, 20}, {20, 52, 4, 12, 8, 20},
         {40, 8, 8, 8, 4, 0}, {20, 36, 8, 12, 4, 8}, {44, 36, 4, 12, 0, 8}, {52, 52, 4, 12, 12, 8}, {4, 36, 4, 12, 4, 20}, {4, 52, 4, 12, 8, 20}};
      for (int[] p : parts) {
         g.blit(RenderPipelines.GUI_TEXTURED, tex, ox + p[4] * s, oy + p[5] * s, p[0], p[1], p[2] * s, p[3] * s, p[2], p[3], 64, 64);
      }
   }

   /** Just the face, size pixels wide. */
   static void face(PvUi ui, PvData data, int x, int y, int size) {
      PlayerSkin skin = PvSkin.skin(PvSkin.parse(data.uuid()));
      if (skin == null) {
         ui.fill(x, y, size, size, 3, 0x20FFFFFF);
         return;
      }
      Identifier tex = skin.body().texturePath();
      ui.g.blit(RenderPipelines.GUI_TEXTURED, tex, x, y, 8, 8, size, size, 8, 8, 64, 64);
      ui.g.blit(RenderPipelines.GUI_TEXTURED, tex, x, y, 40, 8, size, size, 8, 8, 64, 64);
   }
}
