package com.zorvexa.imusic.manager;

import com.zorvexa.imusic.model.Song;

import java.util.ArrayList;

/**
 * In-memory handoff holder for large song/folder lists passed between activities,
 * avoiding Android Binder TransactionTooLargeException limits on Intent extras.
 */
public class SongQueueHolder {

    private static SongQueueHolder instance;

    private ArrayList<Song> pendingFolderSongs;
    private ArrayList<String> pendingPlaylist;

    private SongQueueHolder() {}

    public static synchronized SongQueueHolder getInstance() {
        if (instance == null) {
            instance = new SongQueueHolder();
        }
        return instance;
    }

    public synchronized void setPendingFolderSongs(ArrayList<Song> songs) {
        this.pendingFolderSongs = songs != null ? new ArrayList<>(songs) : null;
    }

    public synchronized ArrayList<Song> consumePendingFolderSongs() {
        ArrayList<Song> result = pendingFolderSongs;
        pendingFolderSongs = null;
        return result;
    }

    public synchronized void setPendingPlaylist(ArrayList<String> songs) {
        this.pendingPlaylist = songs != null ? new ArrayList<>(songs) : null;
    }

    public synchronized ArrayList<String> consumePendingPlaylist() {
        ArrayList<String> result = pendingPlaylist;
        pendingPlaylist = null;
        return result;
    }
}
