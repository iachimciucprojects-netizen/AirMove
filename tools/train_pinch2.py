"""Pinch model v2: classify the spikes the on-watch detector already finds.

Candidates are found exactly like FlickClickDetector does on the watch (high-passed
accelerometer spike). Each candidate gets a feature vector from a short window of accel + gyro
around it, and a classifier decides pinch / not pinch.

Labels:
  pinch_*   strongest candidate 0.2-1.4 s after each cue = pinch; candidates in the quiet part of
            the gap (>1.6 s after the cue) = not a pinch.
  none_*    every candidate = not a pinch.
  pinchtest DETECT + OK = pinch, DETECT + FALSE = not a pinch.

Checked leave-one-recording-out.
"""
import sys, glob, json
sys.path.insert(0, 'tools')
import numpy as np
import pinchdata as pd
from sklearn.ensemble import GradientBoostingClassifier
from sklearn.linear_model import LogisticRegression
from sklearn.preprocessing import StandardScaler
from sklearn.pipeline import make_pipeline

SLOW = 0.85
START = 1.2
HZ = 50
PRE, POST = 15, 17          # window: 0.30 s before, 0.34 s after the spike start


def candidates(acc):
    """Replays FlickClickDetector on raw accel rows (t,x,y,z). Returns (start_t, peak, len_ms)."""
    out = []
    slow = acc[0, 1:].copy()
    st = -1; peak = 0
    for t, x, y, z in acc[1:]:
        v = np.array([x, y, z])
        h = v - slow
        slow = SLOW * slow + (1 - SLOW) * v
        m = float(np.sqrt((h * h).sum()))
        if st < 0:
            if m > START:
                st, peak = t, m
            continue
        peak = max(peak, m)
        if m > START * 0.6:
            continue
        out.append((st, peak, t - st))
        st = -1
    return out


def feature_names():
    names = []
    chans = ['ax', 'ay', 'az', 'gx', 'gy', 'gz', 'hx', 'hy', 'hz']
    for stat in ('max', 'min', 'std', 'pre_std', 'post_std'):
        names += [f'{stat}_{c}' for c in chans]
    names += ['hp_mag_max', 'hp_mag_argmax', 'gyr_mag_max', 'gyr_mag_post_mean',
              'gyr_mag_pre_mean', 'peak', 'len_ms', 'acc_dir_change']
    return names


def featurize(t, acc50, gyr50, hp50, i, peak, len_ms):
    """Window i-PRE .. i+POST of 50 Hz data. Must match PinchModel.java exactly."""
    a = acc50[i - PRE:i + POST]
    g = gyr50[i - PRE:i + POST]
    h = hp50[i - PRE:i + POST]
    X = np.hstack([a - a.mean(0), g, h])                       # 9 channels
    f = [X.max(0), X.min(0), X.std(0), X[:PRE].std(0), X[PRE:].std(0)]
    hm = np.linalg.norm(h, axis=1)
    gm = np.linalg.norm(g, axis=1)
    pre_dir = a[:PRE].mean(0); post_dir = a[PRE:].mean(0)
    cosang = pre_dir @ post_dir / (np.linalg.norm(pre_dir) * np.linalg.norm(post_dir) + 1e-6)
    f.append(np.array([hm.max(), hm.argmax() / (PRE + POST), gm.max(), gm[PRE:].mean(),
                       gm[:PRE].mean(), peak, len_ms, 1 - cosang]))
    return np.concatenate(f)


def highpass50(acc50):
    out = np.zeros_like(acc50)
    slow = acc50[0].copy()
    for k in range(len(acc50)):
        out[k] = acc50[k] - slow
        slow = SLOW * slow + (1 - SLOW) * acc50[k]
    return out


def load_file(path):
    name = path.split('/')[-1]
    s, marks = pd.load(path)
    acc = s[pd.ACC]
    t0 = max(acc[0, 0], s[pd.GYR][0, 0]); t1 = min(acc[-1, 0], s[pd.GYR][-1, 0])
    t, r = pd.resample({pd.ACC: acc, pd.GYR: s[pd.GYR]}, t0, t1, HZ)
    acc50, gyr50 = r[pd.ACC], r[pd.GYR]
    hp50 = highpass50(acc50)
    cands = candidates(acc)
    X, y, info = [], [], []

    def add(ct, peak, ln, label):
        i = int(np.searchsorted(t, ct))
        if i - PRE < 0 or i + POST > len(t):
            return
        X.append(featurize(t, acc50, gyr50, hp50, i, peak, ln)); y.append(label); info.append(ct)

    if name.startswith('pinch_'):
        cues = [c for c, l, n in marks if l == 'CUE']
        for k, c in enumerate(cues):
            nxt = cues[k + 1] if k + 1 < len(cues) else c + 3000
            win = [cd for cd in cands if c + 200 <= cd[0] <= c + 1400]
            if win:
                best = max(win, key=lambda cd: cd[1])
                add(*best, 1)
            for cd in cands:
                if c + 1600 <= cd[0] < nxt - 100:
                    add(*cd, 0)
    elif name.startswith('none_'):
        free = [c for c, l, n in marks if l == 'FREE']
        end = [c for c, l, n in marks if l == 'END']
        if free:
            for cd in cands:
                if free[0] + 500 <= cd[0] <= (end[0] if end else 1e18):
                    add(*cd, 0)
    elif name.startswith('pinchtest'):
        det = [(c, n) for c, l, n in marks if l == 'DETECT']
        verdict = {n: l for c, l, n in marks if l in ('OK', 'FALSE')}
        for c, n in det:
            if n not in verdict:
                continue
            before = [cd for cd in cands if c - 400 <= cd[0] <= c]
            if before:
                add(*max(before, key=lambda cd: cd[0]), 1 if verdict[n] == 'OK' else 0)
    minutes = (t1 - t0) / 60000
    return np.array(X), np.array(y), minutes


def main():
    files = sorted(glob.glob('data/raw/*.csv'))
    data = {}
    for f in files:
        X, y, mins = load_file(f)
        if len(y):
            data[f.split('/')[-1]] = (X, y, mins)
            print(f'{f.split("/")[-1]:20s} pinch={int(y.sum()):3d} not={int((1 - y).sum()):3d}  {mins:.1f} min')

    peak_i = feature_names().index('peak'); len_i = feature_names().index('len_ms')
    models = {
        'old rule (peak>1.5, <=90ms)': None,
        'logistic': lambda: make_pipeline(StandardScaler(), LogisticRegression(max_iter=5000, C=0.5)),
        'boosting': lambda: GradientBoostingClassifier(n_estimators=120, max_depth=3,
                                                       learning_rate=0.08, subsample=0.8,
                                                       random_state=0),
    }
    results = {}
    for mname, mk in models.items():
        P, Y, G = [], [], []
        for name in data:
            Xte, yte, _ = data[name]
            if mk is None:
                p = ((Xte[:, peak_i] > 1.5) & (Xte[:, len_i] <= 90)).astype(float)
            else:
                Xtr = np.vstack([data[n][0] for n in data if n != name])
                ytr = np.concatenate([data[n][1] for n in data if n != name])
                p = mk().fit(Xtr, ytr).predict_proba(Xte)[:, 1]
            P.append(p); Y.append(yte); G += [name] * len(yte)
        p = np.concatenate(P); yv = np.concatenate(Y); G = np.array(G)
        results[mname] = (p, yv, G)
        none_min = sum(data[n][2] for n in data if n.startswith('none_'))
        print(f'\n== {mname}')
        for thr in ([0.5] if mk is None else (0.3, 0.5, 0.7, 0.8, 0.9)):
            fire = p >= thr
            rec = fire[yv == 1].mean()
            fp_none = fire[(yv == 0) & np.char.startswith(G.astype(str), 'none_')].sum()
            fp_gap = fire[(yv == 0) & np.char.startswith(G.astype(str), 'pinch_')].sum()
            tf = (yv == 0) & np.char.startswith(G.astype(str), 'pinchtest')
            print(f'  thr {thr:.1f}: catches {rec:.0%} of pinches | false clicks: '
                  f'{fp_none / none_min:.1f}/min in no-pinch tasks, {fp_gap} in pinch gaps, '
                  f'{fire[tf].sum()}/{tf.sum()} of the test false alarms')
        if mk is not None:
            for grp in sorted(set(n.rsplit('_', 1)[0] for n in data)):
                m = np.char.startswith(G.astype(str), grp)
                if (yv[m] == 1).any():
                    print(f'    {grp:14s} catches {(p[m & (yv == 1)] >= 0.5).mean():.0%}')
    return data, results


if __name__ == '__main__':
    main()
