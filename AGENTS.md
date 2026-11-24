# Recall — Agent Engineering Constitution

> **Blinders on.** Build **Recall** (`com.recall.app`) for **#BuildHybridAI 2026** (Best Android App). Wrap by **Nov 30, 2026**. Zero scope creep.

## 1. Product Scope (Strict — Only These 4 Pillars)
1. **Smart Local Indexer**: First launch scans last 30 days of Camera + Screenshots (`MediaStore`), then listens for new images (`ContentObserver` + `WorkManager`). Pipeline: **ML Kit OCR (100% local)** → **Firebase AI Logic (`PREFER_ON_DEVICE`)** structured metadata → **Room + FTS4**.
2. **Recall Tab (Search & Q&A)**: Instant local FTS4 search + conversational Q&A over prescriptions, order confirmations, price-tracking screenshots, and receipts, showing real `InferenceSource` badge.
3. **Snap Tab (Shopping Match + Virtual Try-On)**: CameraX capture (or gallery picker on emulator) → `PREFER_ON_DEVICE` garment attribute extraction → local wardrobe match with side-by-side comparison → **"Try it on me"** button escalates to Cloud (`ONLY_IN_CLOUD` / `gemini-nano-banana-2.1`, `ResponseModality.IMAGE`) with saved "Me" photo + snapped garment.
4. **Vault Tab**: Indexed photo library by category, **Stale Screenshots Cleanup** (old order/product screenshots >30d or demo threshold), "Me" reference photo picker, and **Hybrid AI Status / Telemetry** card.

## 2. Exact Stack & Versions (2026)
- **Package:** `com.recall.app` | **Min/Compile/Target SDK:** `26 / 36 / 36`
- **UI:** Kotlin, Jetpack Compose, Material 3, Edge-to-Edge, Navigation Compose (3 tabs: Recall, Snap, Vault), Coil.
- **DI:** Manual constructor DI in `di/RecallContainer.kt` (NO Hilt/Dagger — fast builds, zero KSP/JDK25 friction).
- **DB:** Room (KSP) + FTS4 (`RecallDatabase`).
- **OCR:** `com.google.mlkit:text-recognition` (on-device, offline).
- **Firebase AI Logic (Hybrid SDK):**
  - `platform("com.google.firebase:firebase-bom:35.2.0")`
  - `com.google.firebase:firebase-ai`
  - `com.google.firebase:firebase-ai-ondevice:16.0.0-beta08`
  - `com.google.firebase:firebase-appcheck-playintegrity` + `firebase-appcheck-debug` (debug builds)
  - Backend: `Firebase.ai(backend = GenerativeBackend.googleAI(), useLimitedUseAppCheckTokens = true)`
  - **Models (NEVER use Gemini 1.x or 2.x!):**
    - Hybrid text/multimodal fallback: `gemini-3.5-flash-lite` with `OnDeviceConfig(mode = InferenceMode.PREFER_ON_DEVICE)`
    - Cloud Virtual Try-On image gen: `gemini-nano-banana-2.1` with `ResponseModality.IMAGE` (handle Spark-tier billing/quota errors gracefully).

## 3. Workspace Skills (Load Only When Relevant)
Located in `.agents/skills/`:
- `firebase-ai-logic-basics`, `firebase-basics`
- `camerax`, `ml-kit-genai-prompt-api`, `jetpack-compose-performance`, `edge-to-edge`, `android-permissions-security`, `testing-setup`

## 4. Token & Context Hygiene Rules (Mandatory for All Agents)
1. **Read `docs/CONTRACTS.md` first** — never guess interface signatures or drift from shared models.
2. **Edit only files inside your assigned package slice** — never rewrite unrelated files.
3. **Batch reads, edits, and shell checks** — verify with targeted Gradle commands (`./gradlew :app:compileDebugKotlin` or `./gradlew :app:testDebugUnitTest`).
4. **Never hardcode secrets or App Check debug tokens** — read `APP_CHECK_DEBUG_TOKEN` from gitignored `local.properties`.
5. **Report back concisely**: list files created/modified, exact verification command + result, and any blocker.
