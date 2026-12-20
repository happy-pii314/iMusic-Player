package com.zorvexa.imusic.activity;

import android.content.Intent;
import android.os.Bundle;
import android.view.View;
import android.widget.FrameLayout;
import android.widget.ImageButton;
import android.widget.ListView;
import android.widget.TextView;
import android.widget.Toast;

import androidx.appcompat.app.AppCompatActivity;

import com.zorvexa.imusic.R;
import com.zorvexa.imusic.adapter.SongAdapter;
import com.zorvexa.imusic.ads.AdManager;
import com.zorvexa.imusic.manager.FavoritesManager;
import com.zorvexa.imusic.manager.SongQueueHolder;
import com.zorvexa.imusic.model.Song;
import com.zorvexa.imusic.service.MiniPlayerHelper;

import java.util.ArrayList;

/**
 * Activity displaying the songs contained inside a specific storage folder.
 * Opens the play music screen (PlaySong) immediately upon clicking any song.
 */
public class FolderSongsActivity extends AppCompatActivity {

    private ImageButton btnBackFolderSongs;
    private TextView tvFolderTitle;
    private TextView tvFolderSongCount;
    private ListView folderSongsListView;
    private FrameLayout nativeAdContainerFolder;

    private String folderName;
    private ArrayList<Song> folderSongs = new ArrayList<>();
    private SongAdapter songAdapter;
    private MiniPlayerHelper miniPlayerHelper;

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        setContentView(R.layout.activity_folder_songs);

        btnBackFolderSongs = findViewById(R.id.btnBackFolderSongs);
        tvFolderTitle = findViewById(R.id.tvFolderTitle);
        tvFolderSongCount = findViewById(R.id.tvFolderSongCount);
        folderSongsListView = findViewById(R.id.folderSongsListView);
        nativeAdContainerFolder = findViewById(R.id.nativeAdContainerFolder);

        // Initialize Mini Player
        miniPlayerHelper = new MiniPlayerHelper(this, findViewById(R.id.miniPlayerLayout));

        btnBackFolderSongs.setOnClickListener(new View.OnClickListener() {
            @Override
            public void onClick(View v) {
                finish();
            }
        });

        // Retrieve data from SongQueueHolder (or safe Serializable fallback)
        Intent intent = getIntent();
        ArrayList<Song> holderSongs = SongQueueHolder.getInstance().consumePendingFolderSongs();
        if (holderSongs != null) {
            folderSongs = holderSongs;
        }
        if (intent != null) {
            folderName = intent.getStringExtra("folder_name");
            if (folderSongs.isEmpty()) {
                Object extra = intent.getSerializableExtra("folder_songs");
                if (extra instanceof java.util.List<?>) {
                    for (Object item : (java.util.List<?>) extra) {
                        if (item instanceof Song) {
                            folderSongs.add((Song) item);
                        }
                    }
                }
            }
        }

        if (folderName == null || folderName.isEmpty()) {
            folderName = "Folder";
        }
        tvFolderTitle.setText(folderName);

        int count = folderSongs.size();
        tvFolderSongCount.setText(count + (count == 1 ? " song" : " songs"));

        // Setup SongAdapter with both favorite toggle and song row click to play
        songAdapter = new SongAdapter(
                this,
                folderSongs,
                new SongAdapter.OnFavoriteClickListener() {
                    @Override
                    public void onFavoriteClick(Song song, int position) {
                        boolean isFav = FavoritesManager.getInstance(FolderSongsActivity.this).toggleFavorite(song);
                        song.setFavorite(isFav);
                        songAdapter.notifyDataSetChanged();
                        Toast.makeText(
                                FolderSongsActivity.this,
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
        folderSongsListView.setAdapter(songAdapter);

        // Load Small Native Ad at bottom
        AdManager.getInstance().loadSmallNativeAd(this, nativeAdContainerFolder);
    }

    /**
     * Opens PlaySong screen immediately and plays the selected song from this folder.
     */
    private void playSongAtPosition(final int position) {
        if (position < 0 || position >= folderSongs.size()) {
            return;
        }

        final ArrayList<String> paths = new ArrayList<>();
        for (Song s : folderSongs) {
            paths.add(s.getPath());
        }

        AdManager.getInstance().onManualSongSelected(FolderSongsActivity.this, new Runnable() {
            @Override
            public void run() {
                SongQueueHolder.getInstance().setPendingPlaylist(paths);
                Intent playerIntent = new Intent(FolderSongsActivity.this, PlaySong.class);
                playerIntent.putExtra("use_queue_holder", true);
                playerIntent.putExtra("position", position);
                startActivity(playerIntent);
            }
        });
    }

    @Override
    protected void onResume() {
        super.onResume();
        AdManager.getInstance().loadRewardedAd(this);
        if (songAdapter != null) {
            songAdapter.notifyDataSetChanged();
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

    @Override
    protected void onDestroy() {
        super.onDestroy();
        AdManager.getInstance().destroyNativeAd(nativeAdContainerFolder);
    }
}
