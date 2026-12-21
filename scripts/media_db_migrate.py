#!/usr/bin/env python3
"""Migrate a copy of SP1000 MediaProvider external.db to the schema AkMusicQ expects.

Usage:
    python media_db_migrate.py external.db external-migrated.db

Reads SQL from ../patches/mediaprovider.sql (fresh SP1000 DB), or
../patches/mediaprovider-playlist-members.sql if the gain columns already exist
(a DB migrated before the audio_playlists_map_info fix). The input is opened
read-only through sqlite3's online backup API, so WAL changes from the original
capture are included in the output. Work on a copy; never point this directly at
the live provider DB.
"""
from __future__ import annotations

import argparse
import sqlite3
from pathlib import Path

SQL_PATH = Path(__file__).resolve().parent.parent / "patches" / "mediaprovider.sql"
VIEW_FIX_SQL_PATH = (Path(__file__).resolve().parent.parent / "patches"
                     / "mediaprovider-playlist-members.sql")


def main() -> None:
    parser = argparse.ArgumentParser(description=__doc__,
                                     formatter_class=argparse.RawDescriptionHelpFormatter)
    parser.add_argument("input", type=Path)
    parser.add_argument("output", type=Path)
    args = parser.parse_args()

    if args.output.exists():
        args.output.unlink()
    source = sqlite3.connect(str(args.input))
    target = sqlite3.connect(str(args.output))
    source.backup(target)
    source.close()
    target.close()

    conn = sqlite3.connect(str(args.output))
    existing = {row[1] for row in conn.execute("PRAGMA table_info(files)")}
    migration_columns = {"gain_track", "gain_album", "sort_type"}
    if migration_columns <= existing:
        sql_path = VIEW_FIX_SQL_PATH
        print("gain columns already present: applying audio_playlists_map_info fix only")
    elif migration_columns.isdisjoint(existing):
        sql_path = SQL_PATH
    else:
        raise SystemExit("input database is only partially migrated; refusing to guess")

    conn.executescript(sql_path.read_text(encoding="utf-8"))
    audio_columns = [row[1] for row in conn.execute("PRAGMA table_info(audio)")]
    playlist_columns = [row[1] for row in conn.execute("PRAGMA table_info(audio_playlists)")]
    member_columns = [row[1] for row in conn.execute("PRAGMA table_info(audio_playlists_map_info)")]
    if not {"gain_track", "gain_album"} <= set(audio_columns):
        raise SystemExit("migration did not expose gain columns on audio")
    if "sort_type" not in playlist_columns:
        raise SystemExit("migration did not expose sort_type on audio_playlists")
    if not {"gain_track", "gain_album", "title_key", "artist_key", "album_key", "sort_type"} <= set(member_columns):
        raise SystemExit("migration did not complete audio_playlists_map_info")

    # A representative query from the app, to check that the view actually works.
    rows = conn.execute(
        "SELECT _id, title, gain_track, gain_album FROM audio "
        "WHERE (title != '' AND is_music=1) ORDER BY title_key LIMIT 2"
    ).fetchall()
    playlists = conn.execute(
        "SELECT _id, name, sort_type FROM audio_playlists "
        "WHERE (name != '') ORDER BY playlist_order DESC LIMIT 500"
    ).fetchall()
    members = conn.execute(
        "SELECT playlist_id, COUNT(*) FROM audio_playlists_map_info "
        "GROUP BY playlist_id ORDER BY playlist_id LIMIT 5"
    ).fetchall()
    print("audio sample rows:", len(rows), "playlist rows:", len(playlists))
    print("playlist member counts:", members)
    print("integrity:", conn.execute("PRAGMA integrity_check").fetchone()[0])
    conn.close()
    print("wrote", args.output, args.output.stat().st_size, "bytes")


if __name__ == "__main__":
    main()
