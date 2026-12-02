package com.ginkage.wearmouse.input;

import android.content.Context;
import android.hardware.Sensor;
import android.hardware.SensorEvent;
import android.hardware.SensorEventListener;
import android.hardware.SensorManager;
import android.os.Handler;
import android.os.HandlerThread;
import android.os.Looper;
import android.os.SystemClock;
import android.util.Log;
import java.io.IOException;
import java.io.InputStream;

/**
 * Detects a finger pinch with the trained {@link PinchModel}.
 *
 * <p>Accelerometer and gyroscope are resampled to a 50 Hz grid (as in training). Every 0.1 s the
 * last 0.64 s are scored; a score above {@link #THRESHOLD} is a pinch. The pinch is in the middle
 * of the window, so a click comes about 0.3 s after the fingers touch.
 */
public class PinchDetector implements SensorEventListener {

    private static final String TAG = "Pinch";
    /** Score needed for a click; higher = fewer false clicks, more missed pinches. */
    static final double THRESHOLD = 0.7;
    private static final long COOLDOWN_MS = 400;
    private static final int STEP = 5;
    private static final long GRID_MS = 20;
    private static final int RAW = 64;
    private static final int RING = 64;

    private final SensorManager sensorManager;
    private final FlickClickDetector.Listener listener;
    private final Handler main = new Handler(Looper.getMainLooper());
    private PinchModel model;
    private HandlerThread thread;

    // Raw samples (ms, x, y, z) per sensor, ring buffers.
    private final double[][] acc = new double[RAW][4];
    private final double[][] gyr = new double[RAW][4];
    private int accN;
    private int gyrN;

    // 50 Hz samples: acc xyz + gyro xyz.
    private final double[][] grid = new double[RING][6];
    private int gridN;
    private double nextGrid = -1;
    private long lastFire;
    private final double[][] seg = new double[PinchModel.W][PinchModel.CH];

    public PinchDetector(Context context, FlickClickDetector.Listener listener) {
        this.sensorManager = (SensorManager) context.getSystemService(Context.SENSOR_SERVICE);
        this.listener = listener;
        try (InputStream in = context.getAssets().open("pinch_model.txt")) {
            model = new PinchModel(in);
        } catch (IOException e) {
            Log.e(TAG, "no pinch model", e);
        }
    }

    public void start() {
        if (model == null || thread != null) {
            return;
        }
        accN = gyrN = gridN = 0;
        nextGrid = -1;
        thread = new HandlerThread("pinch");
        thread.start();
        Handler h = new Handler(thread.getLooper());
        sensorManager.registerListener(this,
                sensorManager.getDefaultSensor(Sensor.TYPE_ACCELEROMETER),
                SensorManager.SENSOR_DELAY_FASTEST, h);
        sensorManager.registerListener(this,
                sensorManager.getDefaultSensor(Sensor.TYPE_GYROSCOPE),
                SensorManager.SENSOR_DELAY_FASTEST, h);
        Log.i(TAG, "started, threshold=" + THRESHOLD);
    }

    public void stop() {
        sensorManager.unregisterListener(this);
        if (thread != null) {
            thread.quitSafely();
            thread = null;
        }
    }

    @Override
    public void onSensorChanged(SensorEvent e) {
        double t = e.timestamp / 1e6;
        if (e.sensor.getType() == Sensor.TYPE_ACCELEROMETER) {
            put(acc, accN++, t, e.values);
        } else {
            put(gyr, gyrN++, t, e.values);
        }
        if (accN < 2 || gyrN < 2) {
            return;
        }
        double newest = Math.min(acc[(accN - 1) % RAW][0], gyr[(gyrN - 1) % RAW][0]);
        if (nextGrid < 0) {
            nextGrid = newest;
        }
        while (nextGrid <= newest) {
            double[] g = grid[gridN % RING];
            if (!interp(acc, accN, nextGrid, g, 0) || !interp(gyr, gyrN, nextGrid, g, 3)) {
                nextGrid = newest; // fell too far behind; restart the grid
                break;
            }
            gridN++;
            nextGrid += GRID_MS;
            if (gridN > PinchModel.W + 1 && gridN % STEP == 0) {
                score(nextGrid - GRID_MS);
            }
        }
    }

    private static void put(double[][] buf, int n, double t, float[] v) {
        double[] r = buf[n % RAW];
        r[0] = t;
        r[1] = v[0];
        r[2] = v[1];
        r[3] = v[2];
    }

    /** Linear interpolation of a ring buffer at time t into out[off..off+2]. */
    private static boolean interp(double[][] buf, int n, double t, double[] out, int off) {
        for (int k = n - 1; k > n - RAW && k > 0; k--) {
            double[] b = buf[k % RAW];
            double[] a = buf[(k - 1) % RAW];
            if (a[0] <= t && t <= b[0]) {
                double w = b[0] > a[0] ? (t - a[0]) / (b[0] - a[0]) : 0;
                for (int c = 0; c < 3; c++) out[off + c] = a[1 + c] + w * (b[1 + c] - a[1 + c]);
                return true;
            }
        }
        return false;
    }

    private void score(double newestMs) {
        int W = PinchModel.W;
        for (int i = 0; i < W; i++) {
            double[] cur = grid[(gridN - W + i) % RING];
            double[] prev = grid[(gridN - W + i - 1) % RING];
            for (int c = 0; c < 6; c++) {
                seg[i][c] = cur[c];
                seg[i][6 + c] = cur[c] - prev[c];
            }
        }
        double p = model.probability(seg);
        if (p > 0.4) {
            Log.d(TAG, "score " + String.format("%.2f", p));
        }
        // Centre of the window, converted from sensor time to uptime.
        double centre = newestMs - (W / 2) * GRID_MS;
        long ageMs = (long) (SystemClock.elapsedRealtimeNanos() / 1e6 - centre);
        long start = SystemClock.uptimeMillis() - ageMs;
        if (p >= THRESHOLD && start - lastFire > COOLDOWN_MS) {
            lastFire = start;
            Log.d(TAG, "PINCH " + String.format("%.2f", p));
            main.post(() -> listener.onFlick(start));
        }
    }

    @Override
    public void onAccuracyChanged(Sensor sensor, int accuracy) {}
}
