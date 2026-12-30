#pragma once
#include <cstring>
#include "ru_weak.h"

// Based on ProStreet NX 9d6a213, native/render_tiling_hooks.cpp.
// RU TU2 passes the AA table in r3 to the render target constructor.
// Use the game's own single-pass rectangles, without relying on US globals.
REX_EXTERN(__imp__sub_82272138);
REX_EXTERN(sub_82272138) {
  const uint32_t obj = ctx.r3.u32;
  if (obj && obj <= UINT32_MAX - 868) {
    auto *table = base + obj;
    auto read = [&](unsigned offset) {
      uint32_t value;
      std::memcpy(&value, table + offset, sizeof value);
      return __builtin_bswap32(value);
    };
    constexpr unsigned single = 2;
    if (read(4 + single * 4) == 1 && read(28 + single * 4) == 1280 &&
        read(52 + single * 4) == 736 && read(76 + single * 4) == 0) {
      fprintf(stderr, "RU tiling %u/%u/%u -> single 1280x736\n",
              read(16), read(20), read(24));
      for (unsigned mode = 3; mode < 6; ++mode) {
        for (unsigned field : {4u, 28u, 52u, 76u})
          std::memcpy(table + field + mode * 4, table + field + single * 4, 4);
        for (unsigned field : {100u, 484u})
          std::memcpy(table + field + mode * 64, table + field + single * 64, 64);
      }
    } else {
      fprintf(stderr, "RU tiling unexpected table, unchanged\n");
    }
  }
  __imp__sub_82272138(ctx, base);
}

// ProStreet NX render_tiling_hooks.cpp, adapted for RU and native PM4 swaps.
REXCVAR_DEFINE_INT32(ru_faces, 6, "GPU", "Reflection faces per swap (6 for stock)");
REXCVAR_DEFINE_INT32(ru_shadows, 2, "GPU", "Shadow update interval (1 for stock)");

REX_EXTERN(__imp__sub_82285798);
REX_EXTERN(sub_82285798) {
  __imp__sub_82285798(ctx, base);
  // A throttle mixes different camera positions on adjacent cube faces.
  // Leave the game's visibility flags untouched in the default quality mode.
  const int budget = ru_weak::has(ru_weak::kFaces) ? int(ru_weak::kFacesPerFrame)
                                                : std::clamp(REXCVAR_GET(ru_faces), 1, 6);
  if (budget == 6) {
    static std::atomic_flag logged = ATOMIC_FLAG_INIT;
    if (!logged.test_and_set())
      fprintf(stderr, "RU cube native (all requested faces per frame)\n");
    return;
  }
  constexpr uint32_t first = 0x8307A060 + 41 * 112;
  static thread_local unsigned original = 0, written = 64;
  unsigned active = 0;
  for (unsigned i = 0; i < 6; ++i) {
    auto view = base + first + i * 112;
    uint32_t id;
    std::memcpy(&id, view + 8, 4);
    if (__builtin_bswap32(id) != 41 + i || view[12] > 1)
      return;
    active |= view[12] << i;
  }
  if (active != written) original = active;
  const unsigned count = __builtin_popcount(original);
  if (!count) { written = 64; return; }
  const unsigned take = std::min(count, unsigned(budget));
  static thread_local uint64_t frame;
  ++frame;  // not the swap count: the renderer can lag and show a half twice
  // Refresh every face when the cube first becomes active.
  unsigned mask = original;
  if (written != 64 && written && take < count) {
    mask = 0;
    unsigned ordinal = 0;
    for (unsigned i = 0; i < 6; ++i)
      if (original & (1u << i))
        if ((ordinal++ + count - (frame * take) % count) % count < take)
          mask |= 1u << i;
  }
  for (unsigned i = 0; i < 6; ++i)
    base[first + i * 112 + 12] = (mask >> i) & 1;
  written = mask;
  static thread_local unsigned logs;
  if (logs++ < 10)
    fprintf(stderr, "RU cube frame=%llu %02x -> %02x\n", (unsigned long long)frame, original, mask);
}

// Size in pixels (of 720 lines) of a piece of scenery, only used to skip it or
// pick a simpler model. The game skips it below 18 in the scene, 32 in reflections.
REX_EXTERN(__imp__sub_8268FBC0);
REX_EXTERN(sub_8268FBC0) {
  __imp__sub_8268FBC0(ctx, base);
  if (ru_weak::has(ru_weak::kDetail) && ctx.r3.s32 > 1) ctx.r3.s64 = std::max(ctx.r3.s32 * 3 / 4, 2);
}

REX_EXTERN(__imp__sub_822642C8);
REX_EXTERN(sub_822642C8) {
  static thread_local unsigned calls;
  const auto interval = std::clamp(REXCVAR_GET(ru_shadows), 1, 4);
  if (!ctx.r4.u8 && calls++ % interval) {
    if (calls < 6) fprintf(stderr, "RU shadow skip %u\n", calls);
    return;
  }
  __imp__sub_822642C8(ctx, base);
}

// The RU render worker polls until the producer closes the batch (+8)
// and the two counts match. Keep the newest record pending while open:
// the producer can still be filling its callback and length fields.
REX_EXTERN(__imp__sub_825EA030);
REX_EXTERN(sub_825EA030) {
  if (ctx.lr == 0x8225D484 && ctx.r3.u32 == 0x82B51F4C &&
      !REX_LOAD_U8(ctx.r3.u32 + 8)) {
    if (ctx.r4.u32 <= 1) {
      usleep(50);
      return;
    }
    --ctx.r4.u64;
  }
  std::atomic_thread_fence(std::memory_order_acquire);
  __imp__sub_825EA030(ctx, base);
}
