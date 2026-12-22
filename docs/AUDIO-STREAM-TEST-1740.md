# Audio-stream bit-exact comparison — build 1740

Date: 2026-12-22

Question: does the ported AkMusicQ produce a different PCM stream from the stock
SP1000 AkMusic player on the same firmware?

## Setup

- Device: SP1000, Android 6.0.1, build 1740 (`MMB29T`).
- Material: `Heart To Heart` (上原れな / ToHeart2 COMPLETE SOUNDTRACK),
  `/storage/sdxc-123/MUSIC/上原れな - Heart To Heart.flac`.
  FLAC: 16-bit / 44100 Hz / stereo, 246.360 s.
  File size 32,366,631 B, SHA-256
  `00fd05143ee0fc7a496bac907ca652f020eacb523b610d042f07f63826277990`.
- States compared on the same device:
  - stock: stock `com.iriver.ak.music` from `/system/priv-app/AkMusic/AkMusic.apk`
    (versionCode 1); packages restored from the fresh 1740 baseline;
  - port: `AkMusicQ-SP1000-v2.14.apk` at
    `/data/app/com.iriver.ak.music-1/base.apk` plus the v2.15 MediaProvider
    migration, loaded as updated system app.
- Source reference: the same FLAC was pulled to the host and decoded with
  FFmpeg to raw little-endian signed 16-bit PCM, 44100 Hz stereo
  (`source-h2h-s16-44100.pcm`, 43,457,904 B, 10,864,476 stereo frames).
- On-device capture: `AudioRecord` with
  `MediaRecorder.AudioSource.REMOTE_SUBMIX`, 44100 Hz, `CHANNEL_IN_STEREO`,
  `ENCODING_PCM_16BIT`, run via `app_process` as UID 1000. This captures the
  AudioFlinger mixed output (the system "full output stream" replication
  path), i.e. after decode and AudioFlinger mixing, before the DAC.
- For both states the player was paused first, the recorder was started, then
  `KEYCODE_MEDIA_PLAY` was sent. This ordering matters on this device: the
  remote-submix output only receives the stream when playback starts after
  the recorder is active. (Starting the recorder while a track was already
  playing produced zeros, and AudioFlinger stopped the existing track.)

## Result

Both captures were aligned to the decoded source PCM by coarse-to-fine
cross-correlation, then compared **as int16, both stereo channels**.

| output | capture length | leading zeros trimmed | source offset found | compared length | stereo PCM exact to source | max abs diff | correlation |
|---|---:|---:|---:|---:|---|---:|---:|
| stock build 1740 | 353,280 frames | 21,097 frames | 15,373 frames = **0.348594 s** | 332,183 frames = 7.532494 s | **yes** (all frames, L and R) | 0 | 0.999999702 |
| port v2.14 | 440,320 frames | 9,484 frames | 1,345,313 frames = **30.505964 s** | 430,836 frames = 9.769524 s | **yes** (all frames, L and R) | 0 | 0.999999940 |

The two captures cover different source positions (the player resumed at a
different track position), so there is no direct time overlap between them.
Both independently match the same decoded FLAC stream bit-for-bit after
alignment, which transitively means they carry identical PCM for this track.
Examples: stock capture peak = 32,357, RMS = 5,983.21; port capture peak =
32,479, RMS = 6,618.29 (different sections of the same track).

Raw artifact sizes / SHA-256 (private working copies, not committed):
- stock capture: 1,413,120 B, `7c7835841da44dc741b9038b27f537a1a0ff3c4185bc31831083d4dc952eff24`
- port capture: 1,761,280 B, `32a786daef86a92c3569a1f19b2b8103c47224555845517dfdf12be9c08c4d3e`

## Interpretation and limits

- For this 16-bit / 44.1 kHz stereo FLAC, the **PCM output stream is
  bit-exact identical to the stock SP1000 player and to the FFmpeg-decoded
  source**. No resampling, gain, EQ, DSP or volume attenuation was observed
  in this capture.
- This measures the AudioFlinger/REMOTE_SUBMIX output, not the analog output
  after the DAC and amplifier. Other formats (DSD, 24-bit, high sample rates),
  DSP settings (EQ / DAC filter / DAR / ReplayGain) and other tracks were not
  covered by this measurement.
