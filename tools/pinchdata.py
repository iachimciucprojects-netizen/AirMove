"""Load WearMouse sensor recordings (data/raw/*.csv) into per-sensor arrays."""
import glob, os
import numpy as np

ACC, MAG, GYR, GRAV, LIN = 1, 2, 4, 9, 10

def load(path):
    sensors = {}
    marks = []
    with open(path) as f:
        for line in f:
            if line.startswith('#'):
                continue
            p = line.rstrip('\n').split(',')
            if len(p) != 5:
                continue
            t = float(p[0])
            if p[1].isdigit():
                sensors.setdefault(int(p[1]), []).append((t, float(p[2]), float(p[3]), float(p[4])))
            else:
                marks.append((t, p[1], int(p[2])))
    s = {k: np.array(v) for k, v in sensors.items()}
    return s, marks

def resample(s, t0, t1, hz=50):
    """Common time grid; each sensor linearly interpolated. Returns t, dict of (n,3)."""
    t = np.arange(t0, t1, 1000.0 / hz)
    out = {}
    for k, a in s.items():
        out[k] = np.stack([np.interp(t, a[:, 0], a[:, i]) for i in (1, 2, 3)], 1)
    return t, out
