# PawnBook

A private Android app for lending money against a device (phone, laptop, …).
Track who borrowed, what you're holding and what's owed today; message borrowers after every change; get reminded
before anything is due; and ask questions about your loans in plain English.

## ⬇️ Download

### **[Download PawnBook.apk](https://github.com/KalyanMuppala/pawnbook/releases/latest/download/PawnBook.apk)**

This link always gives you the newest version. Tap it on your Android phone and the file downloads.

**Install in 3 steps**
1. Tap the link above and download `PawnBook.apk` (if Chrome warns about the file, choose **Download anyway**).
2. Open the downloaded file and allow **Install unknown apps** for your browser or Files app when Android asks.
3. Tap **Install**, open PawnBook, and allow **notifications** so due-date reminders work.

> **Updating:** download the new APK and install it over the old one. Your data is kept.
> Back up first from **Settings → Save a backup** — everything lives only on your phone.

## What it does

| Area | Details |
|---|---|
| **Loans** | Amount, dates, status (Active / Due soon / Overdue / Closed / Defaulted), part payments, top-ups, due-date extensions, settle & return the device. Every payment shows exactly how it was split (late charges → interest → principal). |
| **Interest** | Picked automatically from the amount (default: below ₹1,000 → ₹1 per ₹100 per day; ₹1,000 and above → ₹10 per ₹100 per month). Override on any loan: per day, flat per day, per month or a fixed total, plus an optional daily late charge. |
| **People** | Name, phone, email, hostel/room, branch, year, section, roll no., guardian, photo, notes, message preferences. A trust label comes from repayment history. |
| **Device held** | Type, brand/model, IMEI/serial, condition, accessories, value, photos, where it's kept, "signed out / SIM removed" checklist, a warning when the loan is high against its value. |
| **Messages to borrowers** | After every change PawnBook writes the message — loan details, payment receipt, top-up, new due date, settlement — and opens WhatsApp, SMS or email with it filled in. **Automatic SMS** (optional) texts them by itself, with 10 seconds to stop each one, and can send due-date reminders 3 days before, on the day and every 3 days while overdue. Every message is logged on the loan with its delivery status. |
| **Reminders for you** | A daily notification at your chosen time with one-tap "Remind on WhatsApp" / "Send SMS". |
| **Ask PawnBook (AI)** | Instant answers (who's overdue, earnings, devices, top borrowers) work offline with no setup. For anything else, connect **Ollama** — free on your own computer, or Ollama Cloud (pay per use). PawnBook works out the dates and amounts itself, so answers are exact even with small models. |
| **Home** | What to collect today, interest earned this month and all time, an earnings chart, what needs attention and recent activity. |
| **Privacy & data** | No account, no server. App lock (fingerprint/face/screen lock). Backup & restore (`.zip` with photos), CSV export for Excel/Sheets. |
| **Looks** | Light and dark themes, Plus Jakarta Sans, tabular figures for money. |

## Ask PawnBook — setting up the AI

The AI is optional. Instant answers always work.

**Free: Ollama on a computer** (works while the phone and computer share Wi-Fi, or the computer is on the phone's hotspot)
1. Install [Ollama](https://ollama.com) on the laptop/desktop.
2. Download a model: `ollama pull qwen3:4b` (fast) or `ollama pull gemma4:12b` (smarter).
3. Let the phone reach it: on a Mac run `launchctl setenv OLLAMA_HOST 0.0.0.0:11434`; on Windows set the environment
   variable `OLLAMA_HOST=0.0.0.0:11434`. Restart Ollama.
4. In PawnBook: **Settings → AI assistant → Ollama on a computer**, type the computer's IP (e.g. `192.168.1.10`),
   tap **Connect**, pick the model, **Test it**, **Save**.

**Anywhere: Ollama Cloud** (pay per use — a fraction of a rupee per question)
1. Sign in at [ollama.com](https://ollama.com), create a key under **Settings → API keys** and add a little credit.
2. In PawnBook: **Settings → AI assistant → Ollama Cloud**, paste the key, keep `gpt-oss:120b` (or pick another), **Test it**, **Save**.

What the AI sees: names, hostel/branch, amounts, dates and device names — only when you ask. Never phone numbers,
emails, IMEI/serial numbers, roll numbers, guardian details or photos.

## How interest works

Simple interest on the *outstanding principal* (never compounding):

* **Per day:** `₹ per ₹100 per day`, or a flat `₹ per day`.
* **Per period:** `₹ per ₹100` every 30 days. By default part of a period counts as a full period (switch off for pro-rata).
* **Fixed:** an agreed amount of interest regardless of time.
* **Late charges** accrue per day after the (possibly extended) due date while money is outstanding.
* Payments clear late charges first, then interest, then principal. A top-up raises the principal from that day.

The logic is in [`InterestEngine.kt`](app/src/main/java/app/pawnbook/domain/InterestEngine.kt), covered by unit tests.

---

## For developers

Kotlin, Jetpack Compose (Material 3), Room, WorkManager, DataStore. Android 8.0+ (API 26). JDK 17, Android SDK 36.

Two build flavours:

| Flavour | Who it's for | Difference |
|---|---|---|
| `github` | The APK on this page | Can send SMS automatically (`SEND_SMS`). |
| `play` | A future Google Play listing | No `SEND_SMS` — Play restricts it. Messages always go through the user's own apps. |

```bash
./gradlew :app:testGithubDebugUnitTest   # tests
./gradlew :app:assembleGithubDebug       # debug APK (Settings has a "Load demo data" button)
./gradlew :app:assembleGithubRelease     # release APK (needs keystore.properties, see below)
./gradlew :app:assemblePlayRelease       # Play variant
```

### How the download link stays up to date

`.githooks/pre-push` runs `scripts/publish-apk.sh` whenever `main` is pushed. It runs the tests, builds the signed
`github` release APK and replaces `PawnBook.apk` on the **latest** release, so the link above always serves the code
you just pushed.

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

## Privacy

See [PRIVACY.md](PRIVACY.md).

## Disclaimer

Rules on interest and pledged items vary by state. This is a record-keeping tool, not legal advice. Keep dealings fair and respectful.

Plus Jakarta Sans is used under the [SIL Open Font License 1.1](app/src/main/assets/licenses/plus_jakarta_sans_OFL.txt).
