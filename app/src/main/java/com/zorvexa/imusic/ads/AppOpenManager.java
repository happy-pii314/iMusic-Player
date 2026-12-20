package com.zorvexa.imusic.ads;

import android.app.Activity;
import android.app.Application;
import android.os.Bundle;
import android.util.Log;

import androidx.annotation.NonNull;
import androidx.annotation.Nullable;
import androidx.lifecycle.DefaultLifecycleObserver;
import androidx.lifecycle.LifecycleOwner;
import androidx.lifecycle.ProcessLifecycleOwner;

import com.zorvexa.imusic.R;
import com.zorvexa.imusic.activity.SplashActivity;
import com.zorvexa.imusic.manager.RemoteConfigManager;
import com.google.android.gms.ads.AdError;
import com.google.android.gms.ads.AdRequest;
import com.google.android.gms.ads.FullScreenContentCallback;
import com.google.android.gms.ads.LoadAdError;
import com.google.android.gms.ads.appopen.AppOpenAd;

import java.util.Date;

/**
 * Manages Google AdMob App Open Ads throughout the application lifecycle,
 * dynamically respecting Firebase Remote Config parameters.
 */
public class AppOpenManager implements Application.ActivityLifecycleCallbacks, DefaultLifecycleObserver {

    private static final String TAG = "AppOpenManager";
    private final Application myApplication;
    private AppOpenAd appOpenAd = null;
    private boolean isLoadingAd = false;
    private boolean isShowingAd = false;
    private long loadTime = 0;
    private Activity currentActivity;

    public interface OnShowAdCompleteListener {
        void onShowAdComplete();
    }

    public AppOpenManager(Application application) {
        this.myApplication = application;
        this.myApplication.registerActivityLifecycleCallbacks(this);
        ProcessLifecycleOwner.get().getLifecycle().addObserver(this);
    }

    /**
     * Request an App Open Ad if not already cached or loading.
     */
    public void fetchAd() {
        fetchAd(null);
    }

    public void fetchAd(@Nullable Runnable onAdLoadedCallback) {
        if (!RemoteConfigManager.getInstance().isAppOpenAdEnabled()) {
            Log.d(TAG, "App Open Ad is disabled by Remote Config.");
            if (onAdLoadedCallback != null) {
                onAdLoadedCallback.run();
            }
            return;
        }

        if (isAdAvailable()) {
            if (onAdLoadedCallback != null) {
                onAdLoadedCallback.run();
            }
            return;
        }

        if (isLoadingAd) {
            return;
        }

        isLoadingAd = true;
        AdRequest request = new AdRequest.Builder().build();
        String adUnitId = RemoteConfigManager.getInstance().getAppOpenAdUnitId(myApplication);

        try {
            AppOpenAd.load(
                    myApplication,
                    adUnitId,
                    request,
                    new AppOpenAd.AppOpenAdLoadCallback() {
                        @Override
                        public void onAdLoaded(@NonNull AppOpenAd ad) {
                            Log.d(TAG, "App Open Ad loaded successfully.");
                            appOpenAd = ad;
                            isLoadingAd = false;
                            loadTime = (new Date()).getTime();
                            if (onAdLoadedCallback != null) {
                                onAdLoadedCallback.run();
                            }
                        }

                        @Override
                        public void onAdFailedToLoad(@NonNull LoadAdError loadAdError) {
                            Log.e(TAG, "Failed to load App Open Ad: " + loadAdError.getMessage());
                            isLoadingAd = false;
                            appOpenAd = null;
                        }
                    }
            );
        } catch (Throwable t) {
            Log.e(TAG, "Exception loading App Open Ad: " + t.getMessage());
            isLoadingAd = false;
            appOpenAd = null;
        }
    }

    /**
     * AdMob App Open Ads expire after 4 hours.
     */
    private boolean wasLoadTimeLessThanNHoursAgo(long numHours) {
        long dateDifference = (new Date()).getTime() - this.loadTime;
        long numMilliSecondsPerHour = 3600000;
        return (dateDifference < (numMilliSecondsPerHour * numHours));
    }

    /**
     * Check if ad was loaded and is not expired.
     */
    public boolean isAdAvailable() {
        return appOpenAd != null && wasLoadTimeLessThanNHoursAgo(4);
    }

    /**
     * Show the App Open Ad if available and enabled by Remote Config.
     */
    public void showAdIfAvailable(
            @NonNull final Activity activity,
            @NonNull final OnShowAdCompleteListener onShowAdCompleteListener) {

        if (!RemoteConfigManager.getInstance().isAppOpenAdEnabled()) {
            Log.d(TAG, "App Open Ad is disabled by Remote Config, skipping.");
            onShowAdCompleteListener.onShowAdComplete();
            return;
        }

        if (isShowingAd) {
            Log.d(TAG, "Ad is already showing.");
            return;
        }

        if (!isAdAvailable() || activity == null || activity.isFinishing() || activity.isDestroyed()) {
            Log.d(TAG, "Ad not available or activity invalid, invoking completion listener.");
            onShowAdCompleteListener.onShowAdComplete();
            if (activity != null) {
                fetchAd();
            }
            return;
        }

        appOpenAd.setFullScreenContentCallback(
                new FullScreenContentCallback() {
                    @Override
                    public void onAdDismissedFullScreenContent() {
                        Log.d(TAG, "App Open Ad dismissed.");
                        appOpenAd = null;
                        isShowingAd = false;
                        onShowAdCompleteListener.onShowAdComplete();
                        fetchAd();
                    }

                    @Override
                    public void onAdFailedToShowFullScreenContent(@NonNull AdError adError) {
                        Log.e(TAG, "Failed to show App Open Ad: " + adError.getMessage());
                        appOpenAd = null;
                        isShowingAd = false;
                        onShowAdCompleteListener.onShowAdComplete();
                        fetchAd();
                    }

                    @Override
                    public void onAdShowedFullScreenContent() {
                        Log.d(TAG, "App Open Ad showing.");
                        isShowingAd = true;
                    }
                }
        );

        try {
            isShowingAd = true;
            appOpenAd.show(activity);
        } catch (Throwable t) {
            Log.e(TAG, "Exception showing App Open Ad: " + t.getMessage());
            appOpenAd = null;
            isShowingAd = false;
            onShowAdCompleteListener.onShowAdComplete();
        }
    }

    // Lifecycle observer method: triggers when app returns to foreground from background
    @Override
    public void onStart(@NonNull LifecycleOwner owner) {
        if (currentActivity != null
                && !currentActivity.isFinishing()
                && !currentActivity.isDestroyed()
                && !(currentActivity instanceof SplashActivity)) {
            if (RemoteConfigManager.getInstance().isAppOpenAdEnabled()) {
                showAdIfAvailable(currentActivity, new OnShowAdCompleteListener() {
                    @Override
                    public void onShowAdComplete() {
                        // Ad completed
                    }
                });
            }
        }
    }

    // ActivityLifecycleCallbacks
    @Override
    public void onActivityCreated(@NonNull Activity activity, @Nullable Bundle savedInstanceState) {}

    @Override
    public void onActivityStarted(@NonNull Activity activity) {
        if (!isShowingAd && !isAdSdkActivity(activity)) {
            currentActivity = activity;
        }
    }

    @Override
    public void onActivityResumed(@NonNull Activity activity) {
        if (!isShowingAd && !isAdSdkActivity(activity)) {
            currentActivity = activity;
        }
    }

    private boolean isAdSdkActivity(Activity activity) {
        return activity != null && activity.getClass().getName().startsWith("com.google.android.gms.ads");
    }

    @Override
    public void onActivityPaused(@NonNull Activity activity) {}

    @Override
    public void onActivityStopped(@NonNull Activity activity) {}

    @Override
    public void onActivitySaveInstanceState(@NonNull Activity activity, @NonNull Bundle outState) {}

    @Override
    public void onActivityDestroyed(@NonNull Activity activity) {
        if (currentActivity == activity) {
            currentActivity = null;
        }
    }
}
