# Product

<!-- impeccable:product-schema 1 -->

## Platform

android

## Users

Casual skiers and snowboarders who find Snowpaw on the Play Store. They spend a few days or weeks a year on the slopes. They want to see what they did: runs, vertical, distance, top speed, where they went. They do not want to create an account, pay, or learn a tool. Most of them have never used a ski tracker before and will not read instructions.

## Product Purpose

Snowpaw records a day on the snow and turns the GPS track into an understandable story: which runs, which lifts, how much vertical, how fast, how long in the queue, on which pistes. Success means a casual skier presses Start in the morning, forgets about it, and in the evening has a day that is correct, readable and worth sharing, without ever having had to understand how it works.

## Positioning

Every feature is free and there is no account: no sign-up, no paywall on features, no subscription. Data stays on the phone, the code is open source (GPL-3.0), and there is an ad-free FOSS build. It does less than Slopes and similar apps, but you understand it as soon as you open it. Any new feature must keep these three promises intact: free without an account, private and open, simple.

## Operating Context

- **The main moment is the quick glance on the lift.** The phone comes out of the pocket for a few seconds on a chairlift or gondola, often with gloves on, in strong sun on snow, sometimes in the cold with a battery that drops fast. The live screen must be readable and usable in those seconds.
- **Recording is a background ritual.** The user taps Start in the morning, puts the phone away, and taps Stop in the evening. Recording continues with the screen off, in a location-type foreground service. On some phones (Xiaomi, Huawei, Samsung) it needs the battery restrictions removed.
- **The evening review** (map of the day, runs, charts, share image) is secondary to the glance on the lift, but it is where the day becomes something to show friends.
- **Connectivity is variable on the mountain.** The track is always recorded, even offline. Maps and piste names need internet and may arrive late.

## Capabilities and Constraints

- Native Kotlin app, Jetpack Compose with Material 3, minSdk 26. Package `io.github.drcrck.snowpaw`.
- Two builds with the same package:
  - **play**: Fused Location and an AdMob banner, never shown during recording.
  - **foss**: system GPS, no Google libraries, no ads.
- Automatic detection of runs and lifts from GPS altitude; no barometer (deliberate decision). Lift queue time; long breaks (lunch) are not counted as queue.
- Piste and lift names, colours and the resort name come from OpenStreetMap through the Overpass API, cached per day.
- Maps: OSM tiles plus the OpenSnowMap piste layer, online only. Offline maps are deliberately not required.
- Live map during recording that follows the position; day map with runs coloured by difficulty.
- Altitude and speed charts, records and seasons, share image (1080×1350), GPX export, full backup to a file and import, day renaming.
- UI in English (default) and Italian, chosen by the phone language.
- Local data (Room), with Android Auto Backup to Google. An optional account with cloud sync is planned for the future, not decided.
- Roadmap not yet decided: manual editing of a day (merge or split runs), ski touring (climbs without lifts).
- Publication: personal Play Console account (Diego Rigoni), public GitHub repo `drcrck/snowpaw`.

## Brand Commitments

- Name: **Snowpaw**. The chosen idea is a pawprint in the snow.
- Existing icon: mountains with a snow-capped peak and a navy pawprint (`app/src/main/res/drawable/ic_launcher_foreground.xml`).
- Voice: direct and plain, second person, no jargon, no "AI" language. The texts promise only what the app does ("never while you are recording", "your data stays on your phone").
- Piste colours follow the European convention: green, blue, red, black. They mean difficulty and must not be reused for anything else.

## Evidence on Hand

- Real app screenshots: `docs/screenshots/` (home, day, dark) and `fastlane/metadata/android/*/images/phoneScreenshots/` (home, day, runs list, records).
- Store graphics: `fastlane/.../icon.png`, `featureGraphic.png`; release copies in `release/` (not in git).
- The screenshots come from a **simulated** day at Cervinia, not a real recording.
- **None of these exist:** reviews, user counts, ratings, press or testimonials. Do not invent any. The first real test on the slopes has not happened yet.

## Product Principles

1. **One glance is enough.** What you need on the lift is read in two seconds, with gloves on and in sun on snow. Everything else can wait for the evening.
2. **It works without you thinking about it.** Detection, names, queues and breaks are handled automatically. The user never has to classify, confirm or configure to get a correct day.
3. **Nothing is behind a wall.** No account, no paywall, no tracking. Ads exist only in the play build and never get in the way while recording.
4. **Say less, mean more.** A feature that cannot be understood without an explanation is either simplified or does not go in.
5. **Honest about the data.** If a name or a measurement is not reliable (no network, imprecise GPS), the app says so rather than guessing.

## Accessibility & Inclusion

- Reading in strong outdoor light (sun on snow): high contrast is required on the live screen.
- Use with ski gloves on: large touch targets for the essential live actions (Stop, recenter).
- Information is never carried by colour alone. Piste colours always come with a name or a label, also for colour-blind users.
- Two languages (en, it); text must allow for longer translations.
