package com.fluffyaddons.features.mapshrink;

import com.fluffyaddons.core.util.Dungeon;
import com.fluffyaddons.core.util.Guard;
import net.minecraft.client.Minecraft;
import net.minecraft.core.component.DataComponents;
import org.lwjgl.sdl.SDLVideo;

/**
 * Holding the map in a dungeon shrinks the game window as far as the system allows; putting it away brings the window
 * back. Akame's request: always on, so it is not a Feature and has no setting.
 */
public final class MapShrink {
   /** The smallest window the game normally allows. */
   private static final int VANILLA_MIN_W = 320;
   private static final int VANILLA_MIN_H = 240;
   /** Ticks the system gets to finish one window change before the next. */
   private static final int SETTLE = 4;

   private enum State { NORMAL, LEAVING_FULLSCREEN, UNMAXIMIZING, SMALL, RESTORING }

   private static State state = State.NORMAL;
   private static int wait;
   private static boolean maximized;
   /** The window as it was before, to put it back. */
   private static int x, y, width, height;

   private MapShrink() {
   }

   public static void register() {
      Guard.endTick(MapShrink::tick);
   }

   /** While true, leaving fullscreen is ours and must not be written to the player's options. */
   public static boolean active() {
      return state != State.NORMAL;
   }

   private static boolean holdingMap(Minecraft mc) {
      return mc.player != null && mc.player.getMainHandItem().has(DataComponents.MAP_ID) && Dungeon.inDungeon();
   }

   private static void tick(Minecraft mc) {
      if (wait > 0) {
         wait--;
         return;
      }
      boolean want = holdingMap(mc);
      long window = mc.getWindow().handle();
      switch (state) {
         case NORMAL -> {
            if (want) {
               state = State.LEAVING_FULLSCREEN;
               leaveFullscreen(mc);
            }
         }
         case LEAVING_FULLSCREEN -> {
            maximized = (SDLVideo.SDL_GetWindowFlags(window) & SDLVideo.SDL_WINDOW_MAXIMIZED) != 0;
            if (maximized) {
               // Read the size on a later tick, once the window has left the maximized state.
               SDLVideo.SDL_RestoreWindow(window);
               SDLVideo.SDL_SyncWindow(window);
               state = State.UNMAXIMIZING;
               wait = SETTLE;
               return;
            }
            remember(mc);
            shrink(window);
            state = State.SMALL;
         }
         case UNMAXIMIZING -> {
            remember(mc);
            shrink(window);
            state = State.SMALL;
         }
         case SMALL -> {
            if (!want) {
               SDLVideo.SDL_SetWindowMinimumSize(window, VANILLA_MIN_W, VANILLA_MIN_H);
               SDLVideo.SDL_SetWindowSize(window, width, height);
               SDLVideo.SDL_SetWindowPosition(window, x, y);
               SDLVideo.SDL_SyncWindow(window);
               state = State.RESTORING;
               wait = SETTLE;
            } else if (grown(mc)) {
               // F11, maximize or dragging the edge: shrink it again.
               leaveFullscreen(mc);
               SDLVideo.SDL_RestoreWindow(window);
               shrink(window);
            }
         }
         case RESTORING -> {
            // The options still hold what the player chose, F11 included.
            if (mc.options.fullscreen().get()) {
               mc.getWindow().setFullscreen(true);
               mc.getWindow().updateFullscreenIfChanged();
            } else if (maximized) {
               SDLVideo.SDL_MaximizeWindow(window);
            }
            state = State.NORMAL;
            wait = SETTLE;
         }
      }
   }

   private static void leaveFullscreen(Minecraft mc) {
      mc.getWindow().setFullscreen(false);
      mc.getWindow().updateFullscreenIfChanged();
      wait = SETTLE;
   }

   private static void shrink(long window) {
      SDLVideo.SDL_SetWindowMinimumSize(window, 1, 1);
      SDLVideo.SDL_SetWindowSize(window, 1, 1);
      SDLVideo.SDL_SyncWindow(window);
      wait = SETTLE;
   }

   private static void remember(Minecraft mc) {
      x = mc.getWindow().getX();
      y = mc.getWindow().getY();
      width = mc.getWindow().getScreenWidth();
      height = mc.getWindow().getScreenHeight();
   }

   /** Windows keeps a titled window about 120 wide, so "still tiny" allows for that. */
   private static boolean grown(Minecraft mc) {
      return mc.getWindow().getScreenWidth() >= VANILLA_MIN_W || mc.getWindow().getScreenHeight() >= VANILLA_MIN_H;
   }
}
