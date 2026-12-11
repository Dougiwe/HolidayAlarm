# Holiday Alarm

An Android alarm clock that remembers public holidays so you don't have to.

The evening before a public holiday (19:00 by default), if one of your alarms would ring
the next morning, you get a notification:

> **Hey, tomorrow is a public holiday 🎉**
> Tomorrow, Thursday 24 September, is Heritage Day. You have an alarm set for 05:00.
> Do you want to cancel it for tomorrow? It will carry on as normal on your usual days.
>
> [ Skip tomorrow only ]  [ Keep alarm ]

"Skip tomorrow only" silences just that one day; the alarm carries on as normal afterwards.
Nothing to switch back on.

## Features

- **Normal alarm clock:** any time, repeat on chosen days (weekdays, every day, custom) or once-off,
  label, snooze length (5–20 min), vibrate, full-screen ringing screen over the lock screen.
- **Public holidays for 100+ countries.** Pick your country; holidays are downloaded from the free
  [Nager.Date](https://date.nager.at) service and saved on the phone, so it works offline.
- **Per-alarm holiday behaviour:**
  - *Warn me the evening before* (default): asks you, as above.
  - *Skip automatically*: skips it and tells you ("enjoy the lie-in"), with a "Ring anyway" button.
  - *Ring on holidays too*: for alarms you always want (e.g. medication).
- **Your own days off:** add company shutdowns, leave days, etc. They count like public holidays.
- **In-app heads-up:** each alarm card shows any holiday in the next two weeks it would ring on,
  with a one-tap "Skip that day" / "Undo".
- Adjustable warning time, optional regional (state/province) holidays, "Send a test warning" button.
- Survives reboots, time-zone changes and app updates. Catches up on a missed warning if the
  phone was off at warning time.

## Building it

### Option A: Android Studio (easiest)
1. Install [Android Studio](https://developer.android.com/studio).
2. *File → Open* and choose this `HolidayAlarm` folder. Let it sync (first time takes a few minutes).
3. Plug in your phone with USB debugging on (or start an emulator) and press ▶ Run.

### Option B: GitHub builds the APK for you (no software to install)
1. Create a new repository on GitHub and upload the contents of this folder.
2. Open the **Actions** tab. The *Build APK* workflow runs automatically.
3. When it finishes, download **HolidayAlarm-apk** from the run's *Artifacts* section, copy the
   `.apk` to your phone, and open it (allow "Install unknown apps" when asked).

### Option C: command line
```
./gradlew assembleRelease     # APK lands in app/build/outputs/apk/release/
./gradlew testDebugUnitTest   # runs the scheduling/holiday logic tests
```

## First launch on the phone
Allow **notifications** (needed for the holiday warning and for the alarm screen). On Android 14+,
if a banner asks, also allow **full-screen alerts** so the alarm appears on the lock screen.
Some phones (Samsung, Xiaomi, Huawei, etc.) aggressively kill background apps. If warnings don't
show up, set Holiday Alarm's battery usage to *Unrestricted*.

## How it works (for developers)
| File | Role |
|---|---|
| `core/Schedule.kt` | Pure logic: next ring time, "does it ring on date X", skip rules. Unit-tested. |
| `holidays/HolidayRepository.kt` | Downloads, caches and parses holidays; stores custom days off. |
| `holidays/HolidayChecker.kt` | The evening check that sends the warning (or auto-skips). |
| `alarm/AlarmScheduler.kt` | Registers alarms with Android's `AlarmManager.setAlarmClock`. |
| `alarm/AlarmRingingService.kt` | Plays the sound, vibrates, shows the ringing screen. |
| `ui/*` | Jetpack Compose screens: Alarms, Holidays, Settings, Ringing. |

Holiday data: Nager.Date counts only official "Public" holidays (bank/school/optional days are left out).
If a government declares a one-off holiday at short notice, tap refresh on the Holidays tab
(it also refreshes itself every two weeks), or add it as your own day off.

Before publishing to Google Play, set up your own release signing key in `app/build.gradle.kts`.
