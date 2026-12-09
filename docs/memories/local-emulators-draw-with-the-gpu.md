# Local emulators draw with the GPU, CI's with software

Measured 2026-12-09 on the Windows development machine (an NVIDIA laptop GPU beside the processor's
own), emulator 37.3.10, one API 37 AVD running `MonitorPlaybackTest` headless (`-no-window`) six
times, the two modes interleaved while other emulators ran:

| `-gpu`                 | Emulator CPU per run       | Wall time per run    |
| ---------------------- | -------------------------- | -------------------- |
| `swiftshader_indirect` | 517 CPU-s (502–540)        | 78.9 s (74.8–85.9)   |
| `host`                 | 169 CPU-s (143–192)        | 67.1 s (60.9–74.6)   |

All six passed. SurfaceFlinger's GLES line named the NVIDIA GPU in host mode and SwiftShader in
the other, so the mode asked for was the one used. The headless binary picks the discrete GPU by
itself (it exports `NvOptimusEnablement`). An idle home screen cost the same either way: the saving
is in drawing frames.

So:

- **Local emulators run with `-gpu host`**, which frees about two thirds of their CPU on a screen
  test.
- **Software rendering is for matching CI**, whose runners have no GPU, and for testing a slow
  device on purpose. Ask for it as `-gpu swiftshader`: `swiftshader_indirect`, `swangle_indirect`
  and `guest` are deprecated since emulator 36.4.9 (developer.android.com/studio/run/emulator-acceleration,
  read 2026-12-09), and the emulator's log showed `swiftshader_indirect` picking the same renderer.
- Not tried: many host-mode emulators sharing the GPU's memory at once, and which renderer Gradle's
  managed devices (`-gpu auto-no-window`) pick.
