# SP3000 three-key navigation bar on SP1000 (v2.17, build 1740)

The SP3000 has a bottom, on-screen three-key navigation bar. SP1000 has only
A&K's floating round Back overlay, not this bar. v2.17 adds the SP3000 bar.

## Icons and layout

The icons are the **exact original SP3000 assets that are still bundled in the
AkMusicQ APK** (unused by the port before v2.17):

- `btn_common_navi_service_n/p.png` (four circles) — 0x7f0800b9 / 0x7f0800ba
- `btn_common_navi_home_n/p.png` (house) — 0x7f0800b7 / 0x7f0800b8
- `btn_common_navi_back_n/p.png` (left chevron) — 0x7f0800b5 / 0x7f0800b6

They match the three icons in the SP3000 instruction book (pages 18/21). The
bar is 52dp high on a black background, with three equal touch areas;
normal and pressed PNGs are used through a programmatic `StateListDrawable`.

## Implementation

- New class `com.iriver.ak.music.AkNavBar` (source under
  `scripts/navbar/com/iriver/ak/music/AkNavBar.java`, compiled to
  `classes7.dex`). It is installed from `MainActivity.onCreate()` after
  `initialize()`.
- The bar is added to `android.R.id.content` with bottom gravity. The activity
  root (`drawer_layout`) gets a bottom margin of the same 52dp so the mini
  player and Now Playing controls are not covered. The bar stays visible over
  drawers and the Now Playing page.
- **Services** starts the launch intent for `com.iriver.openservice` (the
  SP3000 Open APP / service list; same destination as the side-menu
  `gotoOpenServiceManager()`).
- **Home** starts MainActivity itself with `FLAG_ACTIVITY_SINGLE_TOP`.
  MainActivity is `singleTask`, so that runs its existing `onNewIntent` Home
  path: closes drawers, posts event 120, closes open views, and returns to the
  configured home page.
- **Back** calls the activity's `onBackPressed()`, so the v2.13/v2.14 back
  changes (drawer, Now Playing, album detail, top-level library → gallery)
  all apply.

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

- After installing v2.17 and rebooting: the bar renders. UI dump:
  Services [0,1176][240,1280], Home [240,1176][480,1280],
  Back [480,1176][720,1280].
- Services tap → top focus becomes
  `com.iriver.openservice/.OpenServiceActivity`; system Back returns to AkMusicQ.
- Home tab (with side drawer open) → drawer closes and the Home page updates;
  Home tab from album detail → returns to the home gallery.
- Back tab on album detail → gallery; Back tab on top-level Songs library → gallery.
- `virtual_back_enabled` was set to 0; screenshot:
  `docs/images/11-v217-navbar-home.png`. After reboot the setting remained 0
  and the bar and next-track button remained visible/unobscured.
- Not tested on build 1730 by the author this round.
