package com.zorvexa.imusic.ads;

import android.app.Activity;
import android.content.Context;
import android.util.Log;
import android.view.LayoutInflater;
import android.view.View;
import android.view.ViewGroup;
import android.widget.Button;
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

/**
 * Singleton helper to manage Google AdMob Interstitial Ads and Small Native Ads,
 * with dynamic control powered by Firebase Remote Config.
 */
public class AdManager {

    private static final String TAG = "AdManager";
    private static AdManager instance;

    private InterstitialAd interstitialAd;
    private boolean isInterstitialLoading = false;
    private int songClickCount = 0;

    private RewardedAd rewardedAd;
    private boolean isRewardedLoading = false;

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

        if (interstitialAd != null && activity != null && !activity.isFinishing()) {
            final boolean[] callbackInvoked = {false};
            final Runnable safeCallback = new Runnable() {
                @Override
                public void run() {
                    if (!callbackInvoked[0]) {
                        callbackInvoked[0] = true;
                        if (onDismissOrFailed != null) {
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

            interstitialAd.show(activity);
        } else {
            Log.d(TAG, "Interstitial Ad not ready, proceeding immediately.");
            if (activity != null) {
                loadInterstitialAd(activity);
            }
            if (onDismissOrFailed != null) {
                onDismissOrFailed.run();
            }
        }
    }

    // ==========================================
    // SMALL NATIVE ADS
    // ==========================================

    /**
     * Loads a Small Native Ad and renders it into the specified container ViewGroup.
     * Displays a placeholder card immediately while fetching over network.
     */
    public void loadSmallNativeAd(final Activity activity, final ViewGroup adContainer) {
        if (activity == null || adContainer == null) {
            return;
        }

        if (!RemoteConfigManager.getInstance().isNativeAdEnabled()) {
            Log.d(TAG, "Native Ad is disabled by Remote Config.");
            adContainer.setVisibility(View.GONE);
            return;
        }

        // Show container and display placeholder immediately
        adContainer.setVisibility(View.VISIBLE);
        if (adContainer.getChildCount() == 0) {
            View placeholder = LayoutInflater.from(activity).inflate(R.layout.layout_small_native_ad_placeholder, adContainer, false);
            adContainer.addView(placeholder);
        }

        String adUnitId = RemoteConfigManager.getInstance().getNativeAdUnitId(activity);

        AdLoader adLoader = new AdLoader.Builder(activity, adUnitId)
                .forNativeAd(new NativeAd.OnNativeAdLoadedListener() {
                    @Override
                    public void onNativeAdLoaded(@NonNull NativeAd nativeAd) {
                        if (activity.isFinishing() || activity.isDestroyed()) {
                            nativeAd.destroy();
                            return;
                        }

                        // Destroy previous ad if attached to this container
                        if (adContainer.getTag() instanceof NativeAd) {
                            ((NativeAd) adContainer.getTag()).destroy();
                        }
                        adContainer.setTag(nativeAd);

                        populateSmallNativeAdView(activity, nativeAd, adContainer);
                    }
                })
                .withAdListener(new AdListener() {
                    @Override
                    public void onAdFailedToLoad(@NonNull LoadAdError adError) {
                        Log.w(TAG, "Small Native Ad failed to load: code=" + adError.getCode() + ", message=" + adError.getMessage());
                        // Only hide container if no ad was previously loaded
                        if (!(adContainer.getTag() instanceof NativeAd)) {
                            adContainer.setVisibility(View.GONE);
                        }
                    }
                })
                .withNativeAdOptions(new NativeAdOptions.Builder().build())
                .build();

        adLoader.loadAd(new AdRequest.Builder().build());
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
        if (container != null && container.getTag() instanceof NativeAd) {
            ((NativeAd) container.getTag()).destroy();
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
                    }

                    @Override
                    public void onAdFailedToLoad(@NonNull LoadAdError loadAdError) {
                        Log.e(TAG, "Failed to load Rewarded Ad: " + loadAdError.getMessage());
                        rewardedAd = null;
                        isRewardedLoading = false;
                    }
                }
        );
    }

    /**
     * Shows the preloaded Rewarded Ad if available and enabled.
     * Grants the reward action when the user completes watching the ad,
     * or proceeds immediately if Rewarded Ads are disabled or not yet loaded (offline fallback).
     */
    public void showRewardedAd(final Activity activity, final Runnable onRewardGranted) {
        if (!RemoteConfigManager.getInstance().isRewardedAdEnabled()) {
            Log.d(TAG, "Rewarded Ad is disabled by Remote Config.");
            if (onRewardGranted != null) {
                onRewardGranted.run();
            }
            return;
        }

        if (rewardedAd != null && activity != null && !activity.isFinishing()) {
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
                    } else {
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
                    if (onRewardGranted != null) {
                        onRewardGranted.run();
                    }
                }

                @Override
                public void onAdShowedFullScreenContent() {
                    Log.d(TAG, "Rewarded Ad displayed.");
                    rewardedAd = null;
                }
            });

            rewardedAd.show(activity, new OnUserEarnedRewardListener() {
                @Override
                public void onUserEarnedReward(@NonNull RewardItem rewardItem) {
                    Log.d(TAG, "User earned reward: " + rewardItem.getAmount() + " " + rewardItem.getType());
                    rewardEarned[0] = true;
                }
            });
        } else {
            Log.d(TAG, "Rewarded Ad not ready, proceeding immediately.");
            if (activity != null) {
                loadRewardedAd(activity);
            }
            if (onRewardGranted != null) {
                onRewardGranted.run();
            }
        }
    }
}
