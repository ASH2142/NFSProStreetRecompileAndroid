#pragma once
#include <vulkan/vulkan.h>
#include <vector>
#include <cstdio>
#include <cstring>

namespace probe {
inline bool extensions11(VkPhysicalDevice gpu) {
    uint32_t count = 0;
    if (vkEnumerateDeviceExtensionProperties(gpu, nullptr, &count, nullptr)) return false;
    std::vector<VkExtensionProperties> extensions(count);
    if (vkEnumerateDeviceExtensionProperties(gpu, nullptr, &count, extensions.data())) return false;
    auto has = [&](const char* name) {
        for (const auto& e : extensions)
            if (!std::strcmp(e.extensionName, name)) return true;
        return false;
    };
    const char* indexing = VK_EXT_DESCRIPTOR_INDEXING_EXTENSION_NAME;
    const bool indexed = has(indexing);
    std::printf("VK_EXT_descriptor_indexing=%d VK_KHR_buffer_device_address=%d VK_KHR_swapchain=%d\n",
        indexed, has(VK_KHR_BUFFER_DEVICE_ADDRESS_EXTENSION_NAME), has(VK_KHR_SWAPCHAIN_EXTENSION_NAME));
    VkPhysicalDeviceDescriptorIndexingFeatures flags{};
    flags.sType = VK_STRUCTURE_TYPE_PHYSICAL_DEVICE_DESCRIPTOR_INDEXING_FEATURES;
    if (indexed) {
        VkPhysicalDeviceFeatures2 features{};
        features.sType = VK_STRUCTURE_TYPE_PHYSICAL_DEVICE_FEATURES_2;
        features.pNext = &flags;
        vkGetPhysicalDeviceFeatures2(gpu, &features);
        std::printf("runtimeDescriptorArray=%u partiallyBound=%u sampledImageUpdateAfterBind=%u updateUnusedWhilePending=%u\n",
            flags.runtimeDescriptorArray, flags.descriptorBindingPartiallyBound,
            flags.descriptorBindingSampledImageUpdateAfterBind, flags.descriptorBindingUpdateUnusedWhilePending);
        VkPhysicalDeviceDescriptorIndexingProperties limits{};
        limits.sType = VK_STRUCTURE_TYPE_PHYSICAL_DEVICE_DESCRIPTOR_INDEXING_PROPERTIES;
        VkPhysicalDeviceProperties2 details{};
        details.sType = VK_STRUCTURE_TYPE_PHYSICAL_DEVICE_PROPERTIES_2;
        details.pNext = &limits;
        vkGetPhysicalDeviceProperties2(gpu, &details);
        std::printf("UpdateAfterBind images(set/stage)=%u/%u samplers(set/stage)=%u/%u stageResources=%u\n",
            limits.maxDescriptorSetUpdateAfterBindSampledImages, limits.maxPerStageDescriptorUpdateAfterBindSampledImages,
            limits.maxDescriptorSetUpdateAfterBindSamplers, limits.maxPerStageDescriptorUpdateAfterBindSamplers,
            limits.maxPerStageUpdateAfterBindResources);
    }
    vkGetPhysicalDeviceQueueFamilyProperties(gpu, &count, nullptr);
    std::vector<VkQueueFamilyProperties> families(count);
    vkGetPhysicalDeviceQueueFamilyProperties(gpu, &count, families.data());
    uint32_t i = 0;
    while (i < count && !(families[i].queueFlags & VK_QUEUE_GRAPHICS_BIT)) ++i;
    if (i == count) return false;
    const float priority = 1.f;
    VkDeviceQueueCreateInfo queue{};
    queue.sType = VK_STRUCTURE_TYPE_DEVICE_QUEUE_CREATE_INFO;
    queue.queueCount = 1;
    queue.queueFamilyIndex = i;
    queue.pQueuePriorities = &priority;
    VkDeviceCreateInfo info{};
    info.sType = VK_STRUCTURE_TYPE_DEVICE_CREATE_INFO;
    info.queueCreateInfoCount = 1;
    info.pQueueCreateInfos = &queue;
    if (indexed) {
        info.pNext = &flags;
        info.enabledExtensionCount = 1;
        info.ppEnabledExtensionNames = &indexing;
    }
    VkDevice device{};
    const auto rc = vkCreateDevice(gpu, &info, nullptr, &device);
    std::printf("graphicsQueueFamily=%u vkCreateDevice=%d\n", i, rc);
    if (rc != VK_SUCCESS) return false;
    vkDestroyDevice(device, nullptr);
    return true;
}
}
