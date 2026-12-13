package com.vibeaddons.features.floor7;

import com.vibeaddons.core.Category;
import com.vibeaddons.core.Feature;
import com.vibeaddons.core.JsonConfig;
import com.vibeaddons.core.hud.Bubble;
import com.vibeaddons.core.hud.HudPos;
import com.vibeaddons.core.hud.TextHud;
import com.vibeaddons.core.render.WorldBoxes;
import com.vibeaddons.core.ui.VibeScreen;
import com.vibeaddons.core.util.Chat;
import com.vibeaddons.core.util.ChatBus;
import com.vibeaddons.core.util.F7;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import java.util.regex.Matcher;
import java.util.regex.Pattern;
import net.fabricmc.fabric.api.client.event.lifecycle.v1.ClientTickEvents;
import net.fabricmc.fabric.api.client.rendering.v1.level.LevelRenderEvents;
import net.fabricmc.fabric.api.event.player.AttackBlockCallback;
import net.fabricmc.fabric.api.event.player.UseBlockCallback;
import net.minecraft.client.Minecraft;
import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.core.BlockPos;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.ButtonBlock;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;

/**
 * Simon Says solver for the Floor 7 Goldor device, ported from NoammAddons (https://github.com/Noamm9/NoammAddons,
 * CC0): highlights the buttons in order, blocks wrong clicks, tracks the stage, and alerts when the device breaks.
 */
public final class SimonSays extends Feature {
   public static final SimonSays INSTANCE = new SimonSays();
   private static final int MAX_STAGE = 5;
   private static final Pattern DEVICE = Pattern.compile("(.+) (activated|completed) a (terminal|device|lever)! \\((\\d)/(\\d)\\)");
   private static final String START = "[BOSS] Goldor: Who dares trespass into my domain?";
   private static final BlockPos CHECK = new BlockPos(110, 120, 93);
   private static final BlockPos START_BUTTON = new BlockPos(110, 121, 91);
   private static final Vec3 CENTER = new Vec3(110.5, 121.5, 93.5);
   private static final List<BlockPos> OBSIDIAN = new ArrayList<>();
   private static final List<BlockPos> BUTTONS = new ArrayList<>();

   static {
      for (int y = 120; y <= 123; y++) {
         for (int z = 92; z <= 95; z++) {
            OBSIDIAN.add(new BlockPos(111, y, z));
            BUTTONS.add(new BlockPos(110, y, z));
         }
      }
   }

   private final List<BlockPos> solution = new ArrayList<>();
   private final Bubble bubble = new Bubble("◉", () -> c().bubble, () -> c().bubblePos);
   private boolean skipOver;
   private int sequence;
   private int stage;
   private long lastClickTick = -1;
   private boolean listening;
   private int thingsDone;
   private int breakTicks;
   private boolean canBreak;
   private boolean wasBroken;
   private long startTick;
   private ClientLevel level;

   private SimonSays() {
      super("simonsays", "Simon Says", "F7 Simon Says solver: button order, wrong click blocking, stage and break alerts", Category.DUNGEONS, false);
   }

   /** Part of {@link F7Devices}: on when that module and this device's toggle are. */
   @Override
   public boolean isEnabled() {
      return F7Devices.on(0);
   }

   @Override
   public void setEnabled(boolean enabled) {
      F7Devices.set(0, enabled);
   }

   @Override
   public String icon() {
      return "◉";
   }

   @Override
   public int iconColor() {
      return 0xFF51CF66;
   }

   @Override
   public Screen createSettingsScreen(Screen parent) {
      return new SettingsScreen(parent);
   }

   public static Config c() {
      return Config.get();
   }

   @Override
   public void init() {
      Config.get();
      this.bubble.register("Simon Says Alerts", "simonsays_bubble", this::isEnabled, () -> c().save(), "§c§lSS BROKE!", "§fThe device was reset", new HudPos(0.40F, 0.25F));
      TextHud.register("Simon Says Progress", "simonsays_progress", () -> c().progressPos, new HudPos(0.45F, 0.55F),
         () -> this.isEnabled() && c().progress, () -> c().save(), () -> c().progressBox, () -> c().opacity, preview -> {
            int s = preview ? 3 : this.stage;
            if (!preview && (F7.phase() != 3 || s <= 0)) {
               return List.of();
            }
            return List.of("§7Simon Says: " + (s >= MAX_STAGE ? "§a" : s >= 3 ? "§e" : "§c") + s + "§7/§a" + MAX_STAGE);
         });
      F7.BLOCKS.add(this::onBlock);
      F7.SERVER_TICK.add(this::serverTick);
      ClientTickEvents.END_CLIENT_TICK.register(mc -> {
         if (mc.level != this.level) {
            this.level = mc.level;
            this.resetSolver();
            this.reset();
         }
      });
      UseBlockCallback.EVENT.register((player, lvl, hand, hit) -> this.click(hit.getBlockPos()));
      AttackBlockCallback.EVENT.register((player, lvl, hand, pos, dir) -> this.click(pos));
      ChatBus.listen((msg, overlay) -> {
         if (!overlay && this.isEnabled()) {
            this.chat(F7Util.text(msg));
         }
      });
      LevelRenderEvents.COLLECT_SUBMITS.register(ctx -> {
         if (!this.isEnabled() || F7.phase() != 3 || this.solution.isEmpty()) {
            return;
         }
         Config c = c();
         ClientLevel lvl = Minecraft.getInstance().level;
         for (int i = 0; i < this.solution.size(); i++) {
            BlockPos b = this.solution.get(i).west();
            int col = i == 0 ? F7Util.argb(c.first, c.alpha) : i == 1 ? F7Util.argb(c.second, c.alpha) : F7Util.argb(c.other, c.alpha);
            BlockState st = lvl.getBlockState(b);
            double depth = (st.is(Blocks.STONE_BUTTON) && st.getValue(ButtonBlock.POWERED) ? 1.0 : 2.0) / 16.0;
            AABB box = new AABB(b.getX() + 1 - depth, b.getY() + 0.375, b.getZ() + 0.3125, b.getX() + 1.0, b.getY() + 0.625, b.getZ() + 0.6875);
            WorldBoxes.filled(ctx, box, col, c.throughWalls);
            if (c.outline) {
               WorldBoxes.outline(ctx, box, col | 0xFF000000, 2.0F, c.throughWalls);
            }
         }
         if (c.numbers) {
            for (int i = 0; i < this.solution.size(); i++) {
               BlockPos b = this.solution.get(i).west();
               WorldBoxes.text(ctx, new Vec3(b.getX() + 0.8, b.getY() + 0.6, b.getZ() + 0.5), "§f" + (i + 1), 1.0F, c.throughWalls);
            }
         }
      });
   }

   private void onBlock(BlockPos pos, BlockState st) {
      if (!this.isEnabled()) {
         return;
      }
      if (OBSIDIAN.contains(pos) && st.is(Blocks.SEA_LANTERN)) {
         if (c().ssSkip && this.solution.size() == 2 && !this.skipOver) {
            this.solution.removeFirst();
            this.sequence--;
         }
         if (!this.solution.contains(pos)) {
            this.solution.add(pos);
         }
         this.sequence = Math.min(this.solution.size(), MAX_STAGE);
      } else if (pos.equals(CHECK)) {
         if (st.isAir()) {
            this.sequence = 0;
         } else if (st.is(Blocks.STONE_BUTTON)) {
            this.stage = Math.max(this.stage, this.sequence);
            this.skipOver = true;
         }
      }
   }

   private InteractionResult click(BlockPos pos) {
      Minecraft mc = Minecraft.getInstance();
      if (!this.isEnabled() || F7.phase() != 3 || mc.level == null || mc.player == null) {
         return InteractionResult.PASS;
      }
      if (pos.equals(START_BUTTON)) {
         this.resetSolver();
         return InteractionResult.PASS;
      }
      if (this.solution.isEmpty() || !mc.level.getBlockState(pos).is(Blocks.STONE_BUTTON)) {
         return InteractionResult.PASS;
      }
      this.lastClickTick = F7.serverTicks();
      BlockPos expected = this.solution.getFirst().west();
      if (!pos.equals(expected)) {
         Config c = c();
         if (c.blockWrongClicks && !(c.sneakAllows && mc.player.isShiftKeyDown())) {
            return InteractionResult.FAIL;
         }
         if (this.solution.size() == 3 && pos.equals(this.solution.get(1).west())) {
            this.solution.remove(1);
            this.solution.remove(0);
         }
      } else {
         this.solution.removeFirst();
      }
      return InteractionResult.PASS;
   }

   private void chat(String msg) {
      if (F7.phase() != 3) {
         return;
      }
      if (msg.equals(START)) {
         this.resetSolver();
         this.reset();
         this.listening = true;
         this.startTick = F7.serverTicks();
         return;
      }
      Matcher m = DEVICE.matcher(msg);
      if (!m.find()) {
         return;
      }
      String name = m.group(1);
      String type = m.group(3);
      int done = Integer.parseInt(m.group(4));
      if (type.equals("device")) {
         Vec3 at = null;
         Minecraft mc = Minecraft.getInstance();
         if (mc.level != null) {
            for (var p : mc.level.players()) {
               if (p.getGameProfile().name().equals(name)) {
                  at = p.position();
               }
            }
         }
         if (at == null) {
            at = F7.LAST_SEEN.get(name);
         }
         if (at != null && at.distanceToSqr(CENTER) <= 25) {
            this.resetSolver();
            String secs = F7Util.secs(F7.serverTicks() - this.startTick);
            if (c().timeBubble) {
               this.bubble.show("§a§lSIMON SAYS DONE", "§fTook §e" + secs + "s");
            }
         }
      }
      if (!this.listening) {
         return;
      }
      if (type.equals("terminal") || type.equals("lever")) {
         this.thingsDone++;
      } else if (this.thingsDone + 1 >= done) {
         this.listening = false;
      }
   }

   private void serverTick() {
      Minecraft mc = Minecraft.getInstance();
      if (!this.isEnabled() || !this.listening || mc.level == null) {
         return;
      }
      this.breakTicks--;
      for (BlockPos o : OBSIDIAN) {
         if (!mc.level.getBlockState(o).is(Blocks.OBSIDIAN)) {
            this.breakTicks = 12;
            this.canBreak = true;
            if (this.wasBroken) {
               this.wasBroken = false;
               Config c = c();
               if (c.alerts) {
                  if (c.restartChat) {
                     Chat.command("pc SS Started Again!");
                  }
                  this.bubble.show("§a§lSS STARTED", "§fThe device is running again");
               }
            }
            return;
         }
      }
      if (this.breakTicks > 0 || !this.canBreak) {
         return;
      }
      for (BlockPos b : BUTTONS) {
         if (!mc.level.getBlockState(b).isAir()) {
            return;
         }
      }
      this.canBreak = false;
      this.wasBroken = true;
      Config c = c();
      if (c.alerts) {
         if (c.alertSound) {
            F7Util.sound(SoundEvents.ANVIL_LAND, 0.5F, 1.0F);
         }
         this.bubble.show("§c§lSS BROKE!", "§fThe device was reset");
         if (c.breakChat) {
            Chat.command("pc SS Broke!");
         }
      }
      this.resetSolver();
   }

   private void resetSolver() {
      this.solution.clear();
      this.skipOver = false;
      this.sequence = 0;
      this.stage = 0;
      this.lastClickTick = -1;
   }

   private void reset() {
      this.listening = false;
      this.thingsDone = 0;
      this.breakTicks = 0;
      this.canBreak = false;
      this.wasBroken = false;
      this.startTick = 0;
   }

   public static final class Config {
      private static Config instance;
      public boolean ssSkip = true;
      public boolean blockWrongClicks = true;
      public boolean sneakAllows = true;
      public int first = 10;
      public int second = 14;
      public int other = 12;
      public int alpha = 60;
      public boolean outline = false;
      public boolean throughWalls = true;
      public boolean numbers = false;
      public boolean progress = true;
      public boolean progressBox = true;
      public int opacity = 60;
      public HudPos progressPos = new HudPos(0.45F, 0.55F);
      public boolean alerts = true;
      public boolean alertSound = true;
      public boolean breakChat = true;
      public boolean restartChat = true;
      public boolean timeBubble = true;
      public Bubble.Style bubble = new Bubble.Style();
      public HudPos bubblePos = new HudPos(0.40F, 0.25F);

      public static Config get() {
         if (instance == null) {
            instance = JsonConfig.load("simonsays", Config.class, Config::new);
            Config d = new Config();
            if (instance.bubble == null) instance.bubble = d.bubble;
            if (instance.bubblePos == null) instance.bubblePos = d.bubblePos;
            if (instance.progressPos == null) instance.progressPos = d.progressPos;
         }
         return instance;
      }

      public void save() {
         JsonConfig.save("simonsays", this);
      }
   }

   static final class SettingsScreen extends VibeScreen {
      SettingsScreen(Screen parent) {
         super("Simon Says", parent);
      }

      @Override
      protected void buildRows() {
         Config c = Config.get();
         this.rows.add(new Toggle("Enabled", INSTANCE::isEnabled, INSTANCE::setEnabled));
         this.rows.add(new Header("Solver"));
         this.rows.add(new Toggle("SS skip compatibility", () -> c.ssSkip, v -> c.ssSkip = v));
         this.rows.add(new Toggle("Block wrong clicks", () -> c.blockWrongClicks, v -> c.blockWrongClicks = v));
         this.rows.add(new Toggle("Crouching lets wrong clicks through", () -> c.sneakAllows, v -> c.sneakAllows = v));
         this.rows.add(new ColorPicker("First button", () -> c.first, v -> c.first = v));
         this.rows.add(new ColorPicker("Second button", () -> c.second, v -> c.second = v));
         this.rows.add(new ColorPicker("Other buttons", () -> c.other, v -> c.other = v));
         this.rows.add(new Slider("Box opacity", 0, 100, 1, () -> c.alpha, v -> c.alpha = (int)Math.round(v), v -> Math.round(v) + "%"));
         this.rows.add(new Toggle("Outline", () -> c.outline, v -> c.outline = v));
         this.rows.add(new Toggle("Through walls", () -> c.throughWalls, v -> c.throughWalls = v));
         this.rows.add(new Toggle("Button numbers", () -> c.numbers, v -> c.numbers = v));
         this.rows.add(new Header("Progress HUD"));
         this.rows.add(new Toggle("Show stage", () -> c.progress, v -> c.progress = v));
         this.rows.add(new Toggle("Background box", () -> c.progressBox, v -> c.progressBox = v));
         this.rows.add(new Slider("Box opacity", 0, 100, 1, () -> c.opacity, v -> c.opacity = (int)Math.round(v), v -> Math.round(v) + "%"));
         this.rows.add(new Header("Alerts"));
         this.rows.add(new Toggle("Break / restart alerts", () -> c.alerts, v -> c.alerts = v));
         this.rows.add(new Toggle("Alert sound", () -> c.alertSound, v -> c.alertSound = v));
         this.rows.add(new Toggle("Party chat when it breaks", () -> c.breakChat, v -> c.breakChat = v));
         this.rows.add(new Toggle("Party chat when it restarts", () -> c.restartChat, v -> c.restartChat = v));
         this.rows.add(new Toggle("Completion time bubble", () -> c.timeBubble, v -> c.timeBubble = v));
         Bubble.rows(this, this.rows, c.bubble);
      }

      @Override
      protected void save() {
         Config.get().save();
      }
   }
}
