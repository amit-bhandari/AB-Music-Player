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
import android.util.TypedValue;
import android.view.LayoutInflater;
import android.view.MenuInflater;
import android.view.MenuItem;
import android.view.View;
import android.view.ViewGroup;
import android.widget.ImageView;
import android.widget.PopupMenu;
import android.widget.TextView;

import androidx.annotation.NonNull;
import androidx.core.content.ContextCompat;
import androidx.core.content.FileProvider;
import androidx.recyclerview.widget.RecyclerView;

import com.afollestad.materialdialogs.DialogAction;
import com.afollestad.materialdialogs.MaterialDialog;
import com.bumptech.glide.Glide;
import com.google.android.material.snackbar.Snackbar;
import com.music.player.bhandari.m.MyApp;
import com.music.player.bhandari.m.R;
import com.music.player.bhandari.m.UIElementHelper.ColorHelper;
import com.music.player.bhandari.m.UIElementHelper.MyDialogBuilder;
import com.music.player.bhandari.m.activity.ActivitySecondaryLibrary;
import com.music.player.bhandari.m.model.Constants;
import com.music.player.bhandari.m.model.MusicLibrary;
import com.music.player.bhandari.m.model.PlaylistManager;
import com.music.player.bhandari.m.model.dataItem;
import com.music.player.bhandari.m.service.PlayerService;
import com.music.player.bhandari.m.utils.UtilityFun;

import java.io.File;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.Map;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.atomic.AtomicInteger;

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

public class PlaylistLibraryAdapter extends RecyclerView.Adapter<RecyclerView.ViewHolder>
        implements PopupMenu.OnMenuItemClickListener {

    public static final int VIEW_TYPE_SECTION_HEADER = 0;
    public static final int VIEW_TYPE_SMART_PLAYLIST = 1;
    public static final int VIEW_TYPE_USER_PLAYLIST = 2;
    public static final int VIEW_TYPE_EMPTY_USER_PLAYLIST = 3;

    private static final class PlaylistRow {
        final int viewType;
        final String title;
        final String trailingLabel;
        final int smartIndex;

        PlaylistRow(int viewType, String title, String trailingLabel, int smartIndex) {
            this.viewType = viewType;
            this.title = title;
            this.trailingLabel = trailingLabel;
            this.smartIndex = smartIndex;
        }
    }

    private final ArrayList<PlaylistRow> rows = new ArrayList<>();
    private final Map<String, PlaylistManager.UserPlaylistPreview> previewCache = new HashMap<>();
    private final ExecutorService previewExecutor = Executors.newSingleThreadExecutor();
    private final Handler mainHandler = new Handler(Looper.getMainLooper());
    private final AtomicInteger previewGeneration = new AtomicInteger(0);

    private final Context context;
    private final LayoutInflater inflater;
    private final PlayerService playerService;
    private final Drawable defaultAlbumArtDrawable;
    private String selectedPlaylistName = "";
    private View viewParent;
    private volatile boolean isCleared = false;

    public PlaylistLibraryAdapter(Context context) {
        this.context = context;
        this.inflater = LayoutInflater.from(context);
        this.playerService = MyApp.getService();

        int defaultAlbumArtSetting = MyApp.getPref().getInt(context.getString(R.string.pref_default_album_art), 0);
        if (defaultAlbumArtSetting == 1) {
            defaultAlbumArtDrawable = UtilityFun.getDefaultAlbumArtDrawable();
        } else {
            defaultAlbumArtDrawable = ContextCompat.getDrawable(context, R.drawable.ic_batman_1);
        }

        rebuildRows();
    }

    public void clear() {
        isCleared = true;
        previewGeneration.incrementAndGet();
        mainHandler.removeCallbacksAndMessages(null);
        previewExecutor.shutdownNow();
    }

    public void refreshPlaylistList() {
        if (isCleared) {
            return;
        }
        rebuildRows();
        notifyDataSetChanged();
    }

    private void rebuildRows() {
        rows.clear();
        previewCache.clear();
        final int generation = previewGeneration.incrementAndGet();

        PlaylistManager playlistManager = PlaylistManager.getInstance(MyApp.getContext());
        ArrayList<String> systemPlaylists = playlistManager.getSystemPlaylistsList();
        ArrayList<String> userPlaylists = playlistManager.getUserCreatedPlaylistList();

        if (!systemPlaylists.isEmpty()) {
            rows.add(new PlaylistRow(VIEW_TYPE_SECTION_HEADER, context.getString(R.string.smart_playlists), null, -1));
            for (int i = 0; i < systemPlaylists.size(); i++) {
                rows.add(new PlaylistRow(VIEW_TYPE_SMART_PLAYLIST, systemPlaylists.get(i), null, i));
            }
        }

        final ArrayList<String> populatedUserPlaylists = new ArrayList<>();
        if (!userPlaylists.isEmpty()) {
            String countLabel = userPlaylists.size() == 1
                    ? context.getString(R.string.playlist_list_single, userPlaylists.size())
                    : context.getString(R.string.playlist_lists_count, userPlaylists.size());
            rows.add(new PlaylistRow(VIEW_TYPE_SECTION_HEADER, context.getString(R.string.your_playlists), countLabel, -1));
            for (String userPlaylist : userPlaylists) {
                long count = playlistManager.getTrackCountFromCache(userPlaylist);
                if (count > 0) {
                    rows.add(new PlaylistRow(VIEW_TYPE_USER_PLAYLIST, userPlaylist, null, -1));
                    populatedUserPlaylists.add(userPlaylist);
                } else {
                    rows.add(new PlaylistRow(VIEW_TYPE_EMPTY_USER_PLAYLIST, userPlaylist, null, -1));
                }
            }
        }

        if (!populatedUserPlaylists.isEmpty() && !isCleared) {
            previewExecutor.execute(() -> {
                for (final String playlistName : populatedUserPlaylists) {
                    if (isCleared || generation != previewGeneration.get()) {
                        return;
                    }
                    final PlaylistManager.UserPlaylistPreview preview =
                            PlaylistManager.getInstance(MyApp.getContext()).getUserPlaylistPreview(playlistName);
                    mainHandler.post(() -> {
                        if (isCleared || generation != previewGeneration.get()) {
                            return;
                        }
                        previewCache.put(playlistName, preview);
                        for (int i = 0; i < rows.size(); i++) {
                            PlaylistRow row = rows.get(i);
                            if (row.viewType == VIEW_TYPE_USER_PLAYLIST && playlistName.equals(row.title)) {
                                notifyItemChanged(i);
                                break;
                            }
                        }
                    });
                }
            });
        }
    }

    public int getSmartPlaylistColumnIndex(int position) {
        if (position < 0 || position >= rows.size()) {
            return 0;
        }
        return Math.max(0, rows.get(position).smartIndex);
    }

    @NonNull
    @Override
    public RecyclerView.ViewHolder onCreateViewHolder(@NonNull ViewGroup parent, int viewType) {
        viewParent = parent;
        if (viewType == VIEW_TYPE_SECTION_HEADER) {
            View view = inflater.inflate(R.layout.item_playlist_section_header, parent, false);
            return new SectionHeaderViewHolder(view);
        }
        if (viewType == VIEW_TYPE_SMART_PLAYLIST) {
            View view = inflater.inflate(R.layout.item_smart_playlist_tile, parent, false);
            ((ImageView) view.findViewById(R.id.menuPopup)).setColorFilter(Color.WHITE);
            return new SmartPlaylistViewHolder(view);
        }
        if (viewType == VIEW_TYPE_EMPTY_USER_PLAYLIST) {
            View view = inflater.inflate(R.layout.item_user_playlist_empty_card, parent, false);
            ((TextView) view.findViewById(R.id.header)).setTextColor(ColorHelper.getPrimaryTextColor());
            ((ImageView) view.findViewById(R.id.menuPopup)).setColorFilter(ColorHelper.getSecondaryTextColor());
            ((ImageView) view.findViewById(R.id.emptyPlaylistIcon)).setColorFilter(ColorHelper.getSecondaryTextColor());
            return new EmptyUserPlaylistViewHolder(view);
        }
        View view = inflater.inflate(R.layout.item_user_playlist_card, parent, false);
        ((TextView) view.findViewById(R.id.header)).setTextColor(ColorHelper.getPrimaryTextColor());
        ((TextView) view.findViewById(R.id.secondaryHeader)).setTextColor(ColorHelper.getSecondaryTextColor());
        ((ImageView) view.findViewById(R.id.menuPopup)).setColorFilter(ColorHelper.getSecondaryTextColor());
        return new UserPlaylistViewHolder(view);
    }

    @Override
    public void onBindViewHolder(@NonNull RecyclerView.ViewHolder holder, int position) {
        PlaylistRow row = rows.get(position);
        if (holder instanceof SectionHeaderViewHolder) {
            SectionHeaderViewHolder headerHolder = (SectionHeaderViewHolder) holder;
            headerHolder.sectionTitle.setText(row.title);
            if (row.trailingLabel != null && !row.trailingLabel.isEmpty()) {
                headerHolder.sectionCount.setText(row.trailingLabel);
                headerHolder.sectionCount.setVisibility(View.VISIBLE);
            } else {
                headerHolder.sectionCount.setVisibility(View.GONE);
            }
            return;
        }

        String playlistName = row.title;
        long count = PlaylistManager.getInstance(MyApp.getContext()).getTrackCountFromCache(playlistName);

        if (holder instanceof SmartPlaylistViewHolder) {
            SmartPlaylistViewHolder smartHolder = (SmartPlaylistViewHolder) holder;
            smartHolder.title.setText(playlistName);
            smartHolder.subtitle.setText(formatTrackCount(count));
            bindSmartPlaylistStyle(smartHolder, playlistName);
        } else if (holder instanceof EmptyUserPlaylistViewHolder) {
            EmptyUserPlaylistViewHolder emptyHolder = (EmptyUserPlaylistViewHolder) holder;
            emptyHolder.title.setText(playlistName);
            emptyHolder.subtitle.setText(context.getString(R.string.empty_playlist));
        } else if (holder instanceof UserPlaylistViewHolder) {
            UserPlaylistViewHolder userHolder = (UserPlaylistViewHolder) holder;
            userHolder.title.setText(playlistName);
            PlaylistManager.UserPlaylistPreview preview = previewCache.get(playlistName);
            String trackCountText = formatTrackCount(count);
            if (preview != null && preview.totalDurationMs > 0) {
                String durationText = formatDuration(preview.totalDurationMs);
                userHolder.subtitle.setText(context.getString(R.string.artist_track_album_subtitle, trackCountText, durationText));
            } else {
                userHolder.subtitle.setText(trackCountText);
            }
            bindUserPlaylistArtwork(userHolder, preview);
        }
    }

    private String formatTrackCount(long count) {
        if (count <= 0) {
            return context.getString(R.string.empty_playlist);
        }
        if (count == 1) {
            return context.getString(R.string.track_count_single, String.valueOf(count));
        }
        return context.getString(R.string.track_count, String.valueOf(count));
    }

    private String formatDuration(long totalDurationMs) {
        long totalMinutes = totalDurationMs / 60000L;
        if (totalMinutes < 1) {
            return context.getString(R.string.duration_less_than_min);
        }
        long hours = totalMinutes / 60L;
        long minutes = totalMinutes % 60L;
        if (hours == 0) {
            return context.getString(R.string.duration_minutes, (int) minutes);
        }
        if (minutes == 0) {
            return context.getString(R.string.duration_hours, (int) hours);
        }
        return context.getString(R.string.duration_hours_minutes, (int) hours, (int) minutes);
    }

    private void bindSmartPlaylistStyle(SmartPlaylistViewHolder holder, String playlistName) {
        String key = playlistName.replace(" ", "_");
        int[] colors;
        int iconRes;
        switch (key) {
            case Constants.SYSTEM_PLAYLISTS.MOST_PLAYED:
                colors = new int[]{0xFF9C2778, 0xFF471F6E};
                iconRes = R.drawable.ic_trending_up_white_24dp;
                break;

            case Constants.SYSTEM_PLAYLISTS.RECENTLY_ADDED:
                colors = new int[]{0xFF4C3FB5, 0xFF282E82};
                iconRes = R.drawable.ic_library_add_white_24dp;
                break;

            case Constants.SYSTEM_PLAYLISTS.RECENTLY_PLAYED:
                colors = new int[]{0xFF1F58B0, 0xFF292682};
                iconRes = R.drawable.ic_history_white_24dp;
                break;

            case Constants.SYSTEM_PLAYLISTS.MY_FAV:
            default:
                colors = new int[]{0xFFB8245E, 0xFF6B1E4C};
                iconRes = R.drawable.ic_favorite_black_24dp;
                break;
        }

        holder.itemView.setBackground(createSmartTileBackground(colors));
        holder.icon.setImageResource(iconRes);
        holder.icon.setColorFilter(Color.WHITE);
    }

    private Drawable createSmartTileBackground(int[] colors) {
        float radiusPx = TypedValue.applyDimension(
                TypedValue.COMPLEX_UNIT_DIP, 14f, context.getResources().getDisplayMetrics());
        int strokePx = Math.max(1, Math.round(TypedValue.applyDimension(
                TypedValue.COMPLEX_UNIT_DIP, 1f, context.getResources().getDisplayMetrics())));

        GradientDrawable gradient = new GradientDrawable(GradientDrawable.Orientation.TL_BR, colors);
        gradient.setCornerRadius(radiusPx);
        gradient.setStroke(strokePx, 0x26FFFFFF);

        GradientDrawable mask = new GradientDrawable();
        mask.setShape(GradientDrawable.RECTANGLE);
        mask.setColor(Color.WHITE);
        mask.setCornerRadius(radiusPx);

        return new RippleDrawable(ColorStateList.valueOf(0x33FFFFFF), gradient, mask);
    }

    private void bindUserPlaylistArtwork(UserPlaylistViewHolder holder, PlaylistManager.UserPlaylistPreview preview) {
        if (preview == null || preview.collageAlbumIds.isEmpty()) {
            holder.collageContainer.setVisibility(View.GONE);
            holder.singleArt.setVisibility(View.VISIBLE);
            Glide.clear(holder.singleArt);
            holder.singleArt.setImageDrawable(defaultAlbumArtDrawable);
            return;
        }

        if (preview.collageAlbumIds.size() == 1) {
            holder.collageContainer.setVisibility(View.GONE);
            holder.singleArt.setVisibility(View.VISIBLE);
            Uri uri = MusicLibrary.getInstance().getAlbumArtUri(preview.collageAlbumIds.get(0));
            Glide.with(context)
                    .load(uri)
                    .centerCrop()
                    .override(144, 144)
                    .placeholder(defaultAlbumArtDrawable)
                    .error(defaultAlbumArtDrawable)
                    .into(holder.singleArt);
            return;
        }

        holder.singleArt.setVisibility(View.GONE);
        holder.collageContainer.setVisibility(View.VISIBLE);
        int size = preview.collageAlbumIds.size();
        for (int i = 0; i < holder.collageImages.length; i++) {
            long albumId = preview.collageAlbumIds.get(i % size);
            Uri uri = MusicLibrary.getInstance().getAlbumArtUri(albumId);
            Glide.with(context)
                    .load(uri)
                    .centerCrop()
                    .override(96, 96)
                    .placeholder(defaultAlbumArtDrawable)
                    .error(defaultAlbumArtDrawable)
                    .into(holder.collageImages[i]);
        }
    }

    @Override
    public boolean onMenuItemClick(MenuItem item) {
        switch (item.getItemId()) {
            case R.id.action_play:
                if (MyApp.isLocked()) {
                    //Toast.makeText(context,"Music is Locked!",Toast.LENGTH_SHORT).show();
                    Snackbar.make(viewParent, context.getString(R.string.music_is_locked), Snackbar.LENGTH_SHORT).show();
                    return true;
                }
                Play();
                break;

            case R.id.action_share:
                Share();
                break;

            case R.id.action_delete:
                Delete();
                break;

            case R.id.action_play_next:
                AddToQ(Constants.ADD_TO_Q.IMMEDIATE_NEXT);
                break;

            case R.id.action_add_to_q:
                AddToQ(Constants.ADD_TO_Q.AT_LAST);
                break;

            case R.id.action_clear_playlist:
                if (PlaylistManager.getInstance(MyApp.getContext()).ClearPlaylist(selectedPlaylistName)) {
                    Snackbar.make(viewParent, context.getString(R.string.snack_cleared) + " " + selectedPlaylistName, Snackbar.LENGTH_SHORT).show();
                    refreshPlaylistList();
                } else {
                    Snackbar.make(viewParent, context.getString(R.string.snack_unable_to_Clear) + " " + selectedPlaylistName, Snackbar.LENGTH_SHORT).show();
                }
                break;
        }
        return true;
    }

    private void Play() {
        ArrayList<dataItem> temp = PlaylistManager.getInstance(MyApp.getContext()).GetPlaylist(selectedPlaylistName);
        ArrayList<Long> trackList = new ArrayList<>();
        for (dataItem d : temp) {
            trackList.add(d.id);
        }

        if (!trackList.isEmpty()) {
            playerService.setTrackList(trackList);
            playerService.playAtPosition(0);
        } else {
            //Toast.makeText(context,"empty playlist",Toast.LENGTH_SHORT).show();
            Snackbar.make(viewParent, context.getString(R.string.empty_play_list), Snackbar.LENGTH_SHORT).show();
        }
    }

    private void Share() {
        ArrayList<Uri> files = new ArrayList<>();  //for sending multiple files
        ArrayList<dataItem> temp = PlaylistManager.getInstance(MyApp.getContext()).GetPlaylist(selectedPlaylistName);
        ArrayList<Long> trackList = new ArrayList<>();
        for (dataItem d : temp) {
            trackList.add(d.id);
        }
        for (long id : trackList) {
            try {
                File file = new File(MusicLibrary.getInstance().getTrackItemFromId(id).getFilePath());
                Uri fileUri =
                        FileProvider.getUriForFile(context, context.getApplicationContext().getPackageName() + "com.bhandari.music.provider", file);
                files.add(fileUri);
            } catch (Exception e) {
                //Toast.makeText(context,"Something wrong!",Toast.LENGTH_LONG).show();
                Snackbar.make(viewParent, context.getString(R.string.error_something_wrong), Snackbar.LENGTH_SHORT).show();
                return;
            }
        }
        if (!files.isEmpty()) {
            Intent intent = new Intent();
            intent.setAction(Intent.ACTION_SEND_MULTIPLE);
            intent.setType("*/*");
            intent.putParcelableArrayListExtra(Intent.EXTRA_STREAM, files);
            context.startActivity(Intent.createChooser(intent, "multiple audio files"));
        } else {
            //Toast.makeText(context,"empty playlist",Toast.LENGTH_SHORT).show();
            Snackbar.make(viewParent, context.getString(R.string.empty_play_list), Snackbar.LENGTH_SHORT).show();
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

        ArrayList<dataItem> temp = PlaylistManager.getInstance(context).GetPlaylist(selectedPlaylistName);
        ArrayList<Long> trackList = new ArrayList<>();
        for (dataItem d : temp) {
            trackList.add(d.id);
        }
        if (!trackList.isEmpty()) {
            for (long id : trackList) {
                playerService.addToQ(id, positionToAdd);
            }
            //to update the to be next field in notification
            MyApp.getService().PostNotification();
            Snackbar.make(viewParent, toastString + selectedPlaylistName, Snackbar.LENGTH_SHORT).show();
        } else {
            //Toast.makeText(context,"empty playlist",Toast.LENGTH_SHORT).show();
            Snackbar.make(viewParent, context.getString(R.string.empty_play_list), Snackbar.LENGTH_SHORT).show();
        }
    }

    private void Delete() {
        final String targetPlaylist = selectedPlaylistName;
        new MyDialogBuilder(context)
                .title(context.getString(R.string.are_u_sure))
                .positiveText(R.string.yes)
                .negativeText(R.string.no)
                .onPositive(new MaterialDialog.SingleButtonCallback() {
                    @Override
                    public void onClick(@NonNull MaterialDialog dialog, @NonNull DialogAction which) {
                        String key = targetPlaylist.replace(" ", "_");
                        if (key.equals(Constants.SYSTEM_PLAYLISTS.RECENTLY_ADDED)
                                || key.equals(Constants.SYSTEM_PLAYLISTS.RECENTLY_PLAYED)
                                || key.equals(Constants.SYSTEM_PLAYLISTS.MOST_PLAYED)
                                || key.equals(Constants.SYSTEM_PLAYLISTS.MY_FAV)) {
                            //Toast.makeText(context,"Cannot delete "+targetPlaylist,Toast.LENGTH_SHORT).show();
                            Snackbar.make(viewParent, context.getString(R.string.cannot_del) + targetPlaylist, Snackbar.LENGTH_SHORT).show();
                            return;
                        }
                        if (PlaylistManager.getInstance(MyApp.getContext()).DeletePlaylist(targetPlaylist)) {
                            //Toast.makeText(context,"Deleted "+targetPlaylist,Toast.LENGTH_SHORT).show();
                            Snackbar.make(viewParent, context.getString(R.string.deleted) + targetPlaylist, Snackbar.LENGTH_SHORT).show();
                            refreshPlaylistList();
                        } else {
                            //Toast.makeText(context,"Cannot delete "+targetPlaylist,Toast.LENGTH_SHORT).show();
                            Snackbar.make(viewParent, context.getString(R.string.cannot_del) + targetPlaylist, Snackbar.LENGTH_SHORT).show();
                        }
                    }
                })
                .show();
    }

    @Override
    public int getItemCount() {
        return rows.size();
    }

    public void onClick(View view, int position) {
        if (position < 0 || position >= rows.size()) {
            return;
        }
        PlaylistRow row = rows.get(position);
        if (row.viewType == VIEW_TYPE_SECTION_HEADER) {
            return;
        }
        selectedPlaylistName = row.title;
        switch (view.getId()) {
            //launch playlist
            case R.id.libraryItem:
                Intent intent = new Intent(context, ActivitySecondaryLibrary.class);
                intent.putExtra("status", Constants.FRAGMENT_STATUS.PLAYLIST_FRAGMENT);
                intent.putExtra("title", selectedPlaylistName.trim());
                context.startActivity(intent);
                ((Activity) context).overridePendingTransition(R.anim.slide_in_right, R.anim.slide_out_left);
                break;

            case R.id.menuPopup:
                PopupMenu popup = new PopupMenu(context, view);
                MenuInflater inflater = popup.getMenuInflater();
                inflater.inflate(R.menu.system_playlist_menu, popup.getMenu());
                popup.show();
                popup.setOnMenuItemClickListener(this);
                break;
        }
    }

    @Override
    public int getItemViewType(int position) {
        return rows.get(position).viewType;
    }

    @Override
    public long getItemId(int position) {
        return position;
    }

    private static class SectionHeaderViewHolder extends RecyclerView.ViewHolder {
        final TextView sectionTitle;
        final TextView sectionCount;

        SectionHeaderViewHolder(View itemView) {
            super(itemView);
            sectionTitle = itemView.findViewById(R.id.sectionTitle);
            sectionCount = itemView.findViewById(R.id.sectionCount);
        }
    }

    private class SmartPlaylistViewHolder extends RecyclerView.ViewHolder implements View.OnClickListener {
        final TextView title;
        final TextView subtitle;
        final ImageView icon;

        SmartPlaylistViewHolder(View itemView) {
            super(itemView);
            title = itemView.findViewById(R.id.header);
            subtitle = itemView.findViewById(R.id.secondaryHeader);
            icon = itemView.findViewById(R.id.smartIcon);
            itemView.setOnClickListener(this);
            itemView.findViewById(R.id.menuPopup).setOnClickListener(this);
        }

        @Override
        public void onClick(View view) {
            PlaylistLibraryAdapter.this.onClick(view, getLayoutPosition());
        }
    }

    private class UserPlaylistViewHolder extends RecyclerView.ViewHolder implements View.OnClickListener {
        final TextView title;
        final TextView subtitle;
        final ImageView singleArt;
        final View collageContainer;
        final ImageView[] collageImages;

        UserPlaylistViewHolder(View itemView) {
            super(itemView);
            title = itemView.findViewById(R.id.header);
            subtitle = itemView.findViewById(R.id.secondaryHeader);
            singleArt = itemView.findViewById(R.id.playlistSingleArt);
            collageContainer = itemView.findViewById(R.id.playlistCollageContainer);
            collageImages = new ImageView[]{
                    itemView.findViewById(R.id.collageArt1),
                    itemView.findViewById(R.id.collageArt2),
                    itemView.findViewById(R.id.collageArt3),
                    itemView.findViewById(R.id.collageArt4)
            };
            itemView.setOnClickListener(this);
            itemView.findViewById(R.id.menuPopup).setOnClickListener(this);
        }

        @Override
        public void onClick(View view) {
            PlaylistLibraryAdapter.this.onClick(view, getLayoutPosition());
        }
    }

    private class EmptyUserPlaylistViewHolder extends RecyclerView.ViewHolder implements View.OnClickListener {
        final TextView title;
        final TextView subtitle;

        EmptyUserPlaylistViewHolder(View itemView) {
            super(itemView);
            title = itemView.findViewById(R.id.header);
            subtitle = itemView.findViewById(R.id.secondaryHeader);
            itemView.setOnClickListener(this);
            itemView.findViewById(R.id.menuPopup).setOnClickListener(this);
        }

        @Override
        public void onClick(View view) {
            PlaylistLibraryAdapter.this.onClick(view, getLayoutPosition());
        }
    }
}
