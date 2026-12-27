package com.vibeaddons.features.dungeons;

import com.mojang.blaze3d.platform.InputConstants;
import com.vibeaddons.VibeAddons;
import com.vibeaddons.core.Category;
import com.vibeaddons.core.Feature;
import com.vibeaddons.core.JsonConfig;
import com.vibeaddons.core.render.WorldBoxes;
import com.vibeaddons.core.ui.HudMessage;
import com.vibeaddons.core.ui.Palette;
import com.vibeaddons.core.ui.VibeScreen;
import com.vibeaddons.core.util.Chat;
import com.vibeaddons.core.util.Dungeon;
import com.vibeaddons.core.util.SafeEvents;
import com.vibeaddons.features.dungeons.WaypointStore.Place;
import com.vibeaddons.features.dungeons.WaypointStore.Waypoint;
import com.vibeaddons.features.dungeons.map.DungeonScan;
import com.vibeaddons.features.dungeons.map.RoomDb;
import java.util.ArrayList;
import java.util.Collection;
import java.util.List;
import java.util.Locale;
import java.util.Optional;
import java.util.function.Supplier;
import net.fabricmc.fabric.api.event.client.player.ClientPreAttackCallback;
import net.fabricmc.fabric.api.client.keymapping.v1.KeyMappingHelper;
import net.fabricmc.fabric.api.client.rendering.v1.level.LevelRenderContext;
import net.minecraft.client.KeyMapping;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.screens.PauseScreen;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.core.BlockPos;
import net.minecraft.network.chat.Component;
import net.minecraft.network.chat.MutableComponent;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.phys.HitResult;
import net.minecraft.world.phys.Vec3;

/**
 * Dungeon Waypoints: your own waypoints in dungeon rooms. The editor puts one on every block you left click; they are kept
 * per room (see {@link WaypointStore}), so they are on the same blocks every run.
 */
public final class DungeonWaypoints extends Feature {
   public static final DungeonWaypoints INSTANCE = new DungeonWaypoints();
   private static final String[] MODES = {"Outline", "Filled outline", "Filled"};
   private static final double REACH = 32.0;
   private static final int DISABLED = 0x868E96;
   private static final String HINT = "§dEditing waypoints: §fLeft click §7add  §fRight click §7options  §fEsc §7done";

   private boolean editing;
   private Object editLevel;
   /** When the editor's hint goes back up after another message, or 0. */
   private long hintAt;
   private KeyMapping editKey;

   private DungeonWaypoints() {
      super("dungeonwaypoints", "Dungeon Waypoints", "Your own waypoints in dungeon rooms. Click blocks to place them, they stay on the same blocks every run", Category.DUNGEONS, false);
   }

   @Override
   public String icon() {
      return "⚑";
   }

   @Override
   public int iconColor() {
      return 0xFF63E6BE;
   }

   @Override
   public Screen createSettingsScreen(Screen parent) {
      return new SettingsScreen(parent);
   }

   private static Config c() {
      return Config.get();
   }

   @Override
   public void init() {
      Config.get();
      WaypointStore.get();
      this.editKey = KeyMappingHelper.registerKeyMapping(new KeyMapping("key.vibeaddons.dungeonwaypoints", InputConstants.Type.KEYSYM,
         InputConstants.UNKNOWN.getValue(), VibeAddons.KEY_CATEGORY));
      ClientPreAttackCallback.EVENT.register((mc, player, clicks) -> {
         if (!this.editing) {
            return false;
         }
         if (clicks != 0) {
            try {
               this.leftClick(mc);
            } catch (Throwable t) {
               this.stopEditing("§cSomething went wrong, stopped editing");
            }
         }
         // Never hits or breaks anything while editing.
         return true;
      });
      SafeEvents.START_CLIENT_TICK.register(this::startTick);
      SafeEvents.END_CLIENT_TICK.register(this::endTick);
      SafeEvents.COLLECT_SUBMITS.register(this::render);
   }

   @Override
   protected void onToggle(boolean enabled) {
      if (enabled) {
         RoomDb.ensureLoaded();
      } else if (this.editing) {
         this.stopEditing("§7Stopped editing waypoints");
      }
   }

   // ---------------------------------------------------------------- where things are

   /** The room a block is in, or null while it isn't recognised yet. */
   private static Place placeAt(BlockPos pos) {
      if (Dungeon.inBoss()) {
         return bossPlace();
      }
      return place(DungeonScan.roomAt(pos.getX() + 0.5, pos.getZ() + 0.5));
   }

   private static Place bossPlace() {
      int floor = Dungeon.floor();
      return floor < 1 ? null : new Place("Boss F" + floor, BlockPos.ZERO, 0);
   }

   private static Place place(DungeonScan.Unique room) {
      return room == null || room.rotation == null || room.clay == null ? null : new Place(room.name, room.clay, room.rotation);
   }

   /** The rooms to draw right now. */
   private static List<Place> places() {
      if (!Dungeon.inDungeon()) {
         return List.of();
      }
      if (Dungeon.inBoss()) {
         Place boss = bossPlace();
         return boss == null ? List.of() : List.of(boss);
      }
      if (c().onlyRoom) {
         Place here = place(DungeonScan.currentRoom);
         return here == null ? List.of() : List.of(here);
      }
      List<Place> out = new ArrayList<>();
      for (DungeonScan.Unique u : DungeonScan.uniques()) {
         Place p = place(u);
         if (p != null) {
            out.add(p);
         }
      }
      return out;
   }

   private static BlockHitResult target(Minecraft mc) {
      return mc.player != null && mc.player.pick(REACH, 1.0F, false) instanceof BlockHitResult hit && hit.getType() == HitResult.Type.BLOCK ? hit : null;
   }

   private record Aimed(String room, Waypoint waypoint) {
   }

   /** The waypoint you're looking at, also when its block is gone (opened doors, taken items). */
   private static Aimed aimed(Minecraft mc, BlockHitResult hit) {
      Vec3 eye = mc.player.getEyePosition();
      Vec3 end = eye.add(mc.player.getViewVector(1.0F).scale(REACH));
      double best = hit == null ? REACH : eye.distanceTo(hit.getLocation()) + 0.01;
      Aimed found = null;
      for (Place p : places()) {
         for (Waypoint w : WaypointStore.get().in(p.room())) {
            AABB box = new AABB(p.toWorld(w.rel()));
            Optional<Vec3> at = box.clip(eye, end);
            double d = box.contains(eye) ? 0.0 : at.isPresent() ? eye.distanceTo(at.get()) : Double.MAX_VALUE;
            if (d <= best) {
               best = d;
               found = new Aimed(p.room(), w);
            }
         }
      }
      return found;
   }

   // ---------------------------------------------------------------- editor

   private void startEditing() {
      Minecraft mc = Minecraft.getInstance();
      if (!Dungeon.inDungeon()) {
         Chat.mod("§cJoin a dungeon first, then edit your waypoints in there.");
         return;
      }
      if (!this.isEnabled()) {
         this.setEnabled(true);
      }
      this.editing = true;
      this.editLevel = mc.level;
      this.hintAt = 1L;
   }

   private void stopEditing(String message) {
      this.editing = false;
      this.hintAt = 0L;
      HudMessage.show(message, 2000L);
   }

   private void say(String message) {
      HudMessage.show(message, 2000L);
      this.hintAt = System.currentTimeMillis() + 2000L;
   }

   private void leftClick(Minecraft mc) {
      BlockHitResult hit = target(mc);
      if (hit == null) {
         return;
      }
      BlockPos pos = hit.getBlockPos();
      Place place = placeAt(pos);
      if (place == null) {
         this.say(RoomDb.loaded() ? "§cThis room isn't recognised yet, try again in a moment" : "§cRoom data is still loading, try again in a moment");
         return;
      }
      if (WaypointStore.get().at(place, pos) != null) {
         this.say("§7There's already a waypoint here, right click it for options");
         return;
      }
      int n = WaypointStore.get().add(place, pos);
      WaypointStore.save();
      this.say("§aAdded waypoint " + n + " §7in " + place.room());
   }

   private void startTick(Minecraft mc) {
      if (!this.editing || mc.player == null || mc.gui.screen() != null) {
         return;
      }
      Aimed a = aimed(mc, target(mc));
      if (a == null || !mc.options.keyUse.consumeClick()) {
         return;
      }
      // Taken before the game sees it, so it doesn't also use the block or your item.
      while (mc.options.keyUse.consumeClick()) {
      }
      mc.gui.setScreen(new WaypointScreen(null, a.room(), a.waypoint()));
   }

   private void endTick(Minecraft mc) {
      while (this.editKey.consumeClick()) {
         if (this.editing) {
            this.stopEditing("§7Stopped editing waypoints");
         } else {
            this.startEditing();
         }
      }
      if (!this.editing) {
         return;
      }
      if (mc.level != this.editLevel || mc.player == null) {
         this.stopEditing("§7Stopped editing waypoints");
         return;
      }
      // Tabbing out also opens the pause menu; that isn't Esc.
      if (mc.gui.screen() instanceof PauseScreen && mc.isWindowActive()) {
         mc.gui.setScreen(null);
         this.stopEditing("§aWaypoints saved");
         return;
      }
      if (this.hintAt != 0L && System.currentTimeMillis() >= this.hintAt) {
         this.hintAt = 0L;
         HudMessage.show(HINT, 3_600_000L);
      }
   }

   // ---------------------------------------------------------------- drawing

   private void render(LevelRenderContext ctx) {
      Minecraft mc = Minecraft.getInstance();
      if (!this.isEnabled() || mc.level == null || mc.player == null) {
         return;
      }
      Config c = c();
      Vec3 cam = ctx.levelState().cameraRenderState.pos;
      for (Place p : places()) {
         List<Waypoint> list = WaypointStore.get().in(p.room());
         for (int i = 0; i < list.size(); i++) {
            Waypoint w = list.get(i);
            if (!w.enabled && !this.editing) {
               continue;
            }
            int line = w.enabled ? Palette.rgb(w.ownColor ? w.color : c.outlineColor) & 0xFFFFFF : DISABLED;
            int fill = w.enabled ? Palette.rgb(w.ownColor ? w.color : c.fillColor) & 0xFFFFFF : DISABLED;
            BlockPos pos = p.toWorld(w.rel());
            // A hair bigger than the block, so the faces don't flicker against it.
            AABB box = new AABB(pos).inflate(0.002);
            if (c.mode != 0) {
               WorldBoxes.filled(ctx, box, Math.round(c.opacity * 2.55F) << 24 | fill, c.throughWalls);
            }
            if (c.mode != 2) {
               WorldBoxes.outline(ctx, box, 0xFF000000 | line, c.lineWidth, c.throughWalls);
            }
            Component label = label(w, i + 1, c.mode == 2 ? fill : line);
            if (label != null) {
               Vec3 at = new Vec3(pos.getX() + 0.5, pos.getY() + 1.35, pos.getZ() + 0.5);
               // Grows with distance so it stays readable.
               float scale = c.textSize * (float)Math.max(1.0, at.distanceTo(cam) / 10.0);
               WorldBoxes.text(ctx, at, label, 0xFFFFFF, scale, c.throughWalls);
            }
         }
      }
      if (this.editing && mc.gui.screen() == null) {
         BlockHitResult hit = target(mc);
         if (hit != null) {
            WorldBoxes.outline(ctx, new AABB(hit.getBlockPos()).inflate(0.01), 0xFFFFFFFF, 2.0F, true);
         }
      }
   }

   private static Component label(Waypoint w, int number, int rgb) {
      Config c = c();
      boolean name = c.names && w.showName && !w.name.isBlank();
      boolean num = c.numbers && w.showNumber;
      if (!num && !name) {
         return null;
      }
      MutableComponent out = Component.empty();
      if (num) {
         out.append(Component.literal(String.valueOf(number)).withColor(rgb));
      }
      if (name) {
         out.append(Component.literal((num ? " " : "") + w.name));
      }
      return out;
   }

   // ---------------------------------------------------------------- settings

   public static final class Config {
      private static Config instance;
      /** Index into MODES. */
      public int mode = 1;
      // Palette indices.
      public int outlineColor = 21;
      public int fillColor = 21;
      public int opacity = 35;
      public float lineWidth = 2.0F;
      public boolean throughWalls = true;
      public boolean onlyRoom = true;
      public boolean names = true;
      public boolean numbers = true;
      public float textSize = 1.5F;

      public static Config get() {
         if (instance == null) {
            instance = JsonConfig.load("dungeonwaypoints", Config.class, Config::new);
         }
         return instance;
      }

      public void save() {
         JsonConfig.save("dungeonwaypoints", this);
      }
   }

   private static String title(String room, Waypoint w) {
      int n = WaypointStore.get().number(room, w);
      return w.name.isBlank() ? "Waypoint " + n : n + ". " + w.name;
   }

   static final class SettingsScreen extends VibeScreen {
      SettingsScreen(Screen parent) {
         super("Dungeon Waypoints", parent);
      }

      @Override
      protected void buildRows() {
         Config c = Config.get();
         this.rows.add(new Toggle("Enabled", INSTANCE::isEnabled, INSTANCE::setEnabled));
         this.rows.add(new Action(INSTANCE.editing ? "Stop editing" : "Edit waypoints", () -> {
            this.save();
            Minecraft.getInstance().gui.setScreen(null);
            if (INSTANCE.editing) {
               INSTANCE.stopEditing("§7Stopped editing waypoints");
            } else {
               INSTANCE.startEditing();
            }
         }) {
            @Override
            protected String value() {
               return "›";
            }
         });
         this.rows.add(new Keybind("Edit key", INSTANCE.editKey));
         Place here = Dungeon.inBoss() ? bossPlace() : Dungeon.inDungeon() ? place(DungeonScan.currentRoom) : null;
         if (here != null) {
            this.rows.add(new Link("This room", () -> count(here.room()), () -> new RoomScreen(this, here.room())));
         }
         this.rows.add(new Link("All rooms", () -> String.valueOf(WaypointStore.get().rooms.size()), () -> new RoomsScreen(this)));
         this.rows.add(new Header("Share"));
         if (here != null) {
            this.rows.add(new ShareRow(this, "Copy this room", () -> copy(List.of(here.room()))));
         }
         this.rows.add(new ShareRow(this, "Copy all rooms", () -> copy(WaypointStore.get().rooms.keySet())));
         this.rows.add(new ShareRow(this, "Import from clipboard", DungeonWaypoints::paste));
         this.rows.add(new Header("Look"));
         this.rows.add(new Dropdown("Style", MODES, () -> c.mode, v -> c.mode = v));
         this.rows.add(new ColorPicker("Outline colour", () -> c.outlineColor, v -> c.outlineColor = v));
         this.rows.add(new ColorPicker("Fill colour", () -> c.fillColor, v -> c.fillColor = v));
         this.rows.add(new Slider("Fill opacity", 5, 100, 5, () -> c.opacity, v -> c.opacity = (int)Math.round(v), v -> Math.round(v) + "%"));
         this.rows.add(new Slider("Line width", 1.0, 6.0, 0.5, () -> c.lineWidth, v -> c.lineWidth = (float)v, v -> String.format(Locale.ROOT, "%.1f", v)));
         this.rows.add(new Toggle("Through walls", () -> c.throughWalls, v -> c.throughWalls = v));
         this.rows.add(new Toggle("Only the room you're in", () -> c.onlyRoom, v -> c.onlyRoom = v));
         this.rows.add(new Header("Text"));
         this.rows.add(new Toggle("Numbers", () -> c.numbers, v -> c.numbers = v));
         this.rows.add(new Toggle("Names", () -> c.names, v -> c.names = v));
         this.rows.add(new Slider("Text size", 0.5, 3.0, 0.1, () -> c.textSize, v -> c.textSize = (float)v, v -> String.format(Locale.ROOT, "%.1f", v)));
      }

      @Override
      protected boolean canReset() {
         return true;
      }

      /** Only the look: your waypoints stay. */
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

   /** Copies a share code for these rooms. Returns what to show on the button. */
   private static String copy(Collection<String> rooms) {
      int n = rooms.stream().mapToInt(r -> WaypointStore.get().in(r).size()).sum();
      if (n == 0) {
         return "No waypoints";
      }
      Minecraft.getInstance().keyboardHandler.setClipboard(WaypointShare.encode(WaypointStore.get(), rooms, c()));
      return "Copied " + n;
   }

   private static String paste() {
      if (!RoomDb.loaded()) {
         RoomDb.ensureLoaded();
         return "Loading rooms, try again";
      }
      try {
         WaypointShare.Result r = WaypointShare.decode(WaypointStore.get(), Minecraft.getInstance().keyboardHandler.getClipboard(), RoomDb::nameLike);
         WaypointStore.save();
         return r.added() == 0 ? "Already have them" : "Added " + r.added();
      } catch (RuntimeException e) {
         return "No waypoint code copied";
      }
   }

   /** Button that shows how it went for a moment. */
   private static final class ShareRow extends VibeScreen.Action {
      private final Supplier<String> action;
      private String result = "";
      private long until;

      ShareRow(VibeScreen screen, String label, Supplier<String> action) {
         screen.super(label, () -> {
         });
         this.action = action;
      }

      @Override
      protected void click(double mx, double my) {
         this.result = this.action.get();
         this.until = System.currentTimeMillis() + 2500L;
      }

      @Override
      protected String value() {
         return System.currentTimeMillis() < this.until ? this.result : "›";
      }
   }

   private static String count(String room) {
      return String.valueOf(WaypointStore.get().in(room).size());
   }

   /** Every room that has waypoints. */
   private static final class RoomsScreen extends VibeScreen {
      RoomsScreen(Screen parent) {
         super("Waypoint Rooms", parent);
      }

      @Override
      protected void buildRows() {
         if (WaypointStore.get().rooms.isEmpty()) {
            this.rows.add(new Header("No waypoints yet"));
         }
         for (String room : WaypointStore.get().rooms.keySet()) {
            this.rows.add(new Link(room, () -> count(room), () -> new RoomScreen(this, room)));
         }
      }
   }

   /** One room's waypoints: show or hide each, or open its options. */
   private static final class RoomScreen extends VibeScreen {
      private final String room;

      RoomScreen(Screen parent, String room) {
         super(room, parent);
         this.room = room;
      }

      @Override
      protected void buildRows() {
         List<Waypoint> list = WaypointStore.get().in(this.room);
         if (list.isEmpty()) {
            this.rows.add(new Header("No waypoints in this room"));
            return;
         }
         this.rows.add(new Header("Show"));
         this.rows.add(new Toggle("All", () -> list.stream().allMatch(w -> w.enabled), v -> list.forEach(w -> w.enabled = v)));
         for (Waypoint w : list) {
            this.rows.add(new Toggle(title(this.room, w), () -> w.enabled, v -> w.enabled = v));
         }
         this.rows.add(new ShareRow(this, "Copy this room", () -> copy(List.of(this.room))));
         this.rows.add(new Header("Options"));
         for (Waypoint w : list) {
            this.rows.add(new Link(title(this.room, w), () -> "", () -> new WaypointScreen(this, this.room, w)));
         }
      }

      @Override
      protected void save() {
         WaypointStore.save();
      }
   }

   /** One waypoint's name, number, colour and on/off. */
   private static final class WaypointScreen extends VibeScreen {
      private final String room;
      private final Waypoint waypoint;

      WaypointScreen(Screen parent, String room, Waypoint waypoint) {
         super("Waypoint", parent);
         this.room = room;
         this.waypoint = waypoint;
      }

      @Override
      protected void buildRows() {
         Waypoint w = this.waypoint;
         WaypointStore store = WaypointStore.get();
         this.rows.add(new Toggle("Show waypoint", () -> w.enabled, v -> w.enabled = v));
         this.rows.add(new TextInput("Name", "None", 32, () -> w.name, v -> w.name = v));
         this.rows.add(new Toggle("Show name", () -> w.showName, v -> w.showName = v));
         this.rows.add(new Toggle("Show number", () -> w.showNumber, v -> w.showNumber = v));
         int count = store.in(this.room).size();
         if (count > 1) {
            this.rows.add(new Slider("Number", 1, count, 1, () -> store.number(this.room, w), v -> store.renumber(this.room, w, (int)Math.round(v)),
               v -> String.valueOf(Math.round(v))));
         }
         this.rows.add(new Toggle("Own colour", () -> w.ownColor, v -> w.ownColor = v));
         this.rows.add(new ColorPicker("Colour", () -> w.color, v -> {
            w.color = v;
            w.ownColor = true;
         }));
         this.rows.add(new Action("Delete waypoint", () -> {
            store.remove(this.room, w);
            this.onClose();
         }) {
            @Override
            protected String value() {
               return "✕";
            }
         });
      }

      @Override
      protected void save() {
         WaypointStore.save();
      }
   }
}
