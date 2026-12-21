-- SP1000 MediaProvider external.db schema compatibility migration.
-- This was applied to build 1730 / Android 6.0.1.
-- Run on a *copy* of external.db, never while MediaProvider has it open.
--
-- The views below are the original SP1000 view definitions with the extra
-- columns exposed. They match the Android 6 MediaProvider schema plus the
-- A&K additions used by the SP3000 AkMusicQ media queries.

BEGIN;

-- 1. Columns present in the SP3000 MediaProvider but missing on SP1000.
ALTER TABLE files ADD COLUMN gain_track REAL DEFAULT 0;
ALTER TABLE files ADD COLUMN gain_album REAL DEFAULT 0;
ALTER TABLE files ADD COLUMN sort_type INTEGER DEFAULT 0;

-- 2. Recreate the views so the new columns are visible through `audio`,
--    `audio_playlists` and `audio_playlists_map_info`.
DROP VIEW audio;
DROP VIEW audio_meta;
DROP VIEW audio_playlists;
DROP VIEW audio_playlists_map_info;

CREATE VIEW audio_meta AS
SELECT _id,_data,_display_name,_size,mime_type,date_added,is_drm,date_modified,title,title_key,duration,artist_id,composer,album_id,track,year,is_ringtone,is_music,is_alarm,is_notification,is_podcast,bookmark,album_artist,samplerate,copyright,bitdepth,genre,audio_genre_id,play_count,channel,ufid,gnid,date_created,bookmark_count,bookmark_details,is_record,is_lp_mode,is_mqa,mqa_original_rate,playlist_order,gain_track,gain_album
FROM files WHERE media_type=2;

CREATE VIEW audio AS
SELECT * FROM audio_meta
LEFT OUTER JOIN artists ON audio_meta.artist_id=artists.artist_id
LEFT OUTER JOIN albums ON audio_meta.album_id=albums.album_id;

CREATE VIEW audio_playlists AS
SELECT A._id AS _id, A._data AS _data, A.name, A.date_added, A.date_modified,
       A.playlist_order, A.sort_type AS sort_type,
       (SELECT group_concat(DISTINCT F.album_id)
          FROM (SELECT audio_id from audio_playlists_map WHERE playlist_id = A._id order by play_order ASC) AS C,
               (SELECT _id, album_id from files where is_music = 1) AS F
         WHERE C.audio_id = F._id) AS albums,
       COUNT(audio_id) AS audio_count
FROM (SELECT _id, _data, name, date_added, date_modified, playlist_order, sort_type
        FROM files WHERE media_type = 4) AS A
LEFT JOIN audio_playlists_map AS B ON B.playlist_id = A._id
GROUP BY A._id;

-- 3. Playlist member query (PlaylistMemberListLoader) selects gain_track and
--    gain_album from audio_playlists_map_info. The stock SP1000 view did not
--    expose them, which made every playlist look empty. Also expose title_key /
--    artist_key / album_key (used by the playlist sort options) and sort_type.
CREATE VIEW audio_playlists_map_info AS
SELECT A._id, A._data, A.audio_id, B._id AS audio_rid, A.playlist_id, A.play_order,
       B.storage_id, B.title, B.artist, B.mime_type, B.album_id, B.composer,
       B._size, B.duration, B.album, B.genre, B.track, B.year, B.samplerate,
       B.bitdepth, B.title_key, C.artist_key AS artist_key,
       D.album_key AS album_key, B.gain_track, B.gain_album, B.sort_type
FROM audio_playlists_map AS A
LEFT JOIN files AS B ON A._data = B._data
LEFT JOIN artists AS C ON B.artist_id = C.artist_id
LEFT JOIN albums AS D ON B.album_id = D.album_id;

COMMIT;
