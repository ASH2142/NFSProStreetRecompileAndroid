#include "vulkan11.hpp"
#include "profile.hpp"
#include <vulkan/vulkan.h>
#include <algorithm>
#include <cstdio>
#include <vector>

static bool report(VkPhysicalDevice gpu, uint32_t instanceApi) {
    VkPhysicalDeviceProperties props{};
    vkGetPhysicalDeviceProperties(gpu, &props);
    const auto api = props.apiVersion;
    const auto sets = props.limits.maxBoundDescriptorSets;
    std::printf("\n%s vendor=%04x device=%04x driver=%u Vulkan=%u.%u.%u\n",
        props.deviceName, props.vendorID, props.deviceID, props.driverVersion,
        VK_VERSION_MAJOR(api), VK_VERSION_MINOR(api), VK_VERSION_PATCH(api));
    const auto mode = probe::layout(sets);
    std::printf("maxBoundDescriptorSets=%u layout=%s\n", sets,
        mode == probe::Layout::standard ? "5 sets" :
        mode == probe::Layout::compact ? "4 sets (requires remapping)" : "insufficient");

    VkPhysicalDeviceFeatures core{};
    vkGetPhysicalDeviceFeatures(gpu, &core);
    std::printf("independentBlend=%u shaderInt64=%u shaderSampledImageArrayDynamicIndexing=%u\n",
        core.independentBlend, core.shaderInt64, core.shaderSampledImageArrayDynamicIndexing);
    const VkFormat formats[] = {VK_FORMAT_BC1_RGBA_UNORM_BLOCK, VK_FORMAT_BC2_UNORM_BLOCK,
        VK_FORMAT_BC3_UNORM_BLOCK, VK_FORMAT_BC4_UNORM_BLOCK, VK_FORMAT_BC5_UNORM_BLOCK};
    for (unsigned i = 0; i < 5; ++i) {
        VkFormatProperties format{};
        vkGetPhysicalDeviceFormatProperties(gpu, formats[i], &format);
        const auto flags = format.optimalTilingFeatures;
        std::printf("BC%u sampled=%d linear=%d transferDst=%d\n", i+1,
            !!(flags & VK_FORMAT_FEATURE_SAMPLED_IMAGE_BIT),
            !!(flags & VK_FORMAT_FEATURE_SAMPLED_IMAGE_FILTER_LINEAR_BIT),
            !!(flags & VK_FORMAT_FEATURE_TRANSFER_DST_BIT));
    }
    if (std::min(api, instanceApi) < VK_API_VERSION_1_2) {
        if (api < VK_API_VERSION_1_1) return false;
        return probe::extensions11(gpu);
    }
    VkPhysicalDeviceVulkan12Features v{};
    v.sType = VK_STRUCTURE_TYPE_PHYSICAL_DEVICE_VULKAN_1_2_FEATURES;
    VkPhysicalDeviceFeatures2 features{};
    features.sType = VK_STRUCTURE_TYPE_PHYSICAL_DEVICE_FEATURES_2;
    features.pNext = &v;
    vkGetPhysicalDeviceFeatures2(gpu, &features);
    std::printf("bufferDeviceAddress=%u runtimeDescriptorArray=%u\n"
                "descriptorBindingPartiallyBound=%u descriptorBindingSampledImageUpdateAfterBind=%u\n"
                "descriptorBindingUpdateUnusedWhilePending=%u\n",
        v.bufferDeviceAddress, v.runtimeDescriptorArray, v.descriptorBindingPartiallyBound,
        v.descriptorBindingSampledImageUpdateAfterBind, v.descriptorBindingUpdateUnusedWhilePending);
    VkPhysicalDeviceVulkan12Properties limits{};
    limits.sType = VK_STRUCTURE_TYPE_PHYSICAL_DEVICE_VULKAN_1_2_PROPERTIES;
    VkPhysicalDeviceProperties2 details{};
    details.sType = VK_STRUCTURE_TYPE_PHYSICAL_DEVICE_PROPERTIES_2;
    details.pNext = &limits;
    vkGetPhysicalDeviceProperties2(gpu, &details);
    auto images = std::min(limits.maxDescriptorSetUpdateAfterBindSampledImages,
                           limits.maxPerStageDescriptorUpdateAfterBindSampledImages);
    auto samplers = std::min(limits.maxDescriptorSetUpdateAfterBindSamplers,
                             limits.maxPerStageDescriptorUpdateAfterBindSamplers);
    std::printf("UpdateAfterBind images=%u samplers=%u individual limits=%s\n",
        images, samplers, probe::capacity(images, samplers) ? "sufficient" : "too low");
    return true;
}

int main() {
    uint32_t version = 0;
    if (vkEnumerateInstanceVersion(&version) != VK_SUCCESS || version < VK_API_VERSION_1_1) {
        std::fputs("Vulkan 1.1 loader required\n", stderr);
        return 1;
    }
    VkApplicationInfo app{};
    app.sType = VK_STRUCTURE_TYPE_APPLICATION_INFO;
    app.apiVersion = std::min(version, VK_API_VERSION_1_2);
    VkInstanceCreateInfo info{};
    info.sType = VK_STRUCTURE_TYPE_INSTANCE_CREATE_INFO;
    info.pApplicationInfo = &app;
    VkInstance instance{};
    auto result = vkCreateInstance(&info, nullptr, &instance);
    if (result != VK_SUCCESS) {
        std::fprintf(stderr, "vkCreateInstance failed (%d)\n", result);
        return 1;
    }
    uint32_t count = 0;
    result = vkEnumeratePhysicalDevices(instance, &count, nullptr);
    std::vector<VkPhysicalDevice> devices(count);
    if (result == VK_SUCCESS && count)
        result = vkEnumeratePhysicalDevices(instance, &count, devices.data());
    if (result != VK_SUCCESS || !count) {
        std::fprintf(stderr, "GPU enumeration failed (result=%d, count=%u)\n", result, count);
        vkDestroyInstance(instance, nullptr);
        return 1;
    }
    bool ok = true;
    for (uint32_t i = 0; i < count; ++i) ok = report(devices[i], app.apiVersion) && ok;
    vkDestroyInstance(instance, nullptr);
    return ok ? 0 : 1;
}
