package com.fluffyaddons.features.waypointer.dungeon;

import com.fluffyaddons.features.waypointer.WaypointsFeature;
import com.fluffyaddons.features.waypointer.dungeon.config.DungeonConfig;
import net.minecraft.client.Minecraft;
import net.minecraft.sounds.SoundEvents;

public final class DungeonSecretCompletionSound {

    private static final long DEBOUNCE_MS = 150L;
    private static long lastPlayedAtMillis;

    private DungeonSecretCompletionSound() {}

    public static void play(DungeonConfig config) {
        if (config != null && !config.secretCompletionSound()) return;
        // Secret Chime or Clicked Secrets plays its own sound for the same secret.
        if (com.fluffyaddons.features.dungeons.SecretChime.INSTANCE.isEnabled()
                || com.fluffyaddons.features.dungeons.SecretBox.INSTANCE.playsCollectSound()) return;
        long now = System.currentTimeMillis();
        if (now - lastPlayedAtMillis < DEBOUNCE_MS) return;
        lastPlayedAtMillis = now;

        Minecraft minecraft = Minecraft.getInstance();
        if (minecraft == null || minecraft.getSoundManager() == null) return;
        WaypointsFeature.play(SoundEvents.EXPERIENCE_ORB_PICKUP, 1.15f, 0.45f);
    }
}
