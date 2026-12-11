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

- **GPS recording** in a foreground service: works with the screen off, with a notification to stop it.
- **Runs and lifts detected automatically** from the altitude profile, each with duration, distance, vertical and top speed.
- **Map** of the day on OpenStreetMap: runs in blue, lifts dashed; tap a run to highlight it and zoom in.
- **History**: every day and a season summary (days, runs, vertical, distance, top speed).
- **GPX export** to Strava, Google Earth, Komoot and friends.
- **Backup** through Android Auto Backup to the user's Google account. No server.

The interface is in Italian for now.

## How runs are detected

`SkiAnalyzer` is plain Kotlin and covered by unit tests:

1. A 5-point median filter removes isolated altitude spikes, then a ±10 s moving average smooths the GPS noise.
2. A zig-zag filter finds the turning points: a new one is confirmed only when the altitude moves at least 15 m away from the last extreme, so small bumps inside a run don't split it.
3. Every leg between two turning points that drops at least 30 m is a run; one that climbs as much is a lift.
4. Each turning point is moved to the true top or bottom on a lightly smoothed altitude (±4 s), and stops at both ends (lift queue, break at the top) are trimmed.
5. A gap longer than 5 minutes in the track (lost signal, lunch) closes the current leg.

Top speed is the highest 3-point median, so a single GPS spike doesn't count.

## Project layout

| Path | What's inside |
|---|---|
| `analysis/` | `SkiAnalyzer`: runs, lifts and day statistics |
| `tracking/` | `TrackingService` (foreground, `location` type) and the live state shared with the UI |
| `data/` | Room database (`sessions`, `points`) and `SnowpawRepository`, the single access point to the data |
| `export/` | GPX 1.1 writer |
| `ui/` | Jetpack Compose screens: home, day detail, map (osmdroid) |

## Install

The beta is being prepared for Google Play. See [docs/play-store.md](docs/play-store.md) (in Italian)
for the release checklist and [PRIVACY.md](PRIVACY.md) for the privacy policy.

## Build

Requires JDK 17+ and the Android SDK (compileSdk 36).

```
./gradlew testDebugUnitTest   # unit tests for run detection
./gradlew assembleDebug       # APK in app/build/outputs/apk/debug/
```

To test the backup right away:

```
adb shell bmgr backupnow io.github.drcrck.snowpaw
```

## Roadmap

- Barometer altitude where available (more precise than GPS)
- Optional account with cloud sync
- Resort and piste names from OpenStreetMap

## License

[GPL-3.0](LICENSE). Map data © OpenStreetMap contributors.
