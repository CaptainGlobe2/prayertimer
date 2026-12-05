# Adirai Prayer

Tiny, fast, 100% offline Adirampattinam (IST) prayer-time & reminder app. Pure Java with zero third-party dependencies, keeping the release APK tiny (well under 1 MB).

## Timetable (Adirampattinam)

The times are built directly into the app (`A.java`), based on the town's printed timetable at Siddiq Palli (sheet dated 14-08-1972, calculated for `10.21°N 79.25°E` in `Asia/Kolkata` / IST):
- Five dates per month (`1, 6, 12, 18, 24`), repeating every year.
- Dhuhr is fixed at `12:30` all year (`Jumu'ah` on Fridays).
- Shafi'i Asr is calculated daily from the sheet's solar zenith.
- Default Iqamah offsets: Fajr `30m`, Dhuhr `20m`, Asr `20m`, Maghrib `7m`, Isha `20m`.
- Zero internet permission, zero network calls, zero cron scrapers.

## Features

- Big countdown that follows the prayer: next azaan, then (once the azaan passes) its iqamah with the next azaan shown small, then the next azaan again.
- Today's full Azaan + Iqamah schedule with color-coded prayer indicators.
- Optional Last 1/3 of the night (Tahajjud) display and countdown reminder.
- Built-in reminders (no Clock app needed): at azaan time and a customizable number of minutes before iqamah, as a ringing alarm or a single beep.
- Live pre-azaan and iqamah countdown notifications.
- Auto Do Not Disturb around prayer times.
- Adaptive home-screen widget (scales from a 1×1 next-prayer card to a full 5-prayer list).

## Cloud Build via GitHub Actions (No Local Build Needed)

This project builds signed APKs directly in GitHub Actions:

1. Create a GitHub repository and push this folder.
2. Add three Repository Secrets under **Settings → Secrets and variables → Actions**:
   - `KEYSTORE_B64` (base64-encoded `.jks` keystore)
   - `KEYSTORE_PASSWORD`
   - `KEY_ALIAS`
3. Under **Settings → Actions → General → Workflow permissions**, select **Read and write permissions**.
4. Run **Actions → `test build`** (downloads a side-by-side test APK artifact) or **Actions → `release`** (auto-tags `v1`, `v2`, ... and publishes a GitHub Release with `adirai-prayer-v<N>.apk`).

GPL-3.0.
