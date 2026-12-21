#pragma once
#include <cstdint>

namespace probe {
enum class Layout { insufficient, compact, standard };
constexpr Layout layout(uint32_t sets) {
    return sets >= 5 ? Layout::standard :
           sets == 4 ? Layout::compact : Layout::insufficient;
}
constexpr bool capacity(uint32_t images, uint32_t samplers) {
    return images >= 4096 + 16 + 64 && samplers >= 512;
}
}
