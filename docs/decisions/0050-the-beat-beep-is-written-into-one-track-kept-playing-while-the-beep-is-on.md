---
number: 0050
title: 'The beat beep is written into one track kept playing while the beep is on'
status: Accepted
component: app
area: ui
date: 2026-12-01
---

# 0050 — The beat beep is written into one track kept playing while the beep is on

Amended by: `0106`

## Context

On Bluetooth headphones, a Sudio C8, each beat's beep was a little louder or quieter than the one
before and crackled at its end; through the phone's speaker no difference was heard. The beep was
one 80 ms tone held in a static `AudioTrack`, stopped, rewound and started again at each beat.
Played as one continuous stream instead, from a file or from a track kept playing, the same tone
was even and clean, and the static track was uneven and crackly again in the same conditions, so
restarting the track at each beat is what the headphones show. Why it does is unconfirmed. The
details are under Evidence.

## Decision

This was chosen after the owner heard each step.

- **One streaming track plays for as long as the beep is wanted**, silent between beeps. A beep
  changes only what is written next: the tone from its start, in 10 ms chunks (`ToneStream`), cutting
  off a tone still sounding, as before. Nothing starts or stops at a beat.
- **Writes stay 60 ms ahead of what plays** (`AudioTrack.setBufferSizeInFrames`), not the whole
  buffer the audio server gives the track, which on the test phone was about 285 ms and put every
  beep that late.
- Everything decision `0009` asks of the beep stands: `USAGE_MEDIA`, so the media volume sets it, the
  beep-volume slider as the track's gain, no audio focus and no media session.
- The beep still lags what is seen by the Bluetooth path's own latency, about 350 ms on the test
  phone, left as it is for now (`docs/wont-fix.md`).

## Rejected

**Keeping the static track restarted at each beat.** It is what the headphones made uneven and
crackly.

**Making the tone at 44.1 kHz**, the rate of the headphones' link. The file played at 48 kHz was as
even and clean as at 44.1 kHz, so the rate is not the cause.

**Letting writes fill the buffer the server gives.** Simpler, but each beep queued behind about
285 ms of silence.

The cost taken on: while the beep is on, a music track is active, which
`AudioManager.isMusicActive` ("true if any music tracks are active", SDK 37 source, read
2026-12-01) may report to other apps, and the audio output never idles. The beeper is opened only
while the beep is wanted, as it was.

## Evidence

All on the test phone (Galaxy S25, Android 17, One UI 9) with the Sudio C8, heard by the owner.

- **2026-11-30:** each beep a little louder or quieter than the last, each crackling a little at its
  end; through the phone's speaker even, with no crackle heard, though the speaker's fidelity left
  the owner unsure of the evenness. `dumpsys bluetooth_manager` gave the C8's last link as SBC at
  44.1 kHz, 16-bit stereo, SBC the only codec it offered, A2DP offload on.
- **2026-12-01, 20:43 to 20:44, the tone from a file:** the app's exact tone (880 Hz, 80 ms, 5 ms in
  and 15 ms out, half of full scale, 16-bit mono) every 0.75 s for 30 s, written as WAV files at
  48 kHz and at 44.1 kHz and played by Files by Google: both even and clean. `dumpsys audio` showed
  each as a media track at its own rate on the C8.
- **21:06, a trial build** keeping one streaming track playing and writing silence between beeps,
  never committed: even and clean.
- **21:07, the committed build again**, its static track restarted at each beat: uneven or crackly
  again. So the restart is what makes the difference.
- **21:10, this decision's first build:** even and clean, but late against the heart's flash. `dumpsys
  media.audio_flinger` gave the track 13,678 frames, about 285 ms at 48 kHz, kept full of silence,
  and a latency of 621 ms.
- **21:13, writes held to 60 ms ahead:** the track's effective buffer 2,880 frames, latency 412 ms,
  no underruns after about 6.5 minutes of beeping; the A2DP output took 896 frames at 44.1 kHz at a
  time. The owner heard it even and clean, better timed, still noticeably after the heart's flash,
  and the phone's volume buttons and the beep-volume slider each changed its loudness.
