package dev.ash.ruboot;

import android.content.SharedPreferences;
import android.graphics.Canvas;
import android.graphics.Paint;
import android.graphics.Path;
import android.graphics.Typeface;
import android.os.SystemClock;
import android.view.InputDevice;
import android.view.MotionEvent;
import android.view.View;

import dev.ash.ruboot.TouchKeys.Item;
import static dev.ash.ruboot.TouchKeys.*;

// Draws the controls of the current screen: a race gets steering, pedals and four
// small buttons, menus get a direction pad and the face buttons. A physical gamepad
// hides everything, a touch brings it back.
final class TouchPad extends View {
    private static final int BACK_COLOR = 0x1e1e1e, BORDER = 0xb6b9b8, PRESSED = 0x4c5054,
            ACCENT = 0xc5e03a, WHITE = 0xffffff, RED = 0xd32c37;
    private static final int[] LEVELS = {50, 75, 100};
    private static final float ROW_W = 34, ROW_H = 8.5f;

    private final Boot owner;
    private final SharedPreferences prefs;
    // Text sizes are a few scaled units: keep glyph advances unrounded.
    private final Paint p = new Paint(Paint.ANTI_ALIAS_FLAG | Paint.SUBPIXEL_TEXT_FLAG
            | Paint.LINEAR_TEXT_FLAG);
    private final Path path = new Path();
    private final TouchKeys keys = new TouchKeys();
    final Speedo speedo;
    private boolean on, settings, showFps, noShot, mapOn, mapRestored;
    private float unit = 1, top;
    private int level;
    private String speed = "-- fps";

    TouchPad(Boot owner) {
        super(owner);
        this.owner = owner;
        prefs = owner.getSharedPreferences("controls", 0);
        level = Math.max(0, Math.min(LEVELS.length-1, prefs.getInt("opacity", 1)));
        showFps = prefs.getBoolean("fps", true);
        keys.analogue = prefs.getBoolean("analogue", false);
        on = !gamepadConnected();
        p.setTextAlign(Paint.Align.CENTER);
        p.setTypeface(Typeface.DEFAULT_BOLD);
        p.setStrokeCap(Paint.Cap.ROUND);
        p.setStrokeJoin(Paint.Join.ROUND);
        speedo = new Speedo(owner);
        setImportantForAccessibility(IMPORTANT_FOR_ACCESSIBILITY_NO);
    }

    private static boolean gamepadConnected() {
        for (int id : InputDevice.getDeviceIds()) {
            InputDevice d = InputDevice.getDevice(id);
            if (d != null && !d.isVirtual() && d.supportsSource(InputDevice.SOURCE_GAMEPAD)
                    && d.supportsSource(InputDevice.SOURCE_JOYSTICK)) return true;
        }
        return false;
    }

    boolean active() { return on; }

    @Override protected void onSizeChanged(int w, int h, int oldW, int oldH) {
        reset();
        unit = Math.min(h / 100f, w / 160f);
        keys.span = w / unit;
        top = (h - unit * 100)/2;
    }

    void hud(int[] v) {
        boolean empty = (v[0] & NO_SHOT) != 0 || (v[0] & NITROUS) != 0 && v[8] <= 0 && v[9] < 995;
        if (keys.setRace(v[0]) || empty != noShot) {
            noShot = empty;
            if ((keys.race & RACE) != 0) settings = false;
            apply();
            invalidate();
        }
        if ((keys.race & RACE) != 0) {
            boolean map = (v[0] & MAP_ON) != 0;
            // The game only saves this setting with the profile, so a choice made here can be
            // lost on exit: it is remembered and put back once per launch.
            if (on && !mapRestored) {
                mapRestored = true;
                boolean want = prefs.getBoolean("minimap", true);
                if (map != want) owner.map(want);
            }
            if (map != mapOn) { mapOn = map; if (settings) invalidate(); }
        }
        boolean show = on && (keys.race & RACE) != 0 && (keys.race & WARMUP) == 0;
        speedo.setVisibility(show ? VISIBLE : GONE);
        if (show) speedo.show(v);
    }

    private final Runnable step = new Runnable() {
        @Override public void run() { apply(); }
    };

    private void apply() {
        int before = keys.mask, x = keys.lx;
        boolean busy = keys.update(SystemClock.uptimeMillis());
        if (before != keys.mask || x != keys.lx) {
            owner.touch(keys);
            invalidate();
        }
        removeCallbacks(step);
        if (busy) postOnAnimation(step);
    }

    void reset() {
        keys.clear();
        removeCallbacks(step);
        owner.touch(keys);
        invalidate();
    }

    void gamepadUsed() {
        if (!on || keys.mask != 0) return;
        on = settings = false;
        reset();
    }

    void speed(long frames, long nanos) {
        String text = frames <= 0 || nanos <= 0 ? "-- fps" : String.format(java.util.Locale.ROOT,
                "%.0f fps  %.1f ms", frames * 1e9 / nanos, nanos / 1e6 / frames);
        if (text.equals(speed)) return;
        speed = text;
        if (showFps) invalidate();
    }

    // ---- drawing ----

    private void color(int rgb, int alpha) {
        p.setColor(alpha * LEVELS[level] / 100 << 24 | rgb);
    }
    private void fill(int rgb, int alpha) { p.setStyle(Paint.Style.FILL); color(rgb, alpha); }
    private void stroke(int rgb, int alpha, float width) {
        p.setStyle(Paint.Style.STROKE);
        p.setStrokeWidth(width);
        color(rgb, alpha);
    }

    private void plate(Canvas c, float w, float h, float r, boolean border, boolean down) {
        fill(down ? PRESSED : BACK_COLOR, border ? 200 : 130);
        c.drawRoundRect(-w/2,-h/2,w/2,h/2,r,r,p);
        if (!border) return;
        stroke(BORDER, 255, .7f);
        c.drawRoundRect(-w/2,-h/2,w/2,h/2,r,r,p);
    }

    private void rows(Canvas c, float half, float first, int count) {
        stroke(ACCENT, 255, .5f);
        for (int i = 0; i < count; i++) c.drawLine(-half,first+3*i,half,first+3*i,p);
    }

    private void chevron(Canvas c, float dx, float dy, float size) { // points to (dx,dy)
        path.rewind();
        path.moveTo((-dx*.45f-dy)*size,(-dy*.45f+dx)*size);
        path.lineTo(dx*.45f*size,dy*.45f*size);
        path.lineTo((-dx*.45f+dy)*size,(-dy*.45f-dx)*size);
        c.drawPath(path,p);
    }

    private void text(Canvas c, String s, float size) {
        p.setTextSize(size);
        c.drawText(s,0,-(p.ascent()+p.descent())/2,p);
    }

    private void bottle(Canvas c, int rgb) {
        fill(rgb, 255);
        c.drawRoundRect(-1.7f,-1.6f,1.7f,4,1.2f,1.2f,p);
        c.drawRect(-.6f,-3,.6f,-1,p);
        c.drawRoundRect(-1.3f,-4,1.3f,-2.9f,.5f,.5f,p);
        fill(BACK_COLOR, 255);
        path.rewind();
        path.moveTo(.6f,-1); path.lineTo(-1,1.6f); path.lineTo(-.1f,1.6f);
        path.lineTo(-.6f,3.4f); path.lineTo(1,.8f); path.lineTo(.1f,.8f);
        path.close();
        c.drawPath(path,p);
    }

    private void icon(Canvas c, Item i) {
        switch (i) {
            case GEAR:
                stroke(WHITE, 255, 1);
                c.drawCircle(0,0,1.55f,p);
                for (int k = 0; k < 8; k++) {
                    c.drawLine(0,-2.1f,0,-2.5f,p);
                    c.rotate(45);
                }
                break;
            case PAUSE:
                fill(WHITE, 255);
                c.drawRect(-1.5f,-1.8f,-.5f,1.8f,p);
                c.drawRect(.5f,-1.8f,1.5f,1.8f,p);
                break;
            case VIEW:
                stroke(WHITE, 255, .5f);
                c.drawRoundRect(-2.2f,-1.3f,2.2f,1.7f,.5f,.5f,p);
                c.drawCircle(0,.2f,.9f,p);
                c.drawLine(-.7f,-1.9f,.7f,-1.9f,p);
                break;
            case RESET:
                stroke(WHITE, 255, .55f);
                c.drawArc(-1.8f,-1.8f,1.8f,1.8f,-20,-290,false,p);
                fill(WHITE, 255);
                path.rewind();
                path.moveTo(2.4f,-2.2f); path.lineTo(2.4f,-.1f); path.lineTo(.4f,-.4f);
                path.close();
                c.drawPath(path,p);
                break;
            case LOOK: // rear-view mirror
                fill(ACCENT, 255);
                c.drawRoundRect(-3.2f,-.4f,3.2f,2.2f,1.1f,1.1f,p);
                c.drawRect(-.35f,-2.2f,.35f,0,p);
                c.drawRoundRect(-1.4f,-2.7f,1.4f,-1.9f,.4f,.4f,p);
                break;
            case HANDBRAKE: // lever on its base
                stroke(ACCENT, 255, 1.3f);
                c.drawLine(-1.2f,1,2.2f,-2.3f,p);
                fill(ACCENT, 255);
                c.drawRoundRect(-3,1.4f,3,2.6f,.5f,.5f,p);
                break;
            case BRAKE:
                rows(c, 9.6f, -6, 5);
                break;
            case GAS:
                boolean nitrous = (keys.race & NITROUS) != 0;
                rows(c, 4.8f, nitrous ? -1.4f : -7.4f, nitrous ? 5 : 7);
                if (nitrous) {
                    c.translate(0,-7.8f);
                    bottle(c, noShot ? BORDER : ACCENT);
                }
                break;
            case SHIFT:
                stroke(ACCENT, 255, .5f);
                c.translate(0,-8.8f);
                chevron(c,0,-1,2.4f);
                c.translate(0,17.6f);
                chevron(c,0,1,2.4f);
                c.translate(0,-8.8f);
                stroke(BORDER, 255, .5f);
                c.drawLine(-1.8f,-1.7f,-1.8f,1.7f,p);
                c.drawLine(0,-1.7f,0,1.7f,p);
                c.drawLine(1.8f,-1.7f,1.8f,0,p);
                c.drawLine(-1.8f,0,1.8f,0,p);
                break;
            case PAD_UP: stroke(ACCENT,255,.6f); chevron(c,0,-1,2); break;
            case PAD_DOWN: stroke(ACCENT,255,.6f); chevron(c,0,1,2); break;
            case PAD_LEFT: stroke(ACCENT,255,.6f); chevron(c,-1,0,2); break;
            case PAD_RIGHT: stroke(ACCENT,255,.6f); chevron(c,1,0,2); break;
            // Colours of the prompts in the game's own menus.
            case KEY_A: fill(0x7ed957, 255); text(c,"A",5); break;
            case KEY_B: fill(0xff6259, 255); text(c,"B",5); break;
            case KEY_X: fill(0x5cabff, 255); text(c,"X",5); break;
            case KEY_Y: fill(0xffd23f, 255); text(c,"Y",5); break;
            case KEY_LT: fill(WHITE, 255); text(c,"LT",3.4f); break;
            case KEY_RT: fill(WHITE, 255); text(c,"RT",3.4f); break;
            case KEY_LB: fill(WHITE, 255); text(c,"LB",3.4f); break;
            case KEY_RB: fill(WHITE, 255); text(c,"RB",3.4f); break;
            case KEY_START: fill(WHITE, 255); text(c,"START",3.2f); break;
            default: break;
        }
    }

    private boolean pressed(Item i) {
        switch (i) {
            case PAUSE: case KEY_START: return (keys.mask & START) != 0;
            case VIEW: case KEY_X: return (keys.mask & TouchKeys.X) != 0;
            case RESET: return (keys.mask & BACK) != 0;
            case LOOK: case KEY_Y: return (keys.mask & TouchKeys.Y) != 0;
            case HANDBRAKE: case KEY_A: return (keys.mask & A) != 0;
            case KEY_B: return (keys.mask & B) != 0;
            case KEY_LT: case BRAKE: return (keys.mask & LT) != 0;
            case KEY_RT: case GAS: return (keys.mask & RT) != 0;
            case SHIFT: return (keys.mask & (SHIFT_UP|SHIFT_DOWN)) != 0;
            case PAD_UP: return (keys.mask & UP) != 0;
            case PAD_DOWN: return (keys.mask & DOWN) != 0;
            case PAD_LEFT: return (keys.mask & LEFT) != 0;
            case PAD_RIGHT: return (keys.mask & RIGHT) != 0;
            case KEY_LB: return (keys.mask & LB) != 0;
            case KEY_RB: return (keys.mask & RB) != 0;
            default: return i == Item.GEAR && settings;
        }
    }

    private void steering(Canvas c) {
        float x = keys.x(Item.STEER), y = keys.y(Item.STEER);
        for (int side = -1; side <= 1; side += 2) {
            c.save();
            if (keys.analogue) c.translate(x+side*22.4f,y);
            else {
                c.translate(x+side*plateOffset(),y);
                plate(c,plateWidth(),keys.height(Item.STEER),5,true,keys.want*side > 0);
            }
            stroke(ACCENT, 255, .5f);
            chevron(c,side,0,3);
            c.restore();
        }
        if (!keys.analogue) return;
        c.save();
        c.translate(x+keys.steering()*travel(),y);
        plate(c,20.6f,20.6f,10.3f,true,false);
        fill(ACCENT, 255);
        c.drawCircle(0,0,4.3f,p);
        c.restore();
    }

    private float rowX() { return keys.column() + 7; }
    private float rowY(int i) { return 9 + i * (ROW_H + 1); }
    private String row(int i) {
        return i == 0 ? Lang.t("Руль: ", "Steering: ") + (keys.analogue ? Lang.t("джойстик", "joystick") : Lang.t("кнопки", "buttons"))
                : i == 1 ? Lang.t("Видимость: ", "Visibility: ") + LEVELS[level] + "%"
                : i == 2 ? "FPS: " + (showFps ? Lang.t("вкл", "on") : Lang.t("выкл", "off"))
                : Lang.t("Карта: ", "Map: ") + (mapOn ? Lang.t("вкл", "on") : Lang.t("выкл", "off"));
    }
    // The minimap belongs to the game and can only be changed in a race.
    private int rows() { return (keys.race & RACE) != 0 ? 4 : 3; }

    private void counter(Canvas c) {
        float x = rowX(), w = 27, h = 5.4f, y = .8f;
        p.setStyle(Paint.Style.FILL);
        p.setColor(0x99000000);
        c.drawRect(x,y,x+w,y+h,p);
        p.setColor(0xffffffff);
        p.setTypeface(Typeface.create(Typeface.MONOSPACE, Typeface.BOLD));
        p.setTextSize(2.9f);
        c.drawText(speed,x+w/2,y+h/2-(p.ascent()+p.descent())/2,p);
        p.setTypeface(Typeface.DEFAULT_BOLD);
    }

    @Override protected void onDraw(Canvas c) {
        c.save();
        c.translate(0,top);
        c.scale(unit,unit);
        if (showFps) counter(c);
        if (on) for (Item i : ITEMS) {
            if (!keys.shown(i)) continue;
            if (i == Item.STEER) { steering(c); continue; }
            c.save();
            c.translate(keys.x(i),keys.y(i));
            float w = keys.width(i), h = keys.height(i);
            boolean big = i == Item.BRAKE || i == Item.GAS || i == Item.SHIFT;
            plate(c,w,h,big ? 5 : h/2,i.ordinal() > Item.RESET.ordinal(),pressed(i));
            icon(c,i);
            c.restore();
        }
        if (on && settings) for (int i = 0; i < rows(); i++) {
            c.save();
            c.translate(rowX()+ROW_W/2,rowY(i)+ROW_H/2);
            p.setStyle(Paint.Style.FILL);
            p.setColor(0xe61e1e1e);
            c.drawRoundRect(-ROW_W/2,-ROW_H/2,ROW_W/2,ROW_H/2,2.5f,2.5f,p);
            p.setColor(0xffffffff);
            text(c,row(i),3.1f);
            c.restore();
        }
        c.restore();
    }

    // ---- touch ----

    @Override public void onWindowFocusChanged(boolean focus) {
        super.onWindowFocusChanged(focus);
        if (!focus) reset();
    }

    private boolean tapSettings(float px, float py) {
        if (keys.hit(px,py) == Item.GEAR) {
            settings = !settings;
            invalidate();
            return true;
        }
        if (!settings) return false;
        for (int i = 0; i < rows(); i++) {
            if (px < rowX() || px > rowX()+ROW_W || py < rowY(i) || py > rowY(i)+ROW_H) continue;
            if (i == 0) {
                keys.clear();
                keys.analogue = !keys.analogue;
                owner.touch(keys);
            } else if (i == 1) level = (level+1)%LEVELS.length;
            else if (i == 2) showFps = !showFps;
            else {
                owner.map(!mapOn);
                prefs.edit().putBoolean("minimap", !mapOn).apply();
            }
            prefs.edit().putBoolean("analogue", keys.analogue).putInt("opacity", level)
                    .putBoolean("fps", showFps).apply();
            invalidate();
            return true;
        }
        settings = false;
        invalidate();
        return false;
    }

    @Override public boolean onTouchEvent(MotionEvent event) {
        int action = event.getActionMasked();
        long now = SystemClock.uptimeMillis();
        if (action == MotionEvent.ACTION_CANCEL) { reset(); return true; }
        int index = event.getActionIndex();
        float px = event.getX(index)/unit, py = (event.getY(index)-top)/unit;
        if (!on) { // the first touch only brings the controls back
            if (action == MotionEvent.ACTION_DOWN) { on = true; invalidate(); }
            return true;
        }
        if (action == MotionEvent.ACTION_DOWN || action == MotionEvent.ACTION_POINTER_DOWN) {
            if (!tapSettings(px,py)) keys.down(event.getPointerId(index),px,py,now);
        } else if (action == MotionEvent.ACTION_POINTER_UP || action == MotionEvent.ACTION_UP)
            keys.up(event.getPointerId(index));
        else if (action == MotionEvent.ACTION_MOVE)
            for (int i=0;i<event.getPointerCount();i++)
                keys.move(event.getPointerId(i),event.getX(i)/unit,(event.getY(i)-top)/unit,now);
        apply();
        return true;
    }

    // ---- speedometer ----

    // The pedals cover the game's own gauges, so it leaves them out and this one shows
    // the same values. A view of its own: only this small area is redrawn.
    final class Speedo extends View {
        private static final float W = 48, H = 14.4f;
        private static final int BARS = 45;
        private final int[] now = new int[VALUES];

        Speedo(Boot owner) {
            super(owner);
            setVisibility(GONE);
            setImportantForAccessibility(IMPORTANT_FOR_ACCESSIBILITY_NO);
        }

        @Override public boolean onTouchEvent(MotionEvent event) { return false; }

        @Override protected void onMeasure(int w, int h) {
            float u = Math.min(MeasureSpec.getSize(h)/100f, MeasureSpec.getSize(w)/160f);
            setMeasuredDimension(Math.round(W*u), Math.round(H*u));
        }

        void show(int[] v) {
            setTranslationX((keys.span-32.4f-W/2)*unit);
            setTranslationY(top+(41.7f-H/2)*unit);
            boolean same = true;
            for (int i = 0; i < VALUES; i++) {
                int n = i == 3 ? bar(v[3],v[4]) : i == 9 ? v[9]/17 : v[i];
                if (now[i] != n) { now[i] = n; same = false; }
            }
            if (!same) invalidate();
        }

        private int bar(int rpm, int most) {
            return most <= 0 ? 0 : Math.max(0,Math.min(BARS,Math.round(rpm*(float)BARS/most)));
        }

        private void label(Canvas c, String s, float x, float y, float size, int rgb) {
            p.setStyle(Paint.Style.FILL);
            p.setColor(0xff000000|rgb);
            p.setTextSize(size);
            c.drawText(s,x,y-(p.ascent()+p.descent())/2,p);
        }

        @Override protected void onDraw(Canvas c) {
            c.scale(unit,unit);
            fill(BACK_COLOR, 220);
            c.drawRoundRect(0,0,W,H,3.6f,3.6f,p);
            p.setTypeface(Typeface.create(Typeface.MONOSPACE, Typeface.BOLD));
            int gear = now[2];
            label(c,gear == 0 ? "R" : gear == 1 ? "N" : Integer.toString(gear-1),4.6f,4.8f,5,ACCENT);
            label(c,Integer.toString(Math.min(now[1],999)),13,4.8f,6.4f,WHITE);
            p.setTypeface(Typeface.DEFAULT_BOLD);
            label(c,(now[0]&KMH) != 0 ? Lang.t("км/ч", "km/h") : "mph",21.8f,5.8f,2.2f,BORDER);
            if ((now[0]&NITROUS) != 0) {
                p.setStyle(Paint.Style.FILL);
                p.setColor(0xff45494d);
                c.drawRoundRect(26,3,36,4.4f,.7f,.7f,p);
                boolean empty = (now[0]&NO_SHOT) != 0;
                p.setColor(0xff000000 | (empty ? RED : ACCENT));
                float part = empty ? 1 : Math.min(1,now[9]/58f);
                if (part > .08f) c.drawRoundRect(26,3,26+10*part,4.4f,.7f,.7f,p);
                label(c,"×"+now[8],38.2f,3.7f,2.6f,WHITE);
            }
            int red = bar(now[5],now[4]), from = bar(now[6],now[4]), to = bar(now[7],now[4]);
            p.setStyle(Paint.Style.FILL);
            for (int i = 0; i < BARS; i++) {
                boolean lit = i < now[3], perfect = now[7] > 0 && i >= from && i < Math.max(to,from+1);
                p.setColor(perfect ? lit ? 0xffc5e03a : 0xff6f7a26 : i >= red
                        ? lit ? 0xffd32c37 : 0xff53272a : lit ? 0xffe4e7e6 : 0xff45494d);
                c.drawRect(3+i*.83f,8.4f,3.45f+i*.83f,12.4f,p);
            }
            label(c,"ABS",44,3.7f,2.1f,(now[0]&ABS) != 0 ? ACCENT : 0x7c8082);
            label(c,"SM",44,7.2f,2.1f,(now[0]&STABILITY) != 0 ? ACCENT : 0x7c8082);
            label(c,"TC",44,10.7f,2.1f,(now[0]&TRACTION) != 0 ? ACCENT : 0x7c8082);
        }
    }
}
