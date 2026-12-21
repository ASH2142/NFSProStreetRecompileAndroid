package dev.ash.ruboot;

// Xbox button bits occupy the low 16 bits. Triggers use two local flags.
final class TouchKeys {
    static final int LT = 1 << 16, RT = 1 << 17;
    static final String[] labels = {"▲","▼","◀","▶","Y","A","X","B","LT","RT","LB","RB","BACK","START","L3","R3"};
    static final int[] bits = {1,2,4,8,32768,4096,16384,8192,LT,RT,256,512,32,16,64,128};
    // Units are hundredths of the shorter landscape design dimension.
    static final float[] x = {24,24,10,38,-24,-24,-38,-10,-39,-15,11,-11,-13,13,39,-39};
    static final float[] y = {60,88,74,74,60,88,74,74,40,40,40,18,8,8,18,18};
    static float width(int i) { return i >= 8 && i <= 13 ? 21 : 13; }
    static float height(int i) { return i == 8 || i == 9 ? 17 : i >= 10 ? 11 : 13; }
    static float center(int i, float span) {
        if (i == 12 || i == 13) return span / 2 + x[i];
        return x[i] < 0 ? span + x[i] : x[i];
    }
    static int hit(float px, float py, float span) {
        for (int i = 0; i < bits.length; i++)
            if (Math.abs(px - center(i, span)) <= width(i)/2 &&
                    Math.abs(py - y[i]) <= height(i)/2) return bits[i];
        return 0;
    }
    static int steer(int mask, int physical) {
        switch (mask & 12) {
            case 4: return -32768;
            case 8: return 32767;
            case 12: return 0;
            default: return physical;
        }
    }
}
