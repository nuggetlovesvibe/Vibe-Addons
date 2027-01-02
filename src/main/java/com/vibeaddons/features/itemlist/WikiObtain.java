package com.vibeaddons.features.itemlist;

import com.vibeaddons.core.util.Http;
import com.google.gson.JsonObject;
import com.google.gson.JsonParser;
import java.net.URI;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.time.Duration;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;
import java.util.function.UnaryOperator;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/** How an item is obtained, read from its page on the SkyBlock wiki the item repository links to. */
final class WikiObtain {
   enum State { LOADING, DONE, FAILED }

   record Info(State state, List<String> lines) {
   }

   private static final Info LOADING = new Info(State.LOADING, List.of());
   private static final Info FAILED = new Info(State.FAILED, List.of());
   private static final int MAX_LINES = 60;
   private static final Pattern HEADING = Pattern.compile("(?is)<h([2-6])[^>]*>(.*?)</h\\1>");
   private static final Pattern OBTAIN = Pattern.compile("(?i).*(obtain|acqui|how to get|source|drops? from|purchas).*");
   /** Parts of an obtaining section that don't say where the item comes from. */
   private static final Pattern SKIP_PART = Pattern.compile("(?i).*(game message|dialogue|history|trivia|gallery).*");
   /** Wiki maintenance notices. */
   private static final Pattern NOTICE = Pattern.compile("(?i)(this (page|section|article) (contains|needs|was|is)|content on this page|you can help|due to the nature of|reason:|show/hide|more information can be found|.* is also a feature in minecraft).*");
   private static final Pattern TABLE = Pattern.compile("(?is)<table\\b.*?</table>");
   private static final Pattern ROW = Pattern.compile("(?is)<tr\\b.*?</tr>");
   private static final Pattern CELL = Pattern.compile("(?is)<(t[dh])\\b[^>]*>(.*?)</\\1>");
   private static final Map<String, Info> CACHE = new ConcurrentHashMap<>();

   private WikiObtain() {
   }

   /** Forgets a failed lookup, so opening the item again retries it. */
   static void retry(ItemRepo.Entry entry) {
      CACHE.remove(entry.id, FAILED);
   }

   static Info get(ItemRepo.Entry entry) {
      String url = entry.wiki;
      int i = url == null ? -1 : url.indexOf("/w/");
      if (i < 0 || !url.startsWith("https://")) return FAILED;
      // Several items can share one page, each with its own part of it.
      String key = entry.id;
      Info have = CACHE.putIfAbsent(key, LOADING);
      if (have != null) return have;
      try {
         String page = url.substring(i + 3).replaceFirst("#.*", "").replace("&", "%26").replace("+", "%2B").replace(" ", "_");
         HttpRequest req = HttpRequest.newBuilder(URI.create(url.substring(0, i) + "/api.php?action=parse&prop=text&redirects=1&format=json&formatversion=2&page=" + page))
            .timeout(Duration.ofSeconds(20)).header("User-Agent", "Vibe Addons").GET().build();
         Http.CLIENT.sendAsync(req, HttpResponse.BodyHandlers.ofString()).whenComplete((res, err) -> {
            Info out = FAILED;
            try {
               if (err == null && res.statusCode() == 200) {
                  JsonObject o = JsonParser.parseString(res.body()).getAsJsonObject();
                  // A page that doesn't exist answers with "error" instead of "parse".
                  out = new Info(State.DONE, o.has("parse") ? parse(o.getAsJsonObject("parse").get("text").getAsString(),
                     entry.name.replaceAll("§.", ""), WikiObtain::npcPlace) : List.of());
               }
            } catch (Exception e) {
               ItemRepo.LOG.warn("Couldn't read wiki page {}", url, e);
            }
            CACHE.put(key, out);
         });
      } catch (Exception e) {
         CACHE.put(key, FAILED);
      }
      return CACHE.getOrDefault(key, LOADING);
   }

   private static String npcPlace(String npc) {
      for (ItemRepo.Entry e : ItemRepo.all()) {
         if (e.kind == ItemRepo.Kind.NPC && !e.place.isEmpty() && e.plainName.replace(" (npc)", "").equalsIgnoreCase(npc)) return e.place;
      }
      return "";
   }

   /**
    * The "Obtaining" part of a rendered wiki page as short lines. On a page shared by many items, the table row about
    * this one; else the page's introduction. {@code place} gives an NPC's location, or an empty text.
    */
   static List<String> parse(String html, String item, UnaryOperator<String> place) {
      html = drop(html, "style", "script").replaceAll("(?s)<!--.*?-->", "").replaceAll("(?is)<sup[^>]*reference.*?</sup>", "")
         .replaceAll("(?is)<span class=\"mw-editsection\">.*?\\]</span></span>", "");
      Matcher m = HEADING.matcher(html);
      int intro = -1;
      while (m.find()) {
         String title = text(m.group(2));
         if (title.equalsIgnoreCase("Contents")) continue;
         if (intro < 0) intro = m.start();
         if (!OBTAIN.matcher(title).matches()) continue;
         int level = Integer.parseInt(m.group(1)), from = m.end(), to = html.length();
         StringBuilder section = new StringBuilder();
         boolean skip = false;
         Matcher next = HEADING.matcher(html);
         while (next.find(from)) {
            if (!skip) section.append(html, from, next.start());
            to = next.start();
            from = next.end();
            if (Integer.parseInt(next.group(1)) <= level) break;
            skip = SKIP_PART.matcher(text(next.group(2))).matches();
            if (!skip) section.append(next.group());
            to = html.length();
         }
         if (to == html.length() && !skip) section.append(html, from, to);
         List<String> out = lines(tables(section.toString(), place));
         if (!out.isEmpty()) return out;
      }
      List<String> own = lines(row(html, item));
      // No such section: the first paragraphs usually say where it comes from.
      StringBuilder b = new StringBuilder();
      Matcher p = Pattern.compile("(?is)<p\\b[^>]*>(.*?)</p>").matcher(drop(intro < 0 ? html : html.substring(0, intro), "table", "aside"));
      while (p.find()) b.append(p.group());
      own.addAll(lines(b.toString()));
      return own;
   }

   private static List<String> cells(String row, String tag) {
      List<String> out = new ArrayList<>();
      Matcher c = CELL.matcher(row);
      while (c.find()) {
         if (c.group(1).equalsIgnoreCase(tag)) out.add(c.group(2));
      }
      return out;
   }

   /** Shop tables become "Buy from ..." lines; price tables (filled in by the wiki's scripts) go away. */
   private static String tables(String html, UnaryOperator<String> place) {
      return TABLE.matcher(html).replaceAll(t -> {
         String table = t.group();
         String other = table.contains("???") ? "" : Matcher.quoteReplacement(table);
         List<String> head = List.of();
         StringBuilder shop = new StringBuilder("<ul>");
         Matcher rows = ROW.matcher(table);
         while (rows.find()) {
            List<String> th = cells(rows.group(), "th"), td = cells(rows.group(), "td");
            if (td.isEmpty() && !th.isEmpty()) {
               head = th.stream().map(WikiObtain::text).toList();
               if (!head.getFirst().equalsIgnoreCase("Merchant")) return other;
            } else if (head.size() > 1 && td.size() == head.size()) {
               String npc = text(td.getFirst()), need = head.contains("Requirement") ? text(td.get(head.indexOf("Requirement"))) : "";
               String at = place.apply(npc);
               shop.append("<li>Buy from ").append(npc).append(" for ").append(text(td.get(1)));
               if (!at.isEmpty()) shop.append("<br>").append(at);
               if (!need.isEmpty() && !need.matches("(?i)none|already unlocked.*|n/a|-")) shop.append("<br>Needs: ").append(need);
               shop.append("</li>");
            }
         }
         return shop.length() > 4 ? Matcher.quoteReplacement(shop + "</ul>") : other;
      });
   }

   /** A name without symbols and punctuation, so the repo's and the wiki's spelling compare equal. */
   private static String plain(String name) {
      return name.replaceAll("[^\\p{L}\\p{N} ]", "").replaceAll(" +", " ").trim();
   }

   /** The table row about one item, on a page that lists many: "Header: value" per cell. */
   private static String row(String html, String item) {
      String name = plain(item).replaceFirst(" [IVX]+$", "");
      String brief = name.replaceFirst(" (Minion Skin|Rune)$", "");
      StringBuilder b = new StringBuilder();
      int found = 0;
      Matcher t = TABLE.matcher(html);
      while (t.find() && found < 3) {
         if (t.group().contains("infobox")) continue;
         List<String> head = List.of();
         Matcher rows = ROW.matcher(t.group());
         while (rows.find() && found < 3) {
            List<String> th = cells(rows.group(), "th"), td = cells(rows.group(), "td");
            if (td.isEmpty()) {
               head = th.stream().map(WikiObtain::text).toList();
               continue;
            }
            boolean mine = false;
            for (String c : td) {
               String x = plain(text(c));
               mine |= x.equalsIgnoreCase(name) || x.equalsIgnoreCase(brief);
            }
            if (!mine) continue;
            found++;
            for (int i = 0; i < td.size(); i++) {
               String x = text(td.get(i));
               if (x.isEmpty() || plain(x).equalsIgnoreCase(name) || plain(x).equalsIgnoreCase(brief)) continue;
               b.append("<li>").append(td.size() == head.size() && !head.get(i).isEmpty() ? head.get(i) + ": " : "").append(x).append("</li>");
            }
         }
      }
      return b.toString();
   }

   private static String drop(String html, String... tags) {
      for (String t : tags) html = html.replaceAll("(?is)<" + t + "\\b.*?</" + t + ">", "");
      return html;
   }

   private static List<String> lines(String html) {
      String s = html.replaceAll("\\s+", " ")
         .replaceAll("(?i)<h[3-6][^>]*>", "\n\u0001").replaceAll("(?i)</h[3-6]>", "\n")
         .replaceAll("(?i)<li[^>]*>", "\n\u0002").replaceAll("(?i)</t[dh]>\\s*<t[dh][^>]*>", "\u0003")
         .replaceAll("(?i)<br[^>]*>|</?(p|div|ul|ol|tr|table|dl|dd|dt)\\b[^>]*>", "\n");
      List<String> out = new ArrayList<>();
      for (String raw : s.split("\n")) {
         boolean head = raw.contains("\u0001"), bullet = raw.contains("\u0002");
         List<String> cells = new ArrayList<>();
         for (String c : raw.split("\u0003")) {
            String t = text(c);
            if (!t.isEmpty()) cells.add(t);
         }
         if (cells.isEmpty()) continue;
         if (NOTICE.matcher(cells.getFirst()).matches()) continue;
         out.add((head ? "§e" : bullet ? "§7• §f" : "§f") + String.join(" §8| §f", cells));
         if (out.size() >= MAX_LINES) break;
      }
      // A heading whose text was left out says nothing.
      for (int i = out.size() - 1; i >= 0; i--) {
         if (out.get(i).startsWith("§e") && (i + 1 == out.size() || out.get(i + 1).startsWith("§e"))) out.remove(i);
      }
      return out;
   }

   private static String text(String html) {
      String s = html.replaceAll("(?i)<br[^>]*>", " ").replaceAll("<[^>]*>", "").replaceAll("[\u0001\u0002]", "");
      Matcher m = Pattern.compile("&#(x?)([0-9a-fA-F]+);").matcher(s);
      s = m.replaceAll(r -> {
         try {
            return Matcher.quoteReplacement(Character.toString(Integer.parseInt(r.group(2), r.group(1).isEmpty() ? 10 : 16)));
         } catch (RuntimeException e) {
            return "";
         }
      });
      return s.replace("&nbsp;", " ").replace("&lt;", "<").replace("&gt;", ">").replace("&quot;", "\"").replace("&amp;", "&")
         .replace("[edit]", "").replace('\u00a0', ' ').replaceAll("[\u200b\u200e\u2060§\ue000-\uf8ff]", "").replaceAll("\\s+", " ").trim();
   }
}
