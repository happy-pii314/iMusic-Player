package com.zorvexa.imusic.service;

import android.app.Activity;
import android.content.Intent;
import android.graphics.Bitmap;
import android.graphics.BitmapFactory;
import android.media.MediaMetadataRetriever;
import android.view.View;
import android.widget.ImageButton;
import android.widget.ImageView;
import android.widget.TextView;

import com.zorvexa.imusic.R;
import com.zorvexa.imusic.activity.PlaySong;

/**
 * Controller helper that binds a Mini Player bar to the running MusicService.
 * Can be plugged into any Activity (MainActivity, FolderSongsActivity, FavoriteActivity).
 */
public class MiniPlayerHelper implements MusicService.PlaybackStateListener {

    private final Activity activity;
    private final View miniPlayerContainer;
    private View miniPlayerCard;
    private TextView tvTitle;
    private TextView tvSubtitle;
    private ImageButton btnPlayPause;
    private ImageButton btnNext;
    private ImageView miniSongIcon;

    public MiniPlayerHelper(Activity activity, View miniPlayerContainer) {
        this.activity = activity;
        this.miniPlayerContainer = miniPlayerContainer;

        if (miniPlayerContainer != null) {
            this.miniPlayerCard = miniPlayerContainer.findViewById(R.id.miniPlayerCard);
            this.tvTitle = miniPlayerContainer.findViewById(R.id.miniSongTitle);
            this.tvSubtitle = miniPlayerContainer.findViewById(R.id.miniSongSubtitle);
            this.btnPlayPause = miniPlayerContainer.findViewById(R.id.miniBtnPlayPause);
            this.btnNext = miniPlayerContainer.findViewById(R.id.miniBtnNext);
            this.miniSongIcon = miniPlayerContainer.findViewById(R.id.miniSongIcon);

            initListeners();
        }
    }

    private void initListeners() {
        if (miniPlayerContainer == null) return;

        // Tapping the mini player bar opens the full music player (PlaySong) without restarting the song
        View.OnClickListener openPlayerListener = new View.OnClickListener() {
            @Override
            public void onClick(View v) {
                MusicService service = MusicService.getInstance();
                if (service != null && service.hasActiveSong()) {
                    Intent intent = new Intent(activity, PlaySong.class);
                    intent.putExtra("from_mini_player", true);
                    activity.startActivity(intent);
                }
            }
        };

        miniPlayerContainer.setOnClickListener(openPlayerListener);
        if (miniPlayerCard != null) {
            miniPlayerCard.setOnClickListener(openPlayerListener);
        }

        // Play / Pause toggle button
        if (btnPlayPause != null) {
            btnPlayPause.setOnClickListener(new View.OnClickListener() {
                @Override
                public void onClick(View v) {
                    MusicService service = MusicService.getInstance();
                    if (service != null && service.hasActiveSong()) {
                        if (service.isPlaying()) {
                            service.pauseSong();
                        } else {
                            service.resumeSong();
                        }
                        updateUI();
                    }
                }
            });
        }

        // Next song button
        if (btnNext != null) {
            btnNext.setOnClickListener(new View.OnClickListener() {
                @Override
                public void onClick(View v) {
                    MusicService service = MusicService.getInstance();
                    if (service != null && service.hasActiveSong()) {
                        service.nextSong();
                        updateUI();
                    }
                }
            });
        }
    }

    public void onResume() {
        MusicService.addListener(this);
        updateUI();
    }

    public void onPause() {
        MusicService.removeListener(this);
    }

    public void updateUI() {
        if (activity == null || activity.isFinishing() || activity.isDestroyed()) return;

        activity.runOnUiThread(new Runnable() {
            @Override
            public void run() {
                if (miniPlayerContainer == null) return;

                MusicService service = MusicService.getInstance();
                if (service != null && service.hasActiveSong()) {
                    miniPlayerContainer.setVisibility(View.VISIBLE);

                    if (tvTitle != null) {
                        tvTitle.setText(service.getSongName());
                        tvTitle.setSelected(true); // Needed for marquee effect
                    }

                    if (tvSubtitle != null) {
                        tvSubtitle.setText("📁 " + service.getFolderName());
                    }

                    if (btnPlayPause != null) {
                        if (service.isPlaying()) {
                            btnPlayPause.setImageResource(android.R.drawable.ic_media_pause);
                        } else {
                            btnPlayPause.setImageResource(android.R.drawable.ic_media_play);
                        }
                    }

                    if (miniSongIcon != null) {
                        updateAlbumArt(service.getCurrentSongPath());
                    }
                } else {
                    miniPlayerContainer.setVisibility(View.GONE);
                }
            }
        });
    }

    private void updateAlbumArt(String songPath) {
        if (miniSongIcon == null) return;
        if (songPath != null) {
            MediaMetadataRetriever mmr = new MediaMetadataRetriever();
            try {
                mmr.setDataSource(songPath);
                byte[] artBytes = mmr.getEmbeddedPicture();
                if (artBytes != null && artBytes.length > 0) {
                    BitmapFactory.Options boundsOpts = new BitmapFactory.Options();
                    boundsOpts.inJustDecodeBounds = true;
                    BitmapFactory.decodeByteArray(artBytes, 0, artBytes.length, boundsOpts);

                    int sampleSize = 1;
                    while (boundsOpts.outWidth / sampleSize > 192 || boundsOpts.outHeight / sampleSize > 192) {
                        sampleSize *= 2;
                    }

                    BitmapFactory.Options decodeOpts = new BitmapFactory.Options();
                    decodeOpts.inSampleSize = sampleSize;
                    Bitmap bitmap = BitmapFactory.decodeByteArray(artBytes, 0, artBytes.length, decodeOpts);
                    if (bitmap != null) {
                        miniSongIcon.setImageBitmap(bitmap);
                        return;
                    }
                }
            } catch (Throwable ignored) {
            } finally {
                try {
                    mmr.release();
                } catch (Exception ignored) {}
            }
        }
        miniSongIcon.setImageResource(R.drawable.logo);
    }

    @Override
    public void onSongChanged(String songName, String songPath, boolean isPlaying) {
        updateUI();
    }

    @Override
    public void onPlaybackStateChanged(boolean isPlaying) {
        updateUI();
    }
}
