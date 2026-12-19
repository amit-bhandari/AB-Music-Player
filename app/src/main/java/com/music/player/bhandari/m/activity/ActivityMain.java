package com.music.player.bhandari.m.activity;

import android.annotation.SuppressLint;
import android.app.ActivityOptions;
import android.content.ActivityNotFoundException;
import android.content.BroadcastReceiver;
import android.content.Context;
import android.content.DialogInterface;
import android.content.Intent;
import android.content.IntentFilter;
import android.content.pm.PackageInfo;
import android.content.pm.PackageManager;
import android.content.res.ColorStateList;
import android.graphics.Bitmap;
import android.net.Uri;
import android.os.Build;
import android.os.Bundle;
import android.os.Handler;
import android.os.SystemClock;
import android.text.Editable;
import android.text.InputType;
import android.text.TextWatcher;
import android.util.Log;
import android.view.Gravity;
import android.view.KeyEvent;
import android.view.LayoutInflater;
import android.view.Menu;
import android.view.MenuInflater;
import android.view.MenuItem;
import android.view.MotionEvent;
import android.view.View;
import android.view.ViewGroup;
import android.view.animation.Animation;
import android.view.animation.AnimationUtils;
import android.view.inputmethod.InputMethodManager;
import android.widget.EditText;
import android.widget.ImageView;
import android.widget.LinearLayout;
import android.widget.ProgressBar;
import android.widget.RatingBar;
import android.widget.SeekBar;
import android.widget.TextView;
import android.widget.Toast;

import androidx.activity.OnBackPressedCallback;
import androidx.annotation.NonNull;
import androidx.appcompat.app.ActionBarDrawerToggle;
import androidx.appcompat.app.AppCompatActivity;
import androidx.appcompat.view.ActionMode;
import androidx.appcompat.widget.PopupMenu;
import androidx.appcompat.widget.Toolbar;
import androidx.core.app.ActivityCompat;
import androidx.core.content.ContextCompat;
import androidx.core.view.GravityCompat;
import androidx.drawerlayout.widget.DrawerLayout;
import androidx.fragment.app.Fragment;
import androidx.fragment.app.FragmentManager;
import androidx.fragment.app.FragmentPagerAdapter;
import androidx.localbroadcastmanager.content.LocalBroadcastManager;
import androidx.viewpager.widget.ViewPager;

import com.afollestad.materialdialogs.DialogAction;
import com.afollestad.materialdialogs.MaterialDialog;
import com.bumptech.glide.DrawableRequestBuilder;
import com.bumptech.glide.Glide;
import com.bumptech.glide.load.engine.DiskCacheStrategy;
import com.bumptech.glide.load.resource.drawable.GlideDrawable;
import com.bumptech.glide.request.RequestListener;
import com.bumptech.glide.request.animation.GlideAnimation;
import com.bumptech.glide.request.target.SimpleTarget;
import com.bumptech.glide.request.target.Target;
import com.bumptech.glide.signature.StringSignature;
import com.getkeepsafe.taptargetview.TapTarget;
import com.getkeepsafe.taptargetview.TapTargetView;
import com.google.android.gms.auth.api.signin.GoogleSignInAccount;
import com.google.android.gms.auth.api.signin.GoogleSignInOptions;
import com.google.android.gms.common.ConnectionResult;
import com.google.android.gms.common.api.CommonStatusCodes;
import com.google.android.gms.common.api.GoogleApiClient;
import com.google.android.gms.common.api.ResultCallback;
import com.google.android.gms.common.api.Status;
import com.google.android.material.appbar.AppBarLayout;
import com.google.android.material.floatingactionbutton.FloatingActionButton;
import com.google.android.material.internal.NavigationMenuView;
import com.google.android.material.navigation.NavigationView;
import com.google.android.material.snackbar.Snackbar;
import com.google.android.material.tabs.TabLayout;
import com.google.firebase.analytics.FirebaseAnalytics;
import com.google.firebase.remoteconfig.FirebaseRemoteConfig;
import com.music.player.bhandari.m.MyApp;
import com.music.player.bhandari.m.R;
import com.music.player.bhandari.m.UIElementHelper.ColorHelper;
import com.music.player.bhandari.m.UIElementHelper.MyDialogBuilder;
import com.music.player.bhandari.m.UIElementHelper.TypeFaceHelper;
import com.music.player.bhandari.m.customViews.RoundedImageView;
import com.music.player.bhandari.m.equalizer.EqualizerHelper;
import com.music.player.bhandari.m.model.Constants;
import com.music.player.bhandari.m.model.MusicLibrary;
import com.music.player.bhandari.m.model.PlaylistManager;
import com.music.player.bhandari.m.service.PlayerService;
import com.music.player.bhandari.m.utils.AppLaunchCountManager;
import com.music.player.bhandari.m.utils.SignUp;
import com.music.player.bhandari.m.utils.UtilityFun;

import java.io.File;
import java.util.ArrayList;
import java.util.List;
import java.util.StringTokenizer;

import butterknife.BindView;
import butterknife.ButterKnife;
import io.github.inflationx.viewpump.ViewPumpContextWrapper;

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

public class ActivityMain extends AppCompatActivity
        implements ActionMode.Callback, NavigationView.OnNavigationItemSelectedListener, View.OnClickListener
        , PopupMenu.OnMenuItemClickListener, GoogleApiClient.OnConnectionFailedListener {

    private int RC_LOGIN = 100;

    final static String FB_URL = "http://www.facebook.com/abmusicoffline/";
    final static String WEBSITE = "http://www.thetechguru.in";
    final static String GITHUB = "https://github.com/amit-bhandari/AB-Music-Player";
    final static String INSTA_WEBSITE = "https://www.instagram.com/ab_music__/?hl=en";
    final static String LYRIC_CARD_GIF = "https://media.giphy.com/media/2w6JlMibDu9ZL9xVuB/giphy.gif";
    final static String SAMPLE_LYRIC_CARD_URL = "https://amit-bhandari.github.io/photos/app-assets/lyric_card.webp";
    final static String AB_REMOTE_WALL_URL = "https://play.google.com/store/apps/details?id=in.thetechguru.walle.remote.abremotewallpaperchanger&hl=en";

    private long mLastClickTime = 0;

    //to receive broadcast to update mini player
    private BroadcastReceiver mReceiverForMiniPLayerUpdate;
    private BroadcastReceiver mReceiverForLibraryRefresh;


    public static final String NOTIFY_BACK_PRESSED = "BACK_PRESSED";

    @BindView(R.id.viewpager)
    ViewPager viewPager;
    private ViewPagerAdapter viewPagerAdapter;
    @BindView(R.id.play_pause_mini_player)
    ImageView buttonPlay;
    @BindView(R.id.next_mini_plaayrer)
    ImageView buttonNext;
    @BindView(R.id.album_art_mini_player)
    ImageView albumArt;
    @BindView(R.id.song_name_mini_player)
    TextView songNameMiniPlayer;
    @BindView(R.id.artist_mini_player)
    TextView artistNameMiniPlayer;
    @BindView(R.id.mini_player)
    View miniPlayer;
    @BindView(R.id.nav_view)
    NavigationView navigationView;
    @BindView(R.id.drawer_bg)
    ImageView navViewBack;
    @BindView(R.id.fab_right_side)
    FloatingActionButton fab_right_side;
    @BindView(R.id.fab_lock)
    FloatingActionButton fab_lock;
    //private SeekBar seekBar;
    @BindView(R.id.root_view_main_activity)
    View rootView;
    @BindView(R.id.album_art_mini_player_wrapper)
    View miniPlayerWrapper;
    @BindView(R.id.overlay_for_gradient)
    View gradientOverlay;
    @BindView(R.id.overlay_for_custom_background)
    View customBackOverlay;


    //bind player service
    private PlayerService playerService;
    //search box related things
    private MenuItem mSearchAction;
    private boolean isSearchOpened = false;
    private EditText editSearch;
    private String searchQuery = "";
    private Handler mHandler = new Handler();
    private InputMethodManager imm;

    private String currentPageSort = ""; //holds the value for pref id for current page sort by

    private GoogleApiClient mGoogleApiClient;
    private static final int RC_SIGN_IN = 7;

    //tab sequence
    int[] savedTabSeqInt = {0, 1, 2, 3, 4, 5};

    private boolean backPressedOnce = false;

    @Override
    protected void onNewIntent(Intent intent) {
        setIntent(intent);
        //go to tracks tab when clicked on add button in playlist section
        int i = intent.getIntExtra("move_to_tab", -1);

        int currentItemToBeSet = 0;
        for (int tab : savedTabSeqInt) {
            if (tab == i) {
                break;
            }
            currentItemToBeSet++;
        }

        if (viewPager != null && i != -1) {
            viewPager.setCurrentItem(currentItemToBeSet);
        }

        boolean b = intent.getBooleanExtra("refresh", false);
        if (b) {
            //data changed in edit track info activity, update item
            String originalTitle = intent.getStringExtra("originalTitle");
            int position = intent.getIntExtra("position", -1);
            String title = intent.getStringExtra("title");
            String artist = intent.getStringExtra("artist");
            String album = intent.getStringExtra("album");

            if (playerService.getCurrentTrack().getTitle().equals(originalTitle)) {
                //current song is playing, update  track item
                playerService.updateTrackItem(playerService.getCurrentTrackPosition(), playerService.getCurrentTrack().getId(), title, artist, album);
                playerService.PostNotification();
                updateUI(false);
            }

            if (viewPagerAdapter.getItem(viewPager.getCurrentItem()) instanceof FragmentAlbumLibrary) {
                //this should not happen
            } else if (viewPagerAdapter.getItem(viewPager.getCurrentItem()) instanceof FragmentLibrary) {
                ((FragmentLibrary) viewPagerAdapter.getItem(viewPager.getCurrentItem()))
                        .updateItem(position, title, artist, album);
            }

        }

        super.onNewIntent(intent);
    }


    @SuppressLint({"RestrictedApi", "ClickableViewAccessibility"})
    @Override
    protected void onCreate(final Bundle savedInstanceState) {

        super.onCreate(savedInstanceState);
        //bind music service
        //startService(new Intent(this,playerService.class));

        ColorHelper.setStatusBarGradiant(this);
        //if player service not running, kill the app
        playerService = MyApp.getService();
        if (playerService == null) {
            restartAppPreservingLaunchExtras();
            finish();
            return;
        }

        int themeSelector = MyApp.getPref().getInt(getString(R.string.pref_theme), Constants.PRIMARY_COLOR.LIGHT);
        switch (themeSelector) {
            case Constants.PRIMARY_COLOR.DARK:
                setTheme(R.style.AppThemeDark);
                break;

            case Constants.PRIMARY_COLOR.GLOSSY:
                setTheme(R.style.AppThemeDark);
                break;

            case Constants.PRIMARY_COLOR.LIGHT:
                setTheme(R.style.AppThemeLight);
                break;
        }

        //TypeFaceHelper.setDefaultFont(this, "monospace", "DancingScript-Regular.otf");

        setContentView(R.layout.activity_main);

        ButterKnife.bind(this);

        // Obtain the Firebase Analytics instance.
        FirebaseAnalytics firebaseAnalytics = FirebaseAnalytics.getInstance(this);
        //Sets whether analytics collection is enabled for this app on this device.
        firebaseAnalytics.setAnalyticsCollectionEnabled(true);

        //Sets the duration of inactivity that terminates the current session. The default value is 1800000 (30 minutes).
        firebaseAnalytics.setSessionTimeoutDuration(10000);

        navigationView.setNavigationItemSelectedListener(this);
        disableNavigationViewScrollbars();

        setTitle(getString(R.string.abm_title));

        imm = (InputMethodManager) getSystemService(Context.INPUT_METHOD_SERVICE);
        //mHandler = new Handler();

        Toolbar toolbar = findViewById(R.id.toolbar);
        try {
            toolbar.setCollapsible(false);
        } catch (Exception ignored) {

        }
        setSupportActionBar(toolbar);
        if (getSupportActionBar() != null) {
            // Clear Calligraphy3's temporary " " subtitle placeholder cached by ToolbarWidgetWrapper so it isn't restored when exiting search.
            getSupportActionBar().setSubtitle(null);
        }

        mReceiverForMiniPLayerUpdate = new BroadcastReceiver() {
            @Override
            public void onReceive(Context context, Intent intent) {
                Log.d(Constants.TAG, "onReceive: Update UI");
                updateUI(true);
            }
        };

        mReceiverForLibraryRefresh = new BroadcastReceiver() {
            @Override
            public void onReceive(Context context, Intent intent) {
                updateUI(true);
                if (MusicLibrary.getInstance().getDefaultTracklistNew().isEmpty()) {
                    Snackbar.make(rootView, getString(R.string.main_act_empty_lib), Snackbar.LENGTH_SHORT).show();
                }
            }
        };

        miniPlayer.setOnClickListener(this);

        buttonPlay.setOnClickListener(this);
        buttonNext.setOnClickListener(this);

        final DrawerLayout drawer = findViewById(R.id.drawer_layout);
        ActionBarDrawerToggle toggle = new ActionBarDrawerToggle(
                this, drawer, toolbar, R.string.navigation_drawer_open, R.string.navigation_drawer_close) {
            @Override
            public void onDrawerSlide(View drawerView, float slideOffset) {
                super.onDrawerSlide(drawerView, slideOffset);
                Log.d("onDrawerSlide", "onDrawerSlide: " + slideOffset / 2);
                rootView.setTranslationX(slideOffset / 2 * drawerView.getWidth());
                drawer.bringChildToFront(drawerView);
                drawer.requestLayout();
            }
        };
        drawer.addDrawerListener(toggle);
        toggle.syncState();


        //get tab sequence
        final String savedTabSeq = MyApp.getPref().getString(getString(R.string.pref_tab_seq), Constants.TABS.DEFAULT_SEQ);
        StringTokenizer st = new StringTokenizer(savedTabSeq, ",");
        savedTabSeqInt = new int[Constants.TABS.NUMBER_OF_TABS];
        for (int i = 0; i < Constants.TABS.NUMBER_OF_TABS; i++) {
            savedTabSeqInt[i] = Integer.parseInt(st.nextToken());
        }

        // 0 - System default   1 - custom
        int currentMainLbBackground = MyApp.getPref().getInt(getString(R.string.pref_main_library_back), 0);

        switch (currentMainLbBackground) {
            case 0:
                setSystemDefaultBackground();
                break;

            case 1:
                setBlurryBackgroundForMainLib();
                break;
        }

        // 0 - System default   1 - custom
        int navLbBackground = MyApp.getPref().getInt(getString(R.string.pref_nav_library_back), 0);

        switch (navLbBackground) {
            case 0:
                navViewBack.setBackgroundDrawable(ColorHelper.getGradientDrawable());
                break;

            case 1:
                setBlurryBackgroundForNav();
                break;
        }

        setupViewPager(viewPager);
        viewPager.addOnPageChangeListener(new ViewPager.OnPageChangeListener() {
            @Override
            public void onPageScrolled(int position, float positionOffset, int positionOffsetPixels) {

            }

            @Override
            public void onPageSelected(int position) {
                Log.v(Constants.TAG, "position : " + viewPager.getCurrentItem());
                invalidateOptionsMenu();


                if (savedTabSeqInt[position] == Constants.TABS.PLAYLIST) {
                    fab_right_side.setImageDrawable(ContextCompat.getDrawable(ActivityMain.this, R.drawable.ic_add_black_24dp));
                } else {
                    fab_right_side.setImageDrawable(ContextCompat.getDrawable(ActivityMain.this, R.drawable.ic_shuffle_black_24dp));
                }
                if (!searchQuery.equals("")) {
                    try {
                        if (savedTabSeqInt[position] != Constants.TABS.FOLDER
                                && savedTabSeqInt[position] != Constants.TABS.PLAYLIST
                                && savedTabSeqInt[position] != Constants.TABS.ALBUMS) {
                            if (viewPagerAdapter.getItem(position) instanceof FragmentLibrary) {
                                ((FragmentLibrary) viewPagerAdapter.getItem(position))
                                        .filter(String.valueOf(searchQuery));
                            }
                        }
                        if (savedTabSeqInt[position] == Constants.TABS.ALBUMS) {
                            if (viewPagerAdapter.getItem(position) instanceof FragmentAlbumLibrary) {
                                ((FragmentAlbumLibrary) viewPagerAdapter.getItem(position))
                                        .filter(String.valueOf(searchQuery));
                            }
                        }
                        if (savedTabSeqInt[position] == Constants.TABS.FOLDER) {
                            if (viewPagerAdapter.getItem(position) instanceof FragmentFolderLibrary) {
                                ((FragmentFolderLibrary) viewPagerAdapter.getItem(position))
                                        .filter(String.valueOf(searchQuery));
                            }
                        }
                    } catch (Exception ignored) {

                    }
                }
            }

            @Override
            public void onPageScrollStateChanged(int state) {

            }
        });


        TabLayout tabLayout = findViewById(R.id.tabs);
        tabLayout.setupWithViewPager(viewPager);

        // Iterate over all tabs and set the custom view
        for (int i = 0; i < tabLayout.getTabCount(); i++) {
            TabLayout.Tab tab = tabLayout.getTabAt(i);
            if (tab != null) {
                tab.setCustomView(viewPagerAdapter.getTabView(i));
            }
        }

        fab_right_side.setBackgroundTintList(ColorStateList.valueOf(ColorHelper.getWidgetColor()));
        fab_right_side.setOnClickListener(this);

        fab_lock.setBackgroundTintList(ColorStateList.valueOf(ColorHelper.getWidgetColor()));
        fab_lock.setOnClickListener(this);

        if (MyApp.getPref().getBoolean(getString(R.string.pref_hide_lock_button), false)) {
            fab_lock.setVisibility(View.GONE);
        }
        if (MyApp.isLocked()) {
            findViewById(R.id.border_view).setVisibility(View.VISIBLE);
        } else {
            findViewById(R.id.border_view).setVisibility(View.GONE);
        }

        //ask for rating
        AppLaunchCountManager.app_launched(this);

        firstTimeInfoManage();

        setTextAndIconColor();

        getOnBackPressedDispatcher().addCallback(this, new OnBackPressedCallback(true) {
            @Override
            public void handleOnBackPressed() {
                handleBackPressed();
            }
        });
    }

    private void setTextAndIconColor() {
        songNameMiniPlayer.setTextColor(ColorHelper.getPrimaryTextColor());
        artistNameMiniPlayer.setTextColor(ColorHelper.getSecondaryTextColor());
    }

    private void disableNavigationViewScrollbars() {
        if (navigationView != null) {
            @SuppressLint("RestrictedApi") NavigationMenuView navigationMenuView = (NavigationMenuView) navigationView.getChildAt(0);
            if (navigationMenuView != null) {
                navigationMenuView.setVerticalScrollBarEnabled(false);
            }
        }
    }

    private void setSystemDefaultBackground() {
        gradientOverlay.setVisibility(View.VISIBLE);
    }

    public void setBlurryBackgroundForMainLib() {
        customBackOverlay.setVisibility(View.VISIBLE);
        Glide.with(this)
                .load(Uri.fromFile(new File(MyApp.getContext().getFilesDir() + getString(R.string.main_lib_back_custom_image))))
                .signature(new StringSignature(String.valueOf(System.currentTimeMillis())))
                //.placeholder(R.drawable.back2)
                //.centerCrop()
                .into(((ImageView) findViewById(R.id.image_view_view_pager)));
    }

    public void setBlurryBackgroundForNav() {
        Glide.with(this)
                .load(Uri.fromFile(new File(MyApp.getContext().getFilesDir() + getString(R.string.nav_back_custom_image))))
                .signature(new StringSignature(String.valueOf(System.currentTimeMillis())))
                //.placeholder(R.drawable.back1)
                //.centerCrop()
                .into(navViewBack);
    }

    @Override
    protected void attachBaseContext(Context newBase) {
        super.attachBaseContext(ViewPumpContextWrapper.wrap(newBase));
    }

    private void firstTimeInfoManage() {
        if (!MyApp.getPref().getBoolean(getString(R.string.pref_lock_button_info_shown), false)) {
            showInfo(Constants.FIRST_TIME_INFO.MINI_PLAYER);
            return;
        }

        newVersionInfo();

    }

    private void newVersionInfo() {
        int verCode = 0;
        try {
            PackageInfo pInfo = getPackageManager().getPackageInfo(getPackageName(), 0);
            verCode = pInfo.versionCode;

        } catch (PackageManager.NameNotFoundException e) {
            e.printStackTrace();
        }

        //if updating or first install
        if (verCode != 0 && MyApp.getPref().getInt(getString(R.string.pref_version_code), -1) < verCode) {

            MyApp.getPref().edit().putString(getString(R.string.pref_card_image_links), "").apply();
            MaterialDialog dialog = new MyDialogBuilder(this)
                    .title(getString(R.string.main_act_whats_new_title))
                    .content(getString(R.string.whats_new))
                    .positiveText(getString(R.string.okay))
                    .negativeText(getString(R.string.main_act_whats_new_neg))
                    .onNegative(new MaterialDialog.SingleButtonCallback() {
                        @Override
                        public void onClick(@NonNull MaterialDialog dialog, @NonNull DialogAction which) {
                            shareApp();
                        }
                    })
                    .dismissListener(new DialogInterface.OnDismissListener() {
                        @Override
                        public void onDismiss(DialogInterface dialogInterface) {
                            //Toast.makeText(getApplicationContext(), "Artist Information local sync started in background.", Toast.LENGTH_SHORT).show();
                        }
                    })
                    .build();

            //dialog.getWindow().getAttributes().windowAnimations = R.style.MyAnimation_Window;

            dialog.show();

            int baseThemePref = MyApp.getPref().getInt(getString(R.string.pref_theme), Constants.PRIMARY_COLOR.LIGHT);
            if (baseThemePref == Constants.PRIMARY_COLOR.LIGHT) {
                MyApp.getPref().edit().putInt(getString(R.string.pref_theme)
                        , Constants.PRIMARY_COLOR.GLOSSY).apply();
            }

            //MyApp.getPref().edit().putBoolean(getString(R.string.pref_prefer_system_equ),false).apply();

            //check if unknown artist image is cached and remove it
            //@todo remove in next release
            try {
                String CACHE_ART_THUMBS = this.getCacheDir() + "/art_thumbs/";
                String actual_file_path = CACHE_ART_THUMBS + "<unknown>";
                File f = new File(actual_file_path);
                if (f.exists()) {
                    f.delete();
                }
            } catch (Exception ignored) {
            }

            //invalidate spotify key
            MyApp.getPref().edit().putLong("spoty_expiry_time", 0).apply();

        }

        MyApp.getPref().edit().putInt(getString(R.string.pref_version_code), verCode).apply();
    }

    @SuppressLint("WrongViewCast")
    private void showInfo(int first_time_info) {
        if (first_time_info != -1) {
            switch (first_time_info) {
                case Constants.FIRST_TIME_INFO.MINI_PLAYER:
                    TapTargetView.showFor(this,
                            TapTarget.forView(findViewById(R.id.album_art_mini_player),
                                            getString(R.string.mini_player_primary)
                                            , getString(R.string.mini_player_secondary))
                                    .outerCircleColorInt(ColorHelper.getPrimaryColor())
                                    .outerCircleAlpha(0.9f)
                                    .transparentTarget(true)
                                    .titleTextColor(R.color.colorwhite)
                                    .descriptionTextColor(R.color.colorwhite)
                                    .drawShadow(true)
                                    .tintTarget(true),
                            new TapTargetView.Listener() {
                                @Override
                                public void onTargetClick(TapTargetView view) {
                                    super.onTargetClick(view);
                                    view.dismiss(true);
                                }

                                @Override
                                public void onOuterCircleClick(TapTargetView view) {
                                    super.onOuterCircleClick(view);
                                    view.dismiss(true);
                                }

                                @Override
                                public void onTargetDismissed(TapTargetView view, boolean userInitiated) {
                                    super.onTargetDismissed(view, userInitiated);
                                    showNext();
                                }

                                private void showNext() {
                                    MyApp.getPref().edit().putBoolean(getString(R.string.pref_lock_button_info_shown), true).apply();
                                    showInfo(Constants.FIRST_TIME_INFO.SORTING);
                                }
                            });
                    break;

                case Constants.FIRST_TIME_INFO.SORTING:
                    View menuItemView = findViewById(R.id.action_sort); // SAME ID AS MENU ID
                    if (menuItemView == null) {
                        showInfo(Constants.FIRST_TIME_INFO.MINI_PLAYER);
                    } else {
                        TapTargetView.showFor(this,
                                TapTarget.forView(findViewById(R.id.action_sort)
                                                , getString(R.string.sorting_primary)
                                                , getString(R.string.sorting_secondary))
                                        .outerCircleColorInt(ColorHelper.getPrimaryColor())
                                        .outerCircleAlpha(0.9f)
                                        .transparentTarget(true)
                                        .titleTextColor(R.color.colorwhite)
                                        .descriptionTextColor(R.color.colorwhite)
                                        .drawShadow(true)
                                        .tintTarget(true),
                                new TapTargetView.Listener() {
                                    @Override
                                    public void onTargetClick(TapTargetView view) {
                                        super.onTargetClick(view);
                                        view.dismiss(true);
                                    }

                                    @Override
                                    public void onOuterCircleClick(TapTargetView view) {
                                        super.onOuterCircleClick(view);
                                        view.dismiss(true);
                                    }

                                    @Override
                                    public void onTargetDismissed(TapTargetView view, boolean userInitiated) {
                                        super.onTargetDismissed(view, userInitiated);
                                        showNext();
                                    }

                                    private void showNext() {
                                        showInfo(Constants.FIRST_TIME_INFO.MUSIC_LOCK);
                                    }
                                });
                    }

                    break;

                case Constants.FIRST_TIME_INFO.MUSIC_LOCK:
                    TapTargetView.showFor(this,
                            TapTarget.forView(findViewById(R.id.fab_lock)
                                            , getString(R.string.music_lock_primary)
                                            , getString(R.string.music_lock_secondary))
                                    .outerCircleColorInt(ColorHelper.getPrimaryColor())
                                    .outerCircleAlpha(0.9f)
                                    .transparentTarget(true)
                                    .titleTextColor(R.color.colorwhite)
                                    .descriptionTextColor(R.color.colorwhite)
                                    .drawShadow(true)
                                    .tintTarget(true),
                            new TapTargetView.Listener() {
                                @Override
                                public void onTargetClick(TapTargetView view) {
                                    super.onTargetClick(view);
                                }

                                @Override
                                public void onOuterCircleClick(TapTargetView view) {
                                    super.onOuterCircleClick(view);
                                    view.dismiss(true);
                                }

                                @Override
                                public void onTargetDismissed(TapTargetView view, boolean userInitiated) {
                                    super.onTargetDismissed(view, userInitiated);
                                    newVersionInfo();
                                }
                            });
                    break;
            }
        }
    }

    private boolean ValidatePlaylistName(String playlist_name) {

        String pattern = "^[a-zA-Z0-9 ]*$";
        if (playlist_name.matches(pattern)) {
            if (playlist_name.length() > 2) {
                //if playlist starts with digit, not allowed
                if (Character.isDigit(playlist_name.charAt(0))) {
                    Snackbar.make(rootView, getString(R.string.playlist_error_1), Snackbar.LENGTH_SHORT).show();
                    return false;
                }
                return true;
            } else {
                //Toast.makeText(this,"Enter at least 3 characters",Toast.LENGTH_SHORT).show();
                Snackbar.make(rootView, getString(R.string.playlist_error_2), Snackbar.LENGTH_SHORT).show();
                return false;
            }
        } else {
            //Toast.makeText(this,"Only alphanumeric characters allowed",Toast.LENGTH_SHORT).show();
            Snackbar.make(rootView, getString(R.string.playlist_error_3), Snackbar.LENGTH_SHORT).show();
            return false;
        }
    }

    //boolean to to let function know if expand is needed for mini player or not
    //in case of resuming activity, no need to expand mini player
    //even when pressed back from secondary activity, no need to expand
    private void updateUI(boolean expandNeeded) {
        try {
            if (playerService != null) {
                if (playerService.getCurrentTrack() != null) {
                    final Uri uri = MusicLibrary.getInstance().getAlbumArtUri(playerService.getCurrentTrack().getAlbumId());

                    final DrawableRequestBuilder<Uri> request = Glide.with(this)
                            .load(uri)
                            .centerCrop()
                            .crossFade()
                            .diskCacheStrategy(DiskCacheStrategy.ALL);

                    int defaultAlbumArtSetting = MyApp.getPref().getInt(getString(R.string.pref_default_album_art), 0);
                    switch (defaultAlbumArtSetting) {
                        case 0:
                            request
                                    .listener(new RequestListener<Uri, GlideDrawable>() {
                                        @Override
                                        public boolean onException(Exception e, Uri model, Target<GlideDrawable> target, boolean isFirstResource) {
                                            Log.d("AlbumLibraryAdapter", "onException: ");
                                            if (UtilityFun.isConnectedToInternet() &&
                                                    !MyApp.getPref().getBoolean(getString(R.string.pref_data_saver), false)) {
                                                final String url = MusicLibrary.getInstance().getArtistUrls().get(playerService.getCurrentTrack().getArtist());
                                                if (url != null && !url.isEmpty())
                                                    request.load(Uri.parse(url))
                                                            .into(albumArt);
                                                return true;
                                            }
                                            return false;
                                        }

                                        @Override
                                        public boolean onResourceReady(GlideDrawable resource, Uri model, Target<GlideDrawable> target, boolean isFromMemoryCache, boolean isFirstResource) {
                                            return false;
                                        }
                                    })
                                    .placeholder(R.drawable.ic_batman_1);
                            break;

                        case 1:
                            request
                                    .listener(new RequestListener<Uri, GlideDrawable>() {
                                        @Override
                                        public boolean onException(Exception e, Uri model, Target<GlideDrawable> target, boolean isFirstResource) {
                                            Log.d("AlbumLibraryAdapter", "onException: ");
                                            if (UtilityFun.isConnectedToInternet() &&
                                                    !MyApp.getPref().getBoolean(getString(R.string.pref_data_saver), false)) {
                                                final String url = MusicLibrary.getInstance().getArtistUrls().get(playerService.getCurrentTrack().getArtist());
                                                if (url != null && !url.isEmpty())
                                                    request.load(Uri.parse(url))
                                                            .into(albumArt);
                                                return true;
                                            }
                                            return false;
                                        }

                                        @Override
                                        public boolean onResourceReady(GlideDrawable resource, Uri model, Target<GlideDrawable> target, boolean isFromMemoryCache, boolean isFirstResource) {
                                            return false;
                                        }
                                    })
                                    .placeholder(UtilityFun.getDefaultAlbumArtDrawable());
                            break;
                    }

                    request.into(albumArt);

                    if (playerService.getStatus() == PlayerService.PLAYING) {
                        buttonPlay.setImageDrawable(ContextCompat.getDrawable(this, R.drawable.ic_pause_black_24dp));
                    } else {
                        buttonPlay.setImageDrawable(ContextCompat.getDrawable(this, R.drawable.ic_play_arrow_black_24dp));
                    }
                    setTextAndIconColor();

                    songNameMiniPlayer.setText(playerService.getCurrentTrack().getTitle());
                    artistNameMiniPlayer.setText(playerService.getCurrentTrack().getArtist());
                    if (expandNeeded) {
                        ((AppBarLayout) findViewById(R.id.app_bar_layout)).setExpanded(true);
                    }
                }

            } else {
                //this should not happen
                //restart app
                UtilityFun.restartApp();
                finish();
            }
        } catch (Exception ignored) {

        }
    }

    //intitalize view pager with fragments and tab names
    private void setupViewPager(ViewPager viewPager) {

        viewPagerAdapter = new ViewPagerAdapter(getSupportFragmentManager());


        for (int tab : savedTabSeqInt) {
            switch (tab) {
                case Constants.TABS.ALBUMS:
                    Bundle bundle3 = new Bundle();
                    bundle3.putInt("status", Constants.FRAGMENT_STATUS.ALBUM_FRAGMENT);
                    if (!MyApp.getPref().getBoolean(getString(R.string.pref_album_lib_view), true)) {
                        FragmentLibrary musicByAlbumFrag = new FragmentLibrary();
                        musicByAlbumFrag.setArguments(bundle3);
                        viewPagerAdapter.addFragment(musicByAlbumFrag, getString(R.string.tab_album));
                    } else {
                        FragmentAlbumLibrary musicByAlbumFrag = new FragmentAlbumLibrary();
                        musicByAlbumFrag.setArguments(bundle3);
                        viewPagerAdapter.addFragment(musicByAlbumFrag, getString(R.string.tab_album));
                    }
                    break;

                case Constants.TABS.ARTIST:
                    Bundle bundle2 = new Bundle();
                    bundle2.putInt("status", Constants.FRAGMENT_STATUS.ARTIST_FRAGMENT);
                    FragmentLibrary musicByArtistFrag = new FragmentLibrary();
                    musicByArtistFrag.setArguments(bundle2);
                    viewPagerAdapter.addFragment(musicByArtistFrag, getString(R.string.tab_artist));
                    break;

                case Constants.TABS.FOLDER:
                    FragmentFolderLibrary folderFragment = new FragmentFolderLibrary();
                    viewPagerAdapter.addFragment(folderFragment, getString(R.string.tab_folder));
                    break;

                case Constants.TABS.GENRE:
                    Bundle bundle4 = new Bundle();
                    bundle4.putInt("status", Constants.FRAGMENT_STATUS.GENRE_FRAGMENT);
                    FragmentLibrary musicByGenreFrag = new FragmentLibrary();
                    musicByGenreFrag.setArguments(bundle4);
                    viewPagerAdapter.addFragment(musicByGenreFrag, getString(R.string.tab_genre));
                    break;

                case Constants.TABS.PLAYLIST:
                    FragmentPlaylistLibrary playlistFrag = new FragmentPlaylistLibrary();
                    viewPagerAdapter.addFragment(playlistFrag, getString(R.string.tab_playlist));
                    break;

                case Constants.TABS.TRACKS:
                    Bundle bundle1 = new Bundle();
                    bundle1.putInt("status", Constants.FRAGMENT_STATUS.TITLE_FRAGMENT);
                    FragmentLibrary musicByTitleFrag = new FragmentLibrary();
                    musicByTitleFrag.setArguments(bundle1);
                    viewPagerAdapter.addFragment(musicByTitleFrag, getString(R.string.tab_track));
                    break;
            }

        }

        viewPager.setAdapter(viewPagerAdapter);
    }

    private void handleBackPressed() {

        DrawerLayout drawer = findViewById(R.id.drawer_layout);
        int count = getSupportFragmentManager().getBackStackEntryCount();

        if (drawer.isDrawerOpen(GravityCompat.START)) {
            drawer.closeDrawer(GravityCompat.START);
        } else if (count > 0) {
            findViewById(R.id.mini_player).setVisibility(View.VISIBLE);
            getSupportFragmentManager().popBackStack();
        }//see if current fragment is folder fragment, if yes, override onBackPressed with fragments own action
        else if (savedTabSeqInt[viewPager.getCurrentItem()] == Constants.TABS.FOLDER) {
            if (viewPagerAdapter.getItem(viewPager.getCurrentItem()) instanceof FragmentFolderLibrary) {
                Intent intent = new Intent(NOTIFY_BACK_PRESSED);
                LocalBroadcastManager.getInstance(getApplicationContext()).sendBroadcast(intent);
            }
        } else if (isSearchOpened) {
            handleSearch();
        } else {
            if (backPressedOnce) {
                finish();
                return;
            }

            backPressedOnce = true;
            Toast.makeText(this, R.string.press_twice_exit, Toast.LENGTH_SHORT).show();
            mHandler.postDelayed(new Runnable() {
                @Override
                public void run() {
                    backPressedOnce = false;
                }
            }, 2000);
        }
    }

    @Override
    public boolean onCreateOptionsMenu(Menu menu) {
        // Inflate the menu; this adds items to the action bar if it is present.
        getMenuInflater().inflate(R.menu.main, menu);

        if (viewPager != null) {
            if (savedTabSeqInt[viewPager.getCurrentItem()] == Constants.TABS.FOLDER
                    || savedTabSeqInt[viewPager.getCurrentItem()] == Constants.TABS.PLAYLIST) {
                for (int i = 0; i < menu.size(); i++) {
                    if (R.id.action_sort == menu.getItem(i).getItemId()
                    ) {
                        menu.getItem(i).setVisible(false);
                    }
                }
            }
        }


        return true;
    }

    @Override
    public boolean onPrepareOptionsMenu(Menu menu) {
        mSearchAction = menu.findItem(R.id.action_search);
        if (isSearchOpened) {
            mSearchAction.setIcon(ContextCompat.getDrawable(this, R.drawable.ic_close_white_24dp));
        } else {
            mSearchAction.setIcon(ContextCompat.getDrawable(this, R.drawable.ic_search_white_48dp));
        }
        return super.onPrepareOptionsMenu(menu);
    }

    @Override
    public boolean onOptionsItemSelected(MenuItem item) {
        // Handle action bar item clicks here. The action bar will
        // automatically handle clicks on the Home/Up button, so long
        // as you specify a parent activity in AndroidManifest.xml.

        switch (item.getItemId()) {
            case R.id.action_settings:
                startActivity(new Intent(this, ActivitySettings.class)
                        .putExtra("launchedFrom", Constants.PREF_LAUNCHED_FROM.MAIN)
                        .putExtra("ad", true));
                overridePendingTransition(R.anim.slide_in_right, R.anim.slide_out_left);
                finish();
                break;

            case R.id.action_refresh:
                Toast.makeText(this, R.string.refreshing_library, Toast.LENGTH_SHORT).show();
                MusicLibrary.getInstance().RefreshLibrary();
                break;

            case R.id.action_sleep_timer:
                setSleepTimerDialog();
                break;

            case R.id.action_search:
                handleSearch();
                break;

            case R.id.action_equ:
                launchEqu();
                break;

            case R.id.action_sort:
                sortLibrary();
                break;

        }
        return super.onOptionsItemSelected(item);
    }

    private void launchEqu() {
        EqualizerHelper.openEqualizer(this, playerService, rootView);
    }

    private void sortLibrary() {
        PopupMenu popupMenu;
        View menuItemView = findViewById(R.id.action_sort); // SAME ID AS MENU ID
        if (menuItemView == null) {
            popupMenu = new PopupMenu(this, findViewById(R.id.action_search));
        } else {
            popupMenu = new PopupMenu(this, menuItemView);
        }
        popupMenu.inflate(R.menu.sort_menu);

        if (savedTabSeqInt[viewPager.getCurrentItem()] != Constants.TABS.TRACKS) {
            popupMenu.getMenu().removeItem(R.id.action_sort_size);
            popupMenu.getMenu().removeItem(R.id.action_sort_by_duration);
            if (savedTabSeqInt[viewPager.getCurrentItem()] != Constants.TABS.ALBUMS) {
                popupMenu.getMenu().removeItem(R.id.action_sort_year);
            }
        }

        if (savedTabSeqInt[viewPager.getCurrentItem()] != Constants.TABS.ARTIST) {
            popupMenu.getMenu().removeItem(R.id.action_sort_no_of_album);
            popupMenu.getMenu().removeItem(R.id.action_sort_no_of_tracks);
        }


        if (MyApp.getPref().getInt(getString(R.string.pref_order_by), Constants.SORT_BY.ASC) == Constants.SORT_BY.ASC) {
            popupMenu.getMenu().findItem(R.id.action_sort_asc).setChecked(true);
        } else {
            popupMenu.getMenu().findItem(R.id.action_sort_asc).setChecked(false);
        }

        switch (savedTabSeqInt[viewPager.getCurrentItem()]) {
            case Constants.TABS.ALBUMS:
                currentPageSort = getString(R.string.pref_album_sort_by);
                break;

            case Constants.TABS.ARTIST:
                currentPageSort = getString(R.string.pref_artist_sort_by);
                break;

            case Constants.TABS.GENRE:
                currentPageSort = getString(R.string.pref_genre_sort_by);
                break;

            case Constants.TABS.FOLDER:
            case Constants.TABS.PLAYLIST:
                break;

            case Constants.TABS.TRACKS:
                currentPageSort = getString(R.string.pref_tracks_sort_by);
                break;
        }

        switch (MyApp.getPref().getInt(currentPageSort, Constants.SORT_BY.NAME)) {
            case Constants.SORT_BY.NAME:
                popupMenu.getMenu().findItem(R.id.action_sort_name).setChecked(true);
                break;

            case Constants.SORT_BY.YEAR:
                popupMenu.getMenu().findItem(R.id.action_sort_year).setChecked(true);
                break;

            case Constants.SORT_BY.SIZE:
                popupMenu.getMenu().findItem(R.id.action_sort_size).setChecked(true);
                break;

            case Constants.SORT_BY.NO_OF_ALBUMS:
                popupMenu.getMenu().findItem(R.id.action_sort_no_of_album).setChecked(true);
                break;

            case Constants.SORT_BY.NO_OF_TRACKS:
                popupMenu.getMenu().findItem(R.id.action_sort_no_of_tracks).setChecked(true);
                break;

            case Constants.SORT_BY.DURATION:
                popupMenu.getMenu().findItem(R.id.action_sort_by_duration).setChecked(true);
                break;

        }
        popupMenu.setOnMenuItemClickListener(this);
        popupMenu.show();
    }

    protected void handleSearch() {
        if (isSearchOpened) { //test if the search is open
            if (getSupportActionBar() != null) {
                getSupportActionBar().setDisplayShowCustomEnabled(false);
                getSupportActionBar().setDisplayShowTitleEnabled(true);
            }

            //hides the keyboard
            View view = getCurrentFocus();
            if (view == null) {
                view = new View(this);
            }
            imm.hideSoftInputFromWindow(view.getWindowToken(), 0);

            //add the search icon in the action bar
            mSearchAction.setIcon(ContextCompat.getDrawable(this, R.drawable.ic_search_white_48dp));
            clearSearch();
            searchQuery = "";
            findViewById(R.id.mini_player).setVisibility(View.VISIBLE);

            isSearchOpened = false;
        } else { //open the search entry
            findViewById(R.id.mini_player).setVisibility(View.GONE);

            if (getSupportActionBar() != null) {
                getSupportActionBar().setDisplayShowCustomEnabled(true); //enable it to display a custom view
                getSupportActionBar().setCustomView(R.layout.search_bar_layout);//add the custom view
                getSupportActionBar().setDisplayShowTitleEnabled(false); //hide the title
            }
            editSearch = getSupportActionBar().getCustomView().findViewById(R.id.edtSearch); //the text editor
            editSearch.addTextChangedListener(new TextWatcher() {
                @Override
                public void afterTextChanged(Editable s) {
                    // TODO Auto-generated method stub
                }

                @Override
                public void beforeTextChanged(CharSequence s, int start, int count, int after) {
                    // TODO Auto-generated method stub
                }

                @Override
                public void onTextChanged(CharSequence s, int start, int before, int count) {
                    searchQuery = String.valueOf(s).toLowerCase();
                    searchAdapters(searchQuery);
                }
            });
            editSearch.setOnClickListener(new View.OnClickListener() {
                @Override
                public void onClick(View view) {
                    imm.showSoftInput(editSearch, InputMethodManager.SHOW_IMPLICIT);
                }
            });

            editSearch.requestFocus();

            //open the keyboard focused in the edtSearch
            imm.showSoftInput(editSearch, InputMethodManager.SHOW_IMPLICIT);

            mSearchAction.setIcon(ContextCompat.getDrawable(this, R.drawable.ic_close_white_24dp));
            //add the close icon
            //mSearchAction.setIcon(getResources().getDrawable(R.drawable.cancel));
            isSearchOpened = true;
        }
    }

    private void clearSearch() {

        String savedTabSeq = MyApp.getPref().getString(getString(R.string.pref_tab_seq), Constants.TABS.DEFAULT_SEQ);
        StringTokenizer st = new StringTokenizer(savedTabSeq, ",");
        int[] savedTabSeqInt = new int[Constants.TABS.NUMBER_OF_TABS];
        for (int i = 0; i < Constants.TABS.NUMBER_OF_TABS; i++) {
            savedTabSeqInt[i] = Integer.parseInt(st.nextToken());
        }

        for (int tab : savedTabSeqInt) {
            if (viewPagerAdapter.getItem(tab) instanceof FragmentAlbumLibrary) {
                ((FragmentAlbumLibrary) viewPagerAdapter.getItem(tab))
                        .filter("");
            } else if (viewPagerAdapter.getItem(tab) instanceof FragmentLibrary) {
                ((FragmentLibrary) viewPagerAdapter.getItem(tab))
                        .filter("");
            } else if (viewPagerAdapter.getItem(tab) instanceof FragmentFolderLibrary) {
                ((FragmentFolderLibrary) viewPagerAdapter.getItem(tab))
                        .filter("");
            }
        }
    }

    private void searchAdapters(String searchQuery) {
        if (viewPagerAdapter.getItem(viewPager.getCurrentItem()) instanceof FragmentAlbumLibrary) {
            ((FragmentAlbumLibrary) viewPagerAdapter.getItem(viewPager.getCurrentItem()))
                    .filter(String.valueOf(searchQuery));
        } else if (viewPagerAdapter.getItem(viewPager.getCurrentItem()) instanceof FragmentLibrary) {
            ((FragmentLibrary) viewPagerAdapter.getItem(viewPager.getCurrentItem()))
                    .filter(String.valueOf(searchQuery));
        } else if (viewPagerAdapter.getItem(viewPager.getCurrentItem()) instanceof FragmentFolderLibrary) {
            ((FragmentFolderLibrary) viewPagerAdapter.getItem(viewPager.getCurrentItem()))
                    .filter(String.valueOf(searchQuery));
        }
    }

    @SuppressWarnings("StatementWithEmptyBody")
    @Override
    public boolean onNavigationItemSelected(@NonNull MenuItem item) {
        // Handle navigation view item clicks here.
        int id = item.getItemId();

        if (id == R.id.nav_settings) {
            startActivity(new Intent(this, ActivitySettings.class)
                    .putExtra("launchedFrom", Constants.PREF_LAUNCHED_FROM.DRAWER)
                    .putExtra("ad", true));
            overridePendingTransition(R.anim.slide_in_right, R.anim.slide_out_left);
            finish();
        } else if (id == R.id.nav_share) {
            shareApp();
        } else if (id == R.id.nav_rate) {
            setRateDialog();
        } else if (id == R.id.nav_website) {
            openUrl(Uri.parse(WEBSITE));
        } else if (id == R.id.nav_explore_lyrics) {
            searchLyricDialog();
        } else if (id == R.id.nav_lyric_card) {
            lyricCardDialog();
        } else if (id == 192) {
            //uploadPhotos();
        } else if (id == R.id.nav_saved_lyrics) {
            startActivity(new Intent(this, ActivitySavedLyrics.class));
            overridePendingTransition(R.anim.slide_in_right, R.anim.slide_out_left);
        } else if (id == R.id.nav_ringtone_cutter) {
            showRingtoneCutterDialog();
        }

        DrawerLayout drawer = findViewById(R.id.drawer_layout);
        drawer.closeDrawer(GravityCompat.START);
        return true;
    }

    private void searchLyricDialog() {
        View layout = LayoutInflater.from(this).inflate(R.layout.lyric_search_dialog, null);
        final EditText trackTitle = layout.findViewById(R.id.track_title_edit);
        final EditText artist = layout.findViewById(R.id.artist_edit);
        final ProgressBar progressBar = layout.findViewById(R.id.progressBar);
        final boolean[] submitted = {false};
        final Runnable[] launchRunnable = {null};

        final Runnable focusRunnable = () -> {
            if (isFinishing() || isDestroyed()) {
                return;
            }
            long now = SystemClock.uptimeMillis();
            MotionEvent downEvent = MotionEvent.obtain(now, now, MotionEvent.ACTION_DOWN, 0, 0, 0);
            MotionEvent upEvent = MotionEvent.obtain(now, now, MotionEvent.ACTION_UP, 0, 0, 0);
            try {
                trackTitle.dispatchTouchEvent(downEvent);
                trackTitle.dispatchTouchEvent(upEvent);
            } finally {
                downEvent.recycle();
                upEvent.recycle();
            }
        };

        Runnable cancelPendingCallbacks = () -> {
            mHandler.removeCallbacks(focusRunnable);
            if (launchRunnable[0] != null) {
                mHandler.removeCallbacks(launchRunnable[0]);
            }
        };

        MaterialDialog dialog = new MyDialogBuilder(this)
                .title(R.string.title_search_lyrics)
                .customView(layout, true)
                .positiveText(R.string.pos_search_lyric)
                .negativeText(R.string.cancel)
                .autoDismiss(false)
                .onPositive((d, which) -> {
                    if (submitted[0]) {
                        return;
                    }
                    String titleText = trackTitle.getText().toString().trim();
                    if (titleText.isEmpty()) {
                        trackTitle.setError(getString(R.string.error_empty_title_lyric_search));
                        return;
                    }
                    String artistName = artist.getText().toString().trim();
                    if (artistName.isEmpty()) {
                        artistName = getString(R.string.unknown_artist);
                    }
                    submitted[0] = true;
                    d.getActionButton(DialogAction.POSITIVE).setEnabled(false);
                    progressBar.setVisibility(View.VISIBLE);
                    final String finalTitleText = titleText;
                    final String finalArtistName = artistName;
                    launchRunnable[0] = () -> {
                        if (isFinishing() || isDestroyed() || !d.isShowing()) {
                            return;
                        }
                        Intent intent = new Intent(ActivityMain.this, ActivityLyricView.class);
                        intent.putExtra("track_title", finalTitleText);
                        intent.putExtra("artist", finalArtistName);
                        startActivity(intent);
                        d.dismiss();
                        try {
                            Bundle bundle = new Bundle();
                            bundle.putString(FirebaseAnalytics.Param.CONTENT_TYPE, "search_lyric_manually");
                            UtilityFun.logEvent(bundle);
                        } catch (Exception ignored) {
                        }
                    };
                    mHandler.postDelayed(launchRunnable[0], 1000);
                })
                .onNegative((d, which) -> {
                    cancelPendingCallbacks.run();
                    d.dismiss();
                })
                .cancelListener(d -> cancelPendingCallbacks.run())
                .dismissListener(d -> cancelPendingCallbacks.run())
                .build();

        dialog.show();
        mHandler.postDelayed(focusRunnable, 200);
    }

    private void showRingtoneCutterDialog() {
        new MyDialogBuilder(this)
                .title(getString(R.string.action_ringtone_cutter))
                .content(getString(R.string.dialog_ringtone_cutter))
                .positiveText(getString(R.string.dialog_rington_cutter_button))
                .show();
    }

    private void lyricCardDialog() {
        String remoteLink = FirebaseRemoteConfig.getInstance().getString("sample_lyric_card");
        final String initialLink = (remoteLink == null
                || remoteLink.trim().isEmpty()
                || remoteLink.contains("firebasestorage.googleapis.com"))
                ? SAMPLE_LYRIC_CARD_URL
                : remoteLink.trim();

        final MaterialDialog dialog = new MyDialogBuilder(this)
                .title(getString(R.string.nav_lyric_cards))
                .customView(R.layout.lyric_card_dialog, false)
                //.content(R.string.dialog_lyric_card_content)
                .positiveText(R.string.dialog_lyric_card_pos)
                .negativeText(getString(R.string.cancel))
                .neutralText("Know more")
                .onNeutral(new MaterialDialog.SingleButtonCallback() {
                    @Override
                    public void onClick(@NonNull MaterialDialog dialog, @NonNull DialogAction which) {
                        openUrl(Uri.parse(LYRIC_CARD_GIF));
                    }
                })
                .onPositive(new MaterialDialog.SingleButtonCallback() {
                    @Override
                    public void onClick(@NonNull MaterialDialog dialog, @NonNull DialogAction which) {
                        dialog.dismiss();
                        searchLyricDialog();
                    }
                })
                .onNegative(new MaterialDialog.SingleButtonCallback() {
                    @Override
                    public void onClick(@NonNull MaterialDialog dialog, @NonNull DialogAction which) {
                        dialog.dismiss();
                    }
                }).build();

        //dialog.getWindow().getAttributes().windowAnimations = R.style.MyAnimation_Window;

        dialog.show();

        if (dialog.getCustomView() != null) {
            final ImageView iv = dialog.getCustomView().findViewById(R.id.sample_album_card);
            final ProgressBar progressBar = dialog.getCustomView().findViewById(R.id.progress_bar);

            iv.post(() -> {
                if (isFinishing() || isDestroyed() || !dialog.isShowing()) {
                    return;
                }
                loadSampleLyricCardImage(iv, progressBar, initialLink, !SAMPLE_LYRIC_CARD_URL.equals(initialLink));
            });
        }
    }

    private void loadSampleLyricCardImage(final ImageView iv, final ProgressBar progressBar,
                                          final String url, final boolean allowFallback) {
        Glide.with(this)
                .load(url)
                .diskCacheStrategy(DiskCacheStrategy.SOURCE)
                .fitCenter()
                .listener(new RequestListener<String, GlideDrawable>() {
                    @Override
                    public boolean onException(Exception e, String model, Target<GlideDrawable> target, boolean isFirstResource) {
                        Log.e("ActivityMain", "Failed to load sample lyric card: " + model, e);
                        if (allowFallback) {
                            iv.post(() -> {
                                if (!isFinishing() && !isDestroyed()) {
                                    loadSampleLyricCardImage(iv, progressBar, SAMPLE_LYRIC_CARD_URL, false);
                                }
                            });
                            return true;
                        }
                        if (progressBar != null) {
                            progressBar.setVisibility(View.GONE);
                        }
                        return false;
                    }

                    @Override
                    public boolean onResourceReady(GlideDrawable resource, String model, Target<GlideDrawable> target, boolean isFromMemoryCache, boolean isFirstResource) {
                        if (progressBar != null) {
                            progressBar.setVisibility(View.GONE);
                        }
                        iv.setVisibility(View.VISIBLE);
                        return false;
                    }
                })
                .into(iv);
    }

    private void tryApp() {
        final String appPackageName = "in.thetechguru.walle.remote.abremotewallpaperchanger"; // getPackageName() from Context or Activity object
        try {
            startActivity(new Intent(Intent.ACTION_VIEW, Uri.parse("market://details?id=" + appPackageName)));
        } catch (ActivityNotFoundException anfe) {
            startActivity(new Intent(Intent.ACTION_VIEW, Uri.parse("https://play.google.com/store/apps/details?id=" + appPackageName)));
        }
    }

    private void openUrl(Uri parse) {
        try {
            Intent browserIntent = new Intent(Intent.ACTION_VIEW, parse);
            startActivity(browserIntent);
        } catch (Exception e) {
            Snackbar.make(rootView, getString(R.string.error_opening_browser), Snackbar.LENGTH_SHORT).show();
        }
    }

    private void feedbackEmail() {
        String myDeviceModel = "Model : " + Build.MODEL + " Version : " + Build.VERSION.RELEASE;

        Intent emailIntent = new Intent(Intent.ACTION_SENDTO, Uri.fromParts(
                "mailto", getString(R.string.au_email_id), null));
        String[] address = new String[]{getString(R.string.au_email_id)};
        emailIntent.putExtra(Intent.EXTRA_EMAIL, address);
        emailIntent.putExtra(Intent.EXTRA_SUBJECT, "¯\\_(ツ)_/¯ AB Music ¯\\_(ツ)_/¯  : " + myDeviceModel);
        emailIntent.putExtra(Intent.EXTRA_TEXT, "Hello AB, \n\n You are coolest person I know on the planet and I just want to say that ");
        startActivity(Intent.createChooser(emailIntent, "Write me"));
    }

    private void shareApp() {
        try {
            Intent i = new Intent(Intent.ACTION_SEND);
            i.setType("text/plain");
            i.putExtra(Intent.EXTRA_SUBJECT, getString(R.string.app_name));
            String sAux = getString(R.string.main_act_share_app_text);
            sAux = sAux + getString(R.string.share_app) + " \n\n";
            i.putExtra(Intent.EXTRA_TEXT, sAux);
            startActivity(Intent.createChooser(i, getString(R.string.main_act_share_app_choose)));
        } catch (Exception e) {
            //e.toString();
        }
    }

    private void setRateDialog() {
        LinearLayout linear = new LinearLayout(this);
        linear.setOrientation(LinearLayout.VERTICAL);
        final TextView text = new TextView(this);
        text.setText(getString(R.string.main_act_rate_us));
        text.setTypeface(TypeFaceHelper.getTypeFace(this));
        text.setPadding(20, 10, 20, 10);
        text.setTextSize(16);
        //text.setGravity(Gravity.CENTER);

        LinearLayout ratingWrap = new LinearLayout(this);
        ratingWrap.setOrientation(LinearLayout.VERTICAL);
        ratingWrap.setGravity(Gravity.CENTER);

        RatingBar ratingBar = new RatingBar(this);
        ratingBar.setLayoutParams(new ViewGroup.LayoutParams(
                ViewGroup.LayoutParams.WRAP_CONTENT,
                ViewGroup.LayoutParams.WRAP_CONTENT));
        //ratingBar.setNumStars(5);
        ratingBar.setRating(5);
        ratingWrap.addView(ratingBar);

        linear.addView(text);
        linear.addView(ratingWrap);

        MaterialDialog dialog = new MyDialogBuilder(this)
                .title(getString(R.string.main_act_rate_dialog_title))
                // .content(getString(R.string.lyric_art_info_content))
                .positiveText(getString(R.string.main_act_rate_dialog_pos))
                .negativeText(getString(R.string.cancel))
                .onPositive(new MaterialDialog.SingleButtonCallback() {
                    @Override
                    public void onClick(@NonNull MaterialDialog dialog, @NonNull DialogAction which) {

                        final String appPackageName = getPackageName(); // getPackageName() from Context or Activity object
                        try {
                            startActivity(new Intent(Intent.ACTION_VIEW, Uri.parse("market://details?id=" + appPackageName)));
                        } catch (ActivityNotFoundException anfe) {
                            startActivity(new Intent(Intent.ACTION_VIEW, Uri.parse("https://play.google.com/store/apps/details?id=" + appPackageName)));
                        }
                    }
                })
                .customView(linear, true)
                .build();

        //dialog.getWindow().getAttributes().windowAnimations = R.style.MyAnimation_Window;

        dialog.show();

    }

    public void setSleepTimerDialog() {

        MyDialogBuilder builder = new MyDialogBuilder(this);

        LinearLayout linear = new LinearLayout(this);
        linear.setOrientation(LinearLayout.VERTICAL);
        final TextView text = new TextView(this);

        int timer = MyApp.getPref().getInt(this.getString(R.string.pref_sleep_timer), 0);
        if (timer == 0) {
            String tempString = "0 " + this.getString(R.string.main_act_sleep_timer_status_minutes);
            text.setText(tempString);
        } else {
            String stringTemp = this.getString(R.string.main_act_sleep_timer_status_part1) +
                    timer +
                    this.getString(R.string.main_act_sleep_timer_status_part2);

            text.setText(stringTemp);

            builder.neutralText(this.getString(R.string.main_act_sleep_timer_neu))
                    .onNeutral(new MaterialDialog.SingleButtonCallback() {
                        @Override
                        public void onClick(@NonNull MaterialDialog dialog, @NonNull DialogAction which) {
                            MyApp.getPref().edit().putInt(getString(R.string.pref_sleep_timer), 0).apply();
                            playerService.setSleepTimer(0, false);
                            //Toast.makeText(this, "Sleep timer discarded", Toast.LENGTH_LONG).show();
                            Snackbar.make(rootView, getString(R.string.sleep_timer_discarded), Snackbar.LENGTH_SHORT).show();
                        }
                    });
        }
        text.setPadding(0, 10, 0, 0);
        text.setGravity(Gravity.CENTER);
        text.setTypeface(TypeFaceHelper.getTypeFace(this));

        final SeekBar seek = new SeekBar(this);
        seek.setPadding(40, 10, 40, 10);
        seek.setMax(100);
        seek.setProgress(0);

        seek.setOnSeekBarChangeListener(new SeekBar.OnSeekBarChangeListener() {
            @Override
            public void onProgressChanged(SeekBar seekBar, int progress, boolean fromUser) {
                String tempString = progress + getString(R.string.main_act_sleep_timer_status_minutes);
                text.setText(tempString);
            }

            @Override
            public void onStartTrackingTouch(SeekBar seekBar) {

            }

            @Override
            public void onStopTrackingTouch(SeekBar seekBar) {
            }
        });

        linear.addView(seek);
        linear.addView(text);

        MaterialDialog dialog = builder
                .title(this.getString(R.string.main_act_sleep_timer_title))
                .positiveText(this.getString(R.string.okay))
                .negativeText(this.getString(R.string.cancel))
                .onPositive(new MaterialDialog.SingleButtonCallback() {
                    @Override
                    public void onClick(@NonNull MaterialDialog dialog, @NonNull DialogAction which) {
                        if (seek.getProgress() != 0) {
                            MyApp.getPref().edit().putInt(getString(R.string.pref_sleep_timer), seek.getProgress()).apply();
                            playerService.setSleepTimer(seek.getProgress(), true);
                            String temp = getString(R.string.sleep_timer_successfully_set)
                                    + seek.getProgress()
                                    + getString(R.string.main_act_sleep_timer_status_minutes);
                            //Toast.makeText(this, temp, Toast.LENGTH_LONG).show();
                            Snackbar.make(rootView, temp, Snackbar.LENGTH_SHORT).show();
                        }
                    }
                })
                .customView(linear, true)
                .build();

        //dialog.getWindow().getAttributes().windowAnimations = R.style.MyAnimation_Window;

        dialog.show();
    }

    @Override
    protected void onStart() {
        super.onStart();
    }

    @Override
    protected void onStop() {
        super.onStop();
    }

    @Override
    protected void onDestroy() {
        Log.v("TAG", "Main activity getting destroyed");
        try {
            mHandler.removeCallbacksAndMessages(null);
            viewPager.clearOnPageChangeListeners();
            viewPager = null;
            viewPagerAdapter = null;
            navigationView.setNavigationItemSelectedListener(null);
        } catch (NullPointerException e) {
            Log.d("TAG", "onDestroy: destroy called because of null player service");
        }
        super.onDestroy();
    }

    @Override
    public void onClick(View view) {
        if (MyApp.getService() == null) {
            UtilityFun.restartApp();
            finish();
            return;
        }
        switch (view.getId()) {
            case R.id.mini_player:

                Intent intent = new Intent(getApplicationContext(), ActivityNowPlaying.class);
                intent.setFlags(Intent.FLAG_ACTIVITY_REORDER_TO_FRONT);

                ActivityOptions options;
                if (android.os.Build.VERSION.SDK_INT >= android.os.Build.VERSION_CODES.LOLLIPOP) {
                    options = ActivityOptions.makeSceneTransitionAnimation(this, miniPlayerWrapper, getString(R.string.transition));
                    ActivityCompat.startActivityForResult(this, intent, RC_LOGIN, options.toBundle());
                } else {
                    startActivity(intent);
                    overridePendingTransition(R.anim.slide_in_right, R.anim.slide_out_left);
                }

                Log.v(Constants.TAG, "Launch now playing Jarvis");
                break;

            case R.id.play_pause_mini_player:
                ColorSwitchRunnableForImageView colorSwitchRunnablePlay = new ColorSwitchRunnableForImageView((ImageView) view);
                mHandler.post(colorSwitchRunnablePlay);
                if (playerService.getCurrentTrack() == null) {
                    //Toast.makeText(this,"Nothing to play!",Toast.LENGTH_LONG).show();
                    Snackbar.make(rootView, getString(R.string.nothing_to_play), Snackbar.LENGTH_SHORT).show();
                    return;
                }

                if (SystemClock.elapsedRealtime() - mLastClickTime < 100) {
                    return;
                }
                mLastClickTime = SystemClock.elapsedRealtime();
                playerService.play();


                if (playerService.getStatus() == PlayerService.PLAYING) {
                    buttonPlay.setImageDrawable(ContextCompat.getDrawable(this, R.drawable.ic_pause_black_24dp));
                } else {
                    buttonPlay.setImageDrawable(ContextCompat.getDrawable(this, R.drawable.ic_play_arrow_black_24dp));
                }
                setTextAndIconColor();

                actionMode = startSupportActionMode(this);
                break;

            case R.id.next_mini_plaayrer:
                ColorSwitchRunnableForImageView colorSwitchRunnableNext = new ColorSwitchRunnableForImageView((ImageView) view);
                mHandler.post(colorSwitchRunnableNext);
                if (SystemClock.elapsedRealtime() - mLastClickTime < 100) {
                    return;
                }
                mLastClickTime = SystemClock.elapsedRealtime();
                playerService.nextTrack();
                //no need to expand mini player
                updateUI(false);
                Log.v(Constants.TAG, "next track please Jarvis");
                break;

            case R.id.fab_lock:
                if (MyApp.isLocked()) {
                    MyApp.setLocked(false);
                    fab_lock.setImageDrawable(ContextCompat.getDrawable(this, R.drawable.ic_lock_open_black_24dp));
                    findViewById(R.id.border_view).setVisibility(View.GONE);
                } else {
                    findViewById(R.id.border_view).setVisibility(View.VISIBLE);
                    fab_lock.setImageDrawable(ContextCompat.getDrawable(this, R.drawable.ic_lock_outline_black_24dp));
                    MyApp.setLocked(true);
                }
                Animation shake1 = AnimationUtils.loadAnimation(this, R.anim.shake_animation);
                fab_lock.startAnimation(shake1);
                lockInfoDialog();
                break;

            case R.id.fab_right_side:
                if (savedTabSeqInt[viewPager.getCurrentItem()] == Constants.TABS.PLAYLIST) {
                    CreatePlaylistDialog();
                } else {
                    if (MyApp.isLocked()) {
                        Snackbar.make(rootView, getString(R.string.music_is_locked), Snackbar.LENGTH_SHORT).show();
                        return;
                    }
                    if (playerService.getTrackList().size() > 0) {
                        playerService.shuffleAll();
                    } else {
                        Snackbar.make(rootView, getString(R.string.empty_track_list), Snackbar.LENGTH_SHORT).show();
                    }
                }
                break;
        }
    }

    @Override
    protected void onPause() {
        MyApp.isAppVisible = false;
        LocalBroadcastManager.getInstance(getApplicationContext()).unregisterReceiver(mReceiverForMiniPLayerUpdate);
        LocalBroadcastManager.getInstance(getApplicationContext()).unregisterReceiver(mReceiverForLibraryRefresh);
        super.onPause();
        //stopUpdateTask();
    }

    private void restartAppPreservingLaunchExtras() {
        Intent restartIntent = new Intent(MyApp.getContext(), ActivityPermissionSeek.class);
        restartIntent.setFlags(Intent.FLAG_ACTIVITY_CLEAR_TOP | Intent.FLAG_ACTIVITY_SINGLE_TOP);
        restartIntent.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK);
        Intent launchIntent = getIntent();
        if (launchIntent != null) {
            if (launchIntent.getBooleanExtra("search_lyric_on_launch", false)) {
                restartIntent.putExtra("search_lyric_on_launch", true);
            }
            if (launchIntent.getBooleanExtra("from_notif", false)) {
                restartIntent.putExtra("from_notif", true);
            }
        }
        MyApp.getContext().startActivity(restartIntent);
    }

    @Override
    protected void onResume() {
        super.onResume();

        if (MyApp.getService() == null) {
            restartAppPreservingLaunchExtras();
            finish();
            return;
        } else {
            playerService = MyApp.getService();
        }

        MyApp.isAppVisible = true;
        updateUI(false);
        LocalBroadcastManager.getInstance(getApplicationContext()).registerReceiver(mReceiverForMiniPLayerUpdate
                , new IntentFilter(Constants.ACTION.COMPLETE_UI_UPDATE));
        LocalBroadcastManager.getInstance(getApplicationContext()).registerReceiver(mReceiverForLibraryRefresh
                , new IntentFilter(Constants.ACTION.REFRESH_LIB));

        Intent intent = getIntent();
        if (intent != null) {
            if (intent.getBooleanExtra("search_lyric_on_launch", false)) {
                intent.removeExtra("search_lyric_on_launch");
                searchLyricDialog();
            }
            if (intent.getBooleanExtra("from_notif", false)) {
                intent.removeExtra("from_notif");
                try {
                    Bundle bundle = new Bundle();
                    bundle.putString(FirebaseAnalytics.Param.CONTENT_TYPE, "notification_clicked");
                    UtilityFun.logEvent(bundle);
                } catch (Exception ignored) {
                }
            }
        }
        //seekBar.setProgress(UtilityFun.getProgressPercentage(playerService.getCurrentTrackProgress(), playerService.getCurrentTrackDuration()));
        //startUpdateTask();
    }

    @Override
    protected void onRestart() {
        super.onRestart();
        updateUI(false);
    }

    public void hideFab(boolean hide) {
        if (hide && fab_right_side.isShown()) {
            fab_right_side.hide();
            if (!MyApp.getPref().getBoolean(getString(R.string.pref_hide_lock_button), false)) {
                fab_lock.hide();
            }
        } else {
            fab_right_side.show();
            if (!MyApp.getPref().getBoolean(getString(R.string.pref_hide_lock_button), false)) {
                fab_lock.show();
            }
        }
    }

    @Override
    public boolean onKeyDown(int keyCode, KeyEvent event) {
        if (playerService == null) {
            UtilityFun.restartApp();
            finish();
            return false;
        }
        switch (keyCode) {
            case KeyEvent.KEYCODE_MEDIA_PLAY_PAUSE:
            case KeyEvent.KEYCODE_MEDIA_PAUSE:
            case KeyEvent.KEYCODE_MEDIA_PLAY:
                playerService.play();
                updateUI(false);
                return true;

            case KeyEvent.KEYCODE_MEDIA_NEXT:
                playerService.nextTrack();
                updateUI(false);
                return true;

            case KeyEvent.KEYCODE_MEDIA_PREVIOUS:
                playerService.prevTrack();
                updateUI(false);
                return true;

            case KeyEvent.KEYCODE_MEDIA_STOP:
                playerService.stop();
                updateUI(false);
                return true;
        }

        return super.onKeyDown(keyCode, event);
    }

    @Override
    public boolean onMenuItemClick(MenuItem item) {

        int sort_id = MyApp.getPref().getInt(currentPageSort, Constants.SORT_BY.NAME);
        switch (item.getItemId()) {
            case R.id.action_sort_name:
                MyApp.getPref().edit().putInt(currentPageSort, Constants.SORT_BY.NAME).apply();
                sort_id = Constants.SORT_BY.NAME;
                break;

            case R.id.action_sort_year:
                MyApp.getPref().edit().putInt(currentPageSort, Constants.SORT_BY.YEAR).apply();
                sort_id = Constants.SORT_BY.YEAR;
                break;

            case R.id.action_sort_size:
                MyApp.getPref().edit().putInt(currentPageSort, Constants.SORT_BY.SIZE).apply();
                sort_id = Constants.SORT_BY.SIZE;
                break;

            case R.id.action_sort_no_of_album:
                MyApp.getPref().edit().putInt(currentPageSort, Constants.SORT_BY.NO_OF_ALBUMS).apply();
                sort_id = Constants.SORT_BY.NO_OF_ALBUMS;
                break;

            case R.id.action_sort_no_of_tracks:
                MyApp.getPref().edit().putInt(currentPageSort, Constants.SORT_BY.NO_OF_TRACKS).apply();
                sort_id = Constants.SORT_BY.NO_OF_TRACKS;
                break;

            case R.id.action_sort_by_duration:
                MyApp.getPref().edit().putInt(currentPageSort, Constants.SORT_BY.DURATION).apply();
                sort_id = Constants.SORT_BY.DURATION;
                break;

            case R.id.action_sort_asc:
                if (!item.isChecked()) {
                    MyApp.getPref().edit().putInt(getString(R.string.pref_order_by), Constants.SORT_BY.ASC).apply();

                } else {
                    MyApp.getPref().edit().putInt(getString(R.string.pref_order_by), Constants.SORT_BY.DESC).apply();
                }
                break;
        }

        Log.v(Constants.TAG, "view pager item" + viewPager.getCurrentItem() + "");

        if (viewPagerAdapter.getItem(viewPager.getCurrentItem()) instanceof FragmentAlbumLibrary) {
            ((FragmentAlbumLibrary) viewPagerAdapter.getItem(viewPager.getCurrentItem())).sort(sort_id);
        } else {
            ((FragmentLibrary) viewPagerAdapter.getItem(viewPager.getCurrentItem())).sort(sort_id);
        }
        return true;
    }

    @Override
    protected void onActivityResult(int requestCode, int resultCode, Intent data) {
        super.onActivityResult(requestCode, resultCode, data);
    }

    private void lockInfoDialog() {
        if (!MyApp.getPref().getBoolean(getString(R.string.pref_show_lock_info_dialog), true)) {
            return;
        }

        MaterialDialog dialog = new MyDialogBuilder(this)
                .title(getString(R.string.main_act_lock_info_title))
                .content(getString(R.string.main_act_lock_info_content))
                .positiveText(getString(R.string.main_act_lock_info_pos))
                .negativeText(getString(R.string.main_act_lock_info_neg))
                .neutralText(getString(R.string.main_act_lock_info_neu))
                .onNegative(new MaterialDialog.SingleButtonCallback() {
                    @Override
                    public void onClick(@NonNull MaterialDialog dialog, @NonNull DialogAction which) {
                        MyApp.getPref().edit().putBoolean(getString(R.string.pref_hide_lock_button), true).apply();
                        fab_lock.hide();
                        MyApp.setLocked(false);
                        findViewById(R.id.border_view).setVisibility(View.GONE);
                    }
                })
                .onNeutral(new MaterialDialog.SingleButtonCallback() {
                    @Override
                    public void onClick(@NonNull MaterialDialog dialog, @NonNull DialogAction which) {
                        MyApp.getPref().edit().putBoolean(getString(R.string.pref_show_lock_info_dialog), false).apply();
                    }
                })
                .build();

        //dialog.getWindow().getAttributes().windowAnimations = R.style.MyAnimation_Window;

        dialog.show();

    }

    private void CreatePlaylistDialog() {
        final EditText input = new EditText(ActivityMain.this);
        input.setInputType(InputType.TYPE_CLASS_TEXT);

        mHandler.postDelayed(new Runnable() {
            @Override
            public void run() {
                input.dispatchTouchEvent(MotionEvent.obtain(SystemClock.uptimeMillis(), SystemClock.uptimeMillis(), MotionEvent.ACTION_DOWN, 0, 0, 0));
                input.dispatchTouchEvent(MotionEvent.obtain(SystemClock.uptimeMillis(), SystemClock.uptimeMillis(), MotionEvent.ACTION_UP, 0, 0, 0));
            }
        }, 200);

        MaterialDialog dialog = new MyDialogBuilder(this)
                .title(getString(R.string.main_act_create_play_list_title))
                .positiveText(getString(R.string.okay))
                .negativeText(getString(R.string.cancel))
                .onPositive(new MaterialDialog.SingleButtonCallback() {
                    @Override
                    public void onClick(@NonNull MaterialDialog dialog, @NonNull DialogAction which) {
                        String playlist_name = input.getText().toString().trim();
                        if (ValidatePlaylistName(playlist_name)) {
                            if (PlaylistManager.getInstance(MyApp.getContext()).CreatePlaylist(playlist_name)) {

                                int tabCount = 0;
                                for (int tab : savedTabSeqInt) {
                                    if (tab == Constants.TABS.PLAYLIST) {
                                        if ((viewPagerAdapter
                                                .getItem(tabCount)) instanceof FragmentPlaylistLibrary) {
                                            ((FragmentPlaylistLibrary) viewPagerAdapter
                                                    .getItem(tabCount))
                                                    .refreshPlaylistList();
                                        }
                                        break;
                                    }
                                    tabCount++;
                                }

                                //Toast.makeText(ActivityMain.this, "Playlist created", Toast.LENGTH_SHORT).show();
                                Snackbar.make(rootView, getString(R.string.play_list_created), Snackbar.LENGTH_SHORT).show();
                            } else {
                                //Toast.makeText(ActivityMain.this, "Playlist already exists", Toast.LENGTH_SHORT).show();
                                Snackbar.make(rootView, getString(R.string.play_list_already_exists), Snackbar.LENGTH_SHORT).show();
                            }
                        }
                    }
                })
                .customView(input, true)
                .build();

        //dialog.getWindow().getAttributes().windowAnimations = R.style.MyAnimation_Window;

        dialog.show();
    }

    private void updateDrawerUI(String displayName, String personPhotoUrl, boolean signedIn) {
        final TextView textView = navigationView.getHeaderView(0).findViewById(R.id.signed_up_user_name);
        if (displayName != null) {
            textView.setText(displayName);
        } else {
            textView.setText("");
        }

        final RoundedImageView imageView = navigationView.getHeaderView(0).findViewById(R.id.navHeaderImageView);
        if (personPhotoUrl != null) {
            Glide.with(getApplicationContext()).load(personPhotoUrl)
                    .asBitmap()
                    .thumbnail(0.5f)
                    .diskCacheStrategy(DiskCacheStrategy.ALL)
                    .into(new SimpleTarget<Bitmap>(300, 300) {
                        @Override
                        public void onResourceReady(Bitmap resource, GlideAnimation glideAnimation) {
                            imageView.setImageBitmap(resource);
                        }
                    });
        } else {
            int defaultAlbumArtSetting = MyApp.getPref().getInt(getString(R.string.pref_default_album_art), 0);
            switch (defaultAlbumArtSetting) {
                case 0:
                    imageView.setImageResource(R.drawable.ic_batman_1);
                    break;

                case 1:
                    imageView.setImageDrawable(UtilityFun.getDefaultAlbumArtDrawable());
                    break;
            }
        }

        navigationView.getMenu().clear(); //clear old inflated items.
        if (signedIn) {
            navigationView.inflateMenu(R.menu.drawer_menu_logged_in);
        } else {
            navigationView.inflateMenu(R.menu.drawer_menu_logged_out);
        }
    }

    @Override
    public void onConnectionFailed(@NonNull ConnectionResult connectionResult) {
        Log.d(Constants.TAG, "onConnectionFailed:" + connectionResult);
    }

    ActionMode actionMode;

    @Override
    public boolean onCreateActionMode(ActionMode mode, Menu menu) {
        if (actionMode != null) {
            MenuInflater inflater = actionMode.getMenuInflater();
            inflater.inflate(R.menu.menu_cab_recyclerview_lyrics, menu);
            return true;
        }
        return false;
    }

    @Override
    public boolean onPrepareActionMode(ActionMode mode, Menu menu) {
        return false;
    }

    @Override
    public boolean onActionItemClicked(ActionMode mode, MenuItem item) {
        return false;
    }

    @Override
    public void onDestroyActionMode(ActionMode mode) {

    }

    private class ViewPagerAdapter extends FragmentPagerAdapter {
        private final List<Fragment> mFragmentList = new ArrayList<>();
        private final List<String> mFragmentTitleList = new ArrayList<>();

        ViewPagerAdapter(FragmentManager manager) {
            super(manager);
        }

        @Override
        public Fragment getItem(int position) {
            return mFragmentList.get(position);
        }

        @Override
        public int getCount() {
            return mFragmentList.size();
        }

        void addFragment(Fragment fragment, String title) {
            mFragmentList.add(fragment);
            mFragmentTitleList.add(title);
        }

        @Override
        public CharSequence getPageTitle(int position) {
            return mFragmentTitleList.get(position);
        }

        View getTabView(int position) {
            // Given you have a custom layout in `res/layout/custom_tab.xml` with a TextView and ImageView
            View v = LayoutInflater.from(getBaseContext()).inflate(R.layout.custom_tab, null);
            TextView tv = v.findViewById(R.id.textview_custom_tab);
            tv.setText(mFragmentTitleList.get(position));
            return v;
        }
    }

    private class ColorSwitchRunnableForImageView implements Runnable {

        ImageView v;
        boolean colorChanged = false;

        public ColorSwitchRunnableForImageView(ImageView v) {
            this.v = v;
        }

        @Override
        public void run() {
            if (!colorChanged) {
                v.setColorFilter(ColorHelper.getWidgetColor());
                colorChanged = true;
                mHandler.postDelayed(this, 200);
            } else {
                v.setColorFilter(ColorHelper.getColor(R.color.colorwhite));
                colorChanged = false;
            }
        }
    }
}
