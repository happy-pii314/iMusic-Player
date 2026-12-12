package com.zorvexa.imusic.adapter;

import android.content.Context;
import android.view.LayoutInflater;
import android.view.View;
import android.view.ViewGroup;
import android.widget.ArrayAdapter;
import android.widget.ImageButton;
import android.widget.TextView;

import androidx.annotation.NonNull;
import androidx.annotation.Nullable;

import com.zorvexa.imusic.R;
import com.zorvexa.imusic.manager.FavoritesManager;
import com.zorvexa.imusic.model.Song;

import java.util.List;

/**
 * Custom Adapter to render Song items with title, location folder, duration, and a favorite toggle.
 * Supports direct row click callbacks to ensure the music player screen opens reliably.
 */
public class SongAdapter extends ArrayAdapter<Song> {

    public interface OnFavoriteClickListener {
        void onFavoriteClick(Song song, int position);
    }

    public interface OnSongClickListener {
        void onSongClick(Song song, int position);
    }

    private final Context context;
    private final List<Song> songList;
    private final OnFavoriteClickListener favoriteClickListener;
    private final OnSongClickListener songClickListener;

    public SongAdapter(@NonNull Context context, @NonNull List<Song> songList, OnFavoriteClickListener favoriteClickListener) {
        this(context, songList, favoriteClickListener, null);
    }

    public SongAdapter(
            @NonNull Context context,
            @NonNull List<Song> songList,
            OnFavoriteClickListener favoriteClickListener,
            OnSongClickListener songClickListener) {
        super(context, 0, songList);
        this.context = context;
        this.songList = songList;
        this.favoriteClickListener = favoriteClickListener;
        this.songClickListener = songClickListener;
    }

    @NonNull
    @Override
    public View getView(int position, @Nullable View convertView, @NonNull ViewGroup parent) {
        ViewHolder holder;

        if (convertView == null) {
            convertView = LayoutInflater.from(context).inflate(R.layout.item_song, parent, false);
            holder = new ViewHolder();
            holder.songTitle = convertView.findViewById(R.id.song_title);
            holder.songFolder = convertView.findViewById(R.id.song_folder);
            holder.songDuration = convertView.findViewById(R.id.song_duration);
            holder.btnFavorite = convertView.findViewById(R.id.btn_song_favorite);
            convertView.setTag(holder);
        } else {
            holder = (ViewHolder) convertView.getTag();
        }

        Song song = getItem(position);
        if (song != null) {
            holder.songTitle.setText(song.getTitle());

            // Display folder location
            String folder = song.getFolderName();
            if (folder == null || folder.trim().isEmpty()) {
                folder = "Music";
            }
            holder.songFolder.setText(folder);

            // Display duration and artist
            String duration = song.getFormattedDuration();
            String artist = song.getArtist();
            if (artist != null && !artist.equals("Unknown Artist")) {
                holder.songDuration.setText(artist + " • " + duration);
            } else {
                holder.songDuration.setText(duration);
            }

            // Update heart icon state
            boolean isFav = FavoritesManager.getInstance(context).isFavorite(song.getPath());
            song.setFavorite(isFav);
            if (isFav) {
                holder.btnFavorite.setImageResource(R.drawable.ic_heart_filled);
            } else {
                holder.btnFavorite.setImageResource(R.drawable.ic_heart_outline);
            }

            // Click listener for favorite toggle
            holder.btnFavorite.setOnClickListener(new View.OnClickListener() {
                @Override
                public void onClick(View v) {
                    if (favoriteClickListener != null) {
                        favoriteClickListener.onFavoriteClick(song, position);
                    }
                }
            });

            // Click listener for opening the music player screen
            convertView.setOnClickListener(new View.OnClickListener() {
                @Override
                public void onClick(View v) {
                    if (songClickListener != null) {
                        songClickListener.onSongClick(song, position);
                    }
                }
            });
        }

        return convertView;
    }

    private static class ViewHolder {
        TextView songTitle;
        TextView songFolder;
        TextView songDuration;
        ImageButton btnFavorite;
    }
}
