# ADR 0003: Scanning downloaded episodes for TuneURL moments

- Status: accepted (interim), SDK change proposed
- Date: 2026-12-09

## Context
iOS plays each episode from a downloaded file and calls
`TuneURL.Detector.processAudio(for: file)`, which returns every moment with its
time in the file. The Android SDK (`tuneurl-sdk.aar` 1.0.1) offers only:
- `TuneURLDetector.startDetection(url)`: captures a **live stream** and checks
  its recent tail every few seconds. On a podcast file it would read ahead at
  network speed and report matches without a reliable position in the episode.
- `OTAListener`: the microphone.
- `TuneUrlApi.searchFingerprint(...)`: the server lookup.

Its native class `TuneURLNative` (`getSimilarity`, `extractFingerprint`) is
public in bytecode and kept by the SDK's ProGuard rules, but Kotlin-`internal`.

## Options
1. **App-side file scanner on the SDK's native functions** (via a Java bridge),
   with the same windowing as the SDK and iOS: 10 240 Hz mono, 4 s window, local
   gate (v2), 7 s of trigger + identifiable audio fingerprinted (v1) and sent to
   `search-fingerprint`.
2. Run `TuneURLDetector` on the episode URL during playback and time-stamp
   matches by the playhead.
3. Add `processFile()` to the private SDK first and block the port on it.

## Decision
Option 1 now, behind the `TriggerScanner` port, and option 3 as the follow-up.
The scanner streams: it decodes block by block and emits each moment as soon as
the server resolves it, so the scan runs far ahead of the playhead (it does not
wait for the whole file like the iOS batch call), which is the model in
`tuneurl-podcast-app-logic.md`. Option 2 cannot give correct times.

## Consequences
- Positive: iOS-equivalent behaviour without waiting on an SDK release; the
  algorithm is unit-tested with a fake engine; when the SDK gains
  `processFile()`, only `AppContainer` changes.
- Negative: depends on an SDK-internal class and on argument conventions read
  from the SDK's detectors (sample counts; v2 gate; v1 search; comma-joined
  fingerprint string). An SDK update could break it silently.
- Risk: not yet validated on a device. Validate with the iOS test audio and the
  Ashford CYOA story; tune `ScanConfig` (threshold 0.10 to 0.18) from the logs
  tagged `CYON-TURL`.
