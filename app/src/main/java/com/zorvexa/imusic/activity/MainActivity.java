package com.zorvexa.imusic.activity;

import android.Manifest;
import android.content.Context;
import android.content.Intent;
import android.content.pm.PackageManager;
import android.database.Cursor;
import android.net.Uri;
import android.os.Build;
import android.os.Bundle;
import android.os.Handler;
import android.os.Looper;
import android.provider.MediaStore;
import android.text.Editable;
import android.text.TextWatcher;
import android.view.View;
import android.view.inputmethod.InputMethodManager;
import android.widget.EditText;
import android.widget.FrameLayout;
import android.widget.ImageButton;
import android.widget.LinearLayout;
import android.widget.ListView;
import android.widget.TextView;
import android.widget.Toast;

import androidx.annotation.NonNull;
import androidx.appcompat.app.AppCompatActivity;
import androidx.core.app.ActivityCompat;
import androidx.core.content.ContextCompat;

import com.zorvexa.imusic.R;
import com.zorvexa.imusic.adapter.FolderAdapter;
import com.zorvexa.imusic.adapter.SongAdapter;
import com.zorvexa.imusic.ads.AdManager;
import com.zorvexa.imusic.manager.FavoritesManager;
import com.zorvexa.imusic.manager.SongQueueHolder;
import com.zorvexa.imusic.model.MusicFolder;
import com.zorvexa.imusic.model.Song;
import com.zorvexa.imusic.service.MiniPlayerHelper;
import com.zorvexa.imusic.service.MusicService;
import com.karumi.dexter.Dexter;
import com.karumi.dexter.PermissionToken;
import com.karumi.dexter.listener.PermissionDeniedResponse;
import com.karumi.dexter.listener.PermissionGrantedResponse;
import com.karumi.dexter.listener.PermissionRequest;
import com.karumi.dexter.listener.single.PermissionListener;

import java.io.File;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.Map;
import java.util.Set;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;

public class MainActivity extends AppCompatActivity {

    private static final String KEY_IS_FOLDER_TAB = "is_folder_tab_active";
    private static final String KEY_SEARCH_QUERY = "local_search_query";

    private static final Set<String> SUPPORTED_AUDIO_EXTENSIONS = new HashSet<>(Arrays.asList(
            ".mp3", ".m4a", ".wav", ".aac", ".flac", ".ogg", ".opus",
            ".3gp", ".amr", ".wma", ".mid", ".m4p", ".webm", ".oga"
    ));

    private ListView folderListView;
    private ListView listview;
    private ListView searchListView;
    private FrameLayout nativeAdContainer;
    private TextView tvSongCount;
    private TextView tvFavoritesLabel;
    private LinearLayout btnOpenFavorites;
    private LinearLayout emptySongsView;
    private LinearLayout noSearchResultsView;
    private TextView tvNoSearchSubtitle;
    private TextView tabFolders;
    private TextView tabAllSongs;
    private View tabLayout;
    private View musicFetchShimmer;

    // Search views
    private EditText etLocalSearch;
    private ImageButton btnClearLocalSearch;

    private boolean isFolderTabActive = true;
    private boolean isFetchingMusic = false;
    private boolean hasLoadedMusic = false;

    private final ExecutorService musicLoadExecutor = Executors.newSingleThreadExecutor();
    private final Handler mainHandler = new Handler(Looper.getMainLooper());

    private final ArrayList<MusicFolder> folderList = new ArrayList<>();
    private final ArrayList<Song> allSongObjects = new ArrayList<>();
    private final ArrayList<String> allSongPaths = new ArrayList<>();

    private final ArrayList<Song> searchSongObjects = new ArrayList<>();
    private final ArrayList<String> searchSongPaths = new ArrayList<>();

    private FolderAdapter folderAdapter;
    private SongAdapter allSongsAdapter;
    private SongAdapter searchSongsAdapter;
    private MiniPlayerHelper miniPlayerHelper;

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        setContentView(R.layout.activity_main);

        folderListView = findViewById(R.id.folderListView);
        listview = findViewById(R.id.listview);
        searchListView = findViewById(R.id.searchListView);
        nativeAdContainer = findViewById(R.id.nativeAdContainer);
        tvSongCount = findViewById(R.id.tvSongCount);
        tvFavoritesLabel = findViewById(R.id.tvFavoritesLabel);
        btnOpenFavorites = findViewById(R.id.btnOpenFavorites);
        emptySongsView = findViewById(R.id.emptySongsView);
        noSearchResultsView = findViewById(R.id.noSearchResultsView);
        tvNoSearchSubtitle = findViewById(R.id.tvNoSearchSubtitle);
        tabFolders = findViewById(R.id.tabFolders);
        tabAllSongs = findViewById(R.id.tabAllSongs);
        tabLayout = findViewById(R.id.tabLayout);
        musicFetchShimmer = findViewById(R.id.musicFetchShimmer);

        etLocalSearch = findViewById(R.id.etLocalSearch);
        btnClearLocalSearch = findViewById(R.id.btnClearLocalSearch);

        // Initialize Mini Player
        miniPlayerHelper = new MiniPlayerHelper(this, findViewById(R.id.miniPlayerLayout));

        setupTabs();
        setupSearch();

        if (savedInstanceState != null) {
            isFolderTabActive = savedInstanceState.getBoolean(KEY_IS_FOLDER_TAB, true);
            String savedQuery = savedInstanceState.getString(KEY_SEARCH_QUERY, "");
            if (savedQuery != null && !savedQuery.isEmpty() && etLocalSearch != null) {
                etLocalSearch.setText(savedQuery);
            }
            if (isFolderTabActive) {
                selectFolderTab();
            } else {
                selectAllSongsTab();
            }
        }

        // Open FavoriteActivity
        btnOpenFavorites.setOnClickListener(new View.OnClickListener() {
            @Override
            public void onClick(View v) {
                AdManager.getInstance().showInterstitialAd(MainActivity.this, new Runnable() {
                    @Override
                    public void run() {
                        Intent intent = new Intent(MainActivity.this, FavoriteActivity.class);
                        startActivity(intent);
                    }
                });
            }
        });

        // Load Small Native Ad at bottom of screen
        AdManager.getInstance().loadSmallNativeAd(this, nativeAdContainer);

        // Open audio from external file viewer
        if (Intent.ACTION_VIEW.equals(getIntent().getAction())) {
            Uri songUri = getIntent().getData();

            if (songUri != null) {
                Intent intent = new Intent(this, PlaySong.class);
                intent.setData(songUri);
                intent.addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION);
                startActivity(intent);
                finish();
                return;
            }
        }

        requestAudioPermissionAndLoad();
    }

    private void setupTabs() {
        tabFolders.setOnClickListener(new View.OnClickListener() {
            @Override
            public void onClick(View v) {
                selectFolderTab();
            }
        });

        tabAllSongs.setOnClickListener(new View.OnClickListener() {
            @Override
            public void onClick(View v) {
                selectAllSongsTab();
            }
        });
    }

    private void setupSearch() {
        // Setup search adapter
        searchSongsAdapter = new SongAdapter(
                MainActivity.this,
                searchSongObjects,
                new SongAdapter.OnFavoriteClickListener() {
                    @Override
                    public void onFavoriteClick(Song song, int position) {
                        boolean isFav = FavoritesManager.getInstance(MainActivity.this).toggleFavorite(song);
                        song.setFavorite(isFav);
                        searchSongsAdapter.notifyDataSetChanged();
                        if (allSongsAdapter != null) {
                            allSongsAdapter.notifyDataSetChanged();
                        }
                        updateFavoritesButton();
                        Toast.makeText(
                                MainActivity.this,
                                isFav ? "Added to Favorites ❤️" : "Removed from Favorites",
                                Toast.LENGTH_SHORT
                        ).show();
                    }
                },
                new SongAdapter.OnSongClickListener() {
                    @Override
                    public void onSongClick(Song song, int position) {
                        playSearchResultAtPosition(position);
                    }
                }
        );
        searchListView.setAdapter(searchSongsAdapter);

        // Real-time local search listener
        etLocalSearch.addTextChangedListener(new TextWatcher() {
            @Override
            public void beforeTextChanged(CharSequence s, int start, int count, int after) {}

            @Override
            public void onTextChanged(CharSequence s, int start, int before, int count) {
                String query = s.toString().trim();
                if (query.isEmpty()) {
                    btnClearLocalSearch.setVisibility(View.GONE);
                    clearSearch();
                } else {
                    btnClearLocalSearch.setVisibility(View.VISIBLE);
                    filterLocalSongs(query);
                }
            }

            @Override
            public void afterTextChanged(Editable s) {}
        });

        btnClearLocalSearch.setOnClickListener(new View.OnClickListener() {
            @Override
            public void onClick(View v) {
                etLocalSearch.setText("");
                hideKeyboard();
            }
        });
    }

    private void filterLocalSongs(String query) {
        if (isFetchingMusic) {
            return;
        }
        searchSongObjects.clear();
        searchSongPaths.clear();

        String lower = query.toLowerCase();
        for (Song song : allSongObjects) {
            boolean matchTitle = song.getName() != null && song.getName().toLowerCase().contains(lower);
            boolean matchArtist = song.getArtist() != null && song.getArtist().toLowerCase().contains(lower);
            boolean matchFolder = song.getFolderName() != null && song.getFolderName().toLowerCase().contains(lower);

            if (matchTitle || matchArtist || matchFolder) {
                searchSongObjects.add(song);
                searchSongPaths.add(song.getPath());
            }
        }

        folderListView.setVisibility(View.GONE);
        listview.setVisibility(View.GONE);
        emptySongsView.setVisibility(View.GONE);

        if (searchSongObjects.isEmpty()) {
            searchListView.setVisibility(View.GONE);
            noSearchResultsView.setVisibility(View.VISIBLE);
            if (tvNoSearchSubtitle != null) {
                tvNoSearchSubtitle.setText("No songs match \"" + query + "\".");
            }
            tvSongCount.setText("0 songs found");
        } else {
            noSearchResultsView.setVisibility(View.GONE);
            searchListView.setVisibility(View.VISIBLE);
            searchSongsAdapter.notifyDataSetChanged();
            int count = searchSongObjects.size();
            tvSongCount.setText("Found " + count + (count == 1 ? " song" : " songs"));
        }
    }

    private void clearSearch() {
        if (isFetchingMusic) {
            return;
        }
        searchSongObjects.clear();
        searchSongPaths.clear();
        searchListView.setVisibility(View.GONE);
        noSearchResultsView.setVisibility(View.GONE);

        if (folderList.isEmpty()) {
            emptySongsView.setVisibility(View.VISIBLE);
            folderListView.setVisibility(View.GONE);
            listview.setVisibility(View.GONE);
            tvSongCount.setText("0 songs found");
        } else {
            emptySongsView.setVisibility(View.GONE);
            if (isFolderTabActive) {
                selectFolderTab();
            } else {
                selectAllSongsTab();
            }
        }
    }

    private void playSearchResultAtPosition(final int position) {
        if (position < 0 || position >= searchSongPaths.size()) {
            return;
        }
        final ArrayList<String> snapshotPaths = new ArrayList<>(searchSongPaths);

        AdManager.getInstance().onManualSongSelected(MainActivity.this, new Runnable() {
            @Override
            public void run() {
                SongQueueHolder.getInstance().setPendingPlaylist(snapshotPaths);
                Intent intent = new Intent(MainActivity.this, PlaySong.class);
                intent.putExtra("use_queue_holder", true);
                intent.putExtra("position", position);
                startActivity(intent);
            }
        });
    }

    private void hideKeyboard() {
        View view = getCurrentFocus();
        if (view != null) {
            InputMethodManager imm = (InputMethodManager) getSystemService(Context.INPUT_METHOD_SERVICE);
            if (imm != null) {
                imm.hideSoftInputFromWindow(view.getWindowToken(), 0);
            }
        }
    }

    private void selectFolderTab() {
        isFolderTabActive = true;
        tabFolders.setBackgroundResource(R.drawable.bg_tab_selected);
        tabFolders.setTextColor(0xFFFFFFFF);

        tabAllSongs.setBackgroundColor(0x00000000);
        tabAllSongs.setTextColor(0xFFB0B0C0);

        if (isFetchingMusic) {
            return;
        }

        folderListView.setVisibility(View.VISIBLE);
        listview.setVisibility(View.GONE);

        tvSongCount.setText(folderList.size() + " folders • " + allSongObjects.size() + " songs");
    }

    private void selectAllSongsTab() {
        isFolderTabActive = false;
        tabAllSongs.setBackgroundResource(R.drawable.bg_tab_selected);
        tabAllSongs.setTextColor(0xFFFFFFFF);

        tabFolders.setBackgroundColor(0x00000000);
        tabFolders.setTextColor(0xFFB0B0C0);

        if (isFetchingMusic) {
            return;
        }

        listview.setVisibility(View.VISIBLE);
        folderListView.setVisibility(View.GONE);

        tvSongCount.setText(allSongObjects.size() + " songs total");
    }

    @Override
    protected void onResume() {
        super.onResume();
        AdManager.getInstance().loadInterstitialAd(this);
        AdManager.getInstance().loadRewardedAd(this);
        if (!hasLoadedMusic && !isFetchingMusic && hasAudioPermission()) {
            fetchMusicWithShimmer();
        }
        updateFavoritesButton();
        if (allSongsAdapter != null) {
            allSongsAdapter.notifyDataSetChanged();
        }
        if (searchSongsAdapter != null) {
            searchSongsAdapter.notifyDataSetChanged();
        }
        if (miniPlayerHelper != null) {
            miniPlayerHelper.onResume();
        }
    }

    @Override
    protected void onPause() {
        super.onPause();
        if (miniPlayerHelper != null) {
            miniPlayerHelper.onPause();
        }
    }

    private void updateFavoritesButton() {
        int favCount = FavoritesManager.getInstance(this).getFavoriteSongs().size();
        if (favCount > 0) {
            tvFavoritesLabel.setText("Favorites (" + favCount + ")");
        } else {
            tvFavoritesLabel.setText("Favorites");
        }
    }

    private String getAudioPermission() {
        return Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU
                ? Manifest.permission.READ_MEDIA_AUDIO
                : Manifest.permission.READ_EXTERNAL_STORAGE;
    }

    private boolean hasAudioPermission() {
        return ContextCompat.checkSelfPermission(this, getAudioPermission()) == PackageManager.PERMISSION_GRANTED;
    }

    private void requestNotificationPermissionIfNeeded() {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
            if (ContextCompat.checkSelfPermission(this, Manifest.permission.POST_NOTIFICATIONS) != PackageManager.PERMISSION_GRANTED) {
                ActivityCompat.requestPermissions(this, new String[]{Manifest.permission.POST_NOTIFICATIONS}, 102);
            }
        }
    }

    private void requestAudioPermissionAndLoad() {
        Dexter.withContext(this)
                .withPermission(getAudioPermission())
                .withListener(new PermissionListener() {
                    @Override
                    public void onPermissionGranted(PermissionGrantedResponse response) {
                        fetchMusicWithShimmer();
                        requestNotificationPermissionIfNeeded();
                    }

                    @Override
                    public void onPermissionDenied(PermissionDeniedResponse response) {
                        isFetchingMusic = false;
                        if (musicFetchShimmer != null) {
                            musicFetchShimmer.setVisibility(View.GONE);
                        }
                        emptySongsView.setVisibility(View.VISIBLE);
                        folderListView.setVisibility(View.GONE);
                        listview.setVisibility(View.GONE);
                        tvSongCount.setText("Permission required");
                        Toast.makeText(MainActivity.this, "Audio permission is required to view music folders", Toast.LENGTH_LONG).show();
                        requestNotificationPermissionIfNeeded();
                    }

                    @Override
                    public void onPermissionRationaleShouldBeShown(
                            PermissionRequest permissionRequest,
                            PermissionToken permissionToken) {
                        permissionToken.continuePermissionRequest();
                    }
                })
                .check();
    }

    /**
     * Immediately opens the PlaySong player screen and begins playback.
     * Shows a Rewarded Ad after 3 manual song selections.
     */
    private void playSongAtPosition(final int position) {
        if (position < 0 || position >= allSongPaths.size()) {
            return;
        }
        final ArrayList<String> snapshotPaths = new ArrayList<>(allSongPaths);

        AdManager.getInstance().onManualSongSelected(MainActivity.this, new Runnable() {
            @Override
            public void run() {
                SongQueueHolder.getInstance().setPendingPlaylist(snapshotPaths);
                Intent intent = new Intent(MainActivity.this, PlaySong.class);
                intent.putExtra("use_queue_holder", true);
                intent.putExtra("position", position);
                startActivity(intent);
            }
        });
    }

    /**
     * Displays the music fetch Shimmer skeleton while scanning audio files asynchronously.
     */
    private void fetchMusicWithShimmer() {
        isFetchingMusic = true;
        final long startTime = System.currentTimeMillis();

        if (musicFetchShimmer != null) {
            musicFetchShimmer.setVisibility(View.VISIBLE);
        }
        emptySongsView.setVisibility(View.GONE);
        folderListView.setVisibility(View.GONE);
        listview.setVisibility(View.GONE);
        tvSongCount.setText("Loading music...");

        musicLoadExecutor.execute(new Runnable() {
            @Override
            public void run() {
                final ArrayList<MusicFolder> loadedFolders = new ArrayList<>();
                final ArrayList<Song> loadedSongs = new ArrayList<>();
                final ArrayList<String> loadedPaths = new ArrayList<>();
                scanMusicFiles(loadedFolders, loadedSongs, loadedPaths);

                long elapsed = System.currentTimeMillis() - startTime;
                long delayMs = Math.max(0L, 550L - elapsed);

                mainHandler.postDelayed(new Runnable() {
                    @Override
                    public void run() {
                        if (isFinishing() || isDestroyed()) {
                            return;
                        }
                        applyLoadedMusicFiles(loadedFolders, loadedSongs, loadedPaths);
                    }
                }, delayMs);
            }
        });
    }

    private void applyLoadedMusicFiles(
            ArrayList<MusicFolder> loadedFolders,
            ArrayList<Song> loadedSongs,
            ArrayList<String> loadedPaths) {
        isFetchingMusic = false;
        hasLoadedMusic = true;
        if (musicFetchShimmer != null) {
            musicFetchShimmer.setVisibility(View.GONE);
        }

        folderList.clear();
        folderList.addAll(loadedFolders);
        allSongObjects.clear();
        allSongObjects.addAll(loadedSongs);
        allSongPaths.clear();
        allSongPaths.addAll(loadedPaths);

        updateFavoritesButton();

        if (folderList.isEmpty()) {
            emptySongsView.setVisibility(View.VISIBLE);
            folderListView.setVisibility(View.GONE);
            listview.setVisibility(View.GONE);
            tvSongCount.setText("0 songs found");
        } else {
            emptySongsView.setVisibility(View.GONE);

            // Setup Folders Adapter
            folderAdapter = new FolderAdapter(MainActivity.this, folderList);
            folderListView.setAdapter(folderAdapter);

            // Clicking a folder opens FolderSongsActivity
            folderListView.setOnItemClickListener(new android.widget.AdapterView.OnItemClickListener() {
                @Override
                public void onItemClick(android.widget.AdapterView<?> parent, View view, int position, long id) {
                    MusicFolder selectedFolder = folderList.get(position);
                    SongQueueHolder.getInstance().setPendingFolderSongs(selectedFolder.getSongs());
                    Intent intent = new Intent(MainActivity.this, FolderSongsActivity.class);
                    intent.putExtra("folder_name", selectedFolder.getName());
                    intent.putExtra("folder_path", selectedFolder.getPath());
                    startActivity(intent);
                }
            });

            // Setup All Songs Adapter with direct click listener
            allSongsAdapter = new SongAdapter(
                    MainActivity.this,
                    allSongObjects,
                    new SongAdapter.OnFavoriteClickListener() {
                        @Override
                        public void onFavoriteClick(Song song, int position) {
                            boolean isFav = FavoritesManager.getInstance(MainActivity.this).toggleFavorite(song);
                            song.setFavorite(isFav);
                            allSongsAdapter.notifyDataSetChanged();
                            if (searchSongsAdapter != null) {
                                searchSongsAdapter.notifyDataSetChanged();
                            }
                            updateFavoritesButton();
                            Toast.makeText(
                                    MainActivity.this,
                                    isFav ? "Added to Favorites ❤️" : "Removed from Favorites",
                                    Toast.LENGTH_SHORT
                            ).show();
                        }
                    },
                    new SongAdapter.OnSongClickListener() {
                        @Override
                        public void onSongClick(Song song, int position) {
                            playSongAtPosition(position);
                        }
                    }
            );
            listview.setAdapter(allSongsAdapter);

            String activeQuery = etLocalSearch != null ? etLocalSearch.getText().toString().trim() : "";
            if (!activeQuery.isEmpty()) {
                filterLocalSongs(activeQuery);
            } else if (isFolderTabActive) {
                selectFolderTab();
            } else {
                selectAllSongsTab();
            }
        }
    }

    /**
     * Loads all audio files and groups them by their storage folder.
     */
    private void scanMusicFiles(
            ArrayList<MusicFolder> outFolders,
            ArrayList<Song> outSongs,
            ArrayList<String> outPaths) {
        Map<String, MusicFolder> folderMap = new LinkedHashMap<>();

        String[] projection = {
                MediaStore.Audio.Media.TITLE,
                MediaStore.Audio.Media.DISPLAY_NAME,
                MediaStore.Audio.Media.DATA,
                MediaStore.Audio.Media.ARTIST,
                MediaStore.Audio.Media.DURATION
        };

        Cursor cursor = getContentResolver().query(
                MediaStore.Audio.Media.EXTERNAL_CONTENT_URI,
                projection,
                null,
                null,
                MediaStore.Audio.Media.DISPLAY_NAME + " ASC"
        );

        if (cursor != null) {
            int titleCol = cursor.getColumnIndex(MediaStore.Audio.Media.TITLE);
            int nameCol = cursor.getColumnIndex(MediaStore.Audio.Media.DISPLAY_NAME);
            int pathCol = cursor.getColumnIndex(MediaStore.Audio.Media.DATA);
            int artistCol = cursor.getColumnIndex(MediaStore.Audio.Media.ARTIST);
            int durationCol = cursor.getColumnIndex(MediaStore.Audio.Media.DURATION);

            FavoritesManager favManager = FavoritesManager.getInstance(this);

            while (cursor.moveToNext()) {
                String path = (pathCol != -1) ? cursor.getString(pathCol) : null;
                String displayName = (nameCol != -1) ? cursor.getString(nameCol) : null;
                String title = (titleCol != -1) ? cursor.getString(titleCol) : null;
                String artist = (artistCol != -1) ? cursor.getString(artistCol) : "Unknown Artist";
                long duration = (durationCol != -1) ? cursor.getLong(durationCol) : 0L;

                if (path == null) continue;

                if (isSupportedAudioFile(displayName, path)) {
                    File file = new File(path);
                    if (!file.exists()) continue;

                    String songName = (title != null && !title.trim().isEmpty()) ? title : (displayName != null ? cleanFileName(displayName) : file.getName());
                    String folderName = file.getParentFile() != null ? file.getParentFile().getName() : "Music";
                    String folderPath = file.getParentFile() != null ? file.getParentFile().getAbsolutePath() : "";

                    boolean isFav = favManager.isFavorite(path);
                    Song song = new Song(songName, path, folderName, folderPath, artist, duration, isFav);

                    outSongs.add(song);
                    outPaths.add(path);

                    // Group into folder
                    MusicFolder folder = folderMap.get(folderPath);
                    if (folder == null) {
                        folder = new MusicFolder(folderName, folderPath);
                        folderMap.put(folderPath, folder);
                    }
                    folder.addSong(song);
                }
            }

            cursor.close();
        }

        outFolders.addAll(folderMap.values());
    }

    private boolean isSupportedAudioFile(String displayName, String path) {
        String target = displayName != null ? displayName : path;
        if (target == null) return false;
        String lower = target.toLowerCase();
        for (String ext : SUPPORTED_AUDIO_EXTENSIONS) {
            if (lower.endsWith(ext)) {
                return true;
            }
        }
        return false;
    }

    private String cleanFileName(String name) {
        int dotIndex = name.lastIndexOf('.');
        if (dotIndex > 0) {
            return name.substring(0, dotIndex);
        }
        return name;
    }

    @Override
    protected void onSaveInstanceState(@NonNull Bundle outState) {
        super.onSaveInstanceState(outState);
        outState.putBoolean(KEY_IS_FOLDER_TAB, isFolderTabActive);
        if (etLocalSearch != null) {
            outState.putString(KEY_SEARCH_QUERY, etLocalSearch.getText().toString());
        }
    }

    @Override
    protected void onDestroy() {
        super.onDestroy();
        mainHandler.removeCallbacksAndMessages(null);
        musicLoadExecutor.shutdownNow();
        AdManager.getInstance().destroyNativeAd(nativeAdContainer);
    }
}
