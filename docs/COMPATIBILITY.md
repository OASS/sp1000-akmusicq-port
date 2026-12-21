# Compatibility notes

下面记录 v2.15 相对 SP3000 原版 `AkMusicQ.apk` 的全部已知改动及其原因。所有行号/类名
来自 apktool 3.0.3 + jadx 的反编译结果。

## 1. Install-time changes that cannot be expressed by smali

原 APK 为 Android 10 的 DEX 039、`minSdkVersion=29`、`versionCode=1`。第一步必须改二进制
manifest / DEX 包文件（`scripts/patch_manifest_dex.py`）：

- AndroidManifest 的 `android:minSdkVersion` (res id `0x0101020c`) `29 → 23`；
- AndroidManifest 的 `android:versionCode` (res id `0x0101021b`) `1 → 2`；
- 6 个 DEX 的 magic `dex\n039` → `dex\n035`，重新计算 SHA-1 和 Adler-32；
- 删除旧的 `META-INF/MANIFEST.MF`、`CERT.SF`、`CERT.RSA`，zipalign 4，用 AOSP
  platform key 重签（原 APK 与目标系统共享 UID 的签名必须保持一致）。

apktool 解码后，`apktool.yml` 中要相应设置：

```yaml
sdkInfo:
  minSdkVersion: 23
  targetSdkVersion: 29
versionInfo:
  versionCode: 2
  versionName: 1.0
```

## 2. Why normal installation is blocked

SP1000（build 1730，user/dev-keys 构建，`ro.debuggable=0`）的
`PackageManagerService` 比 AOSP 多了一段验证：

1. `handleStartCopy()`：读取 `PackageInfo.signatures[0]`，解析 X.509 的 Subject DN；
   - 如果 DN 同时含 `CN=ANDROID`、`OU=ANDROID`、`O=ANDROID`（AOSP platform 证书正是
     这三个），并且包名不在 `com.iriver.ak.tidal` / `com.iriver.akdeezer2` /
     `com.dreamus.youtubeplayer` 白名单里，就打印
     `### handleStartCopy() / Invalid APK ###` 并返回 `INSTALL_FAILED_INVALID_APK`。
   - `ro.debuggable!=0` 时该检查关闭；普通生产机是 0，直接 `setprop ro.debuggable 1` 不行。
2. session 安装路径还会被 `PackageInstallerSession.validateInstallLocked` 拦：
   包名必须在 framework 的 `open_app_service_lists` 数组（按地区分 CN/non-CN）中，
   否则抛 `PackageManagerException(-2, "Not apk supported")`。

因为更新必须保留原来的 platform 签名，不能换成自己的证书；改包名则相当于另一个应用。
实际采用的是 App-Update 等价的落盘状态：

- 新 APK：`/data/app/com.iriver.ak.music-1/base.apk`（owner/system，mode 644）；
- `packages.xml`：活动 `package` 的 codePath 改为 `/data/app/com.iriver.ak.music-1`，
  version=2，publicFlags 加 `FLAG_UPDATED_SYSTEM_APP (0x80)`；
- 新增 `<updated-package ... codePath="/system/priv-app/AkMusic" ... />`；
- 重启，PackageManager 扫描后把它识别为 updated system app。

相关脚本：`scripts/register_updated_system_app.py`。
改动前的 `/data/system/packages.xml` 必须先备份。

## 3. Runtime compatibility fixes

### 3.1 DeviceEnvironment

SP1000 的 `android.os.DeviceEnvironment` 只有较旧的设备能力查询。原 AkMusicQ 调用了
SP3000 framework 新增的以下静态方法。为了让启动期不再 `NoSuchMethodError`，
在 smali 中把调用改成 `const/4 vX, 0x0`（寄存器 ≥16 时用 `const/16`）：

| 方法 | 调用点 | SP1000 处理 |
|---|---:|---|
| `supportFirebaseMode()` | 3 | false |
| `supportLevelMeter()` | 1 | false |
| `supportXmosWithUsb()` | 1 | false |
| `supportAkReplyGain()` | 2 | false |
| `supportAudioDAR()` | 4 | false |
| `supportHwDAR()` | 2 | false |
| `supportAkTagEditor()` | 1 | false |
| `supportAkBTSink()` | 1 | false |
| `supportHighDrivingMode()` | 1 | false |

SP1000 存在、保持原样的：`supportLedService()`、`supportMqaSwDecode()`、
`supportAkFtpServer()`、`supportRoonRaat()`、`supportBuiltinAmp()`、
`supportOpenAppService()`。

### 3.2 Java / Android framework APIs added after API 23

| Location | API used | Replacement |
|---|---|---|
| `MediaPlaybackManagerImpl`, `MediaPlaybackService` | `UserManager.isUserUnlocked()` (4 sites) | `const/4 v?, 0x1` — Android 6 没有 locked user storage |
| 10 sites whose smali owner is `Context` + `MainActivity` + `MainFragment` | `Context.createDeviceProtectedStorageContext()` | `move-object dest, receiver` — return the original Context |
| `Utils.getLocaleLanguage` | `Configuration.getLocales().get(0)` | `iget-object ... Configuration->locale` |
| `AkCursorLoader.loadInBackground` | `Cursor.setNotificationUris(ContentResolver, List)` | `nop` (the API 29-only notification URI call is omitted) |
| `HomeGalleryBgHashMap.get` | `Map.getOrDefault(k, 0)` | `Map.get(k)`, if null return 0, else `intValue()` |
| `SortOptionFactory` (8 sites) | `HashMap.replace(k, v)` | `HashMap.put(k, v)` (value was already checked by `containsKey`) |
| `AkNowPlayingDao_Impl.insertList` | `invoke-super ... AkNowPlayingDao->insertList` (interface default) | `invoke-virtual ... deleteAll()` + `insertAll(list)` inline |

All are plain smali edits; see `patches/akmusicq-smali.patch`.

### 3.3 Room DAO detail

`AkNowPlayingDao` is a Room DAO interface with a Java 8 default method:

```java
@Transaction
default void insertList(List<AkNowPlayingEntity> list) {
    deleteAll();
    insertAll(list);
}
```

Room generates `AkNowPlayingDao_Impl.insertList` that wraps `super.insertList(list)` in a
transaction. On Android 6 ART (DEX 035) this throws:

```
IncompatibleClassChangeError: The method ... AkNowPlayingDao.insertList(java.util.List)
was expected to be of type super but instead was found to be of type interface
```

Replacing the `invoke-super` with calls to the generated `deleteAll()` and
`insertAll(list)` makes it a normal invocation again. Nested Room/SQLite transaction is
legal and the outer transaction still supplies the atomicity.

## 4. MediaProvider database migration

SP3000 的 MediaProvider 对 `files` 表添加了 A&K 的 ReplayGain/排序字段。SP1000 的
`/data/data/com.android.providers.media/databases/external.db` 没有。原始 SQL 报错：

```
SQLiteException: no such column: gain_track (code 1)
SELECT ... mqa_samplerate, gain_track, gain_album FROM audio WHERE ...
SQLiteException: no such column: sort_type (code 1)
SELECT ... sort_type FROM audio_playlists ...
```

Migration:

- `ALTER TABLE files ADD COLUMN gain_track REAL DEFAULT 0;`
- `ALTER TABLE files ADD COLUMN gain_album REAL DEFAULT 0;`
- `ALTER TABLE files ADD COLUMN sort_type INTEGER DEFAULT 0;`
- recreate views:
  - `audio_meta`: same column list as before, plus `gain_track, gain_album`;
  - `audio`: same `SELECT * FROM audio_meta LEFT JOIN ...`;
  - `audio_playlists`: insert `A.sort_type` after `A.playlist_order` and select
    `sort_type` from the `files` subquery.

The exact statements are in `patches/mediaprovider.sql`; the script uses SQLite's backup
API so uncheckpointed WAL changes in the local copy are included. Keep a backup of the
original database + WAL + SHM.

## 5. UI bug: empty line in the side menu

`AkSideMenuFragment.onCreateView` hid only the icon and label for File Drop when
`supportAkFtpServer()` was false; the zero-width, `@dimen/side_menu_list_item_height`
tall pivot View (`menu_side_filedrop_pivot`) was never hidden. In the
ConstraintLayout, `Roon Ready` and everything below start below that View, producing one
empty row.

The patch adds:

```smali
invoke-virtual {v9, v15}, Landroid/view/View;->setVisibility(I)V
```

after `textFtp.setVisibility(v15)` where `v9` is `menu_side_filedrop_pivot` and `v15`
is the same 0/GONE value used for the children. Because ConstraintLayout treats a GONE
view as a point, the subsequent rows collapse upwards automatically.

Other visibility branches checked:

- Roon (`menu_side_roon_pivot`), Builtin Amp (`menu_side_amp_pivot`) — pivot is already
  hidden together with children in the original code.
- ReplayGain list/toolbar icons — default `android:visibility="gone"` in the layouts.
- DAR/ReplayGain player text — hidden with `alpha = 0.0f`, not a row container.
- `MODE_SINGLE_EDIT_MENU_ENABLE` — BrowserFileListAdapter uses `basic_browser_list_item`,
  whose `layout_single_edit_icon` is `gone` by default; other adapters use their own
  visibility logic.

No second “hidden children, visible parent” case was found.

## 6. Disabled SP3000-only features

These are not implemented or validated on SP1000:

- Firebase analytics / Firebase mode
- Level meter
- XMOS with USB
- AK ReplyGain
- Audio DAR / HW DAR
- AK Tag Editor
- AK BT Sink
- High Driving Mode

Do not enable them by just flipping a compile-time false; their framework APIs and
hardware support are not present on SP1000.

## 7. v2.10/v2.11: SP1000 dock AMP sidebar entry and power switch

SP1000 reports `DeviceEnvironment.supportBuiltinAmp() == false` but
`supportDockAmp() == true`. Its own AkSettingsStudio has an Amp screen at action
`com.iriver.settings.AMP_SETTINGS` (`Settings$AmpSettingsActivity`) with AMP power,
Low Gain / High Gain, AMP LED and version. The SP3000 side-menu AMP row instead
called `com.iriver.settings.BIAS_SETTINGS` and was hidden by supportBuiltinAmp().

Changes in `AkSideMenuFragment` / `AkSideMenuFragment$2`:

- visibility gate: `DeviceEnvironment.supportBuiltinAmp()` →
  `DeviceEnvironment.supportDockAmp()`;
- click action for AMP: `com.iriver.settings.BIAS_SETTINGS` →
  `com.iriver.settings.AMP_SETTINGS` (the existing SP1000 AmpSettings screen opens).

New `AmpSideMenuHelper` (source in `scripts/ampsupport/...`; smali is included in the
patch) adds a `Switch` programmatically after inflating `menu_side_layout`:

- No `resources.arsc`/layout XML rebuild: find the views via
  `Resources.getIdentifier("menu_side_amp_pivot", "id", packageName)` and
  `menu_side_roon_switch`;
- create `new Switch(context)`, tag it;
- create fresh `ConstraintLayout.LayoutParams(width, height)` via reflection from the
  Roon switch size, set `endToEnd=0` (parent), `topToTop=bottomToBottom=ampPivotId`,
  and 16dp `endMargin` (same as Roon switch). Do **not** use the LayoutParams copy
  constructor: it shares `ConstraintWidget` with the source switch and removes the
  Roon switch from the layout;
- state from `InputManager.getExternalDockState()`:
  `0` → disabled/unchecked, `3` (DOCK_STATE_POWERED) → checked; enabled for state != 0.
  This matches AkSettingsStudio's `AmpSettings` logic/`AMP_POWER` switch;
- user toggle calls `InputManager.setExternalDockPower(boolean)` via reflection
  (these SP1000 methods are public at runtime but not in the public SDK stubs);
- on resume `update(getView())` refreshes state; a process-lifetime receiver for
  `EXTERNAL_DOCK_EVENT`, `EXTERNAL_DOCK_UPDATE_STATE_EVENT`, `USB_STATE` refreshes it
  when the dock state changes while the app is open (v2.11).

Validation: tapping AMP opens `com.iriver.settings/.Settings$AmpSettingsActivity`
(SP1000 AMP page showing AMP, Low Gain, High Gain, AMP LED, Version Unknown).
With no AMP attached, `getExternalDockState()` is 0; the sidebar switch is therefore
disabled/unchecked in the test screenshot. The actual on/off transition with a
physical dock AMP has not been hardware-tested.

## 8. v2.12: switch rows moved to the top

`AmpSideMenuHelper.reorderSwitchRows()` runs at the start of `install()` (after the
menu layout has been inflated) and changes only `topToBottom` on five existing
`ConstraintLayout.LayoutParams`:

| View | Before | v2.12 |
|---|---|---|
| `menu_side_roon_pivot` | `menu_side_filedrop_pivot` | `menu_side_akconnect_list_layout` |
| `menu_side_amp_pivot` | `menu_side_eq_pivot` | `menu_side_roon_pivot` |
| `menu_side_service_pivot` | `menu_side_akconnect_list_layout` | `menu_side_amp_pivot` |
| `menu_side_eq_pivot` | `menu_side_roon_pivot` | `menu_side_filedrop_pivot` |
| `menu_side_dac_filter_pivot` | `menu_side_amp_pivot` | `menu_side_eq_pivot` |

The AK Connect Library/Speaker panel stays below AK Connect and is still GONE when
AK Connect is off. The Timer row is unchanged (`topToBottom` = DAC Filter).
Result: **AK Connect → Roon Ready → AMP → Services → Equalizer → DAC Filter →
Timer Settings**. No resource table or layout XML change was needed. Verified on
device with AK Connect on and off; see `docs/images/07-amp-sidebar-v2.12.png`.

## 9. v2.13: Back key while the side drawer is open

Symptom: after opening the sidebar on v2.12, KEYCODE_BACK did nothing. Logcat showed
only `SoftKeyboard: ### onKeyDown ### keyCode : 4`, with no
`MainActivity.onKeyDown` / `onBackPressed` line. After closing the drawer with the
X button, the same KEYCODE_BACK reached MainActivity normally.

Root cause is the app's own drawer-lock logic, not an Android 6 API shim:

- `NavigationViewContainer.onDrawerStateChanged(newState == 0)` calls
  `setDrawerLockMode(2, GravityCompat.START)` after the drawer opens (2 =
  `LOCK_MODE_LOCKED_OPEN`), and `onDrawerOpened` calls `setSlideLockMode(true)`.
- `androidx.drawerlayout.widget.DrawerLayout.onKeyDown` consumes BACK whenever
  `hasVisibleDrawer()` is true (it calls `event.startTracking()` and returns true),
  so the key never bubbles to `Activity.onKeyDown` → `onBackPressed`.
- `DrawerLayout.onKeyUp` only calls `closeDrawers()` when
  `getDrawerLockMode(visibleDrawer) == 0`. With lock mode 2 it returns true without
  closing, leaving the open drawer stuck. The existing
  `MainActivity.onBackPressed()` branch `isDrawerOpen(START) → closeDrawer(START)`
  was unreachable.

Fix (smali only, `CustomDrawerLayout`, no resources changed): override
`onKeyDown(int, KeyEvent)` and `onKeyUp(int, KeyEvent)` to return `false`. The key
then bubbles to `MainActivity.onKeyDown` / `onBackPressed`, whose existing logic
closes START with `closeDrawer(START)` and keeps the special END path
(`AkNowPlayingViewManager.close()` with its state cleanup). `DrawerLayout`'s own
lock-gated back handling is bypassed only in this app's `CustomDrawerLayout`
subclass; other keys still reach Activity.

Verified on v2.13: logging showed
`MainActivity ### onBackPressed ### isDrawerOpen[START]: true -> closeDrawer`
and the sidebar closed; album detail → BACK returned to the gallery; the expanded
Now Playing → BACK collapsed it; the AMP settings page → BACK returned to AkMusic.

## 10. v2.14: Back on the top-level library page returns to Home Gallery

The "library" opened from the top-right list button is page 1 of `mHomePager`
(`HomeGalleryTopFragment` is page 0, `MainFragment` is page 1). On v2.13, BACK from
that page called `postEventBackKey()` but no handler changed the page: top fragments
only exit edit mode for event 100. There was no page-1 → page-0 branch in
`MainActivity.onBackPressed()`.

Fix: after the final `postEventBackKey()` call in `MainActivity.onBackPressed()`,
if all of the following hold, call `changeHomeIndex(0)`:

- `findFragmentById(R.id.contents_fragment) == null` (no sub-depth page);
- `findFragmentById(R.id.search_content) == null` (search not open);
- `getMenuListMode() == 0` (local library, not DLNA menu);
- `HomeGalleryFactory.getInstance(this).getHomeGalleryUseState() == 1`
  (same condition as the existing logo-click return-to-gallery action).

When page 0 is already showing, `changeHomeIndex(0)` is a no-op. Existing
drawer/Now Playing/album-detail paths before this code are unchanged.
Verified on device: gallery → top-right list → Songs library → BACK → gallery.

## 11. v2.15: Playlist members view (`audio_playlists_map_info`)

Symptom: Playlists tab showed summary cards/counts but opening a user playlist was empty.
Logcat contained:

```
SQLiteException: no such column: gain_track ... while compiling:
SELECT _id,... samplerate, bitdepth, gain_track, gain_album
FROM audio_playlists_map_info WHERE (playlist_id = 6895) ORDER BY play_order
```

`PlaylistMemberListLoader.loadInBackground()` catches the exception and returns null.
The initial migration updated `audio_meta`, `audio` and `audio_playlists` but not
`audio_playlists_map_info`, which the original SP1000 schema defined as:

```
SELECT A._id, A._data, A.audio_id, B._id as audio_rid, ... B.bitdepth
FROM audio_playlists_map AS A LEFT JOIN files AS B ON A._data = B._data
```

v2.15 recreates this view with the original 20 columns and adds:
`B.title_key`, `C.artist_key`, `D.album_key`, `B.gain_track`, `B.gain_album`,
`B.sort_type`, while left-joining files/artists/albums by the same keys.
`patches/mediaprovider.sql` includes it for fresh migrations;
`patches/mediaprovider-playlist-members.sql` is the incremental version and
`scripts/media_db_migrate.py` chooses it when the files columns already exist.

Operational note from the device: after writing the DB and removing WAL/SHM, reboot
before starting the app. In one attempt without reboot, MediaProvider logged
`fromVersionCopy: 0 toVersion: 811` and ran its update scripts (recreating all views
with the stock SP1000 definitions and leaving files with one row); the full migrated DB
from the backup had to be written again, followed by reboot. After reboot, reading the
DB showed user_version 811, files=9124 rows and mapinfo counts Playlist1=8,
Playlist2=17. The playlist then showed its 17 songs on screen.
