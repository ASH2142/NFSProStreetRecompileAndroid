package dev.ash.ruboot;

import java.util.Arrays;

// Geometry in units of 1% of the landscape design height. Negative X anchors right.
final class TouchKeys {
    static final int LT = 1 << 16, RT = 1 << 17, STICK = 1 << 18;
    static final float CX = 25, CY = 73, RADIUS = 15, DEAD = .08f;
    static final String[] labels = {"▲","▼","◀","▶","Y","A","X","B","LT","RT","LB","RB","BACK","START","L3","R3"};
    static final int[] bits = {1,2,4,8,32768,4096,16384,8192,LT,RT,256,512,32,16,64,128};
    static final float[] x = {24,24,12,36,-28,-28,-44,-12,-35,-13,36,-12,-13,13,51,-28};
    static final float[] y = {22,46,34,34,24,56,40,40,82,80,8,8,8,8,8,8};
    static float width(int i) {
        if (i < 4) return 11;
        if (i < 8) return 15;
        if (i < 10) return 19;
        return i == 12 || i == 13 ? 21 : 13;
    }
    static float height(int i) {
        if (i == 8) return 23;
        if (i == 9) return 28;
        return i >= 10 ? 10 : width(i);
    }
    static float center(int i, float span) {
        if (i == 12 || i == 13) return span / 2 + x[i];
        return x[i] < 0 ? span + x[i] : x[i];
    }
    // Counter box: next to the pad switch, or below the top row while keys show.
    static final float FPS_W = 27, FPS_H = 5.4f;
    static float fpsX(float span, boolean keys) { return keys ? span/2 - 43 : 24; }
    static float fpsY(boolean keys) { return keys ? 14 : .8f; }
    static int hit(float px, float py, float span) {
        if (Math.hypot(px-CX, py-CY) <= RADIUS+5) return STICK;
        for (int i = 0; i < bits.length; i++)
            if (Math.abs(px - center(i, span)) <= width(i)/2 &&
                    Math.abs(py - y[i]) <= height(i)/2) return bits[i];
        return 0;
    }

    // Android pointer IDs are stable even when indices are reordered on release.
    private final int[] captured = new int[32];
    int mask, lx, ly;
    void down(int id, float px, float py, float span) {
        int bit = hit(px, py, span);
        if (bit == 0 || (mask & bit) != 0) return;
        captured[id] = bit;
        mask |= bit;
        move(id, px, py);
    }
    void move(int id, float px, float py) {
        if (captured[id] != STICK) return;
        float dx = (px-CX)/RADIUS, dy = (CY-py)/RADIUS;
        float r = (float)Math.hypot(dx, dy);
        float gain = r <= DEAD ? 0 : (Math.min(1,r)-DEAD)/((1-DEAD)*r);
        lx = Math.round(dx*gain*32767);
        ly = Math.round(dy*gain*32767);
    }
    void up(int id) {
        if (captured[id] == STICK) lx = ly = 0;
        mask &= ~captured[id];
        captured[id] = 0;
    }
    void clear() {
        Arrays.fill(captured, 0);
        mask = lx = ly = 0;
    }
}
