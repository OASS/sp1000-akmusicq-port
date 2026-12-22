# SP3000 → SP1000: AkMusicQ Android 6 compatibility port

把 **SP3000 固件（update 1510）里的 AkMusicQ 播放器**搬到更老的 **Astell&Kern SP1000**
（Android 6.0.1 / API 23 / build 1730、1740）上的个人研究项目。

当前状态：**v3.0.1（2026-12-23，SP1000 build 1740 已实机验证稳定）**。
- **零全局侵入导航栏**：彻底移除 v2.25 的全局 `wm overscan`、系统悬浮窗和输入注入，将 SP3000 底部三键（Services / Home / Back）收回到 `MainActivity` 应用内（52dp，像素级对齐）；同时随生命周期自动管理 SP1000 原厂悬浮返回键——在播放器内自动隐藏，切到 Services / Settings / 外部应用自动恢复。
- **主页画廊、二级返回与弹窗修复**：从其他界面按 Back 或 Home 返回主页画廊时停在上次浏览的专辑；在主页画廊按 Home 键时，有当前曲目（播放中或暂停中）滚回当前曲目专辑，无曲目时保持不变（不再随机跳转）；修复 Folder 等二级界面按返回连退回主页的问题；修复删除歌曲等原生 `AlertDialog` 在 Android 6 白底白字问题。
- **歌单偏好隔离**：将 3 项播放队列/弹窗偏好写入隔离至应用私有存储，不污染系统设置；播放核心 0 改动，最大限度保留 SP1000 原厂音频链路与音质。
- **v2.16+ 免数据库迁移**：原厂 1730/1740 `external.db` 直接可用，媒体重扫不破坏曲库；保留侧边栏 SP1000 dock AMP 入口与电源开关。

历史细节见 [HANDOFF.md](HANDOFF.md)、[docs/V3-PREVIEW.md](docs/V3-PREVIEW.md) 与 [docs/NAVIGATION-BAR-1740.md](docs/NAVIGATION-BAR-1740.md)。

> 本项目是非官方研究记录，与 Astell&Kern 无关。仓库**不含** AkMusicQ APK、固件镜像、
> 签名私钥或任何受版权保护的原始文件。只包含文档、针对原始 APK 的补丁与参考脚本。

| 项目 | 值 |
|---|---|
| 来源 | SP3000 update 1510，`/system/priv-app/AkMusicQ/AkMusicQ.apk` |
| 原 APK SHA-256 | `23ef7d39ea986982795afa20c8b866a2410c1ebcfeda3e2a72889ec5eda7a92d` |
| 目标 | SP1000，Android 6.0.1，MMB29T，build 1730 / 1740，API 23 |
| 包名 | `com.iriver.ak.music`（sharedUserId `android.uid.system`，platform 签名） |
| 当前版本 | **v3.0.1**（基于 v2.25 底包，仅修改 `classes6.dex` 与 `classes7.dex`，播放核心 0 改动） |
| v3.0.1 签名 APK SHA-256 | `7d4a9d2fbb0b98bfbd85bdef63a722716f21ee57ed976cbb10ec447300dd8798` |
| v3.0.1 未签名 APK SHA-256 | `fc6f21a96716f32685edf13b2ef17f34573cd47c6be5ca13d286789091a0c4e8` |

> 最终 APK 不放进仓库（版权与仓库体积考虑）。哈希用于校验你自己构建出的 APK 是否一致；
> 构建方法见 [docs/BUILD.md](docs/BUILD.md)。

## 结果一览

| 界面 | 截图 |
|---|---|
| 首页画廊 | ![Home Gallery](docs/images/01-home-gallery.png) |
| Now Playing（播放在走） | ![Now Playing](docs/images/02-now-playing.png) |
| 修复后的侧边菜单 | ![Side menu](docs/images/03-side-menu-fixed.png) |
| v2.11：AMP 行与开关 | ![AMP sidebar](docs/images/05-amp-sidebar-v2.11.png) |
| v2.12：三个带开关的行置顶 | ![Sidebar v2.12](docs/images/07-amp-sidebar-v2.12.png) |
| v2.15：Playlist2 重新显示歌曲 | ![Playlist fixed](docs/images/08-playlist-fixed-v2.15.png) |

已实际验证：

- 冷启动、多次重启后仍能启动；`pm path` 指向 `/data/app/com.iriver.ak.music-1/base.apk`；
- 主界面能显示专辑封面、歌曲列表、本机媒体库；
- 点歌能开始播放；底部迷你播放器显示歌名、歌手、封面和暂停按钮；
- 可进入 Now Playing 界面并显示 `24bit / 48kHz / FLAC`、进度与总时长；
- 截图间播放进度从 `0:21` 走到 `0:41`，`dumpsys audio` 出现 AkMusic 的 AudioFocus；
- 播放/暂停切换正常；
- 修复了侧边菜单里 File Drop 不可用时留下的空白占位行；
- 侧边栏新增 AMP 行与电源开关；点击 AMP 可打开 SP1000 的 AMP 设置页
  （Low Gain / High Gain / AMP LED / 版本）；
- AMP 开关跟随 `InputManager.getExternalDockState()`；测试时未连接 AMP（state 0），
  开关按 SP1000 的设置逻辑显示为禁用。实际连接 AMP 后的开/关动作未做硬件验证。
- v2.12：侧边栏顺序改为 **AK Connect → Roon Ready → AMP → Services → Equalizer →
  DAC Filter → Timer Settings**；关闭 AK Connect 时 Library/Speaker 面板收起，
  三个开关行仍保持在最上面，无空行。
- v2.13：修复侧边栏打开时按返回键无反应；现在 BACK 可关闭侧边栏并回到原页面。
  专辑详情、Now Playing、AMP 设置页的 BACK 也已实测可返回。
- v2.14：修复右上角列表按钮进入的曲库页面（Songs 等）按 BACK 无反应；
  现在曲库顶层按 BACK 回到封面画廊。
- v2.15（数据库）：修复打开用户播放列表为空。原 SP1000 的
  `audio_playlists_map_info` 视图没有 `gain_track`/`gain_album`，播放列表成员查询报
  `no such column: gain_track`；重建该视图后 Playlist2 显示 17 首、Playlist1 8 首。
- **build 1740（1.74）复验**：从 1730 直接 OTA 到 1740 时 `/data` 状态没有被清，
  `pm path` 仍是 data-app；恢复出厂后状态才被清除。随后以恢复出厂后的 1740 原厂
  `packages.xml` / `external.db` 重新迁移安装成功（原厂 AkMusic APK 与 1730 相同，
  DB schema 相同），Now Playing 播放进度 `0:02 → 0:40`、AudioFocus 正常
  （截图 `docs/images/09-1740-reinstall-nowplaying.png`）。
- **注意：手动“重新扫描媒体”会把 MediaProvider 的表/视图重建回原厂结构**
  （`files` 的 gain 三列消失，logcat 重新报 `no such column: gain_track`），
  Songs 等列表又会空白。需要从当前数据库重新运行 `scripts/media_db_migrate.py`
  再重启；不要用旧数据库快照覆盖。详见 [docs/INSTALL.md](docs/INSTALL.md)。
- **音频流对照**：用 REMOTE_SUBMIX 抓取原厂 1740 与移植版播放同一首
  `Heart To Heart` FLAC 时的 PCM；两条流均与源 FLAC 解码 PCM 逐位相同
  （左右声道全部帧，max abs diff=0）。见
  [docs/AUDIO-STREAM-TEST-1740.md](docs/AUDIO-STREAM-TEST-1740.md)。

**限制：**SP1000 没有的 SP3000 专有功能已被关闭；并非所有界面和功能都逐项验证过。
不要把它当作“完整可用的官方 SP3000 播放器固件”。详见 [docs/VERIFICATION.md](docs/VERIFICATION.md)
与 [docs/COMPATIBILITY.md](docs/COMPATIBILITY.md)。

## 为什么不是简单“改个 minSdk”

SP3000 的 AkMusicQ 编译为 Android 10（minSdk 29），并且有三个额外障碍：

1. **安装拦截**：SP1000 的 A&K `PackageManagerService` 在 `ro.debuggable=0` 时运行
   `CHECK_APK_VALIDATION`。由 AOSP platform 证书重签、又不在白名单中的包会被拒绝，
   错误是 `INSTALL_FAILED_INVALID_APK`（`Not apk supported` 来自 session 路径）。
2. **运行时缺 API**：从 `DeviceEnvironment.supportAkTagEditor()` 开始，逐层补了
   用户解锁/设备加密存储、Locale、Cursor、Map、Room 默认方法等 Android 6 没有的接口。
3. **MediaProvider schema 不同**：SP3000 的媒体查询用了 `gain_track`、`gain_album`、
   `sort_type`，SP1000 的 `external.db` 没这些列。只修 app 不够，数据库也得迁移。

完整的技术说明与逐项改动见 [docs/COMPATIBILITY.md](docs/COMPATIBILITY.md)；
当天的排查记录见 [docs/WORKLOG.md](docs/WORKLOG.md)。

## 仓库结构

```text
.
├─ README.md
├─ CHANGELOG.md
├─ LICENSE
├─ artifacts/
│  └─ SHA256SUMS.txt         # 原 APK / 中间产物 / 最终 APK 的 SHA-256
├─ docs/
│  ├─ WORKLOG.md              # 当天工作记录
│  ├─ COMPATIBILITY.md        # 兼容性改动清单与原因
│  ├─ BUILD.md                # 从原 APK 重建的过程
│  ├─ INSTALL.md              # 在 SP1000 上的安装方式（含系统状态改动）
│  ├─ VERIFICATION.md         # 已经验证/未验证的内容
│  ├─ RECOVERY.md             # 备份和回退
│  └─ images/                 # 实机截图
├─ patches/
│  ├─ akmusicq-smali.patch    # apktool 解码后的 smali 改动（24 个文件）
│  └─ mediaprovider.sql       # MediaProvider schema 迁移 SQL
└─ scripts/
   ├─ patch_manifest_dex.py   # minSdk 29→23、versionCode 1→2、DEX 039→035
   ├─ rebuild_patched_apk.py  # 替换 smali 汇编出的 classes6.dex，并修 DEX 头
   ├─ BuildSmaliDex.java      # 用 apktool 自带的 SmaliBuilder 汇编单个 dex
   ├─ media_db_migrate.py     # external.db 迁移
   ├─ register_updated_system_app.py  # 生成 packages.xml 的 updated-system-app 状态
   └─ ampsupport/             # 侧边栏 AMP 开关 helper 的 Java 源码
```

## 快速开始

准备：

- 合法取得的 SP3000 update 包 / `AkMusicQ.apk`；
- JDK 21、Python 3.11+、Android build-tools（`zipalign`、`apksigner`、`aapt2`）；
- apktool 3.0.3；
- AOSP platform key（`platform.pk8` / `platform.x509.pem`），因为原 APK 和
  `sharedUserId=android.uid.system` 都用它。

重建的大致顺序：

1. `python scripts/patch_manifest_dex.py AkMusicQ.apk AkMusicQ.stage1-unsigned.apk`
2. zipalign + 用 platform key 签名；`apktool d` 解码到 `work/`。
3. 从 `work/` 运行 `git apply ../patches/akmusicq-smali.patch`；
   按 BUILD.md 修改 `apktool.yml` 的 minSdk/versionCode。
4. 用 `BuildSmaliDex.java` 汇编 `smali_classes6`，再用 `rebuild_patched_apk.py`
   替换 stage1 的 `classes6.dex`，zipalign + 签名，得到 v2.14 APK。
5. 按 [docs/INSTALL.md](docs/INSTALL.md) 写入 SP1000 并用
   [docs/VERIFICATION.md](docs/VERIFICATION.md) 的步骤检查。

每一步的实际命令与注意事项见 [docs/BUILD.md](docs/BUILD.md)。
**不要**在未备份的情况下直接把设备上的 `packages.xml` 或 MediaProvider 数据库覆盖掉。

## 已知限制

- 以下 `DeviceEnvironment` 开关在 SP1000 的 framework 中不存在，运行时改为 false：
  `supportFirebaseMode`、`supportLevelMeter`、`supportXmosWithUsb`、`supportAkReplyGain`、
  `supportAudioDAR`、`supportHwDAR`、`supportAkTagEditor`、`supportAkBTSink`、
  `supportHighDrivingMode`。
- 目前只验证了：启动、专辑/歌曲列表、选歌播放、暂停/恢复、Now Playing、重启后启动与播放、侧边菜单。
- AMP 电源开关的逻辑与 SP1000 自带 AMP 设置页一致（`setExternalDockPower`），
  但当前没有实体 AMP 可接，未验证实际开关/增益效果。
- **未完整测试**：EQ、DAC Filter、搜索、文件夹、播放列表、AK Connect/DLNA、Roon、蓝牙、
  DAR、ReplayGain、标签编辑、服务等。
- 安装方式会修改系统的 PackageManager 状态和 MediaProvider 数据库。恢复出厂一定
  会清掉这些改动；2026-12-22 的 1.73→1.74 OTA 实测没有清 `/data`，但这不是保证，
  仍需按新 build 重新确认并备份。
- 已在 SP1000 build 1730 和 1740（Android 6.0.1）上验证；其他固件版本不保证。

## 免责声明与许可

本项目仅为互操作性与个人研究用途。AkMusicQ、SP1000/SP3000 及商标归其权利人所有；
截图中的专辑封面归各自权利人所有。

代码与文档采用 [MIT License](LICENSE)；该许可**不适用于**原厂固件、APK 或其衍生物。
你应自行确认持有合法的原始 APK 并遵守当地法律与许可。
