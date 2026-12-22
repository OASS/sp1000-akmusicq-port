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
 * v2.18: the SP3000 three-key bar is a system-alert overlay so it stays visible
 * over OpenService, Settings and other activities, not only inside MainActivity.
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
    private static View sBar;

    private AkNavBar() {
    }

    public static void install(final Activity activity) {
        if (sBar != null) {
            return;
        }
        View root = activity.findViewById(ID_DRAWER_LAYOUT);
        if (root == null) {
            Log.e(TAG, "drawer_layout not found");
            return;
        }
        int height = Math.round(NAV_HEIGHT_DP * activity.getResources().getDisplayMetrics().density);
        // On SP1000 Android 6 the overscan value is applied in nested window insets
        // (Settings gets 2x, AkMusicQ's AppCompat content gets 3x). 52 gives Settings
        // exactly 104px of bottom inset, so its content ends at 1176 above the bar.
        int overscan = height / 2;
        try {
            // Reserve a screen-wide bottom inset with WindowManager's overscan so other
            // apps (Services, Settings, ...) also lay out above the nav bar.
            String insets = "0,0,0," + overscan;
            Runtime.getRuntime().exec(new String[]{"/system/bin/wm", "overscan", insets});
            Log.i(TAG, "wm overscan " + insets);
        } catch (Throwable t) {
            Log.e(TAG, "wm overscan failed", t);
        }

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
                // MainActivity is singleTask; this reproduces the SP3000 Home button's onNewIntent path.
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
        // At overscan 52 the bar's un-offset bottom is 1280-52=1228. Gravity.BOTTOM
        // with y=-52 pushes it down to [1176,1280], filling the reserved band.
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

    private static void injectBack(Activity activity) {
        try {
            android.hardware.input.InputManager im = (android.hardware.input.InputManager) activity.getSystemService(Context.INPUT_SERVICE);
            long now = SystemClock.uptimeMillis();
            KeyEvent down = new KeyEvent(now, now, KeyEvent.ACTION_DOWN, KeyEvent.KEYCODE_BACK, 0);
            KeyEvent up = new KeyEvent(now, now, KeyEvent.ACTION_UP, KeyEvent.KEYCODE_BACK, 0);
            // InputManager.INJECT_INPUT_EVENT_MODE_ASYNC = 0 (constants are @hide in the SDK stub).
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
        // Draw the xhdpi icon at its intrinsic 68px size; FIT_CENTER would upscale it
        // to the 104px bar height and make it 1.5x larger than the SP3000 reference.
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
