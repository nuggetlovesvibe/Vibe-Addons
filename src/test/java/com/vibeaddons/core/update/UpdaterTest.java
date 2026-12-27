package com.vibeaddons.core.update;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

import com.google.gson.JsonObject;
import com.google.gson.JsonParser;
import java.nio.file.Path;
import java.util.List;
import org.junit.jupiter.api.Test;

/** The updater's version ordering and jar choice: a mistake here offers the wrong (or an older) jar to everyone. */
class UpdaterTest {
   @Test
   void comparesVersionsNumerically() {
      assertTrue(Updater.compare("1.34.10", "1.34.9") > 0);
      assertTrue(Updater.compare("1.34.3", "1.34.10") < 0);
      assertTrue(Updater.compare("1.35.0", "1.34.99") > 0);
      assertEquals(0, Updater.compare("1.34.3", "1.34.3"));
      assertEquals(0, Updater.compare("1.34", "1.34.0"));
      assertTrue(Updater.compare("1.34.1", "1.34") > 0);
      assertTrue(Updater.compare("2.0.0", "1.99.99") > 0);
      // Build metadata and odd parts don't break the comparison.
      assertEquals(0, Updater.compare("1.34.3+build", "1.34.3"));
      assertEquals(0, Updater.compare("", ""));
   }

   private static JsonObject json(String s) {
      return JsonParser.parseString(s).getAsJsonObject();
   }

   @Test
   void picksTheJarForTheRunningMinecraft() {
      JsonObject v = json("{\"version\":\"1.34.3\",\"jar\":\"a-26.2.jar\",\"builds\":{\"26.2\":\"a-26.2.jar\",\"26.3\":\"a-26.3.jar\"}}");
      assertEquals("a-26.2.jar", Updater.jarFor(v, "26.2"));
      assertEquals("a-26.3.jar", Updater.jarFor(v, "26.3"));
      // A patch release uses its minor version's build.
      assertEquals("a-26.3.jar", Updater.jarFor(v, "26.3.1"));
      assertNull(Updater.jarFor(v, "26.4"));
   }

   @Test
   void oldVersionJsonWithoutBuilds() {
      assertEquals("a.jar", Updater.jarFor(json("{\"jar\":\"a.jar\",\"minecraft\":\"26.2\"}"), "26.2.1"));
      assertNull(Updater.jarFor(json("{\"jar\":\"a.jar\",\"minecraft\":\"26.2\"}"), "26.3"));
      assertEquals("a.jar", Updater.jarFor(json("{\"jar\":\"a.jar\"}"), "26.3"));
   }

   @Test
   void restartScriptOnlyRelaunchesWhenAsked() {
      Path p = Path.of("a b");
      List<String> swapOnly = Updater.scriptCommand(p, 5, p, p, p, null, 7);
      assertTrue(swapOnly.contains("-GamePid"));
      assertFalse(swapOnly.contains("-Launcher"));
      List<String> relaunch = Updater.scriptCommand(p, 5, p, p, p, new String[]{"prism.exe", "--launch", "26.3 Fabric"}, 7);
      assertEquals(List.of("-Launcher", "prism.exe", "-LauncherPid", "7", "-Instance", "26.3 Fabric"), relaunch.subList(relaunch.size() - 6, relaunch.size()));
   }
}
