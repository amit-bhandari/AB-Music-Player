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
import java.util.Arrays;
import java.util.HashSet;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Set;
import java.util.regex.Pattern;

/**
 * Provider 2: Fetches full Wikipedia intro (2-3 paragraphs) with Wikidata disambiguation fallback.
 */
public class WikipediaArtistBioProvider implements ArtistBioProvider {

    public static final String SOURCE_NAME = "Wikipedia";
    private static final String WIKI_SUMMARY_URL_FORMAT =
            "https://en.wikipedia.org/api/rest_v1/page/summary/%s";
    private static final String WIKIDATA_SEARCH_URL_FORMAT =
            "https://www.wikidata.org/w/api.php?action=wbsearchentities&search=%s&language=en&limit=5&format=json";
    private static final String WIKIDATA_SITELINK_URL_FORMAT =
            "https://www.wikidata.org/w/api.php?action=wbgetentities&ids=%s&props=sitelinks&sitefilter=enwiki&format=json";
    private static final String WIKI_QUERY_INTRO_URL_FORMAT =
            "https://en.wikipedia.org/w/api.php?action=query&prop=extracts|info&inprop=url&exintro=1&explaintext=1&redirects=1&titles=%s&format=json";

    private static final Pattern MUSIC_ARTIST_KEYWORD_PATTERN = Pattern.compile(
            "\\b("
                    + "band|singer|musician|rapper|composer|dj|duo|trio|quartet|quintet|"
                    + "musical group|rock group|pop group|music group|boy band|girl group|"
                    + "songwriter|record producer|music producer|vocalist|pianist|guitarist|"
                    + "drummer|violinist|bassist|cellist|saxophonist|keyboardist|percussionist|"
                    + "orchestra|choir|ensemble|conductor|playback|hip hop|music artist|"
                    + "recording artist|electronic music|music duo|lyricist|beatmaker|pop star|rock star"
                    + ")\\b",
            Pattern.CASE_INSENSITIVE
    );

    // Narrowly targets works and non-artist topics without rejecting film/TV/game composers or multi-disciplinary artists
    private static final Pattern NON_ARTIST_DESCRIPTION_PATTERN = Pattern.compile(
            "(?:^(?:album|song|single|film|novel|video game|family name|given name|surname)\\b)"
                    + "|\\b(?:"
                    + "studio album|debut album|live album|compilation album|soundtrack album|"
                    + "album by|song by|single by|ep by|mixtape by|"
                    + "concert tour|record label|discography|music video|box set|extended play|"
                    + "television series|tv series|film directed|film about|biographical film|"
                    + "documentary film|video game series|"
                    + "\\d{4}\\s+(?:album|song|single|ep|mixtape|film|novel|video game|concert tour)"
                    + ")\\b",
            Pattern.CASE_INSENSITIVE
    );

    // Used only on opening sentences to reject articles explicitly defining a work/label
    private static final Pattern FIRST_SENTENCE_NON_ARTIST_PATTERN = Pattern.compile(
            "\\b(?:is|was)\\s+(?:an?|the)(?:\\s+[\\w\\d-]+){0,3}\\s+(?:"
                    + "studio album|debut album|live album|compilation album|soundtrack album|"
                    + "album|song|single|ep|extended play|mixtape|music video|concert tour|"
                    + "discography|record label"
                    + ")\\b",
            Pattern.CASE_INSENSITIVE
    );

    private static final Set<String> NON_SENTENCE_ABBREVIATIONS = new HashSet<>(Arrays.asList(
            "dr", "mr", "mrs", "ms", "st", "jr", "sr", "ft", "vs", "no", "prof", "rev", "gen", "lt", "sgt"
    ));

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

        String verifiedTitle = null;
        String fallbackExtract = "";
        String fallbackUrl = "";

        // Step A: Direct Wikipedia REST summary check
        for (String candidateTitle : buildCandidateTitles(query)) {
            SummaryMatch match = fetchDirectSummaryMatch(candidateTitle);
            if (match != null) {
                verifiedTitle = match.canonicalTitle;
                fallbackExtract = match.summaryExtract;
                fallbackUrl = match.desktopUrl;
                break;
            }
        }

        // Step B: Wikidata disambiguation fallback
        if (verifiedTitle == null || verifiedTitle.isEmpty()) {
            verifiedTitle = resolveTitleViaWikidata(query);
        }

        if (verifiedTitle == null || verifiedTitle.isEmpty()) {
            return null;
        }

        // Step C: Fetch full intro (2-3 paragraphs) from MediaWiki Action API
        ArtistBioResult fullIntroResult = fetchFullIntro(verifiedTitle);
        if (fullIntroResult != null && fullIntroResult.hasValidBio()) {
            return fullIntroResult;
        }

        // Fall back to Step A summary extract if Step C returned empty extract
        if (!fallbackExtract.isEmpty()) {
            return new ArtistBioResult(fallbackExtract, fallbackUrl, SOURCE_NAME, verifiedTitle);
        }

        return null;
    }

    @NonNull
    private static List<String> buildCandidateTitles(@NonNull String query) {
        List<String> candidates = new ArrayList<>(2);
        String collapsed = query.replaceAll("\\s+", " ").trim();
        String titleCased = toTitleCase(collapsed);
        boolean isAllLower = collapsed.equals(collapsed.toLowerCase(Locale.ROOT));

        if (isAllLower) {
            candidates.add(titleCased);
            if (differsBeyondFirstChar(collapsed, titleCased)) {
                candidates.add(collapsed);
            }
        } else {
            candidates.add(collapsed);
            if (differsBeyondFirstChar(titleCased, collapsed)) {
                candidates.add(titleCased);
            }
        }
        return candidates;
    }

    private static boolean differsBeyondFirstChar(@NonNull String a, @NonNull String b) {
        if (a.length() != b.length()) {
            return true;
        }
        if (a.length() <= 1) {
            return false;
        }
        return !a.substring(1).equals(b.substring(1));
    }

    @NonNull
    private static String toTitleCase(@NonNull String input) {
        String[] words = input.split(" ");
        StringBuilder sb = new StringBuilder(input.length());
        for (int i = 0; i < words.length; i++) {
            String word = words[i];
            if (i > 0) {
                sb.append(' ');
            }
            if (!word.isEmpty()) {
                sb.append(Character.toUpperCase(word.charAt(0)));
                if (word.length() > 1) {
                    sb.append(word.substring(1));
                }
            }
        }
        return sb.toString();
    }

    @Nullable
    private SummaryMatch fetchDirectSummaryMatch(@NonNull String candidateTitle) {
        String pathTitle = candidateTitle.replace(' ', '_');
        String encodedPath;
        try {
            encodedPath = URLEncoder.encode(pathTitle, StandardCharsets.UTF_8.name())
                    .replace("+", "%20");
        } catch (UnsupportedEncodingException e) {
            return null;
        }

        String body = ArtistBioHttpHelper.get(
                String.format(WIKI_SUMMARY_URL_FORMAT, encodedPath),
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

            String type = getStringField(root, "type");
            if (!"standard".equalsIgnoreCase(type)) {
                return null;
            }

            String description = getStringField(root, "description");
            String extract = getStringField(root, "extract");

            if (isNonArtistDescription(description)) {
                return null;
            }

            boolean matchesMusicArtist = hasMusicArtistKeyword(description);
            if (!matchesMusicArtist) {
                String firstSentence = extractFirstSentence(extract);
                matchesMusicArtist = !isNonArtistFirstSentence(firstSentence)
                        && hasMusicArtistKeyword(firstSentence);
            }

            if (!matchesMusicArtist) {
                return null;
            }

            String canonicalTitle = getStringField(root, "title");
            if (canonicalTitle.isEmpty()) {
                canonicalTitle = candidateTitle;
            }

            String desktopUrl = "";
            if (root.has("content_urls") && root.get("content_urls").isJsonObject()) {
                JsonObject contentUrls = root.getAsJsonObject("content_urls");
                if (contentUrls.has("desktop") && contentUrls.get("desktop").isJsonObject()) {
                    desktopUrl = getStringField(contentUrls.getAsJsonObject("desktop"), "page");
                }
            }

            return new SummaryMatch(canonicalTitle, cleanBioSpacing(extract), desktopUrl);
        } catch (Exception e) {
            return null;
        }
    }

    @Nullable
    private String resolveTitleViaWikidata(@NonNull String query) {
        String encodedQuery;
        try {
            encodedQuery = URLEncoder.encode(query, StandardCharsets.UTF_8.name());
        } catch (UnsupportedEncodingException e) {
            return null;
        }

        String searchBody = ArtistBioHttpHelper.get(
                String.format(WIKIDATA_SEARCH_URL_FORMAT, encodedQuery),
                ArtistBioHttpHelper.DEFAULT_USER_AGENT);
        if (searchBody == null || searchBody.trim().isEmpty()) {
            return null;
        }

        List<String> matchedQids = new ArrayList<>();
        try {
            JsonElement rootElement = JsonParser.parseString(searchBody);
            if (!rootElement.isJsonObject()) {
                return null;
            }
            JsonObject root = rootElement.getAsJsonObject();
            if (!root.has("search") || !root.get("search").isJsonArray()) {
                return null;
            }
            JsonArray searchResults = root.getAsJsonArray("search");
            for (JsonElement element : searchResults) {
                if (!element.isJsonObject()) {
                    continue;
                }
                JsonObject item = element.getAsJsonObject();
                String id = getStringField(item, "id");
                String description = getStringField(item, "description");
                if (!id.isEmpty()
                        && hasMusicArtistKeyword(description)
                        && !isNonArtistDescription(description)) {
                    matchedQids.add(id);
                }
            }
        } catch (Exception e) {
            return null;
        }

        if (matchedQids.isEmpty()) {
            return null;
        }

        String encodedIds;
        try {
            encodedIds = URLEncoder.encode(TextUtils.join("|", matchedQids), StandardCharsets.UTF_8.name());
        } catch (UnsupportedEncodingException e) {
            return null;
        }

        String sitelinkBody = ArtistBioHttpHelper.get(
                String.format(WIKIDATA_SITELINK_URL_FORMAT, encodedIds),
                ArtistBioHttpHelper.DEFAULT_USER_AGENT);
        if (sitelinkBody == null || sitelinkBody.trim().isEmpty()) {
            return null;
        }

        try {
            JsonElement rootElement = JsonParser.parseString(sitelinkBody);
            if (!rootElement.isJsonObject()) {
                return null;
            }
            JsonObject root = rootElement.getAsJsonObject();
            if (!root.has("entities") || !root.get("entities").isJsonObject()) {
                return null;
            }
            JsonObject entities = root.getAsJsonObject("entities");
            for (String qid : matchedQids) {
                if (!entities.has(qid) || !entities.get(qid).isJsonObject()) {
                    continue;
                }
                JsonObject entity = entities.getAsJsonObject(qid);
                if (!entity.has("sitelinks") || !entity.get("sitelinks").isJsonObject()) {
                    continue;
                }
                JsonObject sitelinks = entity.getAsJsonObject("sitelinks");
                if (!sitelinks.has("enwiki") || !sitelinks.get("enwiki").isJsonObject()) {
                    continue;
                }
                String enwikiTitle = getStringField(sitelinks.getAsJsonObject("enwiki"), "title");
                if (!enwikiTitle.isEmpty()) {
                    return enwikiTitle;
                }
            }
        } catch (Exception e) {
            return null;
        }

        return null;
    }

    @Nullable
    private ArtistBioResult fetchFullIntro(@NonNull String verifiedTitle) {
        String encodedTitle;
        try {
            encodedTitle = URLEncoder.encode(verifiedTitle, StandardCharsets.UTF_8.name());
        } catch (UnsupportedEncodingException e) {
            return null;
        }

        String body = ArtistBioHttpHelper.get(
                String.format(WIKI_QUERY_INTRO_URL_FORMAT, encodedTitle),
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
            if (!root.has("query") || !root.get("query").isJsonObject()) {
                return null;
            }
            JsonObject queryObj = root.getAsJsonObject("query");
            if (!queryObj.has("pages") || !queryObj.get("pages").isJsonObject()) {
                return null;
            }
            JsonObject pages = queryObj.getAsJsonObject("pages");
            for (Map.Entry<String, JsonElement> entry : pages.entrySet()) {
                if ("-1".equals(entry.getKey()) || !entry.getValue().isJsonObject()) {
                    continue;
                }
                JsonObject page = entry.getValue().getAsJsonObject();
                if (page.has("missing")) {
                    continue;
                }
                String extract = cleanBioSpacing(getStringField(page, "extract"));
                if (extract.isEmpty()) {
                    continue;
                }
                String title = getStringField(page, "title");
                if (title.isEmpty()) {
                    title = verifiedTitle;
                }
                String fullUrl = getStringField(page, "fullurl");
                return new ArtistBioResult(extract, fullUrl, SOURCE_NAME, title);
            }
        } catch (Exception e) {
            return null;
        }

        return null;
    }

    private static boolean hasMusicArtistKeyword(@Nullable String text) {
        return text != null && !text.isEmpty() && MUSIC_ARTIST_KEYWORD_PATTERN.matcher(text).find();
    }

    private static boolean isNonArtistDescription(@Nullable String text) {
        return text != null && !text.isEmpty() && NON_ARTIST_DESCRIPTION_PATTERN.matcher(text).find();
    }

    private static boolean isNonArtistFirstSentence(@Nullable String text) {
        return text != null && !text.isEmpty() && FIRST_SENTENCE_NON_ARTIST_PATTERN.matcher(text).find();
    }

    @NonNull
    private static String extractFirstSentence(@NonNull String text) {
        if (text.isEmpty()) {
            return "";
        }
        int len = text.length();
        int maxScan = Math.min(len, 320);
        for (int i = 0; i < maxScan; i++) {
            if (text.charAt(i) != '.') {
                continue;
            }
            boolean followedByBreak = (i + 1 >= len)
                    || Character.isWhitespace(text.charAt(i + 1));
            if (!followedByBreak) {
                continue;
            }

            // Extract token immediately preceding the period
            int tokenStart = i;
            while (tokenStart > 0 && Character.isLetter(text.charAt(tokenStart - 1))) {
                tokenStart--;
            }
            String precedingToken = text.substring(tokenStart, i);
            if (precedingToken.length() <= 1
                    || NON_SENTENCE_ABBREVIATIONS.contains(precedingToken.toLowerCase(Locale.ROOT))) {
                continue;
            }
            return text.substring(0, i + 1);
        }
        return len > 260 ? text.substring(0, 260) : text;
    }

    @NonNull
    private static String cleanBioSpacing(@NonNull String raw) {
        if (raw.isEmpty()) {
            return "";
        }
        String normalized = raw.replace("\r\n", "\n").replace('\r', '\n');
        String[] lines = normalized.split("\n", -1);
        StringBuilder sb = new StringBuilder(normalized.length());
        for (int i = 0; i < lines.length; i++) {
            if (i > 0) {
                sb.append('\n');
            }
            sb.append(lines[i].replaceAll(" {2,}", " ").trim());
        }
        return sb.toString().replaceAll("\n{3,}", "\n\n").trim();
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

    private static final class SummaryMatch {
        final String canonicalTitle;
        final String summaryExtract;
        final String desktopUrl;

        SummaryMatch(@NonNull String canonicalTitle,
                     @NonNull String summaryExtract,
                     @NonNull String desktopUrl) {
            this.canonicalTitle = canonicalTitle;
            this.summaryExtract = summaryExtract;
            this.desktopUrl = desktopUrl;
        }
    }
}
