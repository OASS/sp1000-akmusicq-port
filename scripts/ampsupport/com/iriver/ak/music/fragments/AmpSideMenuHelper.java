package com.iriver.ak.music.fragments;

import android.content.Context;
import android.content.res.Resources;
import android.content.BroadcastReceiver;
import android.content.Intent;
import android.content.IntentFilter;
import android.view.View;
import android.view.ViewGroup;
import android.widget.CompoundButton;
import android.widget.Switch;

import java.lang.reflect.Field;
import java.lang.reflect.Method;
import java.lang.ref.WeakReference;

/**
 * Adds the SP1000 dock-amp power switch to the AkMusicQ side menu.
 *
 * AkMusicQ's side-menu layout only has an AMP row for a built-in amp
 * (supportBuiltinAmp). SP1000 reports supportDockAmp=true instead, and its
 * AkSettingsStudio exposes amp power through InputManager's external-dock API.
 */
public final class AmpSideMenuHelper {
    private static final String TAG = "akmusicq_dock_amp_switch";
    private static WeakReference<View> sMenuRoot;
    private static BroadcastReceiver sDockReceiver;

    private AmpSideMenuHelper() {
    }

    /** Add the switch to a freshly inflated menu_side_layout root. */
    public static void install(View root) {
        try {
            if (root == null) {
                return;
            }
            Context context = root.getContext();
            if (context == null) {
                return;
            }
            reorderSwitchRows(root, context);
            Resources resources = context.getResources();
            String pkg = context.getPackageName();
            int ampId = resources.getIdentifier("menu_side_amp_pivot", "id", pkg);
            View ampRow = root.findViewById(ampId);
            if (ampRow == null || ampRow.getVisibility() != View.VISIBLE) {
                return;
            }
            if (root.findViewWithTag(TAG) != null) {
                return;
            }
            int roonSwitchId = resources.getIdentifier("menu_side_roon_switch", "id", pkg);
            View roonSwitch = root.findViewById(roonSwitchId);
            if (roonSwitch == null) {
                return;
            }

            Switch ampSwitch = new Switch(context);
            ampSwitch.setTag(TAG);

            // Create fresh ConstraintLayout.LayoutParams (do NOT use the copy
            // constructor: it shares its ConstraintWidget with the source view,
            // which makes the Roon switch disappear). Match the Roon switch's
            // wrap_content size and right margin, but anchor to the AMP row.
            ViewGroup.LayoutParams sourceParams = roonSwitch.getLayoutParams();
            Object copyParams = sourceParams.getClass()
                    .getConstructor(int.class, int.class)
                    .newInstance(sourceParams.width, sourceParams.height);
            setIntField(copyParams, "endToEnd", 0); // parent
            setIntField(copyParams, "topToTop", ampId);
            setIntField(copyParams, "bottomToBottom", ampId);
            int margin = Math.round(16f * context.getResources().getDisplayMetrics().density);
            ((ViewGroup.MarginLayoutParams) copyParams).setMarginEnd(margin);
            ampSwitch.setLayoutParams((ViewGroup.LayoutParams) copyParams);

            ampSwitch.setOnCheckedChangeListener(new CompoundButton.OnCheckedChangeListener() {
                @Override
                public void onCheckedChanged(CompoundButton buttonView, boolean isChecked) {
                    toggleAmp(buttonView, isChecked);
                }
            });

            ((ViewGroup) root).addView(ampSwitch);
            update(root);
            sMenuRoot = new WeakReference<View>(root);
            registerDockReceiver(context);
        } catch (Throwable error) {
            error.printStackTrace();
        }
    }

    /**
     * v2.12: put the three switch rows (AK Connect, Roon Ready, AMP) at the top,
     * in that order. The remaining rows keep their original relative order:
     * Services -> (File Drop) -> Equalizer -> DAC Filter -> Timer.
     */
    private static void reorderSwitchRows(View root, Context context) {
        try {
            Resources resources = context.getResources();
            String pkg = context.getPackageName();
            int top = resources.getIdentifier("menu_side_top_pivot", "id", pkg);
            int connectPivot = resources.getIdentifier("menu_side_akconnect_pivot", "id", pkg);
            int connectList = resources.getIdentifier("menu_side_akconnect_list_layout", "id", pkg);
            int servicePivot = resources.getIdentifier("menu_side_service_pivot", "id", pkg);
            int fileDropPivot = resources.getIdentifier("menu_side_filedrop_pivot", "id", pkg);
            int roonPivot = resources.getIdentifier("menu_side_roon_pivot", "id", pkg);
            int eqPivot = resources.getIdentifier("menu_side_eq_pivot", "id", pkg);
            int ampPivot = resources.getIdentifier("menu_side_amp_pivot", "id", pkg);
            int dacPivot = resources.getIdentifier("menu_side_dac_filter_pivot", "id", pkg);

            setTopBelow(root, roonPivot, connectList);
            setTopBelow(root, ampPivot, roonPivot);
            setTopBelow(root, servicePivot, ampPivot);
            setTopBelow(root, eqPivot, fileDropPivot);
            setTopBelow(root, dacPivot, eqPivot);
        } catch (Throwable error) {
            error.printStackTrace();
        }
    }

    private static void setTopBelow(View root, int viewId, int aboveId) throws Exception {
        if (viewId == 0 || aboveId == 0) {
            throw new IllegalArgumentException("missing sidebar id");
        }
        View view = root.findViewById(viewId);
        if (view == null) {
            throw new IllegalStateException("missing sidebar view " + viewId);
        }
        Field field = view.getLayoutParams().getClass().getField("topToBottom");
        field.setInt(view.getLayoutParams(), aboveId);
    }

    private static void registerDockReceiver(Context context) {
        if (sDockReceiver != null) {
            return;
        }
        final Context appContext = context.getApplicationContext();
        sDockReceiver = new BroadcastReceiver() {
            @Override
            public void onReceive(Context context, Intent intent) {
                View root = sMenuRoot == null ? null : sMenuRoot.get();
                if (root != null) {
                    AmpSideMenuHelper.update(root);
                }
            }
        };
        IntentFilter filter = new IntentFilter();
        filter.addAction("android.hardware.input.action.EXTERNAL_DOCK_EVENT");
        filter.addAction("android.hardware.input.action.EXTERNAL_DOCK_UPDATE_STATE_EVENT");
        filter.addAction("android.hardware.usb.action.USB_STATE");
        try {
            appContext.registerReceiver(sDockReceiver, filter);
        } catch (Throwable error) {
            sDockReceiver = null;
            error.printStackTrace();
        }
    }

    /** Call from Fragment.onResume() to reflect the current dock/amp state. */
    public static void update(View root) {
        try {
            if (root == null) {
                return;
            }
            View view = root.findViewWithTag(TAG);
            if (!(view instanceof Switch)) {
                return;
            }
            Switch ampSwitch = (Switch) view;
            Object inputManager = root.getContext().getSystemService("input");
            if (inputManager == null) {
                return;
            }
            int state = ((Integer) inputManager.getClass()
                    .getMethod("getExternalDockState")
                    .invoke(inputManager)).intValue();
            ampSwitch.setEnabled(state != 0);
            boolean powered = state == 3; // InputManager.DOCK_STATE_POWERED
            if (ampSwitch.isChecked() != powered) {
                ampSwitch.setChecked(powered);
            }
        } catch (Throwable error) {
            error.printStackTrace();
        }
    }

    private static void toggleAmp(CompoundButton buttonView, boolean isChecked) {
        try {
            Object inputManager = buttonView.getContext().getSystemService("input");
            if (inputManager == null) {
                return;
            }
            Class<?> type = inputManager.getClass();
            int state = ((Integer) type.getMethod("getExternalDockState")
                    .invoke(inputManager)).intValue();
            if (state == 0) {
                update(buttonView.getRootView());
                return;
            }
            if (isChecked && state == 3) {
                return;
            }
            if (!isChecked && state != 3) {
                return;
            }
            Method setter = type.getMethod("setExternalDockPower", boolean.class);
            setter.invoke(inputManager, Boolean.valueOf(isChecked));
        } catch (Throwable error) {
            error.printStackTrace();
        }
    }

    private static void setIntField(Object target, String name, int value) throws Exception {
        Field field = target.getClass().getField(name);
        field.setInt(target, value);
    }
}
