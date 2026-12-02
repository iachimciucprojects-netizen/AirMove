package com.ginkage.wearmouse.input;

import android.content.Context;
import android.hardware.Sensor;
import android.hardware.SensorEvent;
import android.hardware.SensorEventListener;
import android.hardware.SensorManager;
import android.os.SystemClock;
import android.util.Log;

/**
 * Detects a finger pinch (thumb taps index finger) from the accelerometer and reports it as a
 * click.
 *
 * <p>A pinch sends a very short, sharp shock through the wrist. Pointing with the arm is slow and
 * smooth, so a high-pass filter removes it and leaves only the shock. A click is a high-passed
 * spike above {@link #threshold} that is over within {@link #MAX_SPIKE_MS}.
 *
 * <p>Every spike above {@link #LOG_LEVEL} is logged (tag "FlickClick") so the threshold can be
 * tuned to the wearer.
 */
public class FlickClickDetector implements SensorEventListener {

    private static final String TAG = "FlickClick";

    /** High-passed acceleration (m/s²) that counts as a pinch. */
    static float threshold = 1.5f;
    /** Spikes above this are logged for tuning. */
    private static final float LOG_LEVEL = 1.2f;
    /** A pinch shock is over quickly; longer spikes are arm movement. */
    private static final long MAX_SPIKE_MS = 90;
    /** Minimum time between two clicks. */
    private static final long COOLDOWN_MS = 350;
    /** Smoothing factor of the slow (low-pass) component that is removed. */
    private static final float SLOW = 0.85f;

    /** Callback for detected pinches. */
    public interface Listener {
        /** @param spikeStartMs uptime when the shock began. */
        void onFlick(long spikeStartMs);
    }

    private final SensorManager sensorManager;
    private final Listener listener;
    private final float[] slow = new float[3];
    private boolean init;

    private long spikeStart = -1;
    private float spikePeak;
    private long lastClick;

    public FlickClickDetector(Context context, Listener listener) {
        this.sensorManager = (SensorManager) context.getSystemService(Context.SENSOR_SERVICE);
        this.listener = listener;
    }

    public void start() {
        Sensor s = sensorManager.getDefaultSensor(Sensor.TYPE_ACCELEROMETER);
        init = false;
        spikeStart = -1;
        if (s != null) {
            sensorManager.registerListener(this, s, SensorManager.SENSOR_DELAY_FASTEST);
            Log.i(TAG, "started, sensor=" + s.getName() + " threshold=" + threshold);
        }
    }

    public void stop() {
        sensorManager.unregisterListener(this);
    }

    @Override
    public void onSensorChanged(SensorEvent event) {
        final float[] v = event.values;
        if (!init) {
            slow[0] = v[0];
            slow[1] = v[1];
            slow[2] = v[2];
            init = true;
            return;
        }
        float hx = v[0] - slow[0];
        float hy = v[1] - slow[1];
        float hz = v[2] - slow[2];
        slow[0] = SLOW * slow[0] + (1 - SLOW) * v[0];
        slow[1] = SLOW * slow[1] + (1 - SLOW) * v[1];
        slow[2] = SLOW * slow[2] + (1 - SLOW) * v[2];

        final float mag = (float) Math.sqrt(hx * hx + hy * hy + hz * hz);
        final long now = SystemClock.uptimeMillis();

        if (spikeStart < 0) {
            if (mag > LOG_LEVEL) {
                spikeStart = now;
                spikePeak = mag;
            }
            return;
        }

        spikePeak = Math.max(spikePeak, mag);
        if (mag > LOG_LEVEL * 0.6f) {
            return; // spike still going
        }
        final long len = now - spikeStart;
        final long start = spikeStart;
        spikeStart = -1;

        final boolean click =
                spikePeak > threshold && len <= MAX_SPIKE_MS && now - lastClick > COOLDOWN_MS;
        Log.d(TAG, (click ? "CLICK" : "spike") + " peak=" + String.format("%.1f", spikePeak)
                + " ms=" + len);
        if (click) {
            lastClick = now;
            listener.onFlick(start);
        }
    }

    @Override
    public void onAccuracyChanged(Sensor sensor, int accuracy) {}
}
