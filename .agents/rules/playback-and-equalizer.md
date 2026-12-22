---
trigger: model_decision
description: "Apply when modifying PlayerService, audio playback, MediaSession, foreground notifications, AudioFocus, widgets, or equalizer/audio effects."
---

# Playback, Service & Equalizer Rules

- **Foreground service & permissions:** `PlayerService` runs with `android:foregroundServiceType="mediaPlayback"` targeting SDK 36 (`minSdk 24`). Guard foreground notification start/update calls and Bluetooth/audio permissions cleanly across API 24–36.
- **AudioFocus & headset/Bluetooth events:** Handle audio focus loss/gain, ducking, and `ACTION_AUDIO_BECOMING_NOISY` cleanly without leaking listeners or crashing when `MyApp.getService()` is null.
- **AudioEffect / Equalizer safety:** Device OEM implementations of `Equalizer`, `BassBoost`, `Virtualizer`, `PresetReverb`, and `LoudnessEnhancer` frequently throw `RuntimeException`, `IllegalStateException`, or `UnsupportedOperationException`. Always guard attachment, parameter updates, and release calls, and verify regressions with `EqualizerFixVerificationTest`.
- **Broadcast contracts:** Keep `LocalBroadcastManager` actions and extras defined in `Constants.ACTION` synchronized across `PlayerService`, `ActivityMain`, `ActivityNowPlaying`, and `WidgetReceiver`.
- **Serialization compatibility:** Any changes to `EqualizerSetting` (or other Gson-persisted playback state) must remain backward-compatible with saved `SharedPreferences` JSON and preserved in `app/proguard-rules.pro`.
