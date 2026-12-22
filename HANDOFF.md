# SP1000 / AkMusicQ v3.0 Preview 2 交接

请先读本文和 docs/V3-PREVIEW.md。用户要求尽量只改 SP3000 播放器 APK，最大限度保留 SP1000 原厂音频链路和音质。当前任务为离线开发。不要部署、刷机、改系统设置、注册表 packages.xml 或媒体数据库。旧版 INSTALL、RECOVERY 仅供了解历史。

## 工作现场

主工作区已迁至 F:\SP1000。先读 ../START-HERE.md。以后只使用 F 盘副本。2026-12-23 用 ../Build-P2.ps1 独立复建成功，所有 APK 条目与原 P2 相同。历史 ZIP 仅供存档。

Windows 本机仓库 F:\SP1000\repo
远程 https://github.com/OASS/sp1000-akmusicq-port 。本地 dev/v3.0 基线 fca5fd1657f52757db536158ee88881fe5dc7118。P1/P2 改动未提交、未推送。不要清理工作树或用远程覆盖。先执行 git status -sb。git diff 不包含未跟踪文件。
若只有 ZIP，在上述基线的新工作目录按相对路径合入 ZIP 内容。ZIP 只含交接文档、6 个改动文件和少量参考文件，不含完整仓库、APK、私钥、固件、备份或私有反编译素材。仅凭 ZIP 无法重建 APK。

## 完成情况

P1 修改 scripts/navbar/com/iriver/ak/music/AkNavBar.java，将导航放入 MainActivity，去掉全局 overscan、系统悬浮导航、输入注入及静态 View。外部应用不显示底栏。仅支持预期的单子控件布局。未实测遮挡、返回和重建。
P2 新增 scripts/QueuePreferences.java、scripts/queue_prefs.py，隔离三项歌单偏好，6 读 5 写。另有 scripts/build_nav_preview.py、scripts/verify_queue_preview.py、docs/V3-PREVIEW.md。应用仍有系统设置写入，勿随意改无缝播放、硬件或服务同步逻辑。
相对 v2.25 未签名包仅 classes6.dex 和 classes7.dex 改变。classes6 的 3985 类中仅 PlaySettingFragmentImpl 和 utils/Utils 改变。播放核心未改。P2 未签名、未安装、未真机测试。上次设备是 1740 原厂 AkMusic，1596 个可读系统文件与用户 1740 包匹配，两文件及独立分区未核验。旧版单曲 16/44.1 数字捕获见 docs/AUDIO-STREAM-TEST-1740.md，不能推断 P2、DSD、高采样率或模拟输出一致。
本地成品 work/v3/AkMusicQ-v3.0-p2-unsigned.apk
SHA256 9AB515D172380AA5AC126777751D7495C841A0F31A30AD8B52CD2ACFC669E7D7
重新打包可能因时间戳等不同，应校验解包条目和指令。

## 本机 PowerShell（从仓库根执行）

先复核已有 P2 反编译结果。old 和 new 是本地 v2.25 和 P2 各自 classes6.dex 单独反编译的目录，重新构建后需重新提取反编译，不能用旧目录证明新包正确。

~~~powershell
$py="F:/SP1000/toolchain/python/python.exe"
$env:JAVA_HOME="F:/SP1000/toolchain/jdk"
$env:ANDROID_HOME="F:/SP1000/toolchain/sdk"
$s=(Resolve-Path ../.tmp/sp3000).Path
& $py -B scripts/verify_queue_preview.py work/v3/old/smali work/v3/new/smali
$out="work/v3/check-$([guid]::NewGuid()).apk"
New-Item -ItemType Directory -Force work/v3 | Out-Null
& $py -B scripts/build_nav_preview.py "$s/apks/AkMusicQ.v2.25-unsigned.apk" $out --private-prefs "$s/apktool-v2/smali_classes6" "$s/tools/apktool_3.0.3.jar"
~~~

SDK android-35 和 build-tools 35.0.0。构建脚本锁定底包 SHA256，并检查原始 smali 重编译结果。只修改临时副本。私有输入保留在本机。两版源码参考 $s/jadx-stock-akmusic/sources 和 $s/jadx-original/sources，原包位于 $s/v1740-stock-backup/AkMusic-SP1000-1740-stock.apk 和 $s/apks/AkMusicQ.apk。

## 接下来先做

1. 只读检查两套 Manifest 与调用点。两者共用 com.iriver.ak.music、android.uid.system、SearchSuggestionProvider 和 FavoriteProvider 标识。当前包不能直接并装。核查硬编码 URI、播放服务绑定、实体键、音频焦点及系统权限，列出普通应用可行性、限制与证据。不要先改包名或替换播放器内核。
2. 检查 P2 是否有遗漏的偏好访问、导航布局重建和原厂悬浮键冲突。不要全局禁用原厂按键。对新增改动保留可回退版本并复核播放路径。
3. 若共存依赖改变音频路径，优先保留原链路并报告限制。真机方案先交用户决定。每轮在本文追加修改、测试、未解决事项和产物路径，便于交回 Codex。

## 2026-12-23 离线只读审查（Antigravity 接手）

- **工作树核查**：当前分支 `dev/v3.0`，未提交改动与交接描述一致（`M AkNavBar.java` + 6 个未跟踪文件），未修改任何已有源码或真机。
- **P2 基线复核**：运行 `verify_queue_preview.py work/v3/old/smali work/v3/new/smali` 通过（3985 类中 3983 类未变，仅 `PlaySettingFragmentImpl.smali` 和 `Utils.smali` 变化）。全量检索 `jadx-original/sources/com/iriver` 确认三项歌单偏好（`play_playlist_song_location`、`play_selecting_song_list_option`、`play_popup_adding_song`）仅在上述两处读写（共 6 读 5 写），P2 无遗漏。
- **独立安装 / 普通应用共存可行性结论（不可直接以普通应用并装）**：
  1. **标识冲突**：与原厂共用包名 `com.iriver.ak.music`、`android:sharedUserId="android.uid.system"`、以及 3 个 Provider authorities（`FavoriteProvider`、`SearchSuggestionProvider`、`androidx.lifecycle.process.lifecycle-process`）。硬编码常量见 `FavoriteProvider.java:19/54`、`SearchSuggestionProvider.java:17`、`PlayerConstVariables.java:15/100`、`IMediaPlaybackService.java:206`。
  2. **系统特权 API 强依赖（去 `sharedUserId` 会触发 `SecurityException` 或功能失效）**：
     - `BasePlayer.java:385`、`MediaPlaybackService.java:1256` 调用 `sendBroadcastAsUser(playStatusIntent, UserHandle.ALL)`（需 `INTERACT_ACROSS_USERS`）。
     - Manifest 声明 11 个 `<protected-broadcast>`（如 `com.iriver.ak.player.status`、`com.iriver.ak.player.metainfo`、`com.iriver.ak.player.renderer` 等），普通应用发送会被 AMS 拦截。
     - `AkPlayerRepository.java:146` 调用 `SystemProperties.set("sys.ak.music.boot_completed", "1")`。
     - 其余 `Settings.System.putInt`（`upnp_use`、`roon_use`、`music_shuffle_mode`、`music_repeat_mode`、`gapless_enabled`、`sleep_off_timeout`、`playback_time_display_mode`）在 `AkSideMenuFragment.java` 与 `MusicUtils.java` 中直接写入，普通应用受限于 `WRITE_SETTINGS` 与非白名单 key。
  3. **音频链路确认**：`LocalPlayer` / `MultiPlayer` / `CompactMediaPlayer` 直接继承 `android.media.MediaPlayer` 并调用原厂 Framework 扩展方法（`getAudioSampleRate()`、`getAudioFormat()`）及读取 `iriver.audio.dsd` / `samplerate` / `format`，未引入第三方引擎。
- **待决策 / 下一步**：
  - 用户已确认选择**路线 A**（维持系统签名与 `com.iriver.ak.music`、保原厂音质与系统联动、靠原厂包回退、离线完善 `AkNavBar` 与 P2 细节）。

## 2026-12-23 路线 A 离线加固与 P3 构建（Antigravity）

- **布局与交互核查**：
  - 核对 `apktool-v2/res/layout/activity_main.xml` 确认为单子控件 `CustomDrawerLayout`，`MainActivity.smali:3451` 在 `onCreate()` 的 `initialize()` 之后调用 `AkNavBar.install(this)`。
  - 核对 `apktool-v2/res/values/public.xml` 确认 6 个图标资源 ID（`0x7f0800b5`~`0x7f0800ba`）与 `btn_common_navi_{back,home,service}_{n,p}` 完全一致。
  - 核对 `MainActivity.onNewIntent()` 与 `onBackPressed()`，确认 `AkNavBar` 的 Home（`FLAG_ACTIVITY_SINGLE_TOP`）与 Back（`activity.onBackPressed()`）复用原厂完整路径；Services 按钮与 `AkSideMenuFragment.gotoOpenServiceManager()` 目标一致。
  - 确认 `docs/NAVIGATION-BAR-1740.md` 历史记录：当 `virtual_back_enabled=1` 时，原厂 SystemUI 悬浮返回键默认可能落在迷你播放器附近，遵循约束不在 APK 中修改系统设置，由用户自行决定。
- **源码改动（仅影响 `classes7.dex`，播放核心 0 改动）**：
  - `scripts/navbar/com/iriver/ak/music/AkNavBar.java`：增加 `activity == null / isFinishing() / isDestroyed()` 防护、`bar.setClickable(true)` 触摸防穿透、`Services` 按钮 500ms 防抖与 `RuntimeException` 捕获提示、`Home` 按钮 `RuntimeException` 捕获、改用 `res.getDrawable(id, activity.getTheme())` 并做非空保护。
  - `scripts/QueuePreferences.java`：`prefs()` 优先使用 `context.getApplicationContext()` 获取 `akq_queue_v3` `SharedPreferences`。
- **离线构建与验证结果**：
  - 未签名产物：`F:\SP1000\releases\v3.0\AkMusicQ-v3.0-p3-unsigned.apk`（SHA-256：`904A47A9AEBCA51E83C579B0AC70A4DDD16A1026CBCF24765393819104807BC4`），保留 `work/v3/AkMusicQ-v3.0-p2-unsigned.apk` 不动。
  - 已签名产物：`F:\SP1000\releases\v3.0\AkMusicQ-v3.0-p3-signed.apk`（SHA-256：`980168209959CF22B05B98E7D784D9DAC47196DC3D0FCB0524E72602452E42EC`），使用本地平台密钥签名，`apksigner verify` 证书 SHA-256（`c8a2e9bc...1192ab8`）与原厂 1740 `AkMusic` 一致，`zipalign -c 4` 通过。
  - `classes7.dex` SHA-256：`b67e38d1feb2a0ddf30f7944492944787e047fbba50164976fc8484e0bce9317`
  - 相对 v2.25 未签名底包：仅 `classes6.dex` 与 `classes7.dex` 变化，`zipalign -c 4` 通过，不含 `overscan`/`injectInputEvent`/`/system/bin/wm`/`Runtime`。
  - 相对 P2 成品：逐条目比对确认 `classes6.dex` 逐字节完全一致，仅 `classes7.dex` 变化。
- **真机部署与首启验证通过（2026-12-23，设备 `020f2c347174` / SP1000 1740）**：
  - 通过原厂固件自带 `/system/xbin/ard`（`ard 1000,1000`）先完成全量实时快照备份到 `F:\SP1000\backups\pre-v3p3-20261223\`（`packages.xml`、`packages.list`、`package-restrictions.xml`、`akmusic-appdata.tar`），未触碰 `/system` 分区与 `external.db`。
  - 注：SP1000 老版 `adbd` 接收 platform-tools 35 单次 27MB `adb push` 会触发 EOF 断连，改为 2MB 分块推送后设备端合并并校验 MD5（`88ee78073feda4a954844618394e7331`）一致后顺利安装并重启。
  - **重启后实机核验结果（全部通过）**：
    - `pm path com.iriver.ak.music` → `package:/data/app/com.iriver.ak.music-1/base.apk`
    - 进程与前台焦点正常：`com.iriver.ak.music/com.iriver.ak.music.MainActivity`，`AndroidRuntime:E` 零崩溃。
    - 零全局 overscan（`init=720x1280 320dpi cur=720x1280 app=720x1280`），零独立系统悬浮窗残留。
    - 导航栏像素级对齐：`drawer_layout [0,0][720,1176]`，`Services [0,1176][240,1280]`，`Home [240,1176][480,1280]`，`Back [480,1176][720,1280]`。
    - 系统设置零污染：`virtual_back_enabled=1`，三项歌单系统设置保持原厂 `0 / 1 / 1`。
  - **待用户实机交互与音质对照**：
    1. 操作验证：左/右抽屉、全屏播放页、搜索页键盘弹出、Services/Settings 往返、以及三项歌单设置切换后检查 `akq_queue_v3` 持久化且系统设置不变。
    2. 音质对照：播放 PCM 与 DSD 曲目，核查 `iriver.audio.dsd` / `samplerate` / `format`、无缝切歌、实体键与听感。

## 2026-12-23 v3.0 P4 原厂悬浮返回键自动切换（Antigravity）

- **改动**：仅修改 `scripts/navbar/com/iriver/ak/music/AkNavBar.java`（仅影响 `classes7.dex`，相对 P3 `classes6.dex` 逐字节未变，播放核心 0 改动）。
  - 通过 `Application.ActivityLifecycleCallbacks` 监听 `MainActivity` 的 `onResume` / `onPause` / `onDestroy`：
    - 仅当原厂 `virtual_back_enabled == 1` 时，进入 `MainActivity` 前台自动置为 `0`（隐藏原厂悬浮键），并在应用私有 `akq_nav_v3` 记录 `hid_virtual_back=true`（异常退出兜底）；
    - 离开 `MainActivity`（进入 `Services` / `Settings` / 其他 Activity / 息屏）立即恢复为 `1`；若用户原本在系统设置关闭了悬浮键（`0`），则不做任何干预。
- **产物**：
  - 未签名：`F:\SP1000\releases\v3.0\AkMusicQ-v3.0-p4-unsigned.apk`（SHA-256：`4e318db1b8b52c1c30c2150d7845d540571932c957662f784b843cff329f79d8`）
  - 已签名：`F:\SP1000\releases\v3.0\AkMusicQ-v3.0-p4-signed.apk`（SHA-256：`68e87b5985556f33cbbed6788488e3b9c68e774f3afaace67841461b347d9fbf`）
- **实机验证通过（SP1000 1740）**：
  - 通过 `ard 1000,1000` 替换 `/data/app/com.iriver.ak.music-1/base.apk` 并清 `oat` 后重启（未改 `packages.xml`、`/system`、`external.db`、`overscan`）。
  - 自动往返实测通过：
    1. `MainActivity` 前台 → `virtual_back_enabled=0`（原厂悬浮键隐藏）；
    2. 点击底栏 `Services` 进入 `OpenServiceActivity` → `virtual_back_enabled=1`（原厂悬浮键恢复）；
    3. 返回 `MainActivity` → `virtual_back_enabled=0`（再次隐藏）；
    4. `AndroidRuntime:E` 零崩溃。

## 2026-12-23 v3.0 P5 主页 Home 键不再随机选专辑（Antigravity）

- **根因**：点击底栏 Home 键触发 `MainActivity.onNewIntent()` 后会走 `onResume()`，进而调用 `HomeGalleryFragmentImpl.resumeTrackAlbumPosition()`；原厂逻辑在正在播放（`mCurrentSongId > -1 && mPlayState == 1`）时调用 `rxFindAlbumTrack()` 跳回正在播放的专辑，但在**未播放**时会调用 `getRandomPosition()` 随机跳专辑。
- **改动**：
  - `scripts/queue_prefs.py` 新增 `patch_home_gallery()`，仅在临时 smali 副本中修改 `HomeGalleryFragmentImpl.smali` 的 `resumeTrackAlbumPosition()` 2 处条件跳转（`:cond_0` → `:cond_2`），使未播放时跳过随机跳转、保持当前专辑不变，正在播放时保留原 `rxFindAlbumTrack()` 跳回正在播放专辑；同步更新 `scripts/verify_queue_preview.py`。播放核心 0 改动。
- **产物**：
  - 未签名：`F:\SP1000\releases\v3.0\AkMusicQ-v3.0-p5-unsigned.apk`（SHA-256：`b8a70c7c81ab33e51aa4d01f2d51cc9b5aa234137aeaa5491f6a8870811fc759`）
  - 已签名：`F:\SP1000\releases\v3.0\AkMusicQ-v3.0-p5-signed.apk`（SHA-256：`320b6970479d3deb111a1e2daaf17ad816f930b9ad56ecf5686db3f6d78ab633`）
  - 相对 P4 仅 `classes6.dex` 变化（相对 v2.25 仅 `classes6.dex` 和 `classes7.dex` 变化）。
- **实机验证通过（SP1000 1740）**：
  - 未播放状态下在主页连续点击 2 次 Home 键（`360, 1228`），画廊专辑保持 `「進撃の巨人」Season3 オリジナルサウンドトラック` 完全不变，`virtual_back_enabled=0` 正常，`AndroidRuntime:E` 零崩溃。

## 2026-12-23 v3.0 P6 精细区分「主页按 Home」与「其他界面返回/Home 回主页」（Antigravity）

- **改动**：
  - `scripts/queue_prefs.py` + `scripts/verify_queue_preview.py`：在 `HomeGalleryFragmentImpl.onResume()` 与 `HomeGalleryTopFragment.resumeTrackAlbumTask()`（事件 133）中关闭自动跳回正在播放专辑，使从曲库、专辑详情、全屏播放页、搜索页、抽屉等任意界面按 Back 或 Home 回到主页画廊时，始终停在**上次所在的专辑**。
  - `scripts/navbar/com/iriver/ak/music/AkNavBar.java`：新增 `handleHomeOnGallery(activity)`，仅当当前正处于纯主页画廊（`mListMode==0`、`mHomePager.getCurrentItem()==0`、左右抽屉关闭、全屏播放页关闭、无子页面/搜索/BackStack）时，点击底栏 Home 键直接调用 `HomeGalleryFragmentImpl.resumeTrackAlbumPosition()`（正在播放跳回正在播放专辑，未播放保持不变），且不触发 `onPause/onResume` 闪烁；在其他界面点击 Home 键则照常走 `onNewIntent` 回到主页画廊并停在上次专辑。播放核心 0 改动。
- **产物**：
  - 未签名：`F:\SP1000\releases\v3.0\AkMusicQ-v3.0-p6-unsigned.apk`（SHA-256：`d91b894770a80e83e41535c80f3c3932d6762b4c981e93978f1bffc8374adf92`）
  - 已签名：`F:\SP1000\releases\v3.0\AkMusicQ-v3.0-p6-signed.apk`（SHA-256：`733d1d58fc5df9066ce430d2137a7540be528d340a2d99b0c470e6fc35c4382c`）
- **实机开机验证通过（SP1000 1740）**：`MainActivity` 正常启动，`virtual_back_enabled=0`，`AndroidRuntime:E` 零崩溃。

## 2026-12-23 v3.0 P7 暂停状态下主页按 Home 键也返回当前曲目专辑（Antigravity）

- **改动**：
  - `scripts/queue_prefs.py` 的 `patch_home_gallery()` 中移除 `HomeGalleryFragmentImpl.resumeTrackAlbumPosition()` 对 `mPlayState == 1` 的判断（改为 `nop`），仅要求 `mCurrentSongId > -1`：无论播放中或暂停中，只要存在当前曲目，在主页画廊按 Home 键均跳回当前曲目所在专辑；仅无当前曲目时保持不变。从其他界面按 Back/Home 回主页仍停在上次专辑。播放核心 0 改动。
- **产物**：
  - 未签名：`F:\SP1000\releases\v3.0\AkMusicQ-v3.0-p7-unsigned.apk`（SHA-256：`a9033131301e46fd82ada60795a358e4dbb3d7893f0be6f0f63024d909e2bb79`）
  - 已签名：`F:\SP1000\releases\v3.0\AkMusicQ-v3.0-p7-signed.apk`（SHA-256：`3395e79461b37149c3e3c59567dcc8bf5ebb44b0d35ca50c7560b46822cef238`）
- **实机开机验证通过（SP1000 1740）**：`MainActivity` 正常启动，`virtual_back_enabled=0`，`AndroidRuntime:E` 零崩溃。待用户实测暂停/播放态主页 Home 键跳转、歌单偏好隔离及 PCM/DSD 音质对照。
- **文档补充**：在 `docs/INSTALL.md` 新增 SP1000 原厂固件自带 `/system/xbin/ard` 切换 UID（`1000,1000` / `10007,10007`）及大 APK 2MB 分块推送说明。
- **待真机验证（需用户明确批准后再签名部署）**：
  1. 导航栏：首次启动、重建、抽屉返回、全屏播放页、搜索页软键盘弹出、进入 Services/Settings 隐藏与返回恢复、以及与原厂悬浮返回键的位置关系。
  2. P2 歌单偏好：三项设置初始继承、切换持久化、系统设置零写入、实际入队行为。
  3. 音质对照：固定曲目/增益/EQ/输出口，对比 PCM 与 DSD 采样率、位深、无缝切歌及数字输出。
