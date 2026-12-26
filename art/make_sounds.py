#!/usr/bin/env python3
"""Synthétise les boucles sonores des machines (OGG Vorbis, mono).

Une boucle doit se refermer sans « clic ». Tout est donc périodique sur sa durée T :
  - les sons purs ont des fréquences multiples de 1/T ;
  - le bruit est fabriqué dans le domaine fréquentiel (module choisi, phase au hasard), puis ramené
    dans le temps par une transformée de Fourier inverse, dont le résultat est périodique ;
  - les chocs (rouleaux, crans, bulles) sont posés sur un cercle : la fin de l'un déborde au début.

Minecraft n'atténue avec la distance que les sons mono : un son stéréo s'entendrait partout.

Usage : python3 art/make_sounds.py [nom…]     (il faut numpy et ffmpeg)
"""
import subprocess
import sys

import numpy as np

from common import ASSETS_DIR

RATE_HZ = 44_100
SOUNDS_DIR = ASSETS_DIR / "sounds/machine"
# Niveau efficace commun, en dB sous le maximum : le volume de chaque machine se règle dans le jeu.
LEVEL_DB = -20.0
PEAK_LIMIT = 0.89


class Loop:
    """Une boucle de `seconds` secondes, que l'on remplit couche par couche."""

    def __init__(self, name, seconds):
        self.rng = np.random.default_rng(sum(ord(c) * 31 ** i for i, c in enumerate(name)) % 2 ** 32)
        self.seconds = seconds
        self.count = int(seconds * RATE_HZ)
        self.time = np.arange(self.count) / RATE_HZ
        self.signal = np.zeros(self.count)

    def snap(self, hz):
        """La fréquence la plus proche qui fait un nombre entier de périodes dans la boucle."""
        return max(1, round(hz * self.seconds)) / self.seconds

    def wave(self, hz, depth=0.0, phase=0.0):
        """Modulation lente entre 1 - depth et 1."""
        return 1 - depth * (0.5 + 0.5 * np.cos(2 * np.pi * self.snap(hz) * self.time + phase))

    def tone(self, hz, level, harmonics=(1.0,), wobble_hz=0.0, wobble=0.0, envelope=1.0):
        """Son pur et ses harmoniques. `wobble` : écart de phase, en radians, d'un moteur irrégulier."""
        base = 2 * np.pi * self.snap(hz) * self.time
        if wobble:
            base = base + wobble * np.sin(2 * np.pi * self.snap(wobble_hz) * self.time)
        for rank, weight in enumerate(harmonics, start=1):
            if weight:
                self.signal += level * weight * envelope * np.sin(rank * base + self.rng.uniform(0, 2 * np.pi))
        return self

    def band(self, low_hz, high_hz, slope=0.0):
        """Bruit périodique entre deux fréquences, d'écart type 1. `slope` : pente en puissance de f."""
        hz = np.fft.rfftfreq(self.count, 1 / RATE_HZ)
        with np.errstate(divide="ignore"):
            shape = np.where(hz > 0, np.maximum(hz, 1.0) ** slope, 0.0)
        # Flancs doux (ordre 4) : une coupure nette sonnerait comme un sifflement.
        shape /= np.sqrt(1 + (low_hz / np.maximum(hz, 1e-3)) ** 8) * np.sqrt(1 + (hz / high_hz) ** 8)
        spectrum = shape * np.exp(1j * self.rng.uniform(0, 2 * np.pi, len(hz)))
        noise = np.fft.irfft(spectrum, self.count)
        return noise / noise.std()

    def noise(self, low_hz, high_hz, level, slope=0.0, envelope=1.0):
        self.signal += level * envelope * self.band(low_hz, high_hz, slope)
        return self

    def hit(self, at_s, level, hz, decay_s, noise=0.0, slide=0.0):
        """Un choc : son amorti, plus un peu de bruit. `slide` : montée de la fréquence, en Hz par seconde."""
        length = min(self.count, int(8 * decay_s * RATE_HZ))
        t = np.arange(length) / RATE_HZ
        attack = np.minimum(1, t / 0.0015)
        shape = attack * np.exp(-t / decay_s)
        body = np.sin(2 * np.pi * (hz * t + slide * t * t / 2))
        if noise:
            body = (1 - noise) * body + noise * self.rng.normal(0, 0.6, length)
        where = (int(at_s * RATE_HZ) + np.arange(length)) % self.count
        self.signal[where] += level * shape * body
        return self

    def gates(self, spans, edge_s=0.02):
        """Enveloppe qui vaut 1 pendant chaque intervalle (début, fin) et 0 ailleurs, à bords arrondis."""
        shape = np.zeros(self.count)
        for start, end in spans:
            rise = np.clip((self.time - start) / edge_s, 0, 1)
            fall = np.clip((end - self.time) / edge_s, 0, 1)
            shape = np.maximum(shape, np.minimum(rise, fall))
        return 0.5 - 0.5 * np.cos(np.pi * shape)

    def write(self, path):
        signal = self.signal - self.signal.mean()
        signal *= 10 ** (LEVEL_DB / 20) / np.sqrt((signal ** 2).mean())
        # Écrêtage doux : les chocs gardent leur attaque sans dépasser l'échelle.
        signal = PEAK_LIMIT * np.tanh(signal / PEAK_LIMIT)
        path.parent.mkdir(parents=True, exist_ok=True)
        subprocess.run(["ffmpeg", "-v", "error", "-y", "-f", "f32le", "-ar", str(RATE_HZ), "-ac", "1", "-i", "-",
                        "-map_metadata", "-1", "-fflags", "+bitexact", "-flags:a", "+bitexact",
                        "-c:a", "libvorbis", "-q:a", "3", str(path)],
                       input=signal.astype("<f4").tobytes(), check=True)


# ---- Une recette par son -----------------------------------------------------------------------------------

def fan(s):
    """Ventilateur : souffle grave, et le passage des pales (7 pales à 24 tr/s)."""
    s.noise(90, 1_400, 1.0, slope=-0.6, envelope=s.wave(0.7, 0.12))
    s.noise(1_400, 5_000, 0.12, slope=-0.5)
    s.tone(168, 0.22, (1, 0.35, 0.12), wobble_hz=0.7, wobble=0.8)
    s.tone(50, 0.16)


def conveyor(s):
    """Tapis : moteur réducteur feutré, et des rouleaux qui passent sans être parfaitement réguliers."""
    s.tone(100, 0.30, (1, 0.4, 0.2, 0.1), wobble_hz=1.0, wobble=0.6)
    s.noise(120, 900, 0.5, slope=-0.7, envelope=s.wave(4.0, 0.35))
    for i in range(int(8 * s.seconds)):
        s.hit((i + s.rng.uniform(-0.12, 0.12)) / 8 % s.seconds, s.rng.uniform(0.5, 1.0),
              s.rng.uniform(210, 260), 0.018, noise=0.45)


def spindle(s):
    """Broche rapide (perceuse) : sifflement à 400 Hz et ses harmoniques, avec les descentes dans la plaque."""
    drilling = s.gates([(0.25 + 0.75 * i, 0.62 + 0.75 * i) for i in range(int(s.seconds / 0.75))], 0.05)
    s.tone(400, 0.40, (1, 0.5, 0.35, 0.2, 0.1), wobble_hz=1.3, wobble=0.5, envelope=1 - 0.25 * drilling)
    s.tone(50, 0.22, (1, 0.5))
    s.noise(1_800, 6_500, 0.50, envelope=drilling)
    s.noise(200, 1_200, 0.35, slope=-0.4)


def saw(s):
    """Scie à fil : frottement continu qui va et vient, sous un filet d'eau."""
    stroke = s.wave(1.0, 0.65)
    s.noise(700, 3_600, 0.9, slope=-0.3, envelope=stroke)
    s.noise(4_000, 9_000, 0.18)
    s.tone(120, 0.35, (1, 0.6, 0.3, 0.2), wobble_hz=1.0, wobble=1.5)


def arc(s):
    """Arc électrique : ronflement à 100 Hz (deux allumages par période du secteur) et crépitement."""
    burning = np.abs(np.sin(2 * np.pi * s.snap(50) * s.time)) ** 3
    flicker = 0.7 + 0.3 * np.clip(s.band(0.5, 14), -1.5, 1.5)
    s.noise(300, 5_500, 1.5, slope=-0.4, envelope=burning * flicker)
    s.tone(100, 0.55, (1, 0.7, 0.45, 0.35, 0.2, 0.15), envelope=flicker)
    for _ in range(int(11 * s.seconds)):
        s.hit(s.rng.uniform(0, s.seconds), s.rng.uniform(0.8, 2.6), s.rng.uniform(1_200, 3_000), 0.004, noise=0.8)


def heater(s):
    """Four : bourdonnement des résistances à 100 Hz et air chaud, très grave."""
    s.tone(100, 0.50, (1, 0.35, 0.15, 0.06), wobble_hz=0.5, wobble=0.3)
    s.tone(50, 0.30)
    s.noise(60, 480, 0.9, slope=-0.5, envelope=s.wave(0.5, 0.2))


def bubbles(s):
    """Bain de gravure : des bulles dont la note monte (une bulle qui remonte rétrécit) et le jet de la pompe."""
    s.noise(350, 2_600, 0.30, slope=-0.6, envelope=s.wave(1.0, 0.3))
    s.tone(50, 0.14, (1, 0.6, 0.3))
    for _ in range(int(17 * s.seconds)):
        hz = s.rng.uniform(320, 1_150)
        s.hit(s.rng.uniform(0, s.seconds), s.rng.uniform(0.3, 1.1), hz, 0.022, slide=hz * 5)


def solder(s):
    """Poste de soudure : la panne qui grésille, par à-coups."""
    touching = s.gates([(0.2, 1.0), (1.45, 1.85), (2.2, 3.3)], 0.08)
    s.noise(2_800, 9_500, 0.8, envelope=touching * (0.75 + 0.25 * np.clip(s.band(6, 40), -1.5, 1.5)))
    s.noise(150, 900, 0.25, slope=-0.5)
    s.tone(100, 0.10, (1, 0.5))


def placer(s):
    """Pose de composants : quatre coups par seconde, la tête file puis le composant se pose."""
    s.tone(100, 0.12, (1, 0.5, 0.25))
    s.noise(150, 1_000, 0.22, slope=-0.5)
    moves = [(0.25 * i + 0.02, 0.25 * i + 0.13) for i in range(int(4 * s.seconds))]
    for i, (start, end) in enumerate(moves):
        travel = s.gates([(start, end)], 0.02)
        s.tone((620, 780, 560, 700)[i % 4], 0.45, (1, 0.45, 0.2), envelope=travel)
        s.hit(end + 0.03, 1.5, 320, 0.010, noise=0.55)
        s.hit(end + 0.06, 0.5, 1_900, 0.004, noise=0.7)


def exposure(s):
    """Lithographie : la table avance d'un champ, s'arrête, l'obturateur claque et la lampe bourdonne."""
    s.noise(110, 1_100, 0.35, slope=-0.6)
    s.tone(100, 0.12, (1, 0.4))
    for i in range(int(s.seconds)):
        s.tone(440, 0.40, (1, 0.4, 0.25), envelope=s.gates([(i + 0.05, i + 0.30)], 0.07))
        s.hit(i + 0.40, 1.3, 900, 0.006, noise=0.6)
        s.tone(200, 0.35, (1, 0.6, 0.4, 0.2), envelope=s.gates([(i + 0.41, i + 0.80)], 0.01))
        s.hit(i + 0.81, 1.0, 700, 0.006, noise=0.6)


def winder(s):
    """Bobineuse : moteur à 25 tr/s, et le guide-fil qui balaie de gauche à droite."""
    sweep = s.wave(1.0, 0.5)
    s.tone(75, 0.45, (1, 0.7, 0.5, 0.3, 0.2, 0.1), wobble_hz=1.0, wobble=2.0)
    s.noise(900, 3_800, 0.30, slope=-0.3, envelope=sweep)
    for i in range(int(25 * s.seconds)):
        s.hit(i / 25, 0.35 + 0.15 * (i % 2), 480, 0.006, noise=0.5)


def pump(s):
    """Pompe à vide à palettes : coups sourds à 12 Hz et ronflement du moteur."""
    s.tone(50, 0.40, (1, 0.8, 0.3, 0.2))
    s.noise(90, 700, 0.40, slope=-0.5)
    for i in range(int(12 * s.seconds)):
        s.hit(i / 12, 1.4 if i % 2 else 1.1, 92, 0.022, noise=0.25)


def arm(s):
    """Bras robotisé : deux servomoteurs, dont la note suit la vitesse des articulations."""
    s.tone(310, 0.40, (1, 0.5, 0.3, 0.15), wobble_hz=0.5, wobble=45.0, envelope=s.wave(1.0, 0.5))
    s.tone(470, 0.25, (1, 0.4, 0.2), wobble_hz=1.0, wobble=30.0, envelope=s.wave(0.5, 0.7, 1.5))
    s.noise(250, 2_200, 0.18, slope=-0.4)


def hoist(s):
    """Chariot de plafond : roulement sur le rail, joints réguliers et moteur électrique."""
    s.tone(180, 0.30, (1, 0.5, 0.35, 0.15), wobble_hz=0.5, wobble=1.0)
    s.noise(140, 1_500, 0.75, slope=-0.5, envelope=s.wave(2.0, 0.25))
    for i in range(int(2 * s.seconds)):
        s.hit(i / 2, 1.3, 260, 0.020, noise=0.4)
        s.hit(i / 2 + 0.09, 0.9, 240, 0.018, noise=0.4)


# Durées : assez longues pour ne pas lasser, et multiples du rythme de chaque machine.
RECIPES = {fan: 4.0, conveyor: 4.0, spindle: 3.0, saw: 4.0, arc: 4.0, heater: 4.0, bubbles: 4.0, solder: 4.0,
           placer: 3.0, exposure: 4.0, winder: 4.0, pump: 2.0, arm: 4.0, hoist: 4.0}


def main():
    wanted = set(sys.argv[1:])
    for recipe, seconds in RECIPES.items():
        name = recipe.__name__
        if not wanted or name in wanted:
            loop = Loop(name, seconds)
            recipe(loop)
            loop.write(SOUNDS_DIR / f"{name}.ogg")


if __name__ == "__main__":
    main()
