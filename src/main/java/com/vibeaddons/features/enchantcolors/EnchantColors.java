// Ported from NoammAddons by Noamm9 (https://github.com/Noamm9/NoammAddons), CC0-1.0.
// Enchant data (max/good levels) from the SkyHanni-REPO, downloaded at runtime.
package com.vibeaddons.features.enchantcolors;

import com.google.gson.Gson;
import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import com.vibeaddons.core.Category;
import com.vibeaddons.core.Feature;
import com.vibeaddons.core.FeatureConfig;
import com.vibeaddons.core.JsonConfig;
import com.vibeaddons.core.ui.Colors;
import com.vibeaddons.core.ui.VibeScreen;
import com.vibeaddons.core.util.ItemData;
import com.vibeaddons.core.util.Skyblock;
import java.net.URI;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.nio.file.Files;
import java.nio.file.Path;
import java.time.Duration;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.concurrent.CompletableFuture;
import java.util.regex.Matcher;
import java.util.regex.Pattern;
import net.fabricmc.fabric.api.client.item.v1.ItemTooltipCallback;
import net.minecraft.ChatFormatting;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.network.chat.Component;
import net.minecraft.network.chat.MutableComponent;
import net.minecraft.network.chat.Style;
import net.minecraft.network.chat.TextColor;

/** Enchant Colours: colours enchantments in item lore by level (max, high, normal, low), ultimate enchants in rainbow. */
public final class EnchantColors extends Feature {
   public static final EnchantColors INSTANCE = new EnchantColors();
   private static final String DATA_URL = "https://raw.githubusercontent.com/hannibal002/SkyHanni-REPO/main/constants/Enchants.json";
   private static final Pattern ENCHANT = Pattern.compile("(?<enchant>[A-Za-z][A-Za-z '\\-]+?) (?<level>[IVXLCDM]+|\\d+)(?=,\\s*|\\)|$| [\\d,]+$)");
   private static volatile Map<String, Enchant> enchants;
   /** The same enchants by the lowercase name in the item's data ("ultimate_wise"). */
   private static volatile Map<String, Enchant> byTag = Map.of();
   private static boolean loading;
   private static final Map<Character, Integer> ROMAN = Map.of('I', 1, 'V', 5, 'X', 10, 'L', 50, 'C', 100, 'D', 500, 'M', 1000);
   /**
    * parse() result per lore line (an empty list for "no enchant"). Tooltips are rebuilt every frame while hovered, so
    * the same lines were re-parsed each frame. Cleared when the data or the "levels as numbers" setting changes.
    */
   private static final Map<String, List<Segment>> PARSED = new HashMap<>();
   private static Map<String, Enchant> parsedFor;
   private static boolean parsedNumbers;

   private EnchantColors() {
      super("enchantcolors", "Enchant Colours", "Colours enchantments in item lore by how good the level is", Category.VISUAL, false);
   }

   @Override
   public String icon() {
      return "✪";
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

   private record Enchant(String type, String loreName, int good, int max) {
      boolean ultimate() {
         return this.type.equals("ULTIMATE");
      }
   }

   private record Segment(String text, Enchant enchant, int level, String shownLevel) {
   }

   @Override
   public void init() {
      Config.get();
      ItemTooltipCallback.EVENT.register((stack, context, flag, lines) -> {
         if (!this.isEnabled() || !Skyblock.inSkyblock() || ItemData.id(stack).isEmpty()) {
            return;
         }
         Map<String, Enchant> data = data();
         if (data == null) {
            return;
         }
         for (int i = 1; i < lines.size(); i++) {
            String plain = lines.get(i).getString();
            if (plain.isEmpty() || plain.contains("◆")) {
               continue;
            }
            List<Segment> parsed = parseCached(data, plain);
            if (parsed != null) {
               lines.set(i, build(parsed, i));
            }
         }
      });
   }

   private static Map<String, Enchant> data() {
      if (enchants == null && !loading) {
         loading = true;
         CompletableFuture.runAsync(EnchantColors::load);
      }
      return enchants;
   }

   /** Highest level of every enchant, by the name in the item's data. Empty until the data has loaded. */
   public static Map<String, Integer> maxLevels() {
      data();
      Map<String, Integer> out = new HashMap<>();
      byTag.forEach((k, v) -> out.put(k, v.max));
      return out;
   }

   /** "Giant Killer" for "giant_killer": the name Hypixel shows, else the tag spelled out. */
   public static String displayName(String tag) {
      Enchant e = byTag.get(tag.toLowerCase(Locale.ROOT));
      if (e != null) {
         return e.loreName;
      }
      StringBuilder b = new StringBuilder();
      for (String w : tag.toLowerCase(Locale.ROOT).split("_")) {
         if (!w.isEmpty()) {
            b.append(b.isEmpty() ? "" : " ").append(Character.toUpperCase(w.charAt(0))).append(w.substring(1));
         }
      }
      return b.toString();
   }

   private static Path cache() {
      return FeatureConfig.dir().resolve("enchants_cache.json");
   }

   private static void load() {
      String json = null;
      try {
         HttpClient http = com.vibeaddons.core.util.Http.CLIENT;
         HttpResponse<String> r = http.send(HttpRequest.newBuilder(URI.create(DATA_URL)).timeout(Duration.ofSeconds(15)).GET().build(),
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
            loading = false; // try again later
            return;
         }
         Map<String, Enchant> out = new HashMap<>();
         Map<String, Enchant> tags = new HashMap<>();
         JsonObject root = new Gson().fromJson(json, JsonObject.class);
         for (Map.Entry<String, JsonElement> type : root.entrySet()) {
            for (Map.Entry<String, JsonElement> e : type.getValue().getAsJsonObject().entrySet()) {
               JsonObject o = e.getValue().getAsJsonObject();
               Enchant en = new Enchant(type.getKey(), o.get("loreName").getAsString(), o.get("goodLevel").getAsInt(), o.get("maxLevel").getAsInt());
               out.put(e.getKey().toLowerCase(Locale.ROOT).replace("'", ""), en);
               tags.putIfAbsent(e.getKey().toLowerCase(Locale.ROOT).replace("'", "").replace(' ', '_'), en);
               if (o.has("nbtName")) {
                  tags.put(o.get("nbtName").getAsString().toLowerCase(Locale.ROOT), en);
               }
            }
         }
         byTag = tags;
         enchants = out;
      } catch (Exception e) {
         loading = false;
      }
   }

   private static synchronized List<Segment> parseCached(Map<String, Enchant> data, String plain) {
      boolean numbers = c().numbers;
      if (data != parsedFor || numbers != parsedNumbers || PARSED.size() > 1024) {
         PARSED.clear();
         parsedFor = data;
         parsedNumbers = numbers;
      }
      List<Segment> hit = PARSED.get(plain);
      if (hit == null) {
         List<Segment> parsed = parse(data, plain);
         hit = parsed == null ? List.of() : parsed;
         PARSED.put(plain, hit);
      }
      return hit.isEmpty() ? null : hit;
   }

   private static List<Segment> parse(Map<String, Enchant> data, String plain) {
      Matcher m = ENCHANT.matcher(plain);
      if (!m.find()) {
         return null;
      }
      List<Segment> out = new ArrayList<>();
      boolean found = false;
      int last = 0;
      do {
         if (m.start() > last) {
            out.add(new Segment(plain.substring(last, m.start()), null, 0, ""));
         }
         Enchant e = data.get(m.group("enchant").toLowerCase(Locale.ROOT).replace("'", ""));
         String lv = m.group("level");
         if (e != null) {
            found = true;
            int level = lv.chars().allMatch(Character::isDigit) ? Integer.parseInt(lv) : roman(lv);
            String shown = c().numbers ? String.valueOf(level) : lv;
            out.add(new Segment(e.loreName + " " + shown, e, level, shown));
         } else {
            out.add(new Segment(plain.substring(m.start(), m.end()), null, 0, ""));
         }
         last = m.end();
      } while (m.find());
      if (last < plain.length()) {
         out.add(new Segment(plain.substring(last), null, 0, ""));
      }
      return found ? out : null;
   }

   private static int roman(String s) {
      Map<Character, Integer> v = ROMAN;
      int total = 0;
      for (int i = 0; i < s.length(); i++) {
         int cur = v.getOrDefault(s.charAt(i), 0);
         int nxt = i + 1 < s.length() ? v.getOrDefault(s.charAt(i + 1), 0) : 0;
         total += cur < nxt ? -cur : cur;
      }
      return total;
   }

   private static Component build(List<Segment> segs, int lineIndex) {
      Config c = c();
      Minecraft mc = Minecraft.getInstance();
      MutableComponent line = Component.empty().withStyle(ChatFormatting.GRAY);
      float px = 0;
      for (Segment s : segs) {
         if (s.enchant == null) {
            line.append(Component.literal(s.text));
         } else if (c.rainbowMax && s.level >= s.enchant.max && !s.enchant.ultimate() || c.ultimateRainbow && !c.customUltimate && s.enchant.ultimate()) {
            line.append(rainbow(s.text, c.boldMax || s.enchant.ultimate(), px, lineIndex));
         } else {
            line.append(Component.literal(s.text).withStyle(style(s.enchant, s.level)));
         }
         px += mc.font.width(s.text);
      }
      return line;
   }

   private static Style style(Enchant e, int level) {
      Config c = c();
      if (e.ultimate()) {
         return Style.EMPTY.withColor(TextColor.fromRgb(c.customUltimate ? Colors.argb(c.ultimateColor) & 0xFFFFFF : 0xFF55FF)).withBold(true).withItalic(false);
      }
      int idx = level >= e.max ? c.maxColor : level > e.good ? c.highColor : level == e.good ? c.normalColor : c.badColor;
      return Style.EMPTY.withColor(TextColor.fromRgb(Colors.argb(idx) & 0xFFFFFF)).withBold(c.boldMax && level >= e.max).withItalic(false);
   }

   private static Component rainbow(String text, boolean bold, float startPx, int lineIndex) {
      Config c = c();
      Minecraft mc = Minecraft.getInstance();
      MutableComponent out = Component.empty();
      float px = startPx;
      long now = (long)(System.currentTimeMillis() * c.rainbowSpeed);
      for (int i = 0; i < text.length(); i++) {
         String ch = String.valueOf(text.charAt(i));
         long t = now - (long)(px * 15) - lineIndex * 100L;
         float hue = (float)((t % 4000L + 4000L) % 4000L) / 4000.0F;
         int rgb = java.awt.Color.HSBtoRGB(hue, c.rainbowSaturation, 1.0F) & 0xFFFFFF;
         out.append(Component.literal(ch).withStyle(Style.EMPTY.withColor(TextColor.fromRgb(rgb)).withBold(bold).withItalic(false)));
         px += mc.font.width(ch);
      }
      return out;
   }

   public static final class Config {
      private static Config instance;
      public boolean numbers = false;
      public boolean boldMax = true;
      public boolean rainbowMax = false;
      /** Not called rainbowUltimate: that name was saved as off in 1.34.41 to 1.34.51, when pink was the default. */
      public boolean ultimateRainbow = true;
      /** Wins over the rainbow. With both off, ultimate enchants are Hypixel's pink. */
      public boolean customUltimate = false;
      public int ultimateColor = 13;
      public float rainbowSpeed = 1.0F;
      public float rainbowSaturation = 1.0F;
      public int maxColor = 6;
      public int highColor = 6;
      public int normalColor = 3;
      public int badColor = 7;

      public static Config get() {
         if (instance == null) {
            instance = JsonConfig.load("enchantcolors", Config.class, Config::new);
         }
         return instance;
      }

      public void save() {
         JsonConfig.save("enchantcolors", this);
      }
   }

   static final class SettingsScreen extends VibeScreen {
      SettingsScreen(Screen parent) {
         super("Enchant Colours", parent);
      }

      @Override
      protected void buildRows() {
         Config c = Config.get();
         this.rows.add(new Toggle("Enabled", INSTANCE::isEnabled, INSTANCE::setEnabled));
         this.rows.add(new Toggle("Levels as numbers", () -> c.numbers, v -> c.numbers = v));
         this.rows.add(new Toggle("Bold max level", () -> c.boldMax, v -> c.boldMax = v));
         this.rows.add(new Toggle("Rainbow max level", () -> c.rainbowMax, v -> c.rainbowMax = v));
         this.rows.add(new Toggle("Rainbow ultimate enchants", () -> c.ultimateRainbow, v -> c.ultimateRainbow = v));
         this.rows.add(new Slider("Rainbow speed", 0.1, 3.0, 0.1, () -> c.rainbowSpeed, v -> c.rainbowSpeed = (float)v, v -> String.format("%.1fx", v)));
         this.rows.add(new Slider("Rainbow saturation", 0.0, 1.0, 0.05, () -> c.rainbowSaturation, v -> c.rainbowSaturation = (float)v, v -> Math.round(v * 100) + "%"));
         this.rows.add(new Header("Colours"));
         this.rows.add(new ColorPicker("Max level", () -> c.maxColor, v -> c.maxColor = v));
         this.rows.add(new ColorPicker("Above good level", () -> c.highColor, v -> c.highColor = v));
         this.rows.add(new ColorPicker("Good level", () -> c.normalColor, v -> c.normalColor = v));
         this.rows.add(new ColorPicker("Below good level", () -> c.badColor, v -> c.badColor = v));
         this.rows.add(new Toggle("Custom ultimate colour", () -> c.customUltimate, v -> c.customUltimate = v));
         this.rows.add(new ColorPicker("Ultimate enchants", () -> c.ultimateColor, v -> c.ultimateColor = v));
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
