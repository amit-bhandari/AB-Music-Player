package com.music.player.bhandari.m.qlyrics.LyricsAndArtistInfo.ArtistInfo.artistBio;

import androidx.annotation.NonNull;
import androidx.annotation.Nullable;

import com.google.gson.JsonArray;
import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import com.google.gson.JsonParser;

import java.io.UnsupportedEncodingException;
import java.net.MalformedURLException;
import java.net.URL;
import java.net.URLEncoder;
import java.nio.charset.StandardCharsets;

/**
 * Provider 1: Fetches artist biography from TheAudioDB public search endpoint.
 */
public class AudioDbArtistBioProvider implements ArtistBioProvider {

    public static final String SOURCE_NAME = "TheAudioDB";
    private static final String SEARCH_URL_FORMAT =
            "https://www.theaudiodb.com/api/v1/json/123/search.php?s=%s";
    private static final String ARTIST_PAGE_URL_PREFIX = "https://www.theaudiodb.com/artist/";

    @NonNull
    @Override
    public String getSourceName() {
        return SOURCE_NAME;
    }

    @Nullable
    @Override
    public ArtistBioResult fetch(@Nullable String artistQuery) {
        if (artistQuery == null) {
            return null;
        }
        String query = artistQuery.trim();
        if (query.isEmpty()) {
            return null;
        }

        String encodedQuery;
        try {
            encodedQuery = URLEncoder.encode(query, StandardCharsets.UTF_8.name());
        } catch (UnsupportedEncodingException e) {
            return null;
        }

        String body = ArtistBioHttpHelper.get(
                String.format(SEARCH_URL_FORMAT, encodedQuery),
                ArtistBioHttpHelper.DEFAULT_USER_AGENT);
        if (body == null || body.trim().isEmpty()) {
            return null;
        }

        try {
            JsonElement rootElement = JsonParser.parseString(body);
            if (!rootElement.isJsonObject()) {
                return null;
            }
            JsonObject root = rootElement.getAsJsonObject();
            if (!root.has("artists") || !root.get("artists").isJsonArray()) {
                return null;
            }
            JsonArray artists = root.getAsJsonArray("artists");
            if (artists.size() == 0 || !artists.get(0).isJsonObject()) {
                return null;
            }

            JsonObject artistObj = artists.get(0).getAsJsonObject();
            String bio = getStringField(artistObj, "strBiography");
            if (bio.isEmpty()) {
                bio = getStringField(artistObj, "strBiographyEN");
            }
            bio = normalizeBioFormatting(bio);
            if (bio.isEmpty()) {
                return null;
            }

            String correctedArtist = getStringField(artistObj, "strArtist");
            if (correctedArtist.isEmpty()) {
                correctedArtist = query;
            }

            String artistUrl = "";
            String idArtist = getStringField(artistObj, "idArtist");
            if (!idArtist.isEmpty()) {
                artistUrl = ARTIST_PAGE_URL_PREFIX + idArtist;
            } else {
                artistUrl = normalizeHttpsUrl(getStringField(artistObj, "strWebsite"));
            }

            return new ArtistBioResult(bio, artistUrl, SOURCE_NAME, correctedArtist);
        } catch (Exception e) {
            return null;
        }
    }

    @NonNull
    private static String normalizeBioFormatting(@NonNull String raw) {
        if (raw.isEmpty()) {
            return "";
        }
        return raw.replace("\r\n", "\n")
                .replace('\r', '\n')
                .replaceAll("\n{3,}", "\n\n")
                .trim();
    }

    @NonNull
    private static String getStringField(@NonNull JsonObject obj, @NonNull String key) {
        if (!obj.has(key)) {
            return "";
        }
        JsonElement el = obj.get(key);
        if (el == null || el.isJsonNull() || !el.isJsonPrimitive()) {
            return "";
        }
        String value = el.getAsString();
        return value != null ? value.trim() : "";
    }

    @NonNull
    private static String normalizeHttpsUrl(@NonNull String rawUrl) {
        if (rawUrl.isEmpty() || rawUrl.contains(" ")) {
            return "";
        }
        String candidate = rawUrl;
        if (!candidate.startsWith("https://")) {
            if (candidate.startsWith("http://") || candidate.contains("://")) {
                return "";
            }
            if (!candidate.contains(".")) {
                return "";
            }
            candidate = "https://" + candidate;
        }
        try {
            URL parsed = new URL(candidate);
            if ("https".equalsIgnoreCase(parsed.getProtocol())
                    && parsed.getHost() != null && !parsed.getHost().isEmpty()) {
                return parsed.toExternalForm();
            }
        } catch (MalformedURLException ignored) {
        }
        return "";
    }
}
