package com.zorvexa.imusic.service;

import android.app.Notification;
import android.app.NotificationChannel;
import android.app.NotificationManager;
import android.app.PendingIntent;
import android.app.Service;
import android.content.Intent;
import android.content.pm.ServiceInfo;
import android.graphics.Bitmap;
import android.graphics.BitmapFactory;
import android.media.MediaMetadataRetriever;
import android.media.MediaPlayer;
import android.net.Uri;
import android.os.Binder;
import android.os.Build;
import android.os.Bundle;
import android.os.IBinder;
import android.os.PowerManager;
import android.support.v4.media.MediaMetadataCompat;
import android.support.v4.media.session.MediaSessionCompat;
import android.support.v4.media.session.PlaybackStateCompat;

import androidx.annotation.Nullable;
import androidx.core.app.NotificationCompat;

import com.zorvexa.imusic.R;
import com.zorvexa.imusic.activity.PlaySong;
import com.zorvexa.imusic.manager.FavoritesManager;
import com.zorvexa.imusic.model.Song;

import java.io.File;
import java.util.ArrayList;
import java.util.List;
import java.util.Random;
import java.util.concurrent.CopyOnWriteArrayList;

/**
 * Foreground music playback service with lockscreen/notification playback controls
 * and observable state for Mini Player bar in activities.
 */
public class MusicService extends Service {

    public static final String ACTION_PREV = "com.zorvexa.imusic.ACTION_PREV";
    public static final String ACTION_PLAY_PAUSE = "com.zorvexa.imusic.ACTION_PLAY_PAUSE";
    public static final String ACTION_NEXT = "com.zorvexa.imusic.ACTION_NEXT";
    public static final String ACTION_STOP = "com.zorvexa.imusic.ACTION_STOP";
    public static final String ACTION_TOGGLE_FAVORITE = "com.zorvexa.imusic.ACTION_TOGGLE_FAVORITE";

    public static final String CHANNEL_ID = "music";
    public static final int NOTIFICATION_ID = 1;

    private static MusicService instance;

    public interface PlaybackStateListener {
        void onSongChanged(String songName, String songPath, boolean isPlaying);
        void onPlaybackStateChanged(boolean isPlaying);
    }

    private static final List<PlaybackStateListener> listeners = new CopyOnWriteArrayList<>();

    public static void addListener(PlaybackStateListener listener) {
        if (listener != null && !listeners.contains(listener)) {
            listeners.add(listener);
        }
    }

    public static void removeListener(PlaybackStateListener listener) {
        if (listener != null) {
            listeners.remove(listener);
        }
    }

    public static MusicService getInstance() {
        return instance;
    }

    MediaPlayer mediaPlayer;
    ArrayList<String> songs = new ArrayList<>();
    Uri externalUri;

    int position = 0;
    boolean isShuffle = false;
    boolean isRepeat = false;

    private MediaSessionCompat mediaSession;
    private String currentTitle = "iMusic";
    private String currentArtist = "Unknown Artist";
    private Bitmap currentAlbumArt = null;

    private final LocalBinder binder = new LocalBinder();

    public class LocalBinder extends Binder {
        public MusicService getService() {
            return MusicService.this;
        }
    }

    @Override
    public void onCreate() {
        super.onCreate();
        instance = this;
        createNotificationChannel();
        initMediaSession();
    }

    private void initMediaSession() {
        mediaSession = new MediaSessionCompat(this, "iMusicMediaSession");

        Intent contentIntent = new Intent(this, PlaySong.class);
        contentIntent.putExtra("from_notification", true);
        contentIntent.setFlags(Intent.FLAG_ACTIVITY_SINGLE_TOP | Intent.FLAG_ACTIVITY_CLEAR_TOP);
        int pendingFlags = PendingIntent.FLAG_UPDATE_CURRENT;
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.M) {
            pendingFlags |= PendingIntent.FLAG_IMMUTABLE;
        }
        mediaSession.setSessionActivity(PendingIntent.getActivity(this, 0, contentIntent, pendingFlags));

        mediaSession.setCallback(new MediaSessionCompat.Callback() {
            @Override
            public void onPlay() {
                resumeSong();
            }

            @Override
            public void onPause() {
                pauseSong();
            }

            @Override
            public void onSkipToNext() {
                nextSong();
            }

            @Override
            public void onSkipToPrevious() {
                prevSong();
            }

            @Override
            public void onStop() {
                pauseSong();
            }

            @Override
            public void onSeekTo(long pos) {
                seekTo((int) pos);
            }

            @Override
            public void onCustomAction(String action, Bundle extras) {
                if (ACTION_TOGGLE_FAVORITE.equals(action)) {
                    toggleCurrentFavorite();
                }
            }
        });

        mediaSession.setActive(true);
    }

    @Override
    public int onStartCommand(Intent intent, int flags, int startId) {
        if (intent == null) {
            stopPlaybackAndRemoveNotification();
            return START_NOT_STICKY;
        }

        String action = intent.getAction();

        if (ACTION_PREV.equals(action)) {
            if (!hasActiveSong()) {
                stopPlaybackAndRemoveNotification();
            } else {
                prevSong();
            }
            return START_NOT_STICKY;
        } else if (ACTION_PLAY_PAUSE.equals(action)) {
            if (!hasActiveSong()) {
                stopPlaybackAndRemoveNotification();
            } else if (isPlaying()) {
                pauseSong();
            } else {
                resumeSong();
            }
            return START_NOT_STICKY;
        } else if (ACTION_NEXT.equals(action)) {
            if (!hasActiveSong()) {
                stopPlaybackAndRemoveNotification();
            } else {
                nextSong();
            }
            return START_NOT_STICKY;
        } else if (ACTION_TOGGLE_FAVORITE.equals(action)) {
            if (!hasActiveSong()) {
                stopPlaybackAndRemoveNotification();
            } else {
                toggleCurrentFavorite();
            }
            return START_NOT_STICKY;
        } else if (ACTION_STOP.equals(action)) {
            if (!isPlaying()) {
                stopPlaybackAndRemoveNotification();
            }
            return START_NOT_STICKY;
        }

        externalUri = intent.getParcelableExtra("externalUri");
        if (externalUri != null) {
            startMusic();
            return START_NOT_STICKY;
        }

        ArrayList<String> newSongs = intent.getStringArrayListExtra("songs");
        if (newSongs != null && !newSongs.isEmpty()) {
            songs = newSongs;
            position = intent.getIntExtra("position", 0);
            isShuffle = intent.getBooleanExtra("shuffle", false);
            isRepeat = intent.getBooleanExtra("repeat", false);

            startMusic();
        } else if (!hasActiveSong()) {
            stopPlaybackAndRemoveNotification();
        }

        return START_NOT_STICKY;
    }

    @Override
    public void onTaskRemoved(Intent rootIntent) {
        stopPlaybackAndRemoveNotification();
        super.onTaskRemoved(rootIntent);
    }

    // Start music and foreground notification
    void startMusic() {
        createNotificationChannel();
        Notification notification = buildNotification();

        try {
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
                startForeground(NOTIFICATION_ID, notification, ServiceInfo.FOREGROUND_SERVICE_TYPE_MEDIA_PLAYBACK);
            } else {
                startForeground(NOTIFICATION_ID, notification);
            }
        } catch (Throwable t) {
            try {
                startForeground(NOTIFICATION_ID, notification);
            } catch (Throwable ignored) {}
        }

        playSong();
    }

    // Play current song
    void playSong() {
        if (mediaPlayer != null) {
            try {
                mediaPlayer.stop();
                mediaPlayer.release();
            } catch (Exception ignored) {}
            mediaPlayer = null;
        }

        try {
            if (externalUri != null) {
                mediaPlayer = MediaPlayer.create(this, externalUri);
            } else {
                if (songs == null || songs.isEmpty()) {
                    return;
                }

                if (position < 0 || position >= songs.size()) {
                    position = 0;
                }

                File song = new File(songs.get(position));
                mediaPlayer = MediaPlayer.create(this, Uri.fromFile(song));
            }
        } catch (Throwable ignored) {
            mediaPlayer = null;
        }

        if (mediaPlayer == null) {
            notifyStateChanged();
            return;
        }

        try {
            mediaPlayer.setWakeMode(getApplicationContext(), PowerManager.PARTIAL_WAKE_LOCK);
        } catch (Throwable ignored) {}

        mediaPlayer.setOnErrorListener(new MediaPlayer.OnErrorListener() {
            @Override
            public boolean onError(MediaPlayer mp, int what, int extra) {
                try {
                    mp.reset();
                } catch (Exception ignored) {}
                notifyStateChanged();
                updateNotification();
                return true;
            }
        });

        try {
            mediaPlayer.start();
        } catch (Exception e) {
            notifyStateChanged();
            return;
        }

        extractAndSetMetadata();
        updateMediaSessionPlaybackState();
        notifySongChanged();
        notifyStateChanged();
        updateNotification();

        mediaPlayer.setOnCompletionListener(new MediaPlayer.OnCompletionListener() {
            @Override
            public void onCompletion(MediaPlayer mp) {
                if (externalUri != null) {
                    stopSelf();
                    return;
                }

                if (isRepeat) {
                    playSong();
                } else if (isShuffle) {
                    if (songs != null && !songs.isEmpty()) {
                        position = new Random().nextInt(songs.size());
                    }
                    playSong();
                } else {
                    nextSong();
                }
            }
        });
    }

    // Pause music
    public void pauseSong() {
        try {
            if (mediaPlayer != null && mediaPlayer.isPlaying()) {
                mediaPlayer.pause();
            }
        } catch (Exception e) {
            e.printStackTrace();
        }

        updateMediaSessionPlaybackState();
        notifyStateChanged();
        updateNotification();
    }

    // Resume music
    public void resumeSong() {
        try {
            if (mediaPlayer != null) {
                mediaPlayer.start();
            }
        } catch (Exception e) {
            e.printStackTrace();
        }

        updateMediaSessionPlaybackState();
        notifyStateChanged();
        updateNotification();
    }

    // Next song
    public void nextSong() {
        if (externalUri != null) {
            return;
        }

        if (songs == null || songs.isEmpty()) {
            return;
        }

        if (isShuffle) {
            position = new Random().nextInt(songs.size());
        } else {
            position++;
            if (position >= songs.size()) {
                position = 0;
            }
        }

        playSong();
    }

    // Previous song
    public void prevSong() {
        if (externalUri != null) {
            return;
        }

        if (songs == null || songs.isEmpty()) {
            return;
        }

        position--;
        if (position < 0) {
            position = songs.size() - 1;
        }

        playSong();
    }

    // Seek song
    public void seekTo(int progress) {
        try {
            if (mediaPlayer != null) {
                mediaPlayer.seekTo(progress);
                updateMediaSessionPlaybackState();
            }
        } catch (Exception ignored) {}
    }

    // Shuffle
    public void setShuffle(boolean value) {
        isShuffle = value;
    }

    // Repeat
    public void setRepeat(boolean value) {
        isRepeat = value;
    }

    public boolean isPlaying() {
        try {
            return mediaPlayer != null && mediaPlayer.isPlaying();
        } catch (Exception e) {
            return false;
        }
    }

    public int getCurrentPosition() {
        try {
            if (mediaPlayer != null) {
                return mediaPlayer.getCurrentPosition();
            }
        } catch (Exception ignored) {}
        return 0;
    }

    public int getDuration() {
        try {
            if (mediaPlayer != null) {
                return mediaPlayer.getDuration();
            }
        } catch (Exception ignored) {}
        return 0;
    }

    public String getSongName() {
        if (externalUri != null) {
            String name = externalUri.getLastPathSegment();
            return name != null ? name : "Song";
        }

        if (songs != null && position >= 0 && position < songs.size()) {
            File song = new File(songs.get(position));
            return song.getName();
        }

        return "Song Name";
    }

    public String getCurrentSongPath() {
        if (externalUri != null) {
            return externalUri.toString();
        }
        if (songs != null && position >= 0 && position < songs.size()) {
            return songs.get(position);
        }
        return null;
    }

    public String getFolderName() {
        if (externalUri != null) {
            return "External Audio";
        }
        String path = getCurrentSongPath();
        if (path != null) {
            File file = new File(path);
            if (file.getParentFile() != null) {
                return file.getParentFile().getName();
            }
        }
        return "Music";
    }

    public boolean hasActiveSong() {
        return (songs != null && !songs.isEmpty()) || externalUri != null;
    }

    public ArrayList<String> getSongs() {
        return songs;
    }

    public int getPosition() {
        return position;
    }

    public boolean isShuffle() {
        return isShuffle;
    }

    public boolean isRepeat() {
        return isRepeat;
    }

    private void notifySongChanged() {
        String name = getSongName();
        String path = getCurrentSongPath();
        boolean playing = isPlaying();

        for (PlaybackStateListener listener : listeners) {
            try {
                listener.onSongChanged(name, path, playing);
            } catch (Exception e) {
                e.printStackTrace();
            }
        }
    }

    private void notifyStateChanged() {
        boolean playing = isPlaying();

        for (PlaybackStateListener listener : listeners) {
            try {
                listener.onPlaybackStateChanged(playing);
            } catch (Exception e) {
                e.printStackTrace();
            }
        }
    }

    public void updateNotification() {
        if (!hasActiveSong()) {
            return;
        }

        try {
            Notification notification = buildNotification();
            NotificationManager manager = (NotificationManager) getSystemService(NOTIFICATION_SERVICE);
            if (manager != null) {
                manager.notify(NOTIFICATION_ID, notification);
            }
        } catch (Exception e) {
            e.printStackTrace();
        }
    }

    private void extractAndSetMetadata() {
        String fallbackTitle = getSongName();
        int dotIndex = fallbackTitle.lastIndexOf('.');
        if (dotIndex > 0) {
            fallbackTitle = fallbackTitle.substring(0, dotIndex);
        }
        String title = fallbackTitle;
        String artist = getFolderName();
        Bitmap albumArt = null;
        long duration = getDuration();

        MediaMetadataRetriever retriever = new MediaMetadataRetriever();
        try {
            if (externalUri != null) {
                retriever.setDataSource(this, externalUri);
            } else {
                String path = getCurrentSongPath();
                if (path != null) {
                    retriever.setDataSource(path);
                }
            }

            String metaTitle = retriever.extractMetadata(MediaMetadataRetriever.METADATA_KEY_TITLE);
            if (metaTitle != null && !metaTitle.trim().isEmpty()) {
                title = metaTitle.trim();
            }

            String metaArtist = retriever.extractMetadata(MediaMetadataRetriever.METADATA_KEY_ARTIST);
            if (metaArtist != null && !metaArtist.trim().isEmpty()) {
                artist = metaArtist.trim();
            }

            byte[] artBytes = retriever.getEmbeddedPicture();
            if (artBytes != null && artBytes.length > 0) {
                albumArt = decodeSampledBitmap(artBytes, 256);
            }
        } catch (Throwable ignored) {
        } finally {
            try {
                retriever.release();
            } catch (Exception ignored) {}
        }

        if (albumArt == null) {
            try {
                BitmapFactory.Options fallbackOpts = new BitmapFactory.Options();
                fallbackOpts.inSampleSize = 2;
                albumArt = BitmapFactory.decodeResource(getResources(), R.drawable.music_icon, fallbackOpts);
            } catch (Throwable ignored) {}
        }

        currentTitle = title;
        currentArtist = artist;
        currentAlbumArt = albumArt;

        if (mediaSession != null) {
            MediaMetadataCompat.Builder metaBuilder = new MediaMetadataCompat.Builder()
                    .putString(MediaMetadataCompat.METADATA_KEY_TITLE, currentTitle)
                    .putString(MediaMetadataCompat.METADATA_KEY_ARTIST, currentArtist)
                    .putString(MediaMetadataCompat.METADATA_KEY_ALBUM, getFolderName())
                    .putLong(MediaMetadataCompat.METADATA_KEY_DURATION, duration > 0 ? duration : 0L);

            if (currentAlbumArt != null) {
                metaBuilder.putBitmap(MediaMetadataCompat.METADATA_KEY_ALBUM_ART, currentAlbumArt);
                metaBuilder.putBitmap(MediaMetadataCompat.METADATA_KEY_ART, currentAlbumArt);
            }

            mediaSession.setMetadata(metaBuilder.build());
        }
    }

    private void updateMediaSessionPlaybackState() {
        if (mediaSession == null) return;

        boolean playing = isPlaying();
        int state = playing ? PlaybackStateCompat.STATE_PLAYING : PlaybackStateCompat.STATE_PAUSED;
        long pos = getCurrentPosition();
        float speed = playing ? 1.0f : 0.0f;

        long actions = PlaybackStateCompat.ACTION_PLAY
                | PlaybackStateCompat.ACTION_PAUSE
                | PlaybackStateCompat.ACTION_PLAY_PAUSE
                | PlaybackStateCompat.ACTION_SKIP_TO_NEXT
                | PlaybackStateCompat.ACTION_SKIP_TO_PREVIOUS
                | PlaybackStateCompat.ACTION_SEEK_TO
                | PlaybackStateCompat.ACTION_STOP;

        PlaybackStateCompat.Builder stateBuilder = new PlaybackStateCompat.Builder()
                .setActions(actions)
                .setState(state, pos, speed);

        String path = getCurrentSongPath();
        boolean isFav = path != null && FavoritesManager.getInstance(this).isFavorite(path);
        int favIcon = isFav ? R.drawable.ic_heart_filled : R.drawable.ic_heart_outline;
        String favLabel = isFav ? "Remove Favorite" : "Add Favorite";
        stateBuilder.addCustomAction(new PlaybackStateCompat.CustomAction.Builder(
                ACTION_TOGGLE_FAVORITE, favLabel, favIcon).build());

        mediaSession.setPlaybackState(stateBuilder.build());
    }

    private void toggleCurrentFavorite() {
        String path = getCurrentSongPath();
        if (path == null) return;

        File file = new File(path);
        String folderPath = file.getParent() != null ? file.getParent() : "";
        Song song = new Song(
                currentTitle != null ? currentTitle : getSongName(),
                path,
                getFolderName(),
                folderPath,
                currentArtist != null ? currentArtist : "Unknown Artist",
                getDuration()
        );
        FavoritesManager.getInstance(this).toggleFavorite(song);
        updateMediaSessionPlaybackState();
        updateNotification();
    }

    public Notification buildNotification() {
        // PendingIntent to launch PlaySong when notification body is clicked
        Intent contentIntent = new Intent(this, PlaySong.class);
        contentIntent.putExtra("from_notification", true);
        contentIntent.setFlags(Intent.FLAG_ACTIVITY_SINGLE_TOP | Intent.FLAG_ACTIVITY_CLEAR_TOP);

        int pendingFlags = PendingIntent.FLAG_UPDATE_CURRENT;
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.M) {
            pendingFlags |= PendingIntent.FLAG_IMMUTABLE;
        }

        PendingIntent pendingContentIntent = PendingIntent.getActivity(this, 0, contentIntent, pendingFlags);

        // Previous action intent
        Intent prevIntent = new Intent(this, MusicService.class);
        prevIntent.setAction(ACTION_PREV);
        PendingIntent prevPendingIntent = PendingIntent.getService(this, 1, prevIntent, pendingFlags);

        // Play/Pause action intent
        Intent playPauseIntent = new Intent(this, MusicService.class);
        playPauseIntent.setAction(ACTION_PLAY_PAUSE);
        PendingIntent playPausePendingIntent = PendingIntent.getService(this, 2, playPauseIntent, pendingFlags);

        // Next action intent
        Intent nextIntent = new Intent(this, MusicService.class);
        nextIntent.setAction(ACTION_NEXT);
        PendingIntent nextPendingIntent = PendingIntent.getService(this, 3, nextIntent, pendingFlags);

        // Favorite action intent (for pre-Android 13 / expanded notification)
        Intent favIntent = new Intent(this, MusicService.class);
        favIntent.setAction(ACTION_TOGGLE_FAVORITE);
        PendingIntent favPendingIntent = PendingIntent.getService(this, 5, favIntent, pendingFlags);

        // Stop intent when notification is dismissed while paused
        Intent stopIntent = new Intent(this, MusicService.class);
        stopIntent.setAction(ACTION_STOP);
        PendingIntent stopPendingIntent = PendingIntent.getService(this, 4, stopIntent, pendingFlags);

        boolean playing = isPlaying();
        String path = getCurrentSongPath();
        boolean isFav = path != null && FavoritesManager.getInstance(this).isFavorite(path);

        androidx.media.app.NotificationCompat.MediaStyle mediaStyle =
                new androidx.media.app.NotificationCompat.MediaStyle()
                        .setShowActionsInCompactView(0, 1, 2);
        if (mediaSession != null) {
            mediaStyle.setMediaSession(mediaSession.getSessionToken());
        }

        NotificationCompat.Builder builder = new NotificationCompat.Builder(this, CHANNEL_ID)
                .setSmallIcon(R.drawable.ic_music_note)
                .setLargeIcon(currentAlbumArt)
                .setContentTitle(currentTitle != null ? currentTitle : getSongName())
                .setContentText(currentArtist != null ? currentArtist : getFolderName())
                .setContentIntent(pendingContentIntent)
                .setDeleteIntent(stopPendingIntent)
                .setOngoing(playing)
                .setOnlyAlertOnce(true)
                .setShowWhen(false)
                .setVisibility(NotificationCompat.VISIBILITY_PUBLIC)
                .setPriority(NotificationCompat.PRIORITY_LOW)
                .setStyle(mediaStyle);

        // Notification media action buttons: Prev, Play/Pause, Next, Favorite
        builder.addAction(android.R.drawable.ic_media_previous, "Previous", prevPendingIntent);
        if (playing) {
            builder.addAction(android.R.drawable.ic_media_pause, "Pause", playPausePendingIntent);
        } else {
            builder.addAction(android.R.drawable.ic_media_play, "Play", playPausePendingIntent);
        }
        builder.addAction(android.R.drawable.ic_media_next, "Next", nextPendingIntent);
        builder.addAction(isFav ? R.drawable.ic_heart_filled : R.drawable.ic_heart_outline,
                isFav ? "Remove Favorite" : "Add Favorite", favPendingIntent);

        return builder.build();
    }

    private void createNotificationChannel() {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            NotificationChannel channel = new NotificationChannel(
                    CHANNEL_ID,
                    "iMusic Playback",
                    NotificationManager.IMPORTANCE_LOW
            );
            channel.setDescription("Music playback controls");
            channel.setShowBadge(false);
            channel.setLockscreenVisibility(Notification.VISIBILITY_PUBLIC);

            NotificationManager manager = getSystemService(NotificationManager.class);
            if (manager != null) {
                manager.createNotificationChannel(channel);
            }
        }
    }

    private Bitmap decodeSampledBitmap(byte[] data, int maxSizePx) {
        try {
            BitmapFactory.Options boundsOpts = new BitmapFactory.Options();
            boundsOpts.inJustDecodeBounds = true;
            BitmapFactory.decodeByteArray(data, 0, data.length, boundsOpts);

            int sampleSize = 1;
            int width = boundsOpts.outWidth;
            int height = boundsOpts.outHeight;
            while (width / sampleSize > maxSizePx || height / sampleSize > maxSizePx) {
                sampleSize *= 2;
            }

            BitmapFactory.Options decodeOpts = new BitmapFactory.Options();
            decodeOpts.inSampleSize = sampleSize;
            return BitmapFactory.decodeByteArray(data, 0, data.length, decodeOpts);
        } catch (Throwable ignored) {
            return null;
        }
    }

    private void stopPlaybackAndRemoveNotification() {
        releaseResources();
        stopSelf();
    }

    private void releaseResources() {
        if (mediaPlayer != null) {
            try {
                if (mediaPlayer.isPlaying()) {
                    mediaPlayer.stop();
                }
            } catch (Exception ignored) {}
            try {
                mediaPlayer.release();
            } catch (Exception ignored) {}
            mediaPlayer = null;
        }

        if (mediaSession != null) {
            try {
                mediaSession.setActive(false);
                mediaSession.release();
            } catch (Exception ignored) {}
            mediaSession = null;
        }

        try {
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.N) {
                stopForeground(STOP_FOREGROUND_REMOVE);
            } else {
                stopForeground(true);
            }
        } catch (Exception ignored) {}

        try {
            NotificationManager manager = (NotificationManager) getSystemService(NOTIFICATION_SERVICE);
            if (manager != null) {
                manager.cancel(NOTIFICATION_ID);
            }
        } catch (Exception ignored) {}

        if (instance == this) {
            instance = null;
        }
    }

    @Override
    public void onDestroy() {
        releaseResources();
        super.onDestroy();
    }

    @Nullable
    @Override
    public IBinder onBind(Intent intent) {
        return binder;
    }
}
