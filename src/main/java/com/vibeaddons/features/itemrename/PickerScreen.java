package com.vibeaddons.features.itemrename;

import com.vibeaddons.core.ui.Theme;
import com.vibeaddons.features.itemlist.ItemRepo;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;
import java.util.Locale;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.gui.components.Button;
import net.minecraft.client.gui.components.EditBox;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.client.input.MouseButtonEvent;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.Identifier;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;

/** A searchable list of helmet skins, dyes or item models. Clicking one fills that field in the rename menu. */
public final class PickerScreen extends Screen {
   public enum Mode {
      SKINS("Helmet Skins"), DYES("Dyes"), MODELS("Item Models");

      final String title;

      Mode(String t) {
         this.title = t;
      }
   }

   /** One row: icon, name, description, the value it fills in, and a colour swatch (-1 = none, dyes use value). */
   private record Row(ItemStack icon, String name, String plain, String desc, String value) {
   }

   private static final int CELL = 20;
   private int W = 300;
   private final ItemRenameScreen parent;
   private final Mode mode;
   private final List<Row> all = new ArrayList<>();
   private List<Row> shown = new ArrayList<>();
   private EditBox search;
   private int scroll, px, py, ph, repoSize = -1;

   PickerScreen(ItemRenameScreen parent, Mode mode) {
      super(Component.literal(mode.title));
      this.parent = parent;
      this.mode = mode;
   }

   private void build() {
      this.all.clear();
      if (this.mode == Mode.MODELS) {
         for (Item it : BuiltInRegistries.ITEM) {
            if (it == Items.AIR) continue;
            Identifier id = BuiltInRegistries.ITEM.getKey(it);
            ItemStack st = new ItemStack(it);
            String name = st.getHoverName().getString();
            String value = id.getNamespace().equals("minecraft") ? "minecraft_" + id.getPath() : id.toString();
            this.all.add(new Row(st, "§f" + name, (name + " " + id.getPath()).toLowerCase(Locale.ROOT), "§7" + id, value));
         }
      } else {
         List<ItemRepo.Entry> repo = ItemRepo.all();
         this.repoSize = repo.size();
         for (ItemRepo.Entry e : repo) {
            if (this.mode == Mode.DYES) {
               if (!e.id.startsWith("DYE_")) continue;
               String v = ItemRenameScreen.dyeValue(e);
               if (v.isEmpty()) continue;
               this.all.add(new Row(e.stack(), e.name, e.plainName, (v.contains("-") ? "§dAnimated §7" : "§7") + v, v));
            } else {
               if (e.texture == null || !(e.id.contains("SKIN") || e.plainName.contains("skin"))) continue;
               if (e.id.startsWith("PET_SKIN") || e.id.contains("MINION") || e.plainName.contains("minion")) continue;
               boolean pet = false;
               for (String l : e.lore) if (l.contains("Pet skins") || l.contains(" pets.") || l.contains("Minion Skin")) pet = true;
               if (pet) continue;
               this.all.add(new Row(e.stack(), e.name, e.plainName, skinDesc(e), e.texture));
            }
         }
      }
      this.all.sort(Comparator.comparing(Row::plain));
      filter();
   }

   private static String skinDesc(ItemRepo.Entry e) {
      for (int i = 0; i < e.lore.size(); i++) {
         String p = e.lore.get(i).replaceAll("§.", "").trim();
         if (p.contains("applied to")) {
            String rest = p.substring(p.indexOf("applied to") + 10).trim();
            if (rest.isEmpty() && i + 1 < e.lore.size()) rest = e.lore.get(i + 1).replaceAll("§.", "").trim();
            return "§7For " + rest.replaceAll("[.!]$", "");
         }
      }
      return "";
   }

   private void filter() {
      String q = this.search == null ? "" : this.search.getValue().trim().toLowerCase(Locale.ROOT);
      List<Row> out = new ArrayList<>();
      for (Row r : this.all) if (q.isEmpty() || r.plain().contains(q)) out.add(r);
      this.shown = out;
      this.scroll = Math.min(this.scroll, maxScroll());
   }

   private int listY() {
      return this.py + 40;
   }

   private int listH() {
      return this.ph - 68;
   }

   private int cols() {
      return Math.max(1, (W - 16) / CELL);
   }

   private int gridX() {
      return this.px + (W - cols() * CELL) / 2;
   }

   private int maxScroll() {
      int rows = (this.shown.size() + cols() - 1) / cols();
      return Math.max(0, rows * CELL - listH());
   }

   private int cellAt(double mx, double my) {
      if (my < listY() || my >= listY() + listH()) return -1;
      int c = (int) Math.floor((mx - gridX()) / CELL);
      if (c < 0 || c >= cols()) return -1;
      int r = (int) ((my - listY() + this.scroll) / CELL);
      int i = r * cols() + c;
      return i < this.shown.size() ? i : -1;
   }

   @Override
   protected void init() {
      this.ph = Math.min(this.height - 20, 320);
      this.W = Math.min(this.width - 40, 16 + 18 * CELL);
      this.px = (this.width - W) / 2;
      this.py = (this.height - this.ph) / 2;
      String q = this.search == null ? "" : this.search.getValue();
      this.search = new EditBox(this.font, this.px + 8, this.py + 20, W - 16, 14, Component.literal("Search"));
      this.search.setHint(Component.literal("§8Search " + this.mode.title.toLowerCase(Locale.ROOT) + " by name..."));
      this.search.setValue(q);
      this.search.setResponder(t -> {
         this.scroll = 0;
         filter();
      });
      this.addRenderableWidget(this.search);
      this.setInitialFocus(this.search);
      this.addRenderableWidget(Button.builder(Component.literal("Back"), b -> this.onClose()).bounds(this.px + W - 68, this.py + this.ph - 24, 60, 18).build());
      build();
   }

   @Override
   public void onClose() {
      Minecraft.getInstance().gui.setScreen(this.parent);
   }

   @Override
   public boolean mouseScrolled(double mx, double my, double sx, double sy) {
      this.scroll = Math.max(0, Math.min(maxScroll(), this.scroll - (int) (sy * CELL * 2)));
      return true;
   }

   @Override
   public boolean mouseClicked(MouseButtonEvent e, boolean doubled) {
      {
         int idx = cellAt(e.x(), e.y());
         if (idx >= 0) {
            Row r = this.shown.get(idx);
            this.parent.picked(this.mode, r.value(), r.name());
            this.onClose();
            return true;
         }
      }
      return super.mouseClicked(e, doubled);
   }

   @Override
   public void extractRenderState(GuiGraphicsExtractor g, int mx, int my, float dt) {
      if (this.mode != Mode.MODELS && this.repoSize != ItemRepo.all().size()) build();
      Theme.panel(g, this.px, this.py, W, this.ph);
      g.text(this.font, "§d" + this.mode.title + " §8(" + this.shown.size() + ")", this.px + 8, this.py + 7, 0xFFFFFFFF, true);
      g.enableScissor(this.px, listY(), this.px + W, listY() + listH());
      Row hovered = null;
      int hi = cellAt(mx, my);
      int cols = cols();
      int firstRow = this.scroll / CELL;
      for (int i = firstRow * cols; i < this.shown.size() && i < (firstRow + listH() / CELL + 2) * cols; i++) {
         Row r = this.shown.get(i);
         int cx = gridX() + (i % cols) * CELL, cy = listY() + (i / cols) * CELL - this.scroll;
         if (i == hi) g.fill(cx + 1, cy + 1, cx + CELL - 1, cy + CELL - 1, 0x55FFFFFF);
         g.item(r.icon(), cx + 2, cy + 2);
         if (i == hi) hovered = r;
      }
      g.disableScissor();
      if (this.shown.isEmpty()) {
         g.text(this.font, this.mode != Mode.MODELS && ItemRepo.all().isEmpty() ? "§7Loading..." : "§7Nothing found", this.px + 10, listY() + 4, 0xFFFFFFFF, false);
      }
      g.text(this.font, "§7Click one to use it", this.px + 8, this.py + this.ph - 19, 0xFFFFFFFF, false);
      super.extractRenderState(g, mx, my, dt);
      if (hovered != null) {
         if (this.mode == Mode.MODELS) {
            g.setComponentTooltipForNextFrame(this.font, List.of(Component.literal(hovered.name()), Component.literal(hovered.desc())), mx, my);
         } else {
            List<Component> tip = new ArrayList<>(Screen.getTooltipFromItem(Minecraft.getInstance(), hovered.icon()));
            if (!hovered.desc().isEmpty()) tip.add(1, Component.literal(hovered.desc()));
            g.setComponentTooltipForNextFrame(this.font, tip, mx, my);
         }
      }
   }

   @Override
   public boolean isPauseScreen() {
      return false;
   }
}
