package com.fluffyaddons.core.util;

import com.fluffyaddons.FluffyAddons;
import com.fluffyaddons.core.FeatureConfig;
import com.mojang.blaze3d.Blaze3D;
import java.io.BufferedInputStream;
import java.io.IOException;
import java.io.InputStream;
import java.nio.ByteBuffer;
import java.nio.file.Files;
import java.nio.file.InvalidPathException;
import java.nio.file.Path;
import java.util.HashMap;
import java.util.Locale;
import java.util.Map;
import java.util.concurrent.CompletableFuture;
import javax.sound.sampled.AudioFormat;
import javax.sound.sampled.AudioInputStream;
import javax.sound.sampled.AudioSystem;
import net.minecraft.client.Minecraft;
import net.minecraft.client.resources.sounds.AbstractSoundInstance;
import net.minecraft.client.resources.sounds.SimpleSoundInstance;
import net.minecraft.client.resources.sounds.SoundInstance;
import net.minecraft.client.sounds.AudioStream;
import net.minecraft.client.sounds.JOrbisAudioStream;
import net.minecraft.client.sounds.SoundBufferLibrary;
import net.minecraft.resources.Identifier;
import net.minecraft.sounds.SoundEvent;
import net.minecraft.sounds.SoundSource;
import org.lwjgl.BufferUtils;
import org.slf4j.LoggerFactory;

/**
 * Plays every sound the mod makes itself. They follow only the master volume, and the modules that swap or mute game
 * sounds leave them alone. A custom sound is a sound ID, or the name of an .ogg / .wav file in {@link #folder()}.
 */
public final class ModSounds {
   public static final String CUSTOM_HINT = "sound ID or my_sound.ogg";
   private static final long LABEL_MS = 1000L;
   private static final Map<String, Boolean> EXISTS = new HashMap<>();
   private static long existsAt;
   private static boolean playing;
   private static SoundInstance lastFile;

   private ModSounds() {
   }

   /** True while the mod starts a sound of its own. */
   public static boolean playing() {
      return playing;
   }

   public static void play(SoundEvent sound, float pitch, float volume) {
      play(sound.location(), pitch, volume);
   }

   public static void play(Identifier id, float pitch, float volume) {
      play(new SimpleSoundInstance(id, SoundSource.MASTER, volume, pitch, SoundInstance.createUnseededRandom(), false, 0,
         SoundInstance.Attenuation.NONE, 0.0, 0.0, 0.0, true));
   }

   /** Safe from any thread. */
   public static void play(SoundInstance sound) {
      Minecraft mc = Minecraft.getInstance();
      if (!mc.isSameThread()) {
         mc.execute(() -> play(sound));
         return;
      }
      boolean before = playing;
      playing = true;
      try {
         mc.getSoundManager().play(sound);
      } finally {
         playing = before;
      }
   }

   /** Plays a sound ID or one of the player's own files; false when the text is neither. */
   public static boolean playCustom(String text, float pitch, float volume) {
      if (isFile(text)) {
         Path file = file(text);
         if (file == null || !Files.isRegularFile(file)) {
            return false;
         }
         Minecraft.getInstance().execute(() -> {
            // One at a time: the game has only a few channels for streamed sounds.
            if (lastFile != null) {
               Minecraft.getInstance().getSoundManager().stop(lastFile);
            }
            lastFile = new FileSound(file, pitch, volume);
            play(lastFile);
         });
         return true;
      }
      Identifier id = id(text);
      if (id == null) {
         return false;
      }
      play(id, pitch, volume);
      return true;
   }

   public static boolean isFile(String text) {
      String s = text.trim().toLowerCase(Locale.ROOT);
      return s.endsWith(".ogg") || s.endsWith(".wav");
   }

   /** The sound ID in the text, or null when it isn't one. */
   public static Identifier id(String text) {
      Identifier id = Identifier.tryParse(text.trim().toLowerCase(Locale.ROOT));
      return id == null || id.getPath().isEmpty() ? null : id;
   }

   private static Path file(String text) {
      try {
         return folder().resolve(text.trim());
      } catch (InvalidPathException e) {
         return null;
      }
   }

   /** What a Test button shows for a custom sound. Read every frame, so the answer is kept for a second. */
   public static String testLabel(String text) {
      long now = System.currentTimeMillis();
      if (now - existsAt > LABEL_MS) {
         EXISTS.clear();
         existsAt = now;
      }
      return EXISTS.computeIfAbsent(text, ModSounds::exists) ? "Play" : text.isBlank() ? "Type a sound first" : isFile(text) ? "File not found" : "Unknown sound";
   }

   private static boolean exists(String text) {
      if (isFile(text)) {
         Path f = file(text);
         return f != null && Files.isRegularFile(f);
      }
      Identifier id = id(text);
      return id != null && Minecraft.getInstance().getSoundManager().getSoundEvent(id) != null;
   }

   public static Path folder() {
      return FeatureConfig.dir().resolve("sounds");
   }

   public static void openFolder() {
      try {
         Files.createDirectories(folder());
         Blaze3D.openPath(folder());
      } catch (Exception ignored) {
      }
   }

   /** Streams a file. The "custom" sound event it is based on only tells the game to stream. */
   private static final class FileSound extends AbstractSoundInstance {
      private final Path file;

      FileSound(Path file, float pitch, float volume) {
         super(FluffyAddons.id("custom"), SoundSource.MASTER, SoundInstance.createUnseededRandom());
         this.file = file;
         this.pitch = pitch;
         this.volume = volume;
         this.relative = true;
         this.attenuation = SoundInstance.Attenuation.NONE;
      }

      @Override
      public CompletableFuture<AudioStream> getAudioStream(SoundBufferLibrary library, Identifier id, boolean looping) {
         return CompletableFuture.supplyAsync(() -> {
            InputStream in = null;
            try {
               in = new BufferedInputStream(Files.newInputStream(this.file));
               return this.file.toString().toLowerCase(Locale.ROOT).endsWith(".wav") ? new WavStream(in) : new JOrbisAudioStream(in);
            } catch (Exception e) {
               try {
                  if (in != null) in.close();
               } catch (IOException ignored) {
               }
               LoggerFactory.getLogger(FluffyAddons.MOD_ID).warn("Could not play your sound file {}: {}", this.file.getFileName(), e.toString());
               throw new java.util.concurrent.CompletionException(e);
            }
         });
      }
   }

   /** A .wav file as 16-bit sound, the kind the game's sound engine takes. */
   private static final class WavStream implements AudioStream {
      private final AudioInputStream in;

      WavStream(InputStream raw) throws Exception {
         AudioInputStream source = AudioSystem.getAudioInputStream(raw);
         AudioFormat f = source.getFormat();
         int channels = Math.min(2, f.getChannels());
         this.in = AudioSystem.getAudioInputStream(
            new AudioFormat(AudioFormat.Encoding.PCM_SIGNED, f.getSampleRate(), 16, channels, channels * 2, f.getSampleRate(), false), source);
      }

      @Override
      public AudioFormat getFormat() {
         return this.in.getFormat();
      }

      @Override
      public ByteBuffer read(int size) throws IOException {
         byte[] data = this.in.readNBytes(size - size % this.in.getFormat().getFrameSize());
         ByteBuffer out = BufferUtils.createByteBuffer(data.length);
         return out.put(data).flip();
      }

      @Override
      public void close() throws IOException {
         this.in.close();
      }
   }
}
