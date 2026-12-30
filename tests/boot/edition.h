#pragma once
// Include after nfspsru_pch.h. The hooks are written with the names of the Russian
// executable (711A72AA, TU2 0.0.2.16). The English one (23801945, TU2 0.0.2.11) has
// the same functions, instruction for instruction, at other places. Data addresses
// used by the hooks are the same in both.
#ifdef PS_US
#define PS_ENTRY 0x82A8A190
#define PS_SUFFIX "-us"
// HUD
#define sub_824B3BD0 sub_824B3B80
#define __imp__sub_824B3BD0 __imp__sub_824B3B80
#define sub_824B3168 sub_824B3118
#define __imp__sub_824B3168 __imp__sub_824B3118
// Size of scenery on screen
#define sub_8268FBC0 sub_8268F920
#define __imp__sub_8268FBC0 __imp__sub_8268F920
// Render queue
#define sub_825EA030 sub_825E9D68
#define __imp__sub_825EA030 __imp__sub_825E9D68
// Shader creation
#define sub_8287C250 sub_8287BF70
#define __imp__sub_8287C250 __imp__sub_8287BF70
#define sub_8287C6D0 sub_8287C3F0
#define __imp__sub_8287C6D0 __imp__sub_8287C3F0
#define sub_82894F00 sub_82894C20
#define __imp__sub_82894F00 __imp__sub_82894C20
#define sub_82895698 sub_828953B8
#define __imp__sub_82895698 __imp__sub_828953B8
#else
#define PS_ENTRY 0x82A8A470
#define PS_SUFFIX ""
#endif
