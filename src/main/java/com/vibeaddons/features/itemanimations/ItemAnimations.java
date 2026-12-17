package com.vibeaddons.features.itemanimations;

import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.math.Axis;
import com.vibeaddons.core.Category;
import com.vibeaddons.core.Feature;
import java.util.HashMap;
import java.util.Map;
import net.fabricmc.fabric.api.client.event.lifecycle.v1.ClientTickEvents;
import net.minecraft.client.Camera;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.client.player.LocalPlayer;
import net.minecraft.client.renderer.entity.state.FishingHookRenderState;
import net.minecraft.core.component.DataComponents;
import net.minecraft.tags.ItemTags;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.effect.MobEffectInstance;
import net.minecraft.world.effect.MobEffectUtil;
import net.minecraft.world.effect.MobEffects;
import net.minecraft.world.entity.HumanoidArm;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.entity.projectile.FishingHook;
import net.minecraft.world.item.EmptyMapItem;
import net.minecraft.world.item.FishingRodItem;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.MapItem;
import net.minecraft.world.phys.Vec3;
import org.joml.Vector3fc;

/**
 * Item Animations: moves, rotates and scales the held item, and changes the swing.
 * Ported from quoi! 1.6.0 (module by Kyleen, quoi by jcnlk, https://github.com/jcnlk/quoi), GPL-3.0; see LICENSE-GPL-3.0.txt.
 */
public final class ItemAnimations extends Feature {
   public static final ItemAnimations INSTANCE = new ItemAnimations();

   private boolean swinging;
   private int swingTimeTick;
   private float attackAnim;
   private float prevAttackAnim;
   private final Map<Integer, float[]> thirdPersonSwings = new HashMap<>();

   private ItemAnimations() {
      super("itemanimations", "Item Animations", "Move, rotate and scale your held item and change the swing", Category.VISUAL, false);
   }

   @Override
   public String icon() {
      return "⚔";
   }

   @Override
   public int iconColor() {
      return 0xFF9AD0FF;
   }

   @Override
   public Screen createSettingsScreen(Screen parent) {
      return new ItemAnimationsScreen(parent);
   }

   @Override
   protected void onToggle(boolean enabled) {
      this.swinging = false;
      this.thirdPersonSwings.clear();
   }

   @Override
   public void init() {
      ItemAnimationsConfig.get();
      ClientTickEvents.END_CLIENT_TICK.register(mc -> {
         if (mc.player == null) {
            return;
         }
         this.prevAttackAnim = this.attackAnim;
         int total = currentSwingDuration();
         if (this.swinging) {
            this.swingTimeTick++;
            if (this.swingTimeTick * speed() >= total) {
               this.swingTimeTick = 0;
               this.swinging = false;
            }
         } else {
            this.swingTimeTick = 0;
         }
         this.attackAnim = (float)(this.swingTimeTick * speed()) / total;
      });
   }

   private static ItemAnimationsConfig c() {
      return ItemAnimationsConfig.get();
   }

   private static LocalPlayer player() {
      return Minecraft.getInstance().player;
   }

   public static boolean active() {
      return INSTANCE.isEnabled() && player() != null;
   }

   private static double speed() {
      return Math.pow(2.0, c().swingSpeed);
   }

   private static int currentSwingDuration() {
      LocalPlayer p = player();
      if (c().ignoreEffects || p == null) {
         return 6;
      }
      if (MobEffectUtil.hasDigSpeed(p)) {
         return 6 - (1 + MobEffectUtil.getDigSpeedAmplification(p));
      }
      MobEffectInstance fatigue = p.getEffect(MobEffects.MINING_FATIGUE);
      return 6 + (1 + (fatigue == null ? -1 : fatigue.getAmplifier())) * 2;
   }

   public static boolean isMap(ItemStack stack) {
      return stack != null && (stack.getItem() instanceof MapItem || stack.getItem() instanceof EmptyMapItem || stack.has(DataComponents.MAP_ID));
   }

   /** Only real vanilla sword items (wooden, stone, iron, golden, diamond, netherite...), by the #swords item tag. */
   public static boolean isSword(ItemStack stack) {
      return stack != null && !stack.isEmpty() && stack.is(ItemTags.SWORDS);
   }

   /** True while the local player holds right-click with a sword in the main hand (visual only). */
   public static boolean swordBlocking() {
      if (!active() || !c().swordBlock) {
         return false;
      }
      Minecraft mc = Minecraft.getInstance();
      LocalPlayer p = mc.player;
      if (p == null || mc.gui.screen() != null || p.isUsingItem()) {
         return false;
      }
      return useHeld(mc) && isSword(p.getMainHandItem());
   }

   /**
    * A click shorter than a frame or two would never be drawn, so every press shows for at least this long.
    * Short enough that spam clicking shows each click separately instead of one held block.
    */
   private static final long MIN_SHOW_MS = 35L;

   private static long pressedAt;

   /** Read every frame straight from the key state: blocks exactly while right-click is down, like 1.8. */
   private static boolean useHeld(Minecraft mc) {
      return mc.options.keyUse.isDown() || System.currentTimeMillis() - pressedAt < MIN_SHOW_MS;
   }

   /** The use key went down (from the input event, not the game tick). */
   public static void onUsePressed() {
      pressedAt = System.currentTimeMillis();
   }

   /** The use key went up. */
   public static void onUseReleased() {
   }

   public static boolean swordBlocking(InteractionHand hand) {
      return hand == InteractionHand.MAIN_HAND && swordBlocking();
   }

   public static boolean swordBlockingThirdPerson() {
      return c().swordBlockThirdPerson && swordBlocking();
   }

   /** The 1.8 block pose, converted to the modern first-person item transform. */
   public static void applySwordBlock(PoseStack pose, HumanoidArm arm) {
      int i = arm == HumanoidArm.RIGHT ? 1 : -1;
      pose.translate(i * -0.14142136F, 0.08F, 0.14142136F);
      pose.mulPose(Axis.XP.rotationDegrees(-102.25F));
      pose.mulPose(Axis.YP.rotationDegrees(i * 13.365F));
      pose.mulPose(Axis.ZP.rotationDegrees(i * 78.05F));
   }

   public static boolean disableReequip() {
      return active() && c().noReequipReset;
   }

   public static boolean disableReequip(HumanoidArm arm) {
      return disableReequip() && !isMap(player().getItemHeldByArm(arm));
   }

   public static boolean disableHandMovement() {
      return active() && c().noHandMovement;
   }

   public static boolean disableSwingTranslation(HumanoidArm arm) {
      return active() && c().swingInPlace && !isMap(player().getItemHeldByArm(arm));
   }

   public static boolean disableSwingBob() {
      return active() && (c().swingInPlace || c().noSwing || c().swingSpeed != 0.0F);
   }

   public static void applyTransformations(PoseStack pose) {
      if (!active()) {
         return;
      }
      ItemAnimationsConfig c = c();
      pose.mulPose(Axis.XP.rotationDegrees(c.pitch));
      pose.mulPose(Axis.YP.rotationDegrees(c.yaw));
      pose.mulPose(Axis.ZP.rotationDegrees(c.roll));
      if (c.x != 0.0F || c.y != 0.0F || c.z != 0.0F) {
         pose.translate(c.x, c.y, c.z);
      }
   }

   public static void applyScale(PoseStack pose, ItemStack stack) {
      if (stack != null && stack.isEmpty() || isMap(stack) || !active()) {
         return;
      }
      float s = (float)Math.pow(2.0, c().scale);
      if (s != 1.0F) {
         pose.scale(s, s, s);
      }
   }

   public static void applyFishingRodLine(FishingHook hook, FishingHookRenderState state) {
      if (!active()) {
         return;
      }
      Minecraft mc = Minecraft.getInstance();
      Player owner = hook.getPlayerOwner();
      if (owner == null || owner != mc.player || !mc.options.getCameraType().isFirstPerson()) {
         return;
      }
      if (!(owner.getMainHandItem().getItem() instanceof FishingRodItem) && !(owner.getOffhandItem().getItem() instanceof FishingRodItem)) {
         return;
      }
      ItemAnimationsConfig c = c();
      Camera camera = mc.gameRenderer.mainCamera();
      Vector3fc left = camera.leftVector();
      Vector3fc up = camera.upVector();
      Vec3 look = owner.getLookAngle();
      state.lineOriginOffset = state.lineOriginOffset.add(
         -left.x() * c.x + up.x() * c.y + look.x * c.z,
         -left.y() * c.x + up.y() * c.y + look.y * c.z,
         -left.z() * c.x + up.z() * c.y + look.z * c.z
      );
   }

   private static boolean shouldApplyThirdPerson(int playerId) {
      LocalPlayer p = player();
      return active() && (playerId == p.getId() ? c().thirdPerson : c().otherPlayers);
   }

   public static void applyThirdPerson(PoseStack pose, int playerId, ItemStack stack) {
      if (!shouldApplyThirdPerson(playerId) || isMap(stack) || stack != null && stack.isEmpty()) {
         return;
      }
      applyTransformations(pose);
      applyScale(pose, stack);
   }

   public static float thirdPersonSwing(float current, int playerId) {
      if (!shouldApplyThirdPerson(playerId)) {
         return current;
      }
      if (c().noSwing) {
         return 0.0F;
      }
      Minecraft mc = Minecraft.getInstance();
      float pt = mc.getDeltaTracker().getGameTimeDeltaPartialTick(false);
      if (playerId == player().getId()) {
         return swingAnimation(pt);
      }
      double speed = speed();
      if (speed == 1.0) {
         INSTANCE.thirdPersonSwings.remove(playerId);
         return current;
      }
      double now = mc.level.getGameTime() + pt;
      float[] swing = INSTANCE.thirdPersonSwings.get(playerId); // {startTime, previousVanilla}
      Float existing = swing == null ? null : progress(swing, now, speed);
      float previous = swing == null ? 0.0F : swing[1];
      boolean started = current > 0.0F && (previous <= 0.0F || current < previous);
      if (started && (existing == null || existing >= 0.5F)) {
         swing = new float[]{(float)now, current};
         INSTANCE.thirdPersonSwings.put(playerId, swing);
      } else if (swing == null) {
         return current;
      }
      float p = progress(swing, now, speed);
      swing[1] = current;
      if (p >= 1.0F) {
         INSTANCE.thirdPersonSwings.remove(playerId);
         return 0.0F;
      }
      return Math.max(0.0F, Math.min(1.0F, p));
   }

   private static float progress(float[] swing, double now, double speed) {
      return (float)((now - swing[0]) * speed / currentSwingDuration());
   }

   public static float swingAnimation(float pt) {
      if (active() && c().noSwing) {
         return 0.0F;
      }
      float d = INSTANCE.attackAnim - INSTANCE.prevAttackAnim;
      if (d < 0.0F) {
         d++;
      }
      return INSTANCE.prevAttackAnim + d * pt;
   }

   /** Starts the modded swing; returns false if the current swing is too early to restart (same rule as vanilla). */
   public static boolean onSwing() {
      if (!active()) {
         return false;
      }
      if (INSTANCE.swinging && INSTANCE.swingTimeTick >= 0 && INSTANCE.swingTimeTick * speed() < currentSwingDuration() / 2) {
         return false;
      }
      INSTANCE.swingTimeTick = -1;
      INSTANCE.swinging = true;
      return true;
   }

   /**
    * True while the modded first-person swing is still on screen (including the last tick that eases it back to rest).
    * Vanilla ends its own swing after its normal length, so with a slower swing speed the renderer would drop the
    * swing pose half way through and the item flickers between the finished vanilla swing and the slowed one.
    */
   public static boolean ownSwingVisible() {
      return active() && !c().noSwing && (INSTANCE.swinging || INSTANCE.prevAttackAnim > 0.0F);
   }

   /** True while another player's slowed third-person swing is still playing. */
   public static boolean thirdPersonSwingActive(int playerId) {
      return shouldApplyThirdPerson(playerId) && INSTANCE.thirdPersonSwings.containsKey(playerId);
   }
}
