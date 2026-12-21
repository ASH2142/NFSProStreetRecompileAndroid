package dev.ash.ruboot;

public class TouchKeysTest {
    public static void main(String[] args) {
        for (float span : new float[]{145, 1600f/9, 215}) {
            for (int i = 0; i < TouchKeys.labels.length; i++) {
                float x = TouchKeys.center(i, span);
                assert TouchKeys.hit(x, TouchKeys.y[i], span) == TouchKeys.bits[i];
                assert x - TouchKeys.width(i)/2 >= 0 && x + TouchKeys.width(i)/2 <= span;
            }
            int gas = TouchKeys.hit(span - 15, 40, span);
            int left = TouchKeys.hit(10, 74, span);
            int right = TouchKeys.hit(38, 74, span);
            assert gas == TouchKeys.RT;
            assert TouchKeys.steer(gas | left, 42) == -32768;
            assert TouchKeys.steer(gas | right, 42) == 32767;
            assert TouchKeys.steer(gas | left | right, 42) == 0;
            assert TouchKeys.steer(gas, 42) == 42;
            assert TouchKeys.hit(span/2, 50, span) == 0;
        }
    }
}
