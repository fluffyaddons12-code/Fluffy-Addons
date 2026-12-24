package com.fluffyaddons.features.missingaccessories;

import com.fluffyaddons.FluffyAddons;
import com.fluffyaddons.core.Category;
import com.fluffyaddons.core.Feature;
import com.fluffyaddons.core.FeatureConfig;
import com.fluffyaddons.core.opts.OptsScreen;
import com.fluffyaddons.core.util.Chat;
import com.fluffyaddons.core.util.Guard;
import com.fluffyaddons.core.util.ItemData;
import com.fluffyaddons.core.util.PlainText;
import com.fluffyaddons.core.util.ProfileLookup;
import com.fluffyaddons.core.util.Skyblock;
import com.fluffyaddons.core.util.TabLines;
import com.fluffyaddons.features.profileviewer.PvItems;
import com.google.gson.JsonArray;
import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import com.google.gson.JsonParser;
import com.mojang.blaze3d.platform.InputConstants;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.HashMap;
import java.util.Map;
import java.util.regex.Matcher;
import java.util.regex.Pattern;
import net.fabricmc.fabric.api.client.keymapping.v1.KeyMappingHelper;
import net.fabricmc.fabric.api.client.screen.v1.ScreenEvents;
import net.minecraft.client.KeyMapping;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.client.gui.screens.inventory.AbstractContainerScreen;
import net.minecraft.world.entity.player.Inventory;
import net.minecraft.world.inventory.Slot;
import net.minecraft.world.item.ItemStack;
import org.slf4j.LoggerFactory;

/**
 * Missing MP: every way to gain Magical Power, cheapest first. What you own comes from your
 * inventory, your profile on the server and the Accessory Bag pages you have opened. Nothing runs while it isn't open.
 */
public final class MissingAccessories extends Feature {
   public static final MissingAccessories INSTANCE = new MissingAccessories();
   private static final Pattern BAG = Pattern.compile("^Accessory Bag(?: \\((\\d+)/(\\d+)\\))?$");
   private static final Pattern PROFILE = Pattern.compile("Profile: ([A-Za-z]+)");
   private static final long API_MS = 600_000L;

   private KeyMapping key;
   private boolean opening;
   private AbstractContainerScreen<?> watched;
   /** Ids from the profile on the server, and whose they are. */
   private Map<String, Boolean> api = Map.of();
   private String apiOwner = "";
   private long apiAt;
   String apiState = "";
   /** The profile on the server said it was the selected one; used when the tab list doesn't name it. */
   private String apiProfile = "";
   private JsonObject saved;
   /** Goes up when what you own may have changed. */
   int version;

   private MissingAccessories() {
      super("missingaccessories", "Missing MP", "Every way to gain Magical Power, cheapest first: missing accessories, upgrades and recombobulators (/missingmp)", Category.HELPERS, false);
   }

   @Override
   public String icon() {
      return "✦";
   }

   @Override
   public int iconColor() {
      return 0xFF7FE0FF;
   }

   @Override
   public void init() {
      this.key = KeyMappingHelper.registerKeyMapping(new KeyMapping("key.fluffyaddons.missingaccessories", InputConstants.Type.KEYSYM, InputConstants.UNKNOWN.getValue(), FluffyAddons.KEY_CATEGORY));
      Guard.endTick(mc -> {
         while (this.key.consumeClick()) {
            if (this.isEnabled() && mc.gui.screen() == null) this.opening = true;
         }
         if (this.opening && mc.player != null) {
            this.opening = false;
            if (mc.gui.screen() instanceof AbstractContainerScreen<?>) mc.player.closeContainer();
            mc.gui.setScreen(new MissingScreen());
         }
      });
      ScreenEvents.AFTER_INIT.register((mc, screen, w, h) -> {
         if (screen instanceof AbstractContainerScreen<?> s && this.isEnabled() && Skyblock.inSkyblock()) this.watch(s);
      });
   }

   /** Opens the list, from a command. */
   public static void request() {
      if (!INSTANCE.isEnabled()) {
         Chat.mod("§7Turn on §fMissing MP §7in the Helpers category first.");
         return;
      }
      INSTANCE.opening = true;
   }

   /** Reads a bag page once, when it closes. */
   private void watch(AbstractContainerScreen<?> s) {
      Matcher m = BAG.matcher(PlainText.trimmed(s.getTitle()));
      if (!m.find()) return;
      String page = m.group(1) == null ? "1" : m.group(1);
      // A window resize sets the same screen up again.
      if (s != this.watched) this.watched = s;
      ScreenEvents.remove(s).register(x -> {
         if (this.watched != s) return;
         this.watched = null;
         this.capture(page, s);
      });
   }

   private void capture(String page, AbstractContainerScreen<?> s) {
      String owner = this.owner();
      if (owner.isEmpty()) return;
      JsonArray ids = new JsonArray();
      boolean any = false;
      for (Slot slot : s.getMenu().slots) {
         if (slot.container instanceof Inventory || slot.getItem().isEmpty()) continue;
         any = true;
         String id = ItemData.id(slot.getItem());
         // "!" marks a recombobulated one.
         if (!id.isEmpty()) ids.add(recombed(slot.getItem()) ? id + "!" : id);
      }
      if (!any) return; // closed before its items arrived
      JsonObject all = this.saved();
      if (!(all.get(owner) instanceof JsonObject)) all.add(owner, new JsonObject());
      all.getAsJsonObject(owner).add(page, ids);
      this.version++;
      try {
         Files.createDirectories(file().getParent());
         Files.writeString(file(), all.toString());
      } catch (Exception e) {
         LoggerFactory.getLogger("fluffyaddons").error("Missing MP could not save", e);
      }
   }

   private static Path file() {
      return FeatureConfig.dir().resolve("accessories.json");
   }

   private JsonObject saved() {
      if (this.saved == null) {
         try {
            this.saved = Files.exists(file()) ? JsonParser.parseString(Files.readString(file())).getAsJsonObject() : new JsonObject();
         } catch (Exception e) {
            this.saved = new JsonObject();
         }
      }
      return this.saved;
   }

   private static String tabProfile() {
      String tab = TabLines.find("Profile: ");
      if (tab == null) return "";
      Matcher m = PROFILE.matcher(tab);
      return m.find() ? m.group(1) : "";
   }

   /** Account and SkyBlock profile, or "" when the profile isn't known. */
   private String owner() {
      var player = Minecraft.getInstance().player;
      String profile = tabProfile();
      if (profile.isEmpty()) profile = this.apiProfile;
      return player == null || profile.isEmpty() ? "" : player.getUUID() + "-" + profile;
   }

   /** Everything known to be yours right now, true for recombobulated ones. */
   Map<String, Boolean> owned() {
      Map<String, Boolean> out = new HashMap<>();
      var player = Minecraft.getInstance().player;
      if (player == null) return out;
      for (int i = 0; i <= 40; i++) add(out, player.getInventory().getItem(i));
      String owner = this.owner();
      JsonObject pages = this.saved().get(owner) instanceof JsonObject o ? o : null;
      if (pages != null) pages.entrySet().forEach(p -> p.getValue().getAsJsonArray().forEach(e -> {
         String id = e.getAsString();
         boolean recombed = id.endsWith("!");
         out.merge(recombed ? id.substring(0, id.length() - 1) : id, recombed, Boolean::logicalOr);
      }));
      if (this.apiOwner.equals(owner)) this.api.forEach((id, r) -> out.merge(id, r, Boolean::logicalOr));
      return out;
   }

   /** Whether anything besides the inventory is known, so the list means something. */
   boolean knowsBag() {
      String owner = this.owner();
      return this.saved().has(owner) || this.apiOwner.equals(owner) && !this.api.isEmpty();
   }

   private static boolean recombed(ItemStack st) {
      return ItemData.tag(st).getIntOr("rarity_upgrades", 0) > 0;
   }

   private static void add(Map<String, Boolean> out, ItemStack st) {
      String id = ItemData.id(st);
      if (!id.isEmpty()) out.merge(id, recombed(st), Boolean::logicalOr);
   }

   /** Asks the server for your profile, at most every ten minutes. */
   void fetch() {
      long now = System.currentTimeMillis();
      boolean same = this.apiOwner.equals(this.owner());
      if (same && now - this.apiAt < API_MS || !same && now - this.apiAt < 30_000L) return;
      this.apiAt = now;
      this.apiState = "Loading your profile...";
      String cute = tabProfile();
      var player = Minecraft.getInstance().player;
      String uuid = player.getUUID().toString();
      ProfileLookup.get(Minecraft.getInstance().getUser().getName()).thenApplyAsync(res -> read(res.body(), cute))
         .whenComplete((got, err) -> Minecraft.getInstance().execute(() -> {
            if (err != null || got == null) {
               this.apiState = "Your profile couldn't be loaded";
               this.apiAt = System.currentTimeMillis() - API_MS + 60_000L;
            } else {
               this.api = got.ids;
               this.apiProfile = got.name;
               this.apiOwner = uuid + "-" + got.name;
               this.apiState = got.ids.isEmpty() ? "Your inventory API is off: open each Accessory Bag page" : "";
            }
            this.version++;
         }));
   }

   private record Profile(String name, Map<String, Boolean> ids) {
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
         Map<String, Boolean> ids = new HashMap<>();
         if (mem.get("rift") instanceof JsonObject rift && rift.get("access") instanceof JsonObject access
            && access.has("consumed_prism") && access.get("consumed_prism").getAsBoolean()) ids.put("RIFT_PRISM", false);
         if (mem.get("inventory") instanceof JsonObject inv) {
            decode(ids, inv.get("inv_contents"));
            decode(ids, inv.get("ender_chest_contents"));
            decode(ids, inv.get("personal_vault_contents"));
            if (inv.get("bag_contents") instanceof JsonObject bags) decode(ids, bags.get("talisman_bag"));
            if (inv.get("backpack_contents") instanceof JsonObject packs) packs.entrySet().forEach(b -> decode(ids, b.getValue()));
         }
         return new Profile(cute.isEmpty() ? name : cute, ids);
      }
      return null;
   }

   private static void decode(Map<String, Boolean> ids, JsonElement e) {
      if (e instanceof JsonObject o && o.has("data")) PvItems.decode(o.get("data").getAsString()).forEach(st -> add(ids, st));
   }

   @Override
   public Screen createSettingsScreen(Screen parent) {
      return new OptsScreen(parent, this, s -> s.key("Open the list", this.key)
         .button("Show the list", "Open", () -> this.opening = true));
   }
}
