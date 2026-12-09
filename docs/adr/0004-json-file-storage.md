# ADR 0004: JSON files for the listener's library

- Status: accepted
- Date: 2026-12-09

## Context
iOS stores Favorites, Bookmarks, the download index and the "started" report log
as small property-list files, read whole and rewritten whole.

## Options
1. **One JSON file per list (Gson), written atomically.**
2. Room (SQLite), as the radio app does for engagements.
3. DataStore (Proto or Preferences).

## Decision
Option 1. The lists are small (tens of items), have no queries or relations,
and mirroring the iOS files keeps behaviour and any future sync or export
simple. Writes go through a temp file and rename.

## Consequences
- Positive: no schema migrations, no annotation processing, trivial to inspect.
- Negative: whole-file rewrites; no change streams beyond our own StateFlows.
- Revisit if a list can grow large or needs queries (then Room).
