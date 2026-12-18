# Adirai Prayer

A lightweight, 100% offline Android prayer-time and reminder app built specifically for **Adirampattinam** (`Asia/Kolkata`, IST). Written in pure Java using only Android platform APIs — zero third-party dependencies, zero network permissions, and a tiny APK footprint.

---

## Features

- **Live Phase-Aware Countdown** — Tracks time remaining until the next Azaan, switches to the Iqamah countdown during each congregation window (while previewing the next Azaan), and automatically rolls over to tomorrow's Fajr after Isha.
- **Full Daily Timetable** — Color-coded daily schedule with 12-hour or 24-hour display, automatic Friday **Jumu'ah** labeling, customizable Iqamah offsets per prayer, and optional **Last 1/3 of Night** (Tahajjud) start time and reminder.
- **Reliable Sound-Only Alarms** — Built-in Azaan and before-Iqamah reminders (`5m`, `10m`, `15m`, or custom `1–60m`) that play as a looping alarm (capped at 30 seconds) or single notification tone with no vibration.
- **Lock-Screen & Over-App Alert Screen** — Displays directly over the lock screen or other active apps with a clear **Stop / Dismiss** button.
- **Pre-Azaan & Iqamah Countdown Notifications** — Color-coded live chronometer countdowns in the notification shade before Azaan and between Azaan and Iqamah.
- **Multi-Layer Alarm Reliability** — Uses 12 rolling deterministic `AlarmManager.setAlarmClock()` slots, a persisted `JobScheduler` watchdog, boot/quick-boot/package-update receivers, and an optional background guard service whose persistent notification can be hidden via Android channel settings.
- **Auto Do Not Disturb** — Optionally silences your phone before Azaan and restores normal interruption mode automatically after prayer.
- **Light, Dark & Auto Appearance** — Clean card-based UI that follows the system theme or lets you toggle Light/Dark manually.
- **Adaptive Home-Screen Widget** — Scales smoothly from a compact 1×1 next-prayer tile to a full 5-prayer daily schedule matching your active theme.

---

## Built-In Timetable (Adirampattinam)

The timetable is embedded directly in [`A.java`](app/src/main/java/io/rfsj/adiraiprayer/A.java) from the printed **Siddiq Palli** timetable (sheet dated `14-08-1972`, calculated for `10.21°N 79.25°E` in IST):

- Five reference entries per month (`1`, `6`, `12`, `18`, `24`), applied year-round.
- **Dhuhr** is fixed at `12:30` all year (**Jumu'ah** on Fridays).
- **Asr** (earlier / Shafi'i) is calculated daily from the sheet's solar zenith.
- **Default Iqamah offsets:** Fajr `30m`, Dhuhr `20m`, Asr `20m`, Maghrib `7m`, Isha `20m` (all customizable in Settings).

---

## First-Time Phone Setup (Important for Reliable Alarms)

Modern Android phones aggressively kill background apps after the screen turns off, even when alarms are set. Inside **Settings → Reliability & Background**, make sure:

1. **Notifications**, **Exact alarms**, **Full-screen alarm**, **Display over other apps**, and **Battery optimization (`Unrestricted`)** are all allowed.
2. **Background alarm guard** is **ON**.
   - Prefer zero persistent notifications in your status bar? Tap **Hide guard notification icon** and turn off **only** `"Keep-alive (hide this one)"` on the Android settings page that opens (`Hidden ✓`). Your alarms keep ringing loudly while the status icon disappears.
3. **Brand-specific background settings** (standard Android battery settings alone are not enough on these devices):
   - **Vivo / iQOO:** *Settings → Battery → Background power consumption → Adirai Prayer → **High background power consumption*** (do not leave on *Smart control*), enable **Autostart**, and **Lock** the app in Recent apps.
   - **Xiaomi / Redmi / POCO:** Set Battery saver to **No restrictions**, enable **Autostart**, allow *Display pop-up windows while running in the background* & *Lock screen display*, and lock the app in Recents.
   - **Oppo / Realme / OnePlus:** Enable **Allow background activity** / **Auto-launch** under Battery & App management, and lock in Recents.
   - **Samsung:** Set Battery to **Unrestricted** and add to **Never auto sleeping apps**.
   - **Huawei / Honor / Infinix / Tecno:** Enable manual **App launch / Autostart** and background running in Phone Manager / System Manager.

---

## Project Structure

All app code lives in [`app/src/main/java/io/rfsj/adiraiprayer/`](app/src/main/java/io/rfsj/adiraiprayer):

| File | Responsibility |
| --- | --- |
| `A.java` | Offline Siddiq Palli timetable data & daily solar Asr calculation |
| `P.java` | Pure date/phase calculations and ring/silent event queries |
| `M.java` | Main UI, settings, theme switching, preferences, and `AlarmClock` scheduler |
| `T.java` | Broadcast receiver for ring/silent events, test alerts, widget ticks, and boot re-arming |
| `L.java` | Sound-only foreground alert service and media playback with ringtone fallbacks |
| `K.java` | Lock-screen / over-other-apps full-screen alarm activity |
| `S.java` | Background guard foreground service (`START_STICKY`) with task-removal recovery |
| `J.java` | Persisted `JobScheduler` watchdog that verifies and re-arms alarms |
| `U.java` | Adaptive Light/Dark theme palette and reusable UI helpers |
| `W.java` | Adaptive home-screen `AppWidgetProvider` |

---

## Cloud Builds via GitHub Actions

No local Android Studio or SDK installation is required to build a signed APK:

1. Push this repository to GitHub.
2. Add three Repository Secrets under **Settings → Secrets and variables → Actions**:
   - `KEYSTORE_B64` — base64-encoded `.jks` signing keystore
   - `KEYSTORE_PASSWORD` — keystore and key password
   - `KEY_ALIAS` — key alias inside the keystore
3. Under **Settings → Actions → General → Workflow permissions**, enable **Read and write permissions**.
4. Trigger a build from **Actions**:
   - **`test build`** ([`test.yml`](.github/workflows/test.yml)) — builds a side-by-side test APK artifact (`applicationIdSuffix ".test"`).
   - **`release`** ([`release.yml`](.github/workflows/release.yml)) — auto-tags `v1`, `v2`, ... and publishes a signed GitHub Release APK (`adirai-prayer-v<N>.apk`).

---

## License

Released under the [GNU General Public License v3.0](LICENSE) (`GPL-3.0`).
