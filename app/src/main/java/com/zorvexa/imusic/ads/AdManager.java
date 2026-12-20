package com.zorvexa.imusic.ads;

import android.app.Activity;
import android.app.Dialog;
import android.content.Context;
import android.content.DialogInterface;
import android.graphics.Color;
import android.graphics.drawable.ColorDrawable;
import android.os.Handler;
import android.os.Looper;
import android.util.DisplayMetrics;
import android.util.Log;
import android.view.Gravity;
import android.view.LayoutInflater;
import android.view.View;
import android.view.ViewGroup;
import android.view.Window;
import android.widget.Button;
import android.widget.FrameLayout;
import android.widget.ImageView;
import android.widget.TextView;
import android.widget.Toast;

import androidx.annotation.NonNull;

import com.zorvexa.imusic.R;
import com.zorvexa.imusic.manager.RemoteConfigManager;
import com.zorvexa.imusic.service.MusicService;
import com.google.android.gms.ads.AdError;
import com.google.android.gms.ads.AdListener;
import com.google.android.gms.ads.AdLoader;
import com.google.android.gms.ads.AdRequest;
import com.google.android.gms.ads.AdSize;
import com.google.android.gms.ads.AdView;
import com.google.android.gms.ads.FullScreenContentCallback;
import com.google.android.gms.ads.LoadAdError;
import com.google.android.gms.ads.OnUserEarnedRewardListener;
import com.google.android.gms.ads.interstitial.InterstitialAd;
import com.google.android.gms.ads.interstitial.InterstitialAdLoadCallback;
import com.google.android.gms.ads.nativead.NativeAd;
import com.google.android.gms.ads.nativead.NativeAdOptions;
import com.google.android.gms.ads.nativead.NativeAdView;
import com.google.android.gms.ads.rewarded.RewardItem;
import com.google.android.gms.ads.rewarded.RewardedAd;
import com.google.android.gms.ads.rewarded.RewardedAdLoadCallback;

import java.util.ArrayList;
import java.util.List;

/**
 * Singleton helper to manage Google AdMob Interstitial Ads and Small Native Ads,
 * with dynamic control powered by Firebase Remote Config.
 */
public class AdManager {

    private static final String TAG = "AdManager";
    private static final long REWARDED_AD_LOAD_TIMEOUT_MS = 5000L;
    private static AdManager instance;

    private InterstitialAd interstitialAd;
    private boolean isInterstitialLoading = false;
    private int songClickCount = 0;

    private RewardedAd rewardedAd;
    private boolean isRewardedLoading = false;
    private int manualSongSelectCount = 0;
    private int shuffleUnlockCount = 0;
    private int repeatUnlockCount = 0;
    private final List<Runnable> pendingRewardedLoadCallbacks = new ArrayList<>();
    private final Handler mainHandler = new Handler(Looper.getMainLooper());

    private AdManager() {}

    public static synchronized AdManager getInstance() {
        if (instance == null) {
            instance = new AdManager();
        }
        return instance;
    }

    // ==========================================
    // INTERSTITIAL ADS
    // ==========================================

    /**
     * Preloads an Interstitial Ad in background if enabled by Remote Config.
     */
    public void loadInterstitialAd(Context context) {
        if (!RemoteConfigManager.getInstance().isInterstitialAdEnabled()) {
            Log.d(TAG, "Interstitial Ad disabled by Remote Config.");
            return;
        }

        if (interstitialAd != null || isInterstitialLoading) {
            return;
        }

        isInterstitialLoading = true;
        try {
            AdRequest adRequest = new AdRequest.Builder().build();
            String adUnitId = RemoteConfigManager.getInstance().getInterstitialAdUnitId(context);

            InterstitialAd.load(
                    context.getApplicationContext(),
                    adUnitId,
                    adRequest,
                    new InterstitialAdLoadCallback() {
                        @Override
                        public void onAdLoaded(@NonNull InterstitialAd ad) {
                            Log.d(TAG, "Interstitial Ad loaded successfully.");
                            interstitialAd = ad;
                            isInterstitialLoading = false;
                        }

                        @Override
                        public void onAdFailedToLoad(@NonNull LoadAdError loadAdError) {
                            Log.e(TAG, "Failed to load Interstitial Ad: " + loadAdError.getMessage());
                            interstitialAd = null;
                            isInterstitialLoading = false;
                        }
                    }
            );
        } catch (Throwable t) {
            Log.e(TAG, "Exception loading Interstitial Ad: " + t.getMessage());
            interstitialAd = null;
            isInterstitialLoading = false;
        }
    }

    /**
     * Shows the preloaded Interstitial Ad if available and enabled.
     * Takes into account the remote config click interval.
     */
    public void showInterstitialAd(Activity activity, Runnable onDismissOrFailed) {
        showInterstitialAd(activity, false, onDismissOrFailed);
    }

    /**
     * Shows the preloaded Interstitial Ad if available and enabled.
     *
     * @param ignoreInterval if true, ignores the interval and displays immediately if loaded.
     */
    public void showInterstitialAd(final Activity activity, boolean ignoreInterval, final Runnable onDismissOrFailed) {
        if (activity == null || activity.isFinishing() || activity.isDestroyed()) {
            return;
        }

        if (!RemoteConfigManager.getInstance().isInterstitialAdEnabled()) {
            Log.d(TAG, "Interstitial Ad is disabled by Remote Config.");
            if (onDismissOrFailed != null) {
                onDismissOrFailed.run();
            }
            return;
        }

        if (!ignoreInterval) {
            songClickCount++;
            int interval = RemoteConfigManager.getInstance().getInterstitialIntervalClicks();
            if (songClickCount % interval != 0) {
                Log.d(TAG, "Skipping interstitial ad: click " + songClickCount + " (interval: " + interval + ")");
                if (onDismissOrFailed != null) {
                    onDismissOrFailed.run();
                }
                return;
            }
        }

        if (interstitialAd != null) {
            final boolean[] callbackInvoked = {false};
            final Runnable safeCallback = new Runnable() {
                @Override
                public void run() {
                    if (!callbackInvoked[0]) {
                        callbackInvoked[0] = true;
                        if (!activity.isFinishing() && !activity.isDestroyed() && onDismissOrFailed != null) {
                            onDismissOrFailed.run();
                        }
                    }
                }
            };

            interstitialAd.setFullScreenContentCallback(new FullScreenContentCallback() {
                @Override
                public void onAdDismissedFullScreenContent() {
                    Log.d(TAG, "Interstitial Ad dismissed.");
                    interstitialAd = null;
                    loadInterstitialAd(activity);
                    safeCallback.run();
                }

                @Override
                public void onAdFailedToShowFullScreenContent(@NonNull AdError adError) {
                    Log.e(TAG, "Failed to show Interstitial Ad: " + adError.getMessage());
                    interstitialAd = null;
                    loadInterstitialAd(activity);
                    safeCallback.run();
                }

                @Override
                public void onAdShowedFullScreenContent() {
                    Log.d(TAG, "Interstitial Ad displayed.");
                    interstitialAd = null;
                }
            });

            try {
                interstitialAd.show(activity);
            } catch (Throwable t) {
                Log.e(TAG, "Exception showing Interstitial Ad: " + t.getMessage());
                interstitialAd = null;
                safeCallback.run();
            }
        } else {
            Log.d(TAG, "Interstitial Ad not ready, proceeding immediately.");
            loadInterstitialAd(activity);
            if (onDismissOrFailed != null) {
                onDismissOrFailed.run();
            }
        }
    }

    // ==========================================
    // BOTTOM BANNER & SMALL NATIVE ADS
    // ==========================================

    /**
     * Loads the bottom ad slot controlled by Firebase Remote Config:
     * uses Banner Ad if `banner_enabled` is true, or Small Native Ad if `native_enabled` is true.
     * Displays the Shimmer loading placeholder while fetching over network.
     */
    public void loadSmallNativeAd(final Activity activity, final ViewGroup adContainer) {
        loadBottomAd(activity, adContainer);
    }

    public void loadBottomAd(final Activity activity, final ViewGroup adContainer) {
        if (activity == null || adContainer == null) {
            return;
        }

        RemoteConfigManager rc = RemoteConfigManager.getInstance();
        if (rc.isBannerAdEnabled()) {
            loadBannerAd(activity, adContainer);
            return;
        }

        if (!rc.isNativeAdEnabled()) {
            Log.d(TAG, "Both Banner and Native Ads are disabled by Remote Config.");
            adContainer.setVisibility(View.GONE);
            return;
        }

        showShimmerAdPlaceholder(activity, adContainer);

        String adUnitId = rc.getNativeAdUnitId(activity);

        AdLoader adLoader = new AdLoader.Builder(activity, adUnitId)
                .forNativeAd(new NativeAd.OnNativeAdLoadedListener() {
                    @Override
                    public void onNativeAdLoaded(@NonNull NativeAd nativeAd) {
                        if (activity.isFinishing() || activity.isDestroyed()) {
                            nativeAd.destroy();
                            return;
                        }

                        destroyNativeAd(adContainer);
                        adContainer.setTag(nativeAd);

                        populateSmallNativeAdView(activity, nativeAd, adContainer);
                    }
                })
                .withAdListener(new AdListener() {
                    @Override
                    public void onAdFailedToLoad(@NonNull LoadAdError adError) {
                        Log.w(TAG, "Small Native Ad failed to load: code=" + adError.getCode() + ", message=" + adError.getMessage());
                        if (adContainer.getTag() == null) {
                            adContainer.setVisibility(View.GONE);
                        }
                    }
                })
                .withNativeAdOptions(new NativeAdOptions.Builder().build())
                .build();

        try {
            adLoader.loadAd(new AdRequest.Builder().build());
        } catch (Throwable t) {
            Log.e(TAG, "Exception loading Native Ad: " + t.getMessage());
            if (adContainer.getTag() == null) {
                adContainer.setVisibility(View.GONE);
            }
        }
    }

    private void loadBannerAd(final Activity activity, final ViewGroup adContainer) {
        showShimmerAdPlaceholder(activity, adContainer);

        String adUnitId = RemoteConfigManager.getInstance().getBannerAdUnitId(activity);

        DisplayMetrics outMetrics = activity.getResources().getDisplayMetrics();
        int widthPixels = adContainer.getWidth() > 0 ? adContainer.getWidth() : outMetrics.widthPixels;
        int adWidthDp = Math.max(320, (int) (widthPixels / outMetrics.density));
        AdSize adSize = AdSize.getCurrentOrientationAnchoredAdaptiveBannerAdSize(activity, adWidthDp);

        final AdView adView = new AdView(activity);
        adView.setAdUnitId(adUnitId);
        adView.setAdSize(adSize);
        adView.setAdListener(new AdListener() {
            @Override
            public void onAdLoaded() {
                if (activity.isFinishing() || activity.isDestroyed()) {
                    adView.destroy();
                    return;
                }
                destroyNativeAd(adContainer);
                adContainer.setTag(adView);
                adContainer.removeAllViews();

                FrameLayout.LayoutParams params = new FrameLayout.LayoutParams(
                        ViewGroup.LayoutParams.MATCH_PARENT,
                        ViewGroup.LayoutParams.WRAP_CONTENT
                );
                params.gravity = Gravity.CENTER;
                adContainer.addView(adView, params);
                adContainer.setVisibility(View.VISIBLE);
            }

            @Override
            public void onAdFailedToLoad(@NonNull LoadAdError loadAdError) {
                Log.w(TAG, "Banner Ad failed to load: code=" + loadAdError.getCode() + ", message=" + loadAdError.getMessage());
                adView.destroy();
                if (adContainer.getTag() == null) {
                    adContainer.setVisibility(View.GONE);
                }
            }
        });

        try {
            adView.loadAd(new AdRequest.Builder().build());
        } catch (Throwable t) {
            Log.e(TAG, "Exception loading Banner Ad: " + t.getMessage());
            if (adContainer.getTag() == null) {
                adContainer.setVisibility(View.GONE);
            }
        }
    }

    private void showShimmerAdPlaceholder(Activity activity, ViewGroup adContainer) {
        adContainer.setVisibility(View.VISIBLE);
        if (adContainer.getChildCount() == 0) {
            View placeholder = LayoutInflater.from(activity).inflate(R.layout.layout_small_native_ad_placeholder, adContainer, false);
            adContainer.addView(placeholder);
        }
    }

    private void populateSmallNativeAdView(Activity activity, NativeAd nativeAd, ViewGroup adContainer) {
        NativeAdView nativeAdView = (NativeAdView) activity.getLayoutInflater()
                .inflate(R.layout.layout_small_native_ad, null);

        ImageView iconView = nativeAdView.findViewById(R.id.ad_app_icon);
        TextView headlineView = nativeAdView.findViewById(R.id.ad_headline);
        TextView bodyView = nativeAdView.findViewById(R.id.ad_body);
        TextView advertiserView = nativeAdView.findViewById(R.id.ad_advertiser);
        Button ctaView = nativeAdView.findViewById(R.id.ad_call_to_action);

        nativeAdView.setHeadlineView(headlineView);
        nativeAdView.setBodyView(bodyView);
        nativeAdView.setCallToActionView(ctaView);
        nativeAdView.setIconView(iconView);
        nativeAdView.setAdvertiserView(advertiserView);

        // Headline
        if (nativeAd.getHeadline() != null) {
            headlineView.setText(nativeAd.getHeadline());
        } else {
            headlineView.setText("Featured Music");
        }

        // Body
        if (nativeAd.getBody() != null) {
            bodyView.setText(nativeAd.getBody());
            bodyView.setVisibility(View.VISIBLE);
        } else if (nativeAd.getAdvertiser() != null) {
            bodyView.setText(nativeAd.getAdvertiser());
            bodyView.setVisibility(View.VISIBLE);
        } else {
            bodyView.setText("Enjoy personalized music recommendations");
            bodyView.setVisibility(View.VISIBLE);
        }

        // Icon (with fallback to app logo so constraint layout never breaks)
        if (nativeAd.getIcon() != null && nativeAd.getIcon().getDrawable() != null) {
            iconView.setImageDrawable(nativeAd.getIcon().getDrawable());
        } else {
            iconView.setImageResource(R.drawable.logo);
        }
        iconView.setVisibility(View.VISIBLE);

        // Call to action button
        if (nativeAd.getCallToAction() != null) {
            ctaView.setText(nativeAd.getCallToAction());
        } else {
            ctaView.setText("Install");
        }
        ctaView.setVisibility(View.VISIBLE);

        // Advertiser
        if (nativeAd.getAdvertiser() != null) {
            advertiserView.setText(nativeAd.getAdvertiser());
            advertiserView.setVisibility(View.VISIBLE);
        } else {
            advertiserView.setVisibility(View.GONE);
        }

        nativeAdView.setNativeAd(nativeAd);

        adContainer.removeAllViews();
        adContainer.addView(nativeAdView);
        adContainer.setVisibility(View.VISIBLE);
    }

    /**
     * Clean up references when container is destroyed.
     */
    public void destroyNativeAd(ViewGroup container) {
        if (container == null) {
            return;
        }
        Object tag = container.getTag();
        if (tag instanceof NativeAd) {
            ((NativeAd) tag).destroy();
            container.setTag(null);
        } else if (tag instanceof AdView) {
            ((AdView) tag).destroy();
            container.setTag(null);
        }
    }

    public void destroyNativeAd() {
        // Compatibility no-op
    }

    // ==========================================
    // REWARDED ADS
    // ==========================================

    /**
     * Preloads a Rewarded Ad in background if enabled by Remote Config.
     */
    public void loadRewardedAd(Context context) {
        if (context == null) {
            return;
        }
        if (!RemoteConfigManager.getInstance().isRewardedAdEnabled()) {
            Log.d(TAG, "Rewarded Ad disabled by Remote Config.");
            return;
        }

        if (rewardedAd != null || isRewardedLoading) {
            return;
        }

        isRewardedLoading = true;
        try {
            AdRequest adRequest = new AdRequest.Builder().build();
            String adUnitId = RemoteConfigManager.getInstance().getRewardedAdUnitId(context);

            RewardedAd.load(
                    context.getApplicationContext(),
                    adUnitId,
                    adRequest,
                    new RewardedAdLoadCallback() {
                        @Override
                        public void onAdLoaded(@NonNull RewardedAd ad) {
                            Log.d(TAG, "Rewarded Ad loaded successfully.");
                            rewardedAd = ad;
                            isRewardedLoading = false;
                            notifyPendingRewardedLoad();
                        }

                        @Override
                        public void onAdFailedToLoad(@NonNull LoadAdError loadAdError) {
                            Log.e(TAG, "Failed to load Rewarded Ad: " + loadAdError.getMessage());
                            rewardedAd = null;
                            isRewardedLoading = false;
                            notifyPendingRewardedLoad();
                        }
                    }
            );
        } catch (Throwable t) {
            Log.e(TAG, "Exception loading Rewarded Ad: " + t.getMessage());
            rewardedAd = null;
            isRewardedLoading = false;
            notifyPendingRewardedLoad();
        }
    }

    private void notifyPendingRewardedLoad() {
        List<Runnable> callbacks;
        synchronized (pendingRewardedLoadCallbacks) {
            if (pendingRewardedLoadCallbacks.isEmpty()) {
                return;
            }
            callbacks = new ArrayList<>(pendingRewardedLoadCallbacks);
            pendingRewardedLoadCallbacks.clear();
        }
        for (Runnable callback : callbacks) {
            callback.run();
        }
    }

    private void addPendingRewardedLoadCallback(Runnable callback) {
        synchronized (pendingRewardedLoadCallbacks) {
            pendingRewardedLoadCallbacks.add(callback);
        }
    }

    private void removePendingRewardedLoadCallback(Runnable callback) {
        synchronized (pendingRewardedLoadCallbacks) {
            pendingRewardedLoadCallbacks.remove(callback);
        }
    }

    /**
     * Handles manual song selection from lists (All Songs, Search, Folder Songs, Favorites).
     * Allows N free manual selections (from Remote Config `rewarded_song_select_count`),
     * then shows a Rewarded Ad on the next manual selection. Set to -1 in Remote Config to disable.
     */
    public void onManualSongSelected(final Activity activity, final Runnable onProceedToPlay) {
        if (activity == null || onProceedToPlay == null) {
            return;
        }
        RemoteConfigManager rc = RemoteConfigManager.getInstance();
        int freeLimit = rc.getRewardedSongSelectCount();
        if (!rc.isRewardedAdEnabled() || freeLimit < 0) {
            onProceedToPlay.run();
            return;
        }
        if (manualSongSelectCount < freeLimit) {
            manualSongSelectCount++;
            Log.d(TAG, "Manual song select #" + manualSongSelectCount + " (ad triggers after " + freeLimit + ")");
            onProceedToPlay.run();
            return;
        }

        showRewardedAd(activity, true, new Runnable() {
            @Override
            public void run() {
                manualSongSelectCount = 0;
                onProceedToPlay.run();
            }
        });
    }

    /**
     * Checks Remote Config count (`rewarded_shuffle_count` or `rewarded_repeat_count`) before
     * activating Shuffle/Repeat mode. Runs `onActivateDirectly` if free or disabled,
     * otherwise runs `onAskForRewardAd` so the UI can prompt the user to watch a Rewarded Ad.
     */
    public void onModeUnlockRequested(
            boolean isShuffleMode,
            @NonNull Runnable onAskForRewardAd,
            @NonNull Runnable onActivateDirectly) {
        RemoteConfigManager rc = RemoteConfigManager.getInstance();
        int freeLimit = isShuffleMode ? rc.getRewardedShuffleCount() : rc.getRewardedRepeatCount();
        if (!rc.isRewardedAdEnabled() || freeLimit < 0) {
            onActivateDirectly.run();
            return;
        }

        int currentCount = isShuffleMode ? shuffleUnlockCount : repeatUnlockCount;
        if (currentCount < freeLimit) {
            if (isShuffleMode) {
                shuffleUnlockCount++;
            } else {
                repeatUnlockCount++;
            }
            Log.d(TAG, (isShuffleMode ? "Shuffle" : "Repeat") + " free activation #" + (currentCount + 1) + " of " + freeLimit);
            onActivateDirectly.run();
            return;
        }

        onAskForRewardAd.run();
    }

    /**
     * Resets the free-click counter for Shuffle or Repeat after a Rewarded Ad completes.
     */
    public void resetModeUnlockCount(boolean isShuffleMode) {
        if (isShuffleMode) {
            shuffleUnlockCount = 0;
        } else {
            repeatUnlockCount = 0;
        }
    }

    /**
     * Shows the preloaded Rewarded Ad if available and enabled.
     * Requires watching an ad when Rewarded Ads are enabled (used by Repeat/Shuffle unlock).
     */
    public void showRewardedAd(final Activity activity, final Runnable onRewardGranted) {
        showRewardedAd(activity, false, onRewardGranted);
    }

    /**
     * Shows the preloaded Rewarded Ad if available and enabled.
     * If not yet loaded, displays a Shimmer loading dialog while waiting for the ad.
     *
     * @param allowOfflineFallback if true, grants the action when offline/timed out;
     *                             if false, requires watching an ad when rewarded ads are enabled.
     */
    public void showRewardedAd(
            final Activity activity,
            final boolean allowOfflineFallback,
            final Runnable onRewardGranted) {
        if (!RemoteConfigManager.getInstance().isRewardedAdEnabled()) {
            Log.d(TAG, "Rewarded Ad is disabled by Remote Config.");
            if (onRewardGranted != null) {
                onRewardGranted.run();
            }
            return;
        }

        if (activity == null || activity.isFinishing() || activity.isDestroyed()) {
            if (allowOfflineFallback && onRewardGranted != null) {
                onRewardGranted.run();
            }
            return;
        }

        if (rewardedAd != null) {
            presentRewardedAd(activity, allowOfflineFallback, onRewardGranted);
            return;
        }

        // Show Shimmer Ad Loading Dialog while fetching the Rewarded Ad
        final Dialog loadingDialog = createShimmerAdLoadingDialog(activity);
        final boolean[] completed = {false};
        final boolean[] cancelled = {false};
        final Runnable[] loadCallbackHolder = new Runnable[1];

        final Runnable timeoutRunnable = new Runnable() {
            @Override
            public void run() {
                if (completed[0] || cancelled[0]) {
                    return;
                }
                completed[0] = true;
                removePendingRewardedLoadCallback(loadCallbackHolder[0]);
                dismissDialogSafely(activity, loadingDialog);
                Log.d(TAG, "Rewarded Ad load timed out. allowOfflineFallback=" + allowOfflineFallback);
                handleUnavailableRewardedAd(activity, allowOfflineFallback, onRewardGranted);
            }
        };

        loadingDialog.setOnCancelListener(new DialogInterface.OnCancelListener() {
            @Override
            public void onCancel(DialogInterface dialog) {
                cancelled[0] = true;
                removePendingRewardedLoadCallback(loadCallbackHolder[0]);
                mainHandler.removeCallbacks(timeoutRunnable);
                Log.d(TAG, "User cancelled Rewarded Ad loading.");
            }
        });

        loadCallbackHolder[0] = new Runnable() {
            @Override
            public void run() {
                if (completed[0] || cancelled[0]) {
                    return;
                }
                completed[0] = true;
                mainHandler.removeCallbacks(timeoutRunnable);
                dismissDialogSafely(activity, loadingDialog);

                if (activity.isFinishing() || activity.isDestroyed()) {
                    return;
                }

                if (rewardedAd != null) {
                    presentRewardedAd(activity, allowOfflineFallback, onRewardGranted);
                } else {
                    Log.d(TAG, "Rewarded Ad unavailable after load attempt. allowOfflineFallback=" + allowOfflineFallback);
                    handleUnavailableRewardedAd(activity, allowOfflineFallback, onRewardGranted);
                }
            }
        };

        addPendingRewardedLoadCallback(loadCallbackHolder[0]);

        try {
            loadingDialog.show();
        } catch (Exception ignored) {}

        loadRewardedAd(activity);
        mainHandler.postDelayed(timeoutRunnable, REWARDED_AD_LOAD_TIMEOUT_MS);
    }

    private void handleUnavailableRewardedAd(Activity activity, boolean allowOfflineFallback, Runnable onRewardGranted) {
        if (allowOfflineFallback) {
            if (onRewardGranted != null) {
                onRewardGranted.run();
            }
        } else if (activity != null && !activity.isFinishing() && !activity.isDestroyed()) {
            Toast.makeText(activity, "Rewarded ad unavailable. Please check your connection and try again.", Toast.LENGTH_SHORT).show();
        }
    }

    private Dialog createShimmerAdLoadingDialog(Activity activity) {
        Dialog dialog = new Dialog(activity);
        dialog.requestWindowFeature(Window.FEATURE_NO_TITLE);
        dialog.setContentView(R.layout.dialog_ad_loading_shimmer);
        dialog.setCancelable(true);
        dialog.setCanceledOnTouchOutside(false);
        Window window = dialog.getWindow();
        if (window != null) {
            window.setBackgroundDrawable(new ColorDrawable(Color.TRANSPARENT));
            int width = (int) (activity.getResources().getDisplayMetrics().widthPixels * 0.88f);
            window.setLayout(width, ViewGroup.LayoutParams.WRAP_CONTENT);
        }
        return dialog;
    }

    private void dismissDialogSafely(Activity activity, Dialog dialog) {
        try {
            if (dialog != null && dialog.isShowing() && !activity.isFinishing() && !activity.isDestroyed()) {
                dialog.dismiss();
            }
        } catch (Exception ignored) {}
    }

    private void presentRewardedAd(final Activity activity, final boolean allowOfflineFallback, final Runnable onRewardGranted) {
        if (rewardedAd == null || activity == null || activity.isFinishing() || activity.isDestroyed()) {
            handleUnavailableRewardedAd(activity, allowOfflineFallback, onRewardGranted);
            return;
        }

        final boolean[] rewardEarned = {false};
        final MusicService musicService = MusicService.getInstance();
        final boolean wasPlaying = musicService != null && musicService.isPlaying();
        if (wasPlaying) {
            musicService.pauseSong();
        }

        rewardedAd.setFullScreenContentCallback(new FullScreenContentCallback() {
            @Override
            public void onAdDismissedFullScreenContent() {
                Log.d(TAG, "Rewarded Ad dismissed. rewardEarned=" + rewardEarned[0]);
                rewardedAd = null;
                loadRewardedAd(activity);

                if (wasPlaying && musicService != null && !musicService.isPlaying()) {
                    musicService.resumeSong();
                }

                if (rewardEarned[0]) {
                    if (onRewardGranted != null) {
                        onRewardGranted.run();
                    }
                } else if (!activity.isFinishing() && !activity.isDestroyed()) {
                    Toast.makeText(activity, "Watch the full ad to unlock this feature", Toast.LENGTH_SHORT).show();
                }
            }

            @Override
            public void onAdFailedToShowFullScreenContent(@NonNull AdError adError) {
                Log.e(TAG, "Failed to show Rewarded Ad: " + adError.getMessage());
                rewardedAd = null;
                loadRewardedAd(activity);

                if (wasPlaying && musicService != null && !musicService.isPlaying()) {
                    musicService.resumeSong();
                }
                handleUnavailableRewardedAd(activity, allowOfflineFallback, onRewardGranted);
            }

            @Override
            public void onAdShowedFullScreenContent() {
                Log.d(TAG, "Rewarded Ad displayed.");
                rewardedAd = null;
            }
        });

        try {
            rewardedAd.show(activity, new OnUserEarnedRewardListener() {
                @Override
                public void onUserEarnedReward(@NonNull RewardItem rewardItem) {
                    Log.d(TAG, "User earned reward: " + rewardItem.getAmount() + " " + rewardItem.getType());
                    rewardEarned[0] = true;
                }
            });
        } catch (Throwable t) {
            Log.e(TAG, "Exception showing Rewarded Ad: " + t.getMessage());
            rewardedAd = null;
            if (wasPlaying && musicService != null && !musicService.isPlaying()) {
                musicService.resumeSong();
            }
            handleUnavailableRewardedAd(activity, allowOfflineFallback, onRewardGranted);
        }
    }
}
