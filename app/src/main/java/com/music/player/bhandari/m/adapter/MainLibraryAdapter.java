package com.music.player.bhandari.m.adapter;

import android.app.Activity;
import android.content.Context;
import android.content.Intent;
import android.content.res.ColorStateList;
import android.graphics.Color;
import android.graphics.drawable.Drawable;
import android.graphics.drawable.GradientDrawable;
import android.graphics.drawable.RippleDrawable;
import android.net.Uri;
import android.os.Handler;
import android.os.Looper;
import android.os.SystemClock;

import androidx.annotation.NonNull;
import androidx.annotation.VisibleForTesting;

import com.google.android.material.snackbar.Snackbar;

import androidx.core.content.ContextCompat;
import androidx.core.content.FileProvider;
import androidx.appcompat.app.AlertDialog;
import androidx.recyclerview.widget.RecyclerView;

import android.util.Log;
import android.util.TypedValue;
import android.view.LayoutInflater;
import android.view.MenuInflater;
import android.view.MenuItem;
import android.view.View;
import android.view.ViewGroup;
import android.widget.ImageView;
import android.widget.LinearLayout;
import android.widget.PopupMenu;
import android.widget.TextView;

import com.afollestad.materialdialogs.DialogAction;
import com.afollestad.materialdialogs.MaterialDialog;
import com.bumptech.glide.Glide;
import com.bumptech.glide.load.engine.DiskCacheStrategy;
import com.bumptech.glide.load.resource.drawable.GlideDrawable;
import com.bumptech.glide.request.RequestListener;
import com.bumptech.glide.request.target.Target;
import com.bumptech.glide.signature.StringSignature;
import com.music.player.bhandari.m.R;
import com.music.player.bhandari.m.UIElementHelper.BubbleTextGetter;
import com.music.player.bhandari.m.UIElementHelper.ColorHelper;
import com.music.player.bhandari.m.UIElementHelper.MyDialogBuilder;
import com.music.player.bhandari.m.UIElementHelper.TypeFaceHelper;
import com.music.player.bhandari.m.activity.ActivitySecondaryLibrary;
import com.music.player.bhandari.m.activity.ActivityTagEditor;
import com.music.player.bhandari.m.activity.FragmentLibrary;
import com.music.player.bhandari.m.model.Constants;
import com.music.player.bhandari.m.model.TrackItem;
import com.music.player.bhandari.m.model.dataItem;
import com.music.player.bhandari.m.model.MusicLibrary;
import com.music.player.bhandari.m.qlyrics.LyricsAndArtistInfo.ArtistInfo.ArtistInfo;
import com.music.player.bhandari.m.qlyrics.LyricsAndArtistInfo.offlineStorage.OfflineStorageArtistBio;
import com.music.player.bhandari.m.qlyrics.LyricsAndArtistInfo.tasks.DownloadArtInfoThread;
import com.music.player.bhandari.m.service.PlayerService;
import com.music.player.bhandari.m.MyApp;
import com.music.player.bhandari.m.utils.UtilityFun;
import com.simplecityapps.recyclerview_fastscroll.views.FastScrollRecyclerView;

import java.io.File;
import java.util.ArrayDeque;
import java.util.ArrayList;
import java.util.Collections;
import java.util.Comparator;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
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
 * Congrats you are reading worst piece of code I have ever written
 */

public class MainLibraryAdapter extends RecyclerView.Adapter<MainLibraryAdapter.MyViewHolder>
        implements PopupMenu.OnMenuItemClickListener, FastScrollRecyclerView.SectionedAdapter, BubbleTextGetter {

    private Context context;
    private LayoutInflater inflater;
    private FragmentLibrary fl;
    private PopupMenu popup;
    private ArrayList<Long> id_list = new ArrayList<>();
    private PlayerService playerService;
    private int position;
    private ArrayList<dataItem> dataItems = new ArrayList<>();
    private ArrayList<dataItem> filteredDataItems = new ArrayList<>();

    private long mLastClickTime;

    private Drawable batmanDrawable;
    private View viewParent;

    private static final long ARTIST_IMAGE_FETCH_DELAY_MS = 1200L;
    private static final int MAX_PENDING_ARTIST_FETCH_QUEUE = 25;

    @VisibleForTesting
    public interface ArtistInfoFetcher {
        ArtistInfo fetch(String filteredArtist, TrackItem trackItem);
    }

    @VisibleForTesting
    public interface OfflineArtistBioLookup {
        ArtistInfo lookup(TrackItem trackItem);
    }

    private static final class ArtistFetchRequest {
        final String artistName;
        final String trimmedArtist;
        final long artistId;

        ArtistFetchRequest(String artistName, String trimmedArtist, long artistId) {
            this.artistName = artistName;
            this.trimmedArtist = trimmedArtist;
            this.artistId = artistId;
        }
    }

    private final Object artistQueueLock = new Object();
    private ArrayDeque<ArtistFetchRequest> pendingArtistQueue;
    private Set<String> queuedArtists;
    private Set<String> visibleArtists;
    private Set<String> attemptedArtists;
    private String inFlightArtist;
    private Thread artistImageWorkerThread;
    private final Handler mainHandler = new Handler(Looper.getMainLooper());
    private volatile boolean isCleared = false;
    private volatile boolean isPaused = true;
    private volatile long artistImageFetchDelayMs = ARTIST_IMAGE_FETCH_DELAY_MS;
    private volatile ArtistInfoFetcher artistInfoFetcher = DownloadArtInfoThread::fetchArtistInfoSync;
    private volatile OfflineArtistBioLookup offlineArtistBioLookup = OfflineStorageArtistBio::getArtistBioFromTrackItem;

    public MainLibraryAdapter(final FragmentLibrary fl, final Context context, ArrayList<dataItem> data) {
        this.context = context;
        inflater = LayoutInflater.from(context);
        this.fl = fl;
        this.dataItems = data;
        filteredDataItems.addAll(dataItems);
        playerService = MyApp.getService();
        int defaultAlbumArtSetting = MyApp.getPref().getInt(context.getString(R.string.pref_default_album_art), 0);
        switch (defaultAlbumArtSetting) {
            case 0:
                batmanDrawable = ContextCompat.getDrawable(context, R.drawable.ic_batman_1);
                break;

            case 1:
                batmanDrawable = UtilityFun.getDefaultAlbumArtDrawable();
                break;
        }
        if (fl != null && fl.getStatus() == Constants.FRAGMENT_STATUS.ARTIST_FRAGMENT) {
            pendingArtistQueue = new ArrayDeque<>();
            queuedArtists = new HashSet<>();
            visibleArtists = new HashSet<>();
            attemptedArtists = new HashSet<>();
        }
        setHasStableIds(true);
    }

    @VisibleForTesting
    public void setArtistFetchDependenciesForTesting(
            ArtistInfoFetcher fetcher,
            OfflineArtistBioLookup offlineLookup,
            long fetchDelayMs) {
        if (fetcher != null) {
            this.artistInfoFetcher = fetcher;
        }
        if (offlineLookup != null) {
            this.offlineArtistBioLookup = offlineLookup;
        }
        this.artistImageFetchDelayMs = Math.max(0L, fetchDelayMs);
    }

    public void filter(String searchQuery) {
        clearPendingArtistFetches();
        if (!searchQuery.equals("")) {
            filteredDataItems.clear();
            switch (fl.getStatus()) {
                case Constants.FRAGMENT_STATUS.ALBUM_FRAGMENT:
                    for (dataItem d : dataItems) {
                        if (d.title.toLowerCase().contains(searchQuery)) {
                            filteredDataItems.add(d);
                        }
                    }
                    break;

                case Constants.FRAGMENT_STATUS.ARTIST_FRAGMENT:
                    for (dataItem d : dataItems) {
                        if (d.title.toLowerCase().contains(searchQuery)) {
                            filteredDataItems.add(d);
                        }
                    }
                    break;

                case Constants.FRAGMENT_STATUS.GENRE_FRAGMENT:
                    for (dataItem d : dataItems) {
                        if (d.title.toLowerCase().contains(searchQuery)) {
                            filteredDataItems.add(d);
                        }
                    }
                    break;

                case Constants.FRAGMENT_STATUS.TITLE_FRAGMENT:
                    for (dataItem d : dataItems) {
                        if (d.title.toLowerCase().contains(searchQuery)
                                || d.artist_name.toLowerCase().contains(searchQuery)
                                || d.albumName.toLowerCase().contains(searchQuery)) {
                            filteredDataItems.add(d);
                        }
                    }
                    break;
            }
        } else {
            filteredDataItems.clear();
            filteredDataItems.addAll(dataItems);
        }
        notifyDataSetChanged();
    }

    private static final int VIEW_TYPE_ARTIST_GRID = -101;
    private static final int VIEW_TYPE_GENRE_TILE = -102;

    private static final int[] GENRE_TILE_WASH_ALPHAS = new int[]{61, 36, 41, 56, 51, 38};
    private static final int GENRE_TILE_DARK_BASE = 0xB8121216;

    private Drawable createGenreTileBackground(int index) {
        int accent = ColorHelper.getThemeAccentColor();
        int washAlpha = GENRE_TILE_WASH_ALPHAS[Math.abs(index) % GENRE_TILE_WASH_ALPHAS.length];
        int startColor = Color.argb(washAlpha, Color.red(accent), Color.green(accent), Color.blue(accent));
        int strokeColor = Color.argb(72, Color.red(accent), Color.green(accent), Color.blue(accent));

        float radiusPx = TypedValue.applyDimension(
                TypedValue.COMPLEX_UNIT_DIP, 16f, context.getResources().getDisplayMetrics());
        int strokePx = Math.max(1, Math.round(TypedValue.applyDimension(
                TypedValue.COMPLEX_UNIT_DIP, 1f, context.getResources().getDisplayMetrics())));

        GradientDrawable gradient = new GradientDrawable(
                GradientDrawable.Orientation.TL_BR,
                new int[]{startColor, GENRE_TILE_DARK_BASE});
        gradient.setCornerRadius(radiusPx);
        gradient.setStroke(strokePx, strokeColor);

        GradientDrawable mask = new GradientDrawable();
        mask.setShape(GradientDrawable.RECTANGLE);
        mask.setColor(Color.WHITE);
        mask.setCornerRadius(radiusPx);

        return new RippleDrawable(ColorStateList.valueOf(0x33FFFFFF), gradient, mask);
    }

    @NonNull
    @Override
    public MyViewHolder onCreateViewHolder(@NonNull final ViewGroup parent, int viewType) {
        viewParent = parent;
        int status = fl != null ? fl.getStatus() : Constants.FRAGMENT_STATUS.TITLE_FRAGMENT;
        if (status == Constants.FRAGMENT_STATUS.ARTIST_FRAGMENT) {
            final View parentView = inflater.inflate(R.layout.item_artist_grid, parent, false);
            int color = ColorHelper.getPrimaryTextColor();
            int subColor = ColorHelper.getSecondaryTextColor();
            ((TextView) parentView.findViewById(R.id.header)).setTextColor(color);
            ((TextView) parentView.findViewById(R.id.secondaryHeader)).setTextColor(subColor);
            ((ImageView) parentView.findViewById(R.id.menuPopup)).setColorFilter(color);

            View ringView = parentView.findViewById(R.id.album_art_wrapper);
            if (ringView != null && ringView.getBackground() instanceof GradientDrawable) {
                GradientDrawable ring = (GradientDrawable) ringView.getBackground().mutate();
                int strokePx = Math.max(2, Math.round(TypedValue.applyDimension(
                        TypedValue.COMPLEX_UNIT_DIP, 2f, context.getResources().getDisplayMetrics())));
                ring.setStroke(strokePx, ColorHelper.getArtistAvatarRingColor());
            }
            return new MainLibraryAdapter.MyViewHolder(parentView);
        }

        if (status == Constants.FRAGMENT_STATUS.GENRE_FRAGMENT) {
            final View parentView = inflater.inflate(R.layout.item_genre_tile, parent, false);
            int accent = ColorHelper.getThemeAccentColor();
            int primaryColor = ColorHelper.getPrimaryTextColor();
            ((TextView) parentView.findViewById(R.id.header)).setTextColor(primaryColor);
            ((TextView) parentView.findViewById(R.id.secondaryHeader)).setTextColor(0xB8FFFFFF);
            ((TextView) parentView.findViewById(R.id.genreArtistCount)).setTextColor(0x94FFFFFF);
            ((TextView) parentView.findViewById(R.id.genreWatermark)).setTextColor(
                    Color.argb(66, Color.red(accent), Color.green(accent), Color.blue(accent)));
            ((ImageView) parentView.findViewById(R.id.menuPopup)).setColorFilter(primaryColor);
            return new MainLibraryAdapter.MyViewHolder(parentView);
        }

        final View parentView = inflater.inflate(R.layout.fragment_library_item, parent, false);
        int color = ColorHelper.getPrimaryTextColor();
        int subColor = ColorHelper.getSecondaryTextColor();
        ((TextView) (parentView.findViewById(R.id.header))).setTextColor(color);
        ((TextView) (parentView.findViewById(R.id.secondaryHeader))).setTextColor(subColor);
        ((TextView) (parentView.findViewById(R.id.count))).setTextColor(subColor);
        ((ImageView) (parentView.findViewById(R.id.menuPopup))).setColorFilter(color);

        return new MainLibraryAdapter.MyViewHolder(parentView);
    }

    @Override
    public void onBindViewHolder(final MyViewHolder holder, int position) {

        final dataItem currentItem = filteredDataItems.get(position);
        String resolvedUrl = MusicLibrary.getInstance().getArtistUrls().get(currentItem.artist_name);
        if ((resolvedUrl == null || resolvedUrl.isEmpty()) && currentItem.artist_name != null) {
            resolvedUrl = MusicLibrary.getInstance().getArtistUrls().get(currentItem.artist_name.trim());
        }
        final String url = resolvedUrl;
        switch (fl.getStatus()) {
            case Constants.FRAGMENT_STATUS.TITLE_FRAGMENT:
                Glide
                        .with(context)
                        .load(MusicLibrary.getInstance().getAlbumArtUri(currentItem.album_id))
                        .listener(new RequestListener<Uri, GlideDrawable>() {
                            @Override
                            public boolean onException(Exception e, Uri model, Target<GlideDrawable> target, boolean isFirstResource) {
                                //Log.d("AlbumLibraryAdapter", "onException: ");
                                if (UtilityFun.isConnectedToInternet() &&
                                        !MyApp.getPref().getBoolean(context.getString(R.string.pref_data_saver), false)) {
                                    Glide
                                            .with(context)
                                            .load(url)
                                            .centerCrop()
                                            .crossFade(500)
                                            .diskCacheStrategy(DiskCacheStrategy.ALL)
                                            .override(100, 100)
                                            .placeholder(batmanDrawable)
                                            .into(holder.image);
                                    return true;
                                }
                                return false;
                            }

                            @Override
                            public boolean onResourceReady(GlideDrawable resource, Uri model, Target<GlideDrawable> target, boolean isFromMemoryCache, boolean isFirstResource) {
                                return false;
                            }
                        })
                        .placeholder(batmanDrawable)
                        .crossFade()
                        .signature(new StringSignature(String.valueOf(System.currentTimeMillis())))
                        .override(100, 100)
                        .into(holder.image);

                holder.title.setText(currentItem.title);
                holder.count.setText(UtilityFun.msToString(Integer.parseInt(currentItem.duration)));
                String secText = currentItem.artist_name + " | " + currentItem.albumName;
                holder.secondary.setText(secText);
                break;

            case Constants.FRAGMENT_STATUS.ALBUM_FRAGMENT:
                Glide.with(context)
                        .load(MusicLibrary.getInstance().getAlbumArtUri(currentItem.album_id))
                        .placeholder(batmanDrawable)
                        .into(holder.image);
                holder.title.setText(currentItem.albumName);
                int trackCount = currentItem.numberOfTracks;
                String trackCoun;
                if (trackCount > 1)
                    trackCoun = trackCount + context.getString(R.string.tracks);
                else
                    trackCoun = trackCount + context.getString(R.string.track);
                StringBuilder albumSecondaryString = new StringBuilder()
                        .append(currentItem.artist_name)
                        .append(" | ")
                        .append(trackCoun);
                holder.secondary.setText(albumSecondaryString);
                break;

            case Constants.FRAGMENT_STATUS.ARTIST_FRAGMENT:
                final String artistName = currentItem.artist_name;
                holder.title.setText(artistName);
                int tracksCount = currentItem.numberOfTracks;
                int albumCount = currentItem.numberOfAlbums;
                String tracksLabel = tracksCount == 1
                        ? context.getString(R.string.count_track_single, tracksCount)
                        : context.getString(R.string.count_tracks_plural, tracksCount);
                String albumsLabel = albumCount == 1
                        ? context.getString(R.string.count_album_single, albumCount)
                        : context.getString(R.string.count_albums_plural, albumCount);
                holder.secondary.setText(context.getString(R.string.artist_track_album_subtitle, tracksLabel, albumsLabel));
                if (!MyApp.getPref().getBoolean(context.getString(R.string.pref_data_saver), false)) {
                    Log.d("MainLibraryAdapter", "onBindViewHolder: " + artistName + ":" + url);
                    if (url != null && !url.isEmpty()) {
                        Glide
                                .with(context)
                                .load(url)
                                .centerCrop()
                                .placeholder(R.drawable.person_blue)
                                .crossFade()
                                .diskCacheStrategy(DiskCacheStrategy.ALL)
                                .override(256, 256)
                                .into(holder.image);
                    } else {
                        Glide.clear(holder.image);
                        holder.image.setImageResource(R.drawable.person_blue);
                    }
                } else {
                    Glide.clear(holder.image);
                    holder.image.setImageResource(R.drawable.person_blue);
                }
                break;

            case Constants.FRAGMENT_STATUS.GENRE_FRAGMENT:
                holder.itemView.setBackground(createGenreTileBackground(position));
                String genreTitle = currentItem.title != null ? currentItem.title.trim() : "";
                holder.title.setText(genreTitle);
                int genreTracks = currentItem.numberOfTracks;
                int genreArtists = currentItem.numberOfArtists;
                holder.secondary.setText(genreTracks == 1
                        ? context.getString(R.string.count_track_single, genreTracks)
                        : context.getString(R.string.count_tracks_plural, genreTracks));
                if (holder.genreArtistCount != null) {
                    holder.genreArtistCount.setText(genreArtists == 1
                            ? context.getString(R.string.count_artist_single, genreArtists)
                            : context.getString(R.string.count_artists_plural, genreArtists));
                }
                if (holder.genreWatermark != null) {
                    holder.genreWatermark.setText(genreTitle.isEmpty()
                            ? ""
                            : genreTitle.substring(0, 1).toUpperCase());
                }
                break;
        }
    }

    public void syncVisibleArtistFetches(@NonNull List<Integer> visiblePositions) {
        if (isCleared || pendingArtistQueue == null || queuedArtists == null
                || visibleArtists == null || attemptedArtists == null) {
            return;
        }
        if (isPaused
                || MyApp.getPref().getBoolean(context.getString(R.string.pref_data_saver), false)
                || !UtilityFun.isConnectedToInternet()) {
            clearPendingArtistFetches();
            return;
        }

        Map<String, String> artistUrls = MusicLibrary.getInstance().getArtistUrls();
        Set<String> newVisibleArtists = new HashSet<>();
        List<ArtistFetchRequest> orderedRequests = new ArrayList<>();
        Set<String> seenRequests = new HashSet<>();

        for (int pos : visiblePositions) {
            if (pos < 0 || pos >= filteredDataItems.size()) {
                continue;
            }
            dataItem item = filteredDataItems.get(pos);
            if (item == null || item.artist_name == null) {
                continue;
            }
            String trimmedArtist = item.artist_name.trim();
            if (trimmedArtist.isEmpty()
                    || trimmedArtist.equalsIgnoreCase("<unknown>")
                    || trimmedArtist.equalsIgnoreCase("[unknown]")) {
                continue;
            }
            newVisibleArtists.add(trimmedArtist);

            String cachedUrl = artistUrls.get(item.artist_name);
            if (cachedUrl == null || cachedUrl.isEmpty()) {
                cachedUrl = artistUrls.get(trimmedArtist);
            }
            if (cachedUrl != null && !cachedUrl.isEmpty()) {
                continue;
            }
            if (seenRequests.add(trimmedArtist)) {
                orderedRequests.add(new ArtistFetchRequest(item.artist_name, trimmedArtist, item.artist_id));
            }
        }

        synchronized (artistQueueLock) {
            if (isCleared || isPaused) {
                pendingArtistQueue.clear();
                queuedArtists.clear();
                visibleArtists.clear();
                return;
            }
            visibleArtists.clear();
            visibleArtists.addAll(newVisibleArtists);
            pendingArtistQueue.clear();
            queuedArtists.clear();

            for (ArtistFetchRequest request : orderedRequests) {
                if (pendingArtistQueue.size() >= MAX_PENDING_ARTIST_FETCH_QUEUE) {
                    break;
                }
                if (attemptedArtists.contains(request.trimmedArtist)
                        || request.trimmedArtist.equals(inFlightArtist)) {
                    continue;
                }
                if (queuedArtists.add(request.trimmedArtist)) {
                    pendingArtistQueue.addLast(request);
                }
            }

            if (!pendingArtistQueue.isEmpty()) {
                if (artistImageWorkerThread == null) {
                    artistImageWorkerThread = new Thread(this::runArtistImageWorker, "ArtistImageFetcher");
                    artistImageWorkerThread.setDaemon(true);
                    artistImageWorkerThread.start();
                }
                artistQueueLock.notifyAll();
            }
        }
    }

    public void clearPendingArtistFetches() {
        if (pendingArtistQueue == null) {
            return;
        }
        synchronized (artistQueueLock) {
            pendingArtistQueue.clear();
            if (queuedArtists != null) {
                queuedArtists.clear();
            }
            if (visibleArtists != null) {
                visibleArtists.clear();
            }
        }
    }

    private boolean isArtistStillVisible(String trimmedArtist) {
        synchronized (artistQueueLock) {
            return !isCleared && !isPaused
                    && visibleArtists != null
                    && visibleArtists.contains(trimmedArtist);
        }
    }

    private void runArtistImageWorker() {
        final String dataSaverKey = context.getString(R.string.pref_data_saver);
        while (!isCleared) {
            ArtistFetchRequest request;
            synchronized (artistQueueLock) {
                while (!isCleared && (isPaused || pendingArtistQueue.isEmpty())) {
                    try {
                        artistQueueLock.wait();
                    } catch (InterruptedException e) {
                        if (isCleared) {
                            return;
                        }
                    }
                }
                if (isCleared) {
                    return;
                }
                request = pendingArtistQueue.pollFirst();
                if (request != null) {
                    queuedArtists.remove(request.trimmedArtist);
                    if (visibleArtists == null || !visibleArtists.contains(request.trimmedArtist)) {
                        continue;
                    }
                    inFlightArtist = request.trimmedArtist;
                }
            }
            if (request == null) {
                continue;
            }

            boolean madeNetworkCall = false;
            boolean markAttempted = false;
            boolean interrupted = false;
            try {
                if (!isArtistStillVisible(request.trimmedArtist)) {
                    continue;
                }

                if (MyApp.getPref().getBoolean(dataSaverKey, false)) {
                    continue;
                }

                String cachedUrl = MusicLibrary.getInstance().getArtistUrls().get(request.artistName);
                if (cachedUrl == null || cachedUrl.isEmpty()) {
                    cachedUrl = MusicLibrary.getInstance().getArtistUrls().get(request.trimmedArtist);
                }
                if (cachedUrl != null && !cachedUrl.isEmpty()) {
                    postNotifyArtistRowChanged(request.trimmedArtist);
                    continue;
                }

                TrackItem trackItem = new TrackItem();
                trackItem.setArtist(request.artistName);
                trackItem.setArtist_id(request.artistId);
                ArtistInfo dbArtistInfo = offlineArtistBioLookup.lookup(trackItem);
                if (dbArtistInfo != null
                        && dbArtistInfo.getFlag() == ArtistInfo.POSITIVE
                        && dbArtistInfo.getImageUrl() != null
                        && !dbArtistInfo.getImageUrl().isEmpty()
                        && !"[unknown]".equals(dbArtistInfo.getCorrectedArtist())
                        && dbArtistInfo.getOriginalArtist() != null
                        && request.trimmedArtist.equals(dbArtistInfo.getOriginalArtist().trim())) {
                    MusicLibrary.getInstance().putArtistUrl(request.artistName, dbArtistInfo.getImageUrl());
                    postNotifyArtistRowChanged(request.trimmedArtist);
                    continue;
                }

                String filteredArtist = UtilityFun.filterArtistString(request.trimmedArtist).trim();
                if (filteredArtist.isEmpty()) {
                    markAttempted = true;
                    continue;
                }

                if (!isArtistStillVisible(request.trimmedArtist) || !UtilityFun.isConnectedToInternet()) {
                    continue;
                }

                madeNetworkCall = true;
                ArtistInfo fetchedInfo = artistInfoFetcher.fetch(filteredArtist, trackItem);
                interrupted = Thread.interrupted();
                boolean positive = fetchedInfo != null
                        && fetchedInfo.getFlag() == ArtistInfo.POSITIVE
                        && fetchedInfo.getImageUrl() != null
                        && !fetchedInfo.getImageUrl().isEmpty();
                if (positive) {
                    markAttempted = true;
                    postNotifyArtistRowChanged(request.trimmedArtist);
                } else if (!isCleared && !isPaused && !interrupted) {
                    markAttempted = true;
                }
            } finally {
                synchronized (artistQueueLock) {
                    if (request.trimmedArtist.equals(inFlightArtist)) {
                        inFlightArtist = null;
                    }
                    if (markAttempted) {
                        attemptedArtists.add(request.trimmedArtist);
                    }
                }
            }

            long delayMs = artistImageFetchDelayMs;
            if (madeNetworkCall && delayMs > 0L && !isCleared && !isPaused && !interrupted) {
                try {
                    Thread.sleep(delayMs);
                } catch (InterruptedException e) {
                    if (isCleared) {
                        Thread.currentThread().interrupt();
                        return;
                    }
                }
            }
        }
    }

    public void pauseArtistImageFetching() {
        if (pendingArtistQueue == null) {
            return;
        }
        synchronized (artistQueueLock) {
            isPaused = true;
            pendingArtistQueue.clear();
            if (queuedArtists != null) {
                queuedArtists.clear();
            }
            if (visibleArtists != null) {
                visibleArtists.clear();
            }
            if (artistImageWorkerThread != null) {
                artistImageWorkerThread.interrupt();
            }
        }
    }

    public void resumeArtistImageFetching() {
        if (pendingArtistQueue == null) {
            return;
        }
        synchronized (artistQueueLock) {
            isPaused = false;
            artistQueueLock.notifyAll();
        }
    }

    private void postNotifyArtistRowChanged(final String trimmedArtist) {
        mainHandler.post(() -> {
            if (isCleared) {
                return;
            }
            boolean updated = false;
            for (int i = 0; i < filteredDataItems.size(); i++) {
                String itemArtist = filteredDataItems.get(i).artist_name;
                if (itemArtist != null && trimmedArtist.equals(itemArtist.trim())) {
                    notifyItemChanged(i);
                    updated = true;
                }
            }
            if (updated && fl != null) {
                fl.onArtistImageUpdatedByAdapter();
            }
        });
    }

    @Override
    public int getItemCount() {
        return filteredDataItems.size();
    }

    @Override
    public long getItemId(int position) {
        return position;
    }

    @Override
    public int getItemViewType(int position) {
        if (fl != null) {
            if (fl.getStatus() == Constants.FRAGMENT_STATUS.ARTIST_FRAGMENT) {
                return VIEW_TYPE_ARTIST_GRID;
            }
            if (fl.getStatus() == Constants.FRAGMENT_STATUS.GENRE_FRAGMENT) {
                return VIEW_TYPE_GENRE_TILE;
            }
        }
        return position;
    }

    public void clear() {
        isCleared = true;
        if (pendingArtistQueue != null) {
            synchronized (artistQueueLock) {
                pendingArtistQueue.clear();
                if (queuedArtists != null) {
                    queuedArtists.clear();
                }
                if (visibleArtists != null) {
                    visibleArtists.clear();
                }
                if (attemptedArtists != null) {
                    attemptedArtists.clear();
                }
                inFlightArtist = null;
                artistQueueLock.notifyAll();
                if (artistImageWorkerThread != null) {
                    artistImageWorkerThread.interrupt();
                    artistImageWorkerThread = null;
                }
            }
        }
        mainHandler.removeCallbacksAndMessages(null);
        id_list.clear();
        inflater = null;
        fl = null;
        popup = null;
    }

    public void onClick(View view, final int position) {
        this.position = position;
        switch (view.getId()) {
            case R.id.libraryItem:
                if (SystemClock.elapsedRealtime() - mLastClickTime < 500) {
                    return;
                }
                mLastClickTime = SystemClock.elapsedRealtime();
                Executors.newSingleThreadExecutor().execute(new Runnable() {
                    @Override
                    public void run() {
                        String title = "";
                        long key = 0;
                        switch (fl.getStatus()) {
                            case Constants.FRAGMENT_STATUS.TITLE_FRAGMENT:
                                if (MyApp.isLocked()) {
                                    new Handler(context.getMainLooper()).post(new Runnable() {
                                        @Override
                                        public void run() {
                                            Snackbar.make(viewParent, context.getString(R.string.music_is_locked), Snackbar.LENGTH_SHORT).show();
                                        }
                                    });
                                    return;
                                }
                                Play();
                                break;


                            case Constants.FRAGMENT_STATUS.ALBUM_FRAGMENT:
                                title = filteredDataItems.get(position).albumName;
                                key = filteredDataItems.get(position).album_id;
                                break;

                            case Constants.FRAGMENT_STATUS.ARTIST_FRAGMENT:
                                title = filteredDataItems.get(position).artist_name;
                                key = filteredDataItems.get(position).artist_id;
                                break;

                            case Constants.FRAGMENT_STATUS.GENRE_FRAGMENT:
                                title = filteredDataItems.get(position).title;
                                key = filteredDataItems.get(position).id;
                                break;
                        }
                        if (fl.getStatus() != Constants.FRAGMENT_STATUS.TITLE_FRAGMENT) {
                            Intent intent = new Intent(context, ActivitySecondaryLibrary.class);
                            intent.putExtra("status", fl.getStatus());
                            intent.putExtra("key", key);
                            intent.putExtra("title", title.trim());
                            ((Activity) context).overridePendingTransition(R.anim.slide_in_right, R.anim.slide_out_left);
                            context.startActivity(intent);
                        }
                    }
                });
                break;

            case R.id.menuPopup:
                popup = new PopupMenu(context, view);
                MenuInflater inflater = popup.getMenuInflater();
                inflater.inflate(R.menu.menu_tracks_by_title, popup.getMenu());
                if (fl.getStatus() != Constants.FRAGMENT_STATUS.TITLE_FRAGMENT) {
                    popup.getMenu().removeItem(R.id.action_set_as_ringtone);
                    popup.getMenu().removeItem(R.id.action_track_info);
                    popup.getMenu().removeItem(R.id.action_edit_track_info);
                }
                popup.getMenu().removeItem(R.id.action_exclude_folder);
                popup.show();
                popup.setOnMenuItemClickListener(this);
                break;
        }
    }

    @Override
    public boolean onMenuItemClick(MenuItem item) {
        switch (item.getItemId()) {
            case R.id.action_play:
                if (MyApp.isLocked()) {
                    Snackbar.make(viewParent, context.getString(R.string.music_is_locked), Snackbar.LENGTH_SHORT).show();
                    return true;
                }
                Play();
                break;

            case R.id.action_add_to_playlist:
                AddToPlaylist();
                break;

            case R.id.action_share:
                try {
                    Share();
                } catch (Exception e) {
                    Snackbar.make(viewParent, context.getString(R.string.error_unable_to_share), Snackbar.LENGTH_SHORT).show();
                }
                break;

            case R.id.action_delete:
                DeleteDialog();
                break;

            case R.id.action_play_next:
                AddToQ(Constants.ADD_TO_Q.IMMEDIATE_NEXT);
                break;

            case R.id.action_add_to_q:
                AddToQ(Constants.ADD_TO_Q.AT_LAST);
                break;

            case R.id.action_set_as_ringtone:
                UtilityFun.SetRingtone(context, filteredDataItems.get(position).file_path
                        , filteredDataItems.get(position).id);
                break;

            case R.id.action_track_info:
                setTrackInfoDialog();
                break;

            case R.id.action_edit_track_info:
                context.startActivity(new Intent(context, ActivityTagEditor.class)
                        .putExtra("from", Constants.TAG_EDITOR_LAUNCHED_FROM.MAIN_LIB)
                        .putExtra("file_path", filteredDataItems.get(position).file_path)
                        .putExtra("track_title", filteredDataItems.get(position).title)
                        .putExtra("position", position)
                        .putExtra("id", filteredDataItems.get(position).id));
                ((Activity) context).overridePendingTransition(R.anim.slide_in_right, R.anim.slide_out_left);
                break;

            case R.id.action_search_youtube:
                UtilityFun.LaunchYoutube(context, filteredDataItems.get(position).artist_name + " - "
                        + filteredDataItems.get(position).title);
                break;
        }
        return true;
    }

    public void sort(int sort_id) {
        clearPendingArtistFetches();
        int sort_order = MyApp.getPref().getInt(context.getResources().getString(R.string.pref_order_by), Constants.SORT_BY.ASC);
        switch (sort_id) {
            case Constants.SORT_BY.NAME:
                if (sort_order == Constants.SORT_BY.ASC) {
                    Collections.sort(filteredDataItems, new Comparator<dataItem>() {
                        @Override
                        public int compare(dataItem o1, dataItem o2) {
                            return o1.title.compareToIgnoreCase(o2.title);
                        }
                    });
                } else {
                    Collections.sort(filteredDataItems, new Comparator<dataItem>() {
                        @Override
                        public int compare(dataItem o1, dataItem o2) {
                            return o2.title.compareToIgnoreCase(o1.title);
                        }
                    });
                }

                break;

            case Constants.SORT_BY.SIZE:
                if (sort_order == Constants.SORT_BY.ASC) {
                    Collections.sort(filteredDataItems, new Comparator<dataItem>() {
                        @Override
                        public int compare(dataItem o1, dataItem o2) {
                            return (int) (new File(o1.file_path).length() - new File(o2.file_path).length());
                        }
                    });
                } else {
                    Collections.sort(filteredDataItems, new Comparator<dataItem>() {
                        @Override
                        public int compare(dataItem o1, dataItem o2) {
                            return (int) (new File(o2.file_path).length() - new File(o1.file_path).length());
                        }
                    });
                }
                break;

            case Constants.SORT_BY.YEAR:
                if (sort_order == Constants.SORT_BY.ASC) {
                    Collections.sort(filteredDataItems, new Comparator<dataItem>() {
                        @Override
                        public int compare(dataItem o1, dataItem o2) {
                            return o1.year.compareToIgnoreCase(o2.year);
                        }
                    });
                } else {
                    Collections.sort(filteredDataItems, new Comparator<dataItem>() {
                        @Override
                        public int compare(dataItem o1, dataItem o2) {
                            return o2.year.compareToIgnoreCase(o1.year);
                        }
                    });
                }
                break;

            case Constants.SORT_BY.NO_OF_ALBUMS:
                if (sort_order == Constants.SORT_BY.ASC) {
                    Collections.sort(filteredDataItems, new Comparator<dataItem>() {
                        @Override
                        public int compare(dataItem o1, dataItem o2) {
                            return o1.numberOfAlbums - o2.numberOfAlbums;
                        }
                    });
                } else {
                    Collections.sort(filteredDataItems, new Comparator<dataItem>() {
                        @Override
                        public int compare(dataItem o1, dataItem o2) {
                            return o2.numberOfAlbums - o1.numberOfAlbums;
                        }
                    });
                }
                break;

            case Constants.SORT_BY.NO_OF_TRACKS:
                if (sort_order == Constants.SORT_BY.ASC) {
                    Collections.sort(filteredDataItems, new Comparator<dataItem>() {
                        @Override
                        public int compare(dataItem o1, dataItem o2) {
                            return o1.numberOfTracks - o2.numberOfTracks;
                        }
                    });
                } else {
                    Collections.sort(filteredDataItems, new Comparator<dataItem>() {
                        @Override
                        public int compare(dataItem o1, dataItem o2) {
                            return o2.numberOfTracks - o1.numberOfTracks;
                        }
                    });
                }
                break;

            case Constants.SORT_BY.DURATION:
                if (sort_order == Constants.SORT_BY.ASC) {
                    Collections.sort(filteredDataItems, new Comparator<dataItem>() {
                        @Override
                        public int compare(dataItem o1, dataItem o2) {
                            return Integer.valueOf(o1.duration) - Integer.valueOf(o2.duration);
                        }
                    });
                } else {
                    Collections.sort(filteredDataItems, new Comparator<dataItem>() {
                        @Override
                        public int compare(dataItem o1, dataItem o2) {
                            return Integer.valueOf(o2.duration) - Integer.valueOf(o1.duration);
                        }
                    });
                }
                break;
        }
        notifyDataSetChanged();
    }

    private void setTrackInfoDialog() {
        LinearLayout linear = new LinearLayout(context);
        linear.setOrientation(LinearLayout.VERTICAL);
        final TextView text = new TextView(context);
        text.setTypeface(TypeFaceHelper.getTypeFace(context));
        text.setText(UtilityFun.trackInfoBuild(filteredDataItems.get(position).id).toString());

        text.setPadding(20, 20, 20, 10);
        text.setTextSize(15);
        text.setTypeface(TypeFaceHelper.getTypeFace(context));

        linear.addView(text);

        new MyDialogBuilder(context)
                .title(context.getString(R.string.track_info_title))
                .customView(linear, true)
                .positiveText(R.string.okay)
                .show();
    }

    private void Play() {

        if (playerService == null) return;

        switch (fl.getStatus()) {
            case Constants.FRAGMENT_STATUS.TITLE_FRAGMENT:

                if (playerService.getStatus() == PlayerService.PLAYING)
                    playerService.pause();
                id_list.clear();
                for (dataItem d : filteredDataItems) {
                    id_list.add(d.id);
                }
                playerService.setTrackList(id_list);
                playerService.playAtPosition(position);


                break;

            case Constants.FRAGMENT_STATUS.ALBUM_FRAGMENT:
                long album_id = filteredDataItems.get(position).album_id;
                playerService.setTrackList(MusicLibrary.getInstance().getSongListFromAlbumIdNew(album_id, Constants.SORT_ORDER.ASC));
                break;

            case Constants.FRAGMENT_STATUS.ARTIST_FRAGMENT:
                long artist_id = filteredDataItems.get(position).artist_id;
                playerService.setTrackList(MusicLibrary.getInstance().getSongListFromArtistIdNew(artist_id, Constants.SORT_ORDER.ASC));
                break;

            case Constants.FRAGMENT_STATUS.GENRE_FRAGMENT:
                long genre_id = filteredDataItems.get(position).id;
                playerService.setTrackList(MusicLibrary.getInstance().getSongListFromGenreIdNew(genre_id, Constants.SORT_ORDER.ASC));
                break;
        }
        if (fl.getStatus() != Constants.FRAGMENT_STATUS.TITLE_FRAGMENT) {
            playerService.playAtPosition(0);
        }
    }

    private void AddToPlaylist() {
        long[] ids;
        ArrayList<Long> temp;
        switch (fl.getStatus()) {
            case Constants.FRAGMENT_STATUS.TITLE_FRAGMENT:
                ids = new long[]{filteredDataItems.get(position).id};
                UtilityFun.AddToPlaylist(context, ids);
                break;

            case Constants.FRAGMENT_STATUS.ALBUM_FRAGMENT:
                long album_id = filteredDataItems.get(position).album_id;
                temp = MusicLibrary.getInstance().getSongListFromAlbumIdNew(album_id, Constants.SORT_ORDER.ASC);
                ids = new long[temp.size()];
                for (int i = 0; i < ids.length; i++) {
                    ids[i] = temp.get(i);
                }
                UtilityFun.AddToPlaylist(context, ids);
                break;

            case Constants.FRAGMENT_STATUS.ARTIST_FRAGMENT:
                long artist_id = filteredDataItems.get(position).artist_id;
                temp = MusicLibrary.getInstance().getSongListFromArtistIdNew(artist_id, Constants.SORT_ORDER.ASC);
                ids = new long[temp.size()];
                for (int i = 0; i < ids.length; i++) {
                    ids[i] = temp.get(i);
                }
                UtilityFun.AddToPlaylist(context, ids);
                break;

            case Constants.FRAGMENT_STATUS.GENRE_FRAGMENT:
                long genre_id = filteredDataItems.get(position).id;
                temp = MusicLibrary.getInstance().getSongListFromGenreIdNew(genre_id, Constants.SORT_ORDER.ASC);
                ids = new long[temp.size()];
                for (int i = 0; i < ids.length; i++) {
                    ids[i] = temp.get(i);
                }
                UtilityFun.AddToPlaylist(context, ids);
                break;
        }
    }

    private void Share() {
        ArrayList<Uri> files = new ArrayList<>();  //for sending multiple files

        switch (fl.getStatus()) {
            case Constants.FRAGMENT_STATUS.TITLE_FRAGMENT:
                try {
                    File fileToBeShared = new File(filteredDataItems.get(position).file_path);
                    files.add(FileProvider.getUriForFile(context, context.getApplicationContext().getPackageName() + "com.bhandari.music.provider", fileToBeShared));
                    UtilityFun.Share(context, files, filteredDataItems.get(position).title);
                } catch (IllegalArgumentException e) {
                    try {
                        UtilityFun.ShareFromPath(context, filteredDataItems.get(position).file_path);
                    } catch (Exception ex) {
                        Snackbar.make(viewParent, R.string.error_unable_to_share, Snackbar.LENGTH_SHORT).show();
                    }
                }
                break;

            case Constants.FRAGMENT_STATUS.ALBUM_FRAGMENT:
                long album_id = filteredDataItems.get(position).album_id;
                for (long id : MusicLibrary.getInstance().getSongListFromAlbumIdNew(album_id, Constants.SORT_ORDER.ASC)) {
                    File file = new File(MusicLibrary.getInstance().getTrackItemFromId(id).getFilePath());
                    Uri fileUri = FileProvider.getUriForFile(context, context.getApplicationContext().getPackageName() + "com.bhandari.music.provider", file);
                    files.add(fileUri);
                }
                break;

            case Constants.FRAGMENT_STATUS.ARTIST_FRAGMENT:
                long artist_id = filteredDataItems.get(position).artist_id;
                for (long id : MusicLibrary.getInstance().getSongListFromArtistIdNew(artist_id, Constants.SORT_ORDER.ASC)) {
                    File file = new File(MusicLibrary.getInstance().getTrackItemFromId(id).getFilePath());
                    Uri fileUri = FileProvider.getUriForFile(context, context.getApplicationContext().getPackageName() + "com.bhandari.music.provider", file);
                    files.add(fileUri);
                }
                break;

            case Constants.FRAGMENT_STATUS.GENRE_FRAGMENT:
                long genre_id = filteredDataItems.get(position).id;
                for (long id : MusicLibrary.getInstance().getSongListFromGenreIdNew(genre_id, Constants.SORT_ORDER.ASC)) {
                    File file = new File(MusicLibrary.getInstance().getTrackItemFromId(id).getFilePath());
                    Uri fileUri = FileProvider.getUriForFile(context, context.getApplicationContext().getPackageName() + "com.bhandari.music.provider", file);
                    files.add(fileUri);
                }
                break;
        }
        if (fl.getStatus() != Constants.FRAGMENT_STATUS.TITLE_FRAGMENT) {
            UtilityFun.Share(context, files, "Multiple audio files");
        }
    }

    private void AddToQ(int positionToAdd) {
        //we are using same function for adding to q and playing next
        // toastString is to identify which string to disokay as toast
        String toastString = (positionToAdd == Constants.ADD_TO_Q.AT_LAST ? context.getString(R.string.added_to_q)
                : context.getString(R.string.playing_next));
        //when adding to playing next, order of songs should be desc
        //and asc for adding at last
        //this is how the function in player service is writte, deal with it
        int sortOrder = (positionToAdd == Constants.ADD_TO_Q.AT_LAST ? Constants.SORT_ORDER.ASC : Constants.SORT_ORDER.DESC);
        switch (fl.getStatus()) {
            case Constants.FRAGMENT_STATUS.TITLE_FRAGMENT:
                playerService.addToQ(filteredDataItems.get(position).id, positionToAdd);
                Snackbar.make(viewParent, toastString + filteredDataItems.get(position).title, Snackbar.LENGTH_SHORT).show();
                break;

            case Constants.FRAGMENT_STATUS.ALBUM_FRAGMENT:
                long album_id = filteredDataItems.get(position).album_id;
                boolean firstAlbumTrack = true;
                for (long id : MusicLibrary.getInstance().getSongListFromAlbumIdNew(album_id, sortOrder)) {
                    playerService.addToQ(id, positionToAdd, firstAlbumTrack);
                    firstAlbumTrack = false;
                }
                Snackbar.make(viewParent, toastString + filteredDataItems.get(position).title, Snackbar.LENGTH_SHORT).show();

                break;

            case Constants.FRAGMENT_STATUS.ARTIST_FRAGMENT:
                long artist_id = filteredDataItems.get(position).artist_id;
                boolean firstArtistTrack = true;
                for (long id : MusicLibrary.getInstance().getSongListFromArtistIdNew(artist_id, sortOrder)) {
                    playerService.addToQ(id, positionToAdd, firstArtistTrack);
                    firstArtistTrack = false;
                }
                Snackbar.make(viewParent, toastString + filteredDataItems.get(position).title, Snackbar.LENGTH_SHORT).show();
                break;

            case Constants.FRAGMENT_STATUS.GENRE_FRAGMENT:
                long genre_id = filteredDataItems.get(position).id;
                boolean firstGenreTrack = true;
                for (long id : MusicLibrary.getInstance().getSongListFromGenreIdNew(genre_id, sortOrder)) {
                    playerService.addToQ(id, positionToAdd, firstGenreTrack);
                    firstGenreTrack = false;
                }
                Snackbar.make(viewParent, toastString + filteredDataItems.get(position).title, Snackbar.LENGTH_SHORT).show();
                break;
        }

        //to update the to be next field in notification
        MyApp.getService().PostNotification();
    }

    private void DeleteDialog() {

        new MyDialogBuilder(context)
                .title(context.getString(R.string.are_u_sure))
                .positiveText(R.string.yes)
                .negativeText(R.string.no)
                .onPositive(new MaterialDialog.SingleButtonCallback() {
                    @Override
                    public void onClick(@NonNull MaterialDialog dialog, @NonNull DialogAction which) {
                        ArrayList<File> files = new ArrayList<>();
                        ArrayList<Long> ids = new ArrayList<>();
                        ArrayList<Long> tracklist;
                        switch (fl.getStatus()) {
                            case Constants.FRAGMENT_STATUS.TITLE_FRAGMENT:


                                //delete the file first
                                files.add(new File(filteredDataItems.get(position).file_path));
                                ids.add(filteredDataItems.get(position).id);
                                if (UtilityFun.Delete(context, files, ids)) {
                                    deleteSuccess();
                                } else {
                                    Snackbar.make(viewParent, context.getString(R.string.unable_to_del), Snackbar.LENGTH_SHORT).show();
                                }
                                break;

                            case Constants.FRAGMENT_STATUS.ALBUM_FRAGMENT:
                                tracklist = MusicLibrary.getInstance().getSongListFromAlbumIdNew(
                                        filteredDataItems.get(position).album_id, Constants.SORT_ORDER.ASC);
                                for (long id : tracklist) {

                                    TrackItem item = MusicLibrary.getInstance().getTrackItemFromId(id);
                                    if (item != null) {
                                        files.add(new File(item.getFilePath()));
                                        ids.add(item.getId());
                                    }
                                }
                                if (UtilityFun.Delete(context, files, ids)) {
                                    deleteSuccess();
                                } else {
                                    Snackbar.make(viewParent, context.getString(R.string.unable_to_del), Snackbar.LENGTH_SHORT).show();
                                }
                                break;

                            case Constants.FRAGMENT_STATUS.ARTIST_FRAGMENT:
                                tracklist = MusicLibrary.getInstance().getSongListFromArtistIdNew(
                                        filteredDataItems.get(position).artist_id, Constants.SORT_ORDER.ASC);
                                for (long id : tracklist) {
                                    TrackItem item = MusicLibrary.getInstance().getTrackItemFromId(id);
                                    if (item != null) {
                                        files.add(new File(item.getFilePath()));
                                        ids.add(item.getId());
                                    }
                                }
                                if (UtilityFun.Delete(context, files, ids)) {
                                    deleteSuccess();
                                } else {
                                    Snackbar.make(viewParent, context.getString(R.string.unable_to_del), Snackbar.LENGTH_SHORT).show();
                                }
                                break;

                            case Constants.FRAGMENT_STATUS.GENRE_FRAGMENT:
                                tracklist = MusicLibrary.getInstance().getSongListFromGenreIdNew(
                                        filteredDataItems.get(position).id, Constants.SORT_ORDER.ASC);
                                for (long id : tracklist) {
                                    TrackItem item = MusicLibrary.getInstance().getTrackItemFromId(id);
                                    if (item != null) {
                                        files.add(new File(item.getFilePath()));
                                        ids.add(item.getId());
                                    }
                                }
                                if (UtilityFun.Delete(context, files, ids)) {
                                    deleteSuccess();
                                } else {
                                    Snackbar.make(viewParent, context.getString(R.string.unable_to_del), Snackbar.LENGTH_SHORT).show();
                                }
                                break;
                        }
                    }

                    private void deleteSuccess() {
                        Snackbar.make(viewParent, context.getString(R.string.deleted) + filteredDataItems.get(position).title, Snackbar.LENGTH_SHORT).show();
                        playerService.removeTrack(filteredDataItems.get(position).id);
                        dataItems.remove(dataItems.get(position));
                        filteredDataItems.remove(filteredDataItems.get(position));
                        notifyItemRemoved(position);
                    }
                })
                .show();
    }

    public void updateItem(int position, String... param) {
        if (param.length == 1) {
            filteredDataItems.get(position).title = param[0];
            notifyItemChanged(position);
        } else {
            filteredDataItems.get(position).title = param[0];
            filteredDataItems.get(position).artist_name = param[1];
            filteredDataItems.get(position).albumName = param[2];
            notifyItemChanged(position);
        }
    }

    @NonNull
    @Override
    public String getSectionName(int position) {
        String title = filteredDataItems.get(position).title;
        return (title == null || title.isEmpty()) ? "" : title.substring(0, 1).toUpperCase();
    }

    @Override
    public String getTextToShowInBubble(int pos) {
        String title = filteredDataItems.get(pos).title;
        return (title == null || title.isEmpty()) ? "" : title.substring(0, 1).toUpperCase();
    }

    class MyViewHolder extends RecyclerView.ViewHolder implements View.OnClickListener {
        TextView title, secondary, count, genreArtistCount, genreWatermark;
        ImageView image;
        View wrapper;

        MyViewHolder(View itemView) {
            super(itemView);
            title = itemView.findViewById(R.id.header);

            secondary = itemView.findViewById(R.id.secondaryHeader);

            count = itemView.findViewById(R.id.count);
            genreArtistCount = itemView.findViewById(R.id.genreArtistCount);
            genreWatermark = itemView.findViewById(R.id.genreWatermark);
            image = itemView.findViewById(R.id.imageVIewForStubAlbumArt);

            wrapper = itemView.findViewById(R.id.album_art_wrapper);
            itemView.setOnClickListener(this);
            View menu = itemView.findViewById(R.id.menuPopup);
            if (menu != null) {
                menu.setOnClickListener(this);
            }
        }

        @Override
        public void onClick(View v) {
            MainLibraryAdapter.this.onClick(v, this.getLayoutPosition());
        }


    }
}
