# MAS BillCraft GST

**MAS BillCraft GST** is a GST tax invoice and billing suite available as both a **native Android app** (Kotlin + Jetpack Compose + Material 3) and a **Next.js companion web application** (`web/`). Both share a calm **Matte Charcoal Ink & Warm Paper** interface and preserve the exact **Classic Bordered A4 GST** invoice layout as the default template.

---

## Key Features

- **Automatic Tax & Currency Engine:** Defaults to INR (`₹`) with split **CGST (9%) + SGST (9%)**, plus customizable regional tax presets (IGST, UAE VAT, UK VAT, Zero-Rated Export) and multi-currency support (`INR`, `USD`, `EUR`, `GBP`, `AED`, `CAD`, `AUD`, `SGD`).
- **Formatted Totals & Amount in Words:** Automatic Indian numbering (`Lakhs` / `Crores`) and International numbering (`Thousands` / `Millions`) converted to words on every invoice.
- **3 Selectable A4 Invoice PDF Templates:**
  1. **Classic Bordered GST (Default):** Exact bordered A4 tax invoice layout with watermark, terms, and signatory block.
  2. **Modern Clean Ledger:** Matte charcoal header band with two-column billing block and warm-paper tax summary.
  3. **Minimal Executive:** Spacious editorial layout with crisp hairline rules.
- **Flexible Sign-In Modes (Android):**
  - **Google Sign-In:** Multi-device cloud sync via Firebase Firestore with offline persistence.
  - **Local User ID & Password:** Offline on-device workspace secured with salted PBKDF2-HMAC-SHA256 hashing and lockout protection.
  - **Guest Mode:** Start immediately without an account (up to 5 invoices, 3 customers, offline-only).
- **Business Management:** Saved client directory with GSTIN/PAN validation, searchable invoice history, Paid/Pending status tracking, monthly revenue charts, recurring billing reminders (Android `WorkManager`), and JSON/CSV backup export (Web).

---

## Repository Structure

```text
├── app/                              # Native Android app (Kotlin, Jetpack Compose, Material 3)
├── web/                              # Next.js 15 companion web app (App Router, Tailwind CSS)
│   └── public/downloads/             # Bundled Android APK for web download button
│       └── mas-billcraft-gst.apk
├── website/                          # Standalone static Android APK download page
│   ├── index.html
│   └── MAS-BillCraft-GST.apk
├── firestore.rules                   # Per-user isolated Firebase Firestore security rules
└── build.gradle.kts                  # Root Gradle build configuration
```

---

## Download & Install on Android Phone

1. Open **`website/MAS-BillCraft-GST.apk`** (or **`web/public/downloads/mas-billcraft-gst.apk`**) in GitHub on your Android phone and tap **Download raw file**, or download it from your deployed website's **Android App** tab.
2. Open the downloaded `.apk` file from your phone's **Files / Downloads** app.
3. If prompted by Android, enable **Install unknown apps** for your browser or Files app, then tap **Install**.

> **Note on Google Play Protect:** Because this APK is sideloaded outside the Google Play Store, Android may display its standard *"Unrecognized app/developer"* notice until a release bundle is signed and published on Google Play Console.

---

## Run & Deploy the Next.js Web App (`web/`)

### Run Locally
```bash
cd web
npm install
npm run dev
```
Open [http://localhost:3000](http://localhost:3000). All web invoices, clients, and business settings stay privately in your browser (`localStorage`) with 1-click JSON backup and CSV export.

### Deploy on Render / Railway / Vercel
Use these settings when connecting this GitHub repository:

- **Root Directory:** `web`
- **Runtime:** `Node`
- **Build Command:** `npm install && npm run build`
- **Start Command:** `npm run start`

No environment variables or database API keys are required for the web app.

---

## Build & Test the Android App

Requires **JDK 17+** and the Android SDK (`ANDROID_SDK_ROOT` configured):

```bash
# Compile debug APK
./gradlew :app:assembleDebug

# Run domain & auth unit tests
./gradlew :app:testDebugUnitTest
```

---

## Security & Privacy Highlights

- **Zero Payments or Trackers:** No payment gateways, billing SDKs, ads, or third-party trackers.
- **Minimal Permissions:** Requests only `INTERNET`, `ACCESS_NETWORK_STATE`, and optional runtime `POST_NOTIFICATIONS` for recurring bill alerts. No Camera, Contacts, SMS, Location, Microphone, or broad storage permissions.
- **Strict Transport & Storage Hygiene:** Enforces HTTPS-only traffic (`usesCleartextTraffic="false"`), scopes shared PDFs to private `FileProvider` directories, excludes local auth hashes from Android backups, and enforces default-deny per-user `firestore.rules` for cloud sync.
