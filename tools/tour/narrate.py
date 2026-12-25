#!/usr/bin/env python3
"""narrate.py <work folder> : speaks the lines of narration.txt with Kokoro, and writes how long each one takes.

Only the lines that changed since the last time are spoken again.
"""
import os
import sys
from pathlib import Path

import numpy as np
import soundfile

VOICE = 'am_michael'
# How to write a name so that the voice says it well.
SPOKEN = {'SelfMat NES': 'Self-Mat NES'}
SILENCE = .01


def lines():
    for line in (Path(__file__).parent / 'narration.txt').read_text().splitlines():
        name, text = line.split(': ', 1)
        yield name, text


def trim(samples):
    loud = np.flatnonzero(np.abs(samples) > SILENCE)
    return samples[max(0, loud[0] - 600):loud[-1] + 2400]


def main():
    folder = Path(sys.argv[1]) / 'voice'
    folder.mkdir(parents=True, exist_ok=True)
    kokoro = None
    durations = []
    for name, text in lines():
        sound, spoken = folder / f'{name}.wav', folder / f'{name}.txt'
        if not sound.exists() or not spoken.exists() or spoken.read_text() != text:
            if kokoro is None:
                from kokoro_onnx import Kokoro
                models = Path(os.environ['KOKORO'])
                kokoro = Kokoro(str(models / 'kokoro-v1.0.onnx'), str(models / 'voices-v1.0.bin'))
            said = text
            for written, better in SPOKEN.items():
                said = said.replace(written, better)
            samples, rate = kokoro.create(said, voice=VOICE, speed=1.0, lang='en-us')
            soundfile.write(sound, trim(np.asarray(samples, dtype=np.float32)), rate)
            spoken.write_text(text)
        durations.append(f'{name} {soundfile.info(sound).duration:.3f}\n')
    (folder / 'durations.txt').write_text(''.join(durations))


if __name__ == '__main__':
    main()
