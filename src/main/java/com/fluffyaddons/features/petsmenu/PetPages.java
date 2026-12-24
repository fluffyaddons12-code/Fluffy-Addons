package com.fluffyaddons.features.petsmenu;

import com.fluffyaddons.core.util.Chat;
import com.fluffyaddons.core.util.ItemData;
import com.fluffyaddons.core.util.Mayor;
import com.fluffyaddons.core.util.Skyblock;
import com.fluffyaddons.features.petsmenu.PetStore.Pet;
import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;
import java.util.Set;
import java.util.regex.Matcher;
import java.util.regex.Pattern;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.client.gui.screens.inventory.AbstractContainerScreen;
import net.minecraft.world.inventory.ContainerInput;
import net.minecraft.world.inventory.Slot;
import net.minecraft.world.item.ItemStack;

/** Reads the real Pets menu (and Exp Sharing, and the Taming level) and turns its pages, one click at a time. */
final class PetPages {
   private static final int SETTLE_TICKS = 2;
   private static final int REREAD_TICKS = 10;
   private static final int CLICK_GAP_TICKS = 5;
   private static final int GIVE_UP_TICKS = 60;
   private static final Pattern SELECTED = Pattern.compile("Selected [Pp]et: (.+?)(?: ✦)?$");
   private static final Pattern TAMING = Pattern.compile("^Taming (\\d+|[IVXL]+)$");

   private static Screen current;
   private static int signature;
   private static int settled;
   private static int waited;
   private static int sinceRead;
   private static boolean read;
   /** Ticks since the last click on a page arrow; its answer is a new screen. */
   private static int sinceTurn;
   private static Screen turnedFrom;

   /** Reading every page: the ones done in this round. Null when not reading. */
   private static Set<Integer> round;
   /** A pet on another page the player clicked. */
   private static Pet wanted;

   private PetPages() {
   }

   static void tick(Minecraft mc) {
      if (!PetsMenu.INSTANCE.isEnabled()) {
         return;
      }
      sinceTurn++;
      Screen screen = mc.gui.screen();
      if (screen != current) {
         boolean was = PetsMenu.isPets(current);
         current = screen;
         signature = 0;
         settled = 0;
         waited = 0;
         sinceRead = 0;
         read = false;
         if (was || PetsMenu.isPets(screen)) {
            PetsMenuScreen.screenChanged(PetsMenu.INSTANCE.takesOver(screen));
         }
         if (!(screen instanceof AbstractContainerScreen<?>)) {
            stop();
            PetStore.save(mc);
         }
      }
      if (!(screen instanceof AbstractContainerScreen<?> s) || mc.player == null) {
         return;
      }
      if (!read) {
         boolean pets = PetsMenu.isPets(screen);
         String title = pets ? "" : s.getTitle().getString();
         if (!pets && !title.equals("Exp Sharing") && !title.equals("Your Skills")) {
            read = true;
            return;
         }
         PetStore.load(mc);
         if (!full(s)) {
            return;
         }
         read = true;
         if (pets) {
            readPets(s);
         } else if (title.equals("Exp Sharing")) {
            readShare(s);
         } else {
            readTaming(s);
         }
      } else if (PetsMenu.isPets(screen)) {
         if (++sinceRead >= REREAD_TICKS) { // it can change in place, such as animated skins or pets being hidden
            int now = sign(s);
            if (now != signature) {
               signature = now;
               readPets(s);
            }
            sinceRead = 0;
         }
         work(s);
      }
   }

   private static int sign(AbstractContainerScreen<?> s) {
      int h = 1;
      List<Slot> slots = s.getMenu().slots;
      for (int i = 0; i < slots.size() - 36; i++) {
         h = h * 31 + System.identityHashCode(slots.get(i).getItem());
      }
      return h;
   }

   /** The items have arrived: something is in the bottom row and nothing changed for a moment. */
   private static boolean full(AbstractContainerScreen<?> s) {
      int now = sign(s);
      waited++;
      if (now != signature) {
         signature = now;
         settled = 0;
         if (waited < REREAD_TICKS) {
            return false;
         }
      }
      List<Slot> slots = s.getMenu().slots;
      boolean bottom = false;
      for (int i = slots.size() - 45; i < slots.size() - 36; i++) {
         bottom |= !slots.get(i).getItem().isEmpty();
      }
      return bottom && (++settled >= SETTLE_TICKS || waited >= REREAD_TICKS);
   }

   static boolean petSlot(int i) {
      return i > 9 && i < 44 && i % 9 != 0 && i % 9 != 8;
   }

   private static void readPets(AbstractContainerScreen<?> s) {
      List<Slot> slots = s.getMenu().slots;
      List<Pet> now = new ArrayList<>();
      for (int i = 10; i < 44; i++) {
         Pet p = petSlot(i) ? PetStore.of(slots.get(i).getItem(), PetsMenu.page(), i) : null;
         if (p != null) {
            now.add(p);
         }
      }
      String selected = null;
      for (String line : ItemData.lore(slots.get(4).getItem())) {
         Matcher m = SELECTED.matcher(Skyblock.strip(line).trim());
         if (m.find()) {
            selected = m.group(1);
         }
      }
      boolean moved = PetStore.page(PetsMenu.page(), PetsMenu.pages(), now, selected);
      if (round != null) {
         round.add(PetsMenu.page());
      } else if (wanted == null && PetsMenu.c().turnPages && (moved || PetStore.stale())) {
         // Saved pages can be out of date: a new or moved pet would be missing until its page is read again.
         refresh();
      }
   }

   private static void readShare(AbstractContainerScreen<?> s) {
      Pet[] now = new Pet[3];
      for (int i = 0; i < 3; i++) {
         now[i] = PetStore.of(s.getMenu().slots.get(30 + i).getItem(), 0, 30 + i);
      }
      PetStore.share(now);
   }

   private static void readTaming(AbstractContainerScreen<?> s) {
      for (Slot slot : s.getMenu().slots) {
         Matcher m = TAMING.matcher(Skyblock.strip(slot.getItem().getHoverName().getString()).trim());
         if (m.matches()) {
            String v = m.group(1);
            PetStore.taming(Character.isDigit(v.charAt(0)) ? Integer.parseInt(v) : roman(v));
            return;
         }
      }
   }

   private static int roman(String s) {
      int sum = 0;
      int last = 0;
      for (int i = s.length() - 1; i >= 0; i--) {
         int v = switch (s.charAt(i)) {
            case 'I' -> 1;
            case 'V' -> 5;
            case 'X' -> 10;
            default -> 50;
         };
         sum += v < last ? -v : v;
         last = Math.max(last, v);
      }
      return sum;
   }

   // ----- turning pages -----

   /** Reads every page once, starting with this one. */
   static void refresh() {
      wanted = null;
      round = new HashSet<>();
      round.add(PetsMenu.page());
   }

   static boolean busy() {
      return round != null || wanted != null;
   }

   static void stop() {
      round = null;
      wanted = null;
      turnedFrom = null;
   }

   /** A click on a pet in the grid, passed on to its slot in the real menu. */
   static void click(AbstractContainerScreen<?> s, Pet pet, int button) {
      if (!read || s == turnedFrom) {
         return; // the page is still arriving
      }
      round = null;
      wanted = null;
      if (pet.page == PetsMenu.page()) {
         press(s, pet, button);
      } else if (button == 0 && PetsMenu.c().turnPages) {
         wanted = pet;
      } else {
         turn(s, pet.page); // right-click can turn a pet into an item, so that one is never done from afar
      }
   }

   private static void press(AbstractContainerScreen<?> s, Pet pet, int button) {
      Pet there = PetStore.of(s.getMenu().slots.get(pet.slot).getItem(), pet.page, pet.slot);
      if (there == null || !there.key.equals(pet.key)) {
         Chat.mod("§cThat pet has moved, refresh the menu.");
         return;
      }
      if (button == 0) {
         PetStore.clicked(pet);
      }
      slot(s, pet.slot, button);
   }

   static void slot(AbstractContainerScreen<?> s, int slot, int button) {
      Minecraft mc = Minecraft.getInstance();
      if (mc.gameMode != null && mc.player != null) {
         mc.gameMode.handleContainerInput(s.getMenu().containerId, slot, button, ContainerInput.PICKUP, mc.player);
      }
   }

   private static void work(AbstractContainerScreen<?> s) {
      if (!busy()) {
         return;
      }
      if (s == turnedFrom) {
         if (sinceTurn > GIVE_UP_TICKS) {
            stop();
         }
         return;
      }
      if (sinceTurn < CLICK_GAP_TICKS) {
         return;
      }
      int page = PetsMenu.page();
      if (wanted != null) {
         if (wanted.page == page) {
            Pet pet = wanted;
            stop();
            press(s, pet, 0);
         } else {
            turn(s, wanted.page);
         }
         return;
      }
      int next = 0;
      for (int p = 1; p <= PetsMenu.pages(); p++) {
         if (!round.contains(p) && (next == 0 || Math.abs(p - page) < Math.abs(next - page))) {
            next = p;
         }
      }
      if (next == 0) {
         round = null;
      } else {
         turn(s, next);
      }
   }

   /** One click on the arrow that leads towards a page. */
   private static void turn(AbstractContainerScreen<?> s, int to) {
      String arrow = to > PetsMenu.page() ? "Next Page" : "Previous Page";
      List<Slot> slots = s.getMenu().slots;
      for (int i = 45; i < 54; i++) {
         ItemStack st = slots.get(i).getItem();
         if (!st.isEmpty() && Skyblock.strip(st.getHoverName().getString()).trim().equals(arrow)) {
            turnedFrom = s;
            sinceTurn = 0;
            slot(s, i, 0);
            return;
         }
      }
      stop();
   }

   // ----- Exp Share -----

   /** Slots two and three only work while Diana's Sharing is Caring perk is on. */
   static boolean shareOn(int i) {
      return i == 0 || Mayor.hasPerk("Sharing is Caring");
   }

   /** The share of the active pet's XP this one gets, in percent, or 0 when the Taming level isn't known. */
   static double shareRate(Pet p) {
      if (PetStore.tamingLevel <= 0) {
         return 0.0;
      }
      return PetStore.tamingLevel * 0.2 + (Mayor.hasPerk("Sharing is Caring") ? 10.0 : 0.0) + (p.text.endsWith("exp share") ? 15.0 : 0.0);
   }
}
