#include "nfspsru_pch.h"
#include "edition.h"
#include "nfsps_mw_hooks.h"
using namespace nfsps::mwport;
REX_EXTERN(__imp__sub_8287C250);
REX_EXTERN(__imp__sub_8287C6D0);
REX_EXTERN(__imp__sub_82894F00);
REX_EXTERN(__imp__sub_82895698);

static void created(PPCContext& ctx, uint8_t* base, bool vertex, PPCFunc* fn) {
  auto container = ctx.r3.u32;
  auto entry = IdentifyShaderCreation(base, container, vertex);
  auto code = entry ? ReadShaderCode(base, container) : ShaderCode{};
  fn(ctx, base);
  RememberShaderCreation(base, ctx.r3.u32, entry, code, vertex);
}
REX_EXTERN(sub_8287C250) { created(ctx, base, false, __imp__sub_8287C250); }
REX_EXTERN(sub_8287C6D0) { created(ctx, base, true, __imp__sub_8287C6D0); }
REX_EXTERN(sub_82894F00) {
  auto object = ctx.r3.u32, dest = ctx.r4.u32, variant = ctx.r7.u32;
  __imp__sub_82894F00(ctx, base);
  RememberPatchedVertex(base, object, dest, variant);
}
REX_EXTERN(sub_82895698) {
  auto dest = ctx.r4.u32, descriptor = ctx.r3.u32;
  __imp__sub_82895698(ctx, base);
  RefreshPatchedVertex(base, dest, descriptor);
}
