# PawnBook

A private, offline Android app for lending money against a device (phone, laptop, …).
Keep track of who borrowed, what you're holding, what's owed today, and get reminded before it's due.

## ⬇️ Download

### **[Download PawnBook.apk](https://github.com/KalyanMuppala/pawnbook/releases/latest/download/PawnBook.apk)**

This link always gives you the newest version. Tap it on your Android phone and the file downloads.

**Install in 3 steps**
1. Tap the link above and download `PawnBook.apk` (if Chrome warns about the file, choose **Download anyway**).
2. Open the downloaded file and allow **Install unknown apps** for your browser or Files app when Android asks.
3. Tap **Install**, open PawnBook, and allow **notifications** so due-date reminders work.

> Updating: download the new APK and install it over the old one. Your data is kept.
> Back up first from **Settings → Save backup** — everything lives only on your phone.

## What it does

| Area | Details |
|---|---|
| **Borrowers** | Name, phone, alt. phone, hostel/block, room, branch, year, section, roll no., guardian contact, photo, notes. A trust label comes from repayment history. |
| **Loans** | Amount, dates, status (Active / Due soon / Overdue / Closed / Defaulted), partial payments, top-ups, due-date extensions, full history. |
| **Interest** | Picked automatically from the amount (default: below ₹1,000 → per day; ₹1,000 and above → ₹10 per ₹100 per month), overridable per loan (per day %, flat ₹/day, per month %, fixed total), with an optional daily late charge. All rules are editable in Settings. |
| **Device held** | Type, brand/model, IMEI/serial, condition, accessories, estimated value, photos, storage place, “account signed out / SIM removed” checklist, over-lending warning. |
| **Reminders** | A daily notification at a time you choose: 3 days before, on the day, and every day overdue. One-tap Call / WhatsApp / SMS with ready-made messages. |
| **Loan slip** | A one-page PDF with the terms and device details, shareable on WhatsApp. |
| **Privacy** | No account, no server. Data stays on the phone. Optional biometric / screen-lock gate. |
| **Backup** | Save and restore a `.zip` (data and photos). |

## How interest works

Simple interest on the *outstanding principal* (never compounding):

* **Per day:** `₹ per ₹100 per day`, or a flat `₹ per day`.
* **Per period:** `₹ per ₹100` every 30 days. By default a part-period counts as a full period; switch that off for pro-rata.
* **Fixed:** an agreed lump of interest regardless of time.
* Payments clear accrued interest first, then principal. A top-up raises the principal from that day.

The logic is in [`InterestEngine.kt`](app/src/main/java/app/pawnbook/domain/InterestEngine.kt) and is covered by unit tests.

---

## For developers

Kotlin, Jetpack Compose (Material 3), Room, WorkManager. Android 8.0+ (API 26). Needs JDK 17 and the Android SDK 36.

```bash
./gradlew :app:testDebugUnitTest   # tests
./gradlew :app:assembleDebug       # debug APK (Settings shows a "Load demo data" button)
./gradlew :app:assembleRelease     # release APK (needs keystore.properties, see below)
```

### How the download link stays up to date

`.githooks/pre-push` runs `scripts/publish-apk.sh` whenever `main` is pushed. It runs the tests, builds the signed APK,
and replaces `PawnBook.apk` on the **latest** release, so the link above always serves the code you just pushed.

One-time setup on a machine:

```bash
git config core.hooksPath .githooks
```

The machine also needs the signing key: a `keystore.properties` file in the repo root (git-ignored):

```properties
storeFile=/absolute/path/to/release.jks
storePassword=...
keyAlias=pawnbook
keyPassword=...
```

Without that file the push still works; the APK is simply not rebuilt. **Always sign with the same key**, otherwise
Android refuses to install updates over the existing app. To publish by hand: `./scripts/publish-apk.sh`.

## Disclaimer

Rules on interest and pledged items vary by state. This is a record-keeping tool, not legal advice.
