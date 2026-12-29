package com.vibeaddons.features.itemvalue;

import com.google.gson.JsonObject;
import com.mojang.blaze3d.platform.InputConstants;
import com.vibeaddons.VibeAddons;
import com.vibeaddons.core.Category;
import com.vibeaddons.core.Feature;
import com.vibeaddons.core.JsonConfig;
import com.vibeaddons.core.hud.HudLayout;
import com.vibeaddons.core.hud.HudPos;
import com.vibeaddons.core.hud.HudStyle;
import com.vibeaddons.core.hud.PosElement;
import com.vibeaddons.core.ui.Fonts;
import com.vibeaddons.core.ui.Theme;
import com.vibeaddons.core.ui.VibeScreen;
import com.vibeaddons.core.util.Compat;
import com.vibeaddons.core.util.ContainerHooks;
import com.vibeaddons.core.util.ItemData;
import com.vibeaddons.core.util.Skyblock;
import com.vibeaddons.features.itemlist.ItemRepo;
import java.util.ArrayList;
import java.util.List;
import java.util.function.ToDoubleFunction;
import net.fabricmc.fabric.api.client.keymapping.v1.KeyMappingHelper;
import net.fabricmc.fabric.api.client.screen.v1.ScreenEvents;
import net.minecraft.client.KeyMapping;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.Font;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.client.gui.screens.inventory.AbstractContainerScreen;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.world.inventory.Slot;
import net.minecraft.world.item.ItemStack;

/**
 * Estimated Item Value: while you hover an item, a panel at the side of the screen lists what it's worth piece by piece:
 * the clean item, reforge, stars, potato books, gems, scrolls, every enchant... and the total. See {@link ItemBreakdown}.
 */
public final class EstimatedValue extends Feature {
   public static final EstimatedValue INSTANCE = new EstimatedValue();
   private static final int LINE = 10;
   private static final int PAD = 6;
   private static final int GAP = 12;

   /** Left text and right text; both empty = a thin divider. */
   private record Row(String left, String right) {
   }

   /** Item the last tooltip was asked for through a stack (screens that don't use container slots). */
   private static ItemStack tooltip = ItemStack.EMPTY;

   private static KeyMapping holdKey;

   private CompoundTag shownTag;
   private int shownCount;
   private long builtAt;
   private List<Row> rows = List.of();

   private EstimatedValue() {
      super("estimatedvalue", "Estimated Item Value", "Hover an item to see a panel that breaks down its value: the clean item, stars, potato books, gems, scrolls, every enchant and the total", Category.MISC, false);
   }

   @Override
   public String icon() {
      return "$";
   }

   @Override
   public int iconColor() {
      return 0xFF69DB7C;
   }

   @Override
   public Screen createSettingsScreen(Screen parent) {
      return new SettingsScreen(parent);
   }

   static Config c() {
      return Config.get();
   }

   public static void tooltipFor(ItemStack stack) {
      tooltip = stack;
   }

   @Override
   public void init() {
      holdKey = KeyMappingHelper.registerKeyMapping(
         new KeyMapping("key.vibeaddons.estimatedvalue", InputConstants.Type.KEYSYM, InputConstants.KEY_LALT, VibeAddons.KEY_CATEGORY));
      HudPos def = new HudPos();
      def.copy(new Config().pos);
      HudLayout.register(new PosElement("Estimated Item Value", () -> c().pos, def, () -> size(sample())[0], () -> size(sample())[1],
         g -> draw(g, sample()), () -> c().save(), this::isEnabled));
      ScreenEvents.AFTER_INIT.register((mc, screen, w, h) -> ScreenEvents.afterExtract(screen).register((s, g, mx, my, d) -> {
         ItemStack asked = tooltip;
         tooltip = ItemStack.EMPTY;
         if (!this.isEnabled() || !Skyblock.inSkyblock() || c().holdToShow && !held()) {
            return;
         }
         try {
            this.show(s, g, hovered(s, asked));
         } catch (Throwable ignored) {
         }
      }));
   }

   private static boolean held() {
      InputConstants.Key k = KeyMappingHelper.getBoundKeyOf(holdKey);
      return k.getType() == InputConstants.Type.KEYSYM && !k.equals(InputConstants.UNKNOWN) && Compat.keyDown(k.getValue());
   }

   private static ItemStack hovered(Screen s, ItemStack asked) {
      if (!asked.isEmpty() || !(s instanceof AbstractContainerScreen<?> cs)
         || com.vibeaddons.features.storageoverlay.StorageOverlay.INSTANCE.takesOver(s)) {
         return asked;
      }
      Slot slot = ContainerHooks.hovered(cs);
      return slot == null ? ItemStack.EMPTY : slot.getItem();
   }

   private void show(Screen s, GuiGraphicsExtractor g, ItemStack stack) {
      CompoundTag tag = ItemData.tag(stack);
      if (tag.getStringOr("id", "").isEmpty()) {
         return;
      }
      long now = System.currentTimeMillis();
      // Prices arrive in the background, so the same item is worked out again now and then.
      if (tag != this.shownTag && !tag.equals(this.shownTag) || stack.getCount() != this.shownCount || now - this.builtAt > 500L) {
         this.shownTag = tag;
         this.shownCount = stack.getCount();
         this.builtAt = now;
         this.rows = build(stack, tag);
      }
      if (this.rows.isEmpty()) {
         return;
      }
      int[] size = size(this.rows);
      HudPos pos = c().pos;
      // Long lists shrink to stay on the screen.
      float scale = Math.min(pos.scale, Math.min((s.height - 4.0F) / size[1], (s.width - 4.0F) / size[0]));
      int x = Math.max(2, Math.min(pos.x(s.width), Math.round(s.width - 2 - size[0] * scale)));
      int y = Math.max(2, Math.min(pos.y(s.height), Math.round(s.height - 2 - size[1] * scale)));
      g.pose().pushMatrix();
      g.pose().translate(x, y);
      g.pose().scale(scale, scale);
      draw(g, this.rows);
      g.pose().popMatrix();
   }

   // ---- content ----

   private static double price(String id) {
      boolean buy = c().priceSource == 0;
      double v = ItemValue.unitPrice(id, buy);
      return v > 0 ? v : ItemValue.unitPrice(id, !buy); // nobody selling (or buying) right now
   }

   /** Price of the clean item: Bazaar, else the cheapest BIN right now, else the price list's average. */
   private static double basePrice(String tag, String key) {
      if (CoflPrices.onBazaar(tag)) {
         return price(key);
      }
      Long live = CoflPrices.tagsLoaded() ? CoflPrices.liveBin(tag) : null;
      double v = live != null ? live : price(key);
      return v > 0 || !key.startsWith("STARRED_") ? v : basePrice(tag.substring(8), key.substring(8));
   }

   /** What fragging this item took, or an empty list (not fragged, or the item repo hasn't loaded yet). */
   private static List<ItemBreakdown.Part> frags(String key) {
      if (!key.startsWith("STARRED_")) {
         return List.of();
      }
      ItemRepo.Entry e = ItemRepo.get(key);
      if (e == null) {
         ItemRepo.load(false);
         return List.of();
      }
      for (ItemRepo.Recipe r : e.recipes) {
         if (r.type == ItemRepo.RecipeType.CRAFTING) {
            List<ItemBreakdown.Part> frags = ItemBreakdown.frags(r.inputs, key.substring(8), id -> {
               ItemRepo.Entry part = ItemRepo.get(id);
               return part == null ? ItemBreakdown.title(id) : Skyblock.strip(part.name);
            }, EstimatedValue::price);
            if (!frags.isEmpty()) {
               return frags;
            }
         }
      }
      return List.of();
   }

   private static List<Row> build(ItemStack stack, CompoundTag tag) {
      CoflPrices.start();
      String cofl = ItemValue.coflTag(stack);
      String key = ItemValue.priceKey(stack);
      if (cofl == null || key == null || !ItemValue.bazaarLoaded()) {
         return List.of();
      }
      ToDoubleFunction<String> price = EstimatedValue::price;
      JsonObject pet = ItemBreakdown.petInfo(tag);
      ItemBreakdown b;
      if (pet != null) {
         CoflPrices.Ah ah = CoflPrices.tagsLoaded() ? CoflPrices.ah(stack, cofl) : null;
         double base = ah == null ? 0 : ah.lbin() > 0 ? ah.lbin() : ah.median();
         b = ItemBreakdown.pet(pet, base > 0 ? base : price(key), price);
      } else {
         if (key.equals("RUNE") || key.equals("UNIQUE_RUNE")) {
            CompoundTag runes = tag.getCompoundOrEmpty("runes");
            key = cofl + "_" + (runes.isEmpty() ? 1 : runes.getIntOr(runes.keySet().iterator().next(), 1));
            b = new ItemBreakdown(price(key), List.of(), List.of());
         } else {
            // Fragged items: the clean one plus its fragments. The cheapest fragged one for sale nearly always has upgrades on it already.
            List<ItemBreakdown.Part> frags = frags(key);
            double clean = frags.isEmpty() ? 0 : basePrice(key.substring(8), key.substring(8));
            b = clean > 0 ? ItemBreakdown.of(tag, clean, frags, ItemValue::upgradeInfo, price)
               : ItemBreakdown.of(tag, key.equals("ENCHANTED_BOOK") ? 0 : basePrice(cofl, key), ItemValue::upgradeInfo, price);
         }
      }
      if (b.total() <= 0 || b.plain() && CoflPrices.onBazaar(cofl) && !c().bazaarItems) {
         return List.of();
      }
      return rows(ItemData.formatted(stack.getHoverName()), b, Math.max(1, stack.getCount()), pet != null ? "Pet (cheapest similar)" : "Base item", key.equals("ENCHANTED_BOOK"));
   }

   private static List<Row> rows(String name, ItemBreakdown b, int count, String baseLabel, boolean mixedBook) {
      Config c = c();
      List<Row> out = new ArrayList<>();
      out.add(new Row("§a§lEstimated Item Value", ""));
      out.add(new Row(name, ""));
      out.add(new Row("", ""));
      if (b.base() > 0) {
         out.add(new Row("§7" + baseLabel, coins(b.base())));
      } else if (!mixedBook) {
         out.add(new Row("§7" + baseLabel, coins(0)));
      }
      for (ItemBreakdown.Part p : b.parts()) {
         out.add(new Row(p.label(), coins(p.price())));
      }
      if (!b.enchants().isEmpty()) {
         out.add(new Row("§7Enchantments", coins(b.enchantTotal())));
         int n = Math.min(c.maxEnchants, b.enchants().size());
         for (int i = 0; i < n; i++) {
            out.add(new Row("  " + b.enchants().get(i).label(), coins(b.enchants().get(i).price())));
         }
         if (n > 0 && n < b.enchants().size()) {
            double rest = 0;
            for (ItemBreakdown.Part p : b.enchants().subList(n, b.enchants().size())) {
               rest += p.price();
            }
            out.add(new Row("  §8+" + (b.enchants().size() - n) + " more", rest > 0 ? "§8" + ItemValue.shortNum(rest) : coins(0)));
         }
      }
      out.add(new Row("", ""));
      out.add(new Row(b.missing() || b.base() <= 0 && !mixedBook ? "§aTotal §8(without missing prices)" : "§aTotal", "§6§l" + ItemValue.shortNum(b.total())));
      if (count > 1) {
         out.add(new Row("§a" + count + "x", "§6§l" + ItemValue.shortNum(b.total() * count)));
      }
      return out;
   }

   private static String coins(double v) {
      return v > 0 ? "§6" + ItemValue.shortNum(v) : "§8no price";
   }

   private static List<Row> sample;

   private static List<Row> sample() {
      if (sample == null) {
         List<ItemBreakdown.Part> parts = List.of(new ItemBreakdown.Part("§7Reforge: §9Precise", 4.2e6), new ItemBreakdown.Part("§6Recombobulated", 10e6),
            new ItemBreakdown.Part("§7Stars §e5/5", 9.2e6), new ItemBreakdown.Part("§7Hot Potato Books §e10/10", 0.8e6),
            new ItemBreakdown.Part("§7Fuming Potato Books §e5/5", 7e6), new ItemBreakdown.Part("§7Art of War", 23e6));
         List<ItemBreakdown.Part> ench = List.of(new ItemBreakdown.Part("§d§lSoul Eater 5", 14.8e6), new ItemBreakdown.Part("§9Dragon Hunter 5", 12e6));
         sample = rows("§dPrecise Terminator", new ItemBreakdown(355e6, parts, ench), 1, "Base item", false);
      }
      return sample;
   }

   // ---- drawing ----

   private static int[] size(List<Row> rows) {
      Font font = Minecraft.getInstance().font;
      int w = 0;
      int h = PAD * 2 - 2;
      for (Row r : rows) {
         boolean line = r.left.isEmpty();
         h += line ? 5 : LINE;
         if (!line) {
            w = Math.max(w, Fonts.width(font, r.left) + (r.right.isEmpty() ? 0 : GAP + Fonts.width(font, r.right)));
         }
      }
      return new int[]{w + PAD * 2, h};
   }

   private static void draw(GuiGraphicsExtractor g, List<Row> rows) {
      Font font = Minecraft.getInstance().font;
      int[] size = size(rows);
      if (!HudStyle.clear(c().transparent)) {
         Theme.window(g, 0, 0, size[0], size[1]);
      }
      int y = PAD;
      for (Row r : rows) {
         if (r.left.isEmpty()) {
            g.fill(PAD, y + 1, size[0] - PAD, y + 2, 0x30FFFFFF);
            y += 5;
            continue;
         }
         Fonts.text(g, font, r.left, PAD, y, 0xFFFFFFFF, true);
         if (!r.right.isEmpty()) {
            Fonts.text(g, font, r.right, size[0] - PAD - Fonts.width(font, r.right), y, 0xFFFFFFFF, true);
         }
         y += LINE;
      }
   }

   // ---- settings ----

   public static final class Config {
      private static Config instance;
      public HudPos pos = new HudPos(0.008F, 0.12F);
      /** 0 = Bazaar instant buy (what it costs to add), 1 = instant sell. */
      public int priceSource = 0;
      public int maxEnchants = 12;
      /** Also for plain Bazaar items with nothing applied. */
      public boolean bazaarItems = false;
      public boolean transparent = false;
      /** Only while the key is held, instead of on every hover. */
      public boolean holdToShow = false;

      public static Config get() {
         if (instance == null) {
            instance = JsonConfig.load("estimatedvalue", Config.class, Config::new);
            if (instance.pos == null) {
               instance.pos = new Config().pos;
            }
         }
         return instance;
      }

      public void save() {
         JsonConfig.save("estimatedvalue", this);
      }
   }

   static final class SettingsScreen extends VibeScreen {
      SettingsScreen(Screen parent) {
         super("Estimated Item Value", parent);
      }

      @Override
      protected void buildRows() {
         Config c = Config.get();
         this.rows.add(new Toggle("Enabled", INSTANCE::isEnabled, INSTANCE::setEnabled));
         this.rows.add(new Toggle("Only while holding a key", () -> c.holdToShow, v -> c.holdToShow = v));
         this.rows.add(new Keybind("Key to hold (keyboard only)", holdKey) {
            @Override
            protected void bind(InputConstants.Key key) {
               if (key.getType() == InputConstants.Type.KEYSYM) {
                  super.bind(key);
               }
            }
         });
         this.rows.add(new Dropdown("Bazaar price", new String[]{"Instant buy", "Instant sell"}, () -> c.priceSource, v -> c.priceSource = v));
         this.rows.add(new Slider("Enchants listed", 0, 30, 1, () -> c.maxEnchants, v -> c.maxEnchants = (int) v, v -> String.valueOf((int) v)));
         this.rows.add(new Toggle("Also for plain Bazaar items", () -> c.bazaarItems, v -> c.bazaarItems = v));
         this.rows.add(new Toggle("Transparent", () -> c.transparent, v -> c.transparent = v));
         this.rows.add(new Link("Auction prices provided by SkyCofl", () -> "sky.coflnet.com", () -> null));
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
