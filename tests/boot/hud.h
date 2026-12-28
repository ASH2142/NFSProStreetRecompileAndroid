#pragma once
// Race state for the touch panel: which controls it needs and what its
// speedometer shows. RU TU2 addresses, found by comparing the HUD functions
// with the layout documented by DogFoxX/prostreet-ios.
//
// The HUD (r3) keeps 24 part pointers at +744 and a mask of shown parts at +840.
namespace hud {
enum Part { Tach = 0, Nitrous = 9, Boost = 10, Minimap = 11, LookBack = 17, Burnout = 22 };
enum Flag {
  Race = 1, Drag = 2, HasNitrous = 4, Warmup = 8, Kmh = 16, Abs = 32,
  Stability = 64, Traction = 128, NoShot = 256, MapOn = 512
};
enum Value { Flags, Speed, Gear, Rpm, MaxRpm, Redline, PerfectLow, PerfectHigh, Shots, Charge, Count };
constexpr uint64_t bit(Part p) { return uint64_t(1) << p; }

static std::atomic<bool> touch{false};
static std::atomic<int> values[Count];
static std::atomic<int64_t> seen{0};
static std::atomic<int> mapRequest{-1}; // 0 or 1 to change the game's own setting
static uint64_t wanted = 0; // game thread only

static int64_t now() {
  timespec t;
  clock_gettime(CLOCK_MONOTONIC, &t);
  return t.tv_sec * 1000ll + t.tv_nsec / 1000000;
}
static float loadF(uint8_t *base, uint32_t a) {
  const uint32_t v = REX_LOAD_U32(a);
  float f;
  std::memcpy(&f, &v, 4);
  return std::isfinite(f) ? f : 0;
}
static void storeF(uint8_t *base, uint32_t a, float f) {
  uint32_t v;
  std::memcpy(&v, &f, 4);
  REX_STORE_U32(a, v);
}

// Calls a virtual function without disturbing the interrupted guest function.
static uint32_t invoke(PPCContext &ctx, uint8_t *base, uint32_t object, uint32_t slot,
                       uint32_t r4 = 0, uint32_t r5 = 0, uint32_t r6 = 0) {
  const PPCContext saved = ctx;
  ctx.r1.u64 = (saved.r1.u32 - 0x400) & ~0xFu;
  ctx.r3.u64 = object;
  ctx.r4.u64 = r4;
  ctx.r5.u64 = r5;
  ctx.r6.u64 = r6;
  ctx.r7.s64 = ctx.r8.s64 = -1;
  ctx.ctr.u64 = REX_LOAD_U32(REX_LOAD_U32(object) + slot);
  REX_CALL_INDIRECT_FUNC(ctx.ctr.u32);
  const uint32_t result = ctx.r3.u32;
  ctx = saved;
  return result;
}

// The minimap is a setting of the player (5054), as sub_824B3518 toggles it from the
// controller. The panel has no such button in a race, so it changes it here.
static bool mapSetting(PPCContext &ctx, uint8_t *base, uint32_t player) {
  constexpr uint32_t kSettings = 0x82B586D0 + 28, kMap = 5054;
  const uint32_t settings = REX_LOAD_U32(kSettings);
  if (!settings) return true;
  const uint32_t index = invoke(ctx, base, player, 28);
  const int request = mapRequest.exchange(-1, std::memory_order_relaxed);
  if (request >= 0) {
    invoke(ctx, base, settings, 28, kMap, uint32_t(request), index);
    __android_log_print(ANDROID_LOG_INFO, "ProStreet", "HUD map set to %d", request);
  }
  const uint32_t out = (ctx.r1.u32 - 0x100) & ~0xFu;
  REX_STORE_U32(out, 0);
  invoke(ctx, base, settings, 24, kMap, out, index);
  return REX_LOAD_U32(out) != 0;
}

// A screen that takes controller input (pause, results, dialog) is above the HUD.
static bool menuOpen(uint8_t *base) {
  const uint32_t owner = REX_LOAD_U32(0x82C32A9C);
  const uint32_t engine = owner ? REX_LOAD_U32(owner) : 0;
  uint32_t p = engine ? REX_LOAD_U32(engine + 0xE0) : 0;
  for (int n = 0; p && n < 64; ++n, p = REX_LOAD_U32(p + 4)) {
    if (!REX_LOAD_U8(p + 0x28)) continue;
    const uint32_t name = REX_LOAD_U32(p + 0xC);
    if (!name) continue;
    const char *s = reinterpret_cast<const char *>(REX_RAW_ADDR(name));
    if (!std::strncmp(s, "FEAnyMovie", 10)) return true;
    if (REX_LOAD_U32(p + 0x20) && std::strncmp(s, "HUD_", 4)) return true;
  }
  return false;
}

// The steering plates lie where the minimap is, and the list of times comes down to
// 50% of the height. Between them the map fits smaller: its lower edge goes above the
// plates. Everything on the map is in one group, so its place and scale are enough.
static void placeMinimap(uint8_t *base, uint32_t hud) {
  constexpr float lift = 90;    // of the 521.7 units of the picture's height
  constexpr float shrink = .71f;
  struct Place { float x, y, sx, sy; };
  static uint32_t group = 0;
  static Place original{}, written{};
  const uint32_t map = REX_LOAD_U32(hud + 744 + 4 * Minimap);
  const uint32_t g = map ? REX_LOAD_U32(map + 0x30) : 0;
  const uint32_t data = g ? REX_LOAD_U32(g + 0x2C) : 0;
  const uint32_t track = map ? REX_LOAD_U32(map + 0x1C) : 0;
  const uint32_t picture = track ? REX_LOAD_U32(track + 0x2C) : 0;
  if (!data || !picture) { group = 0; return; }
  const Place at{loadF(base, data + 0x1C), loadF(base, data + 0x20),
                 loadF(base, data + 0x38), loadF(base, data + 0x3C)};
  if (g != group || at.x != written.x || at.y != written.y) { // a new race, or the game moved it
    const bool same = g == group;
    group = g;
    const Place before = original;
    original = written = at;
    if (same) { original.sx = before.sx; original.sy = before.sy; } // only its place was moved
  }
  Place want = original;
  if (touch.load(std::memory_order_relaxed)) {
    // From the group's place to the middle of the lower edge of the track's picture.
    const float dx = original.sx * loadF(base, picture + 0x1C);
    const float dy = original.sy * (loadF(base, picture + 0x20) + loadF(base, picture + 0x3C) / 2);
    want = {original.x + (1 - shrink) * dx, original.y - lift + (1 - shrink) * dy,
            original.sx * shrink, original.sy * shrink};
  }
  if (want.x == written.x && want.y == written.y && want.sx == written.sx) return;
  storeF(base, data + 0x1C, want.x);
  storeF(base, data + 0x20, want.y);
  storeF(base, data + 0x38, want.sx);
  storeF(base, data + 0x3C, want.sy);
  REX_STORE_U32(g + 0x1C, REX_LOAD_U32(g + 0x1C) | 0x02400000);
  written = want;
  __android_log_print(ANDROID_LOG_INFO, "ProStreet",
      "HUD map %.1f,%.1f x%.2f -> %.1f,%.1f x%.2f picture %.1f,%.1f %.1fx%.1f", original.x,
      original.y, original.sx, want.x, want.y, want.sx, loadF(base, picture + 0x1C),
      loadF(base, picture + 0x20), loadF(base, picture + 0x38), loadF(base, picture + 0x3C));
}

static void publish(PPCContext &ctx, uint8_t *base, uint32_t hud, uint32_t player) {
  const uint32_t tach = REX_LOAD_U32(hud + 744 + 4 * Tach);
  if (!tach || !player) return;
  const uint32_t v = tach + 328;
  // The game stops refreshing these while the part is hidden.
  invoke(ctx, base, v, 8);
  const uint32_t kind = REX_LOAD_U32(v + 0x40);
  const bool drag = kind == 6 || kind == 7;
  const int gear = int(REX_LOAD_U32(v + 0x14));
  int flags = 0;
  if ((wanted & (bit(Tach) | bit(Burnout))) && !menuOpen(base)) flags |= Race;
  if (drag) flags |= Drag;
  if (mapSetting(ctx, base, player)) flags |= MapOn;
  if (wanted & bit(Burnout)) flags |= Warmup;
  if (REX_LOAD_U32(v + 0x10) == 1) flags |= Kmh;
  if (REX_LOAD_U8(v + 0x34)) flags |= Abs;
  if (REX_LOAD_U8(v + 0x35)) flags |= Stability;
  if (REX_LOAD_U8(v + 0x36)) flags |= Traction;
  const int maxRpm = std::max(int(REX_LOAD_U32(tach + 0x128)), 1000);
  const int pieces = int(REX_LOAD_U32(tach + 0x14));
  const int red = pieces > 0 ? int(int64_t(maxRpm) * int(REX_LOAD_U32(tach + 0x12C)) / pieces) : maxRpm;
  const bool window = drag && gear >= 1 && gear != int(REX_LOAD_U32(v + 0x18));
  int shots = 0, charge = 0;
  if (wanted & bit(Nitrous)) {
    flags |= HasNitrous;
    const uint32_t n = (ctx.r1.u32 - 0x100) & ~0xFu;
    std::memset(REX_RAW_ADDR(n), 0, 0x20);
    REX_STORE_U32(n, 0x820A5444);
    REX_STORE_U32(n + 8, player);
    invoke(ctx, base, n, 8);
    shots = std::clamp(int(REX_LOAD_U32(n + 0xC)), 0, 9);
    charge = int(std::clamp(loadF(base, n + 0x10), 0.f, 1.f) * 1000);
    if (REX_LOAD_U8(n + 0x14)) flags |= NoShot;
  }
  const int next[Count] = {flags, int(std::lround(std::fabs(loadF(base, v + 0xC)))), gear,
      int(loadF(base, v + 0x24)), maxRpm, red,
      window ? int(loadF(base, v + 0x1C)) : 0, window ? int(loadF(base, v + 0x20)) : 0,
      shots, charge};
  static int logged = -1;
  if ((flags & 15) != logged) {
    logged = flags & 15;
    __android_log_print(ANDROID_LOG_INFO, "ProStreet",
        "HUD state=%d kind=%u gear=%d rpm=%d/%d red=%d shots=%d", logged, kind,
        gear, next[Rpm], maxRpm, red, shots);
  }
  for (int i = 0; i < Count; ++i) values[i].store(next[i], std::memory_order_relaxed);
  seen.store(now(), std::memory_order_release);
}
} // namespace hud

// Which HUD parts are shown.
REX_EXTERN(__imp__sub_824B3BD0);
REX_EXTERN(sub_824B3BD0) {
  __imp__sub_824B3BD0(ctx, base);
  using namespace hud;
  // Looking back leaves only its own part: keep the last race state, or the
  // button would vanish under the finger.
  const uint64_t shown = ctx.r3.u64;
  if ((shown & bit(Tach)) || !(shown & bit(LookBack))) wanted = shown;
  if (touch.load(std::memory_order_relaxed))
    ctx.r3.u64 &= ~(bit(Tach) | bit(Nitrous) | bit(Boost));
}

// HUD update: r3 HUD, r4 player.
REX_EXTERN(__imp__sub_824B3168);
REX_EXTERN(sub_824B3168) {
  const uint32_t object = ctx.r3.u32, player = ctx.r4.u32;
  __imp__sub_824B3168(ctx, base);
  hud::placeMinimap(base, object);
  // With a gamepad the panel is hidden and the game's own HUD is left alone.
  if (hud::touch.load(std::memory_order_relaxed)) hud::publish(ctx, base, object, player);
}

extern "C" JNIEXPORT void JNICALL
Java_dev_ash_ruboot_Boot_map(JNIEnv *, jobject, jboolean on) {
  hud::mapRequest.store(on == JNI_TRUE, std::memory_order_relaxed);
}

extern "C" JNIEXPORT void JNICALL
Java_dev_ash_ruboot_Boot_hud(JNIEnv *env, jobject, jboolean touch, jintArray out) {
  hud::touch.store(touch == JNI_TRUE, std::memory_order_relaxed);
  jint v[hud::Count];
  const int64_t seen = hud::seen.load(std::memory_order_acquire);
  for (int i = 0; i < hud::Count; ++i) v[i] = hud::values[i].load(std::memory_order_relaxed);
  if (!seen || hud::now() - seen > 500) v[hud::Flags] = 0; // the race was left
  if (env->GetArrayLength(out) >= hud::Count) env->SetIntArrayRegion(out, 0, hud::Count, v);
}
