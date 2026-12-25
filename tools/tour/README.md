# The tour of the web page

These scripts record the narrated video of [the web page](https://omatheusmesmo.github.io/selfmat-nes/#tour) again, for example after a menu changes. They are not part of the emulator, and only run on Linux.

```bash
KOKORO=~/kokoro tools/tour/record.sh ~/games
```

It takes about five minutes, three of them at the real speed of the tour: leave the computer alone meanwhile, or some pictures repeat. The result is in `target/tour`: `tour.mp4`, `tour.vtt` with the captions, `tour.webp` with the first picture and `chapters.txt`. Watch it, and then put it in `site`:

```bash
tools/tour/publish.py
```

The video has more than 10 MB, and every version stays in the history of the repository. Commit only the one that you want to publish.

## What it needs

- JDK 25, Maven, SDL3, `ffmpeg` and Chromium.
- `sway`, `grim`, `wtype`, `zenity` or the GTK desktop portal, `gcc` and `wayland-scanner`, to record the file explorer.
- Python with `kokoro-onnx`, `soundfile` and `numpy`, and a folder with `kokoro-v1.0.onnx` and `voices-v1.0.bin`, from the [releases of kokoro-onnx](https://github.com/thewh1teagle/kokoro-onnx/releases).
- A folder with `BladeBuster.nes`, `manhole.nes`, `spritecans.nes` and any other games that can be shown in public. The first one is played, and has to be credited on the page.

`JAVA_HOME`, `PYTHON` and `CHROMIUM` choose other versions of those programs.

## What to change

| To change | Edit |
|---|---|
| What the narrator says | `narration.txt`. The lines that changed are spoken again, and the scenes wait for them |
| What happens on the screen | `Tour.java`, one method for each part |
| The last picture | `end.html` |
| The voice, or how it says a name | `narrate.py` |
| How loud the voice and the game are | `mix.py` |

A new chapter also needs its button in `CHAPTERS`, in `site/index.html`. `publish.py` only updates the times, and stops when the numbers of chapters are different.

## How it works

`Tour` presses the keys of the real interface, without a screen, and `Recorder` takes 30 pictures per second of what it shows. `Speaker` replaces the class with the same name of the emulator, and writes each sample at its moment of the video.

The file explorer belongs to the system, so `explorer.sh` records it apart, in a desktop without a screen and with an empty home folder. `mouse.c` is its mouse. It clicks on fixed places of the dialog of GTK 3, which are in `explorer.sh`. Both parts join while the game library appears, which is the same in the two.
