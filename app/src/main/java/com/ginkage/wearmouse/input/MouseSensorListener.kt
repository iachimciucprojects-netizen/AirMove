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

package com.ginkage.wearmouse.input

import android.os.SystemClock
import android.util.Log
import com.ginkage.wearmouse.bluetooth.MouseReport.MouseDataSender
import com.ginkage.wearmouse.sensors.SensorService
import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.asin
import kotlin.math.atan2
import kotlin.math.max
import kotlin.math.pow

/**
 * Helper class that interprets sensor data and translates it to Mouse data events.
 *
 * @param dataSender Interface to send Mouse data with.
 */
class MouseSensorListener internal constructor(private val dataSender: MouseDataSender) :
    SensorService.OrientationListener {

    object HandMode {
        const val LEFT = 0
        const val CENTER = 1
        const val RIGHT = 2
    }

    object MouseButton {
        const val LEFT = 0
        const val RIGHT = 1
        const val MIDDLE = 2
    }

    internal class ButtonEvent(@JvmField val button: Int, @JvmField val state: Boolean)

    private var stabilizeBias = 16.0

    /**
     * A list of button events that are pending and need to be sent. The oldest event is at the
     * front.
     */
    private val pendingEvents = ArrayList<ButtonEvent>()

    /** Recently sent cursor moves: {uptimeMs, x, y}. Used to undo the drift of a flick. */
    private val history = ArrayDeque<LongArray>()
    /** Cursor is held still until this uptime (after a flick click). */
    @Volatile private var frozenUntil = 0L
    /** While the wrist is turned (slide gesture) the cursor does not move. */
    @Volatile private var paused = false
    /** Sensitivity multiplier applied to cursor movement. */
    @Volatile private var speed = 1.0
    private var undoX = 0
    private var undoY = 0

    private var yaw = 0.0
    private var pitch = 0.0
    private var dYaw = 0.0
    private var dPitch = 0.0
    private var dWheel = 0.0

    /**
     * Whether this is the very first event we received after starting to listen or changing the
     * wrist mode.
     */
    private var firstRead = false

    private var leftButtonPressed = false
    private var rightButtonPressed = false
    private var middleButtonPressed = false
    private var handMode = HandMode.LEFT
    private var stabilize = false
    private var lefty = false

    override fun onOrientation(quaternion: DoubleArray) {
        var q1 = quaternion[0] // X * sin(T/2)
        var q2 = quaternion[1] // Y * sin(T/2)
        val q3 = quaternion[2] // Z * sin(T/2)
        val q0 = quaternion[3] // cos(T/2)

        if (lefty) {
            // Rotate 180 degrees
            q1 = -q1
            q2 = -q2
        }

        if (handMode == HandMode.LEFT) {
            // Rotate 90 degrees counter-clockwise
            val x = q1
            val y = q2
            q1 = -y
            q2 = x
        } else if (handMode == HandMode.RIGHT) {
            // Rotate 90 degrees clockwise
            val x = q1
            val y = q2
            q1 = y
            q2 = -x
        } // else it's CENTER for which we do not need to rotate.

        val yaw = atan2(2 * (q0 * q3 - q1 * q2), 1 - 2 * (q1 * q1 + q3 * q3))
        val pitch = asin(2 * (q0 * q1 + q2 * q3))

        if (yaw.isNaN() || pitch.isNaN()) {
            return
        }

        if (paused) {
            firstRead = true
        }
        if (firstRead) {
            this.yaw = yaw
            this.pitch = pitch
            firstRead = false
        } else {
            val newYaw = highpass(this.yaw, yaw)
            val newPitch = highpass(this.pitch, pitch)

            val dYaw = clamp(this.yaw - newYaw)
            val dPitch = this.pitch - newPitch
            this.yaw = newYaw
            this.pitch = newPitch

            // Accumulate the error locally.
            this.dYaw += dYaw
            this.dPitch += dPitch
        }

        sendCurrentState()
    }

    /** Should be called in the controller's onCreate() method. */
    internal fun onCreate() {
        pendingEvents.clear()
        firstRead = true
        yaw = 0.0
        pitch = 0.0
        dYaw = 0.0
        dPitch = 0.0
    }

    /**
     * Enqueue a button press event.
     *
     * @param button Button index, one of [MouseButton].
     * @param state `true` if the button is pressed, `false` otherwise.
     */
    internal fun sendButtonEvent(button: Int, state: Boolean) {
        synchronized(pendingEvents) { pendingEvents.add(ButtonEvent(button, state)) }
    }

    /**
     * Finger touched the screen: put the cursor back where it was just before (the hand moves when
     * the finger approaches) and hold it still until [releaseTapFreeze].
     */
    internal fun freezeForTap() {
        val now = SystemClock.uptimeMillis()
        synchronized(history) {
            var sx = 0
            var sy = 0
            for (h in history) {
                if (h[0] >= now - 150) {
                    sx += h[1].toInt()
                    sy += h[2].toInt()
                }
            }
            history.clear()
            undoX = -sx
            undoY = -sy
        }
        frozenUntil = now + 10_000
    }

    /** Finger lifted: keep still a little longer so the click lands, then follow the hand again. */
    internal fun releaseTapFreeze() {
        frozenUntil = SystemClock.uptimeMillis() + 150
    }

    /** Stops (true) or resumes (false) cursor movement; buttons still work. */
    internal fun setPaused(paused: Boolean) {
        this.paused = paused
        if (paused) {
            dYaw = 0.0
            dPitch = 0.0
        }
    }

    internal fun setSpeed(speed: Double) {
        this.speed = speed
    }

    internal fun isPaused(): Boolean = paused

    /** Two quick left clicks. */
    internal fun doubleClick() {
        sendButtonEvent(MouseButton.LEFT, true)
        sendButtonEvent(MouseButton.LEFT, false)
        sendButtonEvent(MouseButton.LEFT, true)
        sendButtonEvent(MouseButton.LEFT, false)
    }

    /**
     * Left click caused by a wrist flick: moves the cursor back to where it was just before the
     * flick started, holds it still briefly, and clicks.
     *
     * @param spikeStartMs uptime when the flick acceleration began.
     */
    internal fun flickClick(spikeStartMs: Long): Boolean {
        synchronized(history) {
            // A pinch only counts if the cursor was (almost) still just before it:
            // people aim first, stop, then pinch. Shocks while moving are arm motion.
            var before = 0
            for (h in history) {
                if (h[0] >= spikeStartMs - 350 && h[0] < spikeStartMs) {
                    before += abs(h[1].toInt()) + abs(h[2].toInt())
                }
            }
            if (before > STILL_PX) {
                Log.d("FlickClick", "rejected: cursor moved " + before + "px before")
                return false
            }
            Log.d("FlickClick", "accepted: cursor moved " + before + "px before")
            var sx = 0
            var sy = 0
            for (h in history) {
                if (h[0] >= spikeStartMs - 120) {
                    sx += h[1].toInt()
                    sy += h[2].toInt()
                }
            }
            history.clear()
            undoX = -sx
            undoY = -sy
        }
        frozenUntil = SystemClock.uptimeMillis() + 300
        return true
    }

    /**
     * Adjust the enqueued Mouse data with an offset.
     *
     * @param x Extra displacement along X axis.
     * @param y Extra displacement along Y axis.
     * @param wheel Extra Wheel rotation.
     */
    internal fun sendMouseMove(x: Double, y: Double, wheel: Double) {
        dYaw += x / CURSOR_SPEED
        dPitch += y / CURSOR_SPEED
        dWheel += wheel
    }

    /**
     * Sets the current watch location: left/right wrist, or in the hand.
     *
     * @param hand One of [HandMode].
     */
    internal fun setHand(hand: Int) {
        handMode = hand
        firstRead = true
    }

    /** Smoothing level 0 (off) .. 4 (strongest). */
    internal fun setSmoothing(level: Int) {
        stabilize = level > 0
        stabilizeBias = 8.0 * max(1, level)
    }

    /**
     * Set the pointer stabilization setting state.
     *
     * @param stabilize `true` if pointer stabilization is enabled, `false` otherwise.
     */
    internal fun setStabilize(stabilize: Boolean) {
        this.stabilize = stabilize
    }

    /**
     * Sets the "lefty" mode for the mouse data. This inverts all movements along Y axis.
     *
     * @param isLefty `true` if "lefty" mode is active, `false` if not.
     */
    internal fun setLefty(isLefty: Boolean) {
        lefty = isLefty
    }

    /** Applies an adaptive high-pass filter if stabilization is on; otherwise returns newVal. */
    private fun highpass(oldVal: Double, newVal: Double): Double {
        if (!stabilize) {
            return newVal
        }
        val delta = clamp(oldVal - newVal)
        val alpha = max(0.0, 1 - (abs(delta) * CURSOR_SPEED / stabilizeBias).pow(3))
        return newVal + alpha * delta
    }

    /**
     * Returns `true` if we couldn't send the full displacement in one go (if it didn't fit in one
     * byte), `false` otherwise.
     */
    private fun sendCurrentState(): Boolean {
        var overflow = false
        if (SystemClock.uptimeMillis() < frozenUntil) {
            // Hold the cursor still around a flick click, but apply the undo move.
            dYaw = 0.0
            dPitch = 0.0
            val ux: Int
            val uy: Int
            synchronized(history) {
                ux = undoX.coerceIn(-127, 127)
                uy = undoY.coerceIn(-127, 127)
                undoX -= ux
                undoY -= uy
            }
            val z = Math.round(dWheel).coerceIn(-127L, 127L).toByte()
            dWheel -= z
            sendData(ux.toByte(), uy.toByte(), z)
            return false
        }
        val k = CURSOR_SPEED * speed
        var dX = dYaw * k
        var dY = dPitch * k
        var dZ = dWheel

        // Scale the shift down to fit the protocol.
        if (dX > 127) {
            dY *= 127.0 / dX
            dX = 127.0
            overflow = true
        }
        if (dX < -127) {
            dY *= -127.0 / dX
            dX = -127.0
            overflow = true
        }
        if (dY > 127) {
            dX *= 127.0 / dY
            dY = 127.0
            overflow = true
        }
        if (dY < -127) {
            dX *= -127.0 / dY
            dY = -127.0
            overflow = true
        }
        if (dZ > 127) {
            dZ = 127.0
            overflow = true
        }
        if (dZ < -127) {
            dZ = -127.0
            overflow = true
        }

        // Math.round (half up, NaN -> 0), then narrow like a Java (byte) cast.
        val x = Math.round(dX).toByte()
        val y = Math.round(dY).toByte()
        val z = Math.round(dZ).toByte()
        sendData(x, y, z)
        if (x.toInt() != 0 || y.toInt() != 0) {
            val now = SystemClock.uptimeMillis()
            synchronized(history) {
                history.addLast(longArrayOf(now, x.toLong(), y.toLong()))
                while (history.isNotEmpty() && now - history.first()[0] > 1000) {
                    history.removeFirst()
                }
            }
        }

        // Only subtract the part of the error that was already sent.
        if (x.toInt() != 0) {
            dYaw -= x / k
        }
        if (y.toInt() != 0) {
            dPitch -= y / k
        }
        if (z.toInt() != 0) {
            dWheel -= z
        }

        return overflow
    }

    private fun sendData(x: Byte, y: Byte, wheel: Byte) {
        synchronized(pendingEvents) {
            if (pendingEvents.isNotEmpty()) {
                val event = pendingEvents.removeAt(0)
                when (event.button) {
                    MouseButton.LEFT -> leftButtonPressed = event.state
                    MouseButton.RIGHT -> rightButtonPressed = event.state
                    MouseButton.MIDDLE -> middleButtonPressed = event.state
                }
            }
        }

        dataSender.sendMouse(
            leftButtonPressed, rightButtonPressed, middleButtonPressed,
            x.toInt(), y.toInt(), wheel.toInt(),
        )
    }

    companion object {
        private const val CURSOR_SPEED = 1024.0 / (PI / 4)
        /** Max cursor travel (px) in the 350 ms before a pinch for it to count as a click. */
        private const val STILL_PX = 25

        private fun clamp(value: Double): Double {
            var v = value
            while (v <= -PI) {
                v += 2 * PI
            }
            while (v >= PI) {
                v -= 2 * PI
            }
            return v
        }
    }
}
