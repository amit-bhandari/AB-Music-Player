package com.music.player.bhandari.m.model;

import android.annotation.SuppressLint;
import android.content.ContentValues;
import android.content.Context;
import android.database.Cursor;
import android.database.DatabaseUtils;
import android.database.sqlite.SQLiteDatabase;
import android.os.Handler;
import android.os.Looper;
import android.util.Log;
import android.view.Gravity;
import android.widget.Toast;

import com.music.player.bhandari.m.DBHelper.DbHelperListOfPlaylist;
import com.music.player.bhandari.m.DBHelper.DbHelperUserMusicData;
import com.music.player.bhandari.m.R;
import com.music.player.bhandari.m.utils.ReviewPromptManager;

import java.io.File;
import java.util.ArrayList;
import java.util.Collections;
import java.util.Comparator;
import java.util.HashMap;
import java.util.Iterator;
import java.util.LinkedHashMap;
import java.util.LinkedHashSet;
import java.util.Set;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.Future;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.atomic.AtomicLong;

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


public class PlaylistManager {

    /**
     * Attention
     * One of the ugliest piece of code I have ever written in my life resides in this file.
     * Please forgive me for this shit I have given to this world.
     * <p>
     * Only way to make this code good is to rewrite it.
     * <p>
     * In my defence, this is one of the very first coding project I have done in my life!
     */

    private Context context;
    private static PlaylistManager playlistManager;
    private static DbHelperUserMusicData dbHelperUserMusicData;
    private static DbHelperListOfPlaylist dbHelperListOfPlaylist;

    private static LinkedHashMap<String, Long> listOfPlaylists = new LinkedHashMap<>();   //cache playlist list to avoid unnecessary db calls
    private final ExecutorService populateExecutor = Executors.newSingleThreadExecutor();
    private final ExecutorService queueSaveExecutor = Executors.newSingleThreadExecutor();
    private final AtomicLong queueSaveGeneration = new AtomicLong(0);
    private final Object queueSaveLock = new Object();
    private Set<Long> lastCommittedQueueIds;
    private Set<Long> inFlightQueueIds;
    private Future<?> latestQueueSaveFuture;

    private PlaylistManager(Context context) {
        this.context = context;
        dbHelperUserMusicData = new DbHelperUserMusicData(context);
        dbHelperListOfPlaylist = new DbHelperListOfPlaylist(context);
        GetPlaylistList(false);
    }

    public static PlaylistManager getInstance(Context context) {
        if (playlistManager == null) {
            playlistManager = new PlaylistManager(context);
        }
        return playlistManager;
    }

    void PopulateUserMusicTable() {
        populateExecutor.execute(new Runnable() {
            @Override
            public void run() {
                try {
                    Log.v(Constants.TAG, "populating");
                    //DbHelperUserMusicData dbHelperUserMusicData = new DbHelperUserMusicData(context);
                    SQLiteDatabase db = dbHelperUserMusicData.getWritableDatabase();
                    dbHelperUserMusicData.onCreate(db);
                    ArrayList<dataItem> items;
                    synchronized (MusicLibrary.getInstance().getDataItemsForTracks()) {
                        items = new ArrayList<>(MusicLibrary.getInstance().getDataItemsForTracks().values());
                    }
                    if (items.isEmpty()) {
                        return;
                    }

                    HashMap<Long, String> existingRows = new HashMap<>();
                    Cursor cur = db.query(DbHelperUserMusicData.TABLE_NAME
                            , new String[]{DbHelperUserMusicData.KEY_ID, DbHelperUserMusicData.KEY_TITLE}
                            , null, null, null, null, null);
                    try {
                        while (cur.moveToNext()) {
                            if (cur.isNull(0)) {
                                continue;
                            }
                            long existingId = cur.getLong(0);
                            String existingTitle = cur.getString(1);
                            String prevTitle = existingRows.get(existingId);
                            if (prevTitle == null || prevTitle.isEmpty()) {
                                existingRows.put(existingId, existingTitle != null ? existingTitle : "");
                            }
                        }
                    } finally {
                        cur.close();
                    }

                    ArrayList<dataItem> missingItems = new ArrayList<>();
                    ArrayList<dataItem> titleBackfillItems = new ArrayList<>();
                    for (dataItem item : items) {
                        if (!existingRows.containsKey(item.id)) {
                            missingItems.add(item);
                            existingRows.put(item.id, item.title != null ? item.title : "");
                        } else {
                            String existingTitle = existingRows.get(item.id);
                            if ((existingTitle == null || existingTitle.isEmpty())
                                    && item.title != null && !item.title.isEmpty()) {
                                titleBackfillItems.add(item);
                                existingRows.put(item.id, item.title);
                            }
                        }
                    }

                    if (missingItems.isEmpty() && titleBackfillItems.isEmpty()) {
                        return;
                    }

                    db.beginTransaction();
                    try {
                        for (dataItem item : missingItems) {
                            Cursor checkCur = db.query(DbHelperUserMusicData.TABLE_NAME
                                    , new String[]{DbHelperUserMusicData.KEY_ID}
                                    , DbHelperUserMusicData.KEY_ID + " = ?"
                                    , new String[]{String.valueOf(item.id)}, null, null, null, "1");
                            boolean exists;
                            try {
                                exists = checkCur.getCount() > 0;
                            } finally {
                                checkCur.close();
                            }
                            if (!exists) {
                                ContentValues c = new ContentValues();
                                c.put(DbHelperUserMusicData.KEY_TITLE, item.title);
                                c.put(DbHelperUserMusicData.KEY_ID, item.id);
                                c.put(DbHelperUserMusicData.KEY_COUNT, 0);
                                c.put(DbHelperUserMusicData.KEY_FAV, 0);
                                c.put(DbHelperUserMusicData.KEY_TIME_STAMP, 0);
                                c.put(DbHelperUserMusicData.KEY_LAST_PLAYING_QUEUE, 0);
                                db.insert(DbHelperUserMusicData.TABLE_NAME, null, c);
                            } else if (item.title != null && !item.title.isEmpty()) {
                                ContentValues c = new ContentValues();
                                c.put(DbHelperUserMusicData.KEY_TITLE, item.title);
                                db.update(DbHelperUserMusicData.TABLE_NAME, c
                                        , DbHelperUserMusicData.KEY_ID + " = ? AND ("
                                                + DbHelperUserMusicData.KEY_TITLE + " IS NULL OR "
                                                + DbHelperUserMusicData.KEY_TITLE + " = '')"
                                        , new String[]{String.valueOf(item.id)});
                            }
                        }
                        for (dataItem item : titleBackfillItems) {
                            ContentValues c = new ContentValues();
                            c.put(DbHelperUserMusicData.KEY_TITLE, item.title);
                            db.update(DbHelperUserMusicData.TABLE_NAME, c
                                    , DbHelperUserMusicData.KEY_ID + " = ?"
                                    , new String[]{String.valueOf(item.id)});
                        }
                        db.setTransactionSuccessful();
                    } finally {
                        db.endTransaction();
                    }
                } catch (Exception e) {
                    Log.w("PlaylistManager", "PopulateUserMusicTable: error populating table", e);
                }
            }
        });
    }

    public void addEntryToMusicTable(dataItem d) {
        try {
            SQLiteDatabase db = dbHelperUserMusicData.getWritableDatabase();
            Cursor cur;
            String where = DbHelperUserMusicData.KEY_TITLE + "= '"
                    + d.title.replace("'", "''") + "'";
            cur = db.query(DbHelperUserMusicData.TABLE_NAME
                    , new String[]{DbHelperUserMusicData.KEY_TITLE}
                    , where, null, null, null, null, null);
            if (cur.getCount() == 0) {
                ContentValues c = new ContentValues();
                c.put(DbHelperUserMusicData.KEY_TITLE, d.title);
                c.put(DbHelperUserMusicData.KEY_ID, d.id);
                c.put(DbHelperUserMusicData.KEY_COUNT, 0);
                c.put(DbHelperUserMusicData.KEY_FAV, 0);
                c.put(DbHelperUserMusicData.KEY_TIME_STAMP, 0);
                c.put(DbHelperUserMusicData.KEY_LAST_PLAYING_QUEUE, 0);
                db.insert(DbHelperUserMusicData.TABLE_NAME, null, c);
            }
            cur.close();
        } catch (Exception e) {
            //igore any exception
            //concurrent modification exception
        }
    }

    /*
    user_addable = only playlist in which user can add songs
     */

    public ArrayList<String> GetPlaylistList(boolean userAddable) {
        if (listOfPlaylists.size() == 0) {
            SQLiteDatabase db = dbHelperListOfPlaylist.getReadableDatabase();
            dbHelperListOfPlaylist.onCreate(db);
            Cursor cursor = db.query(Constants.SYSTEM_PLAYLISTS.PLAYLIST_LIST, null, null, null, null, null, null);
            while (cursor.moveToNext()) {
                String s = cursor.getString(0).replace("_", " ");
                listOfPlaylists.put(s, getTrackCount(s));
            }
            cursor.close();
        }
        Log.d("PlaylistManager", "GetPlaylistList: " + listOfPlaylists.keySet());

        ArrayList<String> temp = new ArrayList<>();
        for (String name : listOfPlaylists.keySet()) {
            if (userAddable) {
                if (!name.replace(" ", "_").equals(Constants.SYSTEM_PLAYLISTS.MOST_PLAYED)
                        && !name.replace(" ", "_").equals(Constants.SYSTEM_PLAYLISTS.RECENTLY_ADDED)
                        && !name.replace(" ", "_").equals(Constants.SYSTEM_PLAYLISTS.RECENTLY_PLAYED))
                    temp.add(name);
            } else {
                temp.add(name);
            }
        }

        return temp;
    }


    public ArrayList<String> getSystemPlaylistsList() {
        if (listOfPlaylists.size() == 0) {
            SQLiteDatabase db = dbHelperListOfPlaylist.getReadableDatabase();
            dbHelperListOfPlaylist.onCreate(db);
            Cursor cursor = db.query(Constants.SYSTEM_PLAYLISTS.PLAYLIST_LIST, null, null, null, null, null, null);
            while (cursor.moveToNext()) {
                String s = cursor.getString(0).replace("_", " ");
                listOfPlaylists.put(s, getTrackCount(s));
            }
            cursor.close();
        }
        Log.d("PlaylistManager", "GetPlaylistList: " + listOfPlaylists.keySet());

        ArrayList<String> temp = new ArrayList<>();
        for (String systemKey : Constants.SYSTEM_PLAYLISTS.listOfSystemPlaylist) {
            String displayName = systemKey.replace("_", " ");
            if (listOfPlaylists.containsKey(displayName)) {
                temp.add(displayName);
            }
        }

        return temp;
    }

    public ArrayList<String> getUserCreatedPlaylistList() {
        if (listOfPlaylists.size() == 0) {
            SQLiteDatabase db = dbHelperListOfPlaylist.getReadableDatabase();
            dbHelperListOfPlaylist.onCreate(db);
            Cursor cursor = db.query(Constants.SYSTEM_PLAYLISTS.PLAYLIST_LIST, null, null, null, null, null, null);
            while (cursor.moveToNext()) {
                String s = cursor.getString(0).replace("_", " ");
                listOfPlaylists.put(s, getTrackCount(s));
            }
            cursor.close();
        }
        Log.d("PlaylistManager", "GetPlaylistList: " + listOfPlaylists.keySet());

        ArrayList<String> temp = new ArrayList<>();
        for (String name : listOfPlaylists.keySet()) {
            if (!name.replace(" ", "_").equals(Constants.SYSTEM_PLAYLISTS.MOST_PLAYED)
                    && !name.replace(" ", "_").equals(Constants.SYSTEM_PLAYLISTS.RECENTLY_ADDED)
                    && !name.replace(" ", "_").equals(Constants.SYSTEM_PLAYLISTS.RECENTLY_PLAYED)
                    && !name.replace(" ", "_").equals(Constants.SYSTEM_PLAYLISTS.MY_FAV))
                temp.add(name);
        }

        return temp;
    }

    public boolean CreatePlaylist(String playlist_name) {

        playlist_name = playlist_name.replace(" ", "_");
        //try adding column
        //DbHelperUserMusicData dbHelperUserMusicData = new DbHelperUserMusicData(context);
        SQLiteDatabase db = dbHelperUserMusicData.getWritableDatabase();
        dbHelperUserMusicData.onCreate(db);
        //create column for newly created playlist
        String insertQuery = "ALTER TABLE " + DbHelperUserMusicData.TABLE_NAME + " ADD COLUMN "
                + playlist_name + " INTEGER DEFAULT 0";
        try {
            db.execSQL(insertQuery);
        } catch (Exception ignored) {

        }
        //try creating entry in playlist list
        //DbHelperListOfPlaylist dbHelperListOfPlaylist = new DbHelperListOfPlaylist(context);
        db = dbHelperListOfPlaylist.getWritableDatabase();
        dbHelperListOfPlaylist.onCreate(db);

        String where = DbHelperListOfPlaylist.KEY_TITLE + "= '" + playlist_name.replace("'", "''") + "'";
        if (db.query(Constants.SYSTEM_PLAYLISTS.PLAYLIST_LIST, new String[]{DbHelperListOfPlaylist.KEY_TITLE}
                , where, null, null, null, null).getCount() == 0) {
            ContentValues c = new ContentValues();
            c.put(DbHelperListOfPlaylist.KEY_TITLE, playlist_name);
            db.insert(Constants.SYSTEM_PLAYLISTS.PLAYLIST_LIST, null, c);

            //invalidate playlist cache @todo can be better I guess
            listOfPlaylists.clear(); //it will be populated automatically on next db call
            return true;
        }
        return false;
    }

    public boolean DeletePlaylist(String playlist_name) {
        playlist_name = playlist_name.replace(" ", "_");
        //delete column is not possible in sqlite
        //just a remove playlist entry from playlist list
        //and clear the column
        if (playlist_name.equals(Constants.SYSTEM_PLAYLISTS.MOST_PLAYED)
                || playlist_name.equals(Constants.SYSTEM_PLAYLISTS.RECENTLY_ADDED)
                || playlist_name.equals(Constants.SYSTEM_PLAYLISTS.RECENTLY_PLAYED)
                || playlist_name.equals(Constants.SYSTEM_PLAYLISTS.MY_FAV)) {
            return false;
        }


        //DbHelperUserMusicData dbHelperUserMusicData = new DbHelperUserMusicData(context);
        SQLiteDatabase db = dbHelperUserMusicData.getWritableDatabase();
        dbHelperUserMusicData.onCreate(db);
        ContentValues c = new ContentValues();
        c.put(playlist_name, 0);
        db.update(DbHelperUserMusicData.TABLE_NAME, c, null, null);

        //DbHelperListOfPlaylist dbHelperListOfPlaylist
        //      = new DbHelperListOfPlaylist(context);
        db = dbHelperListOfPlaylist.getWritableDatabase();
        dbHelperListOfPlaylist.onCreate(db);

        //invalidate playlist cache
        listOfPlaylists.clear(); //it will be populated automatically on next db call


        return db.delete(Constants.SYSTEM_PLAYLISTS.PLAYLIST_LIST
                , DbHelperListOfPlaylist.KEY_TITLE + "= '" + playlist_name.replace("'", "''") + "'"
                , null) != 0;
    }

    public void AddSongToPlaylist(final String playlist_name_arg, final long[] song_ids) {

        Executors.newSingleThreadExecutor().execute(new Runnable() {
            @Override
            public void run() {
                final String playlist_name = playlist_name_arg.replace(" ", "_");
                final String quotedCol = "\"" + playlist_name.replace("\"", "\"\"") + "\"";
                final Handler hand = new Handler(Looper.getMainLooper());
                SQLiteDatabase db = dbHelperUserMusicData.getWritableDatabase();
                dbHelperUserMusicData.onCreate(db);

                //check if song exists
                if (song_ids.length == 1) {
                    String where = DbHelperUserMusicData.KEY_ID + "= '" + song_ids[0] + "'"
                            + " AND " + quotedCol + " != 0";
                    try (Cursor existsCursor = db.query(DbHelperUserMusicData.TABLE_NAME,
                            new String[]{quotedCol}, where, null, null, null, null)) {
                        if (existsCursor.getCount() > 0) {
                            hand.post(new Runnable() {
                                @Override
                                public void run() {
                                    Toast.makeText(context, context.getString(R.string.song_already_exists_in) + playlist_name, Toast.LENGTH_SHORT).show();
                                }
                            });
                            return;
                        }
                    }
                }

                String max = "MAX(" + quotedCol + ")";
                int maxValue = 0;
                try (Cursor cursor = db.query(DbHelperUserMusicData.TABLE_NAME, new String[]{max}, null, null, null, null, null)) {
                    if (cursor.moveToFirst()) {
                        maxValue = cursor.getInt(0);
                    }
                }

                for (long id : song_ids) {
                    ContentValues c = new ContentValues();
                    c.put(playlist_name, ++maxValue);
                    db.update(DbHelperUserMusicData.TABLE_NAME, c, DbHelperUserMusicData.KEY_ID + "= ?", new String[]{id + ""});
                }

                final String favPlayListName = playlist_name.replace("_", " ");
                final long actualPlaylistCount = queryDistinctTrackCount(db, quotedCol);

                if (playlist_name.equals(Constants.SYSTEM_PLAYLISTS.MY_FAV)) {
                    if (actualPlaylistCount >= 0L) {
                        ReviewPromptManager.getInstance(context).recordFavoritesCount(actualPlaylistCount);
                    }
                } else if (!playlist_name.equals(Constants.SYSTEM_PLAYLISTS.MOST_PLAYED)
                        && !playlist_name.equals(Constants.SYSTEM_PLAYLISTS.RECENTLY_ADDED)
                        && !playlist_name.equals(Constants.SYSTEM_PLAYLISTS.RECENTLY_PLAYED)) {
                    if (actualPlaylistCount >= 0L) {
                        ReviewPromptManager.getInstance(context).recordUserPlaylistTrackCount(actualPlaylistCount);
                    }
                }

                hand.post(new Runnable() {
                    @SuppressLint("ShowToast")
                    @Override
                    public void run() {
                        if (actualPlaylistCount >= 0L && listOfPlaylists.containsKey(favPlayListName)) {
                            listOfPlaylists.put(favPlayListName, actualPlaylistCount);
                        }

                        if (playlist_name.equals(Constants.SYSTEM_PLAYLISTS.MY_FAV)) {
                            return;
                        }

                        Toast toast;
                        toast = Toast.makeText(context, context.getString(R.string.songs_added_in) + playlist_name.replace("_", " "), Toast.LENGTH_SHORT);
                        toast.setGravity(Gravity.CENTER, 0, 0);
                        toast.show();
                    }
                });
            }
        });

    }

    public void addSongToFav(final long id) {
        final String playlist_name = DbHelperUserMusicData.KEY_FAV.replace(" ", "_");
        final String quotedCol = "\"" + playlist_name.replace("\"", "\"\"") + "\"";
        SQLiteDatabase db = dbHelperUserMusicData.getWritableDatabase();
        dbHelperUserMusicData.onCreate(db);

        String max = "MAX(" + quotedCol + ")";
        int maxValue = 0;
        try (Cursor cursor = db.query(DbHelperUserMusicData.TABLE_NAME, new String[]{max}, null, null, null, null, null)) {
            if (cursor.moveToFirst()) {
                maxValue = cursor.getInt(0);
            }
        }

        ContentValues c = new ContentValues();
        c.put(playlist_name, ++maxValue);
        db.update(DbHelperUserMusicData.TABLE_NAME, c, DbHelperUserMusicData.KEY_ID + "= ?", new String[]{id + ""});

        long actualFavCount = queryDistinctTrackCount(db, quotedCol);
        String favPlayListName = Constants.SYSTEM_PLAYLISTS.MY_FAV.replace("_", " ");
        if (actualFavCount >= 0L && listOfPlaylists.containsKey(favPlayListName)) {
            listOfPlaylists.put(favPlayListName, actualFavCount);
        }
        if (actualFavCount >= 0L) {
            ReviewPromptManager.getInstance(context).recordFavoritesCount(actualFavCount);
        }
    }

    private long queryDistinctTrackCount(SQLiteDatabase db, String quotedCol) {
        String sql = "SELECT COUNT(DISTINCT " + DbHelperUserMusicData.KEY_ID + ") FROM "
                + DbHelperUserMusicData.TABLE_NAME + " WHERE " + quotedCol + " != 0";
        try (Cursor countCursor = db.rawQuery(sql, null)) {
            if (countCursor.moveToFirst()) {
                return countCursor.getLong(0);
            }
        } catch (Exception e) {
            Log.w("PlaylistManager", "queryDistinctTrackCount failed for " + quotedCol, e);
        }
        return -1L;
    }

    public void RemoveSongFromPlaylistNew(String playlist_name, long id) {
        playlist_name = playlist_name.replace(" ", "_");
        {
            //user playlist
            //DbHelperUserMusicData dbHelperMusicData
            //      = new DbHelperUserMusicData(context);
            SQLiteDatabase db = dbHelperUserMusicData.getReadableDatabase();
            dbHelperUserMusicData.onCreate(db);
            try {
                String where = DbHelperUserMusicData.KEY_ID + "='" + id + "'";
                ContentValues c = new ContentValues();
                c.put(playlist_name, 0);
                db.update(DbHelperUserMusicData.TABLE_NAME, c, where, null);

                if (listOfPlaylists.containsKey(playlist_name.replace("_", " "))) {
                    listOfPlaylists.put(playlist_name.replace("_", " "),
                            listOfPlaylists.get(playlist_name.replace("_", " ")) - 1);
                }

                Toast.makeText(context, context.getString(R.string.removed_from_playlist), Toast.LENGTH_SHORT).show();
            } catch (Exception e) {
                Toast.makeText(context, context.getString(R.string.error_removing), Toast.LENGTH_SHORT).show();
            }
        }
    }

    public ArrayList<dataItem> GetPlaylist(String playlist_name) {
        Log.d("PlaylistManager", "GetPlaylist: " + playlist_name);
        playlist_name = playlist_name.replace(" ", "_");
        ArrayList<dataItem> trackList;
        switch (playlist_name) {
            case Constants.SYSTEM_PLAYLISTS.MOST_PLAYED:
                trackList = GetMostPlayed();
                break;

            case Constants.SYSTEM_PLAYLISTS.RECENTLY_PLAYED:
                trackList = GetRecentlyPlayed();
                break;

            case Constants.SYSTEM_PLAYLISTS.RECENTLY_ADDED:
                trackList = GetRecentlyAdded();
                break;

            case Constants.SYSTEM_PLAYLISTS.MY_FAV:
                trackList = GetFav();
                break;

            default:
                trackList = GetUserPlaylist(playlist_name);
                break;
        }
        return trackList;
    }

    public void AddToRecentlyPlayedAndUpdateCount(final long _id) {

        //thread for updating play numberOfTracks
        Executors.newSingleThreadExecutor().execute(new Runnable() {
            @Override
            public void run() {


                //DbHelperUserMusicData dbHelperUserMusicData = new DbHelperUserMusicData(context);
                SQLiteDatabase db = dbHelperUserMusicData.getWritableDatabase();
                dbHelperUserMusicData.onCreate(db);
                try {
                    String getCurrentCountQuery = "SELECT " + DbHelperUserMusicData.KEY_COUNT
                            + " FROM " + DbHelperUserMusicData.TABLE_NAME + " WHERE "
                            + DbHelperUserMusicData.KEY_ID + " = '" + _id + "'";
                    Cursor getCurrentCountCursor = db.rawQuery(getCurrentCountQuery, null);
                    getCurrentCountCursor.moveToFirst();
                    int currentCount = getCurrentCountCursor.getInt
                            (getCurrentCountCursor.getColumnIndex(DbHelperUserMusicData.KEY_COUNT));
                    getCurrentCountCursor.close();

                    ContentValues c = new ContentValues();
                    c.put(DbHelperUserMusicData.KEY_COUNT, currentCount + 1);

                    db.update(DbHelperUserMusicData.TABLE_NAME, c, DbHelperUserMusicData.KEY_ID + "= ?", new String[]{_id + ""});

                } catch (Exception e) {
                    Log.v("Serious", "Error" + e.getStackTrace().toString());
                }
            }
        });

        String recentPlayListName = Constants.SYSTEM_PLAYLISTS.RECENTLY_PLAYED.replace("_", " ");
        if (listOfPlaylists.containsKey(recentPlayListName)) {
            if (listOfPlaylists.get(recentPlayListName) < Constants.SYSTEM_PLAYLISTS.RECENTLY_PLAYED_MAX)
                listOfPlaylists.put(recentPlayListName, listOfPlaylists.get(recentPlayListName) + 1);
        }

        //thread for adding entry in recently played
        Executors.newSingleThreadExecutor().execute(new Runnable() {
            @Override
            public void run() {
                //DbHelperUserMusicData dbHelperUserMusicData = new DbHelperUserMusicData(context);
                SQLiteDatabase db = dbHelperUserMusicData.getWritableDatabase();
                dbHelperUserMusicData.onCreate(db);

                ContentValues c = new ContentValues();
                c.put(DbHelperUserMusicData.KEY_TIME_STAMP, System.currentTimeMillis());
                db.update(DbHelperUserMusicData.TABLE_NAME, c, DbHelperUserMusicData.KEY_ID + "= ?", new String[]{_id + ""});

            }
        });
    }

    public boolean isFavNew(long id) {

        boolean returnValue = false;

        //DbHelperUserMusicData dbHelperUserMusicData = new DbHelperUserMusicData(context);
        SQLiteDatabase db = dbHelperUserMusicData.getReadableDatabase();
        dbHelperUserMusicData.onCreate(db);

        String where = DbHelperUserMusicData.KEY_ID + "= '" + id + "'";
        Cursor cursor = db.query(DbHelperUserMusicData.TABLE_NAME
                , new String[]{DbHelperUserMusicData.KEY_FAV}, where, null, null, null
                , null, null);

        if (cursor.getCount() != 0) {
            cursor.moveToFirst();
            if (cursor.getInt(cursor.getColumnIndex(DbHelperUserMusicData.KEY_FAV)) > 0) {
                returnValue = true;
            }
        }
        cursor.close();
        return returnValue;
    }

    public void RemoveFromFavNew(final long id) {
        SQLiteDatabase db = dbHelperUserMusicData.getWritableDatabase();
        dbHelperUserMusicData.onCreate(db);

        ContentValues c = new ContentValues();
        c.put(DbHelperUserMusicData.KEY_FAV, 0);
        db.update(DbHelperUserMusicData.TABLE_NAME, c, DbHelperUserMusicData.KEY_ID + "= ?", new String[]{id + ""});

        String favPlayListName = Constants.SYSTEM_PLAYLISTS.MY_FAV.replace("_", " ");
        if (listOfPlaylists.containsKey(favPlayListName)) {
            listOfPlaylists.put(favPlayListName, listOfPlaylists.get(favPlayListName) - 1);
        }
    }

    public void StoreLastPlayingQueueNew(final ArrayList<Long> tracklist) {
        StoreLastPlayingQueueNew(tracklist, false);
    }

    public void StoreLastPlayingQueueNew(final ArrayList<Long> tracklist, final boolean waitForCompletion) {
        if (tracklist == null || tracklist.isEmpty()) {
            return;
        }

        final LinkedHashSet<Long> validIds = new LinkedHashSet<>();
        for (Long id : tracklist) {
            if (id != null && id >= 0) {
                validIds.add(id);
            }
        }
        if (validIds.isEmpty()) {
            return;
        }

        final Future<?> futureToWait;
        synchronized (queueSaveLock) {
            boolean hasInFlight = latestQueueSaveFuture != null && !latestQueueSaveFuture.isDone();
            if (!hasInFlight && validIds.equals(lastCommittedQueueIds)) {
                return;
            }
            if (hasInFlight && validIds.equals(inFlightQueueIds)) {
                futureToWait = latestQueueSaveFuture;
            } else {
                final long generation = queueSaveGeneration.incrementAndGet();
                inFlightQueueIds = validIds;
                latestQueueSaveFuture = queueSaveExecutor.submit(new Runnable() {
                    @Override
                    public void run() {
                        if (!waitForCompletion && generation != queueSaveGeneration.get()) {
                            return;
                        }
                        storeLastPlayingQueueSync(validIds);
                    }
                });
                futureToWait = latestQueueSaveFuture;
            }
        }

        if (waitForCompletion && futureToWait != null) {
            try {
                futureToWait.get(1000, TimeUnit.MILLISECONDS);
            } catch (InterruptedException e) {
                Thread.currentThread().interrupt();
            } catch (Exception e) {
                Log.w("PlaylistManager", "StoreLastPlayingQueueNew: flush wait failed", e);
            }
        }
    }

    private void storeLastPlayingQueueSync(final Set<Long> validIds) {
        synchronized (queueSaveLock) {
            if (validIds.equals(lastCommittedQueueIds)) {
                return;
            }
        }
        try {
            SQLiteDatabase db = dbHelperUserMusicData.getWritableDatabase();
            dbHelperUserMusicData.onCreate(db);

            boolean committed = false;
            db.beginTransaction();
            try {
                //clear column first
                ContentValues c = new ContentValues();
                c.put(DbHelperUserMusicData.KEY_LAST_PLAYING_QUEUE, 0);
                db.update(DbHelperUserMusicData.TABLE_NAME, c, null, null);

                ContentValues updateValues = new ContentValues();
                updateValues.put(DbHelperUserMusicData.KEY_LAST_PLAYING_QUEUE, 1);
                for (Long id : validIds) {
                    int updated = db.update(DbHelperUserMusicData.TABLE_NAME, updateValues,
                            DbHelperUserMusicData.KEY_ID + "= ?", new String[]{String.valueOf(id)});
                    if (updated == 0) {
                        String title = MusicLibrary.getInstance().getTrackMap().get(id);
                        ContentValues insertValues = new ContentValues();
                        insertValues.put(DbHelperUserMusicData.KEY_TITLE, title != null ? title : "");
                        insertValues.put(DbHelperUserMusicData.KEY_ID, id);
                        insertValues.put(DbHelperUserMusicData.KEY_COUNT, 0);
                        insertValues.put(DbHelperUserMusicData.KEY_FAV, 0);
                        insertValues.put(DbHelperUserMusicData.KEY_TIME_STAMP, 0);
                        insertValues.put(DbHelperUserMusicData.KEY_LAST_PLAYING_QUEUE, 1);
                        db.insert(DbHelperUserMusicData.TABLE_NAME, null, insertValues);
                    }
                }
                db.setTransactionSuccessful();
                committed = true;
            } catch (Exception e) {
                Log.w("PlaylistManager", "storeLastPlayingQueueSync: error storing queue", e);
            } finally {
                db.endTransaction();
            }
            if (committed) {
                synchronized (queueSaveLock) {
                    lastCommittedQueueIds = validIds;
                }
            }
        } catch (Exception e) {
            Log.w("PlaylistManager", "storeLastPlayingQueueSync: failed to persist last playing queue", e);
        }
    }

    public ArrayList<Long> RestoreLastPlayingQueueNew() {
        Future<?> pendingFuture;
        synchronized (queueSaveLock) {
            pendingFuture = latestQueueSaveFuture;
        }
        if (pendingFuture != null && !pendingFuture.isDone()) {
            try {
                pendingFuture.get(500, TimeUnit.MILLISECONDS);
            } catch (InterruptedException e) {
                Thread.currentThread().interrupt();
            } catch (Exception e) {
                Log.w("PlaylistManager", "RestoreLastPlayingQueueNew: failed waiting for pending queue save", e);
            }
        }

//        DbHelperUserMusicData dbHelperUserMusicData = new DbHelperUserMusicData(context);
        SQLiteDatabase db = dbHelperUserMusicData.getReadableDatabase();
        dbHelperUserMusicData.onCreate(db);

        String where = DbHelperUserMusicData.KEY_LAST_PLAYING_QUEUE + " = 1";
        Cursor c = db.query(DbHelperUserMusicData.TABLE_NAME, new String[]{DbHelperUserMusicData.KEY_ID}
                , where, null
                , null, null, null);
        ArrayList<Long> tracklist = new ArrayList<>();
        while (c.moveToNext()) {
            long id;
            try {
                id = Long.valueOf(c.getString(0));
            } catch (Exception e) {
                continue;
            }

            tracklist.add(id);
        }
        c.close();
        Log.d("PlaylistManager", "RestoreLastPlayingQueue: restored queue count : " + tracklist.size());
        return tracklist;
    }

    public boolean ClearPlaylist(String playlist_name) {

        if (listOfPlaylists.containsKey(playlist_name)) {
            listOfPlaylists.put(playlist_name, 0L);
        }

        playlist_name = playlist_name.replace(" ", "_");

        switch (playlist_name) {
            case Constants.SYSTEM_PLAYLISTS.MOST_PLAYED:
                playlist_name = DbHelperUserMusicData.KEY_COUNT;
                break;

            case Constants.SYSTEM_PLAYLISTS.RECENTLY_PLAYED:
                playlist_name = DbHelperUserMusicData.KEY_TIME_STAMP;
                break;

            case Constants.SYSTEM_PLAYLISTS.RECENTLY_ADDED:
                return false;

            default:
                break;
        }

        SQLiteDatabase db = dbHelperUserMusicData.getWritableDatabase();
        dbHelperUserMusicData.onCreate(db);

        String query = "UPDATE `" + DbHelperUserMusicData.TABLE_NAME + "` SET `" + playlist_name + "` = '0'";
        try {
            db.execSQL(query);
        } catch (Exception e) {
            Log.d("PlaylistManager", "ClearPlaylist: error");
            return false;
        }
        return true;
    }

    public long getTrackCountFromCache(String playlist_name) {

        if (listOfPlaylists.containsKey(playlist_name)) {
            return listOfPlaylists.get(playlist_name);
        } else {
            return 0;
        }
    }

    public static final class UserPlaylistPreview {
        public final long totalDurationMs;
        public final ArrayList<Long> collageAlbumIds;

        public UserPlaylistPreview(long totalDurationMs, ArrayList<Long> collageAlbumIds) {
            this.totalDurationMs = totalDurationMs;
            this.collageAlbumIds = collageAlbumIds;
        }
    }

    public UserPlaylistPreview getUserPlaylistPreview(String playlistName) {
        ArrayList<Long> albumIds = new ArrayList<>();
        LinkedHashSet<Long> uniqueAlbumIds = new LinkedHashSet<>();
        long totalDurationMs = 0L;
        try {
            ArrayList<dataItem> tracks = GetPlaylist(playlistName);
            if (tracks != null) {
                for (dataItem item : tracks) {
                    if (item == null) {
                        continue;
                    }
                    if (item.duration != null && !item.duration.isEmpty()) {
                        try {
                            totalDurationMs += Long.parseLong(item.duration);
                        } catch (NumberFormatException ignored) {
                        }
                    }
                    if (item.album_id > 0 && uniqueAlbumIds.size() < 4) {
                        uniqueAlbumIds.add(item.album_id);
                    }
                }
            }
        } catch (Exception ignored) {
        }
        albumIds.addAll(uniqueAlbumIds);
        return new UserPlaylistPreview(totalDurationMs, albumIds);
    }

    //private methods
    private ArrayList<dataItem> GetFav() {

        //DbHelperUserMusicData dbHelperUserMusicData = new DbHelperUserMusicData(context);
        SQLiteDatabase db = dbHelperUserMusicData.getReadableDatabase();
        dbHelperUserMusicData.onCreate(db);

        String where = DbHelperUserMusicData.KEY_FAV + " != 0";

        Cursor c = db.query(DbHelperUserMusicData.TABLE_NAME, new String[]{DbHelperUserMusicData.KEY_ID}
                , where, null
                , null, null, DbHelperUserMusicData.KEY_FAV);
        ArrayList<dataItem> tracklist = new ArrayList<>();
        while (c.moveToNext()) {
            for (dataItem d : MusicLibrary.getInstance().getDataItemsForTracks().values()) {
                if (d.id == c.getLong(0)) {
                    tracklist.add(d);
                    break;
                }
            }
        }
        c.close();
        return tracklist;
    }

    private ArrayList<dataItem> GetRecentlyPlayed() {
        // DbHelperUserMusicData dbHelperUserMusicData = new DbHelperUserMusicData(context);
        SQLiteDatabase db = dbHelperUserMusicData.getReadableDatabase();
        dbHelperUserMusicData.onCreate(db);

        ArrayList<dataItem> tracklist = new ArrayList<>();
        String where = DbHelperUserMusicData.KEY_TIME_STAMP + " > 0 ";
        Cursor cursor = db.query(DbHelperUserMusicData.TABLE_NAME, new String[]{DbHelperUserMusicData.KEY_ID}
                , where, null, null, null, DbHelperUserMusicData.KEY_TIME_STAMP + " DESC", "" + Constants.SYSTEM_PLAYLISTS.RECENTLY_PLAYED_MAX);

        while (cursor.moveToNext()) {
            for (dataItem d : MusicLibrary.getInstance().getDataItemsForTracks().values()) {
                if (d.id == cursor.getLong(0)) {
                    tracklist.add(d);
                    break;
                }
            }
        }
        cursor.close();

        return tracklist;
    }

    private ArrayList<dataItem> GetRecentlyAdded() {
        HashMap<String, Long> pathToId = new HashMap<>();
        ArrayList<File> musicFiles = new ArrayList<>();
        for (dataItem item : MusicLibrary.getInstance().getDataItemsForTracks().values()) {
            File f;
            //for console error log
            try {
                f = new File(item.file_path);
            } catch (Exception e) {
                continue;
            }
            musicFiles.add(f);
            pathToId.put(item.file_path, item.id);
        }

        Collections.sort(musicFiles, new Comparator() {
            public int compare(Object o1, Object o2) {

                if (((File) o1).lastModified() > ((File) o2).lastModified()) {
                    return -1;
                } else if (((File) o1).lastModified() < ((File) o2).lastModified()) {
                    return +1;
                } else {
                    return 0;
                }
            }
        });

        ArrayList<dataItem> tracklist = new ArrayList<>();

        int lessThanCount = musicFiles.size() > 50 ? 50 : musicFiles.size();

        for (int i = 0; i < lessThanCount; i++) {
            for (dataItem d : MusicLibrary.getInstance().getDataItemsForTracks().values()) {
                if (d.id == pathToId.get(musicFiles.get(i).getAbsolutePath())) {
                    tracklist.add(d);
                    break;
                }
            }
        }
        return tracklist;
    }

    private ArrayList<dataItem> GetUserPlaylist(String playlist_name) {

        playlist_name = "\"" + playlist_name + "\"";

        //DbHelperUserMusicData dbHelperUserMusicData = new DbHelperUserMusicData(context);
        SQLiteDatabase db = dbHelperUserMusicData.getReadableDatabase();
        dbHelperUserMusicData.onCreate(db);

        String where = playlist_name + " != 0";

        Cursor c = db.query(DbHelperUserMusicData.TABLE_NAME, new String[]{DbHelperUserMusicData.KEY_ID}
                , where, null
                , null, null, playlist_name);
        ArrayList<dataItem> tracklist = new ArrayList<>();

        while (c.moveToNext()) {
            for (dataItem d : MusicLibrary.getInstance().getDataItemsForTracks().values()) {
                if (d.id == c.getLong(0)) {
                    tracklist.add(d);
                    break;
                }
            }
        }
        c.close();
        return tracklist;
    }

    private ArrayList<dataItem> GetMostPlayed() {
        //   DbHelperUserMusicData dbHelperUserMusicData = new DbHelperUserMusicData(context);
        SQLiteDatabase db = dbHelperUserMusicData.getReadableDatabase();
        dbHelperUserMusicData.onCreate(db);

        ArrayList<dataItem> tracklist = new ArrayList<>();
        String where = DbHelperUserMusicData.KEY_COUNT + " > 0 ";

        Cursor cursor = db.query(DbHelperUserMusicData.TABLE_NAME, new String[]{DbHelperUserMusicData.KEY_ID}
                , where, null, null, null, DbHelperUserMusicData.KEY_COUNT + " DESC", "" + Constants.SYSTEM_PLAYLISTS.MOST_PLAYED_MAX);

        while (cursor.moveToNext()) {
            for (dataItem d : MusicLibrary.getInstance().getDataItemsForTracks().values()) {
                if (d.id == cursor.getLong(0)) {
                    tracklist.add(d);
                    break;
                }
            }
        }

        cursor.close();
        return tracklist;
    }

    //get track count for playlist from db
    private long getTrackCount(String playlist_name) {
        playlist_name = playlist_name.replace(" ", "_");

        //DbHelperUserMusicData dbHelperUserMusicData = new DbHelperUserMusicData(context);
        SQLiteDatabase db = dbHelperUserMusicData.getReadableDatabase();
        dbHelperUserMusicData.onCreate(db);

        if (playlist_name.equals(Constants.SYSTEM_PLAYLISTS.MOST_PLAYED)) {
            String where = DbHelperUserMusicData.KEY_COUNT + " > 0 ";

            Cursor cursor = db.query(DbHelperUserMusicData.TABLE_NAME, new String[]{DbHelperUserMusicData.KEY_ID}
                    , where, null, null, null, DbHelperUserMusicData.KEY_COUNT + " DESC", "" + Constants.SYSTEM_PLAYLISTS.MOST_PLAYED_MAX);
            int count = cursor.getCount();
            cursor.close();
            return count;
        }

        if (playlist_name.equals(Constants.SYSTEM_PLAYLISTS.RECENTLY_PLAYED)) {
            String where = DbHelperUserMusicData.KEY_TIME_STAMP + " > 0 ";
            Cursor cursor = db.query(DbHelperUserMusicData.TABLE_NAME, new String[]{DbHelperUserMusicData.KEY_ID}
                    , where, null, null, null, DbHelperUserMusicData.KEY_TIME_STAMP + " DESC", "" + Constants.SYSTEM_PLAYLISTS.RECENTLY_PLAYED_MAX);

            int count = cursor.getCount();
            cursor.close();
            return count;
        }

        if (playlist_name.equals(Constants.SYSTEM_PLAYLISTS.RECENTLY_ADDED)) {
            return 50;  //very ugly
        }

        playlist_name = "\"" + playlist_name + "\"";

        String where = playlist_name + " != 0";
        long count = DatabaseUtils.queryNumEntries(db, DbHelperUserMusicData.TABLE_NAME, where);

        Log.d("PlaylistManager", "getTrackCount: " + playlist_name + " : " + count);
        return count;
    }
}



