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

import java.util.Locale

/** Simple 3D vector class with a string representation and some math operations. */
internal class Vector {
    @JvmField var x = 0.0
    @JvmField var y = 0.0
    @JvmField var z = 0.0

    fun set(s: String): Vector {
        val values = s.split(",")
        return set(values[0].toDouble(), values[1].toDouble(), values[2].toDouble())
    }

    fun reset() {
        set(0.0, 0.0, 0.0)
    }

    fun set(x: Double, y: Double, z: Double): Vector {
        this.x = x
        this.y = y
        this.z = z
        return this
    }

    fun set(v: Vector): Vector = set(v.x, v.y, v.z)

    fun add(v: Vector): Vector {
        x += v.x
        y += v.y
        z += v.z
        return this
    }

    fun subtract(v: Vector): Vector {
        x -= v.x
        y -= v.y
        z -= v.z
        return this
    }

    fun square(): Vector {
        x *= x
        y *= y
        z *= z
        return this
    }

    fun sqrt(): Vector {
        x = kotlin.math.sqrt(x)
        y = kotlin.math.sqrt(y)
        z = kotlin.math.sqrt(z)
        return this
    }

    fun multiply(a: Double): Vector {
        x *= a
        y *= a
        z *= a
        return this
    }

    fun divide(a: Double): Vector {
        x /= a
        y /= a
        z /= a
        return this
    }

    override fun toString(): String =
        String.format(Locale.getDefault(), "%.08f,%.08f,%.08f", x, y, z)
}
