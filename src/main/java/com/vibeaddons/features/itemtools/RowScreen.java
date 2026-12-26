package com.vibeaddons.features.itemtools;

import com.vibeaddons.core.ui.Fonts;
import com.vibeaddons.core.ui.Theme;
import com.vibeaddons.core.ui.VibeBaseScreen;
import com.vibeaddons.core.util.Keys;
import com.vibeaddons.core.util.Skyblock;
import com.vibeaddons.features.itemlist.ItemRepo;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.gui.components.Button;
import net.minecraft.client.gui.components.EditBox;
import net.minecraft.client.input.MouseButtonEvent;
import net.minecraft.network.chat.Component;
import net.minecraft.world.item.ItemStack;

/** A searchable list window: icon, name, a grey line under it and a value on the right. Used by the item modules. */
abstract class RowScreen extends VibeBaseScreen {
   /**
    * @param right text at the right edge; @param tip tooltip lines; @param click runs when the row is clicked (null = nothing);
    * @param rightClick runs on a right-click (null = same as click); @param child belongs to the row above it, drawn indented
    */
   record Row(ItemStack icon, String name, String sub, String right, List<String> tip, Runnable click, Runnable rightClick, boolean child, String search) {
      static Row of(ItemStack icon, String name, String sub, String right, List<String> tip, Runnable click) {
         return new Row(icon, name, sub, right, tip, click, null, false, Skyblock.strip(name + " " + sub).toLowerCase(Locale.ROOT));
      }
   }

   private static final int ROW = 24;
   private final String heading;
   private List<Row> all = List.of();
   private List<Row> shown = List.of();
   private EditBox search;
   protected String query = "";
   private double scroll;
   private int px;
   private int py;
   private int pw;
   private int ph;
   private long builtAt;
   private int builtVersion = -1;

   RowScreen(String heading) {
      super(Component.literal(heading), null);
      this.heading = heading;
   }

   /** The rows, best first. Called again every few seconds while open, because prices load in the background. */
   protected abstract List<Row> build();

   /** Lines under the title (built after {@link #build}). */
   protected abstract List<String> header();

   protected abstract String emptyText();

   /** Label of an extra button at the bottom, or null. */
   protected String buttonLabel() {
      return null;
   }

   protected void buttonPressed() {
   }

   /** Label of a second button beside the first, or null. */
   protected String secondButtonLabel() {
      return null;
   }

   protected void secondButtonPressed() {
   }

   static ItemStack icon(String id) {
      ItemRepo.Entry e = id == null ? null : ItemRepo.get(id);
      try {
         return e == null ? ItemStack.EMPTY : e.stack();
      } catch (Exception ex) {
         return ItemStack.EMPTY;
      }
   }

   protected final void rebuildRows() {
      this.builtAt = System.currentTimeMillis();
      this.builtVersion = ItemStore.version;
      try {
         this.all = this.build();
      } catch (Exception e) {
         org.slf4j.LoggerFactory.getLogger("vibeaddons").warn("{} list failed", this.heading, e);
         this.all = List.of();
      }
      this.filter();
   }

   private void filter() {
      String[] words = this.query.trim().toLowerCase(Locale.ROOT).split("\\s+");
      List<Row> out = new ArrayList<>();
      rows:
      for (Row r : this.all) {
         for (String w : words) {
            if (!r.search.contains(w)) {
               continue rows;
            }
         }
         out.add(r);
      }
      this.shown = out;
      this.scroll = Math.max(0, Math.min(this.maxScroll(), this.scroll));
   }

   private int listTop() {
      return this.py + 42 + 10 * this.header().size();
   }

   private int listBottom() {
      return this.py + this.ph - 28;
   }

   private double maxScroll() {
      return Math.max(0, this.shown.size() * ROW - (this.listBottom() - this.listTop()));
   }

   @Override
   protected void init() {
      ItemRepo.load(false);
      this.pw = Math.min(this.width - 20, 340);
      this.ph = Math.min(this.height - 16, 340);
      this.px = (this.width - this.pw) / 2;
      this.py = (this.height - this.ph) / 2;
      this.search = new EditBox(this.font, this.px + 8, this.py + 20, this.pw - 16, 14, Component.literal("Search"));
      this.search.setHint(Component.literal("§8Search..."));
      this.search.setMaxLength(100);
      this.search.setValue(this.query);
      this.search.setResponder(t -> {
         this.query = t;
         this.scroll = 0;
         this.filter();
      });
      this.addRenderableWidget(this.search);
      this.setInitialFocus(this.search);
      this.addRenderableWidget(Button.builder(Component.literal("Close"), b -> this.onClose()).bounds(this.px + this.pw - 68, this.py + this.ph - 23, 60, 18).build());
      if (this.buttonLabel() != null) {
         this.addRenderableWidget(Button.builder(Component.literal(this.buttonLabel()), b -> {
            this.buttonPressed();
            b.setMessage(Component.literal(this.buttonLabel()));
            this.rebuildRows();
         }).bounds(this.px + 8, this.py + this.ph - 23, Math.min(190, this.pw - 84), 18).build());
      }
      if (this.secondButtonLabel() != null) {
         int first = this.buttonLabel() != null ? Math.min(190, this.pw - 84) + 4 : 0;
         int w = Math.min(110, this.pw - 84 - first);
         if (w > 40) {
            this.addRenderableWidget(Button.builder(Component.literal(this.secondButtonLabel()), b -> this.secondButtonPressed())
               .bounds(this.px + 8 + first, this.py + this.ph - 23, w, 18).build());
         }
      }
      this.rebuildRows();
   }

   @Override
   public void tick() {
      super.tick();
      long age = System.currentTimeMillis() - this.builtAt;
      if (age > 3000L || this.builtVersion != ItemStore.version && age > 300L) {
         this.rebuildRows();
      }
   }

   private Row at(double mx, double my) {
      if (mx < this.px + 6 || mx >= this.px + this.pw - 6 || my < this.listTop() || my >= this.listBottom()) {
         return null;
      }
      int i = (int) ((my - this.listTop() + this.scroll) / ROW);
      return i >= 0 && i < this.shown.size() ? this.shown.get(i) : null;
   }

   @Override
   public boolean mouseScrolled(double mx, double my, double sx, double sy) {
      this.scroll = Math.max(0, Math.min(this.maxScroll(), this.scroll - sy * ROW * 2));
      return true;
   }

   @Override
   public boolean mouseClicked(MouseButtonEvent e, boolean doubled) {
      Row r = this.at(e.x(), e.y());
      Runnable run = r == null ? null : Keys.button(e) == 1 && r.rightClick != null ? r.rightClick : r.click;
      if (run != null) {
         run.run();
         return true;
      }
      return super.mouseClicked(e, doubled);
   }

   /** Text cut to a width, keeping its colour codes. */
   private String fit(String s, int w) {
      if (Fonts.width(this.font, s) <= w) {
         return s;
      }
      int end = s.length();
      while (end > 1 && Fonts.width(this.font, s.substring(0, end) + "…") > w) {
         end--;
         if (s.charAt(end - 1) == '§') {
            end--;
         }
      }
      return s.substring(0, Math.max(0, end)) + "…";
   }

   @Override
   public void extractRenderState(GuiGraphicsExtractor g, int mx, int my, float dt) {
      Theme.dim(g, this.width, this.height);
      Theme.panel(g, this.px, this.py, this.pw, this.ph);
      Fonts.text(g, this.font, this.heading + " §8(" + this.shown.stream().filter(r -> !r.child).count() + ")", this.px + 8, this.py + 7, Theme.accentLight(), true);
      int hy = this.py + 38;
      for (String h : this.header()) {
         Fonts.text(g, this.font, this.fit(h, this.pw - 16), this.px + 8, hy, 0xFFFFFFFF, true);
         hy += 10;
      }
      int top = this.listTop();
      int bottom = this.listBottom();
      Row hover = this.at(mx, my);
      g.enableScissor(this.px + 2, top, this.px + this.pw - 2, bottom);
      for (int i = (int) (this.scroll / ROW); i < this.shown.size(); i++) {
         int y = top + i * ROW - (int) this.scroll;
         if (y >= bottom) {
            break;
         }
         Row r = this.shown.get(i);
         int in = r.child ? 14 : 0;
         g.fill(this.px + 6 + in, y + 1, this.px + this.pw - 6, y + ROW - 1, r == hover ? Theme.accent(0.25F) : 0x14FFFFFF);
         if (!r.icon.isEmpty()) {
            g.item(r.icon, this.px + 10 + in, y + 4);
         }
         int rw = Fonts.width(this.font, r.right);
         Fonts.text(g, this.font, r.right, this.px + this.pw - 11 - rw, y + 8, 0xFFFFFFFF, true);
         int tw = this.pw - 48 - rw - in;
         Fonts.text(g, this.font, this.fit(r.name, tw), this.px + 31 + in, y + 4, 0xFFFFFFFF, true);
         Fonts.text(g, this.font, this.fit("§7" + r.sub, tw), this.px + 31 + in, y + 14, 0xFFFFFFFF, false);
      }
      g.disableScissor();
      double max = this.maxScroll();
      if (max > 0) {
         int view = bottom - top;
         int bar = Math.max(12, (int) (view * (double) view / (view + max)));
         int by = top + (int) ((view - bar) * this.scroll / max);
         g.fill(this.px + this.pw - 4, by, this.px + this.pw - 2, by + bar, Theme.accent(0.7F));
      }
      if (this.shown.isEmpty()) {
         String t = this.all.isEmpty() ? this.emptyText() : "Nothing matches your search";
         Fonts.text(g, this.font, "§7" + t, this.px + (this.pw - Fonts.width(this.font, "§7" + t)) / 2, top + 14, 0xFFFFFFFF, false);
      }
      super.extractRenderState(g, mx, my, dt);
      if (hover != null && !hover.tip.isEmpty()) {
         List<Component> tip = new ArrayList<>();
         for (String s : hover.tip) {
            tip.add(Component.literal(s));
         }
         g.setComponentTooltipForNextFrame(this.font, tip, mx, my);
      }
   }
}
