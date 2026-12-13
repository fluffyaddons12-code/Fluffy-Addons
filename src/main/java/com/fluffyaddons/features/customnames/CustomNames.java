package com.fluffyaddons.features.customnames;

import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import com.google.gson.JsonParser;
import com.fluffyaddons.core.Category;
import com.fluffyaddons.core.Feature;
import com.fluffyaddons.core.FeatureConfig;
import java.net.URI;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.nio.file.Files;
import java.nio.file.Path;
import java.time.Duration;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import net.fabricmc.fabric.api.client.event.lifecycle.v1.ClientTickEvents;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

/** Custom names set on the Fluffy dashboard, shown in chat, tab, scoreboard, menus and above heads. */
public final class CustomNames extends Feature {
   public static final CustomNames INSTANCE = new CustomNames();
   private static final Logger LOG = LoggerFactory.getLogger("fluffyaddons");
   private static final URI API = URI.create("https://api.vibeaddons.workers.dev/v1/names");
   private static final long REFRESH_MS = 300000L;
   private static final HttpClient HTTP = HttpClient.newBuilder().connectTimeout(Duration.ofSeconds(10)).build();
   private volatile String lastBody;
   private volatile boolean fetching;
   private long nextFetch;

   private CustomNames() {
      super("customnames", "Custom Names", "Shows custom names from the Fluffy dashboard in chat, tab, scoreboard and above heads.", Category.VISUAL, true);
   }

   @Override
   public void init() {
      try {
         Path f = cacheFile();
         if (Files.exists(f)) {
            this.apply(Files.readString(f));
         }
      } catch (Exception e) {
         LOG.warn("Custom Names: cache unreadable", e);
      }
      ClientTickEvents.END_CLIENT_TICK.register(client -> {
         long now = System.currentTimeMillis();
         if (now >= this.nextFetch && this.isEnabled()) {
            this.nextFetch = now + REFRESH_MS;
            this.fetch();
         }
      });
   }

   @Override
   protected void onToggle(boolean enabled) {
      NameReplacer.setNames(this.lastBody == null ? Map.of() : parse(this.lastBody));
      if (enabled) {
         this.nextFetch = 0L;
      }
   }

   /** Fetches now (also used by the refresh key path). */
   public void fetch() {
      if (this.fetching) {
         return;
      }
      this.fetching = true;
      HttpRequest req = HttpRequest.newBuilder(API).timeout(Duration.ofSeconds(10)).GET().build();
      HTTP.sendAsync(req, HttpResponse.BodyHandlers.ofString()).whenComplete((res, err) -> {
         this.fetching = false;
         if (err != null || res.statusCode() != 200) {
            LOG.warn("Custom Names: fetch failed ({})", err != null ? err.toString() : res.statusCode());
            return;
         }
         String body = res.body();
         if (body.equals(this.lastBody)) {
            return;
         }
         if (this.apply(body)) {
            try {
               Files.createDirectories(FeatureConfig.dir());
               Files.writeString(cacheFile(), body);
            } catch (Exception e) {
               LOG.warn("Custom Names: cache not saved", e);
            }
         }
      });
   }

   private boolean apply(String body) {
      try {
         Map<String, List<NameFormat.Glyph>> map = parse(body);
         this.lastBody = body;
         NameReplacer.setNames(map);
         return true;
      } catch (Exception e) {
         LOG.warn("Custom Names: bad response", e);
         return false;
      }
   }

   private static Map<String, List<NameFormat.Glyph>> parse(String body) {
      Map<String, List<NameFormat.Glyph>> map = new HashMap<>();
      JsonObject players = JsonParser.parseString(body).getAsJsonObject().getAsJsonObject("players");
      if (players == null) {
         return map;
      }
      for (Map.Entry<String, JsonElement> e : players.entrySet()) {
         JsonObject p = e.getValue().getAsJsonObject();
         String user = str(p, "username");
         String name = str(p, "name");
         if (user.isEmpty() || name.isEmpty()) {
            continue;
         }
         String prefix = str(p, "prefix");
         String suffix = str(p, "suffix");
         String full = (prefix.isEmpty() ? "" : prefix + "&r") + name + (suffix.isEmpty() ? "" : "&r" + suffix);
         map.put(user.toLowerCase(), List.copyOf(NameFormat.parse(full)));
      }
      return map;
   }

   private static String str(JsonObject o, String key) {
      JsonElement e = o.get(key);
      return e == null || e.isJsonNull() ? "" : e.getAsString();
   }

   private static Path cacheFile() {
      return FeatureConfig.dir().resolve("customnames-cache.json");
   }

   @Override
   public String icon() {
      return "✎";
   }

   @Override
   public int iconColor() {
      return 0xFFFF77E9;
   }
}
