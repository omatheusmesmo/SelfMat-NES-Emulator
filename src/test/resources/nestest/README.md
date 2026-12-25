# nestest fixtures

Third-party CPU test fixtures used by `NestestTest`. They are not part of this project's source code.

| File | What it is |
|---|---|
| `nestest.nes` | CPU test ROM by Kevin Horton (v1.00, 2004). Mapper 0, 16 KB PRG, 8 KB CHR. |
| `nestest.log` | Reference execution trace of a known-good CPU, one line per instruction, run in automation mode (PC starts at `$C000`). 8991 lines. |
| `nestest.txt` | The author's documentation, including the failure code table for bytes `$02` and `$03`. |

Obtained from the public mirror `christopherpow/nes-test-roms` (directory `other/`). The test ROM is documented on the nesdev wiki page "Emulator tests". The files carry no explicit license text from the author.

All 8991 log lines are compared. Unofficial opcodes start at line 5004.
