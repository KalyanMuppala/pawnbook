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
| **Loans** | Amount, dates, status (Active / Due soon / Overdue / Closed / Defaulted), part payments, top-ups, due-date extensions, settle & return the device. Tap the principal, interest, late charges or days so far to change them — e.g. knock some interest off as goodwill; every change is shown on the loan's history and can be undone. Every payment shows exactly how it was split (late charges → interest → principal). |
| **Interest** | Picked automatically from the amount (default: below ₹1,000 → ₹1 per ₹100 per day; ₹1,000 and above → ₹10 per ₹100 per month). Override on any loan: per day, flat per day, per month or a fixed total, plus an optional daily late charge. |
| **People** | Add from your contacts in one tap (Android's own picker, so no contacts permission), or type it in. Name, phone, email, hostel/room, branch, year, section, roll no., guardian, photo, notes, message preferences. A trust label comes from repayment history. |
| **Device held** | Type, brand/model, IMEI/serial, condition, accessories, value, photos, where it's kept, "signed out / SIM removed" checklist, a warning when the loan is high against its value. |
| **Messages to borrowers** | After every change PawnBook writes the message — loan details, payment receipt, top-up, new due date, settlement — and opens WhatsApp, SMS or email with it filled in — one tap and you send it. Every message is logged on the loan. (PawnBook never sends SMS by itself, so it needs no SMS permission and Play Protect doesn't block it.) |
| **Reminders for you** | Every day at your chosen time: "Ask Vijay for ₹6,600 · due tomorrow" for each loan that's overdue, due today or coming up (1–7 days ahead, your choice), with one-tap "Remind on WhatsApp" / "Send SMS". Runs on an alarm that survives restarts and updates. |
| **Ask PawnBook (AI)** | Instant answers (who's overdue, earnings, devices, top borrowers) work offline with no setup. For anything else, connect **Ollama** — free on your own computer, or Ollama Cloud (pay per use). PawnBook works out the dates and amounts itself, so answers are exact even with small models. |
| **Import old records** | Pick a spreadsheet (Excel/CSV), PDF, photo of a notebook, Word file, text, or a ZIP of any of these. PawnBook reads it on the phone (text recognition runs offline), lists the loans it found, flags what's missing (phone, due date…), and you fix or skip each one before importing. Messy notes go to the AI if it's set up. |
| **Rewards** | Confetti when a loan is paid back or closed, badges (first loan, ₹1,000 earned, 5 loans closed, on-time streaks…), a monthly collection ring. |
| **Home** | What to collect today, interest earned this month and all time, an earnings chart, what needs attention and recent activity. |
| **Privacy & data** | No account, no server. App lock (fingerprint/face/screen lock). Backup & restore (`.zip` with photos), CSV export for Excel/Sheets. |
| **Looks** | Violet theme in light and dark, springy animations, Plus Jakarta Sans, tabular figures for money. |
| **Updates** | Settings → Check for updates downloads and installs the newest version from this page (GitHub version). |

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
| `github` | The APK on this page | Updates itself from GitHub (`REQUEST_INSTALL_PACKAGES`). |
| `play` | A future Google Play listing | No self-update — Play handles updates. |

Neither flavour asks for SMS or contacts permissions.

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
