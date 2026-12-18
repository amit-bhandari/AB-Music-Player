package com.music.player.bhandari.m.qlyrics.LyricsAndArtistInfo.tasks;

import android.annotation.SuppressLint;
import android.os.Bundle;
import android.os.Handler;
import android.os.Looper;
import android.os.Message;
import android.util.Log;

import com.google.gson.JsonArray;
import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import com.google.gson.JsonParser;
import com.music.player.bhandari.m.MyApp;
import com.music.player.bhandari.m.model.Constants;
import com.music.player.bhandari.m.model.TrackItem;
import com.music.player.bhandari.m.qlyrics.LyricsAndArtistInfo.ArtistInfo.ArtistInfo;
import com.music.player.bhandari.m.qlyrics.LyricsAndArtistInfo.Net;
import com.music.player.bhandari.m.qlyrics.LyricsAndArtistInfo.offlineStorage.OfflineStorageArtistBio;

import org.jsoup.Connection;
import org.jsoup.Jsoup;
import org.jsoup.nodes.Document;

import java.io.IOException;
import java.net.URL;
import java.net.URLEncoder;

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

public class DownloadArtInfoThread extends Thread {

    private static final String API_ROOT_URL_SPOTI = "https://api.spotify.com/v1/search";
    private static final String FORMAT_STRING_SPOTI = "?q=%s&type=artist";

    public DownloadArtInfoThread(ArtistInfo.Callback callback, final String artist, TrackItem item) {
        super(DownloadArtInfoThread.getRunnable(callback, artist != null ? artist.trim() : "", item));
    }

    private static Runnable getRunnable(final ArtistInfo.Callback callback, final String trimmedArtist, final TrackItem item) {
        final String originalArtist = (item != null && item.getArtist() != null) ? item.getArtist() : trimmedArtist;
        return new Runnable() {
            @Override
            public void run() {
                final ArtistInfo artistInfo = new ArtistInfo(originalArtist);
                artistInfo.setCorrectedArtist(trimmedArtist);
                if (!trimmedArtist.isEmpty()) {
                    fetchFromSpotify(artistInfo);
                }
                threadMsg(artistInfo);
            }

            @SuppressLint("ApplySharedPref")
            private void fetchFromSpotify(ArtistInfo artistInfo) {
                String imageUrl = "";
                String correctedName = trimmedArtist;
                String access_token = "";
                try {
                    long time = MyApp.getPref().getLong("spoty_expiry_time", 0);
                    long diff = System.currentTimeMillis() - time;
                    String cachedToken = MyApp.getPref().getString("spoty_token", "");
                    Log.d("ArtInfoThread", "fetchFromSpotify: difference " + diff);
                    if (diff >= 0 && diff / 1000 < 3500 && cachedToken != null && !cachedToken.isEmpty()) {
                        access_token = cachedToken;
                        Log.d("ArtInfoThread", "fetchFromSpotify: Access token from cache");
                    } else {
                        URL queryURL = new URL("https://accounts.spotify.com/api/token");
                        Connection connection = Jsoup.connect(queryURL.toExternalForm())
                                .header("Authorization", "Basic NmQ1MGI5OGZkMWNmNGI0NThmMGZhNzhiNzM4YzU1MzA6MzI2NjRjODE5OTBkNDk1ZTgzNzY5Y2VmYmQ1YWM1ZGI=")
                                .timeout(10000) //10 seconds timeout
                                .ignoreContentType(true);
                        Document document = connection.userAgent(Net.USER_AGENT).data("grant_type", "client_credentials").post();
                        JsonElement tokenElement = JsonParser.parseString(document.text());
                        JsonObject response = tokenElement.isJsonObject() ? tokenElement.getAsJsonObject() : null;
                        if (response != null && response.has("access_token") && !response.get("access_token").isJsonNull()) {
                            String token = response.get("access_token").getAsString();
                            if (token != null && !token.isEmpty()) {
                                MyApp.getPref().edit().putLong("spoty_expiry_time", System.currentTimeMillis()).commit();
                                MyApp.getPref().edit().putString("spoty_token", token).commit();
                                access_token = token;
                            }
                        }

                        Log.d("ArtInfoThread", "fetchFromSpotify: Access token from internet");
                    }

                    if (access_token == null || access_token.isEmpty()) {
                        return;
                    }

                    String encodedArtist = URLEncoder.encode(trimmedArtist, "UTF-8");
                    String url = String.format(API_ROOT_URL_SPOTI + FORMAT_STRING_SPOTI, encodedArtist);

                    URL queryURL = new URL(url);
                    Connection connection = Jsoup.connect(queryURL.toExternalForm())
                            .header("Authorization", "Bearer " + access_token)
                            .timeout(10000) //10 seconds timeout
                            .ignoreContentType(true);
                    Document document = connection.userAgent(Net.USER_AGENT).get();
                    JsonElement searchElement = JsonParser.parseString(document.text());
                    JsonObject response = searchElement.isJsonObject() ? searchElement.getAsJsonObject() : null;
                    if (response != null && response.has("artists") && response.get("artists").isJsonObject()) {
                        JsonObject artistsObj = response.getAsJsonObject("artists");
                        if (artistsObj.has("items") && artistsObj.get("items").isJsonArray()) {
                            JsonArray res = artistsObj.getAsJsonArray("items");
                            if (res.size() > 0 && res.get(0).isJsonObject()) {
                                JsonObject firstArtist = res.get(0).getAsJsonObject();
                                if (firstArtist.has("name") && !firstArtist.get("name").isJsonNull()) {
                                    String name = firstArtist.get("name").getAsString();
                                    if (name != null && !name.isEmpty()) {
                                        correctedName = name;
                                    }
                                }
                                if (firstArtist.has("images") && firstArtist.get("images").isJsonArray()) {
                                    JsonArray images = firstArtist.getAsJsonArray("images");
                                    if (images.size() > 0 && images.get(0).isJsonObject()) {
                                        JsonObject firstImage = images.get(0).getAsJsonObject();
                                        if (firstImage.has("url") && !firstImage.get("url").isJsonNull()) {
                                            imageUrl = firstImage.get("url").getAsString();
                                        }
                                    }
                                }
                            }
                        }
                    }
                } catch (IOException e) {
                    Log.d(Constants.TAG, "getArtistUrl: io exception");
                } catch (Exception e) {
                    Log.v(Constants.TAG, e.toString());
                }

                artistInfo.setImageUrl(imageUrl != null ? imageUrl : "");
                artistInfo.setCorrectedArtist(correctedName);
                if (imageUrl != null && !imageUrl.isEmpty()) {
                    artistInfo.setFlag(ArtistInfo.POSITIVE);
                }
            }

            private void threadMsg(ArtistInfo artistInfo) {
                if (artistInfo != null) {

                    //put in db
                    if (item != null && artistInfo.getFlag() == ArtistInfo.POSITIVE) {
                        OfflineStorageArtistBio.putArtistBioToDB(artistInfo, item);
                    }

                    Message msgObj = handler.obtainMessage();
                    Bundle b = new Bundle();
                    b.putSerializable("artist_info", artistInfo);
                    msgObj.setData(b);
                    handler.sendMessage(msgObj);
                }
            }

            // Define the Handler that receives messages from the thread and update the progress
            private final Handler handler = new Handler(Looper.getMainLooper()) {
                @Override
                public void handleMessage(Message msg) {
                    ArtistInfo result = (ArtistInfo) msg.getData().getSerializable("artist_info");
                    if (result != null && callback != null) {
                        callback.onArtInfoDownloaded(result);
                    }
                }
            };

        };
    }

}
