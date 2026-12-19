package com.music.player.bhandari.m.qlyrics.LyricsAndArtistInfo.offlineStorage;

import android.content.ContentValues;
import android.database.Cursor;
import android.database.sqlite.SQLiteDatabase;
import android.util.Log;

import com.google.gson.Gson;
import com.music.player.bhandari.m.model.MusicLibrary;
import com.music.player.bhandari.m.model.TrackItem;
import com.music.player.bhandari.m.model.dataItem;
import com.music.player.bhandari.m.qlyrics.LyricsAndArtistInfo.ArtistInfo.ArtistInfo;
import com.music.player.bhandari.m.MyApp;

import java.io.File;
import java.io.FileInputStream;
import java.io.FileOutputStream;
import java.io.ObjectInputStream;
import java.io.ObjectOutput;
import java.io.ObjectOutputStream;
import java.util.ArrayList;
import java.util.ConcurrentModificationException;
import java.util.HashMap;
import java.util.concurrent.Executors;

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

public class OfflineStorageArtistBio {

    public static ArtistInfo getArtistBioFromTrackItem(TrackItem item) {
        if (item == null) {
            return null;
        }
        boolean hasArtistId = item.getArtist_id() > 0;
        String artistName = item.getArtist() != null ? item.getArtist() : "";
        String trimmedArtist = artistName.trim();
        boolean hasArtistName = !trimmedArtist.isEmpty();
        if (!hasArtistId && !hasArtistName) {
            return null;
        }

        ArtistInfo artistInfo = null;
        Cursor cursor = null;
        SQLiteDatabase db = null;
        try {
            DbHelperArtistBio dbHelperArtistBio = new DbHelperArtistBio(MyApp.getContext());
            db = dbHelperArtistBio.getReadableDatabase();
            dbHelperArtistBio.onCreate(db);

            if (hasArtistName) {
                if (trimmedArtist.equals(artistName)) {
                    cursor = db.query(DbHelperArtistBio.TABLE_NAME, new String[]{DbHelperArtistBio.ARTIST_BIO},
                            DbHelperArtistBio.KEY_ARTIST + " = ?", new String[]{artistName},
                            null, null, null, "1");
                } else {
                    cursor = db.query(DbHelperArtistBio.TABLE_NAME, new String[]{DbHelperArtistBio.ARTIST_BIO},
                            DbHelperArtistBio.KEY_ARTIST + " = ? OR " + DbHelperArtistBio.KEY_ARTIST + " = ?",
                            new String[]{artistName, trimmedArtist},
                            null, null, null, "1");
                }
            }
            if ((cursor == null || cursor.getCount() == 0) && hasArtistId) {
                if (cursor != null) {
                    cursor.close();
                    cursor = null;
                }
                cursor = db.query(DbHelperArtistBio.TABLE_NAME, new String[]{DbHelperArtistBio.ARTIST_BIO},
                        DbHelperArtistBio.ARTIST_ID + " = ?", new String[]{String.valueOf(item.getArtist_id())},
                        null, null, null, "1");
            }

            if (cursor != null && cursor.getCount() != 0) {
                cursor.moveToFirst();
                int bioColIndex = cursor.getColumnIndex(DbHelperArtistBio.ARTIST_BIO);
                if (bioColIndex >= 0) {
                    //retrieve and fill lyrics object
                    Gson gson = new Gson();
                    artistInfo = gson.fromJson(cursor.getString(bioColIndex), ArtistInfo.class);
                }
            }

        } catch (Exception e) {
            return null;
        } finally {
            if (cursor != null) {
                cursor.close();
            }
            if (db != null) {
                db.close();
            }
        }

        return artistInfo;
    }

    public static synchronized void putArtistBioToDB(ArtistInfo artistInfo, TrackItem item) {
        if (item == null || artistInfo == null) {
            return;
        }
        boolean hasArtistId = item.getArtist_id() > 0;
        String artistName = item.getArtist() != null ? item.getArtist() : "";
        String trimmedArtist = artistName.trim();
        boolean hasArtistName = !trimmedArtist.isEmpty();
        if (!hasArtistId && !hasArtistName) {
            return;
        }

        Cursor cursor = null;
        SQLiteDatabase db = null;
        try {
            DbHelperArtistBio dbHelperArtistBio = new DbHelperArtistBio(MyApp.getContext());
            db = dbHelperArtistBio.getWritableDatabase();
            dbHelperArtistBio.onCreate(db);

            if (hasArtistName) {
                if (trimmedArtist.equals(artistName)) {
                    cursor = db.query(DbHelperArtistBio.TABLE_NAME, new String[]{"rowid", DbHelperArtistBio.ARTIST_BIO},
                            DbHelperArtistBio.KEY_ARTIST + " = ?", new String[]{artistName},
                            null, null, null, "1");
                } else {
                    cursor = db.query(DbHelperArtistBio.TABLE_NAME, new String[]{"rowid", DbHelperArtistBio.ARTIST_BIO},
                            DbHelperArtistBio.KEY_ARTIST + " = ? OR " + DbHelperArtistBio.KEY_ARTIST + " = ?",
                            new String[]{artistName, trimmedArtist},
                            null, null, null, "1");
                }
            }
            if ((cursor == null || cursor.getCount() == 0) && hasArtistId) {
                if (cursor != null) {
                    cursor.close();
                    cursor = null;
                }
                cursor = db.query(DbHelperArtistBio.TABLE_NAME, new String[]{"rowid", DbHelperArtistBio.ARTIST_BIO},
                        DbHelperArtistBio.ARTIST_ID + " = ?", new String[]{String.valueOf(item.getArtist_id())},
                        null, null, null, "1");
            }

            Gson gson = new Gson();

            if (cursor != null && cursor.getCount() > 0) {
                cursor.moveToFirst();
                long rowId = cursor.getLong(0);
                String existingJson = cursor.getString(1);
                ArtistInfo existingInfo = null;
                if (existingJson != null && !existingJson.isEmpty()) {
                    existingInfo = gson.fromJson(existingJson, ArtistInfo.class);
                }

                boolean sameArtist = existingInfo != null
                        && existingInfo.getOriginalArtist() != null
                        && hasArtistName
                        && existingInfo.getOriginalArtist().trim().equals(trimmedArtist);

                if (sameArtist) {
                    String existingImageUrl = safeStr(existingInfo.getImageUrl());
                    String incomingImageUrl = safeStr(artistInfo.getImageUrl());
                    String mergedImageUrl = !incomingImageUrl.isEmpty() ? incomingImageUrl : existingImageUrl;

                    String existingContent = safeStr(existingInfo.getArtistContent());
                    String incomingContent = safeStr(artistInfo.getArtistContent());
                    String mergedContent = !incomingContent.isEmpty() ? incomingContent : existingContent;

                    String existingArtistUrl = safeStr(existingInfo.getArtistUrl());
                    String incomingArtistUrl = safeStr(artistInfo.getArtistUrl());
                    String mergedArtistUrl = !incomingContent.isEmpty()
                            ? incomingArtistUrl
                            : (!incomingArtistUrl.isEmpty() ? incomingArtistUrl : existingArtistUrl);

                    String existingBioSource = safeStr(existingInfo.getBioSource());
                    String incomingBioSource = safeStr(artistInfo.getBioSource());
                    String mergedBioSource = !incomingContent.isEmpty()
                            ? incomingBioSource
                            : (!incomingBioSource.isEmpty() ? incomingBioSource : existingBioSource);

                    String existingCorrected = safeStr(existingInfo.getCorrectedArtist());
                    String incomingCorrected = safeStr(artistInfo.getCorrectedArtist());
                    String mergedCorrected = (!incomingCorrected.isEmpty() && !"[unknown]".equals(incomingCorrected))
                            ? incomingCorrected : existingCorrected;

                    int mergedFlag = (!mergedImageUrl.isEmpty() || !mergedContent.isEmpty())
                            ? ArtistInfo.POSITIVE : ArtistInfo.NEGATIVE;

                    boolean changed = !mergedImageUrl.equals(existingImageUrl)
                            || !mergedContent.equals(existingContent)
                            || !mergedArtistUrl.equals(existingArtistUrl)
                            || !mergedBioSource.equals(existingBioSource)
                            || !mergedCorrected.equals(existingCorrected)
                            || mergedFlag != existingInfo.getFlag();

                    if (!changed) {
                        return;
                    }

                    String mergedOriginalArtist = !safeStr(artistInfo.getOriginalArtist()).isEmpty()
                            ? artistInfo.getOriginalArtist()
                            : existingInfo.getOriginalArtist();
                    ArtistInfo merged = new ArtistInfo(mergedOriginalArtist);
                    merged.setImageUrl(mergedImageUrl);
                    merged.setArtistContent(mergedContent);
                    merged.setArtistUrl(mergedArtistUrl);
                    merged.setBioSource(mergedBioSource);
                    merged.setCorrectedArtist(mergedCorrected);
                    merged.setFlag(mergedFlag);

                    ContentValues updateValues = new ContentValues();
                    updateValues.put(DbHelperArtistBio.ARTIST_BIO, gson.toJson(merged));
                    updateValues.put(DbHelperArtistBio.KEY_ARTIST, artistName);
                    updateValues.put(DbHelperArtistBio.ARTIST_ID, item.getArtist_id());
                    db.update(DbHelperArtistBio.TABLE_NAME, updateValues, "rowid = ?",
                            new String[]{String.valueOf(rowId)});
                    return;
                }

                boolean hasIncomingData = !safeStr(artistInfo.getImageUrl()).isEmpty()
                        || !safeStr(artistInfo.getArtistContent()).isEmpty();
                if (hasIncomingData) {
                    artistInfo.setFlag(ArtistInfo.POSITIVE);
                    ContentValues updateValues = new ContentValues();
                    updateValues.put(DbHelperArtistBio.ARTIST_BIO, gson.toJson(artistInfo));
                    updateValues.put(DbHelperArtistBio.KEY_ARTIST, artistName);
                    updateValues.put(DbHelperArtistBio.ARTIST_ID, item.getArtist_id());
                    db.update(DbHelperArtistBio.TABLE_NAME, updateValues, "rowid = ?",
                            new String[]{String.valueOf(rowId)});
                }
                return;
            }

            if (!safeStr(artistInfo.getImageUrl()).isEmpty() || !safeStr(artistInfo.getArtistContent()).isEmpty()) {
                artistInfo.setFlag(ArtistInfo.POSITIVE);
            }
            ContentValues c = new ContentValues();
            c.put(DbHelperArtistBio.ARTIST_BIO, gson.toJson(artistInfo));
            c.put(DbHelperArtistBio.KEY_ARTIST, artistName);
            c.put(DbHelperArtistBio.ARTIST_ID, item.getArtist_id());
            db.insert(DbHelperArtistBio.TABLE_NAME, null, c);
        } catch (Exception ignored) {

        } finally {
            if (cursor != null) {
                cursor.close();
            }
            if (db != null) {
                db.close();
            }
        }
    }

    private static String safeStr(String value) {
        return value != null ? value.trim() : "";
    }

    public static void putArtistInfoToCache(final ArtistInfo artistInfo) {
        //don't care about exception.
        //
        Executors.newSingleThreadExecutor().execute(new Runnable() {
            @Override
            public void run() {
                try {
                    String CACHE_ART_INFO = MyApp.getContext().getCacheDir() + "/artistInfo/";
                    String actual_file_path = CACHE_ART_INFO + artistInfo.getCorrectedArtist();

                    if (new File(actual_file_path).exists()) {
                        return;
                    }

                    File f = new File(CACHE_ART_INFO);
                    if (!f.exists()) {
                        f.mkdir();
                    }
                    ObjectOutput out;
                    out = new ObjectOutputStream(new FileOutputStream(actual_file_path));
                    out.writeObject(artistInfo);
                    out.close();
                    Log.v("Amit AB", "saved artist to cache");
                } catch (Exception e) {
                    e.printStackTrace();
                }
            }
        });
    }

    public static ArtistInfo getArtistInfoFromCache(String artist) {
        String CACHE_ART_INFO = MyApp.getContext().getCacheDir() + "/artistInfo/";
        String actual_file_path = CACHE_ART_INFO + artist;
        ObjectInputStream in;
        ArtistInfo artistInfo = null;
        try {
            FileInputStream fileIn = new FileInputStream(actual_file_path);
            in = new ObjectInputStream(fileIn);
            artistInfo = (ArtistInfo) in.readObject();
            in.close();
        } catch (Exception e) {
            e.printStackTrace();
        }

        if (artistInfo != null) {
            Log.v("Amit AB", "got from cache" + artistInfo.getOriginalArtist());
        }
        return artistInfo;
    }

    public static HashMap<String, String> getArtistImageUrls() {
        HashMap<String, String> map = new HashMap<>();
        try {
            ArrayList<dataItem> artistItems = new ArrayList<>(MusicLibrary.getInstance().getDataItemsArtist());
            for (dataItem item : artistItems) {
                TrackItem trackItem = new TrackItem();
                trackItem.setArtist(item.artist_name);
                trackItem.setArtist_id(item.artist_id);

                ArtistInfo artistInfo = OfflineStorageArtistBio.getArtistBioFromTrackItem(trackItem);
                if (artistInfo != null
                        && artistInfo.getImageUrl() != null
                        && !artistInfo.getImageUrl().isEmpty()
                        && !"[unknown]".equals(artistInfo.getCorrectedArtist())
                        && artistInfo.getOriginalArtist() != null
                        && item.artist_name != null
                        && item.artist_name.trim().equals(artistInfo.getOriginalArtist().trim())) {
                    String trimmedName = item.artist_name.trim();
                    if (!trimmedName.isEmpty()) {
                        map.put(item.artist_name, artistInfo.getImageUrl());
                        if (!trimmedName.equals(item.artist_name)) {
                            map.put(trimmedName, artistInfo.getImageUrl());
                        }
                    }
                    String originalArtist = artistInfo.getOriginalArtist();
                    if (!originalArtist.isEmpty()
                            && !originalArtist.equals(item.artist_name)
                            && !originalArtist.equals(trimmedName)) {
                        map.put(originalArtist, artistInfo.getImageUrl());
                    }
                }
            }
        } catch (ConcurrentModificationException e) {
            return map;
        }
        return map;
    }
}
