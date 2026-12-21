package dev.ash.rp5lab;
import android.app.Activity;
import android.graphics.*;
import android.os.Bundle;
import android.util.Log;
import android.view.*;
import android.widget.*;
import java.util.*;

public class Lab extends Activity implements SurfaceHolder.Callback {
  static { System.loadLibrary("lab"); }
  static native long open(Surface s, boolean turnip, String dir, String files);
  static native int frame(long ptr, float time, float steer, float pitch,
                          float look);
  static native void close(long ptr);
  static final String TAG = "RP5Lab";
  final int[] axes = {0, 1, 11, 14, 15, 16, 23, 22};
  final String[] names = {"X",     "Y",     "Z",     "RZ",
                          "HAT_X", "HAT_Y", "BRAKE", "GAS"};
  final float[] values = new float[8];
  final int[] seen = new int[8];
  final Set<Integer> down = new LinkedHashSet<>();
  TextView stats, pad;
  Surface surface;
  boolean active;
  volatile boolean running;
  volatile float steer, look, speed;
  Thread thread;
  int session;
  float time;
  String last = "—", controller = "No controller";
  long resumeTime;
  TextView label(FrameLayout root, int gravity, int size) {
    TextView v = new TextView(this);
    v.setTextColor(0xffc7ffff);
    v.setTypeface(Typeface.MONOSPACE, Typeface.BOLD);
    v.setTextSize(size);
    v.setBackgroundColor(0xb5100e26);
    v.setPadding(26, 16, 26, 16);
    FrameLayout.LayoutParams lp = new FrameLayout.LayoutParams(-2, -2, gravity);
    lp.setMargins(34, 30, 34, 30);
    root.addView(v, lp);
    return v;
  }
  void immersive() { getWindow().getDecorView().setSystemUiVisibility(5894); }
  protected void onCreate(Bundle b) {
    super.onCreate(b);
    getWindow().addFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON);
    FrameLayout root = new FrameLayout(this);
    SurfaceView view = new SurfaceView(this);
    root.addView(view);
    view.getHolder().addCallback(this);
    stats = label(root, Gravity.TOP | Gravity.RIGHT, 18);
    boolean alt = this instanceof Turnip;
    TextView selector = label(root, Gravity.TOP | Gravity.LEFT, 16);
    selector.setText(alt ? "HORIZON  /  TURNIP   ⇄" : "HORIZON  /  SYSTEM   ⇄");
    selector.setOnClickListener(v -> {
      startActivity(
          new android.content.Intent(this, alt ? Lab.class : Turnip.class));
      finish();
    });
    pad = label(root, Gravity.BOTTOM | Gravity.LEFT, 13);
    setContentView(root);
    for (int id : InputDevice.getDeviceIds()) {
      InputDevice d = InputDevice.getDevice(id);
      if (d != null && d.supportsSource(InputDevice.SOURCE_GAMEPAD)) {
        controller = d.getName();
        Log.i(TAG, "controller " + controller + " id=" + id);
      }
    }
    hud();
  }
  public void onWindowFocusChanged(boolean focus) {
    super.onWindowFocusChanged(focus);
    if (focus)
      immersive();
  }
  protected void onResume() {
    super.onResume();
    immersive();
    active = true;
    resumeTime = System.nanoTime();
    Log.i(TAG, "resume");
    start();
  }
  protected void onPause() {
    active = false;
    stop();
    down.clear();
    Arrays.fill(values, 0);
    steer = look = speed = 0;
    hud();
    Log.i(TAG, "paused");
    super.onPause();
  }
  public void surfaceCreated(SurfaceHolder h) {}
  public void surfaceChanged(SurfaceHolder h, int format, int w, int height) {
    stop();
    surface = h.getSurface();
    start();
  }
  public void surfaceDestroyed(SurfaceHolder h) {
    stop();
    surface = null;
    Log.i(TAG, "surface destroyed");
  }
  void stop() {
    running = false;
    if (thread != null) {
      try {
        thread.join();
      } catch (InterruptedException e) {
        Thread.currentThread().interrupt();
      }
      thread = null;
    }
  }
  void start() {
    if (!active || surface == null || !surface.isValid() || thread != null)
      return;
    running = true;
    int id = ++session;
    stats.setText("GPU INIT");
    thread = new Thread(() -> render(id), "Vulkan");
    thread.start();
  }
  void render(int id) {
    long ptr = open(surface, this instanceof Turnip,
                    getApplicationInfo().nativeLibraryDir,
                    getFilesDir().getAbsolutePath());
    if (ptr == 0) {
      runOnUiThread(() -> stats.setText("VK INIT ERROR"));
      return;
    }
    long prev = System.nanoTime(), start = prev;
    int n = 0, total = 0;
    double worst = 0;
    try {
      while (running) {
        int rc = frame(ptr, time, steer, speed, look);
        if (rc < 0) {
          runOnUiThread(() -> stats.setText("VK ERROR"));
          break;
        }
        if (rc == 0)
          continue;
        long now = System.nanoTime();
        if (++total == 1)
          Log.i(TAG, "first session=" + id +
                         " resumeMs=" + (now - resumeTime) / 1000000);
        double delta = (now - prev) * 1e-6;
        time += Math.min(50., delta) * .001 * (1 + speed * .8);
        worst = Math.max(worst, delta);
        prev = now;
        n++;
        double seconds = (now - start) * 1e-9;
        if (seconds >= 2) {
          String value = String.format(Locale.US, "%.2f FPS", n / seconds);
          Log.i(TAG,
                String.format(
                    Locale.US,
                    "sample session=%d frames=%d seconds=%.4f worstMs=%.2f", id,
                    n, seconds, worst));
          runOnUiThread(() -> {
            if (session == id)
              stats.setText(value + "   /   " + id);
          });
          start = now;
          n = 0;
          worst = 0;
        }
      }
    } finally {
      close(ptr);
      Log.i(TAG, "closed session=" + id + " frames=" + total);
    }
  }
  void hud() {
    pad.setText(String.format(Locale.US,
                              "%s    /    %s\nL %+.2f %+.2f    R %+.2f %+.2f "
                                  + "   HAT %+.0f %+.0f    LT %.2f   RT %.2f",
                              controller, last, values[0], values[1], values[2],
                              values[3], values[4], values[5], values[6],
                              values[7]));
  }
  public boolean dispatchKeyEvent(KeyEvent e) {
    int k = e.getKeyCode();
    if (e.isFromSource(InputDevice.SOURCE_GAMEPAD) ||
        KeyEvent.isGamepadButton(k) ||
        (e.isFromSource(InputDevice.SOURCE_DPAD) && k >= 19 && k <= 22)) {
      if (e.getRepeatCount() == 0) {
        boolean press = e.getAction() == KeyEvent.ACTION_DOWN;
        if (press)
          down.add(k);
        else
          down.remove(k);
        last = KeyEvent.keyCodeToString(k).replace("KEYCODE_", "") +
               (press ? " DOWN" : " UP");
        Log.i(TAG, "key device=" + e.getDeviceId() + " " + last);
        hud();
      }
      return true;
    }
    return super.dispatchKeyEvent(e);
  }
  public boolean dispatchGenericMotionEvent(MotionEvent e) {
    if (!e.isFromSource(InputDevice.SOURCE_JOYSTICK))
      return super.dispatchGenericMotionEvent(e);
    for (int i = 0; i < axes.length; i++) {
      float v = values[i] = e.getAxisValue(axes[i]);
      int bit = v > .7 ? 1 : v < -.7 ? 2 : 0;
      if ((seen[i] & bit) == 0 && bit != 0) {
        seen[i] |= bit;
        Log.i(TAG, "axis device=" + e.getDeviceId() + " " + names[i] + "=" + v);
      }
    }
    steer = values[0];
    look = values[2];
    speed = values[7] - values[6];
    hud();
    return true;
  }
}
