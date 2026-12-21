package dev.ash.ruboot;

import android.app.Activity;
import android.os.Bundle;
import android.view.*;

public class Boot extends Activity implements SurfaceHolder.Callback {
    private native void run(String files, String data, String libs, int seconds, boolean a2dp);
    private native void surface(Surface surface);
    private static boolean started;
    private native void buttons(int mask);
    private native void axes(int lx, int ly, int rx, int ry, int lt, int rt);

    // Digital key events (gamepad buttons and debug keyboard controls).
    private int keyMask;
    // D-pad delivered as HAT_X/HAT_Y through a generic motion event.
    private int hatMask;
    // Analog values read from the physical gamepad.
    private int stickLx, stickLy, stickRx, stickRy, analogLt, analogRt;
    // Keyboard fallback for injecting driving controls through adb or a keyboard.
    // A key-down latches the control, so one adb keyevent holds it indefinitely:
    // W gas, S brake/reverse, Q steer left, E steer right, T centre steering,
    // R release gas and brake.
    private int debugLt, debugRt, debugSteer;

    private void pushButtons() {
        buttons(keyMask | hatMask);
    }

    private void pushAxes() {
        int lt = Math.max(analogLt, debugLt);
        int rt = Math.max(analogRt, debugRt);
        int lx = debugSteer != 0 ? debugSteer : stickLx;
        axes(lx, stickLy, stickRx, stickRy, lt, rt);
    }

    private static int axisInt(MotionEvent event, int axis) {
        float v = event.getAxisValue(axis);
        if (!Float.isFinite(v))
            return 0;
        return Math.max(-32768, Math.min(32767, Math.round(v * 32767f)));
    }

    private static int trigger(MotionEvent event, int axis) {
        float v = event.getAxisValue(axis);
        if (!Float.isFinite(v) || v <= 0f)
            return 0;
        return Math.max(0, Math.min(255, Math.round(Math.min(1f, v) * 255f)));
    }

    private void updateMotion(MotionEvent event) {
        int lx = axisInt(event, MotionEvent.AXIS_X);
        int ly = axisInt(event, MotionEvent.AXIS_Y);
        int rx = axisInt(event, MotionEvent.AXIS_Z);
        int ry = axisInt(event, MotionEvent.AXIS_RZ);
        // A small centre dead zone avoids stick drift.
        if (Math.abs(lx) < 1400) lx = 0;
        if (Math.abs(ly) < 1400) ly = 0;
        if (Math.abs(rx) < 1400) rx = 0;
        if (Math.abs(ry) < 1400) ry = 0;
        int lt = trigger(event, MotionEvent.AXIS_BRAKE);
        int rt = trigger(event, MotionEvent.AXIS_GAS);
        float hx = event.getAxisValue(MotionEvent.AXIS_HAT_X);
        float hy = event.getAxisValue(MotionEvent.AXIS_HAT_Y);
        int hat = 0;
        if (hx < -0.5f) hat |= 4;
        if (hx > 0.5f) hat |= 8;
        if (hy < -0.5f) hat |= 1;
        if (hy > 0.5f) hat |= 2;
        boolean changed = lx != stickLx || ly != stickLy || rx != stickRx || ry != stickRy
                || lt != analogLt || rt != analogRt;
        boolean hatChanged = hat != hatMask;
        stickLx = lx;
        stickLy = ly;
        stickRx = rx;
        stickRy = ry;
        analogLt = lt;
        analogRt = rt;
        hatMask = hat;
        if (changed)
            pushAxes();
        if (hatChanged)
            pushButtons();
    }

    @Override public boolean dispatchGenericMotionEvent(MotionEvent event) {
        int source = event.getSource();
        if ((source & InputDevice.SOURCE_JOYSTICK) == InputDevice.SOURCE_JOYSTICK
                && event.getAction() == MotionEvent.ACTION_MOVE) {
            updateMotion(event);
            return true;
        }
        return super.dispatchGenericMotionEvent(event);
    }

    @Override public boolean dispatchKeyEvent(KeyEvent event) {
        if (!started) return super.dispatchKeyEvent(event);
        boolean down = event.getAction() == KeyEvent.ACTION_DOWN;
        boolean debug = false;
        int bit;
        switch (event.getKeyCode()) {
            case KeyEvent.KEYCODE_DPAD_UP: bit = 1; break;
            case KeyEvent.KEYCODE_DPAD_DOWN: bit = 2; break;
            case KeyEvent.KEYCODE_DPAD_LEFT: bit = 4; break;
            case KeyEvent.KEYCODE_DPAD_RIGHT: bit = 8; break;
            case KeyEvent.KEYCODE_BUTTON_START: bit = 16; break;
            case KeyEvent.KEYCODE_BUTTON_SELECT:
            case KeyEvent.KEYCODE_BACK: bit = 32; break;
            case KeyEvent.KEYCODE_BUTTON_THUMBL: bit = 64; break;
            case KeyEvent.KEYCODE_BUTTON_THUMBR: bit = 128; break;
            case KeyEvent.KEYCODE_BUTTON_L1: bit = 256; break;
            case KeyEvent.KEYCODE_BUTTON_R1: bit = 512; break;
            case KeyEvent.KEYCODE_BUTTON_A: bit = 4096; break;
            case KeyEvent.KEYCODE_BUTTON_B: bit = 8192; break;
            case KeyEvent.KEYCODE_BUTTON_X: bit = 16384; break;
            case KeyEvent.KEYCODE_BUTTON_Y: bit = 32768; break;
            case KeyEvent.KEYCODE_W:
            case KeyEvent.KEYCODE_S:
            case KeyEvent.KEYCODE_Q:
            case KeyEvent.KEYCODE_E:
            case KeyEvent.KEYCODE_R:
            case KeyEvent.KEYCODE_T:
                debug = true;
                bit = 0;
                break;
            default: return super.dispatchKeyEvent(event);
        }
        if (event.getRepeatCount() != 0)
            return true;
        if (debug) {
            if (!down)
                return true;
            int code = event.getKeyCode();
            if (code == KeyEvent.KEYCODE_W) {
                debugRt = 255;
                debugLt = 0;
            } else if (code == KeyEvent.KEYCODE_S) {
                debugLt = 255;
                debugRt = 0;
            } else if (code == KeyEvent.KEYCODE_Q) {
                debugSteer = -32768;
            } else if (code == KeyEvent.KEYCODE_E) {
                debugSteer = 32767;
            } else if (code == KeyEvent.KEYCODE_T) {
                debugSteer = 0;
            } else if (code == KeyEvent.KEYCODE_R) {
                debugLt = debugRt = 0;
            }
            pushAxes();
            return true;
        }
        int before = keyMask;
        keyMask = down ? keyMask | bit : keyMask & ~bit;
        if (keyMask != before)
            pushButtons();
        return true;
    }

    private native void background(boolean hidden);

    @Override protected void onResume() {
        super.onResume();
        if (started) background(false);
    }

    @Override protected void onPause() {
        if (started) background(true);
        analogLt = analogRt = stickLx = stickLy = stickRx = stickRy = 0;
        keyMask = hatMask = 0;
        debugLt = debugRt = debugSteer = 0;
        pushButtons();
        pushAxes();
        super.onPause();
    }

    @Override public void onCreate(Bundle state) {
        super.onCreate(state);
        System.loadLibrary("ru_boot");
        if (!started) {
            org.libsdl.app.SDL.setupJNI();
            org.libsdl.app.SDL.initialize();
        }
        org.libsdl.app.SDL.setContext(this);
        getWindow().addFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON);
        getWindow().getDecorView().setSystemUiVisibility(5894);
        checkData();
    }

    private java.io.File dataRoot;
    private void checkData() {
        java.io.File external = getExternalFilesDir(null);
        dataRoot = GameData.select(getFilesDir(), external);
        String error = external == null && !new java.io.File(dataRoot, "game/default.xex").isFile()
                ? "Подключи накопитель и повтори проверку." : GameData.check(dataRoot);
        if (error != null) {
            android.widget.LinearLayout panel = new android.widget.LinearLayout(this);
            panel.setOrientation(android.widget.LinearLayout.VERTICAL);
            panel.setGravity(Gravity.CENTER);
            panel.setPadding(40, 20, 40, 20);
            panel.setBackgroundColor(0xff141922);
            android.widget.TextView info = new android.widget.TextView(this);
            info.setTextColor(0xfff0f3f5);
            info.setTextSize(17);
            info.setGravity(Gravity.CENTER);
            info.setText("PROSTREET   /   RU TU2\n\n" + error + "\n\nСкопируй папки game, update и shaders в\n"
                    + (external == null ? "папку ProStreet" : dataRoot.getAbsolutePath()) + "\n");
            panel.addView(info);
            android.widget.Button retry = new android.widget.Button(this);
            retry.setText("Проверить файлы");
            retry.setBackgroundTintList(android.content.res.ColorStateList.valueOf(0xffd0fa47));
            retry.setTextColor(0xff141922);
            retry.setOnClickListener(v -> checkData());
            panel.addView(retry);
            setContentView(panel);
            retry.requestFocus();
            return;
        }
        SurfaceView view = new SurfaceView(this);
        view.getHolder().addCallback(this);
        setContentView(view);
    }

    public void surfaceCreated(SurfaceHolder holder) {}

    public void surfaceChanged(SurfaceHolder holder, int format, int width, int height) {
        surface(holder.getSurface());
        if (started) return;
        started = true;
        int seconds = getIntent().getIntExtra("duration", 0);
        // Select the playback profile before SDL opens its first stream.
        android.media.AudioManager audio = getSystemService(android.media.AudioManager.class);
        boolean a2dp = audio != null && audio.isBluetoothA2dpOn();
        new Thread(() -> run(getFilesDir().getAbsolutePath(), dataRoot.getAbsolutePath(),
                getApplicationInfo().nativeLibraryDir, seconds, a2dp), "ProStreet").start();
    }

    public void surfaceDestroyed(SurfaceHolder holder) { surface(null); }
}
