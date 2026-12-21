#pragma once
#include "car.hpp"
#include <fstream>
struct Frame {
  Car car;
  bool model = false;
  VkDescriptorSetLayout sets[4]{};
  VkDescriptorSet descriptors[4]{};
  VkDescriptorPool pool{};
  VkImage image{};
  VkImageView view{};
  VkSampler sampler{};
  VkBuffer constants{};
  VkDeviceMemory pixels{}, uniform{};
  uint32_t shader[1251]{};
  void destroy(VkDevice d) {
    car.destroy(d);
    vkDestroyDescriptorPool(d, pool, nullptr);
    for (auto s : sets)
      vkDestroyDescriptorSetLayout(d, s, nullptr);
    vkDestroySampler(d, sampler, nullptr);
    vkDestroyImageView(d, view, nullptr);
    vkDestroyImage(d, image, nullptr);
    vkDestroyBuffer(d, constants, nullptr);
    vkFreeMemory(d, pixels, nullptr);
    vkFreeMemory(d, uniform, nullptr);
  }
  void prepare(VkPhysicalDevice gpu, VkDevice d, VkPipelineLayout &layout,
               const std::string &files) {
    std::ifstream in(files + "/car.bin", std::ios::binary);
    model = bool(in);
    if (!model)
      in.open(files + "/frame.bin", std::ios::binary);
    if (!in.read(reinterpret_cast<char *>(shader), sizeof shader))
      throw std::runtime_error("missing frame.bin");
    createLayout(d, sets, layout);
    VkPhysicalDeviceMemoryProperties mem;
    vkGetPhysicalDeviceMemoryProperties(gpu, &mem);
    auto allocate = [&](VkMemoryRequirements req, VkDeviceMemory &out) {
      constexpr unsigned flags = VK_MEMORY_PROPERTY_HOST_VISIBLE_BIT |
                                 VK_MEMORY_PROPERTY_HOST_COHERENT_BIT;
      for (unsigned i = 0; i < mem.memoryTypeCount; i++) {
        if ((req.memoryTypeBits & (1u << i)) &&
            (mem.memoryTypes[i].propertyFlags & flags) == flags) {
          VkMemoryAllocateInfo a{VK_STRUCTURE_TYPE_MEMORY_ALLOCATE_INFO,
                                 nullptr, req.size, i};
          VK(vkAllocateMemory(d, &a, nullptr, &out));
          return;
        }
      }
      throw std::runtime_error("no coherent memory");
    };
    constexpr auto fmt = VK_FORMAT_R8G8B8A8_UNORM;
    VkFormatProperties props;
    vkGetPhysicalDeviceFormatProperties(gpu, fmt, &props);
    constexpr unsigned needed =
        VK_FORMAT_FEATURE_SAMPLED_IMAGE_BIT |
        VK_FORMAT_FEATURE_SAMPLED_IMAGE_FILTER_LINEAR_BIT;
    if ((props.linearTilingFeatures & needed) != needed)
      throw std::runtime_error("linear sampling unavailable");
    VkImageCreateInfo ci{};
    ci.sType = VK_STRUCTURE_TYPE_IMAGE_CREATE_INFO;
    ci.imageType = VK_IMAGE_TYPE_2D;
    ci.format = fmt;
    ci.extent = {1280, 720, 1};
    ci.mipLevels = ci.arrayLayers = 1;
    ci.samples = VK_SAMPLE_COUNT_1_BIT;
    ci.tiling = VK_IMAGE_TILING_LINEAR;
    ci.usage = VK_IMAGE_USAGE_SAMPLED_BIT;
    ci.initialLayout = VK_IMAGE_LAYOUT_PREINITIALIZED;
    VK(vkCreateImage(d, &ci, nullptr, &image));
    VkMemoryRequirements req;
    vkGetImageMemoryRequirements(d, image, &req);
    allocate(req, pixels);
    VK(vkBindImageMemory(d, image, pixels, 0));
    VkImageSubresource sub{VK_IMAGE_ASPECT_COLOR_BIT, 0, 0};
    VkSubresourceLayout pitch;
    vkGetImageSubresourceLayout(d, image, &sub, &pitch);
    void *ptr;
    VK(vkMapMemory(d, pixels, 0, VK_WHOLE_SIZE, 0, &ptr));
    for (unsigned y = 0; y < 720; y++)
      in.read(static_cast<char *>(ptr) + pitch.offset + y * pitch.rowPitch,
              1280 * 4);
    vkUnmapMemory(d, pixels);
    if (!in)
      throw std::runtime_error("short RGBA frame");
    VkImageViewCreateInfo vi{};
    vi.sType = VK_STRUCTURE_TYPE_IMAGE_VIEW_CREATE_INFO;
    vi.image = image;
    vi.viewType = VK_IMAGE_VIEW_TYPE_2D;
    vi.format = fmt;
    vi.subresourceRange = {VK_IMAGE_ASPECT_COLOR_BIT, 0, 1, 0, 1};
    VK(vkCreateImageView(d, &vi, nullptr, &view));
    VkSamplerCreateInfo si{};
    si.sType = VK_STRUCTURE_TYPE_SAMPLER_CREATE_INFO;
    si.magFilter = si.minFilter = VK_FILTER_LINEAR;
    si.addressModeU = si.addressModeV = si.addressModeW =
        VK_SAMPLER_ADDRESS_MODE_CLAMP_TO_EDGE;
    VK(vkCreateSampler(d, &si, nullptr, &sampler));
    VkBufferCreateInfo bi{};
    bi.sType = VK_STRUCTURE_TYPE_BUFFER_CREATE_INFO;
    bi.size = 512;
    bi.usage = VK_BUFFER_USAGE_UNIFORM_BUFFER_BIT;
    VK(vkCreateBuffer(d, &bi, nullptr, &constants));
    vkGetBufferMemoryRequirements(d, constants, &req);
    allocate(req, uniform);
    VK(vkBindBufferMemory(d, constants, uniform, 0));
    VK(vkMapMemory(d, uniform, 0, 512, 0, &ptr));
    // Shared block texture and sampler indices at byte offsets 0 and 192.
    memset(ptr, 0, 512);
    if (model) {
      // VS3 reads viewport scale and two packed identity component maps.
      float values[2] = {1.f, 1.f};
      uint32_t swizzle[2] = {0x688, 0x688};
      memcpy((char *)ptr + 17 * 16 + 8, values, 8);
      memcpy((char *)ptr + 18 * 16 + 8, swizzle, 8);
      car.load(in, d, allocate);
      if (car.gpu)
        memcpy(ptr, car.finish, sizeof car.finish);
    }
    vkUnmapMemory(d, uniform);
    VkDescriptorPoolSize sizes[] = {
        {VK_DESCRIPTOR_TYPE_SAMPLED_IMAGE, 4176},
        {VK_DESCRIPTOR_TYPE_SAMPLER, 512},
        {VK_DESCRIPTOR_TYPE_UNIFORM_BUFFER_DYNAMIC, 3}};
    VkDescriptorPoolCreateInfo pi{
        VK_STRUCTURE_TYPE_DESCRIPTOR_POOL_CREATE_INFO,
        nullptr,
        VK_DESCRIPTOR_POOL_CREATE_UPDATE_AFTER_BIND_BIT,
        4,
        3,
        sizes};
    VK(vkCreateDescriptorPool(d, &pi, nullptr, &pool));
    VkDescriptorSetAllocateInfo ai{
        VK_STRUCTURE_TYPE_DESCRIPTOR_SET_ALLOCATE_INFO, nullptr, pool, 4, sets};
    VK(vkAllocateDescriptorSets(d, &ai, descriptors));
    VkDescriptorImageInfo tex{sampler, view,
                              VK_IMAGE_LAYOUT_SHADER_READ_ONLY_OPTIMAL};
    VkDescriptorBufferInfo buf{constants, 0, 512};
    VkWriteDescriptorSet writes[5]{};
    for (unsigned i = 0; i < 5; i++) {
      auto &w = writes[i];
      w.sType = VK_STRUCTURE_TYPE_WRITE_DESCRIPTOR_SET;
      w.dstSet = descriptors[i == 0 ? 0 : i == 1 ? 2 : 3];
      w.dstBinding = i < 2 ? 0 : i - 2;
      w.descriptorCount = 1;
      w.descriptorType = sizes[std::min(i, 2u)].type;
      w.pImageInfo = &tex;
      w.pBufferInfo = &buf;
    }
    vkUpdateDescriptorSets(d, 5, writes, 0, nullptr);
    REPORT("texture=1280x720 sets=4 UBO=512 gpu=%d", car.gpu);
  }
  void transition(VkCommandBuffer cmd) {
    VkImageMemoryBarrier b{};
    b.sType = VK_STRUCTURE_TYPE_IMAGE_MEMORY_BARRIER;
    b.srcAccessMask = VK_ACCESS_HOST_WRITE_BIT;
    b.dstAccessMask = VK_ACCESS_SHADER_READ_BIT;
    b.srcQueueFamilyIndex = b.dstQueueFamilyIndex = VK_QUEUE_FAMILY_IGNORED;
    b.oldLayout = VK_IMAGE_LAYOUT_PREINITIALIZED;
    b.newLayout = VK_IMAGE_LAYOUT_SHADER_READ_ONLY_OPTIMAL;
    b.image = image;
    b.subresourceRange = {VK_IMAGE_ASPECT_COLOR_BIT, 0, 1, 0, 1};
    vkCmdPipelineBarrier(cmd, VK_PIPELINE_STAGE_HOST_BIT,
                         VK_PIPELINE_STAGE_FRAGMENT_SHADER_BIT, 0, 0, nullptr,
                         0, nullptr, 1, &b);
  }
};
