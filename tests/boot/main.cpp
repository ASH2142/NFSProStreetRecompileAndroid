#include <rex/input/input_system.h>
#ifdef RU_APK
#include "nfsmw_nativo_sistema.h"
#include "surface.h"
#endif
#include <rex/cvar.h>
#define SDL_MAIN_HANDLED
#include "nfspsru_pch.h"
#include "edition.h"
#include "video.h"
#include <SDL3/SDL.h>
#include <SDL3/SDL_main.h>
#include <atomic>
#include <cstdio>
#include <cstdlib>
#include <fstream>
#include <rex/audio/sdl/sdl_audio_system.h>
#include <rex/kernel/init.h>
#include <rex/logging.h>
#include <rex/runtime.h>
#include <rex/system/xthread.h>
#include <unistd.h>

#ifdef RU_APK
#include "kgsl.h"
#include "ru_refuse.h"
#include "tiling.h"
REXCVAR_DECLARE(int32_t, ru_resolution);
#include <android/log.h>
#include <sys/system_properties.h>
#include <cstring>
#include <cmath>
#include <ctime>
#include <jni.h>
#include "hud.h"
#include <rex/system/xam/content_manager.h>

static void installDlc(rex::Runtime& runtime, const std::filesystem::path& data) {
  namespace fs = std::filesystem;
  auto* state = runtime.kernel_state();
  if (state->title_id() != 0x45410822) return;
  auto* manager = state->content_manager();
  std::error_code ec;
  const auto pending = data / "pending";
  if (!fs::is_directory(pending, ec)) return;
  for (const auto& file : fs::directory_iterator(pending, ec)) {
    const auto name = file.path().filename().string();
    if (name.size() != 42 || name.find_first_not_of("0123456789ABCDEF") != std::string::npos ||
        !file.is_regular_file(ec)) continue;
    auto status = manager->InstallContent(file.path());
    __android_log_print(ANDROID_LOG_INFO, "PS-DLC", "install %.6s status=%08x",
                        name.c_str(), unsigned(status));
    if (!status) fs::remove(file.path(), ec);
  }
  auto entries = manager->ListContent(0, 0, rex::system::XContentType::kMarketplaceContent, 0x45410822);
  __android_log_print(ANDROID_LOG_INFO, "PS-DLC", "available=%zu", entries.size());
}
#endif
static PPCFunc *entry;
static PPCFunc *dac;
#ifdef RU_APK
static int observation_seconds = 120;
#endif
static void trace_dac(PPCContext &ctx, uint8_t *base) {
  static std::atomic_flag seen = ATOMIC_FLAG_INIT;
  if (!seen.test_and_set())
    fprintf(stderr, "RU enter DAC 82191C40\n");
  dac(ctx, base);
}
static std::atomic<bool> entered{false};

static void trace_start(PPCContext &ctx, uint8_t *base) {
  fprintf(stderr, "RU enter xstart %08X\n", PS_ENTRY);
  entered = true;
  entry(ctx, base);
  fprintf(stderr, "RU xstart returned\n");
}

void dump_calls();
static int boot(bool a2dp = false) {
  const int duration = getenv("RU_RING") ? observation_seconds : 8;
  if (duration > 0) alarm(unsigned(duration) + 15u);
  fprintf(stderr, "RU duration %d (0 = unlimited)\n", duration);
  SDL_SetMainReady();
#ifdef RU_APK
  SDL_SetHint(SDL_HINT_AUDIO_DRIVER, "aaudio,openslES");
  SDL_SetHint(SDL_HINT_AUDIO_CHANNELS, "2");
#else
  SDL_SetHint(SDL_HINT_AUDIO_DRIVER, "dummy");
#endif
  for (auto *m = PPCFuncMappings; m->guest; ++m) {
    if (m->guest == PS_ENTRY) {
      entry = m->host;
      m->host = trace_start;
    } else if (m->guest == 0x82191C40) {
      dac = m->host;
      m->host = trace_dac;
    }
  }
  if (!entry || !dac)
    return 1;
  rex::InitLogging();
  auto root = std::filesystem::current_path();
#ifdef RU_APK
  // Keep the output slot alive until the GPU has finished reading it.
  rex::cvar::SetFlagByName("nfsmw_nativo_salida_sin_espera", "false");
  rex::cvar::SetFlagByName("nfsmw_nativo_ranuras_trabajo", "2");
  // Bind image memory before creating a view or publishing its descriptor.
  rex::cvar::SetFlagByName("nfsmw_nativo_texturas_enlace_hilo", "false");
  // RP5 A2DP requests ~100 ms in bursts. Two 64 ms SDL buffers cover
  // a burst, with 32 guest packets of 256 stereo samples for refill.
  if (a2dp) {
    SDL_SetHint(SDL_HINT_AUDIO_DEVICE_SAMPLE_FRAMES, "3072");
    rex::cvar::SetFlagByName("audio_maxqframes", "32");
    rex::cvar::SetFlagByName("audio_sdl_bomba_cola", "32");
  }
  fprintf(stderr, "RU audio profile %s\n", a2dp ? "a2dp" : "default");
  // Debug-only tuning: each non-comment line is cvar=value. Kept in the
  // app's private files directory (files/debug.cfg), outside the APK and Git.
  // UBWC needs the ru_sync barriers. TU_DEBUG=gmem,noubwc in debug.cfg disables it.
  // Turnip reports Vulkan 1.0 on Adreno 610 unless noconform is set. The features
  // the renderer needs are there, verified on Lenovo TB128FU.
  std::string tu_debug = "gmem,noconform";
  // launcher.cfg comes from the start screen, debug.cfg may override it.
  std::string driver = "auto";
  for (const char *file : {"launcher.cfg", "debug.cfg"}) {
    std::ifstream cfg(root / file);
    std::string line;
    while (std::getline(cfg, line)) {
      if (line.empty() || line[0] == '#')
        continue;
      const auto sep = line.find('=');
      if (sep == std::string::npos)
        continue;
      const auto name = line.substr(0, sep);
      const auto value = line.substr(sep + 1);
      if (name == "driver") {
        driver = value;
        continue;
      }
      if (name == "TU_DEBUG") {
        tu_debug = value;
        fprintf(stderr, "RU TU_DEBUG=%s\n", value.c_str());
        continue;
      }
      if (name == "RU_FAKE_EPROTO") {
        setenv("RU_FAKE_EPROTO", "1", 1);
        continue;
      }
      const bool ok = rex::cvar::SetFlagByName(name, value);
      fprintf(stderr, "RU cvar %s=%s %s\n", name.c_str(), value.c_str(),
              ok ? "ok" : "unknown");
    }
  }
  // Below 1280x720 a scene fits into one or two GMEM bins. Turnip then skips
  // binning for it alone and the GPU writes to address 0 (A650, 640x360).
  if (tu_debug == "gmem,noconform" && REXCVAR_GET(ru_resolution) < 100)
    tu_debug += ",forcebin";
#endif
  auto data = root;
#ifdef RU_APK
  data = std::filesystem::path(getenv("RU_DATA"));
#endif
  // The two versions of the game do not share saves.
  rex::Runtime runtime(data / "game", root / "user" PS_SUFFIX, data / "update",
                       root / "cache" PS_SUFFIX);
  rex::RuntimeConfig config;
#ifdef RU_APK
  {
    auto dir = getenv("RU_LIB") ? std::string(getenv("RU_LIB")) : root.string();
    rex::cvar::SetFlagByName("android_native_lib_dir", dir);
    // Bundled Turnip opens on SM8750 but fails enumeration on UBWC v5.
    // An empty driver name selects the Android Vulkan loader in ReX.
    char soc[PROP_VALUE_MAX] = {};
    __system_property_get("ro.soc.model", soc);
    // Turnip talks to Adreno through KGSL, other GPUs only have the system driver.
    if (driver == "auto")
      driver = access("/dev/kgsl-3d0", F_OK) || !std::strcmp(soc, "SM8750") ? "system" : "turnip";
    const bool system_driver = driver == "system";
    const std::filesystem::path custom = driver[0] == '/' ? driver : dir + "/libturnip.so";
    rex::cvar::SetFlagByName("android_gpu_driver_dir", custom.parent_path().string() + "/");
    rex::cvar::SetFlagByName("android_gpu_driver_name", system_driver ? "" : custom.filename().string());
    fprintf(stderr, "RU driver %s SoC %s\n", driver.c_str(), soc);
    if (!system_driver) setenv("TU_DEBUG", tu_debug.c_str(), 1);
    __android_log_print(ANDROID_LOG_INFO, "ProStreet", "Vulkan SoC=%s driver=%s TU_DEBUG=%s", soc,
                        system_driver ? "system" : custom.c_str(),
                        system_driver ? "-" : tu_debug.c_str());
    nfsmw::nativo::ActivarPorProStreet();
    config.graphics = nfsmw::nativo::CrearSistemaGrafico();
    if (!config.graphics || config.graphics->SetupPresentation(nullptr))
      ru_refuse("Vulkan");
    if (!system_driver) ru_kgsl::install();
  }
#endif
  config.kernel_init = rex::kernel::InitializeKernel;
  config.input_factory =
      REX_INPUT_BACKEND(rex::input::CreateDefaultInputSystem);
  BootVideo *video = nullptr;
  if (getenv("RU_VBLANK")) {
    auto backend = std::make_unique<BootVideo>();
    video = backend.get();
    config.graphics = std::move(backend);
  }
  config.audio_factory = REX_AUDIO_BACKEND(rex::audio::sdl::SDLAudioSystem);
  auto status = runtime.Setup(PPCImageConfig, std::move(config));
  fprintf(stderr, "RU setup %08x\n", unsigned(status));
  if (status)
    _exit(2);
  status = runtime.LoadXexImage("game:\\default.xex");
  fprintf(stderr, "RU load %08x\n", unsigned(status));
  if (status)
    _exit(3);
#ifdef RU_APK
  installDlc(runtime, data);
#endif
  auto thread = runtime.PrepareModuleLaunch();
  if (!thread)
    _exit(4);
  fprintf(stderr, "RU resume\n");
  thread->Resume();
#ifdef RU_APK
  rp5::loop(runtime.graphics_system()->presenter(), duration);
#else
  std::this_thread::sleep_for(std::chrono::seconds(duration));
#endif
  if (video)
    fprintf(stderr, "RU vblank %u\n", video->delivered.load());
#ifdef RU_APK
  fprintf(stderr, "RU swaps %llu\n",
          (unsigned long long)nfsmw::nativo::SwapsNativos());
#endif
  dump_calls();
  fprintf(stderr, "RU end of observation entered=%d\n", int(entered.load()));
  _exit(entered ? 0 : 5);
}

#ifndef RU_APK
int main() { return boot(); }
#else
#include <jni.h>
extern "C" JNIEXPORT void JNICALL Java_dev_ash_ruboot_Boot_run(JNIEnv *env,
                                                               jobject,
                                                               jstring files, jstring data,
                                                               jstring libs,
                                                               jint seconds, jboolean a2dp) {
  const char *dir = env->GetStringUTFChars(files, nullptr);
  const char *lib = env->GetStringUTFChars(libs, nullptr);
  if (chdir(dir) || !freopen("device.log", "w", stderr))
    _exit(7);
  setbuf(stderr, nullptr);
  setenv("RU_RING", "1", 1);
  setenv("RU_LIB", lib, 1);
  const char *path = env->GetStringUTFChars(data, nullptr);
  setenv("RU_DATA", path, 1);
  env->ReleaseStringUTFChars(data, path);
  observation_seconds = seconds > 0 ? seconds : 0;
  env->ReleaseStringUTFChars(files, dir);
  env->ReleaseStringUTFChars(libs, lib);
  _exit(boot(a2dp == JNI_TRUE));
}
#endif

#ifdef RU_APK
#include <rex/input/input.h>
struct PadState {
  std::atomic<uint32_t> buttons{0};
  std::atomic<int> lx{0}, ly{0}, rx{0}, ry{0}, lt{0}, rt{0};
  std::atomic<uint32_t> serial{0};
};
static PadState pad;
static std::atomic<uint32_t> pad_applied{0};
static int pad_logged_lt = 0, pad_logged_rt = 0;
static uint32_t pad_logged_buttons = 0;
extern "C" JNIEXPORT void JNICALL
Java_dev_ash_ruboot_Boot_buttons(JNIEnv *, jobject, jint mask) {
  pad.buttons.store(uint32_t(mask) & 0xffff, std::memory_order_relaxed);
  pad.serial.fetch_add(1, std::memory_order_release);
}
static int clamp_int(jint value, int lo, int hi) {
  return int(value) < lo ? lo : (int(value) > hi ? hi : int(value));
}
extern "C" JNIEXPORT void JNICALL
Java_dev_ash_ruboot_Boot_axes(JNIEnv *, jobject, jint lx, jint ly, jint rx,
                             jint ry, jint lt, jint rt) {
  pad.lx.store(clamp_int(lx, -32768, 32767), std::memory_order_relaxed);
  pad.ly.store(clamp_int(ly, -32768, 32767), std::memory_order_relaxed);
  pad.rx.store(clamp_int(rx, -32768, 32767), std::memory_order_relaxed);
  pad.ry.store(clamp_int(ry, -32768, 32767), std::memory_order_relaxed);
  pad.lt.store(clamp_int(lt, 0, 255), std::memory_order_relaxed);
  pad.rt.store(clamp_int(rt, 0, 255), std::memory_order_relaxed);
  pad.serial.fetch_add(1, std::memory_order_release);
}
extern "C" void readPad(PPCContext &ctx, uint8_t *base, PPCFunc *original) {
  const auto user = ctx.r3.u32, ptr = ctx.r5.u32;
  original(ctx, base);
  if (!ptr || (user != 0 && (user & 255) != 255) || ctx.r3.u32 != 0)
    return;
  auto *state = reinterpret_cast<rex::input::X_INPUT_STATE *>(base + ptr);
  const uint32_t serial = pad.serial.load(std::memory_order_acquire);
  if (serial == 0)
    return;
  pad_applied.store(serial, std::memory_order_relaxed);
  const uint32_t buttons = pad.buttons.load(std::memory_order_relaxed);
  const int lt = pad.lt.load(std::memory_order_relaxed);
  const int rt = pad.rt.load(std::memory_order_relaxed);
  const int lx = pad.lx.load(std::memory_order_relaxed);
  const int ly = pad.ly.load(std::memory_order_relaxed);
  const int rx = pad.rx.load(std::memory_order_relaxed);
  const int ry = pad.ry.load(std::memory_order_relaxed);
  state->gamepad.buttons = uint16_t(state->gamepad.buttons) | uint16_t(buttons);
  state->gamepad.left_trigger = uint8_t(lt);
  state->gamepad.right_trigger = uint8_t(rt);
  state->gamepad.thumb_lx = int16_t(lx);
  state->gamepad.thumb_ly = int16_t(ly);
  state->gamepad.thumb_rx = int16_t(rx);
  state->gamepad.thumb_ry = int16_t(ry);
  // Keep the original harness behaviour: once any injected input exists, the
  // packet counter advances on every poll in addition to carrying our state.
  state->packet_number = uint32_t(state->packet_number) + serial;
  if (buttons != pad_logged_buttons) {
    fprintf(stderr, "RU pad %04x\n", buttons);
    pad_logged_buttons = buttons;
  }
  if (lt != pad_logged_lt || rt != pad_logged_rt) {
    fprintf(stderr, "RU axes lt=%d rt=%d lx=%d ly=%d rx=%d ry=%d\n", lt, rt,
            lx, ly, rx, ry);
    pad_logged_lt = lt;
    pad_logged_rt = rt;
  }
}
#endif

#ifdef RU_APK
// Frames the game has presented since launch, for the on-screen counter.
extern "C" JNIEXPORT jlong JNICALL
Java_dev_ash_ruboot_Boot_frames(JNIEnv *, jobject) {
  return jlong(nfsmw::nativo::SwapsNativos());
}

extern "C" JNIEXPORT void JNICALL
Java_dev_ash_ruboot_Boot_background(JNIEnv *, jobject, jboolean hidden) {
  rex::cvar::SetFlagByName("audio_mute", hidden ? "true" : "false");
}
#endif
