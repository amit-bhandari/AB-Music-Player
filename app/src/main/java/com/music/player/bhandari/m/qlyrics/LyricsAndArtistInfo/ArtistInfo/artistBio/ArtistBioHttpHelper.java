package com.music.player.bhandari.m.qlyrics.LyricsAndArtistInfo.ArtistInfo.artistBio;

import androidx.annotation.NonNull;
import androidx.annotation.Nullable;

import java.io.BufferedReader;
import java.io.IOException;
import java.io.InputStream;
import java.io.InputStreamReader;
import java.net.HttpURLConnection;
import java.net.URL;
import java.nio.charset.StandardCharsets;

/**
 * Shared HTTP GET helper with explicit timeouts and User-Agent for artist bio providers.
 */
final class ArtistBioHttpHelper {

    static final int CONNECT_TIMEOUT_MS = 8000;
    static final int READ_TIMEOUT_MS = 8000;
    static final String DEFAULT_USER_AGENT =
            "AB-Music-Player/1.0 (https://github.com/amit-bhandari/AB-Music-Player)";
    private static final int MAX_RESPONSE_CHARS = 512 * 1024;

    private ArtistBioHttpHelper() {
    }

    @Nullable
    static String get(@NonNull String urlString, @NonNull String userAgent) {
        HttpURLConnection connection = null;
        try {
            URL url = new URL(urlString);
            connection = (HttpURLConnection) url.openConnection();
            connection.setRequestMethod("GET");
            connection.setConnectTimeout(CONNECT_TIMEOUT_MS);
            connection.setReadTimeout(READ_TIMEOUT_MS);
            connection.setInstanceFollowRedirects(true);
            connection.setRequestProperty("User-Agent", userAgent);
            connection.setRequestProperty("Accept", "application/json");

            int status = connection.getResponseCode();
            if (status != HttpURLConnection.HTTP_OK) {
                return null;
            }

            try (InputStream inputStream = connection.getInputStream();
                 BufferedReader reader = new BufferedReader(
                         new InputStreamReader(inputStream, StandardCharsets.UTF_8))) {
                StringBuilder sb = new StringBuilder();
                char[] buffer = new char[4096];
                int read;
                while ((read = reader.read(buffer)) != -1) {
                    if (sb.length() + read > MAX_RESPONSE_CHARS) {
                        sb.append(buffer, 0, MAX_RESPONSE_CHARS - sb.length());
                        break;
                    }
                    sb.append(buffer, 0, read);
                }
                return sb.toString();
            }
        } catch (IOException | SecurityException e) {
            return null;
        } finally {
            if (connection != null) {
                connection.disconnect();
            }
        }
    }
}
