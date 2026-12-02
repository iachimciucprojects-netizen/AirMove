"""First pinch model: windowed features + gradient boosting, leave-one-recording-out check."""
import sys, glob
sys.path.insert(0, 'tools')
import numpy as np
import pinchdata as pd
from sklearn.ensemble import GradientBoostingClassifier
from sklearn.linear_model import LogisticRegression
from sklearn.preprocessing import StandardScaler
from sklearn.pipeline import make_pipeline
from sklearn.metrics import roc_auc_score

HZ = 50
W = 32  # 0.64 s window


def channels(r):
    acc, gyr, lin, grav = r[1], r[4], r[10], r[9]
    d = lambda x: np.vstack([np.zeros((1, x.shape[1])), np.diff(x, axis=0)])
    return np.hstack([acc, gyr, lin, d(acc), d(gyr)])  # 15 channels


def featurize(seg):
    f = [seg.max(0), seg.min(0), seg.std(0), np.abs(seg).max(0),
         seg[W // 2 - 4:W // 2 + 4].std(0) / (seg.std(0) + 1e-6)]
    mags = [np.linalg.norm(seg[:, a:a + 3], axis=1) for a in range(0, 15, 3)]
    f += [np.array([m.max() for m in mags]), np.array([m.std() for m in mags]),
          np.array([m.argmax() / W for m in mags])]
    return np.concatenate(f)


def windows(path):
    s, marks = pd.load(path)
    t, r = pd.resample(s, s[4][0, 0], s[4][-1, 0], HZ)
    C = channels(r)
    score = np.linalg.norm(C[:, 9:12], axis=1) / np.std(C[:, 9:12]) \
        + np.linalg.norm(C[:, 12:15], axis=1) / np.std(C[:, 12:15])
    X, y = [], []
    cues = [c for c, l, n in marks if l == 'CUE']
    for c in cues:
        i = np.searchsorted(t, c)
        a, b = i + int(0.25 * HZ), i + int(1.3 * HZ)
        if b + W >= len(t):
            continue
        p = a + int(np.argmax(score[a:b]))  # strongest motion after the cue = the pinch
        for sh in (-2, 0, 2):  # small shifts for robustness
            st = p - W // 2 + sh
            X.append(featurize(C[st:st + W])); y.append(1)
        # Hardest negative: the strongest motion in the quiet part of the gap, picked the
        # same way as the pinch, so the model can't just learn "more motion = pinch".
        qa, qb = i + int(1.5 * HZ), i + int(2.45 * HZ) - W // 2
        q = qa + int(np.argmax(score[qa:qb]))
        for sh in (-2, 0, 2):
            st = q - W // 2 + sh
            X.append(featurize(C[st:st + W])); y.append(0)
    return np.array(X), np.array(y)


files = sorted(glob.glob('data/raw/pinch_*.csv'))
data = {f.split('/')[-1]: windows(f) for f in files}
for name, (X, y) in data.items():
    print(f'{name:20s} pinch={int(y.sum())} none={int((1 - y).sum())}')

models = {
    'logistic': lambda: make_pipeline(StandardScaler(), LogisticRegression(max_iter=2000, C=0.3)),
    'boosting': lambda: GradientBoostingClassifier(n_estimators=150, max_depth=3, learning_rate=0.08),
}
for mname, mk in models.items():
    print('\n==', mname, '(trained on the other recordings, tested on this one)')
    allp, ally = [], []
    for name in data:
        Xtr = np.vstack([data[n][0] for n in data if n != name])
        ytr = np.concatenate([data[n][1] for n in data if n != name])
        Xte, yte = data[name]
        m = mk().fit(Xtr, ytr)
        p = m.predict_proba(Xte)[:, 1]
        allp.append(p); ally.append(yte)
        print(f'  {name:20s} AUC={roc_auc_score(yte, p):.2f}')
    p = np.concatenate(allp); y = np.concatenate(ally)
    print(f'  overall AUC={roc_auc_score(y, p):.2f}')
    for recall in (0.6, 0.7, 0.8, 0.9):
        thr = np.quantile(p[y == 1], 1 - recall)
        fpr = (p[y == 0] >= thr).mean()
        print(f'  catch {recall:.0%} of pinches -> {fpr:.1%} of quiet windows fire')
