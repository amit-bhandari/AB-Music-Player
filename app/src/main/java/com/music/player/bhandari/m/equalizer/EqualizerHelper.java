package com.music.player.bhandari.m.equalizer;

import android.app.Activity;
import android.content.ContentValues;
import android.content.Context;
import android.content.Intent;
import android.database.Cursor;
import android.media.audiofx.AudioEffect;
import android.media.audiofx.BassBoost;
import android.media.audiofx.Equalizer;
import android.media.audiofx.LoudnessEnhancer;
import android.media.audiofx.PresetReverb;
import android.media.audiofx.Virtualizer;
import android.util.Log;
import android.view.View;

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
    private PresetReverb presetReverb;
    private LoudnessEnhancer loudnessEnhancer;

    private boolean isEqualizerSupported;

    private final DbHelperEqualizer dbHelperEqualizer;

    public EqualizerHelper(Context context, int audioSessionId, boolean equalizerEnabled) {
        mContext = context;
        dbHelperEqualizer = new DbHelperEqualizer(context);

        try {
            equalizer = new Equalizer(0, audioSessionId);
            equalizer.setEnabled(equalizerEnabled);
            isEqualizerSupported = true;
        } catch (Exception e) {
            Log.w(TAG, "Equalizer effect not supported on this device", e);
            equalizer = null;
            isEqualizerSupported = false;
        }

        try {
            virtualizer = new Virtualizer(0, audioSessionId);
            virtualizer.setEnabled(equalizerEnabled);
        } catch (Exception e) {
            Log.w(TAG, "Virtualizer effect not supported on this device", e);
            virtualizer = null;
        }

        try {
            bassBoost = new BassBoost(0, audioSessionId);
            bassBoost.setEnabled(equalizerEnabled);
        } catch (Exception e) {
            Log.w(TAG, "BassBoost effect not supported on this device", e);
            bassBoost = null;
        }

        // PresetReverb is an auxiliary effect and must be instantiated on audio session 0
        // and attached to MediaPlayer via attachAuxEffect().
        try {
            presetReverb = new PresetReverb(0, 0);
            presetReverb.setEnabled(equalizerEnabled);
        } catch (Exception e) {
            Log.w(TAG, "PresetReverb effect not supported on this device", e);
            presetReverb = null;
        }

        try {
            loudnessEnhancer = new LoudnessEnhancer(audioSessionId);
            loudnessEnhancer.setEnabled(equalizerEnabled);
        } catch (Exception e) {
            Log.w(TAG, "LoudnessEnhancer effect not supported on this device", e);
            loudnessEnhancer = null;
        }
    }

    public void releaseEqObjects() {
        releaseEffect(equalizer);
        releaseEffect(virtualizer);
        releaseEffect(bassBoost);
        releaseEffect(presetReverb);
        releaseEffect(loudnessEnhancer);

        equalizer = null;
        virtualizer = null;
        bassBoost = null;
        presetReverb = null;
        loudnessEnhancer = null;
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
        if (equalizer == null) {
            return levelMb;
        }
        try {
            short[] range = equalizer.getBandLevelRange();
            if (range != null && range.length >= 2) {
                if (levelMb < range[0]) return range[0];
                if (levelMb > range[1]) return range[1];
            }
        } catch (Exception ignored) {
        }
        return levelMb;
    }

    public static void openEqualizer(Activity activity, PlayerService playerService, View rootView) {
        Intent intent = new Intent(AudioEffect.ACTION_DISPLAY_AUDIO_EFFECT_CONTROL_PANEL);
        intent.putExtra(AudioEffect.EXTRA_PACKAGE_NAME, activity.getPackageName());
        intent.putExtra(AudioEffect.EXTRA_CONTENT_TYPE, AudioEffect.CONTENT_TYPE_MUSIC);
        if (playerService != null) {
            int sessionId = playerService.getAudioSessionId();
            if (sessionId != AudioEffect.ERROR_BAD_VALUE) {
                intent.putExtra(AudioEffect.EXTRA_AUDIO_SESSION, sessionId);
            }
        }

        boolean preferSystemEqu = MyApp.getPref().getBoolean(
                activity.getString(R.string.pref_prefer_system_equ), false);
        if (preferSystemEqu && intent.resolveActivity(activity.getPackageManager()) != null) {
            try {
                // show system equalizer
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
            activity.startActivity(new Intent(activity, ActivityEqualizer.class));
        } else if (rootView != null) {
            Snackbar.make(rootView, R.string.error_equ_not_supported, Snackbar.LENGTH_SHORT).show();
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

    public PresetReverb getPresetReverb() {
        return presetReverb;
    }

    public boolean isVirtualizerSupported() {
        return virtualizer != null;
    }

    public boolean isBassBoostSupported() {
        return bassBoost != null;
    }

    public boolean isReverbSupported() {
        return presetReverb != null;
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
        return isEqualizerSupported;
    }

    public void setEqualizerSupported(boolean equalizerSupported) {
        isEqualizerSupported = equalizerSupported;
    }
}
