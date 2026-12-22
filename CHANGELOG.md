# Changelog

## v2.25 — 2026-12-22 (remove the navigation-key latency)

- v2.24 still registered `ActivityLifecycleCallbacks` and called
  `applyHostState(true)` on every return to AkMusicQ. Although overscan was
  already 52, that path still spawned `/system/bin/wm overscan 0,0,0,52` and
  blocked on `Process.waitFor()` on the main thread. Measured: injected Back at
  06:29:50.550, `wm overscan` log at 06:29:51.410 → ~860 ms stall.
- v2.25 removes the lifecycle callbacks and applyHostState entirely.
  `wm overscan 0,0,0,52` is run once per process in install(); returning from
  Settings to AkMusicQ now logs only `back inject down=true up=true` (no
  `wm overscan` on the resume path). Focus poll after the input command returned
  dropped from ~765 ms to ~93 ms.
- Fixed inset, `action_bar_root.setFitsSystemWindows(false)`, geometry (1176),
  icon sizes and key functions are unchanged from v2.24.

## v2.24 — 2026-12-22 (fixed inset, no vertical jumping)

- v2.23 toggled overscan on Activity pause/resume. After the `wm overscan` command
  changed the display size but before `lp.y` was updated the nav window briefly
  moved by 52px (up/down jump during transitions).
- v2.24 stops toggling overscan entirely: `wm overscan 0,0,0,52` stays active.
  To remove the extra 52px AppCompat used to create the AkMusicQ gap, it calls
  `action_bar_root.setFitsSystemWindows(false)`. Now AkMusicQ, Settings and
  Services all have content bottom 1176, exactly above the nav frame
  [0,1176][720,1280].
- Verified 1740: drawer_layout [0,0][720,1176] with no gap and no overscan change
  when entering Settings; Settings content bottom 1176; Back to AkMusicQ content
  still 1176; `wm overscan stays (0,0,0,52)` throughout. The bar no longer moves.

## v2.23 — 2026-12-22 (per-Activity inset switching)

- v2.22's global overscan left an extra 52px gap above the bar inside AkMusicQ
  (AppCompat consumes 3x the overscan value vs Settings' 2x). User asked for the
  original no-gap AkMusicQ layout while keeping other apps unobscured.
- AkNavBar now registers ActivityLifecycleCallbacks. In MainActivity (resumed):
  `wm overscan reset`, drawer_root bottomMargin=104px, overlay y=0 → window
  [0,1176][720,1280]; content bottom 1176, no gap. On pause (another app on top):
  overscan becomes `0,0,0,52`, bottomMargin=0, overlay y=-52 → still
  [0,1176][720,1280], Settings/OpenService content bottom 1176.
- Verified on 1740: initial home content bottom 1176; Settings content bottom
  1176 at overscan52; Back to AkMusicQ resets overscan and restores no-gap home;
  Services page content above bar; Home/Back still work.

## v2.22 — 2026-12-22 (global bottom inset)

- v2.18-v2.19's overlay bar covered the bottom 52dp of other apps (Services / Settings).
  v2.22 sets a global `wm overscan 0,0,0,52` from AkMusicQ at startup. On SP1000
  Android 6 this gives Settings/OpenService a 104px bottom inset (its content ends at
  1176), exactly above the bar.
- The same overscan is applied again by the app after reboot; `AkMusicQ` itself ends up
  with an extra ~52px gap above the bar because its AppCompat content consumes another
  inset layer. No app's bottom content is covered anymore.
- The system-alert nav window gets `lp.y = -52` at overscan 52 so its frame is exactly
  [0,1176][720,1280] (verified via `dumpsys window windows`).
- Verified on 1740: Settings screenshot/content bounds end at 1176, Services too;
  Home and Back still work from Settings/Services after the inset change.
- To undo the inset: `adb shell wm overscan reset`.

## v2.19 — 2026-12-22 (nav icon proportions)

- The reference SP3000 screenshot has icon content of 36×36 (Services), 36×40 (Home)
  and 23×38 (Back) at 720×1280. v2.18 was using `FIT_CENTER`, which upscaled the
  original 68×68 xhdpi drawable to the 104px bar height and showed approximately
  54×60 / 54×60 / 35×58 — about 1.5× too large.
- Changed the ImageView scale type to `CENTER`: the original drawable now draws at
  its intrinsic 68px canvas size (content 36×36 / 36×40 / 23×38) with the same
  three-center touch areas (0..240, 240..480, 480..720).
- Measured on the device screenshot `docs/images/15-v219-icon-proportions.png`.
  Global overlay, Services/Home/Back actions and 52dp bar height are unchanged
  from v2.18.

## v2.18 — 2026-12-22 (nav bar is system-wide)

- v2.17's bar was attached only inside MainActivity's `android.R.id.content`, so it
  disappeared in Services, Settings and other activities. v2.18 adds the same bar
  as a `TYPE_SYSTEM_ALERT` window (SYSTEM_ALERT_WINDOW is already granted to the
  system-UID app) named `AkMusicQNavBar`.
- The Back key now injects a global KEYCODE_BACK down/up pair via
  `InputManager.injectInputEvent` (reflection; returns true on the device), so it
  navigates the top activity, including Settings and OpenService. Home still calls
  MainActivity's singleTask onNewIntent path; Services still opens
  `com.iriver.openservice`.
- Verified on build 1740: bar visible over OpenServiceActivity and Settings;
  overlay Back from Settings→AkMusicQ, OpenService→AkMusicQ, and album detail→gallery;
  Home from Settings→AkMusicQ; `AkNavBar: back inject down=true up=true` in logcat.
- Limit: the overlay lives in the AkMusicQ process. Force-stopping/killing the app
  removes it until AkMusicQ is opened again; it is not part of SystemUI.
- Screenshots: `docs/images/13-v218-global-nav-services.png`,
  `docs/images/14-v218-global-nav-settings.png`.

## v2.17 — 2026-12-22 (SP3000 bottom navigation keys)

- Adds the SP3000 three-button bottom bar with the original bundled icons:
  Services (four circles), Home (house) and Back (left chevron), including pressed states.
- `Services` launches `com.iriver.openservice`; `Home` delivers the singleTask
  `onNewIntent` Home path; `Back` calls `MainActivity.onBackPressed()`.
- The 52dp bar is added to `android.R.id.content` and the activity root gets a matching
  bottom margin, so the mini player and Now Playing controls are not covered.
- Tested on build 1740: bar renders after cold boot; Services opens OpenServiceActivity;
  Home closes the drawer and returns from album detail to gallery; Back works from album
  detail and from the top-level Songs page.
- Set `system.virtual_back_enabled=0` to remove SP1000's separate SystemUI floating Back
  overlay; once content moved up it otherwise overlapped the next-track button. This is
  a system setting and persists across reboot; set it back to 1 to restore the old
  floating button. See `docs/NAVIGATION-BAR-1740.md`.

## v2.16 — 2026-12-22 (app-side schema independence)

- The ported AkMusicQ no longer needs the `files.gain_track` / `files.gain_album` /
  `files.sort_type` columns or the rebuilt MediaProvider views. All projection
  arrays and the current-song projection now select `0 AS gain_track` /
  `0 AS gain_album`; the playlist-bucket `sort_type` projection is `0 AS sort_type`.
  This preserves the original SP1000 build 1730/1740 MediaProvider schema.
- Stubbed `DBQueryManager.isGainTypeOfFilePath()` to return false. The only consumers
  of the zero-valued fields are ReplayGain/format-icon paths that are already disabled
  on SP1000.
- This makes the v2.15 MediaProvider migration obsolete. It also fixes the empty
  Songs / Playlists after a manual media rescan: a rescan that resets the DB schema
  back to stock no longer breaks the app.
- Tested on 1740 with a post-rescan stock-schema DB (files 65 cols, no gain fields,
  user_version 811, 2909 rows): Songs list populated and a track played without
  errors; no DB migration was applied.

## v2.15 — 2026-12-22 (database migration only; APK remains v2.14)

- **修复“打开播放列表里面没有歌曲”。** Logcat:
  `SQLiteException: no such column: gain_track` while compiling
  `SELECT ... gain_track, gain_album FROM audio_playlists_map_info WHERE playlist_id=...`.
  The first migration fixed `audio_meta`, `audio` and `audio_playlists` but missed the
  `audio_playlists_map_info` view used by `PlaylistMemberListLoader`.
- `patches/mediaprovider.sql` now recreates `audio_playlists_map_info` with
  `gain_track`, `gain_album` (plus `title_key`, `artist_key`, `album_key`, `sort_type`).
  `patches/mediaprovider-playlist-members.sql` is the incremental version for an
  already-migrated DB; `scripts/media_db_migrate.py` auto-detects which one to use.
- Applied to the device copy, removed old WAL/SHM, rebooted (MediaProvider otherwise
  ran `updateDatabase` from version 0 and reverted the views), and verified Playlist2
  shows 17 songs and Playlist1 8 songs. APK hash is unchanged from v2.14.

### build 1740 (1.74) revalidation — 2026-12-22 (no code change)

- 1.73→1.74 OTA with the port installed kept `/data`: `pm path` still returned the
  data-app. A factory reset cleared it and restored stock AkMusic.
- After factory reset, fresh 1740 `packages.xml` and `external.db` were read back:
  the stock AkMusic APK and the MediaProvider schema matched 1730, so the existing
  scripts were rerun against the fresh 1740 files (not old snapshots).
- Reinstall succeeded: data-app loaded as versionCode 2 / UPDATED_SYSTEM_APP; Now
  Playing played from 0:02 to 0:40 with AudioFocus, screenshot
  `docs/images/09-1740-reinstall-nowplaying.png`.
- Audio-stream A/B: captured the REMOTE_SUBMIX output of stock 1740 and the port
  playing the same `Heart To Heart` (16-bit/44.1kHz FLAC); both aligned captures
  matched the decoded source FLAC bit-for-bit on both stereo channels
  (max abs diff 0). Details: `docs/AUDIO-STREAM-TEST-1740.md`.

## v2.14 — 2026-12-22

- **修复曲库页面按 BACK 无反应。** 点击右上角列表按钮进入的 Songs / Album / Artist /
  Genre / Playlists 曲库是 Home ViewPager 的第 2 页（page 1）；该页面顶层
  `MainFragment`/各 top fragment 的 `onEventBackKey(100)` 只处理编辑模式等局部状态，
  没有“回到 Gallery”的动作，所以事件被消费但没有界面变化。
- 在 `MainActivity.onBackPressed()` 最后的 `postEventBackKey()` 之后增加回退：
  当 `contents_fragment`、`search_content` 都为空、`getMenuListMode()==0` 且
  `HomeGalleryFactory.getHomeGalleryUseState()==1` 时调用 `changeHomeIndex(0)`。
  已经在 Gallery(page 0) 时它是 no-op；有 contents/search 子页面时不触发，
  保留原来的返回逻辑。
- 实测：v2.14 画廊点右上角列表按钮 → Songs 曲库 → BACK → 回到封面画廊。
  侧边栏、专辑详情、Now Playing 的 BACK 修复保持不变。

## v2.13 — 2026-12-22

- **修复返回键：侧边栏打开时按 BACK 无反应。**
  原因是打开后 `NavigationViewContainer` 把侧栏锁为 `LOCK_MODE_LOCKED_OPEN`（2），
  而 `DrawerLayout.onKeyDown` 只要看到可见抽屉就吞掉 BACK；`onKeyUp` 又只在
  lockMode 为 0 时才调用 `closeDrawers()`，所以键被消费但抽屉不会关，
  `MainActivity.onBackPressed()` 里的 `isDrawerOpen(START) → closeDrawer` 分支
  根本无法执行。这不是这次 Android 6 兼容性改动造成的。
- 在 app 自己的 `CustomDrawerLayout` 里覆盖 `onKeyDown` / `onKeyUp` 返回 `false`，
  把 BACK 交还 Activity 的原有 `onBackPressed()`。这样侧边栏（START）由原有
  `closeDrawer(START)` 关闭；Now Playing 等路径也仍走原有逻辑。
- 实测：v2.13 打开侧边栏按 BACK 可关闭；专辑详情 → BACK 回画廊；
  展开的 Now Playing → BACK 收起；AMP 设置页 → BACK 返回 AkMusic。

## v2.12 — 2026-12-22

- **侧边栏排序**：把三个带开关的行移到最上面，顺序为
  **AK Connect → Roon Ready → AMP**；其余保持原相对顺序：
  Services → (File Drop) → Equalizer → DAC Filter → Timer Settings。
- 在 `AmpSideMenuHelper.reorderSwitchRows()` 中运行时改写 ConstraintLayout 的
  `topToBottom` 约束（`roon_pivot→akconnect_list_layout`、`amp_pivot→roon_pivot`、
  `service_pivot→amp_pivot`、`eq_pivot→filedrop_pivot`、`dac_filter_pivot→eq_pivot`），
  不需要重新编译资源表。AK Connect 的 Library/Speaker 面板仍跟随 AK Connect 行；
  关闭 AK Connect 时面板收起，三个开关行仍然置顶且紧凑（实机截图 07）。

## v2.11 — 2026-12-22

- AMP 侧边栏开关增加 dock/USB 广播监听
  （`EXTERNAL_DOCK_EVENT`、`EXTERNAL_DOCK_UPDATE_STATE_EVENT`、`USB_STATE`），
  连接/断开 AMP 或切换供电时无需重启 AkMusic 就能刷新开关状态。
- 保留 `onResume()` 的状态刷新，以及无 AMP 连接时禁用开关的行为
  （与 SP1000 自带 AMP 设置页一致）。

## v2.10 — 2026-12-22

- **SP1000 dock AMP 侧边栏支持**：
  - SP1000 的 `DeviceEnvironment.supportBuiltinAmp()` 为 false，但
    `supportDockAmp()` 为 true；侧边栏 AMP 行的显示条件改用 `supportDockAmp()`。
  - 点击 AMP 行从 SP3000 的 `com.iriver.settings.BIAS_SETTINGS` 改为 SP1000 的
    `com.iriver.settings.AMP_SETTINGS`，打开已有的 `AmpSettingsActivity`。
  - 通过 `AmpSideMenuHelper` 在运行时给菜单创建 `Switch`（不修改资源表）：
    绑定 `InputManager.getExternalDockState()`；state 3 = 已供电，state 0 = 未连接时禁用；
    开关使用 `InputManager.setExternalDockPower(boolean)`，与 SP1000 设置页相同。
- 内部尝试：用 Roon 开关的 `ConstraintLayout.LayoutParams` 拷贝会共享其
  `ConstraintWidget`，导致 Roon 开关消失。v2.10 改为新建 LayoutParams 并手动设置
  `endToEnd` / `topToTop` / `bottomToBottom` / `endMargin`，修复该问题。

## v2.8 — 2026-12-22

- **UI fix:** DeviceEnvironment.supportAkFtpServer() 为 false 时，原本只隐藏了
  File Drop 的图标和文字，`menu_side_filedrop_pivot` 仍占一行高度，导致侧边菜单
  Services 与 Roon Ready 之间出现空白行。现在 pivot 与两个子 View 同步设为 GONE，
  下面条目上移；见 `docs/images/03-side-menu-fixed.png`。
- 复核了其它 DeviceEnvironment 条件、ReplayGain/DAR 等开关的可见性处理，
  未发现第二处同类的父容器遗漏。

## v2.7 — 2026-12-22

- 修复 Room 生成的 `AkNowPlayingDao_Impl.insertList()` 里的
  `invoke-super ... AkNowPlayingDao->insertList`（接口默认方法）在 Android 6 上
  引发的 `IncompatibleClassChangeError`。
- 改为内联调用生成的 `deleteAll()` + `insertAll(list)`；重启后选歌可以继续播放。

## v2.6 — 2026-12-22

- 修复 `HomeGalleryBgHashMap.get()` 使用 `Map.getOrDefault` 导致的
  `NoSuchMethodError`：改成 `Map.get()` + null 判断。
- `SortOptionFactory` 中对 `HashMap.replace` 的 8 处调用改成等价的 `put`。
- MediaProvider 数据库补齐 SP3000 播放器需要的字段：
  `files.gain_track`、`files.gain_album`、`files.sort_type`，并重建
  `audio_meta` / `audio` / `audio_playlists` 视图。

## v2.5 — 2026-12-22

- 去掉 Android 10 才有的 `Cursor.setNotificationUris(...)` 调用
  （`AkCursorLoader.loadInBackground` 的 try/catch 捕获不到 `NoSuchMethodError`）。

## v2.4 — 2026-12-22

- `Utils.getLocaleLanguage()` 中 `Configuration.getLocales().get(0)` 改为
  `Configuration.locale`，避免 Android 6 上没有 `getLocales()`。
- 此时已能进入教程界面和媒体库列表。

## v2.3 — 2026-12-22

- 补齐两处以子类描述符发起的 `createDeviceProtectedStorageContext()` 调用
  （`MainActivity`、`MainFragment`）。v2.2 只处理了 owner 为
  `Landroid/content/Context;` 的 10 处，仍会报 `NoSuchMethodError`。

## v2.2 — 2026-12-22

- `UserManager.isUserUnlocked()`（4 处）在 API 23 上返回 true。
- `Context.createDeviceProtectedStorageContext()`（10 处）返回原 Context，
  兼容没有 Direct Boot / device-protected storage 的 Android 6。

## v2.1 — 2026-12-22

- 处理 SP1000 framework 中不存在的 9 个 `DeviceEnvironment` 功能开关，改为 false；
  涉及 16 个调用点、12 个 smali 文件。
- 第一次越过启动期的 `NoSuchMethodError: DeviceEnvironment.supportAkTagEditor()`。

## v2.0 — 2026-12-22

- 从原始 `AkMusicQ.apk` 生成第一版可安装的 unsigned APK：
  - AndroidManifest 二进制属性：`minSdkVersion 29 → 23`，`versionCode 1 → 2`；
  - 六个 DEX 的 magic `039` → `035`，重算 SHA-1 / Adler-32；
  - 删除旧 v1 签名并 zipalign，用 AOSP platform key 重签。
- 通过“手动成为 updated system app”的方式绕过 A&K 的安装校验：
  `/data/app/com.iriver.ak.music-1/base.apk` + `packages.xml` 的
  `<package>` / `<updated-package>` 状态。
- 首次在真实 SP1000 上加载了 SP3000 的 AkMusicQ。
