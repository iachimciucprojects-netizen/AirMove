package com.ginkage.wearmouse.ui.round;

import android.content.Context;
import android.hardware.Sensor;
import android.hardware.SensorEvent;
import android.hardware.SensorEventListener;
import android.hardware.SensorManager;
import android.os.SystemClock;
import java.io.BufferedWriter;
import java.io.File;
import java.io.FileWriter;
import java.io.IOException;

/**
 * Writes raw motion sensors to files/&lt;prefix&gt;_N.csv for training a pinch detector.
 *
 * <p>Rows: {@code ms,type,x,y,z} for sensors (type = Android sensor type number) and
 * {@code ms,LABEL,n,0,0} for markers such as CUE, DETECT, OK, FALSE, MISS. Times are
 * milliseconds since boot, the same clock for both.
 */
final class SensorLog implements SensorEventListener {

    private static final int[] TYPES = {
        Sensor.TYPE_ACCELEROMETER, Sensor.TYPE_GYROSCOPE, Sensor.TYPE_MAGNETIC_FIELD,
        Sensor.TYPE_GRAVITY, Sensor.TYPE_LINEAR_ACCELERATION
    };

    private final SensorManager sm;
    private BufferedWriter out;
    private File file;

    SensorLog(Context context) {
        sm = context.getSystemService(SensorManager.class);
    }

    /** Opens the next free files/prefix_N.csv and starts recording. Returns false on error. */
    boolean start(Context context, String prefix) {
        try {
            File dir = context.getFilesDir();
            int n = 1;
            while (new File(dir, prefix + "_" + n + ".csv").exists()) {
                n++;
            }
            file = new File(dir, prefix + "_" + n + ".csv");
            out = new BufferedWriter(new FileWriter(file));
            out.write("# " + prefix + "\n");
        } catch (IOException e) {
            return false;
        }
        for (int t : TYPES) {
            Sensor s = sm.getDefaultSensor(t);
            if (s != null) {
                sm.registerListener(this, s, SensorManager.SENSOR_DELAY_FASTEST);
            }
        }
        return true;
    }

    synchronized void mark(String label, int n) {
        if (out == null) {
            return;
        }
        try {
            out.write(SystemClock.elapsedRealtime() + "," + label + "," + n + ",0,0\n");
        } catch (IOException ignored) {
        }
    }

    synchronized void stop() {
        sm.unregisterListener(this);
        if (out != null) {
            try {
                out.close();
            } catch (IOException ignored) {
            }
            out = null;
        }
    }

    /** Stops and deletes the file: for recordings left before the end. */
    synchronized void discard() {
        stop();
        if (file != null) {
            file.delete();
            file = null;
        }
    }

    /** Number of recordings already saved with this prefix. */
    static int count(Context context, String prefix) {
        int n = 0;
        while (new File(context.getFilesDir(), prefix + "_" + (n + 1) + ".csv").exists()) {
            n++;
        }
        return n;
    }

    @Override
    public synchronized void onSensorChanged(SensorEvent e) {
        if (out == null) {
            return;
        }
        try {
            out.write((e.timestamp / 1_000_000) + "," + e.sensor.getType() + ","
                    + e.values[0] + "," + e.values[1] + "," + e.values[2] + "\n");
        } catch (IOException ignored) {
        }
    }

    @Override
    public void onAccuracyChanged(Sensor sensor, int accuracy) {}
}
