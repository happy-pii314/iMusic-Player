package com.zorvexa.imusic.onboarding;

import android.content.Intent;
import android.os.Bundle;
import android.view.View;
import android.widget.Button;
import android.widget.ImageView;
import android.widget.LinearLayout;

import androidx.appcompat.app.AppCompatActivity;
import androidx.appcompat.widget.AppCompatButton;
import androidx.viewpager2.widget.ViewPager2;

import com.zorvexa.imusic.R;
import com.zorvexa.imusic.activity.MainActivity;

import java.util.List;

/**
 * Onboarding Activity presenting up to 3 introductory slides (Welcome, Features, Get Started).
 * Number of slides and slide ordering are dynamically customizable via Firebase Remote Config.
 */
public class OnboardingActivity extends AppCompatActivity {

    private ViewPager2 viewPager;
    private LinearLayout layoutDots;
    private Button btnSkip;
    private AppCompatButton btnNext;

    private List<OnboardingItem> items;
    private ImageView[] dots;

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);

        // Fetch ordered & filtered onboarding items from Remote Config
        items = OnboardingManager.getInstance().getOrderedOnboardingItems();

        // If no screens are configured or onboarding is disabled, jump directly to MainActivity without marking complete
        if (items == null || items.isEmpty()) {
            Intent intent = new Intent(OnboardingActivity.this, MainActivity.class);
            forwardIntentData(intent);
            startActivity(intent);
            finish();
            return;
        }

        setContentView(R.layout.activity_onboarding);

        viewPager = findViewById(R.id.viewPagerOnboarding);
        layoutDots = findViewById(R.id.layoutDotsIndicator);
        btnSkip = findViewById(R.id.btnSkipOnboarding);
        btnNext = findViewById(R.id.btnNextOnboarding);

        // Setup ViewPager2 Adapter
        OnboardingAdapter adapter = new OnboardingAdapter(items);
        viewPager.setAdapter(adapter);

        // Setup dynamic indicator dots
        setupDotsIndicator(items.size());
        updateActiveDot(0);
        updateButtonText(0);

        // Page change listener
        viewPager.registerOnPageChangeCallback(new ViewPager2.OnPageChangeCallback() {
            @Override
            public void onPageSelected(int position) {
                super.onPageSelected(position);
                updateActiveDot(position);
                updateButtonText(position);
            }
        });

        // Skip button: immediately completes onboarding and opens MainActivity
        btnSkip.setOnClickListener(new View.OnClickListener() {
            @Override
            public void onClick(View v) {
                completeAndNavigate();
            }
        });

        // Next / Get Started button
        btnNext.setOnClickListener(new View.OnClickListener() {
            @Override
            public void onClick(View v) {
                int current = viewPager.getCurrentItem();
                if (current < items.size() - 1) {
                    viewPager.setCurrentItem(current + 1, true);
                } else {
                    completeAndNavigate();
                }
            }
        });
    }

    /**
     * Creates dot indicator views dynamically based on the number of configured slides.
     */
    private void setupDotsIndicator(int count) {
        if (count <= 1) {
            layoutDots.setVisibility(View.GONE);
            return;
        }

        layoutDots.removeAllViews();
        layoutDots.setVisibility(View.VISIBLE);
        dots = new ImageView[count];

        int margin = (int) (4 * getResources().getDisplayMetrics().density);

        for (int i = 0; i < count; i++) {
            dots[i] = new ImageView(this);
            dots[i].setImageResource(R.drawable.dot_inactive);

            LinearLayout.LayoutParams params = new LinearLayout.LayoutParams(
                    LinearLayout.LayoutParams.WRAP_CONTENT,
                    LinearLayout.LayoutParams.WRAP_CONTENT
            );
            params.setMargins(margin, 0, margin, 0);
            dots[i].setLayoutParams(params);

            final int targetIndex = i;
            dots[i].setOnClickListener(new View.OnClickListener() {
                @Override
                public void onClick(View v) {
                    viewPager.setCurrentItem(targetIndex, true);
                }
            });

            layoutDots.addView(dots[i]);
        }
    }

    /**
     * Highlights the active dot with an elongated pill shape.
     */
    private void updateActiveDot(int position) {
        if (dots == null || dots.length <= 1) return;

        for (int i = 0; i < dots.length; i++) {
            if (i == position) {
                dots[i].setImageResource(R.drawable.dot_active);
            } else {
                dots[i].setImageResource(R.drawable.dot_inactive);
            }
        }
    }

    /**
     * Updates button text and visibility based on whether the current page is the final slide.
     */
    private void updateButtonText(int position) {
        boolean isLastPage = position == items.size() - 1;

        if (isLastPage) {
            btnNext.setText("Get Started");
            btnSkip.setVisibility(View.INVISIBLE);
        } else {
            btnNext.setText("Next");
            btnSkip.setVisibility(View.VISIBLE);
        }
    }

    /**
     * Marks onboarding as complete and transitions to MainActivity.
     */
    private void completeAndNavigate() {
        OnboardingManager.getInstance().setOnboardingCompleted(this, true);

        Intent intent = new Intent(OnboardingActivity.this, MainActivity.class);
        forwardIntentData(intent);
        startActivity(intent);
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
}
