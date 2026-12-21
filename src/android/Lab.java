package dev.ash.rp5lab;
import android.app.Activity;
import android.os.Bundle;
import android.util.Log;
import android.view.*;

// The two APKs share the same JNI entry points, with independent app data.
public class Lab extends Activity implements SurfaceHolder.Callback {
  static { System.loadLibrary("lab"); }
  static native long open(Surface s, boolean turnip, String dir, String files);
  static native int frame(long ptr, float t, float x, float y, float z);
  static native void close(long ptr);
  public void onCreate(Bundle b) {
    super.onCreate(b);
    getWindow().getDecorView().setSystemUiVisibility(5894);
    SurfaceView view = new SurfaceView(this);
    view.getHolder().addCallback(this);
    setContentView(view);
  }
  public void surfaceCreated(SurfaceHolder h) {}
  long ptr, start;
  int flags;
  float fixedTime = -1;
  @Override
  public boolean onKeyDown(int key, KeyEvent e) {
    if (key == KeyEvent.KEYCODE_BUTTON_X || key == KeyEvent.KEYCODE_BUTTON_Y) {
      if (e.getRepeatCount() == 0)
        flags ^= (key == KeyEvent.KEYCODE_BUTTON_X ? 1 : 2);
      return true;
    }
    return super.onKeyDown(key, e);
  }
  final Runnable tick = new Runnable() {
    public void run() {
      if (ptr == 0)
        return;
      int r = frame(
          ptr, fixedTime >= 0 ? fixedTime : (System.nanoTime() - start) * 1e-9f,
          flags, 0, 0);
      if (r >= 0)
        getWindow().getDecorView().postOnAnimation(this);
      else
        Log.e("RP5Lab", "present failed");
    }
  };
  public void surfaceDestroyed(SurfaceHolder h) {
    getWindow().getDecorView().removeCallbacks(tick);
    if (ptr != 0)
      close(ptr);
    ptr = 0;
  }
  public void surfaceChanged(SurfaceHolder h, int format, int width,
                             int height) {
    surfaceDestroyed(h);
    ptr = open(h.getSurface(), true, getApplicationInfo().nativeLibraryDir,
               getFilesDir().getPath());
    if (ptr == 0)
      return;
    start = System.nanoTime();
    flags = getIntent().getIntExtra("flags", 0) & 3;
    fixedTime = getIntent().getFloatExtra("fixed", -1);
    int result = frame(ptr, Math.max(0, fixedTime), flags, 0, 0);
    Log.i("RP5Lab",
          "ProStreet present=" + result + " surface=" + width + "x" + height);
    if (new java.io.File(getFilesDir(), "car.bin").exists())
      getWindow().getDecorView().postOnAnimation(tick);
  }
}
