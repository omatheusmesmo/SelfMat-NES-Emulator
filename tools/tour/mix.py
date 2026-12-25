#!/usr/bin/env python3
"""mix.py <work folder> : joins the sound of the game and the narrator in mix.wav, and writes the captions in tour.vtt."""
import re
import subprocess
import sys
from pathlib import Path

import numpy as np
import soundfile

from narrate import lines

RATE = 44_100
VOICE_DB, GAME_DB = -18, -21
# How much lower the game is while the narrator speaks.
DUCK_DB = -13
LOUDNESS = -14
FADE_OUT = 1.6


def gain(db):
    return 10 ** (db / 20)


def loudness_of(samples):
    return np.sqrt(np.mean(samples[np.abs(samples) > .003] ** 2))


def read_voice(file):
    command = ['ffmpeg', '-v', 'error', '-i', file, '-ar', str(RATE), '-f', 'f32le', '-']
    return np.frombuffer(subprocess.run(command, capture_output=True, check=True).stdout, np.float32)


def stamp(seconds):
    return f'{int(seconds // 60):02d}:{seconds % 60:06.3f}'


def captions(spans, texts):
    """Each sentence gets a part of the time of its line, by its length."""
    yield 'WEBVTT\n'
    for start, end, name in spans:
        sentences = re.split(r'(?<=[.?]) ', texts[name])
        per_letter = (end - start) / sum(map(len, sentences))
        for sentence in sentences:
            stop = start + len(sentence) * per_letter
            yield f'\n{stamp(start)} --> {stamp(stop)}\n{sentence}\n'
            start = stop


def main():
    folder = Path(sys.argv[1])
    game = np.fromfile(folder / 'tour.pcm', dtype='<i2').reshape(-1, 2).astype(np.float32) / 32768
    voice, talking, spans = np.zeros(len(game), np.float32), np.zeros(len(game), np.float32), []
    for cue in (folder / 'cues.txt').read_text().splitlines():
        time, name = cue.split(' ')
        start, samples = int(float(time) * RATE), read_voice(folder / 'voice' / f'{name}.wav')
        voice[start:start + len(samples)] += samples[:len(voice) - start]
        margin = int(.12 * RATE)
        talking[max(0, start - margin):start + len(samples) + margin] = 1
        spans.append((float(time), float(time) + len(samples) / RATE, name))
    smooth = int(.18 * RATE)
    talking = np.convolve(talking, np.ones(smooth) / smooth, 'same').astype(np.float32)

    voice *= gain(VOICE_DB) / loudness_of(voice)
    game *= gain(GAME_DB) / loudness_of(game) * gain(DUCK_DB * talking)[:, None]
    ending = int(FADE_OUT * RATE)
    game[-ending:] *= np.linspace(1, 0, ending, dtype=np.float32)[:, None]
    mix = game + voice[:, None]

    file = folder / 'mix.wav'
    soundfile.write(file, mix, RATE, subtype='FLOAT')
    report = subprocess.run(['ffmpeg', '-i', file, '-af', 'ebur128', '-f', 'null', '-'], capture_output=True, text=True).stderr
    measured = float(re.findall(r'I:\s+(-?[\d.]+) LUFS', report)[-1])
    soundfile.write(file, mix * gain(LOUDNESS - measured), RATE, subtype='FLOAT')
    (folder / 'tour.vtt').write_text(''.join(captions(spans, dict(lines()))))


if __name__ == '__main__':
    main()
