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
import com.fluffyaddons.core.ui.Theme;
import com.fluffyaddons.core.util.ContainerHooks;
import com.fluffyaddons.core.util.Keys;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.input.MouseButtonEvent;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.HashMap;
import java.util.Map;
import java.util.StringJoiner;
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

   private static final int BUTTON_H = 11;

   private KeyMapping key;
   /** The menu the button was last worked out for, and its text there (null on menus without one). */
   private AbstractContainerScreen<?> titled;
   private String label;
   private int labelW;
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
      ContainerHooks.OVERLAYS.add(this::drawButton);
      ContainerHooks.CLICKS.add(this::click);
   }

   /** The button in the title row of an Accessory Bag page: x, y, width, or null on other menus. */
   private int[] button(AbstractContainerScreen<?> s) {
      if (!this.isEnabled() || !Skyblock.inSkyblock()) return null;
      if (s != this.titled) {
         this.titled = s;
         this.label = null;
         if (BAG.matcher(PlainText.trimmed(s.getTitle())).find()) {
            var font = Minecraft.getInstance().font;
            // A wide font leaves less room beside the title.
            this.label = 8 + font.width(s.getTitle()) + 2 + font.width("Missing MP") + 4 <= 171 ? "Missing MP" : "MP";
            this.labelW = font.width(this.label) + 4;
         }
      }
      return this.label == null ? null : new int[]{ContainerHooks.left(s) + 171 - this.labelW, ContainerHooks.top(s) + 4, this.labelW};
   }

   private void drawButton(AbstractContainerScreen<?> s, GuiGraphicsExtractor g, int mx, int my) {
      int[] b = this.button(s);
      if (b == null) return;
      Theme.button(g, b[0], b[1], b[2], BUTTON_H, over(b, mx, my) ? 1.0F : 0.0F, false);
      g.text(Minecraft.getInstance().font, this.label, b[0] + 2, b[1] + 2, 0xFFFFFFFF, true);
   }

   private boolean click(AbstractContainerScreen<?> s, MouseButtonEvent e) {
      int[] b = this.button(s);
      if (b == null || Keys.button(e) != 0 || !over(b, e.x(), e.y())) return false;
      this.opening = true;
      return true;
   }

   private static boolean over(int[] b, double mx, double my) {
      return mx >= b[0] && mx < b[0] + b[2] && my >= b[1] && my < b[1] + BUTTON_H;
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
      int pages = m.group(2) == null ? 1 : Integer.parseInt(m.group(2));
      // A window resize sets the same screen up again.
      if (s != this.watched) this.watched = s;
      ScreenEvents.remove(s).register(x -> {
         if (this.watched != s) return;
         this.watched = null;
         this.capture(page, pages, s);
      });
   }

   private void capture(String page, int pages, AbstractContainerScreen<?> s) {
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
      JsonObject mine = all.getAsJsonObject(owner);
      mine.add(page, ids);
      // A smaller bag than before: the pages past the end are gone.
      mine.keySet().removeIf(k -> Integer.parseInt(k) > pages);
      all.addProperty(owner + "#pages", pages);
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

   /** The Accessory Bag pages not opened yet ("2, 4"), or "" when all are read or the bag was never opened. */
   String unread() {
      String owner = this.owner();
      JsonObject all = this.saved();
      if (!(all.get(owner) instanceof JsonObject mine) || !all.has(owner + "#pages")) return "";
      StringJoiner out = new StringJoiner(", ");
      for (int i = 1, n = all.get(owner + "#pages").getAsInt(); i <= n; i++) {
         if (!mine.has(Integer.toString(i))) out.add(Integer.toString(i));
      }
      return out.toString();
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
               this.apiState = got.ids.isEmpty() ? "Your inventory API is off: open your bag and click through every page" : "";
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
