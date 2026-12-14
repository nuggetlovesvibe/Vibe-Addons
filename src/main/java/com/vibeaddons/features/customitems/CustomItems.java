// Port of Skyblocker's Custom Items (https://github.com/SkyblockerMod/Skyblocker), LGPL-3.0: see LICENSE-LGPL-3.0.txt.
package com.vibeaddons.features.customitems;

import com.google.common.collect.ImmutableMultimap;
import com.mojang.authlib.GameProfile;
import com.mojang.authlib.properties.Property;
import com.mojang.authlib.properties.PropertyMap;
import com.mojang.brigadier.arguments.BoolArgumentType;
import com.mojang.brigadier.arguments.FloatArgumentType;
import com.mojang.brigadier.arguments.StringArgumentType;
import com.mojang.brigadier.context.CommandContext;
import com.vibeaddons.core.Category;
import com.vibeaddons.core.Feature;
import com.vibeaddons.core.util.Chat;
import com.vibeaddons.core.util.ItemData;
import com.vibeaddons.features.packdisabler.PackDisabler;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.UUID;
import java.util.concurrent.ConcurrentHashMap;
import java.util.function.Consumer;
import net.fabricmc.fabric.api.client.command.v2.ClientCommandRegistrationCallback;
import net.fabricmc.fabric.api.client.command.v2.ClientCommands;
import net.fabricmc.fabric.api.client.command.v2.FabricClientCommandSource;
import net.fabricmc.fabric.api.client.event.lifecycle.v1.ClientTickEvents;
import net.fabricmc.fabric.api.client.item.v1.ItemTooltipCallback;
import net.minecraft.ChatFormatting;
import net.minecraft.client.Minecraft;
import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.core.Holder;
import net.minecraft.core.component.DataComponentType;
import net.minecraft.core.component.DataComponents;
import net.minecraft.core.registries.Registries;
import net.minecraft.network.chat.Component;
import net.minecraft.network.chat.MutableComponent;
import net.minecraft.network.chat.Style;
import net.minecraft.network.chat.TextColor;
import net.minecraft.resources.Identifier;
import net.minecraft.resources.ResourceKey;
import net.minecraft.tags.ItemTags;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.item.component.ResolvableProfile;
import net.minecraft.world.item.equipment.EquipmentAsset;
import net.minecraft.world.item.equipment.EquipmentAssets;
import net.minecraft.world.item.equipment.trim.ArmorTrim;
import net.minecraft.world.item.equipment.trim.TrimMaterial;
import net.minecraft.world.item.equipment.trim.TrimPattern;

/**
 * Custom Items: give your own SkyBlock items (by UUID) a custom name, dye colour, animated dye, armor trim,
 * enchant glint, helmet texture, item model or armor model. Only you see it. Edit the held item with /customitem.
 */
public final class CustomItems extends Feature {
   public static final CustomItems INSTANCE = new CustomItems();

   /** Feature on and at least one item customised. Checked first in every hook so they cost nothing otherwise. */
   private static volatile boolean active;
   private static final Map<String, Component> NAME_CACHE = new ConcurrentHashMap<>();
   private static final Map<String, ResolvableProfile> PROFILE_CACHE = new ConcurrentHashMap<>();
   private static final Map<String, Optional<ArmorTrim>> TRIM_CACHE = new ConcurrentHashMap<>();
   private static final Map<String, Optional<Identifier>> ID_CACHE = new ConcurrentHashMap<>();
   private static ClientLevel trimLevel;
   private static long animStart = System.nanoTime();

   private CustomItems() {
      super("customitems", "Custom Items", "Rename, dye, trim, re-skin and re-model your own items. Only you see it. /customitem", Category.COSMETICS, false);
   }

   @Override
   public String icon() {
      return "✎";
   }

   @Override
   public int iconColor() {
      return 0xFFFFAAD4;
   }

   @Override
   public Screen createSettingsScreen(Screen parent) {
      return new CustomItemsScreen(parent);
   }

   @Override
   protected void onToggle(boolean enabled) {
      refresh();
   }

   private static CustomItemsConfig c() {
      return CustomItemsConfig.get();
   }

   /** Recomputes the fast gate and drops cached names/models. Call after changing the config. */
   public static void refresh() {
      NAME_CACHE.clear();
      ID_CACHE.clear();
      try {
         active = INSTANCE.isEnabled() && !c().isEmpty();
      } catch (Throwable t) {
         active = false;
      }
   }

   @Override
   public void init() {
      CustomItemsConfig.get();
      ClientTickEvents.END_CLIENT_TICK.register(mc -> {
         // License state can change at any time, so keep the gate in sync.
         boolean now = INSTANCE.isEnabled() && !c().isEmpty();
         if (now != active) {
            refresh();
         }
         if (mc.level != trimLevel) {
            trimLevel = mc.level;
            TRIM_CACHE.clear();
            animStart = System.nanoTime();
         }
      });

      ItemTooltipCallback.EVENT.register((stack, context, flag, lines) -> {
         if (lines.isEmpty()) {
            return;
         }
         Component name = customName(stack);
         if (name != null) {
            lines.set(0, name);
         }
      });

      ClientCommandRegistrationCallback.EVENT.register((dispatcher, ctx) -> dispatcher.register(
         ClientCommands.literal("customitem")
            .executes(cc -> openEditor())
            .then(ClientCommands.literal("name")
               .executes(cc -> edit(cfg -> cfg.customNames.remove(uuid()), "§eName removed."))
               .then(ClientCommands.argument("text", StringArgumentType.greedyString())
                  .executes(cc -> edit(cfg -> cfg.customNames.put(uuid(), StringArgumentType.getString(cc, "text")), "§aName set."))))
            .then(ClientCommands.literal("dye")
               .executes(cc -> editDyeable(cfg -> cfg.dyeColors.remove(uuid()), "§eDye removed."))
               .then(ClientCommands.argument("hex", StringArgumentType.word())
                  .executes(cc -> {
                     Integer col = hex(StringArgumentType.getString(cc, "hex"));
                     return col == null ? bad("§cUse a hex colour like #FF55AA.") : editDyeable(cfg -> cfg.dyeColors.put(uuid(), col), "§aDye set.");
                  })))
            .then(ClientCommands.literal("animateddye")
               .executes(cc -> editDyeable(cfg -> cfg.animatedDyes.remove(uuid()), "§eAnimated dye removed."))
               .then(ClientCommands.argument("from", StringArgumentType.word())
                  .then(ClientCommands.argument("to", StringArgumentType.word())
                     .then(ClientCommands.argument("seconds", FloatArgumentType.floatArg(0.1F, 10.0F))
                        .then(ClientCommands.argument("cycleBack", BoolArgumentType.bool())
                           .executes(cc -> animatedDye(cc, 0.0F))
                           .then(ClientCommands.argument("delay", FloatArgumentType.floatArg(0.0F))
                              .executes(cc -> animatedDye(cc, FloatArgumentType.getFloat(cc, "delay")))))))))
            .then(ClientCommands.literal("trim")
               .executes(cc -> editTrimmable(cfg -> cfg.armorTrims.remove(uuid()), "§eTrim removed."))
               .then(ClientCommands.argument("material", StringArgumentType.word())
                  .suggests((cc, b) -> {
                     trimMaterials().forEach(b::suggest);
                     return b.buildFuture();
                  })
                  .then(ClientCommands.argument("pattern", StringArgumentType.word())
                     .suggests((cc, b) -> {
                        trimPatterns().forEach(b::suggest);
                        return b.buildFuture();
                     })
                     .executes(cc -> {
                        String m = StringArgumentType.getString(cc, "material");
                        String p = StringArgumentType.getString(cc, "pattern");
                        if (!trimMaterials().contains(m) || !trimPatterns().contains(p)) {
                           return bad("§cUnknown trim material or pattern.");
                        }
                        return editTrimmable(cfg -> cfg.armorTrims.put(uuid(), new CustomItemsConfig.Trim(m, p)), "§aTrim set.");
                     }))))
            .then(ClientCommands.literal("glint")
               .then(ClientCommands.literal("on").executes(cc -> edit(cfg -> cfg.glints.put(uuid(), true), "§aGlint forced on.")))
               .then(ClientCommands.literal("off").executes(cc -> edit(cfg -> cfg.glints.put(uuid(), false), "§aGlint forced off.")))
               .then(ClientCommands.literal("default").executes(cc -> edit(cfg -> cfg.glints.remove(uuid()), "§eGlint back to default."))))
            .then(ClientCommands.literal("head")
               .executes(cc -> editHead(cfg -> cfg.helmetTextures.remove(uuid()), "§eHead texture removed."))
               .then(ClientCommands.argument("texture", StringArgumentType.greedyString())
                  .executes(cc -> {
                     String tex = headTexture(StringArgumentType.getString(cc, "texture"));
                     return tex == null ? bad("§cGive a SkyBlock item ID (like WISE_DRAGON_HELMET) or a base64 skin texture.")
                        : editHead(cfg -> cfg.helmetTextures.put(uuid(), tex), "§aHead texture set.");
                  })))
            .then(ClientCommands.literal("model")
               .executes(cc -> edit(cfg -> cfg.itemModels.remove(uuid()), "§eItem model removed."))
               .then(ClientCommands.argument("id", StringArgumentType.greedyString())
                  .executes(cc -> {
                     Identifier id = Identifier.tryParse(StringArgumentType.getString(cc, "id").trim());
                     return id == null ? bad("§cInvalid model ID, e.g. minecraft:diamond_sword.") : edit(cfg -> cfg.itemModels.put(uuid(), id.toString()), "§aItem model set.");
                  })))
            .then(ClientCommands.literal("armormodel")
               .executes(cc -> edit(cfg -> cfg.armorModels.remove(uuid()), "§eArmor model removed."))
               .then(ClientCommands.argument("id", StringArgumentType.greedyString())
                  .executes(cc -> {
                     Identifier id = Identifier.tryParse(StringArgumentType.getString(cc, "id").trim());
                     return id == null ? bad("§cInvalid armor model ID, e.g. minecraft:netherite.") : edit(cfg -> cfg.armorModels.put(uuid(), id.toString()), "§aArmor model set.");
                  })))
            .then(ClientCommands.literal("reset").executes(cc -> edit(cfg -> cfg.clear(uuid()), "§eAll customisations removed from this item.")))
      ));
   }

   // ---------------------------------------------------------------- commands

   static ItemStack held() {
      Minecraft mc = Minecraft.getInstance();
      return mc.player == null ? ItemStack.EMPTY : mc.player.getMainHandItem();
   }

   private static String uuid() {
      return ItemData.uuid(held());
   }

   private static int bad(String msg) {
      Chat.mod(msg);
      return 0;
   }

   /** Null if the held item can be customised, otherwise the reason it can't. */
   private static String heldProblem() {
      if (!INSTANCE.isEnabled()) {
         return "§cEnable Custom Items in /vibe first.";
      }
      ItemStack s = held();
      if (s.isEmpty()) {
         return "§cHold the item you want to customise.";
      }
      if (ItemData.uuid(s).isBlank()) {
         return "§cThis item has no UUID, so it can't be customised.";
      }
      return null;
   }

   private static int edit(Consumer<CustomItemsConfig> change, String done) {
      String problem = heldProblem();
      if (problem != null) {
         return bad(problem);
      }
      change.accept(c());
      c().save();
      Chat.mod(done);
      return 1;
   }

   private static int editDyeable(Consumer<CustomItemsConfig> change, String done) {
      if (heldProblem() == null && !dyeable(held())) {
         return bad("§cThis item can't be dyed.");
      }
      return edit(change, done);
   }

   private static int editTrimmable(Consumer<CustomItemsConfig> change, String done) {
      if (heldProblem() == null && !trimmable(held())) {
         return bad("§cThis item isn't an armor piece that takes trims.");
      }
      return edit(change, done);
   }

   private static int editHead(Consumer<CustomItemsConfig> change, String done) {
      if (heldProblem() == null && !held().is(Items.PLAYER_HEAD)) {
         return bad("§cOnly head items (like most helmets) can get a head texture.");
      }
      return edit(change, done);
   }

   private static int animatedDye(CommandContext<FabricClientCommandSource> cc, float delay) {
      Integer from = hex(StringArgumentType.getString(cc, "from"));
      Integer to = hex(StringArgumentType.getString(cc, "to"));
      if (from == null || to == null) {
         return bad("§cUse hex colours like #FF55AA.");
      }
      float secs = FloatArgumentType.getFloat(cc, "seconds");
      boolean back = BoolArgumentType.getBool(cc, "cycleBack");
      return editDyeable(cfg -> cfg.animatedDyes.put(uuid(), new CustomItemsConfig.AnimatedDye(from, to, secs, back, delay)), "§aAnimated dye set.");
   }

   private static int openEditor() {
      String problem = heldProblem();
      if (problem != null) {
         return bad(problem);
      }
      Minecraft mc = Minecraft.getInstance();
      ItemStack stack = held().copy();
      mc.execute(() -> mc.gui.setScreen(new CustomizeItemScreen(null, stack)));
      return 1;
   }

   /** Opens the editor for the held item from a menu. Returns null (and explains in chat) if it can't. */
   static Screen editorFor(Screen parent) {
      String problem = heldProblem();
      if (problem != null) {
         Chat.mod(problem);
         return null;
      }
      return new CustomizeItemScreen(parent, held().copy());
   }

   static Integer hex(String s) {
      if (s == null) {
         return null;
      }
      s = s.trim();
      if (s.startsWith("#")) {
         s = s.substring(1);
      } else if (s.startsWith("0x") || s.startsWith("0X")) {
         s = s.substring(2);
      }
      if (s.length() != 6) {
         return null;
      }
      try {
         return Integer.parseInt(s, 16);
      } catch (NumberFormatException e) {
         return null;
      }
   }

   // ---------------------------------------------------------------- item checks

   static boolean dyeable(ItemStack s) {
      return s.is(ItemTags.CAULDRON_CAN_REMOVE_DYE);
   }

   static boolean trimmable(ItemStack s) {
      return s.is(ItemTags.TRIMMABLE_ARMOR);
   }

   /** A SkyBlock item ID (head texture from the item table) or a raw base64 texture. Null if neither. */
   static String headTexture(String input) {
      String in = input.trim();
      if (in.isEmpty()) {
         return null;
      }
      String fromId = PackDisabler.headTexture(in.toUpperCase());
      if (fromId != null) {
         return fromId;
      }
      if (in.length() > 40 && in.matches("[A-Za-z0-9+/=]+")) {
         return in;
      }
      return null;
   }

   // ---------------------------------------------------------------- trims

   static List<String> trimMaterials() {
      return registryIds(true);
   }

   static List<String> trimPatterns() {
      return registryIds(false);
   }

   private static List<String> registryIds(boolean materials) {
      List<String> out = new ArrayList<>();
      Minecraft mc = Minecraft.getInstance();
      if (mc.level == null) {
         return out;
      }
      try {
         if (materials) {
            mc.level.registryAccess().lookupOrThrow(Registries.TRIM_MATERIAL).listElements().forEach(r -> out.add(r.key().identifier().toString()));
         } else {
            mc.level.registryAccess().lookupOrThrow(Registries.TRIM_PATTERN).listElements().forEach(r -> out.add(r.key().identifier().toString()));
         }
      } catch (Throwable ignored) {
      }
      out.sort(null);
      return out;
   }

   private static ArmorTrim trim(CustomItemsConfig.Trim t) {
      if (t == null || t.material == null || t.pattern == null) {
         return null;
      }
      String key = t.key();
      Optional<ArmorTrim> cached = TRIM_CACHE.get(key);
      if (cached != null) {
         return cached.orElse(null);
      }
      ArmorTrim made = null;
      Minecraft mc = Minecraft.getInstance();
      if (mc.level != null) {
         try {
            Identifier mId = Identifier.tryParse(t.material);
            Identifier pId = Identifier.tryParse(t.pattern);
            Holder<TrimMaterial> m = mc.level.registryAccess().lookupOrThrow(Registries.TRIM_MATERIAL).listElements()
               .filter(r -> r.key().identifier().equals(mId)).findFirst().orElse(null);
            Holder<TrimPattern> p = mc.level.registryAccess().lookupOrThrow(Registries.TRIM_PATTERN).listElements()
               .filter(r -> r.key().identifier().equals(pId)).findFirst().orElse(null);
            if (m != null && p != null) {
               made = new ArmorTrim(m, p);
            }
         } catch (Throwable ignored) {
         }
      }
      TRIM_CACHE.put(key, Optional.ofNullable(made));
      return made;
   }

   // ---------------------------------------------------------------- hooks (called from mixins)

   /** Custom name (tooltip and held-item popup), or null if this item has none. */
   public static Component customName(ItemStack stack) {
      if (!active || !c().names || stack == null || stack.isEmpty()) {
         return null;
      }
      String uuid = ItemData.uuid(stack);
      if (uuid.isEmpty()) {
         return null;
      }
      CustomItemsConfig cfg = c();
      String raw = cfg.customNames.get(uuid);
      Integer color = cfg.nameColors.get(uuid);
      Integer gradient = cfg.nameGradients.get(uuid);
      boolean bold = Boolean.TRUE.equals(cfg.nameBold.get(uuid));
      if (raw == null) {
         if (color == null && gradient == null && !bold) {
            return null;
         }
         // Only recolouring: keep the real name's text.
         raw = stack.getHoverName().getString();
      }
      String key = raw + "\u0000" + color + "\u0000" + gradient + "\u0000" + bold;
      String text = raw;
      return NAME_CACHE.computeIfAbsent(key, k -> parseName(text, color, gradient, bold));
   }

   /** Dye colour override (DyedItemColor.getOrDefault). */
   public static int dye(ItemStack stack, int original) {
      if (!active || !c().dyes || stack == null || stack.isEmpty()) {
         return original;
      }
      String uuid = ItemData.uuid(stack);
      if (uuid.isEmpty()) {
         return original;
      }
      CustomItemsConfig.AnimatedDye anim = c().animatedDyes.get(uuid);
      if (anim != null) {
         return 0xFF000000 | animate(anim);
      }
      Integer col = c().dyeColors.get(uuid);
      return col != null ? 0xFF000000 | col : original;
   }

   /** Trim, head texture and glint overrides (DataComponentHolder.get). */
   public static Object component(ItemStack stack, DataComponentType<?> type, Object original) {
      if (!active) {
         return original;
      }
      if (type == DataComponents.TRIM) {
         if (!c().trims) return original;
         String uuid = ItemData.uuid(stack);
         if (uuid.isEmpty()) return original;
         ArmorTrim t = trim(c().armorTrims.get(uuid));
         return t != null ? t : original;
      }
      if (type == DataComponents.PROFILE) {
         if (!c().heads) return original;
         String uuid = ItemData.uuid(stack);
         if (uuid.isEmpty()) return original;
         String tex = c().helmetTextures.get(uuid);
         return tex != null ? profile(tex) : original;
      }
      if (type == DataComponents.ENCHANTMENT_GLINT_OVERRIDE) {
         if (!c().glint) return original;
         String uuid = ItemData.uuid(stack);
         if (uuid.isEmpty()) return original;
         Boolean g = c().glints.get(uuid);
         return g != null ? g : original;
      }
      return original;
   }

   /** Item model override (ItemModelResolver). */
   public static Object itemModel(ItemStack stack, Object original) {
      if (!active || !c().models || !(original instanceof Identifier)) {
         return original;
      }
      String uuid = ItemData.uuid(stack);
      if (uuid.isEmpty()) {
         return original;
      }
      Identifier id = cachedId(c().itemModels.get(uuid));
      return id != null ? id : original;
   }

   /** Armor model override (EquipmentLayerRenderer). */
   public static ResourceKey<EquipmentAsset> armorModel(ItemStack stack, ResourceKey<EquipmentAsset> original) {
      if (!active || !c().models || stack == null) {
         return original;
      }
      String uuid = ItemData.uuid(stack);
      if (uuid.isEmpty()) {
         return original;
      }
      Identifier id = cachedId(c().armorModels.get(uuid));
      return id != null ? ResourceKey.create(EquipmentAssets.ROOT_ID, id) : original;
   }

   private static Identifier cachedId(String s) {
      if (s == null) {
         return null;
      }
      return ID_CACHE.computeIfAbsent(s, k -> Optional.ofNullable(Identifier.tryParse(k))).orElse(null);
   }

   static ResolvableProfile profile(String texture) {
      return PROFILE_CACHE.computeIfAbsent(texture, t -> ResolvableProfile.createResolved(new GameProfile(
         UUID.nameUUIDFromBytes(("vibeaddons:custom:" + t).getBytes(StandardCharsets.UTF_8)), "custom",
         new PropertyMap(ImmutableMultimap.of("textures", new Property("textures", t))))));
   }

   // ---------------------------------------------------------------- animated dyes

   /** Current RGB of an animated dye. Stateless: worked out from the time since you joined the world. */
   static int animate(CustomItemsConfig.AnimatedDye d) {
      List<CustomItemsConfig.Keyframe> k = d.keyframes;
      float seconds = (System.nanoTime() - animStart) / 1.0E9F;
      float phase = (seconds + d.delay) / Math.max(0.05F, d.duration);
      float progress;
      if (d.cycleBack) {
         float p = phase % 2.0F;
         progress = p <= 1.0F ? p : 2.0F - p;
      } else {
         progress = phase % 1.0F;
      }
      int i = 0;
      while (i < k.size() - 2 && k.get(i + 1).time < progress) {
         i++;
      }
      CustomItemsConfig.Keyframe a = k.get(i);
      CustomItemsConfig.Keyframe b = k.get(i + 1);
      float span = b.time - a.time;
      float t = span <= 0.0F ? 1.0F : Math.clamp((progress - a.time) / span, 0.0F, 1.0F);
      return OkLabColor.interpolate(a.color, b.color, t);
   }

   // ---------------------------------------------------------------- names

   static Component parseName(String raw) {
      return parseName(raw, null, null, false);
   }

   /**
    * Parses a name with &amp; codes (&amp;a, &amp;l, ...) and &amp;#RRGGBB hex colours. Text without its own colour code
    * gets {@code color}, or a gradient from it (white if none) to {@code gradient}. Never italic unless asked.
    */
   static Component parseName(String raw, Integer color, Integer gradient, boolean bold) {
      record Run(String text, Style style, boolean colored) {}
      List<Run> runs = new ArrayList<>();
      Style base = Style.EMPTY.withItalic(false).withBold(bold ? Boolean.TRUE : null);
      Style style = base;
      boolean colored = false;
      StringBuilder run = new StringBuilder();
      int i = 0;
      while (i < raw.length()) {
         char ch = raw.charAt(i);
         if ((ch == '&' || ch == '\u00a7') && i + 1 < raw.length()) {
            char code = Character.toLowerCase(raw.charAt(i + 1));
            if (code == '#' && i + 8 <= raw.length()) {
               Integer col = hex(raw.substring(i + 2, i + 8));
               if (col != null) {
                  if (!run.isEmpty()) { runs.add(new Run(run.toString(), style, colored)); run.setLength(0); }
                  style = base.withColor(TextColor.fromRgb(col));
                  colored = true;
                  i += 8;
                  continue;
               }
            }
            ChatFormatting f = ChatFormatting.getByCode(code);
            if (f != null) {
               if (!run.isEmpty()) { runs.add(new Run(run.toString(), style, colored)); run.setLength(0); }
               if (f == ChatFormatting.RESET) {
                  style = base;
                  colored = false;
               } else if (TextColor.fromLegacyFormat(f) != null) {
                  style = base.withColor(f);
                  colored = true;
               } else {
                  style = style.applyFormat(f);
               }
               i += 2;
               continue;
            }
         }
         run.append(ch);
         i++;
      }
      if (!run.isEmpty()) {
         runs.add(new Run(run.toString(), style, colored));
      }
      int plainLen = 0;
      for (Run r : runs) {
         if (!r.colored()) plainLen += r.text().codePointCount(0, r.text().length());
      }
      MutableComponent out = Component.empty().withStyle(s -> s.withItalic(false));
      int from = color != null ? color : 0xFFFFFF;
      int done = 0;
      for (Run r : runs) {
         if (r.colored() || (color == null && gradient == null)) {
            out.append(Component.literal(r.text()).setStyle(r.style()));
         } else if (gradient == null) {
            out.append(Component.literal(r.text()).setStyle(r.style().withColor(TextColor.fromRgb(color))));
         } else {
            int[] cps = r.text().codePoints().toArray();
            for (int cp : cps) {
               float t = plainLen <= 1 ? 0.0F : (float)done / (plainLen - 1);
               int col = OkLabColor.interpolate(from, gradient, t);
               out.append(Component.literal(new String(Character.toChars(cp))).setStyle(r.style().withColor(TextColor.fromRgb(col))));
               done++;
            }
         }
      }
      return out;
   }

}
