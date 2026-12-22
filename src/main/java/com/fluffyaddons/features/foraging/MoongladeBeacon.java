package com.fluffyaddons.features.foraging;

import com.fluffyaddons.core.Category;
import com.fluffyaddons.core.Feature;
import com.fluffyaddons.core.opts.Opts;
import com.fluffyaddons.core.opts.OptsScreen;
import com.fluffyaddons.core.util.ContainerHooks;
import com.fluffyaddons.core.util.F7;
import com.fluffyaddons.core.util.ItemData;
import com.fluffyaddons.core.util.PacketHooks;
import com.fluffyaddons.core.util.Skyblock;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;
import java.util.regex.Matcher;
import java.util.regex.Pattern;
import net.fabricmc.fabric.api.client.event.lifecycle.v1.ClientTickEvents;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.client.gui.screens.inventory.AbstractContainerScreen;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.network.protocol.game.ClientboundSoundPacket;
import net.minecraft.world.inventory.ContainerInput;
import net.minecraft.world.inventory.Slot;
import net.minecraft.world.item.ItemStack;

/**
 * Moonglade Beacon Solver: how many clicks the colour, speed and pitch buttons need in Tune Frequency and Upgrade Signal
 * Strength. Menu layout, speeds and pitches follow SkyHanni (LGPL-2.1) and Skyblocker (LGPL-3.0).
 */
public final class MoongladeBeacon extends Feature {
   public static final MoongladeBeacon INSTANCE = new MoongladeBeacon();
   private static final String ID = "moongladebeacon";
   /** The order the colour button goes through. */
   private static final List<String> COLORS = List.of("white", "orange", "magenta", "light_blue", "yellow", "lime", "pink", "cyan", "purple", "blue", "brown", "green", "red");
   /** Ticks between two moves of the pane at speeds 1 to 5. */
   private static final int[] SPEEDS = {52, 42, 32, 22, 12};
   private static final List<String> PITCHES = List.of("low", "normal", "high");
   private static final float[] PITCH = {0.0952381F, 0.7936508F, 1.4920635F};
   private static final Pattern CURRENT = Pattern.compile("Current (color|speed|pitch): ([\\w ]+)");
   private static final String[] NAMES = {"Colour", "Speed", "Pitch"};
   private static final int[] SIZES = {COLORS.size(), SPEEDS.length, PITCHES.size()};

   /** One signal: the pane to match (top row), yours (bottom row) and your three buttons. */
   private static final class Signal {
      final int firstButton;
      /** Colour, speed and pitch; -1 while unknown. */
      final int[] want = {-1, -1, -1};
      final int[] have = {-1, -1, -1};
      int refSlot = -1;
      int ownSlot = -1;
      long refMoved = -1L;
      long ownMoved = -1L;
      final List<Integer> gaps = new ArrayList<>();
      final int[] votes = new int[3];
      int same;

      Signal(int firstButton) {
         this.firstButton = firstButton;
      }

      /** Clicks still needed: positive = left clicks, negative = right clicks. MAX_VALUE while unknown. */
      int clicks(int what) {
         if (this.want[what] < 0 || this.have[what] < 0) return Integer.MAX_VALUE;
         int size = SIZES[what];
         int d = Math.floorMod(this.want[what] - this.have[what], size);
         return d > size / 2 ? d - size : d;
      }
   }

   private AbstractContainerScreen<?> screen;
   private boolean upgrade;
   private Signal[] signals = {};
   private long pitchChanged;
   private final List<long[]> sounds = new ArrayList<>();

   private MoongladeBeacon() {
      super(ID, "Moonglade Beacon Solver", "Shows the clicks each button needs in the Moonglade Beacon's Tune Frequency and Upgrade Signal Strength menus", Category.FORAGING, false);
   }

   @Override
   public String icon() {
      return "♪";
   }

   @Override
   public void init() {
      ClientTickEvents.END_CLIENT_TICK.register(this::onTick);
      PacketHooks.register(p -> {
         if (this.screen != null && p instanceof ClientboundSoundPacket s && s.getSound().value().location().getPath().equals("block.note_block.bass")) {
            for (int i = 0; i < PITCH.length; i++) {
               if (Math.abs(s.getPitch() - PITCH[i]) < 0.01F) this.sounds.add(new long[]{F7.serverTicks(), i});
            }
         }
         return false;
      });
      ContainerHooks.SLOT_POST.add((s, g, slot) -> {
         if (s != this.screen || slot.index >= 54) return;
         int c = this.clicksAt(slot.index);
         if (c == Integer.MAX_VALUE) return;
         if (c == 0) {
            g.fill(slot.x, slot.y, slot.x + 16, slot.y + 16, 0x8055FF55);
            return;
         }
         String t = c > 0 ? "§a" + c : "§b" + c;
         g.text(Minecraft.getInstance().font, t, slot.x + 17 - Minecraft.getInstance().font.width(t), slot.y + 9, 0xFFFFFFFF, true);
      });
      ContainerHooks.OVERLAYS.add((s, g, mx, my) -> {
         if (s != this.screen || !Opts.b(ID, "panel", true)) return;
         List<String> l = new ArrayList<>();
         for (int i = 0; i < this.signals.length; i++) {
            l.add(this.signals.length == 1 ? "§dBeacon Solver" : i == 0 ? "§dSignal" : "§dEnchanted signal");
            for (int w = 0; w < 3; w++) l.add("§7" + NAMES[w] + ": " + describe(this.signals[i], w));
         }
         Forest.sidePanel(g, s, l);
      });
      ContainerHooks.SLOT_INPUTS.add((s, slot, button, input) -> s == this.screen && input == ContainerInput.PICKUP && Opts.b(ID, "block", false)
         && !Minecraft.getInstance().hasControlDown() && this.clicksAt(slot) == 0);
   }

   private static String describe(Signal s, int what) {
      int c = s.clicks(what);
      if (c == Integer.MAX_VALUE) return what == 0 ? "§8..." : what == 1 ? "§8watching..." : "§8listening...";
      if (c == 0) return "§a✔";
      int n = Math.abs(c);
      return (c > 0 ? "§a" + n + " left" : "§b" + n + " right") + (n == 1 ? " click" : " clicks");
   }

   private int clicksAt(int slot) {
      for (Signal s : this.signals) {
         int d = slot - s.firstButton;
         if (d == 0 || d == 2 || d == 4) return s.clicks(d / 2);
      }
      return Integer.MAX_VALUE;
   }

   private void onTick(Minecraft mc) {
      if (!(mc.gui.screen() instanceof AbstractContainerScreen<?> s) || !this.isEnabled()) {
         this.screen = null;
         return;
      }
      if (s != this.screen) {
         String title = Skyblock.strip(s.getTitle().getString());
         boolean up = title.equals("Upgrade Signal Strength");
         if (!up && !title.equals("Tune Frequency") || s.getMenu().slots.size() < 54) {
            this.screen = null;
            return;
         }
         this.screen = s;
         this.upgrade = up;
         // Upgrading shows two signals; the plain one's buttons sit a row higher.
         this.signals = up ? new Signal[]{new Signal(37), new Signal(46)} : new Signal[]{new Signal(46)};
         this.sounds.clear();
         this.pitchChanged = 0L;
      }
      long now = F7.serverTicks();
      for (int i = 0; i < this.signals.length; i++) this.read(s, this.signals[i], i == 1, now);
      this.hear(now);
   }

   private static String pane(ItemStack s) {
      if (s.isEmpty()) return null;
      String id = BuiltInRegistries.ITEM.getKey(s.getItem()).getPath();
      return id.endsWith("_stained_glass_pane") ? id.substring(0, id.length() - 19) : null;
   }

   private int find(AbstractContainerScreen<?> s, int from, boolean enchanted) {
      for (int i = from; i < from + 7; i++) {
         Slot slot = s.getMenu().slots.get(i);
         String c = pane(slot.getItem());
         if (c != null && COLORS.contains(c) && (!this.upgrade || slot.getItem().hasFoil() == enchanted)) return i;
      }
      return -1;
   }

   private void read(AbstractContainerScreen<?> s, Signal sig, boolean enchanted, long now) {
      int ref = this.find(s, 10, enchanted);
      if (ref >= 0) {
         sig.want[0] = COLORS.indexOf(pane(s.getMenu().slots.get(ref).getItem()));
         if (sig.refSlot >= 0 && ref != sig.refSlot) {
            // The first gap after opening is cut short, so it only starts the clock.
            if (sig.refMoved >= 0L) this.speed(sig, (int)(now - sig.refMoved));
            sig.refMoved = now;
         }
         sig.refSlot = ref;
      }
      int own = this.find(s, 28, enchanted);
      if (own >= 0) {
         if (sig.ownSlot >= 0 && own != sig.ownSlot) sig.ownMoved = now;
         sig.ownSlot = own;
      }
      for (int w = 0; w < 3; w++) {
         int have = current(s.getMenu().slots.get(sig.firstButton + w * 2).getItem(), w);
         if (have >= 0 && have != sig.have[w]) {
            sig.have[w] = have;
            if (w == 2) {
               this.pitchChanged = now;
               sig.same = 0;
            }
         }
      }
   }

   /** What a button's lore says it is set to, or -1. */
   private static int current(ItemStack s, int what) {
      for (String raw : ItemData.lore(s)) {
         Matcher m = CURRENT.matcher(Skyblock.strip(raw).trim());
         if (!m.matches()) continue;
         String v = m.group(2).trim().toLowerCase(java.util.Locale.ROOT).replace(' ', '_');
         return switch (what) {
            case 0 -> COLORS.indexOf(v);
            case 1 -> v.length() == 1 && v.charAt(0) >= '1' && v.charAt(0) <= '5' ? v.charAt(0) - '1' : -1;
            default -> PITCHES.indexOf(v);
         };
      }
      return -1;
   }

   private void speed(Signal sig, int gap) {
      sig.gaps.add(gap);
      if (sig.gaps.size() > 5) sig.gaps.remove(0);
      // The middle of the last gaps, so one laggy move doesn't change the answer.
      int[] g = sig.gaps.stream().mapToInt(Integer::intValue).toArray();
      Arrays.sort(g);
      int mid = g[g.length / 2];
      int best = 0;
      for (int i = 1; i < SPEEDS.length; i++) if (Math.abs(SPEEDS[i] - mid) < Math.abs(SPEEDS[best] - mid)) best = i;
      sig.want[1] = best;
   }

   /** Every pane plays its note when it moves; a note counts for the pane to match when no other pane moved with it. */
   private void hear(long now) {
      while (!this.sounds.isEmpty() && now - this.sounds.get(0)[0] >= 2L) {
         long[] n = this.sounds.remove(0);
         int pitch = (int)n[1];
         if (n[0] - this.pitchChanged < 10L && this.pitchChanged != 0L) continue;
         if (this.signals.length == 1) {
            Signal s = this.signals[0];
            if (s.have[2] < 0) continue;
            // With one signal, any note that isn't yours is the one to match.
            if (pitch != s.have[2]) {
               s.want[2] = pitch;
               s.same = 0;
            } else if (++s.same >= 6) {
               s.want[2] = pitch;
            }
            continue;
         }
         Signal only = null;
         int moved = 0;
         for (Signal s : this.signals) {
            if (Math.abs(s.refMoved - n[0]) <= 1L) {
               moved++;
               only = s;
            }
            if (Math.abs(s.ownMoved - n[0]) <= 1L) moved++;
         }
         if (moved != 1 || only == null) continue;
         only.votes[pitch]++;
         int best = 0;
         for (int i = 1; i < 3; i++) if (only.votes[i] > only.votes[best]) best = i;
         if (only.votes[best] >= 2) only.want[2] = best;
      }
   }

   @Override
   public Screen createSettingsScreen(Screen parent) {
      return new OptsScreen(parent, this, s -> s.toggle("panel", "List beside the menu", true)
         .toggle("block", "Block clicks on finished buttons (hold Ctrl to click)", false));
   }
}
