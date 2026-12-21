package com.fluffyaddons.features.gambling;

import com.fluffyaddons.core.Category;
import com.fluffyaddons.core.Feature;
import com.fluffyaddons.core.opts.Opts;
import com.fluffyaddons.core.opts.OptsScreen;
import com.fluffyaddons.core.util.ContainerHooks;
import com.fluffyaddons.core.util.Dungeon;
import com.fluffyaddons.core.util.ItemData;
import com.fluffyaddons.core.util.Skyblock;
import com.fluffyaddons.features.itemvalue.ItemValue;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.concurrent.ThreadLocalRandom;
import net.fabricmc.fabric.api.client.item.v1.ItemTooltipCallback;
import net.fabricmc.fabric.api.client.event.lifecycle.v1.ClientTickEvents;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.client.gui.screens.inventory.AbstractContainerScreen;
import net.minecraft.client.resources.sounds.SimpleSoundInstance;
import net.minecraft.network.chat.Component;
import net.minecraft.network.chat.TextColor;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.util.Mth;
import net.minecraft.world.inventory.Slot;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import org.lwjgl.glfw.GLFW;

/**
 * Dungeon Gambling: opening an Obsidian or Bedrock chest (in the run or at Croesus) or a Kuudra Paid / Free chest first
 * opens a CS-style case through the possible drops, landing on the best item that is really in the chest.
 */
public final class DungeonGambling extends Feature {
   public static final DungeonGambling INSTANCE = new DungeonGambling();
   private static final String ID = "dungeongambling";
   /** Kuudra chest drops shown on the reels next to what is really in the chest. */
   private static final String[] KUUDRA = {"ATTRIBUTE_SHARD", "KUUDRA_TEETH", "ENRAGER", "WHEEL_OF_FATE", "BURNING_KUUDRA_CORE",
      "TENTACLE_DYE", "MANDRAA", "KUUDRA_MANDIBLE", "HOLLOW_WAND", "AURORA_HELMET", "CRIMSON_CHESTPLATE", "TERROR_BOOTS",
      "FERVOR_LEGGINGS", "HOLLOW_HELMET", "MOLTEN_BELT", "MOLTEN_BRACELET", "MOLTEN_CLOAK", "MOLTEN_NECKLACE", "ESSENCE_CRIMSON",
      "ENCHANTED_MYCELIUM", "ENCHANTED_RED_SAND", "HEAVY_PEARL", "RUNIC_STAFF", "FATAL_TEMPO;1", "INFERNO;1", "STRONG_MANA;1"};
   private static final Map<String, String> CROESUS = Map.ofEntries(
      Map.entry("Catacombs - Floor I", "F1"), Map.entry("Catacombs - Floor II", "F2"), Map.entry("Catacombs - Floor III", "F3"),
      Map.entry("Catacombs - Floor IV", "F4"), Map.entry("Catacombs - Floor V", "F5"), Map.entry("Catacombs - Floor VI", "F6"),
      Map.entry("Catacombs - Floor VII", "F7"), Map.entry("Master Catacombs - Floor I", "M1"), Map.entry("Master Catacombs - Floor II", "M2"),
      Map.entry("Master Catacombs - Floor III", "M3"), Map.entry("Master Catacombs - Floor IV", "M4"), Map.entry("Master Catacombs - Floor V", "M5"),
      Map.entry("Master Catacombs - Floor VI", "M6"), Map.entry("Master Catacombs - Floor VII", "M7"));

   private CaseSpin slots;
   private int menu = -1;
   private long start;

   private DungeonGambling() {
      super(ID, "Dungeon Gambling", "Opens a CS-style case when you open an Obsidian or Bedrock dungeon chest, or a Kuudra chest", Category.GAMBLING, false);
   }

   @Override
   public String icon() {
      return "♦";
   }

   private static String chestType(String title) {
      String t = title.trim();
      if (t.startsWith("Obsidian")) return "obsidian";
      if (t.startsWith("Bedrock")) return "bedrock";
      if (t.equals("Paid Chest") || t.equals("Free Chest")) return "kuudra";
      return null;
   }

   private static String floorFromMenu(AbstractContainerScreen<?> s) {
      boolean barrier = false;
      for (Slot slot : s.getMenu().slots) {
         ItemStack st = slot.getItem();
         if (st.is(Items.BARRIER)) barrier = true;
         if (st.is(Items.ARROW)) {
            for (String l : ItemData.lore(st)) {
               String p = Skyblock.strip(l);
               if (p.startsWith("To ") && CROESUS.containsKey(p.substring(3))) {
                  return Opts.b(ID, "croesus", true) ? CROESUS.get(p.substring(3)) : null;
               }
            }
         }
      }
      if (barrier && Dungeon.inDungeon()) {
         int f = Dungeon.floor();
         if (f >= 1 && f <= 7) return (Dungeon.master() ? "M" : "F") + f;
      }
      return null;
   }

   private static double value(ItemStack st) {
      String key = ItemValue.priceKey(st);
      return key == null ? 0 : ItemValue.unitPrice(key, false) * st.getCount();
   }

   private void tryStart(AbstractContainerScreen<?> s) {
      int id = s.getMenu().containerId;
      if (id == this.menu) return;
      String type = chestType(Skyblock.strip(s.getTitle().getString()));
      if (type == null) return;
      Minecraft mc = Minecraft.getInstance();
      ItemStack winner = null;
      double best = -1;
      boolean any = false;
      for (Slot slot : s.getMenu().slots) {
         if (slot.container == mc.player.getInventory()) continue;
         ItemStack st = slot.getItem();
         if (st.isEmpty() || ItemData.id(st).isEmpty()) continue;
         any = true;
         double v = value(st);
         if (v > best) {
            best = v;
            winner = st;
         }
      }
      if (!any) return; // contents not here yet
      List<ItemStack> pool = new ArrayList<>();
      if (type.equals("kuudra")) {
         if (!Opts.b(ID, "kuudra", true) || !Skyblock.island().toLowerCase(java.util.Locale.ROOT).contains("kuudra")) return;
         for (String k : KUUDRA) pool.add(GamblingData.stack(k));
         for (Slot slot : s.getMenu().slots) {
            if (slot.container == mc.player.getInventory()) continue;
            ItemStack st = slot.getItem();
            if (!st.isEmpty() && !ItemData.id(st).isEmpty()) pool.add(st.copy());
         }
      } else {
         String floor = floorFromMenu(s);
         if (floor == null) return;
         List<GamblingData.Weighted> weighted = GamblingData.dungeon(floor, type);
         if (weighted == null || weighted.isEmpty()) {
            this.menu = id;
            return;
         }
         for (int i = 0; i < 60; i++) pool.add(GamblingData.stack(GamblingData.random(weighted)));
      }
      this.menu = id;
      ThreadLocalRandom r = ThreadLocalRandom.current();
      this.slots = new CaseSpin(() -> pool.get(r.nextInt(pool.size())), winner == null ? null : winner.copy(), Opts.n(ID, "time", 5));
      this.start = System.currentTimeMillis();
   }

   private void stop() {
      this.slots = null;
   }

   private boolean draw(AbstractContainerScreen<?> s, GuiGraphicsExtractor g) {
      if (this.slots == null || s.getMenu().containerId != this.menu) return false;
      long elapsed = System.currentTimeMillis() - this.start;
      if (elapsed > this.slots.duration() * 1.3) {
         this.stop();
         return false;
      }
      this.slots.draw(g, Minecraft.getInstance().font, g.guiWidth(), g.guiHeight(), elapsed, true);
      return true;
   }

   @Override
   public void init() {
      ClientTickEvents.END_CLIENT_TICK.register(mc -> {
         if (!this.isEnabled()) return;
         if (mc.gui.screen() instanceof AbstractContainerScreen<?> s) {
            this.tryStart(s);
         } else if (this.menu != -1) {
            this.menu = -1;
            this.stop();
         }
      });
      ContainerHooks.REPLACE.add((s, g, mx, my) -> this.isEnabled() && this.draw(s, g));
      ContainerHooks.CLICKS.add((s, e) -> this.slots != null && s.getMenu().containerId == this.menu);
      ContainerHooks.KEYS.add((s, e) -> {
         if (this.slots == null || s.getMenu().containerId != this.menu) return false;
         if (e.key() == GLFW.GLFW_KEY_ESCAPE) {
            // Esc skips to the result; a second Esc shows the chest.
            if (System.currentTimeMillis() - this.start < this.slots.revealAt()) {
               this.start = System.currentTimeMillis() - this.slots.revealAt();
               this.slots.skip();
               return true;
            }
            this.stop();
            return true;
         }
         return true;
      });
      ContainerHooks.CLOSE.add(() -> {
         this.menu = -1;
         this.stop();
      });
      // At Croesus, hide what the Obsidian / Bedrock chests hold so the spin is a surprise.
      ItemTooltipCallback.EVENT.register((stack, ctx, flag, lines) -> {
         if (!this.isEnabled() || !Opts.b(ID, "croesus", true) || !stack.is(Items.PLAYER_HEAD)) return;
         Minecraft mc = Minecraft.getInstance();
         if (!(mc.gui.screen() instanceof AbstractContainerScreen<?> s)) return;
         String title = Skyblock.strip(s.getTitle().getString());
         if (!CROESUS.containsKey(title)) return;
         if (chestType(Skyblock.strip(stack.getHoverName().getString())) == null) return;
         int at = -1;
         for (int i = 0; i < lines.size(); i++) {
            if (Skyblock.strip(lines.get(i).getString()).equals("Contents")) {
               at = i;
               break;
            }
         }
         if (at < 0) return;
         while (lines.size() > at + 1) lines.remove(lines.size() - 1);
         lines.add(Component.literal("§7Hidden for Dungeon Gambling"));
         lines.add(Component.empty());
         lines.add(Component.literal("§7Cost"));
         lines.add(Component.literal("§6§kxxxxxxx§r§6 Coins"));
         lines.add(Component.empty());
         lines.add(Component.literal("§eClick to open!"));
      });
   }

   private static final String[] TEST_FLOORS = {"F5", "F6", "F7", "M1", "M2", "M3", "M4", "M5", "M6", "M7"};

   /** Plays the case on a test screen: a random dungeon floor's Bedrock / Obsidian chest, or a Kuudra chest. */
   private void test(Screen parent, boolean kuudra) {
      ThreadLocalRandom r = ThreadLocalRandom.current();
      List<ItemStack> pool = new ArrayList<>();
      String title;
      if (kuudra) {
         for (String k : KUUDRA) pool.add(GamblingData.stack(k));
         title = "§6§lKUUDRA §d§lSLOTS";
      } else {
         List<GamblingData.Weighted> weighted = null;
         for (int i = 0; i < 10 && (weighted == null || weighted.isEmpty()); i++) {
            String floor = TEST_FLOORS[r.nextInt(TEST_FLOORS.length)];
            weighted = GamblingData.dungeon(floor, "bedrock");
            if (weighted == null || weighted.isEmpty()) weighted = GamblingData.dungeon(floor, "obsidian");
         }
         if (weighted == null || weighted.isEmpty()) return;
         for (int i = 0; i < 60; i++) pool.add(GamblingData.stack(GamblingData.random(weighted)));
         title = "§c§lDUNGEON §d§lSLOTS";
      }
      ItemStack winner = pool.get(r.nextInt(pool.size())).copy();
      CaseSpin m = new CaseSpin(() -> pool.get(r.nextInt(pool.size())), winner, Opts.n(ID, "time", 5));
      String head = title.replace("SLOTS", "CASE");
      Minecraft.getInstance().gui.setScreen(new GamblingPreview(parent, (long) (m.duration() * 1.3), m.revealAt(),
         (g, font, w, h, t) -> {
            m.draw(g, font, w, h, t, true);
            g.centeredText(font, head, w / 2, 20, 0xFFFFFFFF);
         }));
   }

   @Override
   public Screen createSettingsScreen(Screen parent) {
      com.fluffyaddons.features.itemlist.ItemRepo.load(false);
      OptsScreen[] self = new OptsScreen[1];
      self[0] = new OptsScreen(parent, this, s -> s
         .button("Test dungeon chest", "▶ Play", () -> this.test(self[0], false))
         .button("Test Kuudra chest", "▶ Play", () -> this.test(self[0], true))
         .toggle("croesus", "Also at Croesus (hides chest contents)", true)
         .toggle("kuudra", "Kuudra Paid / Free chests", true)
         .slider("time", "Spin time", 1, 10, 1, 5, v -> (int) v + "s"));
      return self[0];
   }
}
