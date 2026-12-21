#pragma once
#include <adrenotools/driver.h>
#include <android/log.h>
#include <cstring>
#include <dlfcn.h>
#include <stdexcept>
#include <string>
#include <vector>
#include <volk.h>
#define REPORT(...) __android_log_print(ANDROID_LOG_INFO, "RP5Lab", __VA_ARGS__)

inline uint32_t loadDriver(bool turnip, const char *dir) {
  static bool initialized = false;
  if (!initialized) {
    if (turnip) {
      std::string path = std::string(dir) + "/";
      auto handle = adrenotools_open_libvulkan(
          RTLD_NOW, ADRENOTOOLS_DRIVER_CUSTOM, nullptr, dir, path.c_str(),
          "libturnip.so", nullptr, nullptr);
      auto get = handle ? reinterpret_cast<PFN_vkGetInstanceProcAddr>(
                              dlsym(handle, "vkGetInstanceProcAddr"))
                        : nullptr;
      if (!get)
        throw std::runtime_error("Turnip loader");
      volkInitializeCustom(get);
    } else if (volkInitialize() != VK_SUCCESS)
      throw std::runtime_error("System loader");
    initialized = true;
  }
  uint32_t version = volkGetInstanceVersion();
  REPORT("requested=%s loader=%u.%u.%u", turnip ? "Turnip" : "system",
         VK_VERSION_MAJOR(version), VK_VERSION_MINOR(version),
         VK_VERSION_PATCH(version));
  return std::min(version, VK_API_VERSION_1_2);
}

struct Profile {
  bool usable = false;
  VkPhysicalDeviceFeatures2 features{};
  VkPhysicalDeviceDescriptorIndexingFeatures indexing{};
  VkPhysicalDeviceBufferDeviceAddressFeatures address{};
  std::vector<const char *> extensions{VK_KHR_SWAPCHAIN_EXTENSION_NAME};
  void configure(VkPhysicalDevice gpu, uint32_t api, bool turnip,
                 VkDeviceCreateInfo &di) {
    uint32_t n = 0;
    VK(vkEnumerateDeviceExtensionProperties(gpu, nullptr, &n, nullptr));
    std::vector<VkExtensionProperties> exts(n);
    VK(vkEnumerateDeviceExtensionProperties(gpu, nullptr, &n, exts.data()));
    auto has = [&](const char *name) {
      for (auto &e : exts)
        if (!strcmp(e.extensionName, name))
          return true;
      return false;
    };
    VkPhysicalDeviceProperties2 p{};
    p.sType = VK_STRUCTURE_TYPE_PHYSICAL_DEVICE_PROPERTIES_2;
    VkPhysicalDeviceDriverProperties driver{};
    driver.sType = VK_STRUCTURE_TYPE_PHYSICAL_DEVICE_DRIVER_PROPERTIES;
    VkPhysicalDeviceDescriptorIndexingProperties limits{};
    limits.sType =
        VK_STRUCTURE_TYPE_PHYSICAL_DEVICE_DESCRIPTOR_INDEXING_PROPERTIES;
    vkGetPhysicalDeviceProperties2(gpu, &p);
    bool core12 = std::min(api, p.properties.apiVersion) >= VK_API_VERSION_1_2;
    if (core12 || has(VK_KHR_DRIVER_PROPERTIES_EXTENSION_NAME))
      p.pNext = &driver;
    if (core12 || has(VK_EXT_DESCRIPTOR_INDEXING_EXTENSION_NAME)) {
      limits.pNext = p.pNext;
      p.pNext = &limits;
      indexing.sType =
          VK_STRUCTURE_TYPE_PHYSICAL_DEVICE_DESCRIPTOR_INDEXING_FEATURES;
      features.pNext = &indexing;
      if (!core12)
        extensions.push_back(VK_EXT_DESCRIPTOR_INDEXING_EXTENSION_NAME);
    }
    if (core12 || has(VK_KHR_BUFFER_DEVICE_ADDRESS_EXTENSION_NAME)) {
      address.sType =
          VK_STRUCTURE_TYPE_PHYSICAL_DEVICE_BUFFER_DEVICE_ADDRESS_FEATURES;
      address.pNext = features.pNext;
      features.pNext = &address;
      if (!core12)
        extensions.push_back(VK_KHR_BUFFER_DEVICE_ADDRESS_EXTENSION_NAME);
    }
    vkGetPhysicalDeviceProperties2(gpu, &p);
    auto &g = p.properties;
    auto v = g.apiVersion;
    REPORT("gpu=%s api=%u.%u.%u driverID=%u driver=%s info=%s raw=%u",
           g.deviceName, VK_VERSION_MAJOR(v), VK_VERSION_MINOR(v),
           VK_VERSION_PATCH(v), driver.driverID, driver.driverName,
           driver.driverInfo, g.driverVersion);
    if (turnip != (driver.driverID == VK_DRIVER_ID_MESA_TURNIP))
      throw std::runtime_error("driver mismatch");
    features.sType = VK_STRUCTURE_TYPE_PHYSICAL_DEVICE_FEATURES_2;
    vkGetPhysicalDeviceFeatures2(gpu, &features);
    auto &f = features.features;
    REPORT("sets=%u int64=%u bda=%u arrays=%u dynamic=%u partial=%u "
           "afterBind=%u pending=%u blend=%u push=%u",
           g.limits.maxBoundDescriptorSets, f.shaderInt64,
           address.bufferDeviceAddress, indexing.runtimeDescriptorArray,
           f.shaderSampledImageArrayDynamicIndexing,
           indexing.descriptorBindingPartiallyBound,
           indexing.descriptorBindingSampledImageUpdateAfterBind,
           indexing.descriptorBindingUpdateUnusedWhilePending,
           f.independentBlend, g.limits.maxPushConstantsSize);
    REPORT("images=%u/%u samplers=%u/%u stageResources=%u",
           limits.maxDescriptorSetUpdateAfterBindSampledImages,
           limits.maxPerStageDescriptorUpdateAfterBindSampledImages,
           limits.maxDescriptorSetUpdateAfterBindSamplers,
           limits.maxPerStageDescriptorUpdateAfterBindSamplers,
           limits.maxPerStageUpdateAfterBindResources);
    unsigned mask = 0, i = 0;
    for (auto fmt : {VK_FORMAT_BC1_RGBA_UNORM_BLOCK, VK_FORMAT_BC2_UNORM_BLOCK,
                     VK_FORMAT_BC3_UNORM_BLOCK, VK_FORMAT_BC4_UNORM_BLOCK,
                     VK_FORMAT_BC5_UNORM_BLOCK}) {
      VkFormatProperties format{};
      vkGetPhysicalDeviceFormatProperties(gpu, fmt, &format);
      constexpr VkFormatFeatureFlags need =
          VK_FORMAT_FEATURE_SAMPLED_IMAGE_BIT |
          VK_FORMAT_FEATURE_SAMPLED_IMAGE_FILTER_LINEAR_BIT |
          VK_FORMAT_FEATURE_TRANSFER_DST_BIT;
      if ((format.optimalTilingFeatures & need) == need)
        mask |= 1u << i;
      ++i;
    }
    REPORT("BC1-5 mask=0x%x", mask);
    usable = core12 && f.shaderInt64 && address.bufferDeviceAddress &&
             indexing.runtimeDescriptorArray &&
             indexing.descriptorBindingPartiallyBound &&
             indexing.descriptorBindingSampledImageUpdateAfterBind &&
             indexing.descriptorBindingUpdateUnusedWhilePending &&
             f.shaderSampledImageArrayDynamicIndexing &&
             g.limits.maxBoundDescriptorSets >= 4 &&
             limits.maxDescriptorSetUpdateAfterBindSampledImages >= 4176 &&
             limits.maxPerStageDescriptorUpdateAfterBindSampledImages >= 4176 &&
             limits.maxDescriptorSetUpdateAfterBindSamplers >= 512 &&
             limits.maxPerStageDescriptorUpdateAfterBindSamplers >= 512;
    di.pNext = &features;
    di.enabledExtensionCount = extensions.size();
    di.ppEnabledExtensionNames = extensions.data();
  }
};
