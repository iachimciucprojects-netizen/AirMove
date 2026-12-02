import CoreAudio
import Foundation
func devices() -> [AudioDeviceID] {
  var a = AudioObjectPropertyAddress(mSelector: kAudioHardwarePropertyDevices, mScope: kAudioObjectPropertyScopeGlobal, mElement: kAudioObjectPropertyElementMain)
  var size: UInt32 = 0
  AudioObjectGetPropertyDataSize(AudioObjectID(kAudioObjectSystemObject), &a, 0, nil, &size)
  var ids = [AudioDeviceID](repeating: 0, count: Int(size) / MemoryLayout<AudioDeviceID>.size)
  AudioObjectGetPropertyData(AudioObjectID(kAudioObjectSystemObject), &a, 0, nil, &size, &ids)
  return ids
}
func name(_ id: AudioDeviceID) -> String {
  var a = AudioObjectPropertyAddress(mSelector: kAudioObjectPropertyName, mScope: kAudioObjectPropertyScopeGlobal, mElement: kAudioObjectPropertyElementMain)
  var n: CFString = "" as CFString; var s = UInt32(MemoryLayout<CFString>.size)
  AudioObjectGetPropertyData(id, &a, 0, nil, &s, &n); return n as String
}
func setDefault(_ sel: AudioObjectPropertySelector, _ want: String) {
  guard var id = devices().first(where: { name($0) == want }) else { print("not found: \(want)"); return }
  var a = AudioObjectPropertyAddress(mSelector: sel, mScope: kAudioObjectPropertyScopeGlobal, mElement: kAudioObjectPropertyElementMain)
  let r = AudioObjectSetPropertyData(AudioObjectID(kAudioObjectSystemObject), &a, 0, nil, UInt32(MemoryLayout<AudioDeviceID>.size), &id)
  print("\(want): \(r == 0 ? "ok" : "err \(r)")")
}
setDefault(kAudioHardwarePropertyDefaultInputDevice, "MacBook Pro Microphone")
setDefault(kAudioHardwarePropertyDefaultOutputDevice, "MacBook Pro Speakers")
setDefault(kAudioHardwarePropertyDefaultSystemOutputDevice, "MacBook Pro Speakers")
