// Port of Skyblocker's Custom Items (https://github.com/SkyblockerMod/Skyblocker), LGPL-3.0: see LICENSE-LGPL-3.0.txt.
package com.vibeaddons.features.customitems;

import com.vibeaddons.core.ui.VibeScreen;
import com.vibeaddons.core.util.ItemData;
import java.util.ArrayList;
import java.util.List;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.network.chat.Component;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;

/** Editor for one item's looks. Changes show live on the preview and in game. */
public class CustomizeItemScreen extends VibeScreen {
   private static final String[] GLINT = {"Default", "On", "Off"};
   private static final String[] ARMOR = {"", "minecraft:leather", "minecraft:chainmail", "minecraft:iron", "minecraft:gold", "minecraft:diamond", "minecraft:netherite", "minecraft:turtle_scute", "minecraft:elytra"};
   private static final String[] ARMOR_NAMES = {"Default", "Leather", "Chainmail", "Iron", "Gold", "Diamond", "Netherite", "Turtle", "Elytra"};
   /** Which part of the editor to show. ALL shows everything. */
   public enum Section {
      ALL("Customize Item"), ITEMS("Item Look"), DYES("Dye"), HEADS("Head"), NAMES("Name");

      final String title;

      Section(String title) {
         this.title = title;
      }
   }

   private final ItemStack stack;
   private final String uuid;
   private final Section section;

   public CustomizeItemScreen(Screen parent, ItemStack stack) {
      this(parent, stack, Section.ALL);
   }

   public CustomizeItemScreen(Screen parent, ItemStack stack, Section section) {
      super(section.title, parent);
      this.stack = stack;
      this.uuid = ItemData.uuid(stack);
      this.section = section;
   }

   private boolean show(Section s) {
      return this.section == Section.ALL || this.section == s;
   }

   private static CustomItemsConfig c() {
      return CustomItemsConfig.get();
   }

   private void changed() {
      CustomItems.refresh();
   }

   @Override
   protected void buildRows() {
      CustomItemsConfig c = c();
      String id = this.uuid;
      if (this.show(Section.NAMES)) {
         this.rows.add(new Header("Name"));
         this.rows.add(new TextInput("Name", "&6My Item", 120, () -> c.customNames.getOrDefault(id, ""), v -> {
            if (v.isEmpty()) c.customNames.remove(id); else c.customNames.put(id, v);
            this.changed();
         }));
         this.rows.add(new Toggle("Name colour", () -> c.nameColors.containsKey(id), v -> {
            if (v) c.nameColors.put(id, 0xFF55FF); else c.nameColors.remove(id);
            this.changed();
         }));
         this.rows.add(new ColorPicker("Colour", false, () -> 0xFF000000 | c.nameColors.getOrDefault(id, 0xFF55FF), v -> {
            c.nameColors.put(id, v & 0xFFFFFF);
            this.changed();
         }));
         this.rows.add(new Toggle("Gradient", () -> c.nameGradients.containsKey(id), v -> {
            if (v) c.nameGradients.put(id, 0x55FFFF); else c.nameGradients.remove(id);
            this.changed();
         }));
         this.rows.add(new ColorPicker("Gradient end", false, () -> 0xFF000000 | c.nameGradients.getOrDefault(id, 0x55FFFF), v -> {
            c.nameGradients.put(id, v & 0xFFFFFF);
            this.changed();
         }));
         this.rows.add(new Toggle("Bold", () -> Boolean.TRUE.equals(c.nameBold.get(id)), v -> {
            if (v) c.nameBold.put(id, true); else c.nameBold.remove(id);
            this.changed();
         }));
      }

      if (this.show(Section.DYES) && CustomItems.dyeable(this.stack)) {
         this.rows.add(new Header("Dye"));
         boolean custom = c.dyeColors.containsKey(id) || c.animatedDyes.containsKey(id);
         this.rows.add(new Toggle("Custom dye", () -> c.dyeColors.containsKey(id) || c.animatedDyes.containsKey(id), v -> {
            if (v) {
               c.dyeColors.put(id, 0xFF55AA);
            } else {
               c.dyeColors.remove(id);
               c.animatedDyes.remove(id);
            }
            this.changed();
            this.rebuild();
         }));
         if (custom) {
            this.rows.add(new Link("Pick dye", () -> {
               DyePickerScreen.Dye d = DyePickerScreen.find(c.dyeColors.get(id), c.animatedDyes.get(id));
               return d != null ? d.name().replaceAll("§.", "") : "";
            }, () -> new DyePickerScreen(this, d -> {
               if (d.to() != null) {
                  c.dyeColors.put(id, d.from());
                  c.animatedDyes.put(id, new CustomItemsConfig.AnimatedDye(d.from(), d.to(), 2.0F, true, 0.0F));
               } else {
                  c.dyeColors.put(id, d.from());
                  c.animatedDyes.remove(id);
               }
               this.changed();
               c.save();
            })));
            boolean animated = c.animatedDyes.containsKey(id);
            if (!animated) {
               this.rows.add(new ColorPicker("Dye colour", false, () -> 0xFF000000 | c.dyeColors.getOrDefault(id, 0xFF55AA), v -> {
                  c.dyeColors.put(id, v & 0xFFFFFF);
                  this.changed();
               }));
            }
            this.rows.add(new Toggle("Animated dye", () -> c.animatedDyes.containsKey(id), v -> {
               if (v) {
                  int from = c.dyeColors.getOrDefault(id, 0xFF55AA);
                  c.animatedDyes.put(id, new CustomItemsConfig.AnimatedDye(from, 0x55FFFF, 2.0F, true, 0.0F));
               } else {
                  c.animatedDyes.remove(id);
               }
               this.changed();
               this.rebuild();
            }));
            if (animated) {
               this.rows.add(new ColorPicker("Animation start", false, () -> 0xFF000000 | anim(id).keyframes.get(0).color, v -> {
                  anim(id).keyframes.get(0).color = v & 0xFFFFFF;
                  this.changed();
               }));
               this.rows.add(new ColorPicker("Animation end", false, () -> {
                  List<CustomItemsConfig.Keyframe> k = anim(id).keyframes;
                  return 0xFF000000 | k.get(k.size() - 1).color;
               }, v -> {
                  List<CustomItemsConfig.Keyframe> k = anim(id).keyframes;
                  k.get(k.size() - 1).color = v & 0xFFFFFF;
                  this.changed();
               }));
               this.rows.add(new Slider("Animation seconds", 0.1, 10.0, 0.1, () -> anim(id).duration, v -> {
                  anim(id).duration = (float)v;
                  this.changed();
               }, v -> String.format("%.1fs", v)));
               this.rows.add(new Toggle("Cycle back", () -> anim(id).cycleBack, v -> {
                  anim(id).cycleBack = v;
                  this.changed();
               }));
               this.rows.add(new Slider("Animation delay", 0.0, 10.0, 0.1, () -> anim(id).delay, v -> {
                  anim(id).delay = (float)v;
                  this.changed();
               }, v -> String.format("%.1fs", v)));
            }
         }
      }

      if (this.show(Section.ITEMS) && CustomItems.trimmable(this.stack)) {
         List<String> materials = CustomItems.trimMaterials();
         List<String> patterns = CustomItems.trimPatterns();
         String[] matOpts = withNone(materials);
         String[] patOpts = pretty(patterns);
         this.rows.add(new Header("Armor Trim"));
         this.rows.add(new Dropdown("Trim material", matOpts, () -> {
            CustomItemsConfig.Trim t = c.armorTrims.get(id);
            return t == null ? 0 : materials.indexOf(t.material) + 1;
         }, i -> {
            if (i <= 0 || patterns.isEmpty()) {
               c.armorTrims.remove(id);
            } else {
               CustomItemsConfig.Trim t = c.armorTrims.get(id);
               c.armorTrims.put(id, new CustomItemsConfig.Trim(materials.get(i - 1), t != null ? t.pattern : patterns.get(0)));
            }
            this.changed();
         }));
         this.rows.add(new Dropdown("Trim pattern", patOpts, () -> {
            CustomItemsConfig.Trim t = c.armorTrims.get(id);
            return t == null ? 0 : Math.max(0, patterns.indexOf(t.pattern));
         }, i -> {
            if (i < 0 || i >= patterns.size() || materials.isEmpty()) {
               return;
            }
            CustomItemsConfig.Trim t = c.armorTrims.get(id);
            c.armorTrims.put(id, new CustomItemsConfig.Trim(t != null ? t.material : materials.get(0), patterns.get(i)));
            this.changed();
         }));
         this.rows.add(new Dropdown("Armor model", ARMOR_NAMES, () -> {
            String cur = c.armorModels.get(id);
            for (int i = 1; i < ARMOR.length; i++) {
               if (ARMOR[i].equals(cur)) return i;
            }
            return 0;
         }, i -> {
            if (i <= 0 || i >= ARMOR.length) c.armorModels.remove(id); else c.armorModels.put(id, ARMOR[i]);
            this.changed();
         }));
      }

      if (this.show(Section.HEADS) && (this.stack.is(Items.PLAYER_HEAD) || this.section == Section.HEADS)) {
         boolean realHead = this.stack.is(Items.PLAYER_HEAD);
         this.rows.add(new Header("Head Texture"));
         this.rows.add(new Link("Pick head", () -> c.helmetTextures.containsKey(id) ? "Set" : "None",
            () -> new ItemPickerScreen(this, "Pick a head", true, e -> {
               c.helmetTextures.put(id, e.texture());
               if (!realHead) {
                  // Not a head item: turn its model into a player head so the texture shows.
                  c.itemModels.put(id, "minecraft:player_head");
               }
               this.changed();
               c.save();
            })));
         this.rows.add(new Link("Paste texture (base64)", () -> "", () -> {
            String clip = Minecraft.getInstance().keyboardHandler.getClipboard();
            String tex = clip == null ? null : CustomItems.headTexture(clip);
            if (tex != null) {
               c.helmetTextures.put(id, tex);
               if (!realHead) {
                  c.itemModels.put(id, "minecraft:player_head");
               }
               this.changed();
            }
            return null;
         }));
         this.rows.add(new Link("Remove head texture", () -> "", () -> {
            c.helmetTextures.remove(id);
            if (!realHead && "minecraft:player_head".equals(c.itemModels.get(id))) {
               c.itemModels.remove(id);
            }
            this.changed();
            return null;
         }));
      }

      if (this.show(Section.ITEMS)) {
         this.rows.add(new Header("Look"));
         this.rows.add(new Dropdown("Enchant glint", GLINT, () -> {
            Boolean g = c.glints.get(id);
            return g == null ? 0 : g ? 1 : 2;
         }, i -> {
            if (i == 1) c.glints.put(id, true); else if (i == 2) c.glints.put(id, false); else c.glints.remove(id);
            this.changed();
         }));
         this.rows.add(new Link("Item model", () -> modelLabel(c.itemModels.get(id)), () -> new ItemPickerScreen(this, "Pick an item model", false, e -> {
            c.itemModels.put(id, e.model().toString());
            if (e.texture() != null) {
               c.helmetTextures.put(id, e.texture());
            }
            this.changed();
            c.save();
         })));
         this.rows.add(new Link("Remove item model", () -> "", () -> {
            c.itemModels.remove(id);
            this.changed();
            return null;
         }));
      }
      if (this.section == Section.ALL) {
         this.rows.add(new Header("Reset"));
         this.rows.add(new Link("Reset this item", () -> "", () -> {
            c.clear(id);
            this.changed();
            return null;
         }));
      }
   }

   private static CustomItemsConfig.AnimatedDye anim(String id) {
      return c().animatedDyes.computeIfAbsent(id, k -> new CustomItemsConfig.AnimatedDye(0xFF55AA, 0x55FFFF, 2.0F, true, 0.0F));
   }

   private static String modelLabel(String model) {
      return model == null ? "Default" : prettyId(model);
   }

   private static String[] withNone(List<String> ids) {
      List<String> out = new ArrayList<>();
      out.add("None");
      for (String s : ids) out.add(prettyId(s));
      return out.toArray(new String[0]);
   }

   private static String[] pretty(List<String> ids) {
      String[] out = new String[ids.size()];
      for (int i = 0; i < out.length; i++) out[i] = prettyId(ids.get(i));
      return out.length == 0 ? new String[]{"None"} : out;
   }

   private static String prettyId(String id) {
      String p = id.startsWith("minecraft:") ? id.substring(10) : id;
      p = p.replace('_', ' ');
      return p.isEmpty() ? p : Character.toUpperCase(p.charAt(0)) + p.substring(1);
   }

   @Override
   protected int cardWidth() {
      return 130;
   }

   @Override
   protected void drawCard(GuiGraphicsExtractor g, int x, int y, int w, int h, int mx, int my) {
      g.text(this.font, "Preview", x + 8, y + 8, ACCENT, false);
      int size = 48;
      int ix = x + (w - size) / 2;
      int iy = y + 30;
      g.pose().pushMatrix();
      g.pose().translate(ix, iy);
      g.pose().scale(3.0F, 3.0F);
      g.item(this.stack, 0, 0);
      g.pose().popMatrix();
      Component name = c().names ? CustomItems.customName(this.stack) : null;
      if (name == null) {
         name = this.stack.getHoverName();
      }
      int ny = iy + size + 12;
      for (var line : this.font.split(name, w - 16)) {
         g.text(this.font, line, x + 8, ny, -1, true);
         ny += 10;
      }
      g.text(this.font, "Only you see this.", x + 8, y + h - 14, TEXT_DIM, false);
   }

   @Override
   protected void save() {
      c().save();
   }
}
