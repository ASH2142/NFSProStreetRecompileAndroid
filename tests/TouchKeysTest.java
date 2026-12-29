package dev.ash.ruboot;

import dev.ash.ruboot.TouchKeys.Item;
import static dev.ash.ruboot.TouchKeys.*;

public class TouchKeysTest {
    private static void check(boolean ok) {
        if (!ok) throw new AssertionError("Unexpected touch state");
    }

    private static void layout(TouchKeys k) {
        for (Item i : ITEMS) {
            if (!k.shown(i)) continue;
            float x = k.x(i), y = k.y(i), w = k.width(i)/2, h = k.height(i)/2;
            check(x-w >= 0 && x+w <= k.span && y-h >= 0 && y+h <= 100);
            for (float dx = -.9f; dx <= .9f; dx += .45f)
                for (float dy = -.9f; dy <= .9f; dy += .45f)
                    check(k.hit(x+dx*w,y+dy*h) == i);
            for (Item j : ITEMS) // nothing is drawn over anything else
                if (j != i && k.shown(j))
                    check(Math.abs(x-k.x(j)) >= w+k.width(j)/2 || Math.abs(y-k.y(j)) >= h+k.height(j)/2);
        }
    }

    public static void main(String[] args) {
        for (float span : new float[]{160, 1600f/9, 2249f/10.8f, 2352f/10.8f}) {
            TouchKeys k = new TouchKeys();
            k.span = span;
            for (int race : new int[]{0, RACE|NITROUS, RACE|DRAG, RACE|DRAG|WARMUP}) {
                k.setRace(race);
                layout(k);
            }
            check(!k.shown(Item.STEER) && k.shown(Item.GAS));

            // Menu: a quick tap lasts long enough to be read, then goes.
            k.setRace(0);
            k.down(0,k.x(Item.KEY_A),k.y(Item.KEY_A),1000);
            k.up(0);
            check(k.update(1010) && k.mask == A);
            check(!k.update(1100) && k.mask == 0);

            // Menu triggers use the same analog channels as the pedals.
            k.down(3,k.x(Item.KEY_LT),k.y(Item.KEY_LT),1200);
            k.update(1201);
            check(k.mask == LT);
            k.down(7,k.x(Item.KEY_RT),k.y(Item.KEY_RT),1210);
            k.update(1220);
            check(k.mask == (LT | RT));
            k.up(3);
            k.update(1400);
            check(k.mask == RT);
            k.setRace(RACE);
            k.update(1401);
            check(k.mask == 0 && !k.shown(Item.KEY_LT) && !k.shown(Item.KEY_RT));
            k.up(7);

            // Race: steering ramps to full lock and back, with the throttle held.
            k.setRace(RACE|NITROUS|KMH);
            float gx = k.x(Item.GAS), gy = k.y(Item.GAS);
            k.down(17,k.x(Item.STEER)+10,k.y(Item.STEER),2000);
            k.down(5,gx,gy+8,2000);
            check(k.update(2000) && k.mask == RT && k.lx > 0 && k.lx < 32767);
            for (int t = 2016; t < 2300; t += 16) k.update(t);
            check(k.lx == 32767 && k.mask == RT);
            k.move(17,k.x(Item.STEER)-10,k.y(Item.STEER),2300);
            for (int t = 2300; t < 2700; t += 16) k.update(t);
            check(k.lx == -32767);

            // Onto the bottle: one press of nitrous, however long the thumb rests there.
            k.move(5,gx,gy-9,3000);
            k.update(3010);
            check(k.mask == (RT|B));
            k.move(5,gx,gy-4,3200); // still inside its wider edge
            k.move(5,gx,gy-9,3210);
            k.update(3220);
            check(k.mask == RT);
            k.move(5,gx,gy+5,3300);
            k.move(5,gx,gy-9,3400);
            k.update(3410);
            check(k.mask == (RT|B));

            // The brake slides over to the throttle, which then stays.
            k.up(5);
            k.update(4000);
            k.down(5,k.x(Item.BRAKE),k.y(Item.BRAKE),4000);
            k.update(4100);
            check(k.mask == LT);
            k.move(5,gx,gy+5,4110);
            k.update(4200);
            check(k.mask == RT);
            k.move(5,k.x(Item.BRAKE),gy+5,4210);
            k.update(4300);
            check(k.mask == RT);

            // Pausing lets go of everything.
            check(k.setRace(0));
            for (int t = 4300; t < 4600; t += 16) k.update(t);
            check(k.mask == 0 && k.lx == 0);

            // Gears exist only in a drag race.
            k.up(5);
            k.up(17);
            k.setRace(RACE|DRAG);
            k.down(1,k.x(Item.SHIFT),k.y(Item.SHIFT)-8,5000);
            k.update(5001);
            check(k.mask == SHIFT_UP);
            k.clear();

            k.analogue = true;
            k.down(2,k.x(Item.STEER)+travel()/2,k.y(Item.STEER),6000);
            check(!k.update(6100) && Math.abs(k.lx-16384) < 5);
            k.up(2);
            k.update(6101);
            check(k.lx == 0);
            System.out.println("PASS span=" + span + " layouts, taps, steering, nitrous, slide, pause, gears");
        }
    }
}
