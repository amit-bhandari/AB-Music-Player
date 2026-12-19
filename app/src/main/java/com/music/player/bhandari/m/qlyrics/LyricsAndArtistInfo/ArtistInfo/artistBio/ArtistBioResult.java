package com.music.player.bhandari.m.qlyrics.LyricsAndArtistInfo.ArtistInfo.artistBio;

import androidx.annotation.NonNull;
import androidx.annotation.Nullable;

/**
 * Result returned by an {@link ArtistBioProvider}.
 */
public class ArtistBioResult {

    private final String bioText;
    private final String artistUrl;
    private final String sourceName;
    private final String correctedArtist;

    public ArtistBioResult(@Nullable String bioText,
                           @Nullable String artistUrl,
                           @Nullable String sourceName,
                           @Nullable String correctedArtist) {
        this.bioText = bioText != null ? bioText.trim() : "";
        this.artistUrl = artistUrl != null ? artistUrl.trim() : "";
        this.sourceName = sourceName != null ? sourceName.trim() : "";
        this.correctedArtist = correctedArtist != null ? correctedArtist.trim() : "";
    }

    @NonNull
    public String getBioText() {
        return bioText;
    }

    @NonNull
    public String getArtistUrl() {
        return artistUrl;
    }

    @NonNull
    public String getSourceName() {
        return sourceName;
    }

    @NonNull
    public String getCorrectedArtist() {
        return correctedArtist;
    }

    public boolean hasValidBio() {
        return !bioText.isEmpty();
    }
}
