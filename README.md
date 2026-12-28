# Entreno

**English** · [Español](README.es.md)

Strength programming and logging by RPE, offline and without an account. Android app and PWA.

You write the program the way you would in a spreadsheet, and the app reads it:

```
1x3@8, 3x5 -10%        a triple at RPE 8, then three sets of five with 10% less
2x8@8, 2x8@70%         two sets at RPE 8 and two at 70% of the day's e1RM
3x12-20@8 # slow       a rep range, a maximum RPE and a note
```

## Why it exists

I used to program my training in an Excel file with one tab per day. Filling it in became a chore, and I found no app that covered what the spreadsheet did: rep ranges, back-offs relative to the top set, percentages of e1RM and variants of the main lifts. The ones I knew also treated every exercise the same, as if a heavy squat and a leg extension deserved the same detail.

Entreno starts from three decisions:

- **The next session is the one that's due.** The program is a rotation. If you miss a day, the order doesn't change. On Android you can switch it to fixed weekdays.
- **Each variant has its own history.** A squat with a pause and one with a belt belong to the same family, but each keeps its own e1RM (the estimated one-rep max).
- **The data stays on the device.** There is no server, and the APK doesn't request the internet permission.

It isn't for you if you want a ready-made routine, videos of each exercise or a social feed. You need to know how to program, or have someone who does it for you.

## What it does

- **Exercise catalog.** On Android, 30 barbell and bodyweight lifts, 37 yoga poses and 18 stretches, searchable by name or muscle. You can add your own, such as jiu-jitsu drills.
- **Load suggestion.** It goes up, stays or goes down according to what you logged last time in that same slot. It uses the RTS RPE table (Mike Tuchscherer) and the progression rule from *Train Smarter, Not Longer*.
- **Volume by fatigue** (Android). After the top set the load drops by a percentage and sets are added one at a time until your estimated strength has fallen by that percentage (RTS load drop).
- **Session.** Current set, rest timer and suggested warm-up before the first working set.
- **Special sets.** AMRAP, clusters, drop sets, myo-reps, supersets and timed holds.
- **Progress.** e1RM per exercise, as a chart and a table.
- **Running.** Imports FIT files from a watch (tested with a real Amazfit export). The running plan it includes is mine. On Android you can also build your own runs, step by step.
- **Backup.** Everything in one JSON file, which the Android app and the PWA can both read. There is also a Markdown export to paste into an AI chat.

## Android or PWA

| | Android | PWA |
|---|---|---|
| Rest alert with the phone locked | Exact, with the next set in the notification | Depends on the browser |
| Programs with weeks and deloads | Yes | No |
| Exercise catalog, fixed weekdays | Yes | No |
| Voice guide for cardio | Yes | No |
| Automatic backup to a folder | Yes | No, exported by hand |
| Starts with | An empty program | My own routine, as an example |

The Android app is the one I use and the one that gets the new features. The interface is only in Spanish in both.

## Install

**Android.** You need Android 12 or later and an arm64 phone. Download the APK from the [latest release](https://github.com/ImJustDoingMyPart/entreno/releases/latest), or add this repo to [Obtainium](https://github.com/ImranR98/Obtainium) to get updates.

**PWA.** There is no public instance. Build it and serve `dist/` from any static server over HTTPS:

```sh
npm ci
npm run build
```

## Development

```sh
npm run dev      # development server
npm test         # logic and migrations
npm run check    # types
cd android && ./gradlew :nucleo:jvmTest :datos:jvmTest
```

The PWA uses Svelte 5, TypeScript and Dexie. The Android app uses Kotlin, Compose Multiplatform and Room.

The calculations live in `src/lib` as pure functions, and `android/nucleo` repeats them in Kotlin. To keep the two from drifting apart, `scripts/vectores.test.ts` generates cases with the PWA's results and the Kotlin tests compare against them. Code and comments are in Spanish.

## License

[MIT](LICENSE)
