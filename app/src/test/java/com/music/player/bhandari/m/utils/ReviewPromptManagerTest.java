package com.music.player.bhandari.m.utils;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertNotNull;
import static org.junit.Assert.assertNull;
import static org.junit.Assert.assertTrue;

import android.app.Activity;
import android.content.Context;
import android.content.SharedPreferences;

import com.music.player.bhandari.m.MyApp;
import com.music.player.bhandari.m.R;
import com.music.player.bhandari.m.model.Constants;
import com.music.player.bhandari.m.model.PlaylistManager;
import com.music.player.bhandari.m.model.dataItem;

import org.junit.After;
import org.junit.Before;
import org.junit.Test;
import org.junit.runner.RunWith;
import org.robolectric.Robolectric;
import org.robolectric.RobolectricTestRunner;
import org.robolectric.RuntimeEnvironment;
import org.robolectric.annotation.Config;

import java.util.TimeZone;
import java.util.concurrent.atomic.AtomicBoolean;
import java.util.concurrent.atomic.AtomicInteger;
import java.util.concurrent.atomic.AtomicReference;

@RunWith(RobolectricTestRunner.class)
@Config(sdk = 35)
public class ReviewPromptManagerTest {

    private static final long HOUR_MS = 60L * 60L * 1000L;
    private static final long DAY_MS = ReviewPromptManager.DAY_MS;
    // 2026-01-01 12:00:00 UTC
    private static final long BASE_TIME_MS = 1767268800000L;

    private Context context;
    private SharedPreferences appraterPrefs;
    private SharedPreferences defaultPrefs;
    private Activity activity;

    private long fakeNowMs;
    private long fakeVersionCode;
    private boolean fakeLauncherResult;
    private AtomicInteger launchCallCount;

    @Before
    public void setUp() {
        context = RuntimeEnvironment.getApplication();
        appraterPrefs = context.getSharedPreferences(ReviewPromptManager.PREFS_APPRATER, Context.MODE_PRIVATE);
        defaultPrefs = MyApp.getPref();
        appraterPrefs.edit().clear().commit();
        defaultPrefs.edit().clear().commit();
        ReviewPromptManager.resetInstanceForTesting();

        activity = Robolectric.buildActivity(Activity.class).create().get();
        fakeNowMs = BASE_TIME_MS;
        fakeVersionCode = 100L;
        fakeLauncherResult = true;
        launchCallCount = new AtomicInteger(0);
    }

    @After
    public void tearDown() {
        ReviewPromptManager.resetInstanceForTesting();
        appraterPrefs.edit().clear().commit();
        defaultPrefs.edit().clear().commit();
    }

    private ReviewPromptManager createManager() {
        return ReviewPromptManager.createForTesting(
                appraterPrefs,
                defaultPrefs,
                () -> fakeNowMs,
                () -> TimeZone.getTimeZone("UTC"),
                () -> fakeVersionCode,
                (act, safetyProvider, listener) -> {
                    launchCallCount.incrementAndGet();
                    ReviewPromptManager.ReviewSafetyContext current = safetyProvider.get();
                    if (current == null || !current.isSafeToPrompt()) {
                        listener.onAbortedUnsafe();
                        return;
                    }
                    listener.onFlowCompleted(fakeLauncherResult);
                }
        );
    }

    private ReviewPromptManager.ReviewSafetyContext safeContext() {
        return new ReviewPromptManager.ReviewSafetyContext(
                true,   // activityResumed
                false,  // activityFinishing
                false,  // activityDestroyed
                true,   // appVisible
                true,   // windowHasFocus
                true,   // libraryNonEmpty
                false,  // searchOpened
                false,  // drawerOpen
                false,  // appLocked
                false   // launchedFromNotificationDeepLink
        );
    }

    @Test
    public void milestone1_ignoresShortClipsNegativeTrackIdsAndRepeatOneSpoofing() {
        ReviewPromptManager manager = createManager();
        manager.recordAppLaunched();

        // Short clips (< 30,000 ms) must be completely ignored.
        for (int i = 0; i < 15; i++) {
            manager.recordTrackCompletion(i + 1L, 29_999L);
        }
        assertEquals(0L, manager.getNaturalCompletedTrackCount());
        assertEquals(0, manager.getDistinctCompletedTrackCount());
        assertEquals(0, manager.getActiveListeningDayCount());
        assertNull(manager.getPendingMilestone());

        // Repeat One on a single track across 4 distinct days and 12 completions must NOT arm.
        for (int day = 0; day < 4; day++) {
            fakeNowMs = BASE_TIME_MS + day * DAY_MS;
            for (int play = 0; play < 3; play++) {
                manager.recordTrackCompletion(101L, 180_000L);
            }
        }
        assertEquals(12L, manager.getNaturalCompletedTrackCount());
        assertEquals(1, manager.getDistinctCompletedTrackCount());
        // Day tracking stops once Milestone 1's 3-day threshold is reached (M6).
        assertEquals(3, manager.getActiveListeningDayCount());
        assertNull("Repeat One on 1 track must not arm Milestone 1", manager.getPendingMilestone());

        // Negative trackId must not count toward distinct completed track IDs.
        manager.recordTrackCompletion(-1L, 60_000L);
        assertEquals(1, manager.getDistinctCompletedTrackCount());
        assertNull(manager.getPendingMilestone());

        // Adding a 2nd distinct track is still < 3 distinct tracks.
        manager.recordTrackCompletion(102L, 30_000L);
        assertEquals(2, manager.getDistinctCompletedTrackCount());
        assertNull(manager.getPendingMilestone());

        // Adding the 3rd distinct track (>= 30_000 ms) satisfies all conditions and arms Milestone 1.
        manager.recordTrackCompletion(103L, 30_000L);
        assertEquals(3, manager.getDistinctCompletedTrackCount());
        assertEquals(ReviewPromptManager.Milestone.MULTI_DAY_LISTENING, manager.getPendingMilestone());
    }

    @Test
    public void milestone1_requiresThreeDistinctCalendarDaysAndCapsStoredTrackIdsAtThree() {
        ReviewPromptManager manager = createManager();
        manager.recordAppLaunched();

        // 10 tracks across 5 distinct IDs all on Day 0 -> should not arm yet, and distinct set caps at 3.
        for (int i = 0; i < 10; i++) {
            manager.recordTrackCompletion(10L + (i % 5), 120_000L);
        }
        assertEquals(10L, manager.getNaturalCompletedTrackCount());
        assertEquals(3, manager.getDistinctCompletedTrackCount());
        assertEquals(1, manager.getActiveListeningDayCount());
        assertNull(manager.getPendingMilestone());

        // Day 1 -> 2 days, still not enough.
        fakeNowMs = BASE_TIME_MS + DAY_MS;
        manager.recordTrackCompletion(11L, 120_000L);
        assertEquals(2, manager.getActiveListeningDayCount());
        assertNull(manager.getPendingMilestone());

        // Day 2 -> 3 distinct calendar days, arms Milestone 1.
        fakeNowMs = BASE_TIME_MS + 2 * DAY_MS;
        manager.recordTrackCompletion(12L, 120_000L);
        assertEquals(3, manager.getActiveListeningDayCount());
        assertEquals(ReviewPromptManager.Milestone.MULTI_DAY_LISTENING, manager.getPendingMilestone());
    }

    @Test
    public void milestone2_favoritesThresholdAndHeartToggleNonSpoofingWithSqlite() {
        ReviewPromptManager manager = createManager();
        ReviewPromptManager.setInstanceForTesting(manager);

        PlaylistManager pm = PlaylistManager.getInstance(context);
        for (long id = 1; id <= 6; id++) {
            dataItem item = new dataItem(
                    id, "Song " + id, 1L, "Artist", 1L, "Album",
                    "2026", "/tmp/song" + id + ".mp3", "180000", (int) id
            );
            pm.addEntryToMusicTable(item);
        }

        // Toggling heart/unheart on the same track 6 times must NOT spoof >= 5 favorites.
        for (int i = 0; i < 6; i++) {
            pm.addSongToFav(1L);
            assertNull("Single track toggled should never reach 5 favs", manager.getPendingMilestone());
            pm.RemoveFromFavNew(1L);
        }

        // Favorite 4 distinct tracks -> still < 5.
        for (long id = 1; id <= 4; id++) {
            pm.addSongToFav(id);
        }
        assertNull(manager.getPendingMilestone());

        // 5th distinct favorite -> arms Milestone 2.
        pm.addSongToFav(5L);
        assertEquals(ReviewPromptManager.Milestone.LIBRARY_CURATION, manager.getPendingMilestone());
    }

    @Test
    public void milestone2_savedQueueAndPlaylistThreshold() {
        ReviewPromptManager manager = createManager();

        manager.recordQueueSavedAsPlaylist(2);
        assertNull(manager.getPendingMilestone());

        manager.recordQueueSavedAsPlaylist(3);
        assertEquals(ReviewPromptManager.Milestone.LIBRARY_CURATION, manager.getPendingMilestone());

        // Also test user playlist track count path on a fresh manager.
        appraterPrefs.edit().clear().commit();
        ReviewPromptManager playlistManager = createManager();
        playlistManager.recordUserPlaylistTrackCount(2L);
        assertNull(playlistManager.getPendingMilestone());
        playlistManager.recordUserPlaylistTrackCount(3L);
        assertEquals(ReviewPromptManager.Milestone.LIBRARY_CURATION, playlistManager.getPendingMilestone());
    }

    @Test
    public void milestone3_smartPlaylistPayoffRequiresMostPlayedOrMyFavWithFiveTracks() {
        ReviewPromptManager manager = createManager();

        // Wrong playlist types or < 5 tracks must not arm.
        manager.recordSmartPlaylistPlayback(Constants.SYSTEM_PLAYLISTS.RECENTLY_ADDED, 10);
        manager.recordSmartPlaylistPlayback(Constants.SYSTEM_PLAYLISTS.RECENTLY_PLAYED, 10);
        manager.recordSmartPlaylistPlayback("My Workout Mix", 10);
        manager.recordSmartPlaylistPlayback(Constants.SYSTEM_PLAYLISTS.MOST_PLAYED, 4);
        manager.recordSmartPlaylistPlayback(Constants.SYSTEM_PLAYLISTS.MY_FAV, 4);
        assertNull(manager.getPendingMilestone());

        // Most Played >= 5 arms Milestone 3.
        manager.recordSmartPlaylistPlayback("Most Played", 5);
        assertEquals(ReviewPromptManager.Milestone.ACTIVE_LISTENING, manager.getPendingMilestone());

        // My Fav >= 5 also arms Milestone 3 on fresh state.
        appraterPrefs.edit().clear().commit();
        ReviewPromptManager favSmartManager = createManager();
        favSmartManager.recordSmartPlaylistPlayback(Constants.SYSTEM_PLAYLISTS.MY_FAV, 5);
        assertEquals(ReviewPromptManager.Milestone.ACTIVE_LISTENING, favSmartManager.getPendingMilestone());
    }

    @Test
    public void milestone3_queueActionsWorkInBothOrders() {
        // Order A: 3 queue actions first, then 5th natural completion unlocks M3.
        ReviewPromptManager manager = createManager();
        for (int i = 0; i < 4; i++) {
            manager.recordTrackCompletion(i + 1L, 60_000L);
        }
        manager.recordQueueAction();
        manager.recordQueueAction();
        manager.recordQueueAction();
        assertEquals(3L, manager.getQueueActionCount());
        assertNull(manager.getPendingMilestone());

        manager.recordTrackCompletion(5L, 60_000L);
        assertEquals(ReviewPromptManager.Milestone.ACTIVE_LISTENING, manager.getPendingMilestone());

        // Order B: >= 5 completions first, then 3rd queue action unlocks M3.
        appraterPrefs.edit().clear().commit();
        ReviewPromptManager reverseManager = createManager();
        for (int i = 0; i < 5; i++) {
            reverseManager.recordTrackCompletion(i + 1L, 60_000L);
        }
        reverseManager.recordQueueAction();
        reverseManager.recordQueueAction();
        assertNull(reverseManager.getPendingMilestone());

        reverseManager.recordQueueAction();
        assertEquals(ReviewPromptManager.Milestone.ACTIVE_LISTENING, reverseManager.getPendingMilestone());
    }

    @Test
    public void multipleMilestones_coexistAndUnmaturedM1YieldsToMaturedM2ThenLaunchesLater() {
        ReviewPromptManager manager = createManager();
        manager.recordAppLaunched(); // BASE_TIME_MS (Day 0, 12:00)

        // Achieve M1 across 3 calendar days in < 72h (Day 0, Day 1, Day 2 + 6h = 54h elapsed).
        for (int i = 0; i < 4; i++) {
            manager.recordTrackCompletion(1L + (i % 3), 120_000L);
        }
        fakeNowMs = BASE_TIME_MS + DAY_MS;
        for (int i = 0; i < 4; i++) {
            manager.recordTrackCompletion(1L + (i % 3), 120_000L);
        }
        fakeNowMs = BASE_TIME_MS + (2 * DAY_MS) + (6 * HOUR_MS);
        for (int i = 0; i < 2; i++) {
            manager.recordTrackCompletion(1L + (i % 3), 120_000L);
        }

        // Also achieve M2 and M3 while M1 is unmatured. All 3 coexist in pending set!
        manager.recordFavoritesCount(5L);
        manager.recordSmartPlaylistPlayback(Constants.SYSTEM_PLAYLISTS.MOST_PLAYED, 5);
        assertEquals(3, manager.getPendingMilestones().size());

        // On Day 2 + 6h: M1 needs 3 days (unmatured), M2 needs 2 days (matured) -> picks M2!
        assertTrue(manager.tryLaunchPendingReview(activity, safeContext()));
        assertEquals(1, launchCallCount.get());
        assertEquals(2, manager.getPendingMilestones().size());
        assertFalse(manager.getPendingMilestones().contains(ReviewPromptManager.Milestone.LIBRARY_CURATION));
        assertTrue(manager.getPendingMilestones().contains(ReviewPromptManager.Milestone.MULTI_DAY_LISTENING));
        assertTrue(manager.getPendingMilestones().contains(ReviewPromptManager.Milestone.ACTIVE_LISTENING));

        // 65 days later on a new version: M1 is now matured and launches without re-arming.
        fakeNowMs += 65 * DAY_MS;
        fakeVersionCode = 101L;
        ReviewPromptManager nextSession = createManager();
        assertTrue(nextSession.tryLaunchPendingReview(activity, safeContext()));
        assertEquals(2, launchCallCount.get());
        assertEquals(1, nextSession.getPendingMilestones().size());
        assertTrue(nextSession.getPendingMilestones().contains(ReviewPromptManager.Milestone.ACTIVE_LISTENING));
    }

    @Test
    public void maturityGates_blockBeforeFirstLaunchAndBeforeMinDaysAndOnClockRollback() {
        // Before first launch (date_firstlaunch == 0)
        ReviewPromptManager noLaunch = createManager();
        noLaunch.recordFavoritesCount(5L);
        assertFalse(noLaunch.isEligibleForRatingAsk());
        assertFalse(noLaunch.tryLaunchPendingReview(activity, safeContext()));

        // Milestone 2: blocked before 2 days, launches at >= 2 days.
        noLaunch.recordAppLaunched();
        fakeNowMs = BASE_TIME_MS + (2 * DAY_MS) - 1000L;
        assertFalse(noLaunch.tryLaunchPendingReview(activity, safeContext()));
        assertEquals(0, launchCallCount.get());
        assertNotNull(noLaunch.getPendingMilestone());

        // Clock rollback (now < date_firstlaunch) must safely block.
        fakeNowMs = BASE_TIME_MS - DAY_MS;
        assertFalse(noLaunch.isEligibleForRatingAsk());
        assertFalse(noLaunch.tryLaunchPendingReview(activity, safeContext()));

        fakeNowMs = BASE_TIME_MS + (2 * DAY_MS);
        assertTrue(noLaunch.tryLaunchPendingReview(activity, safeContext()));
        assertEquals(1, launchCallCount.get());
        assertNull(noLaunch.getPendingMilestone());
    }

    @Test
    public void globalCaps_enforcePerSessionCooldownPerVersionAndRollingYearNaturally() {
        ReviewPromptManager session1 = createManager();
        session1.recordAppLaunched();
        fakeNowMs = BASE_TIME_MS + 3 * DAY_MS;
        session1.recordFavoritesCount(5L);

        assertTrue(session1.tryLaunchPendingReview(activity, safeContext()));
        assertEquals(1, launchCallCount.get());
        assertTrue(session1.hasAttemptedInSession());

        // Same session: even with new milestone, new version, and +90 days -> blocked by session guard.
        fakeNowMs += 90 * DAY_MS;
        fakeVersionCode = 101L;
        session1.recordSmartPlaylistPlayback(Constants.SYSTEM_PLAYLISTS.MOST_PLAYED, 6);
        assertFalse(session1.tryLaunchPendingReview(activity, safeContext()));
        assertEquals(1, launchCallCount.get());

        // New session at 59 days after first prompt on new version -> blocked by 60-day cooldown.
        fakeNowMs = BASE_TIME_MS + 3 * DAY_MS + 59 * DAY_MS;
        fakeVersionCode = 101L;
        ReviewPromptManager session2 = createManager();
        assertFalse(session2.tryLaunchPendingReview(activity, safeContext()));
        assertEquals(1, launchCallCount.get());

        // New session at 60 days after first prompt, BUT same versionCode (100) -> blocked by per-version cap.
        fakeNowMs = BASE_TIME_MS + 3 * DAY_MS + 60 * DAY_MS;
        fakeVersionCode = 100L;
        ReviewPromptManager session3SameVersion = createManager();
        assertFalse(session3SameVersion.tryLaunchPendingReview(activity, safeContext()));
        assertEquals(1, launchCallCount.get());

        // New session at 60 days with new versionCode (101) -> succeeds (prompt #2, consumes M3).
        fakeVersionCode = 101L;
        ReviewPromptManager session4 = createManager();
        assertTrue(session4.tryLaunchPendingReview(activity, safeContext()));
        assertEquals(2, launchCallCount.get());

        // Prompt #3 at +65 days on versionCode 102 -> trigger M1 across 3 days -> succeeds.
        fakeNowMs += 65 * DAY_MS;
        fakeVersionCode = 102L;
        ReviewPromptManager session5 = createManager();
        for (int d = 0; d < 3; d++) {
            fakeNowMs += DAY_MS;
            for (int t = 0; t < 4; t++) {
                session5.recordTrackCompletion(200L + t, 60_000L);
            }
        }
        assertTrue(session5.tryLaunchPendingReview(activity, safeContext()));
        assertEquals(3, launchCallCount.get());

        // Prompt #4 within rolling 365 days (+70 days, versionCode 103):
        // M2 was consumed on v100 and cooldown elapsed, so saving a new playlist re-arms M2 cleanly,
        // and the rolling 365-day cap (max 3/year) blocks launching it!
        fakeNowMs += 70 * DAY_MS;
        fakeVersionCode = 103L;
        ReviewPromptManager session6 = createManager();
        session6.recordQueueSavedAsPlaylist(3);
        assertTrue(session6.hasPendingMilestone());
        assertFalse(session6.tryLaunchPendingReview(activity, safeContext()));
        assertEquals(3, launchCallCount.get());

        // Once oldest prompt ages past 365 days -> pending M2 launches!
        fakeNowMs = BASE_TIME_MS + 3 * DAY_MS + 365 * DAY_MS;
        ReviewPromptManager session7 = createManager();
        assertTrue(session7.tryLaunchPendingReview(activity, safeContext()));
        assertEquals(4, launchCallCount.get());
    }

    @Test
    public void playbackError_suppressesPromptsForTwentyFourHoursThenRecovers() {
        ReviewPromptManager manager = createManager();
        manager.recordAppLaunched();
        fakeNowMs = BASE_TIME_MS + 3 * DAY_MS;
        manager.recordFavoritesCount(5L);

        manager.recordPlaybackError();

        // 23 hours 59 minutes later -> still suppressed; sessionAttempted must remain false.
        fakeNowMs += 24 * HOUR_MS - 60_000L;
        assertFalse(manager.isEligibleForRatingAsk());
        assertFalse(manager.tryLaunchPendingReview(activity, safeContext()));
        assertFalse(manager.hasAttemptedInSession());
        assertEquals(0, launchCallCount.get());

        // Exactly 24 hours later -> suppression lifts and pending milestone launches.
        fakeNowMs += 60_000L;
        assertTrue(manager.isEligibleForRatingAsk());
        assertTrue(manager.tryLaunchPendingReview(activity, safeContext()));
        assertEquals(1, launchCallCount.get());
    }

    @Test
    public void legacyAndOptOutSynchronization_worksAcrossManagerAndAppLaunchCountManager() {
        // Legacy "dontshowagain" via markDontShowAgain() suppresses prompts & clears pending.
        ReviewPromptManager manager1 = createManager();
        manager1.recordAppLaunched();
        fakeNowMs = BASE_TIME_MS + 5 * DAY_MS;
        manager1.recordFavoritesCount(6L);
        assertNotNull(manager1.getPendingMilestone());

        manager1.markDontShowAgain();
        assertTrue(appraterPrefs.getBoolean(ReviewPromptManager.KEY_DONT_SHOW_AGAIN, false));
        assertNull(manager1.getPendingMilestone());
        assertFalse(manager1.isEligibleForRatingAsk());
        assertFalse(manager1.tryLaunchPendingReview(activity, safeContext()));

        // Legacy "pref_already_rated" in MyApp.getPref() suppresses prompts & eligibility.
        appraterPrefs.edit().clear().commit();
        ReviewPromptManager manager2 = createManager();
        manager2.recordAppLaunched();
        fakeNowMs = BASE_TIME_MS + 5 * DAY_MS;
        manager2.recordFavoritesCount(6L);
        assertNotNull(manager2.getPendingMilestone());

        manager2.markAlreadyRated();
        assertTrue(defaultPrefs.getBoolean(context.getString(R.string.pref_already_rated), false));
        assertNull(manager2.getPendingMilestone());
        assertFalse(manager2.isEligibleForRatingAsk());
        assertFalse(manager2.tryLaunchPendingReview(activity, safeContext()));

        // AppLaunchCountManager delegates cleanly and never pops a cold-launch dialog.
        appraterPrefs.edit().clear().commit();
        defaultPrefs.edit().clear().commit();
        fakeNowMs = BASE_TIME_MS;
        ReviewPromptManager bridged = createManager();
        ReviewPromptManager.setInstanceForTesting(bridged);

        for (int i = 0; i < 10; i++) {
            AppLaunchCountManager.app_launched(context);
        }
        assertEquals(10L, appraterPrefs.getLong(ReviewPromptManager.KEY_LAUNCH_COUNT, 0L));
        assertEquals(BASE_TIME_MS, appraterPrefs.getLong(ReviewPromptManager.KEY_DATE_FIRST_LAUNCH, 0L));
        assertFalse(AppLaunchCountManager.isEligibleForRatingAsk());

        fakeNowMs = BASE_TIME_MS + 2 * DAY_MS;
        assertTrue(AppLaunchCountManager.isEligibleForRatingAsk());

        // External FCM review prompt display starts the shared 60-day cooldown.
        bridged.recordExternalReviewPromptDisplayed();
        assertFalse(AppLaunchCountManager.isEligibleForRatingAsk());
        fakeNowMs += 60 * DAY_MS;
        fakeVersionCode = 101L;
        assertTrue(AppLaunchCountManager.isEligibleForRatingAsk());

        bridged.recordPlaybackError();
        assertFalse(AppLaunchCountManager.isEligibleForRatingAsk());
    }

    @Test
    public void asyncMidFlightSafetyRace_abortsWithoutBurningCooldownOrSessionAttempt() {
        final AtomicBoolean searchOpenedMidFlight = new AtomicBoolean(false);
        final AtomicReference<ReviewPromptManager.SafetyContextProvider> pendingProvider = new AtomicReference<>();
        final AtomicReference<ReviewPromptManager.ReviewFlowLauncher.CompletionListener> pendingListener =
                new AtomicReference<>();
        final AtomicInteger flowInvocations = new AtomicInteger(0);

        ReviewPromptManager manager = ReviewPromptManager.createForTesting(
                appraterPrefs,
                defaultPrefs,
                () -> fakeNowMs,
                () -> TimeZone.getTimeZone("UTC"),
                () -> fakeVersionCode,
                (act, safetyProvider, listener) -> {
                    launchCallCount.incrementAndGet();
                    pendingProvider.set(safetyProvider);
                    pendingListener.set(listener);
                }
        );

        manager.recordAppLaunched();
        fakeNowMs = BASE_TIME_MS + 3 * DAY_MS;
        manager.recordFavoritesCount(5L);

        ReviewPromptManager.SafetyContextProvider liveProvider = () -> new ReviewPromptManager.ReviewSafetyContext(
                true, false, false, true, true, true,
                searchOpenedMidFlight.get(), false, false, false
        );

        // First attempt starts IPC while safe -> sessionAttempted is true while IPC is in flight.
        assertTrue(manager.tryLaunchPendingReview(activity, liveProvider));
        assertEquals(1, launchCallCount.get());
        assertTrue(manager.hasAttemptedInSession());

        // Search opens mid-flight before requestReviewFlow() finishes.
        searchOpenedMidFlight.set(true);
        ReviewPromptManager.ReviewSafetyContext postIpc = pendingProvider.get().get();
        assertFalse(postIpc.isSafeToPrompt());
        pendingListener.get().onAbortedUnsafe();

        assertEquals(0, flowInvocations.get());
        assertFalse("Aborted mid-flight attempt must reset sessionAttempted", manager.hasAttemptedInSession());
        assertNotNull("Pending milestone must stay intact after unsafe abort", manager.getPendingMilestone());
        assertTrue("Cooldown must not be burned after unsafe abort", manager.isEligibleForRatingAsk());

        // Once search closes in the SAME session, the review prompt succeeds cleanly!
        searchOpenedMidFlight.set(false);
        assertTrue(manager.tryLaunchPendingReview(activity, liveProvider));
        assertEquals(2, launchCallCount.get());
        assertTrue(pendingProvider.get().get().isSafeToPrompt());
        flowInvocations.incrementAndGet();
        pendingListener.get().onFlowCompleted(true);

        assertEquals(1, flowInvocations.get());
        assertTrue(manager.hasAttemptedInSession());
        assertNull(manager.getPendingMilestone());
    }

    @Test
    public void playStoreUnavailable_doesNotRecordCooldownOrClearPendingButCapsSession() {
        ReviewPromptManager manager = createManager();
        manager.recordAppLaunched();
        fakeNowMs = BASE_TIME_MS + 3 * DAY_MS;
        manager.recordFavoritesCount(5L);

        fakeLauncherResult = false;
        assertTrue(manager.tryLaunchPendingReview(activity, safeContext()));
        assertEquals(1, launchCallCount.get());
        assertTrue("Failed launch still caps attempts for the current session", manager.hasAttemptedInSession());
        assertNotNull("Pending milestone remains armed when launchReviewFlow was not invoked",
                manager.getPendingMilestone());

        // Second attempt in same session is blocked.
        assertFalse(manager.tryLaunchPendingReview(activity, safeContext()));
        assertEquals(1, launchCallCount.get());

        // startNewUiSession resets sessionAttempted in a long-lived process so next session can retry.
        fakeLauncherResult = true;
        manager.startNewUiSession();
        assertFalse(manager.hasAttemptedInSession());
        assertTrue(manager.tryLaunchPendingReview(activity, safeContext()));
        assertEquals(2, launchCallCount.get());
        assertNull(manager.getPendingMilestone());
    }

    @Test
    public void childScreenVisitTracking_consumesOnceAndExpiresAfterWindow() {
        ReviewPromptManager manager = createManager();

        assertFalse(manager.consumeChildScreenVisited());

        manager.markChildScreenVisited();
        fakeNowMs += 5_000L;
        assertTrue(manager.consumeChildScreenVisited());
        assertFalse("Second consume must return false", manager.consumeChildScreenVisited());

        // Expired after 30s window.
        manager.markChildScreenVisited();
        fakeNowMs += ReviewPromptManager.CHILD_SCREEN_RETURN_WINDOW_MS + 1L;
        assertFalse(manager.consumeChildScreenVisited());
    }

    @Test
    public void antiMilestoneGuards_blockLaunchWithoutConsumingPendingMilestoneUntilSafe() {
        ReviewPromptManager manager = createManager();
        manager.recordAppLaunched();
        fakeNowMs = BASE_TIME_MS + 3 * DAY_MS;
        manager.recordFavoritesCount(5L);

        ReviewPromptManager.ReviewSafetyContext[] unsafeContexts = new ReviewPromptManager.ReviewSafetyContext[]{
                new ReviewPromptManager.ReviewSafetyContext(false, false, false, true, true, true, false, false, false, false), // not resumed
                new ReviewPromptManager.ReviewSafetyContext(true, true, false, true, true, true, false, false, false, false),  // finishing
                new ReviewPromptManager.ReviewSafetyContext(true, false, true, true, true, true, false, false, false, false),  // destroyed
                new ReviewPromptManager.ReviewSafetyContext(true, false, false, false, true, true, false, false, false, false), // app not visible
                new ReviewPromptManager.ReviewSafetyContext(true, false, false, true, false, true, false, false, false, false), // no window focus
                new ReviewPromptManager.ReviewSafetyContext(true, false, false, true, true, false, false, false, false, false), // empty library
                new ReviewPromptManager.ReviewSafetyContext(true, false, false, true, true, true, true, false, false, false),  // search open
                new ReviewPromptManager.ReviewSafetyContext(true, false, false, true, true, true, false, true, false, false),  // drawer open
                new ReviewPromptManager.ReviewSafetyContext(true, false, false, true, true, true, false, false, true, false),  // app locked
                new ReviewPromptManager.ReviewSafetyContext(true, false, false, true, true, true, false, false, false, true)   // notif deep link
        };

        for (ReviewPromptManager.ReviewSafetyContext unsafe : unsafeContexts) {
            assertFalse(manager.tryLaunchPendingReview(activity, unsafe));
            assertEquals(0, launchCallCount.get());
            assertFalse(manager.hasAttemptedInSession());
            assertNotNull(manager.getPendingMilestone());
        }

        // Null activity or null context also safely blocked.
        assertFalse(manager.tryLaunchPendingReview(null, safeContext()));
        assertFalse(manager.tryLaunchPendingReview(activity, (ReviewPromptManager.ReviewSafetyContext) null));
        assertFalse(manager.tryLaunchPendingReview(activity, (ReviewPromptManager.SafetyContextProvider) null));
        assertEquals(0, launchCallCount.get());

        // Onboarding / What's New dialog shown in this session blocks prompting for this session.
        manager.markOnboardingOrWhatsNewShownThisSession();
        assertTrue(manager.isOnboardingOrWhatsNewShownThisSession());
        assertFalse(manager.tryLaunchPendingReview(activity, safeContext()));
        assertEquals(0, launchCallCount.get());
        assertNotNull(manager.getPendingMilestone());

        // startNewUiSession clears onboarding/session flags and allows launch when safe!
        manager.startNewUiSession();
        assertFalse(manager.isOnboardingOrWhatsNewShownThisSession());
        assertTrue(manager.tryLaunchPendingReview(activity, safeContext()));
        assertEquals(1, launchCallCount.get());
        assertNull(manager.getPendingMilestone());
    }
}
