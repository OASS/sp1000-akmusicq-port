"""Isolate three queue UI options. Never touch the original smali tree."""
import hashlib
import os
from pathlib import Path
import re
import shutil
import subprocess
import zlib

KEYS = {"play_playlist_song_location", "play_selecting_song_list_option", "play_popup_adding_song"}


def rewrite(text, count):
    lines = text.splitlines(keepends=True)
    seen = []
    for i, line in enumerate(lines):
        if "Landroid/provider/Settings$System;->" not in line:
            continue
        key = lines[i-2].split('"')[1]
        if key not in KEYS or not re.search(r"->(get|put)Int\(", line):
            raise ValueError(line)
        j = next(k for k in range(i-1, i-11, -1) if "->getContentResolver()" in lines[k])
        src = re.search(r"\{(\w+)\}", lines[j])[1]
        dst = lines[j+2].split()[-1]
        if not lines[j+2].strip().startswith("move-result-object ") or "{" + dst + "," not in line:
            raise ValueError("Resolver register mismatch")
        lines[j] = f"    move-object {dst}, {src}\n"
        lines[j+2] = ""
        lines[i] = line.replace("Landroid/provider/Settings$System;", "Lcom/iriver/ak/music/QueuePreferences;").replace("Landroid/content/ContentResolver;", "Landroid/content/Context;")
        seen.append(key)
    if len(seen) != count or set(seen) != KEYS:
        raise ValueError(seen)
    return "".join(lines)


def patch_home_gallery(text):
    old = (
        "    if-lez v2, :cond_0\n\n"
        "    iget v2, p0, Lcom/iriver/ak/music/homegallery/HomeGalleryFragmentImpl;->mPlayState:I\n\n"
        "    if-ne v2, v3, :cond_0\n\n"
        "    .line 515\n"
        "    invoke-direct {p0, v0, v1}, Lcom/iriver/ak/music/homegallery/HomeGalleryFragmentImpl;->rxFindAlbumTrack(J)Z\n\n"
        "    goto :goto_0\n\n"
        "    .line 518\n"
        "    :cond_0\n"
    )
    new = (
        "    if-lez v2, :cond_2\n\n"
        "    iget v2, p0, Lcom/iriver/ak/music/homegallery/HomeGalleryFragmentImpl;->mPlayState:I\n\n"
        "    nop\n\n"
        "    .line 515\n"
        "    invoke-direct {p0, v0, v1}, Lcom/iriver/ak/music/homegallery/HomeGalleryFragmentImpl;->rxFindAlbumTrack(J)Z\n\n"
        "    goto :goto_0\n\n"
        "    .line 518\n"
        "    :cond_0\n"
    )
    if text.count(old) != 1:
        raise ValueError("Expected single resumeTrackAlbumPosition branch in HomeGalleryFragmentImpl.smali")
    text = text.replace(old, new, 1)

    old_resume = (
        "    iget-boolean v4, p0, Lcom/iriver/ak/music/homegallery/HomeGalleryFragmentImpl;->isResumeAlbum:Z\n\n"
        "    if-nez v4, :cond_1\n\n"
        "    .line 231\n"
        "    invoke-virtual {p0}, Lcom/iriver/ak/music/homegallery/HomeGalleryFragmentImpl;->resumeTrackAlbumPosition()V\n"
    )
    new_resume = (
        "    iget-boolean v4, p0, Lcom/iriver/ak/music/homegallery/HomeGalleryFragmentImpl;->isResumeAlbum:Z\n\n"
        "    if-nez v4, :cond_1\n\n"
        "    .line 231\n"
        "    nop\n"
    )
    if text.count(old_resume) != 1:
        raise ValueError("Expected single onResume call in HomeGalleryFragmentImpl.smali")
    return text.replace(old_resume, new_resume, 1)


def patch_home_gallery_top(text):
    old = (
        "    instance-of v2, v1, Lcom/iriver/ak/music/homegallery/HomeGalleryFragmentImpl;\n\n"
        "    if-eqz v2, :cond_0\n\n"
        "    .line 304\n"
        "    move-object v2, v1\n\n"
        "    check-cast v2, Lcom/iriver/ak/music/homegallery/HomeGalleryFragmentImpl;\n\n"
        "    const/4 v3, 0x1\n\n"
        "    invoke-virtual {v2, v3}, Lcom/iriver/ak/music/homegallery/HomeGalleryFragmentImpl;->setResumeAlbum(Z)V\n"
    )
    new = old.replace("    if-eqz v2, :cond_0\n", "    goto :cond_0\n", 1)
    if text.count(old) != 1:
        raise ValueError("Expected single resumeTrackAlbumTask in HomeGalleryTopFragment.smali")
    return text.replace(old, new, 1)


def patch_main_back_order(text):
    old = (
        "    .line 780\n"
        "    invoke-direct {p0}, Lcom/iriver/ak/music/MainActivity;->postEventBackKey()V\n\n"
        "    # v2.14: if no contents/search sub-fragment is open and the local\n"
        "    # (non-DLNA) menu is active with the Home Gallery enabled, BACK on the\n"
        "    # top-level library page returns to Home Gallery. changeHomeIndex(0) is a\n"
        "    # no-op when page 0 is already showing.\n"
        "    invoke-virtual {p0}, Lcom/iriver/ak/music/MainActivity;->getSupportFragmentManager()Landroidx/fragment/app/FragmentManager;\n\n"
        "    move-result-object v0\n\n"
        "    const v1, 0x7f0900b5\n\n"
        "    invoke-virtual {v0, v1}, Landroidx/fragment/app/FragmentManager;->findFragmentById(I)Landroidx/fragment/app/Fragment;\n\n"
        "    move-result-object v2\n\n"
        "    if-nez v2, :cond_c3\n\n"
        "    const v1, 0x7f090264\n\n"
        "    invoke-virtual {v0, v1}, Landroidx/fragment/app/FragmentManager;->findFragmentById(I)Landroidx/fragment/app/Fragment;\n\n"
        "    move-result-object v2\n\n"
        "    if-nez v2, :cond_c3\n"
    )
    new = (
        "    # Check sub-fragments BEFORE postEventBackKey() synchronously pops the last sub-fragment.\n"
        "    invoke-virtual {p0}, Lcom/iriver/ak/music/MainActivity;->getSupportFragmentManager()Landroidx/fragment/app/FragmentManager;\n\n"
        "    move-result-object v0\n\n"
        "    const v1, 0x7f0900b5\n\n"
        "    invoke-virtual {v0, v1}, Landroidx/fragment/app/FragmentManager;->findFragmentById(I)Landroidx/fragment/app/Fragment;\n\n"
        "    move-result-object v2\n\n"
        "    if-nez v2, :cond_sub_back\n\n"
        "    const v1, 0x7f090264\n\n"
        "    invoke-virtual {v0, v1}, Landroidx/fragment/app/FragmentManager;->findFragmentById(I)Landroidx/fragment/app/Fragment;\n\n"
        "    move-result-object v2\n\n"
        "    if-nez v2, :cond_sub_back\n\n"
        "    const v1, 0x7f090184\n\n"
        "    invoke-virtual {v0, v1}, Landroidx/fragment/app/FragmentManager;->findFragmentById(I)Landroidx/fragment/app/Fragment;\n\n"
        "    move-result-object v2\n\n"
        "    if-nez v2, :cond_sub_back\n\n"
        "    .line 780\n"
        "    invoke-direct {p0}, Lcom/iriver/ak/music/MainActivity;->postEventBackKey()V\n\n"
        "    goto :cond_top_back\n\n"
        "    :cond_sub_back\n"
        "    invoke-direct {p0}, Lcom/iriver/ak/music/MainActivity;->postEventBackKey()V\n\n"
        "    goto :cond_c3\n\n"
        "    :cond_top_back\n"
    )
    if text.count(old) != 1:
        raise ValueError("Expected single v2.14 back-key block in MainActivity.smali")
    return text.replace(old, new, 1)


def patch_dialog_tracker(text):
    old = (
        "    iget-object v1, p0, Lcom/iriver/ak/music/observer/DialogDisplayTracker;->mDialogInterfaces:Ljava/util/ArrayList;\n\n"
        "    invoke-virtual {v1, p1}, Ljava/util/ArrayList;->add(Ljava/lang/Object;)Z\n\n"
        "    .line 35\n"
        "    monitor-exit v0\n\n"
        "    .line 36\n"
        "    return-void\n"
    )
    new = (
        "    iget-object v1, p0, Lcom/iriver/ak/music/observer/DialogDisplayTracker;->mDialogInterfaces:Ljava/util/ArrayList;\n\n"
        "    invoke-virtual {v1, p1}, Ljava/util/ArrayList;->add(Ljava/lang/Object;)Z\n\n"
        "    .line 35\n"
        "    monitor-exit v0\n\n"
        "    invoke-static {p1}, Lcom/iriver/ak/music/AkNavBar;->styleDialog(Landroid/content/DialogInterface;)V\n\n"
        "    .line 36\n"
        "    return-void\n"
    )
    if text.count(old) != 1:
        raise ValueError("Expected single registerDialog block in DialogDisplayTracker.smali")
    return text.replace(old, new, 1)


def patch_tag_editor(text):
    old = (
        "    .line 31\n"
        "    const/4 v0, 0x0\n\n\n\n"
        "    sput-boolean v0, Lcom/iriver/ak/music/model/ConstVariables;->MODE_SINGLE_EDIT_MENU_ENABLE:Z\n"
    )
    new = (
        "    .line 31\n"
        "    const/4 v0, 0x1\n\n\n\n"
        "    sput-boolean v0, Lcom/iriver/ak/music/model/ConstVariables;->MODE_SINGLE_EDIT_MENU_ENABLE:Z\n"
    )
    if text.count(old) != 1:
        raise ValueError("Expected single MODE_SINGLE_EDIT_MENU_ENABLE init in ConstVariables.smali")
    return text.replace(old, new, 1)


def assemble(work, source, tool, original):
    jdk = Path(os.environ["JAVA_HOME"]) / "bin"
    helper = work / "builder"
    helper.mkdir()
    subprocess.run([jdk / "javac.exe", "-cp", tool, "-d", helper,
                    Path(__file__).with_name("BuildSmaliDex.java")], check=True)
    def build(tree, name):
        dest = work / name
        subprocess.run([jdk / "java.exe", "-cp", str(tool)+os.pathsep+str(helper),
                        "BuildSmaliDex", tree, dest, "29"], check=True)
        return dest.read_bytes()
    tree = work / "smali"
    shutil.copytree(source, tree)
    if build(tree, "baseline.dex")[32:] != original[32:]:
        raise ValueError("Smali source differs from v2.25")
    for filename, count in [("main/playsetting/PlaySettingFragmentImpl.smali", 6),
                            ("utils/Utils.smali", 5)]:
        path = tree / "com/iriver/ak/music" / filename
        path.write_text(rewrite(path.read_text(encoding="utf8"), count), encoding="utf8", newline="\n")
    gallery = tree / "com/iriver/ak/music/homegallery/HomeGalleryFragmentImpl.smali"
    gallery.write_text(patch_home_gallery(gallery.read_text(encoding="utf8")), encoding="utf8", newline="\n")
    gallery_top = tree / "com/iriver/ak/music/homegallery/HomeGalleryTopFragment.smali"
    gallery_top.write_text(patch_home_gallery_top(gallery_top.read_text(encoding="utf8")), encoding="utf8", newline="\n")
    main_act = tree / "com/iriver/ak/music/MainActivity.smali"
    main_act.write_text(patch_main_back_order(main_act.read_text(encoding="utf8")), encoding="utf8", newline="\n")
    dlg = tree / "com/iriver/ak/music/observer/DialogDisplayTracker.smali"
    dlg.write_text(patch_dialog_tracker(dlg.read_text(encoding="utf8")), encoding="utf8", newline="\n")
    consts = tree / "com/iriver/ak/music/model/ConstVariables.smali"
    consts.write_text(patch_tag_editor(consts.read_text(encoding="utf8")), encoding="utf8", newline="\n")
    result = bytearray(build(tree, "queue.dex"))
    result[:8] = original[:8]
    result[12:32] = hashlib.sha1(result[32:]).digest()
    result[8:12] = zlib.adler32(result[12:]).to_bytes(4, "little")
    return bytes(result)
