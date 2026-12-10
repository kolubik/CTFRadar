<p align="center">
  <img src="docs/banner.png" alt="CTF Radar" width="100%">
</p>

<p align="center">
  <a href="https://github.com/kolubik/CTFRadar/releases/latest"><img src="https://img.shields.io/badge/download-APK-0E0E14?style=for-the-badge&logo=android&logoColor=white" alt="Download APK"></a>
  <img src="https://img.shields.io/badge/Android-8.0%2B-0E0E14?style=for-the-badge" alt="Android 8.0+">
  <img src="https://img.shields.io/badge/Kotlin-2.0-0E0E14?style=for-the-badge&logo=kotlin&logoColor=white" alt="Kotlin">
  <img src="https://img.shields.io/github/v/release/kolubik/CTFRadar?style=for-the-badge&color=0E0E14&label=release" alt="Latest release">
</p>

<p align="center">
  <b>The CTF schedule in your pocket.</b><br>
  Live countdowns, reminders, home screen widgets and offline mode.
</p>

---

## // About

**CTF Radar** shows upcoming cybersecurity competitions (Capture The Flag) from [CTFtime.org](https://ctftime.org): when they start, whether they are online or onsite, the format, the rating weight and how many teams have already registered.

The app has no backend, no ads and no trackers. Data is loaded directly from the public CTFtime API, and the last downloaded schedule is stored on the phone, so it also works offline.

## // What's new in 3.2

- Widgets now show your saved events as a queue, in order of start time
- The regular widget lists the next saved events below the main one; resize it to see more rows
- The list widget shows up to four next events and a "+ N more" line when the queue is longer
- The mini widget shows your place in the queue, for example 1/3
- Widgets refresh the moment an event starts or ends

## // Download

1. Open the [latest release](https://github.com/kolubik/CTFRadar/releases/latest).
2. Download `CTFRadar.apk` from the **Assets** section.
3. Open the file and allow installation from this source.

New versions install over old ones. Saved events and settings are kept.

## // Features

**Schedule**
- The nearest CTF on the main screen with a live countdown down to the second
- Stats: what is live now, what starts within 7 days, how many events are ahead
- A 14-day strip: small squares show how many events run on each day
- Grouping: Live now, Today, Tomorrow, This week, then by month
- A **TOP** badge for events with a weight of 50 or more

**Search and filters**
- Search by name, organizer, city and format
- Tabs: All, Live, Online, Onsite, Saved, Archive
- Filters: format (Jeopardy, Attack-Defense, Hack quest), minimum weight, duration, access type
- Sorting by date, weight or number of teams

**Every day**
- Reminders for saved events: 1 day before, 1 hour before, at start
- Three home screen widgets that show your saved events as a queue
- Add to calendar in one tap
- Share: a ready-made message with dates and links for Telegram
- Long-press an event for quick actions (save, calendar, copy link, hide)

**Archive**
- Events from the last two months with links to writeups and results

**Interface**
- Dark and light themes, or follow the system
- Ukrainian, Russian and English, switchable in Settings
- Adapts to small phones, tablets and landscape mode
- Pull the list down to refresh

## // Hackathons

A separate screen (the trophy button) lists upcoming hackathons from the [DOU.ua calendar](https://dou.ua/calendar/tags/%D1%85%D0%B0%D0%BA%D0%B0%D1%82%D0%BE%D0%BD/), with three widgets of its own: mini (2×1), nearest (4×2) and list (4×3). The list is cached for offline use.

## // Widgets

| Widget | Size | What it shows |
|---|---|---|
| CTF Radar · mini | 2×1 | Countdown to the first saved CTF and its place in the queue |
| CTF Radar | 4×2 | The first saved CTF with a large countdown and a ticking timer, then the next ones as far as the height allows |
| CTF Radar · list | 4×3 | The first saved CTF and up to four next ones |

Saved events are shown as a queue in order of start time. If nothing is saved, the widgets show all upcoming events in the same order.

To add one: long-press an empty spot on the home screen → **Widgets** → **CTF Radar**.

## // Screenshots

<p align="center">
  <img src="docs/screens.png" alt="CTF Radar in dark and light themes" width="720">
</p>

## // How it works

- Data: the public API `ctftime.org/api/v1/events/`
- Cache: the last schedule is saved to a file on the device
- Reminders: `AlarmManager`, restored after the phone reboots
- Permissions: internet, notifications (only for reminders), start after reboot (only to restore reminders)

## // Project structure

```
app/src/main/java/ua/ctfradar/
├── MainActivity.kt   main screen, event page, filters, settings
├── Data.kt           CTFtime API client and data model
├── Store.kt          saved events, hidden events, cache, theme and language
├── Reminders.kt      notifications and reboot handling
├── Widget.kt         three home screen widgets
└── I18n.kt           Ukrainian, Russian and English strings
```

## // Build from source

Every push to `main` builds a signed APK with GitHub Actions and publishes it to [Releases](https://github.com/kolubik/CTFRadar/releases).

To build locally, open the project in Android Studio, or run:

```bash
./gradlew assembleRelease
```

The APK appears in `app/build/outputs/apk/release/`.

## // Built with

- Kotlin and the Android SDK; the only third-party library is [Lottie](https://github.com/airbnb/lottie-android) (Apache 2.0)
- Minimum Android version 8.0 (API 26)
- Fonts: [Tiny5](https://github.com/Gissio/font_tiny5) and [JetBrains Mono](https://www.jetbrains.com/lp/mono/), SIL Open Font License 1.1

## // Author

<table>
  <tr>
    <td><b>meowcryp</b></td>
    <td><a href="https://github.com/kolubik">github.com/kolubik</a></td>
  </tr>
</table>

Ideas and bug reports: open an [Issue](https://github.com/kolubik/CTFRadar/issues).

## // Credits

© 2026 meowcryp (kolubik)

Event data is provided by [CTFtime.org](https://ctftime.org). The Tiny5 and JetBrains Mono fonts are distributed under the SIL Open Font License 1.1 ([docs/FONTS-LICENSE.txt](docs/FONTS-LICENSE.txt)).
