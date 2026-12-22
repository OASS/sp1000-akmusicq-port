package com.iriver.ak.music;

import android.app.Activity;
import android.content.Context;
import android.content.Intent;
import android.content.res.Resources;
import android.graphics.Color;
import android.graphics.PixelFormat;
import android.graphics.drawable.StateListDrawable;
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
 * SP3000-style three-key bar for SP1000 as a system-alert overlay.
 *
 * The global bottom inset is FIXED: wm overscan 0,0,0,52 is applied once on
 * startup. It is never toggled from Activity lifecycle callbacks, so returning
 * to AkMusicQ has no wm-command latency and the bar cannot jump vertically.
 * action_bar_root's extra AppCompat fitsSystemWindows inset is disabled so
 * AkMusicQ content also ends at 1176, exactly above the bar.
 */
public final class AkNavBar {
    private static final String TAG = "AkNavBar";
    private static final int DRAWABLE_SERVICE_N = 0x7f0800b9;
    private static final int DRAWABLE_SERVICE_P = 0x7f0800ba;
    private static final int DRAWABLE_HOME_N = 0x7f0800b7;
    private static final int DRAWABLE_HOME_P = 0x7f0800b8;
    private static final int DRAWABLE_BACK_N = 0x7f0800b5;
    private static final int DRAWABLE_BACK_P = 0x7f0800b6;
    private static final int ID_ACTION_BAR_ROOT = 0x7f090033;
    private static final int NAV_HEIGHT_DP = 52;
    private static View sBar;

    private AkNavBar() {
    }

    public static void install(final Activity activity) {
        // AppCompat would otherwise consume another inset layer and shrink
        // AkMusicQ content by 52px while overscan is active.
        View actionRoot = activity.findViewById(ID_ACTION_BAR_ROOT);
        if (actionRoot != null) {
            actionRoot.setFitsSystemWindows(false);
        }
        if (sBar != null) {
            return;
        }

        int height = Math.round(NAV_HEIGHT_DP * activity.getResources().getDisplayMetrics().density);
        // On SP1000 Android 6, overscan 52 gives Settings exactly 2x52=104px of
        // bottom inset (content bottom 1176). With the AppCompat inset disabled
        // above, AkMusicQ also ends at 1176.
        int overscan = height / 2;
        runOverscan("0,0,0," + overscan);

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
                ViewGroup.LayoutParams.MATCH_PARENT, height,
                WindowManager.LayoutParams.TYPE_SYSTEM_ALERT,
                WindowManager.LayoutParams.FLAG_NOT_FOCUSABLE
                        | WindowManager.LayoutParams.FLAG_LAYOUT_IN_SCREEN
                        | WindowManager.LayoutParams.FLAG_NOT_TOUCH_MODAL
                        | WindowManager.LayoutParams.FLAG_LAYOUT_NO_LIMITS,
                PixelFormat.TRANSLUCENT);
        lp.gravity = Gravity.BOTTOM | Gravity.LEFT;
        // Fixed overscan 52: natural bottom is 1228; y=-52 puts the 104px bar
        // at [1176,1280]. This value is never changed after startup.
        lp.y = -overscan;
        lp.setTitle("AkMusicQNavBar");
        WindowManager wm = (WindowManager) activity.getSystemService(Context.WINDOW_SERVICE);
        try {
            wm.addView(bar, lp);
            sBar = bar;
        } catch (Throwable t) {
            Log.e(TAG, "addView failed", t);
        }
    }

    /** Runs once per process at startup; intentionally not called from onResume. */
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
            // InputManager.INJECT_INPUT_EVENT_MODE_ASYNC = 0 (hidden SDK constant).
            // inputManager.injectInputEvent is @hide; call through reflection.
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
        // Draw the original xhdpi icon at its intrinsic 68px size (not upscaled).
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
}
