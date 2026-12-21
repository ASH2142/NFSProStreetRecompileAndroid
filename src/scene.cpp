
#include "frag.inc"
#include "vert.inc"
#include <algorithm>
#include <android/log.h>
#include <android/native_window_jni.h>
#include <stdexcept>
#include <vector>
#include <volk.h>

#define VK(call)                                                               \
  do {                                                                         \
    VkResult r = (call);                                                       \
    if (r != VK_SUCCESS) {                                                     \
      __android_log_print(ANDROID_LOG_ERROR, "RP5Lab", "%s = %d", #call, r);   \
      throw std::runtime_error(#call);                                         \
    }                                                                          \
  } while (0)
#include "driver.hpp"
#include "layout.hpp"
#ifdef PROSTREET_FRAME
#include "car_frag.inc"
#include "car_vert.inc"
#include "frame.hpp"
#include "pairs.hpp"
#else
#include "probe.hpp"
#endif
struct Scene {
#ifdef PROSTREET_FRAME
  Frame frame;
#endif
  ANativeWindow *window{};
  VkInstance instance{};
  VkSurfaceKHR surface{};
  VkDevice device{};
  VkQueue queue{};
  VkSwapchainKHR chain{};
  VkRenderPass pass{};
  VkPipeline pipeline{};
  VkPipelineLayout layout{};
  VkShaderModule shaders[2]{};
  VkCommandPool pool{};
  VkCommandBuffer cmd{};
  VkFence acquire{};
  VkExtent2D size{};
  std::vector<VkImageView> views;
  std::vector<VkFramebuffer> frames;
  ~Scene() {
    if (device) {
      vkDeviceWaitIdle(device);
      vkDestroyFence(device, acquire, nullptr);
      vkDestroyCommandPool(device, pool, nullptr);
      for (auto f : frames)
        vkDestroyFramebuffer(device, f, nullptr);
      for (auto v : views)
        vkDestroyImageView(device, v, nullptr);
      vkDestroyPipeline(device, pipeline, nullptr);
      vkDestroyPipelineLayout(device, layout, nullptr);
#ifdef PROSTREET_FRAME
      frame.destroy(device);
#endif
      for (auto s : shaders)
        vkDestroyShaderModule(device, s, nullptr);
      vkDestroyRenderPass(device, pass, nullptr);
      vkDestroySwapchainKHR(device, chain, nullptr);
      vkDestroyDevice(device, nullptr);
    }
    if (surface)
      vkDestroySurfaceKHR(instance, surface, nullptr);
    if (instance)
      vkDestroyInstance(instance, nullptr);
    if (window)
      ANativeWindow_release(window);
  }
  void init(JNIEnv *env, jobject target, bool turnip, const char *dir,
            const std::string &files) {
    window = ANativeWindow_fromSurface(env, target);
    if (!window)
      throw std::runtime_error("surface");
    VkApplicationInfo app{};
    app.sType = VK_STRUCTURE_TYPE_APPLICATION_INFO;
    app.apiVersion = loadDriver(turnip, dir);
    const char *ext[] = {"VK_KHR_surface", "VK_KHR_android_surface"};
    VkInstanceCreateInfo ci{};
    ci.sType = VK_STRUCTURE_TYPE_INSTANCE_CREATE_INFO;
    ci.pApplicationInfo = &app;
    ci.enabledExtensionCount = 2;
    ci.ppEnabledExtensionNames = ext;
    VK(vkCreateInstance(&ci, nullptr, &instance));
    volkLoadInstance(instance);
    VkAndroidSurfaceCreateInfoKHR sc{};
    sc.sType = VK_STRUCTURE_TYPE_ANDROID_SURFACE_CREATE_INFO_KHR;
    sc.window = window;
    VK(vkCreateAndroidSurfaceKHR(instance, &sc, nullptr, &surface));
    uint32_t n = 1;
    VkPhysicalDevice gpu{};
    VK(vkEnumeratePhysicalDevices(instance, &n, &gpu));
    if (!n)
      throw std::runtime_error("GPU");
    vkGetPhysicalDeviceQueueFamilyProperties(gpu, &n, nullptr);
    std::vector<VkQueueFamilyProperties> families(n);
    vkGetPhysicalDeviceQueueFamilyProperties(gpu, &n, families.data());
    uint32_t i = 0;
    for (; i < n; ++i) {
      VkBool32 present{};
      VK(vkGetPhysicalDeviceSurfaceSupportKHR(gpu, i, surface, &present));
      if (present && (families[i].queueFlags & VK_QUEUE_GRAPHICS_BIT))
        break;
    }
    if (i == n)
      throw std::runtime_error("queue");
    float priority = 1;
    VkDeviceQueueCreateInfo qi{};
    qi.sType = VK_STRUCTURE_TYPE_DEVICE_QUEUE_CREATE_INFO;
    qi.queueFamilyIndex = i;
    qi.queueCount = 1;
    qi.pQueuePriorities = &priority;

    VkDeviceCreateInfo di{};
    di.sType = VK_STRUCTURE_TYPE_DEVICE_CREATE_INFO;
    di.queueCreateInfoCount = 1;
    di.pQueueCreateInfos = &qi;
    Profile profile;
    profile.configure(gpu, app.apiVersion, turnip, di);
    VK(vkCreateDevice(gpu, &di, nullptr, &device));
    vkGetDeviceQueue(device, i, 0, &queue);
#ifdef PROSTREET_FRAME
    if (!profile.usable)
      throw std::runtime_error("unsupported GPU");
    frame.prepare(gpu, device, layout, files);
#endif
    VkSurfaceCapabilitiesKHR caps{};
    VK(vkGetPhysicalDeviceSurfaceCapabilitiesKHR(gpu, surface, &caps));
    VK(vkGetPhysicalDeviceSurfaceFormatsKHR(gpu, surface, &n, nullptr));
    std::vector<VkSurfaceFormatKHR> formats(n);
    VK(vkGetPhysicalDeviceSurfaceFormatsKHR(gpu, surface, &n, formats.data()));
    auto format = formats.at(0);
    for (auto f : formats)
      if (f.format == VK_FORMAT_R8G8B8A8_UNORM)
        format = f;
    size = caps.currentExtent;
    if (size.width == UINT32_MAX)
      size = {uint32_t(ANativeWindow_getWidth(window)),
              uint32_t(ANativeWindow_getHeight(window))};
    VkSwapchainCreateInfoKHR si{};
    si.sType = VK_STRUCTURE_TYPE_SWAPCHAIN_CREATE_INFO_KHR;
    si.surface = surface;
    si.minImageCount = std::max(3u, caps.minImageCount);
    if (caps.maxImageCount)
      si.minImageCount = std::min(si.minImageCount, caps.maxImageCount);
    si.imageFormat = format.format;
    si.imageColorSpace = format.colorSpace;
    si.imageExtent = size;
    si.imageArrayLayers = 1;
    si.imageUsage = VK_IMAGE_USAGE_COLOR_ATTACHMENT_BIT;
    si.preTransform = VK_SURFACE_TRANSFORM_IDENTITY_BIT_KHR;
    si.compositeAlpha =
        (caps.supportedCompositeAlpha & VK_COMPOSITE_ALPHA_OPAQUE_BIT_KHR)
            ? VK_COMPOSITE_ALPHA_OPAQUE_BIT_KHR
            : VK_COMPOSITE_ALPHA_INHERIT_BIT_KHR;
    si.presentMode = VK_PRESENT_MODE_FIFO_KHR;
    si.clipped = true;
    VK(vkCreateSwapchainKHR(device, &si, nullptr, &chain));
    VK(vkGetSwapchainImagesKHR(device, chain, &n, nullptr));
    std::vector<VkImage> images(n);
    VK(vkGetSwapchainImagesKHR(device, chain, &n, images.data()));
    __android_log_print(ANDROID_LOG_INFO, "RP5Lab",
                        "Vulkan %ux%u FIFO images=%u transform=%u", size.width,
                        size.height, n, caps.currentTransform);
    VkAttachmentDescription att{};
    att.format = format.format;
    att.samples = VK_SAMPLE_COUNT_1_BIT;
    att.loadOp = VK_ATTACHMENT_LOAD_OP_DONT_CARE;
    att.storeOp = VK_ATTACHMENT_STORE_OP_STORE;
    att.stencilLoadOp = VK_ATTACHMENT_LOAD_OP_DONT_CARE;
    att.stencilStoreOp = VK_ATTACHMENT_STORE_OP_DONT_CARE;
    att.finalLayout = VK_IMAGE_LAYOUT_PRESENT_SRC_KHR;
    VkAttachmentReference ref{0, VK_IMAGE_LAYOUT_COLOR_ATTACHMENT_OPTIMAL};
    VkSubpassDescription sub{};
    sub.colorAttachmentCount = 1;
    sub.pColorAttachments = &ref;
    VkRenderPassCreateInfo rp{};
    rp.sType = VK_STRUCTURE_TYPE_RENDER_PASS_CREATE_INFO;
    rp.attachmentCount = 1;
    rp.pAttachments = &att;
    rp.subpassCount = 1;
    rp.pSubpasses = &sub;
#ifdef PROSTREET_FRAME
    VkAttachmentDescription attachments[2] = {att, att};
    VkAttachmentReference dr{1,
                             VK_IMAGE_LAYOUT_DEPTH_STENCIL_ATTACHMENT_OPTIMAL};
    if (frame.model) {
      frame.car.setupDepth(gpu, device, size);
      attachments[0].loadOp = attachments[1].loadOp =
          VK_ATTACHMENT_LOAD_OP_CLEAR;
      attachments[1].format = VK_FORMAT_D16_UNORM;
      attachments[1].finalLayout = dr.layout;
      attachments[1].storeOp = VK_ATTACHMENT_STORE_OP_DONT_CARE;
      rp.attachmentCount = 2;
      rp.pAttachments = attachments;
      sub.pDepthStencilAttachment = &dr;
    }
#endif
    VK(vkCreateRenderPass(device, &rp, nullptr, &pass));
    views.resize(n);
    frames.resize(n);
    for (uint32_t j = 0; j < n; ++j) {
      VkImageViewCreateInfo vi{};
      vi.sType = VK_STRUCTURE_TYPE_IMAGE_VIEW_CREATE_INFO;
      vi.image = images[j];
      vi.viewType = VK_IMAGE_VIEW_TYPE_2D;
      vi.format = format.format;
      vi.subresourceRange = {VK_IMAGE_ASPECT_COLOR_BIT, 0, 1, 0, 1};
      VK(vkCreateImageView(device, &vi, nullptr, &views[j]));
      VkFramebufferCreateInfo fi{};
      fi.sType = VK_STRUCTURE_TYPE_FRAMEBUFFER_CREATE_INFO;
      fi.renderPass = pass;
      fi.attachmentCount = 1;
      fi.pAttachments = &views[j];
#ifdef PROSTREET_FRAME
      VkImageView targets[] = {views[j], frame.car.view};
      if (frame.model) {
        fi.attachmentCount = 2;
        fi.pAttachments = targets;
      }
#endif
      fi.width = size.width;
      fi.height = size.height;
      fi.layers = 1;
      VK(vkCreateFramebuffer(device, &fi, nullptr, &frames[j]));
    }
    VkCommandPoolCreateInfo pc{};
    pc.sType = VK_STRUCTURE_TYPE_COMMAND_POOL_CREATE_INFO;
    pc.flags = VK_COMMAND_POOL_CREATE_RESET_COMMAND_BUFFER_BIT;
    pc.queueFamilyIndex = i;
    VK(vkCreateCommandPool(device, &pc, nullptr, &pool));
    VkCommandBufferAllocateInfo alloc{};
    alloc.sType = VK_STRUCTURE_TYPE_COMMAND_BUFFER_ALLOCATE_INFO;
    alloc.commandPool = pool;
    alloc.commandBufferCount = 1;
    VK(vkAllocateCommandBuffers(device, &alloc, &cmd));
    VkFenceCreateInfo fence{};
    fence.sType = VK_STRUCTURE_TYPE_FENCE_CREATE_INFO;
    VK(vkCreateFence(device, &fence, nullptr, &acquire));
#ifdef PROSTREET_FRAME
    // Specialization flag 0x100 selects the shared dynamic UBO over physical
    // addresses.
    uint32_t mode = 256;
    VkSpecializationMapEntry entry{0, 0, 4};
    VkSpecializationInfo spec{1, &entry, 4, &mode};
#else
    VkPushConstantRange range{VK_SHADER_STAGE_FRAGMENT_BIT, 0, 16};
    VkPipelineLayoutCreateInfo li{};
    li.sType = VK_STRUCTURE_TYPE_PIPELINE_LAYOUT_CREATE_INFO;
    li.pushConstantRangeCount = 1;
    li.pPushConstantRanges = &range;
    VK(vkCreatePipelineLayout(device, &li, nullptr, &layout));
#endif
    VkPipelineShaderStageCreateInfo stages[2]{};
    for (int j = 0; j < 2; j++) {
      VkShaderModuleCreateInfo sh{};
      sh.sType = VK_STRUCTURE_TYPE_SHADER_MODULE_CREATE_INFO;
      sh.codeSize = j ? frag_spv_len : vert_spv_len;
      sh.pCode = reinterpret_cast<const uint32_t *>(j ? frag_spv : vert_spv);
#ifdef PROSTREET_FRAME
      if (frame.car.gpu) {
        sh.codeSize = j ? car_frag_spv_len : car_vert_spv_len;
        sh.pCode =
            reinterpret_cast<const uint32_t *>(j ? car_frag_spv : car_vert_spv);
      } else if (!j && frame.model) {
        sh.codeSize = sizeof frame.car.shader;
        sh.pCode = frame.car.shader;
        stages[j].pSpecializationInfo = &spec;
      } else if (j) {
        sh.codeSize = sizeof frame.shader;
        sh.pCode = frame.shader;
        stages[j].pSpecializationInfo = &spec;
      }
#endif
      VK(vkCreateShaderModule(device, &sh, nullptr, &shaders[j]));
      stages[j].sType = VK_STRUCTURE_TYPE_PIPELINE_SHADER_STAGE_CREATE_INFO;
      stages[j].stage =
          j ? VK_SHADER_STAGE_FRAGMENT_BIT : VK_SHADER_STAGE_VERTEX_BIT;
      stages[j].module = shaders[j];
      stages[j].pName = "main";
    }
    VkPipelineVertexInputStateCreateInfo vertex{};
    vertex.sType = VK_STRUCTURE_TYPE_PIPELINE_VERTEX_INPUT_STATE_CREATE_INFO;
    VkPipelineInputAssemblyStateCreateInfo assembly{};
    assembly.sType =
        VK_STRUCTURE_TYPE_PIPELINE_INPUT_ASSEMBLY_STATE_CREATE_INFO;
    assembly.topology = VK_PRIMITIVE_TOPOLOGY_TRIANGLE_LIST;
    VkViewport vp{0, 0, float(size.width), float(size.height), 0, 1};
    VkRect2D rect{{0, 0}, size};
    VkPipelineViewportStateCreateInfo viewport{};
    viewport.sType = VK_STRUCTURE_TYPE_PIPELINE_VIEWPORT_STATE_CREATE_INFO;
    viewport.viewportCount = 1;
    viewport.pViewports = &vp;
    viewport.scissorCount = 1;
    viewport.pScissors = &rect;
    VkPipelineRasterizationStateCreateInfo raster{};
    raster.sType = VK_STRUCTURE_TYPE_PIPELINE_RASTERIZATION_STATE_CREATE_INFO;
    raster.lineWidth = 1;
    VkPipelineMultisampleStateCreateInfo ms{};
    ms.sType = VK_STRUCTURE_TYPE_PIPELINE_MULTISAMPLE_STATE_CREATE_INFO;
    ms.rasterizationSamples = VK_SAMPLE_COUNT_1_BIT;
    VkPipelineColorBlendAttachmentState blend{};
    blend.colorWriteMask = 15;
#ifdef PROSTREET_FRAME
    if (frame.car.gpu || !frame.car.paint.empty()) {
      blend.blendEnable = VK_TRUE;
      blend.srcColorBlendFactor = VK_BLEND_FACTOR_SRC_ALPHA;
      blend.dstColorBlendFactor = VK_BLEND_FACTOR_ONE_MINUS_SRC_ALPHA;
      blend.srcAlphaBlendFactor = VK_BLEND_FACTOR_ONE;
      blend.dstAlphaBlendFactor = VK_BLEND_FACTOR_ONE_MINUS_SRC_ALPHA;
    }
#endif
    VkPipelineColorBlendStateCreateInfo cb{};
    cb.sType = VK_STRUCTURE_TYPE_PIPELINE_COLOR_BLEND_STATE_CREATE_INFO;
    cb.attachmentCount = 1;
    cb.pAttachments = &blend;
    VkGraphicsPipelineCreateInfo pi{};
    pi.sType = VK_STRUCTURE_TYPE_GRAPHICS_PIPELINE_CREATE_INFO;
    pi.stageCount = 2;
    pi.pStages = stages;
    pi.pVertexInputState = &vertex;
    pi.pInputAssemblyState = &assembly;
    pi.pViewportState = &viewport;
    pi.pRasterizationState = &raster;
    pi.pMultisampleState = &ms;
    pi.pColorBlendState = &cb;
    pi.layout = layout;
    pi.renderPass = pass;
#ifdef PROSTREET_FRAME
    VkVertexInputBindingDescription binding{0, sizeof(Car::Input),
                                            VK_VERTEX_INPUT_RATE_VERTEX};
    VkVertexInputAttributeDescription attrs[] = {
        {0, 0, VK_FORMAT_R32G32B32A32_SFLOAT, 0},
        {1, 0, VK_FORMAT_R32G32B32A32_SFLOAT, 16},
        {2, 0, VK_FORMAT_R32_SFLOAT, 32}};
    VkPipelineDepthStencilStateCreateInfo ds{};
    if (frame.model) {
      vertex.vertexBindingDescriptionCount = 1;
      vertex.pVertexBindingDescriptions = &binding;
      vertex.vertexAttributeDescriptionCount = frame.car.gpu ? 3 : 2;
      vertex.pVertexAttributeDescriptions = attrs;
      ds.sType = VK_STRUCTURE_TYPE_PIPELINE_DEPTH_STENCIL_STATE_CREATE_INFO;
      ds.depthTestEnable = ds.depthWriteEnable = VK_TRUE;
      ds.depthCompareOp = VK_COMPARE_OP_LESS;
      pi.pDepthStencilState = &ds;
    }
#endif
    VK(vkCreateGraphicsPipelines(device, VK_NULL_HANDLE, 1, &pi, nullptr,
                                 &pipeline));
#ifdef PROSTREET_FRAME
    std::ifstream pairs(files + "/pairs.bin", std::ios::binary);
    if (pairs && frame.car.gpu)
      checkCarPairs(pairs, device, pi);
#else
    std::ifstream input(files + "/probe.bin", std::ios::binary);
    if (input) {
      if (profile.usable) {
        CompileTest test{device};
        test.run(input, pi, format.format);
      } else
        REPORT("probe skipped: incompatible device profile");
    }
#endif
  }
  bool draw(float *data) {
    uint32_t index;
    auto result = vkAcquireNextImageKHR(device, chain, 250000000,
                                        VK_NULL_HANDLE, acquire, &index);
    if (result == VK_TIMEOUT)
      return false;
    if (result != VK_SUBOPTIMAL_KHR)
      VK(result);
    VK(vkWaitForFences(device, 1, &acquire, true, UINT64_MAX));
    VK(vkResetFences(device, 1, &acquire));
    VkCommandBufferBeginInfo begin{};
    begin.sType = VK_STRUCTURE_TYPE_COMMAND_BUFFER_BEGIN_INFO;
    VK(vkBeginCommandBuffer(cmd, &begin));
#ifdef PROSTREET_FRAME
    if (frame.car.first) {
      frame.transition(cmd);
      frame.car.first = false;
    }
#endif
    VkRenderPassBeginInfo render{};
    render.sType = VK_STRUCTURE_TYPE_RENDER_PASS_BEGIN_INFO;
    render.renderPass = pass;
    render.framebuffer = frames[index];
    render.renderArea.extent = size;
#ifdef PROSTREET_FRAME
    VkClearValue clears[2]{};
    clears[0].color = {{.075f, .105f, .15f, 1}};
    clears[1].depthStencil.depth = 1;
    if (frame.model) {
      render.clearValueCount = 2;
      render.pClearValues = clears;
    }
#endif
    vkCmdBeginRenderPass(cmd, &render, VK_SUBPASS_CONTENTS_INLINE);
    vkCmdBindPipeline(cmd, VK_PIPELINE_BIND_POINT_GRAPHICS, pipeline);
#ifdef PROSTREET_FRAME
    (void)data;
    uint32_t offsets[3]{};
    vkCmdBindDescriptorSets(cmd, VK_PIPELINE_BIND_POINT_GRAPHICS, layout, 0, 4,
                            frame.descriptors, 3, offsets);
    uint64_t push[3]{};
    if (frame.car.gpu)
      memcpy(push, data, 8);
    vkCmdPushConstants(
        cmd, layout, VK_SHADER_STAGE_VERTEX_BIT | VK_SHADER_STAGE_FRAGMENT_BIT,
        0, 24, push);
#else
    vkCmdPushConstants(cmd, layout, VK_SHADER_STAGE_FRAGMENT_BIT, 0, 16, data);
#endif
#ifdef PROSTREET_FRAME
    if (frame.model)
      frame.car.draw(cmd, data[0]);
    else
#endif
      vkCmdDraw(cmd, 3, 1, 0, 0);
    vkCmdEndRenderPass(cmd);
    VK(vkEndCommandBuffer(cmd));
    VkSubmitInfo submit{};
    submit.sType = VK_STRUCTURE_TYPE_SUBMIT_INFO;
    submit.commandBufferCount = 1;
    submit.pCommandBuffers = &cmd;
    VK(vkQueueSubmit(queue, 1, &submit, VK_NULL_HANDLE));
    VK(vkQueueWaitIdle(queue));
    VkPresentInfoKHR info{};
    info.sType = VK_STRUCTURE_TYPE_PRESENT_INFO_KHR;
    info.swapchainCount = 1;
    info.pSwapchains = &chain;
    info.pImageIndices = &index;
    result = vkQueuePresentKHR(queue, &info);
    if (result != VK_SUBOPTIMAL_KHR)
      VK(result);
    return true;
  }
};
extern "C" JNIEXPORT jlong JNICALL
Java_dev_ash_rp5lab_Lab_open(JNIEnv *env, jclass, jobject surface,
                             jboolean turnip, jstring path, jstring files) {
  auto scene = new Scene;
  try {
    const char *chars = env->GetStringUTFChars(path, nullptr);
    std::string dir(chars);
    env->ReleaseStringUTFChars(path, chars);
    chars = env->GetStringUTFChars(files, nullptr);
    std::string folder(chars);
    env->ReleaseStringUTFChars(files, chars);
    scene->init(env, surface, turnip, dir.c_str(), folder);
    return reinterpret_cast<jlong>(scene);
  } catch (const std::exception &e) {
    __android_log_print(ANDROID_LOG_ERROR, "RP5Lab", "init: %s", e.what());
    delete scene;
    return 0;
  }
}
extern "C" JNIEXPORT jint JNICALL Java_dev_ash_rp5lab_Lab_frame(
    JNIEnv *, jclass, jlong ptr, jfloat t, jfloat x, jfloat y, jfloat look) {
  float data[] = {t, x, y, look};
  try {
    return reinterpret_cast<Scene *>(ptr)->draw(data) ? 1 : 0;
  } catch (...) {
    return -1;
  }
}
extern "C" JNIEXPORT void JNICALL Java_dev_ash_rp5lab_Lab_close(JNIEnv *,
                                                                jclass,
                                                                jlong ptr) {
  delete reinterpret_cast<Scene *>(ptr);
}
