package com.fluffyaddons.features.waypointer;

import com.fluffyaddons.features.waypointer.api.WaypointerApi;
import com.fluffyaddons.features.waypointer.chat.ChatImportDetector;
import com.fluffyaddons.features.waypointer.config.Storage;
import com.fluffyaddons.features.waypointer.config.WaypointerConfig;
import com.fluffyaddons.features.waypointer.core.ActiveGroupManager;
import com.fluffyaddons.features.waypointer.crystal.CrystalHollowsTracker;
import com.fluffyaddons.features.waypointer.crystal.WishingCompassController;
import com.fluffyaddons.features.waypointer.dungeon.DungeonStateTracker;
import com.fluffyaddons.features.waypointer.dungeon.config.DungeonConfig;
import com.fluffyaddons.features.waypointer.input.WaypointRepositionMode;
import com.fluffyaddons.features.waypointer.input.WaypointerKeybinds;

/**
 * The client's long-lived objects, built once by {@link WaypointerClient} and handed to the
 * commands and screens that need more than a manager and a config.
 */
public record ClientServices(WaypointerConfig config, DungeonConfig dungeonConfig, ActiveGroupManager manager,
                             Storage storage, WaypointerApi api, DungeonStateTracker dungeonTracker,
                             CrystalHollowsTracker crystalHollowsTracker,
                             WishingCompassController crystalHollowsCompass,
                             WaypointRepositionMode repositionMode, WaypointerKeybinds keybinds,
                             ChatImportDetector chatImportDetector) {

    /** The same services editing another route list (game tests use scratch managers). */
    public ClientServices withManager(ActiveGroupManager otherManager) {
        return new ClientServices(config, dungeonConfig, otherManager, storage, api, dungeonTracker,
                crystalHollowsTracker, crystalHollowsCompass, repositionMode, keybinds, chatImportDetector);
    }

    /** The same services with another config (game tests use scratch configs). */
    public ClientServices withConfig(WaypointerConfig otherConfig) {
        return new ClientServices(otherConfig, dungeonConfig, manager, storage, api, dungeonTracker,
                crystalHollowsTracker, crystalHollowsCompass, repositionMode, keybinds, chatImportDetector);
    }
}
