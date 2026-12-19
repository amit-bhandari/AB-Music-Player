package com.music.player.bhandari.m.qlyrics.LyricsAndArtistInfo.ArtistInfo.artistBio;

import androidx.annotation.NonNull;
import androidx.annotation.Nullable;

/**
 * Contract for a single artist biography data source.
 */
public interface ArtistBioProvider {

    @NonNull
    String getSourceName();

    /**
     * Fetches artist biography data for the given query.
     *
     * @param artistQuery normalized artist search query
     * @return a valid {@link ArtistBioResult} with non-empty bio text, or {@code null} if unavailable
     */
    @Nullable
    ArtistBioResult fetch(@Nullable String artistQuery);
}
