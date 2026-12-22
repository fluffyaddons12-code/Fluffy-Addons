package com.fluffyaddons.core.util;

import java.nio.ByteBuffer;
import java.util.function.Consumer;
import net.minecraft.client.Minecraft;
import org.lwjgl.sdl.SDLDialog;
import org.lwjgl.sdl.SDL_DialogFileCallback;
import org.lwjgl.sdl.SDL_DialogFileFilter;
import org.lwjgl.system.MemoryUtil;
import org.slf4j.LoggerFactory;

/** The system's "open file" window, for picking a picture. */
public final class FilePicker {
   private static SDL_DialogFileCallback callback;
   private static SDL_DialogFileFilter.Buffer filters;
   private static ByteBuffer filterName;
   private static ByteBuffer filterPattern;

   private FilePicker() {
   }

   /** chosen gets the file's path on the game thread (not called when cancelled); failed runs when the window can't open. */
   public static void picture(Consumer<String> chosen, Runnable failed) {
      Minecraft mc = Minecraft.getInstance();
      try {
         free();
         filterName = MemoryUtil.memUTF8("Pictures (png, jpg, gif)");
         filterPattern = MemoryUtil.memUTF8("png;jpg;jpeg;gif");
         filters = SDL_DialogFileFilter.calloc(1);
         filters.get(0).set(filterName, filterPattern);
         callback = SDL_DialogFileCallback.create((userdata, filelist, filter) -> {
            String path = null;
            boolean bad = filelist == 0L;
            if (!bad) {
               long first = MemoryUtil.memGetAddress(filelist);
               if (first != 0L) path = MemoryUtil.memUTF8(first);
            }
            String picked = path;
            // SDL may call this from its own thread: do the rest on the game thread.
            mc.execute(() -> {
               free();
               if (bad) failed.run();
               else if (picked != null) chosen.accept(picked);
            });
         });
         SDLDialog.SDL_ShowOpenFileDialog(callback, 0L, mc.getWindow().handle(), filters, (CharSequence)null, false);
      } catch (Throwable e) {
         LoggerFactory.getLogger("fluffyaddons").warn("File picker failed", e);
         free();
         failed.run();
      }
   }

   private static void free() {
      if (callback != null) callback.free();
      if (filters != null) filters.free();
      if (filterName != null) MemoryUtil.memFree(filterName);
      if (filterPattern != null) MemoryUtil.memFree(filterPattern);
      callback = null;
      filters = null;
      filterName = filterPattern = null;
   }
}
