# PwarPdf implementation architecture

**Last updated:** 2026-12-25
**Status:** Full local-first feature implementation with Desktop, Android, and iOS CI

This document describes the current code. `PLAN.md` is the original product and technology decision log; proposed libraries and unchecked next steps there are historical when they differ from this document.

## 1. Shared application

`composeApp/src/commonMain` contains the adaptive Compose UI, navigation graph, models, local repositories, settings, storage management, page-range parsing, and DOCX writer.

- `App.kt` and `navigation/NavGraph.kt` wire onboarding, library, scan review, viewer, search, folders, all eight tool flows, settings, privacy, and about screens.
- `LocalPdfRepository.kt` stores document bytes and JSON metadata under the platform application directory. Metadata updates use temporary files and atomic moves.
- `LocalSettingsRepository.kt` persists appearance, onboarding, Pro state, and the three-conversion daily counter.
- `StorageManager.kt` recursively measures and clears only the cache directory.
- `WordDocumentWriter.kt` creates a valid stored ZIP containing the minimal Office Open XML parts needed for a DOCX document. Text is XML-escaped and output page order determines page breaks.
- Platform services use `expect`/`actual` for file picking, scanning, export/share, external links, purchases, image decoding, paths, and engine creation.

## 2. PDF processing

`PdfEngine.kt` defines the shared suspend contract for inspection, merge, split, organize/delete, compression, encryption, redaction, signing/form filling, conversion, image import, text extraction/OCR, form discovery, and rendering.

| Capability | Desktop | Android | iOS |
| --- | --- | --- | --- |
| Structural PDF operations | PDFBox 2.0.35 | PDFBox-Android 2.0.27 | PDFKit |
| Rendering | `PDFRenderer` to `BufferedImage` | `PDFRenderer` to `Bitmap` | `PDFPage.thumbnailOfSize` to `UIImage` |
| Encryption | PDFBox `StandardProtectionPolicy`, 128-bit | PDFBox-Android standard security | PDFKit write options with user/owner passwords |
| Redaction | Render and replace affected pages | Render and replace affected pages | Render and replace affected pages |
| Word conversion | Shared OOXML writer | Shared OOXML writer | Shared OOXML writer |

Unaffected pages can retain their original PDF structure. A page with redactions is rasterized and replaced, permanently removing covered text and vector content. Compression also rasterizes pages to control image resolution and JPEG quality.

## 3. OCR and scanning

Text extraction first reads embedded page text. OCR is a fallback for pages whose embedded text is blank.

- **Desktop:** `DesktopOcr.kt` uses JavaCPP Tesseract 5.5.3 natives and an unmodified English `eng.traineddata` resource. The model is copied from app resources into the local cache on demand and is extracted again if the cache is cleared. Raw grayscale page buffers are passed directly to Tesseract; no external process or network service is used.
- **Android:** ML Kit text recognition recognizes rendered pages when PDFBox text extraction is blank. The document scanner uses Google's on-device ML Kit document-scanner activity.
- **iOS:** Vision `VNRecognizeTextRequest` recognizes rendered pages when PDFKit text extraction is blank. VisionKit `VNDocumentCameraViewController` provides camera scanning.

Desktop has no live camera integration; its scan action imports existing images. Desktop's bundled OCR model currently supports English.

## 4. Platform integration

### Android

- Storage access uses the Storage Access Framework for imports and exports.
- Sharing uses `FileProvider` with read-only URI grants.
- The manifest includes camera permission, removes dependency-contributed Internet/network-state permissions during merging, and disables backup and cleartext traffic. CI dumps the final APK permissions to prevent regressions.
- `PrivatePdfApplication` initializes PDFBox-Android resources.
- Play Billing acknowledges purchases and supports restore.

### iOS

- `MainViewController.kt` hosts Compose and records the presenter used by UIKit flows.
- Document pickers, export, sharing, scanning, and external links use native UIKit/VisionKit APIs.
- StoreKit loads `pwarpdf_pro`, processes purchase/restore transactions, and finishes observed transactions.
- `iosApp` contains the SwiftUI entry point, camera usage description, shared scheme, and Xcode build phases that compile and embed the dynamic `ComposeApp.framework`. Device builds use `iosArm64`; simulator builds select `iosX64` on Intel and `iosSimulatorArm64` on Apple Silicon.

### Desktop

- Swing file choosers handle imports and exports.
- Sharing opens a user-selected output through desktop integration when available, with export as fallback.
- Pro purchase actions report that billing is available only in the mobile apps.

## 5. Verification

- `commonTest` covers valid and invalid page-range parsing.
- `desktopTest` uses real PDF files to verify structural operations, rotation, deletion, encryption passwords, signatures, form fields, permanent redaction, PNG/DOCX conversion, image import, compression, and actual OCR output.
- DOCX tests read every ZIP entry, verify stored entries and CRC-checked content, XML escaping, ordering, and page breaks.
- Repository tests cover persistence, search, folders, favorites, import/export/delete, settings restoration, and daily conversion limits.
- Storage tests verify recursive cache measurement and cache-only deletion.
- CI runs Desktop tests/packaging, Android assembly/tests/lint, and Intel macOS iOS framework/Xcode builds without duplicate push/PR runs or automatic cancellation.

Final Apple framework linking and Xcode validation require macOS. Linux verification compiles the iOS Kotlin klibs but does not claim to validate Apple linking or signing.
