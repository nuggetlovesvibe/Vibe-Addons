package com.vibeaddons.features.itemtools;

import com.mojang.brigadier.arguments.StringArgumentType;
import com.vibeaddons.core.Category;
import com.vibeaddons.core.Feature;
import com.vibeaddons.core.opts.Opts;
import com.vibeaddons.core.opts.OptsScreen;
import com.vibeaddons.core.render.WorldBoxes;
import com.vibeaddons.core.util.ContainerHooks;
import com.vibeaddons.core.util.Skyblock;
import com.vibeaddons.features.itemvalue.ItemValue;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import net.fabricmc.fabric.api.client.command.v2.ClientCommandRegistrationCallback;
import net.fabricmc.fabric.api.client.command.v2.ClientCommands;
import net.fabricmc.fabric.api.client.rendering.v1.level.LevelRenderEvents;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;

/**
 * Item Finder: one search over everything you own that the mod has seen (storage, sacks, wardrobe, bags, pets, island
 * chests, inventory). Clicking a result opens that menu and marks the item; island chests get a box in the world.
 */
public final class ItemFinder extends Feature {
   public static final ItemFinder INSTANCE = new ItemFinder();
   static final String ID = "itemfinder";
   /** Plain name being looked for, and until when it is marked. */
   private static String wanted;
   private static long wantedUntil;
   private static int[] chest;

   private ItemFinder() {
      super(ID, "Item Finder", "/finditem searches your storage, sacks, wardrobe, bags, pets and island chests at once. Click a result to open it with the item marked", Category.MISC, false);
   }

   @Override
   public String icon() {
      return "⌕";
   }

   @Override
   public int iconColor() {
      return 0xFF7FD8FF;
   }

   @Override
   public Screen createSettingsScreen(Screen parent) {
      return new OptsScreen(parent, this, s -> s
         .slider("secs", "Mark the item for", 10, 180, 5, 60, v -> Math.round(v) + "s")
         .color("color", "Mark colour", 2));
   }

   @Override
   public void init() {
      ItemStore.use(this::isEnabled);
      ClientCommandRegistrationCallback.EVENT.register((d, c) -> d.register(ClientCommands.literal("finditem")
         .executes(ctx -> {
            ItemTools.openFor(this, () -> new Results(""));
            return 1;
         })
         .then(ClientCommands.argument("item", StringArgumentType.greedyString()).executes(ctx -> {
            String q = StringArgumentType.getString(ctx, "item");
            ItemTools.openFor(this, () -> new Results(q));
            return 1;
         }))));
      ContainerHooks.SLOT_PRE.add((screen, g, slot) -> {
         if (marks(slot.getItem())) {
            g.fill(slot.x, slot.y, slot.x + 16, slot.y + 16, color(0.75F));
         }
      });
      LevelRenderEvents.COLLECT_SUBMITS.register(ctx -> {
         int[] c = chest;
         if (c == null || !active() || !Skyblock.inIsland("Private Island")) {
            return;
         }
         try {
            AABB box = new AABB(c[0], c[1], c[2], c[0] + 1, c[1] + 1, c[2] + 1);
            WorldBoxes.filled(ctx, box, color(0.3F), true);
            WorldBoxes.outline(ctx, box, color(1.0F), 2.0F, true);
            WorldBoxes.text(ctx, new Vec3(c[0] + 0.5, c[1] + 1.4, c[2] + 0.5), "§f" + wanted, 1.0F, true);
         } catch (Throwable ignored) {
         }
      });
   }

   private static int color(float alpha) {
      return com.vibeaddons.core.ui.Palette.argb(Opts.color(ID, "color", 2), 0.0F, alpha);
   }

   private static boolean active() {
      if (wanted == null) {
         return false;
      }
      if (!INSTANCE.isEnabled() || System.currentTimeMillis() > wantedUntil) {
         wanted = null;
         chest = null;
         return false;
      }
      return true;
   }

   /** True for the item picked in the finder, while it is marked. Cheap when nothing is being looked for. */
   public static boolean marks(ItemStack st) {
      return wanted != null && !st.isEmpty() && active() && Skyblock.strip(st.getHoverName().getString()).trim().equals(wanted);
   }

   /** Mark colour for other item grids (Storage Overlay). */
   public static int markColor() {
      return color(0.75F);
   }

   private static void go(ItemStore.Place p, String plain) {
      wanted = plain;
      wantedUntil = System.currentTimeMillis() + Opts.i(ID, "secs", 60) * 1000L;
      chest = p.pos;
      if (p.command != null) {
         ItemTools.run(p.command);
      } else {
         net.minecraft.client.Minecraft.getInstance().gui.setScreen(null);
         if (p.pos != null && !Skyblock.inIsland("Private Island")) {
            com.vibeaddons.core.util.Chat.mod("§f" + plain + " §7is in your §f" + p.label.toLowerCase(Locale.ROOT) + "§7. Go there and it gets a box.");
         }
      }
   }

   private static final class Results extends RowScreen {
      private int places;
      private double worth;

      Results(String query) {
         super("Item Finder");
         this.query = query;
      }

      @Override
      protected List<String> header() {
         return List.of("§7" + this.places + " places remembered, worth about §6" + ItemValue.shortNum(this.worth), "§8Open a menu or island chest once to add it. Click an item to go to it.");
      }

      @Override
      protected String emptyText() {
         return "Open your storage, sacks and bags once, they show up here";
      }

      private record Hit(ItemStore.Place place, ItemStore.Item item, String plain, long count, double value) {
      }

      @Override
      protected List<Row> build() {
         List<ItemStore.Place> all = ItemStore.places();
         this.places = all.size() - 1;
         this.worth = 0;
         List<Hit> hits = new ArrayList<>();
         for (ItemStore.Place p : all) {
            Map<String, Hit> merged = new LinkedHashMap<>();
            for (ItemStore.Item i : p.items) {
               double v = ItemValue.unitPrice(i.id, false) * i.count;
               this.worth += v;
               merged.merge(i.name, new Hit(p, i, Skyblock.strip(i.name).trim(), i.count, v),
                  (a, b) -> new Hit(p, a.item, a.plain, a.count + b.count, a.value + b.value));
            }
            hits.addAll(merged.values());
         }
         hits.sort(Comparator.comparingDouble((Hit h) -> -h.value).thenComparing(Hit::plain));
         List<Row> out = new ArrayList<>();
         for (Hit h : hits) {
            String right = "§f" + String.format(Locale.ROOT, "%,d", h.count) + "x" + (h.value > 0 ? " §6" + ItemValue.shortNum(h.value) : "");
            out.add(Row.of(icon(h.item.id), h.item.name, h.place.label, right, List.of(), () -> go(h.place, h.plain)));
         }
         return out;
      }
   }
}
