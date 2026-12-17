package com.vibeaddons.features.customnames;

import com.vibeaddons.core.JsonConfig;
import com.vibeaddons.core.ui.Palette;
import com.google.gson.Gson;
import com.google.gson.JsonObject;
import java.lang.reflect.Field;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/**
 * Your own custom name and prefix (shared with everyone through the Vibe server) plus how others' are shown.
 * Name, prefix, name key and sync state are kept per Minecraft account; the fields hold the account you're on.
 */
public final class CustomNamesConfig {
   private static CustomNamesConfig instance;
   private static final Gson GSON = new Gson();
   /** Fields that belong to one account. Everything else (the display settings) is shared by all accounts. */
   private static final List<String> OWN = List.of("name", "nameColor", "nameGradient", "nameColor2", "nameBold", "nameItalic", "nameUnderline",
      "nameStrike", "nameObfuscated", "rank", "rankBrackets", "rankColor", "rankGradient", "rankColor2", "rankBold", "rankItalic", "rankUnderline",
      "nameKey", "synced", "seen");
   /** A name or prefix the settings above can show: one colour or a gradient, then styles, then plain text. */
   private static final Pattern SIMPLE = Pattern.compile("&(#[0-9A-Fa-f]{6}|\\[(#[0-9A-Fa-f]{6}):(#[0-9A-Fa-f]{6})\\])((?:&[lonmk])*)([^&]*)");

   // ---- your name ("" keeps your Minecraft name) ----
   public String name = "";
   public int nameColor = Palette.custom(0xFF77E9);
   public boolean nameGradient = false;
   public int nameColor2 = Palette.custom(0xA78BFA);
   public boolean nameBold = false;
   public boolean nameItalic = false;
   public boolean nameUnderline = false;
   public boolean nameStrike = false;
   public boolean nameObfuscated = false;

   // ---- your prefix, shown where your Hypixel rank would be ("" keeps your rank) ----
   public String rank = "";
   public boolean rankBrackets = true;
   public int rankColor = Palette.custom(0xFF77E9);
   public boolean rankGradient = false;
   public int rankColor2 = Palette.custom(0xA78BFA);
   public boolean rankBold = true;
   public boolean rankItalic = false;
   public boolean rankUnderline = false;

   /** Name key from the Vibe Discord (only needed while the server asks for name keys). */
   public String nameKey = "";
   /** What was last accepted by the server ("uuid|name|rank"), so it isn't sent again on every start. */
   public String synced = "";
   /** The name and prefix the server last listed for this account ("name|rank"), to notice changes made on the website. */
   public String seen = "";

   // ---- display ----
   public boolean showNames = true;
   public boolean showPrefixes = true;
   /** Also put the prefix in front of players who have no Hypixel rank. */
   public boolean prefixWithoutRank = true;
   public boolean showOwn = true;

   /** Each account's own name, prefix, name key and sync state, by UUID. */
   public Map<String, JsonObject> accounts = new HashMap<>();
   /** The account the per-account fields above belong to ("" until one is seen). */
   public String account = "";

   public static CustomNamesConfig get() {
      if (instance == null) {
         instance = JsonConfig.load("customnames", CustomNamesConfig.class, CustomNamesConfig::new);
      }
      return instance;
   }

   public void save() {
      if (!this.account.isEmpty()) {
         this.accounts.put(this.account, this.own());
      }
      JsonConfig.save("customnames", this);
   }

   /**
    * Makes the per-account fields hold this account's own name, prefix and name key, so swapping accounts never mixes
    * them up or asks for a key again. Settings from before accounts were kept apart stay with the account they were
    * last saved for, else go to the first account seen. Returns true when the account changed.
    */
   public boolean useAccount(String uuid) {
      if (uuid == null || uuid.isEmpty() || uuid.equals(this.account)) {
         return false;
      }
      String from = this.account;
      if (from.isEmpty()) {
         int bar = this.synced.indexOf('|');
         from = bar > 0 ? this.synced.substring(0, bar) : uuid;
      }
      if (!from.equals(uuid)) {
         if (!this.account.isEmpty() || !this.accounts.containsKey(from)) {
            this.accounts.put(from, this.own());
         }
         JsonObject saved = this.accounts.get(uuid);
         this.load(saved != null ? saved : new JsonObject());
      }
      this.account = uuid;
      this.settle();
      this.accounts.put(uuid, this.own());
      return true;
   }

   /** This account's name and prefix as the server should have them: "uuid|name|rank". */
   public String sig() {
      return this.account + "|" + this.nameCodes() + "|" + this.rankCodes();
   }

   /** True when a sync signature holds a name or prefix (so there is something on the server to remove). */
   public static boolean hasDesign(String sig) {
      int bar = sig.indexOf('|');
      return bar >= 0 && sig.length() - bar > 2;
   }

   /** No name and nothing of ours on the server: nothing to send. */
   private void settle() {
      if (this.nameCodes().isEmpty() && this.rankCodes().isEmpty() && !hasDesign(this.synced)) {
         this.synced = this.sig();
      }
   }

   /**
    * Takes the name and prefix the server lists for this account (for example made on the website) into these settings,
    * unless there are changes here that haven't been sent yet. Returns true if anything changed.
    */
   public boolean adopt(String name, String rank) {
      name = name.replace('§', '&');
      rank = rank.replace('§', '&');
      String now = name + "|" + rank;
      if (this.account.isEmpty() || now.equals(this.seen)) {
         return false;
      }
      this.seen = now;
      if (!this.sig().equals(this.synced) || (name.equals(this.nameCodes()) && rank.equals(this.rankCodes()))) {
         return true;
      }
      Matcher m = SIMPLE.matcher(name);
      if (m.matches()) {
         String styles = m.group(4);
         this.name = m.group(5);
         this.nameGradient = m.group(2) != null;
         this.nameColor = color(this.nameGradient ? m.group(2) : m.group(1));
         if (this.nameGradient) {
            this.nameColor2 = color(m.group(3));
         }
         this.nameBold = styles.contains("&l");
         this.nameItalic = styles.contains("&o");
         this.nameUnderline = styles.contains("&n");
         this.nameStrike = styles.contains("&m");
         this.nameObfuscated = styles.contains("&k");
      } else {
         // Anything fancier (per-letter colours, rainbow...) is kept as the codes themselves.
         this.name = name;
      }
      m = SIMPLE.matcher(rank);
      if (m.matches() && !m.group(4).contains("&m") && !m.group(4).contains("&k")) {
         String styles = m.group(4);
         String text = m.group(5);
         this.rankBrackets = text.length() > 2 && text.startsWith("[") && text.endsWith("]");
         this.rank = this.rankBrackets ? text.substring(1, text.length() - 1) : text;
         this.rankGradient = m.group(2) != null;
         this.rankColor = color(this.rankGradient ? m.group(2) : m.group(1));
         if (this.rankGradient) {
            this.rankColor2 = color(m.group(3));
         }
         this.rankBold = styles.contains("&l");
         this.rankItalic = styles.contains("&o");
         this.rankUnderline = styles.contains("&n");
      } else {
         this.rank = rank;
      }
      this.synced = this.sig();
      return true;
   }

   private static int color(String hex) {
      return Palette.custom(Integer.parseInt(hex.substring(1), 16));
   }

   /** This account's fields as JSON. */
   private JsonObject own() {
      JsonObject all = GSON.toJsonTree(this).getAsJsonObject();
      JsonObject o = new JsonObject();
      for (String f : OWN) {
         if (all.has(f)) {
            o.add(f, all.get(f));
         }
      }
      return o;
   }

   /** Fills the per-account fields from JSON (missing ones get their defaults). */
   private void load(JsonObject o) {
      CustomNamesConfig d = GSON.fromJson(o, CustomNamesConfig.class);
      for (String f : OWN) {
         try {
            Field field = CustomNamesConfig.class.getField(f);
            field.set(this, field.get(d));
         } catch (ReflectiveOperationException ignored) {
         }
      }
   }

   /** Your name as & codes, or "" for none. */
   public String nameCodes() {
      return codes(this.name.trim(), this.nameColor, this.nameGradient, this.nameColor2, this.nameBold, this.nameItalic, this.nameUnderline, this.nameStrike, this.nameObfuscated);
   }

   /** Your prefix as & codes, or "" for none. */
   public String rankCodes() {
      String t = this.rank.trim();
      if (t.isEmpty()) {
         return "";
      }
      if (hasCodes(t)) {
         return t;
      }
      if (this.rankBrackets && !t.startsWith("[")) {
         t = "[" + t + "]";
      }
      return codes(t, this.rankColor, this.rankGradient, this.rankColor2, this.rankBold, this.rankItalic, this.rankUnderline, false, false);
   }

   private static String codes(String text, int color, boolean gradient, int color2, boolean b, boolean i, boolean u, boolean s, boolean k) {
      if (text.isEmpty()) {
         return "";
      }
      // Text with its own & codes is used as typed.
      if (hasCodes(text)) {
         return text;
      }
      StringBuilder sb = new StringBuilder();
      String c1 = Palette.hex(Palette.rgb(color));
      if (gradient) {
         sb.append("&[").append(c1).append(':').append(Palette.hex(Palette.rgb(color2))).append(']');
      } else {
         sb.append('&').append(c1);
      }
      if (b) sb.append("&l");
      if (i) sb.append("&o");
      if (u) sb.append("&n");
      if (s) sb.append("&m");
      if (k) sb.append("&k");
      return sb.append(text).toString();
   }

   /** True when the text already holds & (or §) colour/style codes. */
   public static boolean hasCodes(String t) {
      for (int p = 0; p + 1 < t.length(); p++) {
         if ((t.charAt(p) == '&' || t.charAt(p) == '§') && "0123456789abcdefklmnor#[".indexOf(Character.toLowerCase(t.charAt(p + 1))) >= 0) {
            return true;
         }
      }
      return false;
   }
}
