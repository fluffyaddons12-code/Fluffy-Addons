package com.fluffyaddons.core.util;

import java.lang.reflect.Field;
import java.util.List;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.Gui;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.client.gui.screens.inventory.AbstractContainerScreen;
import net.minecraft.client.gui.screens.inventory.AbstractSignEditScreen;
import net.minecraft.core.BlockPos;
import net.minecraft.network.protocol.game.ServerboundSignUpdatePacket;
import net.minecraft.world.level.block.entity.SignBlockEntity;
import net.minecraft.world.level.block.entity.SignTextSlot;
import org.slf4j.LoggerFactory;

/** A sign Hypixel opened to ask for text, so a screen of our own can take its place and send the answer. */
public final class SignInput {
   private static Field current;
   private static Shown check;

   private record Shown(SignInput sign, Screen screen, int w, int h) {
   }

   static {
      // Another mod with its own box for the same sign may have put it over ours in the same tick. Take the place back, once.
      Guard.endTick(mc -> {
         Shown c = check;
         check = null;
         Screen now = mc.gui.screen();
         if (c != null && now != c.screen && now != null && !c.sign.sent && !(now instanceof AbstractContainerScreen)) {
            try {
               show(c.screen, c.w, c.h);
            } catch (Exception e) {
               LoggerFactory.getLogger("fluffyaddons").error("Could not take the sign back", e);
            }
         }
      });
   }

   private static void show(Screen screen, int w, int h) throws Exception {
      current.set(Minecraft.getInstance().gui, screen);
      screen.init(w, h);
   }
   private final BlockPos pos;
   private final String[] lines;
   private boolean sent;

   private SignInput(BlockPos pos, String[] lines) {
      this.pos = pos;
      this.lines = lines;
   }

   /** Null when the screen isn't a sign. */
   public static SignInput of(Screen screen) {
      if (!(screen instanceof AbstractSignEditScreen sign)) {
         return null;
      }
      SignBlockEntity be = field(sign, SignBlockEntity.class);
      String[] lines = field(sign, String[].class);
      return be == null || lines == null || lines.length < 4 ? null : new SignInput(be.getBlockPos(), lines.clone());
   }

   /** What the sign says on a line (0-3); line 0 is the one to fill in. */
   public String line(int i) {
      return this.lines[i];
   }

   /** Shows a screen in place of the sign. The sign is not closed first, since closing it would send an empty answer. */
   public void replace(Screen screen, int w, int h) {
      Minecraft mc = Minecraft.getInstance();
      mc.execute(() -> {
         try {
            if (current == null) {
               for (Field f : Gui.class.getDeclaredFields()) {
                  if (f.getType() == Screen.class) {
                     f.setAccessible(true);
                     current = f;
                     break;
                  }
               }
            }
            show(screen, w, h);
            check = new Shown(this, screen, w, h);
         } catch (Exception e) {
            LoggerFactory.getLogger("fluffyaddons").error("Could not replace the sign", e);
         }
      });
   }

   /** Sends the answer, once. */
   public void send(String answer) {
      this.send(answer, this.lines[1]);
   }

   /** Sends an answer too long for one line, once. */
   public void send(String answer, String second) {
      Minecraft mc = Minecraft.getInstance();
      if (!this.sent && mc.getConnection() != null) {
         this.sent = true;
         mc.getConnection().send(new ServerboundSignUpdatePacket(this.pos, List.of(answer, second, this.lines[2], this.lines[3]), SignTextSlot.FRONT));
      }
   }

   /** Leaves the sign as it was, as Esc on the sign itself does, so Hypixel goes back to its menu. */
   public void cancel() {
      this.send(this.lines[0]);
   }

   @SuppressWarnings("unchecked")
   private static <T> T field(Object o, Class<T> type) {
      for (Class<?> c = o.getClass(); c != null; c = c.getSuperclass()) {
         for (Field f : c.getDeclaredFields()) {
            if (f.getType() == type) {
               try {
                  f.setAccessible(true);
                  return (T) f.get(o);
               } catch (Exception ignored) {
               }
            }
         }
      }
      return null;
   }
}
