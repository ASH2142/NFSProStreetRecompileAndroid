"""Keep sound whole on outputs that ask for it in bursts, such as Bluetooth.

SDL's AAudio backend holds two ready buffers (40 ms). An A2DP output takes about 100 ms at
once, so most of each burst was silence. The backend now adds a ready buffer whenever the
device runs short and starts again from two when the output changes. The game's own reserve
follows it, so speakers keep their short delay and headphones may be connected at any time.
"""
from pathlib import Path

sdk = Path("build/mw-android/nativo/sdk")
MARK = "ProStreet port:"


def swap(text, pairs):
    for old, new in pairs:
        assert text.count(old) == 1, (text.count(old), old)
        text = text.replace(old, new)
    return text


AAUDIO = [
    (
        "    SDL_AtomicInt error_callback_triggered;\n};",
        """    SDL_AtomicInt error_callback_triggered;
    // ProStreet port: ready buffers grow when the device asks for more than there is.
    SDL_AtomicInt ready_buffers;
    int reported_buffers;
    size_t asked_bytes;
};""",
    ),
    (
        """            SDL_memset(&output[size], device->silence_value, (callback_bytes - size));
        }
""",
        """            SDL_memset(&output[size], device->silence_value, (callback_bytes - size));
            // The first quarter of a second only fills the track.
            const int ready = SDL_GetAtomicInt(&hidden->ready_buffers);
            if (ready < hidden->num_buffers - 1 && hidden->asked_bytes >= (size_t)device->spec.freq / 4 * framesize) {
                SDL_SetAtomicInt(&hidden->ready_buffers, ready + 1);
                SDL_SignalSemaphore(hidden->semaphore);
            }
        }
        hidden->asked_bytes += callback_bytes;
""",
    ),
    (
        """    if (!BuildAAudioStream(device)) {
        return false;  // oh well, we tried.
    }
""",
        """    // Bluetooth may need a moment before the new output opens.
    for (int attempt = 0; !BuildAAudioStream(device); ++attempt) {
        if (hidden->stream) {
            ctx.AAudioStream_close(hidden->stream);
            hidden->stream = NULL;
        }
        SDL_aligned_free(hidden->mixbuf);
        hidden->mixbuf = NULL;
        if (hidden->semaphore) {
            SDL_DestroySemaphore(hidden->semaphore);
            hidden->semaphore = NULL;
        }
        if (attempt == 10 || SDL_GetAtomicInt(&device->shutdown)) {
            return false;  // oh well, we tried.
        }
        SDL_Delay(100);
    }
""",
    ),
    (
        """        hidden->processed_bytes += buflen;
    }
    return true;
}

static int AAUDIO_RecordDevice""",
        """        hidden->processed_bytes += buflen;
    }
    const int ready = SDL_GetAtomicInt(&hidden->ready_buffers);
    if (ready != hidden->reported_buffers) {
        hidden->reported_buffers = ready;
        SDL_SetNumberProperty(SDL_GetGlobalProperties(), "prostreet.audio.ready_buffers", ready);
    }
    return true;
}

static int AAUDIO_RecordDevice""",
    ),
    (
        """    // Allocate a triple buffered mixing buffer
    // Two buffers can be in the process of being filled while the third is being read
    hidden->num_buffers = 3;
""",
        """    // Two buffers are ready at first; playback may grow to fifteen.
    hidden->num_buffers = recording ? 3 : 16;
    SDL_SetAtomicInt(&hidden->ready_buffers, 2);
    hidden->asked_bytes = 0;
""",
    ),
    (
        "SDL_CreateSemaphore(recording ? 0 : hidden->num_buffers - 1)",
        "SDL_CreateSemaphore(recording ? 0 : 2)",
    ),
]

DRIVER = [
    (
        "void SDLAudioDriver::Bomba() {\n",
        """// ProStreet port: 32 packets of 256 samples at most, enough for a Bluetooth burst.
static size_t Reserva(int64_t listos) {
  const int64_t base = REXCVAR_GET(audio_sdl_bomba_cola);
  return size_t(listos <= 2 ? base : std::max(base, std::min<int64_t>(32, listos * 15 / 4 + 8)));
}

void SDLAudioDriver::Bomba() {
  int64_t listos = 2;
""",
    ),
    (
        "    size_t en_cola;\n    {\n      std::unique_lock<std::mutex> guard(frames_mutex_);\n      en_cola",
        """    const int64_t ahora_listos =
        SDL_GetNumberProperty(SDL_GetGlobalProperties(), "prostreet.audio.ready_buffers", 2);
    if (ahora_listos != listos) {
      listos = ahora_listos;
      REXAPU_INFO("audio: SDL {} buffers, reserva {} tramas", listos, Reserva(listos));
    }
    const size_t reserva = Reserva(listos);
    size_t en_cola;
    {
      std::unique_lock<std::mutex> guard(frames_mutex_);
      en_cola""",
    ),
    ("    if (en_cola < size_t(REXCVAR_GET(audio_sdl_bomba_cola))) {", "    if (en_cola < reserva) {"),
]


def main():
    for name, pairs in (
        ("thirdparty/sdl3/src/audio/aaudio/SDL_aaudio.c", AAUDIO),
        ("src/audio/sdl/sdl_audio_driver.cpp", DRIVER),
    ):
        path = sdk / name
        text = path.read_text()
        if MARK not in text:
            path.write_text(swap(text, pairs))


if __name__ == "__main__":
    main()
