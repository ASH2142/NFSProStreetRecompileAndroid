#pragma once
#include <rex/system/interfaces/graphics.h>
#include <rex/system/function_dispatcher.h>
#include <rex/system/xthread.h>
#include <atomic>
#include <thread>

// Diagnostic only. Follow ProStreet NX's VBlank convention (source 0, CPU 2).
// Do not acknowledge submitted work without a command processor.
class BootVideo final : public rex::system::IGraphicsSystem {
  std::atomic<uint64_t> interrupt{0};
  std::atomic<bool> running{true};
  rex::system::object_ref<rex::system::XHostThread> timer;

 public:
  std::atomic<unsigned> delivered{0};
  bool has_presentation() const override { return false; }
  rex::X_STATUS SetupPresentation(rex::ui::WindowedAppContext*) override {
    using rex::X_STATUS;
    return X_STATUS_UNSUCCESSFUL;
  }
  rex::X_STATUS SetupGuestGpu(rex::runtime::FunctionDispatcher* dispatcher,
                              rex::system::KernelState* state) override {
    timer = rex::system::object_ref<rex::system::XHostThread>(
        new rex::system::XHostThread(state, 128 * 1024, 0, [this, dispatcher]() {
          auto* thread = rex::system::XThread::GetCurrentThread();
          if (!thread) return 1;
          thread->SetActiveCpu(2);
          using Clock = std::chrono::steady_clock;
          auto next = Clock::now();
          while (running.load()) {
            next += std::chrono::nanoseconds(16666667);
            std::this_thread::sleep_until(next);
            if (next < Clock::now() - std::chrono::milliseconds(20)) next = Clock::now();
            auto pair = interrupt.load();
            uint32_t callback = pair >> 32;
            if (!callback || !running.load()) continue;
            uint64_t args[] = {0, uint32_t(pair)};
            dispatcher->ExecuteInterrupt(thread->thread_state(), callback, args, 2);
            ++delivered;
          }
          return 0;
        }));
    timer->set_name("RU VBlank");
    return timer->Create();
  }
  void SetInterruptCallback(uint32_t callback, uint32_t data) override {
    fprintf(stderr, "RU video callback %08x\n", callback);
    interrupt.store((uint64_t(callback) << 32) | data);
  }
  void InitializeRingBuffer(uint32_t ptr, uint32_t size) override {
    fprintf(stderr, "RU ring %08x size_log2=%u\n", ptr, size);
  }
  void EnableReadPointerWriteBack(uint32_t ptr, uint32_t block) override {
    fprintf(stderr, "RU writeback %08x block_log2=%u\n", ptr, block);
  }
  void Shutdown() override {
    running.store(false);
    if (timer) {
      timer->Wait(0, 0, 0, nullptr);
      timer.reset();
    }
  }
};
