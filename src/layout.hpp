#pragma once
inline void createLayout(VkDevice d, VkDescriptorSetLayout (&sets)[4],
                         VkPipelineLayout &layout) {
  VkShaderStageFlags both =
      VK_SHADER_STAGE_VERTEX_BIT | VK_SHADER_STAGE_FRAGMENT_BIT;
  const uint32_t counts[][3] = {{4096}, {16, 64}, {512}, {1, 1, 1}};
  for (unsigned i = 0; i < 4; i++) {
    VkDescriptorSetLayoutBinding bindings[3]{};
    VkDescriptorBindingFlags flags[3]{};
    uint32_t n = 0;
    while (n < 3 && counts[i][n]) {
      auto type = i < 2    ? VK_DESCRIPTOR_TYPE_SAMPLED_IMAGE
                  : i == 2 ? VK_DESCRIPTOR_TYPE_SAMPLER
                           : VK_DESCRIPTOR_TYPE_UNIFORM_BUFFER_DYNAMIC;
      bindings[n] = {n, type, counts[i][n], both, nullptr};
      if (i != 3)
        flags[n] = VK_DESCRIPTOR_BINDING_PARTIALLY_BOUND_BIT |
                   VK_DESCRIPTOR_BINDING_UPDATE_AFTER_BIND_BIT |
                   VK_DESCRIPTOR_BINDING_UPDATE_UNUSED_WHILE_PENDING_BIT;
      n++;
    }
    VkDescriptorSetLayoutBindingFlagsCreateInfo bf{};
    bf.sType =
        VK_STRUCTURE_TYPE_DESCRIPTOR_SET_LAYOUT_BINDING_FLAGS_CREATE_INFO;
    bf.bindingCount = n;
    bf.pBindingFlags = flags;
    VkDescriptorSetLayoutCreateInfo info{};
    info.sType = VK_STRUCTURE_TYPE_DESCRIPTOR_SET_LAYOUT_CREATE_INFO;
    info.pNext = &bf;
    info.bindingCount = n;
    info.pBindings = bindings;
    if (i != 3)
      info.flags = VK_DESCRIPTOR_SET_LAYOUT_CREATE_UPDATE_AFTER_BIND_POOL_BIT;
    VK(vkCreateDescriptorSetLayout(d, &info, nullptr, &sets[i]));
  }
  VkPushConstantRange range{both, 0, 24};
  VkPipelineLayoutCreateInfo li{};
  li.sType = VK_STRUCTURE_TYPE_PIPELINE_LAYOUT_CREATE_INFO;
  li.setLayoutCount = 4;
  li.pSetLayouts = sets;
  li.pushConstantRangeCount = 1;
  li.pPushConstantRanges = &range;
  VK(vkCreatePipelineLayout(d, &li, nullptr, &layout));
}
