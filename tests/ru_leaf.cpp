#include "nfspsru_pch.h"
#include <cstdio>
DECLARE_REX_FUNC(sub_82140000);
DECLARE_REX_FUNC(sub_821427E0);

int main() {
  alignas(64) uint8_t arena[4096]{};
  PPCContext ctx{};
  ctx.r3.u64 = 256;
  ctx.f1.f64 = 1.25;
  ctx.f2.f64 = -2.5;
  ctx.f3.f64 = 0.125;
  sub_82140000(ctx, arena);
  const uint8_t expected[]{0x3f, 0xa0, 0, 0, 0xc0, 0x20, 0, 0, 0x3e, 0, 0, 0};
  if (memcmp(arena + 256, expected, sizeof expected))
    return 1;
  sub_821427E0(ctx, arena);
  if (ctx.r3.u32 != 0x3fa00000)
    return 2;
  puts("RU ARM64 sub_82140000 store and sub_821427E0 load: PASS");
}
