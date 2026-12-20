package com.zorvexa.imusic;

import android.app.Application;

import com.zorvexa.imusic.ads.AppOpenManager;
import com.zorvexa.imusic.manager.RemoteConfigManager;
import com.google.android.gms.ads.MobileAds;
import com.google.android.gms.ads.initialization.InitializationStatus;
import com.google.android.gms.ads.initialization.OnInitializationCompleteListener;
import com.google.firebase.FirebaseApp;

public class IMusicApplication extends Application {

    private static AppOpenManager appOpenManager;
    private static RemoteConfigManager remoteConfigManager;

    @Override
    public void onCreate() {
        super.onCreate();

        // Initialize Firebase if not already initialized
        FirebaseApp.initializeApp(this);

        // Initialize Firebase Remote Config and fetch latest settings
        remoteConfigManager = RemoteConfigManager.getInstance();
        remoteConfigManager.fetchAndActivate(null);

        // Initialize Google Mobile Ads SDK
        try {
            MobileAds.initialize(this, new OnInitializationCompleteListener() {
                @Override
                public void onInitializationComplete(InitializationStatus initializationStatus) {
                    // Preload an App Open Ad if enabled in Remote Config
                    if (appOpenManager != null && remoteConfigManager.isAppOpenAdEnabled()) {
                        appOpenManager.fetchAd();
                    }
                }
            });
        } catch (Throwable ignored) {}

        // Initialize App Open Ad Manager
        appOpenManager = new AppOpenManager(this);
    }

    public static AppOpenManager getAppOpenManager() {
        return appOpenManager;
    }

    public static RemoteConfigManager getRemoteConfigManager() {
        return remoteConfigManager;
    }
}
