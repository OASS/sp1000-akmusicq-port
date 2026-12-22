# 2026-12-21 / 2026-12-22 工作记录

目标：把 SP3000 update 包里的 **AkMusicQ** 放到 SP1000 上，并尽量让它能实际使用。

设备与素材：

- SP1000：`iriver/full_avl7420/avl7420:6.0.1/MMB29T/1730:user/dev-keys`，API 23，arm。
- SP3000 update 包：payload 解出的 Android 10 系统，`.../1510:user/release-keys`。
- SP3000 `/system/priv-app/AkMusicQ/AkMusicQ.apk`：
  `com.iriver.ak.music`，versionCode 1，minSdk 29，targetSdk 29，
  `sharedUserId=android.uid.system`，AOSP platform 证书；
  SHA-256 `23ef7d39ea986982795afa20c8b866a2410c1ebcfeda3e2a72889ec5eda7a92d`。

## 1. 从 SP3000 payload 里找播放器

- update 包只有 `payload.bin`（Android A/B OTA，CrAU v2，block size 4096）。
- 用 Python 标准库解析 manifest / 数据区（operation 只有 REPLACE、REPLACE_BZ、REPLACE_XZ），
  提取并验 hash 出 13 个分区；其中 system/product/vendor 是 ext4。
- 在 system ext4 里定位 `/system/priv-app/AkMusicQ/AkMusicQ.apk` 并取出。
- 播放器是 6 个 DEX（约 10302 个类/所有 dex），无 native lib、无 assets。

## 2. 走正常安装被拦下

1. 原 APK `adb install -r` → `INSTALL_FAILED_OLDER_SDK`。
2. 把 manifest 的 minSdk 改成 23，用 AOSP platform key 重签后，安装起来很快变成
   **`INSTALL_FAILED_INVALID_APK`**，而且是在 `handleStartCopy` 阶段就被拒绝。
3. 反汇编 SP1000 的 `services.odex`（`PackageManagerService`）后找到原因：
   - 生产版本 `ro.debuggable=0` 时，`CHECK_APK_VALIDATION` 被设为 true；
   - 在非白名单包上，它读 APK 的 X.509 Subject，遇到
     `CN=Android` + `OU=Android` + `O=Android` 全部命中就记录
     `### handleStartCopy() / Invalid APK ###` 并返回 `INSTALL_FAILED_INVALID_APK`；
   - 我们的包沿用原机的 platform 证书（更新所必需），所以必然触发。
4. 换成 PackageInstaller session API 再试，又在 `PackageInstallerSession.validateInstallLocked`
   被拦：`Not apk supported`；它要求包名在 framework resources 的 Open App 白名单数组里。

结论：正常安装路径走不通。改为与系统应用更新等价的手动状态：

- 把 v2 APK 放进 `/data/app/com.iriver.ak.music-1/base.apk`；
- 在 `/data/system/packages.xml` 把活动 `package` 的 codePath 指到 data 路径（version 2，
  publicFlags 加上 `FLAG_UPDATED_SYSTEM_APP=0x80`），并增加
  `<updated-package name="com.iriver.ak.music" ...>` 指向 `/system/priv-app/AkMusic`；
- 重启。第一次只放文件时系统日志是 `Application package ... already installed.
  Skipping duplicate.`；补上上述 settings 后成功加载为 updated system app。

`packages.xml` 的修改是这次移植中风险最高的一步，安装前需备份。

## 3. 第一次启动：缺 API，逐层修

每次通过 logcat 的 `FATAL EXCEPTION` 拿栈顶，修完重新打包 APK、替换 data/app 下的
base.apk、重启进程。修复记录（均包含在最终 v2.13 patch 中）：

| 报错 | 位置 | 处理 |
|---|---|---|
| `NoSuchMethodError: DeviceEnvironment.supportAkTagEditor()` | `ConstVariables.<clinit>` | 9 个 SP1000 不存在的开关改 false（16 个调用点） |
| `NoSuchMethodError: UserManager.isUserUnlocked()` | `MediaPlaybackManagerImpl.init` | 视为 true（Android 6 没有锁定的用户存储） |
| `NoSuchMethodError: Context.createDeviceProtectedStorageContext()` | Activity/Fragment 的继承调用、其它 10 处 | 改为返回同一个 Context |
| `NoSuchMethodError: Configuration.getLocales()` | `Utils.getLocaleLanguage` | 改用 `Configuration.locale` |
| `NoSuchMethodError: Cursor.setNotificationUris(...)` | `AkCursorLoader.loadInBackground` | 去掉该 API 10 调用（try only catches Exception，catch 不到 Error） |
| `NoSuchMethodError: Map.getOrDefault(...)` | `HomeGalleryBgHashMap.get` | `get` + null → 0 |
| `NoSuchMethodError: HashMap.replace(...)` | `SortOptionFactory` | 替换为 `put`（调用前已 containsKey，语义一致） |
| `IncompatibleClassChangeError: ... AkNowPlayingDao.insertList ...` | Room 生成的 `Impl.insertList` | `invoke-super` 接口默认方法改为内联 `deleteAll()` + `insertAll()` |
| `SQLiteException: no such column: gain_track` 等 | MediaProvider 查询 audio/playlists | 改 `external.db` 的 schema 与 view |

`DeviceEnvironment` 缺失项里，SP1000 有的 `supportLedService`、`supportMqaSwDecode`、
`supportAkFtpServer`、`supportRoonRaat`、`supportBuiltinAmp`、`supportOpenAppService`
保持原样；缺失的 9 项改成 false。

## 4. MediaProvider 数据字段不兼容

播放器的查询包括：

- `SELECT ... mqa_samplerate, gain_track, gain_album FROM audio ...`
- `SELECT ... FROM audio_playlists WHERE ... ORDER BY playlist_order DESC ...`

SP1000 原 `external.db`：

- `audio` 是 `audio_meta LEFT JOIN artists LEFT JOIN albums` 的 view；
- `audio_meta` 是 `SELECT ... FROM files WHERE media_type=2` 的 view；
- `files` 没有 `gain_track`、`gain_album`、`sort_type`；
- `audio_playlists` 没有 `sort_type`。

处理（`media_db_migrate.py` / `patches/mediaprovider.sql`）：

- `files` 加三列：`gain_track REAL DEFAULT 0`、`gain_album REAL DEFAULT 0`、
  `sort_type INTEGER DEFAULT 0`；
- 重建 `audio_meta` 把 gain 两列带出来，重建 `audio`（`SELECT *`）；
- 重建 `audio_playlists`，在 select list 中加 `sort_type`。

操作前用 `am force-stop com.android.providers.media` 停掉 provider（uid 10007），
拉出 `external.db`（含 WAL/SHM）做备份，用宿主 Python sqlite3 改完，
回写并删掉旧 `-wal`/`-shm`。`PRAGMA integrity_check` = ok，查询与播放列表查询均能跑。

## 5. 菜单空白行（用户反馈）

- 复现：点开侧边菜单，`Services` 与 `Roon Ready` 之间有约一行高度的空白。
- 定位：`AkSideMenuFragment.onCreateView` 中：
  ```
  boolean isSupportFtp = DeviceEnvironment.supportAkFtpServer();
  iconFtp.setVisibility(isSupportFtp ? VISIBLE : GONE);
  textFtp.setVisibility(isSupportFtp ? VISIBLE : GONE);
  // ← 少了 mBtnAkFileDrop.setVisibility(...)
  ```
  SP1000 的 `supportAkFtpServer()` 为 false，于是 icon/text 都 GONE 了，
  但 `menu_side_filedrop_pivot` 这个 41dp 高的占位 View 还是 VISIBLE。
- 修复：在 `textFtp.setVisibility` 后加一行对 pivot 的同一可见性设置。
- 审查其它 `DeviceEnvironment` 条件和 ReplayGain/DAR flag：Roon、Builtin Amp 原代码已
  同时隐藏 pivot；ReplayGain 图标在布局里默认 gone；DAR/ReplayGain 文本用 alpha=0，
  未发现第二处同类问题。
- 结果见 `docs/images/00-side-menu-before.jpg`（用户提供）和
  `docs/images/03-side-menu-fixed.png`（修复后）。

## 6. 最终验证

- 多次完整重启；冷启动后主界面可用，`pm path` 仍是 `/data/app/com.iriver.ak.music-1/base.apk`。
- 从歌曲列表选歌可播放；播放进度 0:21 → 0:41（Now Playing 截图）。
- 暂停/恢复可切换；`dumpsys audio` 中出现 `pack: com.iriver.ak.music` 的
  AudioFocus entry。点播放后 audio focus attribute 为 usage=1。
- 最终修复菜单后重启进程再开菜单：Services 紧接 Roon Ready，下方全部上移。

未完成/未验证的见 `docs/VERIFICATION.md`。

## 7. 追加：侧边栏 AMP 行与 dock AMP 电源开关（v2.10 / v2.11）

用户反馈 SP1000 可以通过 Dock 接外部 AMP，要求侧边栏加入 AMP 与开关。

- 反射查询 SP1000 `DeviceEnvironment`：
  `supportBuiltinAmp()=false`（所以原 SP3000 判断下 AMP 行不显示）、
  `supportDockAmp()=true`；Roon 的 `supportRoonRaat()` 为 true。
  `InputManager` 有 `getExternalDockState()` / `setExternalDockPower(boolean)` /
  `isExternalDockPowered()` 等公开方法。
- SP1000 的 `AkSettingsStudio` 已有 `com.iriver.settings.AMP_SETTINGS` →
  `Settings$AmpSettingsActivity`，界面是 AMP 总开关、Low Gain / High Gain、
  AMP LED、Version。SP3000 的侧边栏 AMP 行原来跳 `BIAS_SETTINGS`，在 SP1000 上不适用。
- v2.10 的修改：
  - `AkSideMenuFragment` 里把 `supportBuiltinAmp()` 换成 `supportDockAmp()`；
  - `AkSideMenuFragment$2` 中 AMP 点击动作改为 `com.iriver.settings.AMP_SETTINGS`；
  - 新增 `AmpSideMenuHelper`：在 `onCreateView` 末尾向根 ConstraintLayout
    动态添加一个 `Switch`，限制在 `menu_side_amp_pivot` 行右侧。
    没有改 resources.arsc / layout XML；用 `Resources.getIdentifier()` 查找 id，
    用反射构造 `ConstraintLayout.LayoutParams(int,int)` 并设置
    `endToEnd=0`、`topToTop/bottomToBottom=ampId`、16dp end margin。
  - 从 Roon 开关 copy LayoutParams 的第一次尝试共享了 `ConstraintWidget`，
    导致 Roon 开关消失。之后改用新建 LayoutParams，菜单三个开关都正常显示。
  - 开关状态：`InputManager.getExternalDockState()`；state 0 时禁用，state 3 时
    勾选（powered，与 AmpSettings 的 `AMP_POWER` 相同）。用户点按调用
    `setExternalDockPower(isChecked)`；测试时设备 dock state=0，AMP 开关正确显示
    为禁用，所以“连接 AMP 后开/关”的真实硬件行为未能验证。
- v2.11 的修改：
  - `AmpSideMenuHelper` 动态注册 BroadcastReceiver 监听
    `EXTERNAL_DOCK_EVENT`、`EXTERNAL_DOCK_UPDATE_STATE_EVENT`、`USB_STATE`；
    收到后回到 `update(root)` 刷新开关。`onResume` 也调用一次 `update(getView())`。
- 验证：点 AMP 行 → Activity 为 `com.iriver.settings/.Settings$AmpSettingsActivity`，
  显示 SP1000 AMP 页；侧边菜单同时可见 AK Connect、Roon Ready、AMP 三个开关
  （AK Connect、Roon 保持先前的 on 状态）。修复 v2.10 之前不小心点到了 Roon 开关，
  用 `settings put system roon_use 1` 恢复为 on（`upnp_use` 当时为 0，一并恢复到 1）。
  最终截图：`docs/images/05-amp-sidebar-v2.11.png`、`06-amp-settings-v2.10.png`。

## 8. 追加：三个带开关的行置顶（v2.12）

用户要求把带开关的 AK Connect、Roon Ready、AMP 三行挪到侧边栏最上面。资源表不改，
在 `AmpSideMenuHelper.install()` 开头调用新的 `reorderSwitchRows(root, context)`，
运行时改写 `ConstraintLayout.LayoutParams.topToBottom`：

| 行 | 原 topToBottom | v2.12 topToBottom |
|---|---|---|
| `menu_side_roon_pivot` | `menu_side_filedrop_pivot` | `menu_side_akconnect_list_layout` |
| `menu_side_amp_pivot` | `menu_side_eq_pivot` | `menu_side_roon_pivot` |
| `menu_side_service_pivot` | `menu_side_akconnect_list_layout` | `menu_side_amp_pivot` |
| `menu_side_eq_pivot` | `menu_side_roon_pivot` | `menu_side_filedrop_pivot` |
| `menu_side_dac_filter_pivot` | `menu_side_amp_pivot` | `menu_side_eq_pivot` |

AK Connect 的 `menu_side_akconnect_list_layout` 仍接在 AK Connect pivot 下方；
它平时 GONE，关闭 AK Connect 时自动收起，不会插在三个开关行之间。
`menu_side_power_pivot` 仍接在 DAC Filter 下方。最终顺序：
**AK Connect（+可展开的 Library/Speaker）→ Roon Ready → AMP → Services →
Equalizer → DAC Filter → Timer Settings**。

- 实测：v2.12 启动后默认 AK Connect/Roon 均 on，三个带开关行位于最上面；
  用 `settings put system upnp_use 0` 模拟关闭 AK Connect，面板收起后
  `AK Connect → Roon Ready → AMP → Services → Equalizer → DAC Filter → Timer Settings`
  仍然紧凑无空行；随后 `settings put system upnp_use 1` 恢复 on。
- 截图：`docs/images/07-amp-sidebar-v2.12.png`。logcat 无 fatal。

## 9. 追加：返回键在侧边栏打开时无反应（v2.13）

用户反馈“为什么按返回键有些界面不能返回”。用 `adb shell input keyevent 4` 实测：

- v2.12 打开侧边栏后按返回键：screen 不变；logcat 只有
  `SoftKeyboard: ### onKeyDown ### keyCode : 4`，**没有 MainActivity.onKeyDown**。
- 用 X 关掉侧边栏后再按返回键，MainActivity 正常收到 onKeyDown/onBackPressed；
  说明不是 `input` 注入问题，也不是 AkIME 吃键——只是可见抽屉时键被 DrawerLayout 消费。
- 定位：`NavigationViewContainer.onDrawerStateChanged(newState==0)` 在抽屉打开后
  `setDrawerLockMode(2, START)`（`LOCK_MODE_LOCKED_OPEN`）。`DrawerLayout.onKeyDown`
  只要 `keyCode==4 && hasVisibleDrawer()` 就 `startTracking()` 并 return true；
  `DrawerLayout.onKeyUp` 仅当 `getDrawerLockMode(visibleDrawer)==0` 才 `closeDrawers()`，
  锁为 2 时不关闭但仍 return true。因此 `MainActivity.onBackPressed()`（里有
  `isDrawerOpen(START) → closeDrawer` 分支）根本收不到 BACK。
- 修复：在 app 自己的 `CustomDrawerLayout` 加两个 override：`onKeyDown` 与 `onKeyUp`
  直接 return false，不再走 DrawerLayout 的锁门控 back 逻辑；事件冒泡到
  Activity，由原有 `MainActivity.onBackPressed()` 处理。START 抽屉关闭走
  `closeDrawer(START)`；END 抽屉仍走 `AkNowPlayingViewManager.close()`（如果可见），
  保留 `setUserPlayerWindowHide(false)`、`setNowPlayingShow(false)`、编辑模式退出等逻辑。
- 验证（v2.13，修复后）：
  - 侧边栏打开 → BACK → 日志 `isDrawerOpen[START]: true -> closeDrawer`，截图回到原页；
  - 画廊打开专辑详情 → BACK → 回画廊；
  - 底部迷你播放器打开 Now Playing → BACK → 收起；
  - 之前 AMP 设置页 → BACK 正常回 AkMusic（SP1000 系统 settings 本就不受影响）。
- 临时启用了 `AkLog.DEBUG` 做诊断，最终 v2.13 已恢复（未保留调试开关）。

## 10. 追加：曲库（右上角列表页）按返回键无反应（v2.14）

用户反馈“右侧的曲库也无法用返回键”。这里的曲库是从画廊右上角列表按钮进入的
Songs / Album / Artist / Genre / Playlists 页（`mHomePager` 的 page 1）。

- 复现（v2.13）：画廊 → 点右上角列表 → Songs → BACK：截图 hash 完全不变
  （`457527` 字节同一 hash）。说明 `MainActivity.onBackPressed()` 已收到
  `postEventBackKey()`（debug log 可见），但没有处理者改变页面。
- 代码：`MainActivity.onClickEvent(btn_main_header_list)` → `changeHomeIndex(1)`；
  曲库顶层 `MainFragment` / `SongsTopFragmentImpl.onEventBackKey(100)` 只在
  编辑模式时退出编辑，没有“返回 Gallery”。`MainActivity.onBackPressed()` 也没有
  home pager 的 page1→page0 分支。
- v2.14 修复：在 `MainActivity.onBackPressed()` 最后的
  `postEventBackKey();` 之后加回退：若 `contents_fragment` 和 `search_content`
  都为空、`getMenuListMode()==0` 且 `HomeGalleryFactory.getHomeGalleryUseState()==1`，
  调用 `changeHomeIndex(0)`（在 page0 时 no-op）。这样不影响侧边栏/播放页等
  之前已修好的分支，也不会在 sub-fragment 打开时抢返回键。
- 实测：v2.14 画廊 → 右上角列表按钮 → 曲库加载完成 → BACK →
  `v214-lib4-afterback.png` 回到封面画廊（517,598 字节）。启动和操作无 fatal。
- 诊断期间临时加的 `BackProbe` 日志/`AkLog.DEBUG` 开关已移除，最终 v2.14 是干净构建。

## 11. 追加：打开播放列表为空（v2.15，仅数据库视图）

用户反馈“play list 里面没有歌曲”。在 Playlists tab（Playlist2 17 首、Playlist1 8 首的计数都正常）
点击 Playlist2 后列表为空。logcat：

```
SQLiteException: no such column: gain_track
while compiling: SELECT _id, _data, audio_id, playlist_id, play_order, storage_id,
title, artist, mime_type, album_id, composer, _size, duration, album, genre, track,
year, samplerate, bitdepth, gain_track, gain_album
FROM audio_playlists_map_info WHERE (playlist_id = 6895) ORDER BY play_order
```

- 原因：第一次 schema 迁移补了 `audio_meta` / `audio` / `audio_playlists`，但漏了
  `audio_playlists_map_info`（PlaylistMemberListLoader 用的视图）。SP1000 原定义只从
  `audio_playlists_map A LEFT JOIN files B` 取到 bitdepth，没带 `gain_track/gain_album`。
  因此其它列表正常，只有播放列表成员查询报错，`PlaylistMemberListLoader` 捕获异常后
  返回 null → 界面空白。
- v2.15：重建 `audio_playlists_map_info`，**保留原全部列**并追加
  `B.title_key`、`C.artist_key`、`D.album_key`、`B.gain_track`、`B.gain_album`、
  `B.sort_type`（left join artists/albums 取 key，供播放列表排序用）。
  - `patches/mediaprovider.sql`：新装时包含该视图；
  - `patches/mediaprovider-playlist-members.sql`：已迁移 DB 的增量 SQL；
  - `scripts/media_db_migrate.py`：检测 files 已有 gain_track/gain_album/sort_type 时
    自动走增量脚本。
- 设备操作：force-stop app + com.android.providers.media → 以 uid 10007 拉出
  external.db/WAL/SHM → 在副本应用增量视图 → 写回 external.db、chmod 660、
  删旧 WAL/SHM → ** reboot **。
  - 中途教训：有一次写完直接 `am start` 而未 reboot，MediaProvider 日志出现
    `fromVersionCopy: 0 toVersion: 811`，把 views 全部重建回原版（`audio` 又报
    no gain_track，files 只剩 1 行）；随后用备份的完整迁移库重写并 reboot 才恢复。
    所以写完 DB 后必须重启，让 MediaProvider 从正确的 DB 版本加载；并有原始 DB 备份。
- 验证（重启后）：
  - 拉回 external.db：user_version 811，files 9124 行，files 有 3 个新列；
    `audio_playlists_map_info` 末尾有 title_key/artist_key/album_key/gain_track/gain_album/sort_type，
    mapinfo counts：Playlist1(6894)=8，Playlist2(6895)=17；
  - 界面：Playlists → Playlist2 显示歌曲（After All 等，17 首），logcat 无 SQLiteException；
    截图 `docs/images/08-playlist-fixed-v2.15.png`。
- 版本说明：本次只改 MediaProvider 数据库，APK 代码/哈希与 v2.14 相同，不重新打包 APK。

## 12. build 1740（1.74）复验：OTA、恢复出厂、重新安装

用户随后实际做了 1.73→1.74 的系统更新（没有先回滚）。更新后通过 ADB 读取：
`ro.build.version.incremental=1740`，`ro.build.fingerprint=...:1740:user/dev-keys`；
`pm path com.iriver.ak.music` 仍是 `/data/app/com.iriver.ak.music-1/base.apk`。
说明这次 OTA 保留了 `/data` 的 data-app override 和 updated-system-app 状态，
所以播放界面没有变回原厂——之前“可能被更新清掉”只是风险判断，不是必然。
（之后 ADB 断开，其他数据库状态未能立即确认。）

随后用户恢复出厂设置：`pm path` 回到 `/system/priv-app/AkMusic/AkMusic.apk`，系统界面
复原；重新开启 ADB 后，开始以 1740 为新基线重新安装：

- 重新拉取 1740 的 `packages.xml`（255839 B）到
  `.tmp/sp3000/v1740-stock-backup/`；active package 仍是 system 路径、version=1、
  sharedUserId=1000，无 updated-package 条目。原来的 `register_updated_system_app.py`
  能直接接受这份新文件。
- 原厂 1740 的 AkMusic APK（6829279 B，SHA-256
  `ec0cd85f82f37fc9abd7fcaae873de36b37cbf8a7e1b937837d44b49398b8c4f`）与 1730 原厂
  APK 哈希完全相同。
- 新拉取的 `external.db`：`user_version=811`，56 个 schema object 的名称和 SQL 与
  1730 原厂备份全部一致；`files` 65 列，没有 gain 三列。因此原迁移脚本可以原样复用；
  `media_db_migrate.py` 成功生成 2760704 B 的迁移库（audio sample rows:2，integrity ok）。
  （恢复出厂后 playlists 是空的，所以没有 1730 那时的 Playlist1/2 可用来做列表行验证。）
- 将 v2.14 APK（27355455 B）写到 `/data/app/com.iriver.ak.music-1/base.apk`，按
  原步骤写回修改后的 1740 `packages.xml` 与迁移后的 `external.db`、删除旧 WAL/SHM、
  重启。重启后 `pm path` 为 data-app；`dumpsys package`：
  `versionCode=2 targetSdk=29`，`flags=[ ... UPDATED_SYSTEM_APP ...]`。
- 实机：启动进入 AkMusicQ（专辑画廊可见），迷你播放器播放 `Heart To Heart`，
  Now Playing 显示 `16bit / 44.1kHz / FLAC`，进度 0:02→0:40，AudioFocus 正常。
  播放时日志 `audio_hw_primary: pcm_open(card=0, device=0, OUTPUT_LOW_LATENCY,
  PCM_FORMAT_S16_LE, 44100, 2ch)`。之后拉回 external.db：user_version 811，
  gain 三列存在，audio_playlists_map_info 末尾包含 title_key/artist_key/album_key/
  gain_track/gain_album/sort_type，integrity=ok，files 2850 行。
- 截图：`docs/images/09-1740-reinstall-nowplaying.png`。

## 13. 媒体重新扫描后 schema 再次被重置

用户在 1740 上手动“重新扫描媒体”后，曲库只剩 Album / Artist / Genre 有内容，
Songs / 播放列表等为空。拉回 `external.db` 确认：

- `user_version` 仍是 811，文件仍存在且行数由 2850 增到 2904（扫描确实在写入）；
- 但 `files` 回到 65 列，`gain_track` / `gain_album` / `sort_type` 三列消失；
  `audio_meta` / `audio` / `audio_playlists` / `audio_playlists_map_info`
  也全部是原厂定义（4 个视图的 SQL 与 1730 原厂一致）。
- logcat 03:37:24 起反复 `android.database.sqlite.SQLiteException: no such column:
  gain_track`。Album / Artist / Genre 查询不用 `audio` 视图的 gain 列，所以还能显示；
  Songs / 播放列表查询因此为空。

处理：force-stop 播放器和 MediaProvider → 从**当前**数据库（含新扫描的 2904 条）
重新拉 `external.db`/WAL/SHM → `media_db_migrate.py`（检测到无 gain 列，自动走完整
迁移）→ 写回、chmod 660、删旧 WAL/SHM → 重启。重新打开曲库，Songs 等恢复。
没有用旧的迁移库快照覆盖，所以新扫描的条目保留。

结论：手动媒体重扫看起来会让 MediaProvider 把 schema 重建回原厂定义。以后每次
重扫后都要对当前 DB 再跑一次迁移并重启；不要以为迁移是一次性的。


## 14. v2.16：去掉对 MediaProvider 额外列的依赖

用户反馈每次手动“重新扫描媒体”都会把 schema 重建回原厂，随后 Songs 空。与其每次重跑数据库迁移，
不如让 APK 不再需要那些列。

- 在 `MusicDBQuery` 的 5 组投影数组里，把 `gain_track` / `gain_album` 字面量改为
  `0 AS gain_track` / `0 AS gain_album`；`PLAYLISTS_BUCKET_COLUMN` 的 `sort_type`
  改为 `0 AS sort_type`（保持列数和游标索引不变）。
- `PlayerDatabaseHelper.CURRENTSONG_PROJECTION` 同样使用 0 别名。
- `DBQueryManager.isGainTypeOfFilePath()` 直接返回 false（它的唯一用途是 ReplayGain 图标判断，
  而 SP1000 上 ReplayGain 分支本来就是关闭的）。
- 没改任何文件表结构；播放列表排序 mode 仍受 `MODE_SUPPORT_PLAYLIST_SORT_TYPE` 控制
  （USER_MODE 下为 false，默认按 play_order）。
- 生成候选 `classes6-v2.16.dex` → `AkMusicQ.v2.16-unsigned.apk` → zipalign → 用 platform key
  签名为 27355455 B；SHA-256 6fa4ca2ab4bf18caecc9bf9eebb9c5463aa73a3b9c2e1c819aecf821519450a4。
- 验证：把 1740 重新扫描后的**原厂结构数据库**（user_version 811，files 65 列，无 gain 列，
  2909 行）放回设备，装 v2.16 APK，重启；Songs 正常显示并可点歌，logcat 无 no such column。
  截图 `docs/images/10-v216-stock-schema-songs.png`。未跑数据库迁移。

## 15. v2.17：补上 SP3000 底部三键导航

用户要求添加 SP3000 有而 SP1000 没有的导航键，图标和功能都要一样。

- SP3000 手册截图确认底栏三个图标：四圆点 Services、房子 Home、左箭头 Back。
  APK 资源里仍有原版 PNG：`btn_common_navi_{service,home,back}_{n,p}`（xhdpi/xxhdpi），
  以前没有任何 smali 引用；v2.17 直接使用它们，按下用 `_p` 图片。
- 新增 `scripts/navbar/com/iriver/ak/music/AkNavBar.java`，用 Android 35 jar javac、
  d8 到新的 `classes7.dex`（4 个 class，5348 bytes）；`MainActivity.onCreate` 在
  `initialize()` 后 call `AkNavBar.install(this)`。因为 apktool 无法重建原资源，
  不改 XML：在 `android.R.id.content` 里动态加 52dp 的 LinearLayout；把
  `drawer_layout` 的 bottomMargin 设为同高。
- 功能：Services 用 `getLaunchIntentForPackage("com.iriver.openservice")`；
  Home 用 `startActivity(new Intent(activity, activity.getClass()).addFlags(SINGLE_TOP))`
  触发 MainActivity 的 singleTask onNewIntent；Back 调 activity.onBackPressed()。
- SP1000 原有 SystemUI 圆形返回悬浮窗（TYPE_SYSTEM_ALERT，frame [560,1005][720,1165]）
  在内容上移后遮住 mini player 的 next 键。设 `settings put system virtual_back_enabled 0`
  后悬浮窗消失；重启后仍为 0。恢复到 1 可启用旧悬浮键。
- 实机 1740：重启后导航栏仍在；Services → OpenServiceActivity；Home 从侧栏/专辑详情
  回主页；Back 从专辑详情或顶层 Songs 页回专辑画廊。UI 树三键 bounds：
  [0,1176][240,1280]、[240,1176][480,1280]、[480,1176][720,1280]。
- 首次改 base.apk 后未重启立即启动会 ANR（dexopt/旧 task 未清理），
  重启后正常。

## 16. v2.18：三键改成跨 app 的全局悬浮层

用户反馈“其他界面就没了，比如 services 和 settings”。原因：v2.17 的 `AkNavBar.install`
把栏加到 MainActivity 的 `android.R.id.content` 并给 `drawer_layout` 加 bottomMargin，
一旦别的 Activity 覆盖就看不到。

- 改成从 `MainActivity` 通过 `WindowManager.addView(bar, lp)` 添加
  `TYPE_SYSTEM_ALERT`（2003）窗口，title `AkMusicQNavBar`，MATCH_PARENT x 52dp，
  gravity bottom，flags NOT_FOCUSABLE|LAYOUT_IN_SCREEN|NOT_TOUCH_MODAL。
  App 已有 SYSTEM_ALERT_WINDOW；`dumpsys window windows` 能看到独立窗口。
- Back 不再调本地 `activity.onBackPressed()`（其他 Activity 在顶层时无效），
  通过反射 `InputManager.injectInputEvent(KeyEvent DOWN/UP KEYCODE_BACK, 0)`，
  logcat `AkNavBar: back inject down=true up=true`。Settings / OpenService /
  AkMusic 的专辑详情都实测可返回。
- Home 仍是 `startActivity(Intent(activity, activity.getClass()).addFlags(SINGLE_TOP))`，
  从 Settings 测试也回到 AkMusicQ。
- 保留 `drawer_layout` 的 52dp bottomMargin 只处理 AkMusicQ 自己的布局；其他 app 的
  底部 52dp 会被悬浮栏盖住（可滚动），不是 SystemUI 级的系统性 inset。
- 如 force-stop AkMusicQ，进程消失，悬浮栏消失；重新开 app 才会恢复。
- v2.18 只在 1740 实测，1730 未重测。


## 17. v2.19：按参考图修导航键比例

用户给了 1200×900 参考图并指出“比例不对”。量图后换算到 720×1280：
Services 36×36、Home 36×40、Back 23×38；v2.18 实测是 54×60、54×60、35×58，
约 1.5 倍大。原因是 `ImageView.ScaleType.FIT_CENTER` 把 xhdpi 的 68×68 透明画布
（内容 36×36/36×40/23×38）放大到 104px 的栏高。v2.19 改为 `ScaleType.CENTER`，
保留原尺寸，触控的等分区域仍为 720/3=240px 宽，栏高 52dp 不变。重新编 classes7、
装好重启，截图 `v219-home.png` 实测图标为 36×36/36×40/23×38。
（这次全量 adb push 又掉线，改成 3MB 分片推送到 /data/local/tmp 后 cat 合并、md5
校验成功，以后推大文件可用分片。）

## 18. v2.22：用 overscan 为全局三键留出底部空间

用户反馈“三大金刚会把最底下内容遮住”。v2.18/19 的悬浮窗是系统级，但其他 app
没有为它让位，Settings/Services 的最后一行会被盖住。

- 实验：`wm overscan 0,0,0,35` 时 Settings 的 `android:id/content` 底边从1280变1210，
  AkMusicQ 的 `drawer_layout` 底边1175（AppCompat 多一层 inset）；
  `navigationBarBackground` 为 [1245,1280]。说明 Android 6 的 overscan 会通过嵌套
  window insets 生效，不同 app 层数不同：Settings 是2层，AkMusicQ 是3层。
- 最终用 **overscan 52**：Settings 的 content 底边=1176（1280-2×52），正好在底栏
  上沿；AkMusicQ 底边=1124（1280-3×52），多出约52px空白，但不遮挡。
- 窗口位置要配合：overscan 52 时 `Gravity.BOTTOM` 的原始底部是1228；`lp.y=-52`
  把它下移到 [1176,1280]（mFrame）。v2.20/v2.21 试过 y=+104/-104 等错误偏移，
  曾出现窗口在 [0,968][720,1072] 或越界到1349，都已修正。v2.22 最终窗口为
  [0,1176][720,1280]，高度104。
- v2.22 在 MainActivity onCreate 里用
  `Runtime.getRuntime().exec(new String[]{"/system/bin/wm","overscan","0,0,0,52"})`，
  以 UID1000 实测成功。重启后 app 再设置；`adb shell wm overscan reset` 可清掉。
- 1740 实测：Settings 内容的 UI dump 底边=1176，Services 页底部也不被遮；After
  Home/Back from Settings 仍回到 AkMusicQ。截图 16/17/18。
- 传输：全量 adb push 多次掉 USB，改用3MB分片 push 到 /data/local/tmp/*.part + cat
  合并 + md5 核对成功。


## 19. v2.23：按 Activity 自动切换 overscan，去掉 AkMusicQ 的多余空位

用户照片指出 Now Playing 与主页在导航栏上方多了一条空位。起因是 v2.22 的全局
overscan52 在 AkMusicQ 的 AppCompat 里变成3层（content 底1124），而 Settings 是2层
（1176）。解决办法（AkNavBar.java 增加 ActivityLifecycleCallbacks）：
- AkMusicQ onResume：wm overscan reset；drawer_layout.bottomMargin=104；
  sLp.y=0 → nav frame [0,1176][720,1280]，UI content 底1176，恢复无空位。
- AkMusicQ onPause（离开到 Settings/Services）：先 margin=0；wm overscan 52；
  sLp.y=-52 → nav frame [0,1176][720,1280]，Settings content 底1176。
- 实测：启动后 home drawer 底1176；进 Settings overscan52/content1176；用底栏
  Back 回 AkMusicQ 后 overscan消失、drawer底1176（截屏 v223-back-home）、
  main title mini y1070（回到v2.19布局）。Services同样验证。
- 要点：ActivityLifecycleCallbacks 的 onActivityPaused/Resumed 只针对 sHost；
  重入onCreate时 sLastForeground=null 重新应用。wm 命令 `Process.waitFor()`。
- v2.23 的 md5 1c4fb02f15915d31e7ee4fbd3669ac6a，sha256
  74f5e49cafc5506b932d9005743ef05377cdb6710f3ca329853bfda1324bf892。


## 20. v2.24：导航键上下跳的原因与固定 inset 修复

用户反馈“为什么三大金刚会上下动”。v2.23 的 onPause/onResume 动态切换 overscan：
执行 `wm overscan` 是异步命令，旧代码先调它再改 `lp.y`，中间几帧窗口底边仍在旧
坐标，之后 y 才补 -52，造成 52px 的上下跳；回前台顺序相反也跳。

改用固定 inset 消除切换：始终 `wm overscan 0,0,0,52`，窗口始终 y=-52。为解决
AkMusicQ 多出的52px空位，对 `activity.findViewById(0x7f090033)`（action_bar_root）
调 `setFitsSystemWindows(false)`，AppCompat不再额外吃一层 inset。实测：
- home: action_bar_root=1176, android:id/content=1176, drawer=1176,
  player_function_title_mini=[128,1070][404,1108]（与原来的无空位布局一致）；
- Settings: content=1176, dashboard=1176；overscan 全程(0,0,0,52)不变；
- 用底栏 Back 回 MainActivity 后 drawer 底1176，overscan仍52，没有跳变。
v2.24 sha256 c4902fb106f2d2287b875da2f8c063f4ee4edac8027de239efe19533a74296aa。


## 21. v2.25：三键卡顿——去掉每次 resume 的同步 wm overscan

用户说“现在是摁三大金刚键很卡”。测 Back（Settings→AkMusicQ）：
- back inject 日志 06:29:50.550，`AkNavBar: wm overscan 0,0,0,52 rc=0` 06:29:51.410，
  中间 860ms 是 v2.24 残留的 ActivityLifecycleCallbacks→applyHostState(true)
  在 onResume 主线程 synchronously spawn `wm` 并 waitFor 导致。
- v2.25 删除 Tracker/applyHostState/sLastForeground；`wm overscan 0,0,0,52`
  只在 install() 一次。恢复后无 overscan 日志，input 返回→焦点 Main 约93ms
  （之前约765ms）。固定 inset/action_bar_root fit=false/geometry不变。
- v2.25 md5 8df79af61becaece0dee892aebca5b96；sha256
  11415d4b1ed42443f5e8f8405163dd73e4b1d55f1ccea538279902501ca1ded5。
