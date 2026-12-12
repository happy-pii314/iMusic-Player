package com.zorvexa.imusic.service;

import android.app.Notification;
import android.app.NotificationChannel;
import android.app.NotificationManager;
import android.app.PendingIntent;
import android.app.Service;
import android.content.Intent;
import android.content.pm.ServiceInfo;
import android.media.MediaPlayer;
import android.net.Uri;
import android.os.Binder;
import android.os.Build;
import android.os.IBinder;

import androidx.annotation.Nullable;
import androidx.core.app.NotificationCompat;

import com.zorvexa.imusic.R;
import com.zorvexa.imusic.activity.PlaySong;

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
    }

    @Override
    public int onStartCommand(Intent intent, int flags, int startId) {
        if (intent != null) {
            String action = intent.getAction();

            if (ACTION_PREV.equals(action)) {
                prevSong();
                return START_STICKY;
            } else if (ACTION_PLAY_PAUSE.equals(action)) {
                if (isPlaying()) {
                    pauseSong();
                } else {
                    resumeSong();
                }
                return START_STICKY;
            } else if (ACTION_NEXT.equals(action)) {
                nextSong();
                return START_STICKY;
            } else if (ACTION_STOP.equals(action)) {
                if (!isPlaying()) {
                    stopForeground(true);
                    stopSelf();
                }
                return START_NOT_STICKY;
            }

            externalUri = intent.getParcelableExtra("externalUri");
            if (externalUri != null) {
                startMusic();
                return START_STICKY;
            }

            ArrayList<String> newSongs = intent.getStringArrayListExtra("songs");
            if (newSongs != null && !newSongs.isEmpty()) {
                songs = newSongs;
                position = intent.getIntExtra("position", 0);
                isShuffle = intent.getBooleanExtra("shuffle", false);
                isRepeat = intent.getBooleanExtra("repeat", false);

                startMusic();
            }
        }

        return START_STICKY;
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

        if (mediaPlayer == null) {
            return;
        }

        mediaPlayer.start();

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
        if (mediaPlayer != null) {
            mediaPlayer.seekTo(progress);
        }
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

        // Stop intent when notification is dismissed while paused
        Intent stopIntent = new Intent(this, MusicService.class);
        stopIntent.setAction(ACTION_STOP);
        PendingIntent stopPendingIntent = PendingIntent.getService(this, 4, stopIntent, pendingFlags);

        boolean playing = isPlaying();

        NotificationCompat.Builder builder = new NotificationCompat.Builder(this, CHANNEL_ID)
                .setSmallIcon(android.R.drawable.ic_media_play)
                .setContentTitle(getSongName())
                .setContentText("📁 " + getFolderName())
                .setSubText("iMusic")
                .setContentIntent(pendingContentIntent)
                .setDeleteIntent(stopPendingIntent)
                .setOngoing(playing)
                .setOnlyAlertOnce(true)
                .setVisibility(NotificationCompat.VISIBILITY_PUBLIC)
                .setPriority(NotificationCompat.PRIORITY_LOW);

        // Notification media action buttons
        builder.addAction(android.R.drawable.ic_media_previous, "Previous", prevPendingIntent);
        if (playing) {
            builder.addAction(android.R.drawable.ic_media_pause, "Pause", playPausePendingIntent);
        } else {
            builder.addAction(android.R.drawable.ic_media_play, "Play", playPausePendingIntent);
        }
        builder.addAction(android.R.drawable.ic_media_next, "Next", nextPendingIntent);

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

    @Override
    public void onDestroy() {
        if (mediaPlayer != null) {
            try {
                mediaPlayer.stop();
                mediaPlayer.release();
            } catch (Exception ignored) {}
            mediaPlayer = null;
        }

        stopForeground(true);

        NotificationManager manager = (NotificationManager) getSystemService(NOTIFICATION_SERVICE);
        if (manager != null) {
            manager.cancel(NOTIFICATION_ID);
        }

        if (instance == this) {
            instance = null;
        }

        super.onDestroy();
    }

    @Nullable
    @Override
    public IBinder onBind(Intent intent) {
        return binder;
    }
}
