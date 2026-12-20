package com.music.player.bhandari.m.activity;

import android.content.BroadcastReceiver;
import android.content.Context;
import android.content.Intent;
import android.content.IntentFilter;
import android.graphics.Rect;
import android.os.Bundle;

import androidx.annotation.NonNull;
import androidx.fragment.app.Fragment;
import androidx.localbroadcastmanager.content.LocalBroadcastManager;
import androidx.recyclerview.widget.GridLayoutManager;
import androidx.recyclerview.widget.LinearLayoutManager;
import androidx.recyclerview.widget.RecyclerView;
import androidx.viewpager.widget.ViewPager;

import android.util.Log;
import android.util.TypedValue;
import android.view.LayoutInflater;
import android.view.View;
import android.view.ViewGroup;

import com.google.android.material.appbar.AppBarLayout;
import com.music.player.bhandari.m.R;
import com.music.player.bhandari.m.UIElementHelper.BottomOffsetDecoration;
import com.music.player.bhandari.m.UIElementHelper.FastScroller;
import com.music.player.bhandari.m.UIElementHelper.GridSpacingItemDecoration;
import com.music.player.bhandari.m.adapter.MainLibraryAdapter;
import com.music.player.bhandari.m.model.Constants;
import com.music.player.bhandari.m.model.MusicLibrary;
import com.music.player.bhandari.m.MyApp;
import com.music.player.bhandari.m.utils.UtilityFun;

import java.util.ArrayList;
import java.util.List;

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

public class FragmentLibrary extends Fragment {
    private static final long ARTIST_VISIBLE_SYNC_DEBOUNCE_MS = 150L;

    private int status;
    private MainLibraryAdapter cursoradapter;
    private RecyclerView mRecyclerView;
    private BroadcastReceiver mRefreshLibraryReceiver;
    private int lastArtistUrlsVersion = -1;
    private boolean lastDataSaverEnabled = false;
    private boolean lastConnectedToInternet = true;

    private AppBarLayout appBarLayout;
    private AppBarLayout.OnOffsetChangedListener appBarOffsetChangedListener;
    private int lastAppBarVerticalOffset = Integer.MIN_VALUE;
    private ViewPager hostViewPager;
    private ViewPager.OnPageChangeListener hostViewPagerPageChangeListener;
    private int hostViewPagerScrollState = ViewPager.SCROLL_STATE_IDLE;
    private View.OnLayoutChangeListener artistRecyclerLayoutChangeListener;
    private final Runnable syncVisibleArtistFetchesRunnable = this::syncVisibleArtistImageFetches;

    public FragmentLibrary() {
    }

    public int getStatus() {
        return status;
    }

    public void onArtistImageUpdatedByAdapter() {
        lastArtistUrlsVersion = MusicLibrary.getInstance().getArtistUrlsVersion();
    }

    private void recordArtistTabState() {
        lastArtistUrlsVersion = MusicLibrary.getInstance().getArtistUrlsVersion();
        lastDataSaverEnabled = MyApp.getPref().getBoolean(getString(R.string.pref_data_saver), false);
        lastConnectedToInternet = UtilityFun.isConnectedToInternet();
    }

    private boolean isArtistTabActive() {
        return status == Constants.FRAGMENT_STATUS.ARTIST_FRAGMENT
                && isResumed()
                && getUserVisibleHint()
                && mRecyclerView != null
                && cursoradapter != null;
    }

    private void activateArtistTabFetching() {
        if (!isArtistTabActive()) {
            return;
        }
        int currentVersion = MusicLibrary.getInstance().getArtistUrlsVersion();
        boolean currentDataSaver = MyApp.getPref().getBoolean(getString(R.string.pref_data_saver), false);
        boolean currentlyConnected = UtilityFun.isConnectedToInternet();

        boolean versionChanged = currentVersion != lastArtistUrlsVersion;
        boolean dataSaverChanged = currentDataSaver != lastDataSaverEnabled;
        boolean becameOnline = !lastConnectedToInternet && currentlyConnected;

        lastArtistUrlsVersion = currentVersion;
        lastDataSaverEnabled = currentDataSaver;
        lastConnectedToInternet = currentlyConnected;

        cursoradapter.resumeArtistImageFetching();
        if (versionChanged || dataSaverChanged || becameOnline) {
            cursoradapter.notifyDataSetChanged();
        }
        scheduleVisibleArtistFetchSync(0L);
    }

    private void deactivateArtistTabFetching() {
        cancelPendingArtistFetchSync();
        if (status == Constants.FRAGMENT_STATUS.ARTIST_FRAGMENT) {
            if (!UtilityFun.isConnectedToInternet()) {
                lastConnectedToInternet = false;
            }
            if (cursoradapter != null) {
                cursoradapter.pauseArtistImageFetching();
            }
        }
    }

    private void cancelPendingArtistFetchSync() {
        if (mRecyclerView != null) {
            mRecyclerView.removeCallbacks(syncVisibleArtistFetchesRunnable);
        }
    }

    private void scheduleVisibleArtistFetchSync(long delayMs) {
        if (!isArtistTabActive()) {
            return;
        }
        mRecyclerView.removeCallbacks(syncVisibleArtistFetchesRunnable);
        if (delayMs <= 0L) {
            mRecyclerView.post(syncVisibleArtistFetchesRunnable);
        } else {
            mRecyclerView.postDelayed(syncVisibleArtistFetchesRunnable, delayMs);
        }
    }

    private void syncVisibleArtistImageFetches() {
        if (!isArtistTabActive()) {
            return;
        }
        if (hostViewPagerScrollState != ViewPager.SCROLL_STATE_IDLE
                || mRecyclerView.getScrollState() != RecyclerView.SCROLL_STATE_IDLE) {
            return;
        }
        List<Integer> visiblePositions = collectVisibleAdapterPositions(mRecyclerView);
        cursoradapter.syncVisibleArtistFetches(visiblePositions);
    }

    public static List<Integer> collectVisibleAdapterPositions(RecyclerView recyclerView) {
        List<Integer> visiblePositions = new ArrayList<>();
        if (recyclerView == null || !recyclerView.isShown()) {
            return visiblePositions;
        }
        RecyclerView.LayoutManager layoutManager = recyclerView.getLayoutManager();
        if (!(layoutManager instanceof LinearLayoutManager)) {
            return visiblePositions;
        }
        Rect rvVisibleRect = new Rect();
        if (!recyclerView.getGlobalVisibleRect(rvVisibleRect)
                || rvVisibleRect.width() <= 0
                || rvVisibleRect.height() <= 0) {
            return visiblePositions;
        }
        LinearLayoutManager linearLayoutManager = (LinearLayoutManager) layoutManager;
        int firstVisible = linearLayoutManager.findFirstVisibleItemPosition();
        int lastVisible = linearLayoutManager.findLastVisibleItemPosition();
        if (firstVisible == RecyclerView.NO_POSITION || lastVisible == RecyclerView.NO_POSITION) {
            return visiblePositions;
        }
        Rect childVisibleRect = new Rect();
        for (int pos = firstVisible; pos <= lastVisible; pos++) {
            View child = linearLayoutManager.findViewByPosition(pos);
            if (child == null || child.getVisibility() != View.VISIBLE || !child.isShown()) {
                continue;
            }
            if (child.getGlobalVisibleRect(childVisibleRect)
                    && childVisibleRect.intersect(rvVisibleRect)
                    && childVisibleRect.width() > 0
                    && childVisibleRect.height() > 0) {
                visiblePositions.add(pos);
            }
        }
        return visiblePositions;
    }

    @Override
    public void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        if (this.getArguments() != null) {
            this.status = this.getArguments().getInt("status");
        }
        mRefreshLibraryReceiver = new BroadcastReceiver() {
            @Override
            public void onReceive(Context context, Intent intent) {
                Log.v("FragmentLibrary", "Items found tracks = " + MusicLibrary.getInstance().getDataItemsForTracks().size());
                Log.v("FragmentLibrary", "Items found art= " + MusicLibrary.getInstance().getDataItemsArtist().size());
                Log.v("FragmentLibrary", "Items found alb= " + MusicLibrary.getInstance().getDataItemsForAlbums().size());
                Log.v("FragmentLibrary", "Items found genr= " + MusicLibrary.getInstance().getDataItemsForGenres().size());
                if (cursoradapter != null) {
                    cursoradapter.clear();
                }
                switch (status) {
                    case Constants.FRAGMENT_STATUS.TITLE_FRAGMENT:
                        cursoradapter = new MainLibraryAdapter(FragmentLibrary.this, getContext()
                                , new ArrayList<>(MusicLibrary.getInstance().getDataItemsForTracks().values()));
                        cursoradapter.sort(MyApp.getPref().getInt(getString(R.string.pref_tracks_sort_by), Constants.SORT_BY.NAME));
                        break;

                    case Constants.FRAGMENT_STATUS.ARTIST_FRAGMENT:
                        recordArtistTabState();
                        cursoradapter = new MainLibraryAdapter(FragmentLibrary.this, getContext()
                                , MusicLibrary.getInstance().getDataItemsArtist());
                        cursoradapter.sort(MyApp.getPref().getInt(getString(R.string.pref_artist_sort_by), Constants.SORT_BY.NAME));
                        break;

                    case Constants.FRAGMENT_STATUS.ALBUM_FRAGMENT:
                        cursoradapter = new MainLibraryAdapter(FragmentLibrary.this, getContext()
                                , MusicLibrary.getInstance().getDataItemsForAlbums());
                        cursoradapter.sort(MyApp.getPref().getInt(getString(R.string.pref_album_sort_by), Constants.SORT_BY.NAME));
                        break;

                    case Constants.FRAGMENT_STATUS.GENRE_FRAGMENT:
                        cursoradapter = new MainLibraryAdapter(FragmentLibrary.this, getContext()
                                , MusicLibrary.getInstance().getDataItemsForGenres());
                        cursoradapter.sort(MyApp.getPref().getInt(getString(R.string.pref_genre_sort_by), Constants.SORT_BY.NAME));
                        break;
                }

                notifyDataSetChanges();
                mRecyclerView.setAdapter(cursoradapter);
                if (isArtistTabActive()) {
                    activateArtistTabFetching();
                }
            }
        };

    }

    @Override
    public void onDestroy() {
        if (cursoradapter != null) {
            cursoradapter.clear();
            cursoradapter = null;
        }
        super.onDestroy();
    }

    @Override
    public void onDestroyView() {
        cancelPendingArtistFetchSync();
        if (mRecyclerView != null && artistRecyclerLayoutChangeListener != null) {
            mRecyclerView.removeOnLayoutChangeListener(artistRecyclerLayoutChangeListener);
            artistRecyclerLayoutChangeListener = null;
        }
        if (appBarLayout != null && appBarOffsetChangedListener != null) {
            appBarLayout.removeOnOffsetChangedListener(appBarOffsetChangedListener);
            appBarOffsetChangedListener = null;
            appBarLayout = null;
        }
        if (hostViewPager != null && hostViewPagerPageChangeListener != null) {
            hostViewPager.removeOnPageChangeListener(hostViewPagerPageChangeListener);
            hostViewPagerPageChangeListener = null;
            hostViewPager = null;
        }
        lastAppBarVerticalOffset = Integer.MIN_VALUE;
        hostViewPagerScrollState = ViewPager.SCROLL_STATE_IDLE;
        super.onDestroyView();
        mRecyclerView.setAdapter(null);
        if (cursoradapter != null) {
            cursoradapter.clear();
            cursoradapter = null;
        }
    }

    public void filter(String s) {
        if (cursoradapter != null) {
            cursoradapter.filter(s);
            if (isArtistTabActive()) {
                scheduleVisibleArtistFetchSync(0L);
            }
        }
    }

    public void notifyDataSetChanges() {
        if (cursoradapter != null) {
            cursoradapter.notifyDataSetChanged();
            if (isArtistTabActive()) {
                scheduleVisibleArtistFetchSync(0L);
            }
        }
    }

    @Override
    @SuppressWarnings("deprecation")
    public void setUserVisibleHint(boolean isVisibleToUser) {
        super.setUserVisibleHint(isVisibleToUser);
        if (status != Constants.FRAGMENT_STATUS.ARTIST_FRAGMENT) {
            return;
        }
        if (isVisibleToUser) {
            activateArtistTabFetching();
        } else {
            deactivateArtistTabFetching();
        }
    }

    @Override
    public void onResume() {
        super.onResume();
        LocalBroadcastManager.getInstance(getContext()).registerReceiver(mRefreshLibraryReceiver
                , new IntentFilter(Constants.ACTION.REFRESH_LIB));
        if (status == Constants.FRAGMENT_STATUS.ARTIST_FRAGMENT) {
            if (getUserVisibleHint()) {
                activateArtistTabFetching();
            } else {
                deactivateArtistTabFetching();
            }
        }
    }

    @Override
    public void onStop() {
        super.onStop();
    }

    @Override
    public void onPause() {
        super.onPause();
        LocalBroadcastManager.getInstance(getContext()).unregisterReceiver(mRefreshLibraryReceiver);
        deactivateArtistTabFetching();
    }

    @Override
    public void onStart() {
        super.onStart();
    }

    @Override
    public View onCreateView(@NonNull final LayoutInflater inflater, ViewGroup container,
                             Bundle savedInstanceState) {
        View layout = inflater.inflate(R.layout.fragment_library, container, false);

        mRecyclerView = layout.findViewById(R.id.recyclerviewList);

        FastScroller fastScroller = layout.findViewById(R.id.fastscroller);
        fastScroller.setRecyclerView(mRecyclerView);

        initializeAdapter(status);

        float offsetPx = getResources().getDimension(R.dimen.bottom_offset_dp);
        boolean isTwoColGrid = status == Constants.FRAGMENT_STATUS.ARTIST_FRAGMENT
                || status == Constants.FRAGMENT_STATUS.GENRE_FRAGMENT;
        if (isTwoColGrid) {
            int spacingPx = Math.round(TypedValue.applyDimension(
                    TypedValue.COMPLEX_UNIT_DIP, 10f, getResources().getDisplayMetrics()));
            int gridBottomPaddingPx = Math.round(TypedValue.applyDimension(
                    TypedValue.COMPLEX_UNIT_DIP, 84f, getResources().getDisplayMetrics()));
            mRecyclerView.addItemDecoration(new GridSpacingItemDecoration(2, spacingPx, true));
            mRecyclerView.setClipToPadding(false);
            mRecyclerView.setPadding(0, 0, 0, gridBottomPaddingPx);
            mRecyclerView.setLayoutManager(new WrapContentGridLayoutManager(getActivity(), 2));
        } else {
            BottomOffsetDecoration bottomOffsetDecoration = new BottomOffsetDecoration((int) offsetPx);
            mRecyclerView.addItemDecoration(bottomOffsetDecoration);
            mRecyclerView.setLayoutManager(new WrapContentLinearLayoutManager(getActivity()));
        }
        mRecyclerView.setHasFixedSize(true);
        mRecyclerView.addOnScrollListener(new RecyclerView.OnScrollListener() {
            @Override
            public void onScrolled(RecyclerView recyclerView, int dx, int dy) {
                if (getActivity() instanceof ActivityMain) {
                    if (dy > 0) {
                        ((ActivityMain) getActivity()).hideFab(true);
                    } else {
                        ((ActivityMain) getActivity()).hideFab(false);
                    }
                }
                if (isArtistTabActive()
                        && (dx != 0 || dy != 0)
                        && recyclerView.getScrollState() == RecyclerView.SCROLL_STATE_IDLE) {
                    cursoradapter.clearPendingArtistFetches();
                    scheduleVisibleArtistFetchSync(ARTIST_VISIBLE_SYNC_DEBOUNCE_MS);
                }
            }

            @Override
            public void onScrollStateChanged(RecyclerView recyclerView, int newState) {
                if (newState == RecyclerView.SCROLL_STATE_IDLE && getActivity() instanceof ActivityMain) {
                    ((ActivityMain) getActivity()).hideFab(false);
                }
                if (isArtistTabActive()) {
                    if (newState == RecyclerView.SCROLL_STATE_IDLE) {
                        scheduleVisibleArtistFetchSync(0L);
                    } else {
                        cancelPendingArtistFetchSync();
                        cursoradapter.clearPendingArtistFetches();
                    }
                }

                super.onScrollStateChanged(recyclerView, newState);
            }
        });

        if (status == Constants.FRAGMENT_STATUS.ARTIST_FRAGMENT) {
            artistRecyclerLayoutChangeListener = (v, left, top, right, bottom, oldLeft, oldTop, oldRight, oldBottom) -> {
                if (isArtistTabActive()
                        && hostViewPagerScrollState == ViewPager.SCROLL_STATE_IDLE
                        && mRecyclerView.getScrollState() == RecyclerView.SCROLL_STATE_IDLE) {
                    scheduleVisibleArtistFetchSync(0L);
                }
            };
            mRecyclerView.addOnLayoutChangeListener(artistRecyclerLayoutChangeListener);

            if (getActivity() != null) {
                appBarLayout = getActivity().findViewById(R.id.app_bar_layout);
                if (appBarLayout != null) {
                    appBarOffsetChangedListener = (layoutBar, verticalOffset) -> {
                        if (verticalOffset == lastAppBarVerticalOffset) {
                            return;
                        }
                        lastAppBarVerticalOffset = verticalOffset;
                        if (isArtistTabActive()
                                && hostViewPagerScrollState == ViewPager.SCROLL_STATE_IDLE
                                && mRecyclerView.getScrollState() == RecyclerView.SCROLL_STATE_IDLE) {
                            scheduleVisibleArtistFetchSync(ARTIST_VISIBLE_SYNC_DEBOUNCE_MS);
                        }
                    };
                    appBarLayout.addOnOffsetChangedListener(appBarOffsetChangedListener);
                }

                hostViewPager = getActivity().findViewById(R.id.viewpager);
                if (hostViewPager != null) {
                    hostViewPagerPageChangeListener = new ViewPager.SimpleOnPageChangeListener() {
                        @Override
                        public void onPageScrollStateChanged(int state) {
                            hostViewPagerScrollState = state;
                            if (!isArtistTabActive()) {
                                return;
                            }
                            if (state == ViewPager.SCROLL_STATE_IDLE) {
                                scheduleVisibleArtistFetchSync(0L);
                            } else {
                                cancelPendingArtistFetchSync();
                                cursoradapter.clearPendingArtistFetches();
                            }
                        }
                    };
                    hostViewPager.addOnPageChangeListener(hostViewPagerPageChangeListener);
                }
            }
        }

        return layout;
    }

    public void initializeAdapter(int status) {
        Log.d("FragmentLibrary", "initializeAdapter: ");
        if (cursoradapter != null) {
            cursoradapter.clear();
        }
        switch (status) {
            case Constants.FRAGMENT_STATUS.TITLE_FRAGMENT:
                cursoradapter = new MainLibraryAdapter(FragmentLibrary.this, getContext()
                        , new ArrayList<>(MusicLibrary.getInstance().getDataItemsForTracks().values()));
                cursoradapter.sort(MyApp.getPref().getInt(getString(R.string.pref_tracks_sort_by), Constants.SORT_BY.NAME));
                break;

            case Constants.FRAGMENT_STATUS.ARTIST_FRAGMENT:
                recordArtistTabState();
                cursoradapter = new MainLibraryAdapter(FragmentLibrary.this, getContext()
                        , MusicLibrary.getInstance().getDataItemsArtist());
                cursoradapter.sort(MyApp.getPref().getInt(getString(R.string.pref_artist_sort_by), Constants.SORT_BY.NAME));
                break;

            case Constants.FRAGMENT_STATUS.ALBUM_FRAGMENT:
                cursoradapter = new MainLibraryAdapter(FragmentLibrary.this, getContext()
                        , MusicLibrary.getInstance().getDataItemsForAlbums());
                cursoradapter.sort(MyApp.getPref().getInt(getString(R.string.pref_album_sort_by), Constants.SORT_BY.NAME));
                break;

            case Constants.FRAGMENT_STATUS.GENRE_FRAGMENT:
                cursoradapter = new MainLibraryAdapter(FragmentLibrary.this, getContext()
                        , MusicLibrary.getInstance().getDataItemsForGenres());
                cursoradapter.sort(MyApp.getPref().getInt(getString(R.string.pref_genre_sort_by), Constants.SORT_BY.NAME));
                break;
        }

        Log.v("FragmentLibrary", "item count " + cursoradapter.getItemCount());
        //cursoradapter.setHasStableIds(true);
        mRecyclerView.setAdapter(cursoradapter);
    }

    public void sort(int sort_id) {
        if (cursoradapter != null) {
            cursoradapter.sort(sort_id);
            if (isArtistTabActive()) {
                scheduleVisibleArtistFetchSync(0L);
            }
        }
    }

    public void updateItem(int position, String... param) {
        if (cursoradapter != null) {
            cursoradapter.updateItem(position, param);
        }
    }

    //for catching exception generated by recycler view which was causing abend, no other way to handle this
    class WrapContentLinearLayoutManager extends LinearLayoutManager {
        WrapContentLinearLayoutManager(Context context) {
            super(context);
        }

        //... constructor
        @Override
        public void onLayoutChildren(RecyclerView.Recycler recycler, RecyclerView.State state) {
            try {
                super.onLayoutChildren(recycler, state);
            } catch (IndexOutOfBoundsException e) {
            }
        }
    }

    class WrapContentGridLayoutManager extends GridLayoutManager {
        WrapContentGridLayoutManager(Context context, int spanCount) {
            super(context, spanCount);
        }

        @Override
        public void onLayoutChildren(RecyclerView.Recycler recycler, RecyclerView.State state) {
            try {
                super.onLayoutChildren(recycler, state);
            } catch (IndexOutOfBoundsException ignored) {
            }
        }
    }
}

