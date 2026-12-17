package com.vibeaddons;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.junit.jupiter.api.Assertions.fail;

import com.google.gson.JsonArray;
import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import com.google.gson.JsonParser;
import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.regex.Matcher;
import java.util.regex.Pattern;
import java.util.stream.Stream;
import org.junit.jupiter.api.Test;

/**
 * Checks that need no running game: resources parse, mixin configs match the mixin classes, every key binding has a
 * name, sounds/fonts point at real files, the changelog matches the version, and every module is registered once.
 * Reads the project files directly (the test task runs in the project folder).
 */
class ProjectChecksTest {
   private static final Path SRC = Path.of("src");
   private static final Path MAIN_JAVA = SRC.resolve("main/java");
   private static final Path ASSETS = SRC.resolve("main/resources/assets/vibeaddons");

   private static List<Path> files(Path root, String suffix) throws IOException {
      if (!Files.isDirectory(root)) {
         return List.of();
      }
      try (Stream<Path> s = Files.walk(root)) {
         return s.filter(p -> Files.isRegularFile(p) && p.toString().endsWith(suffix)).toList();
      }
   }

   private static String read(Path p) throws IOException {
      return Files.readString(p, StandardCharsets.UTF_8);
   }

   /** Java sources of the mod (all MC versions), without the Waypoints port, keyed by path. */
   private static Map<Path, String> sources() throws IOException {
      Map<Path, String> out = new HashMap<>();
      try (Stream<Path> s = Files.list(SRC)) {
         for (Path dir : s.toList()) {
            for (Path f : files(dir.resolve("java"), ".java")) {
               if (!dir.getFileName().toString().equals("test")) {
                  out.put(f, read(f));
               }
            }
         }
      }
      return out;
   }

   @Test
   void everyJsonResourceParses() throws IOException {
      List<String> bad = new ArrayList<>();
      try (Stream<Path> s = Files.list(SRC)) {
         for (Path dir : s.toList()) {
            List<Path> all = new ArrayList<>(files(dir.resolve("resources"), ".json"));
            all.addAll(files(dir.resolve("resources"), ".mcmeta"));
            for (Path f : all) {
               try {
                  JsonParser.parseString(read(f));
               } catch (Exception e) {
                  bad.add(f + ": " + e.getMessage());
               }
            }
         }
      }
      assertTrue(bad.isEmpty(), "Invalid JSON: " + bad);
   }

   @Test
   void mixinConfigsMatchMixinClasses() throws IOException {
      Set<String> listed = new HashSet<>();
      List<String> problems = new ArrayList<>();
      try (Stream<Path> s = Files.list(SRC)) {
         for (Path dir : s.toList()) {
            for (Path cfg : files(dir.resolve("resources"), ".json")) {
               if (!cfg.getFileName().toString().contains("mixins")) {
                  continue;
               }
               JsonObject o = JsonParser.parseString(read(cfg)).getAsJsonObject();
               String pkg = o.has("package") ? o.get("package").getAsString() : "";
               for (String key : new String[]{"mixins", "client", "server"}) {
                  if (!o.has(key)) {
                     continue;
                  }
                  for (JsonElement e : o.getAsJsonArray(key)) {
                     String cls = pkg + "." + e.getAsString();
                     listed.add(cls);
                     String rel = cls.replace('.', '/') + ".java";
                     boolean found = Files.exists(MAIN_JAVA.resolve(rel));
                     try (Stream<Path> d = Files.list(SRC)) {
                        for (Path v : d.toList()) {
                           found |= Files.exists(v.resolve("java").resolve(rel));
                        }
                     }
                     if (!found) {
                        problems.add(cfg + " lists missing mixin " + cls);
                     }
                  }
               }
            }
         }
      }
      for (Map.Entry<Path, String> e : sources().entrySet()) {
         if (e.getValue().contains("@Mixin(")) {
            Path rel = e.getKey().subpath(3, e.getKey().getNameCount());
            String cls = rel.toString().replace('\\', '/').replace('/', '.').replaceAll("\\.java$", "");
            if (!listed.contains(cls)) {
               problems.add("Mixin class not in any mixin config (never applied): " + cls);
            }
         }
      }
      assertTrue(problems.isEmpty(), String.join("\n", problems));
   }

   @Test
   void fabricModJsonPointsAtRealFiles() throws IOException {
      JsonObject mod = JsonParser.parseString(read(SRC.resolve("main/resources/fabric.mod.json"))).getAsJsonObject();
      for (JsonElement e : mod.getAsJsonArray("mixins")) {
         String cfg = e.getAsJsonObject().get("config").getAsString();
         boolean found = Files.exists(SRC.resolve("main/resources").resolve(cfg));
         try (Stream<Path> s = Files.list(SRC)) {
            for (Path v : s.toList()) {
               found |= Files.exists(v.resolve("resources").resolve(cfg));
            }
         }
         assertTrue(found, "fabric.mod.json mixin config missing: " + cfg);
      }
      String entry = mod.getAsJsonObject("entrypoints").getAsJsonArray("client").get(0).getAsString();
      assertTrue(Files.exists(MAIN_JAVA.resolve(entry.replace('.', '/') + ".java")), "client entrypoint missing: " + entry);
      assertTrue(Files.exists(SRC.resolve("main/resources").resolve(mod.get("icon").getAsString())), "icon missing");
   }

   @Test
   void everyKeyBindingHasAName() throws IOException {
      JsonObject lang = JsonParser.parseString(read(ASSETS.resolve("lang/en_us.json"))).getAsJsonObject();
      Pattern literal = Pattern.compile("new KeyMapping\\(\\s*\"(key\\.vibeaddons\\.[\\w.]+)\"");
      List<String> missing = new ArrayList<>();
      for (Map.Entry<Path, String> e : sources().entrySet()) {
         if (e.getKey().toString().contains("waypointer")) {
            continue;
         }
         Matcher m = literal.matcher(e.getValue());
         while (m.find()) {
            if (!m.group(1).endsWith(".") && !lang.has(m.group(1))) {
               missing.add(m.group(1) + " (" + e.getKey().getFileName() + ")");
            }
         }
      }
      // Command Keybinds builds its keys as key.vibeaddons.cmd.<id> from add("<id>", ...).
      String ck = read(MAIN_JAVA.resolve("com/vibeaddons/features/commandkeybinds/CommandKeybinds.java"));
      Matcher m = Pattern.compile("\\badd\\(\"(\\w+)\",").matcher(ck);
      while (m.find()) {
         if (!lang.has("key.vibeaddons.cmd." + m.group(1))) {
            missing.add("key.vibeaddons.cmd." + m.group(1));
         }
      }
      assertTrue(missing.isEmpty(), "Key bindings without an en_us name (shown raw in Controls): " + missing);
   }

   @Test
   void soundsPointAtRealFiles() throws IOException {
      JsonObject sounds = JsonParser.parseString(read(ASSETS.resolve("sounds.json"))).getAsJsonObject();
      for (Map.Entry<String, JsonElement> e : sounds.entrySet()) {
         for (JsonElement s : e.getValue().getAsJsonObject().getAsJsonArray("sounds")) {
            String name = s.isJsonObject() ? s.getAsJsonObject().get("name").getAsString() : s.getAsString();
            String path = name.substring(name.indexOf(':') + 1);
            assertTrue(Files.exists(ASSETS.resolve("sounds/" + path + ".ogg")), "sound file missing for " + e.getKey() + ": " + name);
         }
      }
   }

   @Test
   void fontProvidersPointAtRealFiles() throws IOException {
      for (Path f : files(ASSETS.resolve("font"), ".json")) {
         JsonArray providers = JsonParser.parseString(read(f)).getAsJsonObject().getAsJsonArray("providers");
         for (JsonElement p : providers) {
            JsonObject o = p.getAsJsonObject();
            if (o.has("file")) {
               String file = o.get("file").getAsString();
               assertTrue(file.startsWith("vibeaddons:"), f + ": " + file);
               assertTrue(Files.exists(ASSETS.resolve("font/" + file.substring("vibeaddons:".length()))), f + " points at missing " + file);
            }
         }
      }
      // Every font the settings can pick (Fonts.IDS) needs its font/<id>.json.
      String fonts = read(MAIN_JAVA.resolve("com/vibeaddons/core/ui/Fonts.java"));
      Matcher ids = Pattern.compile("IDS = \\{([^}]*)\\}", Pattern.DOTALL).matcher(fonts);
      assertTrue(ids.find(), "Fonts.IDS not found");
      Matcher id = Pattern.compile("\"(\\w+)\"").matcher(ids.group(1));
      int n = 0;
      while (id.find()) {
         n++;
         assertTrue(Files.exists(ASSETS.resolve("font/" + id.group(1) + ".json")), "font/" + id.group(1) + ".json missing");
      }
      assertTrue(n > 0);
   }

   @Test
   void changelogTopEntryIsTheCurrentVersion() throws IOException {
      String version = null;
      for (String l : Files.readAllLines(Path.of("gradle.properties"))) {
         if (l.startsWith("version=")) {
            version = l.substring("version=".length()).trim();
         }
      }
      String top = null;
      for (String l : Files.readAllLines(ASSETS.resolve("changelog.txt"), StandardCharsets.UTF_8)) {
         if (l.startsWith("## ")) {
            top = l.substring(3).trim();
            break;
         }
      }
      assertEquals(version, top, "changelog.txt must start with an entry for the version in gradle.properties");
   }

   @Test
   void chatReplacementPatternsCompile() throws IOException {
      JsonObject o = JsonParser.parseString(read(ASSETS.resolve("chatreplacements.json"))).getAsJsonObject();
      for (String key : new String[]{"dungeonHide", "formattedHide", "plainHide"}) {
         for (JsonElement e : o.getAsJsonArray(key)) {
            Pattern.compile(e.getAsString());
         }
      }
      for (JsonElement e : o.getAsJsonArray("dungeonReplace")) {
         JsonArray a = e.getAsJsonArray();
         assertEquals(2, a.size(), "dungeonReplace entries are [pattern, replacement]: " + a);
         Pattern.compile(a.get(0).getAsString());
      }
   }

   /**
    * Every concrete Feature must be registered in VibeAddons (or started by the module that owns it), and module ids
    * must be unique: FeatureManager throws on a duplicate, which would crash the game on launch.
    */
   @Test
   void everyModuleIsRegisteredOnceWithAUniqueId() throws IOException {
      Map<Path, String> src = sources();
      String init = read(MAIN_JAVA.resolve("com/vibeaddons/VibeAddons.java"));
      StringBuilder all = new StringBuilder();
      src.values().forEach(all::append);
      List<String> problems = new ArrayList<>();
      Pattern cls = Pattern.compile("((?:(?:public|protected|private|static|final|abstract)\\s+)*)class (\\w+) extends (?:com\\.vibeaddons\\.core\\.)?Feature\\b");
      Map<String, Integer> registered = new HashMap<>();
      Set<String> registeredNames = new HashSet<>();
      Matcher r = Pattern.compile("FeatureManager\\.register\\(([\\w.]+)\\.INSTANCE\\)").matcher(init);
      while (r.find()) {
         registered.merge(r.group(1), 1, Integer::sum);
         registeredNames.add(r.group(1).substring(r.group(1).lastIndexOf('.') + 1));
      }
      registered.forEach((k, v) -> {
         if (v > 1) {
            problems.add(k + " is registered " + v + " times");
         }
      });
      for (Map.Entry<Path, String> e : src.entrySet()) {
         if (e.getKey().toString().contains("waypointer")) {
            continue;
         }
         Matcher m = cls.matcher(e.getValue());
         while (m.find()) {
            if (m.group(1).contains("abstract")) {
               continue;
            }
            String n = m.group(2);
            boolean started = registeredNames.contains(n) || all.indexOf(n + ".INSTANCE.init()") >= 0;
            if (!started) {
               problems.add(n + " (" + e.getKey().getFileName() + ") is never registered, so it is missing from the menu and never runs");
            }
         }
      }
      Map<String, String> ids = new HashMap<>();
      Pattern id = Pattern.compile("super\\(\\s*\"([^\"]+)\",\\s*\"[^\"]*\",[^;]*Category\\.");
      for (Map.Entry<Path, String> e : src.entrySet()) {
         Matcher m = id.matcher(e.getValue());
         while (m.find()) {
            String prev = ids.put(m.group(1), e.getKey().getFileName().toString());
            if (prev != null && !prev.equals(e.getKey().getFileName().toString())) {
               problems.add("module id '" + m.group(1) + "' used by " + prev + " and " + e.getKey().getFileName());
            }
         }
      }
      if (!problems.isEmpty()) {
         fail(String.join("\n", problems));
      }
   }

   /**
    * Detection must not use ClientReceiveMessageEvents.GAME: any hider (Chat Replacements, Chat Tweaks, another mod)
    * that cancels a message starves it. Use core/util/ChatBus instead (see ChatBus's javadoc).
    */
   @Test
   void chatDetectionUsesChatBus() throws IOException {
      List<String> bad = new ArrayList<>();
      for (Map.Entry<Path, String> e : sources().entrySet()) {
         // The Waypoints port gates its own listeners (WaypointsGate) and is kept as upstream wrote it.
         if (e.getKey().toString().contains("waypointer")) {
            continue;
         }
         if (e.getValue().contains("ClientReceiveMessageEvents.GAME.register")) {
            bad.add(e.getKey().toString());
         }
      }
      assertTrue(bad.isEmpty(), "Use ChatBus.listen for chat detection: " + bad);
   }
}
