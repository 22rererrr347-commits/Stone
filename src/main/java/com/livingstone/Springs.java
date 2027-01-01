package com.livingstone;

/** Cartoon motion math. No Minecraft imports, so it can be tested on its own. */
public final class Springs {
    private Springs() {}

    /** Damped wobble: starts at amount, swings past zero a few times, settles. */
    public static float wobble(float ticks, float amount) {
        return (float) (amount * Math.exp(-ticks * 0.16) * Math.cos(ticks * 0.9));
    }

    /** Width that keeps volume the same for a given height (squash and stretch). */
    public static float widthFor(float height) {
        return (float) (1.0 / Math.sqrt(Math.max(0.2f, height)));
    }

    /** 0..1 with an overshoot near the end, like something popping out. */
    public static float popOut(float t) {
        t = clamp(t) - 1f;
        float s = 1.9f;
        return t * t * ((s + 1f) * t + s) + 1f;
    }

    public static float smooth(float t) {
        t = clamp(t);
        return t * t * (3f - 2f * t);
    }

    /** Parabola: 0 at both ends, peak in the middle. */
    public static float arc(float t, float peak) {
        t = clamp(t);
        return 4f * peak * t * (1f - t);
    }

    public static float clamp(float t) {
        return Math.max(0f, Math.min(1f, t));
    }
}
