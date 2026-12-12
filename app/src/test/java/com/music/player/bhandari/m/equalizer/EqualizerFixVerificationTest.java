package com.music.player.bhandari.m.equalizer;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertNotNull;
import static org.junit.Assert.assertNull;
import static org.junit.Assert.assertTrue;

import android.app.Activity;
import android.content.Intent;
import android.graphics.Bitmap;
import android.graphics.Canvas;
import android.media.audiofx.AudioEffect;
import android.media.audiofx.BassBoost;
import android.media.audiofx.Equalizer;
import android.media.audiofx.LoudnessEnhancer;
import android.media.audiofx.PresetReverb;
import android.media.audiofx.Virtualizer;
import android.view.View;
import android.widget.FrameLayout;
import android.widget.SeekBar;
import android.widget.Spinner;
import android.widget.TextView;

import androidx.appcompat.app.AppCompatActivity;

import com.music.player.bhandari.m.MyApp;
import com.music.player.bhandari.m.R;
import com.music.player.bhandari.m.activity.ActivityEqualizer;
import com.music.player.bhandari.m.customViews.VerticalSeekBar;
import com.music.player.bhandari.m.model.Constants;
import com.music.player.bhandari.m.service.PlayerService;

import org.junit.After;
import org.junit.Before;
import org.junit.Test;
import org.junit.runner.RunWith;
import org.robolectric.Robolectric;
import org.robolectric.RobolectricTestRunner;
import org.robolectric.RuntimeEnvironment;
import org.robolectric.Shadows;
import org.robolectric.android.controller.ActivityController;
import org.robolectric.annotation.Config;
import org.robolectric.annotation.GraphicsMode;
import org.robolectric.annotation.Implementation;
import org.robolectric.annotation.Implements;

import android.os.Looper;
import org.robolectric.shadows.ShadowLog;

import java.io.File;
import java.io.FileOutputStream;
import java.util.HashMap;
import java.util.Map;
import java.util.UUID;

@RunWith(RobolectricTestRunner.class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(
        sdk = 35,
        qualifiers = "w412dp-h915dp-420dpi",
        shadows = {
                EqualizerFixVerificationTest.ShadowPixelAudioEffect.class,
                EqualizerFixVerificationTest.ShadowPixelEqualizer.class,
                EqualizerFixVerificationTest.ShadowPixelVirtualizer.class,
                EqualizerFixVerificationTest.ShadowPixelBassBoost.class,
                EqualizerFixVerificationTest.ShadowPixelPresetReverb.class,
                EqualizerFixVerificationTest.ShadowPixelLoudnessEnhancer.class
        }
)
public class EqualizerFixVerificationTest {

    private static final int TEST_AUDIO_SESSION_ID = 42;

    @Before
    public void setUp() {
        ShadowLog.stream = System.out;
        ShadowPixelEqualizer.reset();
        ShadowPixelBassBoost.reset();
        ShadowPixelPresetReverb.reset();
        ShadowPixelLoudnessEnhancer.reset();
        MyApp.setService(null);
    }

    @After
    public void tearDown() {
        MyApp.setService(null);
    }

    @Test
    public void equalizerHelperSurvivesUnsupportedVirtualizerAndUsesSessionZeroForReverb() {
        EqualizerHelper helper = new EqualizerHelper(
                RuntimeEnvironment.getApplication(), TEST_AUDIO_SESSION_ID, true);

        assertTrue("Core Equalizer must remain supported even if Virtualizer fails",
                helper.isEqualizerSupported());
        assertNotNull(helper.getEqualizer());
        assertFalse("Virtualizer should gracefully report unsupported",
                helper.isVirtualizerSupported());
        assertNull(helper.getVirtualizer());

        assertTrue("PresetReverb should succeed when created on session 0",
                helper.isReverbSupported());
        assertEquals("PresetReverb must be created on auxiliary session 0",
                0, ShadowPixelPresetReverb.lastSessionId);

        assertTrue(helper.isBassBoostSupported());
        assertTrue(helper.isEnhancerSupported());

        assertEquals((short) 1500, helper.clampBandLevel((short) 2400));
        assertEquals((short) -1500, helper.clampBandLevel((short) -2400));
        assertEquals((short) 500, helper.clampBandLevel((short) 500));

        helper.releaseEqObjects();
        assertTrue(ShadowPixelEqualizer.released);
        assertTrue(ShadowPixelBassBoost.released);
        assertTrue(ShadowPixelPresetReverb.released);
        assertTrue("LoudnessEnhancer must also be released", ShadowPixelLoudnessEnhancer.released);
    }

    @Test
    public void openEqualizerLaunchesBuiltInEqualizerInsteadOfShowingError() {
        EqualizerHelper helper = new EqualizerHelper(
                RuntimeEnvironment.getApplication(), TEST_AUDIO_SESSION_ID, true);
        StubPlayerService stubService = new StubPlayerService(helper, TEST_AUDIO_SESSION_ID);

        Activity hostActivity = Robolectric.buildActivity(AppCompatActivity.class).create().get();
        View rootView = new FrameLayout(hostActivity);

        EqualizerHelper.openEqualizer(hostActivity, stubService, rootView);
        Shadows.shadowOf(Looper.getMainLooper()).idle();

        Intent started = Shadows.shadowOf(hostActivity).getNextStartedActivity();
        assertNotNull("Expected ActivityEqualizer intent to be started", started);
        assertEquals(ActivityEqualizer.class.getName(), started.getComponent().getClassName());
    }

    @Test
    public void activityEqualizerOpensAndRendersCleanlyOnPixel11HalConfiguration() throws Exception {
        MyApp.getPref().edit()
                .putInt(RuntimeEnvironment.getApplication().getString(R.string.pref_theme),
                        Constants.PRIMARY_COLOR.DARK)
                .commit();

        EqualizerHelper helper = new EqualizerHelper(
                RuntimeEnvironment.getApplication(), TEST_AUDIO_SESSION_ID, true);
        StubPlayerService stubService = new StubPlayerService(helper, TEST_AUDIO_SESSION_ID);
        MyApp.setService(stubService);

        ActivityController<ActivityEqualizer> controller =
                Robolectric.buildActivity(ActivityEqualizer.class).setup();
        ActivityEqualizer activity = controller.get();
        Shadows.shadowOf(Looper.getMainLooper()).idle();

        assertFalse("ActivityEqualizer must not finish with error", activity.isFinishing());

        SeekBar virtualizerSeekBar = activity.findViewById(R.id.virtualizer_seekbar);
        SeekBar bassBoostSeekBar = activity.findViewById(R.id.bass_boost_seekbar);
        SeekBar enhanceSeekBar = activity.findViewById(R.id.enhancer_seekbar);
        Spinner reverbSpinner = activity.findViewById(R.id.reverb_spinner);

        assertFalse("Unsupported Virtualizer control should be disabled", virtualizerSeekBar.isEnabled());
        assertEquals(0.4f, virtualizerSeekBar.getAlpha(), 0.01f);
        assertTrue("Supported BassBoost control should be enabled", bassBoostSeekBar.isEnabled());
        assertTrue("Supported Enhancer control should be enabled", enhanceSeekBar.isEnabled());
        assertTrue("Supported Reverb spinner should be enabled", reverbSpinner.isEnabled());

        // Interact with bands and supported audio FX to verify zero crashes and real updates
        ((VerticalSeekBar) activity.findViewById(R.id.equalizer50Hz)).setProgressAndThumb(22);
        ((VerticalSeekBar) activity.findViewById(R.id.equalizer130Hz)).setProgressAndThumb(20);
        ((VerticalSeekBar) activity.findViewById(R.id.equalizer320Hz)).setProgressAndThumb(18);
        ((VerticalSeekBar) activity.findViewById(R.id.equalizer800Hz)).setProgressAndThumb(16);
        ((VerticalSeekBar) activity.findViewById(R.id.equalizer2kHz)).setProgressAndThumb(19);
        ((VerticalSeekBar) activity.findViewById(R.id.equalizer5kHz)).setProgressAndThumb(21);
        ((VerticalSeekBar) activity.findViewById(R.id.equalizer12_5kHz)).setProgressAndThumb(20);
        enhanceSeekBar.setProgress(450);
        bassBoostSeekBar.setProgress(650);
        reverbSpinner.setSelection(1);
        Shadows.shadowOf(Looper.getMainLooper()).idle();

        assertEquals("+6 dB", ((TextView) activity.findViewById(R.id.text50HzGain)).getText().toString());
        assertEquals(Short.valueOf((short) 600), ShadowPixelEqualizer.bandLevels.get((short) 0));
        assertEquals(450, ShadowPixelLoudnessEnhancer.lastTargetGain);
        assertEquals((short) 650, ShadowPixelBassBoost.lastStrength);

        // Render ActivityEqualizer to PNG when screenshot.out property is specified
        String screenshotOut = System.getProperty("screenshot.out");
        if (screenshotOut != null && !screenshotOut.isEmpty()) {
            View decor = activity.getWindow().getDecorView();
            int width = 1080;
            int height = 2400;
            decor.measure(
                    View.MeasureSpec.makeMeasureSpec(width, View.MeasureSpec.EXACTLY),
                    View.MeasureSpec.makeMeasureSpec(height, View.MeasureSpec.EXACTLY));
            decor.layout(0, 0, width, height);

            Bitmap bitmap = Bitmap.createBitmap(width, height, Bitmap.Config.ARGB_8888);
            Canvas canvas = new Canvas(bitmap);
            decor.draw(canvas);

            File outFile = new File(screenshotOut);
            if (outFile.getParentFile() != null) {
                outFile.getParentFile().mkdirs();
            }
            try (FileOutputStream fos = new FileOutputStream(outFile)) {
                bitmap.compress(Bitmap.CompressFormat.PNG, 100, fos);
            }
            assertTrue("Screenshot PNG should be non-empty", outFile.exists() && outFile.length() > 0);
        }

        controller.pause().stop().destroy();
    }

    private static class StubPlayerService extends PlayerService {
        private final EqualizerHelper helper;
        private final int sessionId;

        StubPlayerService(EqualizerHelper helper, int sessionId) {
            this.helper = helper;
            this.sessionId = sessionId;
        }

        @Override
        public EqualizerHelper getEqualizerHelper() {
            return helper;
        }

        @Override
        public int getAudioSessionId() {
            return sessionId;
        }
    }

    @Implements(AudioEffect.class)
    public static class ShadowPixelAudioEffect {
        @Implementation
        protected void __constructor__(UUID type, UUID uuid, int priority, int audioSession) {
        }

        @Implementation
        protected int setEnabled(boolean enabled) {
            return AudioEffect.SUCCESS;
        }

        @Implementation
        protected void release() {
        }

        @Implementation
        protected int getId() {
            return 100;
        }
    }

    @Implements(Equalizer.class)
    public static class ShadowPixelEqualizer extends ShadowPixelAudioEffect {
        static boolean released;
        static final Map<Short, Short> bandLevels = new HashMap<>();

        static void reset() {
            released = false;
            bandLevels.clear();
        }

        @Implementation
        protected void __constructor__(int priority, int audioSession) {
        }

        @Implementation
        @Override
        protected int setEnabled(boolean enabled) {
            return AudioEffect.SUCCESS;
        }

        @Implementation
        protected short[] getBandLevelRange() {
            return new short[]{-1500, 1500};
        }

        @Implementation
        protected short getBand(int frequency) {
            return switch (frequency) {
                case 50000 -> 0;
                case 130000 -> 1;
                case 320000 -> 2;
                case 800000 -> 3;
                case 2000000 -> 4;
                case 5000000 -> 5;
                default -> 6;
            };
        }

        @Implementation
        protected void setBandLevel(short band, short level) {
            bandLevels.put(band, level);
        }

        @Implementation
        @Override
        protected void release() {
            released = true;
        }
    }

    /**
     * Simulates modern Pixel / Android 14-16+ HAL where deprecated Virtualizer is unavailable.
     */
    @Implements(Virtualizer.class)
    public static class ShadowPixelVirtualizer extends ShadowPixelAudioEffect {
        @Implementation
        protected void __constructor__(int priority, int audioSession) {
            throw new RuntimeException(
                    "Cannot initialize effect engine for type: 37cc2c00-dddd-11db-8577-0002a5d5c51b Error: -3");
        }
    }

    @Implements(BassBoost.class)
    public static class ShadowPixelBassBoost extends ShadowPixelAudioEffect {
        static boolean released;
        static short lastStrength;

        static void reset() {
            released = false;
            lastStrength = 0;
        }

        @Implementation
        protected void __constructor__(int priority, int audioSession) {
        }

        @Implementation
        @Override
        protected int setEnabled(boolean enabled) {
            return AudioEffect.SUCCESS;
        }

        @Implementation
        protected void setStrength(short strength) {
            lastStrength = strength;
        }

        @Implementation
        @Override
        protected void release() {
            released = true;
        }
    }

    /**
     * Simulates Android 16+ enforcement where auxiliary PresetReverb fails on non-zero audio sessions
     * and only initializes on output mix session 0.
     */
    @Implements(PresetReverb.class)
    public static class ShadowPixelPresetReverb extends ShadowPixelAudioEffect {
        static int lastSessionId = -1;
        static boolean released;
        static short lastPreset;

        static void reset() {
            lastSessionId = -1;
            released = false;
            lastPreset = 0;
        }

        @Implementation
        protected void __constructor__(int priority, int audioSession) {
            lastSessionId = audioSession;
            if (audioSession != 0) {
                throw new RuntimeException(
                        "Cannot initialize effect engine for type: 47382d60-ddd8-11db-bf3a-0002a5d5c51b Error: -3");
            }
        }

        @Implementation
        @Override
        protected int setEnabled(boolean enabled) {
            return AudioEffect.SUCCESS;
        }

        @Implementation
        protected void setPreset(short preset) {
            lastPreset = preset;
        }

        @Implementation
        @Override
        protected int getId() {
            return 101;
        }

        @Implementation
        @Override
        protected void release() {
            released = true;
        }
    }

    @Implements(LoudnessEnhancer.class)
    public static class ShadowPixelLoudnessEnhancer extends ShadowPixelAudioEffect {
        static boolean released;
        static int lastTargetGain;

        static void reset() {
            released = false;
            lastTargetGain = 0;
        }

        @Implementation
        protected void __constructor__(int audioSession) {
        }

        @Implementation
        @Override
        protected int setEnabled(boolean enabled) {
            return AudioEffect.SUCCESS;
        }

        @Implementation
        protected void setTargetGain(int gainmB) {
            lastTargetGain = gainmB;
        }

        @Implementation
        @Override
        protected void release() {
            released = true;
        }
    }
}
