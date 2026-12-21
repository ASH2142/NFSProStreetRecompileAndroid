#include <cstring>
#include <rex/ui/presenter.h>
#include <cstdio>
#include <vector>

// Diagnostic readback from successful game presents only, never the clear fallback.
void RuCapture(rex::ui::Presenter* presenter, uint64_t swap) {
  if (swap > 4 && swap % 3) return;
  rex::ui::RawImage image;
  if (!presenter->CaptureGuestOutput(image) || !image.width || !image.height) return;
  unsigned varied=0;
  for (size_t j=4;j+3<image.data.size();j+=64)
    if (memcmp(image.data.data(),image.data.data()+j,3)) ++varied;
  if (varied < 8) {
    if (swap % 30 == 0) fprintf(stderr, "RU uniform %llu rgb=%u,%u,%u\n",
        (unsigned long long) swap, image.data[0], image.data[1], image.data[2]);
    return;
  }
  const uint32_t header[] = {image.width, image.height};
  FILE* file = fopen("frame.tmp","wb");
  if (!file) return;
  fwrite(header, sizeof(header), 1, file);
  for (unsigned y=0;y<image.height;++y)
    fwrite(image.data.data()+image.stride*y, 4, image.width, file);
  bool complete = !ferror(file);
  if (!fclose(file) && complete && !rename("frame.tmp","frame.rgba")) {
    fprintf(stderr,"RU captured %llu %ux%u\n",(unsigned long long) swap,image.width,image.height);
  }
}
