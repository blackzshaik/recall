# Recall — Private On-Device Visual Memory Assistant

> Built for **#BuildHybridAI 2026** (Firebase Hybrid AI Hackathon — Best Android App Track).

**Recall** turns a chaotic Android camera roll and screenshot folder into a private, searchable visual memory powered by **Firebase AI Logic (Hybrid Inference SDK)** and **on-device ML Kit OCR**—running locally on **Gemini Nano** whenever available, seamlessly falling back to **Cloud Gemini**, and escalating to **Cloud Studio** only for heavy multi-image Virtual Try-On.

---

## App Showcase

| Recall Home & Voice Search | Full-Screen Zoom & Adaptive Blur Banner | Library & Tidy Old Screenshots | Hybrid AI Telemetry (⚙️ Sheet) |
| :---: | :---: | :---: | :---: |
| ![Recall Home](assets/screenshots/01_recall_home.png) | ![Photo Viewer](assets/screenshots/02_photo_viewer.png) | ![Library & Cleanup](assets/screenshots/03_library_cleanup.png) | ![Hybrid AI Engine](assets/screenshots/04_hybrid_engine.png) |

---

## Core Capabilities

| Pillar | What It Does | Hybrid AI Routing |
|---|---|---|
| **1. Smart Local Indexer** | Scans the last 30 days of Camera + Screenshots on first launch and listens for new images (`ContentObserver` + `WorkManager`). Extracts text locally via **ML Kit OCR**, then structures metadata via Firebase AI Logic into **Room + FTS4**. | `PREFER_ON_DEVICE` (Gemini Nano → `gemini-3.5-flash-lite`) |
| **2. Recall (Search & Q&A)** | Sub-10ms local FTS4 search + conversational Q&A over medical prescriptions, order confirmations, price-tracking screenshots, and receipts—showing transparent `InferenceSource` badges. | `PREFER_ON_DEVICE` (Gemini Nano → `gemini-3.5-flash-lite`) |
| **3. Snap & Match + Virtual Try-On** | Snap a garment in a store (or pick from gallery on emulator) → extract garment attributes → compare side-by-side against your indexed wardrobe → tap **"Try it on me"** to generate a try-on preview with your saved "Me" photo. | Match: `PREFER_ON_DEVICE` · Try-On: `ONLY_IN_CLOUD` (`gemini-nano-banana-2.1`, `ResponseModality.IMAGE`) |
| **4. Vault & Stale Cleanup** | Browse indexed memories by category, clean up stale order/price screenshots (`>30d` / `>7d` / Demo mode), manage your Try-On reference photo, and inspect live **Hybrid AI Telemetry**. | On-Device + Cloud Telemetry |

---

## Hybrid Architecture

```mermaid
flowchart LR
    A["MediaStore (30d + Live Observer)"] --> B["ML Kit OCR (100% Local)"]
    B --> C["Firebase AI Logic (PREFER_ON_DEVICE)"]
    C -->|"Pixel / AICore"| D["Gemini Nano (On-Device)"]
    C -->|"Emulator / Fallback"| E["gemini-3.5-flash-lite (Cloud)"]
    D --> F["Room + FTS4 Local Index"]
    E --> F
    F --> G["Recall Search & Q&A"]
    F --> H["Snap & Wardrobe Match"]
    H -->|"Try it on me"| I["Firebase AI Logic (ONLY_IN_CLOUD · gemini-nano-banana-2.1)"]
```

---

## Setup & Build

### Prerequisites
- Android Studio (JDK 21/25 JBR) & Android SDK 36
- Firebase project with **Firebase AI Logic (Gemini Developer API)** provisioned:
  ```bash
  npx -y firebase-tools@latest init ailogic
  ```

### Steps
1. Register Android app `com.recall.app` in Firebase Console and place `google-services.json` in `app/google-services.json`. *(Debug builds also compile without `google-services.json` in local-OCR fallback mode.)*
2. *(Optional for App Check on Emulator)* Add your Firebase App Check debug token to gitignored `local.properties`:
   ```properties
   APP_CHECK_DEBUG_TOKEN=<your-debug-token>
   ```
3. Build & test:
   ```bash
   ./gradlew :app:assembleDebug :app:testDebugUnitTest
   ```
4. *(Optional Emulator Demo Data)* Seed 20 rich demo images (6 photorealistic AI photos, 6 CC-licensed stock photos, and 8 mobile screenshots with 2 backdated 14 days for Stale Cleanup) onto a running emulator:
   ```powershell
   .\scripts\seed_emulator_demo.ps1 -CleanOld
   ```

---

## How to Verify Hybrid AI (For Judges)

- **On a Gemini Nano Device (Pixel 9 / 10):** Open Recall → grant photo access → tap ⚙️ in the top-right to see **Gemini Nano: Active 🔒** (or auto-downloading if `DOWNLOADABLE`). Toggle **Airplane Mode ON** and ask *"What is my Amoxicillin dosage?"* — answered privately on-device with latency badge (`🔒 Private · ~350ms`).
- **On an Android Emulator / Non-Nano Device:** The exact same `InferenceMode.PREFER_ON_DEVICE` code automatically falls back to **`gemini-3.5-flash-lite`** via Firebase AI Logic with App Check limited-use replay protection (`☁️ Cloud`). Even in **Airplane Mode**, local ML Kit OCR + Room FTS4 keeps search & offline answers working (`✈️ Offline · Local search & OCR active`).
- **Intentional Cloud Escalation (Virtual Try-On):** Tap the Camera button beside the Ask bar → snap or pick `store_olive_top.jpg` → inspect the local side-by-side closet match → tap **"Try it on me ✨"** to escalate explicitly via `InferenceMode.ONLY_IN_CLOUD` (`gemini-nano-banana-2.1`, `ResponseModality.IMAGE`) with Save & Share actions.

---

## License
MIT — see [LICENSE](LICENSE).
