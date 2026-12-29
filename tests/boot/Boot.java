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
    private int keyMask, touchMask;
    private TouchPad touchPad;

    private int touchX;

    void touch(TouchKeys keys) {
        touchMask = keys.mask;
        touchX = keys.lx;
        pushButtons();
        pushAxes();
    }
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
        if (!started) return;
        buttons(keyMask | hatMask | (touchMask & 0xffff));
    }

    private void pushAxes() {
        if (!started) return;
        int lt = Math.max(analogLt, debugLt);
        int rt = Math.max(analogRt, debugRt);
        int lx = debugSteer != 0 ? debugSteer : stickLx;
        if ((touchMask & TouchKeys.LT) != 0) lt = 255;
        if ((touchMask & TouchKeys.RT) != 0) rt = 255;
        int ry = stickRy;
        if ((touchMask & TouchKeys.SHIFT_UP) != 0) ry = 32767;
        if ((touchMask & TouchKeys.SHIFT_DOWN) != 0) ry = -32767;
        axes(touchX != 0 ? touchX : lx, stickLy, stickRx, ry, lt, rt);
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
        if (touchPad != null && (hat != 0 || Math.abs(lx)>7000 || Math.abs(ly)>7000
                || Math.abs(rx)>7000 || Math.abs(ry)>7000 || lt>30 || rt>30))
            touchPad.gamepadUsed();
        if (changed)
            pushAxes();
        if (hatChanged)
            pushButtons();
    }

    @Override public boolean dispatchGenericMotionEvent(MotionEvent event) {
        if (!started) return super.dispatchGenericMotionEvent(event);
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
        if (down && touchPad != null && event.isFromSource(InputDevice.SOURCE_GAMEPAD))
            touchPad.gamepadUsed();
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
    private native long frames();

    // Same reading as NFSMW-Recompiled-Mobile: average over half a second.
    private final android.os.Handler clock = new android.os.Handler(android.os.Looper.getMainLooper());
    private long lastFrames, lastTime;
    private boolean drawn;

    // What the race needs from the touch panel, and the values of its gauges.
    private native void hud(boolean touch, int[] out);
    native void map(boolean on); // the game's own minimap setting
    private final int[] gauges = new int[TouchKeys.VALUES];
    private final Runnable watch = new Runnable() {
        @Override public void run() {
            if (started && touchPad != null) {
                hud(touchPad.active(), gauges);
                touchPad.hud(gauges);
            }
            clock.postDelayed(this, (gauges[0] & TouchKeys.RACE) != 0 ? 33 : 100);
        }
    };
    private final Runnable measure = new Runnable() {
        @Override public void run() {
            if (started && touchPad != null) {
                long count = frames(), now = System.nanoTime();
                if (count > 60 && !drawn) drawn = marker().delete() || !marker().exists();
                if (lastTime != 0) touchPad.speed(count - lastFrames, now - lastTime);
                lastFrames = count;
                lastTime = now;
            }
            clock.postDelayed(this, 500);
        }
    };

    @Override protected void onResume() {
        super.onResume();
        lastTime = 0;
        clock.removeCallbacks(measure);
        clock.post(measure);
        clock.removeCallbacks(watch);
        clock.post(watch);
        if (started) background(false);
        if (launcher != null) launcher.resumed();
    }

    @Override protected void onPause() {
        clock.removeCallbacks(measure);
        clock.removeCallbacks(watch);
        if (started) background(true);
        analogLt = analogRt = stickLx = stickLy = stickRx = stickRy = 0;
        keyMask = hatMask = 0;
        if (touchPad != null) touchPad.reset();
        debugLt = debugRt = debugSteer = 0;
        pushButtons();
        pushAxes();
        super.onPause();
    }

    @Override public void onCreate(Bundle state) {
        super.onCreate(state);
        CrashLog.install(this);
        Launcher.loadLanguage(this);
        getWindow().addFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON);
        getWindow().getDecorView().setSystemUiVisibility(5894);
        String refused = refusal();
        // "play" and "duration" skip the start screen for automated runs.
        if (refused != null) showLauncher(Lang.t("Этот драйвер не подходит, ему не хватает: ", "This driver cannot run the game, it lacks: ")
                + refused + Lang.t(". Выберите другой.", ". Choose another one."), true);
        else if (!personal() || started || getIntent().getBooleanExtra("play", false)
                || getIntent().getIntExtra("duration", 0) > 0) checkData();
        else showLauncher(marker().exists()
                ? Lang.t("Прошлый запуск не дошёл до картинки. Если игра вылетает, смените драйвер.",
                "The last start did not reach a picture. If the game crashes, change the driver.") : null, marker().exists());
    }

    /** What the last driver lacked, written by ru_refuse.h. */
    private String refusal() {
        java.io.File file = new java.io.File(getFilesDir(), "refused.txt");
        try {
            return file.isFile() ? new String(java.nio.file.Files.readAllBytes(file.toPath()), "UTF-8") : null;
        } catch (java.io.IOException e) { return null; }
        finally { if (file.delete()) marker().delete(); }
    }

    private Launcher launcher;
    private void showLauncher(String notice, boolean driver) { openLauncher(notice, driver ? 2 : 0); }

    private void openLauncher(String notice, int section) {
        launcher = new Launcher(this, notice, section, () -> { launcher = null; checkData(); }, page -> {
            Launcher.loadLanguage(this);
            openLauncher(null, page);
        });
        setContentView(launcher);
    }

    /** Exists from the start of the engine until its first frames. */
    private java.io.File marker() { return new java.io.File(getFilesDir(), "starting"); }

    @Override protected void onActivityResult(int code, int result, android.content.Intent data) {
        super.onActivityResult(code, result, data);
        if (launcher != null && result == RESULT_OK && data != null && data.getData() != null)
            launcher.result(code, data.getData());
    }

    private boolean personal() {
        return "dev.ash.prostreet.personal".equals(getPackageName());
    }

    private java.io.File dataRoot;
    private static Edition edition; // the version being played
    private void checkData() {
        java.io.File external = getExternalFilesDir(null);
        dataRoot = GameData.select(getFilesDir(), external);
        if (personal() && edition != null) dataRoot = new java.io.File(getFilesDir(), edition.disc);
        if (started) { showResult(null, external); return; }
        android.widget.TextView status = new android.widget.TextView(this);
        status.setGravity(Gravity.CENTER);
        status.setText(Lang.t("Проверка файлов…", "Checking files…"));
        setContentView(status);
        new Thread(() -> {
            String result = prepare(external, status);
            runOnUiThread(() -> {
                if (!isDestroyed() && !isFinishing()) showResult(result, external);
            });
        }, "ModuleCheck").start();
    }

    private synchronized static void loadModule(java.io.File root, java.io.File cache) throws Exception {
        java.io.File module = GameModule.stage(root, cache);
        System.loadLibrary("SDL3");
        System.loadLibrary("rexruntime");
        System.load(module.getAbsolutePath());
    }

    private String prepare(java.io.File external, android.widget.TextView status) {
        if (personal()) {
            if (external == null) return Lang.t("Подключите накопитель.", "Connect the storage.");
            java.io.File disc = Launcher.folder(this);
            // Create the default folder, so that there is a place to copy the game to.
            if (disc != null) disc.mkdirs();
            Edition.Source source = disc == null ? null : Edition.find(disc);
            if (source == null) return Lang.t("Игра не найдена.", "Game not found.");
            if (source.problem() != null) return source.problem();
            edition = source.edition;
            dataRoot = new java.io.File(getFilesDir(), edition.disc);
            try (java.io.InputStream shaders = getAssets().open(edition.shaders)) {
                DiscData.prepare(source, dataRoot, new java.io.File(getFilesDir(), edition.user), shaders,
                    Launcher.prefs(this).getBoolean("dlc", true),
                    message -> runOnUiThread(() -> status.setText(message)));
                Launcher.writeConfig(this);
                System.loadLibrary(edition.library);
                if (edition == Edition.RU) { // copies made by versions before 0.4
                    runOnUiThread(() -> status.setText(Lang.t("Проверка старых копий файлов…", "Checking old copies of files…")));
                    long freed = DiscData.reclaim(getFilesDir(), dataRoot);
                    android.util.Log.i("PS-DLC", "reclaimed=" + freed);
                }
                return null;
            } catch (Exception | UnsatisfiedLinkError e) {
                android.util.Log.e("ProStreet", "Disc import failed", e);
                return Lang.t("Ошибка подготовки. ", "Preparation failed. ") + e.getMessage();
            }
        }
        String error = external == null && !new java.io.File(dataRoot, "game/default.xex").isFile()
                ? "Подключи накопитель и повтори проверку." : GameData.check(dataRoot);
        if (error != null) return error;
        try {
            loadModule(dataRoot, getCodeCacheDir());
            return null;
        } catch (Exception | UnsatisfiedLinkError e) {
            android.util.Log.e("ProStreet", "Module load failed", e);
            return "Не удалось загрузить модуль. " + e.getMessage();
        }
    }

    private void showResult(String error, java.io.File external) {
        if (error != null && personal()) { showLauncher(error, false); return; }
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
            info.setText("PROSTREET   /   RU TU2\n\n" + error + "\n\nСкопируй папки game, update, shaders и modules в\n"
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
        if (!started) {
            org.libsdl.app.SDL.setupJNI();
            org.libsdl.app.SDL.initialize();
        }
        org.libsdl.app.SDL.setContext(this);
        final int lines = personal() ? Launcher.prefs(this).getInt("output", 0) : 0;
        SurfaceView view = new SurfaceView(this) {
            @Override protected void onSizeChanged(int w, int h, int oldW, int oldH) {
                super.onSizeChanged(w, h, oldW, oldH);
                int[] size = Settings.output(lines, w, h);
                if (size != null) getHolder().setFixedSize(size[0], size[1]);
            }
        };
        view.getHolder().addCallback(this);
        android.widget.FrameLayout layout = new android.widget.FrameLayout(this);
        layout.addView(view);
        touchPad = new TouchPad(this);
        layout.addView(touchPad);
        layout.addView(touchPad.speedo);
        setContentView(layout);
    }

    public void surfaceCreated(SurfaceHolder holder) {}

    public void surfaceChanged(SurfaceHolder holder, int format, int width, int height) {
        surface(holder.getSurface());
        if (started) return;
        started = true;
        try { marker().createNewFile(); } catch (java.io.IOException ignored) {}
        int seconds = getIntent().getIntExtra("duration", 0);
        // Select the playback profile before SDL opens its first stream.
        android.media.AudioManager audio = getSystemService(android.media.AudioManager.class);
        boolean a2dp = audio != null && audio.isBluetoothA2dpOn();
        CrashLog.game(edition, Launcher.driver(this));
        new Thread(() -> run(getFilesDir().getAbsolutePath(), dataRoot.getAbsolutePath(),
                getApplicationInfo().nativeLibraryDir, seconds, a2dp), "ProStreet").start();
    }

    public void surfaceDestroyed(SurfaceHolder holder) { surface(null); }
}
