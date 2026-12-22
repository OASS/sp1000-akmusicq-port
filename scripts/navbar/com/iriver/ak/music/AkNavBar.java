package com.iriver.ak.music;

import android.app.Activity;
import android.content.Intent;
import android.content.res.Resources;
import android.graphics.Color;
import android.graphics.drawable.Drawable;
import android.graphics.drawable.StateListDrawable;
import android.util.StateSet;
import android.view.Gravity;
import android.view.View;
import android.view.ViewGroup;
import android.widget.FrameLayout;
import android.widget.ImageView;
import android.widget.LinearLayout;
import android.widget.Toast;

/** Adds the three SP3000 bottom navigation keys to the ported activity. */
public final class AkNavBar {
    private static final int DRAWABLE_SERVICE_N = 0x7f0800b9;
    private static final int DRAWABLE_SERVICE_P = 0x7f0800ba;
    private static final int DRAWABLE_HOME_N = 0x7f0800b7;
    private static final int DRAWABLE_HOME_P = 0x7f0800b8;
    private static final int DRAWABLE_BACK_N = 0x7f0800b5;
    private static final int DRAWABLE_BACK_P = 0x7f0800b6;
    private static final int ID_DRAWER_LAYOUT = 0x7f0900fa;
    private static final int NAV_HEIGHT_DP = 52;

    private AkNavBar() {
    }

    public static void install(final Activity activity) {
        View contentView = activity.findViewById(android.R.id.content);
        View root = activity.findViewById(ID_DRAWER_LAYOUT);
        if (!(contentView instanceof ViewGroup) || root == null) {
            return;
        }
        ViewGroup content = (ViewGroup) contentView;
        for (int i = 0; i < content.getChildCount(); i++) {
            if ("AkMusicQNavBar".equals(content.getChildAt(i).getTag())) {
                return;
            }
        }

        int height = Math.round(NAV_HEIGHT_DP * activity.getResources().getDisplayMetrics().density);
        ViewGroup.LayoutParams rootParams = root.getLayoutParams();
        if (rootParams instanceof ViewGroup.MarginLayoutParams) {
            ViewGroup.MarginLayoutParams margins = (ViewGroup.MarginLayoutParams) rootParams;
            margins.bottomMargin = height;
            root.setLayoutParams(margins);
        }

        final LinearLayout bar = new LinearLayout(activity);
        bar.setTag("AkMusicQNavBar");
        bar.setOrientation(LinearLayout.HORIZONTAL);
        bar.setGravity(Gravity.CENTER);
        bar.setBackgroundColor(Color.BLACK);
        bar.setLayoutParams(new FrameLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, height, Gravity.BOTTOM));

        final Resources res = activity.getResources();
        bar.addView(makeButton(activity, res, DRAWABLE_SERVICE_N, DRAWABLE_SERVICE_P, "Services", new View.OnClickListener() {
            @Override
            public void onClick(View v) {
                Intent intent = activity.getPackageManager().getLaunchIntentForPackage("com.iriver.openservice");
                if (intent != null) {
                    activity.startActivity(intent);
                } else {
                    Toast.makeText(activity, "Open APP service is not installed", Toast.LENGTH_SHORT).show();
                }
            }
        }));
        bar.addView(makeButton(activity, res, DRAWABLE_HOME_N, DRAWABLE_HOME_P, "Home", new View.OnClickListener() {
            @Override
            public void onClick(View v) {
                // MainActivity is singleTask; this reproduces the SP3000 Home button's onNewIntent path.
                Intent intent = new Intent(activity, activity.getClass());
                intent.addFlags(Intent.FLAG_ACTIVITY_SINGLE_TOP);
                activity.startActivity(intent);
            }
        }));
        bar.addView(makeButton(activity, res, DRAWABLE_BACK_N, DRAWABLE_BACK_P, "Back", new View.OnClickListener() {
            @Override
            public void onClick(View v) {
                activity.onBackPressed();
            }
        }));

        content.addView(bar);
    }

    private static ImageView makeButton(Activity activity, Resources res, int normalId, int pressedId, String description, View.OnClickListener listener) {
        ImageView button = new ImageView(activity);
        button.setLayoutParams(new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.MATCH_PARENT, 1.0f));
        button.setScaleType(ImageView.ScaleType.FIT_CENTER);
        StateListDrawable states = new StateListDrawable();
        states.addState(new int[]{android.R.attr.state_pressed}, res.getDrawable(pressedId));
        states.addState(StateSet.WILD_CARD, res.getDrawable(normalId));
        button.setImageDrawable(states);
        button.setContentDescription(description);
        button.setClickable(true);
        button.setFocusable(true);
        button.setOnClickListener(listener);
        return button;
    }
}