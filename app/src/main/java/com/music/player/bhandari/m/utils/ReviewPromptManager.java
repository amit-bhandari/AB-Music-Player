package com.music.player.bhandari.m.utils;

import android.app.Activity;
import android.content.Context;
import android.content.SharedPreferences;
import android.content.pm.PackageInfo;
import android.content.pm.PackageManager;
import android.preference.PreferenceManager;

import androidx.annotation.NonNull;
import androidx.annotation.Nullable;
import androidx.annotation.VisibleForTesting;
import androidx.core.content.pm.PackageInfoCompat;
import androidx.lifecycle.Lifecycle;
import androidx.lifecycle.LifecycleOwner;

import com.google.android.play.core.review.ReviewInfo;
import com.google.android.play.core.review.ReviewManager;
import com.google.android.play.core.review.ReviewManagerFactory;
import com.music.player.bhandari.m.MyApp;
import com.music.player.bhandari.m.model.Constants;

import java.lang.ref.WeakReference;
import java.util.ArrayList;
import java.util.Calendar;
import java.util.Collections;
import java.util.HashSet;
import java.util.List;
import java.util.Locale;
import java.util.Set;
import java.util.TimeZone;

/**
 * Centralized, thread-safe coordinator for milestone-based Google Play In-App Review prompts.
 * Implements an "Arm Anywhere, Prompt Safely" model backed by SharedPreferences.
 */
public class ReviewPromptManager {

    public static final String PREFS_APPRATER = "apprater";

    // Legacy "apprater" keys
    public static final String KEY_DATE_FIRST_LAUNCH = "date_firstlaunch";
    public static final String KEY_DONT_SHOW_AGAIN = "dontshowagain";
    public static final String KEY_LAUNCH_COUNT = "launch_count";
    public static final String KEY_LAUNCH_COUNT_NOW_PLAYING = "launch_count_now_playing";

    // Legacy default pref key (matches R.string.pref_already_rated)
    public static final String KEY_PREF_ALREADY_RATED = "pref_already_rated";

    // Milestone & cooldown tracking keys in "apprater"
    static final String KEY_NATURAL_COMPLETED_TRACKS = "review_natural_completed_tracks";
    static final String KEY_DISTINCT_COMPLETED_TRACK_IDS = "review_distinct_completed_track_ids";
    static final String KEY_ACTIVE_LISTENING_DAYS = "review_active_listening_days";
    static final String KEY_QUEUE_ACTION_COUNT = "review_queue_action_count";
    static final String KEY_LAST_PLAYBACK_ERROR_MS = "review_last_playback_error_ms";
    static final String KEY_PENDING_MILESTONES = "review_pending_milestones";
    static final String KEY_MILESTONE_1_CONSUMED_VERSION = "review_milestone_1_consumed_version";
    static final String KEY_MILESTONE_2_CONSUMED_VERSION = "review_milestone_2_consumed_version";
    static final String KEY_MILESTONE_3_CONSUMED_VERSION = "review_milestone_3_consumed_version";
    static final String KEY_LAST_PROMPT_MS = "review_last_prompt_ms";
    static final String KEY_LAST_PROMPT_VERSION_CODE = "review_last_prompt_version_code";
    static final String KEY_PROMPT_TIMESTAMPS = "review_prompt_timestamps";

    public static final long MIN_TRACK_DURATION_MS = 30_000L;
    public static final int MILESTONE_1_MIN_DAYS = 3;
    public static final long MILESTONE_1_MIN_COMPLETIONS = 10L;
    public static final int MILESTONE_1_MIN_DISTINCT_TRACKS = 3;
    public static final int MILESTONE_1_MATURITY_DAYS = 3;

    public static final long MILESTONE_2_MIN_FAVS = 5L;
    public static final long MILESTONE_2_MIN_PLAYLIST_TRACKS = 3L;
    public static final int MILESTONE_2_MATURITY_DAYS = 2;

    public static final int MILESTONE_3_MIN_SMART_PLAYLIST_TRACKS = 5;
    public static final long MILESTONE_3_MIN_QUEUE_ACTIONS = 3L;
    public static final long MILESTONE_3_MIN_COMPLETIONS = 5L;
    public static final int MILESTONE_3_MATURITY_DAYS = 2;

    public static final int GENERAL_MATURITY_DAYS = 2;
    public static final long DAY_MS = 24L * 60L * 60L * 1000L;
    public static final long COOLDOWN_MS = 60L * DAY_MS;
    public static final long PLAYBACK_ERROR_SUPPRESSION_MS = 24L * 60L * 60L * 1000L;
    public static final long ROLLING_YEAR_MS = 365L * DAY_MS;
    public static final int MAX_PROMPTS_PER_ROLLING_YEAR = 3;
    public static final long CHILD_SCREEN_RETURN_WINDOW_MS = 30_000L;

    public interface Clock {
        long nowMillis();
    }

    public interface TimeZoneProvider {
        @NonNull
        TimeZone getTimeZone();
    }

    public interface VersionCodeProvider {
        long getVersionCode();
    }

    public interface SafetyContextProvider {
        @NonNull
        ReviewSafetyContext get();
    }

    public interface ReviewFlowLauncher {
        interface CompletionListener {
            void onFlowCompleted(boolean invokedSuccessfully);

            void onAbortedUnsafe();
        }

        void launchReviewFlow(
                @NonNull Activity activity,
                @NonNull SafetyContextProvider safetyContextProvider,
                @NonNull CompletionListener listener);
    }

    public enum Milestone {
        MULTI_DAY_LISTENING(1, MILESTONE_1_MATURITY_DAYS, KEY_MILESTONE_1_CONSUMED_VERSION),
        LIBRARY_CURATION(2, MILESTONE_2_MATURITY_DAYS, KEY_MILESTONE_2_CONSUMED_VERSION),
        ACTIVE_LISTENING(3, MILESTONE_3_MATURITY_DAYS, KEY_MILESTONE_3_CONSUMED_VERSION);

        private final int id;
        private final int minMaturityDays;
        private final String consumedVersionKey;

        Milestone(int id, int minMaturityDays, String consumedVersionKey) {
            this.id = id;
            this.minMaturityDays = minMaturityDays;
            this.consumedVersionKey = consumedVersionKey;
        }

        public int getId() {
            return id;
        }

        public int getMinMaturityDays() {
            return minMaturityDays;
        }

        String getConsumedVersionKey() {
            return consumedVersionKey;
        }

        @Nullable
        static Milestone fromName(@Nullable String name) {
            if (name == null || name.isEmpty()) {
                return null;
            }
            for (Milestone m : values()) {
                if (m.name().equals(name)) {
                    return m;
                }
            }
            return null;
        }
    }

    public static final class ReviewSafetyContext {
        public final boolean activityResumed;
        public final boolean activityFinishing;
        public final boolean activityDestroyed;
        public final boolean appVisible;
        public final boolean windowHasFocus;
        public final boolean libraryNonEmpty;
        public final boolean searchOpened;
        public final boolean drawerOpen;
        public final boolean appLocked;
        public final boolean launchedFromNotificationDeepLink;

        public ReviewSafetyContext(
                boolean activityResumed,
                boolean activityFinishing,
                boolean activityDestroyed,
                boolean appVisible,
                boolean windowHasFocus,
                boolean libraryNonEmpty,
                boolean searchOpened,
                boolean drawerOpen,
                boolean appLocked,
                boolean launchedFromNotificationDeepLink) {
            this.activityResumed = activityResumed;
            this.activityFinishing = activityFinishing;
            this.activityDestroyed = activityDestroyed;
            this.appVisible = appVisible;
            this.windowHasFocus = windowHasFocus;
            this.libraryNonEmpty = libraryNonEmpty;
            this.searchOpened = searchOpened;
            this.drawerOpen = drawerOpen;
            this.appLocked = appLocked;
            this.launchedFromNotificationDeepLink = launchedFromNotificationDeepLink;
        }

        public boolean isSafeToPrompt() {
            return activityResumed
                    && !activityFinishing
                    && !activityDestroyed
                    && appVisible
                    && windowHasFocus
                    && libraryNonEmpty
                    && !searchOpened
                    && !drawerOpen
                    && !appLocked
                    && !launchedFromNotificationDeepLink;
        }
    }

    public static final class PlayReviewFlowLauncher implements ReviewFlowLauncher {
        @Override
        public void launchReviewFlow(
                @NonNull final Activity activity,
                @NonNull final SafetyContextProvider safetyContextProvider,
                @NonNull final CompletionListener listener) {
            final WeakReference<Activity> activityRef = new WeakReference<>(activity);
            try {
                final Context appContext = activity.getApplicationContext();
                final ReviewManager reviewManager = ReviewManagerFactory.create(appContext);
                reviewManager.requestReviewFlow().addOnCompleteListener(requestTask -> {
                    Activity act = activityRef.get();
                    if (!isActivityAndContextSafe(act, safetyContextProvider)) {
                        listener.onAbortedUnsafe();
                        return;
                    }
                    try {
                        if (requestTask.isSuccessful() && requestTask.getResult() != null) {
                            ReviewInfo reviewInfo = requestTask.getResult();
                            reviewManager.launchReviewFlow(act, reviewInfo)
                                    .addOnCompleteListener(flowTask ->
                                            listener.onFlowCompleted(flowTask.isSuccessful()));
                            return;
                        }
                    } catch (Throwable ignored) {
                    }
                    listener.onFlowCompleted(false);
                });
            } catch (Throwable ignored) {
                listener.onFlowCompleted(false);
            }
        }

        private static boolean isActivityAndContextSafe(
                @Nullable Activity act,
                @NonNull SafetyContextProvider safetyContextProvider) {
            if (act == null || act.isFinishing() || act.isDestroyed()) {
                return false;
            }
            if (act instanceof LifecycleOwner) {
                if (!((LifecycleOwner) act).getLifecycle().getCurrentState()
                        .isAtLeast(Lifecycle.State.RESUMED)) {
                    return false;
                }
            }
            ReviewSafetyContext context = safetyContextProvider.get();
            return context != null && context.isSafeToPrompt();
        }
    }

    private static volatile ReviewPromptManager instance;

    private final Object lock = new Object();
    private final SharedPreferences appraterPrefs;
    private final SharedPreferences defaultPrefs;
    private final Clock clock;
    private final TimeZoneProvider timeZoneProvider;
    private final VersionCodeProvider versionCodeProvider;
    private final ReviewFlowLauncher reviewFlowLauncher;

    // Session-scoped in-memory guards
    private boolean sessionAttempted = false;
    private boolean onboardingOrWhatsNewShownThisSession = false;
    private long lastChildScreenVisitedAtMs = 0L;

    private ReviewPromptManager(
            @NonNull SharedPreferences appraterPrefs,
            @NonNull SharedPreferences defaultPrefs,
            @NonNull Clock clock,
            @NonNull TimeZoneProvider timeZoneProvider,
            @NonNull VersionCodeProvider versionCodeProvider,
            @NonNull ReviewFlowLauncher reviewFlowLauncher) {
        this.appraterPrefs = appraterPrefs;
        this.defaultPrefs = defaultPrefs;
        this.clock = clock;
        this.timeZoneProvider = timeZoneProvider;
        this.versionCodeProvider = versionCodeProvider;
        this.reviewFlowLauncher = reviewFlowLauncher;
    }

    @VisibleForTesting
    public static ReviewPromptManager createForTesting(
            @NonNull SharedPreferences appraterPrefs,
            @NonNull SharedPreferences defaultPrefs,
            @NonNull Clock clock,
            @NonNull TimeZone timeZone,
            @NonNull VersionCodeProvider versionCodeProvider,
            @NonNull ReviewFlowLauncher reviewFlowLauncher) {
        return createForTesting(
                appraterPrefs,
                defaultPrefs,
                clock,
                () -> timeZone,
                versionCodeProvider,
                reviewFlowLauncher
        );
    }

    @VisibleForTesting
    public static ReviewPromptManager createForTesting(
            @NonNull SharedPreferences appraterPrefs,
            @NonNull SharedPreferences defaultPrefs,
            @NonNull Clock clock,
            @NonNull TimeZoneProvider timeZoneProvider,
            @NonNull VersionCodeProvider versionCodeProvider,
            @NonNull ReviewFlowLauncher reviewFlowLauncher) {
        return new ReviewPromptManager(
                appraterPrefs,
                defaultPrefs,
                clock,
                timeZoneProvider,
                versionCodeProvider,
                reviewFlowLauncher
        );
    }

    @NonNull
    public static ReviewPromptManager getInstance(@Nullable Context context) {
        ReviewPromptManager current = instance;
        if (current != null) {
            return current;
        }
        synchronized (ReviewPromptManager.class) {
            current = instance;
            if (current == null) {
                Context resolvedContext = context != null ? context.getApplicationContext() : MyApp.getContext();
                if (resolvedContext == null) {
                    resolvedContext = context;
                }
                if (resolvedContext == null) {
                    throw new IllegalStateException("ReviewPromptManager requires a non-null Context");
                }
                final Context appContext = resolvedContext;
                SharedPreferences apprater = appContext.getSharedPreferences(PREFS_APPRATER, Context.MODE_PRIVATE);
                SharedPreferences defPrefs = MyApp.getPref() != null
                        ? MyApp.getPref()
                        : PreferenceManager.getDefaultSharedPreferences(appContext);

                VersionCodeProvider versionProvider = () -> readPackageVersionCode(appContext);
                current = new ReviewPromptManager(
                        apprater,
                        defPrefs,
                        System::currentTimeMillis,
                        TimeZone::getDefault,
                        versionProvider,
                        new PlayReviewFlowLauncher()
                );
                instance = current;
            }
            return current;
        }
    }

    @VisibleForTesting
    public static void setInstanceForTesting(@Nullable ReviewPromptManager testInstance) {
        synchronized (ReviewPromptManager.class) {
            instance = testInstance;
        }
    }

    @VisibleForTesting
    public static void resetInstanceForTesting() {
        synchronized (ReviewPromptManager.class) {
            instance = null;
        }
    }

    private static long readPackageVersionCode(@NonNull Context context) {
        try {
            PackageInfo info = context.getPackageManager().getPackageInfo(context.getPackageName(), 0);
            return PackageInfoCompat.getLongVersionCode(info);
        } catch (PackageManager.NameNotFoundException | RuntimeException e) {
            return -1L;
        }
    }

    public long nowMillis() {
        return clock.nowMillis();
    }

    /**
     * Resets process-scoped UI session guards when a fresh ActivityMain instance is launched
     * so long-lived PlayerService processes do not permanently block future sessions.
     */
    public void startNewUiSession() {
        synchronized (lock) {
            sessionAttempted = false;
            onboardingOrWhatsNewShownThisSession = false;
        }
    }

    public void recordAppLaunched() {
        synchronized (lock) {
            long launchCount = appraterPrefs.getLong(KEY_LAUNCH_COUNT, 0L) + 1L;
            SharedPreferences.Editor editor = appraterPrefs.edit();
            editor.putLong(KEY_LAUNCH_COUNT, launchCount);
            if (appraterPrefs.getLong(KEY_DATE_FIRST_LAUNCH, 0L) == 0L) {
                editor.putLong(KEY_DATE_FIRST_LAUNCH, clock.nowMillis());
            }
            editor.apply();
        }
    }

    public void recordNowPlayingLaunched() {
        synchronized (lock) {
            long launchCount = appraterPrefs.getLong(KEY_LAUNCH_COUNT_NOW_PLAYING, 0L) + 1L;
            appraterPrefs.edit().putLong(KEY_LAUNCH_COUNT_NOW_PLAYING, launchCount).apply();
        }
    }

    /**
     * Milestone 1 (Multi-Day Listening Habit) + Milestone 3 completion gate.
     * Should be called ONLY on natural MediaPlayer completions, never on skips.
     */
    public void recordTrackCompletion(long trackId, long durationMs) {
        if (durationMs < MIN_TRACK_DURATION_MS) {
            return;
        }
        synchronized (lock) {
            long now = clock.nowMillis();
            long completedTracks = appraterPrefs.getLong(KEY_NATURAL_COMPLETED_TRACKS, 0L) + 1L;

            SharedPreferences.Editor editor = appraterPrefs.edit()
                    .putLong(KEY_NATURAL_COMPLETED_TRACKS, completedTracks);

            Set<String> distinctTrackIds = new HashSet<>(
                    appraterPrefs.getStringSet(KEY_DISTINCT_COMPLETED_TRACK_IDS, Collections.emptySet()));
            boolean m1ConsumedForCurrentState = isMilestoneConsumedLocked(Milestone.MULTI_DAY_LISTENING, now);
            if (!m1ConsumedForCurrentState
                    && trackId >= 0L
                    && distinctTrackIds.size() < MILESTONE_1_MIN_DISTINCT_TRACKS) {
                if (distinctTrackIds.add(String.valueOf(trackId))) {
                    editor.putStringSet(KEY_DISTINCT_COMPLETED_TRACK_IDS, distinctTrackIds);
                }
            }

            Set<String> activeDays = new HashSet<>(
                    appraterPrefs.getStringSet(KEY_ACTIVE_LISTENING_DAYS, Collections.emptySet()));
            if (!m1ConsumedForCurrentState && activeDays.size() < MILESTONE_1_MIN_DAYS) {
                if (activeDays.add(formatLocalDate(now))) {
                    editor.putStringSet(KEY_ACTIVE_LISTENING_DAYS, activeDays);
                }
            }

            editor.apply();

            if (activeDays.size() >= MILESTONE_1_MIN_DAYS
                    && completedTracks >= MILESTONE_1_MIN_COMPLETIONS
                    && distinctTrackIds.size() >= MILESTONE_1_MIN_DISTINCT_TRACKS) {
                armMilestoneLocked(Milestone.MULTI_DAY_LISTENING, now);
            }

            long queueActions = appraterPrefs.getLong(KEY_QUEUE_ACTION_COUNT, 0L);
            if (queueActions >= MILESTONE_3_MIN_QUEUE_ACTIONS
                    && completedTracks >= MILESTONE_3_MIN_COMPLETIONS) {
                armMilestoneLocked(Milestone.ACTIVE_LISTENING, now);
            }
        }
    }

    public void recordPlaybackError() {
        synchronized (lock) {
            appraterPrefs.edit()
                    .putLong(KEY_LAST_PLAYBACK_ERROR_MS, clock.nowMillis())
                    .apply();
        }
    }

    /**
     * Milestone 2 (Favorites path): arms when actual My_Fav count >= 5.
     */
    public void recordFavoritesCount(long actualFavCount) {
        if (actualFavCount < MILESTONE_2_MIN_FAVS) {
            return;
        }
        synchronized (lock) {
            armMilestoneLocked(Milestone.LIBRARY_CURATION, clock.nowMillis());
        }
    }

    /**
     * Milestone 2 (Save queue as playlist path): arms when saved distinct track count >= 3.
     */
    public void recordQueueSavedAsPlaylist(int savedTrackCount) {
        if (savedTrackCount < MILESTONE_2_MIN_PLAYLIST_TRACKS) {
            return;
        }
        synchronized (lock) {
            armMilestoneLocked(Milestone.LIBRARY_CURATION, clock.nowMillis());
        }
    }

    /**
     * Milestone 2 (Add tracks to user-created playlist path): arms when playlist track count >= 3.
     */
    public void recordUserPlaylistTrackCount(long actualPlaylistTrackCount) {
        if (actualPlaylistTrackCount < MILESTONE_2_MIN_PLAYLIST_TRACKS) {
            return;
        }
        synchronized (lock) {
            armMilestoneLocked(Milestone.LIBRARY_CURATION, clock.nowMillis());
        }
    }

    /**
     * Milestone 3 (Smart Playlist Payoff path): arms when starting playback from
     * populated Most Played or My Fav playlist (>= 5 tracks).
     */
    public void recordSmartPlaylistPlayback(@Nullable String playlistName, int trackCount) {
        if (playlistName == null || trackCount < MILESTONE_3_MIN_SMART_PLAYLIST_TRACKS) {
            return;
        }
        String normalized = playlistName.trim().replace(" ", "_");
        if (!Constants.SYSTEM_PLAYLISTS.MOST_PLAYED.equals(normalized)
                && !Constants.SYSTEM_PLAYLISTS.MY_FAV.equals(normalized)) {
            return;
        }
        synchronized (lock) {
            armMilestoneLocked(Milestone.ACTIVE_LISTENING, clock.nowMillis());
        }
    }

    /**
     * Milestone 3 (Active Queue Control path): arms when queueActionCount >= 3
     * AND naturalCompletedTracks >= 5.
     */
    public void recordQueueAction() {
        synchronized (lock) {
            long queueActions = appraterPrefs.getLong(KEY_QUEUE_ACTION_COUNT, 0L) + 1L;
            appraterPrefs.edit().putLong(KEY_QUEUE_ACTION_COUNT, queueActions).apply();

            long completedTracks = appraterPrefs.getLong(KEY_NATURAL_COMPLETED_TRACKS, 0L);
            if (queueActions >= MILESTONE_3_MIN_QUEUE_ACTIONS
                    && completedTracks >= MILESTONE_3_MIN_COMPLETIONS) {
                armMilestoneLocked(Milestone.ACTIVE_LISTENING, clock.nowMillis());
            }
        }
    }

    public void markAlreadyRated() {
        synchronized (lock) {
            defaultPrefs.edit().putBoolean(KEY_PREF_ALREADY_RATED, true).apply();
            clearAllPendingMilestonesLocked();
        }
    }

    public void markDontShowAgain() {
        synchronized (lock) {
            appraterPrefs.edit().putBoolean(KEY_DONT_SHOW_AGAIN, true).apply();
            clearAllPendingMilestonesLocked();
        }
    }

    public void markOnboardingOrWhatsNewShownThisSession() {
        synchronized (lock) {
            onboardingOrWhatsNewShownThisSession = true;
        }
    }

    public void markChildScreenVisited() {
        synchronized (lock) {
            lastChildScreenVisitedAtMs = clock.nowMillis();
        }
    }

    public boolean consumeChildScreenVisited() {
        synchronized (lock) {
            long visitedAt = lastChildScreenVisitedAtMs;
            lastChildScreenVisitedAtMs = 0L;
            if (visitedAt <= 0L) {
                return false;
            }
            long now = clock.nowMillis();
            return now >= visitedAt && (now - visitedAt) <= CHILD_SCREEN_RETURN_WINDOW_MS;
        }
    }

    public boolean hasPendingMilestone() {
        synchronized (lock) {
            return !getPendingMilestoneNamesLocked().isEmpty();
        }
    }

    @Nullable
    public Milestone getPendingMilestone() {
        synchronized (lock) {
            Set<String> names = getPendingMilestoneNamesLocked();
            for (Milestone m : Milestone.values()) {
                if (names.contains(m.name())) {
                    return m;
                }
            }
            return null;
        }
    }

    @NonNull
    public Set<Milestone> getPendingMilestones() {
        synchronized (lock) {
            Set<String> names = getPendingMilestoneNamesLocked();
            Set<Milestone> result = new HashSet<>();
            for (String name : names) {
                Milestone m = Milestone.fromName(name);
                if (m != null) {
                    result.add(m);
                }
            }
            return result;
        }
    }

    /**
     * Unified eligibility check used by legacy callers (e.g. FCM "review" notification gating).
     */
    public boolean isEligibleForRatingAsk() {
        synchronized (lock) {
            long now = clock.nowMillis();
            return isGloballyEligibleLocked(GENERAL_MATURITY_DAYS, now);
        }
    }

    /**
     * Records an external review prompt (e.g. FCM "review" push notification displayed)
     * so subsequent In-App Review prompts and FCM pushes respect the shared cooldown and caps.
     */
    public void recordExternalReviewPromptDisplayed() {
        synchronized (lock) {
            recordPromptTimestampsAndCooldownLocked(clock.nowMillis());
        }
    }

    /**
     * Attempts to launch Google Play In-App Review if a matured milestone is pending, all policy
     * rules pass, and all anti-milestone UI guards pass (evaluated both before and after IPC).
     */
    public boolean tryLaunchPendingReview(
            @Nullable Activity activity,
            @Nullable ReviewSafetyContext staticSafetyContext) {
        if (staticSafetyContext == null) {
            return false;
        }
        return tryLaunchPendingReview(activity, () -> staticSafetyContext);
    }

    /**
     * Attempts to launch Google Play In-App Review using a live {@link SafetyContextProvider}
     * that is re-checked after the asynchronous {@code requestReviewFlow()} IPC completes.
     */
    public boolean tryLaunchPendingReview(
            @Nullable Activity activity,
            @Nullable SafetyContextProvider safetyContextProvider) {
        if (activity == null || safetyContextProvider == null) {
            return false;
        }
        ReviewSafetyContext initialContext = safetyContextProvider.get();
        if (initialContext == null || !initialContext.isSafeToPrompt()) {
            return false;
        }

        final Milestone selectedMilestone;
        synchronized (lock) {
            if (onboardingOrWhatsNewShownThisSession || sessionAttempted) {
                return false;
            }
            long now = clock.nowMillis();
            selectedMilestone = selectEligiblePendingMilestoneLocked(now);
            if (selectedMilestone == null) {
                return false;
            }
            sessionAttempted = true;
        }

        reviewFlowLauncher.launchReviewFlow(activity, safetyContextProvider, new ReviewFlowLauncher.CompletionListener() {
            @Override
            public void onFlowCompleted(boolean invokedSuccessfully) {
                if (invokedSuccessfully) {
                    synchronized (lock) {
                        long completedAt = clock.nowMillis();
                        recordPromptInvokedLocked(selectedMilestone, completedAt);
                    }
                }
            }

            @Override
            public void onAbortedUnsafe() {
                synchronized (lock) {
                    sessionAttempted = false;
                }
            }
        });
        return true;
    }

    private void armMilestoneLocked(@NonNull Milestone milestone, long nowMs) {
        if (isPermanentlySuppressedLocked()) {
            return;
        }
        if (isMilestoneConsumedLocked(milestone, nowMs)) {
            return;
        }
        Set<String> pending = getPendingMilestoneNamesLocked();
        if (pending.add(milestone.name())) {
            appraterPrefs.edit().putStringSet(KEY_PENDING_MILESTONES, pending).apply();
        }
    }

    private boolean isMilestoneConsumedLocked(@NonNull Milestone milestone, long nowMs) {
        long consumedVersion = appraterPrefs.getLong(milestone.getConsumedVersionKey(), -1L);
        if (consumedVersion < 0L) {
            return false;
        }
        long currentVersion = versionCodeProvider.getVersionCode();
        if (currentVersion <= 0L || consumedVersion == currentVersion) {
            return true;
        }
        // Only allow a previously consumed milestone to re-arm on a newer version once cooldown elapsed.
        return isInCooldownLocked(nowMs);
    }

    @Nullable
    private Milestone selectEligiblePendingMilestoneLocked(long nowMs) {
        Set<String> pendingNames = getPendingMilestoneNamesLocked();
        if (pendingNames.isEmpty()) {
            return null;
        }
        for (Milestone candidate : Milestone.values()) {
            if (pendingNames.contains(candidate.name())
                    && isGloballyEligibleLocked(candidate.getMinMaturityDays(), nowMs)) {
                return candidate;
            }
        }
        return null;
    }

    @NonNull
    private Set<String> getPendingMilestoneNamesLocked() {
        return new HashSet<>(appraterPrefs.getStringSet(KEY_PENDING_MILESTONES, Collections.emptySet()));
    }

    private void clearAllPendingMilestonesLocked() {
        appraterPrefs.edit().remove(KEY_PENDING_MILESTONES).apply();
    }

    private boolean isGloballyEligibleLocked(int minMaturityDays, long nowMs) {
        if (isPermanentlySuppressedLocked()) {
            return false;
        }
        if (sessionAttempted) {
            return false;
        }
        if (!isMaturityFloorMetLocked(minMaturityDays, nowMs)) {
            return false;
        }
        if (isSuppressedByPlaybackErrorLocked(nowMs)) {
            return false;
        }
        if (isInCooldownLocked(nowMs)) {
            return false;
        }
        if (!isVersionCapMetLocked()) {
            return false;
        }
        return isRollingYearCapMetLocked(nowMs);
    }

    private boolean isPermanentlySuppressedLocked() {
        return appraterPrefs.getBoolean(KEY_DONT_SHOW_AGAIN, false)
                || defaultPrefs.getBoolean(KEY_PREF_ALREADY_RATED, false);
    }

    private boolean isMaturityFloorMetLocked(int minMaturityDays, long nowMs) {
        long firstLaunchMs = appraterPrefs.getLong(KEY_DATE_FIRST_LAUNCH, 0L);
        if (firstLaunchMs <= 0L || nowMs < firstLaunchMs) {
            return false;
        }
        return (nowMs - firstLaunchMs) >= (minMaturityDays * DAY_MS);
    }

    private boolean isSuppressedByPlaybackErrorLocked(long nowMs) {
        long lastErrorMs = appraterPrefs.getLong(KEY_LAST_PLAYBACK_ERROR_MS, 0L);
        return lastErrorMs > 0L
                && nowMs >= lastErrorMs
                && (nowMs - lastErrorMs) < PLAYBACK_ERROR_SUPPRESSION_MS;
    }

    private boolean isInCooldownLocked(long nowMs) {
        long lastPromptMs = appraterPrefs.getLong(KEY_LAST_PROMPT_MS, 0L);
        return lastPromptMs > 0L
                && nowMs >= lastPromptMs
                && (nowMs - lastPromptMs) < COOLDOWN_MS;
    }

    private boolean isVersionCapMetLocked() {
        long currentVersion = versionCodeProvider.getVersionCode();
        long lastPromptVersion = appraterPrefs.getLong(KEY_LAST_PROMPT_VERSION_CODE, -1L);
        if (currentVersion > 0L && lastPromptVersion == currentVersion) {
            return false;
        }
        return true;
    }

    private boolean isRollingYearCapMetLocked(long nowMs) {
        List<Long> timestamps = parsePromptTimestampsLocked();
        int recentCount = 0;
        for (long ts : timestamps) {
            if (ts <= nowMs && (nowMs - ts) < ROLLING_YEAR_MS) {
                recentCount++;
            }
        }
        return recentCount < MAX_PROMPTS_PER_ROLLING_YEAR;
    }

    private void recordPromptInvokedLocked(@NonNull Milestone milestone, long nowMs) {
        Set<String> pending = getPendingMilestoneNamesLocked();
        pending.remove(milestone.name());

        SharedPreferences.Editor editor = recordPromptTimestampsAndCooldownEditorLocked(nowMs);
        editor.putLong(milestone.getConsumedVersionKey(), versionCodeProvider.getVersionCode());
        if (pending.isEmpty()) {
            editor.remove(KEY_PENDING_MILESTONES);
        } else {
            editor.putStringSet(KEY_PENDING_MILESTONES, pending);
        }
        editor.apply();
    }

    private void recordPromptTimestampsAndCooldownLocked(long nowMs) {
        recordPromptTimestampsAndCooldownEditorLocked(nowMs).apply();
    }

    private SharedPreferences.Editor recordPromptTimestampsAndCooldownEditorLocked(long nowMs) {
        List<Long> timestamps = parsePromptTimestampsLocked();
        List<Long> pruned = new ArrayList<>();
        for (long ts : timestamps) {
            if (ts <= nowMs && (nowMs - ts) < ROLLING_YEAR_MS) {
                pruned.add(ts);
            }
        }
        pruned.add(nowMs);

        StringBuilder sb = new StringBuilder();
        for (int i = 0; i < pruned.size(); i++) {
            if (i > 0) {
                sb.append(',');
            }
            sb.append(pruned.get(i));
        }

        return appraterPrefs.edit()
                .putLong(KEY_LAST_PROMPT_MS, nowMs)
                .putLong(KEY_LAST_PROMPT_VERSION_CODE, versionCodeProvider.getVersionCode())
                .putString(KEY_PROMPT_TIMESTAMPS, sb.toString());
    }

    @NonNull
    private List<Long> parsePromptTimestampsLocked() {
        String raw = appraterPrefs.getString(KEY_PROMPT_TIMESTAMPS, "");
        List<Long> result = new ArrayList<>();
        if (raw == null || raw.isEmpty()) {
            return result;
        }
        String[] parts = raw.split(",");
        for (String part : parts) {
            try {
                if (!part.isEmpty()) {
                    result.add(Long.parseLong(part.trim()));
                }
            } catch (NumberFormatException ignored) {
            }
        }
        return result;
    }

    @NonNull
    private String formatLocalDate(long timestampMs) {
        Calendar cal = Calendar.getInstance(timeZoneProvider.getTimeZone(), Locale.US);
        cal.setTimeInMillis(timestampMs);
        return String.format(
                Locale.US,
                "%04d-%02d-%02d",
                cal.get(Calendar.YEAR),
                cal.get(Calendar.MONTH) + 1,
                cal.get(Calendar.DAY_OF_MONTH)
        );
    }

    // Inspection helpers for unit tests and diagnostics

    public long getNaturalCompletedTrackCount() {
        synchronized (lock) {
            return appraterPrefs.getLong(KEY_NATURAL_COMPLETED_TRACKS, 0L);
        }
    }

    public int getDistinctCompletedTrackCount() {
        synchronized (lock) {
            return appraterPrefs.getStringSet(KEY_DISTINCT_COMPLETED_TRACK_IDS, Collections.emptySet()).size();
        }
    }

    public int getActiveListeningDayCount() {
        synchronized (lock) {
            return appraterPrefs.getStringSet(KEY_ACTIVE_LISTENING_DAYS, Collections.emptySet()).size();
        }
    }

    public long getQueueActionCount() {
        synchronized (lock) {
            return appraterPrefs.getLong(KEY_QUEUE_ACTION_COUNT, 0L);
        }
    }

    public boolean isPermanentlySuppressed() {
        synchronized (lock) {
            return isPermanentlySuppressedLocked();
        }
    }

    public boolean hasAttemptedInSession() {
        synchronized (lock) {
            return sessionAttempted;
        }
    }

    public boolean isOnboardingOrWhatsNewShownThisSession() {
        synchronized (lock) {
            return onboardingOrWhatsNewShownThisSession;
        }
    }
}
