#pragma once
#include <android/native_window_jni.h>
#include <mutex>
#include <rex/ui/surface_android.h>
#include <rex/ui/window.h>
#include <rex/ui/windowed_app_context.h>

namespace rp5 {
inline std::mutex lock;
inline ANativeWindow *surface = nullptr;
inline unsigned generation = 0;
class Context final : public rex::ui::WindowedAppContext {
  void NotifyUILoopOfPendingFunctions() override {}
  void PlatformQuitFromUIThread() override {}
};
class Window final : public rex::ui::Window {
  ANativeWindow *handle;
  std::atomic<bool> dirty{true};

public:
  Window(Context &ctx, ANativeWindow *h)
      : rex::ui::Window(ctx, "ProStreet", 1280, 720), handle(h) {}
  bool OpenImpl() override {
    WindowDestructionReceiver receiver(this);
    OnActualSizeUpdate(ANativeWindow_getWidth(handle),
                       ANativeWindow_getHeight(handle), receiver);
    return true;
  }
  void RequestCloseImpl() override {}
  void RequestPaintImpl() override { dirty = true; }
  void pump() {
    if (dirty.exchange(false))
      OnPaint();
  }
  std::unique_ptr<rex::ui::Surface>
  CreateSurfaceImpl(rex::ui::Surface::TypeFlags) override {
    return std::make_unique<rex::ui::AndroidNativeWindowSurface>(handle,
                                                                 nullptr);
  }
};
inline void loop(rex::ui::Presenter *presenter, int duration) {
  Context ctx;
  unsigned seen = 0;
  std::unique_ptr<Window> window;
  auto end = std::chrono::steady_clock::now() + std::chrono::seconds(duration);
  while (!duration || std::chrono::steady_clock::now() < end) {
    {
      std::lock_guard guard(lock);
      if (seen != generation) {
        seen = generation;
        if (window)
          window->SetPresenter(nullptr);
        window.reset();
        if (surface) {
          window = std::make_unique<Window>(ctx, surface);
          if (!window->Open())
            _exit(8);
          window->SetPresenter(presenter);
          fprintf(stderr, "RU Surface %dx%d\n", ANativeWindow_getWidth(surface),
                  ANativeWindow_getHeight(surface));
        }
      }
    }
    ctx.ExecutePendingFunctionsFromUIThread();
    if (window)
      window->pump();
    std::this_thread::sleep_for(std::chrono::milliseconds(3));
  }
  if (window)
    window->SetPresenter(nullptr);
}
} // namespace rp5
extern "C" JNIEXPORT void JNICALL
Java_dev_ash_ruboot_Boot_surface(JNIEnv *env, jobject, jobject view) {
  std::lock_guard guard(rp5::lock);
  if (rp5::surface)
    ANativeWindow_release(rp5::surface);
  rp5::surface = view ? ANativeWindow_fromSurface(env, view) : nullptr;
  ++rp5::generation;
}
