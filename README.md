# PawnBook

A private, offline Android ledger for lending money against a device (phone, laptop, …).
Track who borrowed, the item you're holding, what's owed today, and get reminded before it's due.

> Built with Kotlin, Jetpack Compose (Material 3), Room, WorkManager. Android 8.0+ (API 26).

## Install (APK)

1. Open the **Releases** page of this repo and download `PawnBook-x.y.z.apk`.
2. On the phone: open the file → allow "Install unknown apps" for your browser/files app → Install.
3. Allow notifications when asked, so due-date reminders work.

## What it does

| Area | Details |
|---|---|
| **Borrowers** | Name, phone, alt. phone, hostel/block, room, branch, year, section, roll no., guardian contact, photo, notes. Trust label from repayment history. |
| **Loans** | Amount, dates, status (Active / Due soon / Overdue / Closed / Defaulted), partial payments, top-ups, due-date extensions, full history. |
| **Interest** | Automatic by amount (default: below ₹1,000 → per day; ₹1,000 and above → ₹10 per ₹100 per month), per-loan override (per day %, flat ₹/day, per month %, fixed total), optional daily late charge. Everything editable in Settings. |
| **Device held** | Type, brand/model, IMEI/serial, condition, accessories, estimated value, photos, storage place, “account signed out / SIM removed” checklist, over-lending warning. |
| **Reminders** | Daily notification at a time you choose: 3 days before, on the day, every day overdue. Tap to open the loan. One-tap Call / WhatsApp / SMS with a ready-made message (friendly, firm, final). |
| **Slip** | One-page PDF loan slip with the terms and device details to share on WhatsApp. |
| **Privacy** | No account, no server — data stays on the phone. Optional biometric / screen-lock gate, hidden from recent apps. |
| **Backup** | Export / restore a `.zip` (data + photos). Android Auto Backup also covers it. |

## Interest model

Simple interest on the *outstanding principal* (never compounding):

* **Per day** (`₹ per ₹100 per day` or a flat `₹ per day`).
* **Per period** (`₹ per ₹100` every 30 days). By default a part-period counts as a full period; switch off for pro-rata.
* **Fixed** — an agreed lump of interest regardless of time.
* Payments clear accrued interest first, then principal. A top-up raises the principal from that day.

The logic lives in [`InterestEngine.kt`](app/src/main/java/app/pawnbook/domain/InterestEngine.kt) and is covered by unit tests
(`./gradlew :app:testDebugUnitTest`).

## Build

Requirements: JDK 17, Android SDK 36.

```bash
./gradlew :app:testDebugUnitTest      # run tests
./gradlew :app:assembleDebug          # debug APK  -> app/build/outputs/apk/debug
./gradlew :app:assembleRelease        # release APK -> app/build/outputs/apk/release
```

### Signing a release

Create `keystore.properties` in the repo root (it is git-ignored):

```properties
storeFile=/absolute/path/to/release.jks
storePassword=...
keyAlias=pawnbook
keyPassword=...
```

CI reads the same values from repository secrets: `SIGNING_KEYSTORE_B64`, `SIGNING_STORE_PASSWORD`,
`SIGNING_KEY_ALIAS`, `SIGNING_KEY_PASSWORD`. **Always sign updates with the same key**, otherwise Android
refuses to install them over the existing app.

### Cutting a release

```bash
git tag v1.0.0 && git push origin v1.0.0
```

GitHub Actions runs the tests, builds the signed APK and attaches it to a GitHub Release.

## Roadmap

* AI assistant (natural-language commands such as “extend Ravi's loan by a week”). The ViewModel/repository layer is already a clean command surface for it.
* Monthly reports and charts, CSV export.
* Optional encrypted database.

## Disclaimer

Rules on interest and pledged items vary by state. This app is a record-keeping tool, not legal advice.
