package com.zorvexa.imusic.util;

import android.content.Context;
import android.graphics.Bitmap;
import android.graphics.BitmapFactory;
import android.media.MediaMetadataRetriever;
import android.net.Uri;
import android.os.Handler;
import android.os.Looper;
import android.util.LruCache;
import android.widget.ImageView;

import androidx.annotation.DrawableRes;
import androidx.annotation.NonNull;
import androidx.annotation.Nullable;

import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;

/**
 * Asynchronous album art loader and downsampling helper with an in-memory LRU cache,
 * preventing MediaMetadataRetriever disk I/O and large bitmap decoding on the main UI thread.
 */
public final class AlbumArtLoader {

    private static final ExecutorService EXECUTOR = Executors.newSingleThreadExecutor();
    private static final Handler MAIN_HANDLER = new Handler(Looper.getMainLooper());
    private static final LruCache<String, Bitmap> ART_CACHE = new LruCache<>(16);

    private AlbumArtLoader() {}

    /**
     * Loads embedded album art asynchronously into the target ImageView,
     * falling back to `fallbackDrawableRes` if unavailable.
     */
    public static void loadInto(
            @NonNull final Context context,
            @Nullable final String songPathOrUri,
            @NonNull final ImageView targetView,
            final int maxSizePx,
            @DrawableRes final int fallbackDrawableRes) {
        if (songPathOrUri == null || songPathOrUri.trim().isEmpty()) {
            targetView.setTag(null);
            targetView.setImageResource(fallbackDrawableRes);
            return;
        }

        final String cacheKey = songPathOrUri + "@" + maxSizePx;
        targetView.setTag(cacheKey);

        Bitmap cached = ART_CACHE.get(cacheKey);
        if (cached != null && !cached.isRecycled()) {
            targetView.setImageBitmap(cached);
            return;
        }

        targetView.setImageResource(fallbackDrawableRes);
        final Context appContext = context.getApplicationContext();

        EXECUTOR.execute(new Runnable() {
            @Override
            public void run() {
                final Bitmap bitmap = extractEmbeddedArt(appContext, songPathOrUri, maxSizePx);
                if (bitmap != null) {
                    ART_CACHE.put(cacheKey, bitmap);
                }

                MAIN_HANDLER.post(new Runnable() {
                    @Override
                    public void run() {
                        Object currentTag = targetView.getTag();
                        if (!cacheKey.equals(currentTag)) {
                            return;
                        }
                        if (bitmap != null) {
                            targetView.setImageBitmap(bitmap);
                        } else {
                            targetView.setImageResource(fallbackDrawableRes);
                        }
                    }
                });
            }
        });
    }

    @Nullable
    public static Bitmap extractEmbeddedArt(
            @NonNull Context context,
            @NonNull String songPathOrUri,
            int maxSizePx) {
        MediaMetadataRetriever mmr = new MediaMetadataRetriever();
        try {
            if (songPathOrUri.startsWith("content://")) {
                mmr.setDataSource(context, Uri.parse(songPathOrUri));
            } else {
                mmr.setDataSource(songPathOrUri);
            }
            byte[] artBytes = mmr.getEmbeddedPicture();
            if (artBytes != null && artBytes.length > 0) {
                return decodeSampledBitmap(artBytes, maxSizePx);
            }
        } catch (Throwable ignored) {
        } finally {
            try {
                mmr.release();
            } catch (Exception ignored) {}
        }
        return null;
    }

    @Nullable
    public static Bitmap decodeSampledBitmap(@NonNull byte[] data, int maxSizePx) {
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
}
