package com.ginkage.wearmouse.input;

import java.io.BufferedReader;
import java.io.IOException;
import java.io.InputStream;
import java.io.InputStreamReader;
import java.nio.charset.StandardCharsets;
import java.util.Arrays;

/**
 * Pinch classifier trained by tools/train_pinch3.py (gradient-boosted trees).
 *
 * <p>Input: a window of {@link #W} samples at 50 Hz with 12 channels per sample: accel xyz, gyro
 * xyz, and their sample-to-sample differences. Output: probability that a pinch is centred in the
 * window. The features must match {@code feats()} in the training script exactly.
 */
public final class PinchModel {
    public static final int W = 32;
    public static final int CH = 12;

    private final double baseline;
    private final int[][] feature;
    private final double[][] threshold;
    private final int[][] left;
    private final int[][] right;
    private final double[][] value;
    private final boolean[][] leaf;

    public PinchModel(InputStream in) throws IOException {
        BufferedReader r = new BufferedReader(new InputStreamReader(in, StandardCharsets.UTF_8));
        String[] head = r.readLine().trim().split(" ");
        baseline = Double.parseDouble(head[0]);
        int trees = Integer.parseInt(head[1]);
        feature = new int[trees][];
        threshold = new double[trees][];
        left = new int[trees][];
        right = new int[trees][];
        value = new double[trees][];
        leaf = new boolean[trees][];
        for (int t = 0; t < trees; t++) {
            int n = Integer.parseInt(r.readLine().trim());
            feature[t] = new int[n];
            threshold[t] = new double[n];
            left[t] = new int[n];
            right[t] = new int[n];
            value[t] = new double[n];
            leaf[t] = new boolean[n];
            for (int i = 0; i < n; i++) {
                String[] p = r.readLine().trim().split(" ");
                leaf[t][i] = p[0].equals("1");
                feature[t][i] = Integer.parseInt(p[1]);
                threshold[t][i] = Double.parseDouble(p[2]);
                left[t][i] = Integer.parseInt(p[3]);
                right[t][i] = Integer.parseInt(p[4]);
                value[t][i] = Double.parseDouble(p[5]);
            }
        }
    }

    /** @param seg W rows x 12 channels (it is modified). */
    public double probability(double[][] seg) {
        double[] f = features(seg);
        double raw = baseline;
        for (int t = 0; t < feature.length; t++) {
            int i = 0;
            while (!leaf[t][i]) {
                i = f[feature[t][i]] <= threshold[t][i] ? left[t][i] : right[t][i];
            }
            raw += value[t][i];
        }
        return 1.0 / (1.0 + Math.exp(-raw));
    }

    /** 60 features, same order as the Python {@code feats()}. */
    static double[] features(double[][] seg) {
        final int mid0 = W / 2 - 5;
        final int mid1 = W / 2 + 5;
        // Remove the mean of the accelerometer (gravity / wrist angle).
        for (int c = 0; c < 3; c++) {
            double m = 0;
            for (int i = 0; i < W; i++) m += seg[i][c];
            m /= W;
            for (int i = 0; i < W; i++) seg[i][c] -= m;
        }
        double[] f = new double[CH * 4 + 12];
        for (int c = 0; c < CH; c++) {
            double mx = Double.NEGATIVE_INFINITY, mn = Double.POSITIVE_INFINITY;
            for (int i = 0; i < W; i++) {
                mx = Math.max(mx, seg[i][c]);
                mn = Math.min(mn, seg[i][c]);
            }
            double sd = std(seg, c, 0, W);
            f[c] = mx;
            f[CH + c] = mn;
            f[2 * CH + c] = sd;
            f[3 * CH + c] = std(seg, c, mid0, mid1) / (sd + 1e-6);
        }
        double[] m = new double[W];
        double[] sorted = new double[W];
        for (int g = 0; g < 4; g++) {
            int a = g * 3;
            double mx = Double.NEGATIVE_INFINITY;
            int arg = 0;
            double midMax = Double.NEGATIVE_INFINITY;
            for (int i = 0; i < W; i++) {
                m[i] = Math.sqrt(seg[i][a] * seg[i][a] + seg[i][a + 1] * seg[i][a + 1]
                        + seg[i][a + 2] * seg[i][a + 2]);
                if (m[i] > mx) {
                    mx = m[i];
                    arg = i;
                }
                if (i >= mid0 && i < mid1) midMax = Math.max(midMax, m[i]);
            }
            System.arraycopy(m, 0, sorted, 0, W);
            Arrays.sort(sorted);
            double median = (sorted[W / 2 - 1] + sorted[W / 2]) / 2;
            f[4 * CH + g] = mx;
            f[4 * CH + 4 + g] = (double) arg / W;
            f[4 * CH + 8 + g] = midMax / (median + 1e-6);
        }
        return f;
    }

    private static double std(double[][] seg, int c, int from, int to) {
        double m = 0;
        for (int i = from; i < to; i++) m += seg[i][c];
        m /= (to - from);
        double v = 0;
        for (int i = from; i < to; i++) v += (seg[i][c] - m) * (seg[i][c] - m);
        return Math.sqrt(v / (to - from));
    }
}
