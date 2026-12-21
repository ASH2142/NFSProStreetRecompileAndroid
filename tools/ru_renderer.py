"""Generate Android variants of the NX translation units in build/."""

from pathlib import Path

nx = Path("build/prostreet-nx/sc/src/mwport")
out = Path("build/boot")
out.mkdir(exist_ok=True, parents=True)


def save(name, text):
    path = out / name
    if not path.exists() or path.read_text() != text:
        path.write_text(text)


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
save(name, s)

name = "nfsmw_nativo_sistema.cpp"
s = (
    (nx / name)
    .read_text()
    .replace(
        "rex::filesystem::GetExecutableFolder()", "std::filesystem::current_path()"
    )
)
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
save(name, s)

# These four TU2 entry points have matching function boundaries at +0x2e0.
name = "nfsps_mw_hooks.cpp"
s = (nx / name).read_text()
for address in (0x82879A18, 0x82879E00, 0x82878F40, 0x82879438):
    s = s.replace(f"sub_{address:X}", f"sub_{address+0x2e0:X}")
save(name, '#include "nfspsru_pch.h"\n' + s)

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
s = (nx.parent / name).read_text()
for old, new in (
    ("8285D410", "8285D6F0"),
    ("8285EC30", "8285EF10"),
    ("8285E838", "8285EB18"),
):
    assert "sub_" + old in s
    s = s.replace("sub_" + old, "sub_" + new)
save(
    name,
    '#include "nfspsru_pch.h"\n'
    + s
    + """
REX_EXTERN(sub_8285D6F0) {
  if (!nfsps_vp6::Decode(ctx,base)) __imp__sub_8285D6F0(ctx,base);
}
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
                                 VK_PIPELINE_STAGE_ALL_COMMANDS_BIT, 0, 1, &uploaded, 0, nullptr, 0, nullptr);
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
        if (previous.pendiente) Completar(previous);""")
marker = "lecturas_pendientes_.clear();\n    }\n    if (esperar) {"
patch_once(marker, """lecturas_pendientes_.clear();
      // Keep transitions, explicit waits and CPU readbacks synchronous.
      if (ru_new_target_ || ru_faces_copied_ < 6 || !ranura.lecturas.empty() || esperar)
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
save(name, s)
