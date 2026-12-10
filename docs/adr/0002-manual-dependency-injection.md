# ADR 0002: Ports and adapters with a manual composition root

- Status: accepted
- Date: 2026-12-09

## Context
The iOS app uses singletons (`API.shared`, `Player.shared`, `DownloadCache.shared`).
Copying that would tie the player to concrete network and SDK code and make the
scanner untestable. The radio app uses Hilt.

## Options
1. **Ports in `domain/`, adapters in `data/` and `tuneurl/`, wired by hand in `AppContainer`.**
2. Hilt, as in the radio app.
3. iOS-style singletons.

## Decision
Option 1. The graph has about ten objects; a hand-written container keeps it
explicit, removes annotation processing (KSP/Hilt) from the build, and still
lets every port be replaced by a fake in tests (the scanner tests do this).

## Consequences
- Positive: decoupled player and UI; faster builds; adapters swap in one line.
- Negative: no scoped injection; ViewModels get factories by hand.
- Revisit if the graph grows past what fits comfortably in one file.
