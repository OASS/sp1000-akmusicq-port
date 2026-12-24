package com.iriver.ak.music;

import android.app.Activity;
import android.app.AlertDialog;
import android.app.Application;
import android.content.Context;
import android.content.DialogInterface;
import android.content.Intent;
import android.content.SharedPreferences;
import android.content.res.Resources;
import android.graphics.Color;
import android.graphics.drawable.Drawable;
import android.graphics.drawable.StateListDrawable;
import android.os.Bundle;
import android.os.PowerManager;
import android.os.SystemClock;
import android.provider.Settings;
import android.util.StateSet;
import android.view.Gravity;
import android.view.View;
import android.view.ViewGroup;
import android.view.Window;
import android.widget.FrameLayout;
import android.widget.ImageView;
import android.widget.LinearLayout;
import android.widget.TextView;
import android.widget.Toast;
import java.lang.reflect.Field;
import java.lang.reflect.Method;

/** Navigation belongs to MainActivity and follows its lifecycle. */
public final class AkNavBar {
    private static final String TAG = "AkMusicQNavBar";
    private static final String MAIN_ACTIVITY_CLASS = "com.iriver.ak.music.MainActivity";
    private static final String HOME_GALLERY_CLASS = "com.iriver.ak.music.homegallery.HomeGalleryFragmentImpl";
    private static final String PREFS_NAV = "akq_nav_v3";
    private static final String KEY_VIRTUAL_BACK = "virtual_back_enabled";
    private static final String KEY_HID_FLAG = "hid_virtual_back";
    private static final int ID_CONTENTS_FRAGMENT = 0x7f0900b5;
    private static final int ID_HOME_ALBUM_CONTAINER = 0x7f09012d;
    private static final int ID_MAIN_OVERLAY_CONTENT = 0x7f090184;
    private static final int ID_SEARCH_CONTENT = 0x7f090264;
    private static final int DRAWABLE_SERVICE_N = 0x7f0800b9;
    private static final int DRAWABLE_SERVICE_P = 0x7f0800ba;
    private static final int DRAWABLE_HOME_N = 0x7f0800b7;
    private static final int DRAWABLE_HOME_P = 0x7f0800b8;
    private static final int DRAWABLE_BACK_N = 0x7f0800b5;
    private static final int DRAWABLE_BACK_P = 0x7f0800b6;
    private static final int NAV_HEIGHT_DP = 52;
    private static final long MIN_LAUNCH_INTERVAL_MS = 500L;

    private static boolean sLifecycleRegistered;
    private static boolean sHiddenByNavBar;

    private AkNavBar() {
    }

    public static void install(final Activity activity) {
        if (activity == null || activity.isFinishing() || activity.isDestroyed()) return;
        registerVirtualBackLifecycle(activity);
        View root = activity.findViewById(android.R.id.content);
        if (!(root instanceof FrameLayout)) return;
        FrameLayout content = (FrameLayout) root;
        if (content.findViewWithTag(TAG) != null || content.getChildCount() != 1) return;
        View drawer = content.getChildAt(0);
        if (!(drawer.getLayoutParams() instanceof FrameLayout.LayoutParams)) return;
        int height = Math.round(NAV_HEIGHT_DP * activity.getResources().getDisplayMetrics().density);
        final LinearLayout bar = new LinearLayout(activity);
        bar.setTag(TAG);
        bar.setOrientation(LinearLayout.HORIZONTAL);
        bar.setGravity(Gravity.CENTER);
        bar.setBackgroundColor(Color.BLACK);
        bar.setClickable(true);

        final Resources res = activity.getResources();
        final long[] lastServiceTap = new long[1];
        bar.addView(makeButton(activity, res, DRAWABLE_SERVICE_N, DRAWABLE_SERVICE_P, "Services", new View.OnClickListener() {
            @Override
            public void onClick(View v) {
                if (activity.isFinishing() || activity.isDestroyed()) return;
                long now = SystemClock.uptimeMillis();
                if (now - lastServiceTap[0] < MIN_LAUNCH_INTERVAL_MS) return;
                lastServiceTap[0] = now;
                try {
                    Intent intent = activity.getPackageManager().getLaunchIntentForPackage("com.iriver.openservice");
                    if (intent != null) {
                        restoreVirtualBackIfHidden(activity);
                        activity.startActivity(intent);
                    } else {
                        Toast.makeText(activity, "Open APP service is not installed", Toast.LENGTH_SHORT).show();
                    }
                } catch (RuntimeException ignored) {
                    Toast.makeText(activity, "Unable to open Open APP service", Toast.LENGTH_SHORT).show();
                }
            }
        }));
        bar.addView(makeButton(activity, res, DRAWABLE_HOME_N, DRAWABLE_HOME_P, "Home", new View.OnClickListener() {
            @Override
            public void onClick(View v) {
                if (activity.isFinishing() || activity.isDestroyed()) return;
                if (handleHomeOnGallery(activity)) return;
                if (dispatchOnNewIntentInPlace(activity)) return;
                try {
                    // Fallback: MainActivity is singleTask; this runs its existing onNewIntent Home path.
                    Intent intent = new Intent(activity, activity.getClass());
                    intent.addFlags(Intent.FLAG_ACTIVITY_SINGLE_TOP);
                    activity.startActivity(intent);
                } catch (RuntimeException ignored) {
                }
            }
        }));
        bar.addView(makeButton(activity, res, DRAWABLE_BACK_N, DRAWABLE_BACK_P, "Back", new View.OnClickListener() {
            @Override
            public void onClick(View v) {
                if (activity.isFinishing() || activity.isDestroyed()) return;
                activity.onBackPressed();
            }
        }));

        FrameLayout.LayoutParams lp = new FrameLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, height, Gravity.BOTTOM);
        content.addView(bar, lp);
        FrameLayout.LayoutParams body = (FrameLayout.LayoutParams) drawer.getLayoutParams();
        body.bottomMargin += height;
        drawer.setLayoutParams(body);
    }

    private static ImageView makeButton(Activity activity, Resources res, int normalId, int pressedId, String description, View.OnClickListener listener) {
        ImageView button = new ImageView(activity);
        button.setLayoutParams(new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.MATCH_PARENT, 1.0f));
        button.setScaleType(ImageView.ScaleType.CENTER);
        StateListDrawable states = new StateListDrawable();
        Drawable pressed = res.getDrawable(pressedId, activity.getTheme());
        Drawable normal = res.getDrawable(normalId, activity.getTheme());
        if (pressed != null) {
            states.addState(new int[]{android.R.attr.state_pressed}, pressed);
        }
        if (normal != null) {
            states.addState(StateSet.WILD_CARD, normal);
        }
        button.setImageDrawable(states);
        button.setContentDescription(description);
        button.setClickable(true);
        button.setFocusable(true);
        button.setOnClickListener(listener);
        return button;
    }

    private static synchronized void registerVirtualBackLifecycle(Activity activity) {
        if (sLifecycleRegistered) return;
        Application app = activity.getApplication();
        if (app == null) return;
        sLifecycleRegistered = true;
        app.registerActivityLifecycleCallbacks(new Application.ActivityLifecycleCallbacks() {
            @Override
            public void onActivityCreated(Activity a, Bundle savedInstanceState) {
            }

            @Override
            public void onActivityStarted(Activity a) {
            }

            @Override
            public void onActivityResumed(Activity a) {
                if (isMainActivity(a)) {
                    hideVirtualBackIfEnabled(a);
                }
            }

            @Override
            public void onActivityPaused(Activity a) {
            }

            @Override
            public void onActivityStopped(Activity a) {
                if (isMainActivity(a) && isScreenInteractive(a)) {
                    restoreVirtualBackIfHidden(a);
                }
            }

            @Override
            public void onActivitySaveInstanceState(Activity a, Bundle outState) {
            }

            @Override
            public void onActivityDestroyed(Activity a) {
                if (isMainActivity(a)) {
                    restoreVirtualBackIfHidden(a);
                }
            }
        });
    }

    private static boolean isMainActivity(Activity activity) {
        return activity != null && MAIN_ACTIVITY_CLASS.equals(activity.getClass().getName());
    }

    private static boolean isScreenInteractive(Activity activity) {
        try {
            PowerManager pm = (PowerManager) activity.getSystemService(Context.POWER_SERVICE);
            return pm == null || pm.isInteractive();
        } catch (RuntimeException ignored) {
            return true;
        }
    }

    private static void hideVirtualBackIfEnabled(Activity activity) {
        if (sHiddenByNavBar) return;
        Context ctx = activity.getApplicationContext();
        if (ctx == null) ctx = activity;
        try {
            SharedPreferences sp = ctx.getSharedPreferences(PREFS_NAV, Context.MODE_PRIVATE);
            int current = Settings.System.getInt(ctx.getContentResolver(), KEY_VIRTUAL_BACK, 0);
            if (current == 1) {
                if (Settings.System.putInt(ctx.getContentResolver(), KEY_VIRTUAL_BACK, 0)) {
                    sHiddenByNavBar = true;
                    sp.edit().putBoolean(KEY_HID_FLAG, true).apply();
                }
            } else if (sp.getBoolean(KEY_HID_FLAG, false)) {
                sHiddenByNavBar = true;
            }
        } catch (RuntimeException ignored) {
        }
    }

    private static void restoreVirtualBackIfHidden(Activity activity) {
        Context ctx = activity.getApplicationContext();
        if (ctx == null) ctx = activity;
        try {
            SharedPreferences sp = ctx.getSharedPreferences(PREFS_NAV, Context.MODE_PRIVATE);
            if (sHiddenByNavBar || sp.getBoolean(KEY_HID_FLAG, false)) {
                sHiddenByNavBar = false;
                sp.edit().putBoolean(KEY_HID_FLAG, false).apply();
                Settings.System.putInt(ctx.getContentResolver(), KEY_VIRTUAL_BACK, 1);
            }
        } catch (RuntimeException ignored) {
        }
    }

    private static boolean dispatchOnNewIntentInPlace(Activity activity) {
        if (!isMainActivity(activity)) return false;
        try {
            Method m = activity.getClass().getDeclaredMethod("onNewIntent", Intent.class);
            m.setAccessible(true);
            m.invoke(activity, new Intent(activity, activity.getClass()));
            return true;
        } catch (Exception ignored) {
            return false;
        }
    }

    private static boolean handleHomeOnGallery(Activity activity) {
        if (!isMainActivity(activity)) return false;
        try {
            if (getIntField(activity, "mListMode", -1) != 0) return false;
            Object pager = getField(activity, "mHomePager");
            if (pager == null) return false;
            Integer currentItem = (Integer) invokeNoArg(pager, "getCurrentItem");
            if (currentItem == null || currentItem.intValue() != 0) return false;

            Object drawer = getField(activity, "mDrawerLayout");
            if (drawer != null) {
                Method isOpen = drawer.getClass().getMethod("isDrawerOpen", int.class);
                if (Boolean.TRUE.equals(isOpen.invoke(drawer, Gravity.START))) return false;
                if (Boolean.TRUE.equals(isOpen.invoke(drawer, Gravity.END))) return false;
            }

            Object playerVm = getField(activity, "mAkPlayerViewModel");
            if (playerVm != null && Boolean.TRUE.equals(invokeNoArg(playerVm, "isPlayerOpen"))) {
                return false;
            }

            Object fm = invokeNoArg(activity, "getSupportFragmentManager");
            if (fm == null) return false;
            Integer backCount = (Integer) invokeNoArg(fm, "getBackStackEntryCount");
            if (backCount != null && backCount.intValue() > 0) return false;

            Method findById = fm.getClass().getMethod("findFragmentById", int.class);
            if (findById.invoke(fm, ID_CONTENTS_FRAGMENT) != null) return false;
            if (findById.invoke(fm, ID_MAIN_OVERLAY_CONTENT) != null) return false;
            if (findById.invoke(fm, ID_SEARCH_CONTENT) != null) return false;

            Object gallery = findById.invoke(fm, ID_HOME_ALBUM_CONTAINER);
            if (gallery != null && HOME_GALLERY_CLASS.equals(gallery.getClass().getName())) {
                invokeNoArg(gallery, "resumeTrackAlbumPosition");
                return true;
            }
        } catch (Exception ignored) {
        }
        return false;
    }

    private static Object getField(Object target, String name) throws Exception {
        Field f = target.getClass().getDeclaredField(name);
        f.setAccessible(true);
        return f.get(target);
    }

    private static int getIntField(Object target, String name, int fallback) {
        try {
            Object v = getField(target, name);
            return (v instanceof Integer) ? ((Integer) v).intValue() : fallback;
        } catch (Exception ignored) {
            return fallback;
        }
    }

    private static Object invokeNoArg(Object target, String name) throws Exception {
        Method m = target.getClass().getMethod(name);
        return m.invoke(target);
    }

    public static void styleDialog(DialogInterface dialog) {
        if (!(dialog instanceof AlertDialog)) return;
        try {
            AlertDialog alert = (AlertDialog) dialog;
            Window window = alert.getWindow();
            if (window == null) return;
            Resources res = alert.getContext().getResources();
            int darkBg = 0xFF1E1E1E;
            String[] panels = {"parentPanel", "topPanel", "title_template", "contentPanel", "scrollView", "customPanel"};
            for (String name : panels) {
                int id = res.getIdentifier(name, "id", "android");
                if (id != 0) {
                    View v = window.findViewById(id);
                    if (v != null) {
                        v.setBackgroundColor(darkBg);
                    }
                }
            }
            int titleId = res.getIdentifier("alertTitle", "id", "android");
            if (titleId != 0) {
                View tv = window.findViewById(titleId);
                if (tv instanceof TextView) {
                    ((TextView) tv).setTextColor(Color.WHITE);
                }
            }
            View msg = window.findViewById(android.R.id.message);
            if (msg instanceof TextView) {
                ((TextView) msg).setTextColor(0xFFE0E0E0);
            }
        } catch (RuntimeException ignored) {
        }
    }
}
