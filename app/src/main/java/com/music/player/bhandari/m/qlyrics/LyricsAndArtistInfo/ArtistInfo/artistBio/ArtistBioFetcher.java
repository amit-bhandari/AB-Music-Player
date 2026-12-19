package com.music.player.bhandari.m.qlyrics.LyricsAndArtistInfo.ArtistInfo.artistBio;

import android.util.Log;

import androidx.annotation.NonNull;
import androidx.annotation.Nullable;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.Collections;
import java.util.List;
import java.util.regex.Pattern;

/**
 * Coordinates the ordered multi-source artist biography fallback chain:
 * TheAudioDB -> Wikipedia (full intro + Wikidata disambiguation) -> MusicBrainz.
 */
public class ArtistBioFetcher {

    private static final String TAG = "ArtistBioFetcher";

    // Strips only word-boundary featuring clauses while preserving case, "&" bands, and words containing "ft"
    private static final Pattern FEATURING_CLAUSE_PATTERN = Pattern.compile(
            "(?i)\\s*[(\\[]?\\s*\\b(?:feat\\.?|ft\\.?|featuring)\\b.*$"
    );
    private static final Pattern COLLAB_SPLIT_PATTERN = Pattern.compile("\\s*[,&]\\s*");
    private static final Pattern TRAILING_SEPARATOR_PATTERN = Pattern.compile("[\\s(\\[,\\-&]+$");

    private final List<ArtistBioProvider> providers;

    public ArtistBioFetcher() {
        this(Arrays.asList(
                new AudioDbArtistBioProvider(),
                new WikipediaArtistBioProvider(),
                new MusicBrainzArtistBioProvider()
        ));
    }

    public ArtistBioFetcher(@NonNull List<ArtistBioProvider> providers) {
        this.providers = Collections.unmodifiableList(providers);
    }

    @Nullable
    public ArtistBioResult fetch(@Nullable String artistQuery) {
        List<String> queries = buildSearchQueries(artistQuery);
        for (String query : queries) {
            ArtistBioResult result = fetchFromProviders(query);
            if (result != null && result.hasValidBio()) {
                return result;
            }
        }
        return null;
    }

    @Nullable
    private ArtistBioResult fetchFromProviders(@NonNull String query) {
        for (ArtistBioProvider provider : providers) {
            try {
                ArtistBioResult result = provider.fetch(query);
                if (result != null && result.hasValidBio()) {
                    return result;
                }
            } catch (Exception e) {
                Log.w(TAG, "Provider failed: " + provider.getSourceName(), e);
            }
        }
        return null;
    }

    @NonNull
    static List<String> buildSearchQueries(@Nullable String rawArtistQuery) {
        if (rawArtistQuery == null) {
            return Collections.emptyList();
        }
        String trimmed = rawArtistQuery.trim();
        if (trimmed.isEmpty()) {
            return Collections.emptyList();
        }

        String primary = FEATURING_CLAUSE_PATTERN.matcher(trimmed).replaceFirst("");
        primary = TRAILING_SEPARATOR_PATTERN.matcher(primary).replaceFirst("").trim();
        if (primary.isEmpty()) {
            primary = trimmed;
        }

        List<String> queries = new ArrayList<>(2);
        queries.add(primary);

        String[] parts = COLLAB_SPLIT_PATTERN.split(primary, 2);
        if (parts.length > 1) {
            String leadArtist = parts[0].trim();
            if (!leadArtist.isEmpty() && !leadArtist.equalsIgnoreCase(primary)) {
                queries.add(leadArtist);
            }
        }

        return queries;
    }
}
