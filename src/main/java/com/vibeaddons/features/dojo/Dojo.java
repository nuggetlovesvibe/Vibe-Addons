package com.vibeaddons.features.dojo;

import com.vibeaddons.core.Category;
import com.vibeaddons.core.Feature;
import com.vibeaddons.core.JsonConfig;
import com.vibeaddons.core.render.WorldBoxes;
import com.vibeaddons.core.ui.VibeScreen;
import com.vibeaddons.core.util.PacketHooks;
import com.vibeaddons.core.util.Skyblock;
import java.util.ArrayDeque;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.HashSet;
import java.util.Iterator;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;
import net.fabricmc.fabric.api.client.event.lifecycle.v1.ClientTickEvents;
import net.fabricmc.fabric.api.client.rendering.v1.level.LevelRenderContext;
import net.fabricmc.fabric.api.client.rendering.v1.level.LevelRenderEvents;
import net.fabricmc.fabric.api.event.player.AttackEntityCallback;
import net.minecraft.client.Minecraft;
import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.client.player.LocalPlayer;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.core.BlockPos;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.network.protocol.game.ClientboundBlockUpdatePacket;
import net.minecraft.network.protocol.game.ClientboundLevelParticlesPacket;
import net.minecraft.network.protocol.game.ClientboundSystemChatPacket;
import net.minecraft.network.protocol.game.ClientboundSectionBlocksUpdatePacket;
import net.minecraft.util.Mth;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.EquipmentSlot;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.decoration.ArmorStand;
import net.minecraft.world.entity.monster.skeleton.WitherSkeleton;
import net.minecraft.world.entity.monster.zombie.Zombie;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.ClipContext;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.HitResult;
import net.minecraft.world.phys.Vec3;

/**
 * Dojo helpers for the Crimson Isle Dojo, one per test (Force, Discipline, Mastery, Swiftness, Control, Tenacity). The
 * test is read from the "Test of X OBJECTIVES" chat packet and cleared on "Your Rank:" / "CHALLENGE COMPLETED|FAILED"; /vibe dojodebug dumps state. Port of quoi!'s Dojo (jcnlk), GPL-3.0:
 * see LICENSE-GPL-3.0.txt. Swiftness shows the path; quoi!'s auto-walk isn't ported.
 */
public final class Dojo extends Feature {
   public static final Dojo INSTANCE = new Dojo();
   static final Vec3 CENTRE = new Vec3(-207.0, 99.0, -598.0);
   private static final BlockPos CENTRE_BLOCK = BlockPos.containing(CENTRE);
   private static final Map<Item, Item> SWORD_HELMET = Map.of(Items.WOODEN_SWORD, Items.LEATHER_HELMET, Items.IRON_SWORD,
      Items.IRON_HELMET, Items.GOLDEN_SWORD, Items.GOLDEN_HELMET, Items.DIAMOND_SWORD, Items.DIAMOND_HELMET);
   private static final java.util.regex.Pattern TEST_OF = java.util.regex.Pattern.compile("TEST OF (\\w+)");
   private static final ArrayDeque<String> RECENT_CHAT = new ArrayDeque<>();
   private static final int[] MASTERY_COLORS = {0xFFFF5555, 0xFFFFAA00, 0xFFFFFF55, 0xFF55FF55};

   enum Test { NONE, FORCE, STAMINA, MASTERY, DISCIPLINE, SWIFTNESS, CONTROL, TENACITY }

   private Test test = Test.NONE;
   private ClientLevel lastLevel;
   /** Mastery: lime wool → time it turns red. */
   private final Map<BlockPos, Long> mastery = new LinkedHashMap<>();
   private BlockPos masteryTarget;
   private boolean drawing;
   /** Swiftness: lime wool in the order it lit up. */
   private final ArrayDeque<BlockPos> swift = new ArrayDeque<>();
   /** Control: target and its predicted offset. */
   private WitherSkeleton controlTarget;
   private Vec3 controlOffset = Vec3.ZERO;
   /** Tenacity: fireball armor stands by id. */
   private final Map<Integer, Fireball> fireballs = new HashMap<>();
   /** Force / Discipline: mobs to draw this frame, refreshed each tick. */
   private final List<LivingEntity> marked = new ArrayList<>();

   private static final class Fireball {
      final ArmorStand stand;
      final Vec3 spawn;
      Vec3 offset = Vec3.ZERO;
      Vec3 start;
      Vec3 end;
      final Set<BlockPos> floor = new HashSet<>();

      Fireball(ArmorStand stand) {
         this.stand = stand;
         this.spawn = stand.position();
      }
   }

   private Dojo() {
      super("dojo", "Dojo", "Helpers for every Dojo test: highlights, blocked wrong hits, auto swap and aim", Category.COMBAT, false);
   }

   @Override
   public String icon() {
      return "☯";
   }

   @Override
   public int iconColor() {
      return 0xFFFF5555;
   }

   @Override
   public Screen createSettingsScreen(Screen parent) {
      return new SettingsScreen(parent);
   }

   static Config c() {
      return Config.get();
   }

   private void reset() {
      this.mastery.clear();
      this.swift.clear();
      this.fireballs.clear();
      this.marked.clear();
      this.controlTarget = null;
      this.masteryTarget = null;
      if (this.drawing) {
         Minecraft.getInstance().options.keyUse.setDown(false);
         this.drawing = false;
      }
   }

   private boolean active(Test t) {
      Minecraft mc = Minecraft.getInstance();
      return this.isEnabled() && this.test == t && mc.player != null && mc.player.position().distanceToSqr(CENTRE) < 60 * 60;
   }

   @Override
   protected void onToggle(boolean enabled) {
      this.reset();
   }

   @Override
   public void init() {
      Config.get();
      // Read from the packet so chat filters (ours or another mod's) can't hide the start/end lines from us.
      // No island check: the sidebar shows "⏣ Dojo" there, not "Crimson Isle"; active() checks distance instead.
      PacketHooks.register(packet -> {
         if (packet instanceof ClientboundSystemChatPacket p && !p.overlay()) {
            try {
               this.onChat(Skyblock.strip(p.content().getString()));
            } catch (Throwable ignored) {
            }
         }
         return false;
      });
      // Start of tick: the attack key is handled later this same tick, so the sword is already swapped when the hit goes out.
      ClientTickEvents.START_CLIENT_TICK.register(mc -> {
         try {
            this.lookSwap(mc);
         } catch (Throwable ignored) {
         }
      });
      ClientTickEvents.END_CLIENT_TICK.register(mc -> {
         try {
            this.tick(mc);
         } catch (Throwable t) {
            this.reset();
         }
      });
      LevelRenderEvents.COLLECT_SUBMITS.register(ctx -> {
         try {
            this.render(ctx);
         } catch (Throwable ignored) {
         }
      });
      AttackEntityCallback.EVENT.register((player, level, hand, entity, hit) -> {
         if (!level.isClientSide() || !(entity instanceof Zombie z)) {
            return InteractionResult.PASS;
         }
         Config c = c();
         if (this.active(Test.FORCE) && c.forceBlock && negative(z)) {
            return InteractionResult.FAIL;
         }
         if (this.active(Test.DISCIPLINE)) {
            Item held = player.getMainHandItem().getItem();
            Item sword = swordFor(z);
            if (sword == null || held == sword) {
               return InteractionResult.PASS;
            }
            if (c.disciplineSwap) {
               for (int i = 0; i < 9; i++) {
                  if (player.getInventory().getItem(i).is(sword)) {
                     // The new slot is sent to the server before the hit goes out.
                     player.getInventory().setSelectedSlot(i);
                     return InteractionResult.PASS;
                  }
               }
            }
            if (c.disciplineBlock && SWORD_HELMET.containsKey(held)) {
               return InteractionResult.FAIL;
            }
         }
         return InteractionResult.PASS;
      });
      PacketHooks.register(packet -> {
         if (!this.isEnabled() || this.test == Test.NONE) {
            return false;
         }
         if (packet instanceof ClientboundBlockUpdatePacket p) {
            this.onBlock(p.getPos(), p.getBlockState());
         } else if (packet instanceof ClientboundSectionBlocksUpdatePacket p) {
            p.runUpdates((pos, state) -> this.onBlock(pos.immutable(), state));
         } else if (packet instanceof ClientboundLevelParticlesPacket p && this.test == Test.TENACITY) {
            //#if MC >= 26.3
            //$$ var type = p.particle().getType();
            //$$ Vec3 at = new Vec3(p.x(), p.y(), p.z());
            //#else
            var type = p.getParticle().getType();
            Vec3 at = new Vec3(p.getX(), p.getY(), p.getZ());
            //#endif
            if (type == ParticleTypes.FLAME) {
               this.onFlame(at);
            }
         }
         return false;
      });
   }

   private void onChat(String s) {
      if (!s.contains("OBJECTIVES") && !s.contains("Your Rank:") && !s.contains("CHALLENGE ")) {
         return;
      }
      synchronized (RECENT_CHAT) {
         RECENT_CHAT.addLast(s.replace('\n', '|'));
         while (RECENT_CHAT.size() > 6) {
            RECENT_CHAT.removeFirst();
         }
      }
      if (!this.isEnabled()) {
         return;
      }
      if (s.contains("Your Rank:") || s.contains("CHALLENGE COMPLETED") || s.contains("CHALLENGE FAILED")) {
         this.test = Test.NONE;
         this.reset();
         return;
      }
      String up = s.toUpperCase(java.util.Locale.ROOT);
      Test found = Test.NONE;
      java.util.regex.Matcher m = TEST_OF.matcher(up);
      if (m.find()) {
         try {
            found = Test.valueOf(m.group(1));
         } catch (IllegalArgumentException ignored) {
         }
      }
      if (found == Test.NONE) {
         for (Test t : Test.values()) {
            if (t != Test.NONE && up.contains(t.name())) {
               found = t;
               break;
            }
         }
      }
      if (found != Test.NONE) {
         this.test = found;
         this.reset();
      }
   }

   /** The mob's name tag: its own custom name, or the name of the armor stand floating over it. Stripped, or "". */
   private static String tag(LivingEntity e) {
      if (e.hasCustomName() && e.getCustomName() != null) {
         return Skyblock.strip(e.getCustomName().getString());
      }
      if (e.level() == null) {
         return "";
      }
      AABB above = new AABB(e.getX() - 0.6, e.getY(), e.getZ() - 0.6, e.getX() + 0.6, e.getY() + 3.2, e.getZ() + 0.6);
      String best = "";
      double bestD = Double.MAX_VALUE;
      for (ArmorStand s : e.level().getEntitiesOfClass(ArmorStand.class, above, ArmorStand::hasCustomName)) {
         double d = s.distanceToSqr(e);
         if (d < bestD && s.getCustomName() != null) {
            bestD = d;
            best = Skyblock.strip(s.getCustomName().getString());
         }
      }
      return best;
   }

   /** Force: a zombie worth minus points (leather helmet, or a "-" in its tag). */
   private static boolean negative(LivingEntity z) {
      return helmet(z) == Items.LEATHER_HELMET || tag(z).contains("-");
   }

   /** Discipline: hold the right sword for the zombie under the crosshair before the click lands. */
   private void lookSwap(Minecraft mc) {
      if (!c().disciplineSwap || !this.active(Test.DISCIPLINE) || mc.level == null || mc.gui.screen() != null) {
         return;
      }
      LocalPlayer p = mc.player;
      Vec3 eye = p.getEyePosition();
      Vec3 end = eye.add(p.getViewVector(1.0F).scale(8.0));
      HitResult block = mc.level.clip(new ClipContext(eye, end, ClipContext.Block.COLLIDER, ClipContext.Fluid.NONE, p));
      double max = block.getType() == HitResult.Type.MISS ? 64.0 : eye.distanceToSqr(block.getLocation());
      Zombie best = null;
      for (Zombie z : mc.level.getEntitiesOfClass(Zombie.class, new AABB(eye, end).inflate(1.0), Zombie::isAlive)) {
         var at = z.getBoundingBox().inflate(0.3).clip(eye, end);
         if (at.isPresent() && eye.distanceToSqr(at.get()) < max) {
            max = eye.distanceToSqr(at.get());
            best = z;
         }
      }
      Item sword = best == null ? null : swordFor(best);
      if (sword == null || p.getMainHandItem().is(sword)) {
         return;
      }
      for (int i = 0; i < 9; i++) {
         if (p.getInventory().getItem(i).is(sword)) {
            p.getInventory().setSelectedSlot(i);
            return;
         }
      }
   }

   /** Discipline: the sword this zombie needs, from its helmet or the last word of its tag (Wood/Iron/Gold/Diamond). */
   private static Item swordFor(LivingEntity z) {
      Item helmet = helmet(z);
      for (Map.Entry<Item, Item> e : SWORD_HELMET.entrySet()) {
         if (e.getValue() == helmet) {
            return e.getKey();
         }
      }
      String t = tag(z).trim();
      String last = t.substring(t.lastIndexOf(' ') + 1).toLowerCase(java.util.Locale.ROOT);
      return switch (last) {
         case "wood", "wooden" -> Items.WOODEN_SWORD;
         case "iron" -> Items.IRON_SWORD;
         case "gold", "golden" -> Items.GOLDEN_SWORD;
         case "diamond" -> Items.DIAMOND_SWORD;
         default -> null;
      };
   }

   /** /vibe dojodebug: what the Dojo helpers see. */
   public static void dump() {
      Minecraft mc = Minecraft.getInstance();
      Dojo d = INSTANCE;
      if (mc.player == null || mc.level == null) {
         return;
      }
      com.vibeaddons.core.util.Chat.mod("§eDojo: enabled=" + d.isEnabled() + " test=" + d.test + " dist="
         + Math.round(Math.sqrt(mc.player.position().distanceToSqr(CENTRE))) + " area=\"" + Skyblock.area() + "\"");
      synchronized (RECENT_CHAT) {
         for (String s : RECENT_CHAT) {
            com.vibeaddons.core.util.Chat.mod("§7chat: " + s);
         }
      }
      AABB box = new AABB(CENTRE, CENTRE).inflate(25.0);
      int n = 0;
      for (LivingEntity e : mc.level.getEntitiesOfClass(LivingEntity.class, box, e -> e instanceof Zombie || e instanceof WitherSkeleton)) {
         if (n++ >= 8) {
            break;
         }
         Item sword = swordFor(e);
         com.vibeaddons.core.util.Chat.mod("§7" + e.getType().toShortString() + " helmet=" + helmet(e) + " tag=\"" + tag(e) + "\" neg="
            + negative(e) + " sword=" + sword);
      }
      com.vibeaddons.core.util.Chat.mod("§7stands=" + mc.level.getEntitiesOfClass(ArmorStand.class, box, Entity::isAlive).size()
         + " fireballs=" + d.fireballs.size() + " wool(mastery)=" + d.mastery.size() + " wool(swift)=" + d.swift.size()
         + " marked=" + d.marked.size() + " control=" + (d.controlTarget != null));
   }

   private static Item helmet(LivingEntity e) {
      return e.getItemBySlot(EquipmentSlot.HEAD).getItem();
   }

   private void onBlock(BlockPos pos, BlockState state) {
      Minecraft mc = Minecraft.getInstance();
      if (mc.player == null || pos.distToCenterSqr(CENTRE) > 40 * 40) {
         return;
      }
      boolean lime = state.is(Blocks.WOOL.lime());
      if (this.test == Test.MASTERY) {
         if (lime && mc.player.blockPosition().distSqr(pos) <= 400) {
            this.mastery.put(pos, System.currentTimeMillis() + 6500L);
         } else if (!lime && !state.is(Blocks.WOOL.yellow()) && !state.is(Blocks.WOOL.orange()) && !state.is(Blocks.WOOL.red())) {
            this.mastery.remove(pos);
         }
      } else if (this.test == Test.SWIFTNESS) {
         if (lime && !pos.equals(CENTRE_BLOCK) && !this.swift.contains(pos)) {
            this.swift.add(pos);
         } else if (!lime) {
            this.swift.remove(pos);
         }
      }
   }

   private void onFlame(Vec3 at) {
      Fireball near = null;
      double best = 50.0;
      for (Fireball f : this.fireballs.values()) {
         double d = f.stand.position().distanceTo(at);
         if (d < best) {
            best = d;
            near = f;
         }
      }
      if (near != null && near.end == null) {
         near.offset = at.subtract(near.stand.position());
      }
   }

   private void tick(Minecraft mc) {
      if (mc.level != this.lastLevel) {
         this.lastLevel = mc.level;
         this.test = Test.NONE;
         this.reset();
      }
      this.marked.clear();
      if (!this.isEnabled() || this.test == Test.NONE || mc.player == null || mc.level == null) {
         return;
      }
      Config c = c();
      LocalPlayer p = mc.player;
      switch (this.test) {
         case FORCE -> {
            if (c.forceHighlight && this.active(Test.FORCE)) {
               this.marked.addAll(mc.level.getEntitiesOfClass(Zombie.class, new AABB(CENTRE, CENTRE).inflate(11.0),
                  z -> z.isAlive() && negative(z)));
            }
         }
         case DISCIPLINE -> {
            Item held = p.getMainHandItem().getItem();
            if (c.disciplineHighlight && SWORD_HELMET.containsKey(held) && this.active(Test.DISCIPLINE)) {
               this.marked.addAll(mc.level.getEntitiesOfClass(Zombie.class, new AABB(CENTRE, CENTRE).inflate(16.0),
                  z -> z.isAlive() && swordFor(z) == held));
            }
         }
         case MASTERY -> this.tickMastery(mc, c);
         case CONTROL -> this.tickControl(mc, c);
         case TENACITY -> this.tickTenacity(mc);
         default -> {
         }
      }
   }

   private void tickMastery(Minecraft mc, Config c) {
      long now = System.currentTimeMillis();
      this.mastery.values().removeIf(t -> t < now);
      if (!c.masteryAuto || !this.active(Test.MASTERY) || mc.gui.screen() != null) {
         return;
      }
      LocalPlayer p = mc.player;
      if (p.isShiftKeyDown()) {
         if (this.drawing) {
            mc.options.keyUse.setDown(false);
            this.drawing = false;
         }
         return;
      }
      if (!this.drawing) {
         BlockPos next = null;
         long soonest = Long.MAX_VALUE;
         for (Map.Entry<BlockPos, Long> e : this.mastery.entrySet()) {
            if (e.getValue() < soonest) {
               soonest = e.getValue();
               next = e.getKey();
            }
         }
         if (next == null || !p.getMainHandItem().is(Items.BOW)) {
            return;
         }
         this.masteryTarget = next;
         mc.options.keyUse.setDown(true);
         this.drawing = true;
      }
      Long expires = this.masteryTarget == null ? null : this.mastery.get(this.masteryTarget);
      if (expires == null) {
         mc.options.keyUse.setDown(false);
         this.drawing = false;
         this.masteryTarget = null;
         return;
      }
      aimArrow(p, Vec3.atCenterOf(this.masteryTarget));
      if (expires - now < c.masteryOffset && p.getTicksUsingItem() >= 20) {
         mc.options.keyUse.setDown(false);
         this.drawing = false;
         this.mastery.remove(this.masteryTarget);
         this.masteryTarget = null;
      }
   }

   private void tickControl(Minecraft mc, Config c) {
      if (!this.active(Test.CONTROL)) {
         this.controlTarget = null;
         return;
      }
      List<WitherSkeleton> list = mc.level.getEntitiesOfClass(WitherSkeleton.class, new AABB(CENTRE, CENTRE).inflate(25.0),
         s -> s.isAlive() && helmet(s) != Items.REDSTONE_BLOCK && flat(s.position()) >= 64.0);
      WitherSkeleton prev = this.controlTarget;
      WitherSkeleton t = prev != null && list.contains(prev) ? prev : null;
      if (t == null) {
         for (WitherSkeleton s : list) {
            if (t == null || flat(s.position()) > flat(t.position())) {
               t = s;
            }
         }
      }
      this.controlTarget = t;
      if (t == null) {
         return;
      }
      if (t != prev) {
         this.controlOffset = Vec3.ZERO;
      } else {
         double lead = Mth.clamp(c.controlLead + (c.controlPing ? pingTicks(mc) : 0.0), 0.0, 20.0);
         Vec3 v = t.position().subtract(t.xo, t.yo, t.zo);
         this.controlOffset = new Vec3(v.x * lead, v.y, v.z * lead);
      }
      if (c.controlAim && mc.gui.screen() == null) {
         turnTo(mc.player, t.position().add(this.controlOffset).add(0.0, 1.5, 0.0), 40.0F);
      }
   }

   private void tickTenacity(Minecraft mc) {
      for (ArmorStand s : mc.level.getEntitiesOfClass(ArmorStand.class, new AABB(CENTRE, CENTRE).inflate(25.0),
            s -> s.isAlive() && !s.isCustomNameVisible())) {
         this.fireballs.computeIfAbsent(s.getId(), id -> new Fireball(s));
      }
      Iterator<Fireball> it = this.fireballs.values().iterator();
      while (it.hasNext()) {
         Fireball f = it.next();
         if (f.stand.isRemoved()) {
            it.remove();
            continue;
         }
         Vec3 pos = f.stand.position();
         if (f.end == null && !pos.equals(f.spawn)) {
            Vec3 start = f.spawn.add(f.offset);
            Vec3 dir = pos.subtract(f.spawn);
            HitResult hit = mc.level.clip(new ClipContext(start, start.add(dir.scale(100.0)), ClipContext.Block.OUTLINE,
               ClipContext.Fluid.ANY, f.stand));
            f.start = start;
            f.end = hit.getLocation();
            Vec3 path = f.end.subtract(start);
            double len = path.length();
            if (len > 0.1) {
               Vec3 step = path.scale(0.5 / len);
               Vec3 side = new Vec3(-path.z, 0.0, path.x).normalize().scale(0.5);
               Vec3 q = start;
               for (int i = 0; i < (int)(len * 2); i++) {
                  if (q.y <= 101.5) {
                     f.floor.add(BlockPos.containing(q.x, 98, q.z));
                     f.floor.add(BlockPos.containing(q.x + side.x, 98, q.z + side.z));
                     f.floor.add(BlockPos.containing(q.x - side.x, 98, q.z - side.z));
                  }
                  q = q.add(step);
               }
            }
         } else if (f.end != null) {
            // Drop the floor the fireball has already passed.
            Vec3 delta = f.end.subtract(f.start);
            Vec3 dir = delta.normalize();
            double travelled = Math.min(pos.subtract(f.start).dot(dir), delta.length());
            f.floor.removeIf(b -> Vec3.atCenterOf(b).subtract(f.start).dot(dir) < travelled - 1.5);
         }
      }
   }

   private static double flat(Vec3 v) {
      double dx = v.x - CENTRE.x;
      double dz = v.z - CENTRE.z;
      return dx * dx + dz * dz;
   }

   private static double pingTicks(Minecraft mc) {
      var conn = mc.getConnection();
      var info = conn == null || mc.player == null ? null : conn.getPlayerInfo(mc.player.getUUID());
      return info == null ? 0.0 : info.getLatency() / 50.0;
   }

   /** Turns the player toward a point, at most maxStep degrees a tick. */
   private static void turnTo(LocalPlayer p, Vec3 to, float maxStep) {
      Vec3 d = to.subtract(p.getEyePosition());
      float yaw = (float)(Mth.atan2(d.z, d.x) * 180.0 / Math.PI) - 90.0F;
      float pitch = (float)(-Math.atan2(d.y, Math.sqrt(d.x * d.x + d.z * d.z)) * 180.0 / Math.PI);
      turn(p, yaw, pitch, maxStep);
   }

   private static void turn(LocalPlayer p, float yaw, float pitch, float maxStep) {
      float dy = Mth.wrapDegrees(yaw - p.getYRot());
      float dp = pitch - p.getXRot();
      p.setYRot(p.getYRot() + Mth.clamp(dy, -maxStep, maxStep));
      p.setXRot(Mth.clamp(p.getXRot() + Mth.clamp(dp, -maxStep, maxStep), -90.0F, 90.0F));
   }

   /** Aims a fully drawn arrow (3 blocks a tick, gravity 0.05, drag 0.99) to land on the target. */
   private static void aimArrow(LocalPlayer p, Vec3 target) {
      Vec3 eye = p.getEyePosition();
      Vec3 d = target.subtract(eye);
      double flatDist = Math.sqrt(d.x * d.x + d.z * d.z);
      float yaw = (float)(Mth.atan2(d.z, d.x) * 180.0 / Math.PI) - 90.0F;
      double lo = -80.0;
      double hi = 80.0;
      // Binary search the launch angle (up = positive) whose arc reaches the target's height at its distance.
      for (int i = 0; i < 30; i++) {
         double mid = (lo + hi) / 2.0;
         if (heightAt(mid, flatDist) < d.y) {
            lo = mid;
         } else {
            hi = mid;
         }
      }
      turn(p, yaw, (float)-((lo + hi) / 2.0), 30.0F);
   }

   private static double heightAt(double angleDeg, double dist) {
      double a = Math.toRadians(angleDeg);
      double vx = Math.cos(a) * 3.0;
      double vy = Math.sin(a) * 3.0;
      double x = 0.0;
      double y = 0.0;
      for (int t = 0; t < 200 && x < dist; t++) {
         x += vx;
         y += vy;
         vx *= 0.99;
         vy = vy * 0.99 - 0.05;
      }
      return y;
   }

   private void render(LevelRenderContext ctx) {
      Minecraft mc = Minecraft.getInstance();
      if (!this.isEnabled() || this.test == Test.NONE || mc.player == null) {
         return;
      }
      Config c = c();
      float pt = mc.getDeltaTracker().getGameTimeDeltaPartialTick(false);
      Vec3 eye = ctx.levelState().cameraRenderState.pos.add(mc.player.getViewVector(pt));
      for (LivingEntity e : this.marked) {
         int col = this.test == Test.FORCE ? 0xFFFF5555 : 0xFF55FF55;
         AABB box = e.getBoundingBox().move(e.getPosition(pt).subtract(e.position()));
         WorldBoxes.filled(ctx, box, 0x44000000 | col & 0xFFFFFF, true);
         WorldBoxes.outline(ctx, box, col, 2.0F, true);
      }
      switch (this.test) {
         case MASTERY -> {
            if (!c.masteryTracers) {
               break;
            }
            List<Map.Entry<BlockPos, Long>> list = new ArrayList<>(this.mastery.entrySet());
            list.sort(Map.Entry.comparingByValue());
            for (int i = 0; i < Math.min(c.masteryAmount, list.size()); i++) {
               int col = MASTERY_COLORS[i];
               BlockPos b = list.get(i).getKey();
               WorldBoxes.outline(ctx, new AABB(b), col, 2.0F, true);
               WorldBoxes.line(ctx, eye, Vec3.atCenterOf(b), col, 2.0F, true);
            }
         }
         case SWIFTNESS -> {
            if (!c.swiftPath) {
               break;
            }
            Vec3 from = eye;
            int i = 0;
            for (BlockPos b : this.swift) {
               int col = i++ == 0 ? 0xFF55FF55 : 0xFFFFFF55;
               WorldBoxes.outline(ctx, new AABB(b), col, 2.0F, true);
               WorldBoxes.line(ctx, from, Vec3.atCenterOf(b).add(0.0, 0.5, 0.0), col, 2.0F, true);
               from = Vec3.atCenterOf(b).add(0.0, 0.5, 0.0);
            }
         }
         case CONTROL -> {
            WitherSkeleton t = this.controlTarget;
            if (c.controlHighlight && t != null && t.isAlive()) {
               AABB box = t.getBoundingBox().move(t.getPosition(pt).subtract(t.position())).move(this.controlOffset);
               WorldBoxes.outline(ctx, box, 0xFF55FF55, 2.0F, true);
            }
         }
         case TENACITY -> {
            if (!c.tenacityPaths) {
               break;
            }
            for (Fireball f : this.fireballs.values()) {
               if (f.start == null || f.end == null) {
                  continue;
               }
               WorldBoxes.line(ctx, f.start, f.end, 0xFFFF5555, 2.0F, true);
               WorldBoxes.outline(ctx, new AABB(f.end, f.end).inflate(1.5, 0.05, 1.5), 0xFFFF5555, 2.0F, true);
               for (BlockPos b : f.floor) {
                  WorldBoxes.filled(ctx, new AABB(b), 0x44FF5555, false);
               }
            }
         }
         default -> {
         }
      }
   }

   public static final class Config {
      private static Config instance;
      public boolean forceHighlight = true;
      public boolean forceBlock = true;
      public boolean disciplineHighlight = true;
      public boolean disciplineBlock = true;
      public boolean disciplineSwap = false;
      public boolean masteryTracers = true;
      public int masteryAmount = 3;
      public boolean masteryAuto = false;
      public int masteryOffset = 500;
      public boolean swiftPath = true;
      public boolean controlHighlight = true;
      public boolean controlAim = false;
      public boolean controlPing = true;
      public int controlLead = 5;
      public boolean tenacityPaths = true;

      public static Config get() {
         if (instance == null) {
            instance = JsonConfig.load("dojo", Config.class, Config::new);
         }
         return instance;
      }

      public void save() {
         JsonConfig.save("dojo", this);
      }
   }

   static final class SettingsScreen extends VibeScreen {
      SettingsScreen(Screen parent) {
         super("Dojo", parent);
      }

      @Override
      protected void buildRows() {
         Config c = Config.get();
         this.rows.add(new Toggle("Enabled", INSTANCE::isEnabled, INSTANCE::setEnabled));
         this.rows.add(new Header("Force"));
         this.rows.add(new Toggle("Highlight minus-point mobs", () -> c.forceHighlight, v -> c.forceHighlight = v));
         this.rows.add(new Toggle("Block hits on them", () -> c.forceBlock, v -> c.forceBlock = v));
         this.rows.add(new Header("Discipline"));
         this.rows.add(new Toggle("Highlight mobs for your sword", () -> c.disciplineHighlight, v -> c.disciplineHighlight = v));
         this.rows.add(new Toggle("Block wrong-sword hits", () -> c.disciplineBlock, v -> c.disciplineBlock = v));
         this.rows.add(new Toggle("Swap to the right sword on look", () -> c.disciplineSwap, v -> c.disciplineSwap = v));
         this.rows.add(new Header("Mastery"));
         this.rows.add(new Toggle("Lines to the next wool", () -> c.masteryTracers, v -> c.masteryTracers = v));
         this.rows.add(new Slider("How many", 1, 4, 1, () -> c.masteryAmount, v -> c.masteryAmount = (int)Math.round(v), v -> String.valueOf(Math.round(v))));
         this.rows.add(new Toggle("Auto shoot (sneak to pause)", () -> c.masteryAuto, v -> c.masteryAuto = v));
         this.rows.add(new Slider("Release before red", 0, 1000, 50, () -> c.masteryOffset, v -> c.masteryOffset = (int)Math.round(v), v -> Math.round(v) + "ms"));
         this.rows.add(new Header("Swiftness"));
         this.rows.add(new Toggle("Show the wool path", () -> c.swiftPath, v -> c.swiftPath = v));
         this.rows.add(new Header("Control"));
         this.rows.add(new Toggle("Highlight the real skeleton", () -> c.controlHighlight, v -> c.controlHighlight = v));
         this.rows.add(new Toggle("Auto aim", () -> c.controlAim, v -> c.controlAim = v));
         this.rows.add(new Toggle("Add ping to the lead", () -> c.controlPing, v -> c.controlPing = v));
         this.rows.add(new Slider("Lead", -10, 10, 1, () -> c.controlLead, v -> c.controlLead = (int)Math.round(v), v -> Math.round(v) + " ticks"));
         this.rows.add(new Header("Tenacity"));
         this.rows.add(new Toggle("Show fireball paths", () -> c.tenacityPaths, v -> c.tenacityPaths = v));
      }

      @Override
      protected void save() {
         Config.get().save();
      }
   }
}
