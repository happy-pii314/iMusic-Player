package com.zorvexa.imusic.view;

import android.content.Context;
import android.util.AttributeSet;
import android.view.LayoutInflater;
import android.view.View;
import android.view.ViewGroup;
import android.widget.LinearLayout;

import androidx.annotation.NonNull;
import androidx.annotation.Nullable;

import com.zorvexa.imusic.R;

/**
 * Modern skeleton list container inside ShimmerFrameLayout that renders
 * varied-width glassmorphic song/folder placeholder cards with a soft bottom fade.
 */
public class MusicFetchShimmerView extends ShimmerFrameLayout {

    private static final float[] TITLE_WIDTH_DP = {185f, 145f, 200f, 155f, 175f, 135f, 165f};
    private static final float[] SUBTITLE_WIDTH_DP = {95f, 75f, 110f, 80f, 90f, 70f, 85f};
    private static final float[] ROW_ALPHA = {1.0f, 0.96f, 0.92f, 0.85f, 0.72f, 0.52f, 0.34f};

    public MusicFetchShimmerView(@NonNull Context context) {
        super(context);
        populateSkeletonRows(context);
    }

    public MusicFetchShimmerView(@NonNull Context context, @Nullable AttributeSet attrs) {
        super(context, attrs);
        populateSkeletonRows(context);
    }

    public MusicFetchShimmerView(@NonNull Context context, @Nullable AttributeSet attrs, int defStyleAttr) {
        super(context, attrs, defStyleAttr);
        populateSkeletonRows(context);
    }

    private void populateSkeletonRows(Context context) {
        float density = context.getResources().getDisplayMetrics().density;
        LinearLayout listContainer = new LinearLayout(context);
        listContainer.setOrientation(LinearLayout.VERTICAL);
        listContainer.setLayoutParams(new LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT,
                ViewGroup.LayoutParams.WRAP_CONTENT
        ));

        LayoutInflater inflater = LayoutInflater.from(context);
        for (int i = 0; i < TITLE_WIDTH_DP.length; i++) {
            View row = inflater.inflate(R.layout.item_music_shimmer, listContainer, false);
            row.setAlpha(ROW_ALPHA[i]);

            View titleBar = row.findViewById(R.id.shimmerTitleBar);
            if (titleBar != null) {
                ViewGroup.LayoutParams lp = titleBar.getLayoutParams();
                lp.width = (int) (TITLE_WIDTH_DP[i] * density);
                titleBar.setLayoutParams(lp);
            }

            View badgeBar = row.findViewById(R.id.shimmerBadgeBar);
            if (badgeBar != null) {
                ViewGroup.LayoutParams lp = badgeBar.getLayoutParams();
                lp.width = (int) (SUBTITLE_WIDTH_DP[i] * density);
                badgeBar.setLayoutParams(lp);
            }

            listContainer.addView(row);
        }

        addView(listContainer);
    }
}
