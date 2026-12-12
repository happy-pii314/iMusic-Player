package com.zorvexa.imusic.activity;

import android.content.ComponentName;
import android.content.Intent;
import android.content.ServiceConnection;
import android.graphics.Bitmap;
import android.graphics.BitmapFactory;
import android.graphics.Color;
import android.media.MediaMetadataRetriever;
import android.net.Uri;
import android.os.Bundle;
import android.os.Handler;
import android.os.IBinder;
import android.view.View;
import android.widget.ImageButton;
import android.widget.ImageView;
import android.widget.SeekBar;
import android.widget.TextView;
import android.widget.Toast;

import androidx.appcompat.app.AppCompatActivity;
import androidx.core.content.ContextCompat;

import com.zorvexa.imusic.R;
import com.zorvexa.imusic.ads.AdManager;
import com.zorvexa.imusic.manager.FavoritesManager;
import com.zorvexa.imusic.model.Song;
import com.zorvexa.imusic.service.MusicService;

import java.io.File;
import java.util.ArrayList;

public class PlaySong extends AppCompatActivity implements MusicService.PlaybackStateListener {

    TextView songName, songFolder, currentTime, totalTime;
    SeekBar seekBar;
    ImageView songImage;
    ImageButton btnPlay, btnNext, btnPrev, btnShuffle, btnRepeat;
    ImageButton btnBackPlayer, btnPlayerFavorite;

    ArrayList<String> songs = new ArrayList<>();

    int position;
    boolean isShuffle = false;
    boolean isRepeat = false;

    MusicService musicService;
    boolean serviceBound = false;

    Handler handler = new Handler();

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        setContentView(R.layout.activity_play_song);

        songName = findViewById(R.id.songName);
        songFolder = findViewById(R.id.songFolder);
        currentTime = findViewById(R.id.currentTime);
        totalTime = findViewById(R.id.totalTime);
        seekBar = findViewById(R.id.seekBar);
        songImage = findViewById(R.id.songImage);

        btnPlay = findViewById(R.id.btnPlay);
        btnNext = findViewById(R.id.btnNext);
        btnPrev = findViewById(R.id.btnPrev);
        btnShuffle = findViewById(R.id.btnShuffle);
        btnRepeat = findViewById(R.id.btnRepeat);

        btnBackPlayer = findViewById(R.id.btnBackPlayer);
        btnPlayerFavorite = findViewById(R.id.btnPlayerFavorite);

        btnBackPlayer.setOnClickListener(new View.OnClickListener() {
            @Override
            public void onClick(View v) {
                finish();
            }
        });

        btnPlayerFavorite.setOnClickListener(new View.OnClickListener() {
            @Override
            public void onClick(View v) {
                if (!serviceBound || musicService == null) return;
                String path = musicService.getCurrentSongPath();
                if (path == null) return;

                String name = musicService.getSongName();
                File file = new File(path);
                String folderName = file.getParentFile() != null ? file.getParentFile().getName() : "Music";
                String folderPath = file.getParentFile() != null ? file.getParentFile().getAbsolutePath() : "";

                Song song = new Song(name, path, folderName, folderPath, "Unknown Artist", musicService.getDuration());
                boolean isFav = FavoritesManager.getInstance(PlaySong.this).toggleFavorite(song);
                updateFavoriteButton(isFav);

                Toast.makeText(
                        PlaySong.this,
                        isFav ? "Added to Favorites ❤️" : "Removed from Favorites",
                        Toast.LENGTH_SHORT
                ).show();
            }
        });

        boolean fromMiniPlayer = getIntent().getBooleanExtra("from_mini_player", false);
        boolean fromNotification = getIntent().getBooleanExtra("from_notification", false);

        MusicService runningService = MusicService.getInstance();
        boolean resumeSession = (fromMiniPlayer || fromNotification || getIntent().getStringArrayListExtra("songs") == null)
                && runningService != null && runningService.hasActiveSong();

        if (resumeSession) {
            // Re-connect to active service without restarting track
            songs = runningService.getSongs();
            position = runningService.getPosition();
            isShuffle = runningService.isShuffle();
            isRepeat = runningService.isRepeat();

            Intent bindIntent = new Intent(this, MusicService.class);
            bindService(bindIntent, serviceConnection, BIND_AUTO_CREATE);
        } else {
            Uri externalUri = getIntent().getData();
            Intent serviceIntent = new Intent(this, MusicService.class);

            if (externalUri != null) {
                serviceIntent.putExtra("externalUri", externalUri);
                serviceIntent.addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION);
                songName.setText(getFileName(externalUri));
                songFolder.setText("📁 External Audio");
            } else {
                songs = getIntent().getStringArrayListExtra("songs");
                position = getIntent().getIntExtra("position", 0);

                if (songs == null || songs.isEmpty()) {
                    Toast.makeText(this, "No songs found", Toast.LENGTH_SHORT).show();
                    finish();
                    return;
                }

                serviceIntent.putStringArrayListExtra("songs", songs);
                serviceIntent.putExtra("position", position);
            }

            serviceIntent.putExtra("shuffle", isShuffle);
            serviceIntent.putExtra("repeat", isRepeat);

            // Start music service in foreground
            ContextCompat.startForegroundService(this, serviceIntent);

            // Connect to music service
            Intent bindIntent = new Intent(this, MusicService.class);
            bindService(bindIntent, serviceConnection, BIND_AUTO_CREATE);
        }

        // Play and pause
        btnPlay.setOnClickListener(new View.OnClickListener() {
            @Override
            public void onClick(View v) {
                if (!serviceBound || musicService == null) {
                    return;
                }

                if (musicService.isPlaying()) {
                    musicService.pauseSong();
                    btnPlay.setImageResource(android.R.drawable.ic_media_play);
                } else {
                    musicService.resumeSong();
                    btnPlay.setImageResource(android.R.drawable.ic_media_pause);
                    updateSeekBar();
                }
            }
        });

        // Next
        btnNext.setOnClickListener(new View.OnClickListener() {
            @Override
            public void onClick(View v) {
                if (serviceBound && musicService != null) {
                    musicService.nextSong();
                    updateSongInfo();
                    updatePlayButton();
                    updateSeekBar();
                }
            }
        });

        // Previous
        btnPrev.setOnClickListener(new View.OnClickListener() {
            @Override
            public void onClick(View v) {
                if (serviceBound && musicService != null) {
                    musicService.prevSong();
                    updateSongInfo();
                    updatePlayButton();
                    updateSeekBar();
                }
            }
        });

        // Shuffle
        btnShuffle.setOnClickListener(new View.OnClickListener() {
            @Override
            public void onClick(View v) {
                if (!isShuffle) {
                    AdManager.getInstance().showRewardedAd(PlaySong.this, new Runnable() {
                        @Override
                        public void run() {
                            isShuffle = true;
                            if (serviceBound && musicService != null) {
                                musicService.setShuffle(true);
                            }
                            updateShuffleButton();
                            Toast.makeText(PlaySong.this, "Shuffle ON", Toast.LENGTH_SHORT).show();
                        }
                    });
                } else {
                    isShuffle = false;
                    if (serviceBound && musicService != null) {
                        musicService.setShuffle(false);
                    }
                    updateShuffleButton();
                    Toast.makeText(PlaySong.this, "Shuffle OFF", Toast.LENGTH_SHORT).show();
                }
            }
        });

        // Repeat
        btnRepeat.setOnClickListener(new View.OnClickListener() {
            @Override
            public void onClick(View v) {
                if (!isRepeat) {
                    AdManager.getInstance().showRewardedAd(PlaySong.this, new Runnable() {
                        @Override
                        public void run() {
                            isRepeat = true;
                            if (serviceBound && musicService != null) {
                                musicService.setRepeat(true);
                            }
                            updateRepeatButton();
                            Toast.makeText(PlaySong.this, "Repeat ON", Toast.LENGTH_SHORT).show();
                        }
                    });
                } else {
                    isRepeat = false;
                    if (serviceBound && musicService != null) {
                        musicService.setRepeat(false);
                    }
                    updateRepeatButton();
                    Toast.makeText(PlaySong.this, "Repeat OFF", Toast.LENGTH_SHORT).show();
                }
            }
        });

        // SeekBar
        seekBar.setOnSeekBarChangeListener(new SeekBar.OnSeekBarChangeListener() {
            @Override
            public void onProgressChanged(SeekBar seekBar, int progress, boolean fromUser) {
                if (fromUser && serviceBound && musicService != null) {
                    musicService.seekTo(progress);
                }
            }

            @Override
            public void onStartTrackingTouch(SeekBar seekBar) {}

            @Override
            public void onStopTrackingTouch(SeekBar seekBar) {}
        });
    }

    @Override
    protected void onResume() {
        super.onResume();
        MusicService.addListener(this);
        AdManager.getInstance().loadRewardedAd(this);
        if (serviceBound && musicService != null) {
            updateSongInfo();
            updatePlayButton();
            updateShuffleButton();
            updateRepeatButton();
            updateSeekBar();
        }
    }

    @Override
    protected void onPause() {
        super.onPause();
        MusicService.removeListener(this);
    }

    @Override
    protected void onNewIntent(Intent intent) {
        super.onNewIntent(intent);
        setIntent(intent);
        if (serviceBound && musicService != null) {
            updateSongInfo();
            updatePlayButton();
            updateShuffleButton();
            updateRepeatButton();
            updateSeekBar();
        }
    }

    ServiceConnection serviceConnection = new ServiceConnection() {
        @Override
        public void onServiceConnected(ComponentName name, IBinder service) {
            MusicService.LocalBinder binder = (MusicService.LocalBinder) service;
            musicService = binder.getService();
            serviceBound = true;

            songs = musicService.getSongs();
            position = musicService.getPosition();
            isShuffle = musicService.isShuffle();
            isRepeat = musicService.isRepeat();

            updateSongInfo();
            updatePlayButton();
            updateShuffleButton();
            updateRepeatButton();
            updateSeekBar();
        }

        @Override
        public void onServiceDisconnected(ComponentName name) {
            serviceBound = false;
            musicService = null;
        }
    };

    void updatePlayButton() {
        if (btnPlay != null && musicService != null) {
            if (musicService.isPlaying()) {
                btnPlay.setImageResource(android.R.drawable.ic_media_pause);
            } else {
                btnPlay.setImageResource(android.R.drawable.ic_media_play);
            }
        }
    }

    void updateSongInfo() {
        if (!serviceBound || musicService == null) {
            return;
        }

        songName.setText(musicService.getSongName());
        songName.setSelected(true); // for marquee
        seekBar.setMax(musicService.getDuration());
        totalTime.setText(formatTime(musicService.getDuration()));

        String currentPath = musicService.getCurrentSongPath();
        updateAlbumArt(currentPath);

        if (currentPath != null) {
            File file = new File(currentPath);
            if (file.getParentFile() != null) {
                songFolder.setText("📁 " + file.getParentFile().getName());
            } else {
                songFolder.setText("📁 Music");
            }
            boolean isFav = FavoritesManager.getInstance(this).isFavorite(currentPath);
            updateFavoriteButton(isFav);
        } else {
            songFolder.setText("📁 " + musicService.getFolderName());
            updateFavoriteButton(false);
        }
    }

    private void updateAlbumArt(String songPath) {
        if (songImage == null) return;
        if (songPath != null) {
            try {
                MediaMetadataRetriever mmr = new MediaMetadataRetriever();
                mmr.setDataSource(songPath);
                byte[] artBytes = mmr.getEmbeddedPicture();
                mmr.release();
                if (artBytes != null && artBytes.length > 0) {
                    Bitmap bitmap = BitmapFactory.decodeByteArray(artBytes, 0, artBytes.length);
                    if (bitmap != null) {
                        songImage.setImageBitmap(bitmap);
                        return;
                    }
                }
            } catch (Exception ignored) {}
        }
        songImage.setImageResource(R.drawable.logo);
    }

    void updateShuffleButton() {
        if (btnShuffle != null) {
            btnShuffle.setAlpha(isShuffle ? 1.0f : 0.4f);
        }
    }

    void updateRepeatButton() {
        if (btnRepeat != null) {
            btnRepeat.setAlpha(isRepeat ? 1.0f : 0.4f);
        }
    }

    void updateFavoriteButton(boolean isFav) {
        if (btnPlayerFavorite != null) {
            if (isFav) {
                btnPlayerFavorite.setImageResource(R.drawable.ic_heart_filled);
                btnPlayerFavorite.setColorFilter(Color.parseColor("#FF416C"));
            } else {
                btnPlayerFavorite.setImageResource(R.drawable.ic_heart_outline);
                btnPlayerFavorite.setColorFilter(Color.parseColor("#FFFFFF"));
            }
        }
    }

    void updateSeekBar() {
        if (!serviceBound || musicService == null) {
            return;
        }

        seekBar.setProgress(musicService.getCurrentPosition());
        currentTime.setText(formatTime(musicService.getCurrentPosition()));

        if (musicService.isPlaying()) {
            handler.postDelayed(new Runnable() {
                @Override
                public void run() {
                    updateSeekBar();
                }
            }, 500);
        }
    }

    String getFileName(Uri uri) {
        String name = uri.getLastPathSegment();
        return name != null ? name : "Song";
    }

    String formatTime(int duration) {
        int minutes = duration / 1000 / 60;
        int seconds = duration / 1000 % 60;
        return minutes + ":" + (seconds < 10 ? "0" + seconds : seconds);
    }

    @Override
    public void onSongChanged(String songName, String songPath, boolean isPlaying) {
        runOnUiThread(new Runnable() {
            @Override
            public void run() {
                updateSongInfo();
                updatePlayButton();
                updateSeekBar();
            }
        });
    }

    @Override
    public void onPlaybackStateChanged(boolean isPlaying) {
        runOnUiThread(new Runnable() {
            @Override
            public void run() {
                updatePlayButton();
                if (isPlaying) {
                    updateSeekBar();
                }
            }
        });
    }

    @Override
    protected void onDestroy() {
        handler.removeCallbacksAndMessages(null);

        if (serviceBound) {
            unbindService(serviceConnection);
            serviceBound = false;
        }

        super.onDestroy();
    }
}
