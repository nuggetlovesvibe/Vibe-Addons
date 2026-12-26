package com.vibeaddons.features.dungeons;

import com.google.gson.JsonArray;
import com.google.gson.JsonElement;
import com.google.gson.JsonParser;
import com.vibeaddons.VibeAddons;
import com.vibeaddons.core.Category;
import com.vibeaddons.core.Feature;
import com.vibeaddons.core.JsonConfig;
import com.vibeaddons.core.hud.HudEditorScreen;
import com.vibeaddons.core.hud.HudLayout;
import com.vibeaddons.core.hud.HudPos;
import com.vibeaddons.core.hud.PosElement;
import com.vibeaddons.core.render.WorldBoxes;
import com.vibeaddons.core.ui.Palette;
import com.vibeaddons.core.ui.VibeScreen;
import com.vibeaddons.core.util.Chat;
import com.vibeaddons.core.util.Dungeon;
import com.vibeaddons.core.util.PacketHooks;
import com.vibeaddons.core.util.SafeEvents;
import com.vibeaddons.core.util.Skyblock;
import com.vibeaddons.features.dungeons.map.DungeonScan;
import com.vibeaddons.features.dungeons.map.RoomDb;
import java.util.ArrayDeque;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.EnumMap;
import java.util.HashMap;
import java.util.HashSet;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.regex.Matcher;
import java.util.regex.Pattern;
import net.fabricmc.fabric.api.client.rendering.v1.hud.VanillaHudElements;
import net.fabricmc.fabric.api.client.rendering.v1.level.LevelRenderContext;
import net.fabricmc.fabric.api.event.player.UseBlockCallback;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.client.player.AbstractClientPlayer;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.core.component.DataComponents;
import net.minecraft.network.protocol.game.ClientboundAddEntityPacket;
import net.minecraft.network.protocol.game.ClientboundPlayerPositionPacket;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.tags.BlockTags;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.PositionMoveRotation;
import net.minecraft.world.entity.EntityTypes;
import net.minecraft.world.entity.decoration.ArmorStand;
import net.minecraft.world.entity.decoration.ItemFrame;
import net.minecraft.world.entity.monster.Blaze;
import net.minecraft.world.entity.monster.Silverfish;
import net.minecraft.world.item.MapItem;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.ButtonBlock;
import net.minecraft.world.level.block.ChestBlock;
import net.minecraft.world.level.block.LeverBlock;
import net.minecraft.world.level.block.WallSignBlock;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.saveddata.maps.MapId;
import net.minecraft.world.level.saveddata.maps.MapItemSavedData;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;

/**
 * Puzzle Solvers: Blaze, Three Weirdos, Creeper Beams, Boulder, Quiz, Teleport Maze, Water Board, Tic Tac Toe, Ice Path,
 * Ice Fill, plus the F5 Livid finder. Each can be turned on on its own. The room's name and rotation come from the
 * Dungeon Map scanner, or from the room's own blocks when that doesn't know them. Ported from NoammAddons' puzzle solvers (https://github.com/Noamm9/NoammAddons, CC0); the
 * solution tables (beams, boulder, quiz, water) are NoammAddons' data, downloaded with the room data.
 */
public final class PuzzleSolvers extends Feature {
   public static final PuzzleSolvers INSTANCE = new PuzzleSolvers();

   private DungeonScan.Unique room;
   private String roomName = "";
   private BlockPos center = BlockPos.ZERO;
   private int rotation;
   private boolean entered;
   /** Rooms with a solver here. All of them are one grid cell, so the cell's centre is the room's. */
   private static final Set<String> PUZZLES = Set.of("Three Weirdos", "Creeper Beams", "Boulder", "Quiz", "Water Board", "Tic Tac Toe",
      "Ice Path", "Ice Fill");
   private int cellIndex = -1;
   private String warned = "";
   private static final Map<String, JsonElement> DATA = new java.util.HashMap<>();
   private ClientLevel level;

   private PuzzleSolvers() {
      super("puzzlesolvers", "Puzzle Solvers", "Solves every dungeon puzzle: Blaze, Weirdos, Beams, Boulder, Quiz, Teleport Maze, Water, Tic Tac Toe, Ice", Category.DUNGEONS, false);
   }

   @Override
   public String icon() {
      return "✪";
   }

   @Override
   public int iconColor() {
      return 0xFFB197FC;
   }

   @Override
   public Screen createSettingsScreen(Screen parent) {
      return new SettingsScreen(parent);
   }

   static Config c() {
      return Config.get();
   }

   // ---------------------------------------------------------------- wiring

   @Override
   public void init() {
      Config.get();
      SafeEvents.END_CLIENT_TICK.register(mc -> {
         try {
            this.tick(mc);
         } catch (Throwable ignored) {
         }
      });
      com.vibeaddons.core.util.ChatBus.listen((msg, overlay) -> {
         if (overlay || !this.isEnabled() || !Dungeon.inDungeon()) {
            return;
         }
         try {
            String s = Skyblock.strip(msg.getString());
            this.weirdosChat(s);
            this.quizChat(s);
            this.lividChat(s);
         } catch (Throwable ignored) {
         }
      });
      UseBlockCallback.EVENT.register((player, world, hand, hit) -> {
         if (!world.isClientSide() || !this.isEnabled() || !Dungeon.inClear()) {
            return InteractionResult.PASS;
         }
         try {
            return this.interact(world.getBlockState(hit.getBlockPos()), hit.getBlockPos());
         } catch (Throwable t) {
            return InteractionResult.PASS;
         }
      });
      PacketHooks.register(packet -> {
         if (!this.isEnabled() || !Dungeon.inDungeon()) {
            return false;
         }
         try {
            if (packet instanceof ClientboundPlayerPositionPacket p) {
               this.mazeTeleport(p);
            } else if (packet instanceof ClientboundAddEntityPacket a && a.getType() == EntityTypes.ITEM_FRAME && this.in("Tic Tac Toe")) {
               this.tttDirty = 3;
            }
         } catch (Throwable ignored) {
         }
         return false;
      });
      SafeEvents.COLLECT_SUBMITS.register(ctx -> {
         try {
            this.render(ctx);
         } catch (Throwable ignored) {
         }
      });
      HudPos def = new HudPos(0.5F, 0.3F);
      HudLayout.register(new PosElement("Puzzle Info", () -> c().hudPos, def, () -> 150, () -> 40,
         g -> g.text(Minecraft.getInstance().font, "§dQuiz §7(1/3): §b10.0s", 0, 0, 0xFFFFFFFF, true), () -> c().save(), this::isEnabled));
      SafeEvents.attachElementAfter(VanillaHudElements.OVERLAY_MESSAGE, VibeAddons.id("puzzle_info"), (g, delta) -> {
         Minecraft mc = Minecraft.getInstance();
         if (!this.isEnabled() || mc.player == null || mc.gui.screen() instanceof HudEditorScreen || !Dungeon.inDungeon()) {
            return;
         }
         List<String> lines = this.hudLines();
         if (lines.isEmpty()) {
            return;
         }
         int w = mc.getWindow().getGuiScaledWidth();
         int h = mc.getWindow().getGuiScaledHeight();
         g.pose().pushMatrix();
         g.pose().translate(c().hudPos.x(w), c().hudPos.y(h));
         g.pose().scale(c().hudPos.scale, c().hudPos.scale);
         int y = 0;
         for (String l : lines) {
            g.text(mc.font, l, 0, y, 0xFFFFFFFF, true);
            y += 10;
         }
         g.pose().popMatrix();
      });
   }

   private boolean in(String name) {
      return this.entered && this.roomName.equals(name);
   }

   private void tick(Minecraft mc) {
      if (mc.level != this.level) {
         this.level = mc.level;
         this.blazeSideKnown = false;
         this.exitRoom();
         this.maze.clear();
         DATA.clear();
         this.lividId = null;
         this.lividTimer = -1;
      }
      if (!this.isEnabled() || mc.player == null || mc.level == null || !Dungeon.inDungeon()) {
         return;
      }
      this.tickLivid(mc);
      if (Dungeon.inBoss()) {
         this.blazes.clear();
         this.exitRoom();
         return;
      }
      int cell = DungeonScan.cellAt(mc.player.getX(), mc.player.getZ());
      if (cell != this.cellIndex) {
         this.exitRoom();
         this.cellIndex = cell;
      }
      this.room = DungeonScan.currentRoom;
      // Blaze only reads name tags, so it needs neither the room's rotation nor its name: the room scan doesn't always
      // recognise the blaze rooms. Only this puzzle has "Blaze" tags in a dungeon.
      this.tickBlaze(mc);
      this.tickMaze(mc);
      if (!this.entered && mc.player.tickCount % 5 == 0) {
         this.identify(mc);
      }
      if (!this.entered) {
         return;
      }
      // Creeper Beams keeps the rotation its lanterns fit.
      if (!this.in("Creeper Beams") && this.room != null && this.room.rotation != null && this.room.rotation != this.rotation && this.roomName.equals(this.room.name)) {
         // The scan found the rotation after we worked it out ourselves, and disagrees: start over with its answer.
         this.entered = false;
         return;
      }
      DungeonScan.Tile tile = DungeonScan.GRID[this.cellIndex];
      boolean done = tile != null && !tile.door && tile.state == DungeonScan.State.GREEN;
      if (!done && mc.player.tickCount % 10 == 0) {
         try {
            this.retry(mc.level);
         } catch (Exception e) {
            this.warn(e);
         }
      }
      if (this.in("Ice Path")) {
         this.tickIcePath(mc);
      }
      if (this.in("Tic Tac Toe") && ((this.tttDirty > 0 && --this.tttDirty == 0) || mc.player.tickCount % 10 == 0)) {
         this.solveTtt(mc);
      }
      if (this.in("Water Board") && this.waterPattern < 0 && mc.player.tickCount % 10 == 0) {
         this.solveWater(mc.level);
      }
      if (this.in("Water Board") && this.waterPattern >= 0) {
         this.tickWater(mc.level);
      }
      // A cleared room needs no more help.
      if (done) {
         this.beams.clear();
         this.boulder.clear();
      }
   }

   /**
    * Which puzzle this is and how it is turned. First choice is the dungeon scan; its room list is downloaded, so when it
    * doesn't know the room the Dungeon Map's bundled list and the room's own corner are used, and Creeper Beams can also
    * be told by its lanterns alone.
    */
   private void identify(Minecraft mc) {
      this.center = new BlockPos(DungeonScan.START_X + this.cellIndex % 11 * 16, 0, DungeonScan.START_Z + this.cellIndex / 11 * 16);
      if (this.room != null && this.room.data != null && !this.room.data.isUnknown() && this.room.data.type() != RoomDb.Type.PUZZLE) {
         return;
      }
      String name = this.room != null && PUZZLES.contains(this.room.name) ? this.room.name : null;
      if (name == null) {
         name = com.vibeaddons.features.dungeons.qmap.QScan.nameAt(mc.level, this.center.getX(), this.center.getZ());
      }
      Integer rot = name != null && this.room != null && this.room.name.equals(name) ? this.room.rotation : null;
      if (rot == null) {
         rot = DungeonScan.cellRotation(mc.level, this.center.getX(), this.center.getZ());
      }
      if ((name == null || !PUZZLES.contains(name)) && c().beams) {
         try {
            int beamRot = this.beamRotation(mc.level, 3);
            if (beamRot >= 0) {
               name = "Creeper Beams";
               rot = beamRot;
            }
         } catch (Exception e) {
            this.warn(e);
         }
      }
      if (name == null || !PUZZLES.contains(name) || rot == null) {
         return;
      }
      this.entered = true;
      this.roomName = name;
      this.rotation = rot;
      this.enterRoom(mc);
   }

   /** Solvers that read the room's blocks: the blocks or the solution data can arrive after you do, so keep trying. */
   private void retry(ClientLevel lvl) {
      Config c = c();
      if (this.in("Creeper Beams") && c.beams) {
         this.solveBeams(lvl);
      } else if (this.in("Boulder") && c.boulder && !this.boulderSolved) {
         this.solveBoulder(lvl);
      } else if (this.in("Ice Fill") && c.iceFill && !this.iceFillStarted) {
         this.solveIceFill(lvl);
      }
   }

   private void warn(Exception e) {
      String s = this.roomName + ": " + e;
      if (!s.equals(this.warned)) {
         this.warned = s;
         org.slf4j.LoggerFactory.getLogger("vibeaddons").warn("[Vibe Addons] Puzzle solver failed ({})", this.roomName, e);
      }
   }

   /** For /vibe dungeondebug. */
   public String describe() {
      Minecraft mc = Minecraft.getInstance();
      StringBuilder files = new StringBuilder();
      for (String f : new String[]{"creeperBeamSolutions.json", "boulderSolutions.json", "quizSolutions.json", "waterSolutions.json"}) {
         if (RoomDb.dataFile(f) == null) {
            files.append(' ').append(f);
         }
      }
      return (this.isEnabled() ? "on" : "OFF") + ", solving: " + (this.entered ? this.roomName + " " + this.rotation : "nothing")
         + ", bundled name: " + com.vibeaddons.features.dungeons.qmap.QScan.nameAt(mc.level, this.center.getX(), this.center.getZ())
         + ", corner: " + DungeonScan.cellRotation(mc.level, this.center.getX(), this.center.getZ()) + ", beams: " + this.beams.size()
         + ", maze pads: " + this.maze.pads().size() + ", room data: " + RoomDb.status()
         + (files.isEmpty() ? "" : ", missing:" + files) + (this.warned.isEmpty() ? "" : ", error: " + this.warned);
   }

   private void enterRoom(Minecraft mc) {
      switch (this.roomName) {
         case "Quiz" -> this.enterQuiz();
         case "Tic Tac Toe" -> this.tttDirty = 3;
         case "Ice Path" -> this.iceGrid = null;
         default -> {
         }
      }
   }

   private void exitRoom() {
      this.entered = false;
      this.room = null;
      this.roomName = "";
      this.weirdoCorrect = null;
      this.weirdoWrong.clear();
      this.beams.clear();
      this.boulder.clear();
      this.boulderSolved = false;
      this.iceFillStarted = false;
      this.quizPos = null;
      this.quizCorrect = -1;
      this.waterPattern = -1;
      this.waterSolution.clear();
      this.waterClicks.clear();
      this.waterStart = -1;
      this.waterLevers.clear();
      this.waterPowered.clear();
      this.tttBest.clear();
      this.icePath.clear();
      this.iceGrid = null;
      this.iceFish = null;
      this.iceFill.clear();
   }

   private InteractionResult interact(BlockState state, BlockPos pos) {
      Config c = c();
      Block b = state.getBlock();
      if (this.in("Three Weirdos") && pos.equals(this.weirdoCorrect)) {
         this.weirdoCorrect = null;
         this.weirdoWrong.clear();
      }
      if (this.in("Boulder")) {
         if (b instanceof ButtonBlock || b instanceof LeverBlock || b instanceof WallSignBlock) {
            this.boulder.removeIf(box -> box[1].equals(pos));
         } else if (b instanceof ChestBlock) {
            this.boulder.clear();
         }
      }
      if (this.in("Quiz") && c.quiz && c.quizBlockWrong && this.quizPos != null && this.quizCorrect >= 0
         && !Minecraft.getInstance().player.isShiftKeyDown()) {
         for (int i = 0; i < 3; i++) {
            if (this.quizPos[i].distManhattan(pos) <= 1 && i != this.quizCorrect) {
               return InteractionResult.FAIL;
            }
         }
      }
      if (this.in("Water Board") && this.waterPattern >= 0) {
         for (Lever l : Lever.values()) {
            // Levers we watch in the world are counted there, also when a teammate flicks them.
            if (this.leverPos(l).equals(pos) && !this.waterLevers.containsKey(l)) {
               if (l == Lever.WATER && this.waterStart < 0) {
                  this.waterStart = System.currentTimeMillis();
               }
               this.waterClicks.merge(l, 1, Integer::sum);
            }
         }
      }
      if (this.in("Tic Tac Toe") && c.ttt && c.tttBlockWrong && b == Blocks.STONE_BUTTON && !this.tttBest.isEmpty() && !this.tttBest.contains(pos)) {
         return InteractionResult.FAIL;
      }
      return InteractionResult.PASS;
   }

   static BlockPos real(BlockPos rel, BlockPos center, int rotation) {
      return DungeonScan.realCoord(rel, center, rotation);
   }

   private static JsonElement data(String name) {
      JsonElement e = DATA.get(name);
      if (e == null) {
         String s = RoomDb.dataFile(name);
         if (s == null) {
            return null;
         }
         e = JsonParser.parseString(s);
         DATA.put(name, e);
      }
      return e;
   }

   // ---------------------------------------------------------------- Blaze

   // Hypixel tag: "[Lv15]  Blaze 1,234/5,678❤" (sometimes with an icon before "Blaze"). Each blaze has a different max HP.
   private static final Pattern BLAZE_HP = Pattern.compile("^\\[Lv\\d+].*?Blaze ([\\d,.]+[kKM]?)/([\\d,.]+[kKM]?)❤");
   /** Box to draw per blaze, ordered: kill the first one next. */
   private final List<AABB> blazes = new ArrayList<>();
   private boolean blazeReversed;
   private int blazeLast = 10;
   private boolean blazeSideKnown;
   private Vec3 lastBlaze;

   private void tickBlaze(Minecraft mc) {
      if (!c().blaze) {
         this.blazes.clear();
         return;
      }
      // This runs in every room: only look twice a second until there are blazes to follow.
      if (this.blazes.isEmpty() && mc.player.tickCount % 10 != 0) {
         return;
      }
      List<Object[]> found = new ArrayList<>();
      for (Entity e : mc.level.entitiesForRendering()) {
         // Only the puzzle you're at, not one seen from another room.
         if (!(e instanceof ArmorStand s) || s.isRemoved() || Math.abs(s.getX() - mc.player.getX()) > 34
            || Math.abs(s.getZ() - mc.player.getZ()) > 34 || s.getCustomName() == null) {
            continue;
         }
         Matcher m = BLAZE_HP.matcher(Skyblock.strip(s.getCustomName().getString()).trim());
         if (!m.find()) {
            continue;
         }
         long cur = parseHp(m.group(1));
         long max = parseHp(m.group(2));
         if (cur <= 0 || max <= 0) {
            continue;
         }
         // Hypixel spawns the tag right after its mob, so the blaze is usually id - 1; else the blaze under the tag.
         Entity mob = mc.level.getEntity(s.getId() - 1);
         if (!(mob instanceof Blaze)) {
            mob = null;
            for (Blaze b : mc.level.getEntitiesOfClass(Blaze.class, s.getBoundingBox().inflate(0.5, 0, 0.5).expandTowards(0, -3, 0))) {
               mob = b;
               break;
            }
         }
         if (mob != null && (!mob.isAlive() || mob.isRemoved())) {
            continue;
         }
         AABB box = mob != null ? mob.getBoundingBox() : new AABB(s.getX() - 0.4, s.getY() - 1.0, s.getZ() - 0.4, s.getX() + 0.4, s.getY() + 0.8, s.getZ() + 0.4);
         found.add(new Object[]{max, box});
      }
      found.sort(Comparator.comparingLong(o -> (Long)o[0]));
      if (!found.isEmpty() && this.blazeLower(mc, found)) {
         java.util.Collections.reverse(found);
      }
      this.blazes.clear();
      for (Object[] o : found) {
         this.blazes.add((AABB)o[1]);
      }
      // Only when the last one died in front of you, not when you walked away from it.
      if (found.isEmpty() && this.blazeLast == 1 && c().blazeDoneMessage && this.lastBlaze != null
         && this.lastBlaze.distanceTo(mc.player.position().multiply(1, 0, 1)) < 24) {
         Chat.command("pc Blaze Done!");
      }
      this.blazeLast = found.isEmpty() ? 10 : found.size();
      this.lastBlaze = this.blazes.isEmpty() ? null : this.blazes.getFirst().getCenter().multiply(1, 0, 1);
   }

   /**
    * Lower Blaze goes from the most health down, Higher Blaze from the least up. By room name when either dungeon scan
    * knows it; else by height: Lower Blaze's pit is below the dungeon floor (y 69), Higher Blaze's tower above it. Kept
    * per world once known, so it can't flip while the last blazes move around.
    */
   private boolean blazeLower(Minecraft mc, List<Object[]> found) {
      for (String name : new String[]{this.room == null ? null : this.room.name, qRoom(mc)}) {
         if (name != null && name.contains("Blaze")) {
            this.blazeReversed = name.equalsIgnoreCase("Lower Blaze");
            this.blazeSideKnown = true;
         }
      }
      if (!this.blazeSideKnown && found.size() >= 3) {
         double y = 0;
         for (Object[] o : found) {
            y += ((AABB)o[1]).getCenter().y;
         }
         this.blazeReversed = y / found.size() < 69;
         this.blazeSideKnown = true;
      }
      return this.blazeReversed;
   }

   private static String qRoom(Minecraft mc) {
      com.vibeaddons.features.dungeons.qmap.QScan.Room r = com.vibeaddons.features.dungeons.qmap.QScan.currentRoom;
      return r == null || r.data == null ? null : r.data.name();
   }

   private static long parseHp(String s) {
      try {
         char u = s.charAt(s.length() - 1);
         double mult = u == 'k' || u == 'K' ? 1_000 : u == 'M' ? 1_000_000 : 1;
         return (long)(Double.parseDouble((mult == 1 ? s : s.substring(0, s.length() - 1)).replace(",", "")) * mult);
      } catch (NumberFormatException e) {
         return -1;
      }
   }

   // ---------------------------------------------------------------- Three Weirdos

   private static final Pattern NPC = Pattern.compile("^\\[NPC] (\\w+): (.+)$");
   private static final Pattern[] WEIRDO_RIGHT = {
      Pattern.compile("The reward is not in my chest!"),
      Pattern.compile("At least one of them is lying, and the reward is not in .+'s chest.?"),
      Pattern.compile("My chest doesn't have the reward. We are all telling the truth.?"),
      Pattern.compile("My chest has the reward and I'm telling the truth!"),
      Pattern.compile("The reward isn't in any of our chests.?"),
      Pattern.compile("Both of them are telling the truth. Also, .+ has the reward in their chest.?")
   };
   private BlockPos weirdoCorrect;
   private final Set<BlockPos> weirdoWrong = new HashSet<>();

   private void weirdosChat(String s) {
      if (!c().weirdos || !this.in("Three Weirdos")) {
         return;
      }
      Matcher m = NPC.matcher(s.trim());
      if (!m.find()) {
         return;
      }
      String npc = m.group(1);
      String text = m.group(2);
      boolean right = false;
      for (Pattern p : WEIRDO_RIGHT) {
         right |= p.matcher(text).matches();
      }
      Minecraft mc = Minecraft.getInstance();
      for (Entity e : mc.level.entitiesForRendering()) {
         if (e instanceof ArmorStand && Skyblock.strip(e.getName().getString()).contains(npc)) {
            BlockPos npcPos = new BlockPos((int)Math.floor(e.getX()), 69, (int)Math.floor(e.getZ()));
            BlockPos chest = npcPos.offset(DungeonScan.rotate(new BlockPos(1, 0, 0), 360 - this.rotation));
            if (right) {
               this.weirdoCorrect = chest;
               mc.player.playSound(SoundEvents.NOTE_BLOCK_PLING.value(), 2.0F, 1.0F);
            } else {
               this.weirdoWrong.add(chest);
            }
            return;
         }
      }
   }

   // ---------------------------------------------------------------- Creeper Beams

   private static final int[] BEAM_COLORS = {0xFF5555, 0x55FF55, 0x5555FF, 0xFFFF55, 0x55FFFF, 0xFFAA00, 0xFFFFFF, 0xFF55FF};
   /** start, end, colour (as BlockPos x = rgb). */
   private final List<Object[]> beams = new ArrayList<>();

   private void solveBeams(ClientLevel lvl) {
      this.beams.clear();
      int other = this.beamRotation(lvl, this.beamCount(lvl, this.rotation) + 1);
      if (other >= 0) {
         this.rotation = other;
      }
      this.readBeams(lvl, this.rotation, this.beams);
   }

   private int beamCount(ClientLevel lvl, int rotation) {
      List<Object[]> l = new ArrayList<>();
      this.readBeams(lvl, rotation, l);
      return l.size();
   }

   /** The rotation at which the most lantern pairs line up with the room, or -1 when fewer than min do. */
   private int beamRotation(ClientLevel lvl, int min) {
      int best = -1;
      int most = min - 1;
      for (int r = 0; r < 360; r += 90) {
         int n = this.beamCount(lvl, r);
         if (n > most) {
            most = n;
            best = r;
         }
      }
      return best;
   }

   private void readBeams(ClientLevel lvl, int rotation, List<Object[]> out) {
      JsonElement d = data("creeperBeamSolutions.json");
      if (d == null) {
         return;
      }
      int rot = 360 - rotation + 180;
      int ci = 0;
      for (JsonElement pair : d.getAsJsonArray()) {
         JsonArray a = pair.getAsJsonArray().get(0).getAsJsonArray();
         JsonArray b = pair.getAsJsonArray().get(1).getAsJsonArray();
         BlockPos s = real(new BlockPos(a.get(0).getAsInt(), a.get(1).getAsInt(), a.get(2).getAsInt()), this.center, rot);
         BlockPos e = real(new BlockPos(b.get(0).getAsInt(), b.get(1).getAsInt(), b.get(2).getAsInt()), this.center, rot);
         if (beamBlock(lvl.getBlockState(s)) && beamBlock(lvl.getBlockState(e))) {
            out.add(new Object[]{s, e, BEAM_COLORS[ci++ % BEAM_COLORS.length]});
         }
      }
   }

   private static boolean beamBlock(BlockState s) {
      return s.is(Blocks.PRISMARINE) || s.is(Blocks.SEA_LANTERN);
   }

   // ---------------------------------------------------------------- Boulder

   /** box, click, render. */
   private final List<BlockPos[]> boulder = new ArrayList<>();
   /** Solved once per visit: the boxes move while you solve it. */
   private boolean boulderSolved;

   private void solveBoulder(ClientLevel lvl) {
      this.boulder.clear();
      JsonElement d = data("boulderSolutions.json");
      if (d == null) {
         return;
      }
      int rot = 360 - this.rotation + 180;
      StringBuilder sb = new StringBuilder();
      for (int z = 0; z <= 5; z++) {
         for (int x = 0; x <= 6; x++) {
            BlockPos p = real(new BlockPos(-9 + x * 3, 65, -9 + z * 3), this.center, rot);
            sb.append(lvl.getBlockState(p).isAir() ? '0' : '1');
         }
      }
      JsonElement sol = d.getAsJsonObject().get(sb.toString());
      if (sol == null) {
         return;
      }
      this.boulderSolved = true;
      for (JsonElement el : sol.getAsJsonArray()) {
         JsonArray a = el.getAsJsonArray();
         BlockPos box = real(new BlockPos(a.get(0).getAsInt(), 65, a.get(1).getAsInt()), this.center, rot);
         BlockPos click = real(new BlockPos(a.get(2).getAsInt(), 65, a.get(3).getAsInt()), this.center, rot);
         this.boulder.add(new BlockPos[]{box, click});
      }
   }

   // ---------------------------------------------------------------- Quiz

   private BlockPos[] quizPos;
   private int quizCorrect = -1;
   private List<String> quizAnswers;
   private int quizStage;
   private long quizUntil;

   private void enterQuiz() {
      int rot = 360 - this.rotation;
      this.quizPos = new BlockPos[]{real(new BlockPos(5, 70, -9), this.center, rot), real(new BlockPos(0, 70, -6), this.center, rot),
         real(new BlockPos(-5, 70, -9), this.center, rot)};
   }

   private void quizChat(String message) {
      if (!c().quiz) {
         return;
      }
      String t = message.trim();
      if (message.contains("I am Oruo the Omniscient. I have lived many lives.")) {
         this.quizNext(1, 11000L);
         return;
      }
      if (message.contains("2 questions left... Then you will have proven your worth to me!")) {
         this.quizNext(2, 5000L);
         return;
      }
      if (message.contains("One more question!")) {
         this.quizNext(3, 5000L);
         return;
      }
      if (message.startsWith("[STATUE] Oruo the Omniscient: ") && message.contains("answered the final question")) {
         this.quizStage = 0;
         this.quizCorrect = -1;
         return;
      }
      if (t.startsWith("ⓐ") || t.startsWith("ⓑ") || t.startsWith("ⓒ")) {
         if (this.quizAnswers == null) {
            return;
         }
         for (String a : this.quizAnswers) {
            if (message.endsWith(a)) {
               this.quizCorrect = t.charAt(0) - 'ⓐ';
               Chat.mod("§dQuiz §f> §aAnswer: §b" + t.charAt(0) + " " + a);
               return;
            }
         }
         return;
      }
      if (t.equals("What SkyBlock year is it?")) {
         long year = (System.currentTimeMillis() / 1000L - 1560276000L) / 446400L + 1;
         this.quizAnswers = List.of("Year " + year);
         return;
      }
      JsonElement d = data("quizSolutions.json");
      if (d == null) {
         return;
      }
      for (Map.Entry<String, JsonElement> e : d.getAsJsonObject().entrySet()) {
         if (message.contains(e.getKey())) {
            List<String> answers = new ArrayList<>();
            for (JsonElement a : e.getValue().getAsJsonArray()) {
               answers.add(a.getAsString());
            }
            this.quizAnswers = answers;
            return;
         }
      }
   }

   private void quizNext(int stage, long time) {
      this.quizStage = stage;
      this.quizUntil = System.currentTimeMillis() + time;
      this.quizCorrect = -1;
      this.quizAnswers = null;
   }

   // ---------------------------------------------------------------- Teleport Maze

   private final TeleportMaze maze = new TeleportMaze();

   /**
    * Finds the maze by its pads, not by the room scan: that needs the room's name and rotation, and one missed look (the
    * blocks weren't there yet) left the solver off for the whole room.
    */
   private void tickMaze(Minecraft mc) {
      if (!c().maze) {
         this.maze.clear();
         return;
      }
      if (mc.player.tickCount % 10 == 0) {
         int half = DungeonScan.ROOM / 2;
         int cx = DungeonScan.START_X + (int)Math.round((mc.player.getX() - DungeonScan.START_X) / DungeonScan.ROOM) * DungeonScan.ROOM;
         int cz = DungeonScan.START_Z + (int)Math.round((mc.player.getZ() - DungeonScan.START_Z) / DungeonScan.ROOM) * DungeonScan.ROOM;
         List<BlockPos> found = new ArrayList<>();
         BlockPos.MutableBlockPos m = new BlockPos.MutableBlockPos();
         for (int dx = -half; dx < half; dx++) {
            for (int dz = -half; dz < half; dz++) {
               if (mc.level.getBlockState(m.set(cx + dx, 69, cz + dz)).is(Blocks.END_PORTAL_FRAME)) {
                  found.add(m.immutable());
               }
            }
         }
         // Never fewer pads than already known: leaving the room (or a chunk that is still loading) must not forget it.
         if (found.size() >= TeleportMaze.MIN_PADS && found.size() >= this.maze.pads().size()) {
            this.maze.update(found);
         }
      }
      this.maze.walk(mc.player.getX(), mc.player.getZ());
   }

   private void mazeTeleport(ClientboundPlayerPositionPacket packet) {
      Minecraft mc = Minecraft.getInstance();
      if (this.maze.pads().isEmpty() || mc.player == null || !c().maze) {
         return;
      }
      PositionMoveRotation to = PositionMoveRotation.calculateAbsolute(PositionMoveRotation.of(mc.player), packet.change(), packet.relatives());
      Vec3 pos = to.position();
      if (Math.abs(pos.y - 69.5) <= 2.0) {
         this.maze.teleport(mc.player.getX(), mc.player.getZ(), pos.x, pos.z, to.yRot());
      }
   }

   // ---------------------------------------------------------------- Water Board

   private enum Lever {
      QUARTZ(5, 61, 5, "quartz_block"), GOLD(5, 61, 0, "gold_block"), COAL(5, 61, -5, "coal_block"),
      DIAMOND(-5, 61, 5, "diamond_block"), EMERALD(-5, 61, 0, "emerald_block"), CLAY(-5, 61, -5, "hardened_clay"),
      WATER(0, 60, -10, "water");

      final BlockPos rel;
      final String key;

      Lever(int x, int y, int z, String key) {
         this.rel = new BlockPos(x, y, z);
         this.key = key;
      }

      String nice() {
         return this == WATER ? "Water" : this.name().charAt(0) + this.name().substring(1).toLowerCase(java.util.Locale.ROOT);
      }
   }

   private int waterPattern = -1;
   private final Map<Lever, List<Double>> waterSolution = new EnumMap<>(Lever.class);
   private final Map<Lever, Integer> waterClicks = new EnumMap<>(Lever.class);
   private long waterStart = -1;

   /** Where each lever block really is (the table's spot or right next to it), once seen. */
   private final Map<Lever, BlockPos> waterLevers = new EnumMap<>(Lever.class);
   /** Each watched lever's state last tick. */
   private final Map<Lever, Boolean> waterPowered = new EnumMap<>(Lever.class);

   private BlockPos leverPos(Lever l) {
      BlockPos seen = this.waterLevers.get(l);
      return seen != null ? seen : real(l.rel, this.center, 360 - this.rotation);
   }

   private BlockPos findLever(ClientLevel lvl, Lever l) {
      BlockPos base = real(l.rel, this.center, 360 - this.rotation);
      if (lvl.getBlockState(base).getBlock() instanceof LeverBlock) {
         return base;
      }
      for (Direction d : Direction.values()) {
         if (lvl.getBlockState(base.relative(d)).getBlock() instanceof LeverBlock) {
            return base.relative(d);
         }
      }
      return null;
   }

   /**
    * Watches every lever's state, so flicks from anyone in the party count. When every lever goes back off at once after the
    * water was let in, the board was reset: forget the clicks and solve it again.
    */
   private void tickWater(ClientLevel lvl) {
      Map<Lever, Boolean> now = new EnumMap<>(Lever.class);
      for (Lever l : Lever.values()) {
         BlockPos p = this.waterLevers.get(l);
         if (p == null) {
            p = this.findLever(lvl, l);
            if (p == null) {
               continue;
            }
            this.waterLevers.put(l, p);
         }
         BlockState st = lvl.getBlockState(p);
         if (st.getBlock() instanceof LeverBlock) {
            now.put(l, st.getValue(LeverBlock.POWERED));
         }
      }
      int changed = 0;
      boolean allOff = !now.isEmpty();
      for (Map.Entry<Lever, Boolean> e : now.entrySet()) {
         Boolean before = this.waterPowered.get(e.getKey());
         if (before != null && before.booleanValue() != e.getValue().booleanValue()) {
            changed++;
         }
         allOff &= !e.getValue();
      }
      boolean anyClicked = !this.waterClicks.isEmpty();
      boolean waterWentOff = Boolean.TRUE.equals(this.waterPowered.get(Lever.WATER)) && Boolean.FALSE.equals(now.get(Lever.WATER));
      if (allOff && anyClicked && (changed >= 2 || waterWentOff)) {
         // Reset: the gates may have moved, so read the board again.
         this.waterClicks.clear();
         this.waterStart = -1;
         this.waterPattern = -1;
         this.waterPowered.clear();
         this.waterPowered.putAll(now);
         return;
      }
      for (Map.Entry<Lever, Boolean> e : now.entrySet()) {
         Boolean before = this.waterPowered.get(e.getKey());
         if (before != null && before.booleanValue() != e.getValue().booleanValue()) {
            if (e.getKey() == Lever.WATER && this.waterStart < 0) {
               this.waterStart = System.currentTimeMillis();
            }
            this.waterClicks.merge(e.getKey(), 1, Integer::sum);
         }
      }
      this.waterPowered.putAll(now);
   }

   /** Levers flicked an odd number of times more than the solution wants: one more flick puts them back. */
   private List<Lever> waterMistakes() {
      List<Lever> out = new ArrayList<>();
      for (Lever l : Lever.values()) {
         if (l == Lever.WATER) {
            continue;
         }
         List<Double> t = this.waterSolution.get(l);
         int extra = this.waterClicks.getOrDefault(l, 0) - (t == null ? 0 : t.size());
         if (extra > 0 && extra % 2 == 1) {
            out.add(l);
         }
      }
      return out;
   }

   private void solveWater(ClientLevel lvl) {
      if (!c().water) {
         return;
      }
      int rot = 360 - this.rotation;
      StringBuilder gates = new StringBuilder();
      for (int i = 0; i < 5; i++) {
         if (lvl.getBlockState(real(new BlockPos(0, 56, 4 - i), this.center, rot)).is(BlockTags.WOOL)) {
            gates.append(i);
         }
      }
      if (gates.length() != 3) {
         return;
      }
      int pattern;
      if (lvl.getBlockState(real(new BlockPos(-1, 77, 12), this.center, rot)).is(Blocks.TERRACOTTA)) {
         pattern = 0;
      } else if (lvl.getBlockState(real(new BlockPos(1, 78, 12), this.center, rot)).is(Blocks.EMERALD_BLOCK)) {
         pattern = 1;
      } else if (lvl.getBlockState(real(new BlockPos(-1, 78, 12), this.center, rot)).is(Blocks.DIAMOND_BLOCK)) {
         pattern = 2;
      } else if (lvl.getBlockState(real(new BlockPos(-1, 78, 12), this.center, rot)).is(Blocks.QUARTZ_BLOCK)) {
         pattern = 3;
      } else {
         return;
      }
      JsonElement d = data("waterSolutions.json");
      if (d == null) {
         return;
      }
      JsonElement byGates = d.getAsJsonObject().getAsJsonObject(String.valueOf(pattern)).get(gates.toString());
      if (byGates == null) {
         return;
      }
      this.waterSolution.clear();
      for (Map.Entry<String, JsonElement> e : byGates.getAsJsonObject().entrySet()) {
         for (Lever l : Lever.values()) {
            if (l.key.equals(e.getKey())) {
               List<Double> times = new ArrayList<>();
               for (JsonElement t : e.getValue().getAsJsonArray()) {
                  times.add(t.getAsDouble());
               }
               this.waterSolution.put(l, times);
            }
         }
      }
      this.waterPattern = pattern;
   }

   /** Remaining clicks in order: lever and time in seconds after the water lever. */
   private List<Object[]> waterOrder() {
      List<Object[]> out = new ArrayList<>();
      for (Map.Entry<Lever, List<Double>> e : this.waterSolution.entrySet()) {
         int done = this.waterClicks.getOrDefault(e.getKey(), 0);
         List<Double> t = e.getValue();
         for (int i = done; i < t.size(); i++) {
            out.add(new Object[]{e.getKey(), t.get(i)});
         }
      }
      out.sort(Comparator.comparingDouble(o -> (Double)o[1] + (o[0] == Lever.WATER ? 0.01 : 0)));
      return out;
   }

   // ---------------------------------------------------------------- Tic Tac Toe

   private final List<BlockPos> tttBest = new ArrayList<>();
   private int tttDirty;

   /**
    * Finds the board wherever it hangs in the room: the nine cells are the map frames plus the stone buttons on the same wall,
    * laid out three by three. Rows are read top to bottom and columns along the wall; minimax doesn't care which way round.
    */
   private void solveTtt(Minecraft mc) {
      this.tttBest.clear();
      if (!c().ttt) {
         return;
      }
      AABB area = new AABB(this.center.getX() - 20, this.center.getY() - 20, this.center.getZ() - 20,
         this.center.getX() + 20, this.center.getY() + 30, this.center.getZ() + 20);
      List<ItemFrame> frames = new ArrayList<>();
      for (ItemFrame f : mc.level.getEntitiesOfClass(ItemFrame.class, area)) {
         if (f.getItem().getItem() instanceof MapItem && f.getItem().has(DataComponents.MAP_ID)) {
            frames.add(f);
         }
      }
      if (frames.isEmpty() || frames.size() >= 9 || frames.size() % 2 == 0) {
         return; // no board yet, board full, or the other side's turn
      }
      // The wall most frames hang on is the board.
      Map<Long, List<ItemFrame>> byWall = new HashMap<>();
      for (ItemFrame f : frames) {
         Direction d = f.getDirection();
         int plane = d.getAxis().choose(f.blockPosition().getX(), f.blockPosition().getY(), f.blockPosition().getZ());
         byWall.computeIfAbsent(((long)d.ordinal() << 32) | (plane & 0xFFFFFFFFL), k -> new ArrayList<>()).add(f);
      }
      List<ItemFrame> wall = byWall.values().stream().max(Comparator.comparingInt(List::size)).orElse(List.of());
      if (wall.size() != frames.size()) {
         return; // stray maps elsewhere in the room would throw off whose turn it is
      }
      Direction facing = wall.get(0).getDirection();
      if (facing.getAxis() == Direction.Axis.Y) {
         return;
      }
      Direction along = facing.getClockWise();
      int minY = Integer.MAX_VALUE;
      int maxY = Integer.MIN_VALUE;
      int minH = Integer.MAX_VALUE;
      int maxH = Integer.MIN_VALUE;
      for (ItemFrame f : wall) {
         BlockPos bp = f.blockPosition();
         int h = along.getAxis().choose(bp.getX(), bp.getY(), bp.getZ());
         minY = Math.min(minY, bp.getY());
         maxY = Math.max(maxY, bp.getY());
         minH = Math.min(minH, h);
         maxH = Math.max(maxH, h);
      }
      // Buttons on the same wall near the frames fill in the empty cells.
      BlockPos ref = wall.get(0).blockPosition();
      List<BlockPos> buttons = new ArrayList<>();
      for (int dy = -3; dy <= 3; dy++) {
         for (int dh = -3; dh <= 3; dh++) {
            BlockPos bp = ref.relative(along, dh).above(dy);
            if (mc.level.getBlockState(bp).is(Blocks.STONE_BUTTON)) {
               int h = along.getAxis().choose(bp.getX(), bp.getY(), bp.getZ());
               if (Math.max(maxY, bp.getY()) - Math.min(minY, bp.getY()) <= 2 && Math.max(maxH, h) - Math.min(minH, h) <= 2) {
                  buttons.add(bp);
                  minY = Math.min(minY, bp.getY());
                  maxY = Math.max(maxY, bp.getY());
                  minH = Math.min(minH, h);
                  maxH = Math.max(maxH, h);
               }
            }
         }
      }
      if (maxY - minY != 2 || maxH - minH != 2) {
         return; // can't see the whole board yet
      }
      char[] board = "         ".toCharArray();
      for (ItemFrame f : wall) {
         MapId id = f.getItem().get(DataComponents.MAP_ID);
         MapItemSavedData md = id == null ? null : mc.level.getMapData(id);
         if (md == null) {
            continue;
         }
         BlockPos bp = f.blockPosition();
         int idx = (maxY - bp.getY()) * 3 + along.getAxis().choose(bp.getX(), bp.getY(), bp.getZ()) - minH;
         int color = md.colors[8256] & 0xFF;
         if (color == 114) {
            board[idx] = 'X';
         } else if (color == 33) {
            board[idx] = 'O';
         }
      }
      // A cell is always on the wall plane, at the row's height and the column's spot along the wall.
      boolean alongX = along.getAxis() == Direction.Axis.X;
      for (int idx : TicTacToe.bestMoves(board, 'O', 'X')) {
         int h = minH + idx % 3;
         this.tttBest.add(new BlockPos(alongX ? h : ref.getX(), maxY - idx / 3, alongX ? ref.getZ() : h));
      }
   }

   /** Plain minimax over the 3x3 board. */
   static final class TicTacToe {
      static boolean won(char[] b, char p) {
         int[][] lines = {{0, 1, 2}, {3, 4, 5}, {6, 7, 8}, {0, 3, 6}, {1, 4, 7}, {2, 5, 8}, {0, 4, 8}, {2, 4, 6}};
         for (int[] l : lines) {
            if (b[l[0]] == p && b[l[1]] == p && b[l[2]] == p) {
               return true;
            }
         }
         return false;
      }

      static int score(char[] b, char me, char opp, boolean myTurn, int depth) {
         if (won(b, me)) {
            return 10 - depth;
         }
         if (won(b, opp)) {
            return depth - 10;
         }
         boolean any = false;
         int best = myTurn ? Integer.MIN_VALUE : Integer.MAX_VALUE;
         for (int i = 0; i < 9; i++) {
            if (b[i] != ' ') {
               continue;
            }
            any = true;
            b[i] = myTurn ? me : opp;
            int s = score(b, me, opp, !myTurn, depth + 1);
            b[i] = ' ';
            best = myTurn ? Math.max(best, s) : Math.min(best, s);
         }
         return any ? best : 0;
      }

      static List<Integer> bestMoves(char[] b, char me, char opp) {
         List<Integer> out = new ArrayList<>();
         if (won(b, me) || won(b, opp)) {
            return out;
         }
         int best = Integer.MIN_VALUE;
         for (int i = 0; i < 9; i++) {
            if (b[i] != ' ') {
               continue;
            }
            b[i] = me;
            int s = score(b, me, opp, false, 1);
            b[i] = ' ';
            if (s > best) {
               best = s;
               out.clear();
            }
            if (s == best) {
               out.add(i);
            }
         }
         return out;
      }
   }

   // ---------------------------------------------------------------- Ice Path

   private static final int GRID = 19;
   private static final int MIN_OFF = -8;
   private int[][] iceGrid;
   private Silverfish iceFish;
   private int[] iceLast;
   private final List<Vec3[]> icePath = new ArrayList<>();

   private void tickIcePath(Minecraft mc) {
      if (!c().icePath) {
         return;
      }
      int rot = 360 - this.rotation;
      if (this.iceGrid == null) {
         this.iceGrid = new int[GRID][GRID];
         for (int z = 0; z < GRID; z++) {
            for (int x = 0; x < GRID; x++) {
               BlockPos p = real(new BlockPos(MIN_OFF + x, 67, MIN_OFF + z), this.center, rot);
               this.iceGrid[z][x] = mc.level.getBlockState(p).isAir() ? 0 : 1;
            }
         }
      }
      if (this.iceFish == null || this.iceFish.isRemoved()) {
         AABB box = new AABB(this.center.getX() - 10, 67, this.center.getZ() - 10, this.center.getX() + 10, 68, this.center.getZ() + 10);
         List<Silverfish> fish = mc.level.getEntitiesOfClass(Silverfish.class, box);
         if (fish.isEmpty()) {
            return;
         }
         this.iceFish = fish.get(0);
      }
      BlockPos fp = this.iceFish.blockPosition();
      BlockPos rel = DungeonScan.rotate(new BlockPos(fp.getX() - this.center.getX(), 0, fp.getZ() - this.center.getZ()), -rot);
      int gx = rel.getX() - MIN_OFF;
      int gz = rel.getZ() - MIN_OFF;
      if (gx < 0 || gx >= GRID || gz < 0 || gz >= GRID) {
         return;
      }
      int[] now = {gx, gz};
      if (this.iceLast != null && this.iceLast[0] == gx && this.iceLast[1] == gz) {
         return;
      }
      this.iceLast = now;
      if (!this.icePath.isEmpty()) {
         Vec3[] seg = this.icePath.get(0);
         if (Math.abs(this.iceFish.getX() - seg[1].x) + Math.abs(this.iceFish.getZ() - seg[1].z) <= 0.8) {
            this.icePath.remove(0);
            return;
         }
         double minX = Math.min(seg[0].x, seg[1].x) - 0.8;
         double maxX = Math.max(seg[0].x, seg[1].x) + 0.8;
         double minZ = Math.min(seg[0].z, seg[1].z) - 0.8;
         double maxZ = Math.max(seg[0].z, seg[1].z) + 0.8;
         double x = this.iceFish.getX();
         double z = this.iceFish.getZ();
         if (x >= minX && x <= maxX && z >= minZ && z <= maxZ) {
            return;
         }
      }
      List<int[]> path = this.iceBfs(now);
      if (path.size() < 2) {
         return;
      }
      this.icePath.clear();
      for (int i = 0; i + 1 < path.size(); i++) {
         this.icePath.add(new Vec3[]{this.iceWorld(path.get(i), rot), this.iceWorld(path.get(i + 1), rot)});
      }
   }

   private Vec3 iceWorld(int[] g, int rot) {
      BlockPos p = real(new BlockPos(MIN_OFF + g[0], 66, MIN_OFF + g[1]), this.center, rot);
      return new Vec3(p.getX() + 0.5, 67.5, p.getZ() + 0.5);
   }

   private List<int[]> iceBfs(int[] start) {
      int[][][] parent = new int[GRID][GRID][];
      ArrayDeque<int[]> q = new ArrayDeque<>();
      q.add(start);
      parent[start[1]][start[0]] = start;
      int[][] dirs = {{1, 0}, {-1, 0}, {0, 1}, {0, -1}};
      while (!q.isEmpty()) {
         int[] cur = q.poll();
         for (int[] d : dirs) {
            int steps = 1;
            while (true) {
               int nx = cur[0] + steps * d[0];
               int nz = cur[1] + steps * d[1];
               if (nx < 0 || nx >= GRID || nz < 0 || nz >= GRID || this.iceGrid[nz][nx] == 1) {
                  break;
               }
               steps++;
            }
            steps--;
            if (steps == 0) {
               continue;
            }
            int[] next = {cur[0] + steps * d[0], cur[1] + steps * d[1]};
            if (parent[next[1]][next[0]] != null) {
               continue;
            }
            parent[next[1]][next[0]] = cur;
            q.add(next);
            if (next[0] == 7 && next[1] == 18) {
               ArrayDeque<int[]> path = new ArrayDeque<>();
               int[] t = next;
               while (t != start) {
                  path.addFirst(t);
                  t = parent[t[1]][t[0]];
               }
               path.addFirst(start);
               return new ArrayList<>(path);
            }
         }
      }
      return List.of();
   }

   // ---------------------------------------------------------------- Ice Fill

   private final List<List<BlockPos>> iceFill = new ArrayList<>();
   private boolean iceFillStarted;

   private void solveIceFill(ClientLevel lvl) {
      this.iceFill.clear();
      int rot = 360 - this.rotation;
      BlockPos[] checkpoints = {real(new BlockPos(0, 69, -8), this.center, rot), real(new BlockPos(0, 70, -3), this.center, rot),
         real(new BlockPos(0, 71, 4), this.center, rot), real(new BlockPos(0, 71, 11), this.center, rot)};
      Set<BlockPos> ice = new HashSet<>();
      for (int dx = -22; dx <= 22; dx++) {
         for (int dz = -22; dz <= 22; dz++) {
            for (int y = 68; y <= 73; y++) {
               BlockPos p = new BlockPos(this.center.getX() + dx, y, this.center.getZ() + dz);
               BlockState s = lvl.getBlockState(p);
               if ((s.is(Blocks.ICE) || s.is(Blocks.PACKED_ICE)) && lvl.getBlockState(p.above()).isAir()) {
                  ice.add(p.above());
               }
            }
         }
      }
      if (ice.isEmpty()) {
         return;
      }
      this.iceFillStarted = true;
      // Separate the three boards.
      List<Set<BlockPos>> clusters = new ArrayList<>();
      Set<BlockPos> seen = new HashSet<>();
      for (BlockPos p : ice) {
         if (!seen.add(p)) {
            continue;
         }
         Set<BlockPos> cl = new HashSet<>();
         ArrayDeque<BlockPos> q = new ArrayDeque<>();
         q.add(p);
         while (!q.isEmpty()) {
            BlockPos cur = q.poll();
            cl.add(cur);
            for (Direction d : Direction.Plane.HORIZONTAL) {
               BlockPos n = cur.relative(d);
               if (ice.contains(n) && seen.add(n)) {
                  q.add(n);
               }
            }
         }
         clusters.add(cl);
      }
      clusters.sort(Comparator.comparingDouble(cl -> cl.stream().mapToDouble(p -> p.distSqr(checkpoints[0])).min().orElse(0)));
      List<Set<BlockPos>> boards = clusters.subList(0, Math.min(3, clusters.size()));
      List<Set<BlockPos>> copy = new ArrayList<>(boards);
      Thread t = new Thread(() -> {
         List<List<BlockPos>> out = new ArrayList<>();
         for (int i = 0; i < copy.size(); i++) {
            Set<BlockPos> spaces = copy.get(i);
            BlockPos cp0 = checkpoints[i];
            BlockPos cp1 = checkpoints[i + 1];
            BlockPos start = spaces.stream().min(Comparator.comparingDouble(p -> p.distSqr(cp0))).orElse(null);
            BlockPos end = spaces.stream().min(Comparator.comparingDouble(p -> p.distSqr(cp1))).orElse(null);
            List<BlockPos> path = IceFill.solve(spaces, start, end);
            if (path != null) {
               out.add(path);
            }
         }
         Minecraft.getInstance().execute(() -> {
            if (this.in("Ice Fill")) {
               this.iceFill.clear();
               this.iceFill.addAll(out);
            }
         });
      }, "VibeAddons-IceFill");
      t.setDaemon(true);
      t.start();
   }

   /** Path through every ice tile from start to end (a Hamiltonian path), by depth-first search with pruning. */
   static final class IceFill {
      static List<BlockPos> solve(Set<BlockPos> spaces, BlockPos start, BlockPos end) {
         if (start == null || end == null) {
            return null;
         }
         List<BlockPos> path = new ArrayList<>();
         Set<BlockPos> visited = new LinkedHashSet<>();
         path.add(start);
         visited.add(start);
         long deadline = System.currentTimeMillis() + 3000L;
         return dfs(spaces, start, end, path, visited, deadline) ? path : null;
      }

      private static boolean dfs(Set<BlockPos> spaces, BlockPos cur, BlockPos end, List<BlockPos> path, Set<BlockPos> visited, long deadline) {
         if (visited.size() == spaces.size()) {
            return cur.equals(end);
         }
         if (cur.equals(end) || System.currentTimeMillis() > deadline || !connected(spaces, visited, cur)) {
            return false;
         }
         List<BlockPos> next = new ArrayList<>();
         for (Direction d : Direction.Plane.HORIZONTAL) {
            BlockPos n = cur.relative(d);
            if (spaces.contains(n) && !visited.contains(n)) {
               next.add(n);
            }
         }
         // Fewest onward moves first (Warnsdorff): dead ends get used before they're cut off.
         next.sort(Comparator.comparingInt(n -> free(spaces, visited, n)));
         for (BlockPos n : next) {
            visited.add(n);
            path.add(n);
            if (dfs(spaces, n, end, path, visited, deadline)) {
               return true;
            }
            path.remove(path.size() - 1);
            visited.remove(n);
         }
         return false;
      }

      private static int free(Set<BlockPos> spaces, Set<BlockPos> visited, BlockPos p) {
         int n = 0;
         for (Direction d : Direction.Plane.HORIZONTAL) {
            BlockPos o = p.relative(d);
            if (spaces.contains(o) && !visited.contains(o)) {
               n++;
            }
         }
         return n;
      }

      /** All unvisited tiles still reachable from cur. */
      private static boolean connected(Set<BlockPos> spaces, Set<BlockPos> visited, BlockPos cur) {
         int remaining = spaces.size() - visited.size();
         Set<BlockPos> seen = new HashSet<>();
         ArrayDeque<BlockPos> q = new ArrayDeque<>();
         for (Direction d : Direction.Plane.HORIZONTAL) {
            BlockPos n = cur.relative(d);
            if (spaces.contains(n) && !visited.contains(n) && seen.add(n)) {
               q.add(n);
            }
         }
         while (!q.isEmpty()) {
            BlockPos p = q.poll();
            for (Direction d : Direction.Plane.HORIZONTAL) {
               BlockPos n = p.relative(d);
               if (spaces.contains(n) && !visited.contains(n) && seen.add(n)) {
                  q.add(n);
               }
            }
         }
         return seen.size() == remaining;
      }
   }

   // ---------------------------------------------------------------- Livid (F5 boss)

   private static final Map<Block, String> LIVIDS = new HashMap<>();
   private static final BlockPos LIVID_WOOL = new BlockPos(5, 108, 40);
   private java.util.UUID lividId;
   private long lividTimer = -1;

   static {
      LIVIDS.put(Blocks.WOOL.green(), "Frog Livid");
      LIVIDS.put(Blocks.WOOL.purple(), "Purple Livid");
      LIVIDS.put(Blocks.WOOL.gray(), "Doctor Livid");
      LIVIDS.put(Blocks.WOOL.blue(), "Scream Livid");
      LIVIDS.put(Blocks.WOOL.lime(), "Smile Livid");
      LIVIDS.put(Blocks.WOOL.red(), "Hockey Livid");
      LIVIDS.put(Blocks.WOOL.magenta(), "Crossed Livid");
      LIVIDS.put(Blocks.WOOL.yellow(), "Arcade Livid");
      LIVIDS.put(Blocks.WOOL.white(), "Vendetta Livid");
   }

   private void tickLivid(Minecraft mc) {
      if (!c().livid || Dungeon.floor() != 5 || !Dungeon.inBoss()) {
         return;
      }
      String target = LIVIDS.get(mc.level.getBlockState(LIVID_WOOL).getBlock());
      if (target == null) {
         return;
      }
      for (AbstractClientPlayer p : mc.level.players()) {
         if (p.getName().getString().equals(target)) {
            this.lividId = p.getUUID();
            return;
         }
      }
   }

   private void lividChat(String s) {
      if (c().livid && s.startsWith("[BOSS] Livid: Welcome, you've arrived right on time.")) {
         this.lividTimer = System.currentTimeMillis() + 17000L;
      }
   }

   private Entity livid() {
      Minecraft mc = Minecraft.getInstance();
      if (this.lividId == null || mc.level == null) {
         return null;
      }
      for (AbstractClientPlayer p : mc.level.players()) {
         if (p.getUUID().equals(this.lividId)) {
            return p;
         }
      }
      return null;
   }

   // ---------------------------------------------------------------- drawing

   private List<String> hudLines() {
      List<String> out = new ArrayList<>();
      long now = System.currentTimeMillis();
      if (this.in("Quiz") && this.quizStage > 0 && this.quizUntil > now && c().quiz && c().quizTimer) {
         out.add(String.format(java.util.Locale.ROOT, "§dQuiz §7(§f%d/3§7): §b%.1fs", this.quizStage, (this.quizUntil - now) / 1000.0));
      }
      if (this.in("Water Board") && this.waterPattern >= 0 && c().water) {
         for (Lever l : this.waterMistakes()) {
            out.add("§c§lUNDO §f" + l.nice() + " §7(flicked once too often)");
         }
         List<Object[]> order = this.waterOrder();
         for (int i = 0; i < Math.min(4, order.size()); i++) {
            Lever l = (Lever)order.get(i)[0];
            double t = (Double)order.get(i)[1];
            String when;
            if (this.waterStart < 0) {
               when = t == 0 ? "§a§lCLICK" : String.format(java.util.Locale.ROOT, "§e%.1fs", t);
            } else {
               double left = t - (now - this.waterStart) / 1000.0;
               when = left <= 0 ? "§a§lCLICK" : String.format(java.util.Locale.ROOT, "%s%.1fs", left < 2 ? "§c" : left < 6 ? "§e" : "§a", left);
            }
            out.add((i == 0 ? "§b» " : "§7  ") + "§f" + l.nice() + " §7" + when);
         }
      }
      if (this.lividTimer > now && c().livid) {
         out.add(String.format(java.util.Locale.ROOT, "§5Livid invulnerable: §e%.1fs", (this.lividTimer - now) / 1000.0));
      }
      return out;
   }

   private void render(LevelRenderContext ctx) {
      Minecraft mc = Minecraft.getInstance();
      if (!this.isEnabled() || mc.player == null || mc.level == null || !Dungeon.inDungeon()) {
         return;
      }
      Config c = c();
      float pt = mc.getDeltaTracker().getGameTimeDeltaPartialTick(false);
      Vec3 eye = mc.player.getEyePosition(pt).add(mc.player.getViewVector(pt).scale(0.6));
      boolean walls = c.throughWalls;
      Entity livid = c.livid ? this.livid() : null;
      if (livid != null && livid.isAlive()) {
         AABB b = livid.getBoundingBox();
         WorldBoxes.outline(ctx, b, 0xFF000000 | Palette.rgb(c.lividColor, 0), 2.5F, true);
         WorldBoxes.line(ctx, eye, b.getCenter(), 0xFF000000 | Palette.rgb(c.lividColor, 0), 2.0F, true);
      }
      if (c.blaze && !this.blazes.isEmpty()) {
         int[] cols = {0xFF55FF55, 0xFFFFFF55, 0xFFFF5555};
         for (int i = 0; i < Math.min(c.blazeCount, this.blazes.size()); i++) {
            AABB b = this.blazes.get(i);
            WorldBoxes.outline(ctx, b, cols[Math.min(i, 2)], 2.5F, true);
            if (i > 0) {
               WorldBoxes.line(ctx, this.blazes.get(i - 1).getCenter(), b.getCenter(), 0xFFFFFFFF, 1.5F, true);
            }
         }
      }
      if (c.maze && this.maze.cell(mc.player.getX(), mc.player.getZ()) >= 0 && !Dungeon.inBoss()) {
         for (TeleportMaze.Pad p : this.maze.pads()) {
            if (p.bad) {
               box(ctx, p.pos, 0xFF5555, false);
            }
         }
         TeleportMaze.Pad next = this.maze.next(mc.player.getX(), mc.player.getZ());
         if (next != null) {
            box(ctx, next.pos, 0x55FF55, true);
            if (c.mazeTracer) {
               WorldBoxes.line(ctx, eye, Vec3.atCenterOf(next.pos).add(0, 0.3125, 0), 0xFF55FF55, 2.0F, true);
            }
         }
      }
      if (!this.entered) {
         return;
      }
      if (c.weirdos) {
         if (this.weirdoCorrect != null) {
            box(ctx, this.weirdoCorrect, 0x55FF55, walls);
         }
         for (BlockPos p : this.weirdoWrong) {
            box(ctx, p, 0xFF5555, false);
         }
      }
      if (c.beams) {
         for (Object[] bm : this.beams) {
            BlockPos s = (BlockPos)bm[0];
            BlockPos e = (BlockPos)bm[1];
            if (!mc.level.getBlockState(s).is(Blocks.SEA_LANTERN) && !mc.level.getBlockState(e).is(Blocks.SEA_LANTERN)) {
               continue;
            }
            int rgb = (Integer)bm[2];
            box(ctx, s, rgb, walls);
            box(ctx, e, rgb, walls);
            WorldBoxes.line(ctx, Vec3.atCenterOf(s), Vec3.atCenterOf(e), 0xFF000000 | rgb, 2.0F, walls);
         }
      }
      if (c.boulder && !this.boulder.isEmpty()) {
         for (int i = 0; i < (c.boulderAll ? this.boulder.size() : 1); i++) {
            BlockPos[] b = this.boulder.get(i);
            AABB big = new AABB(b[0].getX() - 1, b[0].getY() - 1, b[0].getZ() - 1, b[0].getX() + 2, b[0].getY() + 2, b[0].getZ() + 2);
            WorldBoxes.filled(ctx, big, 0x405555FF, true);
            WorldBoxes.outline(ctx, big, 0xFF5555FF, 2.0F, true);
            box(ctx, b[1], 0xFF5555, true);
         }
      }
      if (c.quiz && this.quizPos != null && this.quizCorrect >= 0 && this.quizCorrect < 3) {
         box(ctx, this.quizPos[this.quizCorrect], 0x55FFFF, true);
      }
      if (c.water && this.waterPattern >= 0) {
         for (Lever l : this.waterMistakes()) {
            BlockPos p = this.leverPos(l);
            box(ctx, p, 0xFF5555, true);
            WorldBoxes.text(ctx, Vec3.atCenterOf(p).add(0, 1.2, 0), "§c§lUNDO", 1.4F, true);
         }
         List<Object[]> order = this.waterOrder();
         if (!order.isEmpty()) {
            Vec3 first = Vec3.atCenterOf(this.leverPos((Lever)order.get(0)[0]));
            WorldBoxes.line(ctx, eye, first, 0xFF55FF55, 2.5F, true);
            box(ctx, BlockPos.containing(first), 0x55FF55, true);
            if (order.size() > 1 && order.get(1)[0] != order.get(0)[0]) {
               Vec3 second = Vec3.atCenterOf(this.leverPos((Lever)order.get(1)[0]));
               WorldBoxes.line(ctx, first, second, 0xFFFFFF55, 1.5F, true);
            }
            if (c.waterTimes) {
               // Every flick time floats above its lever, soonest at the bottom.
               Map<Lever, Integer> stacked = new EnumMap<>(Lever.class);
               for (Object[] o : order) {
                  Lever l = (Lever)o[0];
                  int row = stacked.merge(l, 1, Integer::sum) - 1;
                  double left = this.waterStart < 0 ? (Double)o[1] : (Double)o[1] - (System.currentTimeMillis() - this.waterStart) / 1000.0;
                  String s = left <= 0 ? "§a§lCLICK" : String.format(java.util.Locale.ROOT, "%s%.1fs", this.waterStart < 0 ? "§e" : left < 2 ? "§c" : left < 6 ? "§e" : "§a", left);
                  WorldBoxes.text(ctx, Vec3.atCenterOf(this.leverPos(l)).add(0, 0.8 + row * 0.35, 0), s, 1.2F, true);
               }
            }
         }
      }
      if (c.ttt) {
         for (BlockPos p : this.tttBest) {
            if (mc.level.getBlockState(p).is(Blocks.STONE_BUTTON)) {
               box(ctx, p, 0x55FF55, true);
            }
         }
      }
      if (c.icePath && !this.icePath.isEmpty() && this.iceFish != null && !this.iceFish.isRemoved()) {
         for (int i = 0; i < this.icePath.size(); i++) {
            Vec3[] s = this.icePath.get(i);
            WorldBoxes.line(ctx, s[0], s[1], i == 0 ? 0xFF55FF55 : 0xFFFF5555, 4.0F, true);
         }
      }
      if (c.iceFill) {
         for (List<BlockPos> path : this.iceFill) {
            for (int i = 0; i + 1 < path.size(); i++) {
               Vec3 a = Vec3.atBottomCenterOf(path.get(i)).add(0, 0.05, 0);
               Vec3 b = Vec3.atBottomCenterOf(path.get(i + 1)).add(0, 0.05, 0);
               WorldBoxes.line(ctx, a, b, 0xFF55FF55, 2.5F, true);
            }
         }
      }
   }

   private static void box(LevelRenderContext ctx, BlockPos p, int rgb, boolean walls) {
      AABB b = new AABB(p);
      WorldBoxes.filled(ctx, b, 0x50000000 | rgb, walls);
      WorldBoxes.outline(ctx, b, 0xFF000000 | rgb, 2.0F, walls);
   }

   @Override
   protected void onToggle(boolean enabled) {
      if (enabled) {
         RoomDb.ensureLoaded();
      } else {
         this.exitRoom();
      }
   }

   // ---------------------------------------------------------------- config

   public static final class Config {
      private static Config instance;
      public HudPos hudPos = new HudPos(0.5F, 0.3F);
      public boolean throughWalls = true;
      public boolean blaze = true;
      public boolean blazeDoneMessage = false;
      public int blazeCount = 3;
      public boolean weirdos = true;
      public boolean beams = true;
      public boolean boulder = true;
      public boolean boulderAll = false;
      public boolean quiz = true;
      public boolean quizTimer = true;
      public boolean quizBlockWrong = true;
      public boolean maze = true;
      public boolean mazeTracer = true;
      public boolean water = true;
      public boolean waterTimes = true;
      public boolean ttt = true;
      public boolean tttBlockWrong = false;
      public boolean icePath = true;
      public boolean iceFill = true;
      public boolean livid = true;
      public int lividColor = 6;

      public static Config get() {
         if (instance == null) {
            instance = JsonConfig.load("puzzlesolvers", Config.class, Config::new);
         }
         return instance;
      }

      public void save() {
         JsonConfig.save("puzzlesolvers", this);
      }
   }

   static final class SettingsScreen extends VibeScreen {
      SettingsScreen(Screen parent) {
         super("Puzzle Solvers", parent);
      }

      @Override
      protected void buildRows() {
         Config c = Config.get();
         this.rows.add(new Toggle("Enabled", INSTANCE::isEnabled, INSTANCE::setEnabled));
         this.rows.add(new Toggle("Highlights through walls", () -> c.throughWalls, v -> c.throughWalls = v));
         this.rows.add(new Link("Move puzzle info (quiz / water timers)", () -> "Edit GUI", () -> new HudEditorScreen(this)));
         this.rows.add(new Header("Blaze"));
         this.rows.add(new Toggle("Blaze order", () -> c.blaze, v -> c.blaze = v));
         this.rows.add(new Slider("Blazes to show", 1, 10, 1, () -> c.blazeCount, v -> c.blazeCount = (int)Math.round(v), v -> String.valueOf(Math.round(v))));
         this.rows.add(new Toggle("\"Blaze Done!\" party message", () -> c.blazeDoneMessage, v -> c.blazeDoneMessage = v));
         this.rows.add(new Header("Rooms"));
         this.rows.add(new Toggle("Three Weirdos", () -> c.weirdos, v -> c.weirdos = v));
         this.rows.add(new Toggle("Creeper Beams", () -> c.beams, v -> c.beams = v));
         this.rows.add(new Toggle("Boulder", () -> c.boulder, v -> c.boulder = v));
         this.rows.add(new Toggle("Boulder: show every move", () -> c.boulderAll, v -> c.boulderAll = v));
         this.rows.add(new Toggle("Quiz", () -> c.quiz, v -> c.quiz = v));
         this.rows.add(new Toggle("Quiz timer", () -> c.quizTimer, v -> c.quizTimer = v));
         this.rows.add(new Toggle("Quiz: block wrong answers (sneak to override)", () -> c.quizBlockWrong, v -> c.quizBlockWrong = v));
         this.rows.add(new Toggle("Teleport Maze", () -> c.maze, v -> c.maze = v));
         this.rows.add(new Toggle("Teleport Maze tracer", () -> c.mazeTracer, v -> c.mazeTracer = v));
         this.rows.add(new Toggle("Water Board", () -> c.water, v -> c.water = v));
         this.rows.add(new Toggle("Water Board: times above levers", () -> c.waterTimes, v -> c.waterTimes = v));
         this.rows.add(new Toggle("Tic Tac Toe", () -> c.ttt, v -> c.ttt = v));
         this.rows.add(new Toggle("Tic Tac Toe: block wrong buttons", () -> c.tttBlockWrong, v -> c.tttBlockWrong = v));
         this.rows.add(new Toggle("Ice Path", () -> c.icePath, v -> c.icePath = v));
         this.rows.add(new Toggle("Ice Fill", () -> c.iceFill, v -> c.iceFill = v));
         this.rows.add(new Header("Floor 5"));
         this.rows.add(new Toggle("Livid finder", () -> c.livid, v -> c.livid = v));
         this.rows.add(new ColorPicker("Livid colour", () -> c.lividColor, v -> c.lividColor = v));
         this.rows.add(new Header("Room data"));
         this.rows.add(new Link("Room data", RoomDb::status, () -> null));
      }

      @Override
      protected boolean canReset() {
         return true;
      }

      @Override
      protected boolean reset() {
         JsonConfig.assign(Config.get(), new Config());
         this.rebuild();
         return true;
      }

      @Override
      protected void save() {
         Config.get().save();
      }
   }
}
