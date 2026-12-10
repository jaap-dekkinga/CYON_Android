# CYON Android: architecture

CYON ("Choose Your Own Narrative") is a podcast player that hears TuneURL
moments inside episodes and turns them into interactive calls to action,
including branching **CYOA** stories. This app is the Android port of the iOS
app in `jaap-dekkinga/CYON`; behaviour, endpoints and stored data follow it
feature for feature.

## 1. Current state (iOS, as ported)

| Concern | iOS implementation | Android implementation |
|---|---|---|
| Search | iTunes Search API, `media=podcast` (`API.swift`) | `data/ITunesPodcastCatalog` |
| Episodes | RSS via FeedKit, cached per feed | `data/RssFeedParser` + LRU cache |
| Playback | `AVPlayer`, from a **downloaded file** | Media3 ExoPlayer in a `MediaSessionService` |
| Download cache | `DownloadCache`: last 5 streamed + user downloads, S3 mirror first | `data/FileEpisodeCache` + `AwsFeed` |
| TuneURL scan | `Detector.processAudio(file)` (TuneURL.xcframework) | `tuneurl/FileTriggerScanner` (see ADR 0003) |
| Moment sheet | `InterestViewController` | `ui/moment/MomentSheet` |
| CYOA | `get-cyoa-mp3`, 20 s countdown, default branch | same (`data/CyoaApiClient`, `CyoaChoice`) |
| Reactions / bookmarks | `Reporting` → `createPodcastReport` | `data/PodcastReporter` |
| Library | Favorites / Bookmarks / Downloads `.plist` | JSON files (`data/JsonListFile`) |
| Tabs | Search, Favorites, Downloads, Bookmarks (Settings hidden) | same |
| Debug aids | "ashford" CYOA shortcut, scan status pill | same, debug builds only |

## 2. C4 level 1: system context

```mermaid
C4Context
    title CYON Android: system context
    Person(listener, "Listener", "Listens to podcasts, reacts, picks story branches")
    System(cyon, "CYON Android app", "Podcast player with TuneURL moments and CYOA")
    System_Ext(itunes, "Apple iTunes Search API", "Podcast directory")
    System_Ext(feeds, "Podcast hosts", "RSS feeds and episode audio")
    System_Ext(s3, "AWS S3 mirror", "Mirrored episodes and CYOA branch MP3s")
    System_Ext(tuneurl, "TuneURL API (AWS API Gateway)", "search-fingerprint, get-cyoa-mp3, createPodcastReport")
    System_Ext(web, "CTA targets", "Coupon / poll / web pages, phone, SMS")

    Rel(listener, cyon, "Uses")
    Rel(cyon, itunes, "Searches", "HTTPS/JSON")
    Rel(cyon, feeds, "Reads feeds, downloads audio", "HTTP(S)")
    Rel(cyon, s3, "Downloads audio", "HTTPS")
    Rel(cyon, tuneurl, "Identifies moments, gets branches, reports", "HTTPS")
    Rel(cyon, web, "Opens on tap", "Intents")
```

## 3. C4 level 2: containers

```mermaid
C4Container
    title CYON Android: containers
    Person(listener, "Listener")
    Container_Boundary(app, "CYON Android app (one process)") {
        Container(ui, "UI", "Jetpack Compose, Material 3", "Tabs, episode lists, mini and full player, moment sheet")
        Container(player, "Player", "Media3 ExoPlayer + MediaSessionService", "Playback, notification, moment windows")
        Container(scan, "TuneURL scanner", "Kotlin + TuneURL SDK native lib (JNI)", "Finds trigger sounds in the episode file")
        Container(data, "Data adapters", "OkHttp, XmlPullParser, Gson", "Catalog, CYOA, reporting, cache")
        ContainerDb(files, "App storage", "Files", "Episode cache, Favorites/Bookmarks/Downloads JSON")
    }
    System_Ext(tuneurl, "TuneURL API")
    System_Ext(net, "iTunes / feed hosts / S3")

    Rel(listener, ui, "Taps, listens")
    Rel(ui, player, "Commands, observes StateFlow")
    Rel(player, data, "cachedFile(), report()")
    Rel(player, scan, "scan(file): Flow<Moment>")
    Rel(scan, tuneurl, "search-fingerprint", "SDK TuneUrlApi")
    Rel(data, tuneurl, "get-cyoa-mp3, createPodcastReport")
    Rel(data, net, "search, RSS, audio")
    Rel(data, files, "Reads/writes")
```

## 4. C4 level 3: components (ports and adapters)

```mermaid
flowchart LR
    subgraph UI["ui/ (Compose)"]
        Search[SearchScreen + VM]
        Episodes[EpisodesScreen + VM]
        Library[Favorites / Downloads / Bookmarks]
        PlayerUI[MiniPlayer / FullPlayer]
        Moment[MomentHost: CTA + CyoaChoice]
    end
    subgraph Core["player/"]
        PC[PlayerController]
        PS[PlaybackService]
    end
    subgraph Ports["domain/ (ports)"]
        P1([PodcastCatalog])
        P2([CyoaSource])
        P3([ListeningReporter])
        P4([TriggerScanner])
        P5([EpisodeCache])
        P6([FavoritesStore / BookmarksStore])
    end
    subgraph Adapters["data/ + tuneurl/ (adapters)"]
        A1[ITunesPodcastCatalog + RssFeedParser]
        A2[CyoaApiClient]
        A3[PodcastReporter]
        A4[FileTriggerScanner]
        A4a[PcmDecoder]
        A4b[SdkFingerprintEngine -> NativeBridge -> TuneURLNative]
        A4c[SdkMatchResolver -> TuneUrlApi]
        A5[FileEpisodeCache + AwsFeed]
        A6[File*Store + JsonListFile]
    end
    Search --> P1
    Episodes --> P1 & P5
    Library --> P6 & P5
    PlayerUI --> PC
    Moment --> PC & P2
    PS --> PC
    PC --> P5 & P4 & P3 & P6
    P1 -.-> A1
    P2 -.-> A2
    P3 -.-> A3
    P4 -.-> A4
    A4 --> A4a & A4b & A4c
    P5 -.-> A5
    P6 -.-> A6
```

`AppContainer` is the composition root: the only class that names adapters.

## 5. Runtime flow: one episode

```mermaid
sequenceDiagram
    participant L as Listener
    participant PC as PlayerController
    participant C as EpisodeCache
    participant S as FileTriggerScanner
    participant API as TuneURL API
    L->>PC: play(items, index)
    PC->>C: cachedFile(item) (progress on artwork)
    C-->>PC: local file (S3 mirror first, then enclosure)
    PC->>PC: ExoPlayer plays file
    PC->>S: scan(file)
    loop each trigger found (scan runs ahead of playhead)
        S->>API: search-fingerprint(trigger + 5 s)
        API-->>S: match {id, type, info, %}
        S-->>PC: emit TuneUrlMoment(time)
    end
    PC->>PC: tick: playhead in [time, time + 10 s)
    PC-->>L: moment sheet (CTA or "What happens next?")
    L->>PC: choose branch (or 20 s timeout -> default)
    PC->>C: cachedFile(branch) ... same flow again
```

## 6. Folder structure

```
app/src/main/java/com/dekidea/cyon/
  AppContainer.kt         composition root (ADR 0002)
  CyonApplication.kt, MainActivity.kt
  domain/                 models + ports, no Android imports
  data/                   catalog, RSS, CYOA, reporting, stores, episode cache
  tuneurl/                PCM decoder, trigger scanner, SDK adapters, moment actions
  player/                 PlayerController (state machine), PlaybackService
  ui/                     theme, components, screens, player, moment sheet
  util/                   formatting
app/libs/tuneurl-sdk.aar  TuneURL SDK 1.0.1 (same binary as the radio app)
app/src/main/assets/trigger_sound.wav   iOS Trigger-Sound.wav
```

## 7. Interface contracts

| Port | Contract |
|---|---|
| `PodcastCatalog.search(term)` | Never throws; `[]` on any failure. Only `kind == podcast`. |
| `PodcastCatalog.episodes(podcast)` | Never throws; episode artwork falls back to show artwork. |
| `CyoaSource.options(id)` | Up to 3 attempts 750 ms apart, stops on 404; only `https` mp3 URLs. |
| `TriggerScanner.scan(file)` | Cold `Flow`, emits moments in file order as resolved, completes at EOF, cancellable. |
| `EpisodeCache.cachedFile(item)` | Local file or `null`; evicts oldest streamed entries beyond 5. |
| `ListeningReporter.report` | Fire-and-forget; `started` once per episode per install. |

## 8. Review: risks and recommendations

1. **Scanner depends on SDK internals (high).** The Android SDK exposes stream
   and microphone detectors only. The app reaches the native fingerprint
   functions through `TuneURLNative`, which is Kotlin-`internal`. The calling
   convention (PCM sample counts, v2 gate / v1 search, comma-joined
   fingerprint) was matched to the SDK's own detectors but **has not been run on
   a device yet**. Recommendation: add `TuneURLDetector.processFile(file)` to the
   SDK (mirroring iOS `Detector.processAudio`) and swap the adapter (ADR 0003).
2. **Thresholds need tuning on device.** `ScanConfig` holds the window (4 s),
   hops (1 s / 0.125 s), match length (7 s) and the 0.10 gate. Validate with the
   iOS test files (`AudioTestFiles/TuneURL-IBC_CYOA_1_ben.wav`) and the Ashford
   CYOA story.
3. **No auth on TuneURL endpoints** (as on iOS); the poll endpoint is plain HTTP.
4. **Cleartext allowed** for third-party feeds (iOS `NSAllowsArbitraryLoads`).
5. **Launcher icon is a placeholder**; the iOS artwork should be exported.

Next steps beyond parity, from `tuneurl-podcast-app-logic.md`: pre-fetch the
default CYOA branch while the listener decides, filler audio when a branch isn't
ready, and send `heard`/`interested` to `/interests`.
