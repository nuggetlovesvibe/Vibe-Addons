package com.vibeaddons.features.dungeons;

import com.mojang.blaze3d.platform.InputConstants;
import com.vibeaddons.VibeAddons;
import com.vibeaddons.core.Category;
import com.vibeaddons.core.Feature;
import com.vibeaddons.core.JsonConfig;
import com.vibeaddons.core.hud.HudEditorScreen;
import com.vibeaddons.core.hud.HudLayout;
import com.vibeaddons.core.hud.HudPos;
import com.vibeaddons.core.hud.PosElement;
import com.vibeaddons.core.ui.Palette;
import com.vibeaddons.core.ui.VibeScreen;
import com.vibeaddons.core.util.Chat;
import com.vibeaddons.core.util.ContainerHooks;
import com.vibeaddons.core.util.Dungeon;
import com.vibeaddons.core.util.F7;
import com.vibeaddons.core.util.PacketHooks;
import com.vibeaddons.core.util.SafeEvents;
import com.vibeaddons.core.util.Skyblock;
import com.vibeaddons.features.dungeons.terminals.PendingClicks;
import com.vibeaddons.features.dungeons.terminals.Term;
import com.vibeaddons.features.dungeons.terminals.Term.Click;
import com.vibeaddons.features.dungeons.terminals.TermSim;
import it.unimi.dsi.fastutil.ints.Int2ObjectOpenHashMap;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.concurrent.ThreadLocalRandom;
import java.util.regex.Matcher;
import java.util.regex.Pattern;
import net.fabricmc.fabric.api.client.command.v2.ClientCommands;
import net.fabricmc.fabric.api.client.command.v2.ClientCommandRegistrationCallback;
import net.fabricmc.fabric.api.client.rendering.v1.hud.VanillaHudElements;
import net.fabricmc.fabric.api.event.player.AttackEntityCallback;
import net.fabricmc.fabric.api.event.player.UseEntityCallback;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.Font;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.client.gui.screens.inventory.AbstractContainerScreen;
import net.minecraft.client.resources.sounds.SimpleSoundInstance;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.network.HashedStack;
import net.minecraft.network.protocol.game.ClientboundContainerClosePacket;
import net.minecraft.network.protocol.game.ClientboundContainerSetContentPacket;
import net.minecraft.network.protocol.game.ClientboundContainerSetSlotPacket;
import net.minecraft.network.protocol.game.ClientboundOpenScreenPacket;
import net.minecraft.network.protocol.game.ClientboundSoundPacket;
import net.minecraft.network.protocol.game.ServerboundContainerClickPacket;
import net.minecraft.resources.Identifier;
import net.minecraft.sounds.SoundEvent;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.entity.decoration.ArmorStand;
import net.minecraft.world.inventory.ContainerInput;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;

/**
 * Terminal Solvers: NoammAddons' Floor 7 terminal solver (https://github.com/Noamm9/NoammAddons, CC0), all of it.
 * A custom terminal menu that shows only what to click (with its own size, gaps, slot style and colours), clicks
 * on the hovered solution or with the drop key, first-click delay, click break recovery, click and completion
 * sounds, Auto Terminal with click orders and Melody skip, a fake inventory-walk HUD, and the Terminal Simulator
 * (/termsim).
 */
public final class TerminalSolvers extends Feature {
   public static final TerminalSolvers INSTANCE = new TerminalSolvers();
   static final String[] SLOT_STYLES = {"Rect", "Bordered rect", "Button"};
   static final String[] CLICK_ORDERS = {"None", "Random", "Human", "Skizo"};
   static final String[] SKIP_MODES = {"Edges", "All"};
   private static final Pattern TERMINAL_DONE = Pattern.compile("^(\\w{1,16}) activated a terminal! \\((\\d)/(\\d)\\)$");

   // Listener state (NoammAddons' TerminalListener).
   public static boolean inTerm;
   public static Term handler;
   private static String title = "";
   public static int windowId = -1;
   private static int pendingWindow = -1;
   private static Term pendingHandler;
   private static String pendingTitle = "";
   public static final Map<Integer, ItemStack> ITEMS = new HashMap<>();
   private static final PendingClicks PENDING = new PendingClicks();
   private static long openTime;
   private static int fcDelay;
   private static int interactCooldown;
   private static boolean cancelSound;
   private static long lastDrop;
   private static boolean resetNextTick;

   // Layout.
   private static Integer minCol;
   private static Integer minRow;
   private static Integer hoveredSlot;

   // Auto Terminal.
   private static Integer autoLastSlot;
   private static long autoLastTime;
   private static int autoDelay;
   private static Integer humanLast;

   private TerminalSolvers() {
      super("terminalsolvers", "Terminal Solvers", "NoammAddons' F7 terminal solver: custom menu, sounds, auto terminal and a simulator", Category.DUNGEONS, false);
   }

   @Override
   public String icon() {
      return "▤";
   }

   @Override
   public int iconColor() {
      return 0xFF66D9EF;
   }

   @Override
   public Screen createSettingsScreen(Screen parent) {
      return new SettingsScreen(parent);
   }

   public static Config c() {
      return Config.get();
   }

   static HudPos invWalkDefault() {
      HudPos p = new HudPos(0.5F, 0.4F);
      p.scale = 3.0F;
      return p;
   }

   public static int argb(int palette, int alphaPct) {
      int a = Math.round(Math.max(0, Math.min(100, alphaPct)) * 2.55F);
      return a << 24 | Palette.rgb(palette, (System.currentTimeMillis() % 4000L) / 4000.0F);
   }

   public static boolean enabled(Term t) {
      Config c = c();
      return INSTANCE.isEnabled() && t != null && (t == Term.NUMBERS ? c.numbers : t == Term.COLORS ? c.colors : t == Term.MELODY ? c.melody
         : t == Term.RUBIX ? c.rubix : t == Term.RED_GREEN ? c.redGreen : c.startsWith);
   }

   private static boolean autoEnabled(Term t) {
      Config c = c();
      return INSTANCE.isEnabled() && c.auto && t != null && (t == Term.NUMBERS ? c.autoNumbers : t == Term.COLORS ? c.autoColors
         : t == Term.MELODY ? c.autoMelody : t == Term.RUBIX ? c.autoRubix : t == Term.RED_GREEN ? c.autoRedGreen : c.autoStartsWith);
   }

   private static boolean p3sim() {
      Minecraft mc = Minecraft.getInstance();
      return mc.getCurrentServer() != null && mc.getCurrentServer().ip.toLowerCase(Locale.ROOT).contains("p3sim");
   }

   /** Terminals only count in the F7 boss, or off SkyBlock (practice servers). */
   private static boolean inTerminalArea() {
      return Dungeon.inBoss() && Dungeon.floor() == 7 || !Skyblock.inSkyblock() || p3sim();
   }

   @Override
   public void init() {
      Config.get();
      PacketHooks.register(packet -> {
         if (!this.isEnabled()) {
            return false;
         }
         if (packet instanceof ClientboundOpenScreenPacket p) {
            String t = p.getTitle().getString();
            Term h = inTerminalArea() ? Term.fromTitle(t) : null;
            if (inTerm && h != null && h == handler && t.equals(title) && !resetNextTick && !ITEMS.isEmpty()) {
               // The server re-sent the terminal that is already open: keep what was solved and clicked.
               windowId = pendingWindow = p.getContainerId();
               return false;
            }
            if (inTerm) {
               reset();
            }
            pendingWindow = h == null ? -1 : p.getContainerId();
            pendingHandler = h;
            pendingTitle = t;
            if (h != null) {
               begin(); // the custom menu takes over from the very first frame, before the items arrive
            }
         } else if (packet instanceof ClientboundContainerSetContentPacket p && p.containerId() == pendingWindow && pendingHandler != null) {
            open(p.items());
         } else if (packet instanceof ClientboundContainerSetSlotPacket p) {
            onSlot(p);
         } else if (packet instanceof ClientboundContainerClosePacket && inTerm) {
            resetNextTick = true;
         } else if (packet instanceof ClientboundSoundPacket p) {
            return cancelSound(p);
         }
         return false;
      });
      ContainerHooks.CLOSE.add(() -> {
         // The screen this terminal replaces also closes, after the terminal took over: that must not wipe it.
         Minecraft mc = Minecraft.getInstance();
         if (inTerm && (mc.player == null || mc.player.containerMenu.containerId != windowId)) {
            reset();
         }
      });
      ContainerHooks.REPLACE.add((screen, g, mx, my) -> {
         Term h = handler;
         if (!inTerm || h == null) {
            return false;
         }
         if (autoEnabled(h) && c().fakeInvWalk) {
            return true; // the HUD shows the progress instead
         }
         if (!enabled(h) || !c().customMenu) {
            return false;
         }
         render(g, h, ITEMS, mx, my);
         return true;
      });
      ContainerHooks.CLICKS.add((screen, e) -> {
         Term h = handler;
         if (!inTerm || h == null) {
            return false;
         }
         if (autoEnabled(h)) {
            return true;
         }
         if (!enabled(h) || !c().customMenu) {
            return false;
         }
         click(h);
         return true;
      });
      ContainerHooks.KEYS.add((screen, e) -> {
         Term h = handler;
         if (!inTerm || h == null || !(enabled(h) && c().customMenu || autoEnabled(h))) {
            return false;
         }
         Minecraft mc = Minecraft.getInstance();
         if (e.key() == InputConstants.KEY_ESCAPE || mc.options.keyInventory.matches(e)) {
            return false;
         }
         if (mc.options.keyDrop.matches(e) && !autoEnabled(h)) {
            long now = System.currentTimeMillis();
            if (now - lastDrop >= 1000L / Math.max(1, c().maxCps)) {
               lastDrop = now;
               click(h);
            }
         }
         return true;
      });
      // Don't re-open a terminal while one is opening (double clicks on the armor stand).
      UseEntityCallback.EVENT.register((player, level, hand, entity, hit) -> blockInteract(entity));
      AttackEntityCallback.EVENT.register((player, level, hand, entity, hit) -> blockInteract(entity));
      // Detection through ChatBus: Chat Replacements' "Hide useless" hides "X activated a terminal!", which starved
      // the GAME event and silenced the completion sound.
      com.vibeaddons.core.util.ChatBus.listen((msg, overlay) -> {
         if (overlay || !this.isEnabled() || !c().sounds) {
            return;
         }
         Matcher m = TERMINAL_DONE.matcher(Skyblock.strip(msg.getString()).trim());
         Minecraft mc = Minecraft.getInstance();
         if (m.matches() && mc.player != null && m.group(1).equals(mc.player.getName().getString())) {
            cancelSound = true;
            playCompletion();
         }
      });
      SafeEvents.END_CLIENT_TICK.register(mc -> {
         try {
            this.tick(mc);
         } catch (Throwable ignored) {
         }
      });
      HudLayout.register(new PosElement("Auto Terminal - Fake InvWalk", () -> c().invWalkPos, invWalkDefault(), () -> 120, () -> 20,
         g -> drawInvWalk(g, Term.NUMBERS, true), () -> c().save(), () -> this.isEnabled() && c().auto && c().fakeInvWalk));
      SafeEvents.attachElementAfter(VanillaHudElements.OVERLAY_MESSAGE, VibeAddons.id("terminal_invwalk"), (g, delta) -> {
         Minecraft mc = Minecraft.getInstance();
         Term h = TermSim.current() != null ? TermSim.current().terminal : handler;
         if (!this.isEnabled() || !c().auto || !c().fakeInvWalk || h == null || !autoEnabled(h) || mc.gui.screen() instanceof HudEditorScreen
            || (TermSim.current() == null && !inTerm)) {
            return;
         }
         int w = mc.getWindow().getGuiScaledWidth();
         int hh = mc.getWindow().getGuiScaledHeight();
         g.pose().pushMatrix();
         g.pose().translate(c().invWalkPos.x(w), c().invWalkPos.y(hh));
         g.pose().scale(c().invWalkPos.scale, c().invWalkPos.scale);
         drawInvWalk(g, h, false);
         g.pose().popMatrix();
      });
      ClientCommandRegistrationCallback.EVENT.register((dispatcher, ctx) -> dispatcher.register(
         ClientCommands.literal("termsim")
            .executes(x -> {
               TermSim.openSelector();
               return 1;
            })
            .then(ClientCommands.argument("terminal", com.mojang.brigadier.arguments.StringArgumentType.word())
               .suggests((x, b) -> {
                  for (TermSim s : TermSim.ALL) {
                     b.suggest(s.key());
                  }
                  b.suggest("random");
                  return b.buildFuture();
               })
               .executes(x -> {
                  String n = com.mojang.brigadier.arguments.StringArgumentType.getString(x, "terminal");
                  TermSim s = "random".equalsIgnoreCase(n) ? TermSim.random() : TermSim.byKey(n);
                  if (s == null) {
                     Chat.mod("§cUnknown terminal");
                  } else {
                     TermSim.open(s);
                  }
                  return 1;
               }))));
   }

   private static InteractionResult blockInteract(net.minecraft.world.entity.Entity entity) {
      if (!INSTANCE.isEnabled() || !c().blockDoubleOpen || !(entity instanceof ArmorStand a)
         || !"Inactive Terminal".equals(Skyblock.strip(a.getDisplayName().getString()))) {
         return InteractionResult.PASS;
      }
      if (interactCooldown > 0 || windowId != -1) {
         return InteractionResult.FAIL;
      }
      interactCooldown = 15;
      return InteractionResult.PASS;
   }

   // ---------------------------------------------------------------- listener

   /** The terminal's window is opening: show the custom menu straight away (its items follow in the next packet). */
   private static void begin() {
      Term h = pendingHandler;
      int win = pendingWindow;
      String t = pendingTitle;
      reset();
      resetNextTick = false; // a close packet for the previous window must not wipe this one
      inTerm = true;
      handler = h;
      title = t;
      windowId = win;
      openTime = System.currentTimeMillis();
      fcDelay = randomIn(c().fcDelayMin, c().fcDelayMax);
   }

   private static void open(List<ItemStack> items) {
      Term h = pendingHandler;
      if (!inTerm || handler != h || windowId != pendingWindow) {
         begin();
      } else if (!ITEMS.isEmpty()) {
         refresh(h, items); // the whole menu again, mid-terminal: clicks on their way still count
         return;
      }
      ITEMS.clear();
      PENDING.clear();
      h.reset();
      for (int i = 0; i < Math.min(items.size(), h.slotCount); i++) {
         ITEMS.put(i, items.get(i));
      }
      if (h == Term.MELODY) {
         for (Map.Entry<Integer, ItemStack> e : new ArrayList<>(ITEMS.entrySet())) {
            h.solve(ITEMS, title, e.getKey(), e.getValue());
         }
      } else {
         h.solve(ITEMS, title, 0, ItemStack.EMPTY);
      }
      cancelSound = false;
      resetLayout();
   }

   private static void onSlot(ClientboundContainerSetSlotPacket p) {
      Term h = handler;
      if (!inTerm || h == null || p.getContainerId() != windowId || p.getSlot() < 0 || p.getSlot() >= h.slotCount) {
         return;
      }
      ItemStack item = p.getItem();
      if (h == Term.MELODY && item.is(Items.STAINED_GLASS_PANE.black())) {
         // Keep the map current: a pane turning black means the old lime / magenta one is gone.
         ITEMS.put(p.getSlot(), item);
         return;
      }
      if (item.is(Items.STAINED_GLASS_PANE.black())) {
         return;
      }
      setItem(h, p.getSlot(), item);
      if (h != Term.MELODY) {
         solvePending(h, p.getSlot(), item);
      } else {
         h.solve(ITEMS, title, p.getSlot(), item);
         autoLastSlot = null;
      }
   }

   private static void refresh(Term h, List<ItemStack> items) {
      for (int i = 0; i < Math.min(items.size(), h.slotCount); i++) {
         setItem(h, i, items.get(i));
      }
      if (h == Term.MELODY) {
         for (Map.Entry<Integer, ItemStack> e : new ArrayList<>(ITEMS.entrySet())) {
            h.solve(ITEMS, title, e.getKey(), e.getValue());
         }
      } else {
         solvePending(h, 0, ItemStack.EMPTY);
      }
   }

   private static void setItem(Term h, int slot, ItemStack item) {
      ItemStack old = ITEMS.put(slot, item);
      if (h == Term.RUBIX) {
         int answered = PendingClicks.rubixAnswered(Term.Rubix.index(old), Term.Rubix.index(item), PENDING.on(slot), Term.Rubix.ORDER.length);
         PENDING.confirm(slot, answered, System.currentTimeMillis());
      }
   }

   /** Solves from the server's items, drops the clicks they already show, and predicts the ones still on their way. */
   private static void solvePending(Term h, int slot, ItemStack item) {
      h.solve(ITEMS, title, slot, item);
      for (Click c : PENDING.clicks()) {
         if (h != Term.RUBIX && h.solution.stream().noneMatch(s -> s.slot() == c.slot())) {
            PENDING.confirm(c.slot(), 1, System.currentTimeMillis());
         } else {
            h.predict(c);
         }
      }
   }

   private static boolean cancelSound(ClientboundSoundPacket p) {
      if (!c().sounds || !inTerm && !cancelSound) {
         return false;
      }
      SoundEvent s = p.getSound().value();
      boolean match = p3sim() ? s == SoundEvents.EXPERIENCE_ORB_PICKUP && p.getVolume() == 1.0F && p.getPitch() == 1.0F
         : s == SoundEvents.NOTE_BLOCK_PLING.value() && p.getVolume() == 8.0F && Math.abs(p.getPitch() - 4.047619F) < 1.0E-4F;
      if (match) {
         cancelSound = false;
      }
      return match;
   }

   public static boolean firstClickDelay() {
      return System.currentTimeMillis() - openTime < fcDelay;
   }

   private static void reset() {
      inTerm = false;
      handler = null;
      title = "";
      ITEMS.clear();
      PENDING.clear();
      windowId = -1;
      openTime = 0;
      fcDelay = 0;
      for (Term t : Term.ALL) {
         t.reset();
      }
      autoLastSlot = null;
      autoLastTime = 0;
      autoDelay = 0;
      humanLast = null;
      resetLayout();
   }

   public static void resetLayout() {
      minCol = null;
      minRow = null;
      hoveredSlot = null;
   }

   public static int randomIn(int a, int b) {
      int lo = Math.min(a, b);
      int hi = Math.max(a, b);
      return lo >= hi ? lo : ThreadLocalRandom.current().nextInt(lo, hi + 1);
   }

   private void tick(Minecraft mc) {
      if (resetNextTick) {
         resetNextTick = false;
         reset();
      }
      if (interactCooldown > 0) {
         interactCooldown--;
      }
      Term h = handler;
      if (inTerm && !(mc.gui.screen() instanceof AbstractContainerScreen<?> s && s.getMenu().containerId == windowId)) {
         reset(); // something else took the terminal's place
      }
      long now = System.currentTimeMillis();
      PENDING.tick(now, F7.serverTicks());
      if (inTerm && h != null && mc.player != null && PENDING.expire(now, c().breakTimeout, h == Term.NUMBERS)) {
         // Hypixel dropped a click: read the menu again.
         refresh(h, mc.player.containerMenu.getItems());
         autoLastSlot = null;
      }
      autoTick();
      melodyTick();
   }

   // ---------------------------------------------------------------- clicking

   private static Click hoveredClick(Term h) {
      Integer slot = hoveredSlot;
      if (slot == null) {
         return null;
      }
      Click c = h.clickFor(slot);
      if (c != null) {
         h.predict(c);
      }
      return c;
   }

   private static void click(Term h) {
      if (firstClickDelay()) {
         return;
      }
      Click c = hoveredClick(h);
      if (c != null) {
         send(c);
      }
   }

   public static void send(Click c) {
      Minecraft mc = Minecraft.getInstance();
      var conn = mc.getConnection();
      if (conn == null || mc.player == null || windowId == -1) {
         return;
      }
      conn.send(new ServerboundContainerClickPacket(windowId, mc.player.containerMenu.getStateId(), (short)c.slot(),
         (byte)(c.btn() == 0 ? 2 : c.btn()), c.btn() == 0 ? ContainerInput.CLONE : ContainerInput.PICKUP, new Int2ObjectOpenHashMap<>(),
         HashedStack.create(ItemStack.EMPTY, conn.decoratedHashOpsGenenerator())));
      if (handler != null) {
         handler.onSlotClick(c.slot());
         if (handler != Term.MELODY) {
            PENDING.add(c, System.currentTimeMillis());
         }
      }
      playClick();
   }

   // ---------------------------------------------------------------- Auto Terminal

   private static Term autoHandler() {
      TermSim s = TermSim.current();
      return s != null ? s.terminal : handler;
   }

   private static boolean autoFcDelay() {
      return TermSim.current() != null ? TermSim.firstClickDelay() : firstClickDelay();
   }

   private static void autoClickRaw(Click c) {
      if (TermSim.current() != null) {
         TermSim.click(c);
      } else {
         send(c);
      }
   }

   private static void autoTick() {
      Term h = autoHandler();
      if (h == null || h == Term.MELODY || !autoEnabled(h) || h.solution.isEmpty() || autoFcDelay()) {
         return;
      }
      if (TermSim.current() == null && !inTerm) {
         return;
      }
      long now = System.currentTimeMillis();
      if (now - autoLastTime < autoDelay) {
         return;
      }
      autoLastTime = now;
      autoDelay = randomIn(c().autoDelayMin, c().autoDelayMax);
      Click raw;
      if (h == Term.NUMBERS) {
         raw = h.solution.getFirst();
      } else {
         raw = switch (c().clickOrder) {
            case 1 -> h.solution.get(ThreadLocalRandom.current().nextInt(h.solution.size()));
            case 2 -> human(h, false);
            case 3 -> human(h, true);
            default -> h.solution.getFirst();
         };
      }
      if (autoLastSlot != null && autoLastSlot == raw.slot() && h != Term.RUBIX) {
         return;
      }
      Click fin = h == Term.RUBIX ? h.clickFor(raw.slot()) : raw;
      if (fin == null) {
         return;
      }
      autoLastSlot = fin.slot();
      h.predict(fin);
      autoClickRaw(fin);
   }

   /** NoammAddons' HumanClickOrder: nearest to the last click, preferring crowded spots (Skizo: the opposite). */
   private static Click human(Term h, boolean worst) {
      int last = humanLast != null ? humanLast : h.slotCount / 2;
      List<Click> list = new ArrayList<>(h.solution);
      java.util.Collections.shuffle(list);
      java.util.Comparator<Click> cmp = (a, b) -> {
         int d = Double.compare(dist2(a.slot(), last), dist2(b.slot(), last));
         return d != 0 ? d : Integer.compare(neighbours(a.slot(), h.solution), neighbours(b.slot(), h.solution));
      };
      Click sel = worst ? java.util.Collections.max(list.reversed(), cmp) : java.util.Collections.min(list, cmp);
      humanLast = sel.slot();
      return sel;
   }

   private static int neighbours(int slot, List<Click> all) {
      int n = 0;
      for (Click o : all) {
         if (o.slot() != slot && dist2(slot, o.slot()) <= 400.0) {
            n++;
         }
      }
      return n;
   }

   private static double dist2(int a, int b) {
      double dx = (a % 9 - b % 9) * 18.0;
      double dy = (a / 9 - b / 9) * 18.0;
      return dx * dx + dy * dy;
   }

   /** Scheduled Melody skip clicks: {ticks left, slot, window}. */
   private static final List<long[]> DELAYED = new ArrayList<>();

   private static void melodyTick() {
      for (int i = DELAYED.size() - 1; i >= 0; i--) {
         long[] d = DELAYED.get(i);
         if (--d[0] <= 0) {
            DELAYED.remove(i);
            boolean still = TermSim.current() != null ? TermSim.current().terminal == Term.MELODY
               : inTerm && handler == Term.MELODY && windowId == d[2];
            if (still) {
               autoClickRaw(new Click((int)d[1]));
            }
         }
      }
      Config c = c();
      Term h = autoHandler();
      if (h != Term.MELODY || !autoEnabled(h) || c.melodyFcDelay && autoFcDelay()) {
         return;
      }
      if (System.currentTimeMillis() - autoLastTime < 250) {
         return;
      }
      Term.Melody m = Term.MELODY;
      if (m.current == null || m.correct == null || m.buttonRow == null || !m.current.equals(m.correct)) {
         return;
      }
      int row = m.buttonRow;
      int slot = row * 9 + 16;
      if (TermSim.current() == null && autoLastSlot != null && autoLastSlot == slot) {
         return;
      }
      autoClickRaw(new Click(slot));
      autoLastTime = System.currentTimeMillis();
      autoLastSlot = slot;
      if (row == 2 || !c.melodySkip) {
         return;
      }
      if (!c.melodySkipFirstRow && row == 0 && m.current != 4) {
         return;
      }
      if (!(c.melodySkipMode == 1 || c.melodySkipMode == 0 && (m.current == 0 || m.current == 4))) {
         return;
      }
      DELAYED.add(new long[]{1, slot + 9, windowId});
      if (row < 2) {
         DELAYED.add(new long[]{2, slot + 18, windowId});
      }
   }

   private static void drawInvWalk(GuiGraphicsExtractor g, Term h, boolean preview) {
      Font font = Minecraft.getInstance().font;
      int max = preview ? h.gridW * h.gridH : h.max();
      int done = preview ? 4 : h.completed();
      String t = "§3In Terminal (" + h.name + ")";
      g.text(font, t, -font.width(t) / 2, 0, 0xFFFFFFFF, true);
      if (max > 0) {
         String p = "§b[" + Math.max(0, Math.min(done, max)) + "/" + max + "]" + h.suffix();
         g.text(font, p, -font.width(p) / 2, 10, 0xFFFFFFFF, true);
      }
   }

   // ---------------------------------------------------------------- sounds

   static void play(String id, float volume, float pitch) {
      try {
         Identifier key = Identifier.parse(id.trim());
         SoundEvent s = BuiltInRegistries.SOUND_EVENT.getValue(key);
         if (s == null) {
            s = SoundEvent.createVariableRangeEvent(key);
         }
         Minecraft.getInstance().getSoundManager().play(SimpleSoundInstance.forUI(s, pitch, volume));
      } catch (Throwable ignored) {
      }
   }

   public static void playClick() {
      Config c = c();
      if (INSTANCE.isEnabled() && c.sounds) {
         play(c.clickSound, c.clickVolume, c.clickPitch);
      }
   }

   public static void playCompletion() {
      Config c = c();
      if (INSTANCE.isEnabled() && c.sounds) {
         play(c.doneSound, c.doneVolume, c.donePitch);
      }
   }

   // ---------------------------------------------------------------- custom menu

   public static float spanFor(int count) {
      return count * 16.0F + (count - 1) * c().slotGap;
   }

   static void fill(GuiGraphicsExtractor g, float x, float y, float w, float h, int col) {
      if ((col >>> 24) == 0 || w <= 0 || h <= 0) {
         return;
      }
      g.pose().pushMatrix();
      g.pose().translate(x, y);
      g.pose().scale(w, h);
      g.fill(0, 0, 1, 1, col);
      g.pose().popMatrix();
   }

   static void border(GuiGraphicsExtractor g, float x, float y, float w, float h, int col) {
      fill(g, x, y, w, 1, col);
      fill(g, x, y + h - 1, w, 1, col);
      fill(g, x, y, 1, h, col);
      fill(g, x + w - 1, y, 1, h, col);
   }

   private static int darker(int argb) {
      int r = Math.round((argb >> 16 & 255) * 0.7F);
      int gr = Math.round((argb >> 8 & 255) * 0.7F);
      int b = Math.round((argb & 255) * 0.7F);
      return argb & 0xFF000000 | r << 16 | gr << 8 | b;
   }

   private static int brighter(int argb) {
      int r = Math.min(255, Math.round((argb >> 16 & 255) * 1.3F + 20));
      int gr = Math.min(255, Math.round((argb >> 8 & 255) * 1.3F + 20));
      int b = Math.min(255, Math.round((argb & 255) * 1.3F + 20));
      return argb & 0xFF000000 | r << 16 | gr << 8 | b;
   }

   public static void drawSlot(GuiGraphicsExtractor g, float x, float y, int color, float w, float h) {
      switch (c().slotStyle) {
         case 1 -> {
            fill(g, x, y, w, h, 40 << 24 | color & 0xFFFFFF);
            border(g, x, y, w, h, color);
         }
         case 2 -> {
            int base = darker(color);
            fill(g, x, y, w, h, base);
            fill(g, x, y, w, 1, brighter(base));
            fill(g, x, y, 1, h, brighter(base));
            fill(g, x, y + h - 1, w, 1, darker(base));
            fill(g, x + w - 1, y, 1, h, darker(base));
         }
         default -> fill(g, x, y, w, h, color);
      }
   }

   public static void drawCenteredText(GuiGraphicsExtractor g, String text, float x, float y) {
      Font font = Minecraft.getInstance().font;
      g.pose().pushMatrix();
      g.pose().translate(x + 8, y + 8 - font.lineHeight / 2.0F);
      g.text(font, text, -font.width(text) / 2, 0, argb(c().textColor, 100), true);
      g.pose().popMatrix();
   }

   private static void rainbowBorder(GuiGraphicsExtractor g, float x, float y, float w, float h, double speed, int alpha) {
      float perim = 2 * (w + h);
      int steps = 64;
      float off = (float)(System.currentTimeMillis() / 1000.0 * speed % 1.0);
      for (int i = 0; i < steps; i++) {
         float a = (float)i / steps;
         float b = (float)(i + 1) / steps;
         int col = alpha << 24 | java.awt.Color.HSBtoRGB((a + off) % 1.0F, 0.8F, 1.0F) & 0xFFFFFF;
         segment(g, x, y, w, h, a * perim, b * perim, col);
      }
   }

   /** Fills the part of the border between two distances along its perimeter (clockwise from the top-left). */
   private static void segment(GuiGraphicsExtractor g, float x, float y, float w, float h, float d0, float d1, int col) {
      float[][] edges = {{x, y, w, 0}, {x + w - 1, y, 0, h}, {x + w, y + h - 1, -w, 0}, {x, y + h, 0, -h}};
      float start = 0;
      for (float[] e : edges) {
         float len = Math.abs(e[2]) + Math.abs(e[3]);
         float a = Math.max(d0, start);
         float b = Math.min(d1, start + len);
         if (b > a) {
            float t0 = (a - start) / len;
            float t1 = (b - start) / len;
            float x0 = e[0] + e[2] * t0;
            float y0 = e[1] + e[3] * t0;
            float x1 = e[0] + e[2] * t1;
            float y1 = e[1] + e[3] * t1;
            fill(g, Math.min(x0, x1), Math.min(y0, y1), Math.max(1, Math.abs(x1 - x0)), Math.max(1, Math.abs(y1 - y0)), col);
         }
         start += len;
      }
   }

   /** NoammAddons' terminal menu: only the solution, centred, at its own scale. Also used by the simulator. */
   public static void render(GuiGraphicsExtractor g, Term h, Map<Integer, ItemStack> items, int mouseX, int mouseY) {
      Config c = c();
      Minecraft mc = Minecraft.getInstance();
      Font font = mc.font;
      float guiScale = (float)mc.getWindow().getGuiScale();
      float ui = 3.0F * c.scale / guiScale;
      float sw = mc.getWindow().getGuiScaledWidth() / ui;
      float sh = mc.getWindow().getGuiScaledHeight() / ui;
      float gap = c.slotGap;
      float pad = c.padding;
      float width = h.gridW * 16 + (h.gridW - 1) * gap;
      float height = h.gridH * 16 + (h.gridH - 1) * gap;
      float ox = sw / 2 - width / 2;
      float oy = sh / 2 - height / 2;
      float mx = mouseX / ui - ox;
      float my = mouseY / ui - oy;
      g.pose().pushMatrix();
      g.pose().scale(ui, ui);
      g.pose().translate(ox, oy);
      if (c.titleAlpha > 0) {
         g.pose().pushMatrix();
         g.pose().translate(width / 2, -15 - pad);
         g.pose().scale(1.2F, 1.2F);
         g.text(font, h.name, -font.width(h.name) / 2, 0, argb(c.titleColor, c.titleAlpha), true);
         g.pose().popMatrix();
      }
      fill(g, -pad, -pad, width + pad * 2, height + pad * 2, argb(c.background, c.backgroundAlpha));
      if (c.borderAlpha > 0) {
         if (c.rainbowBorder) {
            rainbowBorder(g, -pad, -pad, width + pad * 2, height + pad * 2, c.rainbowSpeed, Math.round(c.borderAlpha * 2.55F));
         } else {
            border(g, -pad, -pad, width + pad * 2, height + pad * 2, argb(c.border, c.borderAlpha));
         }
      }
      if ((minCol == null || minRow == null) && !h.solution.isEmpty()) {
         int mc0 = Integer.MAX_VALUE;
         int mr0 = Integer.MAX_VALUE;
         for (Click k : h.solution) {
            mc0 = Math.min(mc0, k.slot() % 9);
            mr0 = Math.min(mr0, k.slot() / 9);
         }
         minCol = mc0;
         minRow = mr0;
      }
      int col0 = minCol == null ? 0 : minCol;
      int row0 = minRow == null ? 0 : minRow;
      java.util.function.IntFunction<float[]> pos = slot -> new float[]{(slot % 9 - col0) * (16 + gap), (slot / 9 - row0) * (16 + gap)};
      if (mx < 0 || my < 0 || mx > width || my > height) {
         hoveredSlot = null;
      } else {
         float cell = 16 + gap;
         hoveredSlot = ((int)(my / cell) + row0) * 9 + (int)(mx / cell) + col0;
      }
      int sol = argb(c.solution, c.solutionAlpha);
      List<Click> list = new ArrayList<>(h.solution);
      for (int i = 0; i < list.size(); i++) {
         Click k = list.get(i);
         float[] p = pos.apply(k.slot());
         h.renderSlot(g, p[0], p[1], i, k, sol);
      }
      int[] hov = {hoveredSlot == null ? Integer.MIN_VALUE : hoveredSlot};
      h.render(g, sol, pos, mx, my, hov);
      if (hov[0] != Integer.MIN_VALUE) {
         hoveredSlot = hov[0];
      }
      g.pose().popMatrix();
   }

   /** The simulator's click: the hovered solution, predicted. */
   public static Click simHovered(Term h) {
      return hoveredClick(h);
   }

   // ---------------------------------------------------------------- config & settings

   public static final class Config {
      private static Config instance;
      // Toggles.
      public boolean redGreen = true;
      public boolean colors = true;
      public boolean startsWith = true;
      public boolean rubix = true;
      public boolean numbers = true;
      public boolean melody = true;
      public boolean customMenu = true;
      public boolean blockDoubleOpen = true;
      public boolean simAutoNext = false;
      // Sounds.
      public boolean sounds = true;
      public String clickSound = "minecraft:block.note_block.pling";
      public float clickVolume = 0.5F;
      public float clickPitch = 1.0F;
      public String doneSound = "minecraft:block.note_block.harp";
      public float doneVolume = 0.5F;
      public float donePitch = 1.0F;
      // Menu.
      public float scale = 1.0F;
      public float slotGap = 0.0F;
      public float padding = 2.0F;
      public int slotStyle = 0;
      public int fcDelayMin = 350;
      public int fcDelayMax = 350;
      public int breakTimeout = 500;
      public int maxCps = 15;
      public int background = Palette.custom(0x000000);
      public int backgroundAlpha = 39;
      public int border = Palette.custom(0xFFFFFF);
      public int borderAlpha = 100;
      public boolean rainbowBorder = false;
      public double rainbowSpeed = 1.0;
      public int titleColor = Palette.custom(0xFFFFFF);
      public int titleAlpha = 100;
      public int textColor = Palette.custom(0xFFFFFF);
      public int solution = Palette.custom(0x00FF00);
      public int solutionAlpha = 51;
      // Rubix.
      public int rubixPositive = Palette.custom(0x0072FF);
      public int rubixPositiveAlpha = 51;
      public int rubixNegative = Palette.custom(0xCD0000);
      public int rubixNegativeAlpha = 51;
      // Numbers.
      public boolean showNumbers = false;
      public int firstColor = Palette.custom(0x00FF00);
      public int firstAlpha = 51;
      public int secondColor = Palette.custom(0xFFFF78);
      public int secondAlpha = 51;
      public int thirdColor = Palette.custom(0xC80000);
      public int thirdAlpha = 51;
      // Melody.
      public int melodyColumn = Palette.custom(0xFF00FF);
      public int melodyColumnAlpha = 51;
      public int melodyIndicator = Palette.custom(0xFF7400);
      public int melodyIndicatorAlpha = 51;
      public int melodyWrong = Palette.custom(0xFF0000);
      public int melodyWrongAlpha = 51;
      // Auto Terminal.
      public boolean auto = false;
      public int autoDelayMin = 150;
      public int autoDelayMax = 150;
      public int clickOrder = 2;
      public boolean fakeInvWalk = false;
      public HudPos invWalkPos = invWalkDefault();
      public boolean autoMelody = true;
      public boolean melodyFcDelay = true;
      public boolean melodySkip = false;
      public int melodySkipMode = 0;
      public boolean melodySkipFirstRow = false;
      public boolean autoNumbers = true;
      public boolean autoColors = true;
      public boolean autoRubix = true;
      public boolean autoRedGreen = true;
      public boolean autoStartsWith = true;

      public static Config get() {
         if (instance == null) {
            instance = JsonConfig.load("terminalsolvers-na", Config.class, Config::new);
         }
         return instance;
      }

      public void save() {
         JsonConfig.save("terminalsolvers-na", this);
      }
   }

   static final class SettingsScreen extends VibeScreen {
      SettingsScreen(Screen parent) {
         super("Terminal Solvers", parent);
      }

      private void alpha(String label, java.util.function.IntSupplier get, java.util.function.IntConsumer set) {
         this.rows.add(new Slider(label, 0, 100, 1, get::getAsInt, v -> set.accept((int)Math.round(v)), v -> Math.round(v) + "%"));
      }

      private void ms(String label, int min, int max, int step, java.util.function.IntSupplier get, java.util.function.IntConsumer set) {
         this.rows.add(new Slider(label, min, max, step, get::getAsInt, v -> set.accept((int)Math.round(v)), v -> Math.round(v) + "ms"));
      }

      private void sound(String name, Config c, boolean click) {
         this.rows.add(new TextInput(name, "minecraft:block.note_block.pling", 80, () -> click ? c.clickSound : c.doneSound, v -> {
            if (click) {
               c.clickSound = v;
            } else {
               c.doneSound = v;
            }
         }));
         this.rows.add(new Slider(name + " volume", 0, 1, 0.1, () -> click ? c.clickVolume : c.doneVolume, v -> {
            if (click) {
               c.clickVolume = (float)v;
            } else {
               c.doneVolume = (float)v;
            }
         }, v -> String.format(Locale.ROOT, "%.1f", v)));
         this.rows.add(new Slider(name + " pitch", 0, 2, 0.1, () -> click ? c.clickPitch : c.donePitch, v -> {
            if (click) {
               c.clickPitch = (float)v;
            } else {
               c.donePitch = (float)v;
            }
         }, v -> String.format(Locale.ROOT, "%.1f", v)));
         this.rows.add(new Link("Play " + name.toLowerCase(Locale.ROOT), () -> "Test", () -> {
            play(click ? c.clickSound : c.doneSound, click ? c.clickVolume : c.doneVolume, click ? c.clickPitch : c.donePitch);
            return null;
         }));
      }

      @Override
      protected void buildRows() {
         Config c = Config.get();
         this.rows.add(new Toggle("Enabled", INSTANCE::isEnabled, INSTANCE::setEnabled));
         this.rows.add(new Link("Terminal Simulator", () -> "/termsim", () -> new TermSim.Selector(this)));
         this.rows.add(new Header("Toggles"));
         this.rows.add(new Toggle("Red-Green", () -> c.redGreen, v -> c.redGreen = v));
         this.rows.add(new Toggle("Colors", () -> c.colors, v -> c.colors = v));
         this.rows.add(new Toggle("Start-With", () -> c.startsWith, v -> c.startsWith = v));
         this.rows.add(new Toggle("Rubix", () -> c.rubix, v -> c.rubix = v));
         this.rows.add(new Toggle("Numbers", () -> c.numbers, v -> c.numbers = v));
         this.rows.add(new Toggle("Melody", () -> c.melody, v -> c.melody = v));
         this.rows.add(new Toggle("Custom terminal menu", () -> c.customMenu, v -> c.customMenu = v));
         this.rows.add(new Toggle("Block double-opening terminals", () -> c.blockDoubleOpen, v -> c.blockDoubleOpen = v));
         this.rows.add(new Header("Sounds"));
         this.rows.add(new Toggle("Terminal sounds", () -> c.sounds, v -> c.sounds = v));
         this.sound("Click sound", c, true);
         this.sound("Completion sound", c, false);
         this.rows.add(new Header("Settings"));
         this.rows.add(new Slider("Custom menu's scale", 0.1, 2.0, 0.01, () -> c.scale, v -> c.scale = (float)v, v -> String.format(Locale.ROOT, "%.2fx", v)));
         this.rows.add(new Slider("Slot gap", 0, 8, 0.5, () -> c.slotGap, v -> c.slotGap = (float)v, v -> String.format(Locale.ROOT, "%.1fpx", v)));
         this.rows.add(new Slider("Padding", 0, 12, 0.5, () -> c.padding, v -> c.padding = (float)v, v -> String.format(Locale.ROOT, "%.1fpx", v)));
         this.rows.add(new Dropdown("Slot style", SLOT_STYLES, () -> c.slotStyle, v -> c.slotStyle = v));
         this.ms("First click delay (min)", 0, 400, 5, () -> c.fcDelayMin, v -> c.fcDelayMin = v);
         this.ms("First click delay (max)", 0, 400, 5, () -> c.fcDelayMax, v -> c.fcDelayMax = v);
         this.ms("Break timeout", 300, 800, 50, () -> c.breakTimeout, v -> c.breakTimeout = v);
         this.rows.add(new Slider("Max CPS (drop key)", 1, 20, 1, () -> c.maxCps, v -> c.maxCps = (int)Math.round(v), v -> Math.round(v) + " CPS"));
         this.rows.add(new ColorPicker("Background color", () -> c.background, v -> c.background = v));
         this.alpha("Background opacity", () -> c.backgroundAlpha, v -> c.backgroundAlpha = v);
         this.rows.add(new ColorPicker("Border color", () -> c.border, v -> c.border = v));
         this.alpha("Border opacity", () -> c.borderAlpha, v -> c.borderAlpha = v);
         this.rows.add(new Toggle("Rainbow border", () -> c.rainbowBorder, v -> c.rainbowBorder = v));
         this.rows.add(new Slider("Rainbow border speed", 0.1, 3.0, 0.1, () -> c.rainbowSpeed, v -> c.rainbowSpeed = v, v -> String.format(Locale.ROOT, "%.1f", v)));
         this.rows.add(new ColorPicker("Title text color", () -> c.titleColor, v -> c.titleColor = v));
         this.alpha("Title opacity", () -> c.titleAlpha, v -> c.titleAlpha = v);
         this.rows.add(new ColorPicker("Overlay text color", () -> c.textColor, v -> c.textColor = v));
         this.rows.add(new ColorPicker("Solution color", () -> c.solution, v -> c.solution = v));
         this.alpha("Solution opacity", () -> c.solutionAlpha, v -> c.solutionAlpha = v);
         this.rows.add(new Header("Rubix"));
         this.rows.add(new ColorPicker("Rubix: positive (+)", () -> c.rubixPositive, v -> c.rubixPositive = v));
         this.alpha("Positive opacity", () -> c.rubixPositiveAlpha, v -> c.rubixPositiveAlpha = v);
         this.rows.add(new ColorPicker("Rubix: negative (-)", () -> c.rubixNegative, v -> c.rubixNegative = v));
         this.alpha("Negative opacity", () -> c.rubixNegativeAlpha, v -> c.rubixNegativeAlpha = v);
         this.rows.add(new Header("Numbers"));
         this.rows.add(new Toggle("Show numbers", () -> c.showNumbers, v -> c.showNumbers = v));
         this.rows.add(new ColorPicker("1st click color", () -> c.firstColor, v -> c.firstColor = v));
         this.alpha("1st click opacity", () -> c.firstAlpha, v -> c.firstAlpha = v);
         this.rows.add(new ColorPicker("2nd click color", () -> c.secondColor, v -> c.secondColor = v));
         this.alpha("2nd click opacity", () -> c.secondAlpha, v -> c.secondAlpha = v);
         this.rows.add(new ColorPicker("3rd click color", () -> c.thirdColor, v -> c.thirdColor = v));
         this.alpha("3rd click opacity", () -> c.thirdAlpha, v -> c.thirdAlpha = v);
         this.rows.add(new Header("Melody"));
         this.rows.add(new ColorPicker("Melody: column", () -> c.melodyColumn, v -> c.melodyColumn = v));
         this.alpha("Column opacity", () -> c.melodyColumnAlpha, v -> c.melodyColumnAlpha = v);
         this.rows.add(new ColorPicker("Melody: indicator", () -> c.melodyIndicator, v -> c.melodyIndicator = v));
         this.alpha("Indicator opacity", () -> c.melodyIndicatorAlpha, v -> c.melodyIndicatorAlpha = v);
         this.rows.add(new ColorPicker("Melody: wrong", () -> c.melodyWrong, v -> c.melodyWrong = v));
         this.alpha("Wrong opacity", () -> c.melodyWrongAlpha, v -> c.melodyWrongAlpha = v);
         this.rows.add(new Header("Auto Terminal"));
         this.rows.add(new Toggle("Auto Terminal", () -> c.auto, v -> c.auto = v));
         this.ms("Click delay (min)", 80, 500, 5, () -> c.autoDelayMin, v -> c.autoDelayMin = v);
         this.ms("Click delay (max)", 80, 500, 5, () -> c.autoDelayMax, v -> c.autoDelayMax = v);
         this.rows.add(new Dropdown("Click order", CLICK_ORDERS, () -> c.clickOrder, v -> c.clickOrder = v));
         this.rows.add(new Toggle("Fake InvWalk (progress HUD instead of the menu)", () -> c.fakeInvWalk, v -> c.fakeInvWalk = v));
         this.rows.add(new Link("Move Fake InvWalk", () -> "Edit GUI", () -> new HudEditorScreen(this)));
         this.rows.add(new Toggle("Auto: Numbers", () -> c.autoNumbers, v -> c.autoNumbers = v));
         this.rows.add(new Toggle("Auto: Colors", () -> c.autoColors, v -> c.autoColors = v));
         this.rows.add(new Toggle("Auto: Rubix", () -> c.autoRubix, v -> c.autoRubix = v));
         this.rows.add(new Toggle("Auto: Red-Green", () -> c.autoRedGreen, v -> c.autoRedGreen = v));
         this.rows.add(new Toggle("Auto: Start-With", () -> c.autoStartsWith, v -> c.autoStartsWith = v));
         this.rows.add(new Toggle("Auto: Melody", () -> c.autoMelody, v -> c.autoMelody = v));
         this.rows.add(new Toggle("Melody: first click delay", () -> c.melodyFcDelay, v -> c.melodyFcDelay = v));
         this.rows.add(new Toggle("Melody skip", () -> c.melodySkip, v -> c.melodySkip = v));
         this.rows.add(new Dropdown("Skip mode", SKIP_MODES, () -> c.melodySkipMode, v -> c.melodySkipMode = v));
         this.rows.add(new Toggle("Skip first row", () -> c.melodySkipFirstRow, v -> c.melodySkipFirstRow = v));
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
