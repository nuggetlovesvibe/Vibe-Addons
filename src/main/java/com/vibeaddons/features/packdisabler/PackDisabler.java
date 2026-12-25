package com.vibeaddons.features.packdisabler;

import com.google.common.collect.ImmutableMultimap;
import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import com.google.gson.JsonParser;
import com.mojang.authlib.GameProfile;
import com.mojang.authlib.properties.Property;
import com.mojang.authlib.properties.PropertyMap;
import com.vibeaddons.core.Category;
import com.vibeaddons.core.Feature;
import com.vibeaddons.core.FeatureConfig;
import com.vibeaddons.core.JsonConfig;
import com.vibeaddons.core.ui.VibeScreen;
import com.vibeaddons.core.util.Chat;
import com.vibeaddons.core.util.ItemData;
import java.io.InputStream;
import java.net.URI;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.StandardCopyOption;
import java.security.MessageDigest;
import java.time.Duration;
import java.util.ArrayList;
import java.util.HexFormat;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.UUID;
import java.util.concurrent.ConcurrentHashMap;
import java.util.function.Consumer;
import java.util.stream.Stream;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.core.component.DataComponents;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.network.Connection;
import net.minecraft.network.chat.Component;
import net.minecraft.network.protocol.common.ClientboundResourcePackPushPacket;
import net.minecraft.network.protocol.common.ServerboundResourcePackPacket;
import net.minecraft.resources.Identifier;
import net.minecraft.server.packs.FilePackResources;
import net.minecraft.server.packs.PackLocationInfo;
import net.minecraft.server.packs.PackSelectionConfig;
import net.minecraft.server.packs.PackType;
import net.minecraft.server.packs.repository.Pack;
import net.minecraft.server.packs.repository.PackSource;
import net.minecraft.server.packs.repository.RepositorySource;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.item.component.ResolvableProfile;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

/**
 * Pack Disabler: answers Hypixel SkyBlock's forced resource pack with "loaded" without applying it, so loading is faster
 * and your own packs stay in charge. Items keep their classic look: their SkyBlock models are pointed back at the
 * vanilla item (or textured head) they used to be. The SkyBlock pack itself is still mounted quietly at the very
 * bottom so nothing shows as a missing texture. Port of PackDisabler by Noamm9 (https://github.com/Noamm9/PackDisabler,
 * CC0); the item table is its skyblock-items.json (from the NotEnoughUpdates repo), downloaded at runtime.
 */
public final class PackDisabler extends Feature {
   public static final PackDisabler INSTANCE = new PackDisabler();
   public static final String PACK_ID = "vibeaddons_hypixel_skyblock";
   private static final Logger LOG = LoggerFactory.getLogger("vibeaddons");
   private static final String ITEMS_URL = "https://raw.githubusercontent.com/Noamm9/PackDisabler/master/src/main/resources/skyblock-items.json";
   private static final long MAX_PACK = 512L * 1024 * 1024;
   private static final long MAX_ITEMS = 32L * 1024 * 1024;
   private static final HttpClient HTTP = com.vibeaddons.core.util.Http.CLIENT;

   private static final Map<String, Identifier> MODELS = new ConcurrentHashMap<>();
   private static final Map<String, String> TEXTURES = new ConcurrentHashMap<>();
   private static final Map<String, ResolvableProfile> PROFILES = new ConcurrentHashMap<>();
   /** Head textures from the item repo, for heads newer than the item table (a new helmet skin, say). */
   private static volatile Map<String, String> newHeads = Map.of();
   private static volatile boolean itemsLoading;
   /** The pack zip handed to the game on the last resource reload (null: none). */
   private static volatile Path served;
   private static volatile boolean downloading;

   private PackDisabler() {
      super("packdisabler", "Pack Disabler", "Skips Hypixel's SkyBlock resource pack and keeps the classic item look", Category.MISC, false);
   }

   @Override
   public String icon() {
      return "⛔";
   }

   @Override
   public int iconColor() {
      return 0xFFE43A96;
   }

   @Override
   public Screen createSettingsScreen(Screen parent) {
      return new SettingsScreen(parent);
   }

   public static Config c() {
      return Config.get();
   }

   @Override
   public void init() {
      Config.get();
      if (this.isEnabled()) {
         loadItems();
      }
   }

   @Override
   protected void onToggle(boolean enabled) {
      if (enabled) {
         loadItems();
      }
      Chat.mod(enabled ? "§aPack Disabler on: rejoin SkyBlock to skip the pack." : "§ePack Disabler off: rejoin to get Hypixel's pack.");
   }

   public static boolean active() {
      try {
         return INSTANCE.isEnabled();
      } catch (Throwable t) {
         return false;
      }
   }

   // ---------------------------------------------------------------- the pack push

   /** Called from the packet listener: true when the push was handled (and must not load). */
   public static boolean onPush(ClientboundResourcePackPushPacket packet, Connection connection) {
      if (!active() || !hypixelSkyblock(packet.url())) {
         return false;
      }
      LOG.info("Pack Disabler: skipping the SkyBlock pack {}", packet.hash());
      connection.send(new ServerboundResourcePackPacket(packet.id(), ServerboundResourcePackPacket.Action.ACCEPTED));
      connection.send(new ServerboundResourcePackPacket(packet.id(), ServerboundResourcePackPacket.Action.SUCCESSFULLY_LOADED));
      String hash = packet.hash() == null ? "" : packet.hash().toLowerCase(java.util.Locale.ROOT);
      if (hash.matches("[0-9a-f]{40}")) {
         Path want = packDir().resolve(hash + ".zip");
         if (Files.exists(want)) {
            if (!want.equals(served)) {
               Minecraft.getInstance().reloadResourcePacks();
            }
         } else {
            download(packet.url(), hash, want);
         }
      }
      loadItems();
      return true;
   }

   private static boolean hypixelSkyblock(String url) {
      try {
         String host = URI.create(url).getHost();
         return host != null && (host.equals("hypixel.net") || host.endsWith(".hypixel.net")) && url.contains("SkyBlock");
      } catch (Exception e) {
         return false;
      }
   }

   private static Path packDir() {
      Path d = FeatureConfig.dir().resolve("hypixel-pack");
      try {
         Files.createDirectories(d);
      } catch (Exception ignored) {
      }
      return d;
   }

   private static void download(String url, String hash, Path target) {
      if (downloading) {
         return;
      }
      downloading = true;
      Thread t = new Thread(() -> {
         try {
            HttpRequest req = HttpRequest.newBuilder(URI.create(url)).header("User-Agent", "Minecraft Java").timeout(Duration.ofMinutes(3)).GET().build();
            HttpResponse<InputStream> res = HTTP.send(req, HttpResponse.BodyHandlers.ofInputStream());
            if (res.statusCode() / 100 != 2) {
               throw new IllegalStateException("HTTP " + res.statusCode());
            }
            Path tmp = target.resolveSibling(target.getFileName() + ".tmp");
            MessageDigest sha = MessageDigest.getInstance("SHA-1");
            long total = 0;
            try (InputStream in = res.body(); var out = Files.newOutputStream(tmp)) {
               byte[] buf = new byte[65536];
               int n;
               while ((n = in.read(buf)) > 0) {
                  total += n;
                  if (total > MAX_PACK) {
                     throw new IllegalStateException("pack too large");
                  }
                  sha.update(buf, 0, n);
                  out.write(buf, 0, n);
               }
            }
            if (!HexFormat.of().formatHex(sha.digest()).equals(hash)) {
               Files.deleteIfExists(tmp);
               throw new IllegalStateException("hash mismatch");
            }
            Files.move(tmp, target, StandardCopyOption.REPLACE_EXISTING);
            try (Stream<Path> old = Files.list(packDir())) {
               old.filter(p -> !p.equals(target)).forEach(p -> {
                  try {
                     Files.deleteIfExists(p);
                  } catch (Exception ignored) {
                  }
               });
            }
            LOG.info("Pack Disabler: saved SkyBlock pack {} ({} MB)", hash, total / 1024 / 1024);
            Minecraft.getInstance().execute(() -> Minecraft.getInstance().reloadResourcePacks());
         } catch (Exception e) {
            LOG.warn("Pack Disabler: couldn't download the SkyBlock pack", e);
         } finally {
            downloading = false;
         }
      }, "VibeAddons-PackDisabler");
      t.setDaemon(true);
      t.start();
   }

   /** The newest saved SkyBlock pack, if any. */
   private static Path latestPack() {
      try (Stream<Path> s = Files.list(packDir())) {
         return s.filter(p -> p.getFileName().toString().endsWith(".zip")).max((a, b) -> {
            try {
               return Files.getLastModifiedTime(a).compareTo(Files.getLastModifiedTime(b));
            } catch (Exception e) {
               return 0;
            }
         }).orElse(null);
      } catch (Exception e) {
         return null;
      }
   }

   /** Mounts the saved SkyBlock pack at the very bottom, under every pack you pick. */
   public static final RepositorySource SOURCE = new RepositorySource() {
      @Override
      public void loadPacks(Consumer<Pack> onLoad) {
         served = null;
         if (!active()) {
            return;
         }
         Path zip = latestPack();
         if (zip == null) {
            return;
         }
         try {
            Pack pack = Pack.readMetaAndCreate(new PackLocationInfo(PACK_ID, Component.literal("SkyBlock pack (Vibe Addons Pack Disabler)"), PackSource.BUILT_IN,
               Optional.empty()), new FilePackResources.FileResourcesSupplier(zip), PackType.CLIENT_RESOURCES, new PackSelectionConfig(true, Pack.Position.BOTTOM, true));
            if (pack != null) {
               served = zip;
               onLoad.accept(pack);
            }
         } catch (Exception e) {
            LOG.warn("Pack Disabler: couldn't mount {}", zip, e);
         }
      }
   };

   // ---------------------------------------------------------------- item models

   private static void loadItems() {
      if (!MODELS.isEmpty() || itemsLoading) {
         return;
      }
      itemsLoading = true;
      Thread t = new Thread(() -> {
         try {
            Path file = FeatureConfig.dir().resolve("skyblock-items.json");
            boolean fresh = Files.exists(file) && System.currentTimeMillis() - Files.getLastModifiedTime(file).toMillis() < 3L * 24 * 3600 * 1000;
            if (!fresh) {
               try {
                  HttpRequest req = HttpRequest.newBuilder(URI.create(ITEMS_URL)).header("User-Agent", "VibeAddons").timeout(Duration.ofSeconds(30)).GET().build();
                  HttpResponse<byte[]> res = HTTP.send(req, HttpResponse.BodyHandlers.ofByteArray());
                  if (res.statusCode() / 100 == 2 && res.body().length < MAX_ITEMS) {
                     JsonParser.parseString(new String(res.body(), StandardCharsets.UTF_8)); // valid JSON only
                     Files.write(file, res.body());
                  }
               } catch (Exception e) {
                  LOG.warn("Pack Disabler: couldn't refresh the item table", e);
               }
            }
            if (!Files.exists(file)) {
               return;
            }
            JsonObject root = JsonParser.parseString(Files.readString(file, StandardCharsets.UTF_8)).getAsJsonObject();
            for (Map.Entry<String, JsonElement> e : root.entrySet()) {
               JsonObject o = e.getValue().getAsJsonObject();
               if (o.has("model")) {
                  Identifier id = Identifier.tryParse(o.get("model").getAsString());
                  if (id != null) {
                     MODELS.put(e.getKey(), id);
                  }
               }
               if (o.has("texture") && !o.get("texture").getAsString().isEmpty()) {
                  TEXTURES.put(e.getKey(), o.get("texture").getAsString());
               }
            }
            LOG.info("Pack Disabler: {} item models", MODELS.size());
         } catch (Exception e) {
            LOG.warn("Pack Disabler: couldn't read the item table", e);
         } finally {
            itemsLoading = false;
         }
      }, "VibeAddons-PackDisablerItems");
      t.setDaemon(true);
      t.start();
   }

   private static String sbId(CompoundTag tag) {
      String id = tag.getStringOr("id", "");
      return id.isEmpty() ? null : id.replace(':', '-');
   }

   private static Identifier vanilla(net.minecraft.world.item.Item item) {
      return item.components().get(DataComponents.ITEM_MODEL);
   }

   /** The model to draw instead of a SkyBlock pack model (or the given one). */
   public static Identifier model(ItemStack stack, Identifier current) {
      if (current == null || "minecraft".equals(current.getNamespace()) || !active() || stack.isEmpty()) {
         return current;
      }
      CompoundTag tag = ItemData.tag(stack);
      String id = sbId(tag);
      if (id != null && c().keepLook.contains(id)) {
         return current;
      }
      Identifier old = null;
      if (id != null) {
         old = MODELS.get(id);
      } else if (tag.contains("quiver_arrow")) {
         old = vanilla(Items.ARROW);
      }
      if (old == null) {
         return current;
      }
      return id == null ? old : dynamic(id, stack, tag, current, old);
   }

   private static Identifier dynamic(String id, ItemStack stack, CompoundTag tag, Identifier current, Identifier fallback) {
      switch (id) {
         case "CARNIVAL_SHOVEL" -> {
            String p = current.getPath().substring(current.getPath().lastIndexOf('/') + 1);
            return switch (p) {
               case "carnival_shovel_iron" -> vanilla(Items.IRON_SHOVEL);
               case "carnival_shovel_gold" -> vanilla(Items.GOLDEN_SHOVEL);
               case "carnival_shovel_diamond" -> vanilla(Items.DIAMOND_SHOVEL);
               default -> fallback;
            };
         }
         case "FIREDUST_DAGGER", "BURSTFIRE_DAGGER", "HEARTFIRE_DAGGER" -> {
            return tag.getIntOr("td_attune_mode", -1) == 1 ? vanilla(Items.GOLDEN_SWORD) : fallback;
         }
         case "MAWDUST_DAGGER", "BURSTMAW_DAGGER", "HEARTMAW_DAGGER" -> {
            return tag.getIntOr("td_attune_mode", -1) == 3 ? vanilla(Items.DIAMOND_SWORD) : fallback;
         }
         case "VOIDEDGE_KATANA", "VORPAL_KATANA", "ATOMSPLIT_KATANA" -> {
            var p = Minecraft.getInstance().player;
            return p != null && p.getCooldowns().isOnCooldown(stack) ? vanilla(Items.GOLDEN_SWORD) : fallback;
         }
         case "FUNGI_CUTTER", "FUNGI_CUTTER_2", "FUNGI_CUTTER_3" -> {
            return switch (tag.getStringOr("fungi_cutter_mode", "")) {
               case "RED" -> vanilla(Items.RED_MUSHROOM);
               case "BROWN" -> vanilla(Items.BROWN_MUSHROOM);
               default -> fallback;
            };
         }
         default -> {
            return fallback;
         }
      }
   }

   /** SkyBlock item ID to its classic vanilla model, from the item table. Starts loading the table if needed. */
   public static Map<String, Identifier> skyblockModels() {
      loadItems();
      Map<String, Identifier> all = new java.util.HashMap<>();
      Identifier head = vanilla(Items.PLAYER_HEAD);
      newHeads.keySet().forEach(id -> all.put(id, head));
      all.putAll(MODELS);
      return all;
   }

   /** The classic model of one item, or null. Starts loading the table if needed. */
   public static Identifier skyblockModel(String skyblockId) {
      loadItems();
      Identifier m = MODELS.get(skyblockId);
      return m != null ? m : newHeads.containsKey(skyblockId) ? vanilla(Items.PLAYER_HEAD) : null;
   }

   /** Called by the item repo when it has (re)loaded: every head it knows, by SkyBlock id. */
   public static void newHeads(Map<String, String> heads) {
      newHeads = Map.copyOf(heads);
   }

   private static String texture(String id) {
      String t = TEXTURES.get(id);
      // An item the table does list without a head isn't one: only fill in what it has never heard of.
      return t != null || MODELS.containsKey(id) ? t : newHeads.get(id);
   }

   /** How many classic models are loaded, without starting a load. */
   public static int loadedModels() {
      return MODELS.size();
   }

   /** Base64 head texture of a SkyBlock item ID from the item table, or null. Starts loading the table if needed. */
   public static String headTexture(String skyblockId) {
      loadItems();
      return texture(skyblockId);
   }

   /** The head texture for an item that used to be a skull (or the given profile). */
   public static ResolvableProfile profile(ItemStack stack, ResolvableProfile current) {
      if (!active() || stack.isEmpty() || stack.is(Items.PLAYER_HEAD)) {
         return current;
      }
      CompoundTag tag = ItemData.tag(stack);
      String id = sbId(tag);
      if (id == null || c().keepLook.contains(id)) {
         return current;
      }
      String skin = tag.getStringOr("skin", "").replace(':', '-');
      boolean knownSkin = !skin.isEmpty() && texture(skin) != null;
      if (!skin.isEmpty() && !knownSkin && current != null) {
         return current; // a skin too new for both lists: the server's own look beats the unskinned helmet
      }
      String key = knownSkin ? skin : id;
      String tex = texture(key);
      if (tex == null) {
         return current;
      }
      return PROFILES.computeIfAbsent(key, k -> ResolvableProfile.createResolved(new GameProfile(UUID.nameUUIDFromBytes(("vibeaddons:" + k).getBytes(StandardCharsets.UTF_8)),
         "VibeAddons", new PropertyMap(ImmutableMultimap.of("textures", new Property("textures", tex))))));
   }

   /** Drops SkyBlock tooltip frames so tooltips look vanilla. */
   public static Identifier tooltipStyle(Identifier style) {
      return style != null && active() && !"minecraft".equals(style.getNamespace()) ? null : style;
   }

   public static boolean isTextShader(Identifier id) {
      if (!"minecraft".equals(id.getNamespace())) {
         return false;
      }
      return switch (id.getPath()) {
         case "shaders/core/text.vsh", "shaders/core/rendertype_text.vsh", "shaders/core/rendertype_text_see_through.vsh",
            "shaders/core/rendertype_text_intensity.vsh", "shaders/core/rendertype_text_intensity_see_through.vsh",
            "shaders/include/modify_vanilla_color.glsl", "shaders/include/color_util.glsl" -> true;
         default -> false;
      };
   }

   // ---------------------------------------------------------------- config

   public static final class Config {
      private static Config instance;
      /** SkyBlock ids that keep the SkyBlock pack look. */
      public List<String> keepLook = new ArrayList<>();
      /** Use the SkyBlock pack's text colour shaders. */
      public boolean newTextColors = false;

      public static Config get() {
         if (instance == null) {
            instance = JsonConfig.load("packdisabler", Config.class, Config::new);
            if (instance.keepLook == null) {
               instance.keepLook = new ArrayList<>();
            }
         }
         return instance;
      }

      public void save() {
         JsonConfig.save("packdisabler", this);
      }
   }

   static final class SettingsScreen extends VibeScreen {
      private String input = "";

      SettingsScreen(Screen parent) {
         super("Pack Disabler", parent);
      }

      @Override
      protected void buildRows() {
         Config c = Config.get();
         this.rows.add(new Toggle("Enabled", INSTANCE::isEnabled, INSTANCE::setEnabled));
         this.rows.add(new Toggle("SkyBlock text colours", () -> c.newTextColors, v -> {
            c.newTextColors = v;
            c.save();
            Minecraft.getInstance().reloadResourcePacks();
         }));
         this.rows.add(new Link("Item table", () -> MODELS.isEmpty() ? (itemsLoading ? "Loading..." : "Not loaded") : MODELS.size() + " items", () -> null));
         this.rows.add(new Link("SkyBlock pack", () -> downloading ? "Downloading..." : served != null ? "Mounted (bottom)" : latestPack() != null ? "Saved" : "Join SkyBlock", () -> null));
         this.rows.add(new Header("Keep the SkyBlock look for"));
         this.rows.add(new Link("Held item", () -> {
            var p = Minecraft.getInstance().player;
            String id = p == null ? null : sbId(ItemData.tag(p.getMainHandItem()));
            return id == null ? "Hold an item" : id;
         }, () -> {
            var p = Minecraft.getInstance().player;
            String id = p == null ? null : sbId(ItemData.tag(p.getMainHandItem()));
            if (id != null && !c.keepLook.contains(id)) {
               c.keepLook.add(id);
               c.save();
               this.rebuild();
            }
            return null;
         }));
         this.rows.add(new TextInput("Item id", "e.g. HYPERION", 64, () -> this.input, v -> this.input = v));
         this.rows.add(new Link("Add it", () -> "", () -> {
            String id = this.input.trim().toUpperCase(java.util.Locale.ROOT);
            if (!id.isEmpty() && !c.keepLook.contains(id)) {
               c.keepLook.add(id);
               c.save();
               this.input = "";
               this.rebuild();
            }
            return null;
         }));
         for (String id : new ArrayList<>(c.keepLook)) {
            this.rows.add(new Link(id, () -> "Remove", () -> {
               c.keepLook.remove(id);
               c.save();
               this.rebuild();
               return null;
            }));
         }
      }

      @Override
      protected void save() {
         Config.get().save();
      }
   }
}
