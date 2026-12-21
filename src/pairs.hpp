#pragma once
// Compile with both actual stages and the compact UBO specialization. No draw.
inline void checkCarPairs(std::ifstream &in, VkDevice device,
                          VkGraphicsPipelineCreateInfo pi) {
  VkPipelineShaderStageCreateInfo stages[] = {pi.pStages[0], pi.pStages[1]};
  pi.pStages = stages;
  for (unsigned pair = 0; pair < 6; pair++) {
    uint32_t h[6];
    if (!in.read((char *)h, sizeof h))
      throw std::runtime_error("short pair header");
    struct Modules {
      VkDevice d;
      VkShaderModule handles[2]{};
      ~Modules() {
        for (auto handle : handles)
          vkDestroyShaderModule(d, handle, nullptr);
      }
    } modules{device};
    uint32_t mode = 256;
    VkSpecializationMapEntry entry{0, 0, 4};
    VkSpecializationInfo spec{1, &entry, 4, &mode};
    for (unsigned k = 0; k < 2; k++) {
      uint32_t bytes = h[4 + k];
      if (bytes % 4 || bytes < 20 || bytes > 4194304)
        throw std::runtime_error("pair size");
      std::vector<uint32_t> code(bytes / 4);
      if (!in.read((char *)code.data(), bytes))
        throw std::runtime_error("short pair");
      VkShaderModuleCreateInfo sh{};
      sh.sType = VK_STRUCTURE_TYPE_SHADER_MODULE_CREATE_INFO;
      sh.pCode = code.data();
      sh.codeSize = bytes;
      VK(vkCreateShaderModule(device, &sh, nullptr, &modules.handles[k]));
      stages[k].module = modules.handles[k];
      stages[k].pSpecializationInfo = &spec;
    }
    VkVertexInputBindingDescription binding{0, 512,
                                            VK_VERTEX_INPUT_RATE_VERTEX};
    VkVertexInputAttributeDescription attrs[32]{};
    auto vi = *pi.pVertexInputState;
    vi.vertexBindingDescriptionCount = 1;
    vi.pVertexBindingDescriptions = &binding;
    vi.vertexAttributeDescriptionCount = 0;
    vi.pVertexAttributeDescriptions = attrs;
    for (unsigned k = 0; k < 32; k++)
      if (h[2] & (1u << k))
        attrs[vi.vertexAttributeDescriptionCount++] = {
            k, 0,
            h[3] & (1u << k) ? VK_FORMAT_R32G32B32A32_UINT
                             : VK_FORMAT_R32G32B32A32_SFLOAT,
            k * 16};
    auto pipelineInfo = pi;
    pipelineInfo.pVertexInputState = &vi;
    VkPipeline pipeline{};
    auto result = vkCreateGraphicsPipelines(device, VK_NULL_HANDLE, 1,
                                            &pipelineInfo, nullptr, &pipeline);
    REPORT("HighLOD VS=%u PS=%u pipeline=%d", h[0], h[1], result);
    vkDestroyPipeline(device, pipeline, nullptr);
  }
}
