package com.fluffyaddons.features.waypointer.api;

@FunctionalInterface
public interface WaypointerApiEntrypoint {
    void onWaypointerApiReady(WaypointerApi api);
}
