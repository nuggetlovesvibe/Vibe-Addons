package com.vibeaddons.features.itemlist;

import com.vibeaddons.core.util.Http;
import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import com.google.gson.JsonParser;
import java.net.URI;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.time.Duration;
import java.util.HashMap;
import java.util.Locale;
import java.util.Map;

/**
 * Search bar calculator: + - * / ^ %, brackets, k/m/b suffixes, custom constants, and price functions
 * bz(ITEM_ID) (Bazaar instant buy), lb(ITEM_ID) (lowest BIN) and npc(ITEM_ID) (NPC sell price).
 */
public final class ItemListCalc {
   private static volatile Map<String, Double> bazaar = Map.of();
   private static volatile Map<String, Double> bazaarSell = Map.of();
   private static volatile Map<String, Double> lowest = Map.of();
   private static volatile Map<String, Double> npc = Map.of();
   private static long fetched;

   private final String s;
   private int pos;

   private ItemListCalc(String s) {
      this.s = s;
   }

   /** Result, or null when the text isn't a calculation. */
   public static Double eval(String text) {
      ItemListConfig c = ItemListConfig.get();
      String t = text.trim();
      if (t.startsWith("=")) {
         t = t.substring(1);
      } else if (c.requiresEquals) {
         return null;
      }
      if (t.isEmpty() || !t.matches(".*[0-9)].*") || !t.matches("[0-9a-zA-Z_+\\-*/^%()., ;:]+")) {
         return null;
      }
      if (!t.matches(".*[+\\-*/^%(].*") && !t.matches("(?i)[0-9.,]+[kmb]")) {
         return null;
      }
      try {
         ItemListCalc p = new ItemListCalc(t.replace(",", "").replace(" ", ""));
         double v = p.expr();
         return p.pos == p.s.length() && Double.isFinite(v) ? v : null;
      } catch (Exception e) {
         return null;
      }
   }

   private double expr() {
      double v = this.term();
      while (this.pos < this.s.length()) {
         char ch = this.s.charAt(this.pos);
         if (ch == '+') { this.pos++; v += this.term(); }
         else if (ch == '-') { this.pos++; v -= this.term(); }
         else break;
      }
      return v;
   }

   private double term() {
      double v = this.power();
      while (this.pos < this.s.length()) {
         char ch = this.s.charAt(this.pos);
         if (ch == '*') { this.pos++; v *= this.power(); }
         else if (ch == '/') { this.pos++; v /= this.power(); }
         else if (ch == '%') { this.pos++; v %= this.power(); }
         else if (ch == '(' || Character.isLetter(ch)) { v *= this.power(); }
         else break;
      }
      return v;
   }

   private double power() {
      double b = this.unary();
      if (this.pos < this.s.length() && this.s.charAt(this.pos) == '^') {
         this.pos++;
         return Math.pow(b, this.power());
      }
      return b;
   }

   private double unary() {
      if (this.pos < this.s.length() && this.s.charAt(this.pos) == '-') {
         this.pos++;
         return -this.unary();
      }
      return this.atom();
   }

   private double atom() {
      char ch = this.s.charAt(this.pos);
      if (ch == '(') {
         this.pos++;
         double v = this.expr();
         this.expect(')');
         return this.suffix(v);
      }
      if (Character.isDigit(ch) || ch == '.') {
         int st = this.pos;
         while (this.pos < this.s.length() && (Character.isDigit(this.s.charAt(this.pos)) || this.s.charAt(this.pos) == '.')) this.pos++;
         return this.suffix(Double.parseDouble(this.s.substring(st, this.pos)));
      }
      int st = this.pos;
      while (this.pos < this.s.length() && (Character.isLetterOrDigit(this.s.charAt(this.pos)) || this.s.charAt(this.pos) == '_')) this.pos++;
      String name = this.s.substring(st, this.pos).toLowerCase(Locale.ROOT);
      if (this.pos < this.s.length() && this.s.charAt(this.pos) == '(') {
         this.pos++;
         int a = this.pos;
         while (this.pos < this.s.length() && this.s.charAt(this.pos) != ')') this.pos++;
         String arg = this.s.substring(a, this.pos).toUpperCase(Locale.ROOT).replace(':', ';');
         this.expect(')');
         return this.suffix(price(name, arg));
      }
      Double cst = ItemListConfig.get().constants.get(name);
      if (cst != null) return this.suffix(cst);
      return switch (name) {
         case "pi" -> Math.PI;
         case "e" -> Math.E;
         default -> throw new IllegalArgumentException(name);
      };
   }

   private double suffix(double v) {
      if (this.pos < this.s.length()) {
         char ch = Character.toLowerCase(this.s.charAt(this.pos));
         boolean wordFollows = this.pos + 1 < this.s.length() && Character.isLetter(this.s.charAt(this.pos + 1));
         if (!wordFollows) {
            if (ch == 'k') { this.pos++; return v * 1e3; }
            if (ch == 'm') { this.pos++; return v * 1e6; }
            if (ch == 'b') { this.pos++; return v * 1e9; }
            if (ch == 's') { this.pos++; return v * 64; }
            if (ch == 'e' && this.pos + 1 < this.s.length() && this.s.charAt(this.pos + 1) == 'b') { this.pos += 2; return v * 160 * 64; }
         }
      }
      return v;
   }

   private void expect(char c) {
      if (this.pos >= this.s.length() || this.s.charAt(this.pos) != c) throw new IllegalArgumentException("expected " + c);
      this.pos++;
   }

   /** Bazaar instant-buy, lowest BIN or NPC price, or null when unknown. Starts a refresh when stale. */
   public static Double priceOrNull(String fn, String id) {
      try {
         return price(fn, id);
      } catch (Exception e) {
         return null;
      }
   }

   private static double price(String fn, String id) {
      refresh();
      Double v = switch (fn) {
         case "bz" -> bazaar.get(id);
         case "bzs" -> bazaarSell.get(id);
         case "lb", "bin" -> lowest.get(id);
         case "npc" -> npc.get(id);
         default -> throw new IllegalArgumentException(fn);
      };
      if (v == null) throw new IllegalArgumentException("no price");
      return v;
   }

   /** Prices are fetched in the background at most every 5 minutes, only once the calculator is used. */
   static synchronized void refresh() {
      long now = System.currentTimeMillis();
      if (now - fetched < 300_000L) return;
      fetched = now;
      get("https://api.hypixel.net/v2/skyblock/bazaar", o -> {
         Map<String, Double> m = new HashMap<>();
         Map<String, Double> sell = new HashMap<>();
         for (Map.Entry<String, JsonElement> e : o.getAsJsonObject("products").entrySet()) {
            JsonObject q = e.getValue().getAsJsonObject().getAsJsonObject("quick_status");
            if (q != null) {
               m.put(e.getKey(), q.get("buyPrice").getAsDouble());
               sell.put(e.getKey(), q.get("sellPrice").getAsDouble());
            }
         }
         bazaar = m;
         bazaarSell = sell;
      });
      get("https://moulberry.codes/lowestbin.json", o -> {
         Map<String, Double> m = new HashMap<>();
         for (Map.Entry<String, JsonElement> e : o.entrySet()) m.put(e.getKey(), e.getValue().getAsDouble());
         lowest = m;
      });
      get("https://api.hypixel.net/v2/resources/skyblock/items", o -> {
         Map<String, Double> m = new HashMap<>();
         for (JsonElement e : o.getAsJsonArray("items")) {
            JsonObject it = e.getAsJsonObject();
            if (it.has("npc_sell_price")) m.put(it.get("id").getAsString(), it.get("npc_sell_price").getAsDouble());
         }
         npc = m;
      });
   }

   private static void get(String url, java.util.function.Consumer<JsonObject> use) {
      HttpRequest req = HttpRequest.newBuilder(URI.create(url)).timeout(Duration.ofSeconds(20)).header("User-Agent", "Vibe Addons").GET().build();
      Http.CLIENT.sendAsync(req, HttpResponse.BodyHandlers.ofString()).thenAccept(r -> {
         try {
            if (r.statusCode() == 200) use.accept(JsonParser.parseString(r.body()).getAsJsonObject());
         } catch (Exception ignored) {
         }
      });
   }

   public static String format(double v) {
      if (v == Math.rint(v) && Math.abs(v) < 1e15) return String.format(Locale.ROOT, "%,d", (long) v);
      return String.format(Locale.ROOT, "%,.2f", v);
   }
}
