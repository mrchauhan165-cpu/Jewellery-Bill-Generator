package com.jewellerybill.generator;

import android.graphics.Color;
import android.graphics.drawable.GradientDrawable;
import android.os.Bundle;
import android.os.Handler;
import android.os.Looper;
import android.view.Gravity;
import android.view.View;
import android.view.ViewGroup;
import android.widget.FrameLayout;
import android.widget.ImageView;
import android.widget.LinearLayout;
import android.widget.TextView;
import androidx.core.graphics.Insets;
import androidx.core.view.ViewCompat;
import androidx.core.view.WindowInsetsCompat;
import com.getcapacitor.BridgeActivity;

public class MainActivity extends BridgeActivity {

    private static final int BRAND_INK = Color.rgb(30, 48, 42);
    private static final int BRAND_GOLD = Color.rgb(188, 143, 65);
    private static final int SOFT_BACKGROUND = Color.rgb(250, 249, 246);

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        registerPlugin(DriveBackupPlugin.class);
        super.onCreate(savedInstanceState);

        final View content = findViewById(android.R.id.content);
        ViewCompat.setOnApplyWindowInsetsListener(
            content,
            (view, windowInsets) -> {
                Insets insets = windowInsets.getInsets(WindowInsetsCompat.Type.systemBars() | WindowInsetsCompat.Type.displayCutout());
                view.setPadding(insets.left, insets.top, insets.right, insets.bottom);
                return WindowInsetsCompat.CONSUMED;
            }
        );
        ViewCompat.requestApplyInsets(content);
        showCreatorSplash(content);
    }

    private void showCreatorSplash(View content) {
        if (!(content instanceof ViewGroup)) return;
        final ViewGroup host = (ViewGroup) content;
        final FrameLayout splash = new FrameLayout(this);
        splash.setBackgroundColor(SOFT_BACKGROUND);
        splash.setElevation(dp(24));

        LinearLayout stack = new LinearLayout(this);
        stack.setOrientation(LinearLayout.VERTICAL);
        stack.setGravity(Gravity.CENTER_HORIZONTAL);
        stack.setPadding(dp(28), dp(24), dp(28), dp(24));

        ImageView appIcon = new ImageView(this);
        appIcon.setImageResource(R.mipmap.ic_launcher_round);
        appIcon.setScaleType(ImageView.ScaleType.FIT_CENTER);
        LinearLayout.LayoutParams iconParams = new LinearLayout.LayoutParams(dp(48), dp(48));
        iconParams.bottomMargin = dp(8);
        stack.addView(appIcon, iconParams);

        TextView appName = new TextView(this);
        appName.setText("GoldenBill");
        appName.setTextColor(BRAND_INK);
        appName.setTextSize(20);
        appName.setTypeface(null, android.graphics.Typeface.BOLD);
        appName.setGravity(Gravity.CENTER);
        stack.addView(appName, new LinearLayout.LayoutParams(ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.WRAP_CONTENT));

        View spacer = new View(this);
        stack.addView(spacer, new LinearLayout.LayoutParams(1, dp(28)));

        FrameLayout portraitFrame = new FrameLayout(this);
        GradientDrawable goldRing = new GradientDrawable();
        goldRing.setShape(GradientDrawable.OVAL);
        goldRing.setColor(BRAND_GOLD);
        portraitFrame.setBackground(goldRing);
        portraitFrame.setPadding(dp(4), dp(4), dp(4), dp(4));
        ImageView portrait = new ImageView(this);
        portrait.setImageResource(R.drawable.manish_portrait);
        portrait.setScaleType(ImageView.ScaleType.CENTER_CROP);
        portrait.setContentDescription("Portrait of Manish");
        GradientDrawable circle = new GradientDrawable();
        circle.setShape(GradientDrawable.OVAL);
        circle.setColor(Color.WHITE);
        portrait.setBackground(circle);
        portrait.setClipToOutline(true);
        portraitFrame.addView(portrait, new FrameLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.MATCH_PARENT));
        LinearLayout.LayoutParams portraitParams = new LinearLayout.LayoutParams(dp(142), dp(142));
        portraitParams.bottomMargin = dp(20);
        stack.addView(portraitFrame, portraitParams);

        TextView credit = new TextView(this);
        credit.setText("Made by Manish");
        credit.setTextColor(BRAND_INK);
        credit.setTextSize(18);
        credit.setTypeface(null, android.graphics.Typeface.BOLD);
        credit.setGravity(Gravity.CENTER);
        stack.addView(credit, new LinearLayout.LayoutParams(ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.WRAP_CONTENT));

        TextView caption = new TextView(this);
        caption.setText("Jewellery billing, made simple");
        caption.setTextColor(Color.rgb(102, 108, 101));
        caption.setTextSize(12);
        caption.setGravity(Gravity.CENTER);
        LinearLayout.LayoutParams captionParams = new LinearLayout.LayoutParams(ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.WRAP_CONTENT);
        captionParams.topMargin = dp(7);
        stack.addView(caption, captionParams);

        FrameLayout.LayoutParams stackParams = new FrameLayout.LayoutParams(ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.WRAP_CONTENT, Gravity.CENTER);
        splash.addView(stack, stackParams);
        host.addView(splash, new ViewGroup.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.MATCH_PARENT));

        splash.postDelayed(() -> splash.animate().alpha(0f).setDuration(220).withEndAction(() -> host.removeView(splash)).start(), 2400L);
    }

    private int dp(float value) {
        return Math.round(value * getResources().getDisplayMetrics().density);
    }
}
