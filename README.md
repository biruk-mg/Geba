# Geba

Android app for Addis Ababa minibus crews (redats). When a passenger pays by telebirr, the phone says it aloud
("ሃያ ብር ገብቷል, Lakech"), counts the paid seats per trip, and keeps day, week and month totals, plus an Equb goal ring.
If the phone is silent, the money has not come in.

Crews get a 7-day free trial, then pay the owner of Geba: **20 birr a day, 110 a week, 350 a month** (prices are set on the server).
When a plan ends the app locks itself. The owner controls everything from the web dashboard on the server (see the `geba-server` repo).

## What the app does
- Reads telebirr messages from **127**. Only "received" messages count as passengers; nothing else is kept.
- Speaks each payment in **Amharic** (numbers read as Amharic words) or English. If the phone has no Amharic voice it falls back to English (Settings > Install Amharic voice).
- Trip screen: total, paid count, passenger list, Equb ring. Menu: Today, Report (today / week / month), Check a payment, Settings.
- **Check a payment**: type an amount or a name to see whether a passenger's payment really arrived.
- **Equb / goal**: daily, weekly or monthly target. The ring fills as payments arrive, and the phone announces when it is full.
- Weekly and monthly report notifications on the evening of the last day of the week and month.
- Starts a small "listening" notification so Android keeps the app alive, and restarts after a reboot.

## How a crew pays for Geba
1. The trial ends (or is about to) and the pay screen opens with the three plans (month shown first as "best value").
2. The crew pays the owner's telebirr number from their own telebirr app, using the exact plan price.
3. While the pay screen is open, Geba reads the crew's own "you transferred ..." message from 127 and takes only the transaction code
   and receipt link from it. Messages sent to other people are ignored.
4. The code goes to the server, which opens the plan if the payment was received by the owner's **collector phone** (or, once switched on,
   if the official Ethio telecom receipt checks out). The crew can also paste the code or the whole receipt link by hand.
5. Each code works once. The amount decides the plan; extra money is not refunded.

### Collector phone (the owner's phone)
The owner's own phone runs Geba in collector mode: tap **"This trip" 7 times**, type the `COLLECTOR_KEY` from the server, and turn it on.
It then forwards every "money received" message (code and amount) to the server instead of announcing it. Keep that phone on, charged,
with signal and battery set to Unrestricted. Payments are saved on the phone first and resent until the server accepts them.

## Repo layout
| Path | What it is |
|---|---|
| `app/src/main/java/com/geba/app/MainActivity.kt` | Activity, main screen logic, welcome, pay and status screens |
| `Ui2.kt` | Design kit (cards, pills, buttons) and the report, settings and check screens |
| `SmsReceiver.kt` | Receives 127 messages: announces payments, or forwards them on the collector phone |
| `TelebirrParser.kt` | Reads amount, name, transaction code and receipt link from the messages |
| `Speaker.kt`, `AmharicNumber.kt`, `Lang.kt` | Voice, Amharic number words, language switch |
| `TripStore.kt`, `Stats.kt`, `Goal.kt`, `Chat.kt` | Trips and daily totals, report maths, Equb goal, report notifications |
| `License.kt`, `Api.kt`, `Config.kt` | Plan time, server calls, **server address and support number** |
| `PaymentQueue.kt` | Collector phone: saved payments that are resent until the server answers |
| `KeepAliveService.kt` | "Listening" notification and restart after reboot |
| `.github/workflows/build.yml` | Builds the APK in GitHub (no Android Studio needed) |

## Settings you must keep right
- `Config.kt`: `BASE` is the server address (the page that says "geba ok", no trailing `/`) and `SUPPORT` is the phone number shown to crews.
  Updates from Claude never include this file, so your values are not overwritten.
- `app/build.gradle.kts`: `versionCode` must go up with every release. Old builds are blocked by this number.

## Build
1. Push to GitHub (keep the repo **private**). The workflow `Build APK` runs on every commit.
2. It needs two repository secrets (Settings > Secrets and variables > Actions): `KEYSTORE_B64` (the signing key as base64) and `KS_PASS` (its password).
   The key is never stored in the repo. **Back up `geba-release.keystore` and its password somewhere safe.** Losing them means every crew must uninstall and reinstall.
3. When the run is green: open it > Artifacts > `geba-apk` > unzip > install `app-debug.apk`.
4. First install on a phone: allow SMS, allow notifications, set Geba's battery option to Unrestricted. Google Play Protect may warn about an app from outside the Play Store.

## Release and update crews
1. Raise `versionCode` and `versionName` in `app/build.gradle.kts` and build.
2. Upload the APK to the public `geba-releases` repo as a release and copy the file link.
3. In the server dashboard (`/admin`, Control tab): paste the link, add a message, set "Block app versions below" to the new `versionCode`, Save.
   Older apps then show an Update button. Installs go over the old app and keep the crew's data because every build uses the same signing key.
4. Phones without internet see the update only when they reconnect. Crews must tap the Play Protect warning each time.

## Before giving it to a van
- Server shows "geba ok" and `/admin` opens.
- Collector phone is in collector mode and a test payment of 20 birr reaches `/admin` > Payments.
- The transaction code on the payer's own message equals the code on your "received" message.
- Pay 20, 110 and 350 from another phone: each opens the right plan, by pasting and by auto-fill.
- A finished plan locks the app. Pause and Block in `/admin` work on a real phone.
- Check the voice, the Amharic reading and the screen in sunlight on a cheap phone.

## Troubleshooting
- **Build red**: open the failed step in the Actions tab and copy the last 30 lines.
- **"No internet" on the welcome screen**: check `BASE` in `Config.kt` opens "geba ok" in a browser. The free server can take up to a minute to wake.
- **No voice in Amharic**: install the Amharic voice from Settings, or the app speaks English.
- **Payments not unlocking plans**: check the collector phone is on and `COLLECTOR_KEY` matches the server, then see `/admin` > Payments > Unclaimed money.

## Privacy
The app reads only messages whose sender is **127**. Passenger payments stay on the phone. The server receives the crew's telebirr number,
a phone ID, plan time, and (while paying) the transaction code. Tell each crew this in plain words.
