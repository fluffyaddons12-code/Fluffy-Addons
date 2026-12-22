package com.fluffyaddons.core;

import com.google.gson.JsonObject;
import com.google.gson.JsonParser;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.StandardCopyOption;
import java.util.Locale;

/**
 * License keys by account UUID in one file per computer user, so every launcher profile finds them.
 * Only remembers keys: each profile still checks them with the server. The file is read fresh on every use because
 * another running game may have changed it.
 */
final class SharedKeys {
   private SharedKeys() {
   }

   private static Path file() {
      String os = System.getProperty("os.name", "").toLowerCase(Locale.ROOT);
      Path home = Path.of(System.getProperty("user.home", "."));
      Path base;
      if (os.contains("win")) {
         base = env("APPDATA", home.resolve("AppData").resolve("Roaming"));
      } else if (os.contains("mac")) {
         base = home.resolve("Library").resolve("Application Support");
      } else {
         base = env("XDG_DATA_HOME", home.resolve(".local").resolve("share"));
      }
      return base.resolve("fluffyaddons").resolve("keys.json");
   }

   private static Path env(String name, Path fallback) {
      String v = System.getenv(name);
      return v == null || v.isBlank() ? fallback : Path.of(v);
   }

   private static JsonObject read() {
      try {
         if (Files.exists(file())) {
            return JsonParser.parseString(Files.readString(file())).getAsJsonObject();
         }
      } catch (Exception ignored) {
      }
      return new JsonObject();
   }

   /** The key saved for an account, or "". */
   static synchronized String get(String uuid) {
      try {
         JsonObject o = read();
         return o.has(uuid) ? o.get(uuid).getAsString() : "";
      } catch (Exception e) {
         return "";
      }
   }

   /** Saves an account's key for all profiles. */
   static synchronized void put(String uuid, String key) {
      if (uuid.isEmpty() || key.isEmpty() || key.equals(get(uuid))) {
         return;
      }
      JsonObject o = read();
      o.addProperty(uuid, key);
      write(o);
   }

   /** Forgets an account's key, unless another profile has already saved a different one. */
   static synchronized void remove(String uuid, String key) {
      if (key.isEmpty() || !key.equals(get(uuid))) {
         return;
      }
      JsonObject o = read();
      o.remove(uuid);
      write(o);
   }

   private static void write(JsonObject o) {
      try {
         Path f = file();
         Files.createDirectories(f.getParent());
         // Swapped in whole, so a game starting at the same moment never reads half a file.
         Path tmp = Files.createTempFile(f.getParent(), "keys", ".tmp");
         try {
            Files.writeString(tmp, o.toString());
            Files.move(tmp, f, StandardCopyOption.REPLACE_EXISTING);
         } finally {
            Files.deleteIfExists(tmp);
         }
      } catch (Exception ignored) {
      }
   }
}
