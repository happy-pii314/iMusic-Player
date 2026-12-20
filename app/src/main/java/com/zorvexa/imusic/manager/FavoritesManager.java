package com.zorvexa.imusic.manager;

import android.content.Context;
import android.content.SharedPreferences;
import android.util.Log;

import com.zorvexa.imusic.model.Song;

import org.json.JSONArray;
import org.json.JSONException;
import org.json.JSONObject;

import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;
import java.util.Set;

/**
 * Manages persisting and querying user favorite songs in SharedPreferences.
 */
public class FavoritesManager {

    private static final String TAG = "FavoritesManager";
    private static final String PREF_NAME = "imusic_favorites_pref";
    private static final String KEY_FAVORITES_JSON = "favorites_json";

    private static FavoritesManager instance;
    private final SharedPreferences preferences;
    private final List<OnFavoriteChangeListener> listeners = new ArrayList<>();
    private final ArrayList<Song> cachedFavorites = new ArrayList<>();
    private final Set<String> cachedFavoritePaths = new HashSet<>();

    public interface OnFavoriteChangeListener {
        void onFavoriteChanged(Song song, boolean isFavorite);
    }

    private FavoritesManager(Context context) {
        preferences = context.getApplicationContext().getSharedPreferences(PREF_NAME, Context.MODE_PRIVATE);
        loadFromPreferences();
    }

    public static synchronized FavoritesManager getInstance(Context context) {
        if (instance == null) {
            instance = new FavoritesManager(context);
        }
        return instance;
    }

    public void addListener(OnFavoriteChangeListener listener) {
        if (listener != null && !listeners.contains(listener)) {
            listeners.add(listener);
        }
    }

    public void removeListener(OnFavoriteChangeListener listener) {
        listeners.remove(listener);
    }

    private void notifyListeners(Song song, boolean isFav) {
        for (OnFavoriteChangeListener listener : listeners) {
            listener.onFavoriteChanged(song, isFav);
        }
    }

    private void loadFromPreferences() {
        cachedFavorites.clear();
        cachedFavoritePaths.clear();
        String jsonStr = preferences.getString(KEY_FAVORITES_JSON, "[]");
        try {
            JSONArray array = new JSONArray(jsonStr);
            for (int i = 0; i < array.length(); i++) {
                JSONObject obj = array.getJSONObject(i);
                String path = obj.optString("path", "");
                Song song = new Song(
                        obj.optString("title", "Unknown"),
                        path,
                        obj.optString("folderName", "Music"),
                        obj.optString("folderPath", ""),
                        obj.optString("artist", "Unknown Artist"),
                        obj.optLong("duration", 0)
                );
                song.setFavorite(true);
                cachedFavorites.add(song);
                if (!path.isEmpty()) {
                    cachedFavoritePaths.add(path);
                }
            }
        } catch (JSONException e) {
            Log.e(TAG, "Error parsing favorites JSON", e);
        }
    }

    /**
     * Retrieves all saved favorite songs from in-memory cache.
     */
    public synchronized ArrayList<Song> getFavoriteSongs() {
        return new ArrayList<>(cachedFavorites);
    }

    /**
     * Retrieves all favorite song file paths (for passing to PlaySong).
     */
    public synchronized ArrayList<String> getFavoritePaths() {
        ArrayList<String> paths = new ArrayList<>(cachedFavorites.size());
        for (Song s : cachedFavorites) {
            paths.add(s.getPath());
        }
        return paths;
    }

    /**
     * Checks if a song with the given path is marked as favorite in O(1).
     */
    public synchronized boolean isFavorite(String path) {
        return path != null && cachedFavoritePaths.contains(path);
    }

    /**
     * Adds a song to favorites.
     */
    public synchronized boolean addFavorite(Song song) {
        if (song == null || song.getPath() == null) return false;
        if (cachedFavoritePaths.contains(song.getPath())) {
            return false; // Already present
        }
        song.setFavorite(true);
        cachedFavorites.add(song);
        cachedFavoritePaths.add(song.getPath());
        saveFavorites(cachedFavorites);
        notifyListeners(song, true);
        return true;
    }

    /**
     * Removes a song from favorites.
     */
    public synchronized boolean removeFavorite(String path) {
        if (path == null || !cachedFavoritePaths.contains(path)) return false;
        Song removedSong = null;
        for (int i = 0; i < cachedFavorites.size(); i++) {
            if (path.equals(cachedFavorites.get(i).getPath())) {
                removedSong = cachedFavorites.remove(i);
                break;
            }
        }
        cachedFavoritePaths.remove(path);
        if (removedSong != null) {
            removedSong.setFavorite(false);
            saveFavorites(cachedFavorites);
            notifyListeners(removedSong, false);
            return true;
        }
        return false;
    }

    /**
     * Toggles favorite status for a song. Returns true if now favorite, false if removed.
     */
    public synchronized boolean toggleFavorite(Song song) {
        if (song == null || song.getPath() == null) return false;
        if (isFavorite(song.getPath())) {
            removeFavorite(song.getPath());
            return false;
        } else {
            addFavorite(song);
            return true;
        }
    }

    private void saveFavorites(ArrayList<Song> list) {
        JSONArray array = new JSONArray();
        for (Song s : list) {
            try {
                JSONObject obj = new JSONObject();
                obj.put("title", s.getTitle());
                obj.put("path", s.getPath());
                obj.put("folderName", s.getFolderName());
                obj.put("folderPath", s.getFolderPath());
                obj.put("artist", s.getArtist());
                obj.put("duration", s.getDuration());
                array.put(obj);
            } catch (JSONException e) {
                Log.e(TAG, "Error encoding favorite to JSON", e);
            }
        }
        preferences.edit().putString(KEY_FAVORITES_JSON, array.toString()).apply();
    }
}
