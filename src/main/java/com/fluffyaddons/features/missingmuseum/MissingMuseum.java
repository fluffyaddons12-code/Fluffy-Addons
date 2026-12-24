package com.fluffyaddons.features.missingmuseum;

import com.fluffyaddons.FluffyAddons;
import com.fluffyaddons.core.Category;
import com.fluffyaddons.core.Feature;
import com.fluffyaddons.core.opts.OptsScreen;
import com.fluffyaddons.core.util.Chat;
import com.fluffyaddons.core.util.Guard;
import com.fluffyaddons.core.util.ItemData;
import com.fluffyaddons.core.util.ProfileLookup;
import com.fluffyaddons.core.util.TabLines;
import com.fluffyaddons.features.profileviewer.PvItems;
import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import com.google.gson.JsonParser;
import com.mojang.blaze3d.platform.InputConstants;
import java.util.HashSet;
import java.util.Set;
import java.util.regex.Matcher;
import java.util.regex.Pattern;
import net.fabricmc.fabric.api.client.keymapping.v1.KeyMappingHelper;
import net.minecraft.client.KeyMapping;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.client.gui.screens.inventory.AbstractContainerScreen;
import net.minecraft.world.item.ItemStack;

/**
 * Missing Museum: what you haven't donated, cheapest XP first. Donations come from your profile on the server; what you
 * own comes from that and your inventory. Nothing runs while it isn't open.
 */
public final class MissingMuseum extends Feature {
   public static final MissingMuseum INSTANCE = new MissingMuseum();
   private static final Pattern PROFILE = Pattern.compile("Profile: ([A-Za-z]+)");
   private static final long API_MS = 600_000L;

   private KeyMapping key;
   private boolean opening;
   /** From the profile on the server, and whose it is. */
   private Profile api;
   private String apiOwner = "";
   private long apiAt;
   String apiState = "";
   /** Goes up when a profile has arrived. */
   int version;

   private MissingMuseum() {
      super("missingmuseum", "Missing Museum", "Everything you haven't donated to the Museum, cheapest SkyBlock XP first (/missingmuseum)", Category.HELPERS, false);
   }

   @Override
   public String icon() {
      return "⌂";
   }

   @Override
   public int iconColor() {
      return 0xFFFFD27F;
   }

   @Override
   public void init() {
      this.key = KeyMappingHelper.registerKeyMapping(new KeyMapping("key.fluffyaddons.missingmuseum", InputConstants.Type.KEYSYM, InputConstants.UNKNOWN.getValue(), FluffyAddons.KEY_CATEGORY));
      Guard.endTick(mc -> {
         while (this.key.consumeClick()) {
            if (this.isEnabled() && mc.gui.screen() == null) this.opening = true;
         }
         if (this.opening && mc.player != null) {
            this.opening = false;
            if (mc.gui.screen() instanceof AbstractContainerScreen<?>) mc.player.closeContainer();
            mc.gui.setScreen(new MuseumScreen());
         }
      });
   }

   /** Opens the list, from a command. */
   public static void request() {
      if (!INSTANCE.isEnabled()) {
         Chat.mod("§7Turn on §fMissing Museum §7in the Helpers category first.");
         return;
      }
      INSTANCE.opening = true;
   }

   private static String tabProfile() {
      String tab = TabLines.find("Profile: ");
      if (tab == null) return "";
      Matcher m = PROFILE.matcher(tab);
      return m.find() ? m.group(1) : "";
   }

   private String owner() {
      var player = Minecraft.getInstance().player;
      return player == null ? "" : player.getUUID() + "-" + tabProfile();
   }

   /** Asks the server for your profile, at most every ten minutes. */
   void fetch() {
      long now = System.currentTimeMillis();
      String owner = this.owner();
      boolean same = this.apiOwner.equals(owner);
      if (now - this.apiAt < (same ? API_MS : 30_000L)) return;
      this.apiAt = now;
      this.apiState = "Loading your profile...";
      String cute = tabProfile();
      ProfileLookup.get(Minecraft.getInstance().getUser().getName()).thenApplyAsync(res -> read(res.body(), cute))
         .whenComplete((got, err) -> Minecraft.getInstance().execute(() -> {
            if (err != null || got == null) {
               this.apiState = "Your profile couldn't be loaded";
               this.apiAt = System.currentTimeMillis() - API_MS + 60_000L;
            } else {
               this.api = got;
               this.apiOwner = owner;
               this.apiState = got.museum ? "" : "Turn on your Museum API in SkyBlock's API settings, so it knows what you donated";
            }
            this.version++;
         }));
   }

   /**
    * @param donated ids the Museum lists, under Hypixel's names
    * @param given   ids of items seen as donated
    * @param owned   ids of items you have
    * @param museum  whether the Museum could be read
    */
   private record Profile(Set<String> donated, Set<String> given, Set<String> owned, boolean museum) {
   }

   /** What is known right now: the profile's answer plus the inventory. Fills the sets and says whether the Museum is known. */
   boolean read(Set<String> donated, Set<String> given, Set<String> owned) {
      var player = Minecraft.getInstance().player;
      if (player != null) {
         for (int i = 0; i <= 40; i++) add(given, owned, player.getInventory().getItem(i));
      }
      if (this.api == null || !this.apiOwner.equals(this.owner())) return false;
      donated.addAll(this.api.donated);
      given.addAll(this.api.given);
      owned.addAll(this.api.owned);
      return this.api.museum;
   }

   private static void add(Set<String> given, Set<String> owned, ItemStack st) {
      String id = ItemData.id(st);
      if (id.isEmpty()) return;
      owned.add(id);
      // Donated once and taken back out: the item remembers.
      if (ItemData.tag(st).getIntOr("donated_museum", 0) > 0) given.add(id);
   }

   /** The named profile, or the selected one. Null when the answer has neither. */
   private static Profile read(String body, String cute) {
      JsonObject root = JsonParser.parseString(body).getAsJsonObject();
      if (!root.has("ok") || !root.get("ok").getAsBoolean()) return null;
      for (JsonElement e : root.getAsJsonArray("profiles")) {
         JsonObject p = e.getAsJsonObject();
         String name = p.has("cute") ? p.get("cute").getAsString() : "";
         boolean wanted = cute.isEmpty() ? p.has("selected") && p.get("selected").getAsBoolean() : name.equalsIgnoreCase(cute);
         if (!wanted || !(p.get("member") instanceof JsonObject mem)) continue;
         Set<String> donated = new HashSet<>(), given = new HashSet<>(), owned = new HashSet<>();
         if (mem.get("inventory") instanceof JsonObject inv) {
            for (String k : new String[]{"inv_contents", "inv_armor", "equipment_contents", "wardrobe_contents", "ender_chest_contents", "personal_vault_contents"}) {
               decode(given, owned, inv.get(k));
            }
            if (inv.get("bag_contents") instanceof JsonObject bags) bags.entrySet().forEach(b -> decode(given, owned, b.getValue()));
            if (inv.get("backpack_contents") instanceof JsonObject packs) packs.entrySet().forEach(b -> decode(given, owned, b.getValue()));
         }
         boolean museum = p.get("museum") instanceof JsonObject;
         if (p.get("museum") instanceof JsonObject m) {
            // What the Museum holds counts as donated, never as yours to donate.
            if (m.get("items") instanceof JsonObject items) items.entrySet().forEach(i -> {
               donated.add(i.getKey());
               if (i.getValue() instanceof JsonObject it) decode(given, null, it.get("items"));
            });
            if (m.get("special") instanceof com.google.gson.JsonArray special) special.forEach(i -> {
               if (i instanceof JsonObject it) decode(given, null, it.get("items"));
            });
         }
         return new Profile(donated, given, owned, museum);
      }
      return null;
   }

   private static void decode(Set<String> given, Set<String> owned, JsonElement e) {
      if (!(e instanceof JsonObject o) || !o.has("data")) return;
      for (ItemStack st : PvItems.decode(o.get("data").getAsString())) {
         if (owned != null) {
            add(given, owned, st);
         } else if (!ItemData.id(st).isEmpty()) {
            given.add(ItemData.id(st));
         }
      }
   }

   @Override
   public Screen createSettingsScreen(Screen parent) {
      return new OptsScreen(parent, this, s -> s.key("Open the list", this.key)
         .button("Show the list", "Open", () -> this.opening = true));
   }
}
