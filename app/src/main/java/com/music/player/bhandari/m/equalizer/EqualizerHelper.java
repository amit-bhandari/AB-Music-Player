package com.music.player.bhandari.m.equalizer;

import android.app.Activity;
import android.content.ContentValues;
import android.content.Context;
import android.content.Intent;
import android.database.Cursor;
import android.media.audiofx.AudioEffect;
import android.media.audiofx.BassBoost;
import android.media.audiofx.EnvironmentalReverb;
import android.media.audiofx.Equalizer;
import android.media.audiofx.LoudnessEnhancer;
import android.media.audiofx.PresetReverb;
import android.media.audiofx.Virtualizer;
import android.util.Log;
import android.view.View;
import android.widget.Toast;

import com.google.android.material.snackbar.Snackbar;
import com.google.gson.Gson;
import com.music.player.bhandari.m.DBHelper.DbHelperEqualizer;
import com.music.player.bhandari.m.MyApp;
import com.music.player.bhandari.m.R;
import com.music.player.bhandari.m.activity.ActivityEqualizer;
import com.music.player.bhandari.m.service.PlayerService;

/**
 * Copyright 2017 Amit Bhandari AB
 * <p>
 * Licensed under the Apache License, Version 2.0 (the "License");
 * you may not use this file except in compliance with the License.
 * You may obtain a copy of the License at
 * <p>
 * http://www.apache.org/licenses/LICENSE-2.0
 * <p>
 * Unless required by applicable law or agreed to in writing, software
 * distributed under the License is distributed on an "AS IS" BASIS,
 * WITHOUT WARRANTIES OR CONDITIONS OF ANY KIND, either express or implied.
 * See the License for the specific language governing permissions and
 * limitations under the License.
 */

public class EqualizerHelper {

    private static final String TAG = "EqualizerHelper";

    private final Context mContext;

    private Equalizer equalizer;
    private Virtualizer virtualizer;
    private BassBoost bassBoost;
    private EnvironmentalReverb environmentalReverb;
    private PresetReverb presetReverb;
    private LoudnessEnhancer loudnessEnhancer;

    private short[] bandLevelRange;
    private boolean isEqualizerSupported;
    private boolean isVirtualizerStrengthSupported;
    private boolean isBassBoostStrengthSupported;
    private boolean effectsEnabled;
    private int currentReverbPreset;

    private final DbHelperEqualizer dbHelperEqualizer;

    public EqualizerHelper(Context context, int audioSessionId, boolean equalizerEnabled) {
        mContext = context;
        dbHelperEqualizer = new DbHelperEqualizer(context);
        effectsEnabled = equalizerEnabled;

        if (audioSessionId <= 0) {
            Log.w(TAG, "Invalid audioSessionId (" + audioSessionId + "); skipping session audio effects");
            isEqualizerSupported = false;
            return;
        }

        try {
            equalizer = new Equalizer(0, audioSessionId);
            enableEffect(equalizer, equalizerEnabled, "Equalizer");
            bandLevelRange = equalizer.getBandLevelRange();
            isEqualizerSupported = true;
        } catch (Exception e) {
            Log.w(TAG, "Equalizer effect not supported on this device", e);
            releaseEffect(equalizer);
            equalizer = null;
            bandLevelRange = null;
            isEqualizerSupported = false;
        }

        try {
            virtualizer = new Virtualizer(0, audioSessionId);
            enableEffect(virtualizer, equalizerEnabled, "Virtualizer");
            isVirtualizerStrengthSupported = virtualizer.getStrengthSupported();
        } catch (Exception e) {
            Log.w(TAG, "Virtualizer effect not supported on this device", e);
            releaseEffect(virtualizer);
            virtualizer = null;
            isVirtualizerStrengthSupported = false;
        }

        try {
            bassBoost = new BassBoost(0, audioSessionId);
            enableEffect(bassBoost, equalizerEnabled, "BassBoost");
            isBassBoostStrengthSupported = bassBoost.getStrengthSupported();
        } catch (Exception e) {
            Log.w(TAG, "BassBoost effect not supported on this device", e);
            releaseEffect(bassBoost);
            bassBoost = null;
            isBassBoostStrengthSupported = false;
        }

        // Reverb is an auxiliary output-mix effect and must be instantiated on audio session 0
        // (requires MODIFY_AUDIO_SETTINGS) and attached to MediaPlayer via attachAuxEffect().
        // Prefer EnvironmentalReverb for audible, tunable room/hall presets, falling back to
        // PresetReverb on devices whose audio HAL only implements PresetReverb.
        try {
            environmentalReverb = new EnvironmentalReverb(1, 0);
            enableEffect(environmentalReverb, false, "EnvironmentalReverb");
        } catch (Exception e) {
            Log.w(TAG, "EnvironmentalReverb not supported on this device, falling back to PresetReverb", e);
            releaseEffect(environmentalReverb);
            environmentalReverb = null;
        }

        if (environmentalReverb == null) {
            try {
                presetReverb = new PresetReverb(1, 0);
                enableEffect(presetReverb, false, "PresetReverb");
            } catch (Exception e) {
                Log.w(TAG, "PresetReverb effect not supported on this device", e);
                releaseEffect(presetReverb);
                presetReverb = null;
            }
        }

        try {
            loudnessEnhancer = new LoudnessEnhancer(audioSessionId);
            enableEffect(loudnessEnhancer, equalizerEnabled, "LoudnessEnhancer");
        } catch (Exception e) {
            Log.w(TAG, "LoudnessEnhancer effect not supported on this device", e);
            releaseEffect(loudnessEnhancer);
            loudnessEnhancer = null;
        }
    }

    private void enableEffect(AudioEffect effect, boolean enabled, String name) {
        if (effect == null) {
            return;
        }
        int status = effect.setEnabled(enabled);
        if (status != AudioEffect.SUCCESS) {
            Log.w(TAG, name + ".setEnabled(" + enabled + ") returned status " + status);
        }
    }

    public void setEffectsEnabled(boolean enabled) {
        effectsEnabled = enabled;
        tryEnableEffect(equalizer, enabled, "Equalizer");
        tryEnableEffect(virtualizer, enabled, "Virtualizer");
        tryEnableEffect(bassBoost, enabled, "BassBoost");
        boolean enableReverb = enabled && currentReverbPreset > 0;
        tryEnableEffect(environmentalReverb, enableReverb, "EnvironmentalReverb");
        tryEnableEffect(presetReverb, enableReverb, "PresetReverb");
        tryEnableEffect(loudnessEnhancer, enabled, "LoudnessEnhancer");
    }

    public boolean isEffectsEnabled() {
        return effectsEnabled;
    }

    private void tryEnableEffect(AudioEffect effect, boolean enabled, String name) {
        if (effect == null) {
            return;
        }
        try {
            enableEffect(effect, enabled, name);
        } catch (Exception e) {
            Log.w(TAG, "Unable to toggle " + name + " enabled=" + enabled, e);
        }
    }

    public void applyReverbPreset(int reverbIndex) {
        int normalized = (reverbIndex >= 0 && reverbIndex <= 6) ? reverbIndex : 0;
        currentReverbPreset = normalized;

        if (environmentalReverb != null) {
            if (normalized == 0) {
                enableEffect(environmentalReverb, false, "EnvironmentalReverb");
            } else {
                applyEnvironmentalReverbPreset(normalized);
                enableEffect(environmentalReverb, effectsEnabled, "EnvironmentalReverb");
            }
            return;
        }

        if (presetReverb != null) {
            short preset = switch (normalized) {
                case 1 -> PresetReverb.PRESET_LARGEHALL;
                case 2 -> PresetReverb.PRESET_LARGEROOM;
                case 3 -> PresetReverb.PRESET_MEDIUMHALL;
                case 4 -> PresetReverb.PRESET_MEDIUMROOM;
                case 5 -> PresetReverb.PRESET_SMALLROOM;
                case 6 -> PresetReverb.PRESET_PLATE;
                default -> PresetReverb.PRESET_NONE;
            };
            presetReverb.setPreset(preset);
            enableEffect(presetReverb, effectsEnabled && normalized > 0, "PresetReverb");
        }
    }

    private void applyEnvironmentalReverbPreset(int presetIndex) {
        // Tuned within OpenSL ES 1.0.1 / AOSP EnvironmentalReverb parameter bounds so each preset
        // produces a clearly audible, distinct room/hall acoustic signature.
        switch (presetIndex) {
            case 1 -> // Large Hall
                    configureEnvironmentalReverb((short) 0, (short) -300, 3200, (short) 700,
                            (short) -200, 25, (short) 0, 40, (short) 1000, (short) 1000);
            case 2 -> // Large Room
                    configureEnvironmentalReverb((short) -100, (short) -400, 1800, (short) 750,
                            (short) -300, 18, (short) -100, 28, (short) 900, (short) 900);
            case 3 -> // Medium Hall
                    configureEnvironmentalReverb((short) -100, (short) -350, 2200, (short) 720,
                            (short) -250, 20, (short) -100, 32, (short) 950, (short) 950);
            case 4 -> // Medium Room
                    configureEnvironmentalReverb((short) -200, (short) -500, 1200, (short) 800,
                            (short) -400, 12, (short) -200, 20, (short) 850, (short) 850);
            case 5 -> // Small Room
                    configureEnvironmentalReverb((short) -250, (short) -600, 600, (short) 850,
                            (short) -450, 8, (short) -250, 12, (short) 800, (short) 800);
            case 6 -> // Plate
                    configureEnvironmentalReverb((short) 0, (short) -100, 1600, (short) 950,
                            (short) -150, 5, (short) 0, 10, (short) 1000, (short) 1000);
            default -> {
            }
        }
    }

    private void configureEnvironmentalReverb(
            short roomLevel,
            short roomHFLevel,
            int decayTime,
            short decayHFRatio,
            short reflectionsLevel,
            int reflectionsDelay,
            short reverbLevel,
            int reverbDelay,
            short diffusion,
            short density) {
        environmentalReverb.setRoomLevel(roomLevel);
        environmentalReverb.setRoomHFLevel(roomHFLevel);
        environmentalReverb.setDecayTime(decayTime);
        environmentalReverb.setDecayHFRatio(decayHFRatio);
        environmentalReverb.setReflectionsLevel(reflectionsLevel);
        environmentalReverb.setReflectionsDelay(reflectionsDelay);
        environmentalReverb.setReverbLevel(reverbLevel);
        environmentalReverb.setReverbDelay(reverbDelay);
        environmentalReverb.setDiffusion(diffusion);
        environmentalReverb.setDensity(density);
    }

    public int getReverbEffectId() {
        if (environmentalReverb != null) {
            return environmentalReverb.getId();
        }
        if (presetReverb != null) {
            return presetReverb.getId();
        }
        return 0;
    }

    public boolean isUsingEnvironmentalReverb() {
        return environmentalReverb != null;
    }

    public void releaseEqObjects() {
        releaseEffect(equalizer);
        releaseEffect(virtualizer);
        releaseEffect(bassBoost);
        releaseEffect(environmentalReverb);
        releaseEffect(presetReverb);
        releaseEffect(loudnessEnhancer);

        equalizer = null;
        virtualizer = null;
        bassBoost = null;
        environmentalReverb = null;
        presetReverb = null;
        loudnessEnhancer = null;
        bandLevelRange = null;
        isEqualizerSupported = false;
        isVirtualizerStrengthSupported = false;
        isBassBoostStrengthSupported = false;
        effectsEnabled = false;
        currentReverbPreset = 0;
    }

    private void releaseEffect(AudioEffect effect) {
        if (effect != null) {
            try {
                effect.release();
            } catch (Exception ignored) {
            }
        }
    }

    public short clampBandLevel(short levelMb) {
        if (bandLevelRange != null && bandLevelRange.length >= 2) {
            if (levelMb < bandLevelRange[0]) return bandLevelRange[0];
            if (levelMb > bandLevelRange[1]) return bandLevelRange[1];
        }
        return levelMb;
    }

    public static short sliderLevelToMillibels(int sliderLevel) {
        if (sliderLevel == 16) {
            return 0;
        } else if (sliderLevel < 16) {
            return (sliderLevel == 0) ? (short) -1500 : (short) (-(16 - sliderLevel) * 100);
        } else {
            return (short) ((sliderLevel - 16) * 100);
        }
    }

    public static String formatGainDb(short levelMb) {
        int db = levelMb / 100;
        if (db > 0) {
            return "+" + db + " dB";
        }
        return db + " dB";
    }

    public static void openEqualizer(Activity activity, PlayerService playerService, View rootView) {
        Intent intent = new Intent(AudioEffect.ACTION_DISPLAY_AUDIO_EFFECT_CONTROL_PANEL);
        intent.putExtra(AudioEffect.EXTRA_PACKAGE_NAME, activity.getPackageName());
        intent.putExtra(AudioEffect.EXTRA_CONTENT_TYPE, AudioEffect.CONTENT_TYPE_MUSIC);
        if (playerService != null) {
            int sessionId = playerService.getAudioSessionId();
            if (sessionId > 0) {
                intent.putExtra(AudioEffect.EXTRA_AUDIO_SESSION, sessionId);
            }
        }

        boolean preferSystemEqu = MyApp.getPref().getBoolean(
                activity.getString(R.string.pref_prefer_system_equ), false);
        if (preferSystemEqu && intent.resolveActivity(activity.getPackageManager()) != null) {
            try {
                // Disable built-in effects so they do not conflict with the system panel
                if (playerService != null && playerService.getEqualizerHelper() != null) {
                    playerService.getEqualizerHelper().setEffectsEnabled(false);
                }
                activity.startActivityForResult(intent, 0);
                return;
            } catch (Exception e) {
                Log.w(TAG, "Failed to launch system equalizer, falling back to built-in equalizer", e);
            }
        }

        // show app equalizer
        if (playerService != null
                && playerService.getEqualizerHelper() != null
                && playerService.getEqualizerHelper().isEqualizerSupported()) {
            playerService.getEqualizerHelper().setEffectsEnabled(
                    MyApp.getPref().getBoolean("pref_equ_enabled", true));
            activity.startActivity(new Intent(activity, ActivityEqualizer.class));
        } else if (rootView != null) {
            Snackbar.make(rootView, R.string.error_equ_not_supported, Snackbar.LENGTH_SHORT).show();
        } else {
            Toast.makeText(activity.getApplicationContext(),
                    R.string.error_equ_not_supported, Toast.LENGTH_SHORT).show();
        }
    }

    public Equalizer getEqualizer() {
        return equalizer;
    }

    public Virtualizer getVirtualizer() {
        return virtualizer;
    }

    public BassBoost getBassBoost() {
        return bassBoost;
    }

    public LoudnessEnhancer getEnhancer() {
        return loudnessEnhancer;
    }

    public EnvironmentalReverb getEnvironmentalReverb() {
        return environmentalReverb;
    }

    public PresetReverb getPresetReverb() {
        return presetReverb;
    }

    public boolean isVirtualizerSupported() {
        return virtualizer != null && isVirtualizerStrengthSupported;
    }

    public boolean isBassBoostSupported() {
        return bassBoost != null && isBassBoostStrengthSupported;
    }

    public boolean isReverbSupported() {
        return environmentalReverb != null || presetReverb != null;
    }

    public boolean isEnhancerSupported() {
        return loudnessEnhancer != null;
    }

    //general equ setting is stored in shared preference to reemove db complications and calls
    public void storeLastEquSetting(EqualizerSetting equSetting) {
        String jsonSetting = new Gson().toJson(equSetting);
        MyApp.getPref().edit().putString(mContext.getString(R.string.pref_last_equ_setting), jsonSetting).apply();
    }

    public EqualizerSetting getLastEquSetting() {
        String jsonString = MyApp.getPref().getString(mContext.getString(R.string.pref_last_equ_setting), "");
        return new Gson().fromJson(jsonString, EqualizerSetting.class);
    }

    public String[] getPresetList() {
        Cursor cursor = dbHelperEqualizer.getReadableDatabase().rawQuery("select * from " + DbHelperEqualizer.TABLE_NAME, null);
        int size = cursor.getCount();
        String[] array = new String[size];

        int index = 0;
        while (cursor.moveToNext()) {
            array[index] = cursor.getString(cursor.getColumnIndex(DbHelperEqualizer.EQU_PRESET_NAME));
            index++;
        }
        cursor.close();
        return array;
    }

    public void insertPreset(String preset_name, EqualizerSetting equalizerSetting) {
        ContentValues values = new ContentValues();
        values.put(DbHelperEqualizer.EQU_PRESET_NAME, preset_name);
        values.put(DbHelperEqualizer.EQU_SETTING_STRING, new Gson().toJson(equalizerSetting));

        dbHelperEqualizer.getWritableDatabase().insert(DbHelperEqualizer.TABLE_NAME, null, values);
    }

    public EqualizerSetting getPreset(String preset_name) {
        String condition = DbHelperEqualizer.EQU_PRESET_NAME + "=" + "'" + preset_name.replace("'", "''") + "'";
        String[] columnsToReturn = {DbHelperEqualizer.EQU_PRESET_NAME, DbHelperEqualizer.EQU_SETTING_STRING};

        Cursor cursor = dbHelperEqualizer.getReadableDatabase().query(DbHelperEqualizer.TABLE_NAME, columnsToReturn, condition, null, null, null, null);

        if (cursor != null && cursor.getCount() > 0) {
            cursor.moveToFirst();
            String jsonString = cursor.getString(cursor.getColumnIndex(DbHelperEqualizer.EQU_SETTING_STRING));
            EqualizerSetting equalizerSetting = new Gson().fromJson(jsonString, EqualizerSetting.class);
            cursor.close();
            return equalizerSetting;
        } else {
            if (cursor != null) {
                cursor.close();
            }
            return new EqualizerSetting();
        }
    }

    public boolean isEqualizerSupported() {
        return isEqualizerSupported && equalizer != null;
    }

    public void setEqualizerSupported(boolean equalizerSupported) {
        isEqualizerSupported = equalizerSupported;
    }
}
