package com.zorvexa.imusic.onboarding;

/**
 * Model representing a single slide/screen in the Onboarding flow.
 */
public class OnboardingItem {

    private final String id;
    private final String tag;
    private final String title;
    private final String description;
    private final int iconResId;

    public OnboardingItem(String id, String tag, String title, String description, int iconResId) {
        this.id = id;
        this.tag = tag;
        this.title = title;
        this.description = description;
        this.iconResId = iconResId;
    }

    public String getId() {
        return id;
    }

    public String getTag() {
        return tag;
    }

    public String getTitle() {
        return title;
    }

    public String getDescription() {
        return description;
    }

    public int getIconResId() {
        return iconResId;
    }
}
