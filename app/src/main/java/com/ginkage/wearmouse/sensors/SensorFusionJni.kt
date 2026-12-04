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

package com.ginkage.wearmouse.sensors

import com.ginkage.wearmouse.sensors.SensorService.OrientationListener

/**
 * JNI for accessing the native sensor fusion implementation. Initializes the native sensor fusion
 * on construction.
 */
internal class SensorFusionJni(
    calibration: DoubleArray,
    samplingPeriodUs: Int,
    private val listener: OrientationListener,
) {

    // Written by the native code (looked up by name as a "[D" field), so it must remain a
    // double[] field named "orientation". Declared before nativeInit() runs, because the native
    // thread reads it as soon as it starts.
    private val orientation = DoubleArray(4)

    private val nativeSensorFusionPtr: Long = nativeInit(calibration, samplingPeriodUs)

    /** De-initializes the native sensor fusion. Must be called before releasing this object. */
    fun destroy() {
        nativeDestroy(nativeSensorFusionPtr)
    }

    /**
     * Called from the native thread whenever new gyroscope sensor data is available. Looked up by
     * JNI as "onOrientation()V": keep it public (not internal) so the name is not mangled.
     */
    fun onOrientation() {
        listener.onOrientation(orientation)
    }

    private external fun nativeInit(calibration: DoubleArray, samplingPeriodUs: Int): Long

    private external fun nativeDestroy(nativeSensorFusionPtr: Long)

    companion object {
        init {
            System.loadLibrary("sensor_fusion_jni")
        }
    }
}
