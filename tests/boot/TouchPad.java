package dev.ash.ruboot;

import android.content.SharedPreferences;
import android.graphics.Canvas;
import android.graphics.Paint;
import android.graphics.Typeface;
import android.view.MotionEvent;
import android.view.View;

final class TouchPad extends View {
    private final Boot owner;
    private final SharedPreferences prefs;
    private final Paint paint = new Paint(Paint.ANTI_ALIAS_FLAG);
    private boolean visibleKeys;
    private int held, togglePointer = -1;
    private float unit, span, top;

    TouchPad(Boot owner) {
        super(owner);
        this.owner = owner;
        prefs = owner.getSharedPreferences("controls", 0);
        visibleKeys = prefs.getBoolean("touch", false);
        paint.setTextAlign(Paint.Align.CENTER);
        paint.setTypeface(Typeface.DEFAULT_BOLD);
        setImportantForAccessibility(IMPORTANT_FOR_ACCESSIBILITY_NO);
    }

    @Override protected void onSizeChanged(int w, int h, int oldW, int oldH) {
        reset();
        unit = Math.min(h / 100f, w / 145f);
        span = w / unit;
        top = h - unit * 100;
    }

    private void key(Canvas c, float x, float y, float w, float h, String text, boolean down) {
        float r = Math.min(w,h) * .35f;
        paint.setStyle(Paint.Style.FILL);
        paint.setColor(down ? 0xd7caff32 : 0x76101820);
        c.drawRoundRect(x-w/2,y-h/2,x+w/2,y+h/2,r,r,paint);
        paint.setStyle(Paint.Style.STROKE);
        paint.setStrokeWidth(.24f);
        paint.setColor(down ? 0xffe6ff99 : 0x9fffffff);
        c.drawRoundRect(x-w/2,y-h/2,x+w/2,y+h/2,r,r,paint);
        paint.setStyle(Paint.Style.FILL);
        paint.setTextSize(text.length() > 2 ? 3f : 4.4f);
        paint.setColor(down ? 0xff101820 : 0xeaffffff);
        c.drawText(text,x,y-(paint.ascent()+paint.descent())/2,paint);
    }

    @Override protected void onDraw(Canvas c) {
        c.save();
        c.translate(0,top);
        c.scale(unit,unit);
        key(c,12,8,20,10,visibleKeys ? "СКРЫТЬ" : "ПАД",false);
        if (visibleKeys) {
            for (int i=0; i<TouchKeys.bits.length; i++)
                key(c, TouchKeys.center(i,span), TouchKeys.y[i], TouchKeys.width(i),
                    TouchKeys.height(i), TouchKeys.labels[i], (held & TouchKeys.bits[i]) != 0);
        }
        c.restore();
    }

    private void update(int mask) {
        if (held == mask) return;
        held = mask;
        owner.touch(mask);
        invalidate();
    }

    void reset() {
        togglePointer = -1;
        update(0);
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
        if (action == MotionEvent.ACTION_DOWN && Math.abs(event.getX()/unit-12) <= 10
                && Math.abs((event.getY()-top)/unit-8) <= 5) {
            togglePointer = event.getPointerId(0);
            visibleKeys = !visibleKeys;
            prefs.edit().putBoolean("touch", visibleKeys).apply();
            invalidate();
        }
        int mask = 0;
        if (visibleKeys) {
            for (int i=0; i<event.getPointerCount(); i++) {
                if (action == MotionEvent.ACTION_POINTER_UP && i == event.getActionIndex()) continue;
                if (event.getPointerId(i) == togglePointer) continue;
                mask |= TouchKeys.hit(event.getX(i)/unit,(event.getY(i)-top)/unit,span);
            }
        }
        if (action == MotionEvent.ACTION_POINTER_UP &&
                event.getPointerId(event.getActionIndex()) == togglePointer) togglePointer = -1;
        update(mask);
        return true;
    }
}
