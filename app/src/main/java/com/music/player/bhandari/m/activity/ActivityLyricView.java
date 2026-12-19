package com.music.player.bhandari.m.activity;

import android.annotation.SuppressLint;
import android.content.Context;
import android.content.Intent;
import android.content.res.ColorStateList;
import android.graphics.Bitmap;
import android.graphics.BitmapFactory;
import android.graphics.Color;
import android.os.AsyncTask;
import android.os.Bundle;
import android.os.Handler;
import android.os.Looper;
import android.os.SystemClock;

import androidx.activity.OnBackPressedCallback;
import androidx.annotation.NonNull;
import androidx.annotation.Nullable;

import com.google.android.material.floatingactionbutton.FloatingActionButton;
import com.google.android.material.snackbar.Snackbar;

import androidx.core.graphics.Insets;
import androidx.core.view.GestureDetectorCompat;
import androidx.core.view.ViewCompat;
import androidx.core.view.WindowCompat;
import androidx.core.view.WindowInsetsCompat;
import androidx.core.view.WindowInsetsControllerCompat;
import androidx.appcompat.app.AppCompatActivity;
import androidx.recyclerview.widget.RecyclerView;
import androidx.appcompat.widget.Toolbar;

import android.text.Html;
import android.view.ActionMode;
import android.view.GestureDetector;
import android.view.LayoutInflater;
import android.view.Menu;
import android.view.MenuInflater;
import android.view.MenuItem;
import android.view.MotionEvent;
import android.view.View;
import android.view.ViewGroup;
import android.view.animation.Animation;
import android.view.animation.AnimationUtils;
import android.widget.EditText;
import android.widget.ImageView;
import android.widget.TextView;
import android.widget.Toast;

import com.afollestad.materialdialogs.DialogAction;
import com.afollestad.materialdialogs.MaterialDialog;
import com.google.firebase.analytics.FirebaseAnalytics;
import com.music.player.bhandari.m.MyApp;
import com.music.player.bhandari.m.R;
import com.music.player.bhandari.m.UIElementHelper.BottomOffsetDecoration;
import com.music.player.bhandari.m.UIElementHelper.ColorHelper;
import com.music.player.bhandari.m.UIElementHelper.MyDialogBuilder;
import com.music.player.bhandari.m.adapter.LyricsViewAdapter;
import com.music.player.bhandari.m.lyricCard.ActivityLyricCard;
import com.music.player.bhandari.m.model.Constants;
import com.music.player.bhandari.m.model.TrackItem;
import com.music.player.bhandari.m.qlyrics.LyricsAndArtistInfo.ArtistInfo.ArtistInfo;
import com.music.player.bhandari.m.qlyrics.LyricsAndArtistInfo.lyrics.Lyrics;
import com.music.player.bhandari.m.qlyrics.LyricsAndArtistInfo.lyrics.ViewLyrics;
import com.music.player.bhandari.m.qlyrics.LyricsAndArtistInfo.offlineStorage.OfflineStorageArtistBio;
import com.music.player.bhandari.m.qlyrics.LyricsAndArtistInfo.offlineStorage.OfflineStorageLyrics;
import com.music.player.bhandari.m.qlyrics.LyricsAndArtistInfo.tasks.DownloadArtInfoThread;
import com.music.player.bhandari.m.qlyrics.LyricsAndArtistInfo.tasks.DownloadLyricThread;
import com.music.player.bhandari.m.utils.UtilityFun;
import com.nshmura.snappysmoothscroller.SnapType;
import com.nshmura.snappysmoothscroller.SnappyLayoutManager;
import com.nshmura.snappysmoothscroller.SnappyLinearLayoutManager;
import com.wang.avi.AVLoadingIndicatorView;

import java.io.File;
import java.io.FileNotFoundException;
import java.io.FileOutputStream;
import java.io.IOException;
import java.io.InputStream;
import java.net.URL;
import java.util.List;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;

import butterknife.BindView;
import butterknife.ButterKnife;
import jp.wasabeef.blurry.Blurry;
import io.github.inflationx.viewpump.ViewPumpContextWrapper;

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

public class ActivityLyricView extends AppCompatActivity implements View.OnClickListener, RecyclerView.OnItemTouchListener, Lyrics.Callback
        , ActionMode.Callback, ArtistInfo.Callback {
    private Handler handler;
    private String trackTitle = "";
    private String artist = "";

    @BindView(R.id.text_view_lyric_status)
    TextView lyricStatus;
    @BindView(R.id.fab_save_lyrics)
    FloatingActionButton saveLyrics;
    @BindView(R.id.loading_lyrics_animation)
    AVLoadingIndicatorView lyricLoadAnimation;
    @BindView(R.id.dynamic_lyrics_recycler_view)
    RecyclerView recyclerView;
    @BindView(R.id.root_view_lyric_view)
    View rootView;

    private ActionMode actionMode;
    private boolean actionModeActive = false;
    private GestureDetectorCompat gestureDetector;

    private Lyrics mLyrics;
    private ArtistInfo artistInfo;

    private boolean isLyricsSaved = false;
    private boolean isRecyclerViewInitialized = false;
    private int searchGeneration = 0;

    LyricsViewAdapter adapter;

    private DownloadLyricThread lyricThread;
    private ExecutorService dbExecutor;
    private MaterialDialog searchDialog;

    @Override
    protected void onCreate(@Nullable Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);

        ColorHelper.setStatusBarGradiant(this);
        int themeSelector = MyApp.getPref().getInt(getString(R.string.pref_theme), Constants.PRIMARY_COLOR.LIGHT);
        switch (themeSelector) {
            case Constants.PRIMARY_COLOR.DARK:
                setTheme(R.style.AppThemeDark);
                break;

            case Constants.PRIMARY_COLOR.GLOSSY:
                setTheme(R.style.AppThemeDark);
                break;

            case Constants.PRIMARY_COLOR.LIGHT:
                setTheme(R.style.AppThemeLight);
                break;
        }
        setContentView(R.layout.activity_lyric_view);
        ButterKnife.bind(this);

        Toolbar toolbar = findViewById(R.id.toolbar_);
        setSupportActionBar(toolbar);

        // add back arrow to toolbar
        if (getSupportActionBar() != null) {
            getSupportActionBar().setDisplayHomeAsUpEnabled(true);
            getSupportActionBar().setDisplayShowHomeEnabled(true);
        }

        WindowCompat.setDecorFitsSystemWindows(getWindow(), false);
        WindowInsetsControllerCompat insetsController =
                WindowCompat.getInsetsController(getWindow(), getWindow().getDecorView());
        insetsController.setAppearanceLightStatusBars(false);
        insetsController.setAppearanceLightNavigationBars(false);

        final ViewGroup.MarginLayoutParams initialToolbarLp =
                (ViewGroup.MarginLayoutParams) toolbar.getLayoutParams();
        final int toolbarTopMargin = initialToolbarLp.topMargin;
        final int toolbarLeftMargin = initialToolbarLp.leftMargin;
        final int toolbarRightMargin = initialToolbarLp.rightMargin;

        final View lyricViewWrapper = findViewById(R.id.lyric_view_wrapper);
        final int wrapperPaddingLeft = lyricViewWrapper.getPaddingLeft();
        final int wrapperPaddingTop = lyricViewWrapper.getPaddingTop();
        final int wrapperPaddingRight = lyricViewWrapper.getPaddingRight();
        final int wrapperPaddingBottom = lyricViewWrapper.getPaddingBottom();

        final int recyclerPaddingLeft = recyclerView.getPaddingLeft();
        final int recyclerPaddingTop = recyclerView.getPaddingTop();
        final int recyclerPaddingRight = recyclerView.getPaddingRight();
        final int recyclerPaddingBottom = recyclerView.getPaddingBottom();

        final ViewGroup.MarginLayoutParams initialSaveLyricsLp =
                (ViewGroup.MarginLayoutParams) saveLyrics.getLayoutParams();
        final int saveLyricsEndMargin = initialSaveLyricsLp.getMarginEnd();
        final int saveLyricsBottomMargin = initialSaveLyricsLp.bottomMargin;

        ViewCompat.setOnApplyWindowInsetsListener(rootView, (v, windowInsets) -> {
            Insets bars = windowInsets.getInsets(
                    WindowInsetsCompat.Type.systemBars() | WindowInsetsCompat.Type.displayCutout());

            ViewGroup.MarginLayoutParams toolbarLp =
                    (ViewGroup.MarginLayoutParams) toolbar.getLayoutParams();
            toolbarLp.topMargin = toolbarTopMargin + bars.top;
            toolbarLp.leftMargin = toolbarLeftMargin + bars.left;
            toolbarLp.rightMargin = toolbarRightMargin + bars.right;
            toolbar.setLayoutParams(toolbarLp);

            lyricViewWrapper.setPadding(
                    wrapperPaddingLeft + bars.left,
                    wrapperPaddingTop,
                    wrapperPaddingRight + bars.right,
                    wrapperPaddingBottom);

            recyclerView.setPadding(
                    recyclerPaddingLeft,
                    recyclerPaddingTop,
                    recyclerPaddingRight,
                    recyclerPaddingBottom + bars.bottom);

            boolean isRtl = v.getResources().getConfiguration().getLayoutDirection()
                    == View.LAYOUT_DIRECTION_RTL;
            int endInset = isRtl ? bars.left : bars.right;
            ViewGroup.MarginLayoutParams saveLyricsLp =
                    (ViewGroup.MarginLayoutParams) saveLyrics.getLayoutParams();
            saveLyricsLp.setMarginEnd(saveLyricsEndMargin + endInset);
            saveLyricsLp.bottomMargin = saveLyricsBottomMargin + bars.bottom;
            saveLyrics.setLayoutParams(saveLyricsLp);

            return windowInsets;
        });

        handler = new Handler(Looper.getMainLooper());
        dbExecutor = Executors.newSingleThreadExecutor();

        initializeListeners();

        getOnBackPressedDispatcher().addCallback(this, new OnBackPressedCallback(true) {
            @Override
            public void handleOnBackPressed() {
                finish();
                overridePendingTransition(android.R.anim.slide_in_left, android.R.anim.slide_out_right);
            }
        });

        if (savedInstanceState != null) {
            mLyrics = savedInstanceState.getParcelable("lyrics");
            artistInfo = savedInstanceState.getParcelable("artInfo");
            trackTitle = savedInstanceState.getString("track_title");
            artist = savedInstanceState.getString("artist");
            if (trackTitle == null || artist == null) {
                Bundle extras = getIntent() != null ? getIntent().getExtras() : null;
                if (extras == null) {
                    finish();
                    return;
                }
                if (trackTitle == null) {
                    trackTitle = extras.getString("track_title");
                }
                if (artist == null) {
                    artist = extras.getString("artist");
                }
            }
            trackTitle = trackTitle != null ? trackTitle : "";
            artist = artist != null ? artist : "";
            if (mLyrics == null && (trackTitle.trim().isEmpty() || artist.trim().isEmpty())) {
                finish();
                return;
            }
            updateLyrics(false);
        } else if (!loadFromIntent(getIntent())) {
            finish();
        }
    }

    private void initializeListeners() {
        lyricStatus.setOnClickListener(this);
        saveLyrics.setBackgroundTintList(ColorStateList.valueOf(ColorHelper.getWidgetColor()));
        saveLyrics.setOnClickListener(this);
        rootView.setBackgroundColor(ColorHelper.getColor(R.color.blackTransparent));
    }

    @Override
    public void onClick(View v) {
        switch (v.getId()) {
            case R.id.fab_save_lyrics:
                handleSaveOrDeleteLyricsClick();
                break;

            case R.id.lyrics_line:
                int idx = recyclerView.getChildAdapterPosition(v);
                if (actionModeActive && idx != RecyclerView.NO_POSITION) {
                    myToggleSelection(idx);
                    return;
                }
                break;

            case R.id.text_view_lyric_status:
                mLyrics = null;
                updateLyrics(true);
                break;
        }
    }

    private void showSnackbarForGeneration(final String message, final int generation) {
        handler.post(() -> {
            if (isFinishing() || isDestroyed() || generation != searchGeneration || rootView == null) {
                return;
            }
            Snackbar.make(rootView, message, Snackbar.LENGTH_SHORT).show();
        });
    }

    private static boolean equalsIgnoreCaseSafe(@Nullable String first, @Nullable String second) {
        String safeFirst = first != null ? first : "";
        String safeSecond = second != null ? second : "";
        return safeFirst.equalsIgnoreCase(safeSecond);
    }

    private static String nonEmptyOrFallback(@Nullable String primary, @Nullable String fallback) {
        if (primary != null && !primary.trim().isEmpty()) {
            return primary;
        }
        return fallback != null ? fallback : "";
    }

    private boolean matchesCurrentTrack(@Nullable Lyrics lyrics) {
        return lyrics != null
                && lyrics.getFlag() == Lyrics.POSITIVE_RESULT
                && equalsIgnoreCaseSafe(lyrics.getOriginalArtist(), artist)
                && equalsIgnoreCaseSafe(lyrics.getOriginalTrack(), trackTitle);
    }

    private void handleSaveOrDeleteLyricsClick() {
        if (dbExecutor == null || dbExecutor.isShutdown()) {
            return;
        }
        final Lyrics currentLyrics = mLyrics;
        final String currentTrack = trackTitle != null ? trackTitle : "";
        final String currentArtist = artist != null ? artist : "";
        final long currentTrackId = currentLyrics != null ? currentLyrics.getTrackId() : -1;
        final boolean currentlySaved = isLyricsSaved;
        final int generation = searchGeneration;

        dbExecutor.execute(() -> saveOrDeleteLyrics(
                currentLyrics, currentTrack, currentArtist, currentTrackId, currentlySaved, generation));
    }

    private void saveOrDeleteLyrics(@Nullable final Lyrics currentLyrics,
                                    @NonNull final String currentTrack,
                                    @NonNull final String currentArtist,
                                    final long currentTrackId,
                                    final boolean currentlySaved,
                                    final int generation) {
        if (currentlySaved) {
            if (OfflineStorageLyrics.clearLyricsFromDB(currentTrack, currentTrackId)) {
                boolean presentInDb = OfflineStorageLyrics.isLyricsPresentInDB(currentTrack, currentTrackId);
                applySavedStateOnUiThread(presentInDb, generation, getString(R.string.lyrics_removed), null, false);
            }
        } else {
            if (currentLyrics != null
                    && currentLyrics.getFlag() == Lyrics.POSITIVE_RESULT
                    && equalsIgnoreCaseSafe(currentLyrics.getOriginalTrack(), currentTrack)
                    && equalsIgnoreCaseSafe(currentLyrics.getOriginalArtist(), currentArtist)) {
                TrackItem item = new TrackItem();
                item.setArtist(currentArtist);
                item.setTitle(currentTrack);
                item.setId(-1);
                if (OfflineStorageLyrics.putExternalLyricsInDB(currentLyrics, item)) {
                    boolean presentInDb = OfflineStorageLyrics.isLyricsPresentInDB(currentTrack, -1);
                    applySavedStateOnUiThread(presentInDb, generation, getString(R.string.lyrics_saved), currentLyrics, true);
                } else {
                    showSnackbarForGeneration(getString(R.string.error_saving_lyrics), generation);
                }
            } else {
                showSnackbarForGeneration(getString(R.string.error_saving_lyrics), generation);
            }
        }
    }

    private void applySavedStateOnUiThread(final boolean saved,
                                           final int generation,
                                           @Nullable final String snackbarMessage,
                                           @Nullable final Lyrics savedLyrics,
                                           final boolean updateTrackIdToExternal) {
        handler.post(() -> {
            if (isFinishing() || isDestroyed() || generation != searchGeneration) {
                return;
            }
            if (updateTrackIdToExternal && savedLyrics != null) {
                savedLyrics.setTrackId(-1);
            }
            isLyricsSaved = saved;
            saveLyrics.setImageResource(saved ? R.drawable.ic_delete_black_24dp : R.drawable.ic_save_black_24dp);
            if (snackbarMessage != null && rootView != null) {
                Snackbar.make(rootView, snackbarMessage, Snackbar.LENGTH_SHORT).show();
            }
        });
    }

    private void refreshSaveDeleteFabDrawable() {
        if (dbExecutor == null || dbExecutor.isShutdown()) {
            return;
        }
        final String currentTrack = trackTitle != null ? trackTitle : "";
        final long currentTrackId = mLyrics != null ? mLyrics.getTrackId() : -1;
        final int generation = searchGeneration;

        dbExecutor.execute(() -> {
            final boolean present = OfflineStorageLyrics.isLyricsPresentInDB(currentTrack, currentTrackId);
            applySavedStateOnUiThread(present, generation, null, null, false);
        });
    }

    @Override
    protected void onPause() {
        super.onPause();
        MyApp.isAppVisible = false;
        if (actionMode != null) {
            actionMode.finish();
            actionMode = null;
        }
    }

    @Override
    protected void onSaveInstanceState(@NonNull Bundle savedInstanceState) {
        super.onSaveInstanceState(savedInstanceState);
        savedInstanceState.putParcelable("lyrics", mLyrics);
        savedInstanceState.putParcelable("artInfo", artistInfo);
        savedInstanceState.putString("track_title", trackTitle);
        savedInstanceState.putString("artist", artist);
    }

    @Override
    protected void onNewIntent(Intent intent) {
        super.onNewIntent(intent);
        setIntent(intent);
        if (actionMode != null) {
            actionMode.finish();
            actionMode = null;
        }
        if (!loadFromIntent(intent)) {
            finish();
        }
    }

    @Override
    protected void onResume() {
        super.onResume();
        MyApp.isAppVisible = true;
    }

    @Override
    protected void onDestroy() {
        cancelPendingLyricFetch();
        if (searchDialog != null && searchDialog.isShowing()) {
            searchDialog.dismiss();
        }
        searchDialog = null;
        if (dbExecutor != null) {
            dbExecutor.shutdownNow();
            dbExecutor = null;
        }
        if (handler != null) {
            handler.removeCallbacksAndMessages(null);
        }
        super.onDestroy();
    }

    private void cancelPendingLyricFetch() {
        if (lyricThread != null) {
            lyricThread.setCallback(null);
            lyricThread = null;
        }
    }

    private void clearBackgroundImage() {
        ImageView backgroundImage = findViewById(R.id.full_screen_iv);
        if (backgroundImage != null) {
            backgroundImage.clearAnimation();
            backgroundImage.setImageDrawable(null);
        }
    }

    private boolean loadFromIntent(@Nullable Intent intent) {
        Bundle extras = intent != null ? intent.getExtras() : null;
        if (extras == null) {
            return false;
        }

        Object lyricsExtra = extras.get("lyrics");
        Lyrics parsedLyrics = (lyricsExtra instanceof Lyrics) ? (Lyrics) lyricsExtra : null;
        String intentTitle = extras.getString("track_title");
        String intentArtist = extras.getString("artist");
        String normalizedTitle = intentTitle != null ? intentTitle : "";
        String normalizedArtist = intentArtist != null ? intentArtist : "";

        if (parsedLyrics == null && (normalizedTitle.trim().isEmpty() || normalizedArtist.trim().isEmpty())) {
            return false;
        }

        if (extras.getBoolean("from_notif", false)) {
            try {
                Bundle bundle = new Bundle();
                bundle.putString(FirebaseAnalytics.Param.CONTENT_TYPE, "notification_clicked");
                UtilityFun.logEvent(bundle);
            } catch (Exception ignored) {
            }
        }

        cancelPendingLyricFetch();
        searchGeneration++;
        clearBackgroundImage();

        mLyrics = parsedLyrics;
        artistInfo = null;
        isLyricsSaved = false;
        saveLyrics.setImageResource(R.drawable.ic_save_black_24dp);
        trackTitle = normalizedTitle;
        artist = normalizedArtist;

        updateLyrics(false);
        return true;
    }

    private void searchNewSong(String newTrackTitle, String newArtist) {
        if (actionMode != null) {
            actionMode.finish();
            actionMode = null;
        }
        cancelPendingLyricFetch();
        searchGeneration++;
        clearBackgroundImage();

        mLyrics = null;
        artistInfo = null;
        isLyricsSaved = false;
        saveLyrics.setImageResource(R.drawable.ic_save_black_24dp);
        trackTitle = newTrackTitle != null ? newTrackTitle : "";
        artist = newArtist != null ? newArtist : "";

        Intent updatedIntent = new Intent(this, ActivityLyricView.class);
        updatedIntent.putExtra("track_title", trackTitle);
        updatedIntent.putExtra("artist", artist);
        setIntent(updatedIntent);

        updateLyrics(false);
    }

    @Override
    public boolean onCreateOptionsMenu(Menu menu) {
        getMenuInflater().inflate(R.menu.menu_lyric_view, menu);
        return super.onCreateOptionsMenu(menu);
    }

    @Override
    public boolean onPrepareOptionsMenu(Menu menu) {
        return super.onPrepareOptionsMenu(menu);
    }

    @Override
    public boolean onOptionsItemSelected(MenuItem item) {
        switch (item.getItemId()) {
            case android.R.id.home:
                getOnBackPressedDispatcher().onBackPressed();
                return true;

            case R.id.action_share:
                shareLyrics();
                break;

            case R.id.action_wrong_lyrics:
                wrongLyrics();
                break;

            case R.id.action_search:
                searchLyricDialog();
                break;
        }
        return super.onOptionsItemSelected(item);
    }

    private void searchLyricDialog() {
        if (searchDialog != null && searchDialog.isShowing()) {
            searchDialog.dismiss();
        }

        View layout = LayoutInflater.from(this).inflate(R.layout.lyric_search_dialog, null);
        final EditText trackTitleEditText = layout.findViewById(R.id.track_title_edit);
        final EditText artistTextView = layout.findViewById(R.id.artist_edit);
        final boolean[] submitted = {false};
        final MaterialDialog[] dialogHolder = new MaterialDialog[1];

        trackTitleEditText.setText(trackTitle);
        if (artist != null && !artist.trim().isEmpty()
                && !artist.trim().equalsIgnoreCase(getString(R.string.unknown_artist))) {
            artistTextView.setText(artist);
        } else {
            artistTextView.setText("");
        }

        final Runnable focusRunnable = () -> {
            if (isFinishing() || isDestroyed()
                    || dialogHolder[0] == null || !dialogHolder[0].isShowing()
                    || artistTextView.hasFocus()) {
                return;
            }
            long now = SystemClock.uptimeMillis();
            MotionEvent downEvent = MotionEvent.obtain(now, now, MotionEvent.ACTION_DOWN, 0, 0, 0);
            MotionEvent upEvent = MotionEvent.obtain(now, now, MotionEvent.ACTION_UP, 0, 0, 0);
            try {
                trackTitleEditText.dispatchTouchEvent(downEvent);
                trackTitleEditText.dispatchTouchEvent(upEvent);
            } finally {
                downEvent.recycle();
                upEvent.recycle();
            }
        };

        Runnable cancelPendingCallbacks = () -> handler.removeCallbacks(focusRunnable);

        MaterialDialog dialog = new MyDialogBuilder(this)
                .title(R.string.title_search_lyrics)
                .customView(layout, true)
                .positiveText(R.string.pos_search_lyric)
                .negativeText(R.string.cancel)
                .autoDismiss(false)
                .onPositive((d, which) -> {
                    if (submitted[0]) {
                        return;
                    }
                    String titleText = trackTitleEditText.getText().toString().trim();
                    String artistName = artistTextView.getText().toString().trim();
                    boolean hasError = false;
                    if (titleText.isEmpty()) {
                        trackTitleEditText.setError(getString(R.string.error_empty_title_lyric_search));
                        hasError = true;
                    } else {
                        trackTitleEditText.setError(null);
                    }
                    if (artistName.isEmpty()) {
                        artistTextView.setError(getString(R.string.error_empty_artist_lyric_search));
                        hasError = true;
                    } else {
                        artistTextView.setError(null);
                    }
                    if (hasError) {
                        if (titleText.isEmpty()) {
                            trackTitleEditText.requestFocus();
                        } else {
                            artistTextView.requestFocus();
                        }
                        return;
                    }
                    submitted[0] = true;
                    d.getActionButton(DialogAction.POSITIVE).setEnabled(false);
                    cancelPendingCallbacks.run();
                    if (d.isShowing()) {
                        d.dismiss();
                    }
                    if (!isFinishing() && !isDestroyed()) {
                        searchNewSong(titleText, artistName);
                    }
                })
                .onNegative((d, which) -> {
                    cancelPendingCallbacks.run();
                    d.dismiss();
                })
                .cancelListener(d -> cancelPendingCallbacks.run())
                .dismissListener(d -> {
                    cancelPendingCallbacks.run();
                    if (searchDialog == d) {
                        searchDialog = null;
                    }
                })
                .build();

        dialogHolder[0] = dialog;
        searchDialog = dialog;
        dialog.show();
        handler.postDelayed(focusRunnable, 200);
    }

    public void wrongLyrics() {
        if (mLyrics == null || mLyrics.getFlag() != Lyrics.POSITIVE_RESULT) {
            Toast.makeText(this, getString(R.string.error_no_lyrics), Toast.LENGTH_SHORT).show();
            return;
        }

        if (mLyrics.getSource() == null || !mLyrics.getSource().equals(ViewLyrics.clientUserAgent)) {
            Toast.makeText(this, "No lyrics from other sources available!", Toast.LENGTH_SHORT).show();
            return;
        }

        Executors.newSingleThreadExecutor().execute(new Runnable() {
            @Override
            public void run() {
                if (artist != null && trackTitle != null) {
                    try {
                        ViewLyrics.fromMetaData(ActivityLyricView.this, artist, trackTitle, null, ActivityLyricView.this);
                    } catch (Exception e) {
                        e.printStackTrace();
                    }
                }
            }
        });

    }

    private void shareLyrics() {
        if (mLyrics == null || mLyrics.getFlag() != Lyrics.POSITIVE_RESULT) {
            Snackbar.make(rootView, getString(R.string.error_no_lyrics)
                    , Snackbar.LENGTH_SHORT).show();
            return;
        }

        String shareTrack = nonEmptyOrFallback(mLyrics.getTrack(), trackTitle);
        String shareArtist = nonEmptyOrFallback(mLyrics.getArtist(), artist);
        String shareBody = getString(R.string.lyrics_share_text);
        shareBody += "\n\nTrack : " + shareTrack + "\n" + "Artist : " + shareArtist + "\n\n";
        if (mLyrics.isLRC() && adapter != null) {
            shareBody += Html.fromHtml(adapter.getStaticLyrics()).toString();
        } else if (mLyrics.getText() != null) {
            shareBody += Html.fromHtml(mLyrics.getText());
        }

        shareTextIntent(shareBody);
    }

    private void shareTextIntent(String shareBody) {
        Intent sharingIntent = new Intent(Intent.ACTION_SEND);
        sharingIntent.setType("text/plain");
        sharingIntent.putExtra(Intent.EXTRA_SUBJECT, "Lyrics");
        sharingIntent.putExtra(Intent.EXTRA_TEXT, shareBody);
        startActivity(Intent.createChooser(sharingIntent, "Lyrics share!"));
    }

    private void updateLyrics(boolean discardCache) {
        if (trackTitle == null) {
            trackTitle = "";
        }
        if (artist == null) {
            artist = "";
        }

        if (getSupportActionBar() != null) {
            getSupportActionBar().setTitle(trackTitle);
            getSupportActionBar().setSubtitle(!artist.trim().isEmpty() ? artist : null);
        }

        TrackItem item = new TrackItem();
        item.setArtist(artist);
        item.setTitle(trackTitle);
        item.setId(-1);

        if (!discardCache && matchesCurrentTrack(mLyrics)) {
            onLyricsDownloaded(mLyrics);
            return;
        }

        //set loading animation
        lyricLoadAnimation.setVisibility(View.VISIBLE);
        lyricLoadAnimation.show();

        //lyricCopyRightText.setVisibility(View.GONE);
        recyclerView.setVisibility(View.GONE);

        lyricStatus.setVisibility(View.VISIBLE);
        lyricStatus.setText(getString(R.string.lyrics_loading));

        //check in offline storage
        //for saved lyrics
        Lyrics dbLyrics = OfflineStorageLyrics.getExternalLyricsFromDB(item);
        if (matchesCurrentTrack(dbLyrics)) {
            mLyrics = dbLyrics;
            onLyricsDownloaded(mLyrics);
            return;
        }
        mLyrics = null;

        if (!discardCache) {
            Lyrics cachedLyrics = OfflineStorageLyrics.getLyricsFromCache(item);
            if (cachedLyrics != null) {
                if (matchesCurrentTrack(cachedLyrics)) {
                    mLyrics = cachedLyrics;
                    onLyricsDownloaded(mLyrics);
                    return;
                } else if (cachedLyrics.getFlag() != Lyrics.POSITIVE_RESULT) {
                    OfflineStorageLyrics.clearLyricsFromCache(cachedLyrics);
                }
            }
        }

        if (UtilityFun.isConnectedToInternet()) {
            fetchLyrics(item.getArtist(), item.getTitle(), null);
        } else {
            lyricStatus.setText(getString(R.string.no_connection));
            lyricLoadAnimation.hide();
            lyricLoadAnimation.setVisibility(View.GONE);
        }
    }

    private void fetchArtistImage(String artistName) {
        if (artistName == null || artistName.trim().isEmpty()) {
            return;
        }
        String filteredArtist = UtilityFun.filterArtistString(artistName).trim();
        if (filteredArtist.isEmpty()) {
            return;
        }

        final int requestGeneration = searchGeneration;
        if (artistInfo != null && artistInfo.getFlag() == ArtistInfo.POSITIVE
                && artistInfo.getImageUrl() != null && !artistInfo.getImageUrl().isEmpty()
                && (equalsIgnoreCaseSafe(artistInfo.getOriginalArtist(), filteredArtist)
                || equalsIgnoreCaseSafe(artistInfo.getCorrectedArtist(), filteredArtist)
                || equalsIgnoreCaseSafe(artistInfo.getOriginalArtist(), artistName.trim())
                || equalsIgnoreCaseSafe(artistInfo.getCorrectedArtist(), artistName.trim()))) {
            new ActivityLyricView.SetBlurryImagetask(requestGeneration).execute(artistInfo);
            return;
        }

        ArtistInfo cachedArtistInfo = OfflineStorageArtistBio.getArtistInfoFromCache(filteredArtist);
        if (cachedArtistInfo != null && cachedArtistInfo.getFlag() == ArtistInfo.POSITIVE
                && cachedArtistInfo.getImageUrl() != null && !cachedArtistInfo.getImageUrl().isEmpty()) {
            onArtInfoDownloaded(cachedArtistInfo);
        } else {
            new DownloadArtInfoThread(info -> {
                if (requestGeneration != searchGeneration) {
                    return;
                }
                onArtInfoDownloaded(info);
            }, filteredArtist, null).start();
        }
    }

    private void fetchLyrics(String... params) {

        String artist = params[0];
        String title = params[1];

        ///filter title string
        //title = filterTitleString(title);

        String url = null;
        if (params.length > 2)
            url = params[2];

        if (artist != null && title != null) {
            cancelPendingLyricFetch();
            if (url == null)
                lyricThread = new DownloadLyricThread(this, true, null, artist, title);
            else
                lyricThread = new DownloadLyricThread(this, true, null, url, artist, title);
            lyricThread.start();
        }
    }

    @Override
    public void onLyricsDownloaded(Lyrics lyrics) {
        if (isFinishing() || isDestroyed() || lyrics == null) {
            return;
        }
        if (!(equalsIgnoreCaseSafe(lyrics.getOriginalArtist(), artist)
                && equalsIgnoreCaseSafe(lyrics.getOriginalTrack(), trackTitle))) {
            return;
        }

        lyricLoadAnimation.hide();
        lyricLoadAnimation.setVisibility(View.GONE);
        mLyrics = lyrics;
        if (lyrics.getFlag() == Lyrics.POSITIVE_RESULT) {
            //put lyrics to cache
            OfflineStorageLyrics.putLyricsToCache(lyrics);

            lyricStatus.setVisibility(View.GONE);
            recyclerView.setVisibility(View.VISIBLE);

            String displayTrack = nonEmptyOrFallback(lyrics.getTrack(), trackTitle);
            String displayArtist = nonEmptyOrFallback(lyrics.getArtist(), artist);
            if (getSupportActionBar() != null) {
                getSupportActionBar().setTitle(displayTrack);
                getSupportActionBar().setSubtitle(!displayArtist.trim().isEmpty() ? displayArtist : null);
            }

            //if(!lyrics.getArtist().equals(mLyrics.getArtist())){
            fetchArtistImage(displayArtist);
            //}

            initializeLyricsView();
        } else {
            lyricStatus.setText(getString(R.string.tap_to_refresh_lyrics));
            lyricStatus.setVisibility(View.VISIBLE);
            recyclerView.setVisibility(View.GONE);
        }

        refreshSaveDeleteFabDrawable();
    }

    private void initializeLyricsView() {
        if (mLyrics == null) {
            return;
        }

        if (actionMode != null) {
            actionMode.finish();
            actionMode = null;
        }

        adapter = new LyricsViewAdapter(this, mLyrics);
        adapter.setNoDynamicLyrics(true);
        SnappyLayoutManager snappyLinearLayoutManager = new SnappyLinearLayoutManager(this);
        snappyLinearLayoutManager.setSnapType(SnapType.CENTER);
        snappyLinearLayoutManager.setSnapDuration(1500);
        //layoutManager.setSnapInterpolator(new DecelerateInterpolator());

        // Attach layout manager to the RecyclerView:
        recyclerView.setLayoutManager((RecyclerView.LayoutManager) snappyLinearLayoutManager);
        recyclerView.setHasFixedSize(true);
        recyclerView.setAdapter(adapter);

        if (!isRecyclerViewInitialized) {
            float offsetPx = getResources().getDimension(R.dimen.bottom_offset_secondary_lib);
            BottomOffsetDecoration bottomOffsetDecoration = new BottomOffsetDecoration((int) offsetPx);
            recyclerView.addItemDecoration(bottomOffsetDecoration);
            recyclerView.addOnItemTouchListener(this);
            gestureDetector =
                    new GestureDetectorCompat(this, new ActivityLyricView.RecyclerViewDemoOnGestureListener());
            isRecyclerViewInitialized = true;
        }
    }

    private void setBlurryBackground(Bitmap b) {
        if (isFinishing() || isDestroyed() || b == null) {
            return;
        }
        ImageView backgroundImage = findViewById(R.id.full_screen_iv);
        if (backgroundImage == null) {
            return;
        }
        Animation fadeIn = AnimationUtils.loadAnimation(this, R.anim.fade_in);
        fadeIn.setDuration(2000);
        backgroundImage.startAnimation(fadeIn);

        Blurry.with(this).radius(1).color(Color.argb(100
                , 50, 0, 0)).from(b).into(backgroundImage);
    }

    @Override
    public void onArtInfoDownloaded(ArtistInfo artistInfo) {
        if (isFinishing() || isDestroyed()) {
            return;
        }
        if (artistInfo == null || artistInfo.getFlag() != ArtistInfo.POSITIVE
                || artistInfo.getImageUrl() == null || artistInfo.getImageUrl().isEmpty()) {
            this.artistInfo = null;
            return;
        }
        this.artistInfo = artistInfo;
        OfflineStorageArtistBio.putArtistInfoToCache(artistInfo);
        new ActivityLyricView.SetBlurryImagetask(searchGeneration).execute(artistInfo);
    }

    private class RecyclerViewDemoOnGestureListener extends GestureDetector.SimpleOnGestureListener {

        @Override
        public boolean onSingleTapConfirmed(MotionEvent e) {
            View view = recyclerView.findChildViewUnder(e.getX(), e.getY());
            if (view != null) {
                onClick(view);
            }
            return super.onSingleTapConfirmed(e);
        }

        @Override
        public void onLongPress(MotionEvent e) {
            View view = recyclerView.findChildViewUnder(e.getX(), e.getY());
            if (view == null || actionModeActive) {
                return;
            }
            int idx = recyclerView.getChildAdapterPosition(view);
            if (idx == RecyclerView.NO_POSITION) {
                return;
            }
            // Start the CAB using the ActionMode.Callback defined above
            actionMode = startActionMode(ActivityLyricView.this);
            if (actionMode == null) {
                return;
            }
            actionModeActive = true;
            myToggleSelection(idx);
            super.onLongPress(e);
        }
    }

    private void myToggleSelection(int idx) {
        if (adapter == null || actionMode == null) {
            return;
        }
        adapter.toggleSelection(idx);
        //String title = adapter.getSelectedItemCount();
        //actionMode.setTitle(title);
        if (adapter.getSelectedItemCount() == 0) {
            actionMode.finish();
            actionMode = null;
            return;
        }
        int numberOfItems = adapter.getSelectedItemCount();
        String selectionString = numberOfItems == 1 ? " item selected" : " items selected";
        String title = numberOfItems + selectionString;
        actionMode.setTitle(title);
    }

    @SuppressLint("StaticFieldLeak")
    private class SetBlurryImagetask extends AsyncTask<ArtistInfo, String, Bitmap> {

        private final int generation;
        Bitmap b;

        SetBlurryImagetask(int generation) {
            this.generation = generation;
        }

        @Override
        protected Bitmap doInBackground(ArtistInfo... params) {

            //store file in cache with artist id as name
            //create folder in cache for artist images
            String CACHE_ART_THUMBS = MyApp.getContext().getCacheDir() + "/art_thumbs/";
            String actual_file_path = CACHE_ART_THUMBS + params[0].getOriginalArtist();
            File f = new File(CACHE_ART_THUMBS);
            if (!f.exists()) {
                f.mkdir();
            }
            if (!new File(actual_file_path).exists()) {
                //create file
                FileOutputStream fos = null;
                try {
                    fos = new FileOutputStream(new File(actual_file_path));
                    URL url = new URL(params[0].getImageUrl());
                    InputStream inputStream = url.openConnection().getInputStream();
                    byte[] buffer = new byte[1024];
                    int bufferLength = 0;
                    while ((bufferLength = inputStream.read(buffer)) > 0) {
                        fos.write(buffer, 0, bufferLength);
                    }
                    fos.close();
                } catch (FileNotFoundException e) {
                    e.printStackTrace();
                } catch (IOException e) {
                    e.printStackTrace();
                }

            }

            b = BitmapFactory.decodeFile(actual_file_path);
            return b;
        }

        protected void onPostExecute(Bitmap b) {
            if (isFinishing() || isDestroyed() || generation != searchGeneration) {
                return;
            }
            if (b != null) {
                setBlurryBackground(b);
            }
        }
    }

    @Override
    protected void attachBaseContext(Context newBase) {
        super.attachBaseContext(ViewPumpContextWrapper.wrap(newBase));
    }

    @Override
    public boolean onInterceptTouchEvent(RecyclerView rv, MotionEvent e) {
        if (gestureDetector != null) {
            gestureDetector.onTouchEvent(e);
        }
        return false;
    }

    @Override
    public void onTouchEvent(RecyclerView rv, MotionEvent e) {

    }

    @Override
    public void onRequestDisallowInterceptTouchEvent(boolean disallowIntercept) {

    }

    @Override
    public boolean onCreateActionMode(ActionMode actionMode, Menu menu) {
        MenuInflater inflater = actionMode.getMenuInflater();
        inflater.inflate(R.menu.menu_cab_recyclerview_lyrics, menu);
        return true;
    }

    @Override
    public boolean onPrepareActionMode(ActionMode actionMode, Menu menu) {
        return false;
    }

    @Override
    public boolean onActionItemClicked(ActionMode actionMode, MenuItem menuItem) {
        switch (menuItem.getItemId()) {
            case R.id.menu_share:
                shareTextIntent(getSelectedLyricString().toString());
                actionMode.finish();
                actionModeActive = false;
                break;

            case R.id.menu_lyric_card:
                if (mLyrics == null) {
                    break;
                }
                Intent intent = new Intent(this, ActivityLyricCard.class);
                intent.putExtra("lyric", getSelectedLyricString().toString())
                        .putExtra("artist", nonEmptyOrFallback(mLyrics.getArtist(), artist))
                        .putExtra("track", nonEmptyOrFallback(mLyrics.getTrack(), trackTitle));
                startActivity(intent);
                break;
        }
        return false;
    }

    private StringBuilder getSelectedLyricString() {
        StringBuilder shareString = new StringBuilder();
        if (adapter == null) {
            return shareString;
        }
        List<Integer> selectedItemPositions = adapter.getSelectedItems();
        int currPos;
        for (int i = 0; i <= selectedItemPositions.size() - 1; i++) {
            currPos = selectedItemPositions.get(i);
            String lyricLine = adapter.getLineAtPosition(currPos);
            if (lyricLine != null) {
                shareString.append(lyricLine).append("\n");
            }
        }
        return shareString;
    }

    @Override
    public void onDestroyActionMode(ActionMode actionMode) {
        this.actionMode = null;
        actionModeActive = false;
        if (adapter != null) {
            adapter.clearSelections();
        }
    }
}
