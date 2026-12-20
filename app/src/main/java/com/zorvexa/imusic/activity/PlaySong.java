package com.zorvexa.imusic.activity;

import android.app.Dialog;
import android.content.ComponentName;
import android.content.Intent;
import android.content.ServiceConnection;
import android.graphics.Color;
import android.graphics.Outline;
import android.graphics.drawable.ColorDrawable;
import android.net.Uri;
import android.os.Build;
import android.os.Bundle;
import android.os.Handler;
import android.os.IBinder;
import android.os.Looper;
import android.view.View;
import android.view.ViewGroup;
import android.view.ViewOutlineProvider;
import android.view.Window;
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
import com.zorvexa.imusic.manager.RemoteConfigManager;
import com.zorvexa.imusic.manager.SongQueueHolder;
import com.zorvexa.imusic.model.Song;
import com.zorvexa.imusic.service.MusicService;
import com.zorvexa.imusic.util.AlbumArtLoader;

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

    Handler handler = new Handler(Looper.getMainLooper());
    private final Runnable seekBarRunnable = new Runnable() {
        @Override
        public void run() {
            updateSeekBar();
        }
    };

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

        configureModeButtonShadow(btnShuffle);
        configureModeButtonShadow(btnRepeat);
        updateShuffleButton();
        updateRepeatButton();

        btnBackPlayer.setOnClickListener(new View.OnClickListener() {
            @Override
            public void onClick(View v) {
                finish();
            }
        });

        btnPlayerFavorite.setOnClickListener(new View.OnClickListener() {
            @Override
            public void onClick(View v) {
                if (!serviceBound || musicService == null || musicService.isExternalAudio()) return;
                String path = musicService.getCurrentSongPath();
                if (path == null) return;

                String name = musicService.getCurrentTitle();
                String artist = musicService.getCurrentArtist();
                File file = new File(path);
                String folderName = file.getParentFile() != null ? file.getParentFile().getName() : "Music";
                String folderPath = file.getParentFile() != null ? file.getParentFile().getAbsolutePath() : "";

                Song song = new Song(name, path, folderName, folderPath, artist, musicService.getDuration());
                boolean isFav = FavoritesManager.getInstance(PlaySong.this).toggleFavorite(song);
                updateFavoriteButton(isFav);

                Toast.makeText(
                        PlaySong.this,
                        isFav ? "Added to Favorites ❤️" : "Removed from Favorites",
                        Toast.LENGTH_SHORT
                ).show();
            }
        });

        handlePlaybackIntent(getIntent(), true, savedInstanceState != null);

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
                handleModeToggle(true);
            }
        });

        // Repeat
        btnRepeat.setOnClickListener(new View.OnClickListener() {
            @Override
            public void onClick(View v) {
                handleModeToggle(false);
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
        handlePlaybackIntent(intent, false, false);
    }

    private void handlePlaybackIntent(Intent intent, boolean bindOnResume, boolean isRecreated) {
        if (intent == null) {
            return;
        }
        boolean fromMiniPlayer = intent.getBooleanExtra("from_mini_player", false);
        boolean fromNotification = intent.getBooleanExtra("from_notification", false);

        Uri externalUri = intent.getData();
        boolean useQueueHolder = intent.getBooleanExtra("use_queue_holder", false);
        ArrayList<String> incomingSongs = useQueueHolder
                ? SongQueueHolder.getInstance().consumePendingPlaylist()
                : intent.getStringArrayListExtra("songs");
        if (incomingSongs == null && useQueueHolder) {
            incomingSongs = intent.getStringArrayListExtra("songs");
        }

        MusicService runningService = MusicService.getInstance();
        boolean hasExplicitTrack = externalUri != null || (incomingSongs != null && !incomingSongs.isEmpty());
        boolean resumeSession = (isRecreated || fromMiniPlayer || fromNotification || !hasExplicitTrack)
                && runningService != null && runningService.hasActiveSong();

        if (resumeSession) {
            songs = runningService.getSongs();
            position = runningService.getPosition();
            isShuffle = runningService.isShuffle();
            isRepeat = runningService.isRepeat();
            updateShuffleButton();
            updateRepeatButton();

            if (bindOnResume || !serviceBound) {
                Intent bindIntent = new Intent(this, MusicService.class);
                bindService(bindIntent, serviceConnection, BIND_AUTO_CREATE);
            } else if (musicService != null) {
                updateSongInfo();
                updatePlayButton();
                updateSeekBar();
            }
            return;
        }

        if (runningService != null) {
            isShuffle = runningService.isShuffle();
            isRepeat = runningService.isRepeat();
            updateShuffleButton();
            updateRepeatButton();
        }

        Intent serviceIntent = new Intent(this, MusicService.class);
        if (externalUri != null) {
            serviceIntent.putExtra("externalUri", externalUri);
            serviceIntent.addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION);
            songName.setText(getFileName(externalUri));
            songFolder.setText("📁 External Audio");
        } else {
            songs = incomingSongs;
            position = intent.getIntExtra("position", 0);

            if (songs == null || songs.isEmpty()) {
                if (bindOnResume) {
                    Toast.makeText(this, "No songs found", Toast.LENGTH_SHORT).show();
                    finish();
                }
                return;
            }

            SongQueueHolder.getInstance().setPendingPlaylist(songs);
            serviceIntent.putExtra("use_queue_holder", true);
            serviceIntent.putExtra("position", position);
        }

        serviceIntent.putExtra("shuffle", isShuffle);
        serviceIntent.putExtra("repeat", isRepeat);

        try {
            ContextCompat.startForegroundService(this, serviceIntent);
        } catch (Throwable t) {
            try {
                startService(serviceIntent);
            } catch (Throwable ignored) {}
        }

        if (!serviceBound) {
            Intent bindIntent = new Intent(this, MusicService.class);
            bindService(bindIntent, serviceConnection, BIND_AUTO_CREATE);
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
        int duration = Math.max(0, musicService.getDuration());
        seekBar.setMax(duration);
        totalTime.setText(formatTime(duration));

        String currentPath = musicService.getCurrentSongPath();
        updateAlbumArt(currentPath);

        if (musicService.isExternalAudio()) {
            songFolder.setText("📁 External Audio");
            btnPlayerFavorite.setVisibility(View.INVISIBLE);
            updateFavoriteButton(false);
        } else if (currentPath != null) {
            btnPlayerFavorite.setVisibility(View.VISIBLE);
            File file = new File(currentPath);
            if (file.getParentFile() != null) {
                songFolder.setText("📁 " + file.getParentFile().getName());
            } else {
                songFolder.setText("📁 Music");
            }
            boolean isFav = FavoritesManager.getInstance(this).isFavorite(currentPath);
            updateFavoriteButton(isFav);
        } else {
            btnPlayerFavorite.setVisibility(View.VISIBLE);
            songFolder.setText("📁 " + musicService.getFolderName());
            updateFavoriteButton(false);
        }
    }

    private void updateAlbumArt(String songPath) {
        if (songImage == null) return;
        AlbumArtLoader.loadInto(this, songPath, songImage, 512, R.drawable.logo);
    }

    private void handleModeToggle(final boolean isShuffleMode) {
        final String modeName = isShuffleMode ? "Shuffle" : "Repeat";
        boolean currentlyActive = isShuffleMode ? isShuffle : isRepeat;

        if (currentlyActive) {
            applyModeState(isShuffleMode, false);
            return;
        }

        final Runnable activateMode = new Runnable() {
            @Override
            public void run() {
                applyModeState(isShuffleMode, true);
            }
        };

        AdManager.getInstance().onModeUnlockRequested(
                isShuffleMode,
                new Runnable() {
                    @Override
                    public void run() {
                        askRewardAdForMode(modeName, new Runnable() {
                            @Override
                            public void run() {
                                AdManager.getInstance().resetModeUnlockCount(isShuffleMode);
                                activateMode.run();
                            }
                        });
                    }
                },
                activateMode
        );
    }

    private void applyModeState(boolean isShuffleMode, boolean enabled) {
        if (isShuffleMode) {
            isShuffle = enabled;
            if (serviceBound && musicService != null) {
                musicService.setShuffle(enabled);
            }
            updateShuffleButton();
            Toast.makeText(this, enabled ? "Shuffle ON" : "Shuffle OFF", Toast.LENGTH_SHORT).show();
        } else {
            isRepeat = enabled;
            if (serviceBound && musicService != null) {
                musicService.setRepeat(enabled);
            }
            updateRepeatButton();
            Toast.makeText(this, enabled ? "Repeat ON" : "Repeat OFF", Toast.LENGTH_SHORT).show();
        }
    }

    private void askRewardAdForMode(final String modeName, final Runnable onUnlocked) {
        if (!RemoteConfigManager.getInstance().isRewardedAdEnabled()) {
            onUnlocked.run();
            return;
        }
        if (isFinishing() || isDestroyed()) {
            return;
        }

        final Dialog dialog = new Dialog(this);
        dialog.requestWindowFeature(Window.FEATURE_NO_TITLE);
        dialog.setContentView(R.layout.dialog_reward_prompt);
        dialog.setCancelable(true);

        Window window = dialog.getWindow();
        if (window != null) {
            window.setBackgroundDrawable(new ColorDrawable(Color.TRANSPARENT));
            int width = (int) (getResources().getDisplayMetrics().widthPixels * 0.88f);
            window.setLayout(width, ViewGroup.LayoutParams.WRAP_CONTENT);
        }

        TextView tvTitle = dialog.findViewById(R.id.tvRewardDialogTitle);
        TextView tvMessage = dialog.findViewById(R.id.tvRewardDialogMessage);
        View btnCancel = dialog.findViewById(R.id.btnRewardCancel);
        View btnWatchAd = dialog.findViewById(R.id.btnRewardWatchAd);

        tvTitle.setText("Unlock " + modeName + " Mode");
        tvMessage.setText("Watch a short reward ad to activate " + modeName + " mode.");

        btnCancel.setOnClickListener(new View.OnClickListener() {
            @Override
            public void onClick(View v) {
                dialog.dismiss();
            }
        });

        btnWatchAd.setOnClickListener(new View.OnClickListener() {
            @Override
            public void onClick(View v) {
                dialog.dismiss();
                AdManager.getInstance().showRewardedAd(PlaySong.this, onUnlocked);
            }
        });

        try {
            dialog.show();
        } catch (Exception ignored) {}
    }

    private void configureModeButtonShadow(ImageButton button) {
        if (button == null) {
            return;
        }
        final int insetPx = (int) (4f * getResources().getDisplayMetrics().density);
        button.setOutlineProvider(new ViewOutlineProvider() {
            @Override
            public void getOutline(View view, Outline outline) {
                outline.setOval(
                        insetPx,
                        insetPx,
                        Math.max(insetPx, view.getWidth() - insetPx),
                        Math.max(insetPx, view.getHeight() - insetPx)
                );
            }
        });
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.P) {
            button.setOutlineSpotShadowColor(Color.WHITE);
            button.setOutlineAmbientShadowColor(Color.WHITE);
        }
    }

    void updateShuffleButton() {
        updateModeButtonState(btnShuffle, isShuffle);
    }

    void updateRepeatButton() {
        updateModeButtonState(btnRepeat, isRepeat);
    }

    private void updateModeButtonState(ImageButton button, boolean isActive) {
        if (button == null) {
            return;
        }
        button.setAlpha(1.0f);
        button.setBackgroundResource(isActive ? R.drawable.bg_mode_btn_active : R.drawable.bg_mode_btn_clickable);
        button.setColorFilter(isActive ? Color.WHITE : Color.parseColor("#D0D2E4"));
        float dp = getResources().getDisplayMetrics().density;
        button.setElevation((isActive ? 10f : 6f) * dp);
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
        handler.removeCallbacks(seekBarRunnable);
        if (!serviceBound || musicService == null || isFinishing() || isDestroyed()) {
            return;
        }

        int currentPos = Math.max(0, musicService.getCurrentPosition());
        seekBar.setProgress(currentPos);
        currentTime.setText(formatTime(currentPos));

        if (musicService.isPlaying()) {
            handler.postDelayed(seekBarRunnable, 500);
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
            try {
                unbindService(serviceConnection);
            } catch (Exception ignored) {}
            serviceBound = false;
        }

        super.onDestroy();
    }
}
