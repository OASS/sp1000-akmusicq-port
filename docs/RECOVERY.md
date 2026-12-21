# Backups and rollback

This is a research port that stores state in `/data`. **Keep a copy of the original
files before changing anything.**

## Files the procedure modifies

| Path | Change | Original source |
|---|---|---|
| `/data/app/com.iriver.ak.music-1/base.apk` | newly created APK | built from the original SP3000 APK |
| `/data/app/com.iriver.ak.music-1/` | created directory (plus empty `lib/`) | — |
| `/data/system/packages.xml` | active package codePath/version/flags + `<updated-package>` | backed up before step |
| `/data/data/com.android.providers.media/databases/external.db` | added three `files` columns, rebuilt 3 views | backed up with WAL/SHM before migration |

The original `/system/priv-app/AkMusic/AkMusic.apk` was **not** changed.

## Quick manual rollback

Using a root / system-UID shell on the device:

1. Restore the pre-port `/data/system/packages.xml` backup and original ownership/mode.
2. Remove `/data/app/com.iriver.ak.music-1` (the data-app override).
3. Stop MediaProvider, restore original `external.db` (plus the original WAL/SHM
   state, or just the original consistent snapshot), and reboot.
4. Optionally restore the app's `databases`, `shared_prefs` and `files` backup.

The active system APK should then be picked up again as
`/system/priv-app/AkMusic/AkMusic.apk`.

Never restore only a database main file while leaving a newer `-wal` in place; delete or
restore the matching WAL/SHM files together.

## Full backup kept by the author (not in this repo)

- Original SP1000 1730 system partition (`system.img`, 1,048,576,000 bytes) plus
  kernel/ramdisk/recovery/dtb/ldfw/bootloader images and SHA-256 list.
- `packages.xml`, `packages.list`, `package-restrictions.xml` before the manual update.
- AkMusic app data: `databases/` (favorite/suggestions), `shared_prefs/`, `files/`.
  The cache image files were not part of this backup.
- MediaProvider `external.db` + WAL + SHM before migration.
- Extracted SP3000 `system.img`, `product.img`, `vendor.img` with hash checks.

## If the device does not start normally

- The stock recovery was reachable with the hardware key combination reported for the
  SE100 family (Track Up + Track Down + Power); the recovery menu is stock
  Android Recovery v1730.
- A stock v1.52 OTA zip was structure-checked (`updater-script`, 18 ZIP entries, DMT/
  signature retained after decryption) but **no actual recovery flash was performed**.
  Do not rely on it as a proven rescue path; test/review it before depending on it.
- With ADB available in a partial boot, restoring the two backed-up files and removing
  the data-app directory before reboot is the least invasive rollback.

## After a firmware update / factory reset

An official update or factory reset can wipe the packages.xml updated-system-app state,
the MediaProvider schema, or the data app. Re-run the installation steps only after
re-checking the build number and the file paths.
