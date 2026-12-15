package com.fluffyaddons.features.experiments;

import com.fluffyaddons.core.Category;
import com.fluffyaddons.core.Feature;
import com.fluffyaddons.core.JsonConfig;
import com.fluffyaddons.core.ui.FluffyScreen;
import com.fluffyaddons.core.util.ContainerHooks;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import net.fabricmc.fabric.api.client.event.lifecycle.v1.ClientTickEvents;
import net.minecraft.client.Minecraft;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.client.gui.screens.inventory.AbstractContainerScreen;
import net.minecraft.world.inventory.Slot;
import net.minecraft.world.item.ItemStack;

/**
 * Experimentation Table solvers: Chronomatron (remembers the flashed order), Ultrasequencer (remembers the numbered
 * order) and Superpairs (remembers every revealed item and marks pairs).
 */
public final class ExperimentSolver extends Feature {
   public static final ExperimentSolver INSTANCE = new ExperimentSolver();
   private enum Game { NONE, CHRONO, ULTRA, PAIRS }

   private Game game = Game.NONE;
   /** Chronomatron: colour of each flash, in order. */
   private final List<String> order = new ArrayList<>();
   /** Ultrasequencer: number -> slot. */
   private final Map<Integer, Integer> ultra = new HashMap<>();
   private String lastLit = "";
   private int seen;
   private boolean showing;
   private int clicks;
   /** Superpairs: slot -> revealed item. */
   private final Map<Integer, ItemStack> pairs = new HashMap<>();
   private final Map<Integer, Boolean> claimed = new HashMap<>();

   private ExperimentSolver() {
      super("experimentsolver", "Experiment Solvers", "Solves Chronomatron, Ultrasequencer and Superpairs at the Experimentation Table", Category.MISC, false);
   }

   public static final class Config {
      private static Config instance;
      public boolean chronomatron = true;
      public boolean chronoShowNext = true;
      public boolean ultrasequencer = true;
      public boolean ultraNumbers = true;
      public boolean superpairs = true;
      public boolean pairsShowItems = true;
      public boolean pairsHighlightMatches = true;
      public boolean pairsHighlightPowerups = true;
      public boolean pairsNames = true;
      public boolean blockWrongClicks = true;
      public int overrideKey = 341;
      public boolean maxClicksMessage = true;
      public int chronoMaxRound = 12;
      public int ultraMaxRound = 9;

      public static Config get() {
         if (instance == null) instance = JsonConfig.load("experimentsolver", Config.class, Config::new);
         return instance;
      }

      public void save() {
         JsonConfig.save("experimentsolver", this);
      }
   }

   private static Config c() {
      return Config.get();
   }

   @Override
   public String icon() {
      return "\u270e";
   }

   @Override
   public int iconColor() {
      return 0xFF55FFFF;
   }

   @Override
   public Screen createSettingsScreen(Screen parent) {
      return new FluffyScreen("Experiment Solvers", parent) {
         @Override
         protected void buildRows() {
            Config c = c();
            this.rows.add(new Toggle("Enabled", INSTANCE::isEnabled, INSTANCE::setEnabled));
            this.rows.add(new Header("Chronomatron"));
            this.rows.add(new Toggle("Solve Chronomatron", () -> c.chronomatron, v -> c.chronomatron = v));
            this.rows.add(new Toggle("Show the colour after next", () -> c.chronoShowNext, v -> c.chronoShowNext = v));
            this.rows.add(new Header("Ultrasequencer"));
            this.rows.add(new Toggle("Solve Ultrasequencer", () -> c.ultrasequencer, v -> c.ultrasequencer = v));
            this.rows.add(new Toggle("Show numbers on slots", () -> c.ultraNumbers, v -> c.ultraNumbers = v));
            this.rows.add(new Header("Superpairs"));
            this.rows.add(new Toggle("Solve Superpairs", () -> c.superpairs, v -> c.superpairs = v));
            this.rows.add(new Toggle("Show hidden items", () -> c.pairsShowItems, v -> c.pairsShowItems = v));
            this.rows.add(new Toggle("Show item names", () -> c.pairsNames, v -> c.pairsNames = v));
            this.rows.add(new Toggle("Highlight matching pairs", () -> c.pairsHighlightMatches, v -> c.pairsHighlightMatches = v));
            this.rows.add(new Toggle("Highlight power-ups", () -> c.pairsHighlightPowerups, v -> c.pairsHighlightPowerups = v));
            this.rows.add(new Header("General"));
            this.rows.add(new Toggle("Block wrong clicks", () -> c.blockWrongClicks, v -> c.blockWrongClicks = v));
            this.rows.add(new KeyCapture("  Hold to allow any click", () -> c.overrideKey, v -> c.overrideKey = v));
            this.rows.add(new Toggle("Message at max clicks", () -> c.maxClicksMessage, v -> c.maxClicksMessage = v));
            this.rows.add(new Slider("  Chronomatron max round", 1, 20, 1, () -> c.chronoMaxRound, v -> c.chronoMaxRound = (int) v, v -> String.valueOf((int) v)));
            this.rows.add(new Slider("  Ultrasequencer max round", 1, 20, 1, () -> c.ultraMaxRound, v -> c.ultraMaxRound = (int) v, v -> String.valueOf((int) v)));
         }

         @Override
         protected void save() {
            c().save();
         }
      };
   }

   private static Game gameOf(String title) {
      if (title.startsWith("Chronomatron (")) return Game.CHRONO;
      if (title.startsWith("Ultrasequencer (")) return Game.ULTRA;
      if (title.startsWith("Superpairs (")) return Game.PAIRS;
      return Game.NONE;
   }

   private boolean on(Game g) {
      Config c = c();
      return switch (g) {
         case CHRONO -> c.chronomatron;
         case ULTRA -> c.ultrasequencer;
         case PAIRS -> c.superpairs;
         default -> false;
      };
   }

   /** The game shows its pattern while slot 49 is glowstone ("Remember the pattern!"); a clock means it's your turn. */
   private static boolean remembering(AbstractContainerScreen<?> s) {
      var slots = s.getMenu().slots;
      if (slots.size() <= 49) return false;
      ItemStack st = slots.get(49).getItem();
      return id(st).contains("glowstone") || st.getHoverName().getString().contains("Remember");
   }

   private static String id(ItemStack s) {
      return BuiltInRegistries.ITEM.getKey(s.getItem()).getPath();
   }

   /** Colour part of a glass/terracotta/dye id ("red_stained_glass" -> "red"). */
   private static String colour(ItemStack s) {
      String p = id(s);
      for (String suf : new String[] {"_stained_glass_pane", "_stained_glass", "_terracotta", "_dye", "_wool", "_concrete"}) {
         if (p.endsWith(suf)) return p.substring(0, p.length() - suf.length());
      }
      return p;
   }

   private static boolean top(Slot slot) {
      return slot.container != Minecraft.getInstance().player.getInventory();
   }

   private static boolean board(Slot slot) {
      return top(slot) && slot.index < 45;
   }

   @Override
   public void init() {
      ClientTickEvents.END_CLIENT_TICK.register(mc -> {
         try {
            this.tick(mc);
         } catch (Throwable ignored) {
         }
      });
      ContainerHooks.CLICKS.add((screen, e) -> {
         if (!this.isEnabled() || this.game == Game.NONE || !this.on(this.game)) return false;
         Slot h = ContainerHooks.hovered(screen);
         if (h == null || !board(h) || this.showing) return false;
         if (this.game == Game.PAIRS) return false;
         Integer want = this.expectedSlotOk(h);
         if (want != null && want == 0 && c().blockWrongClicks && !overrideHeld()) return true;
         this.clicks++;
         return false;
      });
      ContainerHooks.SLOT_POST.add((screen, g, slot) -> {
         if (!this.isEnabled() || this.game == Game.NONE || !this.on(this.game) || !board(slot)) return;
         Config c = c();
         int i = slot.index;
         if (this.game == Game.CHRONO && !this.showing && this.clicks < this.order.size()) {
            String col = colour(slot.getItem());
            if (!slot.hasItem() || id(slot.getItem()).contains("pane")) return;
            if (col.equals(this.order.get(this.clicks))) g.fill(slot.x, slot.y, slot.x + 16, slot.y + 16, 0x9055FF55);
            else if (c.chronoShowNext && this.clicks + 1 < this.order.size() && col.equals(this.order.get(this.clicks + 1))) g.fill(slot.x, slot.y, slot.x + 16, slot.y + 16, 0x60FFFF55);
         } else if (this.game == Game.ULTRA && !this.showing) {
            for (Map.Entry<Integer, Integer> e : this.ultra.entrySet()) {
               if (e.getValue() == i) {
                  int n = e.getKey();
                  if (n == this.clicks + 1) g.fill(slot.x, slot.y, slot.x + 16, slot.y + 16, 0x9055FF55);
                  else if (n == this.clicks + 2) g.fill(slot.x, slot.y, slot.x + 16, slot.y + 16, 0x50FFFF55);
                  if (c.ultraNumbers && n > this.clicks) g.text(Minecraft.getInstance().font, String.valueOf(n), slot.x + 1, slot.y + 1, 0xFFFFFFFF, true);
               }
            }
         } else if (this.game == Game.PAIRS) {
            ItemStack known = this.pairs.get(i);
            if (known == null || !isHidden(slot.getItem()) || Boolean.TRUE.equals(this.claimed.get(i))) return;
            if (c.pairsShowItems) g.item(known, slot.x, slot.y);
            int col = 0x30000000;
            if (c.pairsHighlightPowerups && isPowerup(known)) col = 0x70AA55FF;
            else if (c.pairsHighlightMatches && this.hasMatch(i)) col = 0x6055FF55;
            g.fill(slot.x, slot.y, slot.x + 16, slot.y + 16, col);
            if (c.pairsNames) {
               String n = short3(known.getHoverName().getString());
               var f = Minecraft.getInstance().font;
               g.pose().pushMatrix();
               g.pose().translate(slot.x + 1, slot.y + 11);
               g.pose().scale(0.5f, 0.5f);
               g.text(f, n, 0, 0, 0xFFFFFFFF, true);
               g.pose().popMatrix();
            }
         }
      });
   }

   /** null = not applicable, 1 = right slot, 0 = wrong slot. */
   private Integer expectedSlotOk(Slot h) {
      if (this.game == Game.CHRONO) {
         if (this.clicks >= this.order.size()) return null;
         return colour(h.getItem()).equals(this.order.get(this.clicks)) ? 1 : 0;
      }
      if (this.game == Game.ULTRA) {
         Integer want = this.ultra.get(this.clicks + 1);
         if (want == null) return null;
         return want == h.index ? 1 : 0;
      }
      return null;
   }

   private static String short3(String name) {
      String n = name.replaceAll("\u00a7.", "").trim();
      return n.length() > 12 ? n.substring(0, 12) : n;
   }

   private static boolean isHidden(ItemStack s) {
      String id = id(s);
      return id.contains("stained_glass") && !id.contains("pane");
   }

   private static boolean isPowerup(ItemStack s) {
      String n = s.getHoverName().getString();
      return n.contains("Instant Find") || n.contains("Gained +") || n.contains("Clicks") || n.contains("Powerup");
   }

   private boolean hasMatch(int slot) {
      ItemStack a = this.pairs.get(slot);
      String an = a.getHoverName().getString();
      for (Map.Entry<Integer, ItemStack> e : this.pairs.entrySet()) {
         if (e.getKey() != slot && e.getValue().getHoverName().getString().equals(an) && e.getValue().getItem() == a.getItem()) return true;
      }
      return false;
   }

   /**
    * The colour flashing right now, or "". A lit slot glows, or switches block type (glass vs terracotta):
    * the block type held by fewer slots is the flashing one.
    */
   private static String litColour(AbstractContainerScreen<?> s) {
      int glass = 0, terra = 0;
      for (Slot slot : s.getMenu().slots) {
         if (!board(slot) || !slot.hasItem()) continue;
         if (slot.getItem().hasFoil()) return colour(slot.getItem());
         String id = id(slot.getItem());
         if (id.endsWith("_stained_glass")) glass++;
         else if (id.endsWith("_terracotta")) terra++;
      }
      if (glass == 0 || terra == 0 || glass == terra) return "";
      String want = glass < terra ? "_stained_glass" : "_terracotta";
      for (Slot slot : s.getMenu().slots) {
         if (board(slot) && slot.hasItem() && id(slot.getItem()).endsWith(want)) return colour(slot.getItem());
      }
      return "";
   }

   private static boolean overrideHeld() {
      int k = c().overrideKey;
      if (k <= 0) return false;
      return com.mojang.blaze3d.platform.InputConstants.isKeyDown(k);
   }

   private int announced;

   private void roundDone(int round, int max, String name) {
      if (!c().maxClicksMessage || round < max || this.announced >= max) return;
      this.announced = max;
      var p = Minecraft.getInstance().player;
      if (p != null) p.sendSystemMessage(net.minecraft.network.chat.Component.literal("\u00a7d[Fluffy-Addons] \u00a7a" + name + ": max clicks reached (round " + round + "), you can leave now!"));
      Minecraft.getInstance().getSoundManager().play(net.minecraft.client.resources.sounds.SimpleSoundInstance.forUI(net.minecraft.sounds.SoundEvents.PLAYER_LEVELUP, 1.0f));
   }

   private void reset() {
      this.announced = 0;
      this.order.clear();
      this.ultra.clear();
      this.pairs.clear();
      this.claimed.clear();
      this.lastLit = "";
      this.seen = 0;
      this.clicks = 0;
      this.showing = false;
   }

   private void tick(Minecraft mc) {
      if (!(mc.gui.screen() instanceof AbstractContainerScreen<?> s) || !this.isEnabled()) {
         if (this.game != Game.NONE) {
            this.game = Game.NONE;
            this.reset();
         }
         return;
      }
      Game g = gameOf(s.getTitle().getString());
      if (g != this.game) {
         this.game = g;
         this.reset();
      }
      if (g == Game.NONE) return;
      boolean remember = remembering(s);
      if (g == Game.CHRONO) {
         if (remember && !this.showing) {
            // a new round: the whole pattern replays, with one new colour at the end
            this.showing = true;
            this.seen = 0;
            this.lastLit = "";
         }
         if (this.showing) {
            // keep reading on the tick the clock appears: the newest flash is often still lit then
            String lit = litColour(s);
            if (!lit.isEmpty() && !lit.equals(this.lastLit)) {
               int pos = this.seen++;
               if (pos >= this.order.size()) this.order.add(lit);
               else this.order.set(pos, lit);
            }
            this.lastLit = lit;
         }
         if (!remember && this.showing) {
            this.showing = false;
            this.clicks = 0;
            // the replay is exactly as long as this round: drop anything left over
            while (this.order.size() > this.seen && this.seen > 0) this.order.remove(this.order.size() - 1);
            this.roundDone(this.order.size(), c().chronoMaxRound, "Chronomatron");
         }
      } else if (g == Game.ULTRA) {
         if (remember) {
            if (!this.showing) this.ultra.clear();
            this.showing = true;
            for (Slot slot : s.getMenu().slots) {
               if (board(slot) && slot.hasItem() && !id(slot.getItem()).contains("glass")) {
                  this.ultra.put(slot.getItem().getCount(), slot.index);
               }
            }
         } else if (this.showing) {
            this.showing = false;
            this.clicks = 0;
            this.roundDone(this.ultra.size(), c().ultraMaxRound, "Ultrasequencer");
         }
      } else {
         for (Slot slot : s.getMenu().slots) {
            if (!board(slot) || !slot.hasItem()) continue;
            ItemStack st = slot.getItem();
            if (isHidden(st) || id(st).contains("glass_pane")) continue;
            ItemStack prev = this.pairs.get(slot.index);
            this.pairs.put(slot.index, st.copy());
            // a revealed item that already matched another revealed one has been claimed
            if (prev != null && this.hasMatch(slot.index)) {
               for (Map.Entry<Integer, ItemStack> e : this.pairs.entrySet()) {
                  if (e.getKey() != slot.index && e.getValue().getItem() == st.getItem()
                     && e.getValue().getHoverName().getString().equals(st.getHoverName().getString())) {
                     Slot other = s.getMenu().slots.get(e.getKey());
                     if (!isHidden(other.getItem())) {
                        this.claimed.put(slot.index, true);
                        this.claimed.put(e.getKey(), true);
                     }
                  }
               }
            }
         }
      }
   }
}
