package com.music.player.bhandari.m.activity;

import android.content.ActivityNotFoundException;
import android.content.BroadcastReceiver;
import android.content.ContentValues;
import android.content.Context;
import android.content.Intent;
import android.content.IntentFilter;
import android.graphics.Typeface;
import android.net.Uri;
import android.os.Bundle;
import android.provider.MediaStore;
import android.text.SpannableString;
import android.text.Spanned;
import android.text.TextPaint;
import android.text.method.LinkMovementMethod;
import android.text.style.ClickableSpan;
import android.util.Log;
import android.view.LayoutInflater;
import android.view.View;
import android.view.ViewGroup;
import android.view.inputmethod.InputMethodManager;
import android.widget.Button;
import android.widget.EditText;
import android.widget.TextView;
import android.widget.Toast;

import androidx.annotation.NonNull;
import androidx.annotation.Nullable;
import androidx.fragment.app.Fragment;
import androidx.localbroadcastmanager.content.LocalBroadcastManager;

import com.music.player.bhandari.m.MyApp;
import com.music.player.bhandari.m.R;
import com.music.player.bhandari.m.customViews.MyScrollView;
import com.music.player.bhandari.m.interfaces.DoubleClickListener;
import com.music.player.bhandari.m.model.Constants;
import com.music.player.bhandari.m.model.TrackItem;
import com.music.player.bhandari.m.qlyrics.LyricsAndArtistInfo.ArtistInfo.ArtistInfo;
import com.music.player.bhandari.m.qlyrics.LyricsAndArtistInfo.tasks.DownloadArtistBioThread;
import com.music.player.bhandari.m.service.PlayerService;
import com.music.player.bhandari.m.utils.UtilityFun;
import com.wang.avi.AVLoadingIndicatorView;

import butterknife.BindView;
import butterknife.ButterKnife;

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

public class FragmentArtistInfo extends Fragment implements ArtistInfo.Callback {

    private static final String TAG = "FragmentArtistInfo";

    private View layout;
    private BroadcastReceiver mArtistUpdateReceiver;
    private ArtistInfo mArtistInfo;

    @BindView(R.id.scroll_view_Art_info)
    MyScrollView scrollView;
    @BindView(R.id.text_view_art_bio_frag)
    TextView artBioText;
    @BindView(R.id.retry_text_view)
    TextView retryText;
    @BindView(R.id.update_track_metadata)
    TextView updateTagsText;
    @BindView(R.id.loading_lyrics_animation)
    AVLoadingIndicatorView lyricLoadAnimation;
    @BindView(R.id.track_artist_artsi_bio_frag)
    EditText artistEdit;
    @BindView(R.id.button_update_metadata)
    Button buttonUpdateMetadata;

    private PlayerService playerService;
    private int activeRequestId = 0;
    private String inFlightArtist = null;
    private boolean isPageVisible = false;

    @Nullable
    @Override
    public View onCreateView(@NonNull LayoutInflater inflater, @Nullable ViewGroup container, @Nullable Bundle savedInstanceState) {
        layout = inflater.inflate(R.layout.fragment_artist_info, container, false);
        ButterKnife.bind(this, layout);
        playerService = MyApp.getService();

        if (playerService == null) {
            UtilityFun.restartApp();
            return layout;
        }

        lyricLoadAnimation.hide();
        lyricLoadAnimation.setVisibility(View.GONE);
        isPageVisible = isActivityArtistBioPageSelected();

        buttonUpdateMetadata.setOnClickListener(new View.OnClickListener() {
            @Override
            public void onClick(View v) {
                TrackItem item = playerService.getCurrentTrack();
                if (item == null || getContext() == null) {
                    return;
                }

                String editedArtist = artistEdit.getText().toString().trim();

                if (editedArtist.isEmpty()) {
                    Toast.makeText(getContext(), getString(R.string.te_error_empty_field), Toast.LENGTH_SHORT).show();
                    return;
                }

                if (!editedArtist.equals(item.getArtist())) {
                    // changes made, save those
                    Uri uri = MediaStore.Audio.Media.EXTERNAL_CONTENT_URI;
                    ContentValues values = new ContentValues();
                    values.put(MediaStore.Audio.Media.ARTIST, editedArtist);
                    try {
                        if (item.getId() > 0) {
                            getContext().getContentResolver().update(
                                    uri,
                                    values,
                                    MediaStore.Audio.Media._ID + "=?",
                                    new String[]{String.valueOf(item.getId())}
                            );
                        } else if (item.getTitle() != null) {
                            getContext().getContentResolver().update(
                                    uri,
                                    values,
                                    MediaStore.Audio.Media.TITLE + "=?",
                                    new String[]{item.getTitle()}
                            );
                        }
                    } catch (Exception e) {
                        Log.w(TAG, "Unable to update MediaStore artist tag", e);
                    }

                    Intent intent = new Intent(getContext(), ActivityNowPlaying.class);
                    intent.putExtra("refresh", true);
                    intent.putExtra("position", playerService.getCurrentTrackPosition());
                    intent.putExtra("originalTitle", item.getTitle());
                    intent.putExtra("title", item.getTitle());
                    intent.putExtra("artist", editedArtist);
                    intent.putExtra("album", item.getAlbum());
                    startActivity(intent);

                    artistEdit.setVisibility(View.GONE);
                    updateTagsText.setVisibility(View.GONE);
                    buttonUpdateMetadata.setVisibility(View.GONE);
                    buttonUpdateMetadata.setClickable(false);

                    if (getActivity() != null) {
                        View view = getActivity().getCurrentFocus();
                        if (view != null) {
                            InputMethodManager imm = (InputMethodManager) getActivity()
                                    .getSystemService(Context.INPUT_METHOD_SERVICE);
                            if (imm != null) {
                                imm.hideSoftInputFromWindow(view.getWindowToken(), 0);
                            }
                        }
                    }
                } else {
                    Toast.makeText(getContext(), getString(R.string.change_tags_to_update), Toast.LENGTH_SHORT).show();
                }
            }
        });

        // retry / visibility toggle click listener
        layout.findViewById(R.id.ll_art_bio).setOnClickListener(new DoubleClickListener() {
            @Override
            public void onSingleClick(View v) {
                if (retryText.getVisibility() == View.VISIBLE) {
                    downloadArtInfo();
                }
            }

            @Override
            public void onDoubleClick(View v) {
                // if retry/error text is visible, do not toggle artist content
                if (retryText.getVisibility() == View.VISIBLE) {
                    return;
                }

                if (artBioText.getVisibility() == View.VISIBLE) {
                    artBioText.setVisibility(View.GONE);
                } else {
                    artBioText.setVisibility(View.VISIBLE);
                }
            }
        });

        mArtistUpdateReceiver = new BroadcastReceiver() {
            @Override
            public void onReceive(Context context, Intent intent) {
                if (isPageVisible) {
                    updateArtistInfoIfNeeded(false);
                } else {
                    clearStaleStateIfArtistChanged();
                }
            }
        };

        return layout;
    }

    private boolean isActivityArtistBioPageSelected() {
        return getActivity() instanceof ActivityNowPlaying
                && ((ActivityNowPlaying) getActivity()).isArtistBioPageSelected();
    }

    public void onPageBecameVisible() {
        isPageVisible = true;
        if (!isAdded() || layout == null) {
            return;
        }
        if (playerService == null) {
            playerService = MyApp.getService();
        }
        if (playerService != null) {
            updateArtistInfoIfNeeded(true);
        }
    }

    public void onPageBecameHidden() {
        isPageVisible = false;
    }

    private void clearStaleStateIfArtistChanged() {
        if (playerService == null) {
            return;
        }
        TrackItem item = playerService.getCurrentTrack();
        String currentArtist = (item != null && item.getArtist() != null) ? item.getArtist().trim() : "";
        boolean loadedMismatch = mArtistInfo != null
                && (mArtistInfo.getOriginalArtist() == null
                || !currentArtist.equals(mArtistInfo.getOriginalArtist().trim()));
        boolean inFlightMismatch = inFlightArtist != null
                && !currentArtist.equals(inFlightArtist.trim());
        if (item == null || loadedMismatch || inFlightMismatch) {
            mArtistInfo = null;
            activeRequestId++;
            inFlightArtist = null;
            if (isAdded() && artBioText != null) {
                artBioText.setVisibility(View.VISIBLE);
                artBioText.setText(getString(R.string.artist_info_loading));
                artBioText.setMovementMethod(null);
            }
            if (retryText != null) {
                retryText.setVisibility(View.GONE);
            }
            if (artistEdit != null) {
                artistEdit.setVisibility(View.GONE);
                artistEdit.setText("");
            }
            if (updateTagsText != null) {
                updateTagsText.setVisibility(View.GONE);
            }
            if (buttonUpdateMetadata != null) {
                buttonUpdateMetadata.setVisibility(View.GONE);
                buttonUpdateMetadata.setClickable(false);
            }
            if (lyricLoadAnimation != null) {
                lyricLoadAnimation.hide();
                lyricLoadAnimation.setVisibility(View.GONE);
            }
        }
    }

    private void showNoMusicState() {
        activeRequestId++;
        inFlightArtist = null;
        mArtistInfo = null;
        artBioText.setVisibility(View.GONE);
        retryText.setText(getString(R.string.no_music_found));
        retryText.setVisibility(View.VISIBLE);
        artistEdit.setVisibility(View.GONE);
        updateTagsText.setVisibility(View.GONE);
        buttonUpdateMetadata.setVisibility(View.GONE);
        buttonUpdateMetadata.setClickable(false);
        lyricLoadAnimation.hide();
        lyricLoadAnimation.setVisibility(View.GONE);
    }

    private void showNoConnectionState() {
        mArtistInfo = null;
        artBioText.setVisibility(View.GONE);
        retryText.setText(getString(R.string.no_connection));
        retryText.setVisibility(View.VISIBLE);
        artistEdit.setVisibility(View.GONE);
        updateTagsText.setVisibility(View.GONE);
        buttonUpdateMetadata.setVisibility(View.GONE);
        buttonUpdateMetadata.setClickable(false);
        lyricLoadAnimation.hide();
        lyricLoadAnimation.setVisibility(View.GONE);
    }

    private void downloadArtInfo() {
        if (playerService == null || !isAdded()) {
            return;
        }
        TrackItem item = playerService.getCurrentTrack();
        if (item == null) {
            showNoMusicState();
            return;
        }
        final String rawArtist = item.getArtist() != null ? item.getArtist().trim() : "";
        if (rawArtist.isEmpty()
                || rawArtist.equalsIgnoreCase("<unknown>")
                || rawArtist.equalsIgnoreCase("[unknown]")) {
            activeRequestId++;
            inFlightArtist = null;
            mArtistInfo = null;
            artBioText.setVisibility(View.GONE);
            retryText.setText(getString(R.string.artist_info_no_result));
            retryText.setVisibility(View.VISIBLE);
            artistEdit.setVisibility(View.VISIBLE);
            updateTagsText.setVisibility(View.VISIBLE);
            buttonUpdateMetadata.setVisibility(View.VISIBLE);
            buttonUpdateMetadata.setClickable(true);
            artistEdit.setText(rawArtist);
            lyricLoadAnimation.hide();
            lyricLoadAnimation.setVisibility(View.GONE);
            return;
        }

        final int requestId = ++activeRequestId;
        mArtistInfo = null;

        artBioText.setVisibility(View.VISIBLE);
        artBioText.setText(getString(R.string.artist_info_loading));
        artBioText.setMovementMethod(null);
        retryText.setVisibility(View.GONE);
        artistEdit.setVisibility(View.GONE);
        updateTagsText.setVisibility(View.GONE);
        buttonUpdateMetadata.setVisibility(View.GONE);
        buttonUpdateMetadata.setClickable(false);

        // Ignore Data Saver for artist bio: always check offline DB first on background thread,
        // and fetch from network when online.
        final boolean isConnected = UtilityFun.isConnectedToInternet();
        if (isConnected) {
            lyricLoadAnimation.setVisibility(View.VISIBLE);
            lyricLoadAnimation.show();
        } else {
            lyricLoadAnimation.hide();
            lyricLoadAnimation.setVisibility(View.GONE);
        }

        inFlightArtist = rawArtist;
        new DownloadArtistBioThread(new ArtistInfo.Callback() {
            @Override
            public void onArtInfoDownloaded(ArtistInfo artistInfo) {
                if (requestId != activeRequestId) {
                    return;
                }
                inFlightArtist = null;
                boolean hasValidBio = artistInfo != null
                        && artistInfo.getFlag() == ArtistInfo.POSITIVE
                        && artistInfo.getArtistContent() != null
                        && !artistInfo.getArtistContent().trim().isEmpty();
                if (!isConnected && !hasValidBio) {
                    if (getActivity() == null || !isAdded() || playerService == null) {
                        return;
                    }
                    TrackItem current = playerService.getCurrentTrack();
                    if (current != null && current.getArtist() != null
                            && current.getArtist().trim().equals(rawArtist)) {
                        showNoConnectionState();
                    }
                    return;
                }
                FragmentArtistInfo.this.onArtInfoDownloaded(artistInfo);
            }
        }, rawArtist, item, true, isConnected).start();
    }

    @Override
    public void onPause() {
        super.onPause();
        if (getContext() != null && mArtistUpdateReceiver != null) {
            LocalBroadcastManager.getInstance(getContext()).unregisterReceiver(mArtistUpdateReceiver);
        }
    }

    @Override
    public void onResume() {
        super.onResume();
        if (MyApp.getService() != null) {
            playerService = MyApp.getService();
            isPageVisible = isActivityArtistBioPageSelected();
            if (isPageVisible) {
                updateArtistInfoIfNeeded(true);
            } else {
                clearStaleStateIfArtistChanged();
            }
            if (getContext() != null && mArtistUpdateReceiver != null) {
                LocalBroadcastManager.getInstance(getContext()).registerReceiver(
                        mArtistUpdateReceiver,
                        new IntentFilter(Constants.ACTION.UPDATE_LYRIC_AND_INFO));
            }
        } else {
            UtilityFun.restartApp();
        }
    }

    private void updateArtistInfoIfNeeded(boolean retryIfFailed) {
        if (playerService == null || !isAdded()) {
            return;
        }
        TrackItem item = playerService.getCurrentTrack();
        if (item == null) {
            showNoMusicState();
            return;
        }
        String currentArtist = item.getArtist() != null ? item.getArtist().trim() : "";
        if (inFlightArtist != null && inFlightArtist.trim().equals(currentArtist)) {
            return;
        }
        if (mArtistInfo != null
                && mArtistInfo.getOriginalArtist() != null
                && mArtistInfo.getOriginalArtist().trim().equals(currentArtist)) {
            boolean hasBio = mArtistInfo.getFlag() == ArtistInfo.POSITIVE
                    && mArtistInfo.getArtistContent() != null
                    && !mArtistInfo.getArtistContent().trim().isEmpty();
            if (!retryIfFailed || hasBio) {
                return;
            }
        }

        downloadArtInfo();
    }

    @Override
    public void onArtInfoDownloaded(final ArtistInfo artistInfo) {
        if (artistInfo == null || getActivity() == null || !isAdded() || playerService == null) {
            return;
        }
        TrackItem item = playerService.getCurrentTrack();
        // if song is already changed, return
        if (item == null || item.getArtist() == null || artistInfo.getOriginalArtist() == null
                || !item.getArtist().trim().equals(artistInfo.getOriginalArtist().trim())) {
            return;
        }
        mArtistInfo = artistInfo;

        // hide loading animation
        lyricLoadAnimation.hide();
        lyricLoadAnimation.setVisibility(View.GONE);

        String content = artistInfo.getArtistContent();
        if (artistInfo.getFlag() != ArtistInfo.POSITIVE || content == null || content.trim().isEmpty()) {
            retryText.setText(getString(R.string.artist_info_no_result));
            retryText.setVisibility(View.VISIBLE);
            artBioText.setVisibility(View.GONE);
            artistEdit.setVisibility(View.VISIBLE);
            updateTagsText.setVisibility(View.VISIBLE);
            buttonUpdateMetadata.setVisibility(View.VISIBLE);
            buttonUpdateMetadata.setClickable(true);
            artistEdit.setText(item.getArtist());
            return;
        }

        if (layout != null && getActivity() != null) {
            Log.d("onArtInfoDownloaded", "onArtInfoDownloaded: " + artistInfo.getCorrectedArtist());
            String trimmedContent = content.trim();
            final String artistUrl = artistInfo.getArtistUrl() != null ? artistInfo.getArtistUrl().trim() : "";
            String bioSource = artistInfo.getBioSource() != null ? artistInfo.getBioSource().trim() : "";

            artBioText.setVisibility(View.VISIBLE);
            retryText.setVisibility(View.GONE);

            if (!artistUrl.isEmpty()) {
                String linkLabel = !bioSource.isEmpty()
                        ? ("Read more on " + bioSource)
                        : "Read more";
                String fullText = trimmedContent + "\n\n" + linkLabel;
                int linkStart = trimmedContent.length() + 2;
                int linkEnd = fullText.length();

                SpannableString ss = new SpannableString(fullText);
                ClickableSpan clickableSpan = new ClickableSpan() {
                    @Override
                    public void onClick(@NonNull View textView) {
                        if (getContext() == null) {
                            return;
                        }
                        if (!artistUrl.startsWith("http://") && !artistUrl.startsWith("https://")) {
                            Toast.makeText(getContext(), getString(R.string.error_invalid_url), Toast.LENGTH_SHORT).show();
                            return;
                        }
                        try {
                            Intent browserIntent = new Intent(Intent.ACTION_VIEW, Uri.parse(artistUrl));
                            startActivity(browserIntent);
                        } catch (ActivityNotFoundException e) {
                            Toast.makeText(getContext(), "No supporting application found for opening the link.", Toast.LENGTH_SHORT).show();
                        }
                    }

                    @Override
                    public void updateDrawState(@NonNull TextPaint ds) {
                        super.updateDrawState(ds);
                        ds.setUnderlineText(true);
                        ds.setTypeface(Typeface.create(ds.getTypeface(), Typeface.BOLD));
                    }
                };
                ss.setSpan(clickableSpan, linkStart, linkEnd, Spanned.SPAN_EXCLUSIVE_EXCLUSIVE);
                artBioText.setText(ss);
                artBioText.setMovementMethod(LinkMovementMethod.getInstance());
            } else {
                String displayText = !bioSource.isEmpty()
                        ? (trimmedContent + "\n\n— " + bioSource)
                        : trimmedContent;
                artBioText.setText(displayText);
                artBioText.setMovementMethod(null);
            }

            if (scrollView != null) {
                scrollView.scrollTo(0, 0);
            }

            artistEdit.setVisibility(View.GONE);
            updateTagsText.setVisibility(View.GONE);
            buttonUpdateMetadata.setVisibility(View.GONE);
            buttonUpdateMetadata.setClickable(false);
            artistEdit.setText("");
        }
    }
}
