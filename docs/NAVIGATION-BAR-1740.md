# SP3000 three-key navigation bar on SP1000 (v2.25, build 1740)

The SP3000 has a bottom, on-screen three-key navigation bar. SP1000 has only
A&K's floating round Back overlay, not this bar. v2.17 added the SP3000 bar;
v2.18 makes it system-wide instead of AkMusicQ-only.

## Icons and layout

The icons are the **exact original SP3000 assets that are still bundled in the
AkMusicQ APK** (unused by the port before v2.17):

- `btn_common_navi_service_n/p.png` (four circles) — 0x7f0800b9 / 0x7f0800ba
- `btn_common_navi_home_n/p.png` (house) — 0x7f0800b7 / 0x7f0800b8
- `btn_common_navi_back_n/p.png` (left chevron) — 0x7f0800b5 / 0x7f0800b6

They match the three icons in the SP3000 instruction book (pages 18/21). The
bar is 52dp high on a black background, with three equal touch areas;
normal and pressed PNGs are used through a programmatic `StateListDrawable`.

## Implementation (v2.18)

- New class `com.iriver.ak.music.AkNavBar` (source under
  `scripts/navbar/com/iriver/ak/music/AkNavBar.java`, compiled to
  `classes7.dex`). It is installed from `MainActivity.onCreate()` after
  `initialize()`.
- v2.17 added the bar to `MainActivity`'s `android.R.id.content`, so it vanished
  as soon as another Activity (Services, Settings) was on top. **v2.18 adds it
  with `WindowManager.addView()` as a `TYPE_SYSTEM_ALERT` window named
  `AkMusicQNavBar`.** The system-UID/platform-signed app already has the granted
  `SYSTEM_ALERT_WINDOW` permission, so the overlay survives Activity changes.
  Its WindowManager layout is MATCH_PARENT x 52dp, gravity bottom, with
  `FLAG_NOT_FOCUSABLE | FLAG_LAYOUT_IN_SCREEN | FLAG_NOT_TOUCH_MODAL`.
- The MainActivity root still gets a 52dp bottom margin, so AkMusicQ's own
  content is not covered. Other apps are not inset (their bottom 52dp can be
  under the bar); the screens checked (Services, Settings) remain usable.
- **Services** starts the launch intent for `com.iriver.openservice` (the
  SP3000 Open APP / service list; same destination as the side-menu
  `gotoOpenServiceManager()`).
- **Home** starts MainActivity itself with `FLAG_ACTIVITY_SINGLE_TOP`.
  MainActivity is `singleTask`, so that runs its existing `onNewIntent` Home
  path: closes drawers, posts event 120, closes open views, and returns to the
  configured home page. This works from Services and Settings too.
- **Back** injects a global KEYCODE_BACK down+up with
  `InputManager.injectInputEvent(..., 0)` called through reflection. It is not a
  call into MainActivity anymore, so it navigates whichever Activity is on top.
  On the device logcat: `AkNavBar: back inject down=true up=true`.
- The overlay lives in the AkMusicQ process. Force-stopping/killing that process
  removes it until AkMusicQ is opened again. It is not a SystemUI component.

## SP1000 floating Back overlay

SP1000 draws a separate round Back button from SystemUI (a
`TYPE_SYSTEM_ALERT` window, not part of AkMusicQ). After the activity content
moved up by the 52dp bar, that overlay sat on top of the mini player's
next-track button. Setting:

```sh
adb shell settings put system virtual_back_enabled 0
```

removes the old floating overlay. The setting persisted across a reboot and
the new bar remained. To restore the floating button:

```sh
adb shell settings put system virtual_back_enabled 1
```

The app itself does not change this setting; if the overlay comes back, set it
to 0 again (or change it in the SP1000 settings if that toggle is present).

## Verified on build 1740

v2.17 checks:

- After installing and rebooting: the bar renders. UI dump:
  Services [0,1176][240,1280], Home [240,1176][480,1280],
  Back [480,1176][720,1280].
- Services tap → `com.iriver.openservice/.OpenServiceActivity`; system Back
  returns to AkMusicQ. Home with side drawer open and from album detail returns
  to the home gallery. Back from album detail and from the top-level Songs
  library returns to the gallery.
- `virtual_back_enabled` was set to 0; screenshot:
  `docs/images/11-v217-navbar-home.png`.

v2.18 global checks:

- `dumpsys window windows` lists a separate `Window{... u0 AkMusicQNavBar}` and
  `mCurrentFocus` stays the Activity below it.
- Services screen → bar is visible; tap Back → focus returns to AkMusicQ.
  `docs/images/13-v218-global-nav-services.png`.
- Settings screen → bar is visible; tap Back → AkMusicQ; reopen Settings, tap
  Home → AkMusicQ. `docs/images/14-v218-global-nav-settings.png`.
- With AkMusicQ on top: album detail → tap Back → gallery (global injected Back
  still drives MainActivity's onBackPressed).
- After reboot the bar is present and `virtual_back_enabled` is still 0.
- Not tested on build 1730 by the author this round.

## v2.19 icon proportion fix

Reference (the supplied 1200×900 product image) downscaled to 720×1280 gives icon
content sizes of **36×36 Services, 36×40 Home, 23×38 Back**. v2.18 used
`FIT_CENTER`, which upscaled the original 68×68 xhdpi drawable to the 104px bar
height: measured 54×60 / 54×60 / 35×58, about 1.5× too large. v2.19 sets
`ImageView.ScaleType.CENTER`, so the drawable renders at its intrinsic 68px canvas
size while the touch regions remain the full thirds (0..240, 240..480, 480..720).
Measured on `docs/images/15-v219-icon-proportions.png`: 36×36, 36×40, 23×38.
Bar height (52dp), centers and global behavior are unchanged from v2.18.

## v2.22 global bottom inset (content no longer covered)

v2.18-v2.19's `TYPE_SYSTEM_ALERT` bar was global, but other apps did not reserve
space for it, so the bottom 52dp of Settings/Services were underneath the bar.
From the app (system UID) v2.22 runs:

```sh
wm overscan 0,0,0,52
```

Android 6 then applies nested window insets; on Settings/OpenService this gives
104px of bottom inset (`android:id/content` bottom becomes 1176) so content ends
exactly at the bar's top. Overscan 104 gave 3x on AkMusicQ (content 968), so 52
(= bar px / 2) is the calibrated value. The overlay's WindowManager layout gets
`y = -52` (at overscan 52), giving its frame `[0,1176][720,1280]` instead of
`[0,1245][720,1349]`.

Verified on 1740: Settings content bottom 1176 and Services page sit above the
bar; Settings/Services screenshot no longer cuts the lowest row. Home/Back still
work after the inset. AkMusicQ's own AppCompat content gets a third inset layer:
its content ends at 1124, i.e. ~52px extra gap above the bar (not covered).
`wm overscan reset` removes the inset. The setting is re-applied at app startup
after reboot; if the app is force-stopped the overscan remains until reset/reboot
while the overlay window disappears.

## v2.23 per-Activity inset switching (no gap in AkMusicQ, no cover elsewhere)

v2.22's global overscan left an extra 52px gap above the bar inside AkMusicQ,
because AppCompat consumes 3x the overscan value while Settings consumes 2x.
v2.23 registers `ActivityLifecycleCallbacks` from AkNavBar and switches:

- AkMusicQ resumed: `wm overscan reset`, `drawer_layout` bottomMargin=104px,
  nav window `lp.y=0` → frame [0,1176][720,1280], content bottom 1176 — the
  original no-gap layout.
- AkMusicQ paused (Services/Settings on top): `wm overscan 0,0,0,52`,
  bottomMargin=0, `lp.y=-52` → same frame [0,1176][720,1280], Settings/
  OpenService content bottom 1176.

Verified on 1740: after boot, AkMusicQ drawer bounds [0,0][720,1176] and no
gap; opening Settings gave overscan(0,0,0,52) and Settings content bottom 1176;
tapping overlay Back returned to MainActivity, overscan was reset and the home
screen was no-gap again; Services page also ended above the bar. Screenshots:
`images/19-v223-no-gap-home.png`, `images/20-v223-no-overlap-settings.png`.

## v2.24 fixed inset: no vertical jumping

v2.23's onPause/onResume switched the display overscan. While the `wm overscan`
command was in flight and before `lp.y` changed, the nav window moved briefly by
52px; that caused the up/down jump the user saw on transitions.

v2.24 keeps `wm overscan 0,0,0,52` permanently and calls
`action_bar_root.setFitsSystemWindows(false)` (view id 0x7f090033). That stops
AppCompat from consuming a second, extra inset layer, so AkMusicQ now ends at
1176 too: `action_bar_root` [0,0][720,1176], `android:id/content` [0,0][720,1176],
`drawer_layout` [0,0][720,1176], player title at y=1070 (same as the original
no-gap layout). With the overscan fixed, the window y stays -52 and the bar frame
stays [0,1176][720,1280]: no movement when opening Settings/Services or returning.

Verified 1740: home drawer bottom 1176, Settings content bottom 1176, entering
and leaving Settings keeps overscan (0,0,0,52) and the same frame; Back returns
to no-gap home. Screenshots: `images/21-v224-fixed-inset-home.png`,
`images/22-v224-fixed-inset-settings.png`.


## v2.25 navigation-key latency fix

v2.24 still registered ActivityLifecycleCallbacks and called `applyHostState(true)`
on every resume, which spawned `/system/bin/wm overscan 0,0,0,52` and waited for
it with `Process.waitFor()` on the main thread even though the value was already
52. Logcat proved the stall: injected Back 06:29:50.550, wm-overscan log
06:29:51.410 (~860ms).

v2.25 deletes the lifecycle callbacks and applyHostState; `wm overscan` runs once
per process in install(). After Back from Settings, logcat has only
`AkNavBar: back inject down=true up=true` and focus polling after the input command
returned improved from ~765ms to ~93ms. No geometry changed: after return,
`drawer_layout` bottom=1176, overscan stays (0,0,0,52).
