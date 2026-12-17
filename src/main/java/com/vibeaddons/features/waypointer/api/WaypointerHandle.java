package com.vibeaddons.features.waypointer.api;

@FunctionalInterface
public interface WaypointerHandle extends AutoCloseable {
    @Override
    void close();
}
