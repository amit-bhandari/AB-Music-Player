package com.music.player.bhandari.m.qlyrics.LyricsAndArtistInfo.ArtistInfo.artistBio;

import android.text.TextUtils;

import androidx.annotation.NonNull;
import androidx.annotation.Nullable;

import com.google.gson.JsonArray;
import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import com.google.gson.JsonParser;

import java.io.UnsupportedEncodingException;
import java.net.URLEncoder;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.Collections;
import java.util.Comparator;
import java.util.List;
import java.util.Locale;

/**
 * Provider 3: Structured artist fact fallback powered by MusicBrainz Web Service v2.
 */
public class MusicBrainzArtistBioProvider implements ArtistBioProvider {

    public static final String SOURCE_NAME = "MusicBrainz";
    private static final int MIN_MATCH_SCORE = 85;
    private static final int MAX_TAGS = 5;
    private static final String SEARCH_URL_FORMAT =
            "https://musicbrainz.org/ws/2/artist/?query=%s&fmt=json&limit=1";
    private static final String ARTIST_URL_PREFIX = "https://musicbrainz.org/artist/";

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

        String escaped = query.replace("\\", "\\\\").replace("\"", "\\\"");
        String luceneQuery = "artist:\"" + escaped + "\"";

        String encodedQuery;
        try {
            encodedQuery = URLEncoder.encode(luceneQuery, StandardCharsets.UTF_8.name());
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

            JsonObject artist = artists.get(0).getAsJsonObject();
            int score = getIntField(artist, "score", 0);
            if (score < MIN_MATCH_SCORE) {
                return null;
            }

            String mbid = getStringField(artist, "id");
            String name = getStringField(artist, "name");
            if (name.isEmpty()) {
                name = query;
            }
            String type = getStringField(artist, "type");
            String area = "";
            if (artist.has("area") && artist.get("area").isJsonObject()) {
                area = getStringField(artist.getAsJsonObject("area"), "name");
            }
            if (area.isEmpty()) {
                area = getStringField(artist, "country");
            }
            String disambiguation = getStringField(artist, "disambiguation");

            String begin = "";
            String end = "";
            boolean ended = false;
            if (artist.has("life-span") && artist.get("life-span").isJsonObject()) {
                JsonObject lifeSpan = artist.getAsJsonObject("life-span");
                begin = getStringField(lifeSpan, "begin");
                end = getStringField(lifeSpan, "end");
                if (lifeSpan.has("ended") && lifeSpan.get("ended").isJsonPrimitive()) {
                    try {
                        ended = lifeSpan.get("ended").getAsBoolean();
                    } catch (Exception ignored) {
                    }
                }
            }

            List<String> topTags = extractTopTags(artist);

            int attributeCount = 0;
            if (!type.isEmpty()) attributeCount++;
            if (!area.isEmpty()) attributeCount++;
            if (!disambiguation.isEmpty()) attributeCount++;
            if (!begin.isEmpty()) attributeCount++;
            if (!topTags.isEmpty()) attributeCount++;

            if (attributeCount < 2) {
                return null;
            }

            String summary = buildSummary(name, type, area, disambiguation, begin, end, ended, topTags);
            if (summary.isEmpty()) {
                return null;
            }

            String artistUrl = !mbid.isEmpty() ? ARTIST_URL_PREFIX + mbid : "";
            return new ArtistBioResult(summary, artistUrl, SOURCE_NAME, name);
        } catch (Exception e) {
            return null;
        }
    }

    @NonNull
    private static String buildSummary(@NonNull String name,
                                       @NonNull String type,
                                       @NonNull String area,
                                       @NonNull String disambiguation,
                                       @NonNull String begin,
                                       @NonNull String end,
                                       boolean ended,
                                       @NonNull List<String> topTags) {
        StringBuilder sb = new StringBuilder();
        sb.append(name);

        boolean isPerson = "Person".equalsIgnoreCase(type);
        boolean disambiguationUsed = false;

        if (!type.isEmpty()) {
            String typeLabel;
            if (isPerson) {
                typeLabel = "solo artist";
            } else if ("Other".equalsIgnoreCase(type)) {
                typeLabel = "artist";
            } else {
                typeLabel = type.toLowerCase(Locale.ROOT);
            }
            String article = startsWithVowel(typeLabel) ? "an " : "a ";
            sb.append(" is ").append(article).append(typeLabel);
            if (!area.isEmpty()) {
                sb.append(" from ").append(area);
            }
        } else if (!area.isEmpty()) {
            sb.append(" is an artist from ").append(area);
        } else if (!begin.isEmpty()) {
            sb.append(" is an artist");
        } else if (!disambiguation.isEmpty()) {
            sb.append(" — ").append(disambiguation);
            disambiguationUsed = true;
        }

        if (!begin.isEmpty()) {
            if (isPerson) {
                if (ended && !end.isEmpty()) {
                    sb.append(" (").append(begin).append(" – ").append(end).append(')');
                } else {
                    sb.append(", born ").append(begin);
                }
            } else {
                if (ended && !end.isEmpty()) {
                    sb.append(", active from ").append(begin).append(" to ").append(end);
                } else if (ended) {
                    sb.append(", formed in ").append(begin);
                } else {
                    sb.append(", active since ").append(begin);
                }
            }
        }

        if (!endsWithSentencePunctuation(sb)) {
            sb.append('.');
        }

        if (!disambiguationUsed && !disambiguation.isEmpty()) {
            sb.append(' ').append(capitalizeFirst(disambiguation));
            if (!endsWithSentencePunctuation(sb)) {
                sb.append('.');
            }
        }

        if (!topTags.isEmpty()) {
            sb.append("\n\nGenres & tags: ").append(TextUtils.join(", ", topTags));
        }

        return sb.toString().trim();
    }

    private static boolean endsWithSentencePunctuation(@NonNull CharSequence text) {
        if (text.length() == 0) {
            return false;
        }
        char last = text.charAt(text.length() - 1);
        return last == '.' || last == '!' || last == '?';
    }

    private static boolean startsWithVowel(@NonNull String s) {
        if (s.isEmpty()) {
            return false;
        }
        char c = Character.toLowerCase(s.charAt(0));
        return c == 'a' || c == 'e' || c == 'i' || c == 'o' || c == 'u';
    }

    @NonNull
    private static String capitalizeFirst(@NonNull String s) {
        if (s.isEmpty()) {
            return s;
        }
        return Character.toUpperCase(s.charAt(0)) + s.substring(1);
    }

    @NonNull
    private static List<String> extractTopTags(@NonNull JsonObject artist) {
        if (!artist.has("tags") || !artist.get("tags").isJsonArray()) {
            return Collections.emptyList();
        }
        JsonArray tagsArray = artist.getAsJsonArray("tags");
        List<TagEntry> entries = new ArrayList<>();
        for (JsonElement element : tagsArray) {
            if (!element.isJsonObject()) {
                continue;
            }
            JsonObject tagObj = element.getAsJsonObject();
            String tagName = getStringField(tagObj, "name");
            int count = getIntField(tagObj, "count", 0);
            if (!tagName.isEmpty() && count > 0) {
                entries.add(new TagEntry(tagName, count));
            }
        }
        entries.sort(new Comparator<TagEntry>() {
            @Override
            public int compare(TagEntry a, TagEntry b) {
                return Integer.compare(b.count, a.count);
            }
        });
        List<String> result = new ArrayList<>(Math.min(MAX_TAGS, entries.size()));
        for (int i = 0; i < entries.size() && result.size() < MAX_TAGS; i++) {
            result.add(entries.get(i).name);
        }
        return result;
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

    private static int getIntField(@NonNull JsonObject obj, @NonNull String key, int defaultValue) {
        if (!obj.has(key)) {
            return defaultValue;
        }
        JsonElement el = obj.get(key);
        if (el == null || el.isJsonNull() || !el.isJsonPrimitive()) {
            return defaultValue;
        }
        try {
            return el.getAsInt();
        } catch (Exception e) {
            return defaultValue;
        }
    }

    private static final class TagEntry {
        final String name;
        final int count;

        TagEntry(@NonNull String name, int count) {
            this.name = name;
            this.count = count;
        }
    }
}
