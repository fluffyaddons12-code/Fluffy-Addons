package com.fluffyaddons.features.mogslayers;

import com.fluffyaddons.FluffyAddons;
import com.fluffyaddons.core.FeatureConfig;
import com.fluffyaddons.core.util.ModSounds;
import java.io.BufferedInputStream;
import java.io.IOException;
import java.io.InputStream;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.concurrent.CompletableFuture;
import java.util.stream.Stream;
import net.minecraft.client.resources.sounds.AbstractSoundInstance;
import net.minecraft.client.resources.sounds.SoundInstance;
import net.minecraft.client.sounds.AudioStream;
import net.minecraft.client.sounds.JOrbisAudioStream;
import net.minecraft.client.sounds.LoopingAudioStream;
import net.minecraft.client.sounds.SoundBufferLibrary;
import net.minecraft.resources.Identifier;
import net.minecraft.sounds.SoundSource;

/** A looping song: one of the mod's own, or the player's .ogg file streamed from the song folder. */
final class MogSong extends AbstractSoundInstance implements ModSounds.Tuned {
   private final Path file;
   private final float gain;
   private final float rate;

   MogSong(String sound, Path file, float volume, float gain, float rate) {
      super(FluffyAddons.id("mog." + sound), SoundSource.MASTER, SoundInstance.createUnseededRandom());
      this.file = file;
      this.volume = volume;
      this.gain = gain;
      this.rate = rate;
      this.looping = true;
      this.relative = true;
      this.attenuation = SoundInstance.Attenuation.NONE;
   }

   @Override
   public float gain() {
      return this.gain;
   }

   @Override
   public float rate() {
      return this.rate;
   }

   static Path folder() {
      return FeatureConfig.dir().resolve("mogslayers");
   }

   /** The first .ogg in the song folder, or null. */
   static Path ownFile() {
      if (!Files.isDirectory(folder())) return null;
      try (Stream<Path> s = Files.list(folder())) {
         return s.filter(p -> p.getFileName().toString().toLowerCase(java.util.Locale.ROOT).endsWith(".ogg")).sorted().findFirst().orElse(null);
      } catch (IOException e) {
         return null;
      }
   }

   @Override
   public CompletableFuture<AudioStream> getAudioStream(SoundBufferLibrary library, Identifier id, boolean looping) {
      if (this.file == null) return library.getStream(id, looping);
      return CompletableFuture.supplyAsync(() -> {
         InputStream in = null;
         try {
            in = new BufferedInputStream(Files.newInputStream(this.file));
            return (AudioStream) new LoopingAudioStream(JOrbisAudioStream::new, in);
         } catch (Exception e) {
            // Not a real Ogg Vorbis file: play the built-in song instead.
            try {
               if (in != null) in.close();
            } catch (IOException ignored) {
            }
            return null;
         }
      }).thenCompose(s -> s != null ? CompletableFuture.completedFuture(s) : library.getStream(id, looping));
   }
}
