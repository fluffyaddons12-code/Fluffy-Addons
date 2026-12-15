package com.fluffyaddons.features.waypointer.api;

@FunctionalInterface
public interface WaypointerHandle extends AutoCloseable {
    @Override
    void close();
}
