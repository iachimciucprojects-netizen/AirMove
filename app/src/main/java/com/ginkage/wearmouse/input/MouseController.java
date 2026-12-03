/*
 * Copyright 2018 Google LLC All Rights Reserved.
 *
 * Licensed under the Apache License, Version 2.0 (the "License");
 * you may not use this file except in compliance with the License.
 * You may obtain a copy of the License at
 *
 *      http://www.apache.org/licenses/LICENSE-2.0
 *
 * Unless required by applicable law or agreed to in writing, software
 * distributed under the License is distributed on an "AS IS" BASIS,
 * WITHOUT WARRANTIES OR CONDITIONS OF ANY KIND, either express or implied.
 * See the License for the specific language governing permissions and
 * limitations under the License.
 */

package com.ginkage.wearmouse.input;

import static com.google.common.base.Preconditions.checkNotNull;

import android.bluetooth.BluetoothDevice;
import android.bluetooth.BluetoothProfile;
import android.content.Context;
import android.provider.Settings;
import android.view.MotionEvent;
import android.view.Surface;
import androidx.annotation.MainThread;
import com.ginkage.wearmouse.bluetooth.HidDataSender;
import com.ginkage.wearmouse.input.MouseSensorListener.HandMode;
import com.ginkage.wearmouse.input.MouseSensorListener.MouseButton;
import com.ginkage.wearmouse.input.SettingsUtil.SettingKey;
import com.ginkage.wearmouse.sensors.SensorService;
import com.ginkage.wearmouse.sensors.SensorServiceConnection;

/** Controls the sensor-based Mouse input behaviour for the corresponding UI. */
public class MouseController {

    /** Callback for the UI. */
    public interface Ui {
        /** Called when the connection with the current device has been lost. */
        void onDeviceDisconnected();
    }

    private final HidDataSender.ProfileListener profileListener =
            new HidDataSender.ProfileListener() {
                @Override
                @MainThread
                public void onConnectionStateChanged(BluetoothDevice device, int state) {
                    if (state == BluetoothProfile.STATE_DISCONNECTED) {
                        ui.onDeviceDisconnected();
                    }
                }

                @Override
                @MainThread
                public void onAppStatusChanged(boolean registered) {
                    if (!registered) {
                        ui.onDeviceDisconnected();
                    }
                }

                @Override
                @MainThread
                public void onServiceStateChanged(BluetoothProfile proxy) {}
            };

    private final Ui ui;
    private final SettingsUtil settings;
    private final HidDataSender hidDataSender;
    private final MouseSensorListener sensorListener;
    private final SensorServiceConnection connection;
    private final PinchDetector flickDetector;
    private final PalmFlipDetector palmDetector;
    private final android.os.Handler handler = new android.os.Handler(android.os.Looper.getMainLooper());

    /** USB HID usage IDs for the arrow keys. */
    private static final int KEY_RIGHT_ARROW = 0x4F;
    private static final int KEY_LEFT_ARROW = 0x50;

    /**
     * @param context Activity this controller is bound to.
     * @param ui Callback for receiving the UI updates.
     */
    public MouseController(Context context, Ui ui) {
        this.ui = checkNotNull(ui);
        this.settings = new SettingsUtil(context);
        this.hidDataSender = HidDataSender.getInstance();
        this.vibrator = context.getSystemService(android.os.Vibrator.class);
        this.sensorListener = new MouseSensorListener(hidDataSender);
        this.connection = new SensorServiceConnection(context, this::onServiceConnected);
        this.flickDetector = new PinchDetector(
                        context,
                        this::onPinch);
        this.palmDetector =
                new PalmFlipDetector(
                        context,
                        new PalmFlipDetector.Listener() {
                            @Override
                            public void onTilt(boolean tilted) {
                                palmTilted = tilted;
                                applyPause();
                            }

                            @Override
                            public void onSlide(boolean next) {
                                if (userPaused) {
                                    return;
                                }
                                buzz();
                                perform(settings.getInt(next
                                        ? SettingsUtil.PALM_FLIP_ACTION
                                        : SettingsUtil.PALM_HOLD_ACTION));
                            }
                        });
    }

    /**
     * Should be called in the Activity's (or Fragment's) onCreate() method.
     *
     * @param context The context to register listener with.
     */
    public void onCreate(Context context) {
        sensorListener.onCreate();
        hidDataSender.register(context, profileListener);
    }

    /** Should be called in the Activity's (or Fragment's) onStart() method. */
    public void onStart() {
        connection.bind();
        if (settings.getBoolean(SettingKey.FLICK_CLICK)) {
            flickDetector.start();
        }
        if (settings.getBoolean(SettingKey.PALM_SLIDES)) {
            palmDetector.start();
        }
    }

    /** Should be called in the Activity's (or Fragment's) onStop() method. */
    public void onStop() {
        setDragging(false);
        flickDetector.stop();
        palmDetector.stop();
        connection.unbind();
    }

    /**
     * Should be called in the Activity's (or Fragment's) onDestroy() method.
     *
     * @param context The context to unregister listener with.
     */
    public void onDestroy(Context context) {
        hidDataSender.unregister(context, profileListener);
    }

    /**
     * Should be called from a Mouse Button View's OnTouchListener callback.
     *
     * @param leftButton {@code true} if the event came from the Left mouse button, {@code false} if
     *     it was from the right one.
     * @param event Touch event to react to.
     */
    public void onTouch(MotionEvent event, boolean leftButton) {
        final int action = event.getActionMasked();
        final @MouseButton int button = leftButton ? MouseButton.LEFT : MouseButton.RIGHT;
        if (action == MotionEvent.ACTION_DOWN) {
            sendButtonEvent(button, true);
        } else if (action == MotionEvent.ACTION_UP) {
            sendButtonEvent(button, false);
        }
    }

    /**
     * Should be called when an RSB event is detected.
     *
     * @param delta Movement of the Mouse Wheel.
     */
    public void onRotaryInput(float delta) {
        sensorListener.sendMouseMove(0, 0, delta);
    }

    /** Sends a Left Mouse Button "down" event. */
    public void leftClickAndHold() {
        sendButtonEvent(MouseButton.LEFT, true);
    }

    /** Sends a Right Mouse Button "down" event. */
    public void rightClickAndHold() {
        sendButtonEvent(MouseButton.RIGHT, true);
    }

    private void onPinch(long start) {
        if (userPaused) {
            return; // watch mouse is off
        }
        if (palmDetector.isPalmUp()) {
            // Pinch with the palm up has its own action.
            palmDetector.consume();
            perform(settings.getInt(SettingsUtil.PALM_PINCH_ACTION));
        } else if (sensorListener.flickClick(start)) {
            perform(settings.getInt(SettingsUtil.PINCH_ACTION));
        }
    }

    /** Left button held down by the DRAG action. */
    private boolean dragging;

    public boolean isDragging() {
        return dragging;
    }

    private void setDragging(boolean d) {
        if (dragging == d) {
            return;
        }
        dragging = d;
        sendButtonEvent(MouseButton.LEFT, d);
        if (dragListener != null) {
            dragListener.run();
        }
    }

    private Runnable dragListener;

    /** Called on the main thread whenever dragging starts or stops. */
    public void setDragListener(Runnable r) {
        dragListener = r;
    }

    /** User-chosen pause (from a gesture or the screen). */
    private boolean userPaused;

    public boolean isUserPaused() {
        return userPaused;
    }

    public void setUserPaused(boolean p) {
        userPaused = p;
        if (p) {
            setDragging(false); // never leave the button stuck while the watch is off
        }
        applyPause();
    }

    private boolean palmTilted;

    /** Cursor stops when paused by the user, while the wrist is turned, or when turned off. */
    private void applyPause() {
        sensorListener.setPaused(userPaused || palmTilted
                || !settings.getBoolean(SettingKey.CURSOR_ON));
    }

    /** Re-reads sensitivity, hand and smoothing from settings. */
    public void reloadSettings() {
        sensorListener.setSpeed(settings.getSpeedFactor());
        sensorListener.setHand(settings.getMouseHand());
        sensorListener.setSmoothing(settings.getInt(SettingsUtil.SMOOTHING));
        applyPause();
    }

    /** Hold the cursor still while a finger is on the screen. */
    public void touchDown() {
        sensorListener.freezeForTap();
    }

    public void touchUp() {
        sensorListener.releaseTapFreeze();
    }

    private final android.os.Vibrator vibrator;

    /** Short buzz so the wearer feels that a wrist gesture was recognised. */
    private void buzz() {
        if (vibrator != null) {
            vibrator.vibrate(android.os.VibrationEffect.createOneShot(40,
                    android.os.VibrationEffect.DEFAULT_AMPLITUDE));
        }
    }

    /** Runs a {@link MouseAction}. */
    public void perform(int action) {
        switch (action) {
            case MouseAction.LEFT_CLICK:
                click(MouseButton.LEFT);
                break;
            case MouseAction.DOUBLE_CLICK:
                click(MouseButton.LEFT);
                handler.postDelayed(() -> click(MouseButton.LEFT), 120);
                break;
            case MouseAction.RIGHT_CLICK:
                click(MouseButton.RIGHT);
                break;
            case MouseAction.MIDDLE_CLICK:
                middleClick();
                break;
            case MouseAction.NEXT_SLIDE:
                pressKey(KEY_RIGHT_ARROW);
                break;
            case MouseAction.PREV_SLIDE:
                pressKey(KEY_LEFT_ARROW);
                break;
            case MouseAction.SPACE:
                pressKey(0x2C);
                break;
            case MouseAction.ENTER:
                pressKey(0x28);
                break;
            case MouseAction.ESCAPE:
                pressKey(0x29);
                break;
            case MouseAction.PAUSE:
                setUserPaused(!userPaused);
                break;
            case MouseAction.DRAG:
                setDragging(!dragging);
                break;
            default:
        }
    }

    /** Press, hold ~50 ms (so the computer surely registers it), release. */
    private void click(int button) {
        sendButtonEvent(button, true);
        handler.postDelayed(() -> sendButtonEvent(button, false), 50);
    }

    /** Sends two quick left clicks. */
    public void doubleClick() {
        sensorListener.doubleClick();
    }

    /** Presses and releases one keyboard key (HID usage ID). */
    private void pressKey(int key) {
        hidDataSender.sendKeyboard(0, key, 0, 0, 0, 0, 0);
        handler.postDelayed(() -> hidDataSender.sendKeyboard(0, 0, 0, 0, 0, 0, 0), 40);
    }

    /** Sends a Middle Mouse Button "down" event immediately followed by an "up" event. */
    public void middleClick() {
        sendButtonEvent(MouseButton.MIDDLE, true);
        sendButtonEvent(MouseButton.MIDDLE, false);
    }

    /**
     * Sets the current watch location.
     *
     * @param hand Hand index: left wrist, center (in the hand) or right wrist.
     * @see MouseSensorListener
     */
    public void setMouseHand(@HandMode int hand) {
        settings.putMouseHand(hand);
        sensorListener.setHand(hand);
    }

    /**
     * Get the last used watch location from the last time.
     *
     * @return Hand index.
     * @see MouseSensorListener
     */
    public @HandMode int getMouseHand() {
        return settings.getMouseHand();
    }

    private void onServiceConnected(SensorService service) {
        sensorListener.setLefty(isLefty(service.getApplicationContext()));
        sensorListener.setHand(settings.getMouseHand());
        sensorListener.setSmoothing(settings.getInt(SettingsUtil.SMOOTHING));
        sensorListener.setSpeed(settings.getSpeedFactor());
        applyPause();
        service.startInput(sensorListener, settings.getBoolean(SettingKey.REDUCED_RATE));
    }

    private boolean isLefty(Context context) {
        return Settings.System.getInt(
                        context.getContentResolver(),
                        Settings.System.USER_ROTATION,
                        Surface.ROTATION_0)
                == Surface.ROTATION_180;
    }

    private void sendButtonEvent(int button, boolean state) {
        sensorListener.sendButtonEvent(button, state);
    }
}
