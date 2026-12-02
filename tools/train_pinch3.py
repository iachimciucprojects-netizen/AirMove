"""Pinch model v3: sliding windows over accel + gyro, every 0.1 s.

Positives: the window centred on the strongest motion 0.25-1.3 s after each cue (pinch_*) and
on OK detections (pinchtest). Negatives: every window in none_* recordings, quiet gaps of pinch
recordings, FALSE detections. A pinch "fires" when the score crosses the threshold; repeated
firing within 0.4 s counts once. Checked leave-one-recording-out.
"""
import sys, glob
sys.path.insert(0, 'tools')
import numpy as np
import pinchdata as pd
from sklearn.ensemble import HistGradientBoostingClassifier

HZ = 50
W = 32
STEP = 5


def channels(acc, gyr):
    d = lambda x: np.vstack([np.zeros((1, 3)), np.diff(x, axis=0)])
    return np.hstack([acc - np.convolve(np.ones(25) / 25, np.zeros(1), 'same')[0], gyr, d(acc), d(gyr)])


def feats(seg):
    seg = seg.copy()
    seg[:, 0:3] -= seg[:, 0:3].mean(0)
    f = [seg.max(0), seg.min(0), seg.std(0), seg[W // 2 - 5:W // 2 + 5].std(0) / (seg.std(0) + 1e-6)]
    mags = [np.linalg.norm(seg[:, a:a + 3], axis=1) for a in range(0, 12, 3)]
    f += [np.array([m.max() for m in mags]), np.array([m.argmax() / W for m in mags]),
          np.array([m[W // 2 - 5:W // 2 + 5].max() / (np.median(m) + 1e-6) for m in mags])]
    return np.concatenate(f)


def load(path):
    name = path.split('/')[-1]
    s, marks = pd.load(path)
    t0 = max(s[pd.ACC][0, 0], s[pd.GYR][0, 0]); t1 = min(s[pd.ACC][-1, 0], s[pd.GYR][-1, 0])
    t, r = pd.resample({pd.ACC: s[pd.ACC], pd.GYR: s[pd.GYR]}, t0, t1, HZ)
    acc, gyr = r[pd.ACC], r[pd.GYR]
    d = lambda x: np.vstack([np.zeros((1, 3)), np.diff(x, axis=0)])
    C = np.hstack([acc, gyr, d(acc), d(gyr)])
    score = np.linalg.norm(C[:, 6:9], axis=1) / C[:, 6:9].std() + np.linalg.norm(C[:, 9:12], axis=1) / C[:, 9:12].std()
    pos_idx, neg_ranges, ignore = [], [], []
    if name.startswith('pinch_'):
        cues = [c for c, l, n in marks if l == 'CUE']
        for k, c in enumerate(cues):
            i = np.searchsorted(t, c)
            a, b = i + int(.25 * HZ), i + int(1.3 * HZ)
            if b >= len(t): continue
            pos_idx.append(a + int(np.argmax(score[a:b])))
            ignore.append((i - 5, b + 10))
            nxt = np.searchsorted(t, cues[k + 1]) if k + 1 < len(cues) else len(t) - W
            neg_ranges.append((i + int(1.6 * HZ), nxt - 5))
    elif name.startswith('none_'):
        free = [c for c, l, n in marks if l == 'FREE']; end = [c for c, l, n in marks if l == 'END']
        if free:
            neg_ranges.append((np.searchsorted(t, free[0]) + 25, np.searchsorted(t, end[0]) if end else len(t)))
    elif name.startswith('pinchtest'):
        verdict = {n: l for c, l, n in marks if l in ('OK', 'FALSE')}
        for c, l, n in marks:
            if l == 'DETECT' and n in verdict:
                i = np.searchsorted(t, c)
                a, b = i - 25, i + 3
                if a < 0: continue
                j = a + int(np.argmax(score[a:b]))
                (pos_idx if verdict[n] == 'OK' else neg_ranges).append(j if verdict[n] == 'OK' else (j - 3, j + 4))
    X, y, idx = [], [], []
    for p in pos_idx:
        for sh in (-2, 0, 2):
            st = p - W // 2 + sh
            if 0 <= st and st + W <= len(t):
                X.append(feats(C[st:st + W])); y.append(1); idx.append(p)
    for a, b in neg_ranges:
        for c in range(max(a, W // 2), min(b, len(t) - W // 2), STEP if b - a > 10 else 1):
            X.append(feats(C[c - W // 2:c + W // 2])); y.append(0); idx.append(c)
    mins = (t1 - t0) / 60000
    return np.array(X), np.array(y), np.array(idx), mins


def events(p, idx, thr, gap=20):
    """Count firing events: windows over thr, merged when closer than gap samples."""
    hits = np.sort(idx[p >= thr]); n = 0; last = -10 ** 9
    for h in hits:
        if h - last > gap: n += 1
        last = h
    return n


files = sorted(glob.glob('data/raw/*.csv'))
data = {f.split('/')[-1]: load(f) for f in files}
for n, (X, y, idx, m) in data.items():
    print(f'{n:20s} pos={int(y.sum()):3d} neg={int((1 - y).sum()):4d}')

out = {}
for name in data:
    Xtr = np.vstack([data[n][0] for n in data if n != name])
    ytr = np.concatenate([data[n][1] for n in data if n != name])
    w = np.where(ytr == 1, (ytr == 0).sum() / ytr.sum() * 0.3, 1.0)
    m = HistGradientBoostingClassifier(max_iter=250, learning_rate=0.06, max_leaf_nodes=15,
                                       l2_regularization=1.0, random_state=0)
    m.fit(Xtr, ytr, sample_weight=w)
    out[name] = m.predict_proba(data[name][0])[:, 1]

none_min = sum(data[n][3] for n in data if n.startswith('none_'))
for thr in (0.5, 0.7, 0.8, 0.9, 0.95):
    caught = tot = 0; fp_none = 0
    for n, (X, y, idx, m) in data.items():
        p = out[n]
        if y.sum():
            for pi in np.unique(idx[y == 1]):
                tot += 1; caught += int((p[(y == 1) & (idx == pi)] >= thr).any())
        if n.startswith('none_'):
            fp_none += events(p[y == 0], idx[y == 0], thr)
    print(f'thr {thr:.2f}: catches {caught / tot:.0%} of pinches | {fp_none / none_min:.1f} false clicks/min in no-pinch tasks')
for n in data:
    X, y, idx, m = data[n]
    if y.sum():
        pis = np.unique(idx[y == 1])
        c = np.mean([(out[n][(y == 1) & (idx == pi)] >= 0.8).any() for pi in pis])
        print(f'   {n:20s} catches {c:.0%} at 0.8')
    if n.startswith('none_'):
        print(f'   {n:20s} {events(out[n], idx, 0.8) / m:.1f} false/min at 0.8')


def export(path_model, path_test):
    """Train on everything and write the model + test vectors for PinchModel.java."""
    X = np.vstack([d[0] for d in data.values()]); y = np.concatenate([d[1] for d in data.values()])
    w = np.where(y == 1, (y == 0).sum() / y.sum() * 0.3, 1.0)
    m = HistGradientBoostingClassifier(max_iter=250, learning_rate=0.06, max_leaf_nodes=15,
                                       l2_regularization=1.0, random_state=0).fit(X, y, sample_weight=w)
    trees = [it[0] for it in m._predictors]
    with open(path_model, 'w') as f:
        f.write(f'{float(np.ravel(m._baseline_prediction)[0])!r} {len(trees)}\n')
        for tr in trees:
            nodes = tr.nodes
            f.write(f'{len(nodes)}\n')
            for nd in nodes:
                f.write(f"{int(nd['is_leaf'])} {int(nd['feature_idx'])} {float(nd['num_threshold'])!r} "
                        f"{int(nd['left'])} {int(nd['right'])} {float(nd['value'])!r}\n")
    # Test vectors: raw windows (W x 12) and the expected probability.
    rng = np.random.default_rng(0)
    name = 'pinch_table_2.csv'
    s, marks = pd.load('data/raw/' + name)
    t0 = max(s[pd.ACC][0, 0], s[pd.GYR][0, 0]); t1 = min(s[pd.ACC][-1, 0], s[pd.GYR][-1, 0])
    t, r = pd.resample({pd.ACC: s[pd.ACC], pd.GYR: s[pd.GYR]}, t0, t1, HZ)
    dd = lambda x: np.vstack([np.zeros((1, 3)), np.diff(x, axis=0)])
    C = np.hstack([r[pd.ACC], r[pd.GYR], dd(r[pd.ACC]), dd(r[pd.GYR])])
    with open(path_test, 'w') as f:
        for c in rng.integers(W, len(t) - W, 40):
            seg = C[c - W // 2:c + W // 2]
            p = m.predict_proba(feats(seg)[None])[0, 1]
            f.write(f'{float(p)!r} ' + ' '.join(repr(float(v)) for v in seg.ravel()) + '\n')
    print('exported', len(trees), 'trees')


if len(sys.argv) > 1 and sys.argv[1] == 'export':
    export(sys.argv[2], sys.argv[3])
