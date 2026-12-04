# Native sensor fusion: JNI looks up SensorFusionJni.onOrientation() and the field
# "orientation" by name, so keep that class whole.
-keepclasseswithmembers class * {
    native <methods>;
}
-keep class com.ginkage.wearmouse.sensors.SensorFusionJni { *; }

# Hidden Bluetooth APIs reached by reflection (BluetoothUtils.setScanMode).
-dontwarn android.bluetooth.**
