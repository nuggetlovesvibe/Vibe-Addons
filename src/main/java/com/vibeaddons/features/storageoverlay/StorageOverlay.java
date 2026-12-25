package com.vibeaddons.features.storageoverlay;

import com.vibeaddons.core.util.Keys;

import com.google.gson.Gson;
import com.google.gson.JsonArray;
import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import com.mojang.serialization.JsonOps;
import com.vibeaddons.core.Category;
import com.vibeaddons.core.Feature;
import com.vibeaddons.core.FeatureConfig;
import com.vibeaddons.core.JsonConfig;
import com.vibeaddons.core.ui.Draw;
import com.vibeaddons.core.ui.Fonts;
import com.vibeaddons.core.ui.Palette;
import com.vibeaddons.core.ui.Theme;
import com.vibeaddons.core.ui.VibeScreen;
import com.vibeaddons.core.util.Chat;
import com.vibeaddons.core.util.ContainerHooks;
import com.vibeaddons.core.util.SafeEvents;
import com.vibeaddons.core.util.Skyblock;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.TreeMap;
import java.util.regex.Matcher;
import java.util.regex.Pattern;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.Font;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.client.gui.screens.inventory.AbstractContainerScreen;
import net.minecraft.core.HolderLookup;
import net.minecraft.resources.RegistryOps;
import net.minecraft.world.inventory.ContainerInput;
import net.minecraft.world.inventory.Slot;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import org.lwjgl.glfw.GLFW;

/**
 * Storage Overlay: remembers every Ender Chest page and backpack as you open them, then shows them all in one
 * scrollable panel over the Storage menu (/storage), ender chests first. Hover for tooltips, click a page to open it,
 * click the pencil to rename it. With "keep open", an opened page stays inside the overlay and its items are usable.
 */
public final class StorageOverlay extends Feature {
   public static final StorageOverlay INSTANCE = new StorageOverlay();
   private static final Pattern ENDER = Pattern.compile("^Ender Chest \\((\\d+)/\\d+\\)");
   private static final Pattern BACKPACK = Pattern.compile("Backpack.*\\(Slot #(\\d+)\\)");
   private static final int SLOT = 18;
   private static final int HEADER = 13;
   private static final int PAGE_GAP = 6;
   private static final int PAD = 6;
   private static final Gson GSON = new Gson();

   /** Key "E01"/"B03" → 9-wide rows of items. Ender chests first, then backpacks, each by number. */
   private final Map<String, List<ItemStack>> pages = new TreeMap<>(StorageOverlay::compareKeys);
   private boolean loaded;
   private double scroll;
   private int contentH;
   /** Page whose name is being edited, and the text typed so far. */
   private String editing;
   private final StringBuilder editBuf = new StringBuilder();

   private StorageOverlay() {
      super("storageoverlay", "Storage Overlay", "Replaces /storage with a full-screen view of every ender chest page and backpack", Category.MISC, false);
   }

   private static int compareKeys(String a, String b) {
      if (a.charAt(0) != b.charAt(0)) {
         return a.charAt(0) == 'E' ? -1 : (b.charAt(0) == 'E' ? 1 : a.compareTo(b));
      }
      return a.compareTo(b);
   }

   @Override
   public String icon() {
      return "▣";
   }

   @Override
   public int iconColor() {
      return 0xFFAA55FF;
   }

   @Override
   public Screen createSettingsScreen(Screen parent) {
      return new SettingsScreen(parent);
   }

   static Config c() {
      return Config.get();
   }

   @Override
   public void init() {
      Config.get();
      SafeEvents.END_CLIENT_TICK.register(mc -> {
         if (this.isEnabled() && mc.player != null && mc.player.tickCount % 5 == 0 && mc.gui.screen() instanceof AbstractContainerScreen<?> s) {
            this.capture(s);
         }
      });
      ContainerHooks.SCROLLS.add((s, mx, my, amount) -> {
         if (!this.takesOver(s)) {
            return false;
         }
         this.scroll = this.clampScroll(this.scroll - amount * 30);
         return true;
      });
      ContainerHooks.CLICKS.add(this::click);
      ContainerHooks.CLICKS.add(this::clickCustomView);
      ContainerHooks.OVERLAYS.add(this::drawCustomView);
      ContainerHooks.KEYS.add(this::key);
      ContainerHooks.CLOSE.add(() -> this.editing = null);
   }

   /** "Normal view" button bounds: x, y, w, h. */
   private final int[] vanillaBtn = new int[4];
   /** "Custom view" button on the vanilla storage menus: x, y, w, h. */
   private final int[] customBtn = new int[4];

   private static String title(AbstractContainerScreen<?> s) {
      return Skyblock.strip(s.getTitle().getString()).trim();
   }

   /** "E01"/"B03" for an Ender Chest page or backpack title, else null. */
   private static String pageKey(String t) {
      Matcher m = ENDER.matcher(t);
      if (m.find()) {
         return String.format("E%02d", Integer.parseInt(m.group(1)));
      }
      m = BACKPACK.matcher(t);
      return m.find() ? String.format("B%02d", Integer.parseInt(m.group(1))) : null;
   }

   /** The Storage menu (and, with "keep open", every page) is replaced by the full-screen storage GUI. */
   public boolean takesOver(net.minecraft.client.gui.screens.Screen screen) {
      if (!this.isEnabled() || c().normalView || !(screen instanceof AbstractContainerScreen<?> s)) {
         return false;
      }
      // Called many times a frame: only re-parse the title when the screen or its title changes.
      net.minecraft.network.chat.Component tc = s.getTitle();
      if (s != this.titleScreen || tc != this.titleComp) {
         this.titleScreen = s;
         this.titleComp = tc;
         String t = title(s);
         this.titleStorage = t.equals("Storage");
         this.titlePage = pageKey(t) != null;
      }
      return this.titleStorage || c().keepOpen && this.titlePage;
   }

   private Object titleScreen;
   private Object titleComp;
   private boolean titleStorage;
   private boolean titlePage;

   /** True when the full-screen storage GUI has a button, page or slot at this point (other overlays let these clicks through). */
   public boolean ownsClick(net.minecraft.client.gui.screens.Screen screen, double mx, double my) {
      if (!this.takesOver(screen)) {
         return false;
      }
      int[] b = this.vanillaBtn;
      return mx >= b[0] && mx < b[0] + b[2] && my >= b[1] && my < b[1] + b[3] || this.liveAt(mx, my) != null || this.tileAt(mx, my) != null;
   }

   /** Storage, Ender Chest and Backpack menus: where the Normal / Custom view toggle applies. */
   private static boolean storageMenu(AbstractContainerScreen<?> s) {
      String t = title(s);
      return t.equals("Storage") || pageKey(t) != null;
   }

   /** Normal view: a "Custom view" button above the vanilla menu turns the overlay back on. */
   private void drawCustomView(AbstractContainerScreen<?> s, GuiGraphicsExtractor g, int mx, int my) {
      this.customBtn[2] = 0;
      if (!this.isEnabled() || !c().normalView || !storageMenu(s)) {
         return;
      }
      Font font = Minecraft.getInstance().font;
      String label = "Custom view";
      int w = Fonts.width(font, label) + 12;
      int x = ContainerHooks.left(s) + s.imageWidth - w;
      int y = ContainerHooks.top(s) - 17;
      boolean hover = mx >= x && mx < x + w && my >= y && my < y + 14;
      Draw.roundFill(g, x, y, w, 14, 4, hover ? Theme.accent(0.6F) : 0xD0141418);
      Draw.roundOutline(g, x, y, w, 14, 4, hover ? Theme.accent() : 0x40FFFFFF);
      Fonts.text(g, font, label, x + 6, y + 3, hover ? 0xFFFFFFFF : 0xFFD0D0D8, false);
      this.customBtn[0] = x;
      this.customBtn[1] = y;
      this.customBtn[2] = w;
      this.customBtn[3] = 14;
   }

   private boolean clickCustomView(AbstractContainerScreen<?> s, net.minecraft.client.input.MouseButtonEvent e) {
      int[] b = this.customBtn;
      if (!this.isEnabled() || !c().normalView || b[2] == 0 || !storageMenu(s)) {
         return false;
      }
      if (e.x() >= b[0] && e.x() < b[0] + b[2] && e.y() >= b[1] && e.y() < b[1] + b[3]) {
         c().normalView = false;
         c().save();
         return true;
      }
      return false;
   }

   private void capture(AbstractContainerScreen<?> s) {
      String key = pageKey(title(s));
      if (key == null) {
         return;
      }
      Minecraft mc = Minecraft.getInstance();
      List<ItemStack> items = new ArrayList<>();
      boolean any = false;
      for (Slot slot : s.getMenu().slots) {
         if (slot.container == mc.player.getInventory()) {
            continue;
         }
         ItemStack st = slot.getItem();
         items.add(st);
         any |= !st.isEmpty();
      }
      if (!any) {
         return; // contents not arrived yet
      }
      // The top row of every page is navigation (close, back, page arrows): never show it.
      if (items.size() > 9) {
         items = new ArrayList<>(items.subList(9, items.size()));
      }
      items.replaceAll(st -> filler(st) ? ItemStack.EMPTY : st);
      this.load();
      List<ItemStack> old = this.pages.get(key);
      if (old == null || !same(old, items)) {
         // Copy only when something changed (this runs every 5 ticks while a page is open).
         items.replaceAll(ItemStack::copy);
         this.pages.put(key, items);
         this.save();
      }
   }

   private static boolean same(List<ItemStack> a, List<ItemStack> b) {
      if (a.size() != b.size()) {
         return false;
      }
      for (int i = 0; i < a.size(); i++) {
         if (!ItemStack.matches(a.get(i), b.get(i))) {
            return false;
         }
      }
      return true;
   }

   private static boolean filler(ItemStack st) {
      if (st.isEmpty()) {
         return true;
      }
      String name = Skyblock.strip(st.getHoverName().getString()).trim();
      if (name.isEmpty() && net.minecraft.core.registries.BuiltInRegistries.ITEM.getKey(st.getItem()).getPath().endsWith("glass_pane")) {
         return true;
      }
      return st.is(Items.ARROW) && (name.equals("Go Back") || name.equals("Next Page") || name.equals("Previous Page"))
         || st.is(Items.BARRIER) && name.equals("Close");
   }

   // ---------- live page (keep open) ----------

   /** Slots of the open page (navigation row dropped) and the player's inventory, with where they are drawn. */
   private record LiveSlot(int menuIndex, Slot slot, int x, int y) {
      boolean in(double mx, double my) {
         return mx >= this.x && mx < this.x + SLOT && my >= this.y && my < this.y + SLOT;
      }
   }

   private final List<LiveSlot> liveSlots = new ArrayList<>();
   private int liveInvCount;
   private String liveKey;

   /** Menu indices of the open page's storage slots, top navigation row dropped. */
   private static List<Integer> pageSlots(AbstractContainerScreen<?> s) {
      Minecraft mc = Minecraft.getInstance();
      List<Integer> out = new ArrayList<>();
      List<Slot> slots = s.getMenu().slots;
      for (int i = 0; i < slots.size(); i++) {
         if (slots.get(i).container != mc.player.getInventory()) {
            out.add(i);
         }
      }
      return out.size() > 9 ? new ArrayList<>(out.subList(9, out.size())) : out;
   }

   private static List<Integer> inventorySlots(AbstractContainerScreen<?> s) {
      Minecraft mc = Minecraft.getInstance();
      List<Integer> out = new ArrayList<>();
      List<Slot> slots = s.getMenu().slots;
      for (int i = 0; i < slots.size(); i++) {
         if (slots.get(i).container == mc.player.getInventory()) {
            out.add(i);
         }
      }
      return out;
   }

   private LiveSlot liveAt(double mx, double my) {
      for (int i = 0; i < this.liveSlots.size(); i++) {
         LiveSlot ls = this.liveSlots.get(i);
         boolean inView = i < this.liveInvCount || my >= this.viewTop && my <= this.viewBottom;
         if (inView && ls.in(mx, my)) {
            return ls;
         }
      }
      return null;
   }

   private static void input(AbstractContainerScreen<?> s, int menuIndex, int button, ContainerInput type) {
      Minecraft mc = Minecraft.getInstance();
      if (mc.gameMode != null && mc.player != null) {
         mc.gameMode.handleContainerInput(s.getMenu().containerId, menuIndex, button, type, mc.player);
      }
   }

   // ---------- input ----------

   private boolean click(AbstractContainerScreen<?> s, net.minecraft.client.input.MouseButtonEvent e) {
      if (!this.takesOver(s)) {
         return false;
      }
      if (this.editing != null) {
         this.commitEdit();
      }
      int[] b = this.vanillaBtn;
      if (e.x() >= b[0] && e.x() < b[0] + b[2] && e.y() >= b[1] && e.y() < b[1] + b[3]) {
         // Stays on the vanilla menus (every page) until "Custom view" is pressed there.
         c().normalView = true;
         c().save();
         return true;
      }
      LiveSlot ls = this.liveAt(e.x(), e.y());
      if (ls != null) {
         if (Keys.button(e) == 0 || Keys.button(e) == 1) {
            input(s, ls.menuIndex, Keys.button(e), ContainerHooks.shift(e) ? ContainerInput.QUICK_MOVE : ContainerInput.PICKUP);
         }
         return true;
      }
      Tile t = this.tileAt(e.x(), e.y());
      if (t != null) {
         if (t.pencil(e.x(), e.y())) {
            this.editing = t.key;
            this.editBuf.setLength(0);
            this.editBuf.append(label(t.key));
         } else if (!t.key.equals(this.liveKey)) {
            int n = Integer.parseInt(t.key.substring(1));
            Chat.command(t.key.charAt(0) == 'E' ? "enderchest " + n : "backpack " + n);
         }
      }
      return true;
   }

   private boolean key(AbstractContainerScreen<?> s, net.minecraft.client.input.KeyEvent e) {
      if (!this.takesOver(s)) {
         return false;
      }
      int k = e.key();
      if (this.editing != null) {
         boolean shift = (e.modifiers() & GLFW.GLFW_MOD_SHIFT) != 0;
         if (k == GLFW.GLFW_KEY_ENTER || k == GLFW.GLFW_KEY_KP_ENTER) {
            this.commitEdit();
         } else if (k == GLFW.GLFW_KEY_ESCAPE) {
            this.editing = null;
         } else if (k == GLFW.GLFW_KEY_BACKSPACE) {
            if (!this.editBuf.isEmpty()) {
               this.editBuf.setLength(this.editBuf.length() - 1);
            }
         } else {
            char ch = typed(k, shift);
            if (ch != 0 && this.editBuf.length() < 24) {
               this.editBuf.append(ch);
            }
         }
         return true; // typing never reaches the menu (no closing on E, no hotbar swaps)
      }
      // Vanilla would act on its own (hidden) hovered slot: handle hotbar swap / drop on the overlay's slot instead.
      boolean hotbar = k >= GLFW.GLFW_KEY_1 && k <= GLFW.GLFW_KEY_9;
      if (hotbar || k == GLFW.GLFW_KEY_Q) {
         Minecraft mc = Minecraft.getInstance();
         double scale = mc.getWindow().getGuiScale();
         LiveSlot ls = this.liveAt(mc.mouseHandler.xpos() / scale, mc.mouseHandler.ypos() / scale);
         if (ls != null) {
            if (hotbar) {
               input(s, ls.menuIndex, k - GLFW.GLFW_KEY_1, ContainerInput.SWAP);
            } else {
               input(s, ls.menuIndex, (e.modifiers() & GLFW.GLFW_MOD_CONTROL) != 0 ? 1 : 0, ContainerInput.THROW);
            }
         }
         return true;
      }
      return false;
   }

   /** Character for a key press on a US layout, or 0. */
   private static char typed(int k, boolean shift) {
      // 26.3 (SDL) key codes are scancodes: A-Z, then 1-9, then 0; keypad 1-9 then 0.
      //#if MC >= 26.3
      //$$ if (k >= InputConstants.KEY_A && k <= InputConstants.KEY_Z) {
      //$$    char c = (char)('a' + k - InputConstants.KEY_A);
      //$$    return shift ? Character.toUpperCase(c) : c;
      //$$ }
      //$$ if (k >= InputConstants.KEY_1 && k <= InputConstants.KEY_9) {
      //$$    int d = k - InputConstants.KEY_1 + 1;
      //$$    return shift ? ")!@#$%^&*(".charAt(d) : (char)('0' + d);
      //$$ }
      //$$ if (k == InputConstants.KEY_0) {
      //$$    return shift ? ')' : '0';
      //$$ }
      //$$ if (k >= InputConstants.KEY_NUMPAD1 && k <= InputConstants.KEY_NUMPAD9) {
      //$$    return (char)('1' + k - InputConstants.KEY_NUMPAD1);
      //$$ }
      //$$ return switch (k) {
      //$$    case InputConstants.KEY_NUMPAD0 -> '0';
      //$$    case InputConstants.KEY_SPACE -> ' ';
      //$$    case InputConstants.KEY_MINUS -> shift ? '_' : '-';
      //$$    case InputConstants.KEY_APOSTROPHE -> shift ? '"' : '\'';
      //$$    case InputConstants.KEY_PERIOD -> shift ? '>' : '.';
      //$$    case InputConstants.KEY_COMMA -> shift ? '<' : ',';
      //$$    case InputConstants.KEY_SLASH -> shift ? '?' : '/';
      //$$    case InputConstants.KEY_SEMICOLON -> shift ? ':' : ';';
      //$$    case InputConstants.KEY_EQUALS -> shift ? '+' : '=';
      //$$    case InputConstants.KEY_LBRACKET -> shift ? '{' : '[';
      //$$    case InputConstants.KEY_RBRACKET -> shift ? '}' : ']';
      //$$    default -> (char)0;
      //$$ };
      //#else
      if (k >= GLFW.GLFW_KEY_A && k <= GLFW.GLFW_KEY_Z) {
         return (char)(shift ? k : k + 32);
      }
      if (k >= GLFW.GLFW_KEY_0 && k <= GLFW.GLFW_KEY_9) {
         return shift ? ")!@#$%^&*(".charAt(k - GLFW.GLFW_KEY_0) : (char)k;
      }
      if (k >= GLFW.GLFW_KEY_KP_0 && k <= GLFW.GLFW_KEY_KP_9) {
         return (char)('0' + k - GLFW.GLFW_KEY_KP_0);
      }
      return switch (k) {
         case GLFW.GLFW_KEY_SPACE -> ' ';
         case GLFW.GLFW_KEY_MINUS -> shift ? '_' : '-';
         case GLFW.GLFW_KEY_APOSTROPHE -> shift ? '"' : '\'';
         case GLFW.GLFW_KEY_PERIOD -> shift ? '>' : '.';
         case GLFW.GLFW_KEY_COMMA -> shift ? '<' : ',';
         case GLFW.GLFW_KEY_SLASH -> shift ? '?' : '/';
         case GLFW.GLFW_KEY_SEMICOLON -> shift ? ':' : ';';
         case GLFW.GLFW_KEY_EQUAL -> shift ? '+' : '=';
         case GLFW.GLFW_KEY_LEFT_BRACKET -> shift ? '{' : '[';
         case GLFW.GLFW_KEY_RIGHT_BRACKET -> shift ? '}' : ']';
         default -> (char)0;
      };
      //#endif
   }

   private void commitEdit() {
      String key = this.editing;
      this.editing = null;
      if (key == null) {
         return;
      }
      String name = this.editBuf.toString().trim();
      if (name.isEmpty() || name.equals(defaultLabel(key))) {
         c().names.remove(key);
      } else {
         c().names.put(key, name);
      }
      c().save();
   }

   // ---------- drawing ----------

   private static String defaultLabel(String key) {
      int n = Integer.parseInt(key.substring(1));
      return key.charAt(0) == 'E' ? "Ender Chest " + n : "Backpack " + n;
   }

   private static String label(String key) {
      String custom = c().names.get(key);
      return custom != null && !custom.isBlank() ? custom : defaultLabel(key);
   }

   private static int pageHeight(int itemCount) {
      return HEADER + Math.max(1, (itemCount + 8) / 9) * SLOT;
   }

   private record Tile(String key, int x, int y, int w, int h) {
      boolean in(double mx, double my) {
         return mx >= this.x && mx < this.x + this.w && my >= this.y && my < this.y + this.h;
      }

      boolean pencil(double mx, double my) {
         return mx >= this.x + this.w - 11 && mx < this.x + this.w + 1 && my >= this.y && my < this.y + HEADER - 1;
      }
   }

   private final List<Tile> tiles = new ArrayList<>();
   private int viewTop;
   private int viewBottom;

   private double clampScroll(double v) {
      int max = Math.max(0, this.contentH - (this.viewBottom - this.viewTop));
      return Math.max(0, Math.min(max, v));
   }

   private Tile tileAt(double mx, double my) {
      if (my < this.viewTop || my > this.viewBottom) {
         return null;
      }
      for (Tile t : this.tiles) {
         if (t.in(mx, my)) {
            return t;
         }
      }
      return null;
   }

   private static String fit(Font font, String s, int w) {
      if (Fonts.width(font, s) <= w) {
         return s;
      }
      while (!s.isEmpty() && Fonts.width(font, s + "…") > w) {
         s = s.substring(0, s.length() - 1);
      }
      return s + "…";
   }

   /** Left / top edge of the full-screen GUI's panel last frame (Storage Value draws beside it). */
   public int panelX = -1;
   public int panelY = 8;

   static final String[] SLOT_STYLES = {"Rounded", "Square", "Outline"};
   public static final String[] BACKGROUNDS = com.vibeaddons.core.ui.PanelBackground.NAMES;

   private static int alpha(int argb, float a) {
      return com.vibeaddons.core.ui.PanelBackground.alpha(argb, a);
   }

   /** PanelBackground type in use: the module's own, or the menu's look. */
   private static int background() {
      return com.vibeaddons.core.ui.PanelBackground.type(c().background, com.vibeaddons.core.ui.Theme.Sync.STORAGE);
   }

   /** The Transparent background: no panel, page boxes or darkening, just the slots over the game. */
   public static boolean transparent() {
      return background() == com.vibeaddons.core.ui.PanelBackground.TRANSPARENT;
   }

   /** Page / inventory box colour at the "Page box opacity" setting. */
   private static int tile(int argb) {
      return alpha(argb, transparent() ? 0.0F : c().tileOpacity / 100.0F);
   }

   private static void drawBackground(GuiGraphicsExtractor g, int x, int y, int w, int h) {
      Config c = c();
      com.vibeaddons.core.ui.PanelBackground.draw(g, x, y, w, h, background(), c.gradientTop, c.gradientBottom, c.opacity, c.radius, c.outline, c.accentOutline);
   }

   /** Slot square colour at the "Slot brightness" setting (25% = the original 0x23232B); the open page is tinted purple. */
   private static int slotColor(boolean live) {
      int v = Math.max(0, Math.min(100, c().slotBrightness));
      int shade = Math.min(0xF0, 0x14 + Math.round(v * 0.6F));
      // See-through slots on the Transparent background; the Outline style stays solid.
      int a = transparent() && c().slotStyle != 2 ? Math.round(Math.max(0, Math.min(100, c().slotOpacity)) * 2.55F) << 24 : 0xFF000000;
      return live ? a | shade + 7 << 16 | shade + 3 << 8 | shade + 11 : a | shade << 16 | shade << 8 | shade + 8;
   }

   private static void slotBox(GuiGraphicsExtractor g, Font font, ItemStack st, int sx, int sy, int bg) {
      switch (c().slotStyle) {
         case 1 -> g.fill(sx + 1, sy + 1, sx + SLOT - 1, sy + SLOT - 1, bg);
         case 2 -> Draw.roundOutline(g, sx + 1, sy + 1, SLOT - 2, SLOT - 2, 3, bg);
         default -> {
            // Two flat fills (1px cut corners) instead of a rounded shape: hundreds of these are drawn a frame.
            g.fill(sx + 2, sy + 1, sx + SLOT - 2, sy + SLOT - 1, bg);
            g.fill(sx + 1, sy + 2, sx + SLOT - 1, sy + SLOT - 2, bg);
         }
      }
      if (!st.isEmpty()) {
         if (com.vibeaddons.features.itemtools.ItemFinder.marks(st)) {
            g.fill(sx + 1, sy + 1, sx + SLOT - 1, sy + SLOT - 1, com.vibeaddons.features.itemtools.ItemFinder.markColor());
         }
         g.item(st, sx + 1, sy + 1);
         g.itemDecorations(font, st, sx + 1, sy + 1);
      }
   }

   /** Draws the whole storage GUI: every page, {@code cols} per row (3 when they fit). On an open page (keep open), that page is live and the inventory shows below. */
   public void renderFull(AbstractContainerScreen<?> s, GuiGraphicsExtractor g, int mx, int my) {
      this.load();
      Minecraft mc = Minecraft.getInstance();
      Font font = mc.font;
      this.liveKey = pageKey(title(s));
      boolean live = this.liveKey != null;
      this.liveSlots.clear();
      this.liveInvCount = 0;
      List<Integer> pageIdx = live ? pageSlots(s) : List.of();
      int sw = s.width;
      int sh = s.height;
      boolean clear = transparent();
      if (!clear) {
         g.fill(0, 0, sw, sh, Math.round(c().dim * 2.55F) << 24);
      }
      int tileW = 9 * SLOT;
      int gap = 10;
      int cols = Math.max(1, Math.min(c().columns, (sw - 24 + gap) / (tileW + gap)));
      int panelW = cols * tileW + (cols - 1) * gap + PAD * 2 + 4;
      int px = (sw - panelW) / 2;
      int py = 8;
      // Leave room under the panel for the item list search bar so it doesn't cover the inventory.
      int ph = sh - 16 - com.vibeaddons.features.itemlist.ItemList.bottomReserve();
      this.panelX = px;
      this.panelY = py;
      drawBackground(g, px, py, panelW, ph);
      String title = "Storage";
      Fonts.text(g, font, title, px + (panelW - Fonts.width(font, title)) / 2, py + 7, Theme.accent(), true);
      String hint = live ? "Click another page to switch  •  ✎ to rename" : "Click a page to open it  •  ✎ to rename";
      Fonts.text(g, font, hint, px + (panelW - Fonts.width(font, hint)) / 2, py + 19, clear ? 0xFFD0D0D8 : 0xFF8A8A96, clear);
      String nv = "Normal view";
      int nbw = Fonts.width(font, nv) + 12;
      int nbx = px + panelW - nbw - 6;
      int nby = py + 5;
      boolean bh = mx >= nbx && mx < nbx + nbw && my >= nby && my < nby + 14;
      Draw.roundFill(g, nbx, nby, nbw, 14, 4, bh ? Theme.accent(0.45F) : 0x22FFFFFF);
      Fonts.text(g, font, nv, nbx + 6, nby + 3, bh ? 0xFFFFFFFF : 0xFFC8C8D0, false);
      this.vanillaBtn[0] = nbx;
      this.vanillaBtn[1] = nby;
      this.vanillaBtn[2] = nbw;
      this.vanillaBtn[3] = 14;
      int invH = live ? 12 + 4 * SLOT + 4 + 6 : 0;
      this.viewTop = py + 32;
      this.viewBottom = py + ph - PAD - invH;
      this.tiles.clear();
      ItemStack hovered = ItemStack.EMPTY;
      LiveSlot hoveredLive = null;
      int invCount = 0;
      if (live) {
         // Inventory, fixed under the pages.
         List<Integer> inv = inventorySlots(s);
         int ix = px + (panelW - 9 * SLOT) / 2;
         int iy = this.viewBottom + 6;
         Draw.roundFill(g, px + 4, iy - 2, panelW - 8, invH - 4, 5, tile(0xFF15151C));
         Fonts.text(g, font, "Inventory", ix + 1, iy + 1, clear ? 0xFFE0E0E6 : 0xFFB0B0BA, clear);
         iy += 12;
         for (int i = 0; i < inv.size() && i < 36; i++) {
            int sx = ix + i % 9 * SLOT;
            int sy = iy + i / 9 * SLOT + (i >= 27 ? 4 : 0);
            this.liveSlots.add(new LiveSlot(inv.get(i), s.getMenu().slots.get(inv.get(i)), sx, sy));
         }
         invCount = this.liveSlots.size();
         this.liveInvCount = invCount;
      }
      // Pages: saved ones, plus the open one if it hasn't been saved yet.
      List<String> keys = new ArrayList<>(this.pages.keySet());
      if (live && !keys.contains(this.liveKey)) {
         keys.add(this.liveKey);
         keys.sort(StorageOverlay::compareKeys);
      }
      if (keys.isEmpty()) {
         String a = "Open each Ender Chest page and backpack once";
         String b2 = "(from this menu) and they will show up here.";
         Fonts.text(g, font, a, px + (panelW - Fonts.width(font, a)) / 2, this.viewTop + 20, 0xFFB0B0BA, clear);
         Fonts.text(g, font, b2, px + (panelW - Fonts.width(font, b2)) / 2, this.viewTop + 32, 0xFFB0B0BA, clear);
         return;
      }
      // Lay out rows of `cols` pages; a row is as tall as its tallest page.
      int left = px + PAD + 2;
      int contentTotal = 0;
      for (int i = 0; i < keys.size(); i += cols) {
         int rowH = 0;
         for (int j = i; j < Math.min(keys.size(), i + cols); j++) {
            String key = keys.get(j);
            rowH = Math.max(rowH, pageHeight(key.equals(this.liveKey) ? pageIdx.size() : this.pages.get(key).size()));
         }
         contentTotal += rowH + PAGE_GAP + 4;
      }
      this.contentH = contentTotal;
      this.scroll = this.clampScroll(this.scroll);
      int y = this.viewTop - (int)this.scroll;
      for (int i = 0; i < keys.size(); i += cols) {
         int rowH = 0;
         for (int j = i; j < Math.min(keys.size(), i + cols); j++) {
            String key = keys.get(j);
            int count = key.equals(this.liveKey) ? pageIdx.size() : this.pages.get(key).size();
            int h = pageHeight(count);
            this.tiles.add(new Tile(key, left + (j - i) * (tileW + gap), y, tileW, h));
            rowH = Math.max(rowH, h);
         }
         y += rowH + PAGE_GAP + 4;
      }
      g.enableScissor(px + 1, this.viewTop - 2, px + panelW - 1, this.viewBottom);
      String hoveredPage = null;
      boolean inView = my >= this.viewTop && my <= this.viewBottom;
      for (Tile t : this.tiles) {
         boolean isLive = t.key.equals(this.liveKey);
         if (isLive) {
            for (int i = 0; i < pageIdx.size(); i++) {
               int idx = pageIdx.get(i);
               this.liveSlots.add(new LiveSlot(idx, s.getMenu().slots.get(idx), t.x + i % 9 * SLOT, t.y + HEADER + i / 9 * SLOT));
            }
         }
         if (t.y + t.h < this.viewTop || t.y > this.viewBottom) {
            continue;
         }
         boolean over = inView && t.in(mx, my);
         Draw.roundFill(g, t.x - 3, t.y - 2, t.w + 6, t.h + 4, 5, tile(isLive ? 0xFF1E1A2A : over ? 0xFF1C1C26 : 0xFF15151C));
         if (over || isLive) {
            Draw.roundOutline(g, t.x - 3, t.y - 2, t.w + 6, t.h + 4, 5, Theme.accent());
         }
         boolean pencilOver = over && t.pencil(mx, my);
         if (over && !isLive && !pencilOver) {
            hoveredPage = t.key;
         }
         // Header: name (or the rename field) and the pencil.
         if (t.key.equals(this.editing)) {
            Draw.roundFill(g, t.x - 1, t.y, t.w - 12, HEADER - 2, 3, 0xFF2C2C38);
            boolean blink = System.currentTimeMillis() / 500 % 2 == 0;
            Fonts.text(g, font, fit(font, this.editBuf.toString(), t.w - 20) + (blink ? "_" : ""), t.x + 1, t.y + 2, 0xFFFFFFFF, false);
         } else {
            String name = fit(font, label(t.key) + (isLive ? " (open)" : ""), t.w - 14);
            Fonts.text(g, font, name, t.x + 1, t.y + 2, Palette.argb(c().labelColor), true);
         }
         Fonts.text(g, font, "✎", t.x + t.w - 9, t.y + 2, pencilOver ? Theme.accent() : clear ? 0xFFD0D0D8 : 0xFF6A6A78, clear);
         if (isLive) {
            continue; // slots drawn with the live ones below
         }
         List<ItemStack> items = this.pages.get(t.key);
         for (int i = 0; i < items.size(); i++) {
            int sx = t.x + i % 9 * SLOT;
            int sy = t.y + HEADER + i / 9 * SLOT;
            if (sy + SLOT < this.viewTop || sy > this.viewBottom) {
               continue;
            }
            ItemStack st = items.get(i);
            slotBox(g, font, st, sx, sy, slotColor(false));
            if (!st.isEmpty() && over && mx >= sx && mx < sx + SLOT && my >= sy && my < sy + SLOT) {
               g.fill(sx + 1, sy + 1, sx + SLOT - 1, sy + SLOT - 1, 0x60FFFFFF);
               hovered = st;
            }
         }
      }
      // Live page slots (inside the scroll view).
      for (int i = invCount; i < this.liveSlots.size(); i++) {
         LiveSlot ls = this.liveSlots.get(i);
         if (ls.y + SLOT < this.viewTop || ls.y > this.viewBottom) {
            continue;
         }
         slotBox(g, font, ls.slot.getItem(), ls.x, ls.y, slotColor(true));
         if (inView && ls.in(mx, my)) {
            g.fill(ls.x + 1, ls.y + 1, ls.x + SLOT - 1, ls.y + SLOT - 1, 0x60FFFFFF);
            hoveredLive = ls;
         }
      }
      g.disableScissor();
      int track = this.viewBottom - this.viewTop;
      if (this.contentH > track) {
         int bar = Math.max(20, track * track / this.contentH);
         int by = this.viewTop + (int)((track - bar) * (this.scroll / Math.max(1, this.contentH - track)));
         Draw.roundFill(g, px + panelW - 5, by, 3, bar, 1, 0x80FFFFFF);
      }
      // Inventory slots.
      for (int i = 0; i < invCount; i++) {
         LiveSlot ls = this.liveSlots.get(i);
         slotBox(g, font, ls.slot.getItem(), ls.x, ls.y, slotColor(false));
         if (ls.in(mx, my)) {
            g.fill(ls.x + 1, ls.y + 1, ls.x + SLOT - 1, ls.y + SLOT - 1, 0x60FFFFFF);
            hoveredLive = ls;
         }
      }
      ItemStack carried = live ? s.getMenu().getCarried() : ItemStack.EMPTY;
      if (!carried.isEmpty()) {
         g.nextStratum();
         g.item(carried, mx - 8, my - 8);
         g.itemDecorations(font, carried, mx - 8, my - 8);
      } else if (hoveredLive != null && !hoveredLive.slot.getItem().isEmpty()) {
         g.setTooltipForNextFrame(font, hoveredLive.slot.getItem(), mx, my);
      } else if (!hovered.isEmpty()) {
         g.setTooltipForNextFrame(font, hovered, mx, my);
      } else if (hoveredPage != null) {
         g.setTooltipForNextFrame(font, net.minecraft.network.chat.Component.literal("Click to open " + label(hoveredPage)), mx, my);
      }
   }

   // ---------- saving ----------

   private static Path file() {
      return FeatureConfig.dir().resolve("storage_cache.json");
   }

   private static RegistryOps<JsonElement> ops() {
      Minecraft mc = Minecraft.getInstance();
      HolderLookup.Provider reg = mc.level != null ? mc.level.registryAccess() : null;
      return reg == null ? null : RegistryOps.create(JsonOps.INSTANCE, reg);
   }

   private void load() {
      if (this.loaded) {
         return;
      }
      RegistryOps<JsonElement> ops = ops();
      if (ops == null) {
         return;
      }
      this.loaded = true;
      try {
         Path f = file();
         if (!Files.exists(f)) {
            return;
         }
         JsonObject root = GSON.fromJson(Files.readString(f), JsonObject.class);
         boolean old = !root.has("_v");
         for (Map.Entry<String, JsonElement> e : root.entrySet()) {
            if (!e.getValue().isJsonArray()) {
               continue;
            }
            List<ItemStack> items = new ArrayList<>();
            for (JsonElement el : e.getValue().getAsJsonArray()) {
               items.add(ItemStack.OPTIONAL_CODEC.parse(ops, el).result().orElse(ItemStack.EMPTY));
            }
            // Older caches kept the navigation row when it held page arrows / heads.
            if (old && items.size() > 9 && items.subList(0, 9).stream().anyMatch(st -> st.is(Items.BARRIER) || st.is(Items.ARROW) || st.is(Items.PLAYER_HEAD))) {
               items = new ArrayList<>(items.subList(9, items.size()));
            }
            this.pages.putIfAbsent(e.getKey(), items);
         }
      } catch (Exception ignored) {
      }
   }

   private void save() {
      RegistryOps<JsonElement> ops = ops();
      if (ops == null) {
         return;
      }
      JsonObject root = new JsonObject();
      root.addProperty("_v", 2);
      for (Map.Entry<String, List<ItemStack>> e : this.pages.entrySet()) {
         JsonArray arr = new JsonArray();
         for (ItemStack st : e.getValue()) {
            arr.add(ItemStack.OPTIONAL_CODEC.encodeStart(ops, st).result().orElse(new JsonObject()));
         }
         root.add(e.getKey(), arr);
      }
      try {
         Files.createDirectories(FeatureConfig.dir());
         com.vibeaddons.core.util.SafeFiles.writeString(file(), GSON.toJson(root));
      } catch (Exception ignored) {
      }
   }

   void clear() {
      this.pages.clear();
      this.loaded = true;
      try {
         Files.deleteIfExists(file());
      } catch (Exception ignored) {
      }
   }

   public static final class Config {
      private static Config instance;
      /** Pages per row (fewer when the screen is too narrow). */
      public int columns = 3;
      /** Opening a page keeps the whole overlay up, with that page's items usable. */
      public boolean keepOpen = true;
      /** "Normal view" pressed: storage menus stay vanilla until "Custom view" is pressed. */
      public boolean normalView = false;
      /** Custom page names, by key ("E01", "B03"). */
      public Map<String, String> names = new java.util.HashMap<>();
      /** Background: 0 Dark, 1 Gradient, 2 Galaxy, 3 Menu theme, 4 Transparent. */
      public int background = 0;
      /** Gradient colours (Palette values). */
      public int gradientTop = 17;
      public int gradientBottom = 0;
      public int opacity = 94;
      public int tileOpacity = 100;
      public int radius = 8;
      public int dim = 75;
      public boolean outline = true;
      public boolean accentOutline = false;
      /** Same options as Custom Inventory: page name colour (Palette), slot style and brightness. */
      public int labelColor = 15;
      public int slotStyle = 0;
      public int slotBrightness = 25;
      /** 0-100, only used on the Transparent background. */
      public int slotOpacity = 35;

      public static Config get() {
         if (instance == null) {
            instance = JsonConfig.load("storageoverlay", Config.class, Config::new);
         }
         return instance;
      }

      public void save() {
         JsonConfig.save("storageoverlay", this);
      }
   }

   static final class SettingsScreen extends VibeScreen {
      SettingsScreen(Screen parent) {
         super("Storage Overlay", parent);
      }

      @Override
      protected void buildRows() {
         Config c = Config.get();
         this.rows.add(new Toggle("Enabled", INSTANCE::isEnabled, INSTANCE::setEnabled));
         this.rows.add(new Toggle("Keep overlay open on pages", () -> c.keepOpen, v -> c.keepOpen = v));
         this.rows.add(new Slider("Pages per row", 1.0, 5.0, 1.0, () -> c.columns, v -> c.columns = (int)Math.round(v), v -> String.valueOf(Math.round(v))));
         this.rows.add(new Header("Background"));
         if (com.vibeaddons.core.ui.Theme.syncs(com.vibeaddons.core.ui.Theme.Sync.STORAGE)) {
            this.rows.add(com.vibeaddons.core.ui.PanelBackground.syncRow(this));
         } else {
            this.rows.add(new Dropdown("Background", BACKGROUNDS, () -> c.background, v -> {
               c.background = v;
               this.rebuild();
            }));
            if (c.background == 1) {
               this.rows.add(new ColorPicker("Gradient top color", () -> c.gradientTop, v -> c.gradientTop = v));
               this.rows.add(new ColorPicker("Gradient bottom color", () -> c.gradientBottom, v -> c.gradientBottom = v));
            }
            if (c.background != 3) {
               if (!transparent()) {
                  this.rows.add(new Slider("Background opacity", 20.0, 100.0, 1.0, () -> c.opacity, v -> c.opacity = (int)Math.round(v), v -> Math.round(v) + "%"));
               }
               this.rows.add(new Slider("Corner roundness", 0.0, 14.0, 1.0, () -> c.radius, v -> c.radius = (int)Math.round(v), v -> String.valueOf(Math.round(v))));
               this.rows.add(new Toggle("Outline", () -> c.outline, v -> c.outline = v));
               this.rows.add(new Toggle("Outline in accent color", () -> c.accentOutline, v -> c.accentOutline = v));
            }
         }
         this.rows.add(new ColorPicker("Page name colour", () -> c.labelColor, v -> c.labelColor = v));
         this.rows.add(new Header("Slots"));
         this.rows.add(new Dropdown("Slot style", SLOT_STYLES, () -> c.slotStyle, v -> c.slotStyle = v));
         this.rows.add(new Slider("Slot brightness", 0.0, 100.0, 5.0, () -> c.slotBrightness, v -> c.slotBrightness = (int)Math.round(v), v -> Math.round(v) + "%"));
         if (transparent()) {
            this.rows.add(new Slider("Slot opacity", 0.0, 100.0, 5.0, () -> c.slotOpacity, v -> c.slotOpacity = (int)Math.round(v), v -> Math.round(v) + "%"));
         } else {
            this.rows.add(new Slider("Page box opacity", 0.0, 100.0, 1.0, () -> c.tileOpacity, v -> c.tileOpacity = (int)Math.round(v), v -> Math.round(v) + "%"));
            this.rows.add(new Slider("Dim game behind", 0.0, 100.0, 5.0, () -> c.dim, v -> c.dim = (int)Math.round(v), v -> Math.round(v) + "%"));
         }
         this.rows.add(new Header("Pages"));
         this.rows.add(new Link("Reset page names", () -> "Reset", () -> {
            c.names.clear();
            c.save();
            return null;
         }));
         this.rows.add(new Link("Forget saved pages", () -> "Clear", () -> {
            INSTANCE.clear();
            return null;
         }));
      }

      @Override
      protected boolean canReset() {
         return true;
      }

      @Override
      protected boolean reset() {
         Config c = Config.get();
         Config d = new Config();
         d.names = c.names;
         d.keepOpen = c.keepOpen;
         d.normalView = c.normalView;
         d.columns = c.columns;
         JsonConfig.assign(c, d);
         this.rebuild();
         return true;
      }

      @Override
      protected void save() {
         Config.get().save();
      }
   }
}
