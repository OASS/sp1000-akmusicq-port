# SP1000 / AkMusicQ v3.0 交接说明

## 当前状态摘要（2026-12-25）

- **版本**：`v3.1.3`（已合并至 `main` 并打标签 `v3.1.3`）。
- **核心约束（已全部满足）**：仅修改移植播放器 APK（`classes6.dex` + `classes7.dex` + 内置原厂 `lib/arm64-v8a/libnative-fileutils.so`），播放核心 0 改动；不改 `/system` 分区、音频驱动、Framework 或 `external.db`；不使用全局 `wm overscan`；保留原厂 1740 回退能力。
- **工作区**：主工作区 `F:\SP1000`，仅 `F:\SP1000\repo` 为 Git 仓库（`https://github.com/OASS/sp1000-akmusicq-port`）。私有素材、密钥、固件、备份位于仓库外，严禁提交。
- **当前真机状态**：设备 `020f2c347174`（SP1000 build 1740）已部署 `v3.1.3` 签名版并确认稳定，内置原厂 64 位库后系统自动永久锁定 `arm64-v8a`；部署前实时备份位于 `F:\SP1000\backups\pre-v3p3-20261223\`。
- **正式产物**（位于 `F:\SP1000\releases\v3.1\`）：
  - 未签名：`AkMusicQ-v3.1.3-unsigned.apk`（SHA-256：`c92e38dd5c3c65233ec74e8dded2abfbda06e4b7abd755aa45ff1b6775956367`）
  - 已签名：`AkMusicQ-v3.1.3-signed.apk`（SHA-256：`e393eba1a20c465cb3167b531c681153c500c3ed8b2c0ad698a2a1b2bec0d652`）
  - 一键部署包：`SP1000-AkMusicQ-v3.1.3-DeployKit.zip` + `AI-DEPLOY-v3.1.3.md`

## v3.0 ~ v3.1.3 相对 v2.25 的全部改动

1. **应用内三键导航栏（`scripts/navbar/com/iriver/ak/music/AkNavBar.java` → `classes7.dex`）**：
   - 移除 `wm overscan`、全局 `TYPE_SYSTEM_ALERT` 悬浮窗及 `InputManager` 反射输入注入，底栏挂载在 `MainActivity` 的 `android.R.id.content` 底部（`52dp` = `104px`，`ScaleType.CENTER`），`drawer_layout` 自动上移 `52dp` 无遮挡。
   - 增加 `ActivityLifecycleCallbacks` 自动切换原厂悬浮返回键（`virtual_back_enabled`）：进入 `MainActivity` 前台自动隐藏，仅在屏幕亮着离开 `MainActivity`（`onStop` 或点击 `Services` 跳转外部 App）时恢复；息屏/亮屏时通过 `PowerManager.isInteractive()` 与 `sHiddenByNavBar` 短路免重复切换；**v3.1.3 优化**：播放器内非画廊页面按 `Home` 键改为原地反射调用 `MainActivity.onNewIntent()`（不走 `onPause/onResume`）且移除 `onPause` 恢复逻辑，彻底消除从其他界面按 Home 时原厂返回小圆点短暂闪烁的问题（已实机验证 `IrVirtualKeyView` 0 次触发）。
   - 增加生命周期/异常防护、触摸防穿透及 `Services` 500ms 防抖。
2. **歌单偏好隔离（`scripts/QueuePreferences.java` + `scripts/queue_prefs.py` → `classes6.dex` & `classes7.dex`）**：
   - 将 `play_playlist_song_location`、`play_selecting_song_list_option`、`play_popup_adding_song`（6 读 5 写，覆盖全源码无遗漏）写入隔离至应用私有 `akq_queue_v3` `SharedPreferences`；无本地值时继承系统设置，不污染系统键。
3. **主页画廊、二级返回与弹窗修复（`scripts/queue_prefs.py` + `AkNavBar.java`）**：
   - 在主页画廊按 Home 键（v3.1.1）：**正在播放**时直接滚回当前播放专辑（不触发 `onPause/onResume` 闪烁）；**不在播放（暂停/停止）**时随机选一张专辑。
   - 从曲库、专辑详情、全屏播放页、搜索页、抽屉等其他界面按 Back 或 Home 回到主页画廊时，始终回到**上次浏览的专辑**。
   - **v3.0.1 修复**：修正 `MainActivity.onBackPressed()` 中 v2.14 遗留时序问题（先判断是否存在二级子页面再发 `postEventBackKey()`），解决 Folder → Internal Storage 等二级界面按返回直接连退回主页的问题；通过 `DialogDisplayTracker.registerDialog()` 调用 `AkNavBar.styleDialog()`，统一修复原生 `AlertDialog`（如删除歌曲确认弹窗）在 Android 6 白底白字问题。
   - **v3.1.1 治本修复**：`scripts/build_nav_preview.py` 新增 `--arm64-lib` 参数（`Build-V3.ps1` 自动传入），将 SP1000 原厂 30KB `/system/lib64/libnative-fileutils.so` 直接打包进 APK 的 `lib/arm64-v8a/`，彻底根除更新 APK 后系统将进程降级为 32 位 `armeabi-v7a` 导致 Folder 转圈的问题。
4. **SP3000 内置标签编辑器恢复（v3.1，`scripts/queue_prefs.py`）**：
   - 将 `ConstVariables.MODE_SINGLE_EDIT_MENU_ENABLE` 由 `false` 改为 `true`，恢复 Folder 列表的单曲元数据编辑功能（`SingleEditTagDialogFragment` + 纯 Java `org.jaudiotagger`，支持改写 Title / Artist / Album / Genre 并调用 `MediaScannerConnection.scanFile` 刷新曲库，零音质/链路影响，已实机验证通过）。
   - 同时确认**歌词显示**在 SP1000 上依赖原厂 `android.media.LyricExtractor` 开箱即用；**VU 电平表**不在播放器 APK 内（且 `Visualizer` 存在音频链路风险）、**ReplayGain / DAR / BT Sink / 专属硬件**均依赖 SP3000 私有 Framework 或硬件，不建议强开。
5. **双播放器共存研究结论**：
   - 原厂与移植版共用 `com.iriver.ak.music`、`android.uid.system` 及 3 个 Provider authorities，且源码强依赖 `sendBroadcastAsUser(..., UserHandle.ALL)`、11 个 `<protected-broadcast>`、`SystemProperties.set` 和多个 `Settings.System` 写入。以普通应用直接并装会触发 `SecurityException` 或丧失系统联动，故确认采用**路线 A**（保留系统签名与原厂音质链路，靠 `/data` 挂载与原厂备份回退）。

## 构建、验证与部署速查

- **一键构建**：在 `F:\SP1000` 执行 `.\Build-V3.ps1`（加 `-Sign` 可自动签名并校验 `zipalign`）。
- **临时权限切换**：SP1000 原厂固件自带 `/system/xbin/ard`（`ard 1000,1000 ...`），详见 `docs/INSTALL.md`；推送 27MB 大 APK 建议拆分为 2MB 小块推送后在设备端合并并校验 `md5sum`，避免老版 `adbd` EOF 断连。
- **64 位原生库要求**：部署 `/data/app/com.iriver.ak.music-1/base.apk` 时需同步将原厂 `/system/lib64/libnative-fileutils.so` 复制到 `/data/app/com.iriver.ak.music-1/lib/arm64/`，保持 `primaryCpuAbi=arm64-v8a`，避免降级 32 位导致 `BrowserJNIUtils` 失败及 Folder 转圈。
- **快速回退原厂 1740**：通过 `ard 1000,1000` 恢复 `F:\SP1000\backups\pre-v3p3-20261223\packages.xml`（`0660`）、删除 `/data/app/com.iriver.ak.music-1` 后重启即可。
