package com.ginkage.wearmouse.ui.round;

import android.Manifest;
import android.app.Activity;
import android.bluetooth.BluetoothAdapter;
import android.bluetooth.BluetoothDevice;
import android.bluetooth.BluetoothManager;
import android.bluetooth.BluetoothProfile;
import android.content.Context;
import android.content.Intent;
import android.content.pm.PackageManager;
import android.graphics.Canvas;
import android.graphics.Color;
import android.graphics.Paint;
import android.os.Bundle;
import android.os.VibrationEffect;
import android.os.Vibrator;
import android.view.GestureDetector;
import android.view.Gravity;
import android.view.MotionEvent;
import android.view.View;
import android.view.WindowManager;
import android.widget.FrameLayout;
import android.widget.ImageView;
import android.widget.TextView;
import com.ginkage.wearmouse.R;
import com.ginkage.wearmouse.bluetooth.HidDataSender;
import com.ginkage.wearmouse.input.MouseController;
import com.ginkage.wearmouse.input.SettingsUtil;
import com.ginkage.wearmouse.ui.devices.WelcomeActivity;

/**
 * Round main screen: a ring that lights up when a computer is connected, a big mouse in the
 * middle (tap = click, double tap = double click, long press = right click — all configurable),
 * "devices" on top and "settings" at the bottom. The cursor follows the wrist while this screen is
 * open.
 */
public class RoundMouseActivity extends Activity {

    static final int PURPLE = Color.rgb(108, 99, 255);
    static final int PURPLE_LIGHT = Color.rgb(139, 124, 255);
    static final int BG = Color.rgb(20, 15, 50);
    static final int SURFACE = Color.rgb(46, 34, 110);
    static final int DIM = Color.rgb(90, 84, 130);

    private final HidDataSender hidDataSender = HidDataSender.getInstance();
    private SettingsUtil settings;
    private MouseController controller;
    private RingView ring;
    private ImageView mouse;
    private TextView status;
    private boolean connected;

    private final HidDataSender.ProfileListener listener =
            new HidDataSender.ProfileListener() {
                @Override
                public void onConnectionStateChanged(BluetoothDevice device, int state) {
                    connected = state == BluetoothProfile.STATE_CONNECTED;
                    if (connected) {
                        settings.putString(SettingsUtil.LAST_DEVICE, device.getAddress());
                    }
                    if (state != BluetoothProfile.STATE_DISCONNECTED) {
                        // Foreground service keeps the HID registration alive while the
                        // screen is off or another screen is open.
                        Intent i = com.ginkage.wearmouse.ui.devices.NotificationService
                                .buildIntent(device.getName(), state);
                        i.setClass(RoundMouseActivity.this,
                                com.ginkage.wearmouse.ui.devices.NotificationService.class);
                        startService(i);
                    }
                    updateUi();
                }

                @Override
                public void onAppStatusChanged(boolean registered) {
                    if (registered) {
                        connected = hidDataSender.isConnected();
                        if (!connected) {
                            connectLast();
                        }
                    }
                    updateUi();
                }

                @Override
                public void onServiceStateChanged(BluetoothProfile proxy) {}
            };

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        getWindow().addFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON);
        settings = new SettingsUtil(this);
        askPermissions();

        FrameLayout root = new FrameLayout(this);
        root.setBackgroundColor(BG);
        ring = new RingView(this);
        root.addView(ring, new FrameLayout.LayoutParams(-1, -1));

        int size = getResources().getDisplayMetrics().widthPixels;
        int icon = size / 9;

        ImageView devices = icon(R.drawable.ic_round_devices, DIM);
        FrameLayout.LayoutParams lp = new FrameLayout.LayoutParams(icon * 2, icon * 2,
                Gravity.CENTER_HORIZONTAL | Gravity.TOP);
        lp.topMargin = size / 12;
        devices.setPadding(icon / 2, icon / 2, icon / 2, icon / 2);
        devices.setOnClickListener(v -> startActivity(new Intent(this, WelcomeActivity.class)));
        devices.setContentDescription("Устройства");
        root.addView(devices, lp);

        ImageView gear = icon(R.drawable.ic_round_settings, DIM);
        lp = new FrameLayout.LayoutParams(icon * 2, icon * 2,
                Gravity.CENTER_HORIZONTAL | Gravity.BOTTOM);
        lp.bottomMargin = size / 12;
        gear.setPadding(icon / 2, icon / 2, icon / 2, icon / 2);
        gear.setOnClickListener(v -> startActivity(new Intent(this, RoundSettingsActivity.class)));
        gear.setContentDescription("Настройки");
        root.addView(gear, lp);

        mouse = new ImageView(this);
        mouse.setImageResource(R.drawable.mouse_hero);
        mouse.setScaleType(ImageView.ScaleType.FIT_CENTER);
        lp = new FrameLayout.LayoutParams(size * 2 / 5, size * 2 / 5, Gravity.CENTER);
        root.addView(mouse, lp);

        status = new TextView(this);
        status.setTextColor(DIM);
        status.setTextSize(11);
        status.setGravity(Gravity.CENTER);
        status.setVisibility(View.GONE);
        root.addView(status, new FrameLayout.LayoutParams(-1, -2, Gravity.CENTER));

        // The whole middle of the screen is the click pad. Own tap detection: the finger may
        // slide a little while the arm moves, which a normal GestureDetector rejects as a swipe.
        ring.setOnTouchListener(this::onPadTouch);

        setContentView(root);

        controller = new MouseController(this, this::finishIfGone);
        controller.onCreate(this);
        controller.setDragListener(() -> {
            // Buzz on grab and on drop; the mouse stays dark while the button is held.
            Vibrator vib = getSystemService(Vibrator.class);
            if (vib != null) {
                vib.vibrate(controller.isDragging()
                        ? VibrationEffect.createOneShot(120, VibrationEffect.DEFAULT_AMPLITUDE)
                        : VibrationEffect.createWaveform(new long[] {0, 50, 80, 50}, -1));
            }
            updateUi();
        });
        hidDataSender.register(this, listener);
        if (settings.getInt(SettingsUtil.INTRO_SHOWN) == 0) {
            startActivity(new Intent(this, IntroActivity.class));
        }
    }

    private static final long TAP_MAX_MS = 450;
    private static final long LONG_MS = 650;
    private static final long DOUBLE_GAP_MS = 320;
    private final android.os.Handler handler = new android.os.Handler(android.os.Looper.getMainLooper());
    private long downAt;
    private boolean longFired;
    private boolean fingerDown;
    private Runnable pendingSingle;
    private long lastTapAt;
    private long lastInstantTap;
    private final Runnable longPress = () -> {
        // Hold the mouse: turn the watch mouse off/on, so the computer's own mouse can be used.
        longFired = true;
        controller.setUserPaused(!controller.isUserPaused());
        mouse.performHapticFeedback(android.view.HapticFeedbackConstants.LONG_PRESS,
                android.view.HapticFeedbackConstants.FLAG_IGNORE_GLOBAL_SETTING);
        updateUi();
    };

    private boolean onPadTouch(View v, MotionEvent e) {
        switch (e.getActionMasked()) {
            case MotionEvent.ACTION_DOWN:
                downAt = e.getEventTime();
                longFired = false;
                controller.touchDown();
                fingerDown = true;
                updateUi();
                handler.postDelayed(longPress, LONG_MS);
                return true;
            case MotionEvent.ACTION_UP:
                handler.removeCallbacks(longPress);
                if (!longFired && !controller.isUserPaused()
                        && e.getEventTime() - downAt <= TAP_MAX_MS) {
                    onTap(e.getEventTime());
                }
                controller.touchUp();
                fingerDown = false;
                updateUi();
                return true;
            case MotionEvent.ACTION_CANCEL:
                handler.removeCallbacks(longPress);
                controller.touchUp();
                fingerDown = false;
                updateUi();
                return true;
            default:
                return true;
        }
    }

    private void onTap(long t) {
        int single = settings.getInt(SettingsUtil.TAP_ACTION);
        int dbl = settings.getInt(SettingsUtil.DOUBLE_TAP_ACTION);
        if (single == com.ginkage.wearmouse.input.MouseAction.LEFT_CLICK
                && dbl == com.ginkage.wearmouse.input.MouseAction.DOUBLE_CLICK) {
            // Instant click. A second tap soon after becomes a real double click, even when the
            // fingers are slower than the computer's double-click interval.
            long gap = t - lastInstantTap;
            if (gap > 350 && gap < 800) {
                lastInstantTap = 0;
                act(SettingsUtil.DOUBLE_TAP_ACTION);
            } else {
                lastInstantTap = t;
                act(SettingsUtil.TAP_ACTION);
            }
            return;
        }
        if (pendingSingle != null && t - lastTapAt <= DOUBLE_GAP_MS) {
            handler.removeCallbacks(pendingSingle);
            pendingSingle = null;
            act(SettingsUtil.DOUBLE_TAP_ACTION);
            return;
        }
        lastTapAt = t;
        pendingSingle = () -> {
            pendingSingle = null;
            act(SettingsUtil.TAP_ACTION);
        };
        handler.postDelayed(pendingSingle, DOUBLE_GAP_MS);
    }

    private void finishIfGone() {
        connected = false;
        updateUi();
    }

    private void act(String key) {
        android.util.Log.d("RoundMouse", "gesture " + key + " -> action " + settings.getInt(key));
        controller.perform(settings.getInt(key));
        mouse.performHapticFeedback(android.view.HapticFeedbackConstants.VIRTUAL_KEY,
                android.view.HapticFeedbackConstants.FLAG_IGNORE_GLOBAL_SETTING);
        mouse.animate().scaleX(0.9f).scaleY(0.9f).setDuration(60)
                .withEndAction(() -> mouse.animate().scaleX(1f).scaleY(1f).setDuration(80));
        updateUi();
    }

    private ImageView icon(int res, int tint) {
        ImageView v = new ImageView(this);
        v.setImageResource(res);
        v.setColorFilter(tint);
        return v;
    }

    private void connectLast() {
        String last = settings.getString(SettingsUtil.LAST_DEVICE);
        try {
            BluetoothAdapter a = getSystemService(BluetoothManager.class).getAdapter();
            BluetoothDevice target = last != null ? a.getRemoteDevice(last) : null;
            if (target == null) {
                // First run: pick a paired computer.
                for (BluetoothDevice d : a.getBondedDevices()) {
                    if (d.getBluetoothClass() != null
                            && d.getBluetoothClass().getMajorDeviceClass()
                                    == android.bluetooth.BluetoothClass.Device.Major.COMPUTER) {
                        target = d;
                        break;
                    }
                }
            }
            if (target == null) {
                return;
            }
            hidDataSender.requestConnect(target);
        } catch (RuntimeException e) {
            // Permission missing or bad address: user can connect from the devices screen.
        }
    }

    private void updateUi() {
        boolean paused = controller != null && controller.isUserPaused();
        ring.setColor(connected && !paused ? PURPLE : DIM);
        // Dark mouse while pressed, paused or not connected; white when ready (like WowMouse).
        boolean dark = fingerDown || paused || !connected
                || (controller != null && controller.isDragging());
        android.util.Log.d("RoundMouse", "ui connected=" + connected + " paused=" + paused
                + " finger=" + fingerDown
                + " drag=" + (controller != null && controller.isDragging()));
        mouse.setImageResource(dark ? R.drawable.mouse_hero_pressed : R.drawable.mouse_hero);
        mouse.setAlpha(!connected ? 0.6f : 1f);
        status.setText(!connected ? "Не подключено" : paused ? "Выключено\nудерживайте, чтобы включить" : "");
    }

    private void askPermissions() {
        String[] perms = {
            Manifest.permission.BLUETOOTH_CONNECT,
            Manifest.permission.BLUETOOTH_SCAN,
            Manifest.permission.BLUETOOTH_ADVERTISE
        };
        for (String p : perms) {
            if (checkSelfPermission(p) != PackageManager.PERMISSION_GRANTED) {
                requestPermissions(perms, 1);
                return;
            }
        }
    }

    @Override
    protected void onStart() {
        super.onStart();
        controller.onStart();
    }

    @Override
    protected void onResume() {
        super.onResume();
        controller.reloadSettings();
        connected = hidDataSender.isConnected();
        updateUi();
    }

    @Override
    protected void onStop() {
        controller.onStop();
        super.onStop();
    }

    @Override
    protected void onDestroy() {
        hidDataSender.unregister(this, listener);
        controller.onDestroy(this);
        super.onDestroy();
    }

    @Override
    public boolean onGenericMotionEvent(MotionEvent ev) {
        if (ev.getAction() == MotionEvent.ACTION_SCROLL) {
            float v = ev.getAxisValue(MotionEvent.AXIS_SCROLL);
            if (!controller.isUserPaused()) {
                controller.onRotaryInput(-v * 2);
            }
            return true;
        }
        return super.onGenericMotionEvent(ev);
    }

    /** Full-screen ring drawn along the round edge. */
    static class RingView extends View {
        private final Paint p = new Paint(Paint.ANTI_ALIAS_FLAG);

        RingView(Context c) {
            super(c);
            p.setStyle(Paint.Style.STROKE);
            p.setColor(DIM);
        }

        void setColor(int color) {
            p.setColor(color);
            invalidate();
        }

        @Override
        protected void onDraw(Canvas canvas) {
            float w = Math.min(getWidth(), getHeight());
            float stroke = w / 40f;
            p.setStrokeWidth(stroke);
            canvas.drawCircle(getWidth() / 2f, getHeight() / 2f, w / 2f - stroke / 2f - 1, p);
        }
    }
}
