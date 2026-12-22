# v3.0 应用内导航实验

基线为 fca5fd1。当前分支只做离线构建。旧版 INSTALL 中的系统设置和注册步骤不适用于本实验。

## 构建与验证

Windows、Python 3.11+、JAVA_HOME 指向 JDK 21，ANDROID_HOME 下安装 android-35 和 build-tools 35.0.0。输出路径需尚未占用。

    python scripts/build_nav_preview.py AkMusicQ.v2.25-unsigned.apk preview-unsigned.apk

输入为本地保留的未签名构建，脚本校验其 SHA-256。输出不签名、不部署。对齐和 ZIP 校验后逐项比较，只有 classes7.dex 可以变化。仓库不包含原始 APK。旧版 smali 补丁仍是历史基线，重建预览需要额外执行上面这一步。

## 边界

两份原始 manifest 都声明 com.iriver.ak.music、android.uid.system，以及相同的 SearchSuggestionProvider 和 FavoriteProvider authorities。预览仍保留这些标识，不能与原厂版并装。独立版需要分别核查 provider URI 引用、服务绑定、硬件按键分发、系统 API 权限和设备安装限制。若普通应用权限无法满足，保留原厂播放服务作为另一个研究方向，先核实可公开调用的接口。

两套反编译代码的 LocalPlayer 都使用 CompactMediaPlayer 和 android.media.MediaPlayer。既有 [音频测试](AUDIO-STREAM-TEST-1740.md) 仅覆盖单曲 16/44.1 的数字捕获。预览未改变音频代码，仍需单独验证高采样率、DSD、切歌和音频焦点。

## 待验证

旧版界面记录中 android.R.id.content 为 FrameLayout，直接子控件为 DrawerLayout。预览仅在单子控件结构下预留 52dp 并添加底栏。布局不符时跳过安装。验证首次进入、重建、抽屉返回、迷你播放器和全屏播放页。确认原厂浮动返回键没有遮挡按钮。进入 Services 和设置后应用底栏应消失，返回后只出现一次。预览不会主动清除历史 overscan 或更改系统设置。

## P2 歌单偏好隔离

在上述命令末尾追加 --private-prefs <smali_classes6目录> <apktool_3.0.3.jar>，指定新的输出文件。使用 Python -B 运行。源目录会复制到临时目录，先完整重编译验证 classes6.dex 除头部外逐字节匹配，再修改副本。P2 允许变化的条目为 classes6.dex 和 classes7.dex。

PlaySettingFragmentImpl 和 utils/Utils 的 6 个读取点、5 个写入点改用 QueuePreferences。play_playlist_song_location、play_selecting_song_list_option、play_popup_adding_song 只写应用私有 akq_queue_v3 偏好。没有本地值时沿用系统设置及原有缺省逻辑。此改动不迁移或清空任何已有系统值。仍使用原包名，应用数据目录与原厂播放器未隔离。

不把 gapless_enabled、随机/循环模式、睡眠计时、AK Connect、Roon 或 AMP 控制重定向到私有存储。这些功能可能涉及系统服务同步。P2 仍有其他系统设置写入路径，未承诺零写入。未修改原厂音频代码、DSP、采样率或音量策略。比较基准是 v2.25，不能据此断言与 SP1000 原厂所有格式表现相同。

运行验证需检查三个选项的初始值、切换、进程重启后持久化、系统设置不变、实际加入队列行为及外部播放控制。音频对照需固定曲目、增益、EQ 和输出口，记录采样率、通道、位深、输出设备、无缝切歌以及可获得的数字样本，分别覆盖 PCM 与 DSD。没有实测前不发布。
