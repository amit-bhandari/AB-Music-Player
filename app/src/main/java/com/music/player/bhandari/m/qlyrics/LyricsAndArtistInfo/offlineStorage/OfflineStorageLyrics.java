package com.music.player.bhandari.m.qlyrics.LyricsAndArtistInfo.offlineStorage;

import android.content.ContentValues;
import android.database.Cursor;
import android.database.sqlite.SQLiteDatabase;
import android.util.Log;

import com.google.gson.Gson;
import com.music.player.bhandari.m.model.TrackItem;
import com.music.player.bhandari.m.qlyrics.LyricsAndArtistInfo.lyrics.Lyrics;
import com.music.player.bhandari.m.MyApp;

import java.io.File;
import java.io.FileInputStream;
import java.io.FileOutputStream;
import java.io.ObjectInputStream;
import java.io.ObjectOutputStream;
import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import java.util.concurrent.ExecutorService;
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

/**
 * Some things in this class are messed up because of explore lyrics feature
 * Those were unplanned changes
 * But code works good without any issue
 * If it looks stupid but it works, it ain't stupid
 */
public class OfflineStorageLyrics {

    private static final ExecutorService CACHE_EXECUTOR = Executors.newSingleThreadExecutor();

    //look into db for lyrics, if not found, return null
    public static Lyrics getLyricsFromDB(TrackItem item) {
        if (item == null) {
            return null;
        }
        Lyrics lyrics = null;
        SQLiteDatabase db = null;
        Cursor cursor = null;
        try {
            DbHelperLyrics dbHelperLyrics = new DbHelperLyrics(MyApp.getContext());
            db = dbHelperLyrics.getReadableDatabase();
            dbHelperLyrics.onCreate(db);

            String where = DbHelperLyrics._ID + " = " + item.getId();


            cursor = db.query(DbHelperLyrics.TABLE_NAME, new String[]{DbHelperLyrics.LYRICS}
                    , where, null, null, null, null, "1");

            if (cursor != null && cursor.getCount() != 0) {
                cursor.moveToFirst();
                //retrieve and fill lyrics object
                Gson gson = new Gson();
                lyrics = gson.fromJson(cursor.getString(cursor.getColumnIndex(DbHelperLyrics.LYRICS)), Lyrics.class);
                lyrics.setTrackId(item.getId());
                cursor.close();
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

        return lyrics;
    }

    public static void putLyricsInDB(Lyrics lyrics, TrackItem item) {
        if (item == null || lyrics == null) {
            return;
        }

        Log.d("OfflineStorageLyrics", "putLyricsInDB: " + item.getTitle());

        SQLiteDatabase db = null;
        Cursor cursor = null;
        try {
            DbHelperLyrics dbHelperLyrics = new DbHelperLyrics(MyApp.getContext());
            db = dbHelperLyrics.getWritableDatabase();
            dbHelperLyrics.onCreate(db);

            //check if data already exists, if it does, return
            String where = DbHelperLyrics._ID + " = " + item.getId()
                    + " OR " + DbHelperLyrics.KEY_TITLE + "= '" + item.getTitle().replace("'", "''") + "'";


            cursor = db.query(DbHelperLyrics.TABLE_NAME, new String[]{DbHelperLyrics.KEY_TITLE}
                    , where, null, null, null, null, "1");
            if (cursor != null && cursor.getCount() > 0) {
                cursor.close();
                return;
            }

            //convert lyrics to json
            Gson gson = new Gson();
            String jsonInString = gson.toJson(lyrics);

            ContentValues c = new ContentValues();
            c.put(DbHelperLyrics.LYRICS, jsonInString);
            c.put(DbHelperLyrics.KEY_TITLE, item.getTitle());
            c.put(DbHelperLyrics._ID, item.getId());
            db.insert(DbHelperLyrics.TABLE_NAME, null, c);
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

    //clear lyrics based on id (used for internal lyrics of AB Music offline tracks)
    public static boolean clearLyricsFromDB(TrackItem item) {
        if (item == null) {
            return false;
        }


        SQLiteDatabase db = null;
        try {
            DbHelperLyrics dbHelperLyrics = new DbHelperLyrics(MyApp.getContext());
            db = dbHelperLyrics.getWritableDatabase();
            dbHelperLyrics.onCreate(db);

            String where = DbHelperLyrics._ID + " = " + item.getId();

            int i = db.delete(DbHelperLyrics.TABLE_NAME, where, null);

            return i >= 1;
        } catch (Exception e) {
            return false;
        } finally {
            if (db != null) {
                db.close();
            }
        }

    }

    public static boolean isLyricsPresentInDB(long id) {

        SQLiteDatabase db = null;
        Cursor cursor = null;
        try {
            DbHelperLyrics dbHelperLyrics = new DbHelperLyrics(MyApp.getContext());
            db = dbHelperLyrics.getReadableDatabase();
            dbHelperLyrics.onCreate(db);

            String where = DbHelperLyrics._ID + " = " + id;

            cursor = db.query(DbHelperLyrics.TABLE_NAME, new String[]{DbHelperLyrics.LYRICS}
                    , where, null, null, null, null, "1");

            if (cursor != null && cursor.getCount() != 0) {
                cursor.close();
                return true;
            } else {
                return false;
            }

        } catch (Exception e) {
            return false;
        } finally {
            if (cursor != null) {
                cursor.close();
            }
            if (db != null) {
                db.close();
            }
        }
    }

    //methods for storing and retrieving lyrics for external/explored tracks
    //unlike library tracks in AB Music, these track items use id -1
    public static Lyrics getExternalLyricsFromDB(TrackItem item) {
        if (item == null) {
            return null;
        }
        Lyrics lyrics = null;

        SQLiteDatabase db = null;
        Cursor cursor = null;

        try {
            DbHelperLyrics dbHelperLyrics = new DbHelperLyrics(MyApp.getContext());
            db = dbHelperLyrics.getReadableDatabase();
            dbHelperLyrics.onCreate(db);

            String where = DbHelperLyrics._ID + " = " + item.getId() + " AND " + DbHelperLyrics.KEY_TITLE
                    + " = '" + item.getTitle().replace("'", "''") + "'";


            cursor = db.query(DbHelperLyrics.TABLE_NAME, new String[]{DbHelperLyrics.LYRICS}
                    , where, null, null, null, null, "1");


            if (cursor.getCount() != 0) {
                cursor.moveToFirst();
                //retrieve and fill lyrics object
                Gson gson = new Gson();
                lyrics = gson.fromJson(cursor.getString(cursor.getColumnIndex(DbHelperLyrics.LYRICS)), Lyrics.class);
                lyrics.setTrackId(item.getId());
                cursor.close();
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

        return lyrics;
    }

    public static boolean putExternalLyricsInDB(Lyrics lyrics, TrackItem item) {
        if (item == null || lyrics == null) {
            return false;
        }

        SQLiteDatabase db = null;
        Cursor cursor = null;
        try {
            DbHelperLyrics dbHelperLyrics = new DbHelperLyrics(MyApp.getContext());
            db = dbHelperLyrics.getWritableDatabase();
            dbHelperLyrics.onCreate(db);

            //check if data already exists, if it does, return
            String where = DbHelperLyrics._ID + " = " + item.getId()
                    + " AND " + DbHelperLyrics.KEY_TITLE + "= '" + item.getTitle().replace("'", "''") + "'";


            cursor = db.query(DbHelperLyrics.TABLE_NAME, new String[]{DbHelperLyrics.KEY_TITLE}
                    , where, null, null, null, null, "1");
            if (cursor != null && cursor.getCount() > 0) {
                cursor.close();
                return true;
            }

            //convert lyrics to json
            Gson gson = new Gson();
            String jsonInString = gson.toJson(lyrics);

            ContentValues c = new ContentValues();
            c.put(DbHelperLyrics.LYRICS, jsonInString);
            c.put(DbHelperLyrics.KEY_TITLE, item.getTitle());
            c.put(DbHelperLyrics._ID, item.getId());
            db.insert(DbHelperLyrics.TABLE_NAME, null, c);

            return true;

        } catch (Exception ignored) {
            return false;
        } finally {
            if (cursor != null) {
                cursor.close();
            }
            if (db != null) {
                db.close();
            }
        }

    }

    /**
     * check if lyrics present in db for given track title and id
     * this method is used in lyric view screen to determine save or delete action for fab
     * @param track
     * @param id
     * @return
     */
    public static boolean isLyricsPresentInDB(String track, long id) {
        Log.d("OfflineStorage", "isLyricsPresentInDB: " + track + " " + id);

        SQLiteDatabase db = null;
        Cursor cursor = null;
        try {
            DbHelperLyrics dbHelperLyrics = new DbHelperLyrics(MyApp.getContext());
            db = dbHelperLyrics.getReadableDatabase();
            dbHelperLyrics.onCreate(db);

            String where = DbHelperLyrics.KEY_TITLE + " = '" + track.replace("'", "''") + "'  AND "
                    + DbHelperLyrics._ID + " = " + id;

            cursor = db.query(DbHelperLyrics.TABLE_NAME, new String[]{DbHelperLyrics.LYRICS}
                    , where, null, null, null, null, "1");

            if (cursor != null && cursor.getCount() != 0) {
                cursor.close();
                return true;
            } else {
                return false;
            }

        } catch (Exception e) {
            return false;
        } finally {
            if (cursor != null) {
                cursor.close();
            }
            if (db != null) {
                db.close();
            }
        }
    }

    //clear lyrics based on track title and id = -1, used in lyric view screen
    public static boolean clearLyricsFromDB(String track) {

        SQLiteDatabase db = null;
        try {
            DbHelperLyrics dbHelperLyrics = new DbHelperLyrics(MyApp.getContext());
            db = dbHelperLyrics.getWritableDatabase();
            dbHelperLyrics.onCreate(db);

            String where = DbHelperLyrics.KEY_TITLE + " = '" + track.replace("'", "''") + "'  AND "
                    + DbHelperLyrics._ID + " = -1";

            int i = db.delete(DbHelperLyrics.TABLE_NAME, where, null);

            return i >= 1;
        } catch (Exception e) {
            return false;
        } finally {
            if (db != null) {
                db.close();
            }
        }

    }

    //clear lyrics given track title and track id (used from saved lyrics screen)
    //id == -1 in case lyrics is saved from tracks other than AB Music offline tracks
    public static boolean clearLyricsFromDB(String track, long id) {
        if (track == null) {
            return false;
        }

        SQLiteDatabase db = null;
        try {
            DbHelperLyrics dbHelperLyrics = new DbHelperLyrics(MyApp.getContext());
            db = dbHelperLyrics.getWritableDatabase();
            dbHelperLyrics.onCreate(db);

            String where = DbHelperLyrics.KEY_TITLE + " = ? AND "
                    + DbHelperLyrics._ID + " = ?";

            int i = db.delete(DbHelperLyrics.TABLE_NAME, where,
                    new String[]{track, String.valueOf(id)});

            return i >= 1;
        } catch (Exception e) {
            return false;
        } finally {
            if (db != null) {
                db.close();
            }
        }

    }

    //temporary cache for explore lyrics screen for avoiding repetitive lyric network calls
    //
    private static File getLyricsCacheFile(String track, String artist) {
        String safeTrack = track != null ? track : "";
        String safeArtist = artist != null ? artist : "";
        if (safeTrack.isEmpty() && safeArtist.isEmpty()) {
            return null;
        }
        String normalizedKey = safeTrack.toLowerCase(Locale.US) + "\0" + safeArtist.toLowerCase(Locale.US);
        String fileName = hashCacheKey(normalizedKey);
        File cacheDir = new File(MyApp.getContext().getCacheDir(), "lyrics");
        return new File(cacheDir, fileName);
    }

    private static String hashCacheKey(String key) {
        try {
            MessageDigest digest = MessageDigest.getInstance("SHA-256");
            byte[] hash = digest.digest(key.getBytes(StandardCharsets.UTF_8));
            StringBuilder hex = new StringBuilder(hash.length * 2);
            for (byte b : hash) {
                hex.append(Character.forDigit((b >> 4) & 0xF, 16));
                hex.append(Character.forDigit(b & 0xF, 16));
            }
            return hex.toString();
        } catch (Exception e) {
            return "k_" + Integer.toHexString(key.hashCode()) + "_" + key.length();
        }
    }

    public static void putLyricsToCache(final Lyrics lyrics) {
        if (lyrics == null || lyrics.getFlag() != Lyrics.POSITIVE_RESULT) {
            return;
        }

        //don't care about exception.
        //
        CACHE_EXECUTOR.execute(new Runnable() {
            @Override
            public void run() {
                File tempFile = null;
                try {
                    File lyricFile = getLyricsCacheFile(lyrics.getOriginalTrack(), lyrics.getOriginalArtist());
                    if (lyricFile == null) {
                        return;
                    }

                    File cacheDir = lyricFile.getParentFile();
                    if (cacheDir != null && !cacheDir.exists()) {
                        cacheDir.mkdirs();
                    }
                    tempFile = File.createTempFile("lyric_", ".tmp", cacheDir);
                    try (ObjectOutputStream out = new ObjectOutputStream(new FileOutputStream(tempFile))) {
                        out.writeObject(lyrics);
                    }
                    if (!tempFile.renameTo(lyricFile)) {
                        if (lyricFile.exists()) {
                            lyricFile.delete();
                        }
                        if (!tempFile.renameTo(lyricFile)) {
                            tempFile.delete();
                            return;
                        }
                    }
                    tempFile = null;
                    Log.v("Amit AB", "saved lyrics to cache");
                } catch (Exception e) {
                    e.printStackTrace();
                } finally {
                    if (tempFile != null && tempFile.exists()) {
                        tempFile.delete();
                    }
                }
            }
        });

    }

    public static void clearLyricsFromCache(final Lyrics lyrics) {
        if (lyrics == null) {
            return;
        }
        final String track = lyrics.getOriginalTrack();
        final String artist = lyrics.getOriginalArtist();
        CACHE_EXECUTOR.execute(new Runnable() {
            @Override
            public void run() {
                try {
                    File lyricFile = getLyricsCacheFile(track, artist);
                    if (lyricFile != null && lyricFile.exists() && lyricFile.isFile()) {
                        lyricFile.delete();
                    }
                } catch (Exception e) {
                    e.printStackTrace();
                }
            }
        });
    }

    public static Lyrics getLyricsFromCache(TrackItem item) {
        if (item == null) {
            return null;
        }
        File lyricFile = getLyricsCacheFile(item.getTitle(), item.getArtist());
        if (lyricFile == null || !lyricFile.exists() || !lyricFile.isFile()) {
            return null;
        }
        Lyrics lyrics = null;
        try (FileInputStream fileIn = new FileInputStream(lyricFile);
             ObjectInputStream in = new ObjectInputStream(fileIn)) {
            lyrics = (Lyrics) in.readObject();
        } catch (Exception e) {
            e.printStackTrace();
            lyricFile.delete();
            return null;
        }

        if (lyrics != null && lyrics.getFlag() != Lyrics.POSITIVE_RESULT) {
            lyricFile.delete();
            return null;
        }

        if (lyrics != null) {
            Log.v("Amit AB", "got from cache" + lyrics.getOriginalTrack());
        }
        return lyrics;
    }

    //get all saved lyrics from db
    public static List<Lyrics> getAllSavedLyrics() {
        List<Lyrics> lyrics = new ArrayList<>();

        SQLiteDatabase db = null;
        Cursor cursor = null;
        try {
            DbHelperLyrics dbHelperLyrics = new DbHelperLyrics(MyApp.getContext());
            db = dbHelperLyrics.getReadableDatabase();
            dbHelperLyrics.onCreate(db);

            //String where = DbHelperLyrics._ID + " = " + item.getId();


            cursor = db.query(DbHelperLyrics.TABLE_NAME, null, null, null, null, null, null, null);

            if (cursor != null && cursor.getCount() != 0) {
                int idColumn = cursor.getColumnIndex(DbHelperLyrics._ID);
                int titleColumn = cursor.getColumnIndex(DbHelperLyrics.KEY_TITLE);
                int lyricsColumn = cursor.getColumnIndex(DbHelperLyrics.LYRICS);
                for (cursor.moveToFirst(); !cursor.isAfterLast(); cursor.moveToNext()) {
                    Gson gson = new Gson();
                    long id = cursor.getLong(idColumn);
                    String dbTitle = titleColumn >= 0 ? cursor.getString(titleColumn) : null;
                    Lyrics lyric = gson.fromJson(cursor.getString(lyricsColumn), Lyrics.class);
                    if (lyric != null) {
                        lyric.setTrackId(id);
                        if (dbTitle != null) {
                            lyric.setOriginalTitle(dbTitle);
                        }
                        lyrics.add(lyric);
                        Log.d("OfflineStorage", "getAllSavedLyrics: " + lyric.getTrack() + " : " + lyric.getTrackId());
                    }
                }
                cursor.close();
            }
        } catch (Exception e) {
            return lyrics;
        } finally {
            if (cursor != null) {
                cursor.close();
            }
            if (db != null) {
                db.close();
            }
        }

        return lyrics;
    }
}
