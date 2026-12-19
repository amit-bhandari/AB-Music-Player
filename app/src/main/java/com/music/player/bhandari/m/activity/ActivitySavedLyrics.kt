package com.music.player.bhandari.m.activity

import android.content.Context
import android.content.Intent
import android.graphics.Bitmap
import android.os.Bundle
import android.os.Handler
import android.os.Looper
import android.text.Editable
import android.text.TextWatcher
import android.util.Log
import android.view.*
import android.view.inputmethod.InputMethodManager
import android.widget.EditText
import androidx.activity.OnBackPressedCallback
import androidx.appcompat.app.AppCompatActivity
import androidx.appcompat.widget.Toolbar
import androidx.core.content.ContextCompat
import androidx.recyclerview.widget.LinearLayoutManager
import androidx.recyclerview.widget.RecyclerView
import com.bumptech.glide.Glide
import com.bumptech.glide.load.engine.DiskCacheStrategy
import com.bumptech.glide.request.animation.GlideAnimation
import com.bumptech.glide.request.target.SimpleTarget
import com.google.android.material.snackbar.Snackbar
import com.music.player.bhandari.m.MyApp
import com.music.player.bhandari.m.R
import com.music.player.bhandari.m.UIElementHelper.ColorHelper
import com.music.player.bhandari.m.databinding.ActivitySavedLyricsBinding
import com.music.player.bhandari.m.databinding.ItemSavedLyricBinding
import com.music.player.bhandari.m.model.Constants
import com.music.player.bhandari.m.qlyrics.LyricsAndArtistInfo.lyrics.Lyrics
import com.music.player.bhandari.m.qlyrics.LyricsAndArtistInfo.offlineStorage.OfflineStorageArtistBio
import com.music.player.bhandari.m.qlyrics.LyricsAndArtistInfo.offlineStorage.OfflineStorageLyrics
import io.github.inflationx.viewpump.ViewPumpContextWrapper
import java.io.Serializable
import java.util.*
import java.util.concurrent.Executors

class ActivitySavedLyrics : AppCompatActivity() {

    private lateinit var mSearchAction: MenuItem
    private var isSearchOpened = false
    private var imm: InputMethodManager? = null
    private lateinit var editSearch: EditText

    val adapter = SavedLyricsAdapter()
    var artistImageUrls: HashMap<String, String> = hashMapOf()
    val handler = Handler(Looper.getMainLooper())
    private val dbExecutor = Executors.newSingleThreadExecutor()
    lateinit var binding: ActivitySavedLyricsBinding

    override fun onCreate(savedInstanceState: Bundle?) {
        ColorHelper.setStatusBarGradiant(this)

        val themeSelector =
            MyApp.getPref().getInt(getString(R.string.pref_theme), Constants.PRIMARY_COLOR.LIGHT)
        when (themeSelector) {
            Constants.PRIMARY_COLOR.DARK -> setTheme(R.style.AppThemeDark)

            Constants.PRIMARY_COLOR.GLOSSY -> setTheme(R.style.AppThemeDark)

            Constants.PRIMARY_COLOR.LIGHT -> setTheme(R.style.AppThemeLight)
        }

        super.onCreate(savedInstanceState)
        binding = ActivitySavedLyricsBinding.inflate(layoutInflater)
        setContentView(binding.root)

        val toolbar = findViewById<Toolbar>(R.id.toolbar_)
        setSupportActionBar(toolbar)

        // add back arrow to toolbar
        if (supportActionBar != null) {
            //getSupportActionBar().setBackgroundDrawable(ColorHelper.GetGradientDrawableToolbar());
            supportActionBar!!.setDisplayHomeAsUpEnabled(true)
            supportActionBar!!.setDisplayShowHomeEnabled(true)
            // Clear Calligraphy3's temporary " " subtitle placeholder cached by ToolbarWidgetWrapper so it isn't restored when exiting search.
            supportActionBar!!.subtitle = null
        }

        binding.recyclerViewSavedLyrics.adapter = adapter
        binding.recyclerViewSavedLyrics.layoutManager = LinearLayoutManager(this)

        title = getString(R.string.nav_saved_lyrics)

        imm = getSystemService(Context.INPUT_METHOD_SERVICE) as InputMethodManager

        dbExecutor.execute {
            //load urls and lyrics in thread and update UI later
            val loadedImageUrls = OfflineStorageArtistBio.getArtistImageUrls()
            val loadedLyrics = OfflineStorageLyrics.getAllSavedLyrics()
            handler.post {
                if (isFinishing || isDestroyed) {
                    return@post
                }
                artistImageUrls = loadedImageUrls
                adapter.setLyrics(loadedLyrics)
                binding.progressBarSavedLyrics.visibility = View.GONE
                if (adapter.isEmpty()) {
                    binding.emptyLyrics.visibility = View.VISIBLE
                } else {
                    binding.recyclerViewSavedLyrics.visibility = View.VISIBLE
                }
                adapter.notifyDataSetChanged()
            }
        }

        onBackPressedDispatcher.addCallback(this, object : OnBackPressedCallback(true) {
            override fun handleOnBackPressed() {
                finish()
                overridePendingTransition(android.R.anim.slide_in_left, android.R.anim.slide_out_right)
            }
        })
    }

    override fun onDestroy() {
        dbExecutor.shutdown()
        handler.removeCallbacksAndMessages(null)
        super.onDestroy()
    }

    override fun onCreateOptionsMenu(menu: Menu?): Boolean {
        menuInflater.inflate(R.menu.menu_saved_lyrics, menu)
        return true
    }

    override fun onPrepareOptionsMenu(menu: Menu?): Boolean {
        mSearchAction = menu?.findItem(R.id.action_search)!!
        if (isSearchOpened) {
            mSearchAction.icon = ContextCompat.getDrawable(this, R.drawable.ic_close_white_24dp)
        } else {
            mSearchAction.icon = ContextCompat.getDrawable(this, R.drawable.ic_search_white_48dp)
        }
        return super.onPrepareOptionsMenu(menu)
    }

    override fun onOptionsItemSelected(item: MenuItem): Boolean {
        when (item.itemId) {
            android.R.id.home -> {
                onBackPressedDispatcher.onBackPressed()
                return true
            }
            R.id.action_search -> {
                handleSearch()
            }
        }
        return super.onOptionsItemSelected(item)
    }

    private fun handleSearch() {
        if (isSearchOpened) { //test if the search is open
            if (supportActionBar != null) {
                supportActionBar!!.setDisplayShowCustomEnabled(false)
                supportActionBar!!.setDisplayShowTitleEnabled(true)
            }

            //hides the keyboard
            var view = currentFocus
            if (view == null) {
                view = View(this)
            }
            imm?.hideSoftInputFromWindow(view.windowToken, 0)

            //add the search icon in the action bar
            mSearchAction.icon = ContextCompat.getDrawable(this, R.drawable.ic_search_white_48dp)
            adapter.filter("")

            isSearchOpened = false
        } else { //open the search entry

            if (supportActionBar != null) {
                supportActionBar!!.setDisplayShowCustomEnabled(true) //enable it to display a custom view
                supportActionBar!!.setCustomView(R.layout.search_bar_layout)//add the custom view
                supportActionBar!!.setDisplayShowTitleEnabled(false) //hide the title
            }
            editSearch =
                supportActionBar!!.customView.findViewById(R.id.edtSearch) //the text editor
            editSearch.addTextChangedListener(object : TextWatcher {
                override fun afterTextChanged(s: Editable) {
                    // TODO Auto-generated method stub
                }

                override fun beforeTextChanged(
                    s: CharSequence,
                    start: Int,
                    count: Int,
                    after: Int
                ) {
                    // TODO Auto-generated method stub
                }

                override fun onTextChanged(s: CharSequence, start: Int, before: Int, count: Int) {
                    Log.d("Search", s.toString())
                    adapter.filter(s.toString())
                }
            })
            editSearch.setOnClickListener {
                imm?.showSoftInput(
                    editSearch,
                    InputMethodManager.SHOW_IMPLICIT
                )
            }

            editSearch.requestFocus()

            //open the keyboard focused in the edtSearch
            imm?.showSoftInput(editSearch, InputMethodManager.SHOW_IMPLICIT)

            mSearchAction.icon = ContextCompat.getDrawable(this, R.drawable.ic_close_white_24dp)
            //add the close icon
            //mSearchAction.setIcon(getResources().getDrawable(R.drawable.cancel));
            isSearchOpened = true
        }
    }

    override fun attachBaseContext(newBase: Context) {
        super.attachBaseContext(ViewPumpContextWrapper.wrap(newBase))
    }

    inner class SavedLyricsAdapter : RecyclerView.Adapter<SavedLyricsAdapter.MyViewHolder>() {

        override fun onCreateViewHolder(parent: ViewGroup, viewType: Int): MyViewHolder {
            return MyViewHolder(
                ItemSavedLyricBinding.inflate(LayoutInflater.from(parent.context), parent, false)
            )
        }

        override fun onBindViewHolder(holder: MyViewHolder, position: Int) {
            holder.binding.trackInfo.text = lyrics[position].track
            holder.binding.playCount.text = lyrics[position].artist
            Glide.with(this@ActivitySavedLyrics)
                .load(artistImageUrls[lyrics[position].originalArtist])
                .asBitmap()
                .thumbnail(0.5f)
                .diskCacheStrategy(DiskCacheStrategy.ALL)
                .into(object : SimpleTarget<Bitmap>() {
                    override fun onResourceReady(
                        resource: Bitmap?,
                        glideAnimation: GlideAnimation<in Bitmap>?
                    ) {
                        holder.binding.imageView.setImageBitmap(resource)
                    }
                })
        }

        private var lyrics: MutableList<Lyrics> = mutableListOf()
        private var copyLyrics: MutableList<Lyrics> = mutableListOf()
        private val deletingLyrics: MutableSet<Lyrics> =
            Collections.newSetFromMap(IdentityHashMap<Lyrics, Boolean>())

        fun setLyrics(lyrics: MutableList<Lyrics>) {
            this.lyrics = lyrics
            copyLyrics.addAll(lyrics)
        }

        fun isEmpty(): Boolean {
            return lyrics.isEmpty()
        }

        override fun getItemCount(): Int {
            return lyrics.size
        }

        fun filter(keyword: String) {
            lyrics.clear()
            if (keyword.isEmpty()) {
                lyrics.addAll(copyLyrics)
            } else {
                copyLyrics.forEach { lyric ->
                    if (lyric.track.contains(keyword, true) || lyric.artist.contains(keyword, true))
                        lyrics.add(lyric)
                }
            }
            notifyDataSetChanged()
        }

        inner class MyViewHolder(val binding: ItemSavedLyricBinding) :
            RecyclerView.ViewHolder(binding.root),
            View.OnClickListener {

            init {
                binding.root.setOnClickListener(this)
                binding.delete.setOnClickListener(this)
            }

            override fun onClick(v: View?) {
                val position =
                    bindingAdapterPosition  //adapter position changes sometimes in between, don't know why
                if (position == RecyclerView.NO_POSITION || position !in lyrics.indices) {
                    return
                }
                when (v?.id) {
                    R.id.root_view_item_saved_lyrics -> {
                        if (lyrics[position] in deletingLyrics) {
                            return
                        }
                        val intent = Intent(this@ActivitySavedLyrics, ActivityLyricView::class.java)
                        intent.putExtra("track_title", lyrics[position].originalTrack)
                        intent.putExtra("artist", lyrics[position].originalArtist)
                        intent.putExtra("lyrics", lyrics[position] as Serializable)
                        startActivity(intent)
                        overridePendingTransition(R.anim.slide_in_right, R.anim.slide_out_left)
                    }

                    R.id.delete -> {
                        if (dbExecutor.isShutdown) {
                            return
                        }
                        val targetLyric = lyrics[position]
                        if (!deletingLyrics.add(targetLyric)) {
                            return
                        }
                        dbExecutor.execute {
                            val deleted = OfflineStorageLyrics.clearLyricsFromDB(
                                targetLyric.originalTrack,
                                targetLyric.trackId
                            )
                            handler.post {
                                deletingLyrics.remove(targetLyric)
                                if (isFinishing || isDestroyed) {
                                    return@post
                                }
                                if (deleted) {
                                    Snackbar.make(
                                        this@ActivitySavedLyrics.binding.root,
                                        getString(R.string.lyrics_removed),
                                        Snackbar.LENGTH_SHORT
                                    ).show()
                                    copyLyrics.removeAll { it === targetLyric }
                                    val currentIndex = lyrics.indexOfFirst { it === targetLyric }
                                    if (currentIndex >= 0) {
                                        lyrics.removeAt(currentIndex)
                                        notifyItemRemoved(currentIndex)
                                    }
                                    if (copyLyrics.isEmpty()) {
                                        this@ActivitySavedLyrics.binding.emptyLyrics.visibility =
                                            View.VISIBLE
                                        this@ActivitySavedLyrics.binding.recyclerViewSavedLyrics.visibility =
                                            View.GONE
                                    }
                                } else {
                                    Snackbar.make(
                                        this@ActivitySavedLyrics.binding.root,
                                        getString(R.string.error_removing),
                                        Snackbar.LENGTH_SHORT
                                    ).show()
                                }
                            }
                        }
                    }
                }
            }
        }

    }

}