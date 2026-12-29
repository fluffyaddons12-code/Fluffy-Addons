package com.fluffyaddons.features.itemvalue;

import com.fluffyaddons.core.JsonConfig;
import com.fluffyaddons.core.util.ChatBus;
import com.fluffyaddons.core.util.ContainerHooks;
import com.fluffyaddons.core.util.ItemData;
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
import net.minecraft.client.gui.screens.inventory.AbstractContainerScreen;
import net.minecraft.world.inventory.Slot;
import org.slf4j.LoggerFactory;

/**
 * How many McGrubber's Burgers you have eaten on this profile (0-5); each one adds 5% to mote sell prices. Read from
 * the chat messages when you eat one, the Consumable Items menu, Motes Orb pickups and your profile on the server, and
 * saved per account and profile.
 */
final class GrubberStacks {
   private static final int MAX = 5;
   private static final long API_MS = 600_000L;
   private static final Pattern PROFILE = Pattern.compile("Profile: (\\w+)");
   /** Messages with a ":" are skipped, so another player typing it in chat doesn't count. */
   private static final Pattern STACKS = Pattern.compile("You have (\\d) Grubber Stacks?");
   /** An orb gives 25 motes plus 40 per burger. */
   private static final Pattern ORB = Pattern.compile("^ORB! Picked up \\+(\\d+) Motes, recovered ");
   private static final Pattern PROGRESS = Pattern.compile("Total Progress: (\\d+)%");
   private static long menuAt;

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
         if (s.startsWith("ORB! ")) {
            Matcher m = ORB.matcher(s);
            if (!m.find()) return;
            int extra = Integer.parseInt(m.group(1)) - 25;
            if (extra >= 0 && extra % 40 == 0 && extra / 40 <= MAX) raise(owner(), extra / 40);
         } else if (s.indexOf(':') < 0 && s.contains("Grubber Stack")) {
            Matcher m = STACKS.matcher(s);
            if (m.find()) set(owner(), Integer.parseInt(m.group(1)));
         } else if (s.startsWith("You cannot eat more burgers!")) {
            set(owner(), MAX);
         }
      });
      ContainerHooks.OVERLAYS.add((screen, g, mouseX, mouseY) -> readMenu(screen));
   }

   /** SkyBlock Menu, Miscellaneous, Consumable Items: the burger's "Total Progress" is 20% per one eaten. */
   private static void readMenu(AbstractContainerScreen<?> screen) {
      long now = System.currentTimeMillis();
      if (now - menuAt < 500L) return;
      menuAt = now;
      if (!screen.getTitle().getString().contains("Consumable Items")) return;
      for (Slot slot : screen.getMenu().slots) {
         if (!ChatFormatting.stripFormatting(slot.getItem().getHoverName().getString()).contains("McGrubber's Burger")) continue;
         for (String line : ItemData.lore(slot.getItem())) {
            Matcher m = PROGRESS.matcher(ChatFormatting.stripFormatting(line));
            if (m.find()) set(owner(), Integer.parseInt(m.group(1)) / 20);
         }
      }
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

   /** For sources that may lag behind or miss a bonus: burgers can't be un-eaten, so these only count up. */
   private static void raise(String owner, int n) {
      if (n > saved().stacks.getOrDefault(owner, 0)) set(owner, n);
   }

   private static void set(String owner, int n) {
      n = Math.max(0, Math.min(MAX, n));
      if (n == saved().stacks.getOrDefault(owner, 0)) return;
      saved().stacks.put(owner, n);
      JsonConfig.save("grubber", saved);
   }

   private static String tabProfile() {
      String tab = TabLines.find("Profile: ");
      if (tab == null) return "";
      Matcher m = PROFILE.matcher(ChatFormatting.stripFormatting(tab));
      return m.find() ? m.group(1) : "";
   }

   /**
    * Account and SkyBlock profile name. The tab list doesn't always show the profile (and the server may be out of
    * reach), so the last one seen is remembered; a count must never be dropped for want of a name.
    */
   private static String owner() {
      String account = Minecraft.getInstance().getUser().getName();
      String profile = tabProfile();
      if (profile.isEmpty() && account.equals(apiAccount)) profile = apiProfile;
      if (profile.isEmpty()) {
         profile = saved().lastProfile.getOrDefault(account, "");
      } else if (!profile.equals(saved().lastProfile.put(account, profile))) {
         JsonConfig.save("grubber", saved);
      }
      return account + "-" + profile;
   }

   private static void fetch() {
      long now = System.currentTimeMillis();
      if (now - apiAt < API_MS) return;
      apiAt = now;
      String account = Minecraft.getInstance().getUser().getName();
      String wanted = tabProfile();
      ProfileLookup.get(account).thenApplyAsync(res -> JsonParser.parseString(res.body()).getAsJsonObject())
         .whenComplete((root, err) -> Minecraft.getInstance().execute(() -> {
            if (err != null || !read(root, account, wanted)) {
               apiAt = System.currentTimeMillis() - API_MS + 60_000L;
               LoggerFactory.getLogger("FluffyAddons/Grubber").info("Profile not loaded: {}",
                  err != null ? err.toString() : root.get("reason"));
            }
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
            raise(account + "-" + apiProfile, castle.get("grubber_stacks").getAsInt());
         }
         return true;
      }
      return false;
   }

   private static final class Saved {
      /** "account-profile" → burgers eaten. */
      Map<String, Integer> stacks = new HashMap<>();
      /** Account → profile name last seen. */
      Map<String, String> lastProfile = new HashMap<>();
   }
}
