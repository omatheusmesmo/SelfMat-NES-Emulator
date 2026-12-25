# SelfMat NES

![Java](https://img.shields.io/badge/Java-25-blue)
![License](https://img.shields.io/badge/License-Apache%202.0-green)

A **Nintendo Entertainment System emulator** written in Java, with an interface of its own drawn on the GPU. It runs on the JVM or as a native executable.

![The library, with the selected game running as its own preview](docs/library.png)

| | |
|---|---|
| ![A game running with the television filter](docs/gameplay.png) | ![Save states, each with a picture of its moment](docs/save-states.png) |
| *Playing with the television filter* | *Save states with a picture of each moment* |
| ![The menu that changes the keys](docs/controls.png) | ![A European demo running at 50 pictures per second](docs/pal.png) |
| *Keys and buttons for each player* | *A European demo at its own 50 pictures per second* |

## ✨ Highlights

- **Library** that plays the selected game as its own preview, from folders, `.nes` and `.fds` files and zip archives.
- **Two players** with keyboard or controllers that connect at any time, remapping and turbo.
- **Save states** with pictures, a last session to continue from, and battery saves shared with other emulators.
- **Light gun** games, aimed with the mouse.
- **Rewind**, fast forward at 2, 4 or 8 times the speed, and frame by frame.
- **Cheats** in Game Genie and raw formats.
- **Eight video filters**: televisions, arcade monitor, scanlines, handheld LCD, smooth upscaling, shapes in relief and sharp pixels.
- **Sound** in stereo, with tones, echo and a switch for each channel.
- **American, Japanese and European** games, each at the speed of its console.
- **Famicom Disk System**, with its sound channel and games that save on the disk.
- **Online play** for two, by address.
- **Debugger** with breakpoints, steps, registers and memory next to the picture.
- **Accurate**: passes the 147 tests of [AccuracyCoin](https://github.com/100thCoin/AccuracyCoin), which compare an emulator with a real console cycle by cycle, and is checked against public test ROMs for the processor, the picture and the sound.

No games are included. Use dumps of cartridges that you own, or the many homebrew games that their authors give away, like the ones in these pictures.

---

## ▶️ Running

On Linux and macOS:

```bash
curl -fsSL https://omatheusmesmo.github.io/selfmat-nes/install.sh | sh
```

On Windows, in PowerShell:

```powershell
irm https://omatheusmesmo.github.io/selfmat-nes/install.ps1 | iex
```

This installs the emulator for your user, without administrator rights: it goes to the applications menu (on Windows, to the desktop too), can open `.nes` and `.fds` files with a double click, and on Linux and macOS also answers to the command `selfmat-nes`. Run it again to update.

To take it out, use the list of installed apps on Windows, and this on Linux and macOS. Games, saves and settings stay where they are. With `--settings` at the end, the settings go too.

```bash
curl -fsSL https://omatheusmesmo.github.io/selfmat-nes/install.sh | sh -s -- --uninstall
```

### Without installing

The [releases](https://github.com/omatheusmesmo/selfmat-nes/releases) have these packages:

| Package | Needs | |
|---|---|---|
| Linux x64 | Nothing else | The system it is developed on |
| Windows x64 | Nothing else | Experimental |
| macOS on Apple silicon | Nothing else | Experimental, and without the video filters |
| `.jar`, for any system | Java 25 and SDL3 | |

[SDL3](https://www.libsdl.org/) draws the window, plays the sound and reads the gamepads. It is included in the packages, which use the one of your system when there is one. For the `.jar`, install it with your package manager, for example `pacman -S sdl3`, `apt install libsdl3-0` or `brew install sdl3`.

*Experimental* means that the package is built and started automatically, but nobody has played with it yet. They are not signed, so Windows and macOS warn about them the first time when they are downloaded with a browser.

```bash
./selfmat-nes path/to/games
java -jar selfmat-nes-emulator-*.jar path/to/games
```

On macOS, the second one needs `-XstartOnFirstThread` after `java`.

To build the `.jar` you need JDK 25 and Maven. `mvn package` leaves it in `target`.

The path is optional and can be a folder or a single game. A folder joins the library and a game starts right away.

The library can have several folders. Press O to add one with the file explorer of the system, or Esc for the menu, where you can also open a single game, remove a folder and look for new games. Files and folders can be dropped on the window too. The folders are remembered in `~/.config/selfmat-nes/settings.properties`.

The library plays the selected game silently as its own preview. Press Enter to play it with sound.

ROMs can stay in their zip archives, one game in each.

Games with a battery keep their progress in a `.sav` file next to the ROM. It holds the raw memory of the cartridge, so saves can be exchanged with other emulators.

### Controls

| Player 1 | Player 2 | Gamepad | In the game |
|---|---|---|---|
| Arrows | W A S D | D-pad or left stick | D-pad |
| X / Z | H / G | Right / bottom button | A / B |
| | | R1 / left button | Turbo A / B |
| Enter / Backspace | Y / T | Start / Back | Start / Select |
| R (hold) | | L2 | Rewind |
| Tab (hold) | | R2 | Fast forward |
| Esc | | Top or guide button | Menu of the game or of the library |

The first gamepad to connect belongs to player 1 and the next one to player 2, and both can come and go while a game runs. If one is unplugged the game pauses. Controllers that SDL does not recognize get a generic layout.

Every button can be changed for each player, and turbo given to the keyboard, under *Controls* in the pause menu. The speed of fast forward (2, 4 or 8 times) is there too.

Games for the Zapper need the light gun in the second port, which *Controls* swaps with the second controller and remembers for each game. The mouse aims and any of its buttons shoots.

| Keyboard | Anywhere |
|---|---|
| P | Pause without a menu, and go on |
| . | Pause, then move one frame each time |
| F5 / F8 | Save / load state |
| C | Next video filter |
| M | Mute |
| F6 | Next side of the disk, in Disk System games |
| F10 | Debugger |
| F12 | Screenshot, saved in the pictures folder |
| F11 | Fullscreen |
| O | Add a folder (library only) |

### Pictures, sound, saves and cheats

**Video filters** decide how the picture is drawn: a television, one with an old composite cable, an arcade monitor, scanlines, a handheld LCD, smooth shapes (upscaling that redraws the edges, in the style of xBR), those same shapes in relief, as if a lamp lit them from the top left, or sharp pixels. The *Screen* menu also changes the shape of the picture, which can stretch to the whole window, sets the margin around it, hides the edges that televisions never showed, and can give every row of the picture the same height, so that no row looks thicker than another.

![The same picture with six of the filters](docs/filters.png)

![Sharp pixels, and the same letters in relief](docs/relief.png)

**Sound** has its own menu. The tone can be the one of the console, a television speaker, a softer one or one with deep bass. Stereo places the two pulse channels apart, echo puts the console in a room or a hall, and each channel can be silenced, for example to listen only to the melody. Everything is off at first, which is the sound of the console.

**Save states** keep a moment of any game. The pause menu shows a picture of each of the five slots, and F5 and F8 save and load the last one used. A game that is closed can be continued from *Last session*. The files are next to the ROM.

**Cheats** are in the pause menu too. They take Game Genie codes (`SXIOPO`) and raw ones, which are an address and a value (`0075:09`), with the expected value in the middle if there is one (`94A7?03:02`). A name may follow the code, and the list is kept in a `.cheats` text file next to the ROM.

### Disk System games

Games of the Famicom Disk System come in `.fds` files. They need the BIOS of the system, which belongs to Nintendo and is not part of this project. Put your copy, named `disksys.rom`, in the folder of the games or in `~/.config/selfmat-nes`. There are also free replacements, such as [fds-compat-bios](https://github.com/gamecenter-wasabi/fds-compat-bios).

When a game asks for the other side, press F6 or choose it under *Disk* in the pause menu. What games write on the disk goes to a file such as `Game.fds.sav` next to the game, and the `.fds` file never changes. Unlike the saves of cartridges, these files cannot be exchanged with other emulators. The side cannot be changed while playing online.

### Playing online

Two players on different computers can share a game. Both open the same ROM. One chooses *Play online*, *Wait for a player* in the pause menu, which shows the addresses of the computer, and the other one writes one of them under *Join a player*. The one who waits is player 1, and both use their usual keys for player 1.

The game continues from where the first player was. The two consoles run on their own and only exchange buttons, so it needs very little from the network, but a slow connection makes the buttons take effect later. When a player opens the menu, the game waits.

- Over the internet, the router of the player who waits must send TCP port 26502 to that computer, or both must be in the same virtual network.
- Cheats, rewind, fast forward, frame by frame, loading states, the light gun and the debugger are off while the game is shared.
- The player who joins plays with the saved game of the other one, so nothing is written to their own `.sav` file. That stays so if they go on alone afterwards, until they open the game again.
- The connection is neither encrypted nor protected by a password. Play with people you know.

### Debugger

F10 stops the game in the middle of what it is doing, and so does *Debugger* in the pause menu. The screen shows the program that the CPU is running, its registers, the memory, the state of the PPU and the colors in use, around a picture that is drawn as the game advances.

![The debugger, stopped at a breakpoint](docs/debugger.png)

| Key | |
|---|---|
| S / N / U | Run one instruction / with its whole subroutine / until the current subroutine returns |
| F | Run until the end of the frame |
| Enter or F10 | Go on with the game |
| Up / Down, B | Choose an instruction, and stop whenever the game gets to it |
| R / W | Stop before the game reads or writes an address |
| X | Remove every breakpoint |
| G, Page Up / Page Down | Show the memory at an address, and scroll through it |

The registers of the PPU and the APU appear as `--` in the memory, because reading them would change the game. Breakpoints do not see the accesses of the stack and of the DMA.

### Native executable

With [GraalVM 25](https://www.graalvm.org/) the emulator can be compiled ahead of time. The result does not need Java, but it still needs SDL3, in the system or next to the executable.

```bash
sdk env install
mvn -Pnative package
./target/selfmat-nes path/to/games
```

`.sdkmanrc` selects the GraalVM version for [SDKMAN](https://sdkman.io/). The build takes a few minutes and about 3 GB of memory. The executable runs on other machines with the same operating system and architecture. To use every instruction of your own processor instead, add `-Dnative.march=native`.

The JIT compiler of the JVM is faster than this executable once warm, because it sees the game running. Profile-guided optimization narrows that gap: the script below plays some games in an instrumented build and uses what it learned in the final one. It needs Oracle GraalVM, which is the one in `.sdkmanrc`.

```bash
tools/build-native-pgo.sh path/to/one.nes path/to/another.nes
```

Every C function called through the Foreign Function & Memory API has its signature listed in `src/main/resources/META-INF/native-image`. After binding a new one, add its signature there, or record it by running the jar with `-agentlib:native-image-agent`.

### Benchmark

| | JVM | Native | Native, profile-guided |
|---|---|---|---|
| Speed, against the console | **5.8 to 7.2 times** | 3.9 to 4.8 times | 4.9 to 5.8 times |
| Launch to the first line of Java | 36 to 40 ms | **3 to 4 ms** | |
| Launch to the first picture | 680 to 700 ms | **76 to 90 ms** | |
| Memory (RSS) with a game running | 176 to 183 MB | 103 to 104 MB | **96 to 98 MB** |
| Size | 0.6 MB, and the Java runtime | 25.4 MB | **14.6 MB** |

The JVM wins in speed once it is warm, and the executable in everything else. Most of the time until its first picture belongs to the graphics driver, which takes 51 to 59 ms to get ready.

Measured on an AMD Ryzen 5 5600GT with its integrated graphics, Linux, Temurin 25.0.5 and Oracle GraalVM 25.0.5.1, while the computer was doing other work, so expect somewhat better numbers on a quiet one. The speed is the best of 12 rounds in two homebrew games, without a window, and changes with the game. The times are medians of 12 launches. To measure the speed on your computer:

```bash
mvn package
java -cp target/classes tools/Benchmark.java path/to/game.nes
```

### Interface

There is no UI toolkit and no JNI: the interface is drawn by Java, which calls SDL3 through the Foreign Function & Memory API. The video filters are shaders that run on the GPU, and the emulator shows a plain picture where SDL has no GPU renderer.

The [web page](site) runs those same shaders in the browser. `tools/build-site.sh` puts it together in `target/site`.

The font atlas and the compiled shaders are committed under `src/main/resources/ui`. After changing the font or `tools/shaders`, rebuild them with `tools/build-ui-assets.py`, which needs Pillow and `glslc`. The font is [Recursive](https://www.recursive.design/), under the SIL Open Font License.

### What works

- **CPU**: every 6502 opcode, official or not, except the ones that stop a real console. It uses the bus in every cycle, as the hardware does, and the two DMA units take exact cycles from it, with the side effects that games had to work around.
- **PPU**: background with per-pixel scrolling, 8x8 and 8x16 sprites, sprite 0 hit and mid-frame effects.
- **APU**: both pulse channels, triangle, noise and DMC.
- **Mappers**, by the maker of the board:

| Boards | Mappers |
|---|---|
| Nintendo | 0 (NROM), 1 (MMC1), 4 (MMC3), 5 (MMC5), 9 (MMC2), 10 (MMC4), 118 (TxSROM), 119 (TQROM), 206 (DxROM) |
| Standard logic | 2 (UxROM), 3 (CNROM), 7 (AxROM), 34 (BNROM and NINA-001), 66 (GxROM), 94, 180, 185 |
| Konami | 21, 22, 23 and 25 (VRC2 and VRC4), 24 and 26 (VRC6), 73 (VRC3), 75 (VRC1), 85 (VRC7, with its FM sound) |
| Namco | 19 (Namco 163, with its sound), 76, 88, 95, 154, 210 |
| Sunsoft | 67, 68, 69 (FME-7), 89, 93, 184 |
| Taito | 33, 48, 80, 82, 207 |
| Irem | 32, 65, 97 |
| Jaleco | 18, 72, 78, 86, 87, 92, 101, 140 |
| Bandai | 16, 70, 152, 153, 159 |
| Tengen | 64 (RAMBO-1) |
| Without license | 11 (Color Dreams), 38, 71 and 232 (Camerica), 79, 113, 146 |
| Homebrew | 28 (Action 53), 30 (UNROM 512, without its own saves) |

- **Consoles**: NTSC, PAL and Dendy. The header of the ROM or a tag in its name, such as `(Europe)`, decides which one to use, and the pause menu changes it for that game.
- **ROM formats**: iNES and NES 2.0, which also tells the size of the memories and the exact board.
- **Cartridge sound**: the extra channels of the VRC6, the VRC7, the Namco 163, the Sunsoft 5B and the MMC5.

The boards are checked with [Holy Mapperel](https://github.com/pinobatch/holy-mapperel) by Damian Yerrick, whose test cartridges are in `src/test/resources` under the zlib license. It covers mappers 0 to 4, 7, 9 to 11, 28, 34, 66, 69, 78, 118 and 180. The others are checked against their documentation, with tests of each register.

### Known limitations

- The unofficial opcodes that halt the processor stop the emulation with an error message.

---

## 🎓 Emulation and Computer Science

In addition to being a tribute to classic video games, this project demonstrates how fundamental Computer Science concepts can be applied to build complex and functional systems.

Developing an NES emulator in Java is a challenging task that requires mastering fundamental Computer Science concepts. This project highlights the importance of understanding and applying key areas such as:

### 1. **Computer Architecture**
   - Detailed understanding of how a CPU operates, including instruction cycles, registers, and addressing modes.
   - Simulation of hierarchical memory systems (RAM, ROM, VRAM, etc.), essential for replicating the NES's behavior.

### 2. **Low-Level Programming**
   - Direct manipulation of bits and bytes to implement CPU operations and mappers.
   - Interpretation of `.nes` files in binary and hexadecimal formats, closely mirroring the original hardware's logic.

### 3. **Concurrency and Synchronization**
   - Coordination between independent components, such as the CPU, PPU, and APU, which run in parallel and must be synchronized for games to function correctly.

### 4. **Hardware Emulation**
   - Detailed recreation of components like the PPU, responsible for graphics, and the APU, responsible for audio.
   - Implementation of mappers, necessary to handle different memory layouts and support variations in game cartridges.

### 5. **Software Development**
   - Application of best practices, such as modularization, testing, and documentation, to manage highly complex systems.
   - Use of optimized algorithms and data structures to ensure the emulator performs efficiently.

### 6. **Mastering Java**
   - Advanced use of Java to create robust systems, including binary file manipulation, object-oriented programming, and real-time component integration.

---

## 🛠️ Technologies Used

- **Language**: Java 25 (LTS)
- **Tools**: Maven (dependency management), Git (version control)
- **Libraries**: SDL3, through the Foreign Function & Memory API of Java
- **Shaders**: GLSL, compiled to SPIR-V
- **Native executable**: GraalVM Native Image

---

## 📚 Resources and References

- [iNES Format Documentation](https://www.nesdev.org/wiki/INES)
- [6502 CPU Manual](https://www.nesdev.org/wiki/6502)
- [Nesdev Wiki](https://www.nesdev.org/wiki/Main_Page) - An excellent resource for understanding NES hardware.

---

## 📄 License

Copyright 2025 Matheus Oliveira

Licensed under the [Apache License, Version 2.0](LICENSE). The works of other people in it are in the [third-party notices](THIRD-PARTY-NOTICES.md).

Two bundled items belong to other people and keep their own terms:

- The interface text uses the [Recursive](https://github.com/arrowtype/recursive) font, under the [SIL Open Font License 1.1](src/main/resources/ui/recursive-OFL.txt).
- The `nestest` ROM and its log, used only by the tests, are by Kevin Horton. See [their notes](src/test/resources/nestest/README.md).

The pictures show Blade Buster by HLC Project and other homebrew, which belong to their authors. Nintendo Entertainment System is a trademark of Nintendo, which has no relation with this project.

---

## ✉️ Contact

If you’d like to discuss or contribute to the project, feel free to reach out:

- **Name**: Matheus Oliveira
- **Email**: matheus.6148@gmail.com
- **GitHub**: [omatheusmesmo](https://github.com/omatheusmesmo)
- **LinkedIn**: [Matheus Oliveira](https://www.linkedin.com/in/omatheusmesmo/)

---

I hope this README inspires you to explore the fundamentals of Computer Science and understand how complex systems can be faithfully recreated in software. 🚀
