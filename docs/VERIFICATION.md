# 验证记录

测试设备：SP1000，Android 6.0.1，MMB29T，API 23。最初在 build 1730 上验证；
2026-12-22 又在恢复出厂后的 build 1740（1.74）上按新基线重新安装并复验。
测试对象：SP3000 AkMusicQ 移植版 v2.16 APK（v2.14/v2.15 的早期结果保留在后面）。

> “能播放”的证据来自界面状态、AudioFocus 与进度时间变化；未进行听感或音频测量。

**v2.16 (2026-12-22, later):** 使用重新扫描后、未做任何迁移的原厂 1740
MediaProvider 数据库（`user_version=811`，`files` 65 列，无 gain 列，views 也是
原厂定义）测试 v2.16 APK。Songs 列表可显示并点歌播放，logcat 无
`no such column`。截图 `images/10-v216-stock-schema-songs.png`。

## 通过的项目

| 检查 | 结果 |
|---|---|
| 安装后活动包路径 | `pm path com.iriver.ak.music` → `/data/app/com.iriver.ak.music-1/base.apk` |
| 包信息 | `dumpsys package`：active：versionCode 2、targetSdk 29；另有原 system 1 的记录 |
| 冷启动 | 多次重启后能进入主界面，无 `FATAL EXCEPTION` |
| 媒体库 | Home Gallery 显示本机专辑封面；Songs / Album 列表有内容（见下） |
| 选歌 | 点击 Song 行后开始播放，迷你播放器显示歌名/歌手/封面与暂停按钮 |
| 播放中 | Now Playing：`24bit / 48kHz / FLAC`，进度从 `0:21` 到 `0:41`（总长 `8:32`） |
| 音频焦点 | `dumpsys audio` 出现 `pack: com.iriver.ak.music` 的 AudioFocus entry |
| 暂停 | 点击暂停后顶部状态和底部图标切到 paused；再次播放后恢复 |
| 重启 | 最终重启（v2.7 之后）能回到主界面，且再点播放后 AudioFocus 重新出现 |
| 菜单 | v2.8：Services 下方紧接 Roon Ready，空行消失（截图 03） |
| 菜单顺序（v2.12） | 从上到下：AK Connect → Roon Ready → AMP → Services → Equalizer → DAC Filter → Timer Settings（截图 07） |
| AK Connect 关闭时（v2.12） | Library/Speaker 面板收起，AK Connect、Roon Ready、AMP 仍在前三行，下面条目紧接，无空行（实机观察） |
| AMP 入口（v2.11） | 侧边栏显示 `AMP` 行，右端有 switch；v2.11 位于 Equalizer 与 DAC Filter 之间，v2.12 移到最上面（截图 05、07） |
| AMP 设置入口 | 点 AMP 行 → `dumpsys activity top`：`com.iriver.settings/.Settings$AmpSettingsActivity`；界面显示 AMP、Low Gain、High Gain、AMP LED、Version Unknown（截图 06） |
| AMP 开关硬件状态 | 测试设备未接 AMP，`InputManager.getExternalDockState()==0`，开关为未勾选+禁用，与 SP1000 AmpSettings 逻辑一致；**未验证连接后的开/关动作** |
| 返回键（v2.13 修复） | 打开侧边栏按 KEYCODE_BACK：日志 `MainActivity ### onBackPressed ### isDrawerOpen[START]: true -> closeDrawer`，抽屉关闭返回原页面 |
| 返回键：专辑 | 画廊点开专辑详情 → BACK → 返回画廊 |
| 返回键：Now Playing | 点底部迷你播放器展开 Now Playing → BACK → 收起并回原页面 |
| 返回键：曲库（v2.14） | 右上角列表按钮进入 Songs 曲库 / 或切到 Album 等 tab 的顶层 → BACK → 回到封面画廊 |
| 播放列表（v2.15） | Playlists tab 显示 Playlist2 17 首、Playlist1 8 首；打开 Playlist2 可看到实际歌曲列表，logcat 无 `no such column: gain_track`（截图 08） |
| build 1740 重新安装（从 1740 原厂文件重新取基线） | `pm path` → `/data/app/com.iriver.ak.music-1/base.apk`；Now Playing 显示 `Heart To Heart / 16bit / 44.1kHz / FLAC`；播放进度从 `0:02` 走到 `0:40`，AudioFocus 正常（截图 09） |

截图：

- `images/01-home-gallery.png` — Home Gallery（v2.8，`screen-v28-home3.png`）
- `images/04-library-album.png` — Album 列表（`screen-v26-cat.png`）
- `images/02-now-playing.png` — Now Playing，0:41 / 8:32（`screen-v27-nowplaying2.png`）
- `images/02-now-playing-0-21.png` — 同一播放过程前一帧，0:21 / 8:32
- `images/03-side-menu-fixed.png` — v2.8 修复后的侧边菜单
- `images/00-side-menu-before.jpg` — 用户提供的修复前实拍（Services 与 Roon Ready 之间空一行）
- `images/05-amp-sidebar-v2.11.png` — v2.11：加上了 AMP 行与开关的侧边菜单
- `images/06-amp-settings-v2.10.png` — 点击 AMP 后的 SP1000 AMP 设置页
- `images/07-amp-sidebar-v2.12.png` — v2.12：三个带开关的行置顶后的侧边栏
- `images/08-playlist-fixed-v2.15.png` — v2.15：修复后 Playlist2 显示 17 首歌曲
- `images/09-1740-reinstall-nowplaying.png` — build 1740 恢复出厂后重新安装：Now Playing 0:40 / 4:06

典型的 AudioFocus 行（最终重启后播放时）：

```
Audio Focus stack entries (last is top of stack):
  source:android.os.BinderProxy@... -- pack: com.iriver.ak.music --
  client: android.media.AudioManager@...com.iriver.ak.music.player.BasePlayer$3@... --
  gain: GAIN -- flags:  -- loss: none -- uid: 1000 --
  attr: AudioAttributes: usage=1 content=2 flags=0x0 tags=
```

## 未验证 / 已知失败

- 2026-12-22 的实际记录：在装有移植版的情况下做 1.73→1.74 OTA，重启后
  `ro.build.version.incremental=1740`，`pm path` 仍是 data-app（`/data` 的
  updated-system-app 状态没有丢）。之后恢复出厂清掉了 `/data` 状态，才换回原厂
  AkMusic。恢复出厂后的 1740 也重新安装成功（使用新拉取的 1740 `packages.xml` 和
  `external.db`；原厂 AkMusic APK 与 1730 相同，DB schema 的 56 个对象与 1730 相同）。
- SP3000 专有的 DeviceEnvironment 功能都已设为 false，未验证其功能：
  Firebase、LevelMeter、XmosWithUsb、AkReplyGain、AudioDAR、HwDAR、AkTagEditor、
  AkBTSink、HighDrivingMode。
- 未逐项验证：EQ、DAC Filter、搜索、Cue Sheet、文件夹浏览、播放列表、
  AK Connect / DLNA、Roon Ready、蓝牙、定时器、音频硬件格式、歌词、MQA 等。
- 仅在一台 SP1000 的 build 1730 和 1740 上验证；其他 build（1.52 等）未测试。
- v2.11 的 AMP 开关逻辑与 SP1000 设置页相同（`getExternalDockState` /
  `setExternalDockPower`），但测试时没有实体 AMP/底座，所以只验证了“未连接时
  state=0 → 开关禁用”和 AMP 设置页能打开，没有验证接上 AMP 后的通电行为和音质。
- 只看到 UI/状态/进度；没有测量真实模拟输出是否无失真，也没有测 DSD/大文件/长时间播放。
- 在代码中直接把缺失 API 替换为常量/原 Context 是一种“让应用在旧 OS 上跑”的
  compatibility shim，不等价于 Android 10 上的原始行为。

## 日志摘录（脱敏）

最终 boot launch（v2.8 前、相同 APK 包状态）的 logcat 中没有
`FATAL EXCEPTION`、`NoSuchMethodError`、`IncompatibleClassChangeError`、
`SQLiteException`。v2.8、v2.10、v2.11、v2.12、v2.13、v2.14 重启进程/重新打开菜单后同样无 fatal。
v2.15 的播放列表查询之前会抛出 `SQLiteException: no such column: gain_track`；
重建 `audio_playlists_map_info` 并重启后，打开 Playlist2 的查询成功并列出 17 首歌曲。

调试过程中出现并已修复的错误：

v2.13 的返回键问题（不是 crash，而是按键被消费）：

```
MainActivity: #### onKeyDown #### ... KEYCODE_BACK   # v2.12 打开侧边栏时没有这一行
SoftKeyboard: ### onKeyDown ### keyCode : 4
```

原因是 DrawerLayout 在可见抽屉时消费 BACK，但打开的抽屉 lockMode=2，
`DrawerLayout.onKeyUp` 不会调用 closeDrawers()，Activity 的 onBackPressed 收不到。
修复并验证后的日志：

```
MainActivity: #### onKeyDown #### ... KEYCODE_BACK
MainActivity: ### onBackPressed ###
MainActivity: ### onBackPressed ### isDrawerOpen[START]: true -> closeDrawer
```

```
java.lang.NoSuchMethodError: No static method supportAkTagEditor()Z
  in class Landroid/os/DeviceEnvironment;
java.lang.NoSuchMethodError: No virtual method isUserUnlocked()Z
  in class Landroid/os/UserManager;
java.lang.NoSuchMethodError: No virtual method createDeviceProtectedStorageContext()
  in class Lcom/iriver/ak/music/MainActivity;
java.lang.NoSuchMethodError: No virtual method getLocales()Landroid/os/LocaleList;
  in class Landroid/content/res/Configuration;
java.lang.NoSuchMethodError: No interface method setNotificationUris(...)
  in class Landroid/database/Cursor;
java.lang.NoSuchMethodError: No interface method getOrDefault(...)
  in class Ljava/util/Map;
java.lang.IncompatibleClassChangeError: The method ...
  AkNowPlayingDao.insertList(java.util.List) ...
android.database.sqlite.SQLiteException: no such column: gain_track (code 1)
... no such column: sort_type (code 1)
```

所有原始 logcat 只保存在制作人的本机（未提交到仓库）。

## 音频流对比（build 1740）

2026-12-22 用 REMOTE_SUBMIX 抓取了原厂播放器和移植版播放
`Heart To Heart`（16bit / 44.1kHz / FLAC）时的 PCM 输出。两条流与同一份
FLAC 解码出的 PCM 对比均为 **逐位相同（左右声道全部帧，max abs diff = 0）**：

- 原厂 1740：偏移 0.348594 s，比较 7.532494 s；
- 移植版 v2.14：偏移 30.505964 s，比较 9.769524 s。

测试步骤、对照方法和限制见 [AUDIO-STREAM-TEST-1740.md](AUDIO-STREAM-TEST-1740.md)。
这次只覆盖一首 16-bit/44.1kHz FLAC 的两个片段，不包含 DSD、24-bit、
其他采样率、EQ/DAR/ReplayGain 或模拟输出。

## v2.17 三键导航实测（build 1740）

真机装 v2.17，重启后：底部 Services / Home / Back 三个触控区可见，使用原版
四圆点 / 房子 / 左箭头 PNG。点 Services 进入
`com.iriver.openservice/.OpenServiceActivity`；点 Home 关闭侧栏并回到主页
（打开侧栏、专辑详情时都试过）；点 Back 从专辑详情和顶层 Songs 列表回到
专辑画廊。`settings put system virtual_back_enabled 0` 隐藏 SP1000 旧圆形悬浮返回
键，重启后设置保持。截图 `images/11-v217-navbar-home.png`、
`images/12-v217-navbar-library.png`，实现细节见
[NAVIGATION-BAR-1740.md](NAVIGATION-BAR-1740.md)。未在 1730 上重测。

## v2.18 全局三键实测（build 1740）

v2.17 的三键只加在 MainActivity 的 content 里，所以进 OpenService / Settings 就消失。
v2.18 改为 `WindowManager` 的 `TYPE_SYSTEM_ALERT` 悬浮窗 `AkMusicQNavBar`；Back 改用
`InputManager.injectInputEvent` 全局注入 KEYCODE_BACK（反射，logcat 显示
`AkNavBar: back inject down=true up=true`）。

- OpenServiceActivity 页面：底栏仍在；点 Back → 焦点回到 AkMusicQ（截图
  `images/13-v218-global-nav-services.png`）。
- Settings 页面：底栏仍在；点 Back → AkMusicQ；重开 Settings 点 Home → AkMusicQ
  （截图 `images/14-v218-global-nav-settings.png`）。
- AkMusicQ 自身：专辑详情 → Back → 画廊（注入的全局 Back 仍走
  MainActivity.onBackPressed）。
- 重启后 `virtual_back_enabled=0` 保持，底栏仍在。
- 已知边界：悬浮窗属于 AkMusicQ 进程，force-stop/杀进程会消失，重开 app 恢复；
  其他 app 没有为这 52dp 做 inset，底部内容可能被挡住，需要滚动。


## v2.19 图标比例（build 1740）

参考图按 720×1280 换算的图标内容像素应为 Services 36×36、Home 36×40、Back 23×38。
v2.18 的 `FIT_CENTER` 把它放大了约 1.5 倍（实测 54×60、54×60、35×58）；v2.19 改
`ScaleType.CENTER` 后实测为 36×36、36×40、23×38。底栏仍 52dp，触控区仍是三个 240px
宽的等分，全局悬浮、Services/Home/Back 动作不变。截图
`images/15-v219-icon-proportions.png`。


## v2.22 全局底部 inset（build 1740）

v2.19 的全局三键把 Services / Settings 最下面 52dp 盖住。v2.22 在 app 启动时执行
`wm overscan 0,0,0,52`，实测 Settings 的 `android:id/content` 底边 =1176，正好在
底栏上沿；Services 页面也不盖。悬浮窗在 52 的 overscan 下设置 `lp.y=-52`，其
mFrame 为 [0,1176][720,1280]。Home/Back 在改动后仍可用。AkMusicQ 自己的 AppCompat
content 会再吃一层 inset（底边1124），所以主界面多约52px 空白，但不遮挡。
截图 `images/16-v222-no-overlap-home.png`、`images/17-v222-no-overlap-settings.png`、
`images/18-v222-no-overlap-services.png`。


## v2.23 按 Activity 切换 inset（build 1740）

v2.22 全局 overscan52 会把 AkMusicQ 的 AppCompat 多缩一层（content 到1124，出现
52px空位）。v2.23 在 AkMusicQ 前台时 `wm overscan reset`、`drawer_layout`
bottomMargin104、窗口 lp.y=0：content 底1176，无空位；一进 Settings（onPause）自动
`wm overscan 0,0,0,52`、margin0、lp.y=-52：Settings content 底1176、底栏 frame
[0,1176][720,1280]。点底栏 Back 回 AkMusicQ 后 onResume 又 reset，界面恢复无空位。
Services 同样正常。截图 `images/19-v223-no-gap-home.png`、
`images/20-v223-no-overlap-settings.png`。


## v2.24 固定 overscan + 关闭 AppCompat 重复 inset（build 1740）

v2.23 的上下跳来自切换 overscan 时窗口 lp.y 尚未同步；v2.24 不再切换，固定
`wm overscan 0,0,0,52`，并对 `action_bar_root` (0x7f090033) 调
`setFitsSystemWindows(false)`，消除 AppCompat 多消耗的52px。实测 AkMusicQ
`action_bar_root`、`android:id/content`、`drawer_layout` 底边都是1176；
Settings content bottom 1176；进/退 Settings 时 overscan 始终 (0,0,0,52)，导航
窗口 frame 保持 [0,1176][720,1280]，不再上下动。截图
`images/21-v224-fixed-inset-home.png`、`images/22-v224-fixed-inset-settings.png`。


## v2.25 导航键卡顿修复（build 1740）

v2.24 的 lifecycle 回调每次 onResume 都会在主线程 `Process.waitFor()` 等
`wm overscan`（尽管值已是52）。logcat：Back 注入 06:29:50.550 → overscan 日志
06:29:51.410（约860ms）；v2.25 删除回调，只在 install 执行一次。重新测试：
Back 注入后不再出现 wm overscan 日志，输入命令返回到焦点回 MainActivity 约93ms
（之前约765ms）。返回后 drawer_layout 底仍1176，overscan仍52，无空位。
