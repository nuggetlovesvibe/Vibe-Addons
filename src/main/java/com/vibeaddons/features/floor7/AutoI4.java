package com.vibeaddons.features.floor7;

import com.vibeaddons.core.Category;
import com.vibeaddons.core.Feature;
import com.vibeaddons.core.JsonConfig;
import com.vibeaddons.core.ui.VibeScreen;
import com.vibeaddons.core.util.Chat;
import com.vibeaddons.core.util.ChatBus;
import com.vibeaddons.core.util.Dungeon;
import com.vibeaddons.core.util.F7;
import com.vibeaddons.core.util.ItemData;
import com.vibeaddons.core.util.Skyblock;
import com.vibeaddons.core.util.Ticks;
import java.util.ArrayDeque;
import java.util.Deque;
import java.util.List;
import java.util.Locale;
import java.util.Set;
import java.util.function.Predicate;
import java.util.regex.Matcher;
import java.util.regex.Pattern;
import net.fabricmc.fabric.api.client.event.lifecycle.v1.ClientTickEvents;
import net.fabricmc.fabric.api.client.rendering.v1.level.LevelRenderEvents;
import net.minecraft.client.KeyMapping;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.client.gui.screens.inventory.AbstractContainerScreen;
import net.minecraft.client.player.LocalPlayer;
import net.minecraft.core.BlockPos;
import net.minecraft.util.Mth;
import net.minecraft.world.inventory.ContainerInput;
import net.minecraft.world.inventory.Slot;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.Vec3;

/**
 * Fully automated I4, ported from NoammAddons' AutoI4 (https://github.com/Noamm9/NoammAddons, CC0): aims and shoots
 * the emeralds (plus a predicted next one), rod/mask swaps, leaps out when done, and optionally prefires Last Breath
 * at Goldor. Turns your camera and clicks for you, so it may be bannable. Off by default.
 */
public final class AutoI4 extends Feature {
   public static final AutoI4 INSTANCE = new AutoI4();
   private static final String GOLDOR_START = "[BOSS] Goldor: Who dares trespass into my domain?";
   private static final String STORM_DEATH = "[BOSS] Storm: I should have known that I stood no chance.";
   private static final Pattern MELODY = Pattern.compile("^Party > (?:\\[[^]]+]\\s)?(\\w+):.*?(?:[0-3]/[34]|\\d{1,3}%)");
   private static final Set<String> LAST_BREATH = Set.of("LAST_BREATH", "STARRED_LAST_BREATH");
   private static final Set<String> TERMINATORS = Set.of("TERMINATOR", "STARRED_TERMINATOR");
   private static final Set<String> ROD_BLACKLIST = Set.of("SOUL_WHIP", "FLAMING_FLAY", "GRAPPLING_HOOK");
   private static final Vec3 DEBUFF_AIM = new Vec3(91.5, 117.5, 42.5);
   private static final Vec3 BOARD_CENTER = Vec3.atCenterOf(I4Solver.DEV_BLOCKS.get(4));
   private static final int GOLDOR_START_TICKS = 64;
   private static final int LB_TICK = 14;
   static final String[] CLASSES = {"Tank", "Mage", "Healer", "Archer"};
   static final String[] ORDERS = {"Rod first", "Mask first"};

   /** A smooth turn toward a point, then optionally a click. */
   private record Aim(BlockPos block, Vec3 at, float fromYaw, float fromPitch, float toYaw, float toPitch, long start, long ms, boolean click) {
   }

   private final Deque<BlockPos> shots = new ArrayDeque<>();
   private Aim aim;
   private BlockPos active;
   private long lastAttempt;
   private int goldorTick = -1;
   private int debuffTick = -1;
   private boolean holdingUse;
   private boolean rodDone;
   private boolean maskDone;
   private boolean leaped;
   private String melodyName;
   private long maskUntil;
   private long leapUntil;
   private String leapTarget;
   private int screenTicks;

   private AutoI4() {
      super("autoi4", "Auto I4", "Fully automated F7 4th device: aims, shoots, rod/mask swaps and leaps. Turns your camera and clicks for you: may be bannable",
         Category.DUNGEONS, false);
   }

   @Override
   public String icon() {
      return "➶";
   }

   @Override
   public int iconColor() {
      return 0xFFFF6B6B;
   }

   @Override
   public Screen createSettingsScreen(Screen parent) {
      return new SettingsScreen(parent);
   }

   static Config c() {
      return Config.get();
   }

   @Override
   protected void onToggle(boolean enabled) {
      if (!enabled) {
         this.reset();
         this.goldorTick = -1;
      }
   }

   @Override
   public void init() {
      Config.get();
      F7.SERVER_TICK.add(this::serverTick);
      ChatBus.listen((msg, overlay) -> {
         if (!overlay && this.isEnabled() && F7.inBoss()) {
            for (String line : F7Util.text(msg).split("\n")) {
               this.chat(line.trim());
            }
         }
      });
      // A bug in either handler skips one tick/frame instead of crashing the game.
      ClientTickEvents.END_CLIENT_TICK.register(mc -> {
         try {
            this.clientTick();
         } catch (Throwable ignored) {
         }
      });
      LevelRenderEvents.COLLECT_SUBMITS.register(ctx -> {
         try {
            this.stepAim();
         } catch (Throwable ignored) {
         }
      });
   }

   // ---------------------------------------------------------------- events

   private void chat(String msg) {
      Matcher m = MELODY.matcher(msg);
      if (m.find() && !m.group(1).equals(F7Util.self())) {
         this.melodyName = m.group(1);
      }
      if (msg.equals(STORM_DEATH) && c().debuff) {
         this.debuffTick = 0;
      } else if (msg.equals(GOLDOR_START)) {
         this.resetDebuff();
         if (I4Solver.onDev()) {
            this.holdTerm();
         }
         this.goldorTick = 0;
      }
   }

   /** The device's done (your own "completed a device!" or the stand turning Active). */
   void onComplete() {
      if (!this.isEnabled() || !c().leap || this.goldorTick < 0 || !I4Solver.onDev()) {
         return;
      }
      this.goldorTick = -1;
      Ticks.later(4, this::leap);
   }

   /** An I4 board block changed (called by {@link I4Solver} before the change applies). */
   void onBoard(BlockPos pos, BlockState old, BlockState now) {
      if (!this.isEnabled() || !F7.inBoss()) {
         return;
      }
      if (!I4Solver.onDev()) {
         this.reset();
         return;
      }
      if (old != null && old.is(Blocks.EMERALD_BLOCK) && !now.is(Blocks.EMERALD_BLOCK)) {
         if (pos.equals(this.active)) {
            this.active = null;
         }
         return;
      }
      LocalPlayer p = Minecraft.getInstance().player;
      if (p == null || !now.is(Blocks.EMERALD_BLOCK) || !(p.getMainHandItem().is(Items.BOW) || p.getMainHandItem().is(Items.FISHING_ROD))) {
         return;
      }
      this.active = pos;
      this.lastAttempt = F7.serverTicks();
      if (c().rotationMs <= 0) {
         return;
      }
      Ticks.later(1, () -> {
         this.shots.clear();
         this.shots.add(pos);
         if (c().predict) {
            BlockPos next = I4Solver.INSTANCE.prediction;
            if (next == null) {
               next = I4Solver.INSTANCE.predict(pos, Set.of());
            }
            if (next != null) {
               this.shots.add(next);
            }
         }
         if (this.aim == null || !this.aim.click()) {
            this.nextShot();
         }
      });
   }

   private void serverTick() {
      if (!this.isEnabled()) {
         return;
      }
      LocalPlayer p = Minecraft.getInstance().player;
      if (p == null) {
         return;
      }
      if (this.debuffTick >= 0) {
         this.debuffStep(p);
      }
      // Watchdog: re-shoot an emerald that's been up a second without a hit.
      if (this.active != null && this.aim == null && c().rotationMs > 0 && I4Solver.onDev() && F7.serverTicks() - this.lastAttempt >= 20) {
         var lvl = Minecraft.getInstance().level;
         if (lvl != null && lvl.getBlockState(this.active).is(Blocks.EMERALD_BLOCK)) {
            this.lastAttempt = F7.serverTicks();
            this.shots.clear();
            this.shots.add(this.active);
            this.nextShot();
         }
      }
      if (this.goldorTick < 0) {
         return;
      }
      int t = ++this.goldorTick;
      if (t > 600) {
         this.goldorTick = -1;
         return;
      }
      if (!I4Solver.onDev()) {
         return;
      }
      Config c = c();
      if (t == 70 || t == 140) {
         boolean rodFirst = c.order == 0;
         if (rodFirst ? !this.tryRod() : !this.tryMask()) {
            if (rodFirst) {
               this.tryMask();
            } else {
               this.tryRod();
            }
         }
      } else if (t == 203 && c.leap) {
         this.goldorTick = -1;
         Ticks.later(4, this::leap);
      }
   }

   private void clientTick() {
      Minecraft mc = Minecraft.getInstance();
      if (mc.player == null || mc.level == null) {
         this.reset();
         this.goldorTick = -1;
         return;
      }
      long now = System.currentTimeMillis();
      if (now > this.maskUntil && now > this.leapUntil) {
         this.screenTicks = 0;
         return;
      }
      if (!(mc.gui.screen() instanceof AbstractContainerScreen<?> s)) {
         this.screenTicks = 0;
         return;
      }
      String title = Skyblock.strip(s.getTitle().getString()).toLowerCase(Locale.ROOT).trim();
      boolean mask = now <= this.maskUntil && title.equals("stats & equipment");
      boolean leap = now <= this.leapUntil && title.contains("spirit leap");
      if (!mask && !leap) {
         return;
      }
      // Wait for the menu to fill in.
      if (++this.screenTicks < (mask ? 7 : 3)) {
         return;
      }
      List<Slot> slots = s.getMenu().slots;
      int clicked = -1;
      if (mask) {
         this.maskUntil = 0;
         for (int i = Math.max(0, slots.size() - 36); i < slots.size(); i++) {
            String id = ItemData.id(slots.get(i).getItem());
            if (id.contains("SPIRIT_MASK") || id.contains("BONZO_MASK")) {
               clicked = i;
               break;
            }
         }
         if (clicked < 0) {
            Chat.mod("§cAuto I4: no Spirit or Bonzo mask in your inventory");
         }
      } else {
         this.leapUntil = 0;
         for (int i = 0; i < Math.max(0, slots.size() - 36); i++) {
            ItemStack st = slots.get(i).getItem();
            if (st.is(Items.PLAYER_HEAD) && Skyblock.strip(st.getHoverName().getString()).contains(this.leapTarget)) {
               clicked = i;
               break;
            }
         }
         if (clicked >= 0) {
            Chat.mod("Auto I4: leaping to §e" + this.leapTarget);
         } else {
            Chat.mod("§cAuto I4: couldn't find " + this.leapTarget + " in the leap menu");
         }
      }
      if (clicked >= 0 && mc.gameMode != null) {
         mc.gameMode.handleContainerInput(s.getMenu().containerId, clicked, 0, ContainerInput.PICKUP, mc.player);
      }
      mc.player.closeContainer();
   }

   // ---------------------------------------------------------------- shooting

   private void nextShot() {
      BlockPos pos = this.shots.poll();
      if (pos == null || !this.isEnabled()) {
         return;
      }
      BlockPos newer = this.newerEmerald(pos);
      if (newer != null) {
         this.active = newer;
         this.lastAttempt = F7.serverTicks();
         pos = newer;
      }
      I4Solver s = I4Solver.INSTANCE;
      Vec3 at = pos.equals(s.prediction) && s.predictionAim != null ? s.predictionAim
         : pos.equals(s.target) && s.targetAim != null ? s.targetAim : I4Solver.aimFor(pos, s.done);
      this.startAim(pos, at, true);
   }

   private void startAim(BlockPos block, Vec3 at, boolean click) {
      LocalPlayer p = Minecraft.getInstance().player;
      if (p == null) {
         return;
      }
      float[] r = yawPitch(p, at);
      float toYaw = p.getYRot() + Mth.wrapDegrees(r[0] - p.getYRot());
      this.aim = new Aim(block, at, p.getYRot(), p.getXRot(), toYaw, r[1], System.currentTimeMillis(), Math.max(0, c().rotationMs), click);
      this.stepAim();
   }

   /** Moves the camera along the current aim, every frame. */
   private void stepAim() {
      Aim a = this.aim;
      LocalPlayer p = Minecraft.getInstance().player;
      if (a == null || p == null) {
         return;
      }
      if (!this.isEnabled()) {
         this.aim = null;
         return;
      }
      if (a.click() && a.block() != null) {
         BlockPos newer = this.newerEmerald(a.block());
         if (newer != null) {
            I4Solver.INSTANCE.done.add(a.block());
            this.active = newer;
            this.lastAttempt = F7.serverTicks();
            this.aim = null;
            this.shots.addFirst(newer);
            this.nextShot();
            return;
         }
      }
      double progress = a.ms() <= 0 ? 1.0 : Math.min(1.0, (System.currentTimeMillis() - a.start()) / (double)a.ms());
      float e = (float)easeInOutCubic(progress);
      rotate(p, Mth.lerp(e, a.fromYaw(), a.toYaw()), Mth.lerp(e, a.fromPitch(), a.toPitch()));
      if (progress >= 1.0) {
         this.aim = null;
         if (a.click()) {
            Ticks.later(1, () -> {
               if (this.isEnabled()) {
                  KeyMapping.click(Minecraft.getInstance().options.keyUse.key);
               }
               this.nextShot();
            });
         }
      }
   }

   /** Another lit emerald that isn't the one being aimed at (Hypixel moved on). */
   private BlockPos newerEmerald(BlockPos exclude) {
      var lvl = Minecraft.getInstance().level;
      if (lvl == null) {
         return null;
      }
      for (BlockPos b : I4Solver.DEV_BLOCKS) {
         if (!b.equals(exclude) && !b.equals(this.active) && !I4Solver.INSTANCE.done.contains(b) && lvl.getBlockState(b).is(Blocks.EMERALD_BLOCK)) {
            return b;
         }
      }
      return null;
   }

   private static double easeInOutCubic(double t) {
      return t < 0.5 ? 4 * t * t * t : 1 - Math.pow(-2 * t + 2, 3) / 2;
   }

   private static float[] yawPitch(LocalPlayer p, Vec3 to) {
      Vec3 d = to.subtract(p.getEyePosition());
      float yaw = (float)(Mth.atan2(d.z, d.x) * 180.0 / Math.PI) - 90.0F;
      float pitch = (float)(-Math.atan2(d.y, Math.sqrt(d.x * d.x + d.z * d.z)) * 180.0 / Math.PI);
      return new float[]{yaw, pitch};
   }

   /** Sets the camera, snapped to the mouse sensitivity step like a real mouse movement. */
   private static void rotate(LocalPlayer p, float yaw, float pitch) {
      double f = Minecraft.getInstance().options.sensitivity().get() * 0.6 + 0.2;
      float gcd = (float)(f * f * f * 1.2);
      float dy = yaw - p.getYRot();
      float dp = pitch - p.getXRot();
      if (gcd > 0) {
         dy -= dy % gcd;
         dp -= dp % gcd;
      }
      float y = p.getYRot() + dy;
      float x = Mth.clamp(p.getXRot() + dp, -90.0F, 90.0F);
      p.setYRot(y);
      p.setXRot(x);
      p.setYHeadRot(y);
      p.setYBodyRot(y);
   }

   // ---------------------------------------------------------------- actions

   private static int hotbar(LocalPlayer p, Predicate<ItemStack> test) {
      for (int i = 0; i < 9; i++) {
         ItemStack s = p.getInventory().getItem(i);
         if (!s.isEmpty() && test.test(s)) {
            return i;
         }
      }
      return -1;
   }

   private void holdTerm() {
      LocalPlayer p = Minecraft.getInstance().player;
      if (p != null) {
         int slot = hotbar(p, s -> TERMINATORS.contains(ItemData.id(s)));
         if (slot >= 0) {
            p.getInventory().setSelectedSlot(slot);
         }
      }
   }

   /** Rod swap once: right click a fishing rod and swap back. Returns whether it's handled (done or off). */
   private boolean tryRod() {
      if (!c().rod || this.rodDone) {
         return false;
      }
      this.rodDone = true;
      LocalPlayer p = Minecraft.getInstance().player;
      int slot = p == null ? -1 : hotbar(p, s -> s.is(Items.FISHING_ROD) && !ROD_BLACKLIST.contains(ItemData.id(s)));
      if (slot < 0) {
         Chat.mod("§cAuto I4: no fishing rod in your hotbar");
         return true;
      }
      int prev = p.getInventory().getSelectedSlot();
      boolean hold = Minecraft.getInstance().options.keyUse.isDown();
      p.getInventory().setSelectedSlot(slot);
      Ticks.later(2, () -> KeyMapping.click(Minecraft.getInstance().options.keyUse.key));
      Ticks.later(4, () -> {
         LocalPlayer pl = Minecraft.getInstance().player;
         if (pl != null) {
            pl.getInventory().setSelectedSlot(prev);
         }
         Minecraft.getInstance().options.keyUse.setDown(hold);
      });
      return true;
   }

   /** Mask swap once, through /stats (Stats & Equipment). */
   private boolean tryMask() {
      if (!c().mask || this.maskDone) {
         return false;
      }
      this.maskDone = true;
      this.maskUntil = System.currentTimeMillis() + 5000L;
      Chat.command("stats");
      return true;
   }

   private void leap() {
      if (!this.isEnabled() || this.leaped) {
         return;
      }
      LocalPlayer p = Minecraft.getInstance().player;
      if (p == null || !p.isAlive()) {
         return;
      }
      this.leaped = true;
      Config c = c();
      String self = F7Util.self();
      List<Dungeon.Teammate> alive = Dungeon.teammates().stream().filter(t -> !t.dead() && !t.name().equals(self)).toList();
      String target = null;
      if (c.leapToMelody && this.melodyName != null) {
         for (Dungeon.Teammate t : alive) {
            if (t.name().equals(this.melodyName)) {
               target = t.name();
            }
         }
      }
      if (target == null) {
         target = byClass(alive, CLASSES[Mth.clamp(c.leapClass, 0, CLASSES.length - 1)]);
      }
      for (int i = 0; target == null && i < CLASSES.length; i++) {
         target = byClass(alive, CLASSES[i]);
      }
      if (target == null) {
         Chat.mod("§cAuto I4: no one alive to leap to");
         return;
      }
      int slot = hotbar(p, s -> "INFINITE_SPIRIT_LEAP".equals(ItemData.id(s)));
      if (slot < 0) {
         slot = hotbar(p, s -> "SPIRIT_LEAP".equals(ItemData.id(s)));
      }
      if (slot < 0) {
         Chat.mod("§cAuto I4: no Spirit Leap in your hotbar");
         return;
      }
      this.leapTarget = target;
      boolean swap = p.getInventory().getSelectedSlot() != slot;
      p.getInventory().setSelectedSlot(slot);
      Ticks.later(swap ? 2 : 0, () -> {
         this.leapUntil = System.currentTimeMillis() + 5000L;
         KeyMapping.click(Minecraft.getInstance().options.keyUse.key);
      });
   }

   private static String byClass(List<Dungeon.Teammate> team, String clazz) {
      for (Dungeon.Teammate t : team) {
         if (t.clazz().equalsIgnoreCase(clazz)) {
            return t.name();
         }
      }
      return null;
   }

   private void debuffStep(LocalPlayer p) {
      Minecraft mc = Minecraft.getInstance();
      if (!I4Solver.onDev() && this.debuffTick > 10) {
         this.resetDebuff();
         return;
      }
      int release = GOLDOR_START_TICKS - c().releaseTick;
      int t = ++this.debuffTick;
      if (t == LB_TICK) {
         int slot = hotbar(p, s -> LAST_BREATH.contains(ItemData.id(s)));
         if (slot < 0) {
            Chat.mod("§cAuto I4: no Last Breath in your hotbar, debuff cancelled");
            this.resetDebuff();
            return;
         }
         p.getInventory().setSelectedSlot(slot);
         mc.options.keyUse.setDown(true);
         this.holdingUse = true;
         this.startAim(null, DEBUFF_AIM, false);
      } else if (t == release) {
         mc.options.keyUse.setDown(false);
         this.holdingUse = false;
      } else if (t == release + 2) {
         if (p.isUsingItem()) {
            this.debuffTick--;
            return;
         }
         this.holdTerm();
         this.startAim(null, BOARD_CENTER, false);
      }
      if (t > LB_TICK && t < release) {
         mc.options.keyUse.setDown(true);
      }
      if (t > GOLDOR_START_TICKS + 10) {
         this.resetDebuff();
      }
   }

   private void resetDebuff() {
      this.debuffTick = -1;
      if (this.holdingUse) {
         this.holdingUse = false;
         Minecraft.getInstance().options.keyUse.setDown(false);
      }
   }

   private void reset() {
      this.shots.clear();
      this.aim = null;
      this.active = null;
      this.lastAttempt = 0;
      this.rodDone = false;
      this.maskDone = false;
      this.leaped = false;
      this.melodyName = null;
      this.resetDebuff();
   }

   public static final class Config {
      private static Config instance;
      public int rotationMs = 170;
      public boolean predict = true;
      public boolean rod = true;
      public boolean mask = true;
      public int order = 0;
      public boolean leap = true;
      public boolean leapToMelody = false;
      public int leapClass = 0;
      public boolean debuff = false;
      public int releaseTick = 5;

      public static Config get() {
         if (instance == null) {
            instance = JsonConfig.load("autoi4", Config.class, Config::new);
         }
         return instance;
      }

      public void save() {
         JsonConfig.save("autoi4", this);
      }
   }

   static final class SettingsScreen extends VibeScreen {
      SettingsScreen(Screen parent) {
         super("Auto I4", parent);
      }

      @Override
      protected void buildRows() {
         Config c = Config.get();
         this.rows.add(new Header("§c⚠ Turns your camera and clicks for you: may be bannable"));
         this.rows.add(new Toggle("Enabled", INSTANCE::isEnabled, INSTANCE::setEnabled));
         this.rows.add(new Header("Shooting"));
         this.rows.add(new Slider("Rotation time (0 = no auto aim)", 0, 250, 1, () -> c.rotationMs, v -> c.rotationMs = (int)v, v -> (int)v + "ms"));
         this.rows.add(new Toggle("Shoot predicted next block", () -> c.predict, v -> c.predict = v));
         this.rows.add(new Header("Actions"));
         this.rows.add(new Toggle("Auto rod swap", () -> c.rod, v -> c.rod = v));
         this.rows.add(new Toggle("Auto mask swap", () -> c.mask, v -> c.mask = v));
         this.rows.add(new Dropdown("Swap order", ORDERS, () -> c.order, v -> c.order = v));
         this.rows.add(new Toggle("Auto leap when done", () -> c.leap, v -> c.leap = v));
         this.rows.add(new Dropdown("Leap to class", CLASSES, () -> c.leapClass, v -> c.leapClass = v));
         this.rows.add(new Toggle("Leap to whoever has Melody", () -> c.leapToMelody, v -> c.leapToMelody = v));
         this.rows.add(new Header("Debuff"));
         this.rows.add(new Toggle("Auto Last Breath debuff (stand on the device when Storm dies)", () -> c.debuff, v -> c.debuff = v));
         this.rows.add(new Slider("Release ticks before Goldor", 1, 20, 1, () -> c.releaseTick, v -> c.releaseTick = (int)v, v -> (int)v + "t"));
      }

      @Override
      protected void save() {
         Config.get().save();
      }
   }
}
