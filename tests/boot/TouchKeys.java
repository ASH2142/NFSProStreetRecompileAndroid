package dev.ash.ruboot;

// Touch controls without any Android classes: geometry, fingers and what they press.
// Units are 1% of the landscape design height. The race layout follows
// DogFoxX/prostreet-ios: only what a race needs, pedals and steering under the thumbs.
final class TouchKeys {
    static final int UP = 1, DOWN = 2, LEFT = 4, RIGHT = 8, START = 16, BACK = 32,
            LB = 256, RB = 512, A = 4096, B = 8192, X = 16384, Y = 32768,
            LT = 1 << 16, RT = 1 << 17, SHIFT_UP = 1 << 18, SHIFT_DOWN = 1 << 19;
    // Race flags and gauge values, as in hud.h.
    static final int RACE = 1, DRAG = 2, NITROUS = 4, WARMUP = 8, KMH = 16, ABS = 32,
            STABILITY = 64, TRACTION = 128, NO_SHOT = 256, MAP_ON = 512;
    static final int VALUES = 10;

    enum Item {
        GEAR, PAUSE, VIEW, RESET, LOOK, HANDBRAKE, BRAKE, GAS, SHIFT, STEER,
        PAD_UP, PAD_DOWN, PAD_LEFT, PAD_RIGHT, KEY_A, KEY_B, KEY_X, KEY_Y, KEY_LB, KEY_RB, KEY_LT, KEY_RT, KEY_START
    }
    static final Item[] ITEMS = Item.values();

    float span = 160;
    int race;            // flags; 0 in menus
    boolean analogue;    // steering follows the finger instead of two plates

    private static final float STEER_W = 22.2f, STEER_GAP = 4.6f, TRAVEL = 10.6f;
    static float plateWidth() { return STEER_W; }
    static float plateOffset() { return (STEER_W + STEER_GAP) / 2; }
    static float travel() { return TRAVEL; }

    // The column of small buttons: inside the 16:9 picture, clear of a camera cut-out.
    float column() { return Math.max(7.3f, (span - 1600f / 9) / 2 + 5); }

    boolean shown(Item i) {
        if (i == Item.GEAR) return true;
        boolean menu = i.ordinal() >= Item.PAD_UP.ordinal();
        if ((race & RACE) == 0) return menu;
        if (menu) return false;
        // Warming the tyres before a drag race only needs the throttle.
        if ((race & WARMUP) != 0) return i == Item.GAS || i == Item.PAUSE;
        return i != Item.SHIFT || (race & DRAG) != 0;
    }

    float x(Item i) {
        switch (i) {
            case GEAR: case PAUSE: case VIEW: case RESET: return column();
            case LOOK: return span / 2;
            case HANDBRAKE: case BRAKE: return span - 46.2f;
            case GAS: return span - 21.5f;
            case SHIFT: return 40.2f;
            case STEER: return 41.3f;
            case PAD_LEFT: return 13;
            case PAD_RIGHT: return 37;
            case PAD_UP: case PAD_DOWN: case KEY_LB: case KEY_LT: return 25;
            case KEY_X: return span - 37;
            case KEY_B: return span - 13;
            default: return span - 25;
        }
    }

    float y(Item i) {
        switch (i) {
            case GEAR: return 7.3f;
            case PAUSE: return 19.6f;
            case VIEW: return 31.8f;
            case RESET: return 44.1f;
            case LOOK: return 90;
            case HANDBRAKE: return 58.4f;
            case BRAKE: return 83.7f;
            case GAS: return 79.4f;
            case SHIFT: return 43.4f;
            case STEER: return 84.9f;
            case PAD_UP: case KEY_Y: return 64;
            case PAD_DOWN: case KEY_A: return 88;
            case KEY_LT: case KEY_RT: return 34;
            case KEY_LB: case KEY_RB: return 47;
            case KEY_START: return 7.3f;
            default: return 76;
        }
    }

    float width(Item i) {
        switch (i) {
            case GEAR: case PAUSE: case VIEW: case RESET: return 10;
            case LOOK: case HANDBRAKE: return 11.4f;
            case BRAKE: return 24.4f;
            case GAS: return 14.8f;
            case SHIFT: return 15.1f;
            case STEER: return 2 * STEER_W + STEER_GAP;
            case KEY_LT: case KEY_RT: case KEY_LB: case KEY_RB: return 15;
            case KEY_START: return 18;
            default: return 11.4f;
        }
    }

    float height(Item i) {
        switch (i) {
            case BRAKE: return 20.4f;
            case GAS: return 29;
            case SHIFT: return 29.2f;
            case STEER: return 17.9f;
            case KEY_LT: case KEY_RT: case KEY_LB: case KEY_RB: case KEY_START: return 8.5f;
            default: return width(i);
        }
    }

    // Thumbs are not looked at: controls take touches beyond what is drawn.
    private static float marginX(Item i) {
        switch (i) {
            case GAS: return 4;
            case BRAKE: return 4.6f;
            case STEER: return 7;
            default: return 1.5f;
        }
    }
    private static float marginY(Item i) {
        switch (i) {
            case GAS: case BRAKE: return 3.2f;
            case STEER: return 9;
            default: return 1.5f;
        }
    }

    private float outside(Item i, float px, float py) {
        return (float) Math.hypot(Math.max(0, Math.abs(px - x(i)) - width(i) / 2),
                Math.max(0, Math.abs(py - y(i)) - height(i) / 2));
    }
    private boolean takes(Item i, float px, float py) {
        float right = i == Item.GAS ? 21.5f : marginX(i), below = i == Item.GAS || i == Item.BRAKE
                || i == Item.STEER ? 100 : marginY(i);
        return px >= x(i) - width(i) / 2 - marginX(i) && px <= x(i) + width(i) / 2 + right
                && py >= y(i) - height(i) / 2 - marginY(i) && py <= y(i) + height(i) / 2 + below;
    }
    // The closest control that takes this point, or null.
    Item hit(float px, float py) {
        Item best = null;
        float least = 0;
        for (Item i : ITEMS) {
            if (!shown(i) || !takes(i, px, py)) continue;
            float d = outside(i, px, py);
            if (best == null || d < least) { best = i; least = d; }
        }
        return best;
    }

    private int bit(Item i, float py) {
        switch (i) {
            case PAUSE: case KEY_START: return START;
            case VIEW: case KEY_X: return X;
            case RESET: return BACK;
            case LOOK: case KEY_Y: return Y;
            case HANDBRAKE: case KEY_A: return A;
            case KEY_LT: case BRAKE: return LT;
            case KEY_RT: case GAS: return RT;
            case SHIFT: return py < y(Item.SHIFT) ? SHIFT_UP : SHIFT_DOWN;
            case PAD_UP: return UP;
            case PAD_DOWN: return DOWN;
            case PAD_LEFT: return LEFT;
            case PAD_RIGHT: return RIGHT;
            case KEY_B: return B;
            case KEY_LB: return LB;
            case KEY_RB: return RB;
            default: return 0;
        }
    }

    // A quick tap is still held long enough for the game to read it.
    private static final long TAP = 80, NITRO = 150;
    // Two plates turn the wheel quickly, but not at once.
    private static final float TURN = 140, RETURN = 100;

    // Android pointer IDs are stable even when indices are reordered on release.
    private final Item[] held = new Item[32];
    private final int[] bits = new int[32];
    private final float[] fx = new float[32], fy = new float[32];
    private final boolean[] onNitrous = new boolean[32];
    private final long[] until = new long[32]; // by bit number
    private float steer;
    private long last;
    float want;
    int mask, lx;

    private void latch(int bit, long time) {
        if (bit != 0) until[Integer.numberOfTrailingZeros(bit)] = time;
    }

    void down(int id, float px, float py, long now) {
        if (id < 0 || id >= held.length) return;
        Item i = hit(px, py);
        if (i == null || i == Item.GEAR) return;
        held[id] = i;
        bits[id] = bit(i, py);
        onNitrous[id] = false;
        latch(bits[id], now + TAP);
        move(id, px, py, now);
    }

    void move(int id, float px, float py, long now) {
        if (id < 0 || id >= held.length || held[id] == null) return;
        fx[id] = px;
        fy[id] = py;
        // The thumb can slide from the brake to the throttle.
        if (held[id] == Item.BRAKE && takes(Item.GAS, px, py)
                && outside(Item.GAS, px, py) < outside(Item.BRAKE, px, py)) {
            held[id] = Item.GAS;
            bits[id] = RT;
        }
        if (held[id] == Item.GAS) {
            // Sliding onto the bottle is one press: resting there spends no more shots.
            // Leaving takes a little more than entering, so its edge does not press twice.
            float dy = py - y(Item.GAS), left = x(Item.GAS) - width(Item.GAS) / 2;
            boolean on = (race & NITROUS) != 0 && (onNitrous[id]
                    ? dy < -1.9f && px > left - 5 : dy < -4.7f && px > left - 2.3f);
            if (on && !onNitrous[id]) latch(B, now + NITRO);
            onNitrous[id] = on;
        }
    }

    void up(int id) {
        if (id >= 0 && id < held.length) held[id] = null;
    }

    void clear() {
        java.util.Arrays.fill(held, null);
        java.util.Arrays.fill(until, 0);
        mask = lx = 0;
        steer = want = 0;
        last = 0;
    }

    // Works out what is pressed now. True while it still changes without the fingers moving.
    boolean update(long now) {
        int next = 0;
        want = 0;
        for (int id = 0; id < held.length; id++) {
            if (held[id] == null) continue;
            if (held[id] == Item.STEER) {
                float dx = fx[id] - x(Item.STEER);
                want = analogue ? Math.max(-1, Math.min(1, dx / TRAVEL)) : dx < 0 ? -1 : 1;
            } else next |= bits[id];
        }
        boolean busy = false;
        for (int b = 0; b < until.length; b++)
            if (until[b] > now) { next |= 1 << b; busy = true; }
        mask = next;
        long dt = last == 0 ? 16 : Math.min(100, Math.max(0, now - last));
        if (analogue) steer = want;
        else if (steer != want) {
            float step = dt / (want == 0 || want * steer < 0 ? RETURN : TURN);
            steer = want > steer ? Math.min(want, steer + step) : Math.max(want, steer - step);
        }
        busy |= steer != want;
        last = busy ? now : 0;
        lx = Math.round(steer * 32767);
        return busy;
    }

    // A race started, ended or was paused: nothing stays pressed.
    boolean setRace(int flags) {
        flags &= RACE | DRAG | NITROUS | WARMUP;
        if ((flags & RACE) == 0) flags = 0;
        if (flags == race) return false;
        boolean layout = ((flags ^ race) & (RACE | WARMUP)) != 0;
        race = flags;
        if (layout) {
            // A finger already on the throttle keeps it through the end of the warm-up.
            for (int id = 0; id < held.length; id++)
                if (held[id] != null && !shown(held[id])) held[id] = null;
            java.util.Arrays.fill(until, 0);
        }
        return true;
    }

    float steering() { return steer; }
}
