# Changelog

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

