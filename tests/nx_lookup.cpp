#include "nfsmw_shader_library.h"
#include <fstream>
#include <iostream>
using namespace nfsmw::native;
int main() {
  BibliotecaShaders original, compact;
  original.Cargar("private/711A72AA/shaders/nfsps_shaders.nfsp");
  compact.Cargar("private/711A72AA/shaders/ru-compact.nfsp");
  std::ifstream bin("game/NFSPS/NFS/00GLOBAL.BIN", std::ios::binary);
  std::ifstream q("build/ru-queries.bin", std::ios::binary);
  unsigned count = 0, nx = 0, ru = 0;
  uint32_t row[2];
  while (q.read((char *)row, sizeof row)) {
    if (row[1] > 65536)
      return 2;
    std::vector<uint8_t> data(row[1]);
    if (!bin.seekg(row[0]).read((char *)data.data(), data.size()))
      return 3;
    ++count;
    nx += original.Buscar(data) != nullptr;
    ru += compact.Buscar(data) != nullptr;
  }
  std::cout << "records=" << count << " original=" << nx << " compact=" << ru
            << "\n";
  return !(count == 510 && nx == 0 && ru == 504);
}
