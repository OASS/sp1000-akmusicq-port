-- SP1000 -> SP3000 playlist member view fix (for databases that already have
-- the original gain_track/gain_album/sort_type migration applied).
--
-- Symptom: opening a user playlist showed no songs and logcat had
--   SQLiteException: no such column: gain_track
-- while compiling: SELECT ... gain_track, gain_album FROM audio_playlists_map_info ...
--
-- Run on a COPY of external.db (see docs/INSTALL.md). The same view definition is
-- appended to mediaprovider.sql for fresh migrations.

BEGIN;

DROP VIEW audio_playlists_map_info;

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
