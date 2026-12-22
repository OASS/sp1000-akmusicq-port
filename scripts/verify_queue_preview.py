"""Compare decoded classes6 trees and reject changes outside queue preferences."""
from pathlib import Path
import sys
from queue_prefs import (
    patch_dialog_tracker,
    patch_home_gallery,
    patch_home_gallery_top,
    patch_main_back_order,
    patch_tag_editor,
    rewrite,
)

expected = {
    "com/iriver/ak/music/main/playsetting/PlaySettingFragmentImpl.smali": 6,
    "com/iriver/ak/music/utils/Utils.smali": 5,
    "com/iriver/ak/music/homegallery/HomeGalleryFragmentImpl.smali": "home_gallery",
    "com/iriver/ak/music/homegallery/HomeGalleryTopFragment.smali": "home_gallery_top",
    "com/iriver/ak/music/MainActivity.smali": "main_back",
    "com/iriver/ak/music/observer/DialogDisplayTracker.smali": "dialog_tracker",
    "com/iriver/ak/music/model/ConstVariables.smali": "tag_editor",
}


def verify(old, new):
    def inventory(root):
        return {f.relative_to(root).as_posix() for f in root.rglob("*.smali")}
    paths = inventory(old)
    if paths != inventory(new) or len(paths) != 3985:
        raise ValueError("Different or incomplete class inventory")
    changed = set()
    for p in sorted(paths):
        a, b = (root.joinpath(p).read_bytes() for root in (old, new))
        if a == b:
            continue
        if p not in expected:
            raise ValueError("Unexpected class change: " + p)
        spec = expected[p]
        src_text = a.decode("utf8").replace("\r\n", "\n")
        if spec == "home_gallery":
            predicted = patch_home_gallery(src_text)
        elif spec == "home_gallery_top":
            predicted = patch_home_gallery_top(src_text)
        elif spec == "main_back":
            predicted = patch_main_back_order(src_text)
        elif spec == "dialog_tracker":
            predicted = patch_dialog_tracker(src_text)
        elif spec == "tag_editor":
            predicted = patch_tag_editor(src_text)
        else:
            predicted = rewrite(src_text, spec)
        def instructions(text):
            lines = [line.strip() for line in text.splitlines() if line.strip()]
            # DEX switch payloads require 4-byte alignment.
            return [line for i, line in enumerate(lines)
                    if not (line == "nop" and lines[i+1].startswith(":pswitch_data_"))]
        if instructions(predicted) != instructions(b.decode("utf8")):
            raise ValueError("Unexpected instructions: " + p)
        changed.add(p)
    if changed != set(expected):
        raise ValueError("Missing queue changes")
    print(len(paths), "classes checked.", len(paths)-len(changed), "unchanged.", sorted(changed))


if __name__ == "__main__":
    verify(*map(Path, sys.argv[1:]))
