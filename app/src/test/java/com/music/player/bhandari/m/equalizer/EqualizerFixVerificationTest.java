package com.music.player.bhandari.m.equalizer;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertNotNull;
import static org.junit.Assert.assertNull;
import static org.junit.Assert.assertTrue;

import android.Manifest;
import android.app.Activity;
import android.content.Intent;
import android.content.pm.ActivityInfo;
import android.content.pm.PackageInfo;
import android.content.pm.PackageManager;
import android.content.pm.ResolveInfo;
import android.media.audiofx.AudioEffect;
import android.media.audiofx.BassBoost;
import android.media.audiofx.EnvironmentalReverb;
import android.media.audiofx.Equalizer;
import android.media.audiofx.LoudnessEnhancer;
import android.media.audiofx.PresetReverb;
import android.media.audiofx.Virtualizer;
import android.os.Looper;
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
import org.robolectric.annotation.Implementation;
import org.robolectric.annotation.Implements;
import org.robolectric.shadows.ShadowLog;
import org.robolectric.shadows.ShadowToast;

import java.io.PrintStream;
import java.util.Arrays;
import java.util.HashMap;
import java.util.Map;
import java.util.UUID;

@RunWith(RobolectricTestRunner.class)
@Config(
        sdk = 35,
        shadows = {
                EqualizerFixVerificationTest.ShadowPixelAudioEffect.class,
                EqualizerFixVerificationTest.ShadowPixelEqualizer.class,
                EqualizerFixVerificationTest.ShadowPixelVirtualizer.class,
                EqualizerFixVerificationTest.ShadowPixelBassBoost.class,
                EqualizerFixVerificationTest.ShadowPixelEnvironmentalReverb.class,
                EqualizerFixVerificationTest.ShadowPixelPresetReverb.class,
                EqualizerFixVerificationTest.ShadowPixelLoudnessEnhancer.class
        }
)
public class EqualizerFixVerificationTest {

    private static final int TEST_AUDIO_SESSION_ID = 42;
    private PrintStream previousLogStream;

    @Before
    public void setUp() {
        previousLogStream = ShadowLog.stream;
        ShadowPixelEqualizer.reset();
        ShadowPixelBassBoost.reset();
        ShadowPixelEnvironmentalReverb.reset();
        ShadowPixelPresetReverb.reset();
        ShadowPixelLoudnessEnhancer.reset();
        MyApp.setService(null);
        MyApp.getPref().edit().clear().commit();
    }

    @After
    public void tearDown() {
        MyApp.setService(null);
        ShadowLog.stream = previousLogStream;
    }

    @Test
    public void manifestDeclaresModifyAudioSettingsPermission() throws Exception {
        PackageInfo info = RuntimeEnvironment.getApplication()
                .getPackageManager()
                .getPackageInfo(
                        RuntimeEnvironment.getApplication().getPackageName(),
                        PackageManager.GET_PERMISSIONS);
        assertNotNull(info.requestedPermissions);
        assertTrue(
                "MODIFY_AUDIO_SETTINGS is required for auxiliary reverb on session 0",
                Arrays.asList(info.requestedPermissions).contains(Manifest.permission.MODIFY_AUDIO_SETTINGS));
    }

    @Test
    public void equalizerHelperPrefersEnvironmentalReverbOnSessionZeroAndSurvivesUnsupportedVirtualizer() {
        EqualizerHelper helper = new EqualizerHelper(
                RuntimeEnvironment.getApplication(), TEST_AUDIO_SESSION_ID, true);

        assertTrue("Core Equalizer must remain supported even if Virtualizer fails",
                helper.isEqualizerSupported());
        assertNotNull(helper.getEqualizer());
        assertFalse("Virtualizer should gracefully report unsupported",
                helper.isVirtualizerSupported());
        assertNull(helper.getVirtualizer());

        assertTrue("EnvironmentalReverb should succeed when created on session 0 with MODIFY_AUDIO_SETTINGS",
                helper.isReverbSupported());
        assertTrue(helper.isUsingEnvironmentalReverb());
        assertEquals("EnvironmentalReverb must be created on auxiliary session 0",
                0, ShadowPixelEnvironmentalReverb.lastSessionId);
        assertEquals(202, helper.getReverbEffectId());
        assertNull("PresetReverb fallback should not be created when EnvironmentalReverb succeeds",
                helper.getPresetReverb());

        assertTrue(helper.isBassBoostSupported());
        assertTrue(helper.isEnhancerSupported());

        assertEquals((short) 1500, helper.clampBandLevel((short) 2400));
        assertEquals((short) -1500, helper.clampBandLevel((short) -2400));
        assertEquals((short) 500, helper.clampBandLevel((short) 500));

        helper.applyReverbPreset(1); // Large Hall
        assertTrue(ShadowPixelEnvironmentalReverb.lastEnabled);
        assertEquals(3200, ShadowPixelEnvironmentalReverb.lastDecayTime);
        assertEquals((short) 0, ShadowPixelEnvironmentalReverb.lastRoomLevel);

        helper.applyReverbPreset(0); // None
        assertFalse(ShadowPixelEnvironmentalReverb.lastEnabled);

        helper.releaseEqObjects();
        assertFalse("isEqualizerSupported must be false after releaseEqObjects",
                helper.isEqualizerSupported());
        assertTrue(ShadowPixelEqualizer.released);
        assertTrue(ShadowPixelBassBoost.released);
        assertTrue(ShadowPixelEnvironmentalReverb.released);
        assertTrue("LoudnessEnhancer must also be released", ShadowPixelLoudnessEnhancer.released);
    }

    @Test
    public void equalizerHelperFallsBackToPresetReverbWhenEnvironmentalReverbUnsupported() {
        ShadowPixelEnvironmentalReverb.throwOnInit = true;

        EqualizerHelper helper = new EqualizerHelper(
                RuntimeEnvironment.getApplication(), TEST_AUDIO_SESSION_ID, true);

        assertTrue(helper.isReverbSupported());
        assertFalse(helper.isUsingEnvironmentalReverb());
        assertNull(helper.getEnvironmentalReverb());
        assertNotNull(helper.getPresetReverb());
        assertEquals(0, ShadowPixelPresetReverb.lastSessionId);
        assertEquals(101, helper.getReverbEffectId());

        helper.applyReverbPreset(6); // Plate
        assertEquals(PresetReverb.PRESET_PLATE, ShadowPixelPresetReverb.lastPreset);
        assertTrue(ShadowPixelPresetReverb.lastEnabled);

        helper.applyReverbPreset(0); // None
        assertEquals(PresetReverb.PRESET_NONE, ShadowPixelPresetReverb.lastPreset);
        assertFalse(ShadowPixelPresetReverb.lastEnabled);

        helper.releaseEqObjects();
        assertTrue(ShadowPixelPresetReverb.released);
    }

    @Test
    public void equalizerHelperRejectsInvalidAudioSessionId() {
        EqualizerHelper helper = new EqualizerHelper(
                RuntimeEnvironment.getApplication(), 0, true);
        assertFalse(helper.isEqualizerSupported());
        assertNull(helper.getEqualizer());
        assertNull(helper.getEnvironmentalReverb());
        assertNull(helper.getPresetReverb());
    }

    @Test
    public void equalizerHelperReleasesEffectWhenSetEnabledThrows() {
        ShadowPixelBassBoost.throwOnSetEnabled = true;

        EqualizerHelper helper = new EqualizerHelper(
                RuntimeEnvironment.getApplication(), TEST_AUDIO_SESSION_ID, true);

        assertTrue(helper.isEqualizerSupported());
        assertFalse(helper.isBassBoostSupported());
        assertNull(helper.getBassBoost());
        assertTrue("BassBoost native handle must be released when setEnabled throws",
                ShadowPixelBassBoost.released);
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
    public void openEqualizerUsesSystemPanelWhenPreferredAndResolvableAndFallsBackOtherwise() {
        MyApp.getPref().edit()
                .putBoolean(RuntimeEnvironment.getApplication().getString(R.string.pref_prefer_system_equ), true)
                .commit();

        EqualizerHelper helper = new EqualizerHelper(
                RuntimeEnvironment.getApplication(), TEST_AUDIO_SESSION_ID, true);
        StubPlayerService stubService = new StubPlayerService(helper, TEST_AUDIO_SESSION_ID);
        Activity hostActivity = Robolectric.buildActivity(AppCompatActivity.class).create().get();
        View rootView = new FrameLayout(hostActivity);

        // No system panel installed -> falls back to built-in ActivityEqualizer
        EqualizerHelper.openEqualizer(hostActivity, stubService, rootView);
        Intent fallback = Shadows.shadowOf(hostActivity).getNextStartedActivity();
        assertNotNull(fallback);
        assertEquals(ActivityEqualizer.class.getName(), fallback.getComponent().getClassName());
        assertTrue(ShadowPixelEqualizer.lastEnabled);

        // Register a mock system equalizer panel -> launches system panel with extras & disables built-in FX
        Intent panelFilter = new Intent(AudioEffect.ACTION_DISPLAY_AUDIO_EFFECT_CONTROL_PANEL);
        ResolveInfo resolveInfo = new ResolveInfo();
        resolveInfo.activityInfo = new ActivityInfo();
        resolveInfo.activityInfo.packageName = "com.android.musicfx";
        resolveInfo.activityInfo.name = "com.android.musicfx.ControlPanelEffect";
        Shadows.shadowOf(hostActivity.getPackageManager()).addResolveInfoForIntent(panelFilter, resolveInfo);

        EqualizerHelper.openEqualizer(hostActivity, stubService, rootView);
        Intent systemIntent = Shadows.shadowOf(hostActivity).getNextStartedActivity();
        assertNotNull(systemIntent);
        assertEquals(AudioEffect.ACTION_DISPLAY_AUDIO_EFFECT_CONTROL_PANEL, systemIntent.getAction());
        assertEquals(hostActivity.getPackageName(), systemIntent.getStringExtra(AudioEffect.EXTRA_PACKAGE_NAME));
        assertEquals(AudioEffect.CONTENT_TYPE_MUSIC, systemIntent.getIntExtra(AudioEffect.EXTRA_CONTENT_TYPE, -1));
        assertEquals(TEST_AUDIO_SESSION_ID, systemIntent.getIntExtra(AudioEffect.EXTRA_AUDIO_SESSION, -1));
        assertFalse("Built-in effects should be disabled when launching system EQ",
                ShadowPixelEqualizer.lastEnabled);
    }

    @Test
    public void openEqualizerShowsToastFallbackWhenNullServiceAndNullRootView() {
        Activity hostActivity = Robolectric.buildActivity(AppCompatActivity.class).create().get();
        EqualizerHelper.openEqualizer(hostActivity, null, null);
        Shadows.shadowOf(Looper.getMainLooper()).idle();

        assertNull(Shadows.shadowOf(hostActivity).getNextStartedActivity());
        assertEquals(
                hostActivity.getString(R.string.error_equ_not_supported),
                ShadowToast.getTextOfLatestToast());
    }

    @Test
    public void playerServiceApplyMediaPlayerEqAppliesAllSevenDistinctBandsAndOptionalFx() {
        ShadowPixelEqualizer.bandRange = new short[]{-1000, 1000};
        EqualizerHelper helper = new EqualizerHelper(
                RuntimeEnvironment.getApplication(), TEST_AUDIO_SESSION_ID, true);

        EqualizerSetting setting = new EqualizerSetting();
        setting.setFiftyHertz(18);                // +200 mB
        setting.setOneThirtyHertz(19);            // +300 mB
        setting.setThreeTwentyHertz(20);          // +400 mB
        setting.setEightHundredHertz(21);         // +500 mB
        setting.setTwoKilohertz(22);              // +600 mB
        setting.setFiveKilohertz(23);             // +700 mB
        setting.setTwelvePointFiveKilohertz(31);  // +1500 mB -> clamped to +1000 mB
        setting.setBassBoost(550);
        setting.setEnhancement(350);
        setting.setVirtualizer(700);
        setting.setReverb(2);                     // Large Room
        helper.storeLastEquSetting(setting);

        TestablePlayerService service = new TestablePlayerService(helper, TEST_AUDIO_SESSION_ID);
        service.applyMediaPlayerEQ();

        assertEquals(Short.valueOf((short) 200), ShadowPixelEqualizer.bandLevels.get((short) 0));
        assertEquals(Short.valueOf((short) 300), ShadowPixelEqualizer.bandLevels.get((short) 1));
        assertEquals(Short.valueOf((short) 400), ShadowPixelEqualizer.bandLevels.get((short) 2));
        assertEquals(Short.valueOf((short) 500), ShadowPixelEqualizer.bandLevels.get((short) 3));
        assertEquals(Short.valueOf((short) 600), ShadowPixelEqualizer.bandLevels.get((short) 4));
        assertEquals(Short.valueOf((short) 700), ShadowPixelEqualizer.bandLevels.get((short) 5));
        assertEquals(Short.valueOf((short) 1000), ShadowPixelEqualizer.bandLevels.get((short) 6));
        assertEquals((short) 550, ShadowPixelBassBoost.lastStrength);
        assertEquals(350, ShadowPixelLoudnessEnhancer.lastTargetGain);
        assertTrue(ShadowPixelEnvironmentalReverb.lastEnabled);
        assertEquals(1800, ShadowPixelEnvironmentalReverb.lastDecayTime);
        assertEquals(2, service.lastReverbSendPreset);
    }

    @Test
    public void activityEqualizerOpensAdjustsClampsResetsAndRestoresCleanly() {
        ShadowPixelEqualizer.bandRange = new short[]{-1000, 1000};
        MyApp.getPref().edit()
                .putInt(RuntimeEnvironment.getApplication().getString(R.string.pref_theme),
                        Constants.PRIMARY_COLOR.DARK)
                .commit();

        EqualizerHelper helper = new EqualizerHelper(
                RuntimeEnvironment.getApplication(), TEST_AUDIO_SESSION_ID, true);
        TestablePlayerService stubService = new TestablePlayerService(helper, TEST_AUDIO_SESSION_ID);
        MyApp.setService(stubService);

        ActivityController<ActivityEqualizer> controller =
                Robolectric.buildActivity(ActivityEqualizer.class).setup();
        ActivityEqualizer activity = controller.get();
        Shadows.shadowOf(Looper.getMainLooper()).idle();

        assertFalse("ActivityEqualizer must not finish with error", activity.isFinishing());

        SeekBar virtualizerSeekBar = activity.findViewById(R.id.virtualizer_seekbar);
        TextView virtualizerMinus = activity.findViewById(R.id.textView2);
        TextView virtualizerPlus = activity.findViewById(R.id.textView3);
        SeekBar bassBoostSeekBar = activity.findViewById(R.id.bass_boost_seekbar);
        SeekBar enhanceSeekBar = activity.findViewById(R.id.enhancer_seekbar);
        Spinner reverbSpinner = activity.findViewById(R.id.reverb_spinner);

        assertFalse("Unsupported Virtualizer control should be disabled", virtualizerSeekBar.isEnabled());
        assertEquals(0.4f, virtualizerSeekBar.getAlpha(), 0.01f);
        assertEquals(0.4f, virtualizerMinus.getAlpha(), 0.01f);
        assertEquals(0.4f, virtualizerPlus.getAlpha(), 0.01f);
        assertTrue("Supported BassBoost control should be enabled", bassBoostSeekBar.isEnabled());
        assertTrue("Supported Enhancer control should be enabled", enhanceSeekBar.isEnabled());
        assertTrue("Supported Reverb spinner should be enabled", reverbSpinner.isEnabled());

        // Adjust 50Hz beyond narrow device range (+15 dB -> clamped to +10 dB)
        ((VerticalSeekBar) activity.findViewById(R.id.equalizer50Hz)).setProgressAndThumb(31);
        enhanceSeekBar.setProgress(450);
        bassBoostSeekBar.setProgress(650);
        reverbSpinner.setSelection(1);
        Shadows.shadowOf(Looper.getMainLooper()).idle();

        assertEquals("+10 dB", ((TextView) activity.findViewById(R.id.text50HzGain)).getText().toString());
        assertEquals(Short.valueOf((short) 1000), ShadowPixelEqualizer.bandLevels.get((short) 0));
        assertEquals(450, ShadowPixelLoudnessEnhancer.lastTargetGain);
        assertEquals((short) 650, ShadowPixelBassBoost.lastStrength);
        assertTrue(ShadowPixelEnvironmentalReverb.lastEnabled);
        assertEquals(3200, ShadowPixelEnvironmentalReverb.lastDecayTime);
        assertEquals(1, stubService.lastReverbSendPreset);

        // Pause saves settings and marks app not visible
        controller.pause();
        assertFalse(MyApp.isAppVisible);
        EqualizerSetting saved = helper.getLastEquSetting();
        assertNotNull(saved);
        assertEquals(31, saved.getFiftyHertz());
        assertEquals(450, saved.getEnhancement());
        assertEquals(650, saved.getBassBoost());
        assertEquals(1, saved.getReverb());

        // Test Reset All invokes fixed applyCurrentEQSettings() cleanly even with null Virtualizer
        controller.resume();
        activity.findViewById(R.id.resetAllButton).performClick();
        Shadows.shadowOf(Looper.getMainLooper()).idle();

        assertEquals("0 dB", ((TextView) activity.findViewById(R.id.text50HzGain)).getText().toString());
        assertEquals(Short.valueOf((short) 0), ShadowPixelEqualizer.bandLevels.get((short) 0));
        assertEquals(0, ShadowPixelLoudnessEnhancer.lastTargetGain);
        assertEquals((short) 0, ShadowPixelBassBoost.lastStrength);
        assertFalse(ShadowPixelEnvironmentalReverb.lastEnabled);
        assertEquals(0, stubService.lastReverbSendPreset);

        controller.pause().stop().destroy();
    }

    @Test
    public void activityEqualizerFinishesEarlyWhenServiceUnavailable() {
        MyApp.setService(null);
        ActivityController<ActivityEqualizer> controller =
                Robolectric.buildActivity(ActivityEqualizer.class).create();
        assertTrue("ActivityEqualizer should finish when service is null", controller.get().isFinishing());
        assertEquals(
                RuntimeEnvironment.getApplication().getString(R.string.error_equ_not_supported),
                ShadowToast.getTextOfLatestToast());
    }

    private static void assertModifyAudioSettingsDeclared() {
        try {
            PackageInfo info = RuntimeEnvironment.getApplication()
                    .getPackageManager()
                    .getPackageInfo(
                            RuntimeEnvironment.getApplication().getPackageName(),
                            PackageManager.GET_PERMISSIONS);
            boolean hasPerm = info.requestedPermissions != null
                    && Arrays.asList(info.requestedPermissions)
                            .contains(Manifest.permission.MODIFY_AUDIO_SETTINGS);
            if (!hasPerm) {
                throw new RuntimeException(
                        "Cannot initialize effect engine without MODIFY_AUDIO_SETTINGS Error: -1");
            }
        } catch (PackageManager.NameNotFoundException e) {
            throw new RuntimeException(e);
        }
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

    private static class TestablePlayerService extends PlayerService {
        private final int sessionId;
        int lastReverbSendPreset = -1;

        TestablePlayerService(EqualizerHelper helper, int sessionId) {
            this.mEqualizerHelper = helper;
            this.sessionId = sessionId;
        }

        @Override
        public EqualizerHelper getEqualizerHelper() {
            return mEqualizerHelper;
        }

        @Override
        public int getAudioSessionId() {
            return sessionId;
        }

        @Override
        public void updateReverbSendLevel(int reverbPreset) {
            lastReverbSendPreset = reverbPreset;
            super.updateReverbSendLevel(reverbPreset);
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
        static boolean lastEnabled;
        static short[] bandRange = new short[]{-1500, 1500};
        static final Map<Short, Short> bandLevels = new HashMap<>();

        static void reset() {
            released = false;
            lastEnabled = false;
            bandRange = new short[]{-1500, 1500};
            bandLevels.clear();
        }

        @Implementation
        protected void __constructor__(int priority, int audioSession) {
        }

        @Implementation
        @Override
        protected int setEnabled(boolean enabled) {
            lastEnabled = enabled;
            return AudioEffect.SUCCESS;
        }

        @Implementation
        protected short[] getBandLevelRange() {
            return bandRange;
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
        static boolean strengthSupported = true;
        static boolean throwOnSetEnabled;
        static short lastStrength;

        static void reset() {
            released = false;
            strengthSupported = true;
            throwOnSetEnabled = false;
            lastStrength = 0;
        }

        @Implementation
        protected void __constructor__(int priority, int audioSession) {
        }

        @Implementation
        @Override
        protected int setEnabled(boolean enabled) {
            if (throwOnSetEnabled) {
                throw new IllegalStateException("Simulated setEnabled failure");
            }
            return AudioEffect.SUCCESS;
        }

        @Implementation
        protected boolean getStrengthSupported() {
            return strengthSupported;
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

    @Implements(EnvironmentalReverb.class)
    public static class ShadowPixelEnvironmentalReverb extends ShadowPixelAudioEffect {
        static int lastSessionId = -1;
        static boolean throwOnInit;
        static boolean released;
        static boolean lastEnabled;
        static short lastRoomLevel;
        static int lastDecayTime;

        static void reset() {
            lastSessionId = -1;
            throwOnInit = false;
            released = false;
            lastEnabled = false;
            lastRoomLevel = -9000;
            lastDecayTime = 0;
        }

        @Implementation
        protected void __constructor__(int priority, int audioSession) {
            lastSessionId = audioSession;
            if (throwOnInit) {
                throw new RuntimeException("EnvironmentalReverb unsupported");
            }
            if (audioSession != 0) {
                throw new RuntimeException("Auxiliary EnvironmentalReverb requires session 0");
            }
            assertModifyAudioSettingsDeclared();
        }

        @Implementation
        @Override
        protected int setEnabled(boolean enabled) {
            lastEnabled = enabled;
            return AudioEffect.SUCCESS;
        }

        @Implementation
        protected void setRoomLevel(short room) {
            lastRoomLevel = room;
        }

        @Implementation
        protected void setRoomHFLevel(short roomHF) {
        }

        @Implementation
        protected void setDecayTime(int decayTime) {
            lastDecayTime = decayTime;
        }

        @Implementation
        protected void setDecayHFRatio(short decayHFRatio) {
        }

        @Implementation
        protected void setReflectionsLevel(short reflectionsLevel) {
        }

        @Implementation
        protected void setReflectionsDelay(int reflectionsDelay) {
        }

        @Implementation
        protected void setReverbLevel(short reverbLevel) {
        }

        @Implementation
        protected void setReverbDelay(int reverbDelay) {
        }

        @Implementation
        protected void setDiffusion(short diffusion) {
        }

        @Implementation
        protected void setDensity(short density) {
        }

        @Implementation
        @Override
        protected int getId() {
            return 202;
        }

        @Implementation
        @Override
        protected void release() {
            released = true;
        }
    }

    /**
     * Simulates Android 16+ enforcement where auxiliary PresetReverb fails on non-zero audio sessions
     * and requires MODIFY_AUDIO_SETTINGS when created on output mix session 0.
     */
    @Implements(PresetReverb.class)
    public static class ShadowPixelPresetReverb extends ShadowPixelAudioEffect {
        static int lastSessionId = -1;
        static boolean released;
        static boolean lastEnabled;
        static short lastPreset;

        static void reset() {
            lastSessionId = -1;
            released = false;
            lastEnabled = false;
            lastPreset = 0;
        }

        @Implementation
        protected void __constructor__(int priority, int audioSession) {
            lastSessionId = audioSession;
            if (audioSession != 0) {
                throw new RuntimeException(
                        "Cannot initialize effect engine for type: 47382d60-ddd8-11db-bf3a-0002a5d5c51b Error: -3");
            }
            assertModifyAudioSettingsDeclared();
        }

        @Implementation
        @Override
        protected int setEnabled(boolean enabled) {
            lastEnabled = enabled;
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
