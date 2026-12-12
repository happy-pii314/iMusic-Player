package com.zorvexa.imusic.model;

import java.io.Serializable;
import java.util.ArrayList;

/**
 * Model representing a storage folder containing music tracks.
 */
public class MusicFolder implements Serializable {

    private String name;
    private String path;
    private ArrayList<Song> songs;

    public MusicFolder(String name, String path) {
        this.name = name;
        this.path = path;
        this.songs = new ArrayList<>();
    }

    public String getName() {
        return name;
    }

    public void setName(String name) {
        this.name = name;
    }

    public String getPath() {
        return path;
    }

    public void setPath(String path) {
        this.path = path;
    }

    public ArrayList<Song> getSongs() {
        return songs;
    }

    public void setSongs(ArrayList<Song> songs) {
        this.songs = songs;
    }

    public void addSong(Song song) {
        if (song != null) {
            this.songs.add(song);
        }
    }

    public int getSongCount() {
        return songs != null ? songs.size() : 0;
    }
}
