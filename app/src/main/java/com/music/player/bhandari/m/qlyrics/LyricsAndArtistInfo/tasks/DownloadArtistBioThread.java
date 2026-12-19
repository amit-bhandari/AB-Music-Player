package com.music.player.bhandari.m.qlyrics.LyricsAndArtistInfo.tasks;

import android.os.Handler;
import android.os.Looper;

import androidx.annotation.Nullable;

import com.music.player.bhandari.m.model.TrackItem;
import com.music.player.bhandari.m.qlyrics.LyricsAndArtistInfo.ArtistInfo.ArtistInfo;
import com.music.player.bhandari.m.qlyrics.LyricsAndArtistInfo.ArtistInfo.artistBio.ArtistBioFetcher;
import com.music.player.bhandari.m.qlyrics.LyricsAndArtistInfo.ArtistInfo.artistBio.ArtistBioResult;
import com.music.player.bhandari.m.qlyrics.LyricsAndArtistInfo.offlineStorage.OfflineStorageArtistBio;

/**
 * Background thread dedicated to fetching artist biography text from the decoupled
 * multi-source provider chain (TheAudioDB -> Wikipedia -> MusicBrainz).
 * Does not fetch or modify Spotify artist images.
 */
public class DownloadArtistBioThread extends Thread {

    public DownloadArtistBioThread(@Nullable final ArtistInfo.Callback callback,
                                   @Nullable final String artistQuery,
                                   @Nullable final TrackItem item) {
        this(callback, artistQuery, item, false, true);
    }

    public DownloadArtistBioThread(@Nullable final ArtistInfo.Callback callback,
                                   @Nullable final String artistQuery,
                                   @Nullable final TrackItem item,
                                   final boolean checkCacheFirst,
                                   final boolean allowNetwork) {
        super(createRunnable(
                callback,
                artistQuery != null ? artistQuery.trim() : "",
                captureOriginalArtist(artistQuery, item),
                captureDbSnapshot(artistQuery, item),
                checkCacheFirst,
                allowNetwork
        ));
    }

    private static String captureOriginalArtist(@Nullable String artistQuery, @Nullable TrackItem item) {
        if (item != null && item.getArtist() != null) {
            return item.getArtist();
        }
        return artistQuery != null ? artistQuery.trim() : "";
    }

    @Nullable
    private static TrackItem captureDbSnapshot(@Nullable String artistQuery, @Nullable TrackItem item) {
        if (item == null) {
            return null;
        }
        TrackItem snapshot = new TrackItem();
        snapshot.setArtist(item.getArtist() != null ? item.getArtist() : (artistQuery != null ? artistQuery.trim() : ""));
        snapshot.setArtist_id(item.getArtist_id());
        return snapshot;
    }

    private static Runnable createRunnable(@Nullable final ArtistInfo.Callback callback,
                                           final String trimmedQuery,
                                           final String originalArtist,
                                           @Nullable final TrackItem dbSnapshot,
                                           final boolean checkCacheFirst,
                                           final boolean allowNetwork) {
        final Handler mainHandler = new Handler(Looper.getMainLooper());
        return new Runnable() {
            @Override
            public void run() {
                if (checkCacheFirst && dbSnapshot != null) {
                    ArtistInfo cached = OfflineStorageArtistBio.getArtistBioFromTrackItem(dbSnapshot);
                    if (cached != null
                            && cached.getFlag() == ArtistInfo.POSITIVE
                            && cached.getArtistContent() != null
                            && !cached.getArtistContent().trim().isEmpty()
                            && cached.getOriginalArtist() != null
                            && originalArtist.trim().equals(cached.getOriginalArtist().trim())) {
                        deliver(cached);
                        return;
                    }
                }

                final ArtistInfo artistInfo = new ArtistInfo(originalArtist);
                artistInfo.setCorrectedArtist(trimmedQuery);

                if (allowNetwork && !trimmedQuery.isEmpty()) {
                    ArtistBioFetcher fetcher = new ArtistBioFetcher();
                    ArtistBioResult result = fetcher.fetch(trimmedQuery);
                    if (result != null && result.hasValidBio()) {
                        artistInfo.setArtistContent(result.getBioText());
                        artistInfo.setArtistUrl(result.getArtistUrl());
                        artistInfo.setBioSource(result.getSourceName());
                        if (!result.getCorrectedArtist().isEmpty()) {
                            artistInfo.setCorrectedArtist(result.getCorrectedArtist());
                        }
                        artistInfo.setFlag(ArtistInfo.POSITIVE);
                        if (dbSnapshot != null) {
                            OfflineStorageArtistBio.putArtistBioToDB(artistInfo, dbSnapshot);
                        }
                    }
                }

                deliver(artistInfo);
            }

            private void deliver(final ArtistInfo result) {
                if (callback != null) {
                    mainHandler.post(new Runnable() {
                        @Override
                        public void run() {
                            callback.onArtInfoDownloaded(result);
                        }
                    });
                }
            }
        };
    }
}
