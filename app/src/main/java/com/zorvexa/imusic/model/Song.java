package com.zorvexa.imusic.model;

import java.io.Serializable;
import java.util.Locale;
import java.util.Objects;

/**
 * Model representing a music track with title, file path, location folder, and metadata.
 */
public class Song implements Serializable {

    private String title;
    private String path;
    private String folderName;
    private String folderPath;
    private String artist;
    private long duration;
    private boolean isFavorite;

    public Song(String title, String path, String folderName, String folderPath, String artist, long duration) {
        this(title, path, folderName, folderPath, artist, duration, false);
    }

    public Song(String title, String path, String folderName, String folderPath, String artist, long duration, boolean isFavorite) {
        this.title = title;
        this.path = path;
        this.folderName = folderName;
        this.folderPath = folderPath;
        this.artist = artist != null && !artist.equals("<unknown>") ? artist : "Unknown Artist";
        this.duration = duration;
        this.isFavorite = isFavorite;
    }

    public String getTitle() {
        return title;
    }

    public String getName() {
        return title;
    }

    public void setTitle(String title) {
        this.title = title;
    }

    public String getPath() {
        return path;
    }

    public void setPath(String path) {
        this.path = path;
    }

    public String getFolderName() {
        return folderName;
    }

    public void setFolderName(String folderName) {
        this.folderName = folderName;
    }

    public String getFolderPath() {
        return folderPath;
    }

    public void setFolderPath(String folderPath) {
        this.folderPath = folderPath;
    }

    public String getArtist() {
        return artist;
    }

    public void setArtist(String artist) {
        this.artist = artist;
    }

    public long getDuration() {
        return duration;
    }

    public void setDuration(long duration) {
        this.duration = duration;
    }

    public boolean isFavorite() {
        return isFavorite;
    }

    public void setFavorite(boolean favorite) {
        isFavorite = favorite;
    }

    /**
     * Converts duration to "mm:ss" format.
     */
    public String getFormattedDuration() {
        if (duration <= 0) {
            return "0:00";
        }
        long minutes = (duration / 1000) / 60;
        long seconds = (duration / 1000) % 60;
        return String.format(Locale.US, "%d:%02d", minutes, seconds);
    }

    @Override
    public boolean equals(Object o) {
        if (this == o) return true;
        if (o == null || getClass() != o.getClass()) return false;
        Song song = (Song) o;
        return Objects.equals(path, song.path);
    }

    @Override
    public int hashCode() {
        return Objects.hash(path);
    }
}
