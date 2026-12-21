#pragma once
#include "empty.inc"
#include <fstream>

// Compile-only probe. The game shaders never receive data or draw commands.
struct CompileTest {
  VkDevice d;
  VkRenderPass pass{};
  VkPipelineLayout layout{};
  VkDescriptorSetLayout sets[4]{};
  VkShaderModule blank{}, anchor{}, current{};
  ~CompileTest() {
    for (auto m : {blank, anchor, current})
      vkDestroyShaderModule(d, m, nullptr);
    vkDestroyPipelineLayout(d, layout, nullptr);
    for (auto s : sets)
      vkDestroyDescriptorSetLayout(d, s, nullptr);
    vkDestroyRenderPass(d, pass, nullptr);
  }
  void prepare(VkFormat format) {
    createLayout(d,sets,layout);
    VkAttachmentDescription colors[2]{};
    VkAttachmentReference refs[2]{};
    for (unsigned i = 0; i < 2; i++) {
      auto &a = colors[i];
      a.format = format;
      a.samples = VK_SAMPLE_COUNT_1_BIT;
      a.loadOp = a.stencilLoadOp = VK_ATTACHMENT_LOAD_OP_DONT_CARE;
      a.storeOp = a.stencilStoreOp = VK_ATTACHMENT_STORE_OP_DONT_CARE;
      a.finalLayout = VK_IMAGE_LAYOUT_COLOR_ATTACHMENT_OPTIMAL;
      refs[i] = {i, a.finalLayout};
    }
    VkSubpassDescription sub{};
    sub.colorAttachmentCount = 2;
    sub.pColorAttachments = refs;
    VkRenderPassCreateInfo rp{};
    rp.sType = VK_STRUCTURE_TYPE_RENDER_PASS_CREATE_INFO;
    rp.attachmentCount = 2;
    rp.pAttachments = colors;
    rp.subpassCount = 1;
    rp.pSubpasses = &sub;
    VK(vkCreateRenderPass(d, &rp, nullptr, &pass));
    VkShaderModuleCreateInfo sh{};
    sh.sType = VK_STRUCTURE_TYPE_SHADER_MODULE_CREATE_INFO;
    sh.pCode = reinterpret_cast<const uint32_t *>(empty_spv);
    sh.codeSize = empty_spv_len;
    VK(vkCreateShaderModule(d, &sh, nullptr, &blank));
  }
  void run(std::ifstream &input, VkGraphicsPipelineCreateInfo pi,
           VkFormat format) {
    prepare(format);
    pi.renderPass = pass;
    pi.layout = layout;
    VkPipelineShaderStageCreateInfo stages[] = {pi.pStages[0], pi.pStages[1]};
    pi.pStages = stages;
    auto blend = *pi.pColorBlendState;
    VkPipelineColorBlendAttachmentState colors[] = {blend.pAttachments[0],
                                                    blend.pAttachments[0]};
    blend.attachmentCount = 2;
    blend.pAttachments = colors;
    pi.pColorBlendState = &blend;
    uint32_t vs = 0, fs = 0, success = 0, anchorMask = 0, anchorUint = 0;
    for (unsigned i = 0; i < 505; i++) {
      uint32_t h[4];
      if (!input.read(reinterpret_cast<char *>(h), sizeof h) || h[3] % 4 ||
          h[3] < 20 || h[3] > 4194304 || (h[0] != 0 && h[0] != 4))
        throw std::runtime_error("invalid probe");
      std::vector<uint32_t> code(h[3] / 4);
      if (!input.read(reinterpret_cast<char *>(code.data()), h[3]))
        throw std::runtime_error("short probe");
      VkShaderModuleCreateInfo sh{};
      sh.sType = VK_STRUCTURE_TYPE_SHADER_MODULE_CREATE_INFO;
      sh.pCode = code.data();
      sh.codeSize = h[3];
      VK(vkCreateShaderModule(d, &sh, nullptr, &current));
      bool vertex = h[0] == 0;
      if (vertex)
        vs++;
      else
        fs++;
      if (i == 0) {
        anchor = current;
        current = VK_NULL_HANDLE;
        anchorMask = h[1];
        anchorUint = h[2];
      }
      stages[0].module = vertex && i ? current : anchor;
      stages[1].module = vertex ? blank : current;
      uint32_t used = vertex ? h[1] : anchorMask,
               uints = vertex ? h[2] : anchorUint;
      VkVertexInputBindingDescription binding{0, 512,
                                              VK_VERTEX_INPUT_RATE_VERTEX};
      VkVertexInputAttributeDescription attrs[32]{};
      VkPipelineVertexInputStateCreateInfo vi{};
      vi.sType = VK_STRUCTURE_TYPE_PIPELINE_VERTEX_INPUT_STATE_CREATE_INFO;
      vi.vertexBindingDescriptionCount = 1;
      vi.pVertexBindingDescriptions = &binding;
      vi.pVertexAttributeDescriptions = attrs;
      for (unsigned k = 0; k < 32; k++)
        if (used & (1u << k))
          attrs[vi.vertexAttributeDescriptionCount++] = {
              k, 0,
              (uints & (1u << k)) ? VK_FORMAT_R32G32B32A32_UINT
                                  : VK_FORMAT_R32G32B32A32_SFLOAT,
              k * 16};
      pi.pVertexInputState = &vi;
      VkPipeline pipeline{};
      auto rc = vkCreateGraphicsPipelines(d, VK_NULL_HANDLE, 1, &pi, nullptr,
                                          &pipeline);
      if (rc == VK_SUCCESS)
        success++;
      else
        REPORT("failed pipeline=%u result=%d", i, rc);
      vkDestroyPipeline(d, pipeline, nullptr);
      vkDestroyShaderModule(d, current, nullptr);
      current = VK_NULL_HANDLE;
    }
    REPORT("probe compact=4 modules=%u VS=%u FS=%u pipelines=%u", vs + fs, vs,
           fs, success);
  }
};
