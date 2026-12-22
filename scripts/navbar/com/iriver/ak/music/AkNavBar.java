package com.iriver.ak.music;

import android.app.Activity;
import android.app.Application;
import android.content.Context;
import android.content.Intent;
import android.content.res.Resources;
import android.graphics.Color;
import android.graphics.PixelFormat;
import android.graphics.drawable.StateListDrawable;
import android.os.Bundle;
import android.os.SystemClock;
import android.util.Log;
import android.util.StateSet;
import android.view.Gravity;
import android.view.InputEvent;
import android.view.KeyEvent;
import android.view.View;
import android.view.ViewGroup;
import android.view.WindowManager;
import android.widget.ImageView;
import android.widget.LinearLayout;
import android.widget.Toast;

/**
 * SP3000 three-key bar for SP1000. It is a global system-alert overlay.
 * When AkMusicQ is foreground we use the in-app bottom margin (no gap, its
 * AppCompat content otherwise consumes an extra inset layer). When AkMusicQ is
 * paused and another app is foreground we switch to wm overscan 52, which gives
 * Settings/OpenService exactly the 104px they need above the bar.
 */
public final class AkNavBar {
    private static final String TAG = "AkNavBar";
    private static final int DRAWABLE_SERVICE_N = 0x7f0800b9;
    private static final int DRAWABLE_SERVICE_P = 0x7f0800ba;
    private static final int DRAWABLE_HOME_N = 0x7f0800b7;
    private static final int DRAWABLE_HOME_P = 0x7f0800b8;
    private static final int DRAWABLE_BACK_N = 0x7f0800b5;
    private static final int DRAWABLE_BACK_P = 0x7f0800b6;
    private static final int ID_DRAWER_LAYOUT = 0x7f0900fa;
    private static final int NAV_HEIGHT_DP = 52;

    private static Activity sHost;
    private static View sRoot;
    private static View sBar;
    private static WindowManager sWm;
    private static WindowManager.LayoutParams sLp;
    private static int sHeight;
    private static int sOverscan;
    private static boolean sTrackerRegistered;
    private static Boolean sLastForeground;

    private AkNavBar() {
    }

    public static void install(final Activity activity) {
        Log.i(TAG, "install host=" + activity.getClass().getSimpleName());
        sHost = activity;
        sRoot = activity.findViewById(ID_DRAWER_LAYOUT);
        if (sRoot == null) {
            Log.e(TAG, "drawer_layout not found");
            return;
        }
        // EXPERIMENT v2.24: stop AppCompat from consuming another inset layer.
        try {
            View actionRoot = activity.findViewById(0x7f090033);
            if (actionRoot != null) {
                actionRoot.setFitsSystemWindows(false);
                Log.i(TAG, "action_bar_root fit=false");
            }
        } catch (Throwable t) { Log.e(TAG, "fit=false failed", t); }
        sHeight = Math.round(NAV_HEIGHT_DP * activity.getResources().getDisplayMetrics().density);
        // On SP1000 Android 6 a 52px overscan gives Settings 2x52=104px of bottom
        // inset (content bottom 1176) and AkMusicQ's AppCompat 3x52=156px.
        sOverscan = sHeight / 2;

        if (sBar == null) {
            final LinearLayout bar = new LinearLayout(activity);
            bar.setTag("AkMusicQNavBar");
            bar.setOrientation(LinearLayout.HORIZONTAL);
            bar.setGravity(Gravity.CENTER);
            bar.setBackgroundColor(Color.BLACK);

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
                    // MainActivity is singleTask; this runs its existing onNewIntent Home path.
                    Intent intent = new Intent(activity, activity.getClass());
                    intent.addFlags(Intent.FLAG_ACTIVITY_SINGLE_TOP);
                    activity.startActivity(intent);
                }
            }));
            bar.addView(makeButton(activity, res, DRAWABLE_BACK_N, DRAWABLE_BACK_P, "Back", new View.OnClickListener() {
                @Override
                public void onClick(View v) {
                    injectBack(activity);
                }
            }));

            WindowManager.LayoutParams lp = new WindowManager.LayoutParams(
                    ViewGroup.LayoutParams.MATCH_PARENT, sHeight,
                    WindowManager.LayoutParams.TYPE_SYSTEM_ALERT,
                    WindowManager.LayoutParams.FLAG_NOT_FOCUSABLE
                            | WindowManager.LayoutParams.FLAG_LAYOUT_IN_SCREEN
                            | WindowManager.LayoutParams.FLAG_NOT_TOUCH_MODAL
                            | WindowManager.LayoutParams.FLAG_LAYOUT_NO_LIMITS,
                    PixelFormat.TRANSLUCENT);
            lp.gravity = Gravity.BOTTOM | Gravity.LEFT;
            lp.setTitle("AkMusicQNavBar");
            WindowManager wm = (WindowManager) activity.getSystemService(Context.WINDOW_SERVICE);
            try {
                wm.addView(bar, lp);
                sWm = wm;
                sLp = lp;
                sBar = bar;
            } catch (Throwable t) {
                Log.e(TAG, "addView failed", t);
                return;
            }
        }

        if (!sTrackerRegistered) {
            sTrackerRegistered = true;
            activity.getApplication().registerActivityLifecycleCallbacks(new Tracker());
        }
        // Force re-application (also covers a recreated Activity in the same process).
        sLastForeground = null;
        applyHostState(true);
    }

    private static void applyHostState(boolean foreground) {
        if (sBar == null || sWm == null || sLp == null) {
            return;
        }
        if (sLastForeground != null && sLastForeground.booleanValue() == foreground) {
            return;
        }
        // EXPERIMENT v2.24: always use global overscan 52 with no root margin.
        foreground = false;
        sLastForeground = Boolean.valueOf(foreground);

        // AkMusicQ's own root gets a 104px bottom margin. It does not use overscan:
        // its AppCompat layout would consume an extra inset and leave a 52px gap.
        if (sRoot != null && sRoot.getLayoutParams() instanceof ViewGroup.MarginLayoutParams) {
            ViewGroup.MarginLayoutParams margins = (ViewGroup.MarginLayoutParams) sRoot.getLayoutParams();
            int want = foreground ? sHeight : 0;
            if (margins.bottomMargin != want) {
                margins.bottomMargin = want;
                sRoot.setLayoutParams(margins);
            }
        }
        if (foreground) {
            runOverscan("reset");
            sLp.y = 0; // no overscan: the bar's natural bottom is 1280, height 104px
        } else {
            runOverscan("0,0,0," + sOverscan);
            sLp.y = -sOverscan; // framebottom 1228 - (-y) => top 1176
        }
        try {
            sWm.updateViewLayout(sBar, sLp);
        } catch (Throwable t) {
            Log.e(TAG, "updateViewLayout failed", t);
        }
        Log.i(TAG, "host foreground=" + foreground + " y=" + sLp.y);
    }

    private static void runOverscan(String arg) {
        try {
            Process p = Runtime.getRuntime().exec(new String[]{"/system/bin/wm", "overscan", arg});
            int rc = p.waitFor();
            Log.i(TAG, "wm overscan " + arg + " rc=" + rc);
        } catch (Throwable t) {
            Log.e(TAG, "wm overscan failed: " + arg, t);
        }
    }

    private static void injectBack(Activity activity) {
        try {
            android.hardware.input.InputManager im = (android.hardware.input.InputManager) activity.getSystemService(Context.INPUT_SERVICE);
            long now = SystemClock.uptimeMillis();
            KeyEvent down = new KeyEvent(now, now, KeyEvent.ACTION_DOWN, KeyEvent.KEYCODE_BACK, 0);
            KeyEvent up = new KeyEvent(now, now, KeyEvent.ACTION_UP, KeyEvent.KEYCODE_BACK, 0);
            // InputManager.INJECT_INPUT_EVENT_MODE_ASYNC = 0 (SDK stub hides the constant).
            // inputManager.injectInputEvent is @hide; call it through reflection.
            java.lang.reflect.Method inject = im.getClass().getMethod("injectInputEvent", InputEvent.class, int.class);
            boolean d = ((Boolean) inject.invoke(im, down, 0)).booleanValue();
            boolean u = ((Boolean) inject.invoke(im, up, 0)).booleanValue();
            Log.i(TAG, "back inject down=" + d + " up=" + u);
        } catch (Throwable t) {
            Log.e(TAG, "back inject failed", t);
        }
    }

    private static ImageView makeButton(Activity activity, Resources res, int normalId, int pressedId, String description, View.OnClickListener listener) {
        ImageView button = new ImageView(activity);
        button.setLayoutParams(new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.MATCH_PARENT, 1.0f));
        // Draw the xhdpi icon at its intrinsic 68px size; FIT_CENTER would upscale
        // it to the 104px bar height and make it 1.5x larger than the SP3000 reference.
        button.setScaleType(ImageView.ScaleType.CENTER);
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

    private static final class Tracker implements Application.ActivityLifecycleCallbacks {
        public void onActivityCreated(Activity activity, Bundle savedInstanceState) {
        }

        public void onActivityStarted(Activity activity) {
        }

        public void onActivityResumed(Activity activity) {
            if (activity == sHost) {
                applyHostState(true);
            }
        }

        public void onActivityPaused(Activity activity) {
            if (activity == sHost) {
                applyHostState(false);
            }
        }

        public void onActivityStopped(Activity activity) {
        }

        public void onActivitySaveInstanceState(Activity activity, Bundle outState) {
        }

        public void onActivityDestroyed(Activity activity) {
        }
    }
}
