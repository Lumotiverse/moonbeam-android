package com.limelight.binding.video;

public interface PerfOverlayListener {
    void onPerfUpdate(final String text);

    // Moonbeam: rendered frames per second, about once a second, while the FPS counter is on
    default void onFpsUpdate(final float renderedFps) {}
}
