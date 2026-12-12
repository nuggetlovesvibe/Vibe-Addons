package com.vibeaddons.features.itemanimations;

import com.vibeaddons.core.ui.VibeScreen;
import net.minecraft.client.gui.screens.Screen;

public class ItemAnimationsScreen extends VibeScreen {
   public ItemAnimationsScreen(Screen parent) {
      super("Item Animations", parent);
   }

   private static String f2(double v) {
      return String.format("%.2f", v);
   }

   private static String mult(double v) {
      return String.format("%.2fx", Math.pow(2.0, v));
   }

   @Override
   protected void buildRows() {
      ItemAnimationsConfig c = ItemAnimationsConfig.get();
      this.rows.add(new Toggle("Enabled", ItemAnimations.INSTANCE::isEnabled, ItemAnimations.INSTANCE::setEnabled));
      this.rows.add(new Header("Position"));
      this.rows.add(new Slider("X", -1.0, 1.0, 0.01, () -> c.x, v -> c.x = (float)v, ItemAnimationsScreen::f2));
      this.rows.add(new Slider("Y", -1.0, 1.0, 0.01, () -> c.y, v -> c.y = (float)v, ItemAnimationsScreen::f2));
      this.rows.add(new Slider("Z", -1.0, 1.0, 0.01, () -> c.z, v -> c.z = (float)v, ItemAnimationsScreen::f2));
      this.rows.add(new Header("Rotation"));
      this.rows.add(new Slider("Yaw", -180.0, 180.0, 1.0, () -> c.yaw, v -> c.yaw = (float)v, v -> Math.round(v) + "°"));
      this.rows.add(new Slider("Pitch", -180.0, 180.0, 1.0, () -> c.pitch, v -> c.pitch = (float)v, v -> Math.round(v) + "°"));
      this.rows.add(new Slider("Roll", -180.0, 180.0, 1.0, () -> c.roll, v -> c.roll = (float)v, v -> Math.round(v) + "°"));
      this.rows.add(new Header("Size and swing"));
      this.rows.add(new Slider("Scale", -4.0, 4.0, 0.1, () -> c.scale, v -> c.scale = (float)v, ItemAnimationsScreen::mult));
      this.rows.add(new Slider("Swing speed", -4.0, 4.0, 0.1, () -> c.swingSpeed, v -> c.swingSpeed = (float)v, ItemAnimationsScreen::mult));
      this.rows.add(new Toggle("Ignore haste and fatigue", () -> c.ignoreEffects, v -> c.ignoreEffects = v));
      this.rows.add(new Toggle("Swing in place", () -> c.swingInPlace, v -> c.swingInPlace = v));
      this.rows.add(new Toggle("No swing animation", () -> c.noSwing, v -> c.noSwing = v));
      this.rows.add(new Toggle("No re-equip animation", () -> c.noReequipReset, v -> c.noReequipReset = v));
      this.rows.add(new Toggle("Disable hand sway", () -> c.noHandMovement, v -> c.noHandMovement = v));
      this.rows.add(new Header("Sword blocking"));
      this.rows.add(new Toggle("1.8 sword block (hold right-click)", () -> c.swordBlock, v -> c.swordBlock = v));
      this.rows.add(new Toggle("Block pose in third person", () -> c.swordBlockThirdPerson, v -> c.swordBlockThirdPerson = v));
      this.rows.add(new Header("Third person"));
      this.rows.add(new Toggle("Apply in third person", () -> c.thirdPerson, v -> c.thirdPerson = v));
      this.rows.add(new Toggle("Apply to other players", () -> c.otherPlayers, v -> c.otherPlayers = v));
   }

   @Override
   protected boolean canReset() {
      return true;
   }

   @Override
   protected boolean reset() {
      ItemAnimationsConfig c = ItemAnimationsConfig.get();
      ItemAnimationsConfig d = new ItemAnimationsConfig();
      c.x = d.x;
      c.y = d.y;
      c.z = d.z;
      c.yaw = d.yaw;
      c.pitch = d.pitch;
      c.roll = d.roll;
      c.scale = d.scale;
      c.swingSpeed = d.swingSpeed;
      c.ignoreEffects = d.ignoreEffects;
      c.thirdPerson = d.thirdPerson;
      c.otherPlayers = d.otherPlayers;
      c.noReequipReset = d.noReequipReset;
      c.swingInPlace = d.swingInPlace;
      c.noSwing = d.noSwing;
      c.noHandMovement = d.noHandMovement;
      c.swordBlock = d.swordBlock;
      c.swordBlockThirdPerson = d.swordBlockThirdPerson;
      return true;
   }

   @Override
   protected void save() {
      ItemAnimationsConfig.get().save();
   }
}
