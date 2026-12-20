package com.zorvexa.imusic.activity;

import android.content.Intent;
import android.os.Bundle;
import android.view.View;
import android.widget.AdapterView;
import android.widget.FrameLayout;
import android.widget.ImageButton;
import android.widget.LinearLayout;
import android.widget.ListView;
import android.widget.TextView;
import android.widget.Toast;

import androidx.appcompat.app.AppCompatActivity;

import com.zorvexa.imusic.R;
import com.zorvexa.imusic.adapter.SongAdapter;
import com.zorvexa.imusic.ads.AdManager;
import com.zorvexa.imusic.manager.FavoritesManager;
import com.zorvexa.imusic.model.Song;
import com.zorvexa.imusic.service.MiniPlayerHelper;

import java.util.ArrayList;

/**
 * Activity displaying the user's favorite songs with location folder information.
 * Shows small native ads at the bottom and plays songs immediately on click.
 */
public class FavoriteActivity extends AppCompatActivity {

    private ListView favoriteListView;
    private LinearLayout emptyFavoritesView;
    private TextView tvFavoriteCount;
    private ImageButton btnBackFavorites;
    private FrameLayout nativeAdContainerFavorites;

    private ArrayList<Song> favoriteSongs = new ArrayList<>();
    private SongAdapter adapter;
    private MiniPlayerHelper miniPlayerHelper;

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        setContentView(R.layout.activity_favorite);

        favoriteListView = findViewById(R.id.favoriteListView);
        emptyFavoritesView = findViewById(R.id.emptyFavoritesView);
        tvFavoriteCount = findViewById(R.id.tvFavoriteCount);
        btnBackFavorites = findViewById(R.id.btnBackFavorites);
        nativeAdContainerFavorites = findViewById(R.id.nativeAdContainerFavorites);

        // Initialize Mini Player
        miniPlayerHelper = new MiniPlayerHelper(this, findViewById(R.id.miniPlayerLayout));

        btnBackFavorites.setOnClickListener(new View.OnClickListener() {
            @Override
            public void onClick(View v) {
                finish();
            }
        });

        // Load small native ad at the bottom of favorites
        AdManager.getInstance().loadSmallNativeAd(this, nativeAdContainerFavorites);

        loadFavorites();

        // Backup ListView onItemClick
        favoriteListView.setOnItemClickListener(new AdapterView.OnItemClickListener() {
            @Override
            public void onItemClick(AdapterView<?> parent, View view, int position, long id) {
                playFavoriteAtPosition(position);
            }
        });
    }

    @Override
    protected void onResume() {
        super.onResume();
        loadFavorites();

        // Ensure interstitial & rewarded ads are preloaded
        AdManager.getInstance().loadInterstitialAd(this);
        AdManager.getInstance().loadRewardedAd(this);

        // Ensure small native ad is loaded if container is empty
        if (nativeAdContainerFavorites != null && nativeAdContainerFavorites.getChildCount() == 0) {
            AdManager.getInstance().loadSmallNativeAd(this, nativeAdContainerFavorites);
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

    private void loadFavorites() {
        favoriteSongs = FavoritesManager.getInstance(this).getFavoriteSongs();
        int count = favoriteSongs.size();
        tvFavoriteCount.setText(count + (count == 1 ? " song" : " songs"));

        if (favoriteSongs.isEmpty()) {
            emptyFavoritesView.setVisibility(View.VISIBLE);
            favoriteListView.setVisibility(View.GONE);
        } else {
            emptyFavoritesView.setVisibility(View.GONE);
            favoriteListView.setVisibility(View.VISIBLE);

            adapter = new SongAdapter(
                    this,
                    favoriteSongs,
                    new SongAdapter.OnFavoriteClickListener() {
                        @Override
                        public void onFavoriteClick(Song song, int position) {
                            FavoritesManager.getInstance(FavoriteActivity.this).removeFavorite(song.getPath());
                            Toast.makeText(FavoriteActivity.this, "Removed from Favorites", Toast.LENGTH_SHORT).show();
                            loadFavorites();
                        }
                    },
                    new SongAdapter.OnSongClickListener() {
                        @Override
                        public void onSongClick(Song song, int position) {
                            playFavoriteAtPosition(position);
                        }
                    }
            );
            favoriteListView.setAdapter(adapter);
        }
    }

    private void playFavoriteAtPosition(final int position) {
        if (position < 0 || position >= favoriteSongs.size()) {
            return;
        }

        final ArrayList<String> paths = new ArrayList<>();
        for (Song s : favoriteSongs) {
            paths.add(s.getPath());
        }

        AdManager.getInstance().onManualSongSelected(FavoriteActivity.this, new Runnable() {
            @Override
            public void run() {
                Intent intent = new Intent(FavoriteActivity.this, PlaySong.class);
                intent.putStringArrayListExtra("songs", paths);
                intent.putExtra("position", position);
                startActivity(intent);
            }
        });
    }

    @Override
    protected void onDestroy() {
        super.onDestroy();
        AdManager.getInstance().destroyNativeAd(nativeAdContainerFavorites);
    }
}
