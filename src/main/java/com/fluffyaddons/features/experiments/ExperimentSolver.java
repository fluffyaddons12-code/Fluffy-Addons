package com.fluffyaddons.features.experiments;

import com.fluffyaddons.core.Category;
import com.fluffyaddons.core.Feature;
import com.fluffyaddons.core.JsonConfig;
import com.fluffyaddons.core.ui.FluffyScreen;
import com.fluffyaddons.core.util.ContainerHooks;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import net.fabricmc.fabric.api.client.event.lifecycle.v1.ClientTickEvents;
import net.minecraft.client.Minecraft;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.client.gui.screens.inventory.AbstractContainerScreen;
import net.minecraft.world.inventory.Slot;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.DyeItem;
import net.minecraft.world.item.Items;
import net.minecraft.world.item.component.ItemLore;
import net.minecraft.core.component.DataComponents;
import net.minecraft.network.chat.Component;

/**
 * Experimentation Table solvers: Chronomatron (remembers the flashed order), Ultrasequencer (remembers the numbered
 * order) and Superpairs (remembers every revealed item and marks pairs).
 */
public final class ExperimentSolver extends Feature {
   private static final java.util.regex.Pattern RX_FMT = java.util.regex.Pattern.compile("\\u00a7.");
   public static final ExperimentSolver INSTANCE = new ExperimentSolver();
   private enum Game { NONE, CHRONO, ULTRA, PAIRS }

   // Solving mechanism adapted from FishModDungeons' ExperimentSolver (Redfish247, CC0-1.0).
   private Game game = Game.NONE;
   private String lastTitle = "";
   private boolean remember = true;
   /** Last seen item per slot, to react only to slots that changed. */
   private final Map<Integer, ItemStack> prev = new HashMap<>();
   /** Chronomatron: each flash as the group of slots that lit up (a colour fills a whole column). */
   private final List<List<Integer>> chrono = new ArrayList<>();
   /** Ultrasequencer: (number, slot), sorted by number when the clock appears. */
   private final List<int[]> ultra = new ArrayList<>();
   private final Map<Integer, ItemStack> pairsSeen = new LinkedHashMap<>();
   private int lastRevealed = -1;
   private final Map<Integer, Integer> pairColor = new HashMap<>();
   private int rounds;
   private int announced;

   private static final int FIRST = 0xB000FF00;
   private static final int SECOND = 0x90FFFF00;
   private static final int MATCHED = 0x8000FF00;
   private static final int MATCH = 0x80FFFF00;
   private static final int POWERUP = 0x80FF00FF;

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
      public boolean pairsPanel = true;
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
            this.rows.add(new Toggle("Show Collected / Found panel", () -> c.pairsPanel, v -> c.pairsPanel = v));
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

   private boolean on(Game g) {
      Config c = c();
      return switch (g) {
         case CHRONO -> c.chronomatron;
         case ULTRA -> c.ultrasequencer;
         case PAIRS -> c.superpairs;
         default -> false;
      };
   }

   private static String id(ItemStack s) {
      return BuiltInRegistries.ITEM.getKey(s.getItem()).getPath();
   }

   private static boolean top(Slot slot) {
      return slot.container != Minecraft.getInstance().player.getInventory();
   }

   private static boolean isTerracotta(ItemStack s) { return id(s).endsWith("terracotta"); }
   private static boolean isGlass(ItemStack s) { return id(s).endsWith("stained_glass"); }
   private static boolean isPane(ItemStack s) { return id(s).endsWith("stained_glass_pane"); }

   private static boolean isStatus(ItemStack st) {
      return st.is(Items.CLOCK) || st.is(Items.BOOKSHELF) || st.is(Items.CAULDRON)
         || (st.is(Items.GLOWSTONE) && !st.getHoverName().getString().equals("Enchanted Book"));
   }

   private static boolean isDye(ItemStack st) {
      return st.getItem() instanceof DyeItem || st.is(Items.INK_SAC) || st.is(Items.BONE_MEAL) || st.is(Items.LAPIS_LAZULI) || st.is(Items.COCOA_BEANS);
   }

   private static boolean isPowerup(ItemStack st) {
      ItemLore lore = st.get(DataComponents.LORE);
      if (lore == null) return false;
      for (var l : lore.lines()) if (l.getString().toLowerCase().contains("powerup")) return true;
      return false;
   }

   private static boolean same(ItemStack a, ItemStack b) {
      return a.getItem() == b.getItem() && a.getHoverName().getString().equals(b.getHoverName().getString()) && a.getCount() == b.getCount()
         && java.util.Objects.equals(a.get(DataComponents.PROFILE), b.get(DataComponents.PROFILE));
   }

   private boolean active() {
      return this.isEnabled() && this.game != Game.NONE && this.on(this.game);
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
         if (!this.active() || (this.game == Game.CHRONO ? this.chronoShowing : this.remember)) return false;
         Slot h = ContainerHooks.hovered(screen);
         if (h == null || !top(h) || h.index >= 45) return false;
         if (this.game == Game.PAIRS) return false;
         Boolean right = this.isRight(h.index);
         if (right != null && !right && c().blockWrongClicks && !overrideHeld()) return true;
         this.onSlotClicked(h.index);
         return false;
      });
      net.fabricmc.fabric.api.client.screen.v1.ScreenEvents.AFTER_INIT.register((mc, screen, w, h) -> {
         if (screen instanceof AbstractContainerScreen<?> acs) {
            net.fabricmc.fabric.api.client.screen.v1.ScreenEvents.afterExtract(screen).register((sc, g, mx, my, pt) -> {
               this.drawOverlay(acs, g);
               this.drawPanel(acs, g);
            });
         }
      });
      ContainerHooks.SLOT_POST.add((screen, g, slot) -> {
         if (!this.active() || !top(slot) || this.game == Game.PAIRS) return;
         int hc = this.colorFor(slot.index);
         if (hc != 0) g.fill(slot.x, slot.y, slot.x + 16, slot.y + 16, hc);
      });
   }

   /** Drawn in a later layer than the slot items, so it covers the glass / dye underneath. */
   private void drawOverlay(AbstractContainerScreen<?> s, net.minecraft.client.gui.GuiGraphicsExtractor g) {
      if (!this.active()) return;
      Config c = c();
      var font = Minecraft.getInstance().font;
      int ox = ContainerHooks.left(s), oy = ContainerHooks.top(s);
      g.nextStratum();
      for (Slot slot : s.getMenu().slots) {
         if (!top(slot)) continue;
         int x = ox + slot.x, y = oy + slot.y;
         if (this.game == Game.PAIRS) {
            ItemStack seen = this.pairsSeen.get(slot.index);
            boolean hidden = isGlass(slot.getItem()) || isPane(slot.getItem());
            if (seen != null && c.pairsShowItems && hidden) {
               g.fill(x, y, x + 16, y + 16, 0xFF101018);
               g.item(seen, x, y);
               if (c.pairsNames) {
                  String n = RX_FMT.matcher(seen.getHoverName().getString()).replaceAll("").trim();
                  if (n.length() > 12) n = n.substring(0, 12);
                  g.pose().pushMatrix();
                  g.pose().translate(x + 1, y + 12);
                  g.pose().scale(0.5f, 0.5f);
                  g.text(font, n, 0, 0, 0xFFFFFFFF, true);
                  g.pose().popMatrix();
               }
            }
            int pc = this.pairColor.getOrDefault(slot.index, 0);
            if (pc != 0) outline(g, x, y, pc | 0xFF000000);
            continue;
         }
         int hc = this.colorFor(slot.index);
         if (hc != 0) {
            outline(g, x, y, hc | 0xFF000000);
            outline(g, x + 1, y + 1, 14, hc | 0xFF000000);
         }
         if (this.game == Game.ULTRA && !this.remember && c.ultraNumbers) {
            for (int[] u : this.ultra) {
               if (u[1] != slot.index) continue;
               // whole square tinted (next = green, after = yellow, rest = blue), number on a small dark plate on top
               String t = String.valueOf(u[0]);
               boolean first = this.ultra.get(0) == u, second = this.ultra.size() > 1 && this.ultra.get(1) == u;
               int tint = first ? 0xFF22CC22 : second ? 0xFFDDCC22 : 0xFF3366DD;
               g.fill(x, y, x + 16, y + 16, (tint & 0x00FFFFFF) | 0xD0000000);
               outline(g, x, y, tint);
               g.fill(x + 3, y + 3, x + 13, y + 13, 0xB0000000);
               g.pose().pushMatrix();
               g.pose().translate(x + 8, y + 4);
               float sc = t.length() > 1 ? 1.0f : 1.4f;
               g.pose().scale(sc, sc);
               int col = 0xFFFFFFFF;
               g.text(font, t, -font.width(t) / 2, 0, col, true);
               g.pose().popMatrix();
            }
         }
      }
   }

   private static void outline(net.minecraft.client.gui.GuiGraphicsExtractor g, int x, int y, int c) {
      g.fill(x, y, x + 16, y + 1, c);
      g.fill(x, y + 15, x + 16, y + 16, c);
      g.fill(x, y + 1, x + 1, y + 15, c);
      g.fill(x + 15, y + 1, x + 16, y + 15, c);
   }

   private static void outline(net.minecraft.client.gui.GuiGraphicsExtractor g, int x, int y, int size, int c) {
      g.fill(x, y, x + size, y + 1, c);
      g.fill(x, y + size - 1, x + size, y + size, c);
      g.fill(x, y + 1, x + 1, y + size - 1, c);
      g.fill(x + size - 1, y + 1, x + size, y + size - 1, c);
   }

   /** Popout beside the Superpairs menu: collected pairs and single items found so far. */
   private void drawPanel(AbstractContainerScreen<?> s, net.minecraft.client.gui.GuiGraphicsExtractor g) {
      if (!this.active() || this.game != Game.PAIRS || !c().pairsPanel) return;
      Map<String, Integer> collected = new LinkedHashMap<>();
      Map<String, Integer> singles = new LinkedHashMap<>();
      for (Map.Entry<Integer, ItemStack> e : this.pairsSeen.entrySet()) {
         String n = RX_FMT.matcher(e.getValue().getHoverName().getString()).replaceAll("").trim();
         int pc = this.pairColor.getOrDefault(e.getKey(), 0);
         if (pc == MATCHED) collected.merge(n, 1, Integer::sum);
         else if (pc != MATCH) singles.merge(n, 1, Integer::sum);
      }
      var font = Minecraft.getInstance().font;
      List<String> lines = new ArrayList<>();
      lines.add("\u00a7a\u00a7lCollected");
      if (collected.isEmpty()) lines.add("\u00a78  none yet");
      collected.forEach((n, k) -> lines.add("\u00a77  " + n + (k > 2 ? " \u00a78x" + k / 2 : "")));
      lines.add("");
      lines.add("\u00a7e\u00a7lFound (singular)");
      if (singles.isEmpty()) lines.add("\u00a78  none yet");
      singles.forEach((n, k) -> lines.add("\u00a77  " + n + (k > 1 ? " \u00a78x" + k : "")));
      int w = 0;
      for (String l : lines) w = Math.max(w, font.width(l));
      int x = ContainerHooks.left(s) + s.imageWidth + 6, y = ContainerHooks.top(s);
      if (x + w + 12 > s.width) x = Math.max(2, ContainerHooks.left(s) - w - 18);
      int h = lines.size() * 10 + 8;
      g.fill(x, y, x + w + 12, y + h, 0xD0101018);
      g.fill(x, y, x + 2, y + h, 0xFFAA55FF);
      for (int i = 0; i < lines.size(); i++) g.text(font, lines.get(i), x + 7, y + 5 + i * 10, 0xFFFFFFFF, true);
   }

   /** null = no solution known, else whether this slot is the next correct one. */
   private Boolean isRight(int idx) {
      if (this.game == Game.CHRONO) return this.chrono.isEmpty() ? null : this.chrono.get(0).contains(idx);
      if (this.game == Game.ULTRA) return this.ultra.isEmpty() ? null : this.ultra.get(0)[1] == idx;
      return null;
   }

   private void onSlotClicked(int idx) {
      if (this.game == Game.CHRONO && !this.chrono.isEmpty() && this.chrono.get(0).contains(idx)) this.chrono.remove(0);
      if (this.game == Game.ULTRA && !this.ultra.isEmpty() && this.ultra.get(0)[1] == idx) this.ultra.remove(0);
   }

   private static boolean overrideHeld() {
      int k = c().overrideKey;
      return k > 0 && com.mojang.blaze3d.platform.InputConstants.isKeyDown(k);
   }

   private void roundDone() {
      this.rounds++;
      int max = this.game == Game.CHRONO ? c().chronoMaxRound : c().ultraMaxRound;
      if (!c().maxClicksMessage || this.rounds < max || this.announced >= max) return;
      this.announced = max;
      String name = this.game == Game.CHRONO ? "Chronomatron" : "Ultrasequencer";
      var p = Minecraft.getInstance().player;
      if (p != null) p.sendSystemMessage(Component.literal("\u00a7d[Fluffy-Addons] \u00a7a" + name + ": max clicks reached (round " + this.rounds + "), you can leave now!"));
      Minecraft.getInstance().getSoundManager().play(net.minecraft.client.resources.sounds.SimpleSoundInstance.forUI(net.minecraft.sounds.SoundEvents.PLAYER_LEVELUP, 1.0f));
   }

   /** Full order of flashes known so far (kept across rounds), and this round's flashes while they are shown. */
   private final List<List<Integer>> chronoSeq = new ArrayList<>();
   private final List<List<Integer>> chronoShown = new ArrayList<>();
   private final java.util.Set<Integer> chronoLitPrev = new java.util.HashSet<>();
   private boolean chronoShowing;
   private int chronoDark;

   /**
    * Chronomatron, read from the whole board each tick: while the status item is glowstone the game is showing
    * the order. A flash starts when the board goes from nothing lit to something lit (terracotta / glint), so the
    * same colour twice in a row counts twice, and slots of one colour lighting over several ticks stay one flash.
    */
   private void chronoScan(AbstractContainerScreen<?> screen) {
      boolean glow = false, clock = false;
      java.util.Set<Integer> lit = new java.util.HashSet<>();
      for (Slot s : screen.getMenu().slots) {
         if (!top(s)) continue;
         ItemStack st = s.getItem();
         if (st.is(Items.GLOWSTONE)) glow = true;
         else if (st.is(Items.CLOCK)) clock = true;
         else if (s.index < 45 && (isTerracotta(st) || (st.hasFoil() && !isGlass(st) && !isPane(st)))) lit.add(s.index);
      }
      // a flash lights one colour: add every board slot of that colour, so the whole colour gets highlighted
      if (!lit.isEmpty()) {
         java.util.Set<String> cols = new java.util.HashSet<>();
         for (Slot s : screen.getMenu().slots) {
            if (!lit.contains(s.index)) continue;
            String id = id(s.getItem());
            int u = id.indexOf("_terracotta");
            if (u > 0) cols.add(id.substring(0, u));
         }
         for (Slot s : screen.getMenu().slots) {
            if (!top(s) || s.index >= 45) continue;
            String id = id(s.getItem());
            for (String col : cols) if (id.equals(col + "_stained_glass") || id.equals(col + "_terracotta")) lit.add(s.index);
         }
      }
      // anything but the timer clock counts as showing, so round 1 is caught even if its status item differs
      boolean showing = !clock;
      if (showing && !this.chronoShowing) {
         this.chronoShown.clear();
         this.chronoLitPrev.clear();
         this.chronoDark = 99;
      }
      if (showing) {
         if (!lit.isEmpty()) {
            boolean sameFlash = !this.chronoShown.isEmpty() && (!this.chronoLitPrev.isEmpty()
               // a 1-tick gap in the same colour is a redraw, not a new flash
               || (this.chronoDark < 2 && !java.util.Collections.disjoint(this.chronoShown.get(this.chronoShown.size() - 1), lit)));
            if (sameFlash) {
               List<Integer> last = this.chronoShown.get(this.chronoShown.size() - 1);
               for (int i : lit) if (!last.contains(i)) last.add(i);
            } else {
               this.chronoShown.add(new ArrayList<>(lit));
            }
            this.chronoDark = 0;
         } else {
            this.chronoDark++;
         }
         this.chronoLitPrev.clear();
         this.chronoLitPrev.addAll(lit);
      } else if (this.chronoShowing && !this.chronoShown.isEmpty()) {
         // Round shown: Hypixel replays the whole order, but if only the new flash was shown, append it.
         if (this.chronoShown.size() > this.chronoSeq.size()) {
            this.chronoSeq.clear();
            this.chronoSeq.addAll(this.chronoShown);
         } else {
            this.chronoSeq.addAll(this.chronoShown);
         }
         this.chrono.clear();
         for (List<Integer> g : this.chronoSeq) this.chrono.add(new ArrayList<>(g));
      }
      this.chronoShowing = showing;
   }

   private void reset() {
      this.chronoSeq.clear();
      this.chronoShown.clear();
      this.chronoLitPrev.clear();
      this.chronoShowing = false;
      this.remember = true;
      this.prev.clear();
      this.chrono.clear();
      this.ultra.clear();
      this.pairsSeen.clear();
      this.lastRevealed = -1;
      this.pairColor.clear();
      this.rounds = 0;
      this.announced = 0;
   }

   private void tick(Minecraft mc) {
      AbstractContainerScreen<?> screen = mc.gui.screen() instanceof AbstractContainerScreen<?> s ? s : null;
      String title = screen == null ? "" : RX_FMT.matcher(screen.getTitle().getString()).replaceAll("");
      if (!title.equals(this.lastTitle)) {
         this.lastTitle = title;
         this.reset();
         if (title.startsWith("Chronomatron (")) this.game = Game.CHRONO;
         else if (title.startsWith("Ultrasequencer (")) this.game = Game.ULTRA;
         else if (title.startsWith("Superpairs (")) this.game = Game.PAIRS;
         else this.game = Game.NONE;
      }
      if (screen == null || !this.active()) return;
      // Status slots (glowstone/clock) sit below the board, so handle them first: otherwise a round start
      // seen in the same tick as the first flash would wipe that flash.
      List<Slot> changed = new ArrayList<>();
      for (Slot slot : screen.getMenu().slots) {
         if (!top(slot)) continue;
         ItemStack st = slot.getItem();
         ItemStack old = this.prev.get(slot.index);
         if (old != null && ItemStack.matches(old, st)) continue;
         this.prev.put(slot.index, st.copy());
         if (st.is(Items.GLOWSTONE) || st.is(Items.CLOCK)) changed.add(0, slot);
         else changed.add(slot);
      }
      for (Slot slot : changed) this.onUpdate(screen, slot, slot.getItem());
      if (this.game == Game.CHRONO) this.chronoScan(screen);
   }

   private void onUpdate(AbstractContainerScreen<?> screen, Slot slot, ItemStack st) {
      if (!this.remember && st.is(Items.GLOWSTONE)) {
         this.remember = true;
         // Hypixel replays the whole sequence every round: start fresh, or a leftover group blocks the highlight.
      }
      if (this.remember && st.is(Items.CLOCK)) {
         this.remember = false;
         if (this.game != Game.PAIRS) this.roundDone();
      }
      switch (this.game) {
         case CHRONO -> {
            // handled by chronoScan, which looks at the whole board every tick
         }
         case ULTRA -> {
            if (st.is(Items.CLOCK)) {
               this.ultra.sort((x, y) -> Integer.compare(x[0], y[0]));
            } else if (st.is(Items.GLOWSTONE)) {
               this.ultra.clear();
               for (Slot s : screen.getMenu().slots) {
                  if (top(s) && isDye(s.getItem())) this.ultra.add(new int[] {s.getItem().getCount(), s.index});
               }
            }
         }
         case PAIRS -> {
            if (isStatus(st)) return;
            if (isPowerup(st)) {
               if (c().pairsHighlightPowerups) this.pairColor.put(slot.index, POWERUP);
               return;
            }
            if (isGlass(st) || isPane(st) || st.isEmpty()) return;
            ItemStack last = this.pairsSeen.get(this.lastRevealed);
            boolean hl = c().pairsHighlightMatches;
            if (this.lastRevealed != slot.index && last != null && same(st, last) && hl) {
               this.pairColor.put(slot.index, MATCHED);
               this.pairColor.put(this.lastRevealed, MATCHED);
            }
            for (Map.Entry<Integer, ItemStack> e : this.pairsSeen.entrySet()) {
               if (hl && !this.pairColor.containsKey(slot.index) && e.getKey() != slot.index && same(st, e.getValue())) {
                  this.pairColor.put(slot.index, MATCH);
                  this.pairColor.put(e.getKey(), MATCH);
               }
            }
            this.pairsSeen.put(slot.index, st.copy());
            this.lastRevealed = slot.index;
         }
         default -> {
         }
      }
   }

   private int colorFor(int idx) {
      boolean next2 = c().chronoShowNext;
      return switch (this.game) {
         case CHRONO -> this.chronoShowing ? 0
            : !this.chrono.isEmpty() && this.chrono.get(0).contains(idx) ? FIRST
            : next2 && this.chrono.size() > 1 && this.chrono.get(1).contains(idx) ? SECOND : 0;
         case ULTRA -> this.remember ? 0
            : !this.ultra.isEmpty() && this.ultra.get(0)[1] == idx ? FIRST
            : this.ultra.size() > 1 && this.ultra.get(1)[1] == idx ? SECOND : 0;
         case PAIRS -> this.pairColor.getOrDefault(idx, 0);
         default -> 0;
      };
   }
}
