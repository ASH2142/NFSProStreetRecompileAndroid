package dev.ash.ruboot;

import static dev.ash.ruboot.TouchKeys.*;

public class TouchKeysTest {
    private static void check(boolean ok) {
        if (!ok) throw new AssertionError("Unexpected touch state");
    }

    public static void main(String[] args) {
        for (float span : new float[]{160, 1600f/9, 2249f/10.8f, 2352f/10.8f}) {
            for (int i = 0; i < labels.length; i++) {
                float x = center(i, span);
                check(hit(x, y[i], span) == bits[i]);
                check(x - width(i)/2 >= 0 && x + width(i)/2 <= span);
            }
            // The FPS counter must not cover or steal any control.
            float fx = fpsX(span, true), fy = fpsY(true);
            for (float px = fx; px <= fx+FPS_W; px += .5f)
                for (float py = fy-.8f; py <= fy+FPS_H; py += .5f)
                    check(hit(px, py, span) == 0);
            TouchKeys k = new TouchKeys();
            k.down(17, CX+.5f, CY, span);
            check(k.mask == STICK && k.lx == 0 && k.ly == 0);
            k.down(5, span-13, 80, span);
            k.down(31, span-12, 40, span);
            k.move(17, CX+7.5f, CY);
            k.move(5, span-35, 82); // slide over brake without losing the throttle
            check(k.mask == (STICK|RT|8192) && k.lx > 14500 && k.lx < 15500);
            k.down(3, span-13, 80, span);
            k.up(3);
            k.up(31);
            check(k.mask == (STICK|RT));
            k.move(17, CX-30, CY);
            check(k.lx == -32767);
            k.move(17, CX+30, CY-30);
            check(k.lx == k.ly && Math.abs(Math.hypot(k.lx,k.ly)-32767) < 1);
            k.up(17);
            check(k.mask == RT && k.lx == 0 && k.ly == 0);
            k.down(17, span-35, 82, span);
            k.up(5);
            check(k.mask == LT);
            k.clear();
            k.move(17, CX+30, CY);
            check(k.mask == 0 && k.lx == 0 && k.ly == 0);
            System.out.println("PASS span=" + span + " stick + throttle + nitro, slide, release, brake, cancel");
        }
    }
}
