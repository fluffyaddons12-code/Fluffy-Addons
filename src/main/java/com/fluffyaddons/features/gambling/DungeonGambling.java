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
 * Dungeon Gambling: opening an Obsidian or Bedrock chest (in the run or at Croesus) first plays a case-opening style
 * spin through the floor's possible drops, landing on the best item that is really in the chest.
 */
public final class DungeonGambling extends Feature {
   public static final DungeonGambling INSTANCE = new DungeonGambling();
   private static final String ID = "dungeongambling";
   private static final int SCALE = 4;
   private static final int CARD_W = 24, CARD_H = 18;
   private static final int COUNT = 50, WINNER = COUNT - 10, GAP = 5;
   private static final int FULL_W = CARD_W * SCALE + GAP, FULL_H = CARD_H * SCALE;
   private static final Map<String, String> CROESUS = Map.ofEntries(
      Map.entry("Catacombs - Floor I", "F1"), Map.entry("Catacombs - Floor II", "F2"), Map.entry("Catacombs - Floor III", "F3"),
      Map.entry("Catacombs - Floor IV", "F4"), Map.entry("Catacombs - Floor V", "F5"), Map.entry("Catacombs - Floor VI", "F6"),
      Map.entry("Catacombs - Floor VII", "F7"), Map.entry("Master Catacombs - Floor I", "M1"), Map.entry("Master Catacombs - Floor II", "M2"),
      Map.entry("Master Catacombs - Floor III", "M3"), Map.entry("Master Catacombs - Floor IV", "M4"), Map.entry("Master Catacombs - Floor V", "M5"),
      Map.entry("Master Catacombs - Floor VI", "M6"), Map.entry("Master Catacombs - Floor VII", "M7"));

   private final List<ItemStack> items = new ArrayList<>();
   private int menu = -1;
   private long start;
   private int offset;
   private int lastSound;
   private boolean running;

   private DungeonGambling() {
      super(ID, "Dungeon Gambling", "Plays a spin animation through the floor's drops when you open an Obsidian or Bedrock chest", Category.GAMBLING, false);
   }

   @Override
   public String icon() {
      return "♦";
   }

   private static String chestType(String title) {
      String t = title.trim();
      if (t.startsWith("Obsidian")) return "obsidian";
      if (t.startsWith("Bedrock")) return "bedrock";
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
      String floor = floorFromMenu(s);
      if (floor == null) return;
      List<GamblingData.Weighted> pool = GamblingData.dungeon(floor, type);
      this.menu = id;
      if (pool == null || pool.isEmpty()) return;
      this.items.clear();
      for (int i = 0; i < COUNT; i++) this.items.add(GamblingData.stack(GamblingData.random(pool)));
      if (winner != null) this.items.set(WINNER, winner.copy());
      ThreadLocalRandom r = ThreadLocalRandom.current();
      this.offset = (4 * SCALE + r.nextInt(4 * SCALE)) * (r.nextBoolean() ? 1 : -1);
      this.start = System.currentTimeMillis();
      this.lastSound = 0;
      this.running = true;
   }

   private void stop() {
      this.running = false;
      this.items.clear();
   }

   private static float ease(float t) {
      return t < 0.5F ? (float) (1 - Math.sqrt(1 - Math.pow(2 * t, 2))) / 2F : (float) (Math.sqrt(1 - Math.pow(-2 * t + 2, 2)) + 1) / 2F;
   }

   private static int rarityColor(ItemStack st) {
      TextColor c = st.getHoverName().getStyle().getColor();
      if (c == null && !st.getHoverName().getSiblings().isEmpty()) c = st.getHoverName().getSiblings().get(0).getStyle().getColor();
      return 0xFF000000 | (c == null ? 0xFFFFFF : c.getValue());
   }

   private boolean draw(AbstractContainerScreen<?> s, GuiGraphicsExtractor g) {
      if (!this.running || s.getMenu().containerId != this.menu || this.items.isEmpty()) return false;
      int w = g.guiWidth(), h = g.guiHeight();
      float raw = (System.currentTimeMillis() - this.start) / (float) (Opts.n(ID, "time", 5) * 1000.0);
      float progress = Mth.clamp(raw + 0.25F, 0F, 1F);
      if (progress >= 0.96F && raw >= 1F) {
         this.stop();
         return false;
      }
      float end = WINNER * FULL_W * ease(progress);
      int idx = (int) end / FULL_W;
      if (idx > this.lastSound) {
         this.lastSound = idx;
         Minecraft.getInstance().getSoundManager().play(SimpleSoundInstance.forUI(SoundEvents.ITEM_PICKUP, 2.0F, 0.6F));
      }
      g.fill(0, 0, w, h, 0xC0000000);
      float baseX = w / 2F - end - (8 * SCALE + this.offset);
      int baseY = (h - FULL_H) / 2;
      for (int i = 0; i < this.items.size(); i++) {
         float x = baseX + i * FULL_W;
         if (x + FULL_W < 0 || x > w) continue;
         ItemStack st = this.items.get(i);
         int col = rarityColor(st);
         g.pose().pushMatrix();
         g.pose().translate(x, baseY);
         g.pose().scale(SCALE, SCALE);
         g.fillGradient(0, 0, CARD_W, CARD_H - 1, 0x80303030, (col & 0xFFFFFF) | 0x60000000);
         g.fill(0, CARD_H - 1, CARD_W, CARD_H, col);
         g.item(st, CARD_W / 2 - 8, CARD_H / 2 - 8);
         g.pose().popMatrix();
      }
      g.fill(w / 2 - 1, baseY - 12, w / 2 + 1, baseY + FULL_H + 12, 0xFFFF5555);
      var font = Minecraft.getInstance().font;
      if (progress >= 0.96F) {
         Component name = this.items.get(WINNER).getHoverName();
         float sc = Mth.lerp((progress - 0.96F) / 0.04F, 1F, 3F);
         g.pose().pushMatrix();
         g.pose().translate(w / 2F, h * 0.2F);
         g.pose().scale(sc, sc);
         g.text(font, name, -font.width(name) / 2, 0, 0xFFFFFFFF, true);
         g.pose().popMatrix();
      }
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
      ContainerHooks.CLICKS.add((s, e) -> this.running && s.getMenu().containerId == this.menu);
      ContainerHooks.KEYS.add((s, e) -> {
         if (!this.running || s.getMenu().containerId != this.menu) return false;
         if (e.key() == GLFW.GLFW_KEY_ESCAPE) {
            // Skip the spin: jump straight to the winner reveal (last ~0.6s); a second Esc closes the chest.
            double total = Opts.n(ID, "time", 5) * 1000.0;
            long reveal = this.start + (long) (total * 0.71);
            if (System.currentTimeMillis() < reveal) {
               this.start = System.currentTimeMillis() - (long) (total * 0.71);
               this.lastSound = WINNER;
               return true;
            }
            this.stop();
            return false;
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

   @Override
   public Screen createSettingsScreen(Screen parent) {
      return new OptsScreen(parent, this, s -> s
         .toggle("croesus", "Also at Croesus (hides chest contents)", true)
         .slider("time", "Spin time", 1, 10, 1, 5, v -> (int) v + "s"));
   }
}
