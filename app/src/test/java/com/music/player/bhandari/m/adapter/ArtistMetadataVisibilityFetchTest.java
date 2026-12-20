package com.music.player.bhandari.m.adapter;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertTrue;

import android.app.Activity;
import android.view.View;
import android.view.ViewGroup;
import android.widget.FrameLayout;

import androidx.annotation.NonNull;
import androidx.recyclerview.widget.GridLayoutManager;
import androidx.recyclerview.widget.RecyclerView;

import com.music.player.bhandari.m.MyApp;
import com.music.player.bhandari.m.activity.FragmentLibrary;
import com.music.player.bhandari.m.model.Constants;
import com.music.player.bhandari.m.model.MusicLibrary;
import com.music.player.bhandari.m.model.dataItem;
import com.music.player.bhandari.m.qlyrics.LyricsAndArtistInfo.ArtistInfo.ArtistInfo;

import org.junit.After;
import org.junit.Before;
import org.junit.Test;
import org.junit.runner.RunWith;
import org.robolectric.Robolectric;
import org.robolectric.RobolectricTestRunner;
import org.robolectric.RuntimeEnvironment;
import org.robolectric.annotation.Config;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.Collections;
import java.util.List;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.TimeUnit;

@RunWith(RobolectricTestRunner.class)
@Config(sdk = 35)
public class ArtistMetadataVisibilityFetchTest {

    private MainLibraryAdapter adapter;

    @Before
    public void setUp() {
        MyApp.getPref().edit().clear().commit();
        MusicLibrary.getInstance().getArtistUrls().clear();
    }

    @After
    public void tearDown() {
        if (adapter != null) {
            adapter.clear();
            adapter = null;
        }
        MusicLibrary.getInstance().getArtistUrls().clear();
    }

    private FragmentLibrary createArtistFragmentStub() {
        return new FragmentLibrary() {
            @Override
            public int getStatus() {
                return Constants.FRAGMENT_STATUS.ARTIST_FRAGMENT;
            }
        };
    }

    private ArrayList<dataItem> createArtists(int count) {
        ArrayList<dataItem> items = new ArrayList<>();
        for (int i = 0; i < count; i++) {
            items.add(new dataItem(i + 1L, "Artist " + i, 5, 2));
        }
        return items;
    }

    private ArtistInfo positiveInfo(String artistName) {
        ArtistInfo info = new ArtistInfo(artistName);
        info.setCorrectedArtist(artistName);
        info.setFlag(ArtistInfo.POSITIVE);
        info.setImageUrl("https://example.com/" + artistName.replace(" ", "_") + ".jpg");
        return info;
    }

    @Test
    public void fetchesVisibleArtistsInTopToBottomOrderOnly() throws Exception {
        FragmentLibrary fragment = createArtistFragmentStub();
        adapter = new MainLibraryAdapter(fragment, RuntimeEnvironment.getApplication(), createArtists(10));

        List<String> fetchedArtists = Collections.synchronizedList(new ArrayList<>());
        CountDownLatch expectedFetches = new CountDownLatch(4);

        adapter.setArtistFetchDependenciesForTesting(
                (filteredArtist, trackItem) -> {
                    fetchedArtists.add(trackItem.getArtist());
                    MusicLibrary.getInstance().putArtistUrl(trackItem.getArtist(), "https://example.com/" + filteredArtist);
                    expectedFetches.countDown();
                    return positiveInfo(trackItem.getArtist());
                },
                trackItem -> null,
                0L
        );

        adapter.resumeArtistImageFetching();
        adapter.syncVisibleArtistFetches(Arrays.asList(0, 1, 2, 3));

        assertTrue("Timed out waiting for visible artist fetches", expectedFetches.await(5, TimeUnit.SECONDS));
        Thread.sleep(100);

        assertEquals(
                Arrays.asList("Artist 0", "Artist 1", "Artist 2", "Artist 3"),
                fetchedArtists
        );
    }

    @Test
    public void doesNotFetchWhilePausedOrDuringOnBindViewHolder() throws Exception {
        FragmentLibrary fragment = createArtistFragmentStub();
        adapter = new MainLibraryAdapter(fragment, RuntimeEnvironment.getApplication(), createArtists(6));

        List<String> fetchedArtists = Collections.synchronizedList(new ArrayList<>());
        adapter.setArtistFetchDependenciesForTesting(
                (filteredArtist, trackItem) -> {
                    fetchedArtists.add(trackItem.getArtist());
                    return positiveInfo(trackItem.getArtist());
                },
                trackItem -> null,
                0L
        );

        // Adapter starts paused by default (e.g., offscreen ViewPager tab).
        adapter.syncVisibleArtistFetches(Arrays.asList(0, 1, 2, 3));

        // Even after resuming, binding offscreen/prefetched ViewHolders must not enqueue fetches.
        adapter.resumeArtistImageFetching();
        FrameLayout parent = new FrameLayout(RuntimeEnvironment.getApplication());
        MainLibraryAdapter.MyViewHolder holder = adapter.onCreateViewHolder(parent, 0);
        adapter.onBindViewHolder(holder, 4);
        adapter.onBindViewHolder(holder, 5);

        Thread.sleep(200);
        assertTrue("Expected zero fetches when paused or from onBindViewHolder, got: " + fetchedArtists,
                fetchedArtists.isEmpty());
    }

    @Test
    public void scrollingAwaySkipsOffscreenQueuedArtistsAndRetriesWhenScrolledBack() throws Exception {
        FragmentLibrary fragment = createArtistFragmentStub();
        adapter = new MainLibraryAdapter(fragment, RuntimeEnvironment.getApplication(), createArtists(8));

        List<String> fetchedArtists = Collections.synchronizedList(new ArrayList<>());
        CountDownLatch firstStarted = new CountDownLatch(1);
        CountDownLatch releaseFirst = new CountDownLatch(1);
        CountDownLatch afterScrollDone = new CountDownLatch(3); // Artist 0, Artist 4, Artist 5
        CountDownLatch afterScrollBackDone = new CountDownLatch(5); // + Artist 1, Artist 2

        adapter.setArtistFetchDependenciesForTesting(
                (filteredArtist, trackItem) -> {
                    String artist = trackItem.getArtist();
                    fetchedArtists.add(artist);
                    if ("Artist 0".equals(artist)) {
                        firstStarted.countDown();
                        try {
                            releaseFirst.await(5, TimeUnit.SECONDS);
                        } catch (InterruptedException ignored) {
                            Thread.currentThread().interrupt();
                        }
                    }
                    MusicLibrary.getInstance().putArtistUrl(artist, "https://example.com/" + filteredArtist);
                    afterScrollDone.countDown();
                    afterScrollBackDone.countDown();
                    return positiveInfo(artist);
                },
                trackItem -> null,
                0L
        );

        adapter.resumeArtistImageFetching();
        adapter.syncVisibleArtistFetches(Arrays.asList(0, 1, 2, 3));

        assertTrue("Artist 0 did not start fetching", firstStarted.await(5, TimeUnit.SECONDS));

        // Simulate user scrolling down so [1, 2, 3] leave the screen and [4, 5] become visible.
        adapter.syncVisibleArtistFetches(Arrays.asList(4, 5));
        releaseFirst.countDown();

        assertTrue("Timed out waiting for post-scroll visible fetches", afterScrollDone.await(5, TimeUnit.SECONDS));
        Thread.sleep(100);

        assertEquals(
                Arrays.asList("Artist 0", "Artist 4", "Artist 5"),
                fetchedArtists
        );

        // Scroll back to [1, 2]: previously skipped offscreen artists should now fetch in top-to-bottom order.
        adapter.syncVisibleArtistFetches(Arrays.asList(1, 2));
        assertTrue("Timed out waiting for scrolled-back artist fetches", afterScrollBackDone.await(5, TimeUnit.SECONDS));
        Thread.sleep(100);

        assertEquals(
                Arrays.asList("Artist 0", "Artist 4", "Artist 5", "Artist 1", "Artist 2"),
                fetchedArtists
        );
    }

    @Test
    public void pausingCancelsPendingVisibleFetches() throws Exception {
        FragmentLibrary fragment = createArtistFragmentStub();
        adapter = new MainLibraryAdapter(fragment, RuntimeEnvironment.getApplication(), createArtists(4));

        List<String> fetchedArtists = Collections.synchronizedList(new ArrayList<>());
        CountDownLatch firstStarted = new CountDownLatch(1);
        CountDownLatch releaseFirst = new CountDownLatch(1);

        adapter.setArtistFetchDependenciesForTesting(
                (filteredArtist, trackItem) -> {
                    String artist = trackItem.getArtist();
                    fetchedArtists.add(artist);
                    if ("Artist 0".equals(artist)) {
                        firstStarted.countDown();
                        try {
                            releaseFirst.await(5, TimeUnit.SECONDS);
                        } catch (InterruptedException ignored) {
                            Thread.currentThread().interrupt();
                        }
                    }
                    return positiveInfo(artist);
                },
                trackItem -> null,
                0L
        );

        adapter.resumeArtistImageFetching();
        adapter.syncVisibleArtistFetches(Arrays.asList(0, 1, 2, 3));
        assertTrue("Artist 0 did not start fetching", firstStarted.await(5, TimeUnit.SECONDS));

        adapter.pauseArtistImageFetching();
        releaseFirst.countDown();
        Thread.sleep(150);

        assertEquals(Collections.singletonList("Artist 0"), fetchedArtists);
    }

    @Test
    public void collectVisibleAdapterPositionsExcludesRowsClippedBelowViewport() {
        Activity activity = Robolectric.buildActivity(Activity.class).setup().get();

        // Outer viewport mimics CoordinatorLayout window height (400px).
        FrameLayout viewport = new FrameLayout(activity);
        viewport.setClipChildren(true);
        activity.setContentView(viewport, new ViewGroup.LayoutParams(400, 400));

        // RecyclerView is full-height (400px) but shifted down by 200px (like AppBarLayout expanded),
        // leaving only top 200px (rows 0 and 1, each 100px tall -> positions 0..3) actually visible,
        // while rows 2 and 3 (positions 4..7) are laid out below the visible viewport bottom.
        RecyclerView recyclerView = new RecyclerView(activity);
        recyclerView.setLayoutManager(new GridLayoutManager(activity, 2));
        recyclerView.setAdapter(new FixedHeightGridAdapter(10, 100));

        FrameLayout.LayoutParams lp = new FrameLayout.LayoutParams(400, 400);
        lp.topMargin = 200;
        viewport.addView(recyclerView, lp);

        viewport.measure(
                View.MeasureSpec.makeMeasureSpec(400, View.MeasureSpec.EXACTLY),
                View.MeasureSpec.makeMeasureSpec(400, View.MeasureSpec.EXACTLY)
        );
        viewport.layout(0, 0, 400, 400);

        // LayoutManager itself considers positions 0..7 laid out inside RecyclerView's own 400px height,
        // even though positions 4..7 fall below viewport bottom (y = 400..600).
        GridLayoutManager lm = (GridLayoutManager) recyclerView.getLayoutManager();
        assertEquals(0, lm.findFirstVisibleItemPosition());
        assertEquals(7, lm.findLastVisibleItemPosition());

        List<Integer> visiblePositions = FragmentLibrary.collectVisibleAdapterPositions(recyclerView);
        assertEquals(Arrays.asList(0, 1, 2, 3), visiblePositions);
    }

    private static final class FixedHeightGridAdapter extends RecyclerView.Adapter<FixedHeightGridAdapter.SimpleHolder> {
        private final int count;
        private final int itemHeightPx;

        FixedHeightGridAdapter(int count, int itemHeightPx) {
            this.count = count;
            this.itemHeightPx = itemHeightPx;
        }

        @NonNull
        @Override
        public SimpleHolder onCreateViewHolder(@NonNull ViewGroup parent, int viewType) {
            View v = new View(parent.getContext());
            v.setLayoutParams(new RecyclerView.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, itemHeightPx));
            return new SimpleHolder(v);
        }

        @Override
        public void onBindViewHolder(@NonNull SimpleHolder holder, int position) {
        }

        @Override
        public int getItemCount() {
            return count;
        }

        static final class SimpleHolder extends RecyclerView.ViewHolder {
            SimpleHolder(@NonNull View itemView) {
                super(itemView);
            }
        }
    }
}
