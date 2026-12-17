package com.vibeaddons.features.waypointer.api;

@FunctionalInterface
public interface WaypointerApiEntrypoint {
    void onWaypointerApiReady(WaypointerApi api);
}
