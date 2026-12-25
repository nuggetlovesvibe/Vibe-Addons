// Detection approach (orb name pattern, flare skull textures, 3 minute flare life) follows SkyHanni
// (https://github.com/hannibal002/SkyHanni); flare textures are read at runtime from SkyHanni-REPO constants/Skulls.json.
package com.vibeaddons.features.deployables;

import com.google.gson.Gson;
import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import com.mojang.authlib.properties.Property;
import com.vibeaddons.VibeAddons;
import com.vibeaddons.core.Category;
import com.vibeaddons.core.Feature;
import com.vibeaddons.core.FeatureConfig;
import com.vibeaddons.core.JsonConfig;
import com.vibeaddons.core.hud.Bubble;
import com.vibeaddons.core.hud.HudEditorScreen;
import com.vibeaddons.core.hud.HudLayout;
import com.vibeaddons.core.hud.HudPos;
import com.vibeaddons.core.hud.HudStyle;
import com.vibeaddons.core.hud.PosElement;
import com.vibeaddons.core.ui.Colors;
import com.vibeaddons.core.ui.Fonts;
import com.vibeaddons.core.ui.VibeScreen;
import com.vibeaddons.core.util.Skyblock;
import java.net.URI;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.time.Duration;
import java.util.ArrayList;
import java.util.Base64;
import java.util.Collection;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Set;
import java.util.concurrent.CompletableFuture;
import java.util.regex.Matcher;
import java.util.regex.Pattern;
import net.fabricmc.fabric.api.client.event.lifecycle.v1.ClientTickEvents;
import net.fabricmc.fabric.api.client.rendering.v1.hud.HudElementRegistry;
import net.fabricmc.fabric.api.client.rendering.v1.hud.VanillaHudElements;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.Font;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.client.resources.sounds.SimpleSoundInstance;
import net.minecraft.core.component.DataComponents;
import net.minecraft.network.chat.Component;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.EquipmentSlot;
import net.minecraft.world.entity.decoration.ArmorStand;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.component.ResolvableProfile;

/**
 * Deployable HUD & Timer: shows how long the power orb / flare / Umberella you're standing in has left, and warns you
 * (title, sound and a fading bubble) when it is about to run out.
 */
public final class DeployableTimer extends Feature {
   public static final DeployableTimer INSTANCE = new DeployableTimer();
   private static final String SKULLS_URL = "https://raw.githubusercontent.com/SkyHanniStudios/SkyHanni-REPO/main/constants/Skulls.json";
   private static final Pattern TEXTURE_HASH = Pattern.compile("texture/([0-9a-fA-F]+)");
   /** hashOf() per skin value: each scan decoded and regex-searched every skull armour stand in range. "" = no hash. Also used by the skull loader thread. */
   private static final Map<String, String> HASHES = new java.util.concurrent.ConcurrentHashMap<>();
   private static final int FLARE_LIFE_SEC = 180;

   /** Known deployables, strongest first. Name-based ones are matched on the armor stand's name, flares by skull. */
   enum Type {
      SOS("SOS Flare", "§5", 40, true, "FLARE_SOS"),
      PLASMAFLUX("Plasmaflux", "§d", 20, false, null),
      OVERFLUX("Overflux", "§5", 18, false, null),
      ALERT("Alert Flare", "§9", 40, true, "FLARE_ALERT"),
      MANA_FLUX("Mana Flux", "§9", 18, false, null),
      WARNING("Warning Flare", "§a", 40, true, "FLARE_WARNING"),
      RADIANT("Radiant", "§a", 18, false, null),
      WILL_O_WISP("Will-o'-wisp", "§6", 30, false, null),
      UMBERELLA("Umberella", "§9", 30, false, null);

      final String label;
      final String color;
      final double range;
      final boolean flare;
      final String skullKey;
      final Pattern pattern;

      Type(String label, String color, double range, boolean flare, String skullKey) {
         this.label = label;
         this.color = color;
         this.range = range;
         this.flare = flare;
         this.skullKey = skullKey;
         // Apostrophes may come as ' or a curly quote; the time may be "95s" or "1m 35s".
         String name = Pattern.quote(label).replace("'", "\\E['’]\\Q");
         this.pattern = flare ? null : Pattern.compile(name + " (?:(\\d+)m ?)?(\\d+)s");
      }
   }

   record Active(Type type, int seconds, int entityId) {
   }

   private static volatile Map<String, Type> flareHashes;
   private static volatile boolean loading;

   private List<Active> active = List.of();
   private final Set<Integer> warned = new HashSet<>();
   private final Bubble warnBubble = new Bubble("✺", () -> c().bubbleStyle, () -> c().bubblePos);

   private DeployableTimer() {
      super("deployables", "Deployable Timer", "HUD with the time left on your power orb / flare / wisp, and a warning before it runs out", Category.COMBAT, false);
   }

   @Override
   public String icon() {
      return "✺";
   }

   @Override
   public int iconColor() {
      return 0xFFFF55FF;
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
      HudPos def = new HudPos();
      def.copy(new Config().pos);
      HudLayout.register(new PosElement("Deployable Timer", () -> c().pos, def, () -> this.size()[0], () -> this.size()[1],
         g -> this.drawHud(g, true), () -> c().save(), () -> this.isEnabled() && c().hud));
      HudPos bdef = new HudPos();
      bdef.copy(new Config().bubblePos);
      this.warnBubble.register("Deployable Warning", "deployable_warning", () -> this.isEnabled() && c().bubble, () -> c().save(),
         "§d§lPlasmaflux", "expires in 20s!", bdef);
      HudElementRegistry.attachElementAfter(VanillaHudElements.OVERLAY_MESSAGE, VibeAddons.id("deployable_timer"), (g, delta) -> {
         Minecraft mc = Minecraft.getInstance();
         if (!this.isEnabled() || mc.player == null || mc.gui.screen() instanceof HudEditorScreen) {
            return;
         }
         Config c = c();
         int w = mc.getWindow().getGuiScaledWidth();
         int h = mc.getWindow().getGuiScaledHeight();
         if (c.hud && !this.active.isEmpty()) {
            g.pose().pushMatrix();
            g.pose().translate(c.pos.x(w), c.pos.y(h));
            g.pose().scale(c.pos.scale, c.pos.scale);
            this.drawHud(g, false);
            g.pose().popMatrix();
         }
      });
      ClientTickEvents.END_CLIENT_TICK.register(mc -> {
         if (!this.isEnabled() || mc.player == null || mc.level == null) {
            this.active = List.of();
            return;
         }
         if (mc.player.tickCount % 5 == 0) {
            this.scan(mc);
         }
      });
   }

   // ---------------------------------------------------------------- detection

   private void scan(Minecraft mc) {
      Map<String, Type> hashes = flareHashes();
      List<Active> found = new ArrayList<>();
      for (Entity e : mc.level.entitiesForRendering()) {
         if (!(e instanceof ArmorStand stand)) {
            continue;
         }
         double dist = stand.distanceTo(mc.player);
         if (dist > 40.0) {
            continue;
         }
         Active a = null;
         if (stand.hasCustomName()) {
            String name = Skyblock.strip(stand.getName().getString());
            for (Type t : Type.values()) {
               if (t.pattern == null) {
                  continue;
               }
               Matcher m = t.pattern.matcher(name);
               if (m.find()) {
                  int secs = Integer.parseInt(m.group(2)) + (m.group(1) == null ? 0 : Integer.parseInt(m.group(1)) * 60);
                  a = new Active(t, secs, stand.getId());
                  break;
               }
            }
         }
         if (a == null && hashes != null) {
            String hash = textureHash(stand.getItemBySlot(EquipmentSlot.HEAD));
            Type t = hash == null ? null : hashes.get(hash);
            if (t != null) {
               int left = FLARE_LIFE_SEC - stand.tickCount / 20;
               if (left > 0) {
                  a = new Active(t, left, stand.getId());
               }
            }
         }
         if (a != null && dist <= a.type.range && c().enabledType(a.type)) {
            found.add(a);
         }
      }
      found.sort((x, y) -> x.type.ordinal() != y.type.ordinal() ? Integer.compare(x.type.ordinal(), y.type.ordinal()) : Integer.compare(y.seconds, x.seconds));
      // One entry per type: the longest-lasting of each.
      List<Active> out = new ArrayList<>();
      Set<Type> seen = new HashSet<>();
      for (Active a : found) {
         if (seen.add(a.type)) {
            out.add(a);
         }
      }
      this.active = out;
      if (!out.isEmpty()) {
         this.checkWarn(out.get(0));
      }
      if (this.warned.size() > 64) {
         this.warned.clear();
      }
   }

   private void checkWarn(Active a) {
      Config c = c();
      if (a.seconds > c.warnSeconds || a.seconds <= 0 || !this.warned.add(a.entityId)) {
         return;
      }
      String name = a.type.color + a.type.label;
      Minecraft mc = Minecraft.getInstance();
      if (c.title) {
         mc.gui.hud.setTimes(0, 40, 10);
         mc.gui.hud.setTitle(Component.literal(name));
         mc.gui.hud.setSubtitle(Component.literal("§fexpires in §c" + a.seconds + "s"));
      }
      if (c.sound) {
         mc.getSoundManager().play(SimpleSoundInstance.forUI(SoundEvents.NOTE_BLOCK_PLING.value(), 1.0F, 0.6F));
      }
      if (c.bubble) {
         this.warnBubble.show(name, "expires in " + a.seconds + "s!");
      }
   }

   private static String textureHash(ItemStack stack) {
      try {
         if (stack.isEmpty()) {
            return null;
         }
         ResolvableProfile profile = stack.get(DataComponents.PROFILE);
         if (profile == null) {
            return null;
         }
         Collection<Property> props = profile.partialProfile().properties().get("textures");
         return props.isEmpty() ? null : hashOf(props.iterator().next().value());
      } catch (Throwable t) {
         return null;
      }
   }

   private static String hashOf(String base64) {
      String hit = HASHES.get(base64);
      if (hit == null) {
         String h = decodeHash(base64);
         hit = h == null ? "" : h;
         if (HASHES.size() > 512) {
            HASHES.clear();
         }
         HASHES.put(base64, hit);
      }
      return hit.isEmpty() ? null : hit;
   }

   private static String decodeHash(String base64) {
      try {
         String json = new String(Base64.getDecoder().decode(base64.trim()), StandardCharsets.UTF_8);
         Matcher m = TEXTURE_HASH.matcher(json);
         return m.find() ? m.group(1).toLowerCase(Locale.ROOT) : null;
      } catch (Exception e) {
         return null;
      }
   }

   private static Map<String, Type> flareHashes() {
      if (flareHashes == null && !loading) {
         loading = true;
         CompletableFuture.runAsync(DeployableTimer::loadSkulls);
      }
      return flareHashes;
   }

   private static Path cache() {
      return FeatureConfig.dir().resolve("skulls_cache.json");
   }

   private static void loadSkulls() {
      String json = null;
      try {
         HttpClient http = com.vibeaddons.core.util.Http.CLIENT;
         HttpResponse<String> r = http.send(HttpRequest.newBuilder(URI.create(SKULLS_URL)).timeout(Duration.ofSeconds(15)).GET().build(),
            HttpResponse.BodyHandlers.ofString());
         if (r.statusCode() == 200) {
            json = r.body();
            Files.createDirectories(FeatureConfig.dir());
            Files.writeString(cache(), json);
         }
      } catch (Exception ignored) {
      }
      try {
         if (json == null && Files.exists(cache())) {
            json = Files.readString(cache());
         }
         if (json == null) {
            loading = false;
            return;
         }
         JsonObject root = new Gson().fromJson(json, JsonObject.class);
         Map<String, Type> out = new HashMap<>();
         for (Type t : Type.values()) {
            JsonElement v = t.skullKey == null ? null : root.get(t.skullKey);
            String hash = v == null ? null : hashOf(v.getAsString());
            if (hash != null) {
               out.put(hash, t);
            }
         }
         flareHashes = out;
      } catch (Exception e) {
         loading = false;
      }
   }

   // ---------------------------------------------------------------- drawing

   private List<String[]> lines(boolean preview) {
      List<Active> list = this.active;
      if (preview && list.isEmpty()) {
         list = List.of(new Active(Type.PLASMAFLUX, 42, -1), new Active(Type.SOS, 131, -2));
      }
      Config c = c();
      List<String[]> out = new ArrayList<>();
      for (Active a : list) {
         out.add(new String[]{a.type.label + ": ", time(a.seconds), a.seconds <= c.warnSeconds ? "1" : "0"});
         if (!c.showAll) {
            break;
         }
      }
      return out;
   }

   private static String time(int s) {
      return s >= 60 ? s / 60 + "m " + s % 60 + "s" : s + "s";
   }

   private int[] size() {
      return size(this.lines(true));
   }

   private static int[] size(List<String[]> ls) {
      Font f = Minecraft.getInstance().font;
      int w = 0;
      for (String[] l : ls) {
         w = Math.max(w, Fonts.width(f, l[0] + l[1]));
      }
      return new int[]{w + HudStyle.padX() * 2, HudStyle.lineBoxH() + (ls.size() - 1) * 10};
   }

   private void drawHud(GuiGraphicsExtractor g, boolean preview) {
      Config c = c();
      Font f = Minecraft.getInstance().font;
      List<String[]> ls = this.lines(preview);
      // Same box either way: the preview size is measured from the preview lines, which ls already is.
      int[] sz = size(ls);
      if (c.background || HudStyle.themed()) {
         HudStyle.box(g, sz[0], sz[1], c.background ? c.opacity : 0, c.outline, c.transparent);
      }
      int y = HudStyle.textY(HudStyle.lineBoxH());
      for (String[] l : ls) {
         int x = HudStyle.padX();
         if (c.showName) {
            text(g, f, l[0], x, y, Colors.argb(c.nameColor), c.textShadow);
            x += Fonts.width(f, l[0]);
         }
         text(g, f, l[1], x, y, Colors.argb(l[2].equals("1") ? c.expiringColor : c.timeColor), c.textShadow);
         y += 10;
      }
   }

   private static void text(GuiGraphicsExtractor g, Font f, String s, int x, int y, int color, boolean shadow) {
      if (HudStyle.themed()) {
         HudStyle.text(g, f, s, x, y, color);
      } else {
         Fonts.text(g, f, s, x, y, color, shadow);
      }
   }

   static void testWarning() {
      INSTANCE.warnBubble.show("§d§lPlasmaflux", "expires in 20s!");
      Config c = c();
      Minecraft mc = Minecraft.getInstance();
      if (c.title) {
         mc.gui.hud.setTimes(0, 40, 10);
         mc.gui.hud.setTitle(Component.literal("§d§lPlasmaflux"));
         mc.gui.hud.setSubtitle(Component.literal("§fexpires in §c20s"));
      }
      if (c.sound) {
         mc.getSoundManager().play(SimpleSoundInstance.forUI(SoundEvents.NOTE_BLOCK_PLING.value(), 1.0F, 0.6F));
      }
   }

   public static final class Config {
      private static Config instance;
      public boolean hud = true;
      public boolean showAll = false;
      public boolean showName = true;
      public boolean orbs = true;
      public boolean flares = true;
      public boolean umberella = true;
      public boolean wisp = true;
      public int warnSeconds = 20;
      public boolean title = true;
      public boolean sound = true;
      public boolean bubble = true;
      public Bubble.Style bubbleStyle = defaultStyle();
      public int nameColor = 6;
      public int timeColor = 15;
      public int expiringColor = 12;
      public boolean background = true;
      public int opacity = 60;
      public boolean outline = true;
      /** No box or outline, just the content. */
      public boolean transparent = false;
      public boolean textShadow = true;
      public HudPos pos = new HudPos(0.02F, 0.35F);
      public HudPos bubblePos = new HudPos(0.42F, 0.28F);

      private static Bubble.Style defaultStyle() {
         Bubble.Style s = new Bubble.Style();
         s.seconds = 4.0F;
         s.subColor = 12;
         return s;
      }

      boolean enabledType(Type t) {
         return t == Type.UMBERELLA ? this.umberella : t == Type.WILL_O_WISP ? this.wisp : t.flare ? this.flares : this.orbs;
      }

      public static Config get() {
         if (instance == null) {
            instance = JsonConfig.load("deployables", Config.class, Config::new);
            if (instance.pos == null) instance.pos = new Config().pos;
            if (instance.bubblePos == null) instance.bubblePos = new Config().bubblePos;
            if (instance.bubbleStyle == null) instance.bubbleStyle = defaultStyle();
         }
         return instance;
      }

      public void save() {
         JsonConfig.save("deployables", this);
      }
   }

   static final class SettingsScreen extends VibeScreen {
      SettingsScreen(Screen parent) {
         super("Deployable Timer", parent);
      }

      @Override
      protected void buildRows() {
         Config c = Config.get();
         this.rows.add(new Toggle("Enabled", INSTANCE::isEnabled, INSTANCE::setEnabled));
         this.rows.add(new Header("Track"));
         this.rows.add(new Toggle("Power orbs", () -> c.orbs, v -> c.orbs = v));
         this.rows.add(new Toggle("Flares", () -> c.flares, v -> c.flares = v));
         this.rows.add(new Toggle("Umberella", () -> c.umberella, v -> c.umberella = v));
         this.rows.add(new Toggle("Will-o'-wisp", () -> c.wisp, v -> c.wisp = v));
         this.rows.add(new Header("Warning"));
         this.rows.add(new Slider("Warn when left", 5.0, 60.0, 1.0, () -> c.warnSeconds, v -> c.warnSeconds = (int)Math.round(v), v -> Math.round(v) + "s"));
         this.rows.add(new Toggle("Title", () -> c.title, v -> c.title = v));
         this.rows.add(new Toggle("Sound", () -> c.sound, v -> c.sound = v));
         this.rows.add(new Toggle("Bubble notification", () -> c.bubble, v -> c.bubble = v));
         this.rows.add(new Link("Test warning", () -> "Test", () -> {
            DeployableTimer.testWarning();
            return null;
         }));
         Bubble.rows(this, this.rows, c.bubbleStyle);
         this.rows.add(new Header("HUD"));
         this.rows.add(new Toggle("Show timer HUD", () -> c.hud, v -> c.hud = v));
         this.rows.add(new Link("Move / resize", () -> "Edit GUI", () -> new HudEditorScreen(this)));
         this.rows.add(new Toggle("Show every deployable", () -> c.showAll, v -> c.showAll = v));
         this.rows.add(new Toggle("Show name", () -> c.showName, v -> c.showName = v));
         this.rows.add(new ColorPicker("Name colour", () -> c.nameColor, v -> c.nameColor = v));
         this.rows.add(new ColorPicker("Time colour", () -> c.timeColor, v -> c.timeColor = v));
         this.rows.add(new ColorPicker("Expiring colour", () -> c.expiringColor, v -> c.expiringColor = v));
         this.rows.add(new Toggle("Transparent", () -> c.transparent, v -> c.transparent = v));
         this.rows.add(new Toggle("Background", () -> c.background, v -> c.background = v));
         this.rows.add(new Slider("Background opacity", 0.0, 100.0, 5.0, () -> c.opacity, v -> c.opacity = (int)Math.round(v), v -> Math.round(v) + "%"));
         this.rows.add(new Toggle("Outline", () -> c.outline, v -> c.outline = v));
         this.rows.add(new Toggle("Text shadow", () -> c.textShadow, v -> c.textShadow = v));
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
