# Installing on SP1000 (build 1730 / 1740)

> **High risk / research procedure.** This changes `/data/system/packages.xml`.
> v2.16 no longer needs to change the MediaProvider database (v2.14/v2.15 did).
> A malformed `packages.xml` can prevent boot.
> Back up the files below first. This is not an official installation method.
> The repository does not provide a root exploit. You need a way to read/write files
> as system/root on your own device. Do not try this on a device you cannot recover.

Target: SP1000, Android 6.0.1, build 1730 or 1740 (`MMB29T`), `com.iriver.ak.music`.

**v2.16 note:** use the v2.16 APK and **skip section 3 (MediaProvider database
migration entirely)**. The v2.16 app selects `0 AS gain_track` / `0 AS gain_album` /
`0 AS sort_type` instead of the columns that stock SP1000 does not have, so the
stock 1730/1740 `external.db` works as-is. This also means a manual media rescan
(which resets the DB schema) no longer breaks Songs/Playlists. The v2.15 database
fix below is only history for older builds.

**v2.17 note:** after installing the v2.17 APK, turn off the SP1000 SystemUI
floating Back overlay so it does not overlap the mini-player's next button:

```sh
adb shell settings put system virtual_back_enabled 0
```

The new bottom bar has its own Back key. To restore the floating button, set the
value back to 1. The setting persists across reboot (see
[NAVIGATION-BAR-1740.md](NAVIGATION-BAR-1740.md)).

## 0. Back up first

### Getting temporary system / app UID on SP1000 (`ard`)

Stock SP1000 firmware (build 1730 / 1740) ships with a setuid-root helper binary
at `/system/xbin/ard`:

```text
-rwsr-x--- root shell /system/xbin/ard
```

Because `adb shell` runs as `uid=2000(shell)`, it can invoke `ard` directly to
switch UID/GID without modifying `/system` or using a generic root exploit:

```sh
adb shell 'ard 1000,1000 id'     # uid=1000(system) — for /data/app and /data/system/packages.xml
adb shell 'ard 10007,10007 id'   # uid=10007(u0_a7) — for MediaProvider external.db (v2.15 and earlier only)
```

Typical usage:
- Push files with normal `adb push` into `/data/local/tmp/` first (note: with
  newer host `adb` / platform-tools 35, pushing a ~27 MB APK in one shot can
  trigger `EOF` on SP1000's Android 6 `adbd`; splitting into 2 MB chunks,
  concatenating on-device, and verifying `md5sum` avoids disconnects).
- Use `ard 1000,1000 ...` to read/write `/data/system/packages.xml` and copy
  `base.apk` into `/data/app/com.iriver.ak.music-1/`.
- Plain `adb shell id` remains `uid=2000(shell)`; this only uses the device's
  existing stock `ard` utility and leaves `/system` untouched.

### Files to back up

At minimum back up (as the system UID or root):

```text
/data/system/packages.xml
/data/system/packages.list
/data/system/users/0/package-restrictions.xml
/data/data/com.iriver.ak.music/databases
/data/data/com.iriver.ak.music/shared_prefs
/data/data/com.iriver.ak.music/files
/data/data/com.android.providers.media/databases/external.db
/data/data/com.android.providers.media/databases/external.db-wal
/data/data/com.android.providers.media/databases/external.db-shm
```

The full original system partition (`system.img`) was also kept by the author.
See [RECOVERY.md](RECOVERY.md).

## 1. Put the APK at the data-app path

Push the built APK to `/data/local/tmp/`, then from a root/system-UID shell:

```sh
mkdir -p /data/app/com.iriver.ak.music-1/lib/arm64
cp /data/local/tmp/AkMusicQ-SP1000-v2.14.apk /data/app/com.iriver.ak.music-1/base.apk
cp /system/lib64/libnative-fileutils.so /data/app/com.iriver.ak.music-1/lib/arm64/libnative-fileutils.so
chown -R 1000:1000 /data/app/com.iriver.ak.music-1
chmod 755 /data/app/com.iriver.ak.music-1 /data/app/com.iriver.ak.music-1/lib /data/app/com.iriver.ak.music-1/lib/arm64 /data/app/com.iriver.ak.music-1/lib/arm64/libnative-fileutils.so
chmod 644 /data/app/com.iriver.ak.music-1/base.apk
```

Copying stock `/system/lib64/libnative-fileutils.so` into `lib/arm64/` ensures
`PackageManager` keeps `primaryCpuAbi="arm64-v8a"` instead of downgrading the
process to 32-bit `armeabi-v7a` (which otherwise breaks `BrowserJNIUtils` and
leaves the Folder tab spinning indefinitely after a media rescan).

Doing only this step produced `Application package com.iriver.ak.music already
installed. Skipping duplicate.` in logcat after reboot on the test device. The
packages.xml state in the next step is what makes PackageManager load it.

## 2. Make it an “updated system app” in packages.xml

Pull a current copy first (use whatever your root/UID setup allows):

```sh
adb exec-out ... cat /data/system/packages.xml > packages.xml
```

Generate a modified copy on the host:

```sh
python scripts/register_updated_system_app.py packages.xml packages.modified.xml
```

The script (specific to this package/version) changes the active
`<package name="com.iriver.ak.music" ...>` entry:

- `codePath="/system/priv-app/AkMusic"` → `/data/app/com.iriver.ak.music-1`
- `nativeLibraryPath=...` → `/data/app/com.iriver.ak.music-1/lib`
- `version="1"` → `"2"`
- adds `0x80` (`FLAG_UPDATED_SYSTEM_APP`) to `publicFlags`

and adds a sibling entry:

```xml
<updated-package name="com.iriver.ak.music" codePath="/system/priv-app/AkMusic"
  ft="..." it="..." ut="..." version="1" nativeLibraryPath="/system/priv-app/AkMusic/lib"
  primaryCpuAbi="arm64-v8a" sharedUserId="1000" />
```

Copy it back to `/data/system/packages.xml` with the original owner (`system` /
UID 1000) and mode `0660`, sync, and **reboot**. Do not edit `packages.list`;
PackageManager regenerates it.

After boot:

```sh
adb shell pm path com.iriver.ak.music
# expected:
# package:/data/app/com.iriver.ak.music-1/base.apk
```

Do **not** retry `adb install` / `pm install`; the A&K validation hook will reject
the platform-signed build before it reaches this state.

## 3. Migrate MediaProvider database (needed for the library)

Symptoms before this migration: app runs, but media queries log
`SQLiteException: no such column: gain_track` / `sort_type` and lists stay empty.

On the test device, MediaProvider is UID 10007 and its database lives at:

```text
/data/data/com.android.providers.media/databases/external.db
```

Procedure used:

1. `adb shell am force-stop com.android.providers.media`
2. With the same UID (10007) capture `external.db`, `external.db-wal`,
   `external.db-shm` to the host. (The WAL has pending changes; do not omit it.)
3. Run:
   ```sh
   python scripts/media_db_migrate.py external.db external-migrated.db
   ```
   This uses Python's sqlite3 backup API and applies `patches/mediaprovider.sql`.
4. Write `external-migrated.db` back to the provider directory as `external.db`
   (owner UID 10007, mode 0660). Remove the old `external.db-wal` and
   `external.db-shm` so SQLite cannot replay stale pages against the new file.
5. Reboot.

**v2.15 note (playlist empty):** rerun the same command on an already-migrated DB;
`media_db_migrate.py` detects the existing `files.gain_track/gain_album/sort_type`
columns and applies only `patches/mediaprovider-playlist-members.sql` (rebuilds
`audio_playlists_map_info`). Then write it back and **reboot** — starting the app
without a reboot made MediaProvider run `updateDatabase` from version 0 and revert
the views to the stock SP1000 definitions.

Keep the original database + WAL/SHM archive until you are done.

## 4. First run / what to expect

- The app appears as normal AkMusic. Its main activity has the HOME category.
- On first launch the tutorial is shown. After working through it, your library
  (Albums / Songs) should load; cover art is shown from MediaStore.
- Tap a song to play. The mini player shows the track, and a swipe-up opens
  Now Playing. A normal run shows bit depth / sample rate / FLAC and a progress bar.
- The final tested path did not need clearing the app's old data.
- A system dialog “Firmware update information … 1.74” may appear when online.
  Tap **CANCEL**. Do not apply an official update: it can remove the modified
  data-app state and MediaProvider schema.

## 5. Undo

See [RECOVERY.md](RECOVERY.md). The basic undo is: restore the original
`packages.xml`, restore the pre-migration `external.db*`, remove
`/data/app/com.iriver.ak.music-1`, and reboot. The original system APK was never
modified, so it is available to the system as soon as the data-app override is
removed.

## build 1740 (1.74) reinstall record — 2026-12-22

- While the 1730 port was installed, the official 1.73→1.74 OTA kept `/data`: after
  reboot the build was 1740 and `pm path` still returned
  `/data/app/com.iriver.ak.music-1/base.apk`.
- A factory reset did clear the `/data` state (package override, MediaProvider
  migration, app data) and restored the stock AkMusic UI.
- After factory reset on 1740: the stock `/system/priv-app/AkMusic/AkMusic.apk`
  SHA-256 is identical to the 1730 stock APK, and the fresh `external.db` has the same
  56 schema objects and `user_version=811` as 1730.
- The normal steps 1–3 were then rerun from the **fresh 1740 files** (not from the
  1730 backup): the scripts accepted the fresh `packages.xml` and `external.db`,
  the port booted with `versionCode 2 / UPDATED_SYSTEM_APP`, and Now Playing advanced
  from 0:02 to 0:40. Screenshot: `docs/images/09-1740-reinstall-nowplaying.png`.
- Always pull the current build's files for the edit; a factory reset will have erased
  the previous state. Do not apply a 1730 `packages.xml` or `external.db` snapshot
  blindly to 1740.

## Media rescan can revert the MediaProvider migration

2026-12-22: after the 1740 port had been working, a manual media rescan left
`/data/data/com.android.providers.media/databases/external.db` with the stock
schema again: `files` go back to 65 columns (no `gain_track` / `gain_album` /
`sort_type`) and the four rebuilt views (`audio_meta`, `audio`, `audio_playlists`,
`audio_playlists_map_info`) are the original SP1000 definitions. Logcat then
shows `SQLiteException: no such column: gain_track`, so Songs / Playlists / other
panes that use the `audio` view are empty while Album / Artist / Genre queries
still show data.

The DB did not lose its media rows (`files` grew from 2850 to 2904 in this
run), only the extra columns/views were reverted. Reapplying
`scripts/media_db_migrate.py` to a fresh pull of the *current* (post-rescan)
`external.db` restored the schema while keeping the newly scanned rows, and
Songs came back after reboot. Expect to repeat this after every manual media
rescan: do not assume the migration survives it. Do not restore an older DB
snapshot (that would throw away the newly scanned files).


**v2.18 note:** the bottom bar is now a system-wide `TYPE_SYSTEM_ALERT` overlay
owned by the AkMusicQ process, not an in-Activity view. It stays visible in
Services, Settings and other Activities. If AkMusicQ is force-stopped or killed,
the bar disappears until AkMusicQ is opened again. Other apps are not inset, so
their lowest 52dp can be covered by the bar.
