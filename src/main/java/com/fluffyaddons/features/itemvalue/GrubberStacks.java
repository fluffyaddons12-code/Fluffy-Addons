package com.fluffyaddons.features.itemvalue;

import com.fluffyaddons.core.JsonConfig;
import com.fluffyaddons.core.util.ChatBus;
import com.fluffyaddons.core.util.ProfileLookup;
import com.fluffyaddons.core.util.TabLines;
import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import com.google.gson.JsonParser;
import java.util.HashMap;
import java.util.Map;
import java.util.regex.Matcher;
import java.util.regex.Pattern;
import net.minecraft.ChatFormatting;
import net.minecraft.client.Minecraft;

/**
 * How many McGrubber's Burgers you have eaten on this profile (0-5); each one adds 5% to mote sell prices. Read from
 * the chat messages when you eat one and from your profile on the server, and saved per account and profile.
 */
final class GrubberStacks {
   private static final int MAX = 5;
   private static final long API_MS = 600_000L;
   private static final Pattern PROFILE = Pattern.compile("Profile: (\\w+)");
   /** Anchored at the start, so another player typing it in chat doesn't count. */
   private static final Pattern STACKS = Pattern.compile("^You have (\\d+) Grubber Stacks?!");

   private static Saved saved;
   /** Profile name the server answered with, for when the tab list doesn't show it. */
   private static String apiProfile = "";
   private static String apiAccount = "";
   private static long apiAt;

   private GrubberStacks() {
   }

   static void init() {
      ChatBus.listen((message, overlay) -> {
         if (overlay) return;
         String s = ChatFormatting.stripFormatting(message.getString()).trim();
         if (s.startsWith("You cannot eat more burgers!")) {
            store(owner(), MAX);
         } else if (s.startsWith("You have ")) {
            Matcher m = STACKS.matcher(s);
            if (m.find()) store(owner(), Integer.parseInt(m.group(1)));
         }
      });
   }

   /** Burgers eaten on the current profile; asks the server now and then. */
   static int get() {
      int n = saved().stacks.getOrDefault(owner(), 0);
      if (n < MAX) fetch();
      return n;
   }

   private static Saved saved() {
      if (saved == null) saved = JsonConfig.load("grubber", Saved.class, Saved::new);
      return saved;
   }

   /** Burgers can't be un-eaten, so the count only goes up (the server's copy can lag behind). */
   private static void store(String owner, int n) {
      n = Math.min(MAX, n);
      if (owner.isEmpty() || n <= saved().stacks.getOrDefault(owner, 0)) return;
      saved().stacks.put(owner, n);
      JsonConfig.save("grubber", saved);
   }

   private static String tabProfile() {
      String tab = TabLines.find("Profile: ");
      if (tab == null) return "";
      Matcher m = PROFILE.matcher(ChatFormatting.stripFormatting(tab));
      return m.find() ? m.group(1) : "";
   }

   /** Account and SkyBlock profile name. */
   private static String owner() {
      String account = Minecraft.getInstance().getUser().getName();
      String profile = tabProfile();
      if (profile.isEmpty() && account.equals(apiAccount)) profile = apiProfile;
      return profile.isEmpty() ? "" : account + "-" + profile;
   }

   private static void fetch() {
      long now = System.currentTimeMillis();
      if (now - apiAt < API_MS) return;
      apiAt = now;
      String account = Minecraft.getInstance().getUser().getName();
      String wanted = tabProfile();
      ProfileLookup.get(account).thenApplyAsync(res -> JsonParser.parseString(res.body()).getAsJsonObject())
         .whenComplete((root, err) -> Minecraft.getInstance().execute(() -> {
            if (err != null || !read(root, account, wanted)) apiAt = System.currentTimeMillis() - API_MS + 60_000L;
         }));
   }

   /** Takes the count of the named profile, or of the selected one. False when the answer has neither. */
   private static boolean read(JsonObject root, String account, String wanted) {
      if (!root.has("ok") || !root.get("ok").getAsBoolean()) return false;
      for (JsonElement e : root.getAsJsonArray("profiles")) {
         JsonObject p = e.getAsJsonObject();
         String name = p.has("cute") ? p.get("cute").getAsString() : "";
         boolean match = wanted.isEmpty() ? p.has("selected") && p.get("selected").getAsBoolean() : name.equalsIgnoreCase(wanted);
         if (!match || name.isEmpty() || !(p.get("member") instanceof JsonObject member)) continue;
         apiAccount = account;
         apiProfile = wanted.isEmpty() ? name : wanted;
         if (member.get("rift") instanceof JsonObject rift && rift.get("castle") instanceof JsonObject castle
            && castle.has("grubber_stacks")) {
            store(account + "-" + apiProfile, castle.get("grubber_stacks").getAsInt());
         }
         return true;
      }
      return false;
   }

   private static final class Saved {
      /** "account-profile" → burgers eaten. */
      Map<String, Integer> stacks = new HashMap<>();
   }
}
