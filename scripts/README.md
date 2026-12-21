# Scripts

These are the cleaned, parameterized versions of the scripts used for the v2.14
build and install. They are intentionally small and tied to the specific SP3000
AkMusicQ build / SP1000 1730 MediaProvider schema.

| File | Purpose | Device access? |
|---|---|---|
| `patch_manifest_dex.py` | original APK → unsigned stage1 (manifest minSdk/versionCode, DEX 039→035, strip old v1 signature) | No |
| `BuildSmaliDex.java` | apktool `smali_classes6/` → `classes6.step.dex` (DEX 039) | No |
| `rebuild_patched_apk.py` | stage1 unsigned APK + classes6.step.dex → v2.14 unsigned APK (DEX header 035) | No |
| `media_db_migrate.py` | copy of `external.db` → migrated DB using `patches/mediaprovider.sql` | No (operate on a pulled copy) |
| `register_updated_system_app.py` | pulled `packages.xml` → modified copy for updated-system-app state | No (operate on a pulled copy) |
| `ampsupport/com/iriver/ak/music/fragments/AmpSideMenuHelper.java` | source for the v2.10–v2.12 AMP sidebar switch + top-row ordering helper (compiled smali is in the patch) | Runtime helper only |

The signing steps (zipalign, apksigner) and the on-device copy/owner changes are shown in
[docs/BUILD.md](../docs/BUILD.md) and [docs/INSTALL.md](../docs/INSTALL.md).

## Testing the pure scripts without a device

```sh
python -m py_compile scripts/*.py
python scripts/patch_manifest_dex.py AkMusicQ.apk /tmp/stage1.apk
python scripts/media_db_migrate.py external.db /tmp/external-migrated.db
python scripts/register_updated_system_app.py packages.xml /tmp/packages.modified.xml
```

`patch_manifest_dex.py` expects the exact SP3000 AkMusicQ layout:
- `AndroidManifest.xml`, `classes.dex` … `classes6.dex`
- Android resource ids `0x0101020c` (minSdkVersion) and `0x0101021b` (versionCode)
- original attribute values 29 and 1
- Android binary XML chunks, not plain XML.

If an input differs, it refuses with an error rather than silently generating a broken APK.

## What is not automated

- Getting root / system UID access on SP1000. The author used a temporary privileged
  context on the device; it is not included and not needed for host-side scripts.
- Packing/patching `/data/system/packages.xml` needs ownership `system`, mode `0660`.
  `adb shell` push as an ordinary shell user is not enough.
- Replacing `external.db` requires MediaProvider stopped and the old WAL/SHM removed.
- Writing to `/data/app/com.iriver.ak.music-1` requires system UID (file owner 1000).
- Backups and rollback are manual (see `docs/RECOVERY.md`).
