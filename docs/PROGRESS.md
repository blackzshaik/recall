# Recall — AI-Agent Build Progress Tracker

> Updated by Engineering Manager after each verified milestone.

| Milestone | Scope | Owner Agent | Status | Verification |
|---|---|---|---|---|
| **M0: Setup & Skills** | Official Firebase + Android skills installed, `AGENTS.md`, `CONTRACTS.md`, agent definitions | Engineering Manager | **DONE** | 8 skills in `.agents/skills/` |
| **M1: App Scaffold & Core** | Gradle + Compose M3 + `RecallDatabase` (Room + FTS4) + `FirebaseHybridAiEngine` + `RecallContainer` + 3-tab shell | `android-core-eng` | **DONE** | `:app:assembleDebug` PASSED (40s) |
| **M2: Indexing Pipeline** | `MediaStoreScanner` (30d), `OcrExtractor` (ML Kit), `PhotoIndexingWorker`, `MediaObserverCoordinator` | `android-core-eng` | **DONE** | `:app:assembleDebug` PASSED |
| **M3: Recall Tab** | Instant FTS4 search, category chips, conversational Q&A, Photo Detail + OCR/Metadata sheet | `android-ui-eng` | **DONE** | `:app:assembleDebug` PASSED |
| **M4: Snap & Try-On Tab** | CameraX + Gallery picker, Garment Match side-by-side comparison, Cloud Virtual Try-On flow | `android-ui-eng` | **DONE** | `:app:assembleDebug` PASSED |
| **M5: Vault & Cleanup Tab** | Indexed gallery, Stale Screenshots cleanup (>30d / demo toggle), "Me" photo picker, Hybrid Telemetry card | `android-ui-eng` | **DONE** | `:app:assembleDebug` PASSED |
| **M6: QA, Tests & Emulator E2E** | Unit tests (mocked hybrid/fallback/offline), `Pixel_9_Pro` emulator install + demo image push + E2E check | `android-qa-eng` | **DONE** | `:app:testDebugUnitTest :app:assembleDebug` PASSED (17/17 tests, 0 warnings) |
| **M7: Submission Polish** | Blaze/Try-On live check (Nov 29), README + architecture diagram, LICENSE, ≤3 min demo video | EM + User | PENDING | Devpost ready by Nov 30 |
