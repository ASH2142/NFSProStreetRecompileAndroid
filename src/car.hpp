#pragma once
#include <cmath>
#include <fstream>
struct Car {
  struct Vertex {
    float x, y, z, u, v;
  };
  struct Input {
    float x, y, z, w, u, v, r, s;
    float nz = 0;
  };
  struct Normal {
    float x, y, z;
  };
  std::vector<Normal> paint;
  std::vector<Vertex> source;
  VkBuffer buffer{};
  VkDeviceMemory memory{};
  void *mapped{};
  uint32_t shader[1670]{}, count{};
  VkImage depth{};
  VkImageView view{};
  VkDeviceMemory depthMem{};
  bool first = true, gpu = false;
  float finish[50]{};
  void destroy(VkDevice d) {
    if (mapped)
      vkUnmapMemory(d, memory);
    vkDestroyBuffer(d, buffer, nullptr);
    vkFreeMemory(d, memory, nullptr);
    vkDestroyImageView(d, view, nullptr);
    vkDestroyImage(d, depth, nullptr);
    vkFreeMemory(d, depthMem, nullptr);
  }
  template <class Allocate>
  void load(std::ifstream &in, VkDevice d, Allocate allocate) {
    uint32_t n = 0;
    in.read((char *)shader, sizeof shader);
    in.read((char *)&n, 4);
    in.read((char *)&count, 4);
    if (!in || !n || n > 100000 || !count || count > 600000 || count % 3)
      throw std::runtime_error("mesh header");
    source.resize(n);
    in.read((char *)source.data(), n * sizeof(Vertex));
    VkBufferCreateInfo info{};
    info.sType = VK_STRUCTURE_TYPE_BUFFER_CREATE_INFO;
    info.size = n * sizeof(Input) + 4 * count;
    info.usage =
        VK_BUFFER_USAGE_VERTEX_BUFFER_BIT | VK_BUFFER_USAGE_INDEX_BUFFER_BIT;
    VK(vkCreateBuffer(d, &info, nullptr, &buffer));
    VkMemoryRequirements req;
    vkGetBufferMemoryRequirements(d, buffer, &req);
    allocate(req, memory);
    VK(vkBindBufferMemory(d, buffer, memory, 0));
    VK(vkMapMemory(d, memory, 0, VK_WHOLE_SIZE, 0, &mapped));
    auto indices = (uint32_t *)((Input *)mapped + n);
    in.read((char *)indices, count * 4);
    if (!in || *std::max_element(indices, indices + count) >= n)
      throw std::runtime_error("mesh indices");
    if (in.peek() != std::ifstream::traits_type::eof()) {
      char tag[4];
      in.read(tag, 4);
      if (in && !memcmp(tag, "GPU2", 4)) {
        gpu = true;
        auto dst = static_cast<Input *>(mapped);
        for (auto v : source) {
          float q[4];
          if (!in.read((char *)q, sizeof q))
            throw std::runtime_error("short GPU attributes");
          *dst++ = {v.x, v.y, v.z, q[3], v.u, v.v, q[0], q[1], q[2]};
        }
        if (!in.read((char *)finish, sizeof finish))
          throw std::runtime_error("short paint");
        vkUnmapMemory(d, memory);
        mapped = nullptr;
        REPORT("GPU2 static vertices=%u triangles=%u normals=4 "
               "reflection=WINDOWREFLECTION paint=%.2f/%.2f",
               n, count / 3, finish[4], finish[8]);
        return;
      }
      if (!in || memcmp(tag, "NRM1", 4))
        throw std::runtime_error("normal header");
      paint.resize(n);
      in.read((char *)paint.data(), n * sizeof(Normal));
      if (!in)
        throw std::runtime_error("short normals");
      REPORT("CTSV LOD A paint normals and alpha atlas");
    }
    REPORT("CTSV vertices=%u triangles=%u VS3 FS185", n, count / 3);
  }
  void setupDepth(VkPhysicalDevice gpu, VkDevice d, VkExtent2D size) {
    VkImageCreateInfo ci{};
    ci.sType = VK_STRUCTURE_TYPE_IMAGE_CREATE_INFO;
    ci.imageType = VK_IMAGE_TYPE_2D;
    ci.format = VK_FORMAT_D16_UNORM;
    ci.extent = {size.width, size.height, 1};
    ci.mipLevels = ci.arrayLayers = 1;
    ci.samples = VK_SAMPLE_COUNT_1_BIT;
    ci.usage = VK_IMAGE_USAGE_DEPTH_STENCIL_ATTACHMENT_BIT;
    VK(vkCreateImage(d, &ci, nullptr, &depth));
    VkMemoryRequirements req;
    vkGetImageMemoryRequirements(d, depth, &req);
    VkPhysicalDeviceMemoryProperties mem;
    vkGetPhysicalDeviceMemoryProperties(gpu, &mem);
    for (uint32_t i = 0; i < mem.memoryTypeCount; ++i)
      if ((req.memoryTypeBits & (1u << i)) &&
          (mem.memoryTypes[i].propertyFlags &
           VK_MEMORY_PROPERTY_DEVICE_LOCAL_BIT)) {
        VkMemoryAllocateInfo ai{VK_STRUCTURE_TYPE_MEMORY_ALLOCATE_INFO, nullptr,
                                req.size, i};
        VK(vkAllocateMemory(d, &ai, nullptr, &depthMem));
        break;
      }
    if (!depthMem)
      throw std::runtime_error("depth memory");
    VK(vkBindImageMemory(d, depth, depthMem, 0));
    VkImageViewCreateInfo vi{};
    vi.sType = VK_STRUCTURE_TYPE_IMAGE_VIEW_CREATE_INFO;
    vi.image = depth;
    vi.viewType = VK_IMAGE_VIEW_TYPE_2D;
    vi.format = ci.format;
    vi.subresourceRange = {VK_IMAGE_ASPECT_DEPTH_BIT, 0, 1, 0, 1};
    VK(vkCreateImageView(d, &vi, nullptr, &view));
  }
  void draw(VkCommandBuffer cmd, float time) {
    if (!gpu) {
      float a = .64f + time * .55f, c = cosf(a), s = sinf(a);
      auto dst = (Input *)mapped;
      for (size_t i = 0; i < source.size(); i++) {
        auto v = source[i];
        if (!paint.empty()) {
          const auto n = paint[i];
          if (n.x || n.y || n.z) {
            // Approximate studio lighting for the paint swatch using the
            // original packed normals.
            float nx = n.x * c + n.y * s, ny = n.x * s - n.y * c;
            float light = std::max(0.f, -.43f * nx + .54f * ny + .72f * n.z);
            float sky = std::clamp(.5f + .5f * n.z, 0.f, 1.f);
            float spec = std::pow(
                std::max(0.f, -.26f * nx + .804f * ny + .535f * n.z), 38.f);
            float ramp = std::clamp(
                .08f + .42f * light + .43f * sky + .45f * spec, 0.f, 1.f);
            v.u = (.5f + 255.f * ramp) / 1280.f;
          }
        }
        float x = v.x * c + v.y * s, y = v.x * s - v.y * c, z = v.z - .43f;
        float w = 8.f - .96f * y - .28f * z;
        *dst++ = {
            2.56f * x, 4.55f * (.28f * y - .96f * z), w - 3.f, w, v.u, v.v, 0,
            1};
      }
    }
    VkDeviceSize offset = 0;
    vkCmdBindVertexBuffers(cmd, 0, 1, &buffer, &offset);
    vkCmdBindIndexBuffer(cmd, buffer, source.size() * sizeof(Input),
                         VK_INDEX_TYPE_UINT32);
    vkCmdDrawIndexed(cmd, count, 1, 0, 0, 0);
  }
};
