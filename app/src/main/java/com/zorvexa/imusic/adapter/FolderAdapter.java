package com.zorvexa.imusic.adapter;

import android.content.Context;
import android.view.LayoutInflater;
import android.view.View;
import android.view.ViewGroup;
import android.widget.ArrayAdapter;
import android.widget.TextView;

import androidx.annotation.NonNull;
import androidx.annotation.Nullable;

import com.zorvexa.imusic.R;
import com.zorvexa.imusic.model.MusicFolder;

import java.util.List;

/**
 * Adapter to display list of music folders with song counts and storage paths.
 */
public class FolderAdapter extends ArrayAdapter<MusicFolder> {

    private final Context context;
    private final List<MusicFolder> folderList;

    public FolderAdapter(@NonNull Context context, @NonNull List<MusicFolder> folderList) {
        super(context, 0, folderList);
        this.context = context;
        this.folderList = folderList;
    }

    @NonNull
    @Override
    public View getView(int position, @Nullable View convertView, @NonNull ViewGroup parent) {
        ViewHolder holder;

        if (convertView == null) {
            convertView = LayoutInflater.from(context).inflate(R.layout.item_folder, parent, false);
            holder = new ViewHolder();
            holder.folderName = convertView.findViewById(R.id.folder_name);
            holder.folderDetails = convertView.findViewById(R.id.folder_details);
            convertView.setTag(holder);
        } else {
            holder = (ViewHolder) convertView.getTag();
        }

        MusicFolder folder = getItem(position);
        if (folder != null) {
            holder.folderName.setText(folder.getName());

            int count = folder.getSongCount();
            String countText = count + (count == 1 ? " song" : " songs");
            String path = folder.getPath();
            if (path != null && !path.isEmpty()) {
                holder.folderDetails.setText(countText + " • " + path);
            } else {
                holder.folderDetails.setText(countText);
            }
        }

        return convertView;
    }

    private static class ViewHolder {
        TextView folderName;
        TextView folderDetails;
    }
}
