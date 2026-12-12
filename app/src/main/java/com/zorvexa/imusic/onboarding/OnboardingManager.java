package com.zorvexa.imusic.onboarding;

import android.content.Context;
import android.content.SharedPreferences;
import android.text.TextUtils;
import android.util.Log;

import com.zorvexa.imusic.R;
import com.zorvexa.imusic.manager.RemoteConfigManager;

import org.json.JSONArray;
import org.json.JSONObject;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

/**
 * Manages Onboarding flow, SharedPreferences state, and dynamic slide ordering / counts
 * powered by Firebase Remote Config.
 */
public class OnboardingManager {

    private static final String TAG = "OnboardingManager";
    private static final String PREF_NAME = "imusic_onboarding_prefs_v2";
    private static final String KEY_COMPLETED = "is_onboarding_completed";

    private static OnboardingManager instance;

    private OnboardingManager() {}

    public static synchronized OnboardingManager getInstance() {
        if (instance == null) {
            instance = new OnboardingManager();
        }
        return instance;
    }

    /**
     * Checks if the user has already completed onboarding.
     */
    public boolean isOnboardingCompleted(Context context) {
        SharedPreferences prefs = context.getSharedPreferences(PREF_NAME, Context.MODE_PRIVATE);
        return prefs.getBoolean(KEY_COMPLETED, false);
    }

    /**
     * Marks onboarding as completed or resets it.
     */
    public void setOnboardingCompleted(Context context, boolean completed) {
        SharedPreferences prefs = context.getSharedPreferences(PREF_NAME, Context.MODE_PRIVATE);
        prefs.edit().putBoolean(KEY_COMPLETED, completed).apply();
    }

    /**
     * Resets the onboarding status so it will be displayed again on next launch.
     */
    public void resetOnboarding(Context context) {
        setOnboardingCompleted(context, false);
    }

    /**
     * Determines whether the onboarding activity should be shown to the user.
     * Takes into account completion status, remote config enable toggle, and screen count.
     */
    public boolean shouldShowOnboarding(Context context) {
        RemoteConfigManager rc = RemoteConfigManager.getInstance();

        // If force show is enabled in Remote Config for testing or app update promotions
        if (rc.isOnboardingForceShow()) {
            List<OnboardingItem> items = getOrderedOnboardingItems();
            Log.d(TAG, "shouldShowOnboarding (forceShow=true): itemsCount=" + items.size());
            return !items.isEmpty();
        }

        // If user has already finished onboarding, skip
        if (isOnboardingCompleted(context)) {
            Log.d(TAG, "shouldShowOnboarding: skipped (already completed)");
            return false;
        }

        // If onboarding is disabled or count is 0, skip
        List<OnboardingItem> items = getOrderedOnboardingItems();
        boolean shouldShow = !items.isEmpty();
        Log.d(TAG, "shouldShowOnboarding: completed=false, itemsCount=" + items.size() + " -> " + shouldShow);
        return shouldShow;
    }

    /**
     * Returns the ordered and filtered list of Onboarding items based on Remote Config parameters:
     * - onboarding_config_json (all-in-one JSON configuration)
     * - is_onboarding_enabled
     * - onboarding_screens_count (0, 1, 2, 3)
     * - onboarding_screens_order (e.g. "s1,s2,s3" or "s2,s1,s3")
     */
    public List<OnboardingItem> getOrderedOnboardingItems() {
        List<OnboardingItem> result = new ArrayList<>();
        RemoteConfigManager rc = RemoteConfigManager.getInstance();

        boolean enabled = rc.isOnboardingEnabled();
        int count = rc.getOnboardingScreensCount();
        String orderString = rc.getOnboardingScreensOrder();

        // If master toggle is disabled or count is 0, return empty list (skips onboarding)
        if (!enabled || count <= 0) {
            Log.d(TAG, "Onboarding skipped by Remote Config: enabled=" + enabled + ", count=" + count);
            return result;
        }

        // 2. Define the 3 predefined screens (s1 = Welcome, s2 = Features, s3 = Get Started)
        Map<String, OnboardingItem> itemsMap = new HashMap<>();

        itemsMap.put("s1", new OnboardingItem(
                "s1",
                "WELCOME TO IMUSIC",
                "Your Music, Anytime & Anywhere",
                "Experience rich offline music playback with crystal clear sound quality. No internet required, just pure music.",
                R.drawable.ic_onboarding_welcome
        ));

        itemsMap.put("s2", new OnboardingItem(
                "s2",
                "SMART ORGANIZATION",
                "Folders, Favorites & Instant Search",
                "Effortlessly browse tracks by folder, bookmark your favorite songs with one tap, and search your entire library in real-time.",
                R.drawable.ic_onboarding_features
        ));

        itemsMap.put("s3", new OnboardingItem(
                "s3",
                "SEAMLESS CONTROLS",
                "Background Play & Floating Mini Player",
                "Keep the rhythm going while using other apps with full lock-screen controls and a sleek floating mini player.",
                R.drawable.ic_onboarding_start
        ));

        // 3. Parse screen order (comma-separated tokens, e.g. "s1,s2,s3" or "s2,s1,s3")
        String[] tokens = orderString != null ? orderString.split(",") : new String[]{"s1", "s2", "s3"};
        for (String token : tokens) {
            String key = token.trim().toLowerCase();
            if (itemsMap.containsKey(key)) {
                OnboardingItem item = itemsMap.get(key);
                if (!result.contains(item)) {
                    result.add(item);
                }
            }
            if (result.size() >= count) {
                break;
            }
        }

        // 4. Fallback fill if order string had fewer valid keys than count
        String[] defaultKeys = new String[]{"s1", "s2", "s3"};
        for (String defKey : defaultKeys) {
            if (result.size() >= count) break;
            OnboardingItem item = itemsMap.get(defKey);
            if (!result.contains(item)) {
                result.add(item);
            }
        }

        Log.d(TAG, "Onboarding screens resolved: count=" + result.size() + ", order=" + orderString);
        return result;
    }
}
