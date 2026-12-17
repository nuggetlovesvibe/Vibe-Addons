package com.vibeaddons.core.util;

import static org.junit.jupiter.api.Assertions.assertEquals;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.stream.Stream;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

/** Settings writes go through SafeFiles: they must create, replace, keep UTF-8 and leave no temp files behind. */
class SafeFilesTest {
   @TempDir
   Path dir;

   @Test
   void createsAndReplacesWithoutLeftovers() throws IOException {
      Path f = dir.resolve("features.json");
      SafeFiles.writeString(f, "{\"a\":true}");
      assertEquals("{\"a\":true}", Files.readString(f));
      SafeFiles.writeString(f, "{\"name\":\"ñ ✪ §d\"}");
      assertEquals("{\"name\":\"ñ ✪ §d\"}", Files.readString(f));
      try (Stream<Path> s = Files.list(dir)) {
         assertEquals(1, s.count(), "temp file left behind");
      }
   }
}
