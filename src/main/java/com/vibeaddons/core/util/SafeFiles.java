package com.vibeaddons.core.util;

import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.AtomicMoveNotSupportedException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.StandardCopyOption;

/**
 * Crash-safe file writes for settings. Files.writeString truncates the file first, so a crash or power cut mid-write
 * left broken JSON, which the loaders silently replace with defaults. This writes a temp file next to the target and
 * moves it over the old one, so the file is always either the old or the new content.
 */
public final class SafeFiles {
   private SafeFiles() {
   }

   /** Same contract as {@code Files.writeString(path, text)} (UTF-8, creates or replaces). */
   public static void writeString(Path path, String text) throws IOException {
      Path dir = path.toAbsolutePath().getParent();
      // Unique per call (two threads saving the same file can't share a temp); never ends in .json.
      Path tmp = Files.createTempFile(dir, path.getFileName().toString() + ".", ".tmp");
      try {
         Files.writeString(tmp, text, StandardCharsets.UTF_8);
         try {
            Files.move(tmp, path, StandardCopyOption.REPLACE_EXISTING, StandardCopyOption.ATOMIC_MOVE);
         } catch (AtomicMoveNotSupportedException e) {
            Files.move(tmp, path, StandardCopyOption.REPLACE_EXISTING);
         }
      } finally {
         Files.deleteIfExists(tmp);
      }
   }
}
