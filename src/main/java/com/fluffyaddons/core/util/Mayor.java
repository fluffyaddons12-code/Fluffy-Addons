package com.fluffyaddons.core.util;

import com.google.gson.JsonArray;
import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import com.google.gson.JsonParser;
import java.net.URI;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.time.Duration;
import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;
import java.util.Set;

/**
 * The SkyBlock mayor and minister, and the perks they have now. The one shared reading for every module: it is only
 * fetched (in the background, from Hypixel's public election page) while something asks for it. Until the first
 * answer is in, there is no mayor and no perk.
 */
public final class Mayor {
   private static final URI ELECTION = URI.create("https://api.hypixel.net/v2/resources/skyblock/election");
   private static final long REFRESH_MS = 600_000L;
   private static final long RETRY_MS = 60_000L;
   /** A mayor's term is one SkyBlock year, starting on Late Spring 27th. */
   private static final long FIRST_TERM = 1_560_275_700_000L + 88L * 1_200_000L;
   private static final long TERM_MS = 446_400_000L;

   /** A perk as Hypixel writes it; the description keeps its § codes. */
   public record Perk(String name, String description) {
   }

   private record Reading(long term, String name, List<Perk> perks, String minister, Perk ministerPerk, Set<String> active) {
   }

   private static final Reading NONE = new Reading(-1L, "", List.of(), "", null, Set.of());
   private static volatile Reading reading = NONE;
   private static volatile long nextFetch;

   private Mayor() {
   }

   /** "Paul", or "" while unknown. */
   public static String name() {
      return current().name;
   }

   /** The minister's name, or "" when there is none or it is unknown. */
   public static String minister() {
      return current().minister;
   }

   /** The mayor's own perks, without the minister's. */
   public static List<Perk> perks() {
      return current().perks;
   }

   /** The minister's one perk, or null. */
   public static Perk ministerPerk() {
      return current().ministerPerk;
   }

   /** Whether the mayor or minister has a perk, by its exact name, like "EZPZ". */
   public static boolean hasPerk(String perk) {
      return current().active.contains(perk);
   }

   /** When the current term is over, in epoch milliseconds. */
   public static long termEnds() {
      return FIRST_TERM + (term(System.currentTimeMillis()) + 1L) * TERM_MS;
   }

   private static long term(long now) {
      return Math.floorDiv(now - FIRST_TERM, TERM_MS);
   }

   private static Reading current() {
      long now = System.currentTimeMillis();
      if (now >= nextFetch) {
         fetch(now);
      }
      Reading r = reading;
      return r.term >= term(now) ? r : NONE;
   }

   private static synchronized void fetch(long now) {
      if (now < nextFetch) {
         return;
      }
      nextFetch = now + RETRY_MS;
      HttpRequest req = HttpRequest.newBuilder(ELECTION).timeout(Duration.ofSeconds(15)).GET().build();
      Http.CLIENT.sendAsync(req, HttpResponse.BodyHandlers.ofString()).thenAccept(r -> {
         if (r.statusCode() != 200) {
            return;
         }
         Reading fresh = parse(r.body());
         long t = System.currentTimeMillis();
         // Just after an election the page can still show the last mayor: ask again after RETRY_MS then.
         if (fresh.term >= term(t)) {
            reading = fresh;
            nextFetch = Math.min(t + REFRESH_MS, termEnds());
         }
      }).exceptionally(e -> null);
   }

   private static Reading parse(String body) {
      JsonObject root = JsonParser.parseString(body).getAsJsonObject();
      if (!(root.get("mayor") instanceof JsonObject mayor)) {
         return NONE;
      }
      long term = mayor.get("election") instanceof JsonObject election && election.has("year") ? election.get("year").getAsLong() : -1L;
      Set<String> active = new HashSet<>();
      List<Perk> perks = new ArrayList<>();
      if (mayor.get("perks") instanceof JsonArray list) {
         for (JsonElement e : list) {
            perks.add(perk(e.getAsJsonObject()));
            active.add(perks.getLast().name);
         }
      }
      String minister = "";
      Perk ministerPerk = null;
      if (mayor.get("minister") instanceof JsonObject m) {
         minister = text(m, "name");
         if (m.get("perk") instanceof JsonObject p) {
            ministerPerk = perk(p);
            active.add(ministerPerk.name);
         }
      }
      return new Reading(term, text(mayor, "name"), List.copyOf(perks), minister, ministerPerk, Set.copyOf(active));
   }

   private static Perk perk(JsonObject o) {
      return new Perk(text(o, "name"), text(o, "description"));
   }

   private static String text(JsonObject o, String key) {
      JsonElement e = o.get(key);
      return e == null || e.isJsonNull() ? "" : e.getAsString();
   }
}
