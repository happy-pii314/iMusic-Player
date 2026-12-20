package com.zorvexa.imusic.manager;

import android.content.Context;
import android.text.TextUtils;
import android.util.Log;

import androidx.annotation.NonNull;

import com.zorvexa.imusic.BuildConfig;
import com.zorvexa.imusic.R;
import com.google.android.gms.tasks.OnCompleteListener;
import com.google.android.gms.tasks.Task;
import com.google.firebase.remoteconfig.FirebaseRemoteConfig;
import com.google.firebase.remoteconfig.FirebaseRemoteConfigSettings;

import org.json.JSONArray;
import org.json.JSONObject;

/**
 * Manages Firebase Remote Config through 1 single master JSON parameter ("app_config").
 * All application configurations (Splash, Ads, Onboarding) are controlled from this single parameter.
 */
public class RemoteConfigManager {

    private static final String TAG = "RemoteConfigManager";
    private static RemoteConfigManager instance;

    // The single master JSON parameter in Firebase Remote Config
    public static final String KEY_APP_CONFIG = "app_config";

    // Legacy individual keys (maintained for backwards compatibility / XML defaults)
    public static final String KEY_SPLASH_DURATION = "splash_duration_ms";
    public static final String KEY_ADMOB_APP_ID = "admob_app_id";
    public static final String KEY_APP_OPEN_ENABLED = "is_app_open_ad_enabled";
    public static final String KEY_BANNER_ENABLED = "is_banner_ad_enabled";
    public static final String KEY_NATIVE_ENABLED = "is_native_ad_enabled";
    public static final String KEY_INTERSTITIAL_ENABLED = "is_interstitial_ad_enabled";
    public static final String KEY_REWARDED_ENABLED = "is_rewarded_ad_enabled";
    public static final String KEY_APP_OPEN_UNIT_ID = "app_open_ad_unit_id";
    public static final String KEY_BANNER_UNIT_ID = "banner_ad_unit_id";
    public static final String KEY_NATIVE_UNIT_ID = "native_ad_unit_id";
    public static final String KEY_INTERSTITIAL_UNIT_ID = "interstitial_ad_unit_id";
    public static final String KEY_REWARDED_UNIT_ID = "rewarded_ad_unit_id";
    public static final String KEY_INTERSTITIAL_INTERVAL = "interstitial_ad_interval_clicks";
    public static final String KEY_REWARDED_SONG_SELECT_COUNT = "rewarded_song_select_count";
    public static final String KEY_REWARDED_SHUFFLE_COUNT = "rewarded_shuffle_count";
    public static final String KEY_REWARDED_REPEAT_COUNT = "rewarded_repeat_count";
    public static final String KEY_ONBOARDING_ENABLED = "is_onboarding_enabled";
    public static final String KEY_ONBOARDING_COUNT = "onboarding_screens_count";
    public static final String KEY_ONBOARDING_ORDER = "onboarding_screens_order";
    public static final String KEY_ONBOARDING_CONFIG_JSON = "onboarding_config_json";
    public static final String KEY_ONBOARDING_FORCE_SHOW = "onboarding_force_show";

    private final FirebaseRemoteConfig remoteConfig;

    // Parsed in-memory values from the single JSON parameter
    private long splashDurationMs = 2000L;
    private boolean isAppOpenAdEnabled = true;
    private boolean isBannerAdEnabled = true;
    private boolean isNativeAdEnabled = false;
    private boolean isInterstitialAdEnabled = true;
    private boolean isRewardedAdEnabled = true;
    private String admobAppId = "";
    private String appOpenAdUnitId = "";
    private String bannerAdUnitId = "";
    private String nativeAdUnitId = "";
    private String interstitialAdUnitId = "";
    private String rewardedAdUnitId = "";
    private int interstitialIntervalClicks = 1;
    private int rewardedSongSelectCount = 3;
    private int rewardedShuffleCount = 0;
    private int rewardedRepeatCount = 0;
    private boolean isOnboardingEnabled = true;
    private int onboardingScreensCount = 3;
    private String onboardingScreensOrder = "s1,s2,s3";
    private boolean isOnboardingForceShow = false;

    public static final String DEFAULT_APP_CONFIG_JSON = "{\n" +
            "  \"splash\": {\n" +
            "    \"duration_ms\": 2000\n" +
            "  },\n" +
            "  \"ads\": {\n" +
            "    \"app_id\": \"ca-app-pub-7819260441857076~1696847436\",\n" +
            "    \"app_open_enabled\": true,\n" +
            "    \"app_open_unit_id\": \"ca-app-pub-7819260441857076/2107959328\",\n" +
            "    \"banner_enabled\": true,\n" +
            "    \"banner_unit_id\": \"ca-app-pub-7819260441857076/6725861186\",\n" +
            "    \"native_enabled\": false,\n" +
            "    \"native_unit_id\": \"ca-app-pub-3940256099942544/2247696110\",\n" +
            "    \"interstitial_enabled\": true,\n" +
            "    \"interstitial_unit_id\": \"ca-app-pub-7819260441857076/8098652603\",\n" +
            "    \"interstitial_interval_clicks\": 1,\n" +
            "    \"rewarded_enabled\": true,\n" +
            "    \"rewarded_unit_id\": \"ca-app-pub-7819260441857076/5392084860\",\n" +
            "    \"rewarded_song_select_count\": 3,\n" +
            "    \"rewarded_shuffle_count\": 0,\n" +
            "    \"rewarded_repeat_count\": 0\n" +
            "  },\n" +
            "  \"onboarding\": {\n" +
            "    \"enabled\": true,\n" +
            "    \"screens_count\": 3,\n" +
            "    \"screens_order\": \"s1,s2,s3\",\n" +
            "    \"force_show\": false\n" +
            "  }\n" +
            "}";

    public interface OnConfigFetchListener {
        void onComplete(boolean success);
    }

    private RemoteConfigManager() {
        remoteConfig = FirebaseRemoteConfig.getInstance();

        // 1. Immediately parse built-in defaults synchronously so in-memory values are never zero or false
        parseJson(DEFAULT_APP_CONFIG_JSON);

        // Minimum fetch interval: 0 for fast debugging during development, 3600 for production
        FirebaseRemoteConfigSettings configSettings = new FirebaseRemoteConfigSettings.Builder()
                .setMinimumFetchIntervalInSeconds(BuildConfig.DEBUG ? 0 : 3600)
                .build();
        remoteConfig.setConfigSettingsAsync(configSettings);

        // 2. Set in-app default values from XML and re-parse once loaded
        remoteConfig.setDefaultsAsync(R.xml.remote_config_defaults)
                .addOnCompleteListener(new OnCompleteListener<Void>() {
                    @Override
                    public void onComplete(@NonNull Task<Void> task) {
                        parseConfig();
                    }
                });
    }

    public static synchronized RemoteConfigManager getInstance() {
        if (instance == null) {
            instance = new RemoteConfigManager();
        }
        return instance;
    }

    /**
     * Fetch and activate latest Remote Config values from Firebase.
     */
    public void fetchAndActivate(final OnConfigFetchListener listener) {
        remoteConfig.fetchAndActivate()
                .addOnCompleteListener(new OnCompleteListener<Boolean>() {
                    @Override
                    public void onComplete(@NonNull Task<Boolean> task) {
                        boolean success = task.isSuccessful();
                        if (success) {
                            Log.d(TAG, "Remote Config fetched and activated successfully: updated=" + task.getResult());
                            parseConfig();
                        } else {
                            Log.w(TAG, "Remote Config fetch failed, using cached or default values.", task.getException());
                            parseConfig();
                        }
                        if (listener != null) {
                            listener.onComplete(success);
                        }
                    }
                });
    }

    /**
     * Parses all application configuration from the 1 master JSON parameter ("app_config").
     * Supports both nested objects (splash, ads, onboarding) and flat keys, with legacy fallback.
     */
    public synchronized void parseConfig() {
        String jsonStr = remoteConfig.getString(KEY_APP_CONFIG);

        if (!TextUtils.isEmpty(jsonStr) && !jsonStr.trim().isEmpty()) {
            parseJson(jsonStr);
            return;
        }

        // Check if legacy fallback individual keys were populated
        parseFallbackIndividualKeys();
    }

    private void parseJson(String jsonStr) {
        if (TextUtils.isEmpty(jsonStr)) return;
        try {
            JSONObject json = new JSONObject(jsonStr);

            // --- 1. Splash Screen ---
            if (json.has("splash")) {
                JSONObject splashObj = json.optJSONObject("splash");
                if (splashObj != null && splashObj.has("duration_ms")) {
                    splashDurationMs = splashObj.optLong("duration_ms", 2000L);
                }
            } else if (json.has("splash_duration_ms")) {
                splashDurationMs = json.optLong("splash_duration_ms", 2000L);
            }

            // --- 2. Ads Configuration ---
            if (json.has("ads")) {
                JSONObject adsObj = json.optJSONObject("ads");
                if (adsObj != null) {
                    if (adsObj.has("app_open_enabled")) isAppOpenAdEnabled = adsObj.optBoolean("app_open_enabled", true);
                    if (adsObj.has("banner_enabled")) isBannerAdEnabled = adsObj.optBoolean("banner_enabled", true);
                    if (adsObj.has("native_enabled")) isNativeAdEnabled = adsObj.optBoolean("native_enabled", false);
                    if (adsObj.has("interstitial_enabled")) isInterstitialAdEnabled = adsObj.optBoolean("interstitial_enabled", true);
                    if (adsObj.has("rewarded_enabled")) isRewardedAdEnabled = adsObj.optBoolean("rewarded_enabled", true);

                    if (adsObj.has("app_id")) admobAppId = adsObj.optString("app_id", "");
                    if (adsObj.has("app_open_unit_id")) appOpenAdUnitId = adsObj.optString("app_open_unit_id", "");
                    if (adsObj.has("banner_unit_id")) bannerAdUnitId = adsObj.optString("banner_unit_id", "");
                    if (adsObj.has("native_unit_id")) nativeAdUnitId = adsObj.optString("native_unit_id", "");
                    if (adsObj.has("interstitial_unit_id")) interstitialAdUnitId = adsObj.optString("interstitial_unit_id", "");
                    if (adsObj.has("rewarded_unit_id")) rewardedAdUnitId = adsObj.optString("rewarded_unit_id", "");

                    if (adsObj.has("interstitial_interval_clicks")) {
                        interstitialIntervalClicks = adsObj.optInt("interstitial_interval_clicks", 1);
                    }
                    if (adsObj.has("rewarded_song_select_count")) {
                        rewardedSongSelectCount = adsObj.optInt("rewarded_song_select_count", 3);
                    }
                    if (adsObj.has("rewarded_shuffle_count")) {
                        rewardedShuffleCount = adsObj.optInt("rewarded_shuffle_count", 0);
                    }
                    if (adsObj.has("rewarded_repeat_count")) {
                        rewardedRepeatCount = adsObj.optInt("rewarded_repeat_count", 0);
                    }
                }
            } else {
                if (json.has("is_app_open_ad_enabled")) isAppOpenAdEnabled = json.optBoolean("is_app_open_ad_enabled", true);
                if (json.has("is_banner_ad_enabled")) isBannerAdEnabled = json.optBoolean("is_banner_ad_enabled", true);
                if (json.has("is_native_ad_enabled")) isNativeAdEnabled = json.optBoolean("is_native_ad_enabled", false);
                if (json.has("is_interstitial_ad_enabled")) isInterstitialAdEnabled = json.optBoolean("is_interstitial_ad_enabled", true);
                if (json.has("is_rewarded_ad_enabled")) isRewardedAdEnabled = json.optBoolean("is_rewarded_ad_enabled", true);
                if (json.has("admob_app_id")) admobAppId = json.optString("admob_app_id", "");
                if (json.has("app_open_ad_unit_id")) appOpenAdUnitId = json.optString("app_open_ad_unit_id", "");
                if (json.has("banner_ad_unit_id")) bannerAdUnitId = json.optString("banner_ad_unit_id", "");
                if (json.has("native_ad_unit_id")) nativeAdUnitId = json.optString("native_ad_unit_id", "");
                if (json.has("interstitial_ad_unit_id")) interstitialAdUnitId = json.optString("interstitial_ad_unit_id", "");
                if (json.has("rewarded_ad_unit_id")) rewardedAdUnitId = json.optString("rewarded_ad_unit_id", "");
                if (json.has("interstitial_ad_interval_clicks")) interstitialIntervalClicks = json.optInt("interstitial_ad_interval_clicks", 1);
                if (json.has("rewarded_song_select_count")) rewardedSongSelectCount = json.optInt("rewarded_song_select_count", 3);
                if (json.has("rewarded_shuffle_count")) rewardedShuffleCount = json.optInt("rewarded_shuffle_count", 0);
                if (json.has("rewarded_repeat_count")) rewardedRepeatCount = json.optInt("rewarded_repeat_count", 0);
            }

            // --- 3. Onboarding Configuration ---
            if (json.has("onboarding")) {
                JSONObject onbObj = json.optJSONObject("onboarding");
                if (onbObj != null) {
                    if (onbObj.has("enabled")) isOnboardingEnabled = onbObj.optBoolean("enabled", true);
                    if (onbObj.has("screens_count")) onboardingScreensCount = onbObj.optInt("screens_count", 3);
                    if (onbObj.has("force_show")) isOnboardingForceShow = onbObj.optBoolean("force_show", false);

                    if (onbObj.has("screens_order")) {
                        Object orderObj = onbObj.get("screens_order");
                        if (orderObj instanceof JSONArray) {
                            JSONArray arr = (JSONArray) orderObj;
                            StringBuilder sb = new StringBuilder();
                            for (int i = 0; i < arr.length(); i++) {
                                if (i > 0) sb.append(",");
                                sb.append(arr.getString(i));
                            }
                            onboardingScreensOrder = sb.toString();
                        } else {
                            onboardingScreensOrder = onbObj.optString("screens_order", "s1,s2,s3");
                        }
                    }
                }
            } else {
                if (json.has("is_onboarding_enabled")) isOnboardingEnabled = json.optBoolean("is_onboarding_enabled", true);
                if (json.has("onboarding_screens_count")) onboardingScreensCount = json.optInt("onboarding_screens_count", 3);
                if (json.has("onboarding_screens_order")) onboardingScreensOrder = json.optString("onboarding_screens_order", "s1,s2,s3");
                if (json.has("onboarding_force_show")) isOnboardingForceShow = json.optBoolean("onboarding_force_show", false);
            }

            Log.d(TAG, "Config parsed: splash=" + splashDurationMs
                    + "ms, openAd=" + isAppOpenAdEnabled
                    + ", bannerAd=" + isBannerAdEnabled
                    + ", nativeAd=" + isNativeAdEnabled
                    + ", interstitialAd=" + isInterstitialAdEnabled
                    + " (interval: " + interstitialIntervalClicks
                    + "), rewardedAd=" + isRewardedAdEnabled
                    + " (song: " + rewardedSongSelectCount
                    + ", shuffle: " + rewardedShuffleCount
                    + ", repeat: " + rewardedRepeatCount
                    + "), onboarding=" + isOnboardingEnabled
                    + " (count: " + onboardingScreensCount + ", order: " + onboardingScreensOrder
                    + ", forceShow: " + isOnboardingForceShow + ")");
        } catch (Exception e) {
            Log.e(TAG, "Error parsing app_config JSON: " + e.getMessage(), e);
        }
    }

    private void parseFallbackIndividualKeys() {
        long d = remoteConfig.getLong(KEY_SPLASH_DURATION);
        if (d > 0) splashDurationMs = d;

        String openStr = remoteConfig.getString(KEY_APP_OPEN_ENABLED);
        if (!TextUtils.isEmpty(openStr)) isAppOpenAdEnabled = remoteConfig.getBoolean(KEY_APP_OPEN_ENABLED);

        String bannerStr = remoteConfig.getString(KEY_BANNER_ENABLED);
        if (!TextUtils.isEmpty(bannerStr)) isBannerAdEnabled = remoteConfig.getBoolean(KEY_BANNER_ENABLED);

        String nativeStr = remoteConfig.getString(KEY_NATIVE_ENABLED);
        if (!TextUtils.isEmpty(nativeStr)) isNativeAdEnabled = remoteConfig.getBoolean(KEY_NATIVE_ENABLED);

        String interStr = remoteConfig.getString(KEY_INTERSTITIAL_ENABLED);
        if (!TextUtils.isEmpty(interStr)) isInterstitialAdEnabled = remoteConfig.getBoolean(KEY_INTERSTITIAL_ENABLED);

        String rewardStr = remoteConfig.getString(KEY_REWARDED_ENABLED);
        if (!TextUtils.isEmpty(rewardStr)) isRewardedAdEnabled = remoteConfig.getBoolean(KEY_REWARDED_ENABLED);

        String appId = remoteConfig.getString(KEY_ADMOB_APP_ID);
        if (!TextUtils.isEmpty(appId)) admobAppId = appId;

        String openId = remoteConfig.getString(KEY_APP_OPEN_UNIT_ID);
        if (!TextUtils.isEmpty(openId)) appOpenAdUnitId = openId;

        String bannerId = remoteConfig.getString(KEY_BANNER_UNIT_ID);
        if (!TextUtils.isEmpty(bannerId)) bannerAdUnitId = bannerId;

        String nativeId = remoteConfig.getString(KEY_NATIVE_UNIT_ID);
        if (!TextUtils.isEmpty(nativeId)) nativeAdUnitId = nativeId;

        String interId = remoteConfig.getString(KEY_INTERSTITIAL_UNIT_ID);
        if (!TextUtils.isEmpty(interId)) interstitialAdUnitId = interId;

        String rewardId = remoteConfig.getString(KEY_REWARDED_UNIT_ID);
        if (!TextUtils.isEmpty(rewardId)) rewardedAdUnitId = rewardId;

        int interval = (int) remoteConfig.getLong(KEY_INTERSTITIAL_INTERVAL);
        if (interval > 0) interstitialIntervalClicks = interval;

        String songRewardStr = remoteConfig.getString(KEY_REWARDED_SONG_SELECT_COUNT);
        if (!TextUtils.isEmpty(songRewardStr)) {
            try {
                rewardedSongSelectCount = Integer.parseInt(songRewardStr.trim());
            } catch (Exception ignored) {}
        }

        String shuffleRewardStr = remoteConfig.getString(KEY_REWARDED_SHUFFLE_COUNT);
        if (!TextUtils.isEmpty(shuffleRewardStr)) {
            try {
                rewardedShuffleCount = Integer.parseInt(shuffleRewardStr.trim());
            } catch (Exception ignored) {}
        }

        String repeatRewardStr = remoteConfig.getString(KEY_REWARDED_REPEAT_COUNT);
        if (!TextUtils.isEmpty(repeatRewardStr)) {
            try {
                rewardedRepeatCount = Integer.parseInt(repeatRewardStr.trim());
            } catch (Exception ignored) {}
        }

        String onbEnabledStr = remoteConfig.getString(KEY_ONBOARDING_ENABLED);
        if (!TextUtils.isEmpty(onbEnabledStr)) {
            isOnboardingEnabled = remoteConfig.getBoolean(KEY_ONBOARDING_ENABLED);
        }

        String onbCountStr = remoteConfig.getString(KEY_ONBOARDING_COUNT);
        if (!TextUtils.isEmpty(onbCountStr)) {
            try {
                int count = Integer.parseInt(onbCountStr.trim());
                if (count >= 0) onboardingScreensCount = count;
            } catch (Exception ignored) {}
        }

        String order = remoteConfig.getString(KEY_ONBOARDING_ORDER);
        if (!TextUtils.isEmpty(order)) onboardingScreensOrder = order;

        String forceStr = remoteConfig.getString(KEY_ONBOARDING_FORCE_SHOW);
        if (!TextUtils.isEmpty(forceStr)) {
            isOnboardingForceShow = remoteConfig.getBoolean(KEY_ONBOARDING_FORCE_SHOW);
        }
    }

    public long getSplashDurationMs() {
        return splashDurationMs > 0 ? splashDurationMs : 2000L;
    }

    public boolean isAppOpenAdEnabled() {
        return isAppOpenAdEnabled;
    }

    public boolean isBannerAdEnabled() {
        return isBannerAdEnabled;
    }

    public boolean isNativeAdEnabled() {
        return isNativeAdEnabled;
    }

    public boolean isInterstitialAdEnabled() {
        return isInterstitialAdEnabled;
    }

    public boolean isRewardedAdEnabled() {
        return isRewardedAdEnabled;
    }

    public String getAdmobAppId(Context context) {
        if (!TextUtils.isEmpty(admobAppId)) {
            return admobAppId;
        }
        return context.getString(R.string.admob_app_id);
    }

    public String getAppOpenAdUnitId(Context context) {
        if (!TextUtils.isEmpty(appOpenAdUnitId)) {
            return appOpenAdUnitId;
        }
        return context.getString(R.string.app_open_ad_unit_id);
    }

    public String getBannerAdUnitId(Context context) {
        if (!TextUtils.isEmpty(bannerAdUnitId)) {
            return bannerAdUnitId;
        }
        return context.getString(R.string.banner_ad_unit_id);
    }

    public String getNativeAdUnitId(Context context) {
        if (!TextUtils.isEmpty(nativeAdUnitId)) {
            return nativeAdUnitId;
        }
        return context.getString(R.string.native_ad_unit_id);
    }

    public String getInterstitialAdUnitId(Context context) {
        if (!TextUtils.isEmpty(interstitialAdUnitId)) {
            return interstitialAdUnitId;
        }
        return context.getString(R.string.interstitial_ad_unit_id);
    }

    public String getRewardedAdUnitId(Context context) {
        if (!TextUtils.isEmpty(rewardedAdUnitId)) {
            return rewardedAdUnitId;
        }
        return context.getString(R.string.rewarded_ad_unit_id);
    }

    public int getInterstitialIntervalClicks() {
        return interstitialIntervalClicks > 0 ? interstitialIntervalClicks : 1;
    }

    public int getRewardedSongSelectCount() {
        return rewardedSongSelectCount;
    }

    public int getRewardedShuffleCount() {
        return rewardedShuffleCount;
    }

    public int getRewardedRepeatCount() {
        return rewardedRepeatCount;
    }

    public boolean isOnboardingEnabled() {
        return isOnboardingEnabled;
    }

    public int getOnboardingScreensCount() {
        return onboardingScreensCount >= 0 ? onboardingScreensCount : 3;
    }

    public String getOnboardingScreensOrder() {
        return !TextUtils.isEmpty(onboardingScreensOrder) ? onboardingScreensOrder : "s1,s2,s3";
    }

    public boolean isOnboardingForceShow() {
        return isOnboardingForceShow;
    }

    public String getAppConfigJson() {
        return remoteConfig.getString(KEY_APP_CONFIG);
    }

    public String getOnboardingConfigJson() {
        return remoteConfig.getString(KEY_ONBOARDING_CONFIG_JSON);
    }
}
