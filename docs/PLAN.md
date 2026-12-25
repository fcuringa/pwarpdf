# PwarPdf — Project Plan & Decision Log

> **Last updated:** 2026-12-25
> **Status:** Implemented; see [ARCHITECTURE.md](ARCHITECTURE.md) for the current code
> **Repo:** [github.com/fcuringa/PwarPdf](https://github.com/fcuringa/PwarPdf)
> **Active library proposal:** [PwarDocKit Implementation Plan](DOCUMENT_KIT_PLAN.md), a separate `:document-kit` module. Proposed; implementation has not started.

This document captures the original product and technology decisions. Library proposals, scaffold inventory, and unchecked next steps below are historical when they differ from `ARCHITECTURE.md`; the current implementation uses PDFBox/PDFKit, ML Kit/Vision/Tesseract, native platform services, and the CI workflow described there.

---

## 1. Project Vision

**PwarPdf** is a private, local-first, open-source PDF utility for iOS and Android.

**Tagline:** Your documents. Your device. Nobody else.

### Positioning

- **NOT** an AI-powered PDF analysis tool (ChatGPT/Claude own that space)
- **IS** a mechanical PDF utility: merge, split, compress, convert, scan, sign, protect, redact, organize
- **Differentiator:** Privacy-first, on-device only, open source, no accounts, no cloud, no tracking
- **Target user:** Privacy-conscious users who refuse to upload sensitive documents to cloud services

### Why This Exists (Market Research Summary)

- Utility apps are a $100B+ market with 60%+ daily usage and low churn
- AI is eating the "intelligence layer" (summarize, analyze, Q&A) but **cannot** do mechanical file operations
- iOS has very few good open-source PDF tools (Android is well-served via F-Droid)
- Commercial apps (Adobe Scan, CamScanner, iLovePDF) are ad-riddled, subscription-trapped, or have trust issues (CamScanner 2019 malware incident)
- No open-source "swiss army knife" exists that combines scan + merge + split + compress + convert + sign + protect in one polished app
- CamScanner trust deficit: 2019 malware in ad SDK, reviews still reference it in 2026
- Microsoft Lens was discontinued March 2026, leaving a gap

### What AI Can't Replace (Our Moat)

| Task | Why AI Can't Do It |
|------|---------------|
| Merge/split/reorder pages | File operation, not intelligence |
| Compress PDF | Binary optimization |
| Scan physical documents | Requires camera + computer vision |
| Fill forms / sign | Precision operation, no hallucination allowed |
| Encrypt / password | Cryptographic operation |
| Redact | Permanent content removal |
| Work offline | No internet needed |
| Process locally | Files never leave device |

---

## 2. Technology Stack Decisions

### 2.1 Framework: Compose Multiplatform (DECIDED)

**Chosen over Flutter and React Native.**

| Factor | Decision |
|--------|----------|
| Framework | Compose Multiplatform 1.8+ (iOS stable since May 2025) |
| Language | Kotlin 2.1+ |
| iOS rendering | Skia → Metal (via Skiko), NOT UIKit |
| Android rendering | Native Jetpack Compose |
| Code sharing | ~80% shared UI + logic, ~20% native interop |

**Why CMP over Flutter:**
- Kotlin is better suited for document processing logic (coroutines, null safety, sealed classes)
- Can drop to native (UIKitView/SwiftUI) when needed via expect/actual
- Google officially supports KMP for shared logic
- No JS bridge, compiles to native on iOS via Kotlin/Native

**Why CMP over React Native:**
- RN renders native components but struggles with complex custom UI
- CMP gives pixel control when needed, native interop when needed
- Kotlin type system is stronger for complex document operations

**Known trade-offs (accepted):**
- ~9-25 MB app size overhead on iOS (Skia runtime bundled)
- Default look is Material Design, needs Cupertino library for iOS feel
- Scroll physics and text selection slightly off from native iOS
- Smaller ecosystem than Flutter/RN

### 2.2 Key Libraries (DECIDED)

| Need | Library | Source |
|------|---------|--------|
| iOS adaptive UI | compose-cupertino + cupertino-adaptive | github.com/alexzhirkevich/compose-cupertino |
| PDF rendering | pdfmp (wraps libpdfium) | github.com/dshatz/pdfmp |
| PDF viewing (native) | kmp-pdf-viewer (PDFKit/PdfRenderer) | github.com/AmrElmekawy/kmp-pdf-viewer |
| Document scanning | EasyDocumentScan | github.com/kalinjul/EasyDocumentScan |
| Navigation | Jetpack Navigation Compose | Standard |
| Async | kotlinx-coroutines | Standard |
| Date/time | kotlinx-datetime | Standard |

### 2.3 Native Interop Strategy (DECIDED)

Use `UIKitView` (iOS) and native Android views for performance-critical components:

| Component | Approach | Reason |
|-----------|----------|--------|
| PDF rendering | UIKitView (PDFKit) / PdfRenderer | GPU-intensive, native is faster |
| Camera / scanning | UIKitView (VNDocumentCameraViewController) / MLKit | Apple Vision framework, best edge detection |
| Text input / search | UIKitView (UITextField) / Compose TextField | Avoids IME edge cases on iOS |
| Share sheet | Native UIActivityViewController / Intent | Users expect native share |
| Everything else | Shared Compose + Cupertino adaptive | Maximum code sharing |

### 2.4 Licensing: Apache 2.0 (DECIDED)

**NOT GPL.** Apple App Store ToS conflicts with GPL (imposes additional restrictions on redistribution). Apache 2.0 is:
- App Store compatible
- Includes patent grant
- Preserves brand/trademark (harder for bad actors to clone and resell)
- Permissive enough for commercial use

---

## 3. UX Design Decisions

Full UX spec: see `docs/UX-DESIGN.md` (to be added) or the canvas `pdf-utility-ux`.

### 3.1 Design Principles (DECIDED)

1. **Privacy by default** — No accounts, no cloud, no tracking. Every screen reinforces "your files stay on your device."
2. **Speed over elegance** — Users want to merge/split/sign and leave. Minimize taps.
3. **Platform-native feel** — Cupertino on iOS, Material 3 on Android.
4. **Progressive disclosure** — Simple actions front and center. Advanced options one tap away.
5. **Trust through transparency** — Open source badge visible. Privacy info accessible from every screen.

### 3.2 Information Architecture (DECIDED)

```
PwarPdf
├── Home (File Library)
│   ├── Recent files (horizontal scroll)
│   ├── All documents (list/grid toggle)
│   └── Search
├── Scan (Camera)
│   ├── Document capture with auto edge detection
│   ├── Multi-page batch mode
│   └── Enhance filters (Auto, B&W, Color, Grayscale)
├── Tools (8 utilities in 2-column grid)
│   ├── Merge, Split, Compress, Convert
│   ├── Sign & Fill, Protect, Redact, Organize
└── Settings
    ├── Privacy Center (local-only badges, no analytics)
    ├── Appearance (theme, accent color)
    ├── Storage & Cache
    └── About / Open Source / Export
```

### 3.3 Screen Inventory (20 screens, DECIDED)

| # | Screen | Shared/Native |
|---|--------|--------------|
| 1-3 | Onboarding (3 screens) | Shared Compose |
| 4 | Home / File Library | Shared Compose |
| 5 | Scan / Camera | Native interop |
| 6 | Scan Review | Shared Compose |
| 7 | PDF Viewer | Native interop (rendering) + Shared (toolbar) |
| 8 | Tools Grid | Shared Compose |
| 9-16 | Tool flows (Merge, Split, etc.) | Shared Compose + native processing |
| 17 | Search | Native text field + shared results |
| 18 | Settings | Shared Compose |
| 19 | Privacy Center | Shared Compose |
| 20 | About / Open Source | Shared Compose |

### 3.4 Design System (DECIDED)

**iOS (Cupertino):** Primary `#007AFF`, Background `#F2F2F7`, Privacy Green `#30B35A`
**Android (Material 3):** Primary `#6750A4`, Background `#FEF7FF`, Privacy Green `#2E7D32`

Typography: SF Pro (iOS) / Roboto (Android), system defaults.
Spacing: 4/8/16/24/32dp scale. Radius: 8/12/16dp.

### 3.5 Monetization (DECIDED)

**Freemium with one-time purchase (NOT subscription):**

| Feature | Free | Pro ($9.99 one-time) |
|---------|------|----------------------|
| Scan & import | ✓ | ✓ |
| Merge / Split | ✓ | ✓ |
| Compress | ✓ | ✓ |
| Convert | 3/day | Unlimited |
| Batch operations | ✗ | ✓ |
| Custom themes | ✗ | ✓ |
| Priority support | ✗ | ✓ |

**Paywall principle:** Never interrupt mid-task. Show upgrade prompt AFTER task completion as a "tip", not a blocker.

---

## 4. Development Environment

### 4.1 No Mac Available (CONSTRAINT)

Developer does not own a Mac. iOS development workflow:

| Task | Solution |
|------|----------|
| Write shared Kotlin code | Local machine (Windows/Linux) — compiles locally |
| UI iteration | Compose Desktop target (runs natively on dev machine) |
| iOS builds | GitHub Actions macOS runner (free for public repos) or Codemagic (500 free min/mo) |
| iOS testing | TestFlight via CI build, or cloud simulator (VibeView, Expo EAS) |
| App Store submission | CI service with App Store Connect API key |

**Key insight:** Kotlin compiles iOS-targeted code on Windows/Linux. Only final binary linking + UI rendering need macOS.

### 4.2 CI/CD Plan (DECIDED)

- **GitHub Actions** with macOS runner for iOS builds
- **App Store Connect API key** for automated TestFlight uploads
- Compose Desktop target for fast local UI iteration
- Physical iPhone via TestFlight for real-device testing

---

## 5. Original Scaffold State (Historical)

### 5.1 What Exists (Pushed to Repo)

```
PwarPdf/
├── README.md                     # Project documentation
├── LICENSE                       # Apache 2.0
├── .gitignore
├── build.gradle.kts              # Root build config
├── settings.gradle.kts
├── gradle.properties
├── gradle/
│   └── libs.versions.toml        # Version catalog
└── composeApp/
    ├── build.gradle.kts          # KMP module config
    └── src/
        ├── commonMain/kotlin/app/privatepdf/
        │   ├── App.kt            # ✅ Entry point
        │   ├── theme/
        │   │   ├── Color.kt      # ✅ Cupertino + Material 3 tokens
        │   │   └── Theme.kt      # ✅ Basic theme (Cupertino TODO)
        │   ├── data/
        │   │   ├── PdfRepository.kt   # ✅ Interface defined
        │   │   └── model/
        │   │       └── PdfDocument.kt  # ✅ Data models
        │   ├── ui/
        │   │   ├── home/
        │   │   │   └── HomeScreen.kt   # ✅ Complete
        │   │   └── tools/
        │   │       └── ToolsScreen.kt  # ✅ Complete
        │   └── navigation/
        │       └── NavGraph.kt        # ✅ Wired up
        ├── androidMain/
        │   ├── AndroidManifest.xml     # ✅ No network permission
        │   └── kotlin/.../MainActivity.kt  # ✅
        ├── iosMain/
        │   └── kotlin/.../MainViewController.kt  # ✅
        └── desktopMain/
            └── kotlin/.../Main.kt     # ✅
```

### 5.2 What's Missing (Next Steps)

- [ ] **PdfViewerScreen** — PDF rendering + annotation toolbar
- [ ] **ScanScreen** — Camera + edge detection (native interop)
- [ ] **PdfRepository implementations** — Android (File I/O + PdfRenderer) and iOS (File I/O + PDFKit)
- [ ] **Tool flow screens** — Merge, Split, Compress, Convert, Sign, Protect, Redact, Organize
- [ ] **SettingsScreen** — Privacy center, appearance, storage
- [ ] **Cupertino adaptive theme** — Swap Material 3 for Cupertino on iOS
- [ ] **Onboarding screens** — 3-screen first-launch flow
- [ ] **Search functionality** — Full-text search with on-device OCR
- [ ] **iOS Xcode project** — Generate iosApp/ directory
- [ ] **CI/CD workflow** — GitHub Actions for iOS builds

---

## 6. Architecture Decisions Record (ADR)

### ADR-001: Use Compose Multiplatform over Flutter/RN
**Date:** 2026-12-24
**Status:** Accepted
**Context:** Need cross-platform PDF utility for iOS + Android.
**Decision:** Compose Multiplatform with Kotlin.
**Consequences:** Smaller ecosystem, ~9MB iOS overhead, but better fit for document processing logic and native interop.

### ADR-002: Apache 2.0 License over GPL
**Date:** 2026-12-24
**Status:** Accepted
**Context:** Need open-source license compatible with App Store.
**Decision:** Apache 2.0.
**Consequences:** GPL conflicts with App Store ToS. Apache 2.0 allows commercial use, includes patent grant, preserves brand.

### ADR-003: Local-First, No Network Permission
**Date:** 2026-12-24
**Status:** Accepted
**Context:** Privacy is the core differentiator.
**Decision:** App requests zero network permissions. All processing on-device.
**Consequences:** Cannot offer cloud sync, cloud backup, or AI features. Must implement all PDF operations locally. This is a feature, not a bug.

### ADR-004: Native Interop for Performance-Critical Components
**Date:** 2026-12-24
**Status:** Accepted
**Context:** Skia rendering on iOS has performance gaps for PDF rendering, camera, text input.
**Decision:** Use UIKitView (iOS) and native views (Android) for PDF rendering, camera, text input, share sheet. Shared Compose for everything else.
**Consequences:** ~20% platform-specific code. GPU context switches at interop boundaries. But native performance where it matters.

### ADR-005: Freemium with One-Time Purchase
**Date:** 2026-12-24
**Status:** Accepted
**Context:** Need monetization that aligns with privacy/trust positioning.
**Decision:** Free core features, $9.99 one-time Pro upgrade. No subscriptions.
**Consequences:** Lower lifetime revenue per user vs subscription, but aligns with "no BS" positioning. One-time purchase resonates with privacy-conscious users tired of subscription fatigue.

### ADR-006: No AI Features
**Date:** 2026-12-24
**Status:** Accepted
**Context:** ChatGPT/Claude dominate AI-powered PDF analysis.
**Decision:** Do NOT build AI features. Focus on mechanical PDF operations AI can't do.
**Consequences:** Smaller total addressable market, but defensible niche. AI cannot merge, split, compress, scan, sign, or encrypt files.


### ADR-007: Develop Document-Centric Native Components as a Separate Module
**Date:** 2026-12-25
**Status:** Accepted for phased implementation; implementation has not started
**Context:** PwarPdf already contains reusable iOS document picking, export, sharing, and scanning code. Native PDF viewing and text input would benefit from the same reusable, standalone-ready approach. A generic UIKit wrapper would create excessive scope and maintenance.
**Decision:** Develop a document-centric library as the separate :document-kit Gradle module in this repository. Start iOS-only and consume it from iosMain. Extract existing document flows first, then add a read-only PDFKit viewer and native text input. Add Android and Desktop targets only with real implementations. Follow [DOCUMENT_KIT_PLAN.md](DOCUMENT_KIT_PLAN.md) for scope, APIs, integration, verification, and release gates.
**Consequences:** The app gains a one-way dependency on a reusable module and must maintain its CI and public API. The module must not depend on app code. Standalone publication and Maven Central credentials require separate approval. The initial work does not change the app's PDF engine, OCR, billing, or storage architecture.

---

## 7. Original Next Steps (Historical)

When resuming development, follow this order:

1. **PdfRepository implementations** — Without these, nothing works. Start with Android (easier to test on dev machine), then iOS.
2. **PdfViewerScreen** — Core experience. Use pdfmp or native PDFKit/PdfRenderer via interop.
3. **Cupertino adaptive theme** — Make iOS feel native. Use compose-cupertino's AdaptiveTheme.
4. **ScanScreen** — Camera + edge detection. Use EasyDocumentScan or build with UIKitView/MLKit.
5. **Tool flow screens** — Merge, Split, Compress first (simplest), then Sign, Protect, Redact.
6. **CI/CD** — Set up GitHub Actions for iOS builds so you can test on your iPhone via TestFlight.

---

## 8. Key Links

| Resource | URL |
|----------|-----|
| Repository | https://github.com/fcuringa/PwarPdf |
| PwarDocKit implementation plan | [docs/DOCUMENT_KIT_PLAN.md](DOCUMENT_KIT_PLAN.md) |
| Compose Multiplatform | https://www.jetbrains.com/lp/compose-multiplatform/ |
| compose-cupertino | https://github.com/alexzhirkevich/compose-cupertino |
| pdfmp | https://github.com/dshatz/pdfmp |
| EasyDocumentScan | https://github.com/kalinjul/EasyDocumentScan |
| CMP iOS/SwiftUI interop docs | https://kotlinlang.org/docs/multiplatform/compose-swiftui-integration.html |
| Calf (adaptive look & feel) | https://mohamedrejeb.github.io/Calf/ |
