"""Generate Android variants of the NX translation units in build/."""

import re
from pathlib import Path

nx = Path("build/prostreet-nx/sc/src/mwport")
out = Path("build/boot")
out.mkdir(exist_ok=True, parents=True)


def save(name, text):
    path = out / name
    if not path.exists() or path.read_text() != text:
        path.write_text(text)


# Vulkan synchronization adapted from NFSMW-Recompiled-Mobile 248aff9
# (nfsmw_nativo_sincronizacion.h, GPL-3.0). VK_IMAGE_LAYOUT_GENERAL is only a
# layout: passes and transfers that share an image still need dependencies.
save("ru_sync.h", """#pragma once
// Include after the SDK headers: they configure vulkan.h.

#include <sched.h>
#include <unistd.h>
#include <algorithm>
#include <atomic>
#include <cstdio>
#include <fstream>
#include <string>
#include <utility>
#include <vector>

REXCVAR_DECLARE(bool, ru_sync_passes);
REXCVAR_DECLARE(bool, ru_sync_transfers);

namespace ru_sync {
inline constexpr VkPipelineStageFlags kPassStages =
    VK_PIPELINE_STAGE_VERTEX_SHADER_BIT | VK_PIPELINE_STAGE_FRAGMENT_SHADER_BIT |
    VK_PIPELINE_STAGE_EARLY_FRAGMENT_TESTS_BIT | VK_PIPELINE_STAGE_LATE_FRAGMENT_TESTS_BIT |
    VK_PIPELINE_STAGE_COLOR_ATTACHMENT_OUTPUT_BIT;
inline constexpr VkAccessFlags kPassAccess =
    VK_ACCESS_SHADER_READ_BIT | VK_ACCESS_COLOR_ATTACHMENT_READ_BIT |
    VK_ACCESS_COLOR_ATTACHMENT_WRITE_BIT | VK_ACCESS_DEPTH_STENCIL_ATTACHMENT_READ_BIT |
    VK_ACCESS_DEPTH_STENCIL_ATTACHMENT_WRITE_BIT;
inline constexpr VkPipelineStageFlags kStages = kPassStages | VK_PIPELINE_STAGE_TRANSFER_BIT;
// No vertex shader of the game samples a texture. Mali runs vertex work of the
// next pass while it shades this one, unless a dependency names that stage.
inline bool vertex = true;
// Submit a scene while the previous one is still running.
inline bool overlap = false;
inline bool marks = true;  // GPU timestamps between categories
// A frame later than a 60 Hz tick is shown at once instead of at the next tick.
inline bool free_swap = true;
// The game's render thread sleeps instead of spinning while it waits for the ring.
inline std::atomic<bool> ring_sleep{false};
// Keep the ring thread on the fastest cores. Call it on that thread.
inline bool ring_pin = false;
inline void pinRing(bool pin) {
  static const auto masks = [] {
    std::pair<cpu_set_t, cpu_set_t> m;  // fast, all
    CPU_ZERO(&m.first);
    CPU_ZERO(&m.second);
    std::vector<long> speed;
    for (int i = 0; i < CPU_SETSIZE; ++i) {
      const std::string cpu = "/sys/devices/system/cpu/cpu" + std::to_string(i);
      if (access(cpu.c_str(), F_OK)) break;
      long v = 0;
      if (!(std::ifstream(cpu + "/cpu_capacity") >> v))
        std::ifstream(cpu + "/cpufreq/cpuinfo_max_freq") >> v;
      speed.push_back(v);
    }
    const long best = speed.empty() ? 0 : *std::max_element(speed.begin(), speed.end());
    int fast = 0;
    for (size_t i = 0; i < speed.size(); ++i) {
      CPU_SET(i, &m.second);
      if (speed[i] == best) {
        CPU_SET(i, &m.first);
        ++fast;
      }
    }
    fprintf(stderr, "RU cores %zu, fast %d\\n", speed.size(), fast);
    return m;
  }();
  ring_pin = pin;
  if (sched_setaffinity(0, sizeof(cpu_set_t), pin ? &masks.first : &masks.second))
    fprintf(stderr, "RU ring affinity failed\\n");
}
inline VkPipelineStageFlags vertexStage() { return vertex ? VK_PIPELINE_STAGE_VERTEX_SHADER_BIT : 0; }
inline VkPipelineStageFlags only(VkPipelineStageFlags stages) {
  return vertex ? stages : stages & ~VkPipelineStageFlags(VK_PIPELINE_STAGE_VERTEX_SHADER_BIT);
}
inline constexpr VkAccessFlags kAccess =
    kPassAccess | VK_ACCESS_TRANSFER_READ_BIT | VK_ACCESS_TRANSFER_WRITE_BIT;

// The create info keeps a pointer to deps until vkCreateRenderPass.
inline void passDependencies(VkSubpassDependency (&deps)[2], VkRenderPassCreateInfo &info) {
  if (!REXCVAR_GET(ru_sync_passes)) return;
  deps[0] = {VK_SUBPASS_EXTERNAL, 0, only(kStages), only(kPassStages), kAccess, kPassAccess, 0};
  deps[1] = {0, VK_SUBPASS_EXTERNAL, only(kPassStages), only(kStages), kPassAccess, kAccess, 0};
  info.dependencyCount = 2;
  info.pDependencies = deps;
}

// Copy, clear and blit commands are not ordered with one another by Vulkan.
template <typename Functions>
inline void beforeTransfer(const Functions &dfn, VkCommandBuffer commands) {
  if (!REXCVAR_GET(ru_sync_transfers)) return;
  VkMemoryBarrier barrier{VK_STRUCTURE_TYPE_MEMORY_BARRIER};
  barrier.srcAccessMask = VK_ACCESS_TRANSFER_WRITE_BIT;
  barrier.dstAccessMask = VK_ACCESS_TRANSFER_READ_BIT | VK_ACCESS_TRANSFER_WRITE_BIT;
  dfn.vkCmdPipelineBarrier(commands, VK_PIPELINE_STAGE_TRANSFER_BIT,
                           VK_PIPELINE_STAGE_TRANSFER_BIT, 0, 1, &barrier, 0, nullptr, 0, nullptr);
}
}  // namespace ru_sync
""")


# A resolve clears its render target for the next use. On a tiled GPU a separate
# clear is written to memory and loaded back by the next pass, and the images
# (1280 rows) are taller than the area drawn (768). Remember the clear instead:
# the next pass takes it as loadOp CLEAR, and the rows below its area stay owed
# until something really reads them.
save("ru_clear.h", """#pragma once
#include <algorithm>
#include <cstdio>
#include <functional>
#include <vector>
#include "nfsmw_nativo_dibujos.h"
#include "ru_sync.h"

REXCVAR_DECLARE(bool, ru_defer_clears);

namespace ru_clear {
struct Owed {
  nfsmw::nativo::ImagenNativa image;
  VkClearValue value;
  uint32_t from;  // rows [from, height) still hold the old contents
};
// Only the ring thread records work, so no lock.
inline std::vector<Owed> owed;
inline std::function<bool(const Owed &)> clearNow;  // set by the draw renderer
inline uint64_t deferred, in_pass, forced, forced_rows, failed;

inline Owed *find(VkImage image) {
  for (auto &o : owed)
    if (o.image.imagen == image) return &o;
  return nullptr;
}
inline void drop(VkImage image) {
  std::erase_if(owed, [&](const Owed &o) { return o.image.imagen == image; });
}
inline bool defer(const nfsmw::nativo::ImagenNativa &image, const VkClearValue &value) {
  drop(image.imagen);
  // The ordering of loadOp CLEAR relies on the pass dependencies.
  if (!clearNow || !image.vista || !REXCVAR_GET(ru_defer_clears) || !REXCVAR_GET(ru_sync_passes))
    return false;
  owed.push_back({image, value, 0});
  if (++deferred % 20000 == 0)
    fprintf(stderr, "RU clears deferred=%llu in_pass=%llu forced=%llu rows=%llu failed=%llu owed=%zu\\n",
            (unsigned long long)deferred, (unsigned long long)in_pass, (unsigned long long)forced,
            (unsigned long long)forced_rows, (unsigned long long)failed, owed.size());
  return true;
}
// Make rows [0, rows) of the image valid before a use other than a pass.
inline void need(VkImage image, uint32_t rows = UINT32_MAX) {
  if (owed.empty()) return;
  const Owed *o = find(image);
  if (!o || (o->from && rows <= o->from)) return;
  const Owed now = *o;
  drop(image);
  ++forced;
  forced_rows += now.image.alto - now.from;
  if (!clearNow(now) && ++failed <= 8)
    fprintf(stderr, "RU clear failed %ux%u from %u\\n", now.image.ancho, now.image.alto, now.from);
}
inline void beforeCopy(VkImage from, VkImage to, const VkImageCopy &c) {
  need(from, uint32_t(c.srcOffset.y) + c.extent.height);
  need(to, uint32_t(c.dstOffset.y) + c.extent.height);
}
}  // namespace ru_clear
""")


# Internal resolution. The game always draws 1280-pitch targets; scale those
# host images, their passes, resolves and the presented frame together.
# Everything downstream of a resolve rectangle then works in host pixels.
# Launcher option "slow device": cheaper picture, off by default.
save("ru_weak.h", """#pragma once
#include <atomic>
#include <rex/cvar.h>

REXCVAR_DECLARE(int32_t, ru_weak);

namespace ru_weak {
enum : int32_t { kHalf = 1, kFaces = 2, kDetail = 4 };
// Three faces per frame: opposite halves of the cube are one frame apart.
inline constexpr unsigned kFacesPerFrame = 3;
inline int32_t chosen() {
  static const int32_t value = REXCVAR_GET(ru_weak);
  return value;
}
inline std::atomic<int32_t> off{0};  // switched by ru_ab
inline bool has(int32_t bit) { return chosen() & ~off.load(std::memory_order_relaxed) & bit; }
}  // namespace ru_weak
""")
save("ru_scale.h", """#pragma once
#include <algorithm>
#include <cstdint>
#include <rex/cvar.h>
#include "ru_weak.h"

REXCVAR_DECLARE(int32_t, ru_resolution);

namespace ru_scale {
inline constexpr uint32_t kScene = 1280;
// Multiples of 25 keep the 32-pixel resolve alignment exact.
inline int32_t percent() {
  static const int32_t value = std::clamp(REXCVAR_GET(ru_resolution), 50, 150) / 25 * 25;
  return value;
}
// Glow and other full-screen effects are drawn at half of 1280x720 whatever the
// resolution of the game. ru_weak halves that; the image size is fixed at start.
inline int32_t percent(uint32_t pitch) {
  return pitch == kScene ? percent() : pitch == kScene / 2 && (ru_weak::chosen() & ru_weak::kHalf) ? 50 : 100;
}
inline bool active(uint32_t pitch) { return percent(pitch) != 100; }
template <typename T>
inline T at(uint32_t pitch, T v) {
  return active(pitch) ? T(int64_t(v) * percent(pitch) / 100) : v;
}
inline float factor(uint32_t pitch) { return active(pitch) ? float(percent(pitch)) / 100.0f : 1.0f; }
}  // namespace ru_scale
""")


# Without the renderer the game keeps running behind a black screen. Leave the
# reason for the start screen (Boot.java) and stop instead.
save("ru_refuse.h", """#pragma once
#include <cstdio>
#include <unistd.h>

[[noreturn]] inline void ru_refuse(const char* reason) {
  if (FILE* f = fopen("refused.txt", "w")) {
    fputs(reason, f);
    fclose(f);
  }
  fprintf(stderr, "RU driver refused: %s\\n", reason);
  _exit(9);
}
""")


def include_sync(text):
    first = re.search(r"^REXCVAR_D", text, re.M).start()
    return text[:first] + '#include "ru_sync.h"\n#include "ru_clear.h"\n#include "ru_scale.h"\n#include "ru_refuse.h"\n' + text[first:]


def sync_transfers(text, commands, expected):
    """Order every recorded transfer after the previous one."""
    call = re.compile(
        r"^( *)(?=(?:copiar_imagen_|blit_|borrar_profundidad_"
        r"|dfn_\.vkCmd(?:ClearColorImage|CopyImageToBuffer|CopyBufferToImage))"
        r"\(" + commands + r",)", re.M)
    text, count = call.subn(rf"\1ru_sync::beforeTransfer(dfn_, {commands});\n\1", text)
    assert count == expected, (commands, count)
    return text


# GPUs without block-compressed textures and Vulkan 1.1 drivers (mostly Mali),
# from NFSMW-Recompiled-Mobile 248aff9 (GPL-3.0).
mw = Path("build/mw-android/nativo/app/src")
for header in ("nfsmw_texturas_bc.h", "nfsmw_spirv_vulkan11.h", "nfsmw_gpu_compatibilidad.h"):
    save(header, (mw / header).read_text())
save("ru_compat.h", """#pragma once
#include <vector>
#include "nfsmw_spirv_vulkan11.h"
#include "nfsmw_texturas_bc.h"

namespace ru_compat {
inline bool spirv13 = false;  // set once, before any module is created

template <class Functions>
VkResult createModule(const Functions &dfn, VkDevice device, VkShaderModuleCreateInfo info,
                      VkShaderModule *module) {
  std::vector<uint32_t> converted;
  if (spirv13 && nfsmw::spirv11::Necesita(info.pCode, info.codeSize / 4)) {
    converted = nfsmw::spirv11::Convertir(info.pCode, info.codeSize / 4);
    if (!converted.empty()) {
      info.codeSize = converted.size() * 4;
      info.pCode = converted.data();
    }
  }
  return dfn.vkCreateShaderModule(device, &info, nullptr, module);
}

inline uint32_t blockIndex(VkFormat format) {
  switch (format) {
    case VK_FORMAT_BC1_RGBA_UNORM_BLOCK: return 1;
    case VK_FORMAT_BC2_UNORM_BLOCK: return 2;
    case VK_FORMAT_BC3_UNORM_BLOCK: return 3;
    case VK_FORMAT_BC4_UNORM_BLOCK: return 4;
    case VK_FORMAT_BC5_UNORM_BLOCK: return 5;
    default: return 0;
  }
}

// RGBA8 -> A1R5G5B5. BC1 colours are 5:6:5 with 1-bit alpha.
inline void packA1R5G5B5(std::vector<uint8_t> &data) {
  const size_t n = data.size() / 4;
  for (size_t i = 0; i < n; ++i) {
    const uint8_t *c = data.data() + i * 4;
    const uint16_t v = uint16_t((c[3] >> 7) << 15 | (c[0] >> 3) << 10 | (c[1] >> 3) << 5 | c[2] >> 3);
    data[i * 2] = uint8_t(v);
    data[i * 2 + 1] = uint8_t(v >> 8);
  }
  data.resize(n * 2);
}
}  // namespace ru_compat
""")

name = "nfsmw_nativo_dibujos.cpp"
s = (nx / name).read_text()
start = s.index(
    "    for (uint32_t i = 0; i < 4; ++i)", s.index("  bool CrearDescriptores()")
)
end = s.index("    const VkDescriptorPoolSize tamanos", start)
s = (
    s[:start]
    + """
    // RU compact SPIR-V: 2D, (3D + cube), samplers, dynamic UBO.
    for (unsigned i = 0; i < 4; ++i) montones_[i].capacidad = kCapacidadMonton[i];
    for (unsigned i = 0; i < 3; ++i) {
      VkDescriptorSetLayoutBinding bindings[2]{};
      VkDescriptorBindingFlags flags[] = {banderas_enlace, banderas_enlace};
      unsigned n = i == 1 ? 2 : 1;
      for (unsigned b = 0; b < n; ++b) {
        unsigned heap = i == 2 ? 3 : i + b;
        bindings[b] = {b, kTipos[heap], kCapacidadMonton[heap],
                       VK_SHADER_STAGE_VERTEX_BIT | VK_SHADER_STAGE_FRAGMENT_BIT, nullptr};
      }
      VkDescriptorSetLayoutBindingFlagsCreateInfo ext{
          VK_STRUCTURE_TYPE_DESCRIPTOR_SET_LAYOUT_BINDING_FLAGS_CREATE_INFO, nullptr, n, flags};
      VkDescriptorSetLayoutCreateInfo info{VK_STRUCTURE_TYPE_DESCRIPTOR_SET_LAYOUT_CREATE_INFO,
          &ext, VK_DESCRIPTOR_SET_LAYOUT_CREATE_UPDATE_AFTER_BIND_POOL_BIT, n, bindings};
      if (dfn_.vkCreateDescriptorSetLayout(device_, &info, nullptr, &layouts_[i]) != VK_SUCCESS)
        return false;
    }
"""
    + s[end:]
)
for old, new in [
    ("layout_pipeline_, 0, 4,", "layout_pipeline_, 0, 3,"),
    ("layout_pipeline_, 4, 1,", "layout_pipeline_, 3, 1,"),
    ("reserva.descriptorSetCount = 4;", "reserva.descriptorSetCount = 3;"),
    ("VkDescriptorSetLayout, 5>", "VkDescriptorSetLayout, 4>"),
    ("layouts_[3], layout_ubo_", "layout_ubo_"),
    ("info_layout.setLayoutCount = 5;", "info_layout.setLayoutCount = 4;"),
    (
        "sets_[monton];\n    escritura.dstBinding = 0;",
        "sets_[monton == 2 ? 1 : monton];\n    escritura.dstBinding = monton == 2;",
    ),
    ("escritura.dstSet = sets_[3];", "escritura.dstSet = sets_[2];"),
]:
    assert old in s, old
    s = s.replace(old, new)
# Optional shader bisection. No file polling unless explicitly armed at launch.
marker = "diag_omitir_ps_texto_ = REXCVAR_GET(nfsmw_nativo_diag_omitir_ps);"
assert s.count(marker) == 1
s = "#include <fstream>\n" + s.replace(marker, marker + """
    static const bool live = std::ifstream("probe.ps").good();
    if (live) {
      static std::string skip;
      if (!(fotograma_ % 8)) {
        std::ifstream probe("probe.ps");
        if (!std::getline(probe, skip)) skip.clear();
      }
      diag_omitir_ps_texto_ = skip;
    }
""")
marker = "    VkRenderPass pase;\n    if (dfn_.vkCreateRenderPass("
assert s.count(marker) == 1
s = s.replace(marker, "    VkSubpassDependency deps[2];\n    ru_sync::passDependencies(deps, info);\n" + marker)
s = include_sync(sync_transfers(s, "subida", 3))


def once(text, old, new):
    assert text.count(old) == 1, (text.count(old), old)
    return text.replace(old, new)


s = once(s, "  VkRenderPass CrearPase(const uint32_t formatos[5], uint32_t modo_carga) const {\n",
         """  VkRenderPass CrearPase(const uint32_t formatos[5], uint32_t modo_carga) const {
    // Bits 4..8: attachments whose owed clear becomes this pass's loadOp.
    const uint32_t ru_mask = modo_carga >> 4 & 31;
    modo_carga &= 15;
""")
s = once(s, "const bool borrar = modo_carga == kCargaBorrar ||",
         "const bool borrar = (ru_mask >> i & 1) || modo_carga == kCargaBorrar ||")
s = once(s, "a.loadOp = modo_carga == kCargaIgnorar ? VK_ATTACHMENT_LOAD_OP_DONT_CARE",
         "a.loadOp = modo_carga == kCargaIgnorar && !borrar ? VK_ATTACHMENT_LOAD_OP_DONT_CARE")
s = once(s, """    const uint32_t carga =
        borrar_z_humo ? kCargaBorrarProfundidad : sombras_sin_load ? kCargaIgnorar : kCargaLeer;
""", """    uint32_t ru_rows = alto;
    if (area_util_)
      if (const auto it = alto_util_.find(pitch); it != alto_util_.end()) ru_rows = std::min(ru_rows, it->second);
    uint32_t ru_mask = 0;
    for (uint32_t i = 0; i < 5 && !ru_clear::owed.empty(); ++i) {
      if (!imagenes[i]) continue;
      const auto* o = ru_clear::find(imagenes[i]->imagen);
      if (!o) continue;
      if (ancho != imagenes[i]->ancho || (i == 4 && borrar_z_humo))
        ru_clear::need(imagenes[i]->imagen);
      else if (o->from == 0)
        ru_mask |= 1u << i;
      else
        ru_clear::need(imagenes[i]->imagen, ru_rows);
    }
    const uint32_t carga =
        (borrar_z_humo ? kCargaBorrarProfundidad : sombras_sin_load ? kCargaIgnorar : kCargaLeer) | ru_mask << 4;
""")
marker = "    for (const ImagenNativa* imagen : imagenes) {\n      if (imagen) {\n        contexto_->AnotarAreaDePase("
s = once(s, marker, """    if (ru_mask) {
      if (!borrar_z_humo) borrados = {};
      uint32_t n = 0;
      for (uint32_t i = 0; i < 5; ++i) {
        if (!imagenes[i]) continue;
        if (ru_mask >> i & 1) {
          auto* o = ru_clear::find(imagenes[i]->imagen);
          borrados[n] = o->value;
          o->from = alto_pase;
          ++ru_clear::in_pass;
          if (alto_pase >= imagenes[i]->alto) ru_clear::drop(imagenes[i]->imagen);
        }
        ++n;
      }
      inicio.clearValueCount = n;
      inicio.pClearValues = borrados.data();
    }
""" + marker)
s = once(s, "  bool BorrarProfundidadEnPase(VkCommandBuffer comandos,", """  bool ClearOwed(const ru_clear::Owed& o) {
    TerminarPase();  // may submit, so take the command buffer after it
    const VkCommandBuffer cmd = contexto_->ComandosTrabajo();
    if (!cmd) return false;
    const bool color = o.image.formato != VK_FORMAT_D24_UNORM_S8_UINT &&
                       o.image.formato != VK_FORMAT_D32_SFLOAT_S8_UINT;
    uint32_t formatos[5] = {};
    std::array<VkImageView, 5> vistas{};
    formatos[color ? 0 : 4] = uint32_t(o.image.formato);
    vistas[color ? 0 : 4] = o.image.vista;
    const VkRenderPass pase = PaseDe(formatos, kCargaBorrar);
    if (!pase) return false;
    const VkFramebuffer framebuffer = FramebufferDe(pase, vistas, o.image.ancho, o.image.alto);
    if (!framebuffer) return false;
    VkRenderPassBeginInfo inicio{VK_STRUCTURE_TYPE_RENDER_PASS_BEGIN_INFO};
    inicio.renderPass = pase;
    inicio.framebuffer = framebuffer;
    inicio.renderArea = {{0, int32_t(o.from)}, {o.image.ancho, o.image.alto - o.from}};
    inicio.clearValueCount = 1;
    inicio.pClearValues = &o.value;
    dfn_.vkCmdBeginRenderPass(cmd, &inicio, VK_SUBPASS_CONTENTS_INLINE);
    dfn_.vkCmdEndRenderPass(cmd);
    return true;
  }

  bool BorrarProfundidadEnPase(VkCommandBuffer comandos,""")
s = once(s, """                       ? float(ancho) / float(pitch)
                       : 1.0f;""", """                       ? float(ancho) / float(pitch)
                       : ru_scale::factor(pitch);""")
# Texel offsets and unnormalized fetches are in guest texels.
s = once(s, "        ancho_host_out = resuelta->ancho;\n        alto_host_out = resuelta->alto;\n",
         "        ancho_host_out = resuelta->ancho_guest ? resuelta->ancho_guest : resuelta->ancho;\n"
         "        alto_host_out = resuelta->alto_guest ? resuelta->alto_guest : resuelta->alto;\n")
s = once(s, "nombre);\n        return false;\n", "nombre);\n        ru_refuse(nombre);\n")
s = once(s, """no se pudieron preparar los dibujos nativos");
""", """no se pudieron preparar los dibujos nativos");
    ru_refuse("draw resources");
""")
# The dependencies are part of the pass: bit 10 keeps both kinds apart.
s = once(s, "    const uint64_t clave =\n        XXH3_64bits_withSeed(formatos, sizeof(uint32_t) * 5, modo_carga);",
         "    if (!ru_sync::vertex) modo_carga |= 1u << 10;\n"
         "    const uint64_t clave =\n        XXH3_64bits_withSeed(formatos, sizeof(uint32_t) * 5, modo_carga);")
# Constants come through dynamic UBOs. 64-bit addresses are only the old path.
s = once(s, """        {propiedades.shaderInt64, "shaderInt64"},
        {propiedades.bufferDeviceAddress, "bufferDeviceAddress"},
""", """        {propiedades.independentBlend, "independentBlend"},
""")
s = once(s, "    direccion_bufer_ = reinterpret_cast<FnDireccionBufer>(\n", """    const bool old_vulkan = REXCVAR_GET(ru_vulkan11);
    ru_compat::spirv13 = propiedades.apiVersion < VK_MAKE_API_VERSION(0, 1, 2, 0) || old_vulkan;
    if (propiedades.shaderInt64 && propiedades.bufferDeviceAddress && !old_vulkan)
      direccion_bufer_ = reinterpret_cast<FnDireccionBufer>(
""")
s = once(s, "    if (!direccion_bufer_ || !CrearSubida() ||", """    {
      const VkFormat blocks[] = {VK_FORMAT_BC1_RGBA_UNORM_BLOCK, VK_FORMAT_BC2_UNORM_BLOCK,
                                 VK_FORMAT_BC3_UNORM_BLOCK, VK_FORMAT_BC4_UNORM_BLOCK, VK_FORMAT_BC5_UNORM_BLOCK};
      const auto usable = [&](VkFormat format) {
        constexpr VkFormatFeatureFlags need = VK_FORMAT_FEATURE_SAMPLED_IMAGE_BIT |
            VK_FORMAT_FEATURE_SAMPLED_IMAGE_FILTER_LINEAR_BIT | VK_FORMAT_FEATURE_TRANSFER_DST_BIT;
        VkFormatProperties fp{};
        dispositivo_->vulkan_instance()->functions().vkGetPhysicalDeviceFormatProperties(
            dispositivo_->physical_device(), format, &fp);
        return (fp.optimalTilingFeatures & need) == need;
      };
      std::string cpu;
      for (uint32_t i = 0; i < 5; ++i) {
        bc_cpu_[i] = REXCVAR_GET(ru_bc_cpu) || !usable(blocks[i]);
        if (bc_cpu_[i]) cpu += " BC" + std::to_string(i + 1);
      }
      bc1_16_ = bc_cpu_[0] && usable(VK_FORMAT_A1R5G5B5_UNORM_PACK16);
      fprintf(stderr, "RU compat: 64-bit addresses %s, SPIR-V %s, unpacked on CPU:%s\\n",
              direccion_bufer_ ? "yes" : "no", ru_compat::spirv13 ? "1.3" : "1.5",
              cpu.empty() ? " none" : cpu.c_str());
    }
    if (!CrearSubida() ||""")
s = once(s, "                 VK_BUFFER_USAGE_SHADER_DEVICE_ADDRESS_BIT | VK_BUFFER_USAGE_UNIFORM_BUFFER_BIT;\n",
         """                 VK_BUFFER_USAGE_UNIFORM_BUFFER_BIT;
    if (direccion_bufer_) info.usage |= VK_BUFFER_USAGE_SHADER_DEVICE_ADDRESS_BIT;
""")
s = once(s, "    reserva.pNext = &banderas;\n", "    reserva.pNext = direccion_bufer_ ? &banderas : nullptr;\n")
s = once(s, "    VkBufferDeviceAddressInfo direccion{};\n", """    if (!direccion_bufer_) {
      subida_direccion_ = 0;
      return true;
    }
    VkBufferDeviceAddressInfo direccion{};
""")
# Without addresses only the UBO path exists.
s = once(s, "usar_ubo_ = REXCVAR_GET(nfsmw_nativo_constantes_ubo);",
         "usar_ubo_ = REXCVAR_GET(nfsmw_nativo_constantes_ubo) || !direccion_bufer_;")
s = once(s, "alternar_ubo_s_ = REXCVAR_GET(nfsmw_nativo_constantes_ubo_alternar_s);",
         "alternar_ubo_s_ = direccion_bufer_ ? REXCVAR_GET(nfsmw_nativo_constantes_ubo_alternar_s) : 0;")
# The hash thread copies guest blocks straight into the upload buffer.
s = once(s, "const bool pedido = REXCVAR_GET(nfsmw_nativo_texturas_huella_hilo);",
         "const bool pedido = REXCVAR_GET(nfsmw_nativo_texturas_huella_hilo) &&\n"
         "                        std::none_of(bc_cpu_.begin(), bc_cpu_.end(), [](bool cpu) { return cpu; });")
count = s.count("dfn_.vkCreateShaderModule(device_, &info, nullptr, ")
assert count == 6, count
s = s.replace("dfn_.vkCreateShaderModule(device_, &info, nullptr, ", "ru_compat::createModule(dfn_, device_, info, ")
marker = "    // size_2d: 13 + 13 bits"
s = once(s, """      Avisar(400 + formato, "formato de textura todavia no soportado: se usa una vacia");
      return;
    }
""", """      Avisar(400 + formato, "formato de textura todavia no soportado: se usa una vacia");
      return;
    }
    // tf stays in the guest format for untiling, mip addresses and byte order.
    const uint32_t bc = ru_compat::blockIndex(tf.formato);
    const bool bc_cpu = bc && bc_cpu_[bc - 1];
    const VkFormat formato_host = !bc_cpu ? tf.formato : bc == 4 ? VK_FORMAT_R8_UNORM
        : bc == 5 ? VK_FORMAT_R8G8_UNORM : bc == 1 && bc1_16_ ? VK_FORMAT_A1R5G5B5_UNORM_PACK16
        : VK_FORMAT_R8G8B8A8_UNORM;
""")
s = once(s, "CrearTexturaEnHilo(textura, tf.formato, ancho_host", "CrearTexturaEnHilo(textura, formato_host, ancho_host")
s = once(s, "CrearTextura(textura.imagen, tf.formato, ancho_host", "CrearTextura(textura.imagen, formato_host, ancho_host")
s = once(s, "RanuraVista(textura.imagen.imagen, tf.formato, swizzle", "RanuraVista(textura.imagen.imagen, formato_host, swizzle")
s = once(s, "    textura.huella = huella;\n    textura.datos.swap(datos);\n", """    if (bc_cpu) {
      if (!nfsmw::bc::Convertir(nfsmw::bc::Formato(bc), datos, textura.imagen.ancho, textura.imagen.alto, capas,
                                textura.niveles, temporal_bc_, textura.desplazamiento_nivel)) {
        Avisar(399, "textura comprimida invalida: se usa una vacia");
        ranura = 0;
        return;
      }
      datos.swap(temporal_bc_);
      if (bc == 1 && bc1_16_) {
        ru_compat::packA1R5G5B5(datos);
        for (uint32_t n = 0; n < textura.niveles; ++n) textura.desplazamiento_nivel[n] /= 2;
      }
    }
    textura.huella = huella;
    textura.datos.swap(datos);
""")
s = once(s, "  FnDireccionBufer direccion_bufer_ = nullptr;\n", """  FnDireccionBufer direccion_bufer_ = nullptr;
  std::array<bool, 5> bc_cpu_{};
  bool bc1_16_ = false;
  std::vector<uint8_t> temporal_bc_;
""")
s = once(s, "REXCVAR_DEFINE_BOOL(nfsmw_nativo_constantes_ubo, true,", """REXCVAR_DEFINE_BOOL(ru_bc_cpu, false, "GPU", "Unpack BC1-5 on the CPU even if the GPU reads them");
REXCVAR_DEFINE_BOOL(ru_vulkan11, false, "GPU", "Behave as on a Vulkan 1.1 driver without 64-bit addresses");
REXCVAR_DEFINE_BOOL(nfsmw_nativo_constantes_ubo, true,""")
s = once(s, '#include "nfsmw_nativo_shaders.h"\n', '#include "ru_compat.h"\n#include "nfsmw_nativo_shaders.h"\n')
s = once(s, "  bool CrearDescriptores() {\n", """  bool CrearDescriptores() {
    ru_clear::clearNow = [this](const ru_clear::Owed& o) { return ClearOwed(o); };
""")
save(name, s)

name = "nfsmw_nativo_sistema.cpp"
s = (
    (nx / name)
    .read_text()
    .replace(
        "rex::filesystem::GetExecutableFolder()", "std::filesystem::current_path()"
    )
)
# The SDK asks for vertex shader stores, geometry shaders and wireframe only to
# emulate the Xenos GPU. This renderer does not use them and Mali lacks them.
marker = "provider_ = rex::ui::vulkan::VulkanProvider::Create(true, true);"
assert s.count(marker) == 1
s = s.replace(marker, marker + "\n      if (!provider_) provider_ = rex::ui::vulkan::VulkanProvider::Create(false, true);")
marker = "const std::filesystem::path carpeta_nro = std::filesystem::current_path();"
assert s.count(marker) == 1
s = s.replace(marker, 'const std::filesystem::path carpeta_nro = getenv("RU_DATA");')
for marker, label in [
    ("if (r == kRegCpRbWptr) {", "WPTR"),
    ("case xenos::PM4_INDIRECT_BUFFER_PFD: {", "IB"),
    ("case xenos::PM4_DRAW_INDX_2: {", "DRAW"),
    ("case xenos::PM4_XE_SWAP: {", "SWAP"),
    ("case xenos::PM4_WAIT_REG_MEM: {", "WAIT"),
]:
    assert s.count(marker) == 1
    s = s.replace(
        marker,
        marker
        + """
        static std::atomic_uint events{0};
        unsigned n = ++events;
        if (!(n & (n-1))) fprintf(stderr, "RU PM4 %s %%u\\n", n);
"""
        % label,
    )
# D3D holds each finished frame until the next 60 Hz tick, and the ring thread
# sleeps meanwhile. NX removes that, but only knew the callback of the English
# executable, so the Russian one kept waiting. Frames that made it in time
# still wait for the tick: that is what limits the game to 60 FPS.
marker = "    constexpr uint32_t kCallbackSwap = 0x828848A8u;"
assert s.count(marker) == 1
s = s.replace(marker, """#ifdef PS_US
    constexpr uint32_t kCallbackSwap = 0x828848A8u;
#else
    constexpr uint32_t kCallbackSwap = 0x82884B88u;
#endif""")
marker = "    if (intervalo == 0) {\n      return;\n    }\n"
assert s.count(marker) == 1
s = s.replace(marker, """    // Each frame moves the due time by one tick, so early frames cannot add up
    // to more than 60 FPS. The margin keeps a steady 60 on the ticks.
    static Reloj::time_point due{};
    constexpr std::chrono::microseconds kTick(16667), kMargin(800);
    const auto now = Reloj::now();
    const bool late = now >= due + kMargin;
    due = std::min<Reloj::time_point>(std::max(now, due) + kTick, now + kTick * 3 / 2);
""" + marker + """    static std::atomic_uint seen{0};
    if (!seen++) fprintf(stderr, "RU swap interval %u, free %d\\n", intervalo, ru_sync::free_swap);
    if (!ru_sync::free_swap || !late) return;
""")
s = include_sync(s)
s += """
// Called by the game's D3D wait, see tools/ru_waits.py.
extern "C" unsigned ru_ring_seen() { return nfsmw::nativo::ProgresoAnillo(); }
extern "C" void ru_ring_wait(unsigned seen) {
  if (ru_sync::ring_sleep.load(std::memory_order_relaxed))
    nfsmw::nativo::EsperarProgresoAnillo(seen, std::chrono::microseconds(500));
}
"""
save(name, s)

# These four TU2 entry points have matching function boundaries at +0x2e0.
# The English executable is the one NX was written for.
name = "nfsps_mw_hooks.cpp"
source = (nx / name).read_text()
(out / "us").mkdir(exist_ok=True)
save("us/" + name, '#include "nfspsru_pch.h"\n' + source)
for address in (0x82879A18, 0x82879E00, 0x82878F40, 0x82879438):
    assert f"sub_{address:X}" in source
    source = source.replace(f"sub_{address:X}", f"sub_{address+0x2e0:X}")
save(name, '#include "nfspsru_pch.h"\n' + source)

# Before each XAudio frame wait for the game's mixer: a frame asked for too early
# is submitted as silence, 8 % of a race on Bluetooth. Both entry points are at +0x2e0.
name = "nfsps_audio_server.cpp"
source = (nx.parent / name).read_text()
marker = "REX_PLATFORM_SWITCH != 0 ? 30 : 0"
assert source.count(marker) == 1
source = '#include "nfspsru_pch.h"\n' + source.replace(marker, "30")
save("us/" + name, source)
for address in (0x82801418, 0x82AA57B0):
    assert f"sub_{address:X}" in source
    source = source.replace(f"sub_{address:X}", f"sub_{address+0x2e0:X}")
save(name, source)

# SDL does not own the SurfaceView. Use Android's current buffer dimensions.
surface = Path("build/mw-android/nativo/sdk/src/ui/surface_android.cpp")
source = surface.read_text()
if "ANativeWindow_getWidth(window_)" not in source:
    marker = "  int width = 0;"
    assert source.count(marker) == 1
    surface.write_text(
        source.replace(
            marker,
            """  if (!sdl_window_ && window_) {
    int w = ANativeWindow_getWidth(window_);
    int h = ANativeWindow_getHeight(window_);
    width_out = w > 0 ? w : 0;
    height_out = h > 0 ? h : 0;
    return w > 0 && h > 0;
  }
"""
            + marker,
        )
    )

# RU decoder calls both of these helpers directly (header and edge padding).
name = "nfsps_vp6_native.cpp"
source = (nx.parent / name).read_text()
decoder = "8285D410"
for folder in ("us/", ""):
    if not folder:
        for old, new in (
            ("8285D410", "8285D6F0"),
            ("8285EC30", "8285EF10"),
            ("8285E838", "8285EB18"),
        ):
            assert "sub_" + old in source
            source = source.replace("sub_" + old, "sub_" + new)
        decoder = "8285D6F0"
    save(
        folder + name,
        '#include "nfspsru_pch.h"\n'
        + source
        + f"""
REX_EXTERN(sub_{decoder}) {{
  if (!nfsps_vp6::Decode(ctx,base)) __imp__sub_{decoder}(ctx,base);
}}
""",
    )

# The upload buffer runs before the draw buffer. Protect the previous
# frame's readers and resolved reflection faces, then publish all uploads
# to this frame's texture fetches. Command-buffer order alone is insufficient.
name = "nfsmw_nativo_destinos.cpp"
s = (nx / name).read_text()
for marker, before in [
    ("grabando_subida_ = true;", """
      VkMemoryBarrier prior{VK_STRUCTURE_TYPE_MEMORY_BARRIER};
      prior.srcAccessMask = VK_ACCESS_MEMORY_WRITE_BIT;
      prior.dstAccessMask = VK_ACCESS_TRANSFER_READ_BIT | VK_ACCESS_TRANSFER_WRITE_BIT;
      dfn_.vkCmdPipelineBarrier(comandos_subida_, VK_PIPELINE_STAGE_ALL_COMMANDS_BIT,
                               VK_PIPELINE_STAGE_TRANSFER_BIT, 0, 1, &prior, 0, nullptr, 0, nullptr);
      """),
    ("if (dfn_.vkEndCommandBuffer(comandos_subida_)", """
        VkMemoryBarrier uploaded{VK_STRUCTURE_TYPE_MEMORY_BARRIER};
        uploaded.srcAccessMask = VK_ACCESS_TRANSFER_WRITE_BIT;
        uploaded.dstAccessMask = VK_ACCESS_SHADER_READ_BIT | VK_ACCESS_TRANSFER_READ_BIT |
                                 VK_ACCESS_TRANSFER_WRITE_BIT | VK_ACCESS_COLOR_ATTACHMENT_WRITE_BIT;
        dfn_.vkCmdPipelineBarrier(comandos_subida_, VK_PIPELINE_STAGE_TRANSFER_BIT,
                                 ru_sync::vertex ? VkPipelineStageFlags(VK_PIPELINE_STAGE_ALL_COMMANDS_BIT)
                                                 : ru_sync::only(ru_sync::kStages), 0, 1, &uploaded, 0, nullptr, 0, nullptr);
        """),
]:
    assert s.count(marker) == 1
    s = s.replace(marker, before + marker)
for fence, stage in [("ranuras_[ranura_].fence", "scene"), ("fences_salida_[s]", "output")]:
    submit = f"dfn_.vkQueueSubmit(cola.queue(), 1, &envio, {fence})"
    marker = f"if ({submit} != VK_SUCCESS) {{"
    assert s.count(marker) == 1
    s = s.replace(marker, f"""if (auto result = {submit}; result != VK_SUCCESS) {{
          static std::atomic_flag reported = ATOMIC_FLAG_INIT;
          if (!reported.test_and_set())
            fprintf(stderr, "RU Vulkan {stage} submit result=%d batch=%llu\\n",
                    int(result), (unsigned long long)envios_);""")
# The six adjacent RGBA8 faces reuse one render target. Order each face's
# draw -> copy -> clear -> next draw, without stalling the CPU on every job.
marker = "bool sincronizar_humo = false;"
assert s.count(marker) == 1
s = s.replace(marker, marker + "\n    bool sync_cube = false;")
marker = "if (destino_humo && avisos_copias_humo_ < 5)"
assert s.count(marker) == 1
s = s.replace(marker, """sync_cube = !encoger && ancho == 256 && alto == 256 &&
          x0 == 0 && y0 == 0 && dx == 0 && dy == 0 &&
          destino_render->formato == kFormatoColor && resuelta->imagen.formato == kFormatoColor;
      """ + marker)
for old, new in [
    ("if (!sincronizar_humo && entero_color", "if (!sincronizar_humo && !sync_cube && entero_color"),
    ("if (sincronizar_humo ||", "if (sincronizar_humo || sync_cube ||"),
    ("if (sincronizar_humo) {", "if (sincronizar_humo || sync_cube) {"),
    ("++copias_humo_sincronizadas_;", "if (sincronizar_humo) ++copias_humo_sincronizadas_;"),
    ("if (humo_captura_ && humo_etapa_", "if (sincronizar_humo && humo_captura_ && humo_etapa_"),
]:
    assert old in s
    s = s.replace(old, new)
# Keep at most one submitted scene, but let the CPU record into the other
# slot. EmpezarGrabacion already completes that slot before resetting pools.
def patch_once(marker, replacement):
    global s
    assert s.count(marker) == 1, marker
    s = s.replace(marker, replacement)


marker = "REXCVAR_DEFINE_INT32(nfsmw_nativo_ranuras_trabajo,"
patch_once(marker, """REXCVAR_DEFINE_BOOL(ru_wait_scene, false, "GPU", "Wait immediately after each RP5 scene");
""" + marker)
marker = "uint64_t envios_ = 0;"
patch_once(marker, marker + """
  unsigned ru_faces_copied_ = 0;
  unsigned ru_scene_run_ = 0;
  bool ru_new_target_ = false;
  bool ru_pin_wanted_ = false;
  uint64_t ru_deferred_ = 0;""")
marker = "bool EmpezarGrabacion() {"
patch_once(marker, marker + """
    ru_faces_copied_ = 0;
    ru_new_target_ = false;""")
marker = "if (destino_humo && avisos_copias_humo_ < 5)"
patch_once(marker, "if (sync_cube) ++ru_faces_copied_;\n      " + marker)
marker = "const VkCommandBuffer comandos = ComandosSubida();"
patch_once(marker, marker + """
    ru_new_target_ = true;
    for (auto& previous : ranuras_)
      if (previous.pendiente) Completar(previous);""")
marker = "envio.pCommandBuffers = bufers.data();"
patch_once(marker, marker + """
      // Wait outside AcquireQueue. Do not accumulate submissions.
      for (auto& previous : ranuras_)
        if (previous.pendiente && (!ru_sync::overlap || previous.orden < envios_)) Completar(previous);""")
marker = "lecturas_pendientes_.clear();\n    }\n    if (esperar) {"
patch_once(marker, """lecturas_pendientes_.clear();
      // Keep transitions, explicit waits and CPU readbacks synchronous.
      if (ru_new_target_ ||
          ru_faces_copied_ < (ru_weak::chosen() & ru_weak::kFaces ? ru_weak::kFacesPerFrame : 6u) || !ranura.lecturas.empty() || esperar)
        ru_scene_run_ = 0;
      else if (ru_scene_run_ < 60)
        ++ru_scene_run_;
      if (ru_scene_run_ < 60 || REXCVAR_GET(ru_wait_scene))
        esperar = true;
      else if (++ru_deferred_ == 1 || ru_deferred_ % 600 == 0)
        fprintf(stderr, "RU deferred fences %llu at submit %llu\\n",
                (unsigned long long)ru_deferred_, (unsigned long long)envios_);
    }
    if (esperar) {""")
patch_once("REXCVAR_DEFINE_BOOL(ru_wait_scene,", """REXCVAR_DEFINE_BOOL(ru_sync_passes, true, "GPU", "Memory dependencies around native render passes");
REXCVAR_DEFINE_BOOL(ru_sync_transfers, true, "GPU", "Memory barriers between consecutive transfers");
REXCVAR_DEFINE_BOOL(ru_defer_clears, true, "GPU", "Clear render targets inside the pass that uses them");
REXCVAR_DEFINE_BOOL(ru_wait_scene,""")
# Mali: see ru_sync.h. ru_ab alternates a choice every few seconds and reports both.
assert s.count("VK_PIPELINE_STAGE_VERTEX_SHADER_BIT") == 5
s = s.replace("VK_PIPELINE_STAGE_VERTEX_SHADER_BIT", "ru_sync::vertexStage()")
patch_once("    ranuras_usadas_ = uint32_t(", """    {
      const bool arm = dispositivo_->properties().vendorID == 0x13B5;
      const int32_t choice = REXCVAR_GET(ru_mali) < 0 ? (arm ? 1 : 0) : REXCVAR_GET(ru_mali);
      ru_sync::vertex = !(choice & 1);
      ru_sync::overlap = choice & 2;
      ru_sync::marks = !(choice & 4);
      // Adreno 650 hung only with this on (3 of 3 in one race, 6 in another), for 5 % more FPS.
      ru_sync::free_swap = REXCVAR_GET(ru_free_swap) < 0 ? arm : REXCVAR_GET(ru_free_swap) != 0;
      // Small gains on Mali-G57 with two fast cores, not measured elsewhere.
      const int32_t threads = REXCVAR_GET(ru_ring) < 0 ? (arm ? 3 : 0) : REXCVAR_GET(ru_ring);
      ru_sync::ring_sleep = threads & 1;
      ru_pin_wanted_ = threads & 2;
      fprintf(stderr, "RU mali choices %d, free swap %d\\n", choice, ru_sync::free_swap);
    }
    ranuras_usadas_ = uint32_t(""")
patch_once("        (!ranura.categorias.empty() && ranura.categorias.back() == categoria)) {",
           "        (!ranura.categorias.empty() && (!ru_sync::marks || ranura.categorias.back() == categoria))) {")
patch_once("    nfsmw::reflejo_demanda::AnotarSwap();", """    if (ru_pin_wanted_) {  // this is the ring thread
      ru_pin_wanted_ = false;
      ru_sync::pinRing(true);
    }
    if (const int32_t ab = REXCVAR_GET(ru_ab)) {
      static auto start = std::chrono::steady_clock::now();
      static int frames = -4;
      static uint64_t gpu = 0;
      const auto now = std::chrono::steady_clock::now();
      if (++frames <= 0) {
        start = now;
        gpu = gpu_ns_;
      } else if (const double ms = std::chrono::duration<double, std::milli>(now - start).count(); ms >= 5000) {
        fprintf(stderr, "RU ab %d%d%d%d%d%d%d%d frame=%.2f ms gpu=%.2f ms n=%d\\n", !ru_sync::vertex, ru_sync::overlap,
                !ru_sync::marks, ru_sync::free_swap,
                ru_sync::ring_sleep.load(), ru_sync::ring_pin, ru_weak::has(ru_weak::kFaces),
                ru_weak::has(ru_weak::kDetail), ms / frames, double(gpu_ns_ - gpu) / 1e6 / frames, frames);
        // Gray code: one choice changes at a time, every combination comes round.
        static uint32_t phase = 0;
        uint32_t bits[8], n = 0;
        for (uint32_t bit = 1; bit < 256; bit <<= 1)
          if (ab & bit) bits[n++] = bit;
        const uint32_t step = std::min(uint32_t(std::countr_zero(++phase)), n ? n - 1 : 0u);
        const uint32_t flip = n ? bits[step] : 0;
        if (flip & 1) ru_sync::vertex = !ru_sync::vertex;
        if (flip & 2) ru_sync::overlap = !ru_sync::overlap;
        if (flip & 4) ru_sync::marks = !ru_sync::marks;
        if (flip & 8) ru_sync::free_swap = !ru_sync::free_swap;
        if (flip & 16) ru_sync::ring_sleep = !ru_sync::ring_sleep;
        if (flip & 32) ru_sync::pinRing(!ru_sync::ring_pin);
        if (flip & 64) ru_weak::off ^= ru_weak::kFaces;
        if (flip & 128) ru_weak::off ^= ru_weak::kDetail;
        frames = -4;
      }
    }
    nfsmw::reflejo_demanda::AnotarSwap();""")
patch_once("REXCVAR_DEFINE_BOOL(ru_wait_scene,", """REXCVAR_DEFINE_INT32(ru_mali, -1, "GPU", "1 no vertex waits, 2 overlapped scenes, 4 no timestamps; -1 by GPU");
REXCVAR_DEFINE_INT32(ru_free_swap, -1, "GPU", "1 does not round late frames up to the next 60 Hz tick; -1 only on Mali");
REXCVAR_DEFINE_INT32(ru_ring, -1, "CPU", "1 sleep in the wait for the GPU, 2 ring thread on the fastest cores; -1 by GPU");
REXCVAR_DEFINE_INT32(ru_weak, 0, "GPU", "Slow device: 1 half-size glow, 2 three reflection faces a frame, 4 fewer distant objects");
REXCVAR_DEFINE_INT32(ru_ab, 0, "GPU", "Alternate the ru_mali bits (8 ru_free_swap, 16 and 32 ru_ring, 64 and 128 ru_weak) every 5 seconds and report");
REXCVAR_DEFINE_BOOL(ru_wait_scene,""")
# Occlusion queries crash Mali drivers (nfsmw_gpu_compatibilidad.h).
patch_once("      if (!leer_consultas_ ||\n          dfn_.vkCreateQueryPool(device_, &info_oclusiones,", """      const bool queries = nfsmw::compatibilidad::OclusionGpu(REXCVAR_GET(ru_occlusion), true,
                                                                dispositivo_->properties().vendorID);
      fprintf(stderr, "RU occlusion queries %s\\n", queries ? "on" : "off");
      if (!queries || !leer_consultas_ ||
          dfn_.vkCreateQueryPool(device_, &info_oclusiones,""")
patch_once("if (nfsmw::reflejo_demanda::MedirVisibilidad() && leer_consultas_) {",
           "if (queries && nfsmw::reflejo_demanda::MedirVisibilidad() && leer_consultas_) {")
patch_once("REXCVAR_DEFINE_BOOL(ru_wait_scene,", """REXCVAR_DEFINE_STRING(ru_occlusion, "auto", "GPU", "Occlusion queries: auto, on, off");
REXCVAR_DEFINE_BOOL(ru_wait_scene,""")
s = '#include <bit>\n#include "nfsmw_gpu_compatibilidad.h"\n' + s
s = include_sync(sync_transfers(s, "comandos_trabajo_", 15))
s = sync_transfers(s, "comandos", 2)
# The output pass can also sample an image whose last write was a copy.
end = s.index("dfn_.vkCmdPipelineBarrier(comandos_salida_[s],")
start = s.rindex("if (desde_destino) {", 0, end)
assert end - start < 600
s = s[:start] + s[start:].replace("if (desde_destino) {", "if (desde_destino || REXCVAR_GET(ru_sync_transfers)) {", 1)

# Owed clears. Every other access to an image must settle its clear first.
order = r"( *)(ru_sync::beforeTransfer\(dfn_, (?:comandos_trabajo_|comandos)\);\n *"
s, count = re.subn(order + r"copiar_imagen_\(comandos_trabajo_, ([\w.>-]+), VK_IMAGE_LAYOUT_GENERAL,"
                   r"\s*([\w.>-]+),\s*VK_IMAGE_LAYOUT_GENERAL,\s*1,\s*&([\w.]+)\);)",
                   r"\1ru_clear::beforeCopy(\3, \4, \5);\n\1\2", s)
assert count == 7, count
s, count = re.subn(order + r"blit_\(comandos_trabajo_, ([\w.>-]+), VK_IMAGE_LAYOUT_GENERAL,\s*([\w.>-]+),)",
                   r"\1ru_clear::need(\3);\n\1ru_clear::need(\4);\n\1\2", s)
assert count == 2, count
s, count = re.subn(order + r"dfn_\.vkCmdCopyImageToBuffer\(comandos_trabajo_, ([\w.>-]+),)",
                   r"\1ru_clear::need(\3);\n\1\2", s)
assert count == 2, count
s, count = re.subn(order + r"(?:borrar_profundidad_|dfn_\.vkCmdClearColorImage)\(comandos(?:_trabajo_)?,"
                   r"\s*([\w.>-]+),)", r"\1ru_clear::drop(\3);\n\1\2", s)
assert count == 6, count
s, count = re.subn(r"( *)std::swap\(destino\.imagen, ([\w.>-]+)\);",
                   r"\1ru_clear::need(destino.imagen);\n\1ru_clear::need(\2);\n\g<0>", s)
assert count == 3, count
patch_once("    if (imagen.imagen != VK_NULL_HANDLE) dfn_.vkDestroyImage(",
           "    ru_clear::drop(imagen.imagen);\n    if (imagen.imagen != VK_NULL_HANDLE) dfn_.vkDestroyImage(")
marker = "Imagen* const origen_frontal = FrontalAlPresentar(base, ancho, alto);"
patch_once(marker, marker + "\n    if (origen_frontal) ru_clear::need(origen_frontal->imagen, alto ? alto : UINT32_MAX);")
patch_once("        if (!BorrarColorAreaUtil(*destino_render, color)) {", """        if (ru_clear::defer(*destino_render, VkClearValue{.color = color})) {
          QuitarBanda(*destino_render);
        } else if (!BorrarColorAreaUtil(*destino_render, color)) {""")
marker = "    if (!profundidad->admite_destino_de_copia && dibujos_) {"
patch_once(marker, "    if (ru_clear::defer(*profundidad, VkClearValue{.depthStencil = valor})) return;\n" + marker)

# Internal resolution (ru_scale.h).
patch_once("""no se pudo preparar la presentacion de destinos");
""", """no se pudo preparar la presentacion de destinos");
    ru_refuse("render targets");
""")
patch_once("REXCVAR_DEFINE_BOOL(ru_wait_scene,", """REXCVAR_DEFINE_INT32(ru_resolution, 100, "GPU", "Internal resolution, percent of 1280x720 (50-150)");
REXCVAR_DEFINE_BOOL(ru_wait_scene,""")
patch_once("    if (!Crear(imagen, pitch, alto,\n",
           "    if (!Crear(imagen, ru_scale::at(pitch, pitch), ru_scale::at(pitch, alto),\n")
marker = "    uint32_t ancho_guest = 0, alto_guest = 0;\n"
patch_once(marker, marker + """    if (ru_scale::active(pitch)) {
      ancho_imagen = ru_scale::at(pitch, pitch);
      alto_imagen = ru_scale::at(pitch, alto);
    }
""")
scaled = """
    const int32_t guest_x0 = x0, guest_y0 = y0;
    x0 = ru_scale::at(pitch, x0);
    y0 = ru_scale::at(pitch, y0);
    x1 = ru_scale::at(pitch, x1);
    y1 = ru_scale::at(pitch, y1);
"""
patch_once("""    int32_t x0, y0, x1, y1;
    if (!Rectangulo(reg, pitch, x0, y0, x1, y1)) {
      return false;
    }
""", """    int32_t x0, y0, x1, y1;
    if (!Rectangulo(reg, pitch, x0, y0, x1, y1)) {
      return false;
    }
""" + scaled)
patch_once("""    if (!copiar_imagen_ || !Rectangulo(reg, pitch, x0, y0, x1, y1)) {
      return;
    }
""", """    if (!copiar_imagen_ || !Rectangulo(reg, pitch, x0, y0, x1, y1)) {
      return;
    }
""" + scaled)
for axis in "xy":
    old = f"const uint32_t base_{axis} = uint32_t({axis}0) & ~uint32_t(31);"
    assert s.count(old) == 2
    s = s.replace(old, f"const uint32_t base_{axis} = uint32_t(guest_{axis}0) & ~uint32_t(31);")
    s, count = re.subn(rf"d{axis} = uint32_t\({axis}0\) - base_{axis};",
                       f"d{axis} = ru_scale::at(pitch, uint32_t(guest_{axis}0) - base_{axis});", s)
    assert count == 2, count
marker = "resuelta = ObtenerResuelta(base & 0x1FFFFFFF, pitch_destino, alto_destino, formato_destino,"
patch_once(marker, "resuelta = ObtenerResuelta(base & 0x1FFFFFFF, ru_scale::at(pitch, pitch_destino),\n"
           "                                   ru_scale::at(pitch, alto_destino), formato_destino,")
guest = """{
          resuelta->imagen.ancho_guest = ru_scale::active(pitch) ? pitch_destino : 0;
          resuelta->imagen.alto_guest = ru_scale::active(pitch) ? alto_destino : 0;
"""
marker = "          AnotarCopia(base & 0x1FFFFFFF, pitch_destino, alto_destino, dibujos_antes);\n"
patch_once("{\n" + marker, guest + marker)
patch_once("uint32_t ancho_resuelta = pitch_destino, alto_resuelta = alto_destino;",
           "uint32_t ancho_resuelta = ru_scale::at(pitch, pitch_destino),\n"
           "             alto_resuelta = ru_scale::at(pitch, alto_destino);")
marker = "    AnotarCopia(base & 0x1FFFFFFF, ancho_resuelta, alto_resuelta, 0);\n"
patch_once(marker, """    resuelta->imagen.ancho_guest = ru_scale::active(pitch) ? pitch_destino : 0;
    resuelta->imagen.alto_guest = ru_scale::active(pitch) ? alto_destino : 0;
""" + marker)
patch_once("copia.extent.width == 1280 && copia.extent.height == 720 &&",
           "copia.extent.width == ru_scale::at(1280, 1280u) &&\n"
           "                      copia.extent.height == ru_scale::at(1280, 720u) &&")
marker = "    nfsmw::reflejo_demanda::AnotarSwap();"
patch_once(marker, "    alto = ru_scale::at(ancho, alto);\n    ancho = ru_scale::at(ancho, ancho);\n" + marker)
save(name, s)
