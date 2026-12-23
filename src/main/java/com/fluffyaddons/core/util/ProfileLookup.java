package com.fluffyaddons.core.util;

import com.fluffyaddons.core.Api;
import java.net.URLEncoder;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.nio.charset.StandardCharsets;
import java.time.Duration;
import java.util.Locale;
import java.util.Map;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.ConcurrentHashMap;

/** A player's SkyBlock profiles from the server. Modules asking for the same player at the same time share one request. */
public final class ProfileLookup {
   private static final Map<String, CompletableFuture<HttpResponse<String>>> OPEN = new ConcurrentHashMap<>();

   private ProfileLookup() {
   }

   public static CompletableFuture<HttpResponse<String>> get(String name) {
      String key = name.toLowerCase(Locale.ROOT);
      CompletableFuture<HttpResponse<String>> f = OPEN.computeIfAbsent(key, k -> Http.CLIENT.sendAsync(
         HttpRequest.newBuilder(Api.uri("/v1/pv?name=" + URLEncoder.encode(k, StandardCharsets.UTF_8))).timeout(Duration.ofSeconds(20)).GET().build(),
         HttpResponse.BodyHandlers.ofString()));
      f.whenComplete((res, err) -> OPEN.remove(key, f));
      return f;
   }
}
