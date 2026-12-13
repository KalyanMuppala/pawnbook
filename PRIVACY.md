# PawnBook privacy policy

_Last updated: 13 December 2026_

PawnBook is a personal record-keeping app. It has no accounts, no servers of its own, no ads and no analytics.

## What PawnBook stores

Everything you enter — people, loans, payments, device details, photos, notes, settings and the log of messages
you've sent — is stored **only on your phone**, inside the app's private storage.

## When information leaves your phone

Only when you do one of these things:

| You… | What happens |
|---|---|
| Tap **WhatsApp, SMS or Email** to message a borrower | PawnBook opens that app with the message filled in. You send it; the message goes through that app. |
| **Ask** the AI a question (only if you set it up) | The question and a summary of your loans go to the Ollama server you chose — your own computer, or Ollama Cloud. The summary includes names, hostel/branch, amounts, dates and device names. It never includes phone numbers, emails, IMEI/serial numbers, roll numbers, guardian details or photos. Ollama states that it does not store or train on cloud prompts. |
| **Check for updates** (GitHub version) | PawnBook downloads the newest version from GitHub. Nothing about you or your loans is sent. |
| **Save a backup** or **export a spreadsheet** | A file is created and saved or shared wherever you choose. |
| Have **Android backup** turned on | Android may back up the app's data to your own Google account. The AI API key is excluded. |

## Permissions

* **Notifications** — due-date reminders.
* **Internet** — the optional AI assistant and checking for updates.
* **Run at startup** — sets the daily reminder again after the phone restarts.
* **Install apps** (GitHub version) — installing an update you chose to download.
* **Biometrics** — the optional app lock.
* Photos are taken through your phone's own camera app; PawnBook doesn't need the camera permission.
* **Pick from contacts** uses Android's contact picker: PawnBook sees only the one contact you choose and has no contacts permission.
* **Import old records** reads the files you pick on your phone, including text recognition in PDFs and photos. Nothing is uploaded, unless the AI is set up and the file is messy notes, in which case the text goes to your chosen Ollama server as described above.

## Your control

Delete any person or loan at any time, or clear everything with **Settings → Restore from a backup** or by
uninstalling the app. Questions: open an issue at <https://github.com/KalyanMuppala/pawnbook/issues>.
