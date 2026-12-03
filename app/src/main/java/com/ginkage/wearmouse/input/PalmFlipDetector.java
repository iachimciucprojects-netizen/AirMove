package com.ginkage.wearmouse.input;

import android.content.Context;
import android.hardware.Sensor;
import android.hardware.SensorEvent;
import android.hardware.SensorEventListener;
import android.hardware.SensorManager;
import android.os.SystemClock;
import android.util.Log;

/**
 * Turns the wrist "palm up and back" gesture into slide controls.
 *
 * <p>While pointing, the watch face looks up (gravity Z is about +9.8). Turning the palm up makes
 * the face look down (Z about -9.8). A quick flip and return means "next slide"; holding the palm
 * up for {@link #HOLD_MS} before returning means "previous slide". The gravity sensor is smooth and
 * reliable even at this watch's 52 Hz limit.
 */
public class PalmFlipDetector implements SensorEventListener {

    private static final String TAG = "PalmFlip";

    /** Below this Z the watch counts as tilted away from pointing: cursor pauses. */
    private static final float TILT_Z = 3f;
    /** Below this Z the palm counts as facing up. */
    private static final float PALM_UP_Z = -1.5f;
    /** Above this Z the hand is back in pointing position. */
    private static final float BACK_Z = 4f;
    /** A flip that takes longer than this (start of tilt to return) is ignored. */
    private static final long MAX_FLIP_MS = 3000;
    /** Holding palm up at least this long means "previous". */
    private static final long HOLD_MS = 900;

    /** Callbacks. */
    public interface Listener {
        /** Cursor should stop (true) or resume (false) while the wrist is turned. */
        void onTilt(boolean tilted);

        /** @param next {@code true} for next slide, {@code false} for previous. */
        void onSlide(boolean next);
    }

    private final SensorManager sensorManager;
    private final Listener listener;

    private boolean tilted;
    private long tiltStart;
    private long palmUpStart = -1;
    private long palmUpEnd;
    private volatile boolean palmUpNow;
    private boolean consumed;
    private float minZ;

    /** True while the palm is facing up right now. */
    boolean isPalmUp() {
        return palmUpNow;
    }

    /** Another gesture used this palm-up; don't also send a slide when the hand returns. */
    void consume() {
        consumed = true;
    }

    PalmFlipDetector(Context context, Listener listener) {
        this.sensorManager = (SensorManager) context.getSystemService(Context.SENSOR_SERVICE);
        this.listener = listener;
    }

    void start() {
        Sensor s = sensorManager.getDefaultSensor(Sensor.TYPE_GRAVITY);
        if (s == null) {
            s = sensorManager.getDefaultSensor(Sensor.TYPE_ACCELEROMETER);
        }
        tilted = false;
        palmUpStart = -1;
        if (s != null) {
            sensorManager.registerListener(this, s, SensorManager.SENSOR_DELAY_GAME);
        }
    }

    void stop() {
        sensorManager.unregisterListener(this);
        if (tilted) {
            tilted = false;
            listener.onTilt(false);
        }
    }

    @Override
    public void onSensorChanged(SensorEvent event) {
        final float z = event.values[2];
        final long now = SystemClock.uptimeMillis();
        palmUpNow = tilted && z < PALM_UP_Z;

        if (!tilted) {
            if (z < TILT_Z) {
                tilted = true;
                tiltStart = now;
                palmUpStart = -1;
                consumed = false;
                minZ = z;
                listener.onTilt(true);
            }
            return;
        }

        minZ = Math.min(minZ, z);
        if (z < PALM_UP_Z) {
            if (palmUpStart < 0) {
                palmUpStart = now;
            }
            palmUpEnd = now;
        }

        if (z > BACK_Z) {
            tilted = false;
            listener.onTilt(false);
            if (!consumed && palmUpStart >= 0 && now - tiltStart <= MAX_FLIP_MS + HOLD_MS * 2) {
                final boolean next = (palmUpEnd - palmUpStart) < HOLD_MS;
                Log.d(TAG, (next ? "next" : "previous") + " slide, palm up "
                        + (palmUpEnd - palmUpStart) + " ms");
                listener.onSlide(next);
            } else {
                Log.d(TAG, "turn ignored: lowest z=" + String.format("%.1f", minZ)
                        + " (needs < " + PALM_UP_Z + "), took " + (now - tiltStart) + " ms");
            }
            palmUpStart = -1;
        }
    }

    @Override
    public void onAccuracyChanged(Sensor sensor, int accuracy) {}
}
