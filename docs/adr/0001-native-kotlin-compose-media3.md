# ADR 0001: Native Kotlin, Jetpack Compose and Media3

- Status: accepted
- Date: 2026-12-09

## Context
CYON exists on iOS (UIKit, AVPlayer). Android needs feature parity, background
audio and the TuneURL SDK, which ships as a native Android AAR. The TuneURL
Radio app already runs that SDK in production on Kotlin, Compose and Media3.

## Options
1. **Native Kotlin + Compose + Media3 ExoPlayer**: same stack as the radio app.
2. Cross-platform (Flutter / React Native / KMP UI): one codebase with iOS later.
3. Kotlin with XML views: closer to the iOS UIKit structure.

## Decision
Option 1. The SDK and its proven toolchain (AGP 9.5, Kotlin 2.3, compileSdk 37)
are reused as is, and Media3 gives the media session, notification and audio
focus that iOS gets from AVAudioSession and MPRemoteCommandCenter.

## Consequences
- Positive: one Android stack across TuneURL apps; no bridge to the native SDK.
- Negative: two UI codebases (Swift and Kotlin) to keep in step.
- Risk: Compose BOM is pinned to the radio app's version; update both together.
