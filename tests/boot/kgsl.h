#pragma once
// After the kernel recovers from a GPU hang, the next KGSL submit returns
// EPROTO although its commands are queued. Turnip then marks the device lost
// for good. Report such a submit as the success it is.
#include <cerrno>
#include <cstdarg>
#include <cstdint>
#include <cstdio>
#include <cstdlib>
#include <cstring>
#include <elf.h>
#include <link.h>
#include <sys/ioctl.h>
#include <sys/mman.h>
#include <unistd.h>

namespace ru_kgsl {
constexpr unsigned kSubmit = 0xC040094A;  // IOCTL_KGSL_GPU_COMMAND
constexpr unsigned kReadTimestamp = 0xC00C0916;  // CMDSTREAM_READTIMESTAMP_CTXTID
constexpr uint32_t kQueued = 3;
struct Submit {
  uint8_t head[56];
  uint32_t context, timestamp;
};
static_assert(sizeof(Submit) == 64);
struct ReadTimestamp {
  uint32_t context, type, timestamp;
};

inline int submit(int fd, Submit *s) {
  static const bool fake = getenv("RU_FAKE_EPROTO") != nullptr;
  static unsigned submits = 0, recovered = 0;  // Vulkan serializes the queue
  const uint32_t before = s->timestamp;
  int result = ::ioctl(fd, kSubmit, s);
  // Debug check: drop a good answer the way the kernel does, then compare.
  const bool faked = fake && result == 0 && ++submits % 300 == 0;
  const uint32_t expected = s->timestamp;
  if (faked) {
    s->timestamp = before;
    errno = EPROTO;
    result = -1;
  }
  if (result != -1 || errno != EPROTO) return result;
  // The kernel does not copy the new timestamp out on an error.
  ReadTimestamp q{s->context, kQueued, 0};
  if (::ioctl(fd, kReadTimestamp, &q) != 0) {
    fprintf(stderr, "RU GPU recovery failed errno=%d\n", errno);
    errno = EPROTO;
    return -1;
  }
  s->timestamp = q.timestamp;
  ++recovered;
  if (faked)
    fprintf(stderr, "RU GPU fake recovery %u ts=%u %s\n", recovered, q.timestamp,
            q.timestamp == expected ? "ok" : "MISMATCH");
  else
    fprintf(stderr, "RU GPU recovered from a hang (%u) ts=%u\n", recovered, q.timestamp);
  return 0;
}

inline int hook(int fd, int request, ...) {
  va_list args;
  va_start(args, request);
  void *data = va_arg(args, void *);
  va_end(args);
  if (unsigned(request) == kSubmit) return submit(fd, static_cast<Submit *>(data));
  return ::ioctl(fd, request, data);
}

inline int patch(dl_phdr_info *info, size_t, void *done) {
  const ElfW(Dyn) *dyn = nullptr;
  for (int i = 0; i < info->dlpi_phnum; ++i)
    if (info->dlpi_phdr[i].p_type == PT_DYNAMIC)
      dyn = reinterpret_cast<const ElfW(Dyn) *>(info->dlpi_addr + info->dlpi_phdr[i].p_vaddr);
  if (!dyn) return 0;
  const char *strings = nullptr;
  const ElfW(Sym) *symbols = nullptr;
  const ElfW(Rela) *relocs = nullptr;
  size_t bytes = 0, soname = 0;
  for (; dyn->d_tag != DT_NULL; ++dyn) {
    const auto at = info->dlpi_addr + dyn->d_un.d_ptr;
    if (dyn->d_tag == DT_STRTAB) strings = reinterpret_cast<const char *>(at);
    if (dyn->d_tag == DT_SYMTAB) symbols = reinterpret_cast<const ElfW(Sym) *>(at);
    if (dyn->d_tag == DT_JMPREL) relocs = reinterpret_cast<const ElfW(Rela) *>(at);
    if (dyn->d_tag == DT_PLTRELSZ) bytes = dyn->d_un.d_val;
    if (dyn->d_tag == DT_SONAME) soname = dyn->d_un.d_val;
  }
  if (!strings || !symbols || !relocs || !soname) return 0;
  if (strcmp(strings + soname, "vulkan.ad07xx.so")) return 0;  // Turnip's soname
  for (size_t i = 0; i < bytes / sizeof(*relocs); ++i) {
    if (strcmp(strings + symbols[ELF64_R_SYM(relocs[i].r_info)].st_name, "ioctl")) continue;
    const uintptr_t slot = info->dlpi_addr + relocs[i].r_offset;
    const uintptr_t size = getpagesize(), page = slot & ~(size - 1);
    if (mprotect(reinterpret_cast<void *>(page), size, PROT_READ | PROT_WRITE)) return 0;
    __atomic_store_n(reinterpret_cast<void **>(slot), reinterpret_cast<void *>(&hook),
                     __ATOMIC_RELEASE);
    mprotect(reinterpret_cast<void *>(page), size, PROT_READ);
    *static_cast<bool *>(done) = true;
    return 1;
  }
  return 0;
}

inline void install() {
  bool done = false;
  dl_iterate_phdr(patch, &done);
  fprintf(stderr, "RU GPU recovery hook %s\n", done ? "installed" : "NOT installed");
}
}  // namespace ru_kgsl
