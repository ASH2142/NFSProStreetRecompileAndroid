#include "../src/profile.hpp"
using namespace probe;
static_assert(layout(3) == Layout::insufficient);
static_assert(layout(4) == Layout::compact);
static_assert(layout(5) == Layout::standard);
static_assert(layout(8) == Layout::standard);
static_assert(capacity(4176, 512));
static_assert(!capacity(4175, 512));
static_assert(!capacity(4176, 511));
int main() {}
