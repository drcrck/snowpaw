<h1 align="center">Snowpaw</h1>

<p align="center">
  <b>An open source ski tracker for Android.</b><br>
  Record your day on the slopes: runs and lifts detected automatically, speed, vertical, distance and a map of every run.<br>
  No account. Your data stays on your phone (and in your own Google backup).
</p>

<p align="center">
  <a href="LICENSE"><img src="https://img.shields.io/badge/license-GPL--3.0-0B5E91" alt="GPL-3.0"></a>
  <img src="https://img.shields.io/badge/Android-8.0%2B-1E88E5" alt="Android 8.0+">
  <img src="https://img.shields.io/badge/status-early%20development-E5622B" alt="Early development">
</p>

<p align="center">
  <img src="docs/screenshots/home.png" width="240" alt="Season and days">
  <img src="docs/screenshots/day.png" width="240" alt="Day detail with map, one run selected">
  <img src="docs/screenshots/dark.png" width="240" alt="Dark theme">
</p>

## Features

- **GPS recording** in a foreground service: works with the screen off. The lock-screen notification shows what you are doing (on a lift, skiing, no GPS) and the day so far.
- **Beta diagnostic log**: on-device technical log (GPS quality, detected runs and lifts, pauses, battery, crashes; no positions), sent only by email when you tap "Send beta log" in About. Set `diag.email` in `local.properties` to prefill the recipient.
- **Pause** for lunch at the hut: GPS drops to one position a minute to save battery, and recording resumes by itself when you move off.
- **Glance view**: the run in progress (vertical so far, speed now) or the last run in large type, the day underneath. Pull the panel up for every number: this run, last run (vertical, top and average speed, length, time) and the day (lifts, time on lifts and in line, altitude); pull it down for the big map. The app remembers your choice. Recordings under 5 minutes with no runs, or with no GPS at all, are not kept, and the app says so before you stop.
- **Runs and lifts detected automatically** from the altitude profile, each with duration, distance, vertical and top speed.
- **Piste and lift names** with difficulty colors (green, blue, red, black, freeride) and the **resort name**, from
  OpenStreetMap data through the Overpass API. Downloaded once per day when you open it, then cached.
- **Lift queues**: time in line before every lift, plus the day's time skiing, on lifts and in line.
- **Live map** while recording: your position, the track so far, follows you until you pan.
- **Map** of the day on OpenStreetMap with the pistes layer from OpenSnowMap.org; tap a run to highlight it and zoom in.
- **Charts**: altitude for the whole day; altitude and speed along the selected run.
- **History, seasons and records**: season summary, all-time totals and personal bests.
- **Share** a 1080×1350 image of the day (track and stats, drawn on the phone), or a **GPX** file.
- **Backup** through Android Auto Backup to the user's Google account, plus a **full backup to a file** in an open
  format (gzipped JSON, see `BackupFile.kt`) that can be imported on another phone. No server.
- English and Italian.

## Two versions

| | `foss` | `play` |
|---|---|---|
| Location | Android `LocationManager` (GPS) | Google Play services Fused Location |
| Ads | none | one AdMob banner in the list of days and in the day detail, never while recording, with Google's consent form (UMP) |
| Google libraries | none | Play services location, Mobile Ads, UMP |

Everything else is the same code. The `play` build is the one published on Google Play.

## How runs are detected

`SkiAnalyzer` is plain Kotlin and covered by unit tests:

1. The track is split where there's a gap longer than 5 minutes or an impossible jump in position
   (first fix after a tunnel or an indoor station). Each piece is analysed on its own.
2. A 5-point median filter removes isolated altitude spikes, then a ±10 s moving average smooths the GPS noise.
3. A zig-zag filter finds the turning points: a new one is confirmed only when the altitude moves at least 15 m away
   from the last extreme, so small bumps inside a run don't split it.
4. Every leg between two turning points that drops at least 30 m is a run; one that climbs as much is a lift.
5. Each turning point is moved to the true top or bottom on a lightly smoothed altitude (±4 s). Stops at both ends
   are trimmed; "stopped" means moving less than 0.8 m/s on average over ±10 s of positions, which is steadier than
   the GPS speed. A lift starts at the end of the queue, before the altitude really climbs.
6. The queue is the stop right before a lift. A stop longer than 30 minutes is a break (lunch), not a queue.

Top speed is the highest 3-point median, so a single GPS spike doesn't count.

`PisteMatcher` (also plain Kotlin and tested) samples up to 30 points of a run, lets each one vote for the nearest
piste within 50 m (lifts: 40 m) and picks the winner if it has at least 30% of the votes. Pieces of the same piste
vote together by name.

## Project layout

| Path | What's inside |
|---|---|
| `analysis/` | `SkiAnalyzer` (runs, lifts, queues, day statistics) and `PisteMatcher` |
| `tracking/` | `TrackingService` (foreground, `location` type) and the live state shared with the UI |
| `location/` | `LocationSource`, implemented per flavor (`src/foss`, `src/play`) |
| `data/` | Room database (`sessions`, `points`), `SnowpawRepository` and `OsmSkiData` (Overpass download and cache) |
| `export/` | GPX 1.1 writer, backup file, share image |
| `ads/` | `Ads`: AdMob + UMP in `src/play`, a no-op in `src/foss` |
| `ui/` | Jetpack Compose screens: home, day detail, records, about; map (osmdroid) and charts |

## Install

The beta is being prepared for Google Play. See [docs/play-store.md](docs/play-store.md) (in Italian)
for the release checklist and [PRIVACY.md](PRIVACY.md) for the privacy policy.

## Build

Requires JDK 17+ and the Android SDK (compileSdk 36).

```
./gradlew testFossDebugUnitTest   # unit tests
./gradlew assembleFossDebug       # ad-free APK in app/build/outputs/apk/foss/debug/
./gradlew assemblePlayDebug       # Play version, with Google's test ad units
```

The real AdMob IDs go in an untracked `ads.properties` (see `ads.properties.example`); without it the `play`
build uses Google's test IDs.

To test the Android backup right away:

```
adb shell bmgr backupnow io.github.drcrck.snowpaw
```

## Roadmap

- Edit a day (merge or split runs, fix a wrong segment)
- Ski touring: climbs without lifts
- Optional account with cloud sync

## License

[GPL-3.0](LICENSE). Map and piste data © OpenStreetMap contributors (ODbL). Piste map layer © [OpenSnowMap.org](https://www.opensnowmap.org) (CC BY-SA).
