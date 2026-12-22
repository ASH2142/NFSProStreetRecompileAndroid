package dev.ash.ruboot;

import android.content.SharedPreferences;
import android.graphics.Canvas;
import android.graphics.Paint;
import android.graphics.Typeface;
import android.view.MotionEvent;
import android.view.View;

import static dev.ash.ruboot.TouchKeys.*;

final class TouchPad extends View {
    private final Boot owner;
    private final SharedPreferences prefs;
    private final Paint p = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final TouchKeys keys = new TouchKeys();
    private boolean visibleKeys;
    private float unit, span, top;
    private static final String[] LEVELS = {"50%", "75%", "100%"};
    private int level;

    TouchPad(Boot owner) {
        super(owner);
        this.owner = owner;
        prefs = owner.getSharedPreferences("controls", 0);
        visibleKeys = prefs.getBoolean("touch", false);
        level = prefs.getInt("opacity", 1);
        p.setTextAlign(Paint.Align.CENTER);
        p.setTypeface(Typeface.DEFAULT_BOLD);
        setImportantForAccessibility(IMPORTANT_FOR_ACCESSIBILITY_NO);
    }

    @Override protected void onSizeChanged(int w, int h, int oldW, int oldH) {
        reset();
        unit = Math.min(h / 100f, w / 160f);
        span = w / unit;
        top = (h - unit * 100)/2;
    }

    private void color(int argb) {
        p.setColor(argb);
        p.setAlpha(p.getAlpha() * (level+2) / 4);
    }

    private void key(Canvas c, float cx, float cy, float w, float h,
                     String text, int bit) {
        boolean down = (keys.mask & bit) != 0;
        boolean pedal = bit == LT || bit == RT;
        float r = w == h ? w/2 : 3.7f;
        c.save();
        c.translate(cx, cy);
        p.setStyle(Paint.Style.FILL);
        // Keep the speedometer visible even while the brake is held.
        if (pedal) color(down ? 0x4ac5ff15 : 0x3810151b);
        else color(down ? 0xf0c5ff15 : 0xb010151b);
        c.drawRoundRect(-w/2,-h/2,w/2,h/2,r,r,p);
        p.setStyle(Paint.Style.STROKE);
        p.setStrokeWidth(pedal && down ? .9f : .32f);
        color(pedal && down ? 0xffc5ff15 : down ? 0xffffffff : 0xb5ffffff);
        c.drawRoundRect(-w/2,-h/2,w/2,h/2,r,r,p);
        boolean icon = bit == 4096 || bit == 8192 || bit == 16384;
        color(down ? 0xff10151b : 0xffffffff);
        if (pedal) {
            c.save();
            c.translate(0,-2.5f);
            float a = bit == LT ? 5.7f : 4.2f, b = bit == LT ? 4.2f : 7;
            p.setStrokeWidth(.5f);
            color(down ? 0xd8c5ff15 : 0x88ffffff);
            c.drawRoundRect(-a,-b,a,b,1.3f,1.3f,p);
            color(bit == LT ? 0xaaff9176 : 0xbfc5ff15);
            for (float dy = -b+2; dy < b-1; dy+=2)
                c.drawLine(-a+1.6f,dy,a-1.6f,dy,p);
            c.restore();
        } else if (icon) {
            p.setStrokeWidth(.65f);
            c.save();
            c.translate(0,-1.7f);
            if (bit == 4096) {
                c.drawCircle(0,0,2.9f,p);
                c.drawArc(-4.4f,-4.4f,4.4f,4.4f,-40,80,false,p);
                c.drawArc(-4.4f,-4.4f,4.4f,4.4f,140,80,false,p);
                c.drawLine(0,-1.8f,0,.5f,p);
                c.drawPoint(0,1.5f,p);
            } else if (bit == 8192) {
                c.rotate(30);
                color(down ? 0xff10151b : 0xffc5ff15);
                c.drawRoundRect(-2.2f,-2.4f,2.2f,3.8f,1.4f,1.4f,p);
                c.drawLine(0,-2.4f,0,-4,p);
                c.drawLine(-1.3f,-4,1.3f,-4,p);
                c.drawLine(-2.2f,0,2.2f,0,p);
            } else {
                c.drawRoundRect(-4,-2.5f,4,2.7f,1,1,p);
                c.drawCircle(0,0,1.6f,p);
                c.drawLine(-2,-3.6f,2,-3.6f,p);
            }
            c.restore();
        }
        p.setStyle(Paint.Style.FILL);
        color(pedal ? 0xccffffff : down ? 0xff10151b : 0xffffffff);
        p.setTextSize(pedal || icon || text.length() > 2 ? 3f : 4.1f);
        float offset = pedal ? h/2-3.6f : icon ? 4.1f : 0;
        c.drawText(text,0,offset-(p.ascent()+p.descent())/2,p);
        c.restore();
    }

    private void stick(Canvas c) {
        boolean active = (keys.mask & STICK) != 0;
        p.setStyle(Paint.Style.FILL);
        color(0x3610151b);
        c.drawCircle(CX,CY,19,p);
        p.setStyle(Paint.Style.STROKE);
        p.setStrokeWidth(.35f);
        color(0xbaffffff);
        c.drawCircle(CX,CY,19,p);
        for (int i=0;i<4;i++) {
            c.drawLine(CX,CY-17,CX,CY-14,p);
            c.rotate(90,CX,CY);
        }
        float x = CX+keys.lx*RADIUS/32767f, y = CY-keys.ly*RADIUS/32767f;
        p.setStyle(Paint.Style.FILL);
        color(active ? 0x80c5ff15 : 0x69eff2f4);
        c.drawCircle(x,y,7.8f,p);
        p.setStyle(Paint.Style.STROKE);
        p.setStrokeWidth(.65f);
        color(active ? 0xffc5ff15 : 0xaaeff2f4);
        c.drawCircle(x,y,7.8f,p);
        p.setStyle(Paint.Style.FILL);
        color(0xff263038);
        for (int i=-1;i<=1;i++) c.drawCircle(x+i*2.7f,y,.65f,p);
    }

    @Override protected void onDraw(Canvas c) {
        c.save();
        c.translate(0,top);
        c.scale(unit,unit);
        key(c,12,8,20,10,visibleKeys ? "СКРЫТЬ" : "ПАД",0);
        if (visibleKeys) {
            key(c,span-46,8,17,10,LEVELS[level],0);
            stick(c);
            for (int i=0; i<bits.length; i++)
                key(c,center(i,span),y[i],width(i),height(i),labels[i],bits[i]);
        }
        c.restore();
    }

    void reset() {
        if (keys.mask == 0) return;
        keys.clear();
        owner.touch(keys);
        invalidate();
    }

    void gamepadUsed() {
        if (visibleKeys && keys.mask == 0) {
            visibleKeys = false;
            invalidate();
        }
    }

    @Override public void onWindowFocusChanged(boolean focus) {
        super.onWindowFocusChanged(focus);
        if (!focus) reset();
    }

    @Override public boolean onTouchEvent(MotionEvent event) {
        int action = event.getActionMasked();
        if (action == MotionEvent.ACTION_CANCEL || action == MotionEvent.ACTION_UP) {
            reset();
            return true;
        }
        int index = event.getActionIndex();
        float px = event.getX(index)/unit, py = (event.getY(index)-top)/unit;
        if (action == MotionEvent.ACTION_DOWN) {
            reset();
            if (Math.abs(py-8) <= 5 && Math.abs(px-12) <= 10) {
                visibleKeys = !visibleKeys;
                prefs.edit().putBoolean("touch", visibleKeys).apply();
                invalidate();
                return true;
            }
            if (visibleKeys && Math.abs(py-8) <= 5 && Math.abs(px-(span-46)) <= 8.5f) {
                level = (level+1)%LEVELS.length;
                prefs.edit().putInt("opacity", level).apply();
                invalidate();
                return true;
            }
        }
        if (!visibleKeys) return true;
        int previous = keys.mask, x0 = keys.lx, y0 = keys.ly;
        if (action == MotionEvent.ACTION_DOWN || action == MotionEvent.ACTION_POINTER_DOWN)
            keys.down(event.getPointerId(index),px,py,span);
        else if (action == MotionEvent.ACTION_POINTER_UP)
            keys.up(event.getPointerId(index));
        else if (action == MotionEvent.ACTION_MOVE)
            for (int i=0;i<event.getPointerCount();i++)
                keys.move(event.getPointerId(i),event.getX(i)/unit,(event.getY(i)-top)/unit);
        if (previous != keys.mask || x0 != keys.lx || y0 != keys.ly) {
            owner.touch(keys);
            invalidate();
        }
        return true;
    }
}
