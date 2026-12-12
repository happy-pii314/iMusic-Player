package com.zorvexa.imusic.activity;

import android.content.Intent;
import android.os.Bundle;
import android.os.Handler;
import android.os.Looper;
import android.util.Log;

import androidx.appcompat.app.AppCompatActivity;

import com.zorvexa.imusic.IMusicApplication;
import com.zorvexa.imusic.R;
import com.zorvexa.imusic.ads.AdManager;
import com.zorvexa.imusic.ads.AppOpenManager;
import com.zorvexa.imusic.manager.RemoteConfigManager;
import com.zorvexa.imusic.onboarding.OnboardingActivity;
import com.zorvexa.imusic.onboarding.OnboardingManager;

/**
 * Splash screen displayed for the configured duration (default: 2 seconds) upon application launch.
 * Handles Firebase Remote Config refresh, App Open Ad display, and transitions into MainActivity.
 */
public class SplashActivity extends AppCompatActivity {

    private static final String TAG = "SplashActivity";

    private final Handler handler = new Handler(Looper.getMainLooper());
    private boolean hasNavigated = false;
    private long startTime;

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        setContentView(R.layout.activity_splash);

        startTime = System.currentTimeMillis();
        long splashDuration = RemoteConfigManager.getInstance().getSplashDurationMs();

        // Refresh Remote Config during splash screen
        RemoteConfigManager.getInstance().fetchAndActivate(new RemoteConfigManager.OnConfigFetchListener() {
            @Override
            public void onComplete(boolean success) {
                // If App Open Ad is enabled, ensure ad fetch is triggered
                if (RemoteConfigManager.getInstance().isAppOpenAdEnabled() && IMusicApplication.getAppOpenManager() != null) {
                    IMusicApplication.getAppOpenManager().fetchAd();
                }
            }
        });

        // Preload App Open Ad and Interstitial Ad
        if (IMusicApplication.getAppOpenManager() != null && RemoteConfigManager.getInstance().isAppOpenAdEnabled()) {
            IMusicApplication.getAppOpenManager().fetchAd();
        }
        if (RemoteConfigManager.getInstance().isInterstitialAdEnabled()) {
            AdManager.getInstance().loadInterstitialAd(this);
        }
        if (RemoteConfigManager.getInstance().isRewardedAdEnabled()) {
            AdManager.getInstance().loadRewardedAd(this);
        }

        // Wait for splash duration before showing App Open Ad and navigating
        handler.postDelayed(new Runnable() {
            @Override
            public void run() {
                proceedAfterSplash();
            }
        }, splashDuration);
    }

    /**
     * Called when the splash timer has elapsed.
     */
    private void proceedAfterSplash() {
        if (isFinishing() || isDestroyed() || hasNavigated) {
            return;
        }

        AppOpenManager appOpenManager = IMusicApplication.getAppOpenManager();
        boolean isOpenAdEnabled = RemoteConfigManager.getInstance().isAppOpenAdEnabled();

        if (isOpenAdEnabled && appOpenManager != null && appOpenManager.isAdAvailable()) {
            Log.d(TAG, "App Open Ad is ready, showing ad...");
            appOpenManager.showAdIfAvailable(this, new AppOpenManager.OnShowAdCompleteListener() {
                @Override
                public void onShowAdComplete() {
                    navigateNext();
                }
            });
        } else {
            Log.d(TAG, "No App Open Ad ready or disabled, navigating to main screen.");
            navigateNext();
        }
    }

    /**
     * Determines whether to show Onboarding or proceed straight to MainActivity.
     */
    private void navigateNext() {
        Intent launchIntent = getIntent();
        boolean isExternalAudio = launchIntent != null && Intent.ACTION_VIEW.equals(launchIntent.getAction());
        boolean shouldShow = !isExternalAudio && OnboardingManager.getInstance().shouldShowOnboarding(this);

        Log.i(TAG, "navigateNext: isExternalAudio=" + isExternalAudio
                + ", shouldShowOnboarding=" + shouldShow
                + ", isCompleted=" + OnboardingManager.getInstance().isOnboardingCompleted(this)
                + ", rcEnabled=" + RemoteConfigManager.getInstance().isOnboardingEnabled()
                + ", rcCount=" + RemoteConfigManager.getInstance().getOnboardingScreensCount());

        if (shouldShow) {
            navigateToOnboarding();
        } else {
            navigateToMainActivity();
        }
    }

    /**
     * Launches OnboardingActivity and closes SplashActivity.
     */
    private void navigateToOnboarding() {
        if (hasNavigated || isFinishing() || isDestroyed()) {
            return;
        }
        hasNavigated = true;

        Intent onboardingIntent = new Intent(SplashActivity.this, OnboardingActivity.class);
        forwardIntentData(onboardingIntent);
        startActivity(onboardingIntent);
        finish();
    }

    /**
     * Launches MainActivity and closes SplashActivity.
     */
    private void navigateToMainActivity() {
        if (hasNavigated || isFinishing() || isDestroyed()) {
            return;
        }
        hasNavigated = true;

        Intent mainIntent = new Intent(SplashActivity.this, MainActivity.class);
        forwardIntentData(mainIntent);
        startActivity(mainIntent);
        finish();
    }

    private void forwardIntentData(Intent targetIntent) {
        Intent launchIntent = getIntent();
        if (launchIntent != null) {
            if (launchIntent.getAction() != null) {
                targetIntent.setAction(launchIntent.getAction());
            }
            if (launchIntent.getData() != null) {
                targetIntent.setData(launchIntent.getData());
            }
            if (launchIntent.getType() != null) {
                targetIntent.setType(launchIntent.getType());
            }
            targetIntent.addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION);
        }
    }

    @Override
    protected void onDestroy() {
        super.onDestroy();
        handler.removeCallbacksAndMessages(null);
    }
}
